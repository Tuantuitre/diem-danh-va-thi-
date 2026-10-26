package com.qrattend.attendance;

import com.qrattend.attendance.dto.PublicAttendanceDtos.AttendanceSummaryResponse;
import com.qrattend.attendance.dto.PublicAttendanceDtos.StudentAttendanceSummaryDto;
import com.qrattend.catalog.*;
import com.qrattend.config.AppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AttendanceScoringTest {

    @Mock
    private AttendanceSessionRepository attendanceSessionRepository;
    @Mock
    private AttendanceRecordRepository attendanceRecordRepository;
    @Mock
    private CourseSectionRepository courseSectionRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private BanOverrideRepository banOverrideRepository;

    private AppProperties appProperties;
    private AttendanceScoreService scoreService;

    private CourseSection courseSection;
    private Student student1;
    private Student student2;

    @BeforeEach
    void setUp() {
        appProperties = new AppProperties();
        // default penalty: late = 0.5, excused = 0.5, unexcused = 1.0
        scoreService = new AttendanceScoreService(
                attendanceSessionRepository,
                attendanceRecordRepository,
                courseSectionRepository,
                studentRepository,
                banOverrideRepository,
                appProperties
        );

        courseSection = CourseSection.builder()
                .id(100L)
                .classId(10L)
                .subjectId(20L)
                .teacherId(1L)
                .totalSessions(15) // 3 credits * 5
                .maxAbsentPercent(BigDecimal.valueOf(20.00)) // 20%
                .countExcusedInBan(false)
                .attendanceBaseScore(BigDecimal.valueOf(10.00))
                .build();

        student1 = Student.builder()
                .id(1L)
                .studentCode("SV001")
                .fullName("Nguyen Van A")
                .build();

        student2 = Student.builder()
                .id(2L)
                .studentCode("SV002")
                .fullName("Tran Thi B")
                .build();
    }

    @Test
    @DisplayName("Doc 02 §1.3: Penalty calculation and score deduction")
    void testPenaltyAndScoreCalculation() {
        AttendanceSession session1 = AttendanceSession.builder().id(101L).status("FINALIZED").build();
        AttendanceSession session2 = AttendanceSession.builder().id(102L).status("FINALIZED").build();
        AttendanceSession session3 = AttendanceSession.builder().id(103L).status("FINALIZED").build();
        AttendanceSession session4 = AttendanceSession.builder().id(104L).status("FINALIZED").build();
        AttendanceSession session5 = AttendanceSession.builder().id(105L).status("FINALIZED").build();

        when(attendanceSessionRepository.findByCourseSectionIdAndStatusAndDeletedAtIsNull(100L, "FINALIZED"))
                .thenReturn(List.of(session1, session2, session3, session4, session5));

        // SV001 records: 2 late (2*0.5=1.0), 1 excused (1*0.5=0.5), 2 unexcused (2*1.0=2.0) => penalty = 3.50, score = 6.50
        List<AttendanceRecord> records = List.of(
                AttendanceRecord.builder().sessionId(101L).studentCode("SV001").status("LATE").build(),
                AttendanceRecord.builder().sessionId(102L).studentCode("SV001").status("LATE").build(),
                AttendanceRecord.builder().sessionId(103L).studentCode("SV001").status("EXCUSED").build(),
                AttendanceRecord.builder().sessionId(104L).studentCode("SV001").status("UNEXCUSED").build(),
                AttendanceRecord.builder().sessionId(105L).studentCode("SV001").status("UNEXCUSED").build()
        );

        when(attendanceRecordRepository.findBySessionIdIn(List.of(101L, 102L, 103L, 104L, 105L)))
                .thenReturn(records);
        when(studentRepository.findByClassId(10L)).thenReturn(List.of(student1));
        when(banOverrideRepository.findByCourseSectionId(100L)).thenReturn(Collections.emptyList());

        AttendanceSummaryResponse summary = scoreService.calculateSummary(courseSection);

        assertThat(summary.getStudents()).hasSize(1);
        StudentAttendanceSummaryDto dto = summary.getStudents().get(0);
        assertThat(dto.getStudentCode()).isEqualTo("SV001");
        assertThat(dto.getLateCount()).isEqualTo(2);
        assertThat(dto.getExcusedCount()).isEqualTo(1);
        assertThat(dto.getUnexcusedCount()).isEqualTo(2);
        assertThat(dto.getPenaltyTotal()).isEqualByComparingTo(BigDecimal.valueOf(3.50));
        assertThat(dto.getAttendanceScore()).isEqualByComparingTo(BigDecimal.valueOf(6.50));
        // Unexcused = 2 < floor(15 * 0.20) = 3 => GREEN
        assertThat(dto.getWarningLevel()).isEqualTo("GREEN");
        assertThat(dto.isExamBanned()).isFalse();
    }

    @Test
    @DisplayName("Doc 02 §1.3: Warning levels - Yellow at max allowed, Red and banned when exceeding")
    void testWarningLevelsAndBanning() {
        AttendanceSession s1 = AttendanceSession.builder().id(201L).status("FINALIZED").build();
        AttendanceSession s2 = AttendanceSession.builder().id(202L).status("FINALIZED").build();
        AttendanceSession s3 = AttendanceSession.builder().id(203L).status("FINALIZED").build();
        AttendanceSession s4 = AttendanceSession.builder().id(204L).status("FINALIZED").build();

        when(attendanceSessionRepository.findByCourseSectionIdAndStatusAndDeletedAtIsNull(100L, "FINALIZED"))
                .thenReturn(List.of(s1, s2, s3, s4));

        // SV001 has 3 unexcused absences == floor(15*0.20) == 3 => YELLOW, examBanned = false
        // SV002 has 4 unexcused absences > 3 => RED, examBanned = true
        List<AttendanceRecord> records = List.of(
                AttendanceRecord.builder().sessionId(201L).studentCode("SV001").status("UNEXCUSED").build(),
                AttendanceRecord.builder().sessionId(202L).studentCode("SV001").status("UNEXCUSED").build(),
                AttendanceRecord.builder().sessionId(203L).studentCode("SV001").status("UNEXCUSED").build(),

                AttendanceRecord.builder().sessionId(201L).studentCode("SV002").status("UNEXCUSED").build(),
                AttendanceRecord.builder().sessionId(202L).studentCode("SV002").status("UNEXCUSED").build(),
                AttendanceRecord.builder().sessionId(203L).studentCode("SV002").status("UNEXCUSED").build(),
                AttendanceRecord.builder().sessionId(204L).studentCode("SV002").status("UNEXCUSED").build()
        );

        when(attendanceRecordRepository.findBySessionIdIn(List.of(201L, 202L, 203L, 204L)))
                .thenReturn(records);
        when(studentRepository.findByClassId(10L)).thenReturn(List.of(student1, student2));
        when(banOverrideRepository.findByCourseSectionId(100L)).thenReturn(Collections.emptyList());

        AttendanceSummaryResponse summary = scoreService.calculateSummary(courseSection);

        StudentAttendanceSummaryDto s1Dto = summary.getStudents().stream()
                .filter(s -> s.getStudentCode().equals("SV001")).findFirst().orElseThrow();
        assertThat(s1Dto.getUnexcusedCount()).isEqualTo(3);
        assertThat(s1Dto.getWarningLevel()).isEqualTo("YELLOW");
        assertThat(s1Dto.isExamBanned()).isFalse();

        StudentAttendanceSummaryDto s2Dto = summary.getStudents().stream()
                .filter(s -> s.getStudentCode().equals("SV002")).findFirst().orElseThrow();
        assertThat(s2Dto.getUnexcusedCount()).isEqualTo(4);
        assertThat(s2Dto.getWarningLevel()).isEqualTo("RED");
        assertThat(s2Dto.isExamBanned()).isTrue();
    }

    @Test
    @DisplayName("Ban Override removes exam ban flag with reason")
    void testBanOverride() {
        AttendanceSession s1 = AttendanceSession.builder().id(301L).status("FINALIZED").build();
        AttendanceSession s2 = AttendanceSession.builder().id(302L).status("FINALIZED").build();
        AttendanceSession s3 = AttendanceSession.builder().id(303L).status("FINALIZED").build();
        AttendanceSession s4 = AttendanceSession.builder().id(304L).status("FINALIZED").build();

        when(attendanceSessionRepository.findByCourseSectionIdAndStatusAndDeletedAtIsNull(100L, "FINALIZED"))
                .thenReturn(List.of(s1, s2, s3, s4));

        List<AttendanceRecord> records = List.of(
                AttendanceRecord.builder().sessionId(301L).studentCode("SV001").status("UNEXCUSED").build(),
                AttendanceRecord.builder().sessionId(302L).studentCode("SV001").status("UNEXCUSED").build(),
                AttendanceRecord.builder().sessionId(303L).studentCode("SV001").status("UNEXCUSED").build(),
                AttendanceRecord.builder().sessionId(304L).studentCode("SV001").status("UNEXCUSED").build()
        );

        when(attendanceRecordRepository.findBySessionIdIn(List.of(301L, 302L, 303L, 304L)))
                .thenReturn(records);
        when(studentRepository.findByClassId(10L)).thenReturn(List.of(student1));

        BanOverride override = BanOverride.builder()
                .id(1L)
                .courseSectionId(100L)
                .studentId(1L)
                .reason("Gia đình có tang, giảng viên phê duyệt bổ sung")
                .build();
        when(banOverrideRepository.findByCourseSectionId(100L)).thenReturn(List.of(override));

        AttendanceSummaryResponse summary = scoreService.calculateSummary(courseSection);

        StudentAttendanceSummaryDto dto = summary.getStudents().get(0);
        assertThat(dto.getUnexcusedCount()).isEqualTo(4);
        assertThat(dto.getWarningLevel()).isEqualTo("RED");
        // Because of override, examBanned is false
        assertThat(dto.isExamBanned()).isFalse();
        assertThat(dto.getBanOverrideReason()).isEqualTo("Gia đình có tang, giảng viên phê duyệt bổ sung");
    }
}
