package com.qrattend.catalog.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AddStudentToClassRequest {

    private Long studentId;
    private String studentCode;
    private String fullName;
    private String email;
    private String phone;
}
