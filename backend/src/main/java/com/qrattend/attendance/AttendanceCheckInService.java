package com.qrattend.attendance;

import com.qrattend.attendance.GeoService.LocationEvaluation;
import com.qrattend.attendance.dto.PublicAttendanceDtos.CheckInRequest;
import com.qrattend.attendance.dto.PublicAttendanceDtos.CheckInResponse;
import com.qrattend.attendance.dto.PublicAttendanceDtos.PublicSessionInfoResponse;
import com.qrattend.catalog.*;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.NameNormalizer;
import com.qrattend.common.TimeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceCheckInService {

    /** Cờ: cùng MSSV điểm danh lại trong buổi bằng thiết bị khác thiết bị đã ghi (R1.4b, A32). */
    static final String FLAG_DEVICE_CONFLICT = "DEVICE_CONFLICT";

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

    @Transactional(readOnly = true)
    public PublicSessionInfoResponse getPublicSessionInfo(String qrToken) {
        AttendanceSession session = attendanceSessionRepository.findByQrTokenAndDeletedAtIsNull(qrToken)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh với mã QR này"));

        CourseSection cs = courseSectionRepository.findById(session.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy thông tin môn học"));

        Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
        ClassGroup cg = classGroupRepository.findById(cs.getClassId()).orElse(null);

        return PublicSessionInfoResponse.builder()
                .courseName(subject != null ? subject.getName() : "Môn học")
                .className(cg != null ? cg.getName() : "Lớp")
                .sessionNo(session.getSessionNo())
                .title(session.getTitle())
                .status(session.getStatus())
                .geoRequired(session.getGeoRequired())
                .geoRadiusM(session.getGeoRadiusM())
                .serverNow(TimeUtil.now())
                .build();
    }

    /**
     * {@code noRollbackFor = AppException}: nhánh {@code DEVICE_MISMATCH} (409) phải GHI cờ {@code DEVICE_CONFLICT}
     * vào bản ghi cũ rồi mới ném lỗi — nếu không transaction sẽ rollback mất cờ. Mọi {@link AppException} khác
     * trong hàm này đều được ném TRƯỚC khi có thao tác ghi nào, nên không bị ảnh hưởng.
     */
    @Transactional(noRollbackFor = AppException.class)
    public CheckInResponse checkIn(
            String qrToken,
            CheckInRequest request,
            String ipAddress,
            String userAgent
    ) {
        AttendanceSession session = attendanceSessionRepository.findByQrTokenAndDeletedAtIsNull(qrToken)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh với mã QR này"));

        if (!"OPEN".equals(session.getStatus())) {
            throw new AppException(ErrorCode.SESSION_CLOSED, "Buổi điểm danh đã đóng");
        }

        CourseSection cs = courseSectionRepository.findById(session.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần"));

        String studentCode = request.getStudentCode().trim().toUpperCase();

        // 1. B1 (docs/02 §7.1): MSSV + họ tên phải khớp danh sách lớp. Mọi nguyên nhân sai (MSSV không tồn tại,
        //    không thuộc lớp, sai họ tên) → CÙNG một lỗi chung, không tạo bản ghi, không lộ trường nào sai.
        //    Không có sinh viên vãng lai.
        Student student = studentRepository.findByStudentCodeIgnoreCase(studentCode)
                .filter(s -> classStudentRepository.existsByIdClassIdAndIdStudentId(cs.getClassId(), s.getId()))
                .filter(s -> NameNormalizer.matches(request.getFullName(), s.getFullName()))
                .orElseThrow(() -> new AppException(ErrorCode.IDENTITY_MISMATCH));
        Long studentId = student.getId();
        String fullName = student.getFullName();

        // 2. B3 trong buổi (R1.4b, A32): cùng MSSV mà bản ghi đã có deviceId KHÁC → 409 + cờ + cảnh báo GV,
        //    KHÔNG đổi trạng thái. Thứ tự server: B1 → thiết bị → GPS (docs/04 §10.2).
        String deviceId = normalizeDeviceId(request.getDeviceId());
        Optional<AttendanceRecord> existingOpt = attendanceRecordRepository
                .findBySessionIdAndStudentCodeIgnoreCase(session.getId(), studentCode);
        if (existingOpt.isPresent() && deviceId != null) {
            AttendanceRecord existing = existingOpt.get();
            String recordedDevice = normalizeDeviceId(existing.getDeviceId());
            if (recordedDevice != null && !recordedDevice.equals(deviceId)) {
                throw rejectDeviceConflict(session, existing);
            }
        }

        // 3. Evaluate Geofence
        LocationEvaluation eval;
        if (Boolean.TRUE.equals(session.getGeoRequired())) {
            eval = geoService.evaluate(
                    session.getGeoLat(),
                    session.getGeoLng(),
                    session.getGeoRadiusM(),
                    session.getGeoMaxAccuracyM(),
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

        // 4. Determine status according to business rules
        LocalDateTime now = TimeUtil.now();
        String recordStatus;
        List<String> flagList = new ArrayList<>();

        switch (eval.getStatus()) {
            case OK -> {
                if (session.getLateAfter() != null && now.isAfter(session.getLateAfter())) {
                    recordStatus = "LATE";
                } else {
                    recordStatus = "PRESENT";
                }
            }
            case OUT_OF_RANGE_NEAR -> {
                // R1.6: vùng đệm r < d ≤ 2r → ô trống, GV quyết định (không tự phạt)
                recordStatus = "PENDING";
                flagList.add(GeoService.FLAG_OUT_OF_RANGE_NEAR);
            }
            case OUT_OF_RANGE -> {
                // d > 2r
                recordStatus = "UNEXCUSED";
                flagList.add(GeoService.FLAG_OUT_OF_RANGE);
            }
            case MISSING -> {
                recordStatus = "PENDING";
                flagList.add(GeoService.FLAG_NO_GPS);
            }
            case INACCURATE -> {
                recordStatus = "PENDING";
                flagList.add(GeoService.FLAG_LOW_ACCURACY);
            }
            default -> recordStatus = "PRESENT";
        }

        // 5. Device duplication check (một thiết bị – nhiều MSSV)
        if (deviceId != null
                && attendanceRecordRepository.existsOtherStudentWithSameDevice(session.getId(), deviceId, studentCode)) {
            flagList.add("DEVICE_DUP");
        }

        // 6. Existing record check (Upgrade / re-attendance)
        AttendanceRecord record;
        if (existingOpt.isPresent()) {
            record = existingOpt.get();

            // Do not overwrite manual modifications by teacher
            if ("MANUAL".equals(record.getSource())) {
                return buildResponse(record, eval);
            }

            // Already checked in as PRESENT or LATE
            if ("PRESENT".equals(record.getStatus()) || "LATE".equals(record.getStatus())) {
                return buildResponse(record, eval);
            }

            // Nâng cấp khi điểm danh lại (buổi còn OPEN), KHÔNG BAO GIỜ hạ cấp:
            //  (a) lần này OK → PRESENT/LATE (kể cả từ PENDING / UNEXCUSED);
            //  (b) R1.6 [A41]: bản ghi đang UNEXCUSED (ngoài 2r) mà nay đo được ở vùng đệm r < d ≤ 2r → PENDING cho GV quyết.
            //  MISSING / INACCURATE không nâng cấp (tránh tắt GPS để thoát "vắng").
            boolean upgrade = eval.getStatus() == GeoService.LocationStatus.OK
                    || (eval.getStatus() == GeoService.LocationStatus.OUT_OF_RANGE_NEAR
                    && "UNEXCUSED".equals(record.getStatus()));
            if (upgrade) {
                record.setStatus(recordStatus);
                // R1.4a: cờ CỘNG DỒN — trước đây setFlags(flagsStr) ghi đè làm mất NO_GPS/LOW_ACCURACY/DEVICE_CONFLICT cũ
                record.setFlags(RecordFlags.merge(record.getFlags(), flagList));
                record.setCheckedInAt(now);
                record.setLat(request.getLat());
                record.setLng(request.getLng());
                record.setAccuracyM(request.getAccuracyM());
                record.setDistanceM(eval.getDistanceM());
                if (deviceId != null) { // không bao giờ xoá thiết bị đã ghi bằng null
                    record.setDeviceId(deviceId);
                }
                record.setIpAddress(ipAddress);
                record.setUserAgent(userAgent);
                record = attendanceRecordRepository.save(record);

                realtimePublisher.publishRecordUpdated(session.getId(), record);
                realtimePublisher.publishCounters(session.getId(), sessionService.populateCounters(session));
            }

            return buildResponse(record, eval);
        }

        // Create new record
        record = AttendanceRecord.builder()
                .sessionId(session.getId())
                .studentId(studentId)
                .studentCode(studentCode)
                .fullName(fullName)
                .status(recordStatus)
                .source("QR")
                .isGuest(false)
                .checkedInAt(now)
                .deviceId(deviceId)
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .lat(request.getLat())
                .lng(request.getLng())
                .accuracyM(request.getAccuracyM())
                .distanceM(eval.getDistanceM())
                .flags(RecordFlags.merge(null, flagList))
                .build();

        record = attendanceRecordRepository.save(record);

        realtimePublisher.publishRecordCreated(session.getId(), record);
        realtimePublisher.publishCounters(session.getId(), sessionService.populateCounters(session));

        return buildResponse(record, eval);
    }

    /**
     * Ghi cờ {@code DEVICE_CONFLICT} vào bản ghi CŨ (không đổi {@code status}), đẩy realtime cho GV, rồi trả lỗi
     * 409 {@code DEVICE_MISMATCH}. Cảnh báo chỉ phát lần đầu có cờ (tránh dội toast khi SV bấm gửi liên tục);
     * các lần sau cờ đã có sẵn trên bảng live. [ASSUMPTION] — R2.4 sẽ có rate limit thật.
     */
    private AppException rejectDeviceConflict(AttendanceSession session, AttendanceRecord existing) {
        if (!RecordFlags.contains(existing.getFlags(), FLAG_DEVICE_CONFLICT)) {
            existing.setFlags(RecordFlags.merge(existing.getFlags(), List.of(FLAG_DEVICE_CONFLICT)));
            AttendanceRecord saved = attendanceRecordRepository.save(existing);
            realtimePublisher.publishRecordUpdated(session.getId(), saved);
            realtimePublisher.publishDeviceAlert(
                    session.getId(),
                    saved.getStudentCode(),
                    saved.getFullName(),
                    FLAG_DEVICE_CONFLICT,
                    "MSSV " + saved.getStudentCode() + " vừa điểm danh lại từ một thiết bị khác với lần trước trong buổi này");
        }
        return new AppException(
                ErrorCode.DEVICE_MISMATCH,
                HttpStatus.CONFLICT, // điểm danh: 409 (A32); luồng thi vẫn dùng 403 mặc định của ErrorCode
                "MSSV này đã điểm danh bằng một thiết bị khác trong buổi học. "
                        + "Nếu là bạn, hãy báo giảng viên để xác nhận trực tiếp.",
                Map.of("reason", FLAG_DEVICE_CONFLICT));
    }

    /** trim; rỗng → null (client không gửi/không lưu được deviceId thì coi như không có tín hiệu thiết bị). */
    private static String normalizeDeviceId(String raw) {
        if (raw == null) {
            return null;
        }
        String t = raw.trim();
        return t.isEmpty() ? null : t;
    }

    private CheckInResponse buildResponse(AttendanceRecord record, LocationEvaluation eval) {
        return CheckInResponse.builder()
                .status(record.getStatus())
                .checkedInAt(record.getCheckedInAt())
                .studentCode(record.getStudentCode())
                .fullName(record.getFullName())
                .locationStatus(eval.getStatus().name())
                .distanceM(record.getDistanceM())
                .warning(eval.getWarning())
                .build();
    }
}
