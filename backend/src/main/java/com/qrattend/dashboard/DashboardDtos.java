package com.qrattend.dashboard;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public class DashboardDtos {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RecentAttendanceTrendDto {
        private Long sessionId;
        private Integer sessionNo;
        private String title;
        private LocalDate sessionDate;
        private String courseSectionName;
        private double presentRate;
        private double lateRate;
        private double absentRate;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AttendanceRiskStudentDto {
        private Long studentId;
        private String studentCode;
        private String fullName;
        private Long courseSectionId;
        private String courseSectionName;
        private int absenceCount;
        private BigDecimal penaltyPoints;
        private BigDecimal attendanceScore;
        private String warningLevel; // GREEN | YELLOW | RED
        private Boolean banned;
        private Boolean banOverride;
        private String overrideReason;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class DashboardSummaryDto {
        private int totalCourseSections;
        private int totalStudents;
        private int totalSessions;
        private int totalExams;
        private double overallAttendanceRate;
        private Map<String, Long> statusDistribution;
        private List<RecentAttendanceTrendDto> recentAttendanceTrend;
        private Map<String, Long> examScoreDistribution;
        private List<AttendanceRiskStudentDto> attendanceRiskStudents;
    }
}
