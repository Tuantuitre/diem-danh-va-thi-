package com.qrattend.attempt;

import com.qrattend.attendance.AuditLog;
import com.qrattend.attendance.AuditLogRepository;
import com.qrattend.catalog.*;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.dashboard.DashboardDtos.DashboardSummaryDto;
import com.qrattend.dashboard.DashboardService;
import com.qrattend.exam.*;
import com.qrattend.exam.dto.ExamGradingDtos.*;
import com.qrattend.export.ExamReportExportService;
import com.qrattend.export.ExportFormat;
import com.qrattend.history.HistoryDtos.ExamHistoryItemDto;
import com.qrattend.history.HistoryDtos.HistoryTreeNode;
import com.qrattend.history.HistoryService;
import com.qrattend.user.User;
import com.qrattend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Transactional
public class ExamGradingAndHistoryIntegrationTest {

    @Autowired
    private ExamGradingService examGradingService;

    @Autowired
    private HistoryService historyService;

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private ExamReportExportService exportService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FacultyRepository facultyRepository;

    @Autowired
    private ClassGroupRepository classGroupRepository;

    @Autowired
    private SubjectRepository subjectRepository;

    @Autowired
    private CourseSectionRepository courseSectionRepository;

    @Autowired
    private ExamRepository examRepository;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private QuestionOptionRepository questionOptionRepository;

    @Autowired
    private ExamAttemptRepository examAttemptRepository;

    @Autowired
    private AttemptAnswerRepository attemptAnswerRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    private User teacher1;
    private User teacher2;
    private Faculty faculty;
    private ClassGroup classGroup;
    private Subject subject;
    private CourseSection courseSection1;
    private Exam exam1;
    private Question qMcq;
    private Question qEssay;

    @BeforeEach
    void setUp() {
        teacher1 = userRepository.save(User.builder()
                .username("gv_grading1_" + System.currentTimeMillis())
                .passwordHash("hashed")
                .fullName("GV Chấm Thi 1")
                .role("ROLE_TEACHER")
                .status("ACTIVE")
                .email("gv1_" + System.currentTimeMillis() + "@test.edu.vn")
                .build());

        teacher2 = userRepository.save(User.builder()
                .username("gv_grading2_" + System.currentTimeMillis())
                .passwordHash("hashed")
                .fullName("GV Chấm Thi 2")
                .role("ROLE_TEACHER")
                .status("ACTIVE")
                .email("gv2_" + System.currentTimeMillis() + "@test.edu.vn")
                .build());

        faculty = facultyRepository.save(Faculty.builder()
                .code("CNTT_" + System.currentTimeMillis())
                .name("Khoa CNTT")
                .build());

        classGroup = classGroupRepository.save(ClassGroup.builder()
                .code("CNTT01_" + System.currentTimeMillis())
                .name("Lớp CNTT 01")
                .facultyId(faculty.getId())
                .build());

        subject = subjectRepository.save(Subject.builder()
                .code("CS101_" + System.currentTimeMillis())
                .name("Kỹ thuật lập trình")
                .facultyId(faculty.getId())
                .credits(3)
                .totalSessions(15)
                .build());

        courseSection1 = courseSectionRepository.save(CourseSection.builder()
                .subjectId(subject.getId())
                .classId(classGroup.getId())
                .teacherId(teacher1.getId())
                .term("HK1-2024")
                .totalSessions(15)
                .build());

        exam1 = examRepository.save(Exam.builder()
                .courseSectionId(courseSection1.getId())
                .title("Kiểm tra giữa kỳ")
                .type("ESSAY")
                .status("ENDED")
                .durationMinutes(60)
                .maxScore(new BigDecimal("10.00"))
                .createdBy(teacher1.getId())
                .build());

        qMcq = questionRepository.save(Question.builder()
                .examId(exam1.getId())
                .kind("SINGLE")
                .content("1 + 1 = ?")
                .points(new BigDecimal("5.00"))
                .orderNo(1)
                .build());

        qEssay = questionRepository.save(Question.builder()
                .examId(exam1.getId())
                .kind("ESSAY")
                .content("Trình bày nguyên lý ACID")
                .points(new BigDecimal("5.00"))
                .orderNo(2)
                .referenceAnswer("Atomicity, Consistency, Isolation, Durability")
                .build());
    }

