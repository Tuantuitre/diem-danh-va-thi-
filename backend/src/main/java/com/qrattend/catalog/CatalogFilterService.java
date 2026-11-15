package com.qrattend.catalog;

import com.qrattend.attendance.AttendanceSession;
import com.qrattend.attendance.AttendanceSessionRepository;
import com.qrattend.catalog.dto.FilterOptionDto;
import com.qrattend.catalog.dto.FilterOptionsDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Lọc đa chiều (faceted filtering) cho trang Lớp dạy, Sinh viên, Môn học và Điểm danh QR.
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
    private final AttendanceSessionRepository attendanceSessionRepository;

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

    /** Trang Điểm danh QR: môn học ↔ học kỳ ↔ khóa ↔ lớp ↔ buổi. */
    @Transactional(readOnly = true)
    public FilterOptionsDto attendanceSessionOptions(
            Long teacherId,
            Long subjectId,
            String term,
            Integer cohort,
            Long classId,
            Integer sessionNo
    ) {
        String t = blankToNull(term);
        List<CourseSection> sections = courseSectionRepository.findByTeacherIdOrderByCreatedAtDesc(teacherId);
        if (sections.isEmpty()) {
            return emptyAttendanceOptions();
        }
        Map<Long, CourseSection> sectionMap = sections.stream()
                .collect(Collectors.toMap(CourseSection::getId, Function.identity()));

        List<AttendanceSession> sessions = attendanceSessionRepository
                .findByCourseSectionIdsAndStatus(sectionMap.keySet(), null);
        if (sessions.isEmpty()) {
            return emptyAttendanceOptions();
        }

        Set<Long> subjectIds = new HashSet<>();
        Set<Long> classIds = new HashSet<>();
        for (AttendanceSession s : sessions) {
            CourseSection cs = sectionMap.get(s.getCourseSectionId());
            if (cs != null) {
                subjectIds.add(cs.getSubjectId());
                classIds.add(cs.getClassId());
            }
        }

        Map<Long, Subject> subjectMap = subjectRepository.findAllById(subjectIds).stream()
                .collect(Collectors.toMap(Subject::getId, Function.identity()));
        Map<Long, ClassGroup> classMap = classGroupRepository.findAllById(classIds).stream()
                .collect(Collectors.toMap(ClassGroup::getId, Function.identity()));
        Map<Long, Set<Integer>> classCohorts = resolveClassCohorts(classIds, classMap);

        // Mỗi ô lọc tính trên tập buổi thỏa mãn 4 ô CÒN LẠI (bỏ điều kiện của chính nó).
        List<FilterOptionDto> subjectOpts = matchingSessions(sessions, sectionMap, classCohorts,
                null, t, cohort, classId, sessionNo).stream()
                .map(s -> sectionMap.get(s.getCourseSectionId()).getSubjectId())
                .distinct()
                .map(subjectMap::get)
                .filter(Objects::nonNull)
                .map(sub -> new FilterOptionDto(sub.getId(), sub.getCode(), sub.getName()))
                .sorted(Comparator.comparing(FilterOptionDto::code))
                .toList();

        List<String> termOpts = matchingSessions(sessions, sectionMap, classCohorts,
                subjectId, null, cohort, classId, sessionNo).stream()
                .map(s -> sectionMap.get(s.getCourseSectionId()).getTerm())
                .filter(Objects::nonNull)
                .distinct()
                .sorted(Comparator.reverseOrder())
                .toList();

        Set<Integer> validCohorts = matchingSessions(sessions, sectionMap, classCohorts,
                subjectId, t, null, classId, sessionNo).stream()
                .flatMap(s -> classCohorts.getOrDefault(
                        sectionMap.get(s.getCourseSectionId()).getClassId(), Set.of()).stream())
                .collect(Collectors.toSet());

        List<FilterOptionDto> cohortOpts = new ArrayList<>();
        validCohorts.stream()
                .filter(c -> c > 0)
                .sorted(Comparator.reverseOrder())
                .forEach(c -> cohortOpts.add(new FilterOptionDto(c.longValue(), "K" + c, "Khóa K" + c)));
        if (validCohorts.contains(-1)) {
            cohortOpts.add(new FilterOptionDto(-1L, "NONE", "Chưa có khóa"));
        }

        List<FilterOptionDto> classOpts = matchingSessions(sessions, sectionMap, classCohorts,
                subjectId, t, cohort, null, sessionNo).stream()
                .map(s -> sectionMap.get(s.getCourseSectionId()).getClassId())
                .distinct()
                .map(classMap::get)
                .filter(Objects::nonNull)
                .map(cg -> new FilterOptionDto(cg.getId(), cg.getCode(), cg.getName()))
                .sorted(Comparator.comparingInt((FilterOptionDto c) -> extractCohort(c.code())).reversed()
                        .thenComparing(FilterOptionDto::code))
                .toList();

        List<Integer> sessionNoOpts = matchingSessions(sessions, sectionMap, classCohorts,
                subjectId, t, cohort, classId, null).stream()
                .map(AttendanceSession::getSessionNo)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();

        return FilterOptionsDto.builder()
                .subjects(subjectOpts)
                .terms(termOpts)
                .cohorts(cohortOpts)
                .classes(classOpts)
                .sessionNos(sessionNoOpts)
                .build();
    }

    /**
     * Tính tập khóa (cohort) cho mỗi lớp: từ sinh viên có khóa trong lớp và từ mã lớp.
     * Chỉ gắn -1 ("Chưa có khóa") khi lớp không xác định được khóa nào (cả từ SV lẫn mã lớp).
     */
    public Map<Long, Set<Integer>> resolveClassCohorts(Collection<Long> classIds, Map<Long, ClassGroup> classMap) {
        if (classIds == null || classIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Set<Integer>> result = new HashMap<>();
        List<Object[]> rows = studentRepository.findDistinctClassIdAndCohortByClassIdIn(classIds);
        for (Object[] row : rows) {
            if (row[1] == null) continue;
            Long cid = ((Number) row[0]).longValue();
            Integer cohortVal = ((Number) row[1]).intValue();
            if (cohortVal > 0) {
                result.computeIfAbsent(cid, k -> new HashSet<>()).add(cohortVal);
            }
        }
        for (Long cid : classIds) {
            Set<Integer> set = result.computeIfAbsent(cid, k -> new HashSet<>());
            ClassGroup cg = classMap.get(cid);
            int fromCode = cg != null ? extractCohort(cg.getCode()) : -1;
            if (fromCode > 0) {
                set.add(fromCode);
            }
            if (set.isEmpty()) {
                set.add(-1);
            }
        }
        return result;
    }

    private List<AttendanceSession> matchingSessions(
            List<AttendanceSession> sessions,
            Map<Long, CourseSection> sectionMap,
            Map<Long, Set<Integer>> classCohorts,
            Long subjectId,
            String term,
            Integer cohort,
            Long classId,
            Integer sessionNo
    ) {
        return sessions.stream()
                .filter(s -> matchesSessionFacet(sectionMap.get(s.getCourseSectionId()), s, classCohorts,
                        subjectId, term, cohort, classId, sessionNo))
                .toList();
    }

    private boolean matchesSessionFacet(
            CourseSection cs,
            AttendanceSession s,
            Map<Long, Set<Integer>> classCohorts,
            Long subjectId,
            String term,
            Integer cohort,
            Long classId,
            Integer sessionNo
    ) {
        if (cs == null) return false;
        if (subjectId != null && !Objects.equals(cs.getSubjectId(), subjectId)) return false;
        if (term != null && !Objects.equals(cs.getTerm(), term)) return false;
        if (classId != null && !Objects.equals(cs.getClassId(), classId)) return false;
        if (cohort != null && !classCohorts.getOrDefault(cs.getClassId(), Set.of()).contains(cohort)) return false;
        return sessionNo == null || Objects.equals(s.getSessionNo(), sessionNo);
    }

    private FilterOptionsDto emptyAttendanceOptions() {
        return FilterOptionsDto.builder()
                .subjects(List.of())
                .terms(List.of())
                .cohorts(List.of())
                .classes(List.of())
                .sessionNos(List.of())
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

    public static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
