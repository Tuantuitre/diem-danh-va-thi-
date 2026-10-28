package com.qrattend.attendance.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class OpenSessionRequest {

    @Min(value = 5, message = "Bán kính tối thiểu 5m")
    @Max(value = 500, message = "Bán kính tối đa 500m")
    private Integer geoRadiusM;

    private BigDecimal geoLat;

    private BigDecimal geoLng;

    private Integer geoMaxAccuracyM;

    private Boolean allowManualCode;

    private Boolean qrRotating;

    private String roomLabel;

    private String desktopPolicy;
}
