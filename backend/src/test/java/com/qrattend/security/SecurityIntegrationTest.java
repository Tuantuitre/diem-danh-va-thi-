package com.qrattend.security;

import com.qrattend.user.User;
import com.qrattend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private Long adminId;
    private String adminToken;
    private String teacherToken;
    private String mustChangePasswordToken;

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

        // 1. Admin user
        User admin = User.builder()
                .username("admin_test")
                .passwordHash(passwordEncoder.encode("123456"))
                .fullName("Admin Test")
                .role("ADMIN")
                .status("ACTIVE")
                .mustChangePassword(false)
                .build();
        admin = userRepository.save(admin);
        adminId = admin.getId();
        adminToken = jwtService.generateToken(admin.getUsername(), admin.getRole(), false);

        // 2. Teacher user
        User teacher = User.builder()
                .username("teacher_test")
                .passwordHash(passwordEncoder.encode("123456"))
                .fullName("Teacher Test")
                .role("TEACHER")
                .status("ACTIVE")
                .mustChangePassword(false)
                .build();
        userRepository.save(teacher);
        teacherToken = jwtService.generateToken(teacher.getUsername(), teacher.getRole(), false);

        // 3. User with must_change_password
        User userNew = User.builder()
                .username("new_teacher")
                .passwordHash(passwordEncoder.encode("123456"))
                .fullName("New Teacher")
                .role("TEACHER")
                .status("ACTIVE")
                .mustChangePassword(true)
                .build();
        userRepository.save(userNew);
        mustChangePasswordToken = jwtService.generateToken(userNew.getUsername(), userNew.getRole(), true);
    }

    @Test
    void teacherCannotAccessAdminEndpoints_Returns403() throws Exception {
        mockMvc.perform(get("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCannotAccessTeacherAttendanceEndpoints_Returns403() throws Exception {
        mockMvc.perform(get("/api/v1/attendance/sessions")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanAccessAdminEndpoints_Returns200() throws Exception {
        mockMvc.perform(get("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
    }

    @Test
    void userWithMustChangePassword_BlockedFromNormalEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/attendance/sessions")
                        .header("Authorization", "Bearer " + mustChangePasswordToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MUST_CHANGE_PASSWORD"));
    }

    @Test
    void userWithMustChangePassword_CanAccessAuthMe() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + mustChangePasswordToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("new_teacher"))
                .andExpect(jsonPath("$.mustChangePassword").value(true));
    }

    @Test
    void publicLoginEndpoint_WithoutToken_Returns200() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin_test\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.user.username").value("admin_test"));
    }

    @Test
    void publicLoginEndpoint_WithWrongPassword_Returns401Not403() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/login")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin_test\",\"password\":\"wrongpassword\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void adminCannotLockSelf_Returns403Forbidden() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/v1/admin/users/" + adminId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"LOCKED\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Quản trị viên tuyệt đối không được phép tự khoá tài khoản của chính mình"));
    }

    @Test
    void adminCanCreateNewUser_Returns200() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"new_gv_99\",\"fullName\":\"Giang Vien 99\",\"email\":\"gv99@school.edu.vn\",\"role\":\"TEACHER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("new_gv_99"))
                .andExpect(jsonPath("$.mustChangePassword").value(true));
    }
}
