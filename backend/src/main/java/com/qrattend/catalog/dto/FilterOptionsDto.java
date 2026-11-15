package com.qrattend.catalog.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * Các lựa chọn CÒN HỢP LỆ của từng ô lọc, tính theo các ô còn lại đang chọn
 * (lọc đa chiều / faceted filtering). Ô nào không dùng ở trang đó thì để null.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FilterOptionsDto {
    /** Học kỳ (mới nhất trước). */
    private List<String> terms;
    /** Môn học. */
    private List<FilterOptionDto> subjects;
    /** Lớp (chỉ trang Sinh viên dùng). */
    private List<FilterOptionDto> classes;
    /** Khóa (K19, K18..., -1 là Chưa có khóa). */
    private List<FilterOptionDto> cohorts;
    /** Khoa (dùng cho trang Môn học - S10). */
    private List<FilterOptionDto> faculties;
    /** Tín chỉ (dùng cho trang Môn học - S10). */
    private List<Integer> credits;
    /** Số buổi điểm danh (dùng cho trang Điểm danh QR). */
    private List<Integer> sessionNos;
}
