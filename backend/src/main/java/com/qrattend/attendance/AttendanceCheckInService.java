package com.qrattend.attendance;

import com.qrattend.attendance.GeoService.LocationEvaluation;
import com.qrattend.attendance.dto.PublicAttendanceDtos.CheckInRequest;
import com.qrattend.attendance.dto.PublicAttendanceDtos.CheckInResponse;
import com.qrattend.attendance.dto.PublicAttendanceDtos.PublicSessionInfoResponse;
import com.qrattend.catalog.*;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.TimeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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

    @Transactional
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

        // 1. Chỉ sinh viên có tên trong danh sách lớp mới được điểm danh (không có sinh viên vãng lai)
        Student student = studentRepository.findByStudentCodeIgnoreCase(studentCode)
                .filter(s -> classStudentRepository.existsByIdClassIdAndIdStudentId(cs.getClassId(), s.getId()))
                .orElseThrow(() -> new AppException(ErrorCode.FORBIDDEN,
                        "Sinh viên " + studentCode + " không nằm trong danh sách lớp học phần này"));
        Long studentId = student.getId();
        String fullName = student.getFullName();

        // 2. Evaluate Geofence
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

        // 3. Determine status according to business rules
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
            case OUT_OF_RANGE -> {
                recordStatus = "UNEXCUSED";
                flagList.add("OUT_OF_RANGE");
            }
            case MISSING -> {
                recordStatus = "PENDING";
                flagList.add("NO_GPS");
            }
            case INACCURATE -> {
                recordStatus = "PENDING";
                flagList.add("LOW_ACCURACY");
            }
            default -> recordStatus = "PRESENT";
        }

        // 4. Device duplication check
        if (request.getDeviceId() != null && !request.getDeviceId().isBlank()) {
            if (attendanceRecordRepository.existsOtherStudentWithSameDevice(session.getId(), request.getDeviceId().trim(), studentCode)) {
                flagList.add("DEVICE_DUP");
            }
        }

        String flagsStr = flagList.isEmpty() ? null : String.join(",", flagList);

        // 5. Existing record check (Upgrade / re-attendance)
        Optional<AttendanceRecord> existingOpt = attendanceRecordRepository
                .findBySessionIdAndStudentCodeIgnoreCase(session.getId(), studentCode);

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

            // If existing is PENDING or OUT_OF_RANGE, and new is OK -> UPGRADE!
            if (eval.getStatus() == GeoService.LocationStatus.OK) {
                record.setStatus(recordStatus);
                record.setFlags(flagsStr);
                record.setCheckedInAt(now);
                record.setLat(request.getLat());
                record.setLng(request.getLng());
                record.setAccuracyM(request.getAccuracyM());
                record.setDistanceM(eval.getDistanceM());
                record.setDeviceId(request.getDeviceId());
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
                .deviceId(request.getDeviceId() != null ? request.getDeviceId().trim() : null)
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .lat(request.getLat())
                .lng(request.getLng())
                .accuracyM(request.getAccuracyM())
                .distanceM(eval.getDistanceM())
                .flags(flagsStr)
                .build();

        record = attendanceRecordRepository.save(record);

        realtimePublisher.publishRecordCreated(session.getId(), record);
        realtimePublisher.publishCounters(session.getId(), sessionService.populateCounters(session));

        return buildResponse(record, eval);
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
