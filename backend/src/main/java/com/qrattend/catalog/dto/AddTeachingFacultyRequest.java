package com.qrattend.catalog.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AddTeachingFacultyRequest {
    @NotNull(message = "Vui lòng chọn khoa")
    private Long facultyId;
}
