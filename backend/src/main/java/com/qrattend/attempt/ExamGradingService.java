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

        BigDecimal maxScore = getEffectiveMaxScore(exam);
        BigDecimal scale = computeScale(maxScore, questions);

        List<AttemptGradingQuestionDto> questionDtos = new ArrayList<>();
        for (Question q : questions) {
            BigDecimal scaledMax = computeScaledMax(q, scale);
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
        BigDecimal maxScore = getEffectiveMaxScore(exam);
        BigDecimal scale = computeScale(maxScore, allQuestions);
        BigDecimal scaledMax = computeScaledMax(question, scale);

        if (request.getScore().compareTo(scaledMax) > 0) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Điểm chấm (" + request.getScore() + ") không được vượt quá điểm tối đa của câu (" + scaledMax + ")");
        }

        AttemptAnswer answer = attemptAnswerRepository.findByAttemptIdAndQuestionId(attemptId, questionId)
                .orElseGet(() -> AttemptAnswer.builder()
                        .attemptId(attemptId)
                        .questionId(questionId)
                        .build());

        boolean isMcq = !"ESSAY".equalsIgnoreCase(question.getKind());
        if (isMcq) {
            if (request.getComment() == null || request.getComment().trim().isEmpty()) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Bắt buộc nhập lý do khi sửa điểm câu trắc nghiệm");
            }
            if (request.getIsCorrect() != null) {
                answer.setIsCorrect(request.getIsCorrect());
            } else {
                answer.setIsCorrect(request.getScore().compareTo(BigDecimal.ZERO) > 0);
            }
        }

        answer.setScore(request.getScore().setScale(2, RoundingMode.HALF_UP));
        answer.setTeacherComment(request.getComment() != null ? request.getComment().trim() : null);
        answer.setGradedBy(teacherId);
        answer.setGradedAt(TimeUtil.now());
        attemptAnswerRepository.save(answer);

        // Recalculate Attempt Scores
        List<AttemptAnswer> allAnswers = attemptAnswerRepository.findByAttemptId(attemptId);
        Map<Long, AttemptAnswer> answerMap = allAnswers.stream()
                .collect(Collectors.toMap(AttemptAnswer::getQuestionId, a -> a, (k1, k2) -> k1));

        BigDecimal totalMcq = BigDecimal.ZERO;
        BigDecimal totalEssay = BigDecimal.ZERO;
        boolean allEssaysGraded = true;
        boolean hasAnyMcqAnswers = false;

        for (Question q : allQuestions) {
            AttemptAnswer ans = answerMap.get(q.getId());
            if ("ESSAY".equalsIgnoreCase(q.getKind())) {
                if (ans != null && ans.getScore() != null) {
                    totalEssay = totalEssay.add(ans.getScore());
                } else {
                    allEssaysGraded = false;
                }
            } else {
                if (ans != null && ans.getScore() != null) {
                    totalMcq = totalMcq.add(ans.getScore());
                    hasAnyMcqAnswers = true;
                }
            }
        }

        if (!hasAnyMcqAnswers && attempt.getMcqScore() != null) {
            totalMcq = attempt.getMcqScore();
        }

        attempt.setMcqScore(totalMcq.setScale(2, RoundingMode.HALF_UP));
        attempt.setEssayScore(totalEssay.setScale(2, RoundingMode.HALF_UP));

        BigDecimal total = totalMcq.add(totalEssay).setScale(2, RoundingMode.HALF_UP);
        if (total.compareTo(maxScore) > 0) {
            total = maxScore;
        }
        attempt.setTotalScore(total);

        List<Question> essayQuestions = allQuestions.stream()
                .filter(q -> "ESSAY".equalsIgnoreCase(q.getKind()))
                .toList();

        if (essayQuestions.isEmpty() || allEssaysGraded) {
            attempt.setGradingStatus("GRADED");
        } else {
            attempt.setGradingStatus("PENDING");
        }

        examAttemptRepository.save(attempt);

        if (isMcq) {
            auditLogRepository.save(AuditLog.builder()
                    .actorId(teacherId)
                    .action("OVERRIDE_MCQ_SCORE")
                    .entity("ATTEMPT_ANSWER")
                    .entityId(answer.getId())
                    .detail("Giảng viên sửa điểm câu hỏi #" + question.getOrderNo() + " của SV " + attempt.getStudentCode() +
                            ": " + request.getScore() + "đ. Lý do: " + request.getComment().trim())
                    .build());
        }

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

        BigDecimal maxScore = getEffectiveMaxScore(exam);
        if (request.getTotalScore().compareTo(maxScore) > 0) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Tổng điểm sửa (" + request.getTotalScore() + ") không được vượt quá điểm tối đa (" + maxScore + ")");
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
        Exam exam = examRepository.findByIdForUpdate(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        if ("FINALIZED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Bài thi đã ở trạng thái chốt (FINALIZED)");
        }
        if ("DRAFT".equals(exam.getStatus()) || "PUBLISHED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Bài thi chưa diễn ra, không thể chốt điểm");
        }
        if ("RUNNING".equals(exam.getStatus())) {
            List<ExamAttempt> inProgressAttempts = examAttemptRepository.findByExamIdAndStatus(examId, "IN_PROGRESS");
            if (inProgressAttempts.isEmpty()) {
                // Nếu không còn thí sinh nào đang làm dở (đều đã nộp hoặc chưa ai làm), tự động kết thúc thi để chuyển giao chốt điểm
                examAttemptService.endExam(examId, teacherId);
                exam = examRepository.findByIdForUpdate(examId)
                        .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));
            } else {
                throw new AppException(ErrorCode.STATE_INVALID,
                        "Bài thi vẫn còn " + inProgressAttempts.size() + " thí sinh đang làm bài. Vui lòng bấm 'Kết thúc thi' hoặc 'Ép nộp tất cả' trước khi chốt điểm.");
            }
        }
        if (!"ENDED".equals(exam.getStatus()) && !"GRADING".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID,
                    "Trạng thái bài thi hiện tại (" + exam.getStatus() + ") không cho phép chốt điểm");
        }

        // Defense-in-depth: ensure no attempt is still IN_PROGRESS before finalizing
        List<ExamAttempt> inProgressAttempts = examAttemptRepository.findByExamIdAndStatus(examId, "IN_PROGRESS");
        if (!inProgressAttempts.isEmpty()) {
            throw new AppException(ErrorCode.STATE_INVALID,
                    "Vẫn còn " + inProgressAttempts.size() + " thí sinh đang làm bài. Vui lòng ép nộp hoặc kết thúc bài thi trước khi chốt điểm.");
        }

        // CRITICAL CHECK: All submitted attempts must have gradingStatus == GRADED
        List<ExamAttempt> pendingAttempts = new ArrayList<>();
        pendingAttempts.addAll(examAttemptRepository.findByExamIdAndStatusAndGradingStatus(
                examId, "SUBMITTED", "PENDING"
        ));
        pendingAttempts.addAll(examAttemptRepository.findByExamIdAndStatusAndGradingStatus(
                examId, "SUBMITTED", "NONE"
        ));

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
        Exam exam = examRepository.findByIdForUpdate(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        if (!"FINALIZED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể mở khoá bài thi đang ở trạng thái FINALIZED");
        }

        if (reason == null || reason.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Bắt buộc nhập lý do khi mở khoá điểm bài thi");
        }

        boolean wasReleased = Boolean.TRUE.equals(exam.getResultsReleased());
        exam.setStatus("GRADING");
        exam.setFinalizedAt(null);
        exam.setResultsReleased(false);
        exam = examRepository.save(exam);

        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("UNLOCK_EXAM")
                .entity("exam")
                .entityId(examId)
                .detail("Mở khoá bài thi" + (wasReleased ? " (tự động thu hồi công bố kết quả)" : "")
                        + " | Lý do: " + reason.trim())
                .build());

        List<ExamAttempt> submittedAttempts = examAttemptRepository.findByExamIdAndStatus(examId, "SUBMITTED");
        for (ExamAttempt a : submittedAttempts) {
            a.setGradingStatus("GRADED");
            examAttemptRepository.save(a);
        }

        return ExamDto.from(exam);
    }

    @Transactional
    public ExamDto toggleReleaseResults(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdForUpdate(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        boolean newRelease = !Boolean.TRUE.equals(exam.getResultsReleased());
        if (newRelease && !"FINALIZED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID,
                    "Cần chốt điểm bài thi (FINALIZED) trước khi công bố kết quả cho thí sinh.");
        }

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

    /**
     * S8: Chấm lại tự động MCQ cho toàn bộ lượt thi đã nộp của bài thi
     */
    @Transactional
    public Map<String, Object> regradeMcq(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        if ("FINALIZED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Bài thi đã chốt điểm (FINALIZED), không thể chấm lại");
        }

        List<Question> allQuestions = questionRepository.findByExamIdOrderByOrderNoAsc(examId);
        List<Question> mcqQuestions = allQuestions.stream()
                .filter(q -> !"ESSAY".equalsIgnoreCase(q.getKind()))
                .toList();

        if (mcqQuestions.isEmpty()) {
            return Map.of("regradedCount", 0, "message", "Đề thi không có câu hỏi trắc nghiệm");
        }

        BigDecimal maxScore = getEffectiveMaxScore(exam);
        BigDecimal scale = computeScale(maxScore, allQuestions);

        List<com.qrattend.exam.QuestionOption> allExamOptions = questionOptionRepository.findByExamId(examId);
        Map<Long, List<com.qrattend.exam.QuestionOption>> optionsMap = allExamOptions.stream()
                .collect(Collectors.groupingBy(com.qrattend.exam.QuestionOption::getQuestionId));

        List<ExamAttempt> submittedAttempts = examAttemptRepository.findByExamIdAndStatus(examId, "SUBMITTED");
        int regradedCount = 0;

        for (ExamAttempt attempt : submittedAttempts) {
            List<AttemptAnswer> answers = attemptAnswerRepository.findByAttemptId(attempt.getId());
            Map<Long, AttemptAnswer> answerMap = answers.stream()
                    .collect(Collectors.toMap(AttemptAnswer::getQuestionId, a -> a, (k1, k2) -> k1));

            BigDecimal newMcqScore = BigDecimal.ZERO;

            for (Question q : mcqQuestions) {
                BigDecimal scaledMax = computeScaledMax(q, scale);
                AttemptAnswer ans = answerMap.get(q.getId());
                if (ans == null) {
                    ans = AttemptAnswer.builder()
                            .attemptId(attempt.getId())
                            .questionId(q.getId())
                            .isCorrect(false)
                            .score(BigDecimal.ZERO)
                            .build();
                }

                // Parse selected option ids from answer
                Set<Long> selectedIds = Collections.emptySet();
                if (ans.getSelectedOptionIds() != null && !ans.getSelectedOptionIds().isBlank()) {
                    try {
                        selectedIds = Arrays.stream(ans.getSelectedOptionIds().split(","))
                                .map(String::trim)
                                .filter(s -> !s.isEmpty())
                                .map(Long::parseLong)
                                .collect(Collectors.toSet());
                    } catch (Exception ignored) {}
                }

                List<com.qrattend.exam.QuestionOption> qOptions = optionsMap.getOrDefault(q.getId(), Collections.emptyList());
                boolean isCorrect = false;

                if ("SINGLE".equalsIgnoreCase(q.getKind())) {
                    Long correctOptId = qOptions.stream()
                            .filter(opt -> Boolean.TRUE.equals(opt.getIsCorrect()))
                            .map(com.qrattend.exam.QuestionOption::getId)
                            .findFirst().orElse(null);
                    isCorrect = correctOptId != null && selectedIds.size() == 1 && selectedIds.contains(correctOptId);
                } else if ("MULTIPLE".equalsIgnoreCase(q.getKind())) {
                    Set<Long> correctOptIds = qOptions.stream()
                            .filter(opt -> Boolean.TRUE.equals(opt.getIsCorrect()))
                            .map(com.qrattend.exam.QuestionOption::getId)
                            .collect(Collectors.toSet());
                    isCorrect = !correctOptIds.isEmpty() && selectedIds.equals(correctOptIds);
                }

                ans.setIsCorrect(isCorrect);
                ans.setScore(isCorrect ? scaledMax : BigDecimal.ZERO);
                attemptAnswerRepository.save(ans);

                if (isCorrect) {
                    newMcqScore = newMcqScore.add(scaledMax);
                }
            }

            attempt.setMcqScore(newMcqScore.setScale(2, RoundingMode.HALF_UP));
            BigDecimal essay = attempt.getEssayScore() != null ? attempt.getEssayScore() : BigDecimal.ZERO;
            BigDecimal total = newMcqScore.add(essay).setScale(2, RoundingMode.HALF_UP);
            if (total.compareTo(maxScore) > 0) {
                total = maxScore;
            }
            attempt.setTotalScore(total);
            examAttemptRepository.save(attempt);
            regradedCount++;
        }

        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("REGRADE_MCQ_EXAM")
                .entity("EXAM")
                .entityId(examId)
                .detail("Giảng viên chấm lại tự động toàn bộ câu trắc nghiệm cho " + regradedCount + " bài thi đã nộp")
                .build());

        return Map.of(
                "regradedCount", regradedCount,
                "message", "Đã chấm lại tự động " + regradedCount + " bài thi trắc nghiệm"
        );
    }

    private BigDecimal getEffectiveMaxScore(Exam exam) {
        return exam.getMaxScore() != null ? exam.getMaxScore() : new BigDecimal("10.00");
    }

    private BigDecimal computeScale(BigDecimal maxScore, List<Question> questions) {
        BigDecimal sumRaw = questions.stream()
                .map(Question::getPoints)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return (sumRaw.compareTo(BigDecimal.ZERO) > 0)
                ? maxScore.divide(sumRaw, 6, RoundingMode.HALF_UP)
                : BigDecimal.ONE;
    }

    private BigDecimal computeScaledMax(Question q, BigDecimal scale) {
        BigDecimal pts = q.getPoints() != null ? q.getPoints() : BigDecimal.ZERO;
        return pts.multiply(scale).setScale(2, RoundingMode.HALF_UP);
    }

    private void verifyOwnership(Exam exam, Long teacherId) {
        if (teacherId == null) return;
        CourseSection cs = courseSectionRepository.findById(exam.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần liên kết với bài thi"));

        if (!Objects.equals(exam.getCreatedBy(), teacherId) && !Objects.equals(cs.getTeacherId(), teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền quản lý bài thi này");
        }
    }
}
