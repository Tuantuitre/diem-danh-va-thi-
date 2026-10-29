package com.qrattend.catalog.dto;

import com.qrattend.catalog.ClassGroup;
import com.qrattend.catalog.Faculty;
import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClassGroupDto {
    private Long id;
    private String code;
    private String name;
    private Long facultyId;
    private String facultyCode;
    private String facultyName;
    private String schoolYear;
    private long studentCount;
    /** TEACHING (Đang dạy) | COMPLETED (Đã hoàn thành). */
    private String status;
    private LocalDateTime completedAt;
    /** Các học kỳ mà lớp này có lớp học phần (mới nhất trước). */
    private java.util.List<String> terms;
    /** Các môn học mà giảng viên phụ trách trong lớp này. */
    private java.util.List<FilterOptionDto> subjects;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static ClassGroupDto from(ClassGroup cg, Faculty faculty, long studentCount) {
        return ClassGroupDto.builder()
                .id(cg.getId())
                .code(cg.getCode())
                .name(cg.getName())
                .facultyId(cg.getFacultyId())
                .facultyCode(faculty != null ? faculty.getCode() : null)
                .facultyName(faculty != null ? faculty.getName() : null)
                .schoolYear(cg.getSchoolYear())
                .studentCount(studentCount)
                .status(cg.getStatus())
                .completedAt(cg.getCompletedAt())
                .createdAt(cg.getCreatedAt())
                .updatedAt(cg.getUpdatedAt())
                .build();
    }
}
