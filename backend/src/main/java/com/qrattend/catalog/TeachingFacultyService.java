package com.qrattend.catalog;

import com.qrattend.catalog.dto.FacultyDto;
import com.qrattend.catalog.dto.TeachingFacultyDto;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.user.User;
import com.qrattend.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * "Khoa đang dạy" của giảng viên = khoa CHÍNH (quản trị viên gán cho tài khoản)
 * + các khoa dạy THÊM do chính giảng viên bổ sung (vd. môn đại cương dạy nhiều khoa).
 *
 * <p>Danh mục khoa gốc (thêm / sửa / xoá) chỉ do quản trị viên quản lý ở /admin/faculties.
 */
@Service
@RequiredArgsConstructor
public class TeachingFacultyService {

    private final TeachingFacultyRepository teachingFacultyRepository;
    private final FacultyRepository facultyRepository;
    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final ClassGroupRepository classGroupRepository;
    private final CourseSectionRepository courseSectionRepository;

    /** Tập id các khoa giảng viên đang dạy (khoa chính trước, rồi các khoa bổ sung). */
    @Transactional(readOnly = true)
    public Set<Long> teachingFacultyIds(Long teacherId) {
        Set<Long> ids = new LinkedHashSet<>();
        Long primary = primaryFacultyId(teacherId);
        if (primary != null) ids.add(primary);
        ids.addAll(teachingFacultyRepository.findExtraFacultyIds(teacherId));
        return ids;
    }

    @Transactional(readOnly = true)
    public List<TeachingFacultyDto> list(Long teacherId) {
        Long primary = primaryFacultyId(teacherId);
        Set<Long> ids = teachingFacultyIds(teacherId);
        if (ids.isEmpty()) return List.of();

        Map<Long, Faculty> faculties = new HashMap<>();
        facultyRepository.findAllById(ids).forEach(f -> faculties.put(f.getId(), f));
        Map<Long, Long> subjectCounts = toMap(subjectRepository.countByFacultyIds(ids));
        Map<Long, Long> classCounts = toMap(classGroupRepository.countByFacultyIds(ids));
        Map<Long, Long> sectionCounts = toMap(courseSectionRepository.countSectionsByFaculty(teacherId));

        List<TeachingFacultyDto> result = new ArrayList<>();
        for (Long id : ids) {
            Faculty f = faculties.get(id);
            if (f == null) continue; // khoa đã bị xoá khỏi danh mục
            result.add(TeachingFacultyDto.builder()
                    .facultyId(id)
                    .code(f.getCode())
                    .name(f.getName())
                    .primary(id.equals(primary))
                    .subjectCount(subjectCounts.getOrDefault(id, 0L))
                    .classCount(classCounts.getOrDefault(id, 0L))
                    .sectionCount(sectionCounts.getOrDefault(id, 0L))
                    .build());
        }
        return result;
    }

    /** Các khoa trong danh mục (do admin tạo) mà giảng viên CHƯA dạy: để chọn thêm. */
    @Transactional(readOnly = true)
    public List<FacultyDto> available(Long teacherId) {
        Set<Long> teaching = teachingFacultyIds(teacherId);
        return facultyRepository.findAllOrderByName().stream()
                .filter(f -> !teaching.contains(f.getId()))
                .map(FacultyDto::from)
                .toList();
    }

    @Transactional
    public TeachingFacultyDto add(Long teacherId, Long facultyId) {
        Faculty faculty = facultyRepository.findById(facultyId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy khoa có ID: " + facultyId));
        if (teachingFacultyIds(teacherId).contains(facultyId)) {
            throw new AppException(ErrorCode.CONFLICT, "Khoa '" + faculty.getName() + "' đã có trong danh sách khoa đang dạy");
        }
        teachingFacultyRepository.add(teacherId, facultyId);
        return TeachingFacultyDto.builder()
                .facultyId(faculty.getId())
                .code(faculty.getCode())
                .name(faculty.getName())
                .primary(false)
                .build();
    }

    @Transactional
    public void remove(Long teacherId, Long facultyId) {
        if (facultyId.equals(primaryFacultyId(teacherId))) {
            throw new AppException(ErrorCode.FORBIDDEN,
                    "Đây là khoa chính do quản trị viên gán cho tài khoản, bạn không thể tự gỡ");
        }
        if (!teachingFacultyRepository.exists(teacherId, facultyId)) {
            throw new AppException(ErrorCode.NOT_FOUND, "Khoa này không nằm trong danh sách khoa đang dạy của bạn");
        }
        long sections = toMap(courseSectionRepository.countSectionsByFaculty(teacherId)).getOrDefault(facultyId, 0L);
        if (sections > 0) {
            throw new AppException(ErrorCode.CONFLICT,
                    "Bạn còn " + sections + " lớp dạy thuộc khoa này. Hãy xoá các lớp dạy đó trước khi gỡ khoa");
        }
        teachingFacultyRepository.remove(teacherId, facultyId);
    }

    /** Chặn tạo/sửa môn, lớp cho khoa mà giảng viên không dạy. */
    @Transactional(readOnly = true)
    public void assertTeachesIn(Long teacherId, Long facultyId) {
        if (teacherId == null || facultyId == null) return;
        if (!teachingFacultyIds(teacherId).contains(facultyId)) {
            throw new AppException(ErrorCode.FORBIDDEN,
                    "Khoa này chưa nằm trong danh sách khoa đang dạy của bạn. Hãy thêm khoa ở menu \"Khoa đang dạy\" trước");
        }
    }

    private Long primaryFacultyId(Long teacherId) {
        return userRepository.findById(teacherId).map(User::getFacultyId).orElse(null);
    }

    private static Map<Long, Long> toMap(java.util.Collection<Object[]> rows) {
        Map<Long, Long> m = new HashMap<>();
        for (Object[] r : rows) {
            if (r[0] != null) m.put(((Number) r[0]).longValue(), ((Number) r[1]).longValue());
        }
        return m;
    }
}
