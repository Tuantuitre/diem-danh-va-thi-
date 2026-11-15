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
import com.qrattend.ratelimit.RateLimitService;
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

    // Room center: 10.7769, 106.7009 (radius 20m)
    private static final BigDecimal ROOM_LAT = BigDecimal.valueOf(10.7769000);
    private static final BigDecimal ROOM_LNG = BigDecimal.valueOf(106.7009000);

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Autowired
    private RateLimitService rateLimitService;

    @BeforeEach
    void setUp() {
        rateLimitService.clearAll();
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

        ClassGroup classGroup = classGroupRepository.save(ClassGroup.builder()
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
        createReq.setTitle("Buá»•i 1: Giá»›i thiá»‡u mÃ´n há»c");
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

        // 5. Student 2 checks in outside geofence (300m away) -> UNEXCUSED, OUT_OF_RANGE
        CheckInRequest checkIn2 = new CheckInRequest();
        checkIn2.setStudentCode("SV002");
        checkIn2.setFullName("Tran Thi B");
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
        checkIn3Upgrade.setFullName("Le Van C");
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

        // 9a. KhÃ´ng cÃ³ sinh viÃªn vÃ£ng lai: thÃªm tay SV ngoÃ i danh sÃ¡ch lá»›p bá»‹ tá»« chá»‘i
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

        // 8. Teacher A completes session -> status becomes REVIEW
        mockMvc.perform(post("/api/v1/attendance/sessions/" + sessionId + "/complete")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVIEW"));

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
        updateReq.setNote("ÄÃ£ xÃ¡c minh máº·t trá»±c tiáº¿p");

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
        unlockReq.setReason("Cáº§n sá»­a nháº§m sinh viÃªn SV002 do Ä‘á»‹nh vá»‹ sai lá»‡ch");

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
        assertThat(auditLogs.get(0).getDetail()).contains("Cáº§n sá»­a nháº§m sinh viÃªn");

        // 14. Ownership check: Teacher B cannot manage Teacher A's session -> 403 FORBIDDEN
        mockMvc.perform(get("/api/v1/attendance/sessions/" + sessionId)
                        .header("Authorization", "Bearer " + tokenTeacherB))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/attendance/sessions/" + sessionId + "/complete")
                        .header("Authorization", "Bearer " + tokenTeacherB))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Faceted Filter: subjectId, term, cohort, classId, sessionNo and teacher isolation")
    void testAttendanceSessionFacetedFiltering() throws Exception {
        Faculty faculty = facultyRepository.findAll().get(0);

        // Class 1 from setUp: CNTT-K18A (cohort 18 via code), assign cohort 18 to student1
        student1.setCohort(18);
        studentRepository.save(student1);

        // Class 2: CNTT-K17A (cohort 17 via code and student)
        ClassGroup classK17 = classGroupRepository.save(ClassGroup.builder()
                .code("CNTT-K17A")
                .name("Lop CNTT K17A")
                .facultyId(faculty.getId())
                .build());
        Student svK17 = studentRepository.save(Student.builder()
                .studentCode("SV_K17")
                .fullName("Sinh Vien K17")
                .cohort(17)
                .build());
        classStudentRepository.save(new ClassStudent(new ClassStudentId(classK17.getId(), svK17.getId())));

        // Class 3: LOP-KHONG-KHOA (no Kxx in code, no student cohort -> cohort -1)
        ClassGroup classNoCohort = classGroupRepository.save(ClassGroup.builder()
                .code("LOP-KHONG-KHOA")
                .name("Lop Khong Khoa")
                .facultyId(faculty.getId())
                .build());

        // Subject 1 from setUp: IT3242 ("Cong nghe Java")
        Subject sub1 = subjectRepository.findAll().get(0);
        // Subject 2: IT3090 ("Co so du lieu")
        Subject sub2 = subjectRepository.save(Subject.builder()
                .code("IT3090")
                .name("Co so du lieu")
                .credits(3)
                .totalSessions(15)
                .facultyId(faculty.getId())
                .build());
        // Subject 3: only taught by Teacher B (must NOT leak to Teacher A)
        Subject subTeacherB = subjectRepository.save(Subject.builder()
                .code("IT9999")
                .name("Mon Rieng GV B")
                .credits(2)
                .totalSessions(10)
                .facultyId(faculty.getId())
                .build());

        // CourseSections for Teacher A:
        // cs1 (from setUp): sub1 (IT3242), CNTT-K18A, term "2026-1"
        // cs2: sub2 (IT3090), CNTT-K17A, term "2025-2"
        CourseSection cs2 = courseSectionRepository.save(CourseSection.builder()
                .subjectId(sub2.getId())
                .classId(classK17.getId())
                .teacherId(teacherA.getId())
                .term("2025-2")
                .totalSessions(15)
                .maxAbsentPercent(BigDecimal.valueOf(20.00))
                .countExcusedInBan(false)
                .attendanceBaseScore(BigDecimal.valueOf(10.00))
                .build());
        // cs3: sub1 (IT3242), LOP-KHONG-KHOA, term "2025-2"
        CourseSection cs3 = courseSectionRepository.save(CourseSection.builder()
                .subjectId(sub1.getId())
                .classId(classNoCohort.getId())
                .teacherId(teacherA.getId())
                .term("2025-2")
                .totalSessions(15)
                .maxAbsentPercent(BigDecimal.valueOf(20.00))
                .countExcusedInBan(false)
                .attendanceBaseScore(BigDecimal.valueOf(10.00))
                .build());
        // csB: Teacher B's section (must stay isolated)
        CourseSection csB = courseSectionRepository.save(CourseSection.builder()
                .subjectId(subTeacherB.getId())
                .classId(classK17.getId())
                .teacherId(teacherB.getId())
                .term("2024-1")
                .totalSessions(10)
                .maxAbsentPercent(BigDecimal.valueOf(20.00))
                .countExcusedInBan(false)
                .attendanceBaseScore(BigDecimal.valueOf(10.00))
                .build());

        // Sessions for Teacher A:
        // cs1: sessionNo 1, 2
        attendanceSessionRepository.save(AttendanceSession.builder()
                .courseSectionId(courseSection.getId()).sessionNo(1).title("Java B1").status("DRAFT")
                .geoRequired(false).geoRadiusM(20).geoMaxAccuracyM(30).createdBy(teacherA.getId()).build());
        attendanceSessionRepository.save(AttendanceSession.builder()
                .courseSectionId(courseSection.getId()).sessionNo(2).title("Java B2").status("OPEN")
                .geoRequired(false).geoRadiusM(20).geoMaxAccuracyM(30).createdBy(teacherA.getId()).build());
        // cs2: sessionNo 1, 3
        attendanceSessionRepository.save(AttendanceSession.builder()
                .courseSectionId(cs2.getId()).sessionNo(1).title("CSDL B1").status("DRAFT")
                .geoRequired(false).geoRadiusM(20).geoMaxAccuracyM(30).createdBy(teacherA.getId()).build());
        attendanceSessionRepository.save(AttendanceSession.builder()
                .courseSectionId(cs2.getId()).sessionNo(3).title("CSDL B3").status("FINALIZED")
                .geoRequired(false).geoRadiusM(20).geoMaxAccuracyM(30).createdBy(teacherA.getId()).build());
        // cs3: sessionNo 4
        attendanceSessionRepository.save(AttendanceSession.builder()
                .courseSectionId(cs3.getId()).sessionNo(4).title("Java NoCohort B4").status("DRAFT")
                .geoRequired(false).geoRadiusM(20).geoMaxAccuracyM(30).createdBy(teacherA.getId()).build());

        // Session for Teacher B: sessionNo 9 (must NEVER appear for Teacher A)
        attendanceSessionRepository.save(AttendanceSession.builder()
                .courseSectionId(csB.getId()).sessionNo(9).title("GV B S9").status("DRAFT")
                .geoRequired(false).geoRadiusM(20).geoMaxAccuracyM(30).createdBy(teacherB.getId()).build());

        // 1. No auth -> rejected
        mockMvc.perform(get("/api/v1/attendance/sessions/filter-options"))
                .andExpect(status().isForbidden());

        // 2. Teacher A with no filters -> sees all 5 sessions and exact facets (no Teacher B data)
        mockMvc.perform(get("/api/v1/attendance/sessions/filter-options")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjects", hasSize(2)))
                .andExpect(jsonPath("$.subjects[*].code", contains("IT3090", "IT3242")))
                .andExpect(jsonPath("$.terms", contains("2026-1", "2025-2")))
                .andExpect(jsonPath("$.cohorts", hasSize(3)))
                .andExpect(jsonPath("$.cohorts[0].id").value(18))
                .andExpect(jsonPath("$.cohorts[1].id").value(17))
                .andExpect(jsonPath("$.cohorts[2].id").value(-1))
                .andExpect(jsonPath("$.classes", hasSize(3)))
                .andExpect(jsonPath("$.sessionNos", contains(1, 2, 3, 4)));

        // 3. Facet self-exclusion: selecting subjectId = sub2 (IT3090) narrows terms/cohorts/classes/sessionNos
        //    while subjects STILL contains both IT3090 and IT3242 so teacher can switch
        mockMvc.perform(get("/api/v1/attendance/sessions/filter-options")
                        .param("subjectId", String.valueOf(sub2.getId()))
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjects", hasSize(2)))
                .andExpect(jsonPath("$.terms", contains("2025-2")))
                .andExpect(jsonPath("$.cohorts", hasSize(1)))
                .andExpect(jsonPath("$.cohorts[0].id").value(17))
                .andExpect(jsonPath("$.classes", hasSize(1)))
                .andExpect(jsonPath("$.classes[0].code").value("CNTT-K17A"))
                .andExpect(jsonPath("$.sessionNos", contains(1, 3)));

        // 4. Filtering by sessionNo = 1 narrows subjects/terms/cohorts/classes while keeping all valid sessionNos [1,2,3,4]
        mockMvc.perform(get("/api/v1/attendance/sessions/filter-options")
                        .param("sessionNo", "1")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjects", hasSize(2)))
                .andExpect(jsonPath("$.cohorts", hasSize(2)))
                .andExpect(jsonPath("$.classes", hasSize(2)))
                .andExpect(jsonPath("$.sessionNos", contains(1, 2, 3, 4)));

        // 5. Filtering /sessions by subjectId + term + cohort + classId + sessionNo
        mockMvc.perform(get("/api/v1/attendance/sessions")
                        .param("subjectId", String.valueOf(sub1.getId()))
                        .param("term", "2026-1")
                        .param("cohort", "18")
                        .param("classId", String.valueOf(courseSection.getClassId()))
                        .param("sessionNo", "2")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Java B2"));

        // 6. Filtering /sessions by cohort = -1 (no cohort) returns only LOP-KHONG-KHOA session
        mockMvc.perform(get("/api/v1/attendance/sessions")
                        .param("cohort", "-1")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Java NoCohort B4"));

        // 7. Filtering /sessions by blank term is treated as unfiltered
        mockMvc.perform(get("/api/v1/attendance/sessions")
                        .param("term", "   ")
                        .header("Authorization", "Bearer " + tokenTeacherA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)));

        // 8. Teacher with no sections gets empty filter options (no 500 error)
        User teacherEmpty = userRepository.save(User.builder()
                .username("gv_empty")
                .passwordHash(passwordEncoder.encode("123456"))
                .fullName("Giang Vien Empty")
                .role("TEACHER")
                .status("ACTIVE")
                .mustChangePassword(false)
                .build());
        String tokenEmpty = jwtService.generateToken(teacherEmpty.getUsername(), teacherEmpty.getRole(), false);

        mockMvc.perform(get("/api/v1/attendance/sessions/filter-options")
                        .header("Authorization", "Bearer " + tokenEmpty))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjects", hasSize(0)))
                .andExpect(jsonPath("$.terms", hasSize(0)))
                .andExpect(jsonPath("$.cohorts", hasSize(0)))
                .andExpect(jsonPath("$.classes", hasSize(0)))
                .andExpect(jsonPath("$.sessionNos", hasSize(0)));
    }
}
