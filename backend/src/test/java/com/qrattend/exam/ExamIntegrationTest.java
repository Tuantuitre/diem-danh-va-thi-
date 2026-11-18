package com.qrattend.exam;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qrattend.attendance.AuditLog;
import com.qrattend.attendance.AuditLogRepository;
import com.qrattend.catalog.*;
import com.qrattend.security.JwtService;
import com.qrattend.user.User;
import com.qrattend.user.UserRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ExamIntegrationTest {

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
    private CourseSectionRepository courseSectionRepository;

    @Autowired
    private ExamRepository examRepository;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private QuestionOptionRepository questionOptionRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private User teacherA;
    private User teacherB;
    private String tokenTeacherA;
    private String tokenTeacherB;

    private CourseSection courseSectionA;
    private CourseSection courseSectionB;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 0");
        questionOptionRepository.deleteAll();
        questionRepository.deleteAll();
        examRepository.deleteAll();
        auditLogRepository.deleteAll();
        courseSectionRepository.deleteAll();
        subjectRepository.deleteAll();
        classGroupRepository.deleteAll();
        facultyRepository.deleteAll();
        userRepository.deleteAll();
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 1");

        teacherA = userRepository.save(User.builder()
                .username("gv_exam_a")
                .passwordHash(passwordEncoder.encode("Password123@"))
                .fullName("Giảng Viên Exam A")
                .email("gva@qrattend.com")
                .role("TEACHER")
                .mustChangePassword(false)
                .build());

        teacherB = userRepository.save(User.builder()
                .username("gv_exam_b")
                .passwordHash(passwordEncoder.encode("Password123@"))
                .fullName("Giảng Viên Exam B")
                .email("gvb@qrattend.com")
                .role("TEACHER")
                .mustChangePassword(false)
                .build());

        tokenTeacherA = jwtService.generateToken(teacherA.getUsername(), teacherA.getRole(), false);
        tokenTeacherB = jwtService.generateToken(teacherB.getUsername(), teacherB.getRole(), false);

        Faculty faculty = facultyRepository.save(Faculty.builder()
                .code("CNTT")
                .name("Khoa Công nghệ thông tin")
                .build());

        ClassGroup classGroup = classGroupRepository.save(ClassGroup.builder()
                .code("21DTH01")
                .name("Lớp 21DTH01")
                .facultyId(faculty.getId())
                .schoolYear("2021-2025")
                .build());

        Subject subject = subjectRepository.save(Subject.builder()
                .code("CS101")
                .name("Lập trình nâng cao")
                .credits(3)
                .totalSessions(15)
                .facultyId(faculty.getId())
                .build());


        courseSectionA = courseSectionRepository.save(CourseSection.builder()
                .subjectId(subject.getId())
                .classId(classGroup.getId())
                .teacherId(teacherA.getId())
                .term("HK1-2026")
                .totalSessions(15)
                .build());

        courseSectionB = courseSectionRepository.save(CourseSection.builder()
                .subjectId(subject.getId())
                .classId(classGroup.getId())
                .teacherId(teacherB.getId())
                .term("HK1-2026")
                .totalSessions(15)
                .build());
    }


    @Test
    @DisplayName("P5.1 - CRUD đề thi: tạo mới, xem chi tiết, sửa và xoá mềm")
    void testExamCrud() throws Exception {
        CreateExamRequest createReq = CreateExamRequest.builder()
                .courseSectionId(courseSectionA.getId())
                .title("Kiểm tra giữa kỳ Lập trình")
                .description("Bài kiểm tra 45 phút trắc nghiệm")
                .type("MCQ")
                .durationMinutes(45)
                .maxScore(new BigDecimal("10.00"))
                .shuffleQuestions(true)
                .shuffleOptions(true)
                .answersHidden(true)
                .requireFullscreen(true)
                .geoRequired(true)
                .geoLat(new BigDecimal("10.776900"))
                .geoLng(new BigDecimal("106.700900"))
                .build();

        String res = mockMvc.perform(post("/api/v1/exams")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.title").value("Kiểm tra giữa kỳ Lập trình"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.geoLat").value(10.7769))
                .andExpect(jsonPath("$.geoLng").value(106.7009))
                .andReturn().getResponse().getContentAsString();

        Long examId = objectMapper.readTree(res).get("id").asLong();

        // Update Exam
        UpdateExamRequest updateReq = UpdateExamRequest.builder()
                .title("Kiểm tra giữa kỳ Lập trình (Cập nhật)")
                .description("Cập nhật thời gian làm bài")
                .type("MCQ")
                .durationMinutes(60)
                .maxScore(new BigDecimal("10.00"))
                .build();

        mockMvc.perform(put("/api/v1/exams/" + examId)
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Kiểm tra giữa kỳ Lập trình (Cập nhật)"))
                .andExpect(jsonPath("$.durationMinutes").value(60));

        // Soft Delete
        mockMvc.perform(delete("/api/v1/exams/" + examId)
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isNoContent());

        Exam deleted = examRepository.findById(examId).orElseThrow();
        assertThat(deleted.getDeletedAt()).isNotNull();
    }

    @Test
    @DisplayName("P5.1 - Phân quyền sở hữu: GV B không thể xem, sửa hoặc xoá đề thi của GV A (403 Forbidden)")
    void testTeacherIsolation() throws Exception {
        Exam examA = examRepository.save(Exam.builder()
                .courseSectionId(courseSectionA.getId())
                .title("Đề thi độc quyền GV A")
                .type("MCQ")
                .durationMinutes(45)
                .status("DRAFT")
                .createdBy(teacherA.getId())
                .build());

        // GV B attempts to view GV A's exam
        mockMvc.perform(get("/api/v1/exams/" + examA.getId())
                        .header("Authorization", "Bearer " + tokenTeacherB))
                .andExpect(status().isForbidden());

        // GV B attempts to edit GV A's exam
        UpdateExamRequest updateReq = UpdateExamRequest.builder()
                .title("GV B hack đề")
                .type("MCQ")
                .durationMinutes(30)
                .build();

        mockMvc.perform(put("/api/v1/exams/" + examA.getId())
                        .header("Authorization", "Bearer " + tokenTeacherB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isForbidden());

        // GV B attempts to delete GV A's exam
        mockMvc.perform(delete("/api/v1/exams/" + examA.getId())
                        .header("Authorization", "Bearer " + tokenTeacherB))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("P5.2 - Che giấu đáp án đúng: GET questions che isCorrect khi answersHidden=true; POST answers/reveal trả đáp án + lưu audit log")
    void testAnswerMaskingAndRevealAudit() throws Exception {
        Exam exam = examRepository.save(Exam.builder()
                .courseSectionId(courseSectionA.getId())
                .title("Đề thi bảo mật đáp án")
                .type("MCQ")
                .durationMinutes(45)
                .status("DRAFT")
                .answersHidden(true)
                .createdBy(teacherA.getId())
                .build());

        Question q = questionRepository.save(Question.builder()
                .examId(exam.getId())
                .kind("SINGLE")
                .content("Hàm main trong Java có kiểu trả về là gì?")
                .points(new BigDecimal("2.00"))
                .orderNo(1)
                .referenceAnswer("Từ khoá void")
                .build());

        questionOptionRepository.save(QuestionOption.builder()
                .questionId(q.getId())
                .content("int")
                .isCorrect(false)
                .orderNo(1)
                .build());

        questionOptionRepository.save(QuestionOption.builder()
                .questionId(q.getId())
                .content("void")
                .isCorrect(true)
                .orderNo(2)
                .build());

        // Normal get questions: isCorrect and referenceAnswer MUST BE MASKED (null)
        mockMvc.perform(get("/api/v1/exams/" + exam.getId() + "/questions")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].content").value("Hàm main trong Java có kiểu trả về là gì?"))
                .andExpect(jsonPath("$[0].referenceAnswer").doesNotExist())
                .andExpect(jsonPath("$[0].options[0].isCorrect").doesNotExist())
                .andExpect(jsonPath("$[0].options[1].isCorrect").doesNotExist());

        // Call reveal answers endpoint [AGENT-ADDED NEW-007]
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/answers/reveal")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].referenceAnswer").value("Từ khoá void"))
                .andExpect(jsonPath("$[0].options[0].isCorrect").value(false))
                .andExpect(jsonPath("$[0].options[1].isCorrect").value(true));

        // Verify audit log entry was created
        List<AuditLog> auditLogs = auditLogRepository.findByEntityAndEntityIdOrderByCreatedAtDesc("EXAM", exam.getId());
        assertThat(auditLogs).hasSize(1);
        assertThat(auditLogs.get(0).getAction()).isEqualTo("REVEAL_EXAM_ANSWERS");
        assertThat(auditLogs.get(0).getActorId()).isEqualTo(teacherA.getId());
    }

    @Test
    @DisplayName("P5.3 - Xuất bản bài thi: yêu cầu có câu hỏi và có vị trí nếu geoRequired=true; tạo joinToken và joinCode")
    void testPublishValidationAndQr() throws Exception {
        Exam exam = examRepository.save(Exam.builder()
                .courseSectionId(courseSectionA.getId())
                .title("Đề thi sẵn sàng xuất bản")
                .type("MCQ")
                .durationMinutes(45)
                .status("DRAFT")
                .geoRequired(true)
                .geoLat(null) // intentionally missing location
                .geoLng(null)
                .createdBy(teacherA.getId())
                .build());

        // 1. Publishing without questions -> 409 STATE_INVALID
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/publish")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isConflict());

        // Add 1 question
        Question q = questionRepository.save(Question.builder()
                .examId(exam.getId())
                .kind("SINGLE")
                .content("Câu hỏi 1")
                .points(new BigDecimal("1.00"))
                .orderNo(1)
                .build());
        questionOptionRepository.save(QuestionOption.builder().questionId(q.getId()).content("A").isCorrect(true).orderNo(1).build());
        questionOptionRepository.save(QuestionOption.builder().questionId(q.getId()).content("B").isCorrect(false).orderNo(2).build());

        // 2. Publishing with missing geo location -> 409 STATE_INVALID
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/publish")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isConflict());

        // Set location via location endpoint
        UpdateExamLocationRequest locReq = UpdateExamLocationRequest.builder()
                .geoRequired(true)
                .geoLat(new BigDecimal("10.776900"))
                .geoLng(new BigDecimal("106.700900"))
                .geoRadiusM(30)
                .geoMaxAccuracyM(30)
                .build();

        mockMvc.perform(put("/api/v1/exams/" + exam.getId() + "/location")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(locReq)))
                .andExpect(status().isOk());

        // 3. Publishing succeeds
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/publish")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"geoRadiusM\": 25}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.joinToken").isNotEmpty())
                .andExpect(jsonPath("$.joinCode").isNotEmpty())
                .andExpect(jsonPath("$.geoRadiusM").value(25));

        // 4. Get QR Info
        mockMvc.perform(get("/api/v1/exams/" + exam.getId() + "/qr")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.joinUrl").value(containsString("/e/")))
                .andExpect(jsonPath("$.joinCode").isNotEmpty());

        // 5. Get QR PNG stream
        mockMvc.perform(get("/api/v1/exams/" + exam.getId() + "/qr?format=png")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", MediaType.IMAGE_PNG_VALUE));

        // 6. Unpublish
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/unpublish")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.joinToken").doesNotExist())
                .andExpect(jsonPath("$.joinCode").doesNotExist());
    }

    @Test
    @DisplayName("P5.5 - Xem trước đề kiểu SV (/preview): không lộ đáp án đúng và gợi ý tự luận")
    void testStudentPreview() throws Exception {
        Exam exam = examRepository.save(Exam.builder()
                .courseSectionId(courseSectionA.getId())
                .title("Đề thi kiểm tra preview")
                .type("MCQ")
                .durationMinutes(45)
                .status("DRAFT")
                .createdBy(teacherA.getId())
                .build());

        Question q = questionRepository.save(Question.builder()
                .examId(exam.getId())
                .kind("SINGLE")
                .content("Câu hỏi preview")
                .points(new BigDecimal("1.00"))
                .orderNo(1)
                .referenceAnswer("Gợi ý bí mật")
                .build());

        questionOptionRepository.save(QuestionOption.builder().questionId(q.getId()).content("Opt 1").isCorrect(true).orderNo(1).build());
        questionOptionRepository.save(QuestionOption.builder().questionId(q.getId()).content("Opt 2").isCorrect(false).orderNo(2).build());

        mockMvc.perform(get("/api/v1/exams/" + exam.getId() + "/preview")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Đề thi kiểm tra preview"))
                .andExpect(jsonPath("$.questionCount").value(1))
                .andExpect(jsonPath("$.questions[0].content").value("Câu hỏi preview"))
                .andExpect(jsonPath("$.questions[0].referenceAnswer").doesNotExist())
                .andExpect(jsonPath("$.questions[0].options[0].isCorrect").doesNotExist())
                .andExpect(jsonPath("$.questions[0].options[1].isCorrect").doesNotExist());
    }

    @Test
    @DisplayName("P5.6 - Import câu hỏi từ Excel (.xlsx): tạo các câu hỏi trắc nghiệm và tự luận từ file")
    void testExcelQuestionImport() throws Exception {
        Exam exam = examRepository.save(Exam.builder()
                .courseSectionId(courseSectionA.getId())
                .title("Đề thi chuẩn bị import Excel")
                .type("MCQ")
                .durationMinutes(45)
                .status("DRAFT")
                .createdBy(teacherA.getId())
                .build());

        // Create Excel in memory
        byte[] excelBytes;
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Questions");
            // Header
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Loại câu");
            header.createCell(1).setCellValue("Nội dung");
            header.createCell(2).setCellValue("Điểm");
            header.createCell(3).setCellValue("Đáp án A");
            header.createCell(4).setCellValue("Đáp án B");
            header.createCell(5).setCellValue("Đáp án C");
            header.createCell(6).setCellValue("Đáp án D");
            header.createCell(7).setCellValue("Đáp án đúng");
            header.createCell(8).setCellValue("Ghim cuối");
            header.createCell(9).setCellValue("Gợi ý tự luận");

            // Row 1: Single MCQ
            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("SINGLE");
            r1.createCell(1).setCellValue("1 + 1 bằng mấy?");
            r1.createCell(2).setCellValue(1.0);
            r1.createCell(3).setCellValue("1");
            r1.createCell(4).setCellValue("2");
            r1.createCell(5).setCellValue("3");
            r1.createCell(6).setCellValue("Tất cả đều sai");
            r1.createCell(7).setCellValue("B");
            r1.createCell(8).setCellValue("D"); // pin last

            // Row 2: Essay
            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue("ESSAY");
            r2.createCell(1).setCellValue("Giải thích nguyên lý đa hình trong OOP");
            r2.createCell(2).setCellValue(3.0);
            r2.createCell(9).setCellValue("Nêu định nghĩa, nạp chồng, ghi đè");

            wb.write(bos);
            excelBytes = bos.toByteArray();
        }

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "questions.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                excelBytes
        );

        mockMvc.perform(multipart("/api/v1/exams/" + exam.getId() + "/questions/import")
                        .file(file)
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].content").value("1 + 1 bằng mấy?"))
                .andExpect(jsonPath("$[0].options", hasSize(4)))
                .andExpect(jsonPath("$[0].options[3].pinLast").value(true))
                .andExpect(jsonPath("$[1].kind").value("ESSAY"))
                .andExpect(jsonPath("$[1].points").value(3.0));

        // Verify in database
        List<Question> questions = questionRepository.findByExamIdOrderByOrderNoAsc(exam.getId());
        assertThat(questions).hasSize(2);
        assertThat(questions.get(0).getContent()).isEqualTo("1 + 1 bằng mấy?");
        assertThat(questions.get(1).getKind()).isEqualTo("ESSAY");
    }

    @Test
    @DisplayName("Round 3 Bug #2: Import Excel khi answersHidden=true -> GET trả hasCorrectAnswer=true -> Lưu lại không báo lỗi giả Câu 1; báo tuần tự câu thấp đến cao")
    void testImportExcelWithAnswersHidden_SavePreservesMaskedAndValidatesSequentially() throws Exception {
        Exam exam = examRepository.save(Exam.builder()
                .courseSectionId(courseSectionA.getId())
                .title("Đề import Excel có answersHidden")
                .type("MCQ")
                .durationMinutes(45)
                .status("DRAFT")
                .answersHidden(true)
                .createdBy(teacherA.getId())
                .build());

        // Check ExamDto.editable on DRAFT
        mockMvc.perform(get("/api/v1/exams/" + exam.getId())
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.editable").value(true));

        byte[] excelBytes;
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Questions");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Loại");
            header.createCell(1).setCellValue("Nội dung");
            header.createCell(2).setCellValue("Điểm");
            header.createCell(3).setCellValue("A");
            header.createCell(4).setCellValue("B");
            header.createCell(5).setCellValue("C");
            header.createCell(6).setCellValue("D");
            header.createCell(7).setCellValue("Đúng");

            // Q1 SINGLE
            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("SINGLE");
            r1.createCell(1).setCellValue("Câu hỏi Excel 1");
            r1.createCell(2).setCellValue(2.0);
            r1.createCell(3).setCellValue("Opt A");
            r1.createCell(4).setCellValue("Opt B");
            r1.createCell(7).setCellValue("A");

            // Q2 MULTIPLE
            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue("MULTIPLE");
            r2.createCell(1).setCellValue("Câu hỏi Excel 2");
            r2.createCell(2).setCellValue(3.0);
            r2.createCell(3).setCellValue("Opt A");
            r2.createCell(4).setCellValue("Opt B");
            r2.createCell(5).setCellValue("Opt C");
            r2.createCell(7).setCellValue("A,C");

            // Q3 ESSAY without reference answer
            Row r3 = sheet.createRow(3);
            r3.createCell(0).setCellValue("ESSAY");
            r3.createCell(1).setCellValue("Câu tự luận không gợi ý");
            r3.createCell(2).setCellValue(5.0);

            wb.write(bos);
            excelBytes = bos.toByteArray();
        }

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "round3.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                excelBytes
        );

        mockMvc.perform(multipart("/api/v1/exams/" + exam.getId() + "/questions/import")
                        .file(file)
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));

        // GET questions while answersHidden=true: options[*].isCorrect hidden, hasCorrectAnswer=true
        String getJson = mockMvc.perform(get("/api/v1/exams/" + exam.getId() + "/questions")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].hasCorrectAnswer").value(true))
                .andExpect(jsonPath("$[0].options[0].isCorrect").doesNotExist())
                .andExpect(jsonPath("$[1].hasCorrectAnswer").value(true))
                .andExpect(jsonPath("$[2].hasCorrectAnswer").value(true))
                .andReturn().getResponse().getContentAsString();

        // Re-save exact GET payload -> MUST succeed (no false "Câu số 1: Chưa chọn đáp án đúng")
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/questions")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(getJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].hasCorrectAnswer").value(true));

        // Now build a 6-question list where Q1,Q2 ok (masked from DB or explicit), Q3 & Q6 missing answers, Q4 ESSAY without answer
        @SuppressWarnings("unchecked")
        List<QuestionDto> loaded = objectMapper.readValue(
                mockMvc.perform(get("/api/v1/exams/" + exam.getId() + "/questions")
                                .header("Authorization", "Bearer " + tokenTeacherA))
                        .andReturn().getResponse().getContentAsString(),
                objectMapper.getTypeFactory().constructCollectionType(List.class, QuestionDto.class)
        );

        // Keep Q1, Q2 masked from GET (index 0, 1); put ESSAY at Q4, missing MCQ at Q3 & Q6
        QuestionDto q1Masked = loaded.get(0);
        QuestionDto q2Masked = loaded.get(1);
        QuestionDto q3Missing = QuestionDto.builder()
                .kind("SINGLE").content("Câu 3 thiếu ĐA").points(BigDecimal.ONE)
                .options(List.of(
                        QuestionOptionDto.builder().content("3A").isCorrect(false).build(),
                        QuestionOptionDto.builder().content("3B").isCorrect(false).build()
                )).build();
        QuestionDto q4EssayNoRef = QuestionDto.builder()
                .kind("ESSAY").content("Câu 4 tự luận không đáp án mẫu").points(BigDecimal.ONE)
                .options(List.of()).build();
        QuestionDto q5Valid = QuestionDto.builder()
                .kind("SINGLE").content("Câu 5 hợp lệ").points(BigDecimal.ONE)
                .options(List.of(
                        QuestionOptionDto.builder().content("5A").isCorrect(true).build(),
                        QuestionOptionDto.builder().content("5B").isCorrect(false).build()
                )).build();
        QuestionDto q6Missing = QuestionDto.builder()
                .kind("MULTIPLE").content("Câu 6 thiếu ĐA").points(BigDecimal.ONE)
                .options(List.of(
                        QuestionOptionDto.builder().content("6A").isCorrect(false).build(),
                        QuestionOptionDto.builder().content("6B").isCorrect(false).build()
                )).build();

        // Missing at Q3 and Q6 -> must report lowest ("Câu số 3"), NOT Câu số 1
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/questions")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(q1Masked, q2Masked, q3Missing, q4EssayNoRef, q5Valid, q6Missing))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Câu số 3")));

        // Fix Q3, leave Q6 missing -> must report "Câu số 6"
        q3Missing.getOptions().get(0).setIsCorrect(true);
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/questions")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(q1Masked, q2Masked, q3Missing, q4EssayNoRef, q5Valid, q6Missing))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Câu số 6")));

        // Fix Q6 -> saves all 6 including ESSAY with no referenceAnswer
        q6Missing.getOptions().get(1).setIsCorrect(true);
        mockMvc.perform(post("/api/v1/exams/" + exam.getId() + "/questions")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(q1Masked, q2Masked, q3Missing, q4EssayNoRef, q5Valid, q6Missing))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)));
    }
}
