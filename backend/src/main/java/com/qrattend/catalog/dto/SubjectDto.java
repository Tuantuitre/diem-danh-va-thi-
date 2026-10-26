package com.qrattend.catalog.dto;

import com.qrattend.catalog.Faculty;
import com.qrattend.catalog.Subject;
import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SubjectDto {
    private Long id;
    private String code;
    private String name;
    private Integer credits;
    private Integer totalSessions;
    private Long facultyId;
    private String facultyCode;
    private String facultyName;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static SubjectDto from(Subject s, Faculty faculty) {
        return SubjectDto.builder()
                .id(s.getId())
                .code(s.getCode())
                .name(s.getName())
                .credits(s.getCredits())
                .totalSessions(s.getTotalSessions())
                .facultyId(s.getFacultyId())
                .facultyCode(faculty != null ? faculty.getCode() : null)
                .facultyName(faculty != null ? faculty.getName() : null)
                .createdAt(s.getCreatedAt())
                .updatedAt(s.getUpdatedAt())
                .build();
    }
}
