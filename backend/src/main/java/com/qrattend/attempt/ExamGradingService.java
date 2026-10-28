package com.qrattend.attempt;

import com.qrattend.attendance.AuditLog;
import com.qrattend.attendance.AuditLogRepository;
import com.qrattend.catalog.ClassGroup;
import com.qrattend.catalog.ClassGroupRepository;
import com.qrattend.catalog.CourseSection;
import com.qrattend.catalog.CourseSectionRepository;
import com.qrattend.catalog.Subject;
import com.qrattend.catalog.SubjectRepository;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.TimeUtil;
import com.qrattend.exam.*;
import com.qrattend.exam.dto.ExamGradingDtos.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExamGradingService {

    private final ExamRepository examRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final SubjectRepository subjectRepository;
    private final ClassGroupRepository classGroupRepository;
    private final AuditLogRepository auditLogRepository;

    @Transactional(readOnly = true)
    public ExamGradingOverviewDto getGradingOverview(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        CourseSection cs = courseSectionRepository.findById(exam.getCourseSectionId()).orElse(null);
        Subject subject = cs != null ? subjectRepository.findById(cs.getSubjectId()).orElse(null) : null;
        ClassGroup classGroup = cs != null ? classGroupRepository.findById(cs.getClassId()).orElse(null) : null;

        List<Question> questions = questionRepository.findByExamIdOrderByOrderNoAsc(examId);
        List<Question> essayQuestions = questions.stream()
                .filter(q -> "ESSAY".equalsIgnoreCase(q.getKind()))
                .toList();

        List<ExamAttempt> attempts = examAttemptRepository.findByExamIdOrderByStudentCodeAsc(examId);

        List<ExamGradingCandidateDto> candidateDtos = new ArrayList<>();
        int pendingCount = 0;
        int gradedCount = 0;
        int finalCount = 0;

        for (ExamAttempt a : attempts) {
            List<AttemptAnswer> answers = attemptAnswerRepository.findByAttemptId(a.getId());
            Map<Long, AttemptAnswer> answerMap = answers.stream()
                    .collect(Collectors.toMap(AttemptAnswer::getQuestionId, ans -> ans, (k1, k2) -> k1));

            int gradedEssayCount = 0;
            for (Question eq : essayQuestions) {
                AttemptAnswer ans = answerMap.get(eq.getId());
                if (ans != null && ans.getScore() != null) {
                    gradedEssayCount++;
                }
            }

            if ("FINAL".equals(a.getGradingStatus())) {
                finalCount++;
            } else if ("GRADED".equals(a.getGradingStatus())) {
                gradedCount++;
            } else if ("PENDING".equals(a.getGradingStatus())) {
                pendingCount++;
            }

            candidateDtos.add(ExamGradingCandidateDto.builder()
                    .attemptId(a.getId())
                    .studentId(a.getStudentId())
                    .studentCode(a.getStudentCode())
                    .fullName(a.getFullName())
                    .status(a.getStatus())
                    .submitReason(a.getSubmitReason())
                    .submittedAt(a.getSubmittedAt())
                    .violationCount(a.getViolationCount())
                    .answeredCount(a.getAnsweredCount())
                    .essayCount(essayQuestions.size())
                    .gradedEssayCount(gradedEssayCount)
                    .mcqScore(a.getMcqScore())
                    .essayScore(a.getEssayScore())
                    .totalScore(a.getTotalScore())
                    .gradingStatus(a.getGradingStatus())
                    .deviceClass(a.getDeviceClass())
                    .deviceChanged(Boolean.TRUE.equals(a.getDeviceChanged()))
                    .faceStatus(a.getFaceStatus())
                    .build());
        }

        String csName = (subject != null ? subject.getName() : "") +
                (classGroup != null ? " - " + classGroup.getCode() : "");

        return ExamGradingOverviewDto.builder()
                .examId(exam.getId())
                .examTitle(exam.getTitle())
                .courseSectionId(exam.getCourseSectionId())
                .courseSectionName(csName)
                .subjectName(subject != null ? subject.getName() : null)
                .className(classGroup != null ? classGroup.getCode() : null)
                .type(exam.getType())
                .maxScore(exam.getMaxScore())
                .status(exam.getStatus())
                .resultsReleased(exam.getResultsReleased())
                .finalizedAt(exam.getFinalizedAt())
                .totalAttempts(attempts.size())
                .pendingCount(pendingCount)
                .gradedCount(gradedCount)
                .finalCount(finalCount)
                .candidates(candidateDtos)
                .build();
    }

    @Transactional(readOnly = true)
    public AttemptGradingDetailDto getAttemptDetail(Long examId, Long attemptId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        ExamAttempt attempt = examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));

        if (!attempt.getExamId().equals(examId)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Lượt thi không thuộc về bài thi này");
        }

        List<Question> questions = questionRepository.findByExamIdOrderByOrderNoAsc(examId);
        List<QuestionOption> options = questionOptionRepository.findByExamId(examId);
        Map<Long, List<QuestionOption>> optionsByQ = options.stream()
                .collect(Collectors.groupingBy(QuestionOption::getQuestionId));

        List<AttemptAnswer> answers = attemptAnswerRepository.findByAttemptId(attemptId);
        Map<Long, AttemptAnswer> answerMap = answers.stream()
                .collect(Collectors.toMap(AttemptAnswer::getQuestionId, ans -> ans, (k1, k2) -> k1));

        BigDecimal sumRaw = questions.stream()
                .map(Question::getPoints)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal scale = (sumRaw.compareTo(BigDecimal.ZERO) > 0)
                ? exam.getMaxScore().divide(sumRaw, 6, RoundingMode.HALF_UP)
                : BigDecimal.ONE;

        List<AttemptGradingQuestionDto> questionDtos = new ArrayList<>();
        for (Question q : questions) {
            BigDecimal scaledMax = q.getPoints().multiply(scale).setScale(2, RoundingMode.HALF_UP);
            AttemptAnswer ans = answerMap.get(q.getId());

            List<AttemptGradingOptionDto> optDtos = optionsByQ.getOrDefault(q.getId(), Collections.emptyList()).stream()
                    .map(o -> AttemptGradingOptionDto.builder()
                            .id(o.getId())
                            .content(o.getContent())
                            .isCorrect(o.getIsCorrect())
                            .pinLast(o.getPinLast())
                            .orderNo(o.getOrderNo())
                            .build())
                    .toList();

            questionDtos.add(AttemptGradingQuestionDto.builder()
                    .questionId(q.getId())
                    .orderNo(q.getOrderNo())
                    .kind(q.getKind())
                    .content(q.getContent())
                    .points(q.getPoints())
                    .scaledMaxScore(scaledMax)
                    .referenceAnswer(q.getReferenceAnswer())
                    .options(optDtos)
                    .selectedOptionIds(ans != null ? ans.getSelectedOptionIds() : null)
                    .essayText(ans != null ? ans.getEssayText() : null)
                    .isCorrect(ans != null ? ans.getIsCorrect() : null)
                    .score(ans != null ? ans.getScore() : null)
                    .teacherComment(ans != null ? ans.getTeacherComment() : null)
                    .gradedBy(ans != null ? ans.getGradedBy() : null)
                    .gradedAt(ans != null ? ans.getGradedAt() : null)
                    .build());
        }

        return AttemptGradingDetailDto.builder()
                .attemptId(attempt.getId())
                .examId(exam.getId())
                .studentCode(attempt.getStudentCode())
                .fullName(attempt.getFullName())
                .status(attempt.getStatus())
                .deviceClass(attempt.getDeviceClass())
                .deviceChanged(Boolean.TRUE.equals(attempt.getDeviceChanged()))
                .faceStatus(attempt.getFaceStatus())
                .submitReason(attempt.getSubmitReason())
                .submittedAt(attempt.getSubmittedAt())
                .violationCount(attempt.getViolationCount())
                .mcqScore(attempt.getMcqScore())
                .essayScore(attempt.getEssayScore())
                .totalScore(attempt.getTotalScore())
                .maxScore(exam.getMaxScore())
                .gradingStatus(attempt.getGradingStatus())
                .questions(questionDtos)
                .build();
    }

    @Transactional
    public AttemptGradingDetailDto gradeAnswer(
            Long examId,
            Long attemptId,
            Long questionId,
            GradeAnswerRequest request,
            Long teacherId
    ) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        if ("FINALIZED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Bài thi đã chốt điểm (FINALIZED), cần mở khoá trước khi sửa điểm");
        }

        ExamAttempt attempt = examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));

        if (!attempt.getExamId().equals(examId)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Lượt thi không thuộc về bài thi này");
        }

        if (!"SUBMITTED".equals(attempt.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể chấm điểm cho bài thi đã nộp");
        }

        Question question = questionRepository.findByIdAndExamId(questionId, examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy câu hỏi trong bài thi"));

        List<Question> allQuestions = questionRepository.findByExamIdOrderByOrderNoAsc(examId);
        BigDecimal sumRaw = allQuestions.stream()
                .map(Question::getPoints)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal scale = (sumRaw.compareTo(BigDecimal.ZERO) > 0)
                ? exam.getMaxScore().divide(sumRaw, 6, RoundingMode.HALF_UP)
                : BigDecimal.ONE;

        BigDecimal scaledMax = question.getPoints().multiply(scale).setScale(2, RoundingMode.HALF_UP);

        if (request.getScore().compareTo(scaledMax) > 0) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Điểm chấm (" + request.getScore() + ") không được vượt quá điểm tối đa của câu (" + scaledMax + ")");
        }

        AttemptAnswer answer = attemptAnswerRepository.findByAttemptIdAndQuestionId(attemptId, questionId)
                .orElseGet(() -> AttemptAnswer.builder()
                        .attemptId(attemptId)
                        .questionId(questionId)
                        .build());

        answer.setScore(request.getScore().setScale(2, RoundingMode.HALF_UP));
        answer.setTeacherComment(request.getComment() != null ? request.getComment().trim() : null);
        answer.setGradedBy(teacherId);
        answer.setGradedAt(TimeUtil.now());
        attemptAnswerRepository.save(answer);

        // Recalculate Attempt Scores
        List<AttemptAnswer> allAnswers = attemptAnswerRepository.findByAttemptId(attemptId);
        Map<Long, AttemptAnswer> answerMap = allAnswers.stream()
                .collect(Collectors.toMap(AttemptAnswer::getQuestionId, a -> a, (k1, k2) -> k1));

        List<Question> essayQuestions = allQuestions.stream()
                .filter(q -> "ESSAY".equalsIgnoreCase(q.getKind()))
                .toList();

        BigDecimal totalEssay = BigDecimal.ZERO;
        boolean allEssaysGraded = true;

        for (Question eq : essayQuestions) {
            AttemptAnswer ans = answerMap.get(eq.getId());
            if (ans != null && ans.getScore() != null) {
                totalEssay = totalEssay.add(ans.getScore());
            } else {
                allEssaysGraded = false;
            }
        }

        attempt.setEssayScore(totalEssay.setScale(2, RoundingMode.HALF_UP));

        BigDecimal mcq = attempt.getMcqScore() != null ? attempt.getMcqScore() : BigDecimal.ZERO;
        BigDecimal total = mcq.add(totalEssay).setScale(2, RoundingMode.HALF_UP);
        if (total.compareTo(exam.getMaxScore()) > 0) {
            total = exam.getMaxScore();
        }
        attempt.setTotalScore(total);

        if (essayQuestions.isEmpty() || allEssaysGraded) {
            attempt.setGradingStatus("GRADED");
        } else {
            attempt.setGradingStatus("PENDING");
        }

        examAttemptRepository.save(attempt);

        if ("ENDED".equals(exam.getStatus())) {
            exam.setStatus("GRADING");
            examRepository.save(exam);
        }

        return getAttemptDetail(examId, attemptId, teacherId);
    }

    @Transactional
    public AttemptGradingDetailDto overrideTotalScore(
            Long examId,
            Long attemptId,
            OverrideScoreRequest request,
            Long teacherId
    ) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        if ("FINALIZED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Bài thi đã chốt điểm (FINALIZED), cần mở khoá trước khi sửa điểm");
        }

        ExamAttempt attempt = examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));

        if (!attempt.getExamId().equals(examId)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Lượt thi không thuộc về bài thi này");
        }

        if (!"SUBMITTED".equals(attempt.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể sửa điểm cho bài thi đã nộp");
        }

        if (request.getTotalScore().compareTo(exam.getMaxScore()) > 0) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Tổng điểm sửa (" + request.getTotalScore() + ") không được vượt quá điểm tối đa (" + exam.getMaxScore() + ")");
        }

        BigDecimal oldScore = attempt.getTotalScore();
        BigDecimal newScore = request.getTotalScore().setScale(2, RoundingMode.HALF_UP);

        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("OVERRIDE_TOTAL_SCORE")
                .entity("exam_attempt")
                .entityId(attemptId)
                .detail("Old: " + oldScore + " -> New: " + newScore + " | Lý do: " + request.getReason().trim())
                .build());

        attempt.setTotalScore(newScore);
        attempt.setGradingStatus("GRADED");
        examAttemptRepository.save(attempt);

        if ("ENDED".equals(exam.getStatus())) {
            exam.setStatus("GRADING");
            examRepository.save(exam);
        }

        return getAttemptDetail(examId, attemptId, teacherId);
    }

    @Transactional
    public ExamDto finalizeExam(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        if ("FINALIZED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Bài thi đã ở trạng thái chốt (FINALIZED)");
        }

        // CRITICAL CHECK: All submitted attempts must have gradingStatus == GRADED
        List<ExamAttempt> pendingAttempts = examAttemptRepository.findByExamIdAndStatusAndGradingStatus(
                examId, "SUBMITTED", "PENDING"
        );

        if (!pendingAttempts.isEmpty()) {
            String pendingList = pendingAttempts.stream()
                    .map(a -> a.getStudentCode() + " - " + a.getFullName())
                    .collect(Collectors.joining(", "));
            throw new AppException(ErrorCode.STATE_INVALID,
                    "Chưa thể chốt điểm do còn thí sinh chưa được chấm điểm đầy đủ: " + pendingList);
        }

        exam.setStatus("FINALIZED");
        exam.setFinalizedAt(TimeUtil.now());
        exam = examRepository.save(exam);

        List<ExamAttempt> submittedAttempts = examAttemptRepository.findByExamIdAndStatus(examId, "SUBMITTED");
        for (ExamAttempt a : submittedAttempts) {
            a.setGradingStatus("FINAL");
            examAttemptRepository.save(a);
        }

        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("FINALIZE_EXAM")
                .entity("exam")
                .entityId(examId)
                .detail("Chốt điểm bài thi thành công. Tổng số bài nộp: " + submittedAttempts.size())
                .build());

        return ExamDto.from(exam);
    }

    @Transactional
    public ExamDto unlockExam(Long examId, String reason, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        if (!"FINALIZED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể mở khoá bài thi đang ở trạng thái FINALIZED");
        }

        if (reason == null || reason.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Bắt buộc nhập lý do khi mở khoá điểm bài thi");
        }

        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("UNLOCK_EXAM")
                .entity("exam")
                .entityId(examId)
                .detail("Mở khoá bài thi | Lý do: " + reason.trim())
                .build());

        exam.setStatus("GRADING");
        exam.setFinalizedAt(null);
        exam = examRepository.save(exam);

        List<ExamAttempt> submittedAttempts = examAttemptRepository.findByExamIdAndStatus(examId, "SUBMITTED");
        for (ExamAttempt a : submittedAttempts) {
            a.setGradingStatus("GRADED");
            examAttemptRepository.save(a);
        }

        return ExamDto.from(exam);
    }

    @Transactional
    public ExamDto toggleReleaseResults(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        boolean newRelease = !Boolean.TRUE.equals(exam.getResultsReleased());
        exam.setResultsReleased(newRelease);
        exam = examRepository.save(exam);

        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action(newRelease ? "RELEASE_EXAM_RESULTS" : "UNRELEASE_EXAM_RESULTS")
                .entity("exam")
                .entityId(examId)
                .detail(newRelease ? "Công bố kết quả cho thí sinh" : "Thu hồi công bố kết quả")
                .build());

        return ExamDto.from(exam);
    }

    @Transactional(readOnly = true)
    public PublicExamResultDto getPublicResult(String studentCode, String lookupCode) {
        if (studentCode == null || studentCode.isBlank() || lookupCode == null || lookupCode.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Vui lòng nhập đầy đủ mã sinh viên và mã biên nhận");
        }

        ExamAttempt attempt = examAttemptRepository.findByStudentCodeAndLookupCode(studentCode.trim(), lookupCode.trim().toUpperCase())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy kết quả bài thi phù hợp với thông tin đã nhập"));

        Exam exam = examRepository.findByIdAndDeletedAtIsNull(attempt.getExamId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        if (!Boolean.TRUE.equals(exam.getResultsReleased()) || !"FINALIZED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Kết quả bài thi này chưa được giảng viên công bố");
        }

        CourseSection cs = courseSectionRepository.findById(exam.getCourseSectionId()).orElse(null);
        Subject subject = cs != null ? subjectRepository.findById(cs.getSubjectId()).orElse(null) : null;
        ClassGroup classGroup = cs != null ? classGroupRepository.findById(cs.getClassId()).orElse(null) : null;

        String csName = (subject != null ? subject.getName() : "") +
                (classGroup != null ? " - " + classGroup.getCode() : "");

        int totalQuestions = questionRepository.countByExamId(exam.getId());

        return PublicExamResultDto.builder()
                .examId(exam.getId())
                .examTitle(exam.getTitle())
                .courseSectionName(csName)
                .subjectName(subject != null ? subject.getName() : null)
                .studentCode(attempt.getStudentCode())
                .fullName(attempt.getFullName())
                .submittedAt(attempt.getSubmittedAt())
                .submitReason(attempt.getSubmitReason())
                .mcqScore(attempt.getMcqScore())
                .essayScore(attempt.getEssayScore())
                .totalScore(attempt.getTotalScore())
                .maxScore(exam.getMaxScore())
                .lookupCode(attempt.getLookupCode())
                .status(attempt.getStatus())
                .gradingStatus(attempt.getGradingStatus())
                .resultsReleased(exam.getResultsReleased())
                .totalQuestions(totalQuestions)
                .answeredCount(attempt.getAnsweredCount())
                .violationCount(attempt.getViolationCount())
                .build();
    }

    private void verifyOwnership(Exam exam, Long teacherId) {
        CourseSection cs = courseSectionRepository.findById(exam.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần liên kết với bài thi"));

        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền quản lý bài thi này");
        }
    }
}
