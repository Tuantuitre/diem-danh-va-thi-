package com.qrattend.history;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class HistoryDtos {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class HistoryTreeNode {
        private String id; // unique node key e.g. "faculty-1", "class-2", "cs-3", "exam-4", "session-5"
        private String label;
        private String type; // FACULTY | CLASS | SUBJECT | COURSE_SECTION | EXAM | ATTENDANCE_SESSION
        private String status;
        private Object meta;
        private List<HistoryTreeNode> children;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ExamHistoryItemDto {
        private Long examId;
        private String title;
        private String type;
        private String status;
        private Integer durationMinutes;
        private BigDecimal maxScore;
        private Long courseSectionId;
        private String courseSectionName;
        private String subjectName;
        private String className;
        private String facultyName;
        private LocalDateTime createdAt;
        private LocalDateTime startedAt;
        private LocalDateTime endedAt;
        private LocalDateTime finalizedAt;
        private int totalAttempts;
        private BigDecimal avgScore;
        private int violationCount;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AttendanceHistoryItemDto {
        private Long sessionId;
        private Integer sessionNo;
        private String title;
        private String status;
        private LocalDate sessionDate;
        private LocalDateTime openedAt;
        private LocalDateTime finalizedAt;
        private Long courseSectionId;
        private String courseSectionName;
        private String subjectName;
        private String className;
        private String facultyName;
        private int totalStudents;
        private int presentCount;
        private int lateCount;
        private int absentCount;
        private int pendingCount;
    }
}
