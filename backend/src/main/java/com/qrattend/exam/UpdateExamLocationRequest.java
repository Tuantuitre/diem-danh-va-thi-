package com.qrattend.exam;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.*;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateExamLocationRequest {

    private Boolean geoRequired;
    private BigDecimal geoLat;
    private BigDecimal geoLng;

    @Min(value = 5, message = "Bán kính tối thiểu là 5 mét")
    @Max(value = 500, message = "Bán kính tối đa là 500 mét")
    private Integer geoRadiusM;

    private Integer geoMaxAccuracyM;
    private Boolean allowManualCode;
    private String roomLabel;
    private String desktopPolicy;
    private Integer faceRecheckCount;
}