    @Test
    @DisplayName("P8.1: Chấm bài tự luận, tự động tính tổng điểm và chuyển trạng thái PENDING -> GRADED")
    void testEssayGradingAndAutoSum() {
        ExamAttempt attempt = examAttemptRepository.save(ExamAttempt.builder()
                .examId(exam1.getId())
                .studentCode("SV001")
                .fullName("Nguyễn Văn A")
                .status("SUBMITTED")
                .tokenHash("hash_sv001_" + System.currentTimeMillis())
                .lookupCode("RC001ABC")
                .mcqScore(new BigDecimal("5.00"))
                .essayScore(null)
                .totalScore(null)
                .gradingStatus("PENDING")
                .build());

        attemptAnswerRepository.save(AttemptAnswer.builder()
                .attemptId(attempt.getId())
                .questionId(qEssay.getId())
                .essayText("ACID gồm: Tính nguyên tử, nhất quán, cô lập, bền vững.")
                .build());

        // Grade essay question
        GradeAnswerRequest gradeReq = GradeAnswerRequest.builder()
                .score(new BigDecimal("4.50"))
                .comment("Giải thích rõ ràng, súc tích")
                .build();

        AttemptGradingDetailDto detail = examGradingService.gradeAnswer(
                exam1.getId(), attempt.getId(), qEssay.getId(), gradeReq, teacher1.getId()
        );

        assertThat(detail).isNotNull();
        assertThat(detail.getEssayScore()).isEqualByComparingTo("4.50");
        assertThat(detail.getTotalScore()).isEqualByComparingTo("9.50");
        assertThat(detail.getGradingStatus()).isEqualTo("GRADED");

        // Verify database state
        ExamAttempt updated = examAttemptRepository.findById(attempt.getId()).orElseThrow();
        assertThat(updated.getTotalScore()).isEqualByComparingTo("9.50");
        assertThat(updated.getGradingStatus()).isEqualTo("GRADED");
    }

    @Test
    @DisplayName("P8.2: Sửa điểm tổng (override score) yêu cầu lý do và lưu audit log")
    void testOverrideScoreAndAuditLog() {
        ExamAttempt attempt = examAttemptRepository.save(ExamAttempt.builder()
                .examId(exam1.getId())
                .studentCode("SV002")
                .fullName("Trần Thị B")
                .status("SUBMITTED")
                .tokenHash("hash_sv002_" + System.currentTimeMillis())
                .lookupCode("RC002ABC")
                .mcqScore(new BigDecimal("4.00"))
                .essayScore(new BigDecimal("4.00"))
                .totalScore(new BigDecimal("8.00"))
                .gradingStatus("GRADED")
                .build());

        OverrideScoreRequest overrideReq = OverrideScoreRequest.builder()
                .totalScore(new BigDecimal("8.75"))
                .reason("Cộng 0.75 điểm chuyên cần và phát biểu tích cực")
                .build();

        AttemptGradingDetailDto detail = examGradingService.overrideTotalScore(
                exam1.getId(), attempt.getId(), overrideReq, teacher1.getId()
        );

        assertThat(detail.getTotalScore()).isEqualByComparingTo("8.75");

        List<AuditLog> logs = auditLogRepository.findAll().stream()
                .filter(l -> "OVERRIDE_TOTAL_SCORE".equals(l.getAction()) && attempt.getId().equals(l.getEntityId()))
                .toList();

        assertThat(logs).isNotEmpty();
        assertThat(logs.get(0).getDetail()).contains("Cộng 0.75 điểm");
    }

