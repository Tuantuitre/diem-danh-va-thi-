package com.qrattend.face;

import com.qrattend.attempt.ExamAttempt;
import com.qrattend.attempt.ExamAttemptRepository;
import com.qrattend.attempt.ExamRealtimePublisher;
import com.qrattend.attendance.*;
import com.qrattend.catalog.*;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.TimeUtil;
import com.qrattend.config.AppProperties;
import com.qrattend.device.StudentDevice;
import com.qrattend.device.StudentDeviceRepository;
import com.qrattend.device.StudentDeviceService;
import com.qrattend.exam.Exam;
import com.qrattend.exam.ExamRepository;
import com.qrattend.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * R11.6 & R12 (B7, D7, D9) — API Quản lý Khuôn mặt, Thiết bị & Lịch sử Rà soát dành riêng cho Giảng viên phụ trách lớp học phần.
 * TUYỆT ĐỐI KHÔNG trả về ảnh, vector hay điểm tương đồng (score) trong bất kỳ response nào.
 * Khi lớp học phần thuộc lớp đã hoàn thành (COMPLETED), màn rà soát mở ở chế độ CHỈ ĐỌC (readOnly = true).
 */
@RestController
@RequestMapping("/api/v1/face")
@RequiredArgsConstructor
public class FaceController {

    private final FaceProfileRepository faceProfileRepository;
    private final FaceCheckRepository faceCheckRepository;
    private final FaceExemptionRepository faceExemptionRepository;
    private final FaceCryptoService faceCryptoService;
    private final FaceClient faceClient;
    private final StudentDeviceRepository studentDeviceRepository;
    private final StudentDeviceService studentDeviceService;
    private final CourseSectionRepository courseSectionRepository;
    private final ClassGroupRepository classGroupRepository;
    private final StudentRepository studentRepository;
    private final ClassStudentRepository classStudentRepository;
    private final AttendanceSessionRepository attendanceSessionRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final AttendanceSessionService attendanceSessionService;
    private final AttendanceRealtimePublisher attendanceRealtimePublisher;
    private final ExamRepository examRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final ExamRealtimePublisher examRealtimePublisher;
    private final AuditLogRepository auditLogRepository;
    private final AppProperties appProperties;

