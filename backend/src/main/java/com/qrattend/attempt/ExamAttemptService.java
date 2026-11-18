package com.qrattend.attempt;

import com.qrattend.attendance.AttendanceScoreService;
import com.qrattend.attendance.AuditLog;
import com.qrattend.attendance.AuditLogRepository;
import com.qrattend.attendance.GeoService;
import com.qrattend.attempt.dto.AttemptDtos.*;
import com.qrattend.catalog.*;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.HashUtil;
import com.qrattend.common.NameNormalizer;
import com.qrattend.common.TimeUtil;
import com.qrattend.common.TxRetry;
import com.qrattend.config.AppProperties;
import com.qrattend.device.StudentDeviceService;
import com.qrattend.device.UserAgentClassifier;
import com.qrattend.exam.*;
import com.qrattend.face.FaceService;
import com.qrattend.join.JoinCodeService;
import com.qrattend.join.RotatingQrService;
import com.qrattend.ratelimit.RateLimitService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExamAttemptService {

    private final ExamAttemptRepository examAttemptRepository;
    private final AttemptQuestionRepository attemptQuestionRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final ExamRepository examRepository;
    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final StudentRepository studentRepository;
    private final ClassStudentRepository classStudentRepository;
    private final SubjectRepository subjectRepository;
    private final ClassGroupRepository classGroupRepository;
    private final AuditLogRepository auditLogRepository;
    private final ExamMessageRepository examMessageRepository;

    private final AttendanceScoreService attendanceScoreService;
    private final GeoService geoService;
    private final ShuffleService shuffleService;
    private final ExamRealtimePublisher realtimePublisher;
    private final UserAgentClassifier userAgentClassifier;
    private final StudentDeviceService studentDeviceService;
    private final FaceService faceService;
    private final JoinCodeService joinCodeService;
    private final RotatingQrService rotatingQrService;
    private final RateLimitService rateLimitService;
    private final AppProperties appProperties;
    private final PlatformTransactionManager transactionManager;

    private final SecureRandom secureRandom = new SecureRandom();

    // --- Public Exam Info & Join Flow ---

    @Transactional(readOnly = true)
    public PublicExamInfoDto getPublicExamInfo(String tokenOrCode) {
        Exam exam = findExamByTokenOrCode(tokenOrCode);

        CourseSection cs = courseSectionRepository.findById(exam.getCourseSectionId()).orElse(null);
        String courseSectionName = "Lớp học phần";
        String subjectName = null;
        String className = null;
        if (cs != null) {
            Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
            ClassGroup cg = classGroupRepository.findById(cs.getClassId()).orElse(null);
            subjectName = subject != null ? subject.getName() : "";
            className = cg != null ? cg.getName() : "";
            courseSectionName = subjectName + " - " + className;
        }

        String captureNonce = rotatingQrService.issueCaptureNonce();

        return PublicExamInfoDto.builder()
                .id(exam.getId())
                .title(exam.getTitle())
                .type(exam.getType())
                .durationMinutes(exam.getDurationMinutes())
                .status(exam.getStatus())
                .requireFullscreen(exam.getRequireFullscreen())
                .rules(exam.getDescription())
                .geoRequired(exam.getGeoRequired())
                .geoRadiusM(exam.getGeoRadiusM())
                .roomLabel(exam.getRoomLabel())
                .desktopPolicy(exam.getDesktopPolicy())
                .faceEnabled(appProperties.getFace().isEnabled())
                .faceRecheckCount(exam.getFaceRecheckCount())
                .captureNonce(captureNonce)
                .serverNow(TimeUtil.now())
                .courseSectionName(courseSectionName)
                .subjectName(subjectName)
                .className(className)
                .build();
    }

    public JoinExamResponse joinExam(String tokenOrCode, JoinExamRequest request, String ipAddress, String userAgent) {
        rateLimitService.checkCheckInAllowed(ipAddress, tokenOrCode);
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
        return TxRetry.execute(() -> tx.execute(status -> doJoinExamTransactional(tokenOrCode, request, ipAddress, userAgent)));
    }

    protected JoinExamResponse doJoinExamTransactional(String tokenOrCode, JoinExamRequest request, String ipAddress, String userAgent) {
        Exam exam = findExamByTokenOrCode(tokenOrCode);

        // 1. Status validation
        if ("DRAFT".equals(exam.getStatus()) || "ENDED".equals(exam.getStatus())
                || "GRADING".equals(exam.getStatus()) || "FINALIZED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.EXAM_NOT_OPEN, "Bài thi chưa mở hoặc đã kết thúc");
        }

        // R3.1: Classify device & enforce desktop policy
        String deviceClass = userAgentClassifier.classify(userAgent);
        String desktopPolicy = exam.getDesktopPolicy() != null ? exam.getDesktopPolicy().toUpperCase() : "PENDING";
        if ("desktop".equals(deviceClass) && "BLOCK".equals(desktopPolicy)) {
            throw new AppException(ErrorCode.DEVICE_NOT_ALLOWED);
        }

        // 2. Roster & Identity validation (R1.3 / B1): MSSV + Họ tên bắt buộc khớp, không cho vãng lai
        CourseSection cs = courseSectionRepository.findById(exam.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần"));
        String studentCode = request.getStudentCode() != null ? request.getStudentCode().trim().toUpperCase() : "";
        String submittedName = request.getFullName() != null ? request.getFullName().trim() : "";

        Optional<Student> studentOpt = studentRepository.findByStudentCodeIgnoreCase(studentCode)
                .filter(s -> classStudentRepository.existsByIdClassIdAndIdStudentId(cs.getClassId(), s.getId()));

        if (studentOpt.isEmpty() || !NameNormalizer.matches(studentOpt.get().getFullName(), submittedName)) {
            rateLimitService.recordFailure(ipAddress, tokenOrCode);
            throw new AppException(ErrorCode.IDENTITY_MISMATCH);
        }

        rateLimitService.recordSuccess(ipAddress);

        Student student = studentOpt.get();
        Long studentId = student.getId();
        String fullName = student.getFullName();
        String cleanDeviceId = request.getDeviceId().trim();

        // 3. Ban check from attendance
        if (attendanceScoreService.isStudentBanned(cs.getId(), studentCode)) {
            throw new AppException(ErrorCode.EXAM_BANNED,
                    "Sinh viên " + studentCode + " bị cấm thi môn học này do vắng quá số buổi quy định");
        }

        // 4. R5.1 (B5): Kiểm tra attempt đã tồn tại TRƯỚC khi kiểm tra late_join_minutes!
        // Thí sinh đã vào thi mà bị rớt mạng/F5 sau mốc vào muộn vẫn được nối lại phiên trên cùng thiết bị.
        Optional<ExamAttempt> existingOpt = examAttemptRepository.findByExamIdAndStudentCode(exam.getId(), studentCode);
        if (existingOpt.isPresent()) {
            ExamAttempt existing = existingOpt.get();

            if ("SUBMITTED".equals(existing.getStatus())) {
                throw new AppException(ErrorCode.ALREADY_SUBMITTED, "Sinh viên đã nộp bài thi này");
            }
            if ("DENIED".equals(existing.getStatus())) {
                // Thí sinh xin vào lại sau khi bị từ chối: chuyển sang HOLD để đánh giá lại vị trí/khuôn mặt
                existing.setStatus("HOLD");
            }

            // Kiểm tra đổi thiết bị / trình duyệt khi vào lại: cho phép vào lại, ghi nhận cảnh báo nhẹ lên monitor
            boolean isNewDevice = existing.getDeviceId() != null && !existing.getDeviceId().isBlank()
                    && !existing.getDeviceId().equals(cleanDeviceId);

            if (isNewDevice) {
                existing.setDeviceChanged(true);
                realtimePublisher.publishDeviceAlert(exam.getId(), Map.of(
                        "attemptId", existing.getId(),
                        "studentCode", studentCode,
                        "fullName", fullName,
                        "alertType", "DEVICE_CHANGED_REENTRY",
                        "message", "Thí sinh " + studentCode + " vào lại ca thi trên trình duyệt/thiết bị mới",
                        "serverTs", TimeUtil.formatIso(TimeUtil.now())
                ));
            }

            String rawToken = generateRawToken();
            existing.setTokenHash(HashUtil.sha256Hex(rawToken));
            existing.setDeviceId(cleanDeviceId);
            existing.setDeviceClass(deviceClass);
            existing.setIpAddress(ipAddress);
            existing.setUserAgent(userAgent);
            existing.setOnline(true);
            existing.setLastHeartbeatAt(TimeUtil.now());

            if ("HOLD".equals(existing.getStatus()) || "JOINED".equals(existing.getStatus())) {
                if (request.getLat() != null) existing.setLat(request.getLat());
                if (request.getLng() != null) existing.setLng(request.getLng());
                if (request.getAccuracyM() != null) existing.setAccuracyM(request.getAccuracyM());

                if (Boolean.TRUE.equals(exam.getGeoRequired()) && request.getLat() != null && request.getLng() != null) {
                    int radius = exam.getGeoRadiusM() != null ? exam.getGeoRadiusM() : 20;
                    int maxAccuracy = exam.getGeoMaxAccuracyM() != null ? exam.getGeoMaxAccuracyM() : Math.max(30, radius * 2);
                    GeoService.LocationEvaluation eval = geoService.evaluate(
                            exam.getGeoLat(), exam.getGeoLng(), radius, maxAccuracy,
                            request.getLat(), request.getLng(), request.getAccuracyM());
                    existing.setDistanceM(eval.getDistanceM());
                    if (eval.getStatus() == GeoService.LocationStatus.OK) {
                        existing.setGeoFlag("OK");
                        if (!"MISMATCH".equals(existing.getFaceStatus())) {
                            existing.setStatus("JOINED");
                            realtimePublisher.sendEntryApproved(existing.getId());
                        }
                    } else {
                        existing.setGeoFlag(eval.getFlag() != null ? eval.getFlag() : "OUT_OF_RANGE");
                        existing.setStatus("HOLD");
                    }
                }

                if (request.getFaceImage() != null && !request.getFaceImage().isBlank()) {
                    FaceService.FaceVerificationOutcome faceOut = faceService.verifyAndRecordForExam(
                            existing.getId(), studentCode, cs.getId(), request.getFaceImage(), request.getCaptureNonce(), false
                    );
                    existing.setFaceStatus(faceOut.faceStatus());
                    if ("MISMATCH".equals(faceOut.faceStatus())) {
                        existing.setStatus("HOLD");
                        realtimePublisher.publishFaceAlert(exam.getId(), Map.of(
                                "attemptId", existing.getId(),
                                "studentCode", studentCode,
                                "fullName", existing.getFullName(),
                                "alertType", "FACE_MISMATCH",
                                "message", "Thí sinh " + studentCode + " (" + existing.getFullName() + ") xác thực khuôn mặt KHÔNG KHỚP với mẫu ban đầu",
                                "serverTs", TimeUtil.formatIso(TimeUtil.now())
                        ));
                    } else if ("OK".equals(existing.getGeoFlag()) || Boolean.FALSE.equals(exam.getGeoRequired())) {
                        existing.setStatus("JOINED");
                        realtimePublisher.sendEntryApproved(existing.getId());
                    }
                }
            }

            existing = examAttemptRepository.save(existing);

            LobbyStudentDto lobbyDto = toLobbyDto(existing);
            if ("JOINED".equals(existing.getStatus())) {
                realtimePublisher.publishStudentJoined(exam.getId(), lobbyDto);
            } else {
                realtimePublisher.publishStudentHold(exam.getId(), lobbyDto);
            }
            realtimePublisher.publishAttemptUpdated(exam.getId(), lobbyDto);

            return JoinExamResponse.builder()
                    .attemptToken(rawToken)
                    .attempt(toInfoDto(existing, exam, "IN_PROGRESS".equals(existing.getStatus())))
                    .build();
        }

        // 5. Late join cutoff check ONLY for brand-new attempts when exam is RUNNING
        if ("RUNNING".equals(exam.getStatus()) && exam.getStartedAt() != null) {
            int lateMinutes = exam.getLateJoinMinutes() != null ? exam.getLateJoinMinutes() : 5;
            if (TimeUtil.now().isAfter(exam.getStartedAt().plusMinutes(lateMinutes))) {
                throw new AppException(ErrorCode.EXAM_LATE_ENTRY,
                        "Đã quá thời gian cho phép vào thi muộn (" + lateMinutes + " phút)");
            }
        }

        // 6. Geofence evaluation (R1.6 & R3.1: OUT_OF_RANGE_NEAR and OUT_OF_RANGE both go to HOLD, never auto-DENIED)
        String geoFlag = "OK";
        String status = "JOINED";
        Integer distanceM = null;

        if (Boolean.TRUE.equals(exam.getGeoRequired())) {
            int radius = exam.getGeoRadiusM() != null ? exam.getGeoRadiusM() : 20;
            int maxAccuracy = exam.getGeoMaxAccuracyM() != null ? exam.getGeoMaxAccuracyM() : Math.max(30, radius * 2);
            if ("desktop".equals(deviceClass) && "RELAXED".equals(desktopPolicy)) {
                maxAccuracy = Math.max(maxAccuracy, 150);
            }

            GeoService.LocationEvaluation eval = geoService.evaluate(
                    exam.getGeoLat(), exam.getGeoLng(), radius, maxAccuracy,
                    request.getLat(), request.getLng(), request.getAccuracyM());

            distanceM = eval.getDistanceM();
            if (eval.getStatus() == GeoService.LocationStatus.OK) {
                geoFlag = "OK";
                status = "JOINED";
            } else {
                geoFlag = eval.getFlag() != null ? eval.getFlag() : "OUT_OF_RANGE";
                status = "HOLD";
            }
        }

        if ("desktop".equals(deviceClass) && "PENDING".equals(desktopPolicy)) {
            status = "HOLD";
            if ("OK".equals(geoFlag)) {
                geoFlag = "DESKTOP_NO_GPS";
            }
        }

        // 7. Create new attempt (with idempotent catch on unique constraint uq_attempt_exam_code)
        String rawToken = generateRawToken();
        String tokenHash = HashUtil.sha256Hex(rawToken);
        String lookupCode = generateLookupCode();
        LocalDateTime now = TimeUtil.now();

        ExamAttempt attempt = ExamAttempt.builder()
                .examId(exam.getId())
                .studentId(studentId)
                .studentCode(studentCode)
                .fullName(fullName)
                .status(status)
                .tokenHash(tokenHash)
                .lookupCode(lookupCode)
                .deviceId(cleanDeviceId)
                .deviceClass(deviceClass)
                .deviceChanged(false)
                .faceStatus("NONE")
                .firstJoinIp(ipAddress)
                .firstJoinUa(userAgent != null && userAgent.length() > 250 ? userAgent.substring(0, 250) : userAgent)
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .lat(request.getLat())
                .lng(request.getLng())
                .accuracyM(request.getAccuracyM())
                .distanceM(distanceM)
                .geoFlag(geoFlag)
                .geoOverride(false)
                .joinedAt(now)
                .online(true)
                .lastHeartbeatAt(now)
                .extraMinutes(0)
                .answeredCount(0)
                .violationCount(0)
                .gradingStatus("NONE")
                .build();

        try {
            attempt = examAttemptRepository.saveAndFlush(attempt);
        } catch (DataIntegrityViolationException dive) {
            ExamAttempt concurrent = examAttemptRepository.findByExamIdAndStudentCode(exam.getId(), studentCode)
                    .orElseThrow(() -> dive);
            String resumeToken = generateRawToken();
            concurrent.setTokenHash(HashUtil.sha256Hex(resumeToken));
            examAttemptRepository.save(concurrent);
            return JoinExamResponse.builder()
                    .attemptToken(resumeToken)
                    .attempt(toInfoDto(concurrent, exam, false))
                    .build();
        }

        // 8. Face verification & Cross-session device evaluation (R11)
        FaceService.FaceVerificationOutcome faceOut = faceService.verifyAndRecordForExam(
                attempt.getId(), studentCode, cs.getId(), request.getFaceImage(), request.getCaptureNonce(), false
        );
        attempt.setFaceStatus(faceOut.faceStatus());
        if ("MISMATCH".equals(faceOut.faceStatus())) {
            attempt.setStatus("HOLD");
            realtimePublisher.publishFaceAlert(exam.getId(), Map.of(
                    "attemptId", attempt.getId(),
                    "studentCode", studentCode,
                    "fullName", fullName,
                    "alertType", "FACE_MISMATCH",
                    "message", "Thí sinh " + studentCode + " (" + fullName + ") xác thực khuôn mặt KHÔNG KHỚP với mẫu ban đầu",
                    "serverTs", TimeUtil.formatIso(TimeUtil.now())
            ));
        }

        StudentDeviceService.DeviceDecision devDecision = studentDeviceService.evaluateAndRecordDevice(
                studentCode, cleanDeviceId, deviceClass, userAgent, faceOut.faceStatus()
        );
        if (devDecision.isNewDeviceWarning()) {
            attempt.setDeviceChanged(true);
            realtimePublisher.publishDeviceAlert(exam.getId(), Map.of(
                    "attemptId", attempt.getId(),
                    "studentCode", studentCode,
                    "fullName", fullName,
                    "alertType", "NEW_DEVICE",
                    "message", "Thiết bị đã thay đổi so với lần đầu (" + deviceClass + ")",
                    "serverTs", TimeUtil.formatIso(TimeUtil.now())
            ));
        }
        if (devDecision.requiresHoldOrPending()) {
            attempt.setStatus("HOLD");
        }
        attempt = examAttemptRepository.save(attempt);

        // 9. Realtime lobby broadcast
        LobbyStudentDto lobbyDto = toLobbyDto(attempt);
        if ("JOINED".equals(attempt.getStatus())) {
            realtimePublisher.publishStudentJoined(exam.getId(), lobbyDto);
        } else {
            realtimePublisher.publishStudentHold(exam.getId(), lobbyDto);
        }

        return JoinExamResponse.builder()
                .attemptToken(rawToken)
                .attempt(toInfoDto(attempt, exam, false))
                .build();
    }

    @Transactional
    public AttemptInfoDto retryLocation(ExamAttempt attempt, RetryLocationRequest req) {
        attempt = examAttemptRepository.findByIdForUpdate(attempt.getId()).orElse(attempt);

        if (!"HOLD".equals(attempt.getStatus()) && !"JOINED".equals(attempt.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Lượt thi không ở trạng thái phòng chờ (HOLD/JOINED)");
        }

        Exam exam = examRepository.findByIdAndDeletedAtIsNull(attempt.getExamId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        attempt.setLat(req.getLat());
        attempt.setLng(req.getLng());
        attempt.setAccuracyM(req.getAccuracyM());

        int radius = exam.getGeoRadiusM() != null ? exam.getGeoRadiusM() : 20;
        int maxAccuracy = exam.getGeoMaxAccuracyM() != null ? exam.getGeoMaxAccuracyM() : Math.max(30, radius * 2);

        GeoService.LocationEvaluation eval = geoService.evaluate(
                exam.getGeoLat(), exam.getGeoLng(), radius, maxAccuracy,
                req.getLat(), req.getLng(), req.getAccuracyM());

        attempt.setDistanceM(eval.getDistanceM());

        if (eval.getStatus() == GeoService.LocationStatus.OK && !"MISMATCH".equals(attempt.getFaceStatus())) {
            attempt.setGeoFlag("OK");
            attempt.setStatus("JOINED");
            realtimePublisher.publishStudentJoined(exam.getId(), toLobbyDto(attempt));
            realtimePublisher.sendEntryApproved(attempt.getId());
        } else {
            attempt.setGeoFlag(eval.getFlag() != null ? eval.getFlag() : "OUT_OF_RANGE");
            if (eval.getStatus() != GeoService.LocationStatus.OK) {
                attempt.setStatus("HOLD");
            }
            realtimePublisher.publishStudentHold(exam.getId(), toLobbyDto(attempt));
        }

        attempt = examAttemptRepository.save(attempt);
        realtimePublisher.publishAttemptUpdated(exam.getId(), toLobbyDto(attempt));
        return toInfoDto(attempt, exam, false);
    }

    public AttemptInfoDto recheckFaceInLobby(ExamAttempt attempt, String faceImage, String captureNonce) {
        if (attempt == null) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Phiên làm bài không hợp lệ hoặc đã hết hạn");
        }
        if (faceImage == null || faceImage.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Vui lòng chụp ảnh khuôn mặt trước khi gửi cập nhật");
        }

        Long attemptId = attempt.getId();
        ExamAttempt current = examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));
        validateLobbyFaceRecheckAllowed(current.getStatus());

        Exam exam = examRepository.findByIdAndDeletedAtIsNull(current.getExamId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        // Gọi face-service bên ngoài transaction/FOR UPDATE để tránh giữ lock DB khi chờ HTTP
        FaceService.FaceVerificationOutcome outcome = faceService.verifyAndRecordForExam(
                current.getId(),
                current.getStudentCode(),
                exam.getCourseSectionId(),
                faceImage,
                captureNonce,
                true
        );

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
        return TxRetry.execute(() -> tx.execute(txStatus -> {
            ExamAttempt locked = examAttemptRepository.findByIdForUpdate(attemptId)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));
            validateLobbyFaceRecheckAllowed(locked.getStatus());

            Exam freshExam = examRepository.findByIdAndDeletedAtIsNull(locked.getExamId())
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

            locked.setFaceStatus(outcome.faceStatus());

            if ("HOLD".equals(locked.getStatus())) {
                boolean faceOk = "ENROLLED".equals(outcome.faceStatus())
                        || "VERIFIED".equals(outcome.faceStatus())
                        || "EXEMPT".equals(outcome.faceStatus());
                boolean geoOk = "OK".equals(locked.getGeoFlag())
                        || Boolean.FALSE.equals(freshExam.getGeoRequired())
                        || Boolean.TRUE.equals(locked.getGeoOverride());
                if (faceOk && geoOk) {
                    locked.setStatus("JOINED");
                    realtimePublisher.sendEntryApproved(locked.getId());
                }
            } else if ("JOINED".equals(locked.getStatus()) && "MISMATCH".equals(outcome.faceStatus())) {
                locked.setStatus("HOLD");
                realtimePublisher.publishFaceAlert(freshExam.getId(), Map.of(
                        "attemptId", locked.getId(),
                        "studentCode", locked.getStudentCode(),
                        "fullName", locked.getFullName(),
                        "alertType", "FACE_MISMATCH",
                        "message", "Thí sinh " + locked.getStudentCode() + " (" + locked.getFullName() + ") chụp lại khuôn mặt KHÔNG KHỚP",
                        "serverTs", TimeUtil.formatIso(TimeUtil.now())
                ));
            }

            locked = examAttemptRepository.save(locked);

            LobbyStudentDto lobbyDto = toLobbyDto(locked);
            if ("JOINED".equals(locked.getStatus())) {
                realtimePublisher.publishStudentJoined(freshExam.getId(), lobbyDto);
            } else {
                realtimePublisher.publishStudentHold(freshExam.getId(), lobbyDto);
            }
            realtimePublisher.publishAttemptUpdated(freshExam.getId(), lobbyDto);

            return toInfoDto(locked, freshExam, false);
        }));
    }

    private void validateLobbyFaceRecheckAllowed(String status) {
        if ("HOLD".equals(status) || "JOINED".equals(status)) {
            return;
        }
        if ("IN_PROGRESS".equals(status)) {
            throw new AppException(ErrorCode.STATE_INVALID,
                    "Bài thi đang trong quá trình làm bài, không thể cập nhật khuôn mặt tại phòng chờ");
        }
        if ("SUBMITTED".equals(status)) {
            throw new AppException(ErrorCode.ALREADY_SUBMITTED,
                    "Bài thi đã được nộp, không thể cập nhật khuôn mặt");
        }
        if ("DENIED".equals(status)) {
            throw new AppException(ErrorCode.STATE_INVALID,
                    "Yêu cầu vào phòng thi đã bị từ chối. Vui lòng bấm \"Xin vào lại từ đầu\" hoặc liên hệ giám thị");
        }
        throw new AppException(ErrorCode.STATE_INVALID,
                "Lượt thi không ở trạng thái phòng chờ (HOLD/JOINED), không thể cập nhật khuôn mặt");
    }

    // --- Student Exam Taking Flow ---

    @Transactional
    public AttemptInfoDto getAttemptInfo(ExamAttempt attempt) {
        if (attempt == null) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Phiên làm bài không hợp lệ");
        }
        // R4.1: Lock order exam (read) -> exam_attempt (FOR UPDATE)
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(attempt.getExamId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));
        attempt = examAttemptRepository.findByIdForUpdate(attempt.getId()).orElse(attempt);

        // If HOLD or DENIED: return status only, NO questions
        if ("HOLD".equals(attempt.getStatus()) || "DENIED".equals(attempt.getStatus())) {
            return toInfoDto(attempt, exam, false);
        }

        // If JOINED:
        if ("JOINED".equals(attempt.getStatus())) {
            if (!"RUNNING".equals(exam.getStatus())) {
                return toInfoDto(attempt, exam, false);
            }

            // Exam is RUNNING: transition JOINED -> IN_PROGRESS!
            attempt.setStatus("IN_PROGRESS");
            attempt.setStartedAt(TimeUtil.now());

            LocalDateTime expiresAt = attempt.getStartedAt()
                    .plusMinutes(exam.getDurationMinutes())
                    .plusMinutes(attempt.getExtraMinutes() != null ? attempt.getExtraMinutes() : 0);

            if (exam.getCloseAt() != null && exam.getCloseAt().isBefore(expiresAt)) {
                expiresAt = exam.getCloseAt();
            }
            attempt.setExpiresAt(expiresAt);

            // Shuffle questions and options (idempotent if already shuffled)
            List<AttemptQuestion> existingQuestions = attemptQuestionRepository.findByIdAttemptIdOrderByOrderNoAsc(attempt.getId());
            if (existingQuestions.isEmpty()) {
                List<Question> questions = questionRepository.findByExamIdOrderByOrderNoAsc(exam.getId());
                List<QuestionOption> options = questionOptionRepository.findByExamId(exam.getId());
                Map<Long, List<QuestionOption>> optionsByQuestion = options.stream()
                        .collect(Collectors.groupingBy(QuestionOption::getQuestionId));

                shuffleService.shuffleForAttempt(attempt, exam, questions, optionsByQuestion);
            }

            attempt = examAttemptRepository.save(attempt);

            realtimePublisher.publishAttemptUpdated(exam.getId(), toLobbyDto(attempt));
            return toInfoDto(attempt, exam, true);
        }

        // If IN_PROGRESS:
        if ("IN_PROGRESS".equals(attempt.getStatus())) {
            if (attempt.getExpiresAt() != null && TimeUtil.now().isAfter(attempt.getExpiresAt())) {
                submitExam(attempt, "TIME_UP");
                return toInfoDto(attempt, exam, false);
            }
            return toInfoDto(attempt, exam, true);
        }

        // If SUBMITTED:
        return toInfoDto(attempt, exam, false);
    }

    public SaveAnswerResponse saveAnswer(ExamAttempt attempt, Long questionId, SaveAnswerRequest req) {
        if (attempt == null) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Phiên làm bài không hợp lệ");
        }
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
        return TxRetry.execute(() -> tx.execute(status -> doSaveAnswerTransactional(attempt.getId(), questionId, req)));
    }

    protected SaveAnswerResponse doSaveAnswerTransactional(Long attemptId, Long questionId, SaveAnswerRequest req) {
        // R4.1 & R4.2: Pessimistic lock on exam_attempt first
        ExamAttempt attempt = null;
        for (int i = 0; i < 5; i++) {
            attempt = examAttemptRepository.findByIdForUpdate(attemptId)
                    .or(() -> examAttemptRepository.findById(attemptId))
                    .orElse(null);
            if (attempt != null) break;
            try {
                Thread.sleep(30);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        if (attempt == null) {
            throw new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi");
        }

        if (!"IN_PROGRESS".equals(attempt.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Bài thi không ở trạng thái đang làm");
        }

        if (attempt.getExpiresAt() != null && TimeUtil.now().isAfter(attempt.getExpiresAt())) {
            submitExamInternal(attempt, "TIME_UP", null);
            throw new AppException(ErrorCode.TIME_UP, "Thời gian làm bài đã kết thúc");
        }

        // Verify question belongs to exam
        Question q = questionRepository.findById(questionId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy câu hỏi"));
        if (!q.getExamId().equals(attempt.getExamId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "Câu hỏi không thuộc bài thi này");
        }

        int maxEssayChars = appProperties.getExam().getEssayMaxChars();
        if (req.getEssayText() != null && req.getEssayText().length() > maxEssayChars) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Câu trả lời tự luận vượt quá giới hạn " + maxEssayChars + " ký tự");
        }

        String selectedStr = null;
        if (req.getSelectedOptionIds() != null) {
            String joined = req.getSelectedOptionIds().stream()
                    .filter(Objects::nonNull)
                    .map(String::valueOf)
                    .collect(Collectors.joining(","));
            selectedStr = joined.isBlank() ? null : joined;
        }

        int clientSeq = req.getClientSeq() != null ? Math.max(0, req.getClientSeq()) : 0;

        // R4.2 & R6.3: Atomic upsert gated by client_seq
        attemptAnswerRepository.upsertAnswerWithClientSeq(
                attempt.getId(),
                questionId,
                selectedStr,
                req.getEssayText(),
                clientSeq
        );

        int count = attemptAnswerRepository.countByAttemptId(attempt.getId());
        LocalDateTime now = TimeUtil.now();
        attempt.setAnsweredCount(count);
        attempt.setLastHeartbeatAt(now);
        attempt.setOnline(true);
        examAttemptRepository.save(attempt);

        return SaveAnswerResponse.builder()
                .questionId(questionId)
                .answeredCount(count)
                .clientSeq(clientSeq)
                .savedAt(now)
                .build();
    }

    @Transactional
    public Map<String, Object> heartbeat(ExamAttempt attempt) {
        if (attempt == null) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Phiên làm bài không hợp lệ");
        }
        LocalDateTime now = TimeUtil.now();
        // R4.2: Atomic single-row UPDATE without read-modify-write lock contention
        examAttemptRepository.updateHeartbeatAtomic(attempt.getId(), now);
        ExamAttempt refreshed = examAttemptRepository.findById(attempt.getId()).orElse(attempt);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("serverNow", TimeUtil.formatIso(now));
        resp.put("status", refreshed.getStatus());
        resp.put("expiresAt", refreshed.getExpiresAt() != null ? TimeUtil.formatIso(refreshed.getExpiresAt()) : "");

        // P3: Fallback delivery of teacher warning/messages if WebSocket dropped
        List<ExamMessage> unacked = examMessageRepository.findByAttemptIdAndAckAtIsNullOrderByCreatedAtDesc(attempt.getId());
        if (!unacked.isEmpty()) {
            ExamMessage latestMsg = unacked.get(0);
            Map<String, Object> msgMap = new LinkedHashMap<>();
            msgMap.put("id", latestMsg.getId());
            msgMap.put("message", latestMsg.getMessage());
            msgMap.put("kind", latestMsg.getKind());
            msgMap.put("createdAt", TimeUtil.formatIso(latestMsg.getCreatedAt()));
            resp.put("pendingMessage", msgMap);
        }

        // P5: When SUBMITTED (e.g. force-submitted by teacher or scheduler), return official receipt data
        if ("SUBMITTED".equals(refreshed.getStatus())) {
            resp.put("lookupCode", refreshed.getLookupCode() != null ? refreshed.getLookupCode() : ("EX-" + refreshed.getStudentCode()));
            resp.put("totalScore", refreshed.getTotalScore());
            resp.put("mcqScore", refreshed.getMcqScore());
            resp.put("submitReason", refreshed.getSubmitReason() != null ? refreshed.getSubmitReason() : "FORCED_BY_TEACHER");
            resp.put("submittedAt", refreshed.getSubmittedAt() != null ? TimeUtil.formatIso(refreshed.getSubmittedAt()) : TimeUtil.formatIso(now));
        }

        return resp;
    }

    public SubmitExamResponse submitExam(ExamAttempt attempt, String reason) {
        return submitExam(attempt, reason, null);
    }

    public SubmitExamResponse submitExam(ExamAttempt attempt, String reason, List<AnswerPayload> fallbackAnswers) {
        if (attempt == null) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Phiên làm bài không hợp lệ");
        }
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
        return TxRetry.execute(() -> tx.execute(status -> doSubmitExamTransactional(attempt.getId(), reason, fallbackAnswers)));
    }

    protected SubmitExamResponse doSubmitExamTransactional(Long attemptId, String reason, List<AnswerPayload> fallbackAnswers) {
        ExamAttempt attempt = null;
        for (int i = 0; i < 5; i++) {
            attempt = examAttemptRepository.findByIdForUpdate(attemptId)
                    .or(() -> examAttemptRepository.findById(attemptId))
                    .orElse(null);
            if (attempt != null) break;
            try {
                Thread.sleep(30);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        if (attempt == null) {
            throw new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi");
        }
        return submitExamInternal(attempt, reason, fallbackAnswers);
    }

    protected SubmitExamResponse submitExamInternal(ExamAttempt attempt, String reason, List<AnswerPayload> fallbackAnswers) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(attempt.getExamId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        // Idempotent: If already SUBMITTED, return existing submission result immediately
        if ("SUBMITTED".equals(attempt.getStatus())) {
            return buildSubmitResponse(attempt, exam);
        }

        // R6.4: Merge any unsent answers included in the submit body BEFORE grading!
        if (fallbackAnswers != null && !fallbackAnswers.isEmpty()) {
            Set<Long> validQuestionIds = questionRepository.findByExamIdOrderByOrderNoAsc(exam.getId())
                    .stream().map(Question::getId).collect(Collectors.toSet());
            int maxEssayChars = appProperties.getExam().getEssayMaxChars();

            for (AnswerPayload payload : fallbackAnswers) {
                if (payload == null || payload.getQuestionId() == null) continue;
                if (!validQuestionIds.contains(payload.getQuestionId())) continue;

                String selectedStr = null;
                if (payload.getSelectedOptionIds() != null) {
                    String joined = payload.getSelectedOptionIds().stream()
                            .filter(Objects::nonNull)
                            .map(String::valueOf)
                            .collect(Collectors.joining(","));
                    selectedStr = joined.isBlank() ? null : joined;
                }
                String essay = payload.getEssayText();
                if (essay != null && essay.length() > maxEssayChars) {
                    essay = essay.substring(0, maxEssayChars);
                }
                int seq = payload.getClientSeq() != null ? Math.max(0, payload.getClientSeq()) : 0;
                attemptAnswerRepository.upsertAnswerWithClientSeq(
                        attempt.getId(),
                        payload.getQuestionId(),
                        selectedStr,
                        essay,
                        seq
                );
            }
            attempt.setAnsweredCount(attemptAnswerRepository.countByAttemptId(attempt.getId()));
        }

        attempt.setStatus("SUBMITTED");
        attempt.setSubmittedAt(TimeUtil.now());
        attempt.setSubmitReason(reason != null ? reason : "MANUAL");

        // Autograding MCQ (02 §2.4)
        List<Question> questions = questionRepository.findByExamIdOrderByOrderNoAsc(exam.getId());
        List<QuestionOption> options = questionOptionRepository.findByExamId(exam.getId());
        Map<Long, List<QuestionOption>> optionsByQ = options.stream()
                .collect(Collectors.groupingBy(QuestionOption::getQuestionId));

        BigDecimal totalPoints = questions.stream()
                .map(Question::getPoints)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal maxScore = exam.getMaxScore() != null ? exam.getMaxScore() : BigDecimal.valueOf(10);
        BigDecimal scale = totalPoints.compareTo(BigDecimal.ZERO) > 0
                ? maxScore.divide(totalPoints, 6, RoundingMode.HALF_UP)
                : BigDecimal.ONE;

        List<AttemptAnswer> answers = attemptAnswerRepository.findByAttemptId(attempt.getId());
        Map<Long, AttemptAnswer> answerMap = answers.stream()
                .collect(Collectors.toMap(AttemptAnswer::getQuestionId, a -> a, (a, b) -> a));

        BigDecimal mcqScore = BigDecimal.ZERO;
        boolean hasEssay = false;

        for (Question q : questions) {
            if ("ESSAY".equals(q.getKind())) {
                hasEssay = true;
                continue;
            }

            AttemptAnswer ans = answerMap.get(q.getId());

            if ("SINGLE".equals(q.getKind())) {
                QuestionOption correctOpt = optionsByQ.getOrDefault(q.getId(), Collections.emptyList()).stream()
                        .filter(o -> Boolean.TRUE.equals(o.getIsCorrect()))
                        .findFirst()
                        .orElse(null);

                if (ans != null && correctOpt != null && ans.getSelectedOptionIds() != null
                        && ans.getSelectedOptionIds().equals(String.valueOf(correctOpt.getId()))) {
                    ans.setIsCorrect(true);
                    BigDecimal qScore = q.getPoints().multiply(scale).setScale(2, RoundingMode.HALF_UP);
                    ans.setScore(qScore);
                    mcqScore = mcqScore.add(qScore);
                } else if (ans != null) {
                    ans.setIsCorrect(false);
                    ans.setScore(BigDecimal.ZERO);
                }
                if (ans != null) attemptAnswerRepository.save(ans);
            } else if ("MULTIPLE".equals(q.getKind())) {
                Set<Long> correctSet = optionsByQ.getOrDefault(q.getId(), Collections.emptyList()).stream()
                        .filter(o -> Boolean.TRUE.equals(o.getIsCorrect()))
                        .map(QuestionOption::getId)
                        .collect(Collectors.toSet());

                Set<Long> studentSet = (ans != null && ans.getSelectedOptionIds() != null && !ans.getSelectedOptionIds().isBlank())
                        ? Arrays.stream(ans.getSelectedOptionIds().split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .map(Long::parseLong)
                        .collect(Collectors.toSet())
                        : Collections.emptySet();

                if (!correctSet.isEmpty() && correctSet.equals(studentSet)) {
                    ans.setIsCorrect(true);
                    BigDecimal qScore = q.getPoints().multiply(scale).setScale(2, RoundingMode.HALF_UP);
                    ans.setScore(qScore);
                    mcqScore = mcqScore.add(qScore);
                } else if (ans != null) {
                    ans.setIsCorrect(false);
                    ans.setScore(BigDecimal.ZERO);
                }
                if (ans != null) attemptAnswerRepository.save(ans);
            }
        }

        attempt.setMcqScore(mcqScore.setScale(2, RoundingMode.HALF_UP));

        if (hasEssay) {
            attempt.setGradingStatus("PENDING");
            attempt.setTotalScore(null);
        } else {
            attempt.setGradingStatus("GRADED");
            attempt.setTotalScore(mcqScore.setScale(2, RoundingMode.HALF_UP));
        }

        attempt = examAttemptRepository.save(attempt);

        realtimePublisher.publishStudentSubmitted(exam.getId(), toLobbyDto(attempt));
        return buildSubmitResponse(attempt, exam);
    }

    private SubmitExamResponse buildSubmitResponse(ExamAttempt attempt, Exam exam) {
        boolean isMcqOnly = !"ESSAY".equalsIgnoreCase(exam.getType());
        boolean showScore = Boolean.TRUE.equals(exam.getShowScoreImmediately()) && isMcqOnly;

        int totalQuestions = questionRepository.countByExamId(exam.getId());

        return SubmitExamResponse.builder()
                .attemptId(attempt.getId())
                .status(attempt.getStatus())
                .submittedAt(attempt.getSubmittedAt())
                .submitReason(attempt.getSubmitReason())
                .lookupCode(attempt.getLookupCode())
                .gradingStatus(attempt.getGradingStatus())
                .mcqScore(showScore ? attempt.getMcqScore() : null)
                .maxScore(showScore ? exam.getMaxScore() : null)
                .totalScore(showScore ? attempt.getTotalScore() : null)
                .totalQuestions(totalQuestions)
                .message(showScore
                        ? "Nộp bài thành công! Điểm của bạn: " + attempt.getTotalScore() + "/" + exam.getMaxScore()
                        : "Bài thi đã được nộp thành công! Điểm số sẽ được thông báo sau.")
                .build();
    }

    // --- R5.2: Device Unlock Request & Teacher Approval [AGENT-ADDED NEW-018] ---

    @Transactional
    public Map<String, Object> requestDeviceUnlock(String tokenOrCode, DeviceUnlockRequestDto req) {
        Exam exam = findExamByTokenOrCode(tokenOrCode);
        String code = req.getStudentCode() != null ? req.getStudentCode().trim().toUpperCase() : "";
        ExamAttempt attempt = examAttemptRepository.findByExamIdAndStudentCode(exam.getId(), code)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi của sinh viên " + code));

        String reason = req.getReason() != null && !req.getReason().isBlank()
                ? req.getReason().trim() : "Xin đổi thiết bị do sự cố kỹ thuật";

        realtimePublisher.publishDeviceAlert(exam.getId(), Map.of(
                "attemptId", attempt.getId(),
                "studentCode", attempt.getStudentCode(),
                "fullName", attempt.getFullName(),
                "alertType", "DEVICE_UNLOCK_REQUEST",
                "newDeviceId", req.getDeviceId() != null ? req.getDeviceId() : "",
                "reason", reason,
                "message", "SV " + attempt.getStudentCode() + " yêu cầu mở khoá thiết bị: " + reason,
                "serverTs", TimeUtil.formatIso(TimeUtil.now())
        ));

        return Map.of(
                "requested", true,
                "message", "Đã gửi yêu cầu đổi thiết bị tới giảng viên coi thi. Vui lòng chờ giảng viên bấm duyệt."
        );
    }

    @Transactional
    public LobbyStudentDto approveDeviceUnlock(Long examId, Long attemptId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));
        verifyOwnership(exam, teacherId);

        ExamAttempt attempt = examAttemptRepository.findByIdForUpdate(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));
        if (!attempt.getExamId().equals(examId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Lượt thi không thuộc bài thi này");
        }

        attempt.setDeviceId(null);
        attempt = examAttemptRepository.save(attempt);

        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("APPROVE_DEVICE_UNLOCK")
                .entity("EXAM_ATTEMPT")
                .entityId(attemptId)
                .detail("Giảng viên cho phép sinh viên " + attempt.getStudentCode() + " đổi thiết bị thi")
                .build());

        LobbyStudentDto dto = toLobbyDto(attempt);
        realtimePublisher.publishAttemptUpdated(examId, dto);
        return dto;
    }

    // --- Teacher Actions & Controls ---

    @Transactional
    public Exam startExam(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        if (!"PUBLISHED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể bắt đầu khi bài thi đang ở trạng thái PUBLISHED");
        }

        exam.setStatus("RUNNING");
        exam.setStartedAt(TimeUtil.now());
        exam.setCloseAt(exam.getStartedAt().plusMinutes(exam.getDurationMinutes()));
        exam = examRepository.save(exam);

        realtimePublisher.publishExamStarted(examId, exam.getStartedAt(), exam.getCloseAt());
        return exam;
    }

    public Exam endExam(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        if (!"RUNNING".equals(exam.getStatus()) && !"PUBLISHED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể kết thúc khi bài thi đang RUNNING hoặc PUBLISHED");
        }

        // R2.2: Release 6-digit joinCode when exam ends
        joinCodeService.releaseCode(JoinCodeService.KIND_EXAM, examId);

        // R4.4: Auto-submit each IN_PROGRESS attempt in its own REQUIRES_NEW transaction ordered by id ASC
        List<ExamAttempt> inProgress = examAttemptRepository.findByExamIdAndStatusOrderByIdAsc(examId, "IN_PROGRESS");
        TransactionTemplate requiresNewTx = new TransactionTemplate(transactionManager);
        requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        for (ExamAttempt a : inProgress) {
            try {
                Long aid = a.getId();
                requiresNewTx.executeWithoutResult(status -> {
                    ExamAttempt locked = examAttemptRepository.findByIdForUpdate(aid).orElse(null);
                    if (locked != null && "IN_PROGRESS".equals(locked.getStatus())) {
                        submitExamInternal(locked, "EXAM_ENDED", null);
                        realtimePublisher.sendForceSubmit(aid, "EXAM_ENDED");
                    }
                });
            } catch (Exception e) {
                log.error("Failed to auto-submit attempt {} on endExam: {}", a.getId(), e.getMessage());
            }
        }

        // Reject all HOLD attempts and finalize exam status
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        return tx.execute(status -> {
            Exam e = examRepository.findByIdAndDeletedAtIsNull(examId).orElseThrow();
            e.setStatus("ENDED");
            e.setEndedAt(TimeUtil.now());

            List<ExamAttempt> onHold = examAttemptRepository.findByExamIdAndStatusOrderByIdAsc(examId, "HOLD");
            for (ExamAttempt a : onHold) {
                a.setStatus("DENIED");
                examAttemptRepository.save(a);
                realtimePublisher.sendEntryDenied(a.getId());
            }

            if (!"ESSAY".equalsIgnoreCase(e.getType())) {
                e.setStatus("GRADING");
            }

            e = examRepository.save(e);
            realtimePublisher.publishExamEnded(examId);
            return e;
        });
    }

    @Transactional
    public void extendExam(Long examId, int minutes, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        if (!"RUNNING".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể gia hạn khi bài thi đang RUNNING");
        }

        if (exam.getCloseAt() != null) {
            exam.setCloseAt(exam.getCloseAt().plusMinutes(minutes));
            examRepository.save(exam);
        }

        List<ExamAttempt> inProgress = examAttemptRepository.findByExamIdAndStatusOrderByIdAsc(examId, "IN_PROGRESS");
        for (ExamAttempt a : inProgress) {
            a.setExtraMinutes((a.getExtraMinutes() != null ? a.getExtraMinutes() : 0) + minutes);
            if (a.getExpiresAt() != null) {
                a.setExpiresAt(a.getExpiresAt().plusMinutes(minutes));
            }
            examAttemptRepository.save(a);
            realtimePublisher.sendTimeExtended(a.getId(), minutes);
        }

        realtimePublisher.publishTimeSync(examId, exam.getCloseAt());
    }

    @Transactional(readOnly = true)
    public List<LobbyStudentDto> getLobby(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        List<ExamAttempt> attempts = examAttemptRepository.findByExamIdOrderByJoinedAtAsc(examId);
        return attempts.stream().map(this::toLobbyDto).toList();
    }

    @Transactional
    public LobbyStudentDto allowEntry(Long examId, Long attemptId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        ExamAttempt attempt = examAttemptRepository.findByIdForUpdate(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));

        if (!attempt.getExamId().equals(examId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Lượt thi không thuộc bài thi này");
        }

        if (!"HOLD".equals(attempt.getStatus()) && !"DENIED".equals(attempt.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể duyệt khi lượt thi ở trạng thái HOLD hoặc DENIED");
        }

        attempt.setGeoOverride(true);
        attempt.setStatus("JOINED");
        attempt = examAttemptRepository.save(attempt);

        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("OVERRIDE_EXAM_GEO")
                .entity("EXAM_ATTEMPT")
                .entityId(attemptId)
                .detail("Giảng viên cho phép sinh viên " + attempt.getStudentCode() + " vào thi dù vị trí/thiết bị cần xác nhận")
                .build());

        realtimePublisher.publishStudentJoined(examId, toLobbyDto(attempt));
        realtimePublisher.sendEntryApproved(attemptId);

        return toLobbyDto(attempt);
    }

    @Transactional
    public List<LobbyStudentDto> allowAllHoldEntries(Long examId, String reason, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        List<ExamAttempt> holdAttempts = examAttemptRepository.findByExamIdAndStatusOrderByIdAsc(examId, "HOLD");
        List<LobbyStudentDto> approved = new ArrayList<>();
        String detailReason = (reason != null && !reason.isBlank())
                ? reason.trim()
                : "Giảng viên duyệt nhanh tất cả thí sinh đang chờ (HOLD) vào phòng thi";

        for (ExamAttempt attempt : holdAttempts) {
            attempt.setGeoOverride(true);
            attempt.setStatus("JOINED");
            attempt = examAttemptRepository.save(attempt);

            LobbyStudentDto dto = toLobbyDto(attempt);
            realtimePublisher.publishStudentJoined(examId, dto);
            realtimePublisher.sendEntryApproved(attempt.getId());
            approved.add(dto);
        }

        if (!approved.isEmpty()) {
            auditLogRepository.save(AuditLog.builder()
                    .actorId(teacherId)
                    .action("BATCH_ALLOW_HOLD_EXAM_ENTRIES")
                    .entity("EXAM")
                    .entityId(examId)
                    .detail("Duyệt hàng loạt " + approved.size() + " thí sinh HOLD vào phòng thi: " + detailReason)
                    .build());
        }

        return approved;
    }

    @Transactional
    public LobbyStudentDto denyEntry(Long examId, Long attemptId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        ExamAttempt attempt = examAttemptRepository.findByIdForUpdate(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));

        if (!attempt.getExamId().equals(examId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Lượt thi không thuộc bài thi này");
        }

        if (!"HOLD".equals(attempt.getStatus()) && !"JOINED".equals(attempt.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể từ chối khi lượt thi ở trạng thái HOLD hoặc JOINED");
        }

        attempt.setStatus("DENIED");
        attempt = examAttemptRepository.save(attempt);

        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("DENY_EXAM_ENTRY")
                .entity("EXAM_ATTEMPT")
                .entityId(attemptId)
                .detail("Giảng viên từ chối cho sinh viên " + attempt.getStudentCode() + " vào thi")
                .build());

        realtimePublisher.publishStudentDenied(examId, toLobbyDto(attempt));
        realtimePublisher.sendEntryDenied(attemptId);

        return toLobbyDto(attempt);
    }

    // --- Public Results Lookup ---

    @Transactional(readOnly = true)
    public PublicResultResponse getPublicResult(String studentCode, String lookupCode, String clientIp) {
        if (clientIp != null) {
            rateLimitService.checkResultLookupAllowed(clientIp);
        }
        if (studentCode == null || studentCode.isBlank() || lookupCode == null || lookupCode.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Bắt buộc nhập Mã sinh viên và Mã biên nhận");
        }

        String cleanCode = studentCode.trim().toUpperCase();
        String cleanLookup = lookupCode.trim().toUpperCase();

        Optional<ExamAttempt> attemptOpt = examAttemptRepository.findByStudentCodeAndLookupCode(cleanCode, cleanLookup);
        if (attemptOpt.isEmpty()) {
            if (clientIp != null) rateLimitService.recordFailure(clientIp, cleanLookup);
            throw new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy kết quả bài thi phù hợp");
        }
        if (clientIp != null) rateLimitService.recordSuccess(clientIp);

        ExamAttempt attempt = attemptOpt.get();
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(attempt.getExamId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        CourseSection cs = courseSectionRepository.findById(exam.getCourseSectionId()).orElse(null);
        String courseName = "Môn học";
        if (cs != null) {
            Subject s = subjectRepository.findById(cs.getSubjectId()).orElse(null);
            if (s != null) courseName = s.getName();
        }

        boolean released = Boolean.TRUE.equals(exam.getResultsReleased());

        return PublicResultResponse.builder()
                .studentCode(attempt.getStudentCode())
                .fullName(attempt.getFullName())
                .examTitle(exam.getTitle())
                .courseName(courseName)
                .mcqScore(released ? attempt.getMcqScore() : null)
                .essayScore(released ? attempt.getEssayScore() : null)
                .totalScore(released ? attempt.getTotalScore() : null)
                .gradingStatus(attempt.getGradingStatus())
                .submittedAt(attempt.getSubmittedAt())
                .resultsReleased(released)
                .build();
    }

    @Transactional(readOnly = true)
    public PublicResultResponse getPublicResult(String studentCode, String lookupCode) {
        return getPublicResult(studentCode, lookupCode, null);
    }

    // --- Helpers & Mappers ---

    private Exam findExamByTokenOrCode(String tokenOrCode) {
        if (tokenOrCode == null || tokenOrCode.isBlank()) {
            throw new AppException(ErrorCode.NOT_FOUND, "Mã bài thi không hợp lệ");
        }
        String clean = tokenOrCode.trim();

        Optional<Exam> examOpt = examRepository.findByJoinTokenAndDeletedAtIsNull(clean);
        if (examOpt.isPresent()) return examOpt.get();

        if (clean.length() == 6) {
            examOpt = examRepository.findByJoinCodeAndDeletedAtIsNull(clean);
            if (examOpt.isPresent()) return examOpt.get();
        }

        throw new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi với mã: " + clean);
    }

    private void verifyOwnership(Exam exam, Long teacherId) {
        if (!exam.getCreatedBy().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền quản lý bài thi của giảng viên khác");
        }
    }

    public AttemptInfoDto toInfoDto(ExamAttempt attempt, Exam exam, boolean includeQuestions) {
        List<StudentQuestionDto> questions = null;

        if (includeQuestions && "IN_PROGRESS".equals(attempt.getStatus())) {
            List<AttemptQuestion> aqList = attemptQuestionRepository.findByIdAttemptIdOrderByOrderNoAsc(attempt.getId());
            List<AttemptAnswer> answers = attemptAnswerRepository.findByAttemptId(attempt.getId());
            Map<Long, AttemptAnswer> answerMap = answers.stream()
                    .collect(Collectors.toMap(AttemptAnswer::getQuestionId, a -> a, (a, b) -> a));

            List<Long> qIds = aqList.stream().map(aq -> aq.getId().getQuestionId()).toList();
            Map<Long, Question> questionMap = questionRepository.findAllById(qIds).stream()
                    .collect(Collectors.toMap(Question::getId, q -> q));

            List<QuestionOption> allOptions = questionOptionRepository.findByExamId(exam.getId());
            Map<Long, QuestionOption> optionMap = allOptions.stream()
                    .collect(Collectors.toMap(QuestionOption::getId, o -> o));

            questions = new ArrayList<>();

            for (AttemptQuestion aq : aqList) {
                Question q = questionMap.get(aq.getId().getQuestionId());
                if (q == null) continue;

                List<StudentQuestionOptionDto> optionDtos = new ArrayList<>();
                if (aq.getOptionOrder() != null && !aq.getOptionOrder().isBlank()) {
                    String[] optIds = aq.getOptionOrder().split(",");
                    for (String oidStr : optIds) {
                        try {
                            Long oid = Long.parseLong(oidStr.trim());
                            QuestionOption opt = optionMap.get(oid);
                            if (opt != null) {
                                optionDtos.add(StudentQuestionOptionDto.builder()
                                        .id(opt.getId())
                                        .content(opt.getContent())
                                        .build());
                            }
                        } catch (NumberFormatException ignored) {}
                    }
                }

                AttemptAnswer ans = answerMap.get(q.getId());
                List<Long> selectedIds = null;
                String essayText = null;

                if (ans != null) {
                    if (ans.getSelectedOptionIds() != null && !ans.getSelectedOptionIds().isBlank()) {
                        selectedIds = Arrays.stream(ans.getSelectedOptionIds().split(","))
                                .map(String::trim)
                                .filter(s -> !s.isEmpty())
                                .map(Long::parseLong)
                                .toList();
                    }
                    essayText = ans.getEssayText();
                }

                questions.add(StudentQuestionDto.builder()
                        .id(q.getId())
                        .orderNo(aq.getOrderNo())
                        .kind(q.getKind())
                        .content(q.getContent())
                        .points(q.getPoints())
                        .options(optionDtos)
                        .selectedOptionIds(selectedIds)
                        .essayText(essayText)
                        .build());
            }
        }

        int totalQuestions = questionRepository.countByExamId(exam.getId());

        return AttemptInfoDto.builder()
                .id(attempt.getId())
                .examId(exam.getId())
                .studentCode(attempt.getStudentCode())
                .fullName(attempt.getFullName())
                .status(attempt.getStatus())
                .lookupCode(attempt.getLookupCode())
                .geoFlag(attempt.getGeoFlag())
                .distanceM(attempt.getDistanceM())
                .deviceClass(attempt.getDeviceClass())
                .faceStatus(attempt.getFaceStatus())
                .roomLabel(exam.getRoomLabel())
                .desktopPolicy(exam.getDesktopPolicy())
                .faceEnabled(appProperties.getFace().isEnabled())
                .faceRecheckCount(exam.getFaceRecheckCount())
                .joinedAt(attempt.getJoinedAt())
                .startedAt(attempt.getStartedAt())
                .expiresAt(attempt.getExpiresAt())
                .submittedAt(attempt.getSubmittedAt())
                .extraMinutes(attempt.getExtraMinutes())
                .answeredCount(attempt.getAnsweredCount())
                .totalQuestions(totalQuestions)
                .examTitle(exam.getTitle())
                .examType(exam.getType())
                .durationMinutes(exam.getDurationMinutes())
                .requireFullscreen(exam.getRequireFullscreen())
                .rules(exam.getDescription())
                .serverNow(TimeUtil.now())
                .questions(questions)
                .build();
    }

    public LobbyStudentDto toLobbyDto(ExamAttempt a) {
        return LobbyStudentDto.builder()
                .attemptId(a.getId())
                .studentId(a.getStudentId())
                .studentCode(a.getStudentCode())
                .fullName(a.getFullName())
                .status(a.getStatus())
                .geoFlag(a.getGeoFlag())
                .deviceClass(a.getDeviceClass())
                .faceStatus(a.getFaceStatus())
                .distanceM(a.getDistanceM())
                .accuracyM(a.getAccuracyM())
                .joinedAt(a.getJoinedAt())
                .online(a.getOnline())
                .deviceId(a.getDeviceId())
                .answeredCount(a.getAnsweredCount())
                .violationCount(a.getViolationCount())
                .totalScore(a.getTotalScore())
                .gradingStatus(a.getGradingStatus())
                .build();
    }

    private String generateRawToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    private String generateLookupCode() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder(8);
        for (int i = 0; i < 8; i++) {
            sb.append(chars.charAt(secureRandom.nextInt(chars.length())));
        }
        return sb.toString();
    }
}
