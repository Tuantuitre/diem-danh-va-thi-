package com.qrattend.dashboard;

import com.qrattend.attempt.ExamAttempt;
import com.qrattend.attempt.ExamAttemptRepository;
import com.qrattend.attendance.*;
import com.qrattend.attendance.dto.PublicAttendanceDtos.AttendanceSummaryResponse;
import com.qrattend.attendance.dto.PublicAttendanceDtos.StudentAttendanceSummaryDto;
import com.qrattend.catalog.*;
import com.qrattend.dashboard.DashboardDtos.*;
import com.qrattend.exam.Exam;
import com.qrattend.exam.ExamRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DashboardService {

    private final CourseSectionRepository courseSectionRepository;
    private final StudentRepository studentRepository;
    private final AttendanceSessionRepository attendanceSessionRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final AttendanceScoreService attendanceScoreService;
    private final ExamRepository examRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final SubjectRepository subjectRepository;
    private final ClassGroupRepository classGroupRepository;

    @Transactional(readOnly = true)
    public DashboardSummaryDto getDashboardSummary(Long teacherId) {
        List<CourseSection> courseSections = courseSectionRepository.findByTeacherIdOrderByCreatedAtDesc(teacherId);

        Map<Long, Subject> subjectMap = subjectRepository.findAll().stream().collect(Collectors.toMap(Subject::getId, s -> s));
        Map<Long, ClassGroup> classMap = classGroupRepository.findAll().stream().collect(Collectors.toMap(ClassGroup::getId, c -> c));

        int totalSections = courseSections.size();
        Set<Long> uniqueStudentIds = new HashSet<>();
        List<AttendanceSession> allSessions = new ArrayList<>();
        List<Exam> allExams = new ArrayList<>();

        List<AttendanceRiskStudentDto> riskStudents = new ArrayList<>();

        for (CourseSection cs : courseSections) {
            Subject subj = subjectMap.get(cs.getSubjectId());
            ClassGroup cg = classMap.get(cs.getClassId());
            String csName = (subj != null ? subj.getName() : "") + (cg != null ? " - " + cg.getCode() : "");

            List<Student> students = studentRepository.findByClassId(cs.getClassId());
            students.forEach(s -> uniqueStudentIds.add(s.getId()));

            List<AttendanceSession> sessions = attendanceSessionRepository.findByCourseSectionIdAndStatus(cs.getId(), null);
            allSessions.addAll(sessions);

            List<Exam> exams = examRepository.findByCourseSectionIdAndDeletedAtIsNullOrderByCreatedAtDesc(cs.getId());
            allExams.addAll(exams);

            // Compute risk students for this course section
            try {
                AttendanceSummaryResponse summary = attendanceScoreService.calculateSummary(cs);
                if (summary != null && summary.getStudents() != null) {
                    for (StudentAttendanceSummaryDto s : summary.getStudents()) {
                        boolean isBanned = s.isExamBanned();
                        if (isBanned || "RED".equals(s.getWarningLevel()) || "YELLOW".equals(s.getWarningLevel())) {
                            riskStudents.add(AttendanceRiskStudentDto.builder()
                                    .studentId(s.getStudentId())
                                    .studentCode(s.getStudentCode())
                                    .fullName(s.getFullName())
                                    .courseSectionId(cs.getId())
                                    .courseSectionName(csName)
                                    .absenceCount(s.getExcusedCount() + s.getUnexcusedCount())
                                    .penaltyPoints(s.getPenaltyTotal())
                                    .attendanceScore(s.getAttendanceScore())
                                    .warningLevel(s.getWarningLevel())
                                    .banned(isBanned)
                                    .banOverride(s.getBanOverrideReason() != null)
                                    .overrideReason(s.getBanOverrideReason())
                                    .build());
                        }
                    }
                }
            } catch (Exception e) {
                log.warn("Lỗi khi tính chuyên cần cho lớp học phần {}: {}", cs.getId(), e.getMessage());
            }
        }

        // Attendance Record Status Distribution
        Map<String, Long> statusDistribution = new LinkedHashMap<>();
        statusDistribution.put("PRESENT", 0L);
        statusDistribution.put("LATE", 0L);
        statusDistribution.put("EXCUSED", 0L);
        statusDistribution.put("UNEXCUSED", 0L);
        statusDistribution.put("PENDING", 0L);

        long totalAttendanceRecords = 0;
        long totalPresentOrLate = 0;

        for (AttendanceSession s : allSessions) {
            long p = attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "PRESENT");
            long l = attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "LATE");
            long e = attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "EXCUSED");
            long u = attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "UNEXCUSED");
            long pend = attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "PENDING");

            statusDistribution.put("PRESENT", statusDistribution.get("PRESENT") + p);
            statusDistribution.put("LATE", statusDistribution.get("LATE") + l);
            statusDistribution.put("EXCUSED", statusDistribution.get("EXCUSED") + e);
            statusDistribution.put("UNEXCUSED", statusDistribution.get("UNEXCUSED") + u);
            statusDistribution.put("PENDING", statusDistribution.get("PENDING") + pend);

            totalAttendanceRecords += (p + l + e + u + pend);
            totalPresentOrLate += (p + l);
        }

        double overallAttendanceRate = totalAttendanceRecords > 0
                ? Math.round(((double) totalPresentOrLate / totalAttendanceRecords) * 1000.0) / 10.0
                : 100.0;

        // Recent Attendance Trend (Latest 8 sessions across sections)
        allSessions.sort(Comparator.comparing(AttendanceSession::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())));
        List<AttendanceSession> recentSessions = allSessions.stream().limit(8).toList();
        List<RecentAttendanceTrendDto> trendList = new ArrayList<>();

        for (AttendanceSession s : recentSessions) {
            long p = attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "PRESENT");
            long l = attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "LATE");
            long abs = attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "EXCUSED")
                    + attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "UNEXCUSED");
            long tot = attendanceRecordRepository.countBySessionId(s.getId());

            double pRate = tot > 0 ? Math.round(((double) p / tot) * 1000.0) / 10.0 : 0.0;
            double lRate = tot > 0 ? Math.round(((double) l / tot) * 1000.0) / 10.0 : 0.0;
            double aRate = tot > 0 ? Math.round(((double) abs / tot) * 1000.0) / 10.0 : 0.0;

            CourseSection cs = courseSections.stream().filter(c -> c.getId().equals(s.getCourseSectionId())).findFirst().orElse(null);
            Subject subj = cs != null ? subjectMap.get(cs.getSubjectId()) : null;
            String csName = subj != null ? subj.getName() : "Buổi " + s.getSessionNo();

            trendList.add(RecentAttendanceTrendDto.builder()
                    .sessionId(s.getId())
                    .sessionNo(s.getSessionNo())
                    .title(s.getTitle())
                    .sessionDate(s.getCreatedAt() != null ? s.getCreatedAt().toLocalDate() : null)
                    .courseSectionName(csName)
                    .presentRate(pRate)
                    .lateRate(lRate)
                    .absentRate(aRate)
                    .build());
        }
        Collections.reverse(trendList); // chronological order for line chart

        // Exam Score Distribution
        Map<String, Long> scoreDistribution = new LinkedHashMap<>();
        scoreDistribution.put("< 4.0", 0L);
        scoreDistribution.put("4.0 - 5.4", 0L);
        scoreDistribution.put("5.5 - 6.9", 0L);
        scoreDistribution.put("7.0 - 8.4", 0L);
        scoreDistribution.put("8.5 - 10.0", 0L);

        for (Exam e : allExams) {
            List<ExamAttempt> attempts = examAttemptRepository.findByExamIdAndStatus(e.getId(), "SUBMITTED");
            for (ExamAttempt a : attempts) {
                if (a.getTotalScore() == null) continue;
                double sc = a.getTotalScore().doubleValue();
                if (sc < 4.0) {
                    scoreDistribution.put("< 4.0", scoreDistribution.get("< 4.0") + 1);
                } else if (sc < 5.5) {
                    scoreDistribution.put("4.0 - 5.4", scoreDistribution.get("4.0 - 5.4") + 1);
                } else if (sc < 7.0) {
                    scoreDistribution.put("5.5 - 6.9", scoreDistribution.get("5.5 - 6.9") + 1);
                } else if (sc < 8.5) {
                    scoreDistribution.put("7.0 - 8.4", scoreDistribution.get("7.0 - 8.4") + 1);
                } else {
                    scoreDistribution.put("8.5 - 10.0", scoreDistribution.get("8.5 - 10.0") + 1);
                }
            }
        }

        return DashboardSummaryDto.builder()
                .totalCourseSections(totalSections)
                .totalStudents(uniqueStudentIds.size())
                .totalSessions(allSessions.size())
                .totalExams(allExams.size())
                .overallAttendanceRate(overallAttendanceRate)
                .statusDistribution(statusDistribution)
                .recentAttendanceTrend(trendList)
                .examScoreDistribution(scoreDistribution)
                .attendanceRiskStudents(riskStudents)
                .build();
    }
}
