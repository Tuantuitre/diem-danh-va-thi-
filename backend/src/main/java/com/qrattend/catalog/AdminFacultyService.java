package com.qrattend.catalog;

import com.qrattend.activity.ActivityLogService;
import com.qrattend.catalog.dto.AdminFacultyDto;
import com.qrattend.catalog.dto.CreateFacultyRequest;
import com.qrattend.catalog.dto.FacultyDto;
import com.qrattend.catalog.dto.UpdateFacultyRequest;
import com.qrattend.common.PageResponse;
import com.qrattend.security.CurrentUser;
import com.qrattend.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Quản lý khoa (CRUD) dành cho ADMIN; tái sử dụng luật nghiệp vụ của {@link FacultyService}. */
@Service
@RequiredArgsConstructor
public class AdminFacultyService {

    private final FacultyService facultyService;
    private final FacultyRepository facultyRepository;
    private final ClassGroupRepository classGroupRepository;
    private final SubjectRepository subjectRepository;
    private final UserRepository userRepository;
    private final ActivityLogService activityLogService;

    @Transactional(readOnly = true)
    public PageResponse<AdminFacultyDto> list(String q, Pageable pageable) {
        Page<Faculty> page = facultyRepository.search(q, pageable);
        List<Long> ids = page.getContent().stream().map(Faculty::getId).toList();
        // 3 truy vấn GROUP BY cho cả trang thay vì 3 truy vấn / dòng (tránh N+1)
        Map<Long, Long> classCounts = toMap(ids.isEmpty() ? List.of() : classGroupRepository.countByFacultyIds(ids));
        Map<Long, Long> subjectCounts = toMap(ids.isEmpty() ? List.of() : subjectRepository.countByFacultyIds(ids));
        Map<Long, Long> userCounts = toMap(ids.isEmpty() ? List.of() : userRepository.countByFacultyIds(ids));

        List<AdminFacultyDto> items = page.getContent().stream()
                .map(f -> AdminFacultyDto.builder()
                        .id(f.getId())
                        .code(f.getCode())
                        .name(f.getName())
                        .classCount(classCounts.getOrDefault(f.getId(), 0L))
                        .subjectCount(subjectCounts.getOrDefault(f.getId(), 0L))
                        .userCount(userCounts.getOrDefault(f.getId(), 0L))
                        .createdAt(f.getCreatedAt())
                        .updatedAt(f.getUpdatedAt())
                        .build())
                .toList();
        return PageResponse.of(items, page.getNumber(), page.getSize(), page.getTotalElements());
    }

    @Transactional
    public FacultyDto create(CreateFacultyRequest request, CurrentUser admin) {
        FacultyDto created = facultyService.createFaculty(request, admin.getId());
        log(admin, "CREATE_FACULTY", created.getId(), "Tạo khoa: " + created.getCode() + " - " + created.getName());
        return created;
    }

    @Transactional
    public FacultyDto update(Long id, UpdateFacultyRequest request, CurrentUser admin) {
        FacultyDto updated = facultyService.updateFaculty(id, request);
        log(admin, "EDIT_FACULTY", id, "Sửa khoa: " + updated.getCode() + " - " + updated.getName());
        return updated;
    }

    @Transactional
    public void delete(Long id, CurrentUser admin) {
        FacultyDto old = facultyService.getFaculty(id);
        facultyService.deleteFaculty(id); // chặn xoá nếu còn lớp / môn / tài khoản thuộc khoa
        log(admin, "DELETE_FACULTY", id, "Xoá khoa: " + old.getCode() + " - " + old.getName());
    }

    private void log(CurrentUser admin, String action, Long entityId, String detail) {
        activityLogService.record(admin.getId(), admin.getUsername(), admin.getRole(), action, "FACULTY", entityId, detail);
    }

    private static Map<Long, Long> toMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            map.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return map;
    }
}
