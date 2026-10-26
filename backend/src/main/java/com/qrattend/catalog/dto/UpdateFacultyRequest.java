package com.qrattend.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateFacultyRequest {

    @NotBlank(message = "Mã khoa không được để trống")
    @Size(max = 30, message = "Mã khoa tối đa 30 ký tự")
    private String code;

    @NotBlank(message = "Tên khoa không được để trống")
    @Size(max = 150, message = "Tên khoa tối đa 150 ký tự")
    private String name;
}
