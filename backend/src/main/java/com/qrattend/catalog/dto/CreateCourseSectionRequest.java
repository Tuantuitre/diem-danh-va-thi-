package com.qrattend.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class CreateCourseSectionRequest {

    @NotNull(message = "Môn học không được để trống")
    private Long subjectId;

    @NotNull(message = "Lớp học không được để trống")
    private Long classId;

    @NotBlank(message = "Học kỳ không được để trống")
    @Size(max = 20, message = "Học kỳ tối đa 20 ký tự")
    private String term;

    private Integer totalSessions;

    private BigDecimal maxAbsentPercent;

    private Boolean countExcusedInBan;

    private BigDecimal attendanceBaseScore;
}
