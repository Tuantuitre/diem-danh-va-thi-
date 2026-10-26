package com.qrattend.catalog.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Khoa kèm số liệu liên quan, dùng cho trang quản lý khoa của ADMIN. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminFacultyDto {
    private Long id;
    private String code;
    private String name;
    private long classCount;
    private long subjectCount;
    private long userCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