    @Test
    @DisplayName("S8: Giảng viên sửa điểm MCQ có lý do + Chấm lại tự động MCQ (regrade) có audit log")
    void testMcqOverrideAndRegrade_AuditLogSaved() {
        Exam mcqExam = examRepository.save(Exam.builder()
                .courseSectionId(courseSection1.getId())
                .title("Kiểm tra trắc nghiệm 2 câu")
                .type("MCQ")
                .status("ENDED")
                .durationMinutes(30)
                .maxScore(new BigDecimal("10.00"))
                .createdBy(teacher1.getId())
                .build());

        // Tạo câu hỏi MCQ 1 và 2 (mỗi câu 5đ)
        Question q1 = questionRepository.save(Question.builder()
                .examId(mcqExam.getId())
                .content("Câu hỏi 1")
                .kind("SINGLE")
                .points(new BigDecimal("5.00"))
                .orderNo(1)
                .build());
        QuestionOption opt1A = questionOptionRepository.save(QuestionOption.builder()
                .questionId(q1.getId()).content("Đáp án A đúng").isCorrect(true).orderNo(1).build());
        QuestionOption opt1B = questionOptionRepository.save(QuestionOption.builder()
                .questionId(q1.getId()).content("Đáp án B sai").isCorrect(false).orderNo(2).build());

        Question q2 = questionRepository.save(Question.builder()
                .examId(mcqExam.getId())
                .content("Câu hỏi 2")
                .kind("SINGLE")
                .points(new BigDecimal("5.00"))
                .orderNo(2)
                .build());
        QuestionOption opt2A = questionOptionRepository.save(QuestionOption.builder()
                .questionId(q2.getId()).content("Đáp án A đúng").isCorrect(true).orderNo(1).build());
        QuestionOption opt2B = questionOptionRepository.save(QuestionOption.builder()
                .questionId(q2.getId()).content("Đáp án B sai").isCorrect(false).orderNo(2).build());

        // SV đúng 1 sai 1: mcqScore = totalScore = 5.00
        ExamAttempt attempt = examAttemptRepository.save(ExamAttempt.builder()
                .examId(mcqExam.getId())
                .studentCode("SV_S8_TEST")
                .fullName("Lê Văn Tám")
                .status("SUBMITTED")
                .tokenHash("hash_sv_s8_" + System.currentTimeMillis())
                .lookupCode("RCS8001")
                .mcqScore(new BigDecimal("5.00"))
                .essayScore(BigDecimal.ZERO)
                .totalScore(new BigDecimal("5.00"))
                .gradingStatus("GRADED")
                .build());

        attemptAnswerRepository.save(AttemptAnswer.builder()
                .attemptId(attempt.getId())
                .questionId(q1.getId())
                .selectedOptionIds(String.valueOf(opt1A.getId()))
                .isCorrect(true)
                .score(new BigDecimal("5.00"))
                .build());

        attemptAnswerRepository.save(AttemptAnswer.builder()
                .attemptId(attempt.getId())
                .questionId(q2.getId())
                .selectedOptionIds(String.valueOf(opt2B.getId()))
                .isCorrect(false)
                .score(BigDecimal.ZERO)
                .build());

        // Kiểm tra ScoreResolver
        assertThat(com.qrattend.common.ScoreResolver.resolveDisplayScore(attempt))
                .isEqualByComparingTo("5.00");

        // Giảng viên sửa điểm câu 2 lên 5.00đ kèm lý do
        GradeAnswerRequest gradeReq = GradeAnswerRequest.builder()
                .score(new BigDecimal("5.00"))
                .isCorrect(true)
                .comment("Đề bài câu 2 có từ ngữ gây hiểu nhầm, cộng điểm")
                .build();

        AttemptGradingDetailDto detail = examGradingService.gradeAnswer(
                mcqExam.getId(), attempt.getId(), q2.getId(), gradeReq, teacher1.getId()
        );

        assertThat(detail.getTotalScore()).isEqualByComparingTo("10.00");
        assertThat(detail.getMcqScore()).isEqualByComparingTo("10.00");

        // Kiểm tra AuditLog OVERRIDE_MCQ_SCORE
        List<AuditLog> overrideLogs = auditLogRepository.findAll().stream()
                .filter(l -> "OVERRIDE_MCQ_SCORE".equals(l.getAction()))
                .toList();
        assertThat(overrideLogs).isNotEmpty();
        assertThat(overrideLogs.get(overrideLogs.size() - 1).getDetail()).contains("từ ngữ gây hiểu nhầm");

        // Chấm lại tự động (regradeMcq): điểm câu 2 phải trở lại 0đ vì đáp án SV chọn là B (sai)
        java.util.Map<String, Object> regradeRes = examGradingService.regradeMcq(mcqExam.getId(), teacher1.getId());
        assertThat(regradeRes.get("regradedCount")).isEqualTo(1);

        ExamAttempt regradedAttempt = examAttemptRepository.findById(attempt.getId()).orElseThrow();
        assertThat(regradedAttempt.getTotalScore()).isEqualByComparingTo("5.00");
        assertThat(regradedAttempt.getMcqScore()).isEqualByComparingTo("5.00");

        // Kiểm tra AuditLog REGRADE_MCQ_EXAM
        List<AuditLog> regradeLogs = auditLogRepository.findAll().stream()
                .filter(l -> "REGRADE_MCQ_EXAM".equals(l.getAction()))
                .toList();
        assertThat(regradeLogs).isNotEmpty();
    }

