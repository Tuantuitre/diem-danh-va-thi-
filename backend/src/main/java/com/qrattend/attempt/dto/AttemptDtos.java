package com.qrattend.attempt.dto;

import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public class AttemptDtos {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class JoinExamRequest {
        @NotBlank(message = "Mã sinh viên không được để trống")
        private String studentCode;

        @NotBlank(message = "Họ và tên không được để trống")
        private String fullName;

        @NotBlank(message = "Device ID không được để trống")
        private String deviceId;

        private BigDecimal lat;
        private BigDecimal lng;
        private Integer accuracyM;
        private String faceImage;
        private String captureNonce;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class JoinExamResponse {
        private String attemptToken;
        private AttemptInfoDto attempt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AttemptInfoDto {
        private Long id;
        private Long examId;
        private String studentCode;
        private String fullName;
        private String status; // JOINED | HOLD | IN_PROGRESS | SUBMITTED | DENIED
        private String lookupCode;
        private String geoFlag;
        private Integer distanceM;
        private String deviceClass;
        private String faceStatus;
        private String roomLabel;
        private String desktopPolicy;
        private Boolean faceEnabled;
        private Integer faceRecheckCount;
        private LocalDateTime joinedAt;
        private LocalDateTime startedAt;
        private LocalDateTime expiresAt;
        private LocalDateTime submittedAt;
        private Integer extraMinutes;
        private Integer answeredCount;
        private Integer totalQuestions;
        private String examTitle;
        private String examType;
        private Integer durationMinutes;
        private Boolean requireFullscreen;
        private String rules;
        private LocalDateTime serverNow;
        private List<StudentQuestionDto> questions;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class StudentQuestionOptionDto {
        private Long id;
        private String content;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class StudentQuestionDto {
        private Long id;
        private Integer orderNo;
        private String kind; // SINGLE | MULTIPLE | ESSAY
        private String content;
        private BigDecimal points;
        private List<StudentQuestionOptionDto> options;
        private List<Long> selectedOptionIds;
        private String essayText;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SaveAnswerRequest {
        private List<Long> selectedOptionIds;
        private String essayText;
        private Integer clientSeq;

        public SaveAnswerRequest(List<Long> selectedOptionIds, String essayText) {
            this.selectedOptionIds = selectedOptionIds;
            this.essayText = essayText;
        }
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SaveAnswerResponse {
        private Long questionId;
        private Integer answeredCount;
        private Integer clientSeq;
        private LocalDateTime savedAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AnswerPayload {
        private Long questionId;
        private List<Long> selectedOptionIds;
        private String essayText;
        private Integer clientSeq;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RetryLocationRequest {
        private BigDecimal lat;
        private BigDecimal lng;
        private Integer accuracyM;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SubmitExamRequest {
        private String reason; // MANUAL | TIME_UP
        private List<AnswerPayload> answers;

        public SubmitExamRequest(String reason) {
            this.reason = reason;
        }
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class DeviceUnlockRequestDto {
        private String studentCode;
        private String fullName;
        private String deviceId;
        private String reason;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SubmitExamResponse {
        private Long attemptId;
        private String status;
        private LocalDateTime submittedAt;
        private String submitReason;
        private String lookupCode;
        private String gradingStatus;
        private BigDecimal mcqScore;
        private BigDecimal maxScore;
        private BigDecimal totalScore;
        private Integer correctCount;
        private Integer totalQuestions;
        private String message;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PublicExamInfoDto {
        private Long id;
        private String title;
        private String type;
        private Integer durationMinutes;
        private String status;
        private Boolean requireFullscreen;
        private String rules;
        private Boolean geoRequired;
        private Integer geoRadiusM;
        private String roomLabel;
        private String desktopPolicy;
        private Boolean faceEnabled;
        private Integer faceRecheckCount;
        private String captureNonce;
        private LocalDateTime serverNow;
        private String courseSectionName;
        private String subjectName;
        private String className;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LobbyStudentDto {
        private Long attemptId;
        private Long studentId;
        private String studentCode;
        private String fullName;
        private String status; // JOINED | HOLD | IN_PROGRESS | SUBMITTED | DENIED
        private String lookupCode;
        private String geoFlag;
        private String deviceClass;
        private String faceStatus;
        private Integer distanceM;
        private Integer accuracyM;
        private LocalDateTime joinedAt;
        private Boolean online;
        private String deviceId;
        private Integer answeredCount;
        private Integer violationCount;
        private BigDecimal totalScore;
        private String gradingStatus;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ExtendExamRequest {
        private Integer minutes;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PublicResultResponse {
        private String studentCode;
        private String fullName;
        private String examTitle;
        private String courseName;
        private BigDecimal mcqScore;
        private BigDecimal essayScore;
        private BigDecimal totalScore;
        private String gradingStatus;
        private LocalDateTime submittedAt;
        private Boolean resultsReleased;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ClientEventDto {
        private String type;
        private String severity; // INFO | WARN | CRITICAL
        private String meta;
        private LocalDateTime clientTs;

        @JsonSetter("clientTs")
        public void setClientTsFromJson(Object raw) {
            if (raw == null) {
                this.clientTs = null;
            } else if (raw instanceof LocalDateTime ldt) {
                this.clientTs = ldt;
            } else {
                String str = raw.toString().trim();
                try {
                    java.time.OffsetDateTime odt = java.time.OffsetDateTime.parse(str);
                    this.clientTs = odt.atZoneSameInstant(com.qrattend.common.TimeUtil.ZONE_VN).toLocalDateTime();
                } catch (Exception e1) {
                    try {
                        this.clientTs = LocalDateTime.parse(str);
                    } catch (Exception e2) {
                        this.clientTs = com.qrattend.common.TimeUtil.now();
                    }
                }
            }
        }
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ExamEventBatchRequest {
        private List<ClientEventDto> events;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ExamEventResponseDto {
        private Long id;
        private Long examId;
        private Long attemptId;
        private String studentCode;
        private String fullName;
        private String type;
        private String severity;
        private Boolean counted;
        private String meta;
        private LocalDateTime clientTs;
        private LocalDateTime serverTs;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ExamMonitoringSnapshotDto {
        private Long examId;
        private String examTitle;
        private String examStatus;
        private LocalDateTime startedAt;
        private LocalDateTime closeAt;
        private Integer durationMinutes;
        private Integer maxViolations;
        private Boolean autoSubmitOnMax;
        private Boolean countSoftEvents;
        private Integer totalCandidates;
        private Integer joinedCount;
        private Integer inProgressCount;
        private Integer submittedCount;
        private Integer holdCount;
        private Integer deniedCount;
        private Integer onlineCount;
        private Integer violationCandidateCount;
        private List<LobbyStudentDto> candidates;
        private List<ExamEventResponseDto> recentEvents;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TeacherWarnRequest {
        @NotBlank(message = "Nội dung cảnh báo không được để trống")
        private String message;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ExamMessageDto {
        private Long id;
        private Long examId;
        private Long attemptId;
        private String senderType;
        private Long senderId;
        private String kind;
        private String message;
        private LocalDateTime createdAt;
        private LocalDateTime ackAt;
    }
}

