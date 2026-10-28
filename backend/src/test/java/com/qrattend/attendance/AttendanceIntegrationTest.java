package com.qrattend.attendance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qrattend.attendance.dto.CreateRecordRequest;
import com.qrattend.attendance.dto.CreateSessionRequest;
import com.qrattend.attendance.dto.PublicAttendanceDtos.CheckInRequest;
import com.qrattend.attendance.dto.UpdateRecordRequest;
import com.qrattend.attendance.dto.UpdateSessionLocationRequest;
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
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AttendanceIntegrationTest {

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
    private AttendanceSessionRepository attendanceSessionRepository;

    @Autowired
    private AttendanceRecordRepository attendanceRecordRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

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

    private CourseSection courseSection;
    private Student student1;
    private Student student2;
    private Student student3;
    private ClassGroup classGroup;

    // Room center: 10.7769, 106.7009 (radius 20m)
    private static final BigDecimal ROOM_LAT = BigDecimal.valueOf(10.7769000);
    private static final BigDecimal ROOM_LNG = BigDecimal.valueOf(106.7009000);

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

        Faculty faculty = facultyRepository.save(Faculty.builder()
                .code("CNTT")
                .name("Khoa Cong Nghe Thong Tin")
                .build());

        classGroup = classGroupRepository.save(ClassGroup.builder()
                .code("CNTT-K18A")
                .name("Lop CNTT K18A")
                .facultyId(faculty.getId())
                .build());

        Subject subject = subjectRepository.save(Subject.builder()
                .code("IT3242")
                .name("Cong nghe Java")
                .credits(3)
                .totalSessions(15)
                .facultyId(faculty.getId())
                .build());

        student1 = studentRepository.save(Student.builder()
                .studentCode("SV001")
                .fullName("Nguyen Van A")
                .build());
        classStudentRepository.save(new ClassStudent(new ClassStudentId(classGroup.getId(), student1.getId())));

        student2 = studentRepository.save(Student.builder()
                .studentCode("SV002")
                .fullName("Tran Thi B")
                .build());
        classStudentRepository.save(new ClassStudent(new ClassStudentId(classGroup.getId(), student2.getId())));

        student3 = studentRepository.save(Student.builder()
                .studentCode("SV003")
                .fullName("Le Van C")
                .build());
        classStudentRepository.save(new ClassStudent(new ClassStudentId(classGroup.getId(), student3.getId())));

        Student student4 = studentRepository.save(Student.builder()
                .studentCode("SV004")
                .fullName("Pham Van D")
                .build());
        classStudentRepository.save(new ClassStudent(new ClassStudentId(classGroup.getId(), student4.getId())));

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
    }

    @Test
    @DisplayName("Phase 3 Full Lifecycle: create -> open -> check-in -> upgrade -> complete -> finalize blocked by PENDING -> finalize -> unlock with audit")
    void testFullAttendanceLifecycle() throws Exception {
        // 1. Teacher A creates attendance session
        CreateSessionRequest createReq = new CreateSessionRequest();
        createReq.setCourseSectionId(courseSection.getId());
        createReq.setTitle("Buổi 1: Giới thiệu môn học");
        createReq.setGeoRequired(true);
        createReq.setGeoRadiusM(20);
        createReq.setGeoLat(ROOM_LAT);
        createReq.setGeoLng(ROOM_LNG);

        String createRes = mockMvc.perform(post("/api/v1/attendance/sessions")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.sessionNo").value(1))
                .andReturn().getResponse().getContentAsString();

        Long sessionId = objectMapper.readTree(createRes).get("id").asLong();

        // 2. Teacher A opens attendance session
        String openRes = mockMvc.perform(post("/api/v1/attendance/sessions/" + sessionId + "/open")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.qrToken").isNotEmpty())
                .andExpect(jsonPath("$.joinCode").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        String qrToken = objectMapper.readTree(openRes).get("qrToken").asText();
        String joinCode = objectMapper.readTree(openRes).get("joinCode").asText();
        assertThat(joinCode).hasSize(6);

        // 3. Public info check
        mockMvc.perform(get("/api/v1/public/attendance/" + qrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseName").value("Cong nghe Java"))
                .andExpect(jsonPath("$.status").value("OPEN"));

        // 4. Student 1 checks in inside geofence (~5m away) -> PRESENT
        CheckInRequest checkIn1 = new CheckInRequest();
        checkIn1.setStudentCode("SV001");
        checkIn1.setFullName("Nguyen Van A");
        checkIn1.setLat(BigDecimal.valueOf(10.7769300));
        checkIn1.setLng(BigDecimal.valueOf(106.7009300));
        checkIn1.setAccuracyM(5);
        checkIn1.setDeviceId("device-1");

        mockMvc.perform(post("/api/v1/public/attendance/" + qrToken + "/check-in")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(checkIn1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"))
                .andExpect(jsonPath("$.locationStatus").value("OK"));

        // 4b. B1 (T7): họ tên sai / MSSV sai / MSSV không tồn tại → CÙNG một phản hồi, không tạo bản ghi
        String[][] badIdentities = {
                {"SV004", "Ten Hoan Toan Sai"},      // MSSV có trong lớp nhưng sai họ tên
                {"SV004", "Pham Van"},               // thiếu từ
                {"SV999", "Pham Van D"},             // MSSV không tồn tại
        };
        String firstBody = null;
        for (String[] id : badIdentities) {
            CheckInRequest bad = new CheckInRequest();
            bad.setStudentCode(id[0]);
            bad.setFullName(id[1]);
            bad.setLat(BigDecimal.valueOf(10.7769300));
            bad.setLng(BigDecimal.valueOf(106.7009300));
            bad.setAccuracyM(5);
            String body = mockMvc.perform(post("/api/v1/public/attendance/" + qrToken + "/check-in")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(bad)))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.code").value("IDENTITY_MISMATCH"))
                    .andReturn().getResponse().getContentAsString();
            String msg = objectMapper.readTree(body).get("message").asText();
            if (firstBody == null) firstBody = msg;
            assertThat(msg).isEqualTo(firstBody); // cùng thông báo cho mọi nguyên nhân
            assertThat(msg).doesNotContain(id[0]); // không lộ MSSV
        }
        assertThat(attendanceRecordRepository
                .findBySessionIdAndStudentCodeIgnoreCase(sessionId, "SV004")).isEmpty();
        assertThat(attendanceRecordRepository
                .findBySessionIdAndStudentCodeIgnoreCase(sessionId, "SV999")).isEmpty();

        // 4c. Thiếu họ tên → 400 VALIDATION_ERROR (họ tên bắt buộc)
        CheckInRequest noName = new CheckInRequest();
        noName.setStudentCode("SV004");
        mockMvc.perform(post("/api/v1/public/attendance/" + qrToken + "/check-in")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(noName)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // 5. Student 2 checks in outside geofence (300m away) -> UNEXCUSED, OUT_OF_RANGE
        CheckInRequest checkIn2 = new CheckInRequest();
        checkIn2.setStudentCode("SV002");
        checkIn2.setFullName("tran thi b"); // B1: không phân biệt hoa/thường
        checkIn2.setLat(BigDecimal.valueOf(10.7795000));
        checkIn2.setLng(BigDecimal.valueOf(106.7009000));
        checkIn2.setAccuracyM(10);
        checkIn2.setDeviceId("device-2");

        mockMvc.perform(post("/api/v1/public/attendance/" + qrToken + "/check-in")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(checkIn2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNEXCUSED"))
                .andExpect(jsonPath("$.locationStatus").value("OUT_OF_RANGE"));

        // 6. Student 3 checks in with no GPS -> PENDING, NO_GPS
        CheckInRequest checkIn3 = new CheckInRequest();
        checkIn3.setStudentCode("SV003");
        checkIn3.setFullName("Le Van C");
        checkIn3.setDeviceId("device-3");

        mockMvc.perform(post("/api/v1/public/attendance/" + qrToken + "/check-in")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(checkIn3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.locationStatus").value("MISSING"));

        // 7. Student 3 re-checks in with valid GPS -> UPGRADED from PENDING to PRESENT
        CheckInRequest checkIn3Upgrade = new CheckInRequest();
        checkIn3Upgrade.setStudentCode("SV003");
        checkIn3Upgrade.setFullName("  Le   Van C "); // B1: khoảng trắng thừa vẫn khớp
        checkIn3Upgrade.setLat(BigDecimal.valueOf(10.7769100));
        checkIn3Upgrade.setLng(BigDecimal.valueOf(106.7009100));
        checkIn3Upgrade.setAccuracyM(8);
        checkIn3Upgrade.setDeviceId("device-3");

        mockMvc.perform(post("/api/v1/public/attendance/" + qrToken + "/check-in")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(checkIn3Upgrade)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"))
                .andExpect(jsonPath("$.locationStatus").value("OK"));

        // Verify Student 3 record is now PRESENT in DB
        AttendanceRecord s3Record = attendanceRecordRepository
                .findBySessionIdAndStudentCodeIgnoreCase(sessionId, "SV003").orElseThrow();
        assertThat(s3Record.getStatus()).isEqualTo("PRESENT");

        // 8. Teacher A completes session -> status becomes REVIEW
        mockMvc.perform(post("/api/v1/attendance/sessions/" + sessionId + "/complete")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVIEW"));

        // 9a. Không có sinh viên vãng lai: thêm tay SV ngoài danh sách lớp bị từ chối
        CreateRecordRequest outsiderReq = new CreateRecordRequest();
        outsiderReq.setStudentCode("SV_GUEST");
        outsiderReq.setFullName("Sinh Vien Ngoai Lop");
        outsiderReq.setStatus("PRESENT");

        mockMvc.perform(post("/api/v1/attendance/sessions/" + sessionId + "/records")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(outsiderReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // 9b. Add a roster student (SV004) whose status is PENDING to test finalization blocker
        CreateRecordRequest pendingReq = new CreateRecordRequest();
        pendingReq.setStudentCode("SV004");
        pendingReq.setFullName("Pham Van D");
        pendingReq.setStatus("PENDING");

        mockMvc.perform(post("/api/v1/attendance/sessions/" + sessionId + "/records")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pendingReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));

        // 10. Attempt to FINALIZE while PENDING records exist -> MUST return 409 STATE_INVALID
        mockMvc.perform(post("/api/v1/attendance/sessions/" + sessionId + "/finalize")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STATE_INVALID"))
                .andExpect(jsonPath("$.extra.pendingRecordIds").isArray());

        // 11. Teacher A resolves the PENDING record to PRESENT
        AttendanceRecord guestRecord = attendanceRecordRepository
                .findBySessionIdAndStudentCodeIgnoreCase(sessionId, "SV004").orElseThrow();

        UpdateRecordRequest updateReq = new UpdateRecordRequest();
        updateReq.setStatus("PRESENT");
        updateReq.setNote("Đã xác minh mặt trực tiếp");

        mockMvc.perform(put("/api/v1/attendance/records/" + guestRecord.getId())
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"));

        // 12. Finalize session now SUCCEEDS
        mockMvc.perform(post("/api/v1/attendance/sessions/" + sessionId + "/finalize")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINALIZED"));

        // 13. Unlock session requires reason, records audit log
        UpdateSessionLocationRequest.UnlockPayload unlockReq = new UpdateSessionLocationRequest.UnlockPayload();
        unlockReq.setReason("Cần sửa nhầm sinh viên SV002 do định vị sai lệch");

        mockMvc.perform(post("/api/v1/attendance/sessions/" + sessionId + "/unlock")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(unlockReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVIEW"));

        // Verify audit log entry
        List<AuditLog> auditLogs = auditLogRepository.findAll();
        assertThat(auditLogs).hasSize(1);
        assertThat(auditLogs.get(0).getAction()).isEqualTo("UNLOCK_ATTENDANCE_SESSION");
        assertThat(auditLogs.get(0).getDetail()).contains("Cần sửa nhầm sinh viên");

        // 14. Ownership check: Teacher B cannot manage Teacher A's session -> 403 FORBIDDEN
        mockMvc.perform(get("/api/v1/attendance/sessions/" + sessionId)
                        .header("Authorization", "Bearer " + tokenTeacherB))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/attendance/sessions/" + sessionId + "/complete")
                        .header("Authorization", "Bearer " + tokenTeacherB))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- R1.4

    @Test
    @DisplayName("R1.4: cờ cộng dồn khi nâng cấp PENDING→PRESENT; cùng MSSV khác thiết bị → 409 DEVICE_MISMATCH + cờ DEVICE_CONFLICT, không đổi trạng thái")
    void testCumulativeFlagsAndDeviceConflict() throws Exception {
        String qrToken = createAndOpenSession();
        Long sessionId = attendanceSessionRepository.findAll().get(0).getId();

        BigDecimal nearLat = BigDecimal.valueOf(10.7769300);
        BigDecimal nearLng = BigDecimal.valueOf(106.7009300);

        // (a) SV003: không GPS -> PENDING + NO_GPS; điểm danh lại cùng thiết bị có GPS -> PRESENT, cờ NO_GPS VẬN CÒN
        checkInAs(qrToken, "SV003", "Le Van C", null, null, null, "device-3")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
        checkInAs(qrToken, "SV003", "Le Van C", nearLat, nearLng, 5, "device-3")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"));
        AttendanceRecord sv3 = recordOf(sessionId, "SV003");
        assertThat(sv3.getStatus()).isEqualTo("PRESENT");
        assertThat(RecordFlags.contains(sv3.getFlags(), "NO_GPS")).as("cờ NO_GPS phải còn sau khi nâng cấp").isTrue();

        // (b) SV001: đã PRESENT bằng device-1; gửi lại từ device-9 -> 409 DEVICE_MISMATCH
        checkInAs(qrToken, "SV001", "Nguyen Van A", nearLat, nearLng, 5, "device-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"));
        checkInAs(qrToken, "SV001", "Nguyen Van A", nearLat, nearLng, 5, "device-9")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEVICE_MISMATCH"))
                .andExpect(jsonPath("$.extra.reason").value("DEVICE_CONFLICT"));
        AttendanceRecord sv1 = recordOf(sessionId, "SV001");
        assertThat(sv1.getStatus()).as("không đổi trạng thái").isEqualTo("PRESENT");
        assertThat(sv1.getDeviceId()).as("không ghi đè thiết bị đã ghi").isEqualTo("device-1");
        assertThat(RecordFlags.contains(sv1.getFlags(), "DEVICE_CONFLICT")).isTrue();

        // Gửi 409 lặp lại không nhân đôi cờ
        checkInAs(qrToken, "SV001", "Nguyen Van A", nearLat, nearLng, 5, "device-9")
                .andExpect(status().isConflict());
        assertThat(recordOf(sessionId, "SV001").getFlags().split(","))
                .containsOnlyOnce("DEVICE_CONFLICT");

        // Thiết bị gốc gửi lại -> vẫn idempotent 200
        checkInAs(qrToken, "SV001", "Nguyen Van A", nearLat, nearLng, 5, "device-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"));

        // (c) SV002: PENDING (không GPS) bằng device-2; thiết bị khác có GPS -> 409, vẫn PENDING (không được nâng cấp hộ)
        checkInAs(qrToken, "SV002", "Tran Thi B", null, null, null, "device-2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
        checkInAs(qrToken, "SV002", "Tran Thi B", nearLat, nearLng, 5, "device-7")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEVICE_MISMATCH"));
        AttendanceRecord sv2 = recordOf(sessionId, "SV002");
        assertThat(sv2.getStatus()).isEqualTo("PENDING");
        assertThat(sv2.getDeviceId()).isEqualTo("device-2");
        assertThat(RecordFlags.contains(sv2.getFlags(), "NO_GPS")).isTrue();
        assertThat(RecordFlags.contains(sv2.getFlags(), "DEVICE_CONFLICT")).isTrue();

        // Thiết bị gốc bật GPS rồi điểm danh lại -> PRESENT; cả NO_GPS lẫn DEVICE_CONFLICT đều còn (cộng dồn)
        checkInAs(qrToken, "SV002", "Tran Thi B", nearLat, nearLng, 5, "device-2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"));
        sv2 = recordOf(sessionId, "SV002");
        assertThat(sv2.getStatus()).isEqualTo("PRESENT");
        assertThat(RecordFlags.contains(sv2.getFlags(), "NO_GPS")).isTrue();
        assertThat(RecordFlags.contains(sv2.getFlags(), "DEVICE_CONFLICT")).isTrue();

        // (d) Không gửi deviceId: không coi là xung đột và KHÔNG xoá thiết bị đã ghi
        checkInAs(qrToken, "SV001", "Nguyen Van A", nearLat, nearLng, 5, null)
                .andExpect(status().isOk());
        assertThat(recordOf(sessionId, "SV001").getDeviceId()).isEqualTo("device-1");
    }

    // ---------------------------------------------------------------- R1.5

    @Test
    @DisplayName("R1.5 (B2): số bản ghi ≤ sĩ số; SV bị xoá khỏi lớp sau khi điểm danh → cờ NOT_IN_ROSTER ở buổi chưa chốt (không đổi trạng thái, không đụng buổi đã chốt); thêm lại → gỡ cờ")
    void testRosterBoundAndNotInRosterFlag() throws Exception {
        String qrToken = createAndOpenSession();
        Long sessionId = attendanceSessionRepository.findAll().get(0).getId();
        BigDecimal nearLat = BigDecimal.valueOf(10.7769300);
        BigDecimal nearLng = BigDecimal.valueOf(106.7009300);

        // B2: 4 SV trong danh sách, mỗi SV gửi 3 lần (cùng thiết bị) → đúng 4 bản ghi, không vượt sĩ số
        String[][] roster = {
                {"SV001", "Nguyen Van A"}, {"SV002", "Tran Thi B"}, {"SV003", "Le Van C"}, {"SV004", "Pham Van D"}
        };
        for (int round = 0; round < 3; round++) {
            for (String[] sv : roster) {
                checkInAs(qrToken, sv[0], sv[1], nearLat, nearLng, 5, "dev-" + sv[0])
                        .andExpect(status().isOk());
            }
        }
        // SV ngoài danh sách không thể tạo thêm bản ghi
        checkInAs(qrToken, "SV999", "Nguoi La", nearLat, nearLng, 5, "dev-x")
                .andExpect(status().isUnprocessableEntity());
        long rosterSize = classStudentRepository.countByIdClassId(classGroup.getId());
        assertThat(rosterSize).isEqualTo(4L);
        assertThat(attendanceRecordRepository.countBySessionId(sessionId))
                .as("tổng bản ghi không được vượt sĩ số").isLessThanOrEqualTo(rosterSize).isEqualTo(4L);

        // Buổi đã CHỐT (dựng trực tiếp qua repository để không phụ thuộc luồng chuyển trạng thái) có bản ghi của SV003
        AttendanceSession finalized = attendanceSessionRepository.save(AttendanceSession.builder()
                .courseSectionId(courseSection.getId())
                .sessionNo(2)
                .title("Buổi đã chốt")
                .status("FINALIZED")
                .createdBy(teacherA.getId())
                .build());
        attendanceRecordRepository.save(AttendanceRecord.builder()
                .sessionId(finalized.getId())
                .studentId(student3.getId())
                .studentCode("SV003")
                .fullName("Le Van C")
                .status("PRESENT")
                .source("QR")
                .build());

        // Xoá SV002 và SV003 khỏi danh sách lớp
        removeFromClass(student2);
        removeFromClass(student3);

        AttendanceRecord sv2 = recordOf(sessionId, "SV002");
        assertThat(RecordFlags.contains(sv2.getFlags(), "NOT_IN_ROSTER")).as("SV002 bị đánh dấu").isTrue();
        assertThat(sv2.getStatus()).as("không tự đổi trạng thái").isEqualTo("PRESENT");
        assertThat(RecordFlags.contains(recordOf(sessionId, "SV003").getFlags(), "NOT_IN_ROSTER")).isTrue();
        assertThat(RecordFlags.contains(recordOf(sessionId, "SV001").getFlags(), "NOT_IN_ROSTER"))
                .as("SV còn trong danh sách không bị đánh dấu").isFalse();
        assertThat(RecordFlags.contains(recordOf(finalized.getId(), "SV003").getFlags(), "NOT_IN_ROSTER"))
                .as("buổi FINALIZED đã khoá dữ liệu, không đánh dấu").isFalse();

        // Xoá lặp lại (SV đã không còn trong lớp) không nhân đôi cờ
        removeFromClass(student2);
        assertThat(recordOf(sessionId, "SV002").getFlags().split(",")).containsOnlyOnce("NOT_IN_ROSTER");

        // Thêm SV002 lại vào lớp → gỡ cờ (SV003 vẫn bị đánh dấu)
        mockMvc.perform(post("/api/v1/classes/" + classGroup.getId() + "/students")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("studentId", student2.getId()))))
                .andExpect(status().isCreated());
        assertThat(RecordFlags.contains(recordOf(sessionId, "SV002").getFlags(), "NOT_IN_ROSTER")).isFalse();
        assertThat(RecordFlags.contains(recordOf(sessionId, "SV003").getFlags(), "NOT_IN_ROSTER")).isTrue();
    }

    private void removeFromClass(Student student) throws Exception {
        mockMvc.perform(delete("/api/v1/classes/" + classGroup.getId() + "/students/" + student.getId())
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isNoContent());
    }

    // ---------------------------------------------------------------- R1.6

    @Test
    @DisplayName("R1.6: r=20m → 35m PENDING+OUT_OF_RANGE_NEAR; 60m UNEXCUSED+OUT_OF_RANGE; nâng cấp UNEXCUSED→PENDING→PRESENT, không hạ cấp, cờ cộng dồn")
    void testBufferZoneStatuses() throws Exception {
        String qrToken = createAndOpenSession();
        Long sessionId = attendanceSessionRepository.findAll().get(0).getId();

        BigDecimal lng = BigDecimal.valueOf(106.7009000);
        BigDecimal at5m = BigDecimal.valueOf(10.7769450);   // ~5 m
        BigDecimal at35m = BigDecimal.valueOf(10.7772148);  // ~35 m  (r < d ≤ 2r)
        BigDecimal at60m = BigDecimal.valueOf(10.7774396);  // ~60 m  (d > 2r)

        // SV001: 35 m → PENDING (không tự phạt), locationStatus OUT_OF_RANGE_NEAR
        checkInAs(qrToken, "SV001", "Nguyen Van A", at35m, lng, 5, "device-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.locationStatus").value("OUT_OF_RANGE_NEAR"));
        AttendanceRecord sv1 = recordOf(sessionId, "SV001");
        assertThat(RecordFlags.contains(sv1.getFlags(), "OUT_OF_RANGE_NEAR")).isTrue();
        assertThat(RecordFlags.contains(sv1.getFlags(), "OUT_OF_RANGE")).as("cờ NEAR không được là OUT_OF_RANGE").isFalse();

        // Điểm danh lại ở 60 m KHÔNG hạ cấp PENDING xuống UNEXCUSED
        checkInAs(qrToken, "SV001", "Nguyen Van A", at60m, lng, 5, "device-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locationStatus").value("OUT_OF_RANGE"));
        assertThat(recordOf(sessionId, "SV001").getStatus()).isEqualTo("PENDING");

        // SV002: 60 m → UNEXCUSED + OUT_OF_RANGE
        checkInAs(qrToken, "SV002", "Tran Thi B", at60m, lng, 5, "device-2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNEXCUSED"))
                .andExpect(jsonPath("$.locationStatus").value("OUT_OF_RANGE"));
        assertThat(RecordFlags.contains(recordOf(sessionId, "SV002").getFlags(), "OUT_OF_RANGE")).isTrue();

        // SV002 quay lại vùng đệm → nâng UNEXCUSED → PENDING (A41), cả hai cờ cùng còn
        checkInAs(qrToken, "SV002", "Tran Thi B", at35m, lng, 5, "device-2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.locationStatus").value("OUT_OF_RANGE_NEAR"));
        AttendanceRecord sv2 = recordOf(sessionId, "SV002");
        assertThat(sv2.getStatus()).isEqualTo("PENDING");
        assertThat(RecordFlags.contains(sv2.getFlags(), "OUT_OF_RANGE")).isTrue();
        assertThat(RecordFlags.contains(sv2.getFlags(), "OUT_OF_RANGE_NEAR")).isTrue();

        // Rồi vào hẳn trong phạm vi → PRESENT, cờ cũ vẫn còn (cộng dồn)
        checkInAs(qrToken, "SV002", "Tran Thi B", at5m, lng, 5, "device-2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRESENT"));
        sv2 = recordOf(sessionId, "SV002");
        assertThat(sv2.getStatus()).isEqualTo("PRESENT");
        assertThat(RecordFlags.contains(sv2.getFlags(), "OUT_OF_RANGE_NEAR")).isTrue();

        // Ngược lại: đã PRESENT thì ra xa không bị hạ cấp
        checkInAs(qrToken, "SV002", "Tran Thi B", at60m, lng, 5, "device-2")
                .andExpect(status().isOk());
        assertThat(recordOf(sessionId, "SV002").getStatus()).isEqualTo("PRESENT");
    }

    /** Tạo + mở buổi điểm danh có geofence quanh {@link #ROOM_LAT}/{@link #ROOM_LNG}; trả về qrToken. */
    private String createAndOpenSession() throws Exception {
        CreateSessionRequest createReq = new CreateSessionRequest();
        createReq.setCourseSectionId(courseSection.getId());
        createReq.setTitle("Buổi R1.4");
        createReq.setGeoRequired(true);
        createReq.setGeoRadiusM(20);
        createReq.setGeoLat(ROOM_LAT);
        createReq.setGeoLng(ROOM_LNG);

        String createRes = mockMvc.perform(post("/api/v1/attendance/sessions")
                        .header("Authorization", "Bearer " + tokenTeacherA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long sessionId = objectMapper.readTree(createRes).get("id").asLong();

        String openRes = mockMvc.perform(post("/api/v1/attendance/sessions/" + sessionId + "/open")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(openRes).get("qrToken").asText();
    }

    private org.springframework.test.web.servlet.ResultActions checkInAs(
            String qrToken, String code, String name,
            BigDecimal lat, BigDecimal lng, Integer accuracyM, String deviceId) throws Exception {
        CheckInRequest req = new CheckInRequest();
        req.setStudentCode(code);
        req.setFullName(name);
        req.setLat(lat);
        req.setLng(lng);
        req.setAccuracyM(accuracyM);
        req.setDeviceId(deviceId);
        return mockMvc.perform(post("/api/v1/public/attendance/" + qrToken + "/check-in")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)));
    }

    private AttendanceRecord recordOf(Long sessionId, String code) {
        return attendanceRecordRepository
                .findBySessionIdAndStudentCodeIgnoreCase(sessionId, code).orElseThrow();
    }
}
