package com.qrattend.catalog.dto;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateSubjectRequest {

    @NotBlank(message = "Mã môn học không được để trống")
    @Size(max = 30, message = "Mã môn học tối đa 30 ký tự")
    private String code;

    @NotBlank(message = "Tên môn học không được để trống")
    @Size(max = 150, message = "Tên môn học tối đa 150 ký tự")
    private String name;

    @NotNull(message = "Số tín chỉ không được để trống")
    @Min(value = 1, message = "Số tín chỉ tối thiểu là 1")
    @Max(value = 20, message = "Số tín chỉ tối đa là 20")
    private Integer credits;

    @NotNull(message = "Tổng số buổi không được để trống")
    @Min(value = 1, message = "Tổng số buổi tối thiểu là 1")
    @Max(value = 100, message = "Tổng số buổi tối đa là 100")
    private Integer totalSessions;

    @NotNull(message = "Khoa không được để trống")
    private Long facultyId;
}