    @Test
    @DisplayName("P8.2: Chốt bài thi bị chặn nếu còn bài PENDING; Mở khoá (unlock) yêu cầu lý do")
    void testFinalizeValidationAndUnlock() {
        // Attempt 1: GRADED
        examAttemptRepository.save(ExamAttempt.builder()
                .examId(exam1.getId())
                .studentCode("SV003")
                .fullName("Lê Văn C")
                .status("SUBMITTED")
                .tokenHash("hash_sv003_" + System.currentTimeMillis())
                .lookupCode("RC003ABC")
                .totalScore(new BigDecimal("8.00"))
                .gradingStatus("GRADED")
                .build());

        // Attempt 2: PENDING
        ExamAttempt attempt2 = examAttemptRepository.save(ExamAttempt.builder()
                .examId(exam1.getId())
                .studentCode("SV004")
                .fullName("Phạm Thị D")
                .status("SUBMITTED")
                .tokenHash("hash_sv004_" + System.currentTimeMillis())
                .lookupCode("RC004ABC")
                .gradingStatus("PENDING")
                .build());

        // Attempting to finalize must be BLOCKED
        AppException ex = assertThrows(AppException.class, () ->
                examGradingService.finalizeExam(exam1.getId(), teacher1.getId())
        );
        assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.STATE_INVALID);
        assertThat(ex.getMessage()).contains("SV004");

        // Now grade attempt 2
        attempt2.setGradingStatus("GRADED");
        attempt2.setTotalScore(new BigDecimal("7.00"));
        examAttemptRepository.save(attempt2);

        // Now finalize should SUCCEED
        ExamDto finalizedExam = examGradingService.finalizeExam(exam1.getId(), teacher1.getId());
        assertThat(finalizedExam.getStatus()).isEqualTo("FINALIZED");

        // Attempts grading status should be FINAL
        ExamAttempt a2Reloaded = examAttemptRepository.findById(attempt2.getId()).orElseThrow();
        assertThat(a2Reloaded.getGradingStatus()).isEqualTo("FINAL");

        // Unlock exam
        ExamDto unlocked = examGradingService.unlockExam(exam1.getId(), "Phúc khảo bài thi theo yêu cầu", teacher1.getId());
        assertThat(unlocked.getStatus()).isEqualTo("GRADING");

