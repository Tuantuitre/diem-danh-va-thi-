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
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ExamMonitoringIntegrationTest {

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
    private ExamEventRepository examEventRepository;

    @Autowired
    private ExamMessageRepository examMessageRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private User teacher;
    private String teacherToken;
    private CourseSection courseSection;
    private Student student1;
    private Exam exam;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 0");
        jdbcTemplate.execute("TRUNCATE TABLE exam_message");
        jdbcTemplate.execute("TRUNCATE TABLE exam_event");
        jdbcTemplate.execute("TRUNCATE TABLE attempt_answer");
        jdbcTemplate.execute("TRUNCATE TABLE attempt_question");
        jdbcTemplate.execute("TRUNCATE TABLE exam_attempt");
        jdbcTemplate.execute("TRUNCATE TABLE question_option");
        jdbcTemplate.execute("TRUNCATE TABLE question");
        jdbcTemplate.execute("TRUNCATE TABLE exam");
        jdbcTemplate.execute("TRUNCATE TABLE course_section");
        jdbcTemplate.execute("TRUNCATE TABLE class_student");
        jdbcTemplate.execute("TRUNCATE TABLE student");
        jdbcTemplate.execute("TRUNCATE TABLE class_group");
        jdbcTemplate.execute("TRUNCATE TABLE subject");
        jdbcTemplate.execute("TRUNCATE TABLE faculty");
        jdbcTemplate.execute("TRUNCATE TABLE users");
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 1");

        teacher = userRepository.save(User.builder()
                .username("gv_monitor")
                .passwordHash(passwordEncoder.encode("Teacher@123"))
                .fullName("Thầy Giám Sát")
                .role("TEACHER")
                .status("ACTIVE")
                .mustChangePassword(false)
                .build());

        teacherToken = jwtService.generateToken(teacher.getUsername(), teacher.getRole(), false);

        Faculty faculty = facultyRepository.save(Faculty.builder().code("CNTT").name("Công nghệ thông tin").build());
        ClassGroup classGroup = classGroupRepository.save(ClassGroup.builder().code("21DTH01").name("21DTH01").facultyId(faculty.getId()).schoolYear("2021-2025").build());
        Subject subject = subjectRepository.save(Subject.builder().code("CS101").name("Lập trình Java").facultyId(faculty.getId()).credits(3)
                .totalSessions(15).build());

        student1 = studentRepository.save(Student.builder()
                .studentCode("SV001")
                .fullName("Nguyễn Văn An")
                .email("an@test.com")
                .build());

        classStudentRepository.save(new ClassStudent(new ClassStudentId(classGroup.getId(), student1.getId())));

        courseSection = courseSectionRepository.save(CourseSection.builder()
                .term("HK1-2024")
                .subjectId(subject.getId())
                .classId(classGroup.getId())
                .teacherId(teacher.getId())
                .totalSessions(10)
                .maxAbsentPercent(BigDecimal.valueOf(20.0))
                .attendanceBaseScore(BigDecimal.valueOf(10.0))
                .countExcusedInBan(false)
                .build());

        exam = examRepository.save(Exam.builder()
                .courseSectionId(courseSection.getId())
                .title("Kiểm tra Giám Sát Chống Gian Lận")
                .type("MCQ")
                .status("PUBLISHED")
                .durationMinutes(45)
                .maxScore(new BigDecimal("10.00"))
                .joinToken("monitortoken12345678901234567890")
                .joinCode("777888")
                .geoRequired(false)
                .maxViolations(2)
                .autoSubmitOnMax(true)
                .countSoftEvents(false)
                .requireFullscreen(true)
                .createdBy(teacher.getId())
                .build());

        Question q = questionRepository.save(Question.builder()
                .examId(exam.getId())
                .kind("SINGLE")
                .content("1 + 1 = ?")
                .points(new BigDecimal("10.00"))
                .orderNo(1)
                .build());

        questionOptionRepository.save(QuestionOption.builder().questionId(q.getId()).content("2").isCorrect(true).orderNo(1).build());
    }

    private String joinAndStartExam() throws Exception {
        JoinExamRequest joinReq = JoinExamRequest.builder()
                .studentCode(student1.getStudentCode())
                .fullName(student1.getFullName())
                .deviceId("device-monitor-01")
                .build();

        MvcResult joinResult = mockMvc.perform(post("/api/v1/public/exams/" + exam.getJoinCode() + "/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(joinReq)))
                .andExpect(status().isOk())
                .andReturn();

        JoinExamResponse joinResp = objectMapper.readValue(joinResult.getResponse().getContentAsString(), JoinExamResponse.class);
        String attemptToken = joinResp.getAttemptToken();

        // Teacher starts exam
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/start")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk());

        // Student pulls attempt info to transition JOINED -> IN_PROGRESS
        mockMvc.perform(get("/api/v1/public/attempts/me")
                        .header("X-Attempt-Token", attemptToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        return attemptToken;
    }

    @Test
    @DisplayName("Debounce logic: Multi events within 2s only count 1 violation")
    void testEventLoggingAndDebounce() throws Exception {
        String token = joinAndStartExam();

        // 1. Send first violation (TAB_HIDDEN)
        ClientEventDto ev1 = ClientEventDto.builder()
                .type("TAB_HIDDEN")
                .severity("WARN")
                .meta("User switched tab")
                .build();

        mockMvc.perform(post("/api/v1/public/attempts/me/events")
                        .header("X-Attempt-Token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ExamEventBatchRequest.builder().events(List.of(ev1)).build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].counted").value(true));

        ExamAttempt att = examAttemptRepository.findAll().get(0);
        assertThat(att.getViolationCount()).isEqualTo(1);

        // 2. Send immediate second violation within 2s -> counted should be FALSE due to debounce
        ClientEventDto ev2 = ClientEventDto.builder()
                .type("WINDOW_BLUR")
                .severity("WARN")
                .build();

        mockMvc.perform(post("/api/v1/public/attempts/me/events")
                        .header("X-Attempt-Token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ExamEventBatchRequest.builder().events(List.of(ev2)).build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].counted").value(false));

        att = examAttemptRepository.findById(att.getId()).orElseThrow();
        assertThat(att.getViolationCount()).isEqualTo(1); // Still 1, debounced!
    }

    @Test
    @DisplayName("Fix verification: Event with ISO-8601 UTC string ('Z') parses successfully and heartbeat ACK deduplicates warning")
    void testEventLoggingWithIsoUtcTimestampAndHeartbeatAckFlow() throws Exception {
        String token = joinAndStartExam();

        // 1. Send raw JSON payload with UTC ISO-8601 string containing 'Z' (generated by browser new Date().toISOString())
        String rawJsonWithZ = """
                {
                  "events": [
                    {
                      "type": "TAB_HIDDEN",
                      "severity": "WARN",
                      "meta": "Chuyển tab hoặc ẩn trình duyệt",
                      "clientTs": "2026-11-18T00:42:00.123Z"
                    }
                  ]
                }
                """;

        mockMvc.perform(post("/api/v1/public/attempts/me/events")
                        .header("X-Attempt-Token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(rawJsonWithZ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].type").value("TAB_HIDDEN"))
                .andExpect(jsonPath("$[0].counted").value(true));

        // 2. Heartbeat receives the pending warning message created by the violation
        MvcResult hbResult = mockMvc.perform(post("/api/v1/public/attempts/me/heartbeat")
                        .header("X-Attempt-Token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andReturn();

        Number msgId = com.jayway.jsonpath.JsonPath.read(hbResult.getResponse().getContentAsString(), "$.id");
        assertThat(msgId).isNotNull();

        // 3. Student ACKs the message
        mockMvc.perform(post("/api/v1/public/attempts/me/messages/" + msgId + "/ack")
                        .header("X-Attempt-Token", token))
                .andExpect(status().isNoContent());

        // 4. Next heartbeat must NOT return the message again (prevent duplicate popup!)
        mockMvc.perform(post("/api/v1/public/attempts/me/heartbeat")
                        .header("X-Attempt-Token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").doesNotExist());
    }

    @Test
    @DisplayName("Auto-submit on max violations threshold")
    void testMaxViolationsAutoSubmit() throws Exception {
        String token = joinAndStartExam();

        ExamAttempt att = examAttemptRepository.findAll().get(0);

        // 1. First violation
        ClientEventDto ev1 = ClientEventDto.builder()
                .type("TAB_HIDDEN")
                .severity("WARN")
                .build();

        mockMvc.perform(post("/api/v1/public/attempts/me/events")
                        .header("X-Attempt-Token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ExamEventBatchRequest.builder().events(List.of(ev1)).build())))
                .andExpect(status().isOk());

        att = examAttemptRepository.findById(att.getId()).orElseThrow();
        assertThat(att.getViolationCount()).isEqualTo(1);
        assertThat(att.getStatus()).isEqualTo("IN_PROGRESS");

        // Manually adjust the first event's server_ts to 5 seconds ago to bypass debounce
        ExamEvent savedEvent = examEventRepository.findAll().get(0);
        savedEvent.setServerTs(LocalDateTime.now().minusSeconds(5));
        examEventRepository.save(savedEvent);

        // 2. Second violation (reaches max_violations = 2)
        ClientEventDto ev2 = ClientEventDto.builder()
                .type("FULLSCREEN_EXIT")
                .severity("WARN")
                .build();

        mockMvc.perform(post("/api/v1/public/attempts/me/events")
                        .header("X-Attempt-Token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ExamEventBatchRequest.builder().events(List.of(ev2)).build())))
                .andExpect(status().isOk());

        att = examAttemptRepository.findById(att.getId()).orElseThrow();
        assertThat(att.getViolationCount()).isEqualTo(2);
        assertThat(att.getStatus()).isEqualTo("SUBMITTED");
        assertThat(att.getSubmitReason()).isEqualTo("VIOLATION_LIMIT");
    }

    @Test
    @DisplayName("Teacher monitoring snapshot and intervention actions (warn, extend, force-submit, reset)")
    void testTeacherInterventions() throws Exception {
        String token = joinAndStartExam();
        ExamAttempt att = examAttemptRepository.findAll().get(0);

        // 1. Get Monitoring Snapshot
        mockMvc.perform(get("/api/v1/exams/" + exam.getId() + "/monitor")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.examId").value(exam.getId()))
                .andExpect(jsonPath("$.inProgressCount").value(1))
                .andExpect(jsonPath("$.candidates", hasSize(1)));

        // 2. Teacher warns student
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/attempts/" + att.getId() + "/warn")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(TeacherWarnRequest.builder().message("Vui lòng tập trung làm bài!").build())))
                .andExpect(status().isNoContent());

        // Student receives warning in pending messages
        MvcResult msgResult = mockMvc.perform(get("/api/v1/public/attempts/me/messages")
                        .header("X-Attempt-Token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].message").value("Vui lòng tập trung làm bài!"))
                .andExpect(jsonPath("$[0].ackAt").isEmpty())
                .andReturn();

        List<ExamMessageDto> msgs = objectMapper.readValue(msgResult.getResponse().getContentAsString(),
                objectMapper.getTypeFactory().constructCollectionType(List.class, ExamMessageDto.class));
        Long messageId = msgs.get(0).getId();

        // Student ACKs warning modal
        mockMvc.perform(post("/api/v1/public/attempts/me/messages/" + messageId + "/ack")
                        .header("X-Attempt-Token", token))
                .andExpect(status().isNoContent());

        ExamMessage ackedMsg = examMessageRepository.findById(messageId).orElseThrow();
        assertThat(ackedMsg.getAckAt()).isNotNull();

        // 3. Teacher extends student time by 10 minutes
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/attempts/" + att.getId() + "/extend")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ExtendExamRequest.builder().minutes(10).build())))
                .andExpect(status().isNoContent());

        att = examAttemptRepository.findById(att.getId()).orElseThrow();
        assertThat(att.getExtraMinutes()).isEqualTo(10);

        // 4. Teacher force submits student
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/attempts/" + att.getId() + "/force-submit")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isNoContent());

        att = examAttemptRepository.findById(att.getId()).orElseThrow();
        assertThat(att.getStatus()).isEqualTo("SUBMITTED");
        assertThat(att.getSubmitReason()).isEqualTo("FORCED_BY_TEACHER");

        // 5. Teacher resets attempt -> Deletes attempt completely so student can re-join from scratch (like attendance)
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/attempts/" + att.getId() + "/reset")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isNoContent());

        assertThat(examAttemptRepository.findById(att.getId())).isEmpty();
    }

    @Test
    @DisplayName("S4 / T-S4: F5 x3 (PAGE_RELOAD) không tính vào vi phạm (violation_count = 0); TAB_HIDDEN thật tăng vi phạm")
    void testPageReloadDoesNotCountAsViolation() throws Exception {
        String token = joinAndStartExam();
        ExamAttempt att = examAttemptRepository.findAll().get(0);
        assertThat(att.getViolationCount()).isEqualTo(0);

        // 1. Gửi sự kiện PAGE_RELOAD 3 lần liên tiếp (F5 x3)
        for (int i = 1; i <= 3; i++) {
            ClientEventDto reloadEv = ClientEventDto.builder()
                    .type("PAGE_RELOAD")
                    .severity("INFO")
                    .meta("Tải lại trang bài thi lần " + i)
                    .build();

            mockMvc.perform(post("/api/v1/public/attempts/me/events")
                            .header("X-Attempt-Token", token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(ExamEventBatchRequest.builder().events(List.of(reloadEv)).build())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].type").value("PAGE_RELOAD"))
                    .andExpect(jsonPath("$[0].counted").value(false))
                    .andExpect(jsonPath("$[0].severity").value("INFO"));
        }

        // Kiểm tra sau 3 lần reload: violation_count vẫn bằng 0
        att = examAttemptRepository.findById(att.getId()).orElseThrow();
        assertThat(att.getViolationCount()).isEqualTo(0);

        // 2. Gửi sự kiện vi phạm thật (TAB_HIDDEN)
        ClientEventDto tabHiddenEv = ClientEventDto.builder()
                .type("TAB_HIDDEN")
                .severity("WARN")
                .meta("Chuyển tab hoặc ẩn trình duyệt")
                .build();

        mockMvc.perform(post("/api/v1/public/attempts/me/events")
                        .header("X-Attempt-Token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ExamEventBatchRequest.builder().events(List.of(tabHiddenEv)).build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].type").value("TAB_HIDDEN"))
                .andExpect(jsonPath("$[0].counted").value(true));

        // Kiểm tra sau TAB_HIDDEN: violation_count tăng lên 1
        att = examAttemptRepository.findById(att.getId()).orElseThrow();
        assertThat(att.getViolationCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Round 7: Thí sinh vào lại khi đổi trình duyệt/thiết bị không bị chặn DEVICE_MISMATCH và tiếp tục được bài thi")
    void testReentryAllowsDeviceChangeAndResumesAttempt() throws Exception {
        String token1 = joinAndStartExam();
        ExamAttempt att = examAttemptRepository.findAll().get(0);
        assertThat(att.getStatus()).isEqualTo("IN_PROGRESS");

        // Thí sinh mở lại link hoặc nhập lại MSSV trên thiết bị/trình duyệt mới (dev-new-browser-id)
        JoinExamRequest joinReq = JoinExamRequest.builder()
                .studentCode(student1.getStudentCode())
                .fullName(student1.getFullName())
                .deviceId("dev-new-browser-id")
                .build();

        mockMvc.perform(post("/api/v1/public/exams/" + exam.getJoinCode() + "/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(joinReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attemptToken").isNotEmpty())
                .andExpect(jsonPath("$.attempt.status").value("IN_PROGRESS"));

        // Kiểm tra attempt trong DB đã được cập nhật deviceId mới và cờ deviceChanged = true
        ExamAttempt updatedAtt = examAttemptRepository.findById(att.getId()).orElseThrow();
        assertThat(updatedAtt.getDeviceId()).isEqualTo("dev-new-browser-id");
        assertThat(updatedAtt.getDeviceChanged()).isTrue();
    }

    @Test
    @DisplayName("Round 7: Giảng viên có thể từ chối thí sinh JOINED và cho phép lại thí sinh DENIED")
    void testAllowAndDenyTransitions() throws Exception {
        joinAndStartExam();
        ExamAttempt att = examAttemptRepository.findAll().get(0);
        att.setStatus("JOINED");
        examAttemptRepository.save(att);

        // 1. Giảng viên từ chối thí sinh đang JOINED -> chuyển sang DENIED
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/attempts/" + att.getId() + "/deny-entry")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DENIED"));

        att = examAttemptRepository.findById(att.getId()).orElseThrow();
        assertThat(att.getStatus()).isEqualTo("DENIED");

        // 2. Giảng viên cho phép lại thí sinh đang DENIED -> chuyển sang JOINED
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/attempts/" + att.getId() + "/allow-entry")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("JOINED"));

        att = examAttemptRepository.findById(att.getId()).orElseThrow();
        assertThat(att.getStatus()).isEqualTo("JOINED");
    }
}
