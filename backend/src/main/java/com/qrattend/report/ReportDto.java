package com.qrattend.report;

import java.math.BigDecimal;
import java.util.List;

public class ReportDto {

    public record AttendanceBanSummary(
            Long courseSectionId,
            String subjectCode,
            String subjectName,
            String classCode,
            String className,
            String term,
            int totalSessions,
            int maxAllowedAbsences,
            int totalStudents,
            int eligibleCount,
            int bannedCount,
            List<StudentAttendanceItem> students
    ) {}

    public record StudentAttendanceItem(
            Long studentId,
            String studentCode,
            String fullName,
            boolean isGuest,
            int totalSessions,
            int presentCount,
            int lateCount,
            int excusedCount,
            int unexcusedCount,
            BigDecimal attendanceScore,
            boolean banned,
            String banReason
    ) {}

    public record ExamGradeSummary(
            Long courseSectionId,
            Long examId,
            String examTitle,
            String examType,
            int totalAttempts,
            BigDecimal averageScore,
            BigDecimal maxScore,
            BigDecimal minScore,
            GradeDistribution distribution,
            List<StudentGradeItem> students
    ) {}

    public record GradeDistribution(
            int excellentCount, // >= 8.5
            int goodCount,      // 7.0 - 8.4
            int averageCount,   // 5.5 - 6.9
            int weakCount,      // 4.0 - 5.4
            int poorCount       // < 4.0
    ) {}

    public record StudentGradeItem(
            String studentCode,
            String fullName,
            BigDecimal totalScore,
            String status,
            String gradeClassification
    ) {}

    public record ClassAverageSummary(
            Long courseSectionId,
            String subjectName,
            String className,
            int totalStudents,
            BigDecimal averageAttendanceScore,
            BigDecimal averageExamScore,
            BigDecimal overallAverageScore
    ) {}
}
