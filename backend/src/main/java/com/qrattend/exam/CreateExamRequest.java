package com.qrattend.exam;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateExamRequest {

    @NotNull(message = "Lớp học phần không được để trống")
    private Long courseSectionId;

    @NotBlank(message = "Tiêu đề bài thi không được để trống")
    private String title;

    private String description;

    @NotBlank(message = "Hình thức thi không được để trống (MCQ hoặc ESSAY)")
    private String type; // MCQ | ESSAY

    @NotNull(message = "Thời gian làm bài không được để trống")
    @Min(value = 1, message = "Thời gian làm bài tối thiểu là 1 phút")
    private Integer durationMinutes;

    private BigDecimal maxScore;

    private LocalDateTime openAt;
    private LocalDateTime closeAt;

    private Boolean shuffleQuestions;
    private Boolean shuffleOptions;
    private Boolean answersHidden;
    private Boolean showScoreImmediately;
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
}
