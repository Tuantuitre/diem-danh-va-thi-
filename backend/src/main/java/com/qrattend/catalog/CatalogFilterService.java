package com.qrattend.catalog;

import com.qrattend.catalog.dto.FilterOptionsDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lọc đa chiều (faceted filtering) cho trang Lớp dạy và Sinh viên.
 * Với mỗi ô lọc, các lựa chọn hợp lệ được tính theo CÁC ô còn lại (bỏ chính nó),
 * nên chọn bất kỳ ô nào thì các ô khác tự thu hẹp, và luôn đổi được lựa chọn của chính ô đó.
 * Chỉ tính trên lớp học phần của giảng viên đang đăng nhập.
 */
@Service
@RequiredArgsConstructor
public class CatalogFilterService {

    private final CourseSectionRepository courseSectionRepository;
    private final ClassGroupRepository classGroupRepository;

    /** Trang Lớp dạy: khoa → học kỳ ↔ môn học. */
    @Transactional(readOnly = true)
    public FilterOptionsDto classPageOptions(Long teacherId, Long facultyId, String term, Long subjectId) {
        String t = blankToNull(term);
        return FilterOptionsDto.builder()
                .terms(courseSectionRepository.findFacetTerms(teacherId, facultyId, null, subjectId))
                .subjects(courseSectionRepository.findFacetSubjects(teacherId, facultyId, null, t))
                .build();
    }

    /** Trang Sinh viên: lớp ↔ học kỳ ↔ môn học. */
    @Transactional(readOnly = true)
    public FilterOptionsDto studentPageOptions(Long teacherId, Long classId, String term, Long subjectId) {
        String t = blankToNull(term);
        // Chưa chọn học kỳ/môn thì lớp nào cũng chọn được (kể cả lớp chưa có lớp học phần).
        var classes = (t == null && subjectId == null)
                ? classGroupRepository.findAllOptions()
                : courseSectionRepository.findFacetClasses(teacherId, t, subjectId);
        return FilterOptionsDto.builder()
                .terms(courseSectionRepository.findFacetTerms(teacherId, null, classId, subjectId))
                .subjects(courseSectionRepository.findFacetSubjects(teacherId, null, classId, t))
                .classes(classes)
                .build();
    }

    static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
