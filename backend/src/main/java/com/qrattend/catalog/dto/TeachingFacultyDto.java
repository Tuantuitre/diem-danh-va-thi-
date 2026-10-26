package com.qrattend.catalog.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Một khoa trong danh sách "khoa đang dạy" của giảng viên. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeachingFacultyDto {
    private Long facultyId;
    private String code;
    private String name;
    /** true = khoa chính do quản trị viên gán cho tài khoản (không tự gỡ được). */
    private boolean primary;
    private long subjectCount;
    private long classCount;
    /** Số lớp dạy (lớp học phần) của chính giảng viên này thuộc khoa. */
    private long sectionCount;
}