    // --- DTOs (No image, no vector, no score) ---

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FaceServiceStatusDto {
        private Boolean enabled;
        private String status; // UP | UNAVAILABLE | DISABLED
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class StudentFaceOverviewDto {
        private Long studentId;
        private String studentCode;
        private String fullName;
        private String profileStatus; // NOT_ENROLLED | ENROLLED | EXEMPT
        private LocalDateTime enrolledAt;
        private String enrolledSource;
        private Long exemptionId;
        private String exemptionScope;
        private String exemptionReason;
        private LocalDateTime exemptionExpiresAt;
        private List<DeviceSummaryDto> devices;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class DeviceSummaryDto {
        private Long id;
        private String deviceIdShort;
        private String deviceClass;
        private LocalDateTime firstSeenAt;
        private LocalDateTime lastSeenAt;
        private String note;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FaceIssueItemDto {
        private String kind; // ATTENDANCE | EXAM
        private Long refId;
        private Long parentId; // sessionId hoặc examId
        private String parentTitle;
        private String studentCode;
        private String fullName;
        private String recordOrAttemptStatus;
        private String faceStatus; // MISMATCH | MISSING | VERIFIED | ENROLLED | EXEMPT
        private String reason;
        private String flags;
        private String deviceClass;
        private Boolean deviceChanged;
        private LocalDateTime occurredAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ResolveIssueRequest {
        @NotBlank(message = "Hành động xử lý không được để trống (ACCEPT hoặc REJECT)")
        private String action; // ACCEPT | REJECT
        private String note;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CreateExemptionRequest {
        @NotBlank(message = "Mã sinh viên không được để trống")
        private String studentCode;

        @NotNull(message = "Lớp học phần không được để trống")
        private Long courseSectionId;

        private String scope; // TODAY | SEMESTER | SESSION | EXAM | UNTIL_REMOVED

        @NotBlank(message = "Lý do miễn không được để trống")
        private String reason;
    }

    // --- B7 / R12 Review History DTOs ---

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SessionHeaderDto {
        private Long sessionId;
        private Integer sessionNo;
        private String title;
        private String status;
        private LocalDateTime openedAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ExamHeaderDto {
        private Long examId;
        private String title;
        private String type;
        private String status;
        private LocalDateTime startedAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SessionReviewCellDto {
        private Long sessionId;
        private Integer sessionNo;
        private String sessionTitle;
        private Long recordId;
        private String attendanceStatus;
        private String faceStatus;
        private String deviceClass;
        private Boolean deviceChanged;
        private Boolean deviceDup;
        private String flags;
        private LocalDateTime checkedInAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RecheckSummaryDto {
        private Long checkId;
        private String status; // VERIFIED | MISMATCH | MISSING | EXEMPT
        private String reason;
        private LocalDateTime checkedAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ExamReviewCellDto {
        private Long examId;
        private String examTitle;
        private Long attemptId;
        private String studentCode;
        private String fullName;
        private String attemptStatus;
        private String gradingStatus;
        private BigDecimal totalScore;
        private String faceStatus;
        private String deviceClass;
        private Boolean deviceChanged;
        private Integer recheckTotal;
        private Integer recheckMismatchCount;
        private List<RecheckSummaryDto> rechecks;
        private LocalDateTime joinedAt;
        private LocalDateTime submittedAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class StudentReviewRowDto {
        private Long studentId;
        private String studentCode;
        private String fullName;
        private String profileStatus;
        private List<DeviceSummaryDto> devices;
        private Map<Long, SessionReviewCellDto> sessionCells;
        private Map<Long, ExamReviewCellDto> examCells;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CourseSectionReviewHistoryDto {
        private Long courseSectionId;
        private String classCode;
        private String className;
        private String classStatus; // TEACHING | COMPLETED
        private Boolean readOnly;
        private List<SessionHeaderDto> sessions;
        private List<ExamHeaderDto> exams;
        private List<StudentReviewRowDto> students;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ExamReviewHistoryDto {
        private Long examId;
        private String examTitle;
        private String examStatus;
        private Long courseSectionId;
        private Boolean readOnly;
        private List<ExamReviewCellDto> attempts;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class StudentDetailReviewDto {
        private String studentCode;
        private String fullName;
        private String profileStatus;
        private Boolean readOnly;
        private List<DeviceSummaryDto> devices;
        private List<SessionReviewCellDto> attendanceHistory;
        private List<ExamReviewCellDto> examHistory;
    }

    // --- Endpoints ---

    @GetMapping("/status")
    public ResponseEntity<FaceServiceStatusDto> getStatus() {
        return ResponseEntity.ok(FaceServiceStatusDto.builder()
                .enabled(appProperties.getFace().isEnabled())
                .status(faceClient.getServiceStatus())
                .build());
    }

    @GetMapping("/students")
    @Transactional(readOnly = true)
    public ResponseEntity<List<StudentFaceOverviewDto>> getStudentsOverview(
            @RequestParam Long courseSectionId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        CourseSection cs = requireOwnedCourseSection(courseSectionId, currentUser.getId());
        List<Student> roster = studentRepository.findByClassId(cs.getClassId());
        if (roster.isEmpty()) {
            return ResponseEntity.ok(List.of());
        }

        List<String> codes = roster.stream().map(s -> s.getStudentCode().toUpperCase()).toList();
        Map<String, FaceProfile> profileMap = faceProfileRepository.findByStudentCodeIn(codes).stream()
                .collect(Collectors.toMap(p -> p.getStudentCode().toUpperCase(), p -> p, (a, b) -> a));

        Map<String, FaceExemption> exemptionMap = faceExemptionRepository.findByCourseSectionIdOrderByCreatedAtDesc(cs.getId()).stream()
                .collect(Collectors.toMap(e -> e.getStudentCode().toUpperCase(), e -> e, (a, b) -> a));

        Map<String, List<StudentDevice>> deviceMap = studentDeviceRepository.findByStudentCodeInOrderByLastSeenAtDesc(codes).stream()
                .collect(Collectors.groupingBy(d -> d.getStudentCode().toUpperCase()));

        LocalDateTime now = TimeUtil.now();
        List<StudentFaceOverviewDto> result = new ArrayList<>();

        for (Student s : roster) {
            String code = s.getStudentCode().toUpperCase();
            FaceProfile prof = profileMap.get(code);
            FaceExemption ex = exemptionMap.get(code);
            boolean activeExempt = ex != null && (ex.getExpiresAt() == null || now.isBefore(ex.getExpiresAt()));

            String profileStatus = "NOT_ENROLLED";
            if (activeExempt) {
                profileStatus = "EXEMPT";
            } else if (prof != null) {
                profileStatus = "ENROLLED";
            }

            List<DeviceSummaryDto> devs = deviceMap.getOrDefault(code, List.of()).stream()
                    .map(this::toDeviceSummaryDto)
                    .toList();

            result.add(StudentFaceOverviewDto.builder()
                    .studentId(s.getId())
                    .studentCode(code)
                    .fullName(s.getFullName())
                    .profileStatus(profileStatus)
                    .enrolledAt(prof != null ? prof.getEnrolledAt() : null)
                    .enrolledSource(prof != null ? prof.getEnrolledSource() : null)
                    .exemptionId(activeExempt ? ex.getId() : null)
                    .exemptionScope(activeExempt ? ex.getScope() : null)
                    .exemptionReason(activeExempt ? ex.getReason() : null)
                    .exemptionExpiresAt(activeExempt ? ex.getExpiresAt() : null)
                    .devices(devs)
                    .build());
        }

        return ResponseEntity.ok(result);
    }

    @GetMapping("/issues")
    @Transactional(readOnly = true)
    public ResponseEntity<List<FaceIssueItemDto>> getIssues(
            @RequestParam(required = false) Long courseSectionId,
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) Long examId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        List<FaceIssueItemDto> issues = new ArrayList<>();

        if (sessionId != null) {
            AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(sessionId)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh"));
            requireOwnedCourseSection(session.getCourseSectionId(), currentUser.getId());
            collectSessionIssues(session, issues);
        } else if (examId != null) {
            Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));
            requireOwnedCourseSection(exam.getCourseSectionId(), currentUser.getId());
            collectExamIssues(exam, issues);
        } else if (courseSectionId != null) {
            CourseSection cs = requireOwnedCourseSection(courseSectionId, currentUser.getId());
            List<AttendanceSession> sessions = attendanceSessionRepository.findByCourseSectionIdAndStatus(cs.getId(), null);
            for (AttendanceSession s : sessions) {
                if (!"FINALIZED".equals(s.getStatus())) {
                    collectSessionIssues(s, issues);
                }
            }
            List<Exam> exams = examRepository.searchExams(cs.getId(), null, currentUser.getId(), null);
            for (Exam e : exams) {
                if (!"FINALIZED".equals(e.getStatus())) {
                    collectExamIssues(e, issues);
                }
            }
        }

        return ResponseEntity.ok(issues);
    }

    /**
     * B7 / R12.1 — Ma trận lịch sử rà soát điểm danh + các bài thi của lớp học phần.
     * Khi lớp ở trạng thái COMPLETED (Đã hoàn thành), vẫn mở để xem lại ở chế độ chỉ đọc (readOnly = true).
     */
    @GetMapping("/review/course-sections/{courseSectionId}")
    @Transactional(readOnly = true)
    public ResponseEntity<CourseSectionReviewHistoryDto> getCourseSectionReviewHistory(
            @PathVariable Long courseSectionId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        CourseSection cs = requireOwnedCourseSection(courseSectionId, currentUser.getId());
        ClassGroup cg = classGroupRepository.findById(cs.getClassId()).orElse(null);
        boolean readOnly = cg != null && "COMPLETED".equalsIgnoreCase(cg.getStatus());

        List<Student> roster = studentRepository.findByClassId(cs.getClassId());
        roster.sort(Comparator.comparing(Student::getStudentCode));

        List<AttendanceSession> sessions = attendanceSessionRepository.findByCourseSectionIdAndStatus(cs.getId(), null);
        sessions.sort(Comparator.comparing(AttendanceSession::getSessionNo));

        List<Exam> exams = examRepository.searchExams(cs.getId(), null, currentUser.getId(), null);
        exams.sort(Comparator.comparing(Exam::getId));

        List<SessionHeaderDto> sessionHeaders = sessions.stream()
                .map(s -> SessionHeaderDto.builder()
                        .sessionId(s.getId())
                        .sessionNo(s.getSessionNo())
                        .title(s.getTitle())
                        .status(s.getStatus())
                        .openedAt(s.getOpenedAt())
                        .build())
                .toList();

        List<ExamHeaderDto> examHeaders = exams.stream()
                .map(e -> ExamHeaderDto.builder()
                        .examId(e.getId())
                        .title(e.getTitle())
                        .type(e.getType())
                        .status(e.getStatus())
                        .startedAt(e.getStartedAt())
                        .build())
                .toList();

        if (roster.isEmpty()) {
            return ResponseEntity.ok(CourseSectionReviewHistoryDto.builder()
                    .courseSectionId(cs.getId())
                    .classCode(cg != null ? cg.getCode() : "")
                    .className(cg != null ? cg.getName() : "")
                    .classStatus(cg != null ? cg.getStatus() : "TEACHING")
                    .readOnly(readOnly)
                    .sessions(sessionHeaders)
                    .exams(examHeaders)
                    .students(List.of())
                    .build());
        }

        List<String> codes = roster.stream().map(s -> s.getStudentCode().toUpperCase()).toList();
        Map<String, FaceProfile> profileMap = faceProfileRepository.findByStudentCodeIn(codes).stream()
                .collect(Collectors.toMap(p -> p.getStudentCode().toUpperCase(), p -> p, (a, b) -> a));
        Map<String, FaceExemption> exemptionMap = faceExemptionRepository.findByCourseSectionIdOrderByCreatedAtDesc(cs.getId()).stream()
                .collect(Collectors.toMap(e -> e.getStudentCode().toUpperCase(), e -> e, (a, b) -> a));
        Map<String, List<StudentDevice>> deviceMap = studentDeviceRepository.findByStudentCodeInOrderByLastSeenAtDesc(codes).stream()
                .collect(Collectors.groupingBy(d -> d.getStudentCode().toUpperCase()));

        // Attendance records indexed by (sessionId -> (studentCode -> record))
        Map<Long, Map<String, AttendanceRecord>> sessionRecordMap = new HashMap<>();
        for (AttendanceSession s : sessions) {
            Map<String, AttendanceRecord> byStudent = attendanceRecordRepository
                    .findBySessionIdOrderByStudentCodeAsc(s.getId()).stream()
                    .collect(Collectors.toMap(r -> r.getStudentCode().toUpperCase(), r -> r, (a, b) -> a));
            sessionRecordMap.put(s.getId(), byStudent);
        }

        // Exam attempts indexed by (examId -> (studentCode -> attempt)) + EXAM_RECHECK face checks
        Map<Long, Map<String, ExamAttempt>> examAttemptMap = new HashMap<>();
        List<Long> allAttemptIds = new ArrayList<>();
        for (Exam e : exams) {
            List<ExamAttempt> attempts = examAttemptRepository.findByExamIdOrderByJoinedAtAsc(e.getId());
            Map<String, ExamAttempt> byStudent = new HashMap<>();
            for (ExamAttempt a : attempts) {
                byStudent.put(a.getStudentCode().toUpperCase(), a);
                allAttemptIds.add(a.getId());
            }
            examAttemptMap.put(e.getId(), byStudent);
        }

        Map<Long, List<FaceCheck>> rechecksByAttemptId = allAttemptIds.isEmpty()
                ? Map.of()
                : faceCheckRepository.findByKindAndRefIdIn("EXAM_RECHECK", allAttemptIds).stream()
                .collect(Collectors.groupingBy(FaceCheck::getRefId));

        LocalDateTime now = TimeUtil.now();
        List<StudentReviewRowDto> rows = new ArrayList<>();

        for (Student st : roster) {
            String code = st.getStudentCode().toUpperCase();
            FaceProfile prof = profileMap.get(code);
            FaceExemption ex = exemptionMap.get(code);
            boolean activeExempt = ex != null && (ex.getExpiresAt() == null || now.isBefore(ex.getExpiresAt()));

            String profileStatus = activeExempt ? "EXEMPT" : (prof != null ? "ENROLLED" : "NOT_ENROLLED");
            List<DeviceSummaryDto> devs = deviceMap.getOrDefault(code, List.of()).stream()
                    .map(this::toDeviceSummaryDto)
                    .toList();

            Map<Long, SessionReviewCellDto> sessionCells = new LinkedHashMap<>();
            for (AttendanceSession s : sessions) {
                AttendanceRecord rec = sessionRecordMap.getOrDefault(s.getId(), Map.of()).get(code);
                if (rec != null) {
                    sessionCells.put(s.getId(), toSessionReviewCell(s, rec));
                }
            }

            Map<Long, ExamReviewCellDto> examCells = new LinkedHashMap<>();
            for (Exam e : exams) {
                ExamAttempt att = examAttemptMap.getOrDefault(e.getId(), Map.of()).get(code);
                if (att != null) {
                    List<FaceCheck> rechecks = rechecksByAttemptId.getOrDefault(att.getId(), List.of());
                    examCells.put(e.getId(), toExamReviewCell(e, att, rechecks));
                }
            }

            rows.add(StudentReviewRowDto.builder()
                    .studentId(st.getId())
                    .studentCode(code)
                    .fullName(st.getFullName())
                    .profileStatus(profileStatus)
                    .devices(devs)
                    .sessionCells(sessionCells)
                    .examCells(examCells)
                    .build());
        }

        return ResponseEntity.ok(CourseSectionReviewHistoryDto.builder()
                .courseSectionId(cs.getId())
                .classCode(cg != null ? cg.getCode() : "")
                .className(cg != null ? cg.getName() : "")
                .classStatus(cg != null ? cg.getStatus() : "TEACHING")
                .readOnly(readOnly)
                .sessions(sessionHeaders)
                .exams(examHeaders)
                .students(rows)
                .build());
    }

    /**
     * B7 / R12.2 — Lịch sử rà soát thiết bị & khuôn mặt theo từng đề thi (bao gồm EXAM_RECHECK).
     * Dùng trên màn Chấm điểm trước khi Chốt điểm (FINALIZE).
     */
    @GetMapping("/review/exams/{examId}")
    @Transactional(readOnly = true)
    public ResponseEntity<ExamReviewHistoryDto> getExamReviewHistory(
            @PathVariable Long examId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(buildExamReviewHistory(examId, currentUser.getId()));
    }

    public ExamReviewHistoryDto buildExamReviewHistory(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));
        CourseSection cs = requireOwnedCourseSection(exam.getCourseSectionId(), teacherId);
        ClassGroup cg = classGroupRepository.findById(cs.getClassId()).orElse(null);
        boolean readOnly = (cg != null && "COMPLETED".equalsIgnoreCase(cg.getStatus()))
                || "FINALIZED".equalsIgnoreCase(exam.getStatus());

        List<ExamAttempt> attempts = examAttemptRepository.findByExamIdOrderByJoinedAtAsc(exam.getId());
        List<Long> attemptIds = attempts.stream().map(ExamAttempt::getId).toList();
        Map<Long, List<FaceCheck>> rechecksByAttemptId = attemptIds.isEmpty()
                ? Map.of()
                : faceCheckRepository.findByKindAndRefIdIn("EXAM_RECHECK", attemptIds).stream()
                .collect(Collectors.groupingBy(FaceCheck::getRefId));

        List<ExamReviewCellDto> cells = attempts.stream()
                .map(a -> toExamReviewCell(exam, a, rechecksByAttemptId.getOrDefault(a.getId(), List.of())))
                .toList();

        return ExamReviewHistoryDto.builder()
                .examId(exam.getId())
                .examTitle(exam.getTitle())
                .examStatus(exam.getStatus())
                .courseSectionId(cs.getId())
                .readOnly(readOnly)
                .attempts(cells)
                .build();
    }

    /**
     * B7 / R12.3 — Chi tiết lịch sử rà soát của 1 sinh viên (gồm cả Điểm danh và mục "Các bài thi").
     */
    @GetMapping("/review/students/{studentCode}")
    @Transactional(readOnly = true)
    public ResponseEntity<StudentDetailReviewDto> getStudentReviewDetail(
            @PathVariable String studentCode,
            @RequestParam Long courseSectionId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        CourseSection cs = requireOwnedCourseSection(courseSectionId, currentUser.getId());
        ClassGroup cg = classGroupRepository.findById(cs.getClassId()).orElse(null);
        boolean readOnly = cg != null && "COMPLETED".equalsIgnoreCase(cg.getStatus());

        String cleanCode = studentCode.trim().toUpperCase();
        Student student = studentRepository.findByStudentCodeIgnoreCase(cleanCode)
                .filter(s -> classStudentRepository.existsByIdClassIdAndIdStudentId(cs.getClassId(), s.getId()))
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Sinh viên không thuộc lớp học phần này"));

        FaceProfile prof = faceProfileRepository.findByStudentCodeIgnoreCase(cleanCode).orElse(null);
        FaceExemption ex = faceExemptionRepository.findByStudentCodeIgnoreCaseAndCourseSectionId(cleanCode, cs.getId()).orElse(null);
        boolean activeExempt = ex != null && (ex.getExpiresAt() == null || TimeUtil.now().isBefore(ex.getExpiresAt()));
        String profileStatus = activeExempt ? "EXEMPT" : (prof != null ? "ENROLLED" : "NOT_ENROLLED");

        List<DeviceSummaryDto> devices = studentDeviceRepository.findByStudentCodeIgnoreCaseOrderByLastSeenAtDesc(cleanCode)
                .stream()
                .map(this::toDeviceSummaryDto)
                .toList();

        List<AttendanceSession> sessions = attendanceSessionRepository.findByCourseSectionIdAndStatus(cs.getId(), null);
        sessions.sort(Comparator.comparing(AttendanceSession::getSessionNo));
        List<SessionReviewCellDto> attendanceHistory = new ArrayList<>();
        for (AttendanceSession s : sessions) {
            attendanceRecordRepository.findBySessionIdAndStudentCodeIgnoreCase(s.getId(), cleanCode)
                    .ifPresent(r -> attendanceHistory.add(toSessionReviewCell(s, r)));
        }

        List<Exam> exams = examRepository.searchExams(cs.getId(), null, currentUser.getId(), null);
        exams.sort(Comparator.comparing(Exam::getId));
        List<ExamReviewCellDto> examHistory = new ArrayList<>();
        for (Exam e : exams) {
            examAttemptRepository.findByExamIdAndStudentCode(e.getId(), cleanCode).ifPresent(att -> {
                List<FaceCheck> rechecks = faceCheckRepository.findByKindAndRefIdIn("EXAM_RECHECK", List.of(att.getId()));
                examHistory.add(toExamReviewCell(e, att, rechecks));
            });
        }

        return ResponseEntity.ok(StudentDetailReviewDto.builder()
                .studentCode(cleanCode)
                .fullName(student.getFullName())
                .profileStatus(profileStatus)
                .readOnly(readOnly)
                .devices(devices)
                .attendanceHistory(attendanceHistory)
                .examHistory(examHistory)
                .build());
    }

    private void collectSessionIssues(AttendanceSession session, List<FaceIssueItemDto> out) {
        List<AttendanceRecord> records = attendanceRecordRepository.findBySessionIdOrderByStudentCodeAsc(session.getId());
        for (AttendanceRecord r : records) {
            boolean hasFaceIssue = "MISMATCH".equals(r.getFaceStatus()) || "MISSING".equals(r.getFaceStatus())
                    || "FACE_FAILED".equals(r.getFaceStatus()) || "FACE_MISSING".equals(r.getFaceStatus());
            boolean isPending = "PENDING".equals(r.getStatus());
            boolean hasDeviceConflict = r.getFlags() != null && (r.getFlags().contains("DEVICE_CONFLICT") || r.getFlags().contains("NEW_DEVICE"));
            if (hasFaceIssue || isPending || hasDeviceConflict) {
                String reason = faceCheckRepository.findTopByKindAndRefIdOrderByCheckedAtDesc("ATTENDANCE", r.getId())
                        .map(FaceCheck::getReason).orElse(null);
                out.add(FaceIssueItemDto.builder()
                        .kind("ATTENDANCE")
                        .refId(r.getId())
                        .parentId(session.getId())
                        .parentTitle("Buổi " + session.getSessionNo() + (session.getTitle() != null ? " - " + session.getTitle() : ""))
                        .studentCode(r.getStudentCode())
                        .fullName(r.getFullName())
                        .recordOrAttemptStatus(r.getStatus())
                        .faceStatus(r.getFaceStatus())
                        .reason(reason)
                        .flags(r.getFlags())
                        .deviceClass(r.getDeviceClass())
                        .deviceChanged(r.getFlags() != null && r.getFlags().contains("NEW_DEVICE"))
                        .occurredAt(r.getCheckedInAt() != null ? r.getCheckedInAt() : r.getCreatedAt())
                        .build());
            }
        }
    }

    private void collectExamIssues(Exam exam, List<FaceIssueItemDto> out) {
        List<ExamAttempt> attempts = examAttemptRepository.findByExamIdOrderByJoinedAtAsc(exam.getId());
        for (ExamAttempt a : attempts) {
            boolean hasFaceIssue = "MISMATCH".equals(a.getFaceStatus()) || "MISSING".equals(a.getFaceStatus())
                    || "FACE_FAILED".equals(a.getFaceStatus()) || "FACE_MISSING".equals(a.getFaceStatus());
            boolean isHold = "HOLD".equals(a.getStatus());
            boolean devChanged = Boolean.TRUE.equals(a.getDeviceChanged());
            if (hasFaceIssue || isHold || devChanged) {
                String reason = faceCheckRepository.findTopByKindAndRefIdOrderByCheckedAtDesc("EXAM", a.getId())
                        .map(FaceCheck::getReason).orElse(null);
                out.add(FaceIssueItemDto.builder()
                        .kind("EXAM")
                        .refId(a.getId())
                        .parentId(exam.getId())
                        .parentTitle(exam.getTitle())
                        .studentCode(a.getStudentCode())
                        .fullName(a.getFullName())
                        .recordOrAttemptStatus(a.getStatus())
                        .faceStatus(a.getFaceStatus())
                        .reason(reason)
                        .flags(a.getGeoFlag())
                        .deviceClass(a.getDeviceClass())
                        .deviceChanged(devChanged)
                        .occurredAt(a.getJoinedAt())
                        .build());
            }
        }
    }

    @PostMapping("/issues/{kind}/{refId}/resolve")
    @Transactional
    public ResponseEntity<Map<String, Object>> resolveIssue(
            @PathVariable String kind,
            @PathVariable Long refId,
            @Valid @RequestBody ResolveIssueRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        String cleanKind = kind.trim().toUpperCase();
        String action = request.getAction().trim().toUpperCase();
        if (!"ACCEPT".equals(action) && !"REJECT".equals(action)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Action chỉ nhận ACCEPT hoặc REJECT");
        }

        if ("ATTENDANCE".equals(cleanKind)) {
            AttendanceRecord rec = attendanceRecordRepository.findById(refId)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bản ghi điểm danh"));
            AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(rec.getSessionId())
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh"));
            CourseSection cs = requireOwnedCourseSection(session.getCourseSectionId(), currentUser.getId());
            requireCourseSectionWritable(cs);

            if ("ACCEPT".equals(action)) {
                rec.setStatus("PRESENT");
                rec.setFaceStatus("VERIFIED");
            } else {
                rec.setStatus("UNEXCUSED");
            }
            if (request.getNote() != null && !request.getNote().isBlank()) {
                rec.setNote(request.getNote().trim());
            }
            rec.setSource("MANUAL");
            rec.setUpdatedBy(currentUser.getId());
            attendanceRecordRepository.save(rec);

            faceCheckRepository.findTopByKindAndRefIdOrderByCheckedAtDesc("ATTENDANCE", rec.getId())
                    .ifPresent(fc -> {
                        fc.setOverrideBy(currentUser.getId());
                        fc.setOverrideAction(action);
                        fc.setOverrideNote(request.getNote());
                        faceCheckRepository.save(fc);
                    });

            attendanceRealtimePublisher.publishRecordUpdated(session.getId(), rec);
            attendanceRealtimePublisher.publishCounters(session.getId(), attendanceSessionService.populateCounters(session));

            return ResponseEntity.ok(Map.of("status", rec.getStatus(), "faceStatus", rec.getFaceStatus()));
        } else if ("EXAM".equals(cleanKind)) {
            ExamAttempt attempt = examAttemptRepository.findById(refId)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));
            Exam exam = examRepository.findByIdAndDeletedAtIsNull(attempt.getExamId())
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));
            CourseSection cs = requireOwnedCourseSection(exam.getCourseSectionId(), currentUser.getId());
            requireCourseSectionWritable(cs);

            if ("ACCEPT".equals(action)) {
                if ("HOLD".equals(attempt.getStatus())) {
                    attempt.setStatus("JOINED");
                }
                attempt.setFaceStatus("VERIFIED");
                examAttemptRepository.save(attempt);
                examRealtimePublisher.sendEntryApproved(attempt.getId());
            } else {
                attempt.setStatus("DENIED");
                examAttemptRepository.save(attempt);
                examRealtimePublisher.sendEntryDenied(attempt.getId());
            }

            faceCheckRepository.findTopByKindAndRefIdOrderByCheckedAtDesc("EXAM", attempt.getId())
                    .ifPresent(fc -> {
                        fc.setOverrideBy(currentUser.getId());
                        fc.setOverrideAction(action);
                        fc.setOverrideNote(request.getNote());
                        faceCheckRepository.save(fc);
                    });

            return ResponseEntity.ok(Map.of("status", attempt.getStatus(), "faceStatus", attempt.getFaceStatus()));
        }

        throw new AppException(ErrorCode.VALIDATION_ERROR, "Kind không hợp lệ: " + kind);
    }

    @PostMapping("/students/{studentCode}/reset")
    @Transactional
    public ResponseEntity<Map<String, Object>> resetStudentFaceAndDevices(
            @PathVariable String studentCode,
            @RequestParam Long courseSectionId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        CourseSection cs = requireOwnedCourseSection(courseSectionId, currentUser.getId());
        requireCourseSectionWritable(cs);
        String cleanCode = studentCode.trim().toUpperCase();

        Student student = studentRepository.findByStudentCodeIgnoreCase(cleanCode)
                .filter(s -> classStudentRepository.existsByIdClassIdAndIdStudentId(cs.getClassId(), s.getId()))
                .orElseThrow(() -> new AppException(ErrorCode.FORBIDDEN, "Sinh viên không thuộc lớp học phần này"));

        faceProfileRepository.findByStudentCodeIgnoreCase(cleanCode).ifPresent(prof -> {
            faceCryptoService.deleteEncryptedReferenceImage(prof.getRefImageEnc(), cleanCode);
            faceProfileRepository.delete(prof);
        });

        studentDeviceService.resetDevicesForStudent(cleanCode);

        auditLogRepository.save(AuditLog.builder()
                .actorId(currentUser.getId())
                .action("RESET_STUDENT_FACE_AND_DEVICE")
                .entity("STUDENT")
                .entityId(student.getId())
                .detail("Giảng viên đặt lại mẫu khuôn mặt và thiết bị của SV " + cleanCode)
                .build());

        return ResponseEntity.ok(Map.of(
                "studentCode", cleanCode,
                "reset", true,
                "message", "Đã đặt lại mẫu khuôn mặt và danh sách thiết bị của sinh viên " + cleanCode
        ));
    }

    @PostMapping("/exemptions")
    @Transactional
    public ResponseEntity<FaceExemption> createExemption(
            @Valid @RequestBody CreateExemptionRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        CourseSection cs = requireOwnedCourseSection(request.getCourseSectionId(), currentUser.getId());
        requireCourseSectionWritable(cs);
        String cleanCode = request.getStudentCode().trim().toUpperCase();

        studentRepository.findByStudentCodeIgnoreCase(cleanCode)
                .filter(s -> classStudentRepository.existsByIdClassIdAndIdStudentId(cs.getClassId(), s.getId()))
                .orElseThrow(() -> new AppException(ErrorCode.FORBIDDEN, "Sinh viên không thuộc lớp học phần này"));

        String rawScope = request.getScope() != null ? request.getScope().trim().toUpperCase() : "SESSION";
        boolean isSingleDayOrSession = "TODAY".equals(rawScope) || "SESSION".equals(rawScope) || "EXAM".equals(rawScope);
        String scope = isSingleDayOrSession ? rawScope : "SEMESTER";
        LocalDateTime expiresAt = isSingleDayOrSession
                ? TimeUtil.now().toLocalDate().atTime(23, 59, 59)
                : null;

        FaceExemption exemption = faceExemptionRepository
                .findByStudentCodeIgnoreCaseAndCourseSectionId(cleanCode, cs.getId())
                .orElseGet(() -> FaceExemption.builder()
                        .studentCode(cleanCode)
                        .courseSectionId(cs.getId())
                        .createdBy(currentUser.getId())
                        .build());

        exemption.setScope(scope);
        exemption.setExpiresAt(expiresAt);
        exemption.setReason(request.getReason().trim());
        exemption.setCreatedBy(currentUser.getId());

        exemption = faceExemptionRepository.save(exemption);
        return ResponseEntity.ok(exemption);
    }

    @DeleteMapping("/exemptions/{id}")
    @Transactional
    public ResponseEntity<Void> deleteExemption(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        FaceExemption ex = faceExemptionRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bản ghi miễn khuôn mặt"));
        CourseSection cs = requireOwnedCourseSection(ex.getCourseSectionId(), currentUser.getId());
        requireCourseSectionWritable(cs);
        faceExemptionRepository.delete(ex);
        return ResponseEntity.noContent().build();
    }

    // --- Helpers ---

    private DeviceSummaryDto toDeviceSummaryDto(StudentDevice d) {
        return DeviceSummaryDto.builder()
                .id(d.getId())
                .deviceIdShort(shortenDeviceId(d.getDeviceId()))
                .deviceClass(d.getDeviceClass())
                .firstSeenAt(d.getFirstSeenAt())
                .lastSeenAt(d.getLastSeenAt())
                .note(d.getNote())
                .build();
    }

    private SessionReviewCellDto toSessionReviewCell(AttendanceSession s, AttendanceRecord r) {
        String flags = r.getFlags() != null ? r.getFlags() : "";
        return SessionReviewCellDto.builder()
                .sessionId(s.getId())
                .sessionNo(s.getSessionNo())
                .sessionTitle(s.getTitle())
                .recordId(r.getId())
                .attendanceStatus(r.getStatus())
                .faceStatus(r.getFaceStatus())
                .deviceClass(r.getDeviceClass())
                .deviceChanged(flags.contains("NEW_DEVICE"))
                .deviceDup(flags.contains("DEVICE_DUP"))
                .flags(r.getFlags())
                .checkedInAt(r.getCheckedInAt() != null ? r.getCheckedInAt() : r.getCreatedAt())
                .build();
    }

    private ExamReviewCellDto toExamReviewCell(Exam e, ExamAttempt a, List<FaceCheck> rechecks) {
        List<RecheckSummaryDto> recheckDtos = rechecks.stream()
                .sorted(Comparator.comparing(FaceCheck::getCheckedAt))
                .map(fc -> RecheckSummaryDto.builder()
                        .checkId(fc.getId())
                        .status(fc.getStatus())
                        .reason(fc.getReason())
                        .checkedAt(fc.getCheckedAt())
                        .build())
                .toList();
        int mismatchCount = (int) recheckDtos.stream()
                .filter(rc -> "MISMATCH".equals(rc.getStatus()) || "MISSING".equals(rc.getStatus()))
                .count();

        return ExamReviewCellDto.builder()
                .examId(e.getId())
                .examTitle(e.getTitle())
                .attemptId(a.getId())
                .studentCode(a.getStudentCode())
                .fullName(a.getFullName())
                .attemptStatus(a.getStatus())
                .gradingStatus(a.getGradingStatus())
                .totalScore(a.getTotalScore())
                .faceStatus(a.getFaceStatus())
                .deviceClass(a.getDeviceClass())
                .deviceChanged(Boolean.TRUE.equals(a.getDeviceChanged()))
                .recheckTotal(recheckDtos.size())
                .recheckMismatchCount(mismatchCount)
                .rechecks(recheckDtos)
                .joinedAt(a.getJoinedAt())
                .submittedAt(a.getSubmittedAt())
                .build();
    }

    private CourseSection requireOwnedCourseSection(Long courseSectionId, Long teacherId) {
        CourseSection cs = courseSectionRepository.findById(courseSectionId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần"));
        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền quản lý dữ liệu khuôn mặt của lớp học phần khác");
        }
        return cs;
    }

    private void requireCourseSectionWritable(CourseSection cs) {
        ClassGroup cg = classGroupRepository.findById(cs.getClassId()).orElse(null);
        if (cg != null && "COMPLETED".equalsIgnoreCase(cg.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID,
                    "Lớp dạy đã hoàn thành (COMPLETED) — màn rà soát chỉ cho phép xem lại, không thể chỉnh sửa");
        }
    }

    private String shortenDeviceId(String deviceId) {
        if (deviceId == null) return "—";
        String clean = deviceId.trim();
        if (clean.length() <= 10) return clean;
        return clean.substring(0, 6) + "…" + clean.substring(clean.length() - 4);
    }
}
