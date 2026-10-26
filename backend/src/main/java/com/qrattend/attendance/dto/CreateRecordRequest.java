package com.qrattend.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateRecordRequest {

    @NotBlank(message = "Mã sinh viên không được để trống")
    private String studentCode;

    private String fullName;

    @NotBlank(message = "Trạng thái không được để trống")
    private String status; // PRESENT | LATE | EXCUSED | UNEXCUSED

    private String note;
}
