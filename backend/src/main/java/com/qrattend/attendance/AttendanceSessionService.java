package com.qrattend.attendance;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.qrattend.attendance.dto.*;
import com.qrattend.attendance.dto.PublicAttendanceDtos.SessionQrResponse;
import com.qrattend.catalog.*;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.TimeUtil;
import com.qrattend.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.security.SecureRandom;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceSessionService {

    private final AttendanceSessionRepository attendanceSessionRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final SubjectRepository subjectRepository;
    private final ClassGroupRepository classGroupRepository;
    private final ClassStudentRepository classStudentRepository;
    private final StudentRepository studentRepository;
    private final AuditLogRepository auditLogRepository;
    private final AttendanceRealtimePublisher realtimePublisher;
    private final AppProperties appProperties;
    private final com.qrattend.activity.ActivityLogService activityLogService;
    private final com.qrattend.user.UserRepository userRepository;

    private final SecureRandom secureRandom = new SecureRandom();

    private void logTeacherAction(Long teacherId, String action, String entityType, Long entityId, String detail) {
        String username = userRepository.findById(teacherId)
                .map(com.qrattend.user.User::getUsername)
                .orElse("teacher_" + teacherId);
        activityLogService.record(teacherId, username, "TEACHER", action, entityType, entityId, detail);
    }

    /**
     * Danh sách buổi điểm danh. courseSectionId = null -> tất cả buổi thuộc các lớp học phần của giảng viên.
     */
    @Transactional(readOnly = true)
    public List<AttendanceSessionDto> getSessions(Long courseSectionId, String status, Long teacherId) {
        List<AttendanceSession> list;
        if (courseSectionId != null) {
            CourseSection cs = courseSectionRepository.findById(courseSectionId)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần có ID: " + courseSectionId));

            if (!cs.getTeacherId().equals(teacherId)) {
                throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền xem các buổi điểm danh của lớp học phần này");
            }
            list = attendanceSessionRepository.findByCourseSectionIdAndStatus(courseSectionId, status);
        } else {
            List<Long> csIds = courseSectionRepository.findByTeacherIdOrderByCreatedAtDesc(teacherId).stream()
                    .map(CourseSection::getId)
                    .toList();
            if (csIds.isEmpty()) {
                return List.of();
            }
            list = attendanceSessionRepository.findByCourseSectionIdsAndStatus(csIds, status);
        }
        return list.stream()
                .map(this::populateCounters)
                .toList();
    }

    @Transactional(readOnly = true)
    public AttendanceSessionDto getSession(Long id, Long teacherId) {
        AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh có ID: " + id));

        CourseSection cs = courseSectionRepository.findById(session.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần liên kết"));

        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền truy cập buổi điểm danh này");
        }

        return populateCounters(session);
    }

    @Transactional
    public AttendanceSessionDto createSession(CreateSessionRequest request, Long teacherId) {
        CourseSection cs = courseSectionRepository.findById(request.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần có ID: " + request.getCourseSectionId()));

        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền tạo buổi điểm danh cho lớp học phần này");
        }

        int sessionNo;
        if (request.getSessionNo() != null && request.getSessionNo() > 0) {
            sessionNo = request.getSessionNo();
        } else {
            sessionNo = attendanceSessionRepository.findMaxSessionNo(cs.getId()) + 1;
        }

        if (cs.getTotalSessions() != null && sessionNo > cs.getTotalSessions()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Buổi số " + sessionNo + " vượt quá tổng số buổi của lớp học phần (" + cs.getTotalSessions() + " buổi)");
        }

        Optional<AttendanceSession> existingOpt = attendanceSessionRepository.findByCourseSectionIdAndSessionNo(cs.getId(), sessionNo);
        if (existingOpt.isPresent()) {
            AttendanceSession existing = existingOpt.get();
            if (existing.getDeletedAt() == null) {
                throw new AppException(ErrorCode.CONFLICT, "Buổi số " + sessionNo + " của lớp học phần này đã tồn tại");
            } else {
                // If soft-deleted, purge old records and old session to free up unique constraint
                attendanceRecordRepository.deleteBySessionId(existing.getId());
                attendanceSessionRepository.delete(existing);
                attendanceSessionRepository.flush();
            }
        }

        AttendanceSession session = AttendanceSession.builder()
                .courseSectionId(cs.getId())
                .sessionNo(sessionNo)
                .title(request.getTitle() != null ? request.getTitle().trim() : ("Buổi " + sessionNo))
                .status("DRAFT")
                .lateAfter(request.getLateAfter())
                .geoRequired(request.getGeoRequired() != null ? request.getGeoRequired() : true)
                // Vị trí KHÔNG lấy từ lớp học phần: mỗi buổi phòng học có thể khác nhau,
                // giảng viên tự đặt vị trí (GPS) của từng buổi trong "Vào phòng" trước khi mở QR.
                .geoLat(request.getGeoLat())
                .geoLng(request.getGeoLng())
                .geoRadiusM(request.getGeoRadiusM() != null ? request.getGeoRadiusM() : appProperties.getAttendance().getGeo().getDefaultRadiusM())
                .geoMaxAccuracyM(request.getGeoMaxAccuracyM() != null ? request.getGeoMaxAccuracyM() : 30)
                .createdBy(teacherId)
                .build();

        session = attendanceSessionRepository.save(session);
        logTeacherAction(teacherId, "CREATE_SESSION", "ATTENDANCE_SESSION", session.getId(),
                "Tạo buổi điểm danh số " + session.getSessionNo() + " (" + session.getTitle() + ")");
        return populateCounters(session);
    }

    @Transactional
    public AttendanceSessionDto openSession(Long id, OpenSessionRequest request, Long teacherId) {
        AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh có ID: " + id));

        verifyOwnership(session, teacherId);

        if (!"DRAFT".equals(session.getStatus()) && !"REVIEW".equals(session.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể mở điểm danh khi buổi ở trạng thái DRAFT hoặc REVIEW");
        }

        if (request != null) {
            if (request.getGeoRadiusM() != null) session.setGeoRadiusM(request.getGeoRadiusM());
            if (request.getGeoLat() != null) session.setGeoLat(request.getGeoLat());
            if (request.getGeoLng() != null) session.setGeoLng(request.getGeoLng());
        }

        if (Boolean.TRUE.equals(session.getGeoRequired()) && (session.getGeoLat() == null || session.getGeoLng() == null)) {
            throw new AppException(ErrorCode.STATE_INVALID,
                    "Buổi điểm danh yêu cầu vị trí nhưng chưa đặt vị trí cho buổi này. Hãy vào phòng và bấm \"Vị trí\" để lấy GPS trước khi mở QR");
        }

        // Generate static qrToken if not yet set
        if (session.getQrToken() == null) {
            session.setQrToken(generateSecureHex(16));
        }

        // Generate 6-digit joinCode unique among all currently OPEN sessions
        if (session.getJoinCode() == null || !"OPEN".equals(session.getStatus())) {
            session.setJoinCode(generateUniqueJoinCode());
        }

        session.setStatus("OPEN");
        session.setOpenedAt(TimeUtil.now());
        session = attendanceSessionRepository.save(session);

        logTeacherAction(teacherId, "OPEN_SESSION", "ATTENDANCE_SESSION", session.getId(),
                "Mở điểm danh buổi số " + session.getSessionNo() + " (Mã tham gia: " + session.getJoinCode() + ")");

        realtimePublisher.publishSessionState(session.getId(), session);
        AttendanceSessionDto dto = populateCounters(session);
        realtimePublisher.publishCounters(session.getId(), dto);

        return dto;
    }

    @Transactional
    public AttendanceSessionDto completeSession(Long id, Long teacherId) {
        AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh có ID: " + id));

        verifyOwnership(session, teacherId);

        if (!"OPEN".equals(session.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể bấm hoàn thành khi buổi đang ở trạng thái OPEN");
        }

        session.setStatus("REVIEW");
        session.setCompletedAt(TimeUtil.now());
        session = attendanceSessionRepository.save(session);

        // Auto create UNEXCUSED records for roster students who have not checked in
        CourseSection cs = courseSectionRepository.findById(session.getCourseSectionId()).orElse(null);
        if (cs != null) {
            List<Student> roster = studentRepository.findByClassId(cs.getClassId());
            for (Student student : roster) {
                if (!attendanceRecordRepository.existsBySessionIdAndStudentCodeIgnoreCase(session.getId(), student.getStudentCode())) {
                    AttendanceRecord autoAbsent = AttendanceRecord.builder()
                            .sessionId(session.getId())
                            .studentId(student.getId())
                            .studentCode(student.getStudentCode().toUpperCase())
                            .fullName(student.getFullName())
                            .status("UNEXCUSED")
                            .source("AUTO_ABSENT")
                            .isGuest(false)
                            .build();
                    attendanceRecordRepository.save(autoAbsent);
                }
            }
        }

        realtimePublisher.publishSessionState(session.getId(), session);
        AttendanceSessionDto dto = populateCounters(session);
        realtimePublisher.publishCounters(session.getId(), dto);

        logTeacherAction(teacherId, "COMPLETE_SESSION", "ATTENDANCE_SESSION", session.getId(),
                "Hoàn thành điểm danh buổi số " + session.getSessionNo());

        return dto;
    }

    @Transactional
    public AttendanceSessionDto reopenSession(Long id, Long teacherId) {
        AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh có ID: " + id));

        verifyOwnership(session, teacherId);

        if (!"REVIEW".equals(session.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể mở lại khi buổi đang ở trạng thái REVIEW");
        }

        // Delete AUTO_ABSENT records so students can scan QR again
        attendanceRecordRepository.deleteAutoAbsentRecords(session.getId());

        session.setStatus("OPEN");
        session = attendanceSessionRepository.save(session);

        realtimePublisher.publishSessionState(session.getId(), session);
        AttendanceSessionDto dto = populateCounters(session);
        realtimePublisher.publishCounters(session.getId(), dto);

        logTeacherAction(teacherId, "REOPEN_SESSION", "ATTENDANCE_SESSION", session.getId(),
                "Mở lại điểm danh buổi số " + session.getSessionNo());

        return dto;
    }

    @Transactional
    public AttendanceSessionDto finalizeSession(Long id, Long teacherId) {
        AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh có ID: " + id));

        verifyOwnership(session, teacherId);

        if (!"REVIEW".equals(session.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể chốt khi buổi đang ở trạng thái REVIEW");
        }

        // CRITICAL CHECK: Block if any records are still PENDING
        List<Long> pendingIds = attendanceRecordRepository.findPendingRecordIds(session.getId());
        if (!pendingIds.isEmpty()) {
            Map<String, Object> extra = Map.of("pendingRecordIds", pendingIds);
            throw new AppException(ErrorCode.STATE_INVALID,
                    "Vui lòng chọn trạng thái cho tất cả các ô trống (PENDING) trước khi chốt buổi", extra);
        }

        session.setStatus("FINALIZED");
        session.setFinalizedAt(TimeUtil.now());
        session = attendanceSessionRepository.save(session);

        realtimePublisher.publishSessionState(session.getId(), session);
        AttendanceSessionDto dto = populateCounters(session);
        realtimePublisher.publishCounters(session.getId(), dto);

        logTeacherAction(teacherId, "FINALIZE_SESSION", "ATTENDANCE_SESSION", session.getId(),
                "Chốt sổ điểm danh buổi số " + session.getSessionNo());

        return dto;
    }

    @Transactional
    public AttendanceSessionDto unlockSession(Long id, String reason, Long teacherId) {
        AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh có ID: " + id));

        verifyOwnership(session, teacherId);

        if (!"FINALIZED".equals(session.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể mở khoá khi buổi đã ở trạng thái FINALIZED");
        }

        if (reason == null || reason.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Bắt buộc nhập lý do khi mở khoá buổi điểm danh đã chốt");
        }

        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("UNLOCK_ATTENDANCE_SESSION")
                .entity("attendance_session")
                .entityId(id)
                .detail(reason.trim())
                .build());

        logTeacherAction(teacherId, "UNLOCK_SESSION", "ATTENDANCE_SESSION", session.getId(),
                "Mở khoá buổi điểm danh số " + session.getSessionNo() + ", lý do: " + reason.trim());

        session.setStatus("REVIEW");
        session = attendanceSessionRepository.save(session);

        realtimePublisher.publishSessionState(session.getId(), session);
        AttendanceSessionDto dto = populateCounters(session);
        realtimePublisher.publishCounters(session.getId(), dto);

        return dto;
    }

    @Transactional
    public void deleteSession(Long id, Long teacherId) {
        AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh có ID: " + id));

        verifyOwnership(session, teacherId);

        if ("FINALIZED".equals(session.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Không thể xoá buổi điểm danh đã chốt (FINALIZED)");
        }

        long recordCount = attendanceRecordRepository.countBySessionId(session.getId());
        if ("DRAFT".equals(session.getStatus()) || recordCount == 0) {
            attendanceRecordRepository.deleteBySessionId(session.getId());
            attendanceSessionRepository.delete(session);
        } else {
            session.setDeletedAt(TimeUtil.now());
            attendanceSessionRepository.save(session);
        }
    }

    @Transactional
    public AttendanceSessionDto updateLocation(Long id, UpdateSessionLocationRequest.LocationPayload request, Long teacherId) {
        AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh có ID: " + id));

        verifyOwnership(session, teacherId);

        if ("FINALIZED".equals(session.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Không thể sửa vị trí của buổi điểm danh đã chốt");
        }

        if (request.getGeoLat() == null || request.getGeoLng() == null) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Vui lòng nhập đủ vĩ độ và kinh độ của buổi điểm danh");
        }

        session.setGeoRadiusM(request.getGeoRadiusM());
        session.setGeoLat(request.getGeoLat());
        session.setGeoLng(request.getGeoLng());

        session = attendanceSessionRepository.save(session);
        logTeacherAction(teacherId, "UPDATE_SESSION_LOCATION", "ATTENDANCE_SESSION", session.getId(),
                "Đặt vị trí buổi điểm danh số " + session.getSessionNo() + " (R=" + session.getGeoRadiusM() + "m)");

        AttendanceSessionDto dto = populateCounters(session);
        realtimePublisher.publishSessionState(session.getId(), session);
        return dto;
    }

    @Transactional(readOnly = true)
    public SessionQrResponse getQrInfo(Long id, Long teacherId) {
        AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh có ID: " + id));

        verifyOwnership(session, teacherId);

        String baseUrl = appProperties.getEffectivePublicBaseUrl();
        String joinUrl = baseUrl + "/a/" + session.getQrToken();

        return SessionQrResponse.builder()
                .joinUrl(joinUrl)
                .joinCode(session.getJoinCode())
                .qrToken(session.getQrToken())
                .build();
    }

    public byte[] generateQrCodePng(String text, int width, int height) {
        try {
            QRCodeWriter qrCodeWriter = new QRCodeWriter();
            BitMatrix bitMatrix = qrCodeWriter.encode(text, BarcodeFormat.QR_CODE, width, height);
            ByteArrayOutputStream pngOutputStream = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", pngOutputStream);
            return pngOutputStream.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi sinh ảnh QR code: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể sinh mã QR: " + e.getMessage());
        }
    }

    // --- Records Management ---

    @Transactional(readOnly = true)
    public List<AttendanceRecordDto> getRecords(Long sessionId, String status, Long teacherId) {
        AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh có ID: " + sessionId));

        verifyOwnership(session, teacherId);

        List<AttendanceRecord> list = (status != null && !status.isBlank())
                ? attendanceRecordRepository.findBySessionIdAndStatusOrderByStudentCodeAsc(sessionId, status.trim().toUpperCase())
                : attendanceRecordRepository.findBySessionIdOrderByStudentCodeAsc(sessionId);

        return list.stream().map(AttendanceRecordDto::from).toList();
    }

    @Transactional
    public AttendanceRecordDto createRecord(Long sessionId, CreateRecordRequest request, Long teacherId) {
        AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh có ID: " + sessionId));

        verifyOwnership(session, teacherId);

        if ("FINALIZED".equals(session.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Không thể thêm bản ghi vào buổi điểm danh đã chốt");
        }

        String code = request.getStudentCode().trim().toUpperCase();
        if (attendanceRecordRepository.existsBySessionIdAndStudentCodeIgnoreCase(sessionId, code)) {
            throw new AppException(ErrorCode.CONFLICT, "Sinh viên " + code + " đã có bản ghi trong buổi điểm danh này");
        }

        // Không có sinh viên vãng lai: chỉ thêm tay được sinh viên thuộc danh sách lớp của lớp học phần
        CourseSection cs = courseSectionRepository.findById(session.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần của buổi điểm danh"));
        Student student = studentRepository.findByStudentCodeIgnoreCase(code)
                .filter(s -> classStudentRepository.existsByIdClassIdAndIdStudentId(cs.getClassId(), s.getId()))
                .orElseThrow(() -> new AppException(ErrorCode.VALIDATION_ERROR,
                        "Sinh viên " + code + " không nằm trong danh sách lớp của lớp học phần này"));
        Long studentId = student.getId();
        String name = (request.getFullName() != null && !request.getFullName().isBlank())
                ? request.getFullName().trim()
                : student.getFullName();

        AttendanceRecord record = AttendanceRecord.builder()
                .sessionId(sessionId)
                .studentId(studentId)
                .studentCode(code)
                .fullName(name)
                .status(request.getStatus().trim().toUpperCase())
                .source("MANUAL")
                .isGuest(false)
                .note(request.getNote())
                .updatedBy(teacherId)
                .build();

        record = attendanceRecordRepository.save(record);

        realtimePublisher.publishRecordCreated(sessionId, record);
        realtimePublisher.publishCounters(sessionId, populateCounters(session));

        return AttendanceRecordDto.from(record);
    }

    @Transactional
    public AttendanceRecordDto updateRecord(Long recordId, UpdateRecordRequest request, Long teacherId) {
        AttendanceRecord record = attendanceRecordRepository.findById(recordId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bản ghi điểm danh có ID: " + recordId));

        AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(record.getSessionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh liên kết"));

        verifyOwnership(session, teacherId);

        if ("FINALIZED".equals(session.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Không thể sửa bản ghi của buổi điểm danh đã chốt");
        }

        record.setStatus(request.getStatus().trim().toUpperCase());
        if (request.getFullName() != null && !request.getFullName().isBlank()) {
            record.setFullName(request.getFullName().trim());
        }
        if (request.getNote() != null) {
            record.setNote(request.getNote().trim());
        }
        record.setSource("MANUAL");
        record.setUpdatedBy(teacherId);

        record = attendanceRecordRepository.save(record);

        realtimePublisher.publishRecordUpdated(session.getId(), record);
        realtimePublisher.publishCounters(session.getId(), populateCounters(session));

        return AttendanceRecordDto.from(record);
    }

    @Transactional
    public void deleteRecord(Long recordId, Long teacherId) {
        AttendanceRecord record = attendanceRecordRepository.findById(recordId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bản ghi điểm danh có ID: " + recordId));

        AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(record.getSessionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh liên kết"));

        verifyOwnership(session, teacherId);

        if ("FINALIZED".equals(session.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Không thể xoá bản ghi của buổi điểm danh đã chốt");
        }

        attendanceRecordRepository.delete(record);

        realtimePublisher.publishRecordDeleted(session.getId(), recordId);
        realtimePublisher.publishCounters(session.getId(), populateCounters(session));
    }

    // --- Helpers ---

    private void verifyOwnership(AttendanceSession session, Long teacherId) {
        CourseSection cs = courseSectionRepository.findById(session.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần liên kết"));
        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền quản lý buổi điểm danh của giảng viên khác");
        }
    }

    public AttendanceSessionDto populateCounters(AttendanceSession s) {
        AttendanceSessionDto dto = AttendanceSessionDto.from(s);

        courseSectionRepository.findById(s.getCourseSectionId()).ifPresent(cs -> {
            dto.setTotalSessions(cs.getTotalSessions());
            dto.setTerm(cs.getTerm());
            dto.setSubjectId(cs.getSubjectId());
            dto.setClassId(cs.getClassId());
            subjectRepository.findById(cs.getSubjectId()).ifPresent(sub -> {
                dto.setSubjectCode(sub.getCode());
                dto.setSubjectName(sub.getName());
            });
            classGroupRepository.findById(cs.getClassId()).ifPresent(cg -> {
                dto.setClassCode(cg.getCode());
                dto.setClassName(cg.getName());
            });
        });

        dto.setPresentCount(attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "PRESENT"));
        dto.setLateCount(attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "LATE"));
        dto.setExcusedCount(attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "EXCUSED"));
        dto.setUnexcusedCount(attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "UNEXCUSED"));
        dto.setPendingCount(attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "PENDING"));
        dto.setTotalRecords(attendanceRecordRepository.countBySessionId(s.getId()));

        // Count out of range: chỉ cờ NGUYÊN `OUT_OF_RANGE` (d > 2r). Không dùng contains("OUT_OF_RANGE") vì nó còn trùng
        // tiền tố của OUT_OF_RANGE_NEAR (vùng đệm, đang PENDING chờ GV — đã đếm ở pendingCount).
        long outOfRange = attendanceRecordRepository.findBySessionIdOrderByStudentCodeAsc(s.getId()).stream()
                .filter(r -> RecordFlags.contains(r.getFlags(), GeoService.FLAG_OUT_OF_RANGE))
                .count();
        dto.setOutOfRangeCount(outOfRange);

        return dto;
    }

    private String generateSecureHex(int numBytes) {
        byte[] bytes = new byte[numBytes];
        secureRandom.nextBytes(bytes);
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    private String generateUniqueJoinCode() {
        for (int i = 0; i < 20; i++) {
            int code = 100000 + secureRandom.nextInt(900000);
            String codeStr = String.valueOf(code);
            if (!attendanceSessionRepository.existsByJoinCodeAndStatusAndDeletedAtIsNull(codeStr, "OPEN")) {
                return codeStr;
            }
        }
        return String.valueOf(100000 + secureRandom.nextInt(900000));
    }
}
