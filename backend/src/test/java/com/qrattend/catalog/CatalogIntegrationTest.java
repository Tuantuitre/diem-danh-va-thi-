package com.qrattend.catalog;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qrattend.catalog.dto.CreateClassGroupRequest;
import com.qrattend.catalog.dto.CreateCourseSectionRequest;
import com.qrattend.catalog.dto.CreateFacultyRequest;
import com.qrattend.catalog.dto.CreateSubjectRequest;
import com.qrattend.security.JwtService;
import com.qrattend.user.User;
import com.qrattend.user.UserRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayOutputStream;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class CatalogIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    private BanOverrideRepository banOverrideRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private User teacherA;
    private User teacherB;
    private String tokenTeacherA;
    private String tokenTeacherB;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 0");
        jdbcTemplate.execute("TRUNCATE TABLE attendance_record");
        jdbcTemplate.execute("TRUNCATE TABLE attendance_session");
        jdbcTemplate.execute("TRUNCATE TABLE audit_log");
        jdbcTemplate.execute("TRUNCATE TABLE ban_override");
        jdbcTemplate.execute("TRUNCATE TABLE course_section");
        jdbcTemplate.execute("TRUNCATE TABLE class_student");
        jdbcTemplate.execute("TRUNCATE TABLE student");
        jdbcTemplate.execute("TRUNCATE TABLE class_group");
        jdbcTemplate.execute("TRUNCATE TABLE subject");
        jdbcTemplate.execute("TRUNCATE TABLE faculty");
        jdbcTemplate.execute("TRUNCATE TABLE users");
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 1");

        teacherA = userRepository.save(User.builder()
                .username("gv_a")
                .passwordHash(passwordEncoder.encode("123456"))
                .fullName("Giang Vien A")
                .role("TEACHER")
                .status("ACTIVE")
                .mustChangePassword(false)
                .build());
        tokenTeacherA = jwtService.generateToken(teacherA.getUsername(), teacherA.getRole(), false);

        teacherB = userRepository.save(User.builder()
                .username("gv_b")
                .passwordHash(passwordEncoder.encode("123456"))
                .fullName("Giang Vien B")
                .role("TEACHER")
                .status("ACTIVE")
                .mustChangePassword(false)
                .build());
        tokenTeacherB = jwtService.generateToken(teacherB.getUsername(), teacherB.getRole(), false);
    }

    @Test
    void testCatalogCrudAndConstraints() throws Exception {
        // 1. Danh mục khoa do ADMIN tạo (ở đây tạo thẳng bằng repository); giảng viên KHÔNG được thêm khoa gốc
        CreateFacultyRequest facultyReq = new CreateFacultyRequest();
        facultyReq.setCode("CNTT");
        facultyReq.setName("Khoa Cong Nghe Thong Tin");

        mockMvc.perform(post("/api/v1/faculties")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(facultyReq)))
                .andExpect(status().isForbidden());

        Long facultyId = facultyRepository.save(Faculty.builder()
                .code("CNTT")
                .name("Khoa Cong Nghe Thong Tin")
                .build()).getId();

        // 1b. Chưa dạy khoa này -> không tạo được lớp; thêm vào "khoa đang dạy" rồi mới tạo được
        CreateClassGroupRequest earlyClassReq = new CreateClassGroupRequest();
        earlyClassReq.setCode("EARLY");
        earlyClassReq.setName("Lop som");
        earlyClassReq.setFacultyId(facultyId);

        mockMvc.perform(post("/api/v1/classes")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(earlyClassReq)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/teaching-faculties")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("facultyId", facultyId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("CNTT"));

        mockMvc.perform(get("/api/v1/teaching-faculties")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // 2. Create ClassGroup
        CreateClassGroupRequest classReq = new CreateClassGroupRequest();
        classReq.setCode("CNTT-K18A");
        classReq.setName("Lop CNTT K18A");
        classReq.setFacultyId(facultyId);
        classReq.setSchoolYear("2023-2027");

        String classRes = mockMvc.perform(post("/api/v1/classes")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(classReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("CNTT-K18A"))
                .andReturn().getResponse().getContentAsString();

        Long classId = objectMapper.readTree(classRes).get("id").asLong();

        // 3. Create Subject with 3 credits
        CreateSubjectRequest subjectReq = new CreateSubjectRequest();
        subjectReq.setCode("IT3242");
        subjectReq.setName("Cong nghe Java");
        subjectReq.setCredits(3);
        subjectReq.setTotalSessions(15);
        subjectReq.setFacultyId(facultyId);

        String subjectRes = mockMvc.perform(post("/api/v1/subjects")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(subjectReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.credits").value(3))
                .andReturn().getResponse().getContentAsString();

        Long subjectId = objectMapper.readTree(subjectRes).get("id").asLong();

        // 4. Giảng viên không được xoá khoa gốc (chỉ ADMIN qua /api/v1/admin/faculties)
        mockMvc.perform(delete("/api/v1/faculties/" + facultyId)
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isForbidden());

        // 5. Create CourseSection by Teacher A (totalSessions = null -> defaults to credits * 5 = 15)
        CreateCourseSectionRequest csReq = new CreateCourseSectionRequest();
        csReq.setSubjectId(subjectId);
        csReq.setClassId(classId);
        csReq.setTerm("2026-1");

        String csRes = mockMvc.perform(post("/api/v1/course-sections")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(csReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalSessions").value(15))
                .andExpect(jsonPath("$.teacherId").value(teacherA.getId()))
                .andReturn().getResponse().getContentAsString();

        Long csId = objectMapper.readTree(csRes).get("id").asLong();

        // 6. Hoàn thành (chốt) lớp dạy -> COMPLETED; sau đó xoá lớp -> 409 CONFLICT
        mockMvc.perform(post("/api/v1/classes/" + classId + "/complete")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(delete("/api/v1/classes/" + classId)
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        // 7. Teacher B cannot view, edit, or delete Teacher A's CourseSection
        mockMvc.perform(get("/api/v1/course-sections/" + csId)
                        .header("Authorization", "Bearer " + tokenTeacherB))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/course-sections/" + csId)
                        .header("Authorization", "Bearer " + tokenTeacherB))
                .andExpect(status().isForbidden());

        // Teacher B listing course sections sees empty list
        mockMvc.perform(get("/api/v1/course-sections")
                        .header("Authorization", "Bearer " + tokenTeacherB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)));

        // Teacher A listing sees 1 item
        mockMvc.perform(get("/api/v1/course-sections")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(csId));
    }

    @Test
    void testExcelImportWithValidation() throws Exception {
        // Setup Faculty and Class
        Faculty faculty = facultyRepository.save(Faculty.builder()
                .code("CNTT")
                .name("CNTT")
                .build());

        ClassGroup classGroup = classGroupRepository.save(ClassGroup.builder()
                .code("K18A")
                .name("K18A")
                .facultyId(faculty.getId())
                .build());

        // Build Excel workbook in memory
        byte[] excelBytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Students");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("MSSV");
            header.createCell(1).setCellValue("Họ và tên");
            header.createCell(2).setCellValue("Email");
            header.createCell(3).setCellValue("SĐT");

            // Row 1: Valid
            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("20230001");
            r1.createCell(1).setCellValue("Nguyen Van A");
            r1.createCell(2).setCellValue("nva@school.edu.vn");
            r1.createCell(3).setCellValue("0901234567");

            // Row 2: Valid
            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue("20230002");
            r2.createCell(1).setCellValue("Tran Thi B");
            r2.createCell(2).setCellValue("ttb@school.edu.vn");

            // Row 3: Missing MSSV (Error)
            Row r3 = sheet.createRow(3);
            r3.createCell(0).setCellValue("");
            r3.createCell(1).setCellValue("Vo Danh");

            // Row 4: Duplicate MSSV with row 1 (Error)
            Row r4 = sheet.createRow(4);
            r4.createCell(0).setCellValue("20230001");
            r4.createCell(1).setCellValue("Nguyen Van A Trung");

            workbook.write(bos);
            excelBytes = bos.toByteArray();
        }

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "students.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                excelBytes
        );

        mockMvc.perform(multipart("/api/v1/classes/" + classGroup.getId() + "/students/import")
                        .file(file)
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(2))
                .andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[0].row").value(4))
                .andExpect(jsonPath("$.errors[1].row").value(5));

        // Verify roster in class
        mockMvc.perform(get("/api/v1/classes/" + classGroup.getId() + "/students")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].studentCode").value("20230001"))
                .andExpect(jsonPath("$[1].studentCode").value("20230002"));
    }
}
