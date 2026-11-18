package com.qrattend.attendance;

import com.qrattend.attendance.GeoService.LocationEvaluation;
import com.qrattend.attendance.dto.AttendanceRecordDto;
import com.qrattend.attendance.dto.PublicAttendanceDtos.CheckInRequest;
import com.qrattend.attendance.dto.PublicAttendanceDtos.CheckInResponse;
import com.qrattend.attendance.dto.PublicAttendanceDtos.PublicSessionInfoResponse;
import com.qrattend.catalog.*;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.NameNormalizer;
import com.qrattend.common.TimeUtil;
import com.qrattend.common.TxRetry;
import com.qrattend.config.AppProperties;
import com.qrattend.device.StudentDeviceService;
import com.qrattend.device.UserAgentClassifier;
import com.qrattend.face.FaceService;
import com.qrattend.join.RotatingQrService;
import com.qrattend.ratelimit.RateLimitService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceCheckInService {

    private final AttendanceSessionRepository attendanceSessionRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final ClassGroupRepository classGroupRepository;
    private final SubjectRepository subjectRepository;
    private final StudentRepository studentRepository;
    private final ClassStudentRepository classStudentRepository;
    private final GeoService geoService;
    private final AttendanceRealtimePublisher realtimePublisher;
    private final AttendanceSessionService sessionService;
    private final RotatingQrService rotatingQrService;
    private final UserAgentClassifier userAgentClassifier;
    private final StudentDeviceService studentDeviceService;
    private final FaceService faceService;
    private final RateLimitService rateLimitService;
    private final AppProperties appProperties;
    private final PlatformTransactionManager transactionManager;

    @Transactional(readOnly = true)
    public PublicSessionInfoResponse getPublicSessionInfo(String qrToken) {
        return getPublicSessionInfo(qrToken, null);
    }

    /**
     * Cho phép tải lại trang sau khi mã QR xoay vòng đã đổi lượt: nếu token xoay vòng hết hạn nhưng
     * client gửi kèm checkInTicket hợp lệ (do server ký, TTL ngắn, gắn với đúng buổi) thì vẫn trả thông tin buổi.
     */
    @Transactional(readOnly = true)
    public PublicSessionInfoResponse getPublicSessionInfo(String qrToken, String checkInTicket) {
        AttendanceSession session = resolveSessionForPublicInfo(qrToken, checkInTicket);

        CourseSection cs = courseSectionRepository.findById(session.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy thông tin môn học"));

        Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
        ClassGroup cg = classGroupRepository.findById(cs.getClassId()).orElse(null);

        String secret = session.getQrSecret() != null ? session.getQrSecret() : session.getQrToken();
        String ticket = rotatingQrService.issueCheckInTicket(session.getId(), secret);
        String captureNonce = rotatingQrService.issueCaptureNonce();

        return PublicSessionInfoResponse.builder()
                .id(session.getId())
                .courseName(subject != null ? subject.getName() : "Môn học")
                .className(cg != null ? cg.getName() : "Lớp")
                .sessionNo(session.getSessionNo())
                .title(session.getTitle())
                .status(session.getStatus())
                .geoRequired(session.getGeoRequired())
                .geoRadiusM(session.getGeoRadiusM())
                .roomLabel(session.getRoomLabel())
                .desktopPolicy(session.getDesktopPolicy())
                .faceEnabled(appProperties.getFace().isEnabled())
                .checkInTicket(ticket)
                .captureNonce(captureNonce)
                .serverNow(TimeUtil.now())
                .build();
    }

    @Transactional(readOnly = true)
    public Optional<AttendanceRecordDto> checkStudentRecord(String qrToken, String studentCode) {
        if (studentCode == null || studentCode.isBlank()) return Optional.empty();
        AttendanceSession session = resolveSessionByQrToken(qrToken, false);
        return attendanceRecordRepository
                .findBySessionIdAndStudentCodeIgnoreCase(session.getId(), studentCode.trim().toUpperCase())
                .map(AttendanceRecordDto::from);
    }

    public CheckInResponse checkIn(
            String qrToken,
            CheckInRequest request,
            String ipAddress,
            String userAgent
    ) {
        rateLimitService.checkCheckInAllowed(ipAddress, qrToken);
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return TxRetry.execute(() -> {
            try {
                return tx.execute(status -> doCheckInTransactional(qrToken, request, ipAddress, userAgent));
            } catch (DataIntegrityViolationException dive) {
                // If unique constraint conflict occurred on (session_id, student_code),
                // fetch the concurrently inserted record cleanly in a read-only transaction.
                TransactionTemplate readTx = new TransactionTemplate(transactionManager);
                readTx.setReadOnly(true);
                return readTx.execute(status -> {
                    AttendanceSession session = resolveSessionByQrToken(qrToken, false);
                    String code = request.getStudentCode() != null ? request.getStudentCode().trim().toUpperCase() : "";
                    AttendanceRecord concurrent = attendanceRecordRepository
                            .findBySessionIdAndStudentCodeIgnoreCase(session.getId(), code)
                            .orElseThrow(() -> dive);
                    LocationEvaluation eval = LocationEvaluation.builder()
                            .status(GeoService.LocationStatus.OK)
                            .distanceM(concurrent.getDistanceM() != null ? concurrent.getDistanceM() : 0)
                            .build();
                    return buildResponse(concurrent, eval, true);
                });
            }
        });
    }

    protected CheckInResponse doCheckInTransactional(
            String qrToken,
            CheckInRequest request,
            String ipAddress,
            String userAgent
    ) {
        AttendanceSession session = resolveSessionForCheckIn(qrToken, request.getCheckInTicket(), ipAddress);

        if (!"OPEN".equals(session.getStatus())) {
            throw new AppException(ErrorCode.SESSION_CLOSED, "Buổi điểm danh đã đóng");
        }

        // R3.1: Classify device & enforce desktop policy
        String deviceClass = userAgentClassifier.classify(userAgent);
        String desktopPolicy = session.getDesktopPolicy() != null ? session.getDesktopPolicy().toUpperCase() : "PENDING";
        if ("desktop".equals(deviceClass) && "BLOCK".equals(desktopPolicy)) {
            throw new AppException(ErrorCode.DEVICE_NOT_ALLOWED);
        }

        CourseSection cs = courseSectionRepository.findById(session.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần"));

        String studentCode = request.getStudentCode() != null ? request.getStudentCode().trim().toUpperCase() : "";
        String submittedName = request.getFullName() != null ? request.getFullName().trim() : "";

        // R1.2 (B1): Bắt buộc cả MSSV và Họ tên khớp với danh sách lớp; sai một trong hai -> 422 IDENTITY_MISMATCH
        Optional<Student> studentOpt = studentRepository.findByStudentCodeIgnoreCase(studentCode)
                .filter(s -> classStudentRepository.existsByIdClassIdAndIdStudentId(cs.getClassId(), s.getId()));

        if (studentOpt.isEmpty() || !NameNormalizer.matches(studentOpt.get().getFullName(), submittedName)) {
            rateLimitService.recordFailure(ipAddress, qrToken);
            throw new AppException(ErrorCode.IDENTITY_MISMATCH);
        }

        rateLimitService.recordSuccess(ipAddress);

        Student student = studentOpt.get();
        Long studentId = student.getId();
        String fullName = student.getFullName();
        String cleanDeviceId = (request.getDeviceId() != null && !request.getDeviceId().isBlank())
                ? request.getDeviceId().trim() : null;

        // R1.4b (B3): Kiểm tra xung đột thiết bị trong cùng buổi cho cùng MSSV TRƯỚC khi tạo/nâng cấp
        Optional<AttendanceRecord> existingOpt = attendanceRecordRepository
                .findBySessionIdAndStudentCodeIgnoreCase(session.getId(), studentCode);

        if (existingOpt.isPresent()) {
            AttendanceRecord existing = existingOpt.get();
            if (existing.getDeviceId() != null && !existing.getDeviceId().isBlank()
                    && cleanDeviceId != null && !existing.getDeviceId().equals(cleanDeviceId)) {
                Set<String> conflictFlags = parseFlags(existing.getFlags());
                conflictFlags.add("DEVICE_CONFLICT");
                existing.setFlags(joinFlags(conflictFlags));
                attendanceRecordRepository.save(existing);

                realtimePublisher.publishRecordUpdated(session.getId(), existing);
                realtimePublisher.publishDeviceAlert(
                        session.getId(),
                        studentCode,
                        fullName,
                        "DEVICE_CONFLICT",
                        "MSSV " + studentCode + " đang cố điểm danh từ thiết bị thứ 2 trong cùng buổi"
                );

                throw new AppException(
                        ErrorCode.DEVICE_MISMATCH,
                        HttpStatus.CONFLICT,
                        "MSSV này đã điểm danh trên thiết bị khác trong buổi này",
                        null
                );
            }
        }

        // 2. Evaluate Geofence (with R3.1 RELAXED desktop accuracy if applicable)
        LocationEvaluation eval;
        if (Boolean.TRUE.equals(session.getGeoRequired())) {
            Integer maxAcc = session.getGeoMaxAccuracyM();
            if ("desktop".equals(deviceClass) && "RELAXED".equals(desktopPolicy)) {
                maxAcc = Math.max(maxAcc != null ? maxAcc : 30, 150);
            }
            eval = geoService.evaluate(
                    session.getGeoLat(),
                    session.getGeoLng(),
                    session.getGeoRadiusM(),
                    maxAcc,
                    request.getLat(),
                    request.getLng(),
                    request.getAccuracyM()
            );
        } else {
            eval = LocationEvaluation.builder()
                    .status(GeoService.LocationStatus.OK)
                    .distanceM(0)
                    .build();
        }

        // 3. Determine status & flags according to R1.6 & R3.1
        LocalDateTime now = TimeUtil.now();
        String recordStatus;
        Set<String> flagSet = new LinkedHashSet<>();

        switch (eval.getStatus()) {
            case OK -> {
                if (session.getLateAfter() != null && now.isAfter(session.getLateAfter())) {
                    recordStatus = "LATE";
                } else {
                    recordStatus = "PRESENT";
                }
            }
            case OUT_OF_RANGE_NEAR -> {
                recordStatus = "PENDING";
                flagSet.add("OUT_OF_RANGE_NEAR");
            }
            case OUT_OF_RANGE -> {
                recordStatus = "UNEXCUSED";
                flagSet.add("OUT_OF_RANGE");
            }
            case MISSING -> {
                recordStatus = "PENDING";
                flagSet.add("NO_GPS");
            }
            case INACCURATE -> {
                recordStatus = "PENDING";
                flagSet.add("LOW_ACCURACY");
            }
            default -> recordStatus = "PRESENT";
        }

        // Desktop PENDING policy forces PENDING with DESKTOP_NO_GPS flag if not already UNEXCUSED
        if ("desktop".equals(deviceClass) && "PENDING".equals(desktopPolicy)) {
            if ("PRESENT".equals(recordStatus) || "LATE".equals(recordStatus)) {
                recordStatus = "PENDING";
            }
            flagSet.add("DESKTOP_NO_GPS");
        }

        // 4. Device duplication check (1 device for 2 different students in same session)
        if (cleanDeviceId != null) {
            if (attendanceRecordRepository.existsOtherStudentWithSameDevice(session.getId(), cleanDeviceId, studentCode)) {
                flagSet.add("DEVICE_DUP");
            }
        }

        // 5. Existing record upgrade / idempotent handling
        if (existingOpt.isPresent()) {
            AttendanceRecord record = existingOpt.get();

            // Do not overwrite manual modifications by teacher
            if ("MANUAL".equals(record.getSource())) {
                return buildResponse(record, eval, true);
            }

            boolean hasNewFaceImage = request.getFaceImage() != null && !request.getFaceImage().isBlank();

            // R1.4a: Cộng dồn flags thay vì ghi đè
            Set<String> mergedFlags = parseFlags(record.getFlags());
            mergedFlags.addAll(flagSet);

            // Re-run face verification if face image supplied
            if (hasNewFaceImage) {
                FaceService.FaceVerificationOutcome faceOut = faceService.verifyAndRecordForAttendance(
                        record.getId(), studentCode, cs.getId(), request.getFaceImage(), request.getCaptureNonce()
                );
                record.setFaceStatus(faceOut.faceStatus());
                if (faceOut.flag() != null) {
                    mergedFlags.add(faceOut.flag());
                } else {
                    mergedFlags.remove("FACE_MISSING");
                    mergedFlags.remove("FACE_MISMATCH");
                }
                if ("MISMATCH".equals(faceOut.faceStatus())) {
                    recordStatus = "PENDING";
                    realtimePublisher.publishFaceAlert(
                            session.getId(),
                            studentCode,
                            record.getFullName(),
                            "FACE_MISMATCH",
                            "Sinh viên " + studentCode + " (" + record.getFullName() + ") xác thực khuôn mặt KHÔNG KHỚP"
                    );
                }
            }

            // Already checked in as PRESENT or LATE, and no new face image was supplied -> return early
            if (("PRESENT".equals(record.getStatus()) || "LATE".equals(record.getStatus())) && !hasNewFaceImage) {
                return buildResponse(record, eval, true);
            }

            if (eval.getStatus() == GeoService.LocationStatus.OK
                    && !"MISMATCH".equals(record.getFaceStatus())
                    && !("desktop".equals(deviceClass) && "PENDING".equals(desktopPolicy))) {
                mergedFlags.remove("OUT_OF_RANGE");
                mergedFlags.remove("OUT_OF_RANGE_NEAR");
                mergedFlags.remove("NO_GPS");
                mergedFlags.remove("LOW_ACCURACY");
                record.setStatus(recordStatus);
                record.setCheckedInAt(now);
            }

            record.setFlags(joinFlags(mergedFlags));
            if (request.getLat() != null) record.setLat(request.getLat());
            if (request.getLng() != null) record.setLng(request.getLng());
            if (request.getAccuracyM() != null) record.setAccuracyM(request.getAccuracyM());
            record.setDistanceM(eval.getDistanceM());
            if (cleanDeviceId != null) record.setDeviceId(cleanDeviceId);
            record.setDeviceClass(deviceClass);
            record.setIpAddress(ipAddress);
            record.setUserAgent(userAgent);
            record = attendanceRecordRepository.save(record);

            realtimePublisher.publishRecordUpdated(session.getId(), record);
            realtimePublisher.publishCounters(session.getId(), sessionService.populateCounters(session));
            return buildResponse(record, eval, true);
        }

        // 6. Create new record (with idempotency on unique constraint uq_att_rec_session_code)
        AttendanceRecord record = AttendanceRecord.builder()
                .sessionId(session.getId())
                .studentId(studentId)
                .studentCode(studentCode)
                .fullName(fullName)
                .status(recordStatus)
                .source("QR")
                .checkedInAt(now)
                .deviceId(cleanDeviceId)
                .deviceClass(deviceClass)
                .faceStatus("NONE")
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .lat(request.getLat())
                .lng(request.getLng())
                .accuracyM(request.getAccuracyM())
                .distanceM(eval.getDistanceM())
                .flags(joinFlags(flagSet))
                .build();

        record = attendanceRecordRepository.saveAndFlush(record);

        // 7. Face verification & Cross-session device evaluation (R11)
        FaceService.FaceVerificationOutcome faceOut = faceService.verifyAndRecordForAttendance(
                record.getId(), studentCode, cs.getId(), request.getFaceImage(), request.getCaptureNonce()
        );
        record.setFaceStatus(faceOut.faceStatus());
        if (faceOut.flag() != null) {
            flagSet.add(faceOut.flag());
        }
        if ("MISMATCH".equals(faceOut.faceStatus())) {
            if (!"UNEXCUSED".equals(record.getStatus())) {
                record.setStatus("PENDING");
            }
            realtimePublisher.publishFaceAlert(
                    session.getId(),
                    studentCode,
                    fullName,
                    "FACE_MISMATCH",
                    "Sinh viên " + studentCode + " (" + fullName + ") xác thực khuôn mặt KHÔNG KHỚP"
            );
        }

        StudentDeviceService.DeviceDecision devDecision = studentDeviceService.evaluateAndRecordDevice(
                studentCode, cleanDeviceId, deviceClass, userAgent, faceOut.faceStatus()
        );
        if (devDecision.flag() != null) {
            flagSet.add(devDecision.flag());
        }
        if (devDecision.requiresHoldOrPending() && !"UNEXCUSED".equals(record.getStatus())) {
            record.setStatus("PENDING");
        }
        if (devDecision.isNewDeviceWarning()) {
            realtimePublisher.publishDeviceAlert(
                    session.getId(),
                    studentCode,
                    fullName,
                    "NEW_DEVICE",
                    "Sinh viên " + studentCode + " điểm danh trên thiết bị mới"
            );
        }

        record.setFlags(joinFlags(flagSet));
        record = attendanceRecordRepository.save(record);

        realtimePublisher.publishRecordCreated(session.getId(), record);
        realtimePublisher.publishCounters(session.getId(), sessionService.populateCounters(session));

        return buildResponse(record, eval);
    }

    private AttendanceSession resolveSessionForPublicInfo(String qrToken, String checkInTicket) {
        if (checkInTicket == null || checkInTicket.isBlank()
                || qrToken == null || !rotatingQrService.isRotatingTokenFormat(qrToken.trim())) {
            return resolveSessionByQrToken(qrToken, true);
        }
        AttendanceSession session = resolveSessionByQrToken(qrToken, false);
        String secret = session.getQrSecret() != null ? session.getQrSecret() : session.getQrToken();
        boolean rotOk = rotatingQrService.verifyRotatingToken(qrToken.trim(), session.getId(), secret);
        boolean ticketOk = rotatingQrService.verifyCheckInTicket(checkInTicket, session.getId(), secret);
        if (!rotOk && !ticketOk) {
            throw new AppException(ErrorCode.SESSION_CLOSED, "Mã QR xoay vòng đã hết hạn. Vui lòng quét lại mã mới trên màn hình giảng viên.");
        }
        return session;
    }

    private AttendanceSession resolveSessionByQrToken(String qrToken, boolean enforceRotatingValidity) {
        if (qrToken == null || qrToken.isBlank()) {
            throw new AppException(ErrorCode.NOT_FOUND, "Mã QR không hợp lệ");
        }
        String clean = qrToken.trim();
        if (rotatingQrService.isRotatingTokenFormat(clean)) {
            Long sid = rotatingQrService.extractSessionIdIfRotating(clean);
            AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(sid)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh"));
            if (enforceRotatingValidity) {
                String secret = session.getQrSecret() != null ? session.getQrSecret() : session.getQrToken();
                if (!rotatingQrService.verifyRotatingToken(clean, session.getId(), secret)) {
                    throw new AppException(ErrorCode.SESSION_CLOSED, "Mã QR xoay vòng đã hết hạn. Vui lòng quét lại mã mới trên màn hình giảng viên.");
                }
            }
            return session;
        }

        return attendanceSessionRepository.findByQrTokenAndDeletedAtIsNull(clean)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh với mã QR này"));
    }

    private AttendanceSession resolveSessionForCheckIn(String qrToken, String checkInTicket, String clientIp) {
        if (rotatingQrService.isRotatingTokenFormat(qrToken)) {
            Long sid = rotatingQrService.extractSessionIdIfRotating(qrToken);
            AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(sid)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh"));
            String secret = session.getQrSecret() != null ? session.getQrSecret() : session.getQrToken();

            // Accept either valid checkInTicket (issued on GET) OR valid current/grace rotating token
            boolean ticketOk = checkInTicket != null && !checkInTicket.isBlank()
                    && rotatingQrService.verifyCheckInTicket(checkInTicket, session.getId(), secret);
            boolean rotOk = rotatingQrService.verifyRotatingToken(qrToken.trim(), session.getId(), secret);
            if (!ticketOk && !rotOk) {
                rateLimitService.recordFailure(clientIp, qrToken);
                throw new AppException(ErrorCode.SESSION_CLOSED, "Phiên quét mã QR đã hết hạn. Vui lòng quét lại mã QR mới.");
            }
            return session;
        }

        AttendanceSession session = attendanceSessionRepository.findByQrTokenAndDeletedAtIsNull(qrToken.trim())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh với mã QR này"));

        // If session has qrRotating=true and student used static qrToken without a valid checkInTicket (from 6-digit resolve or GET)
        if (Boolean.TRUE.equals(session.getQrRotating()) && checkInTicket != null && !checkInTicket.isBlank()) {
            String secret = session.getQrSecret() != null ? session.getQrSecret() : session.getQrToken();
            if (!rotatingQrService.verifyCheckInTicket(checkInTicket, session.getId(), secret)) {
                rateLimitService.recordFailure(clientIp, qrToken);
                throw new AppException(ErrorCode.SESSION_CLOSED, "Vé điểm danh đã hết hạn (quá 3 phút). Vui lòng tải lại hoặc quét lại mã QR.");
            }
        }
        return session;
    }

    private Set<String> parseFlags(String flags) {
        Set<String> set = new LinkedHashSet<>();
        if (flags != null && !flags.isBlank()) {
            for (String f : flags.split(",")) {
                if (!f.trim().isEmpty()) {
                    set.add(f.trim());
                }
            }
        }
        return set;
    }

    private String joinFlags(Set<String> flags) {
        return (flags == null || flags.isEmpty()) ? null : String.join(",", flags);
    }

    private CheckInResponse buildResponse(AttendanceRecord record, LocationEvaluation eval) {
        return buildResponse(record, eval, false);
    }

    private CheckInResponse buildResponse(AttendanceRecord record, LocationEvaluation eval, boolean alreadyCheckedIn) {
        String locStatus = (eval != null && eval.getStatus() != null) ? eval.getStatus().name() : "OK";
        String warning = (eval != null) ? eval.getWarning() : null;
        return CheckInResponse.builder()
                .status(record.getStatus())
                .checkedInAt(record.getCheckedInAt())
                .studentCode(record.getStudentCode())
                .fullName(record.getFullName())
                .locationStatus(locStatus)
                .distanceM(record.getDistanceM())
                .warning(warning)
                .faceStatus(record.getFaceStatus())
                .flags(record.getFlags())
                .alreadyCheckedIn(alreadyCheckedIn)
                .build();
    }
}
