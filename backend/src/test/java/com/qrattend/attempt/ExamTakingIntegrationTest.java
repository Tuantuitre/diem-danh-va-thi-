package com.qrattend.attempt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qrattend.attempt.dto.AttemptDtos.*;
import com.qrattend.catalog.*;
import com.qrattend.exam.*;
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
                .fullName("nguyen van mot") // B1: không phân biệt hoa/thường, bỏ dấu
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
    @DisplayName("B1 (T7): họ tên sai / MSSV sai / MSSV không tồn tại → cùng một phản hồi 422, không tạo lượt thi")
    void testJoinRequiresMatchingIdentity() throws Exception {
        String[][] bad = {
                {"210001", "Ten Hoan Toan Sai"},   // MSSV có trong lớp, sai họ tên
                {"210001", "Trần Thị Hai"},        // họ tên của SV khác
                {"999999", "Nguyễn Văn Một"},      // MSSV không tồn tại
        };
        String firstMessage = null;
        for (String[] id : bad) {
            JoinExamRequest req = JoinExamRequest.builder()
                    .studentCode(id[0])
                    .fullName(id[1])
                    .deviceId("device-bad")
                    .lat(BigDecimal.valueOf(10.776890))
                    .lng(BigDecimal.valueOf(106.700805))
                    .accuracyM(10)
                    .build();
            MvcResult r = mockMvc.perform(post("/api/v1/public/exams/test-join-token-1234567890abcdef/join")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.code", is("IDENTITY_MISMATCH")))
                    .andReturn();
            String msg = objectMapper.readTree(r.getResponse().getContentAsString()).get("message").asText();
            if (firstMessage == null) firstMessage = msg;
            assertThat(msg).isEqualTo(firstMessage);
            assertThat(msg).doesNotContain(id[0]);
        }
        assertThat(examAttemptRepository.count()).isZero();

        // Thiếu họ tên → 400
        JoinExamRequest noName = JoinExamRequest.builder()
                .studentCode("210001").deviceId("device-bad").build();
        mockMvc.perform(post("/api/v1/public/exams/test-join-token-1234567890abcdef/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(noName)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("VALIDATION_ERROR")));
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
}
