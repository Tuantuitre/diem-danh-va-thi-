package com.qrattend.catalog.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateStudentRequest {

    @NotBlank(message = "Mã sinh viên không được để trống")
    @Size(max = 30, message = "Mã sinh viên tối đa 30 ký tự")
    private String studentCode;

    @NotBlank(message = "Họ và tên không được để trống")
    @Size(max = 150, message = "Họ và tên tối đa 150 ký tự")
    private String fullName;

    @Size(max = 100, message = "Email tối đa 100 ký tự")
    private String email;

    @Size(max = 20, message = "Số điện thoại tối đa 20 ký tự")
    private String phone;

    @Min(value = 1, message = "Khóa phải từ 1 đến 99")
    @Max(value = 99, message = "Khóa phải từ 1 đến 99")
    private Integer cohort;

    private Long classId;
}

