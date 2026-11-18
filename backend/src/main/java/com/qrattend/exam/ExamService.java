package com.qrattend.exam;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.qrattend.attendance.AuditLog;
import com.qrattend.attendance.AuditLogRepository;
import com.qrattend.catalog.ClassGroupRepository;
import com.qrattend.catalog.CourseSection;
import com.qrattend.catalog.CourseSectionRepository;
import com.qrattend.catalog.SubjectRepository;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.TimeUtil;
import com.qrattend.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExamService {

    private final ExamRepository examRepository;
    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final SubjectRepository subjectRepository;
    private final ClassGroupRepository classGroupRepository;
    private final AuditLogRepository auditLogRepository;
    private final AppProperties appProperties;
    private final com.qrattend.join.JoinCodeService joinCodeService;
    private final com.qrattend.attempt.ExamAttemptRepository examAttemptRepository;
    private final com.qrattend.attendance.GeoService geoService;


    private final SecureRandom secureRandom = new SecureRandom();

    // --- Search & Retrieval ---

    @Transactional(readOnly = true)
    public List<ExamDto> getExams(Long courseSectionId, String status, String q, Long teacherId, boolean isAdmin) {
        Long filterTeacherId = isAdmin ? null : teacherId;
        String cleanQ = (q != null && !q.trim().isEmpty()) ? q.trim() : null;
        String cleanStatus = (status != null && !"ALL".equalsIgnoreCase(status.trim())) ? status.trim().toUpperCase() : null;

        List<Exam> exams = examRepository.searchExams(courseSectionId, cleanStatus, filterTeacherId, cleanQ);
        return exams.stream().map(this::populateExamDto).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ExamDto getExamById(Long id, Long teacherId, boolean isAdmin) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi có ID: " + id));

        if (!isAdmin) {
            verifyOwnership(exam, teacherId);
        }

        return populateExamDto(exam);
    }

    // --- Exam CRUD ---

    @Transactional
    public ExamDto createExam(CreateExamRequest request, Long teacherId) {
        CourseSection cs = courseSectionRepository.findById(request.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần có ID: " + request.getCourseSectionId()));

        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền tạo bài thi cho lớp học phần của giảng viên khác");
        }

        int defaultRadius = request.getGeoRadiusM() != null ? request.getGeoRadiusM() : 20;
        int defaultMaxAccuracy = request.getGeoMaxAccuracyM() != null
                ? request.getGeoMaxAccuracyM()
                : Math.max(30, defaultRadius * 2);

        Exam exam = Exam.builder()
                .courseSectionId(request.getCourseSectionId())
                .title(request.getTitle().trim())
                .description(request.getDescription())
                .type(request.getType().trim().toUpperCase())
                .durationMinutes(request.getDurationMinutes())
                .maxScore(request.getMaxScore() != null ? request.getMaxScore() : new BigDecimal("10.00"))
                .openAt(request.getOpenAt())
                .closeAt(request.getCloseAt())
                .shuffleQuestions(request.getShuffleQuestions() != null ? request.getShuffleQuestions() : true)
                .shuffleOptions(request.getShuffleOptions() != null ? request.getShuffleOptions() : true)
                .answersHidden(request.getAnswersHidden() != null ? request.getAnswersHidden() : true)
                .showScoreImmediately(request.getShowScoreImmediately() != null ? request.getShowScoreImmediately() : true)
                .requireFullscreen(request.getRequireFullscreen() != null ? request.getRequireFullscreen() : true)
                .maxViolations(request.getMaxViolations() != null ? request.getMaxViolations() : 3)
                .autoSubmitOnMax(request.getAutoSubmitOnMax() != null ? request.getAutoSubmitOnMax() : false)
                .countSoftEvents(request.getCountSoftEvents() != null ? request.getCountSoftEvents() : false)
                .lateJoinMinutes(request.getLateJoinMinutes() != null ? request.getLateJoinMinutes() : 5)
                .geoRequired(request.getGeoRequired() != null ? request.getGeoRequired() : true)
                .geoLat(request.getGeoLat())
                .geoLng(request.getGeoLng())
                .geoRadiusM(defaultRadius)
                .geoMaxAccuracyM(defaultMaxAccuracy)
                .allowManualCode(request.getAllowManualCode() != null ? request.getAllowManualCode() : true)
                .roomLabel(request.getRoomLabel() != null && !request.getRoomLabel().isBlank() ? request.getRoomLabel().trim() : null)
                .desktopPolicy(request.getDesktopPolicy() != null && !request.getDesktopPolicy().isBlank() ? request.getDesktopPolicy().trim().toUpperCase() : "PENDING")
                .faceRecheckCount(request.getFaceRecheckCount() != null ? request.getFaceRecheckCount() : 0)
                .createdBy(teacherId)
                .build();

        exam = examRepository.save(exam);
        recalculateExamAttempts(exam);
        return populateExamDto(exam);
    }

    private void recalculateExamAttempts(Exam exam) {
        if (!Boolean.TRUE.equals(exam.getGeoRequired()) || exam.getGeoLat() == null || exam.getGeoLng() == null) {
            return;
        }
        try {
            List<com.qrattend.attempt.ExamAttempt> attempts = examAttemptRepository.findByExamId(exam.getId());
            for (com.qrattend.attempt.ExamAttempt attempt : attempts) {
                if ("SUBMITTED".equals(attempt.getStatus()) || "GRADED".equals(attempt.getStatus())) {
                    continue;
                }
                if (attempt.getLat() == null || attempt.getLng() == null) {
                    continue;
                }
                Integer maxAcc = exam.getGeoMaxAccuracyM();
                if ("desktop".equals(attempt.getDeviceClass()) && "RELAXED".equals(exam.getDesktopPolicy())) {
                    maxAcc = Math.max(maxAcc != null ? maxAcc : 30, 150);
                }
                com.qrattend.attendance.GeoService.LocationEvaluation eval = geoService.evaluate(
                        exam.getGeoLat(),
                        exam.getGeoLng(),
                        exam.getGeoRadiusM(),
                        maxAcc,
                        attempt.getLat(),
                        attempt.getLng(),
                        attempt.getAccuracyM()
                );
                attempt.setDistanceM(eval.getDistanceM());
                if (eval.getStatus() == com.qrattend.attendance.GeoService.LocationStatus.OK) {
                    attempt.setGeoFlag("OK");
                    if ("HOLD".equals(attempt.getStatus()) && !Boolean.TRUE.equals(attempt.getGeoOverride())) {
                        attempt.setStatus("JOINED");
                    }
                } else {
                    attempt.setGeoFlag(eval.getFlag() != null ? eval.getFlag() : "OUT_OF_RANGE");
                }
                examAttemptRepository.save(attempt);
            }
        } catch (Exception e) {
            log.warn("Failed to recalculate exam attempts for exam {}: {}", exam.getId(), e.getMessage());
        }
    }

    @Transactional
    public ExamDto updateExam(Long id, UpdateExamRequest request, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi có ID: " + id));

        verifyOwnership(exam, teacherId);

        if (!"DRAFT".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể chỉnh sửa thông tin bài thi khi ở trạng thái DRAFT");
        }

        exam.setTitle(request.getTitle().trim());
        exam.setDescription(request.getDescription());
        exam.setType(request.getType().trim().toUpperCase());
        exam.setDurationMinutes(request.getDurationMinutes());
        if (request.getMaxScore() != null) exam.setMaxScore(request.getMaxScore());
        exam.setOpenAt(request.getOpenAt());
        exam.setCloseAt(request.getCloseAt());

        if (request.getShuffleQuestions() != null) exam.setShuffleQuestions(request.getShuffleQuestions());
        if (request.getShuffleOptions() != null) exam.setShuffleOptions(request.getShuffleOptions());
        if (request.getAnswersHidden() != null) exam.setAnswersHidden(request.getAnswersHidden());
        if (request.getShowScoreImmediately() != null) exam.setShowScoreImmediately(request.getShowScoreImmediately());
        if (request.getRequireFullscreen() != null) exam.setRequireFullscreen(request.getRequireFullscreen());
        if (request.getMaxViolations() != null) exam.setMaxViolations(request.getMaxViolations());
        if (request.getAutoSubmitOnMax() != null) exam.setAutoSubmitOnMax(request.getAutoSubmitOnMax());
        if (request.getCountSoftEvents() != null) exam.setCountSoftEvents(request.getCountSoftEvents());
        if (request.getLateJoinMinutes() != null) exam.setLateJoinMinutes(request.getLateJoinMinutes());

        if (request.getGeoRequired() != null) exam.setGeoRequired(request.getGeoRequired());
        if (request.getGeoLat() != null) exam.setGeoLat(request.getGeoLat());
        if (request.getGeoLng() != null) exam.setGeoLng(request.getGeoLng());
        if (request.getGeoRadiusM() != null) exam.setGeoRadiusM(request.getGeoRadiusM());
        if (request.getGeoMaxAccuracyM() != null) exam.setGeoMaxAccuracyM(request.getGeoMaxAccuracyM());
        if (request.getAllowManualCode() != null) exam.setAllowManualCode(request.getAllowManualCode());
        if (request.getRoomLabel() != null) exam.setRoomLabel(request.getRoomLabel().isBlank() ? null : request.getRoomLabel().trim());
        if (request.getDesktopPolicy() != null && !request.getDesktopPolicy().isBlank()) {
            exam.setDesktopPolicy(request.getDesktopPolicy().trim().toUpperCase());
        }
        if (request.getFaceRecheckCount() != null) exam.setFaceRecheckCount(request.getFaceRecheckCount());

        exam = examRepository.save(exam);
        recalculateExamAttempts(exam);
        return populateExamDto(exam);
    }

    @Transactional
    public void deleteExam(Long id, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi có ID: " + id));

        verifyOwnership(exam, teacherId);

        if ("RUNNING".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Không thể xoá bài thi đang diễn ra (RUNNING)");
        }

        joinCodeService.releaseCode(com.qrattend.join.JoinCodeService.KIND_EXAM, exam.getId());
        exam.setDeletedAt(TimeUtil.now());
        examRepository.save(exam);
    }

    @Transactional
    public ExamDto updateLocation(Long id, UpdateExamLocationRequest request, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi có ID: " + id));

        verifyOwnership(exam, teacherId);

        if ("FINALIZED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Không thể sửa vị trí của bài thi đã chốt");
        }

        if (request.getGeoRequired() != null) exam.setGeoRequired(request.getGeoRequired());
        if (request.getGeoLat() != null) exam.setGeoLat(request.getGeoLat());
        if (request.getGeoLng() != null) exam.setGeoLng(request.getGeoLng());
        if (request.getGeoRadiusM() != null) exam.setGeoRadiusM(request.getGeoRadiusM());
        if (request.getGeoMaxAccuracyM() != null) {
            exam.setGeoMaxAccuracyM(request.getGeoMaxAccuracyM());
        } else if (request.getGeoRadiusM() != null) {
            exam.setGeoMaxAccuracyM(Math.max(30, request.getGeoRadiusM() * 2));
        }
        if (request.getAllowManualCode() != null) exam.setAllowManualCode(request.getAllowManualCode());
        if (request.getRoomLabel() != null) exam.setRoomLabel(request.getRoomLabel().isBlank() ? null : request.getRoomLabel().trim());
        if (request.getDesktopPolicy() != null && !request.getDesktopPolicy().isBlank()) {
            exam.setDesktopPolicy(request.getDesktopPolicy().trim().toUpperCase());
        }
        if (request.getFaceRecheckCount() != null) exam.setFaceRecheckCount(request.getFaceRecheckCount());

        exam = examRepository.save(exam);
        recalculateExamAttempts(exam);
        return populateExamDto(exam);
    }

    // --- Question Management & Security Masking ---

    @Transactional(readOnly = true)
    public List<QuestionDto> getQuestions(Long examId, Long teacherId, boolean forceIncludeAnswers) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi có ID: " + examId));

        verifyOwnership(exam, teacherId);

        // Security requirement: If answers_hidden is true and not force-revealed, mask correct answers!
        boolean showAnswers = forceIncludeAnswers || !Boolean.TRUE.equals(exam.getAnswersHidden());

        List<Question> questions = questionRepository.findByExamIdOrderByOrderNoAsc(examId);
        if (questions.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> questionIds = questions.stream().map(Question::getId).collect(Collectors.toList());
        List<QuestionOption> allOptions = questionOptionRepository.findByQuestionIdInOrderByOrderNoAsc(questionIds);

        Map<Long, List<QuestionOption>> optionsByQuestion = allOptions.stream()
                .collect(Collectors.groupingBy(QuestionOption::getQuestionId));

        return questions.stream()
                .map(q -> QuestionDto.from(q, optionsByQuestion.getOrDefault(q.getId(), Collections.emptyList()), showAnswers))
                .collect(Collectors.toList());
    }

    @Transactional
    public List<QuestionDto> saveQuestions(Long examId, List<QuestionDto> questionDtos, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi có ID: " + examId));

        verifyOwnership(exam, teacherId);

        if (!"DRAFT".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể chỉnh sửa câu hỏi khi bài thi ở trạng thái DRAFT");
        }

        // Load existing questions & options before replacing so masked answers can be preserved
        List<Question> oldQuestions = questionRepository.findByExamIdOrderByOrderNoAsc(examId);
        Map<Long, Question> oldQuestionMap = oldQuestions.stream()
                .collect(Collectors.toMap(Question::getId, q -> q));
        Map<Long, QuestionOption> oldOptionMap = new HashMap<>();
        if (!oldQuestions.isEmpty()) {
            List<Long> oldQuestionIds = oldQuestions.stream().map(Question::getId).collect(Collectors.toList());
            List<QuestionOption> allOldOptions = questionOptionRepository.findByQuestionIdInOrderByOrderNoAsc(oldQuestionIds);
            for (QuestionOption opt : allOldOptions) {
                oldOptionMap.put(opt.getId(), opt);
            }
        }

        if (questionDtos == null || questionDtos.isEmpty()) {
            for (Question q : oldQuestions) {
                questionOptionRepository.deleteByQuestionId(q.getId());
            }
            questionRepository.deleteByExamId(examId);
            return Collections.emptyList();
        }

        boolean answersHidden = Boolean.TRUE.equals(exam.getAnswersHidden());

        // Restore any masked fields from DB and validate sequentially from question 1..N before deleting
        int validateOrder = 1;
        for (QuestionDto qDto : questionDtos) {
            Question oldQ = qDto.getId() != null ? oldQuestionMap.get(qDto.getId()) : null;
            if (oldQ != null && answersHidden) {
                if (qDto.getReferenceAnswer() == null) {
                    qDto.setReferenceAnswer(oldQ.getReferenceAnswer());
                }
                if (qDto.getOptions() != null) {
                    for (QuestionOptionDto optDto : qDto.getOptions()) {
                        if (optDto.getIsCorrect() == null && optDto.getId() != null) {
                            QuestionOption oldOpt = oldOptionMap.get(optDto.getId());
                            if (oldOpt != null && oldOpt.getQuestionId().equals(oldQ.getId())) {
                                optDto.setIsCorrect(oldOpt.getIsCorrect());
                            }
                        }
                    }
                }
            }
            validateQuestionDto(qDto, validateOrder++);
        }

        // Delete existing questions & options for clean replacement
        for (Question q : oldQuestions) {
            questionOptionRepository.deleteByQuestionId(q.getId());
        }
        questionRepository.deleteByExamId(examId);

        List<QuestionDto> savedDtos = new ArrayList<>();
        int orderNo = 1;

        for (QuestionDto qDto : questionDtos) {
            String kind = qDto.getKind().trim().toUpperCase();
            String refAnswer = (qDto.getReferenceAnswer() != null && !qDto.getReferenceAnswer().trim().isEmpty())
                    ? qDto.getReferenceAnswer()
                    : null;

            Question question = Question.builder()
                    .examId(examId)
                    .kind(kind)
                    .content(qDto.getContent().trim())
                    .points(qDto.getPoints() != null ? qDto.getPoints() : new BigDecimal("1.00"))
                    .orderNo(orderNo++)
                    .referenceAnswer(refAnswer)
                    .build();
            question = questionRepository.save(question);

            List<QuestionOption> savedOptions = new ArrayList<>();
            if (!"ESSAY".equals(kind) && qDto.getOptions() != null && !qDto.getOptions().isEmpty()) {
                int optOrder = 1;
                for (QuestionOptionDto optDto : qDto.getOptions()) {
                    QuestionOption opt = QuestionOption.builder()
                            .questionId(question.getId())
                            .content(optDto.getContent().trim())
                            .isCorrect(Boolean.TRUE.equals(optDto.getIsCorrect()))
                            .pinLast(Boolean.TRUE.equals(optDto.getPinLast()))
                            .orderNo(optOrder++)
                            .build();
                    savedOptions.add(questionOptionRepository.save(opt));
                }
            }

            savedDtos.add(QuestionDto.from(question, savedOptions, !answersHidden));
        }

        return savedDtos;
    }

    @Transactional
    public QuestionDto saveQuestion(Long examId, QuestionDto dto, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi có ID: " + examId));

        verifyOwnership(exam, teacherId);

        if (!"DRAFT".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể chỉnh sửa câu hỏi khi bài thi ở trạng thái DRAFT");
        }

        boolean answersHidden = Boolean.TRUE.equals(exam.getAnswersHidden());
        Question question;
        Map<Long, QuestionOption> oldOptionMap = Collections.emptyMap();

        if (dto.getId() != null) {
            question = questionRepository.findByIdAndExamId(dto.getId(), examId)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy câu hỏi có ID: " + dto.getId()));
            List<QuestionOption> oldOpts = questionOptionRepository.findByQuestionIdOrderByOrderNoAsc(question.getId());
            oldOptionMap = oldOpts.stream().collect(Collectors.toMap(QuestionOption::getId, o -> o));

            if (answersHidden) {
                if (dto.getReferenceAnswer() == null) {
                    dto.setReferenceAnswer(question.getReferenceAnswer());
                }
                if (dto.getOptions() != null) {
                    for (QuestionOptionDto optDto : dto.getOptions()) {
                        if (optDto.getIsCorrect() == null && optDto.getId() != null) {
                            QuestionOption oldOpt = oldOptionMap.get(optDto.getId());
                            if (oldOpt != null) {
                                optDto.setIsCorrect(oldOpt.getIsCorrect());
                            }
                        }
                    }
                }
            }
        } else {
            int nextOrder = questionRepository.countByExamId(examId) + 1;
            question = new Question();
            question.setExamId(examId);
            question.setOrderNo(dto.getOrderNo() != null ? dto.getOrderNo() : nextOrder);
        }

        int orderNo = question.getOrderNo() != null ? question.getOrderNo() : 1;
        validateQuestionDto(dto, orderNo);

        if (dto.getId() != null) {
            questionOptionRepository.deleteByQuestionId(question.getId());
        }

        String kind = dto.getKind().trim().toUpperCase();
        String refAnswer = (dto.getReferenceAnswer() != null && !dto.getReferenceAnswer().trim().isEmpty())
                ? dto.getReferenceAnswer()
                : null;

        question.setKind(kind);
        question.setContent(dto.getContent().trim());
        question.setPoints(dto.getPoints() != null ? dto.getPoints() : new BigDecimal("1.00"));
        question.setReferenceAnswer(refAnswer);
        question = questionRepository.save(question);

        List<QuestionOption> savedOptions = new ArrayList<>();
        if (!"ESSAY".equals(kind) && dto.getOptions() != null && !dto.getOptions().isEmpty()) {
            int optOrder = 1;
            for (QuestionOptionDto optDto : dto.getOptions()) {
                QuestionOption opt = QuestionOption.builder()
                        .questionId(question.getId())
                        .content(optDto.getContent().trim())
                        .isCorrect(Boolean.TRUE.equals(optDto.getIsCorrect()))
                        .pinLast(Boolean.TRUE.equals(optDto.getPinLast()))
                        .orderNo(optOrder++)
                        .build();
                savedOptions.add(questionOptionRepository.save(opt));
            }
        }

        return QuestionDto.from(question, savedOptions, !answersHidden);
    }

    @Transactional
    public void deleteQuestion(Long examId, Long questionId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi có ID: " + examId));

        verifyOwnership(exam, teacherId);

        if (!"DRAFT".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể xoá câu hỏi khi bài thi ở trạng thái DRAFT");
        }

        Question question = questionRepository.findByIdAndExamId(questionId, examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy câu hỏi có ID: " + questionId));

        questionOptionRepository.deleteByQuestionId(question.getId());
        questionRepository.delete(question);

        // Normalize order_no
        List<Question> remaining = questionRepository.findByExamIdOrderByOrderNoAsc(examId);
        int ord = 1;
        for (Question q : remaining) {
            q.setOrderNo(ord++);
            questionRepository.save(q);
        }
    }

    @Transactional
    public void reorderQuestions(Long examId, List<Long> questionIds, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi có ID: " + examId));

        verifyOwnership(exam, teacherId);

        if (!"DRAFT".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể sắp xếp lại câu hỏi khi bài thi ở trạng thái DRAFT");
        }

        List<Question> questions = questionRepository.findByExamIdOrderByOrderNoAsc(examId);
        Map<Long, Question> map = questions.stream().collect(Collectors.toMap(Question::getId, q -> q));

        int newOrder = 1;
        for (Long qid : questionIds) {
            Question q = map.get(qid);
            if (q != null) {
                q.setOrderNo(newOrder++);
                questionRepository.save(q);
            }
        }
    }

    // --- Reveal Answers Endpoint [AGENT-ADDED NEW-007] ---

    @Transactional
    public List<QuestionDto> revealAnswers(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi có ID: " + examId));

        verifyOwnership(exam, teacherId);

        // Save audit log
        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("REVEAL_EXAM_ANSWERS")
                .entity("EXAM")
                .entityId(examId)
                .detail("Giảng viên ID " + teacherId + " yêu cầu xem đáp án đúng của bài thi ID " + examId)
                .build());

        // Return questions with unmasked answers
        return getQuestions(examId, teacherId, true);
    }

    // --- Publish / Unpublish ---

    @Transactional
    public ExamDto publishExam(Long examId, Integer geoRadiusM, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi có ID: " + examId));

        verifyOwnership(exam, teacherId);

        if (!"DRAFT".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể xuất bản bài thi đang ở trạng thái DRAFT");
        }

        int questionCount = questionRepository.countByExamId(examId);
        if (questionCount == 0) {
            throw new AppException(ErrorCode.STATE_INVALID, "Không thể xuất bản bài thi chưa có câu hỏi nào");
        }

        if (geoRadiusM != null) {
            exam.setGeoRadiusM(geoRadiusM);
        }

        if (Boolean.TRUE.equals(exam.getGeoRequired()) && (exam.getGeoLat() == null || exam.getGeoLng() == null)) {
            throw new AppException(ErrorCode.STATE_INVALID, "Bài thi bắt buộc bật định vị GPS nhưng chưa được thiết lập toạ độ phòng thi");
        }

        if (exam.getJoinToken() == null) {
            exam.setJoinToken(generateSecureHex(16));
        }

        if (Boolean.TRUE.equals(exam.getAllowManualCode()) && appProperties.isJoinByCodeEnabled()) {
            exam.setJoinCode(joinCodeService.allocateCode(com.qrattend.join.JoinCodeService.KIND_EXAM, exam.getId()));
        } else {
            joinCodeService.releaseCode(com.qrattend.join.JoinCodeService.KIND_EXAM, exam.getId());
            exam.setJoinCode(null);
        }

        exam.setStatus("PUBLISHED");
        exam = examRepository.save(exam);

        return populateExamDto(exam);
    }

    @Transactional
    public ExamDto unpublishExam(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi có ID: " + examId));

        verifyOwnership(exam, teacherId);

        if (!"PUBLISHED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể huỷ xuất bản khi bài thi đang ở trạng thái PUBLISHED");
        }

        joinCodeService.releaseCode(com.qrattend.join.JoinCodeService.KIND_EXAM, exam.getId());

        exam.setStatus("DRAFT");
        exam.setJoinToken(null);
        exam.setJoinCode(null);

        exam = examRepository.save(exam);
        recalculateExamAttempts(exam);
        return populateExamDto(exam);
    }

    // --- QR Code ---

    @Transactional(readOnly = true)
    public ExamQrResponse getQrInfo(Long examId, Long teacherId, jakarta.servlet.http.HttpServletRequest httpRequest) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi có ID: " + examId));

        verifyOwnership(exam, teacherId);

        if (exam.getJoinToken() == null) {
            throw new AppException(ErrorCode.STATE_INVALID, "Bài thi chưa được xuất bản nên chưa có mã QR");
        }

        AppProperties.ResolvedBaseUrl resolved = appProperties.resolvePublicBaseUrl(httpRequest);
        String joinUrl = resolved.baseUrl() + "/e/" + exam.getJoinToken();
        String exposedJoinCode = (Boolean.TRUE.equals(exam.getAllowManualCode()) && appProperties.isJoinByCodeEnabled())
                ? exam.getJoinCode() : null;

        return ExamQrResponse.builder()
                .joinUrl(joinUrl)
                .joinCode(exposedJoinCode)
                .joinToken(exam.getJoinToken())
                .allowManualCode(exam.getAllowManualCode())
                .roomLabel(exam.getRoomLabel())
                .warning(resolved.warning())
                .build();
    }

    @Transactional(readOnly = true)
    public ExamQrResponse getQrInfo(Long examId, Long teacherId) {
        return getQrInfo(examId, teacherId, null);
    }

    public byte[] generateQrCodePng(String text, int width, int height) {
        try {
            QRCodeWriter qrCodeWriter = new QRCodeWriter();
            BitMatrix bitMatrix = qrCodeWriter.encode(text, BarcodeFormat.QR_CODE, width, height);
            ByteArrayOutputStream pngOutputStream = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", pngOutputStream);
            return pngOutputStream.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi sinh ảnh QR thi: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể sinh mã QR thi: " + e.getMessage());
        }
    }

    // --- Student Preview [AGENT-ADDED NEW-011] ---

    @Transactional(readOnly = true)
    public ExamPreviewDto getPreview(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi có ID: " + examId));

        verifyOwnership(exam, teacherId);

        List<QuestionDto> questions = getQuestions(examId, teacherId, false);

        return ExamPreviewDto.builder()
                .id(exam.getId())
                .title(exam.getTitle())
                .description(exam.getDescription())
                .type(exam.getType())
                .durationMinutes(exam.getDurationMinutes())
                .maxScore(exam.getMaxScore())
                .requireFullscreen(exam.getRequireFullscreen())
                .questionCount(questions.size())
                .questions(questions)
                .build();
    }

    // --- Excel Question Import [AGENT-ADDED NEW-010] ---

    @Transactional
    public List<QuestionDto> importQuestionsFromExcel(Long examId, MultipartFile file, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi có ID: " + examId));

        verifyOwnership(exam, teacherId);

        if (!"DRAFT".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể nhập câu hỏi khi bài thi ở trạng thái DRAFT");
        }

        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Tệp Excel không được để trống");
        }

        List<QuestionDto> importedQuestions = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        try (InputStream is = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(is)) {

            Sheet sheet = workbook.getSheetAt(0);
            int rowCount = sheet.getPhysicalNumberOfRows();

            if (rowCount <= 1) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Tệp Excel không có dòng dữ liệu câu hỏi nào");
            }

            int currentOrder = questionRepository.countByExamId(examId) + 1;

            // Row 0 is header. Start from row 1.
            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;

                String kindStr = getCellString(row.getCell(0));
                String content = getCellString(row.getCell(1));

                if (content.isEmpty()) {
                    continue; // Skip blank line
                }

                // Parse Kind
                String kind = "SINGLE";
                if (kindStr.toUpperCase().contains("MULTIPLE") || kindStr.toLowerCase().contains("nhiều")) {
                    kind = "MULTIPLE";
                } else if (kindStr.toUpperCase().contains("ESSAY") || kindStr.toLowerCase().contains("tự luận")) {
                    kind = "ESSAY";
                }

                // Parse Points
                BigDecimal points = new BigDecimal("1.00");
                Cell pointsCell = row.getCell(2);
                if (pointsCell != null) {
                    if (pointsCell.getCellType() == CellType.NUMERIC) {
                        points = BigDecimal.valueOf(pointsCell.getNumericCellValue());
                    } else {
                        String ptsStr = getCellString(pointsCell);
                        if (!ptsStr.isEmpty()) {
                            try {
                                points = new BigDecimal(ptsStr.replace(",", "."));
                            } catch (Exception ignored) {}
                        }
                    }
                }

                // Options (Cols 3, 4, 5, 6 for A, B, C, D)
                List<QuestionOptionDto> options = new ArrayList<>();
                if (!"ESSAY".equals(kind)) {
                    String optA = getCellString(row.getCell(3));
                    String optB = getCellString(row.getCell(4));
                    String optC = getCellString(row.getCell(5));
                    String optD = getCellString(row.getCell(6));

                    String correctStr = getCellString(row.getCell(7)).toUpperCase();
                    String pinLastStr = getCellString(row.getCell(8)).toUpperCase();

                    String[] rawOpts = new String[]{optA, optB, optC, optD};
                    char[] optLetters = new char[]{'A', 'B', 'C', 'D'};

                    for (int i = 0; i < rawOpts.length; i++) {
                        String optText = rawOpts[i];
                        if (!optText.isEmpty()) {
                            char letter = optLetters[i];
                            boolean isCorrect = correctStr.contains(String.valueOf(letter)) || correctStr.contains(String.valueOf(i + 1));
                            boolean pinLast = pinLastStr.contains(String.valueOf(letter)) || (i == 3 && (pinLastStr.contains("TRUE") || pinLastStr.contains("1") || pinLastStr.contains("CÓ")));

                            options.add(QuestionOptionDto.builder()
                                    .content(optText)
                                    .isCorrect(isCorrect)
                                    .pinLast(pinLast)
                                    .orderNo(i + 1)
                                    .build());
                        }
                    }

                    if (options.size() < 2) {
                        errors.add("Dòng " + (r + 1) + ": Câu hỏi trắc nghiệm phải có ít nhất 2 phương án trả lời");
                        continue;
                    }

                    long correctCount = options.stream().filter(o -> Boolean.TRUE.equals(o.getIsCorrect())).count();
                    if (correctCount == 0) {
                        errors.add("Dòng " + (r + 1) + ": Chưa chỉ định đáp án đúng (cột H) cho câu hỏi: " + (content.length() > 30 ? content.substring(0, 30) + "..." : content));
                        continue;
                    }
                    if ("SINGLE".equals(kind) && correctCount > 1) {
                        errors.add("Dòng " + (r + 1) + ": Câu hỏi SINGLE chỉ được chọn 1 đáp án đúng (cột H)");
                        continue;
                    }
                }

                String refAnswer = getCellString(row.getCell(9));

                QuestionDto qDto = QuestionDto.builder()
                        .kind(kind)
                        .content(content)
                        .points(points)
                        .orderNo(currentOrder++)
                        .referenceAnswer(refAnswer.isEmpty() ? null : refAnswer)
                        .options(options)
                        .build();

                importedQuestions.add(qDto);
            }

        } catch (AppException ae) {
            throw ae;
        } catch (Exception e) {
            log.error("Lỗi khi đọc file Excel câu hỏi: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Lỗi đọc tệp Excel: " + e.getMessage());
        }

        if (!errors.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, String.join("; ", errors));
        }

        if (importedQuestions.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Không tìm thấy câu hỏi hợp lệ nào trong tệp Excel");
        }

        // Save imported questions
        List<QuestionDto> savedQuestions = new ArrayList<>();
        for (QuestionDto qDto : importedQuestions) {
            savedQuestions.add(saveQuestion(examId, qDto, teacherId));
        }

        return savedQuestions;
    }

    private String getCellString(Cell cell) {
        if (cell == null) return "";
        if (cell.getCellType() == CellType.STRING) {
            return cell.getStringCellValue().trim();
        } else if (cell.getCellType() == CellType.NUMERIC) {
            double val = cell.getNumericCellValue();
            if (val == Math.floor(val)) {
                return String.valueOf((long) val);
            }
            return String.valueOf(val);
        } else if (cell.getCellType() == CellType.BOOLEAN) {
            return String.valueOf(cell.getBooleanCellValue());
        }
        return "";
    }

    // --- Helpers ---

    private void validateQuestionDto(QuestionDto qDto, int orderNo) {
        if (qDto.getContent() == null || qDto.getContent().trim().isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Câu số " + orderNo + ": Nội dung câu hỏi không được để trống");
        }
        String kind = qDto.getKind() != null ? qDto.getKind().trim().toUpperCase() : "SINGLE";
        if (!"SINGLE".equals(kind) && !"MULTIPLE".equals(kind) && !"ESSAY".equals(kind)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Câu số " + orderNo + ": Loại câu hỏi không hợp lệ (SINGLE, MULTIPLE, ESSAY)");
        }
        if (!"ESSAY".equals(kind)) {
            if (qDto.getOptions() == null || qDto.getOptions().size() < 2) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Câu số " + orderNo + ": Câu hỏi trắc nghiệm phải có ít nhất 2 đáp án");
            }
            for (QuestionOptionDto opt : qDto.getOptions()) {
                if (opt.getContent() == null || opt.getContent().trim().isEmpty()) {
                    throw new AppException(ErrorCode.VALIDATION_ERROR, "Câu số " + orderNo + ": Nội dung phương án không được để trống");
                }
            }
            long correctCount = qDto.getOptions().stream()
                    .filter(o -> Boolean.TRUE.equals(o.getIsCorrect()))
                    .count();
            if (correctCount == 0) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Câu số " + orderNo + ": Chưa chọn đáp án đúng");
            }
            if ("SINGLE".equals(kind) && correctCount > 1) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Câu số " + orderNo + ": Câu hỏi chọn 1 đáp án chỉ được chọn tối đa 1 đáp án đúng");
            }
        }
    }

    private void verifyOwnership(Exam exam, Long teacherId) {
        if (teacherId == null) return;
        if (!exam.getCreatedBy().equals(teacherId)) {
            CourseSection cs = courseSectionRepository.findById(exam.getCourseSectionId()).orElse(null);
            if (cs == null || !cs.getTeacherId().equals(teacherId)) {
                throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền quản lý bài thi của giảng viên khác");
            }
        }
    }

    private ExamDto populateExamDto(Exam e) {
        ExamDto dto = ExamDto.from(e);
        dto.setQuestionCount(questionRepository.countByExamId(e.getId()));

        courseSectionRepository.findById(e.getCourseSectionId()).ifPresent(cs -> {
            dto.setCourseSectionName("Lớp học phần #" + cs.getId() + " (" + cs.getTerm() + ")");
            subjectRepository.findById(cs.getSubjectId()).ifPresent(s -> {
                dto.setSubjectName(s.getName());
                dto.setCourseSectionName(s.getName() + " (" + cs.getTerm() + ")");
            });
            classGroupRepository.findById(cs.getClassId()).ifPresent(cg -> {
                dto.setClassName(cg.getName());
            });
        });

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
            if (!examRepository.existsByJoinCodeAndStatusAndDeletedAtIsNull(codeStr, "PUBLISHED")) {
                return codeStr;
            }
        }
        return String.valueOf(100000 + secureRandom.nextInt(900000));
    }
}