        ExamAttempt a2AfterUnlock = examAttemptRepository.findById(attempt2.getId()).orElseThrow();
        assertThat(a2AfterUnlock.getGradingStatus()).isEqualTo("GRADED");
    }

    @Test
    @DisplayName("P8.3: Phân quyền lịch sử: GV A không thấy lịch sử của GV B")
    void testHistoryDataIsolation() {
        // Teacher 1 creates exam, Teacher 2 should see 0 items
        List<ExamHistoryItemDto> flatTeacher1 = historyService.getExamHistoryFlat(
                teacher1.getId(), null, null, null, null, null, null
        );
        assertThat(flatTeacher1).isNotEmpty();

        List<ExamHistoryItemDto> flatTeacher2 = historyService.getExamHistoryFlat(
                teacher2.getId(), null, null, null, null, null, null
        );
        assertThat(flatTeacher2).isEmpty();

        List<HistoryTreeNode> treeTeacher2 = historyService.getExamHistoryTree(
                teacher2.getId(), null, null, null, null, null, null
        );
        assertThat(treeTeacher2).isEmpty();
    }

    @Test
    @DisplayName("P8.4: Xuất báo cáo R3 (Kết quả bài thi) và R4 (Phiếu bài làm) ở 3 định dạng")
    void testR3AndR4Exports() {
        ExamAttempt attempt = examAttemptRepository.save(ExamAttempt.builder()
                .examId(exam1.getId())
                .studentCode("SV005")
                .fullName("Hoàng Văn E")
                .status("SUBMITTED")
                .tokenHash("hash_sv005_" + System.currentTimeMillis())
                .lookupCode("RC005ABC")
                .mcqScore(new BigDecimal("5.00"))
                .essayScore(new BigDecimal("4.00"))
                .totalScore(new BigDecimal("9.00"))
                .gradingStatus("GRADED")
                .build());

        attemptAnswerRepository.save(AttemptAnswer.builder()
                .attemptId(attempt.getId())
                .questionId(qEssay.getId())
                .essayText("Nội dung bài làm phúc khảo...")
                .score(new BigDecimal("4.00"))
                .teacherComment("Bài làm chuẩn xác")
                .build());

        // R3: XLSX, DOCX, PDF
        var r3Xlsx = exportService.exportExamResults(exam1.getId(), ExportFormat.XLSX, teacher1.getId());
        assertThat(r3Xlsx.bytes()).isNotEmpty();
        assertThat(r3Xlsx.fileName()).endsWith(".xlsx");

        var r3Docx = exportService.exportExamResults(exam1.getId(), ExportFormat.DOCX, teacher1.getId());
        assertThat(r3Docx.bytes()).isNotEmpty();
        assertThat(r3Docx.fileName()).endsWith(".docx");

        var r3Pdf = exportService.exportExamResults(exam1.getId(), ExportFormat.PDF, teacher1.getId());
        assertThat(r3Pdf.bytes()).isNotEmpty();
        assertThat(r3Pdf.fileName()).endsWith(".pdf");

        // R4: XLSX, DOCX, PDF
        var r4Xlsx = exportService.exportAttemptDetail(exam1.getId(), attempt.getId(), ExportFormat.XLSX, teacher1.getId());
        assertThat(r4Xlsx.bytes()).isNotEmpty();
        assertThat(r4Xlsx.fileName()).endsWith(".xlsx");

        var r4Docx = exportService.exportAttemptDetail(exam1.getId(), attempt.getId(), ExportFormat.DOCX, teacher1.getId());
        assertThat(r4Docx.bytes()).isNotEmpty();
        assertThat(r4Docx.fileName()).endsWith(".docx");

        var r4Pdf = exportService.exportAttemptDetail(exam1.getId(), attempt.getId(), ExportFormat.PDF, teacher1.getId());
        assertThat(r4Pdf.bytes()).isNotEmpty();
        assertThat(r4Pdf.fileName()).endsWith(".pdf");
    }

    @Test
    @DisplayName("P8.5: Dashboard summary trả về đầy đủ KPIs, xu hướng điểm danh và phân bố điểm")
    void testDashboardSummary() {
        DashboardSummaryDto summary = dashboardService.getDashboardSummary(teacher1.getId());
        assertThat(summary).isNotNull();
        assertThat(summary.getTotalCourseSections()).isGreaterThanOrEqualTo(1);
        assertThat(summary.getStatusDistribution()).isNotNull();
        assertThat(summary.getExamScoreDistribution()).isNotNull();
        assertThat(summary.getRecentAttendanceTrend()).isNotNull();
    }

    @Test
    @DisplayName("Round 3 Bug #3: Chặn chốt điểm khi RUNNING, chặn công bố trước khi FINALIZED, mở khoá tự thu hồi công bố")
    void testExamLifecycleGuards_BlockFinalizeWhileRunningAndReleaseBeforeFinalize() {
        Exam runningExam = examRepository.save(Exam.builder()
                .courseSectionId(courseSection1.getId())
                .title("Bài thi đang chạy")
                .type("MCQ")
                .status("RUNNING")
                .durationMinutes(45)
                .maxScore(new BigDecimal("10.00"))
                .resultsReleased(false)
                .createdBy(teacher1.getId())
                .build());

        // 1. Finalize while RUNNING -> blocked
        AppException runningFinalizeEx = assertThrows(AppException.class, () ->
                examGradingService.finalizeExam(runningExam.getId(), teacher1.getId())
        );
        assertThat(runningFinalizeEx.getErrorCode()).isEqualTo(ErrorCode.STATE_INVALID);
        assertThat(runningFinalizeEx.getMessage()).contains("Kết thúc thi");

        // 2. Release results before FINALIZED -> blocked
        AppException releaseBeforeFinalizeEx = assertThrows(AppException.class, () ->
                examGradingService.toggleReleaseResults(runningExam.getId(), teacher1.getId())
        );
        assertThat(releaseBeforeFinalizeEx.getErrorCode()).isEqualTo(ErrorCode.STATE_INVALID);
        assertThat(releaseBeforeFinalizeEx.getMessage()).contains("FINALIZED");

        // Move exam to GRADING (ended) with a GRADED attempt
        runningExam.setStatus("GRADING");
        examRepository.save(runningExam);
        examAttemptRepository.save(ExamAttempt.builder()
                .examId(runningExam.getId())
                .studentCode("SV_LC_01")
                .fullName("Nguyễn Lifecycle")
                .status("SUBMITTED")
                .tokenHash("hash_lc_" + System.currentTimeMillis())
                .lookupCode("LC0001")
                .totalScore(new BigDecimal("9.00"))
                .gradingStatus("GRADED")
                .build());

        // 3. Finalize in GRADING -> succeeds, editable = false
        ExamDto finalized = examGradingService.finalizeExam(runningExam.getId(), teacher1.getId());
        assertThat(finalized.getStatus()).isEqualTo("FINALIZED");
        assertThat(finalized.getEditable()).isFalse();

        // Double finalize -> blocked
        assertThrows(AppException.class, () ->
                examGradingService.finalizeExam(runningExam.getId(), teacher1.getId())
        );

        // 4. Release while FINALIZED -> succeeds
        ExamDto released = examGradingService.toggleReleaseResults(runningExam.getId(), teacher1.getId());
        assertThat(released.getResultsReleased()).isTrue();

        // 5. Unlock -> reverts to GRADING and revokes resultsReleased
        ExamDto unlocked = examGradingService.unlockExam(runningExam.getId(), "Sửa điểm sau khi công bố", teacher1.getId());
        assertThat(unlocked.getStatus()).isEqualTo("GRADING");
        assertThat(unlocked.getResultsReleased()).isFalse();
    }
}
