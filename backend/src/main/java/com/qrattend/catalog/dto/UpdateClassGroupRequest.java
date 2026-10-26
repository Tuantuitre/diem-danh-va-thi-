package com.qrattend.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateClassGroupRequest {

    @NotBlank(message = "Mã lớp không được để trống")
    @Size(max = 30, message = "Mã lớp tối đa 30 ký tự")
    private String code;

    @NotBlank(message = "Tên lớp không được để trống")
    @Size(max = 150, message = "Tên lớp tối đa 150 ký tự")
    private String name;

    @NotNull(message = "Khoa không được để trống")
    private Long facultyId;

    @Size(max = 20, message = "Niên khoá tối đa 20 ký tự")
    private String schoolYear;
}
