package com.qrattend.manager;

import java.math.BigDecimal;
import java.util.List;

public class ManagerDto {

    public record DashboardStats(
            Long facultyId,
            String facultyCode,
            String facultyName,
            int totalTeachers,
            int totalClasses,
            int totalStudents,
            int totalCourseSections
    ) {}

    public record ClassItem(
            Long id,
            String code,
            String name,
            String schoolYear,
            int studentCount
    ) {}

    public record StudentItem(
            Long id,
            String studentCode,
            String fullName,
            String email,
            String phone,
            String classCode,
            String className
    ) {}

    public record AttendanceOverviewItem(
            Long courseSectionId,
            String subjectCode,
            String subjectName,
            String classCode,
            String className,
            String teacherName,
            String term,
            int totalSessions,
            int totalStudents,
            int eligibleCount,
            int bannedCount,
            BigDecimal attendanceRatePercent
    ) {}

    public record BanStudentItem(
            Long studentId,
            String studentCode,
            String fullName,
            String className,
            String subjectName,
            BigDecimal attendanceScore,
            boolean banned,
            String banReason
    ) {}

    public record ExamResultItem(
            Long attemptId,
            String studentCode,
            String fullName,
            String className,
            String examTitle,
            String subjectName,
            BigDecimal score,
            String status,
            String gradeClassification
    ) {}

    public record ChartPieSlice(
            String name,
            long value,
            String color
    ) {}

    public record ChartBarData(
            List<String> categories,
            List<Number> series
    ) {}
}
