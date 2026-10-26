package com.qrattend.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class BanOverrideRequest {

    @NotBlank(message = "Lý do miễn cấm thi không được để trống")
    @Size(max = 255, message = "Lý do tối đa 255 ký tự")
    private String reason;
}
