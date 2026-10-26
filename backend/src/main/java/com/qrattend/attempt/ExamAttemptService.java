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
import com.qrattend.common.TimeUtil;
import com.qrattend.exam.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    private final AttendanceScoreService attendanceScoreService;
    private final GeoService geoService;
    private final ShuffleService shuffleService;
    private final ExamRealtimePublisher realtimePublisher;

    private final SecureRandom secureRandom = new SecureRandom();

    // --- Public Exam Info & Join Flow ---

    @Transactional(readOnly = true)
    public PublicExamInfoDto getPublicExamInfo(String tokenOrCode) {
        Exam exam = findExamByTokenOrCode(tokenOrCode);

        CourseSection cs = courseSectionRepository.findById(exam.getCourseSectionId()).orElse(null);
        String courseSectionName = "Lớp học phần";
        if (cs != null) {
            Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
            ClassGroup cg = classGroupRepository.findById(cs.getClassId()).orElse(null);
            courseSectionName = (subject != null ? subject.getName() : "") + " - " + (cg != null ? cg.getName() : "");
        }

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
                .serverNow(TimeUtil.now())
                .courseSectionName(courseSectionName)
                .build();
    }

    @Transactional
    public JoinExamResponse joinExam(String tokenOrCode, JoinExamRequest request, String ipAddress, String userAgent) {
        Exam exam = findExamByTokenOrCode(tokenOrCode);

        // 1. Status validation
        if ("DRAFT".equals(exam.getStatus()) || "ENDED".equals(exam.getStatus())
                || "GRADING".equals(exam.getStatus()) || "FINALIZED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.EXAM_NOT_OPEN, "Bài thi chưa mở hoặc đã kết thúc");
        }

        // 2. Late join cutoff check if RUNNING
        if ("RUNNING".equals(exam.getStatus()) && exam.getStartedAt() != null) {
            int lateMinutes = exam.getLateJoinMinutes() != null ? exam.getLateJoinMinutes() : 5;
            if (TimeUtil.now().isAfter(exam.getStartedAt().plusMinutes(lateMinutes))) {
                throw new AppException(ErrorCode.EXAM_LATE_ENTRY,
                        "Đã quá thời gian cho phép vào thi muộn (" + lateMinutes + " phút)");
            }
        }

        // 3. Roster validation
        CourseSection cs = courseSectionRepository.findById(exam.getCourseSectionId()).orElse(null);
        String studentCode = request.getStudentCode().trim().toUpperCase();
        Optional<Student> studentOpt = studentRepository.findByStudentCodeIgnoreCase(studentCode);

        boolean inRoster = false;
        Long studentId = null;
        String fullName = null;

        if (studentOpt.isPresent()) {
            Student s = studentOpt.get();
            studentId = s.getId();
            fullName = s.getFullName();
            if (cs != null) {
                inRoster = classStudentRepository.existsByIdClassIdAndIdStudentId(cs.getClassId(), studentId);
            }
        }

        if (!inRoster && !Boolean.TRUE.equals(exam.getAllowUnlisted())) {
            throw new AppException(ErrorCode.FORBIDDEN,
                    "Sinh viên " + studentCode + " không có tên trong danh sách lớp học phần này");
        }
        if (fullName == null || fullName.isBlank()) {
            fullName = request.getFullName() != null ? request.getFullName().trim() : studentCode;
        }

        // 4. Ban check from attendance
        if (cs != null && attendanceScoreService.isStudentBanned(cs.getId(), studentCode)) {
            throw new AppException(ErrorCode.EXAM_BANNED,
                    "Sinh viên " + studentCode + " bị cấm thi môn học này do vắng quá số buổi quy định");
        }

        // 5. Check existing attempt for (examId, studentCode)
        Optional<ExamAttempt> existingOpt = examAttemptRepository.findByExamIdAndStudentCode(exam.getId(), studentCode);
        if (existingOpt.isPresent()) {
            ExamAttempt existing = existingOpt.get();

            if ("SUBMITTED".equals(existing.getStatus())) {
                throw new AppException(ErrorCode.ALREADY_SUBMITTED, "Sinh viên đã nộp bài thi này");
            }
            if ("DENIED".equals(existing.getStatus())) {
                throw new AppException(ErrorCode.ENTRY_DENIED, "Lượt thi đã bị giám thị từ chối");
            }

            // Verify device
            if (existing.getDeviceId() != null && !existing.getDeviceId().equals(request.getDeviceId().trim())) {
                throw new AppException(ErrorCode.DEVICE_MISMATCH,
                        "Không thể vào thi trên thiết bị khác. Vui lòng liên hệ giảng viên.");
            }

            // Resume attempt on same device
            String rawToken = generateRawToken();
            existing.setTokenHash(HashUtil.sha256Hex(rawToken));
            existing.setIpAddress(ipAddress);
            existing.setUserAgent(userAgent);
            existing.setOnline(true);
            existing.setLastHeartbeatAt(TimeUtil.now());
            examAttemptRepository.save(existing);

            return JoinExamResponse.builder()
                    .attemptToken(rawToken)
                    .attempt(toInfoDto(existing, exam, false))
                    .build();
        }

        // 6. Geofence evaluation
        String geoFlag = "OK";
        String status = "JOINED";
        Integer distanceM = null;

        if (Boolean.TRUE.equals(exam.getGeoRequired())) {
            int radius = exam.getGeoRadiusM() != null ? exam.getGeoRadiusM() : 20;
            int maxAccuracy = exam.getGeoMaxAccuracyM() != null ? exam.getGeoMaxAccuracyM() : 30;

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

        // 7. Create new attempt
        String rawToken = generateRawToken();
        String tokenHash = HashUtil.sha256Hex(rawToken);
        String lookupCode = generateLookupCode();

        ExamAttempt attempt = ExamAttempt.builder()
                .examId(exam.getId())
                .studentId(studentId)
                .studentCode(studentCode)
                .fullName(fullName != null ? fullName : (request.getFullName() != null ? request.getFullName().trim() : studentCode))
                .isGuest(!inRoster)
                .status(status)
                .tokenHash(tokenHash)
                .lookupCode(lookupCode)
                .deviceId(request.getDeviceId().trim())
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .lat(request.getLat())
                .lng(request.getLng())
                .accuracyM(request.getAccuracyM())
                .distanceM(distanceM)
                .geoFlag(geoFlag)
                .geoOverride(false)
                .joinedAt(TimeUtil.now())
                .online(true)
                .lastHeartbeatAt(TimeUtil.now())
                .extraMinutes(0)
                .answeredCount(0)
                .violationCount(0)
                .gradingStatus("NONE")
                .build();

        attempt = examAttemptRepository.save(attempt);

        // 8. Realtime lobby broadcast
        LobbyStudentDto lobbyDto = toLobbyDto(attempt);
        if ("JOINED".equals(status)) {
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
        if (!"HOLD".equals(attempt.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Lượt thi không ở trạng thái chờ vị trí (HOLD)");
        }

        Exam exam = examRepository.findByIdAndDeletedAtIsNull(attempt.getExamId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        attempt.setLat(req.getLat());
        attempt.setLng(req.getLng());
        attempt.setAccuracyM(req.getAccuracyM());

        int radius = exam.getGeoRadiusM() != null ? exam.getGeoRadiusM() : 20;
        int maxAccuracy = exam.getGeoMaxAccuracyM() != null ? exam.getGeoMaxAccuracyM() : 30;

        GeoService.LocationEvaluation eval = geoService.evaluate(
                exam.getGeoLat(), exam.getGeoLng(), radius, maxAccuracy,
                req.getLat(), req.getLng(), req.getAccuracyM());

        attempt.setDistanceM(eval.getDistanceM());

        if (eval.getStatus() == GeoService.LocationStatus.OK) {
            attempt.setGeoFlag("OK");
            attempt.setStatus("JOINED");
            realtimePublisher.publishStudentJoined(exam.getId(), toLobbyDto(attempt));
            realtimePublisher.sendEntryApproved(attempt.getId());
        } else {
            attempt.setGeoFlag(eval.getFlag() != null ? eval.getFlag() : "OUT_OF_RANGE");
            realtimePublisher.publishStudentHold(exam.getId(), toLobbyDto(attempt));
        }

        attempt = examAttemptRepository.save(attempt);
        return toInfoDto(attempt, exam, false);
    }

    // --- Student Exam Taking Flow ---

    @Transactional
    public AttemptInfoDto getAttemptInfo(ExamAttempt attempt) {
        // Refresh from DB
        attempt = examAttemptRepository.findById(attempt.getId()).orElse(attempt);
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(attempt.getExamId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        // If HOLD or DENIED: return status only, NO questions
        if ("HOLD".equals(attempt.getStatus()) || "DENIED".equals(attempt.getStatus())) {
            return toInfoDto(attempt, exam, false);
        }

        // If JOINED:
        if ("JOINED".equals(attempt.getStatus())) {
            // If exam is still waiting to start (PUBLISHED): return lobby info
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

            // Shuffle questions and options
            List<Question> questions = questionRepository.findByExamIdOrderByOrderNoAsc(exam.getId());
            List<QuestionOption> options = questionOptionRepository.findByExamId(exam.getId());
            Map<Long, List<QuestionOption>> optionsByQuestion = options.stream()
                    .collect(Collectors.groupingBy(QuestionOption::getQuestionId));

            shuffleService.shuffleForAttempt(attempt, exam, questions, optionsByQuestion);
            attempt = examAttemptRepository.save(attempt);

            realtimePublisher.publishAttemptUpdated(exam.getId(), toLobbyDto(attempt));
            return toInfoDto(attempt, exam, true);
        }

        // If IN_PROGRESS:
        if ("IN_PROGRESS".equals(attempt.getStatus())) {
            // Lazy check if expired
            if (attempt.getExpiresAt() != null && TimeUtil.now().isAfter(attempt.getExpiresAt())) {
                submitExam(attempt, "TIME_UP");
                return toInfoDto(attempt, exam, false);
            }
            return toInfoDto(attempt, exam, true);
        }

        // If SUBMITTED:
        return toInfoDto(attempt, exam, false);
    }

    @Transactional
    public SaveAnswerResponse saveAnswer(ExamAttempt attempt, Long questionId, SaveAnswerRequest req) {
        attempt = examAttemptRepository.findById(attempt.getId()).orElse(attempt);

        if (!"IN_PROGRESS".equals(attempt.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Bài thi không ở trạng thái đang làm");
        }

        if (attempt.getExpiresAt() != null && TimeUtil.now().isAfter(attempt.getExpiresAt())) {
            submitExam(attempt, "TIME_UP");
            throw new AppException(ErrorCode.TIME_UP, "Thời gian làm bài đã kết thúc");
        }

        // Verify question belongs to exam
        Question q = questionRepository.findById(questionId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy câu hỏi"));
        if (!q.getExamId().equals(attempt.getExamId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "Câu hỏi không thuộc bài thi này");
        }

        Long currentAttemptId = attempt.getId();
        AttemptAnswer answer = attemptAnswerRepository
                .findByAttemptIdAndQuestionId(currentAttemptId, questionId)
                .orElseGet(() -> AttemptAnswer.builder()
                        .attemptId(currentAttemptId)
                        .questionId(questionId)
                        .build());

        if (req.getSelectedOptionIds() != null) {
            String str = req.getSelectedOptionIds().stream()
                    .map(String::valueOf)
                    .collect(Collectors.joining(","));
            answer.setSelectedOptionIds(str.isBlank() ? null : str);
        }

        if (req.getEssayText() != null) {
            answer.setEssayText(req.getEssayText());
        }

        attemptAnswerRepository.save(answer);

        int count = attemptAnswerRepository.countByAttemptId(attempt.getId());
        attempt.setAnsweredCount(count);
        attempt.setLastHeartbeatAt(TimeUtil.now());
        attempt.setOnline(true);
        examAttemptRepository.save(attempt);

        return SaveAnswerResponse.builder()
                .questionId(questionId)
                .answeredCount(count)
                .savedAt(TimeUtil.now())
                .build();
    }

    @Transactional
    public Map<String, Object> heartbeat(ExamAttempt attempt) {
        attempt = examAttemptRepository.findById(attempt.getId()).orElse(attempt);
        attempt.setLastHeartbeatAt(TimeUtil.now());
        attempt.setOnline(true);
        examAttemptRepository.save(attempt);

        return Map.of(
                "serverNow", TimeUtil.formatIso(TimeUtil.now()),
                "status", attempt.getStatus(),
                "expiresAt", attempt.getExpiresAt() != null ? TimeUtil.formatIso(attempt.getExpiresAt()) : ""
        );
    }

    @Transactional
    public SubmitExamResponse submitExam(ExamAttempt attempt, String reason) {
        attempt = examAttemptRepository.findById(attempt.getId()).orElse(attempt);

        Exam exam = examRepository.findByIdAndDeletedAtIsNull(attempt.getExamId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        // Idempotent: If already SUBMITTED, return existing submission result
        if ("SUBMITTED".equals(attempt.getStatus())) {
            return buildSubmitResponse(attempt, exam);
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
                .collect(Collectors.toMap(AttemptAnswer::getQuestionId, a -> a));

        BigDecimal mcqScore = BigDecimal.ZERO;
        int correctCount = 0;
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
                    correctCount++;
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
                    correctCount++;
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

    @Transactional
    public Exam endExam(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        if (!"RUNNING".equals(exam.getStatus()) && !"PUBLISHED".equals(exam.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể kết thúc khi bài thi đang RUNNING hoặc PUBLISHED");
        }

        exam.setStatus("ENDED");
        exam.setEndedAt(TimeUtil.now());

        // Auto-submit all IN_PROGRESS attempts
        List<ExamAttempt> inProgress = examAttemptRepository.findByExamIdAndStatus(examId, "IN_PROGRESS");
        for (ExamAttempt a : inProgress) {
            submitExam(a, "EXAM_ENDED");
            realtimePublisher.sendForceSubmit(a.getId(), "EXAM_ENDED");
        }

        // Reject all HOLD attempts
        List<ExamAttempt> onHold = examAttemptRepository.findByExamIdAndStatus(examId, "HOLD");
        for (ExamAttempt a : onHold) {
            a.setStatus("DENIED");
            examAttemptRepository.save(a);
            realtimePublisher.sendEntryDenied(a.getId());
        }

        // If purely MCQ, advance to GRADING immediately
        if (!"ESSAY".equalsIgnoreCase(exam.getType())) {
            exam.setStatus("GRADING");
        }

        exam = examRepository.save(exam);
        realtimePublisher.publishExamEnded(examId);
        return exam;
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

        List<ExamAttempt> inProgress = examAttemptRepository.findByExamIdAndStatus(examId, "IN_PROGRESS");
        for (ExamAttempt a : inProgress) {
            a.setExtraMinutes(a.getExtraMinutes() + minutes);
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

        ExamAttempt attempt = examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));

        if (!attempt.getExamId().equals(examId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Lượt thi không thuộc bài thi này");
        }

        if (!"HOLD".equals(attempt.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể duyệt khi lượt thi ở trạng thái HOLD");
        }

        attempt.setGeoOverride(true);
        attempt.setStatus("JOINED");
        attempt = examAttemptRepository.save(attempt);

        // Audit log
        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("OVERRIDE_EXAM_GEO")
                .entity("EXAM_ATTEMPT")
                .entityId(attemptId)
                .detail("Giảng viên cho phép sinh viên " + attempt.getStudentCode() + " vào thi dù vị trí không hợp lệ")
                .build());

        realtimePublisher.publishStudentJoined(examId, toLobbyDto(attempt));
        realtimePublisher.sendEntryApproved(attemptId);

        return toLobbyDto(attempt);
    }

    @Transactional
    public LobbyStudentDto denyEntry(Long examId, Long attemptId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        ExamAttempt attempt = examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));

        if (!attempt.getExamId().equals(examId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Lượt thi không thuộc bài thi này");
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
    public PublicResultResponse getPublicResult(String studentCode, String lookupCode) {
        if (studentCode == null || studentCode.isBlank() || lookupCode == null || lookupCode.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Bắt buộc nhập Mã sinh viên và Mã biên nhận");
        }

        String cleanCode = studentCode.trim().toUpperCase();
        String cleanLookup = lookupCode.trim().toUpperCase();

        // Find attempt by studentCode and lookupCode
        ExamAttempt attempt = examAttemptRepository.findByStudentCodeAndLookupCode(cleanCode, cleanLookup)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy kết quả bài thi phù hợp"));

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
                    .collect(Collectors.toMap(AttemptAnswer::getQuestionId, a -> a));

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
                .geoFlag(attempt.getGeoFlag())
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
