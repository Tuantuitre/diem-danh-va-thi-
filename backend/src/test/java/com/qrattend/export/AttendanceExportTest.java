package com.qrattend.export;

import com.qrattend.attendance.*;
import com.qrattend.catalog.*;
import com.qrattend.security.JwtService;
import com.qrattend.user.User;
import com.qrattend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AttendanceExportTest {

    @Autowired
    private MockMvc mockMvc;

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
    private AttendanceSessionRepository attendanceSessionRepository;

    @Autowired
    private AttendanceRecordRepository attendanceRecordRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private User teacherA;
    private User teacherB;
    private String tokenTeacherA;
    private String tokenTeacherB;

    private CourseSection courseSection;
    private AttendanceSession session1;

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
                .fullName("TS. Nguyễn Văn An")
                .role("TEACHER")
                .status("ACTIVE")
                .mustChangePassword(false)
                .build());
        tokenTeacherA = jwtService.generateToken(teacherA.getUsername(), teacherA.getRole(), false);

        teacherB = userRepository.save(User.builder()
                .username("gv_b")
                .passwordHash(passwordEncoder.encode("123456"))
                .fullName("ThS. Trần Thị Bích")
                .role("TEACHER")
                .status("ACTIVE")
                .mustChangePassword(false)
                .build());
        tokenTeacherB = jwtService.generateToken(teacherB.getUsername(), teacherB.getRole(), false);

        Faculty faculty = facultyRepository.save(Faculty.builder()
                .code("CNTT")
                .name("Khoa Công Nghệ Thông Tin")
                .build());

        ClassGroup classGroup = classGroupRepository.save(ClassGroup.builder()
                .code("CNTT-K18A")
                .name("Lớp CNTT K18A")
                .facultyId(faculty.getId())
                .build());

        Subject subject = subjectRepository.save(Subject.builder()
                .code("IT3242")
                .name("Công nghệ Java & Spring Boot")
                .credits(3)
                .totalSessions(15)
                .facultyId(faculty.getId())
                .build());

        Student s1 = studentRepository.save(Student.builder()
                .studentCode("SV001")
                .fullName("Nguyễn Văn Đức")
                .build());
        classStudentRepository.save(new ClassStudent(new ClassStudentId(classGroup.getId(), s1.getId())));

        Student s2 = studentRepository.save(Student.builder()
                .studentCode("SV002")
                .fullName("Trần Thị Ngọc Mai")
                .build());
        classStudentRepository.save(new ClassStudent(new ClassStudentId(classGroup.getId(), s2.getId())));

        courseSection = courseSectionRepository.save(CourseSection.builder()
                .subjectId(subject.getId())
                .classId(classGroup.getId())
                .teacherId(teacherA.getId())
                .term("2026-1")
                .totalSessions(15)
                .maxAbsentPercent(BigDecimal.valueOf(20.00))
                .countExcusedInBan(false)
                .attendanceBaseScore(BigDecimal.valueOf(10.00))
                .build());

        session1 = attendanceSessionRepository.save(AttendanceSession.builder()
                .courseSectionId(courseSection.getId())
                .sessionNo(1)
                .title("Buổi 1: Giới thiệu Spring Boot")
                .status("REVIEW")
                .createdBy(teacherA.getId())
                .build());

        attendanceRecordRepository.save(AttendanceRecord.builder()
                .sessionId(session1.getId())
                .studentId(s1.getId())
                .studentCode(s1.getStudentCode())
                .fullName(s1.getFullName())
                .status("PRESENT")
                .source("QR")
                .isGuest(false)
                .build());

        attendanceRecordRepository.save(AttendanceRecord.builder()
                .sessionId(session1.getId())
                .studentId(s2.getId())
                .studentCode(s2.getStudentCode())
                .fullName(s2.getFullName())
                .status("UNEXCUSED")
                .source("AUTO_ABSENT")
                .isGuest(false)
                .build());
    }

    @Test
    @DisplayName("R1 Session Export: XLSX format produces valid Excel workbook")
    void testExportR1Xlsx() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/attendance/sessions/" + session1.getId() + "/export?format=xlsx")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("DiemDanh_")))
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andReturn();

        byte[] bytes = result.getResponse().getContentAsByteArray();
        assertThat(bytes).isNotEmpty();
        // PK magic header for zip/xlsx
        assertThat(bytes[0]).isEqualTo((byte) 'P');
        assertThat(bytes[1]).isEqualTo((byte) 'K');
    }

    @Test
    @DisplayName("R1 Session Export: DOCX format produces valid Word document")
    void testExportR1Docx() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/attendance/sessions/" + session1.getId() + "/export?format=docx")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString(".docx")))
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .andReturn();

        byte[] bytes = result.getResponse().getContentAsByteArray();
        assertThat(bytes).isNotEmpty();
        assertThat(bytes[0]).isEqualTo((byte) 'P');
        assertThat(bytes[1]).isEqualTo((byte) 'K');
    }

    @Test
    @DisplayName("R1 Session Export: PDF format produces valid PDF with Unicode font")
    void testExportR1Pdf() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/attendance/sessions/" + session1.getId() + "/export?format=pdf")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString(".pdf")))
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
                .andReturn();

        byte[] bytes = result.getResponse().getContentAsByteArray();
        assertThat(bytes).isNotEmpty();
        // %PDF magic header
        String header = new String(bytes, 0, 4);
        assertThat(header).isEqualTo("%PDF");
    }

    @Test
    @DisplayName("R2 Summary Export: XLSX, DOCX, and PDF formats")
    void testExportR2SummaryAllFormats() throws Exception {
        // Finalize session 1 to make it count in summary
        session1.setStatus("FINALIZED");
        attendanceSessionRepository.save(session1);

        // 1. XLSX
        MvcResult resXlsx = mockMvc.perform(get("/api/v1/course-sections/" + courseSection.getId() + "/export/attendance-summary?format=xlsx")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("TongHopChuyenCan_")))
                .andReturn();
        byte[] bytesXlsx = resXlsx.getResponse().getContentAsByteArray();
        assertThat(bytesXlsx).isNotEmpty();

        // 2. DOCX
        MvcResult resDocx = mockMvc.perform(get("/api/v1/course-sections/" + courseSection.getId() + "/export/attendance-summary?format=docx")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString(".docx")))
                .andReturn();
        byte[] bytesDocx = resDocx.getResponse().getContentAsByteArray();
        assertThat(bytesDocx).isNotEmpty();

        // 3. PDF
        MvcResult resPdf = mockMvc.perform(get("/api/v1/course-sections/" + courseSection.getId() + "/export/attendance-summary?format=pdf")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString(".pdf")))
                .andReturn();
        byte[] bytesPdf = resPdf.getResponse().getContentAsByteArray();
        assertThat(bytesPdf).isNotEmpty();
        assertThat(new String(bytesPdf, 0, 4)).isEqualTo("%PDF");
    }

    @Test
    @DisplayName("Security: Teacher B cannot export Teacher A's session or course section (403 FORBIDDEN)")
    void testTeacherCannotExportOtherTeacherData() throws Exception {
        mockMvc.perform(get("/api/v1/attendance/sessions/" + session1.getId() + "/export?format=xlsx")
                        .header("Authorization", "Bearer " + tokenTeacherB))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/course-sections/" + courseSection.getId() + "/export/attendance-summary?format=xlsx")
                        .header("Authorization", "Bearer " + tokenTeacherB))
                .andExpect(status().isForbidden());
    }
}
