package com.qrattend.exam.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public class ExamGradingDtos {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class GradeAnswerRequest {
        @NotNull(message = "Điểm không được để trống")
        @DecimalMin(value = "0.0", message = "Điểm phải lớn hơn hoặc bằng 0")
        private BigDecimal score;

        private Boolean isCorrect;

        private String comment;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class OverrideScoreRequest {
        @NotNull(message = "Tổng điểm không được để trống")
        @DecimalMin(value = "0.0", message = "Tổng điểm phải lớn hơn hoặc bằng 0")
        private BigDecimal totalScore;

        @NotBlank(message = "Bắt buộc nhập lý do khi sửa điểm tổng")
        private String reason;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class UnlockExamRequest {
        @NotBlank(message = "Bắt buộc nhập lý do khi mở khoá điểm bài thi")
        private String reason;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ExamGradingCandidateDto {
        private Long attemptId;
        private Long studentId;
        private String studentCode;
        private String fullName;
        private String status;
        private String submitReason;
        private LocalDateTime submittedAt;
        private Integer violationCount;
        private Integer answeredCount;
        private Integer essayCount;
        private Integer gradedEssayCount;
        private BigDecimal mcqScore;
        private BigDecimal essayScore;
        private BigDecimal totalScore;
        private String gradingStatus; // NONE | PENDING | GRADED | FINAL
        private String deviceClass;
        private Boolean deviceChanged;
        private String faceStatus;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ExamGradingOverviewDto {
        private Long examId;
        private String examTitle;
        private Long courseSectionId;
        private String courseSectionName;
        private String subjectName;
        private String className;
        private String type; // MCQ | ESSAY
        private BigDecimal maxScore;
        private String status; // ENDED | GRADING | FINALIZED
        private Boolean resultsReleased;
        private LocalDateTime finalizedAt;
        private int totalAttempts;
        private int pendingCount;
        private int gradedCount;
        private int finalCount;
        private List<ExamGradingCandidateDto> candidates;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AttemptGradingOptionDto {
        private Long id;
        private String content;
        private Boolean isCorrect;
        private Boolean pinLast;
        private Integer orderNo;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AttemptGradingQuestionDto {
        private Long questionId;
        private Integer orderNo;
        private String kind; // SINGLE | MULTIPLE | ESSAY
        private String content;
        private BigDecimal points;
        private BigDecimal scaledMaxScore;
        private String referenceAnswer;
        private List<AttemptGradingOptionDto> options;
        private String selectedOptionIds;
        private String essayText;
        private Boolean isCorrect;
        private BigDecimal score;
        private String teacherComment;
        private Long gradedBy;
        private LocalDateTime gradedAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AttemptGradingDetailDto {
        private Long attemptId;
        private Long examId;
        private String studentCode;
        private String fullName;
        private String status;
        private String deviceClass;
        private Boolean deviceChanged;
        private String faceStatus;
        private String submitReason;
        private LocalDateTime submittedAt;
        private Integer violationCount;
        private BigDecimal mcqScore;
        private BigDecimal essayScore;
        private BigDecimal totalScore;
        private BigDecimal maxScore;
        private String gradingStatus;
        private List<AttemptGradingQuestionDto> questions;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PublicExamResultDto {
        private Long examId;
        private String examTitle;
        private String courseSectionName;
        private String subjectName;
        private String studentCode;
        private String fullName;
        private LocalDateTime submittedAt;
        private String submitReason;
        private BigDecimal mcqScore;
        private BigDecimal essayScore;
        private BigDecimal totalScore;
        private BigDecimal maxScore;
        private String lookupCode;
        private String status;
        private String gradingStatus;
        private Boolean resultsReleased;
        private Integer totalQuestions;
        private Integer answeredCount;
        private Integer violationCount;
    }
}
