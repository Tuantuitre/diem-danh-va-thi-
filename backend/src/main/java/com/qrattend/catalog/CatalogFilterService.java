package com.qrattend.catalog;

import com.qrattend.catalog.dto.FilterOptionDto;
import com.qrattend.catalog.dto.FilterOptionsDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Lọc đa chiều (faceted filtering) cho trang Lớp dạy, Sinh viên và Môn học.
 * Với mỗi ô lọc, các lựa chọn hợp lệ được tính theo CÁC ô còn lại (bỏ chính nó),
 * nên chọn bất kỳ ô nào thì các ô khác tự thu hẹp, và luôn đổi được lựa chọn của chính ô đó.
 */
@Service
@RequiredArgsConstructor
public class CatalogFilterService {

    private final CourseSectionRepository courseSectionRepository;
    private final ClassGroupRepository classGroupRepository;
    private final StudentRepository studentRepository;
    private final SubjectRepository subjectRepository;
    private final FacultyRepository facultyRepository;
    private final TeachingFacultyService teachingFacultyService;

    /** Trang Lớp dạy: khoa → học kỳ ↔ môn học. */
    @Transactional(readOnly = true)
    public FilterOptionsDto classPageOptions(Long teacherId, Long facultyId, String term, Long subjectId) {
        String t = blankToNull(term);
        return FilterOptionsDto.builder()
                .terms(courseSectionRepository.findFacetTerms(teacherId, facultyId, null, subjectId))
                .subjects(courseSectionRepository.findFacetSubjects(teacherId, facultyId, null, t))
                .build();
    }

    /** Trang Sinh viên: khóa → lớp ↔ học kỳ ↔ môn học. */
    @Transactional(readOnly = true)
    public FilterOptionsDto studentPageOptions(Long teacherId, Integer cohort, Long classId, String term, Long subjectId) {
        String t = blankToNull(term);

        // Danh sách khóa (giảm dần, chưa có khóa ở cuối)
        List<FilterOptionDto> cohorts = new ArrayList<>();
        List<Integer> distinctCohorts = studentRepository.findDistinctCohorts();
        for (Integer c : distinctCohorts) {
            cohorts.add(new FilterOptionDto(c.longValue(), "K" + c, "Khóa K" + c));
        }
        if (studentRepository.countStudentsWithoutCohort() > 0) {
            cohorts.add(new FilterOptionDto(-1L, "NONE", "Chưa có khóa"));
        }

        // Chưa chọn học kỳ/môn thì lớp nào cũng chọn được (kể cả lớp chưa có lớp học phần).
        var classes = (t == null && subjectId == null)
                ? classGroupRepository.findAllOptions()
                : courseSectionRepository.findFacetClasses(teacherId, t, subjectId);

        // Lọc theo khóa nếu có chọn
        if (cohort != null) {
            Set<Long> allowedClassIds = new HashSet<>(studentRepository.findClassIdsByCohort(cohort));
            final int cVal = cohort;
            classes = classes.stream()
                    .filter(c -> allowedClassIds.contains(c.id()) || extractCohort(c.code()) == cVal)
                    .toList();
        }

        // Sắp xếp lớp theo khóa giảm dần rồi đến mã lớp tăng dần
        classes = classes.stream()
                .sorted(Comparator.comparingInt((FilterOptionDto c) -> extractCohort(c.code())).reversed()
                        .thenComparing(FilterOptionDto::code))
                .toList();

        return FilterOptionsDto.builder()
                .cohorts(cohorts)
                .classes(classes)
                .terms(courseSectionRepository.findFacetTerms(teacherId, null, classId, subjectId))
                .subjects(courseSectionRepository.findFacetSubjects(teacherId, null, classId, t))
                .build();
    }

    /** Trang Môn học: khoa ↔ tín chỉ. */
    @Transactional(readOnly = true)
    public FilterOptionsDto subjectPageOptions(Long teacherId, Long facultyId, Integer credits) {
        // Tín chỉ hợp lệ (thu hẹp theo khoa nếu có)
        List<Integer> facetCredits = subjectRepository.findFacetCredits(facultyId);

        // Khoa hợp lệ: chỉ các khoa giảng viên đang dạy (hoặc tất cả nếu không có teacherId)
        Set<Long> availableFacultyIds;
        if (teacherId != null) {
            availableFacultyIds = new HashSet<>(teachingFacultyService.teachingFacultyIds(teacherId));
        } else {
            availableFacultyIds = new HashSet<>(facultyRepository.findAll().stream().map(Faculty::getId).toList());
        }

        // Thu hẹp theo tín chỉ nếu có
        if (credits != null) {
            List<Long> facetFacultyIds = subjectRepository.findFacetFacultyIds(credits);
            availableFacultyIds.retainAll(facetFacultyIds);
        }

        List<Faculty> faculties = facultyRepository.findAllById(availableFacultyIds);
        List<FilterOptionDto> facultyOptions = faculties.stream()
                .map(f -> new FilterOptionDto(f.getId(), f.getCode(), f.getName()))
                .sorted(Comparator.comparing(FilterOptionDto::code))
                .toList();

        return FilterOptionsDto.builder()
                .faculties(facultyOptions)
                .credits(facetCredits)
                .build();
    }

    public static int extractCohort(String code) {
        if (code == null) return -1;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)K?(\\d{1,2})").matcher(code);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (NumberFormatException ignored) {}
        }
        return -1;
    }

    static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
