package com.qrattend.catalog.dto;

import com.qrattend.catalog.Student;
import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudentDto {
    private Long id;
    private String studentCode;
    private String fullName;
    private String email;
    private String phone;
    private String className;
    private String classCode;
    private Long classId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static StudentDto from(Student student) {
        return StudentDto.builder()
                .id(student.getId())
                .studentCode(student.getStudentCode())
                .fullName(student.getFullName())
                .email(student.getEmail())
                .phone(student.getPhone())
                .createdAt(student.getCreatedAt())
                .updatedAt(student.getUpdatedAt())
                .build();
    }
}

