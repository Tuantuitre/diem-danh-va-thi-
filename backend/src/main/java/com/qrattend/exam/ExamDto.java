package com.qrattend.exam;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ExamDto {

    private Long id;
    private Long courseSectionId;
    private String courseSectionName;
    private String subjectName;
    private String className;

    private String title;
    private String description;
    private String type; // MCQ | ESSAY
    private String status; // DRAFT | PUBLISHED | RUNNING | ENDED | GRADING | FINALIZED
    private Integer durationMinutes;
    private BigDecimal maxScore;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime openAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime closeAt;

    private String joinToken;
    private String joinCode;

    private Boolean shuffleQuestions;
    private Boolean shuffleOptions;
    private Boolean answersHidden;
    private Boolean showScoreImmediately;
    private Boolean resultsReleased;
    private Boolean requireFullscreen;
    private Integer maxViolations;
    private Boolean autoSubmitOnMax;
    private Boolean countSoftEvents;
    private Integer lateJoinMinutes;

    private Boolean geoRequired;
    private BigDecimal geoLat;
    private BigDecimal geoLng;
    private Integer geoRadiusM;
    private Integer geoMaxAccuracyM;

    private Boolean allowManualCode;
    private String roomLabel;
    private String desktopPolicy;
    private Integer faceRecheckCount;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime startedAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime endedAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime finalizedAt;

    private Long createdBy;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime createdAt;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime updatedAt;

    private Integer questionCount;

    private Boolean editable;

    public static ExamDto from(Exam e) {
        return ExamDto.builder()
                .id(e.getId())
                .courseSectionId(e.getCourseSectionId())
                .title(e.getTitle())
                .description(e.getDescription())
                .type(e.getType())
                .status(e.getStatus())
                .editable("DRAFT".equals(e.getStatus()))
                .durationMinutes(e.getDurationMinutes())
                .maxScore(e.getMaxScore())
                .openAt(e.getOpenAt())
                .closeAt(e.getCloseAt())
                .joinToken(e.getJoinToken())
                .joinCode(e.getJoinCode())
                .shuffleQuestions(e.getShuffleQuestions())
                .shuffleOptions(e.getShuffleOptions())
                .answersHidden(e.getAnswersHidden())
                .showScoreImmediately(e.getShowScoreImmediately())
                .resultsReleased(e.getResultsReleased())
                .requireFullscreen(e.getRequireFullscreen())
                .maxViolations(e.getMaxViolations())
                .autoSubmitOnMax(e.getAutoSubmitOnMax())
                .countSoftEvents(e.getCountSoftEvents())
                .lateJoinMinutes(e.getLateJoinMinutes())
                .geoRequired(e.getGeoRequired())
                .geoLat(e.getGeoLat())
                .geoLng(e.getGeoLng())
                .geoRadiusM(e.getGeoRadiusM())
                .geoMaxAccuracyM(e.getGeoMaxAccuracyM())
                .allowManualCode(e.getAllowManualCode())
                .roomLabel(e.getRoomLabel())
                .desktopPolicy(e.getDesktopPolicy())
                .faceRecheckCount(e.getFaceRecheckCount())
                .startedAt(e.getStartedAt())
                .endedAt(e.getEndedAt())
                .finalizedAt(e.getFinalizedAt())
                .createdBy(e.getCreatedBy())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }
}
