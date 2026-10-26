package com.qrattend.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateRecordRequest {

    @NotBlank(message = "Trạng thái không được để trống")
    private String status; // PRESENT | LATE | EXCUSED | UNEXCUSED | PENDING

    private String fullName;

    private String note;
}
