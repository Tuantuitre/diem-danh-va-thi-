package com.qrattend.attendance.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
public class CreateSessionRequest {

    @NotNull(message = "Lớp học phần không được để trống")
    private Long courseSectionId;

    private Integer sessionNo;

    private String title;

    private LocalDateTime lateAfter;

    private Boolean geoRequired;

    private BigDecimal geoLat;

    private BigDecimal geoLng;

    private Integer geoRadiusM;

    private Integer geoMaxAccuracyM;

    private Boolean allowManualCode;

    private Boolean qrRotating;

    private String roomLabel;

    private String desktopPolicy;
}
