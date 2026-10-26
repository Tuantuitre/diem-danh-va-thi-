package com.qrattend.catalog.dto;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class UpdateCourseSectionRequest {

    @NotBlank(message = "Học kỳ không được để trống")
    @Size(max = 20, message = "Học kỳ tối đa 20 ký tự")
    private String term;

    @NotNull(message = "Tổng số buổi không được để trống")
    @Min(value = 1, message = "Tổng số buổi tối thiểu là 1")
    private Integer totalSessions;

    @NotNull(message = "Tỷ lệ nghỉ tối đa không được để trống")
    @DecimalMin(value = "1.00", message = "Tỷ lệ nghỉ tối thiểu 1%")
    @DecimalMax(value = "100.00", message = "Tỷ lệ nghỉ tối đa 100%")
    private BigDecimal maxAbsentPercent;

    private Boolean countExcusedInBan;

    @NotNull(message = "Điểm gốc chuyên cần không được để trống")
    @DecimalMin(value = "0.00", message = "Điểm gốc không được âm")
    private BigDecimal attendanceBaseScore;
}
