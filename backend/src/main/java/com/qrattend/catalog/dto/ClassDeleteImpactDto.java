package com.qrattend.catalog.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Những gì sẽ mất khi xoá một lớp dạy (để hiện cảnh báo trước khi xoá). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClassDeleteImpactDto {
    private Long classId;
    private boolean completed;
    private long studentCount;
    private long sectionCount;
    /** Lớp học phần do giảng viên KHÁC phụ trách → không cho xoá. */
    private long otherTeacherSectionCount;
    private long sessionCount;
    private long recordCount;
    private long examCount;
    private long attemptCount;
}
