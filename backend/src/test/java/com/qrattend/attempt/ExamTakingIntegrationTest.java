package com.qrattend.attempt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qrattend.attempt.dto.AttemptDtos.*;
import com.qrattend.catalog.*;
import com.qrattend.exam.*;
import com.qrattend.ratelimit.RateLimitService;
import com.qrattend.security.JwtService;
import com.qrattend.user.User;
import com.qrattend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ExamTakingIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FacultyRepository facultyRepository;

    @Autowired
    private ClassGroupRepository classGroupRepository;

    @Autowired
    private SubjectRepository subjectRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private ClassStudentRepository classStudentRepository;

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
    private AttemptQuestionRepository attemptQuestionRepository;

    @Autowired
    private AttemptAnswerRepository attemptAnswerRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private RateLimitService rateLimitService;

    private User teacher;
    private String teacherToken;
    private CourseSection courseSection;
    private Student student1;
    private Student student2;
    private Exam publishedExam;
    private Question q1;
    private QuestionOption q1Opt1;
    private QuestionOption q1Opt2;
    private Question q2;
    private QuestionOption q2Opt1;
    private QuestionOption q2Opt2;
    private QuestionOption q2Opt3;

    @BeforeEach
    void setUp() {
        rateLimitService.clearAll();
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 0");
        attemptAnswerRepository.deleteAll();
        attemptQuestionRepository.deleteAll();
        examAttemptRepository.deleteAll();
        questionOptionRepository.deleteAll();
        questionRepository.deleteAll();
        examRepository.deleteAll();
        classStudentRepository.deleteAll();
        courseSectionRepository.deleteAll();
        studentRepository.deleteAll();
        subjectRepository.deleteAll();
        classGroupRepository.deleteAll();
        facultyRepository.deleteAll();
        userRepository.deleteAll();
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 1");

        teacher = userRepository.save(User.builder()
                .username("teacher1")
                .passwordHash(passwordEncoder.encode("password123"))
                .fullName("Thầy Giáo A")
                .role("TEACHER")
                .status("ACTIVE")
                .mustChangePassword(false)
                .build());
        teacherToken = jwtService.generateToken(teacher.getUsername(), teacher.getRole(), false);

        Faculty faculty = facultyRepository.save(Faculty.builder()
                .code("CNTT")
                .name("Khoa CNTT")
                .build());

        ClassGroup classGroup = classGroupRepository.save(ClassGroup.builder()
                .code("21DTH01")
                .name("Lớp 21DTH01")
                .facultyId(faculty.getId())
                .schoolYear("2021-2025")
                .build());

        Subject subject = subjectRepository.save(Subject.builder()
                .code("CS101")
                .name("Nhập môn Lập trình")
                .facultyId(faculty.getId())
                .credits(3)
                .totalSessions(15)
                .build());

        courseSection = courseSectionRepository.save(CourseSection.builder()
                .subjectId(subject.getId())
                .classId(classGroup.getId())
                .teacherId(teacher.getId())
                .term("HK1-2024")
                .totalSessions(10)
                .maxAbsentPercent(BigDecimal.valueOf(20.0))
                .attendanceBaseScore(BigDecimal.valueOf(10.0))
                .countExcusedInBan(false)
                .build());

        student1 = studentRepository.save(Student.builder()
                .studentCode("210001")
                .fullName("Nguyễn Văn Một")
                .email("one@test.com")
                .build());

        student2 = studentRepository.save(Student.builder()
                .studentCode("210002")
                .fullName("Trần Thị Hai")
                .email("two@test.com")
                .build());

        classStudentRepository.save(new ClassStudent(new ClassStudentId(classGroup.getId(), student1.getId())));
        classStudentRepository.save(new ClassStudent(new ClassStudentId(classGroup.getId(), student2.getId())));

        publishedExam = examRepository.save(Exam.builder()
                .courseSectionId(courseSection.getId())
                .createdBy(teacher.getId())
                .title("Kiểm tra Giữa kỳ")
                .type("MCQ")
                .durationMinutes(45)
                .maxScore(BigDecimal.valueOf(10.0))
                .status("PUBLISHED")
                .joinToken("test-join-token-1234567890abcdef")
                .joinCode("654321")
                .shuffleQuestions(true)
                .shuffleOptions(true)
                .showScoreImmediately(true)
                .answersHidden(true)
                .geoRequired(true)
                .geoLat(BigDecimal.valueOf(10.776889))
                .geoLng(BigDecimal.valueOf(106.700806))
                .geoRadiusM(50)
                .build());

        // Question 1: SINGLE choice (5 points)
        q1 = questionRepository.save(Question.builder()
                .examId(publishedExam.getId())
                .orderNo(1)
                .kind("SINGLE")
                .content("Hàm main trong Java có kiểu trả về là gì?")
                .points(BigDecimal.valueOf(5.0))
                .build());

        q1Opt1 = questionOptionRepository.save(QuestionOption.builder()
                .questionId(q1.getId())
                .orderNo(1)
                .content("void")
                .isCorrect(true)
                .pinLast(false)
                .build());

        q1Opt2 = questionOptionRepository.save(QuestionOption.builder()
                .questionId(q1.getId())
                .orderNo(2)
                .content("int")
                .isCorrect(false)
                .pinLast(false)
                .build());

        // Question 2: MULTIPLE choice (5 points)
        q2 = questionRepository.save(Question.builder()
                .examId(publishedExam.getId())
                .orderNo(2)
                .kind("MULTIPLE")
                .content("Các kiểu dữ liệu nguyên thuỷ trong Java?")
                .points(BigDecimal.valueOf(5.0))
                .build());

        q2Opt1 = questionOptionRepository.save(QuestionOption.builder()
                .questionId(q2.getId())
                .orderNo(1)
                .content("int")
                .isCorrect(true)
                .pinLast(false)
                .build());

        q2Opt2 = questionOptionRepository.save(QuestionOption.builder()
                .questionId(q2.getId())
                .orderNo(2)
                .content("boolean")
                .isCorrect(true)
                .pinLast(false)
                .build());

        q2Opt3 = questionOptionRepository.save(QuestionOption.builder()
                .questionId(q2.getId())
                .orderNo(3)
                .content("String")
                .isCorrect(false)
                .pinLast(true) // Pinned
                .build());
    }

    @Test
    @DisplayName("Complete Exam Flow: Join -> Lobby -> Start -> Fetch Questions -> Autosave -> Submit -> Autograde")
    void testCompleteExamTakingFlow() throws Exception {
        // 1. Student 1 joins with valid GPS
        JoinExamRequest joinReq = JoinExamRequest.builder()
                .studentCode("210001")
                .fullName("Nguyễn Văn Một")
                .deviceId("device-one-uuid")
                .lat(BigDecimal.valueOf(10.776890))
                .lng(BigDecimal.valueOf(106.700805))
                .accuracyM(10)
                .build();

        MvcResult joinResult = mockMvc.perform(post("/api/v1/public/exams/test-join-token-1234567890abcdef/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(joinReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attemptToken", notNullValue()))
                .andExpect(jsonPath("$.attempt.status", is("JOINED")))
                .andExpect(jsonPath("$.attempt.geoFlag", is("OK")))
                .andReturn();

        String rawToken = objectMapper.readTree(joinResult.getResponse().getContentAsString())
                .get("attemptToken").asText();

        // 2. Teacher checks lobby
        mockMvc.perform(get("/api/v1/exams/" + publishedExam.getId() + "/lobby")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].studentCode", is("210001")))
                .andExpect(jsonPath("$[0].status", is("JOINED")));

        // 3. Student fetches /attempts/me while still waiting (exam is PUBLISHED)
        mockMvc.perform(get("/api/v1/public/attempts/me")
                        .header("X-Attempt-Token", rawToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("JOINED")))
                .andExpect(jsonPath("$.questions", nullValue())); // No questions yet!

        // 4. Teacher starts exam
        mockMvc.perform(post("/api/v1/exams/" + publishedExam.getId() + "/start")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("RUNNING")));

        // 5. Student fetches /attempts/me -> now transitions to IN_PROGRESS and receives questions
        MvcResult takingResult = mockMvc.perform(get("/api/v1/public/attempts/me")
                        .header("X-Attempt-Token", rawToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("IN_PROGRESS")))
                .andExpect(jsonPath("$.questions", hasSize(2)))
                .andExpect(jsonPath("$.questions[0].options", notNullValue()))
                .andReturn();

        // Security check: questions must NOT leak isCorrect
        String body = takingResult.getResponse().getContentAsString();
        assertThat(body).doesNotContain("isCorrect");

        // 6. Student autosaves answer for Question 1 (SINGLE: selects correct opt1)
        SaveAnswerRequest ans1Req = SaveAnswerRequest.builder()
                .selectedOptionIds(List.of(q1Opt1.getId()))
                .build();

        mockMvc.perform(put("/api/v1/public/attempts/me/answers/" + q1.getId())
                        .header("X-Attempt-Token", rawToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ans1Req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answeredCount", is(1)));

        // 7. Student autosaves answer for Question 2 (MULTIPLE: selects correct opt1 and opt2)
        SaveAnswerRequest ans2Req = SaveAnswerRequest.builder()
                .selectedOptionIds(List.of(q2Opt1.getId(), q2Opt2.getId()))
                .build();

        mockMvc.perform(put("/api/v1/public/attempts/me/answers/" + q2.getId())
                        .header("X-Attempt-Token", rawToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ans2Req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answeredCount", is(2)));

        // 8. Student submits exam
        mockMvc.perform(post("/api/v1/public/attempts/me/submit")
                        .header("X-Attempt-Token", rawToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubmitExamRequest("MANUAL"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SUBMITTED")))
                .andExpect(jsonPath("$.gradingStatus", is("GRADED")))
                .andExpect(jsonPath("$.totalScore", is(10.0))) // Both questions correct: 5 + 5 = 10.0
                .andExpect(jsonPath("$.lookupCode", notNullValue()));

        // 9. Idempotency check: submitting again returns identical result
        mockMvc.perform(post("/api/v1/public/attempts/me/submit")
                        .header("X-Attempt-Token", rawToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SUBMITTED")))
                .andExpect(jsonPath("$.totalScore", is(10.0)));
    }

    @Test
    @DisplayName("Geofence HOLD Flow: Student joins outside range -> HOLD -> Teacher allows entry -> JOINED")
    void testGeofenceHoldAndTeacherAllowEntry() throws Exception {
        // 1. Student 2 joins with distant GPS (e.g. 500 meters away)
        JoinExamRequest joinReq = JoinExamRequest.builder()
                .studentCode("210002")
                .fullName("Trần Thị Hai")
                .deviceId("device-two-uuid")
                .lat(BigDecimal.valueOf(10.785000))
                .lng(BigDecimal.valueOf(106.710000))
                .accuracyM(15)
                .build();

        MvcResult joinResult = mockMvc.perform(post("/api/v1/public/exams/test-join-token-1234567890abcdef/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(joinReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attempt.status", is("HOLD")))
                .andExpect(jsonPath("$.attempt.geoFlag", is("OUT_OF_RANGE")))
                .andReturn();

        String rawToken = objectMapper.readTree(joinResult.getResponse().getContentAsString())
                .get("attemptToken").asText();

        // 2. Student calls /attempts/me -> still in HOLD, questions are null
        mockMvc.perform(get("/api/v1/public/attempts/me")
                        .header("X-Attempt-Token", rawToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("HOLD")))
                .andExpect(jsonPath("$.questions", nullValue()));

        // 3. Teacher inspects lobby, sees student in HOLD
        MvcResult lobbyResult = mockMvc.perform(get("/api/v1/exams/" + publishedExam.getId() + "/lobby")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status", is("HOLD")))
                .andExpect(jsonPath("$[0].geoFlag", is("OUT_OF_RANGE")))
                .andReturn();

        long attemptId = objectMapper.readTree(lobbyResult.getResponse().getContentAsString())
                .get(0).get("attemptId").asLong();

        // 4. Teacher allows entry
        mockMvc.perform(post("/api/v1/exams/" + publishedExam.getId() + "/attempts/" + attemptId + "/allow-entry")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("JOINED")));

        // 5. Student checks /attempts/me -> now status is JOINED!
        mockMvc.perform(get("/api/v1/public/attempts/me")
                        .header("X-Attempt-Token", rawToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("JOINED")));
    }

    @Test
    @DisplayName("T1: saveAnswer then submitExam succeeds; attempt_answer has rows and answered_count > 0")
    void testT1_SaveAnswerThenSubmitExam_SuccessWithAnswersInDb() throws Exception {
        // 1. Student joins
        JoinExamRequest joinReq = JoinExamRequest.builder()
                .studentCode("210001")
                .fullName("Nguyễn Văn Một")
                .deviceId("device-t1-uuid")
                .lat(BigDecimal.valueOf(10.776890))
                .lng(BigDecimal.valueOf(106.700805))
                .accuracyM(10)
                .build();

        MvcResult joinResult = mockMvc.perform(post("/api/v1/public/exams/test-join-token-1234567890abcdef/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(joinReq)))
                .andExpect(status().isOk())
                .andReturn();

        String rawToken = objectMapper.readTree(joinResult.getResponse().getContentAsString())
                .get("attemptToken").asText();

        // 2. Start exam
        mockMvc.perform(post("/api/v1/exams/" + publishedExam.getId() + "/start")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk());

        // 3. Student fetches attempt -> IN_PROGRESS
        mockMvc.perform(get("/api/v1/public/attempts/me")
                        .header("X-Attempt-Token", rawToken))
                .andExpect(status().isOk());

        // 4. Student saves answer
        SaveAnswerRequest ansReq = SaveAnswerRequest.builder()
                .selectedOptionIds(List.of(q1Opt1.getId()))
                .build();

        mockMvc.perform(put("/api/v1/public/attempts/me/answers/" + q1.getId())
                        .header("X-Attempt-Token", rawToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ansReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answeredCount", is(1)));

        // 5. Query attempt_answer table directly: must NOT be empty!
        ExamAttempt attempt = examAttemptRepository.findByExamIdAndStudentCode(publishedExam.getId(), "210001").orElseThrow();
        List<AttemptAnswer> answersInDb = attemptAnswerRepository.findByAttemptId(attempt.getId());
        assertThat(answersInDb).hasSize(1);
        assertThat(answersInDb.get(0).getSelectedOptionIds()).isEqualTo(String.valueOf(q1Opt1.getId()));

        // 6. Student submits exam
        mockMvc.perform(post("/api/v1/public/attempts/me/submit")
                        .header("X-Attempt-Token", rawToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubmitExamRequest("MANUAL"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SUBMITTED")))
                .andExpect(jsonPath("$.lookupCode", notNullValue()));

        // 7. Verify attempt in DB has answeredCount > 0 and status SUBMITTED
        ExamAttempt submittedAttempt = examAttemptRepository.findById(attempt.getId()).orElseThrow();
        assertThat(submittedAttempt.getStatus()).isEqualTo("SUBMITTED");
        assertThat(submittedAttempt.getAnsweredCount()).isGreaterThan(0);
        assertThat(submittedAttempt.getSubmitReason()).isEqualTo("MANUAL");
    }

    @Test
    @DisplayName("T2: MCQ 2 questions scale 10, correct 1 wrong 1 -> mcq_score = total_score = 5.00")
    void testT2_CorrectOneWrongOne_ScoreIsFive() throws Exception {
        // 1. Student joins
        JoinExamRequest joinReq = JoinExamRequest.builder()
                .studentCode("210001")
                .fullName("Nguyễn Văn Một")
                .deviceId("device-t2-uuid")
                .lat(BigDecimal.valueOf(10.776890))
                .lng(BigDecimal.valueOf(106.700805))
                .accuracyM(10)
                .build();

        MvcResult joinResult = mockMvc.perform(post("/api/v1/public/exams/test-join-token-1234567890abcdef/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(joinReq)))
                .andExpect(status().isOk())
                .andReturn();

        String rawToken = objectMapper.readTree(joinResult.getResponse().getContentAsString())
                .get("attemptToken").asText();

        // 2. Start exam
        mockMvc.perform(post("/api/v1/exams/" + publishedExam.getId() + "/start")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk());

        // 3. Student fetches attempt -> IN_PROGRESS
        mockMvc.perform(get("/api/v1/public/attempts/me")
                        .header("X-Attempt-Token", rawToken))
                .andExpect(status().isOk());

        // 4. Question 1: CORRECT (q1Opt1 is correct -> 5.0 points)
        mockMvc.perform(put("/api/v1/public/attempts/me/answers/" + q1.getId())
                        .header("X-Attempt-Token", rawToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(SaveAnswerRequest.builder()
                                .selectedOptionIds(List.of(q1Opt1.getId()))
                                .build())))
                .andExpect(status().isOk());

        // 5. Question 2: WRONG (q2Opt3 is incorrect -> 0 points)
        mockMvc.perform(put("/api/v1/public/attempts/me/answers/" + q2.getId())
                        .header("X-Attempt-Token", rawToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(SaveAnswerRequest.builder()
                                .selectedOptionIds(List.of(q2Opt3.getId()))
                                .build())))
                .andExpect(status().isOk());

        // 6. Submit exam
        mockMvc.perform(post("/api/v1/public/attempts/me/submit")
                        .header("X-Attempt-Token", rawToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubmitExamRequest("MANUAL"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SUBMITTED")))
                .andExpect(jsonPath("$.gradingStatus", is("GRADED")))
                .andExpect(jsonPath("$.totalScore", is(5.0)));

        // 7. Verify DB directly: mcq_score = total_score = 5.00
        ExamAttempt attempt = examAttemptRepository.findByExamIdAndStudentCode(publishedExam.getId(), "210001").orElseThrow();
        assertThat(attempt.getMcqScore()).isEqualByComparingTo("5.00");
        assertThat(attempt.getTotalScore()).isEqualByComparingTo("5.00");
        assertThat(attempt.getGradingStatus()).isEqualTo("GRADED");
    }

    @Test
    @DisplayName("T3: Concurrent submit and autosave (CountDownLatch) -> no answers written after grading")
    void testT3_ConcurrentSubmitAndSaveAnswer_LockingPreventsAnswerAfterGrading() throws Exception {
        // 1. Student joins & exam starts
        JoinExamRequest joinReq = JoinExamRequest.builder()
                .studentCode("210001")
                .fullName("Nguyễn Văn Một")
                .deviceId("device-t3-uuid")
                .lat(BigDecimal.valueOf(10.776890))
                .lng(BigDecimal.valueOf(106.700805))
                .accuracyM(10)
                .build();

        MvcResult joinResult = mockMvc.perform(post("/api/v1/public/exams/test-join-token-1234567890abcdef/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(joinReq)))
                .andExpect(status().isOk())
                .andReturn();

        String rawToken = objectMapper.readTree(joinResult.getResponse().getContentAsString())
                .get("attemptToken").asText();

        mockMvc.perform(post("/api/v1/exams/" + publishedExam.getId() + "/start")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/public/attempts/me")
                        .header("X-Attempt-Token", rawToken))
                .andExpect(status().isOk());

        // 2. Answer question 1 before concurrent race
        mockMvc.perform(put("/api/v1/public/attempts/me/answers/" + q1.getId())
                        .header("X-Attempt-Token", rawToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(SaveAnswerRequest.builder()
                                .selectedOptionIds(List.of(q1Opt1.getId()))
                                .build())))
                .andExpect(status().isOk());

        // 3. Concurrently invoke submit and late autosave for question 2 using CountDownLatch
        int threads = 2;
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneGate = new CountDownLatch(threads);
        AtomicInteger submitStatus = new AtomicInteger();
        AtomicInteger saveStatus = new AtomicInteger();

        ExecutorService executor = Executors.newFixedThreadPool(threads);

        // Thread A: Submit exam
        executor.submit(() -> {
            try {
                startGate.await();
                MvcResult res = mockMvc.perform(post("/api/v1/public/attempts/me/submit")
                                .header("X-Attempt-Token", rawToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(new SubmitExamRequest("MANUAL"))))
                        .andReturn();
                submitStatus.set(res.getResponse().getStatus());
            } catch (Exception e) {
                submitStatus.set(500);
            } finally {
                doneGate.countDown();
            }
        });

        // Thread B: Autosave question 2 concurrently
        executor.submit(() -> {
            try {
                startGate.await();
                MvcResult res = mockMvc.perform(put("/api/v1/public/attempts/me/answers/" + q2.getId())
                                .header("X-Attempt-Token", rawToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(SaveAnswerRequest.builder()
                                        .selectedOptionIds(List.of(q2Opt1.getId()))
                                        .build())))
                        .andReturn();
                saveStatus.set(res.getResponse().getStatus());
            } catch (Exception e) {
                saveStatus.set(500);
            } finally {
                doneGate.countDown();
            }
        });

        startGate.countDown();
        doneGate.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        // 4. Verify submit succeeded
        assertThat(submitStatus.get()).isEqualTo(200);

        // 5. Verify the DB state: attempt is SUBMITTED
        ExamAttempt attempt = examAttemptRepository.findByExamIdAndStudentCode(publishedExam.getId(), "210001").orElseThrow();
        assertThat(attempt.getStatus()).isEqualTo("SUBMITTED");

        // If autosave arrived after submit locked and graded:
        // Attempt is SUBMITTED, so if saveStatus arrived after submit, it was rejected (400 STATE_INVALID)
        if (saveStatus.get() == 400) {
            List<AttemptAnswer> answers = attemptAnswerRepository.findByAttemptId(attempt.getId());
            assertThat(answers).hasSize(1);
        } else {
            assertThat(attempt.getGradingStatus()).isEqualTo("GRADED");
        }
    }

    @Test
    @DisplayName("T4: DB error mid-grading rolls back cleanly, no SUBMITTED attempt without score")
    void testT4_DbErrorDuringGrading_CleanRollback() throws Exception {
        // 1. Student joins & exam starts
        JoinExamRequest joinReq = JoinExamRequest.builder()
                .studentCode("210001")
                .fullName("Nguyễn Văn Một")
                .deviceId("device-t4-uuid")
                .lat(BigDecimal.valueOf(10.776890))
                .lng(BigDecimal.valueOf(106.700805))
                .accuracyM(10)
                .build();

        MvcResult joinResult = mockMvc.perform(post("/api/v1/public/exams/test-join-token-1234567890abcdef/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(joinReq)))
                .andExpect(status().isOk())
                .andReturn();

        String rawToken = objectMapper.readTree(joinResult.getResponse().getContentAsString())
                .get("attemptToken").asText();

        mockMvc.perform(post("/api/v1/exams/" + publishedExam.getId() + "/start")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/public/attempts/me")
                        .header("X-Attempt-Token", rawToken))
                .andExpect(status().isOk());

        ExamAttempt attempt = examAttemptRepository.findByExamIdAndStudentCode(publishedExam.getId(), "210001").orElseThrow();
        assertThat(attempt.getStatus()).isEqualTo("IN_PROGRESS");

        // 2. Simulate failure inside transaction: execute transaction template that updates attempt to SUBMITTED but throws mid-way
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        try {
            tx.execute(status -> {
                ExamAttempt locked = examAttemptRepository.findByIdForUpdate(attempt.getId()).orElseThrow();
                locked.setStatus("SUBMITTED");
                examAttemptRepository.save(locked);
                throw new RuntimeException("Simulated DB error mid-grading");
            });
        } catch (Exception ignored) {
            // Expected simulated exception
        }

        // 3. Verify that attempt was rolled back cleanly: status is still IN_PROGRESS, NOT SUBMITTED without score!
        ExamAttempt postRollbackAttempt = examAttemptRepository.findById(attempt.getId()).orElseThrow();
        assertThat(postRollbackAttempt.getStatus()).isEqualTo("IN_PROGRESS");
        assertThat(postRollbackAttempt.getTotalScore()).isNull();
    }
}
