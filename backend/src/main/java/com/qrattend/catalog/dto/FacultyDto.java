package com.qrattend.catalog.dto;

import com.qrattend.catalog.Faculty;
import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FacultyDto {
    private Long id;
    private String code;
    private String name;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static FacultyDto from(Faculty faculty) {
        return FacultyDto.builder()
                .id(faculty.getId())
                .code(faculty.getCode())
                .name(faculty.getName())
                .createdAt(faculty.getCreatedAt())
                .updatedAt(faculty.getUpdatedAt())
                .build();
    }
}
