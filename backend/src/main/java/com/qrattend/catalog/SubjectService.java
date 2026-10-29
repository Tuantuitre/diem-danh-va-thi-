package com.qrattend.catalog;

import com.qrattend.catalog.dto.CreateSubjectRequest;
import com.qrattend.catalog.dto.SubjectDto;
import com.qrattend.catalog.dto.UpdateSubjectRequest;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SubjectService {

    private final SubjectRepository subjectRepository;
    private final FacultyRepository facultyRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final TeachingFacultyService teachingFacultyService;

    @Transactional(readOnly = true)
    public PageResponse<SubjectDto> getSubjects(Long facultyId, Integer credits, String q, Pageable pageable) {
        Page<Subject> page = subjectRepository.search(facultyId, credits, q, pageable);
        Map<Long, Faculty> facultyMap = new HashMap<>();
        List<SubjectDto> dtoList = page.getContent().stream()
                .map(s -> {
                    Faculty faculty = facultyMap.computeIfAbsent(s.getFacultyId(),
                            id -> facultyRepository.findById(id).orElse(null));
                    return SubjectDto.from(s, faculty);
                })
                .toList();
        return PageResponse.of(dtoList, page.getNumber(), page.getSize(), page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<SubjectDto> getAllSubjects(Long facultyId) {
        List<Subject> list = facultyId != null
                ? subjectRepository.findByFacultyIdOrderByNameAsc(facultyId)
                : subjectRepository.findAll();

        Map<Long, Faculty> facultyMap = new HashMap<>();
        return list.stream()
                .map(s -> {
                    Faculty faculty = facultyMap.computeIfAbsent(s.getFacultyId(),
                            id -> facultyRepository.findById(id).orElse(null));
                    return SubjectDto.from(s, faculty);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public SubjectDto getSubject(Long id) {
        Subject s = subjectRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy môn học có ID: " + id));
        Faculty faculty = facultyRepository.findById(s.getFacultyId()).orElse(null);
        return SubjectDto.from(s, faculty);
    }

    @Transactional
    public SubjectDto createSubject(CreateSubjectRequest request, Long userId) {
        String code = request.getCode().trim().toUpperCase();
        if (subjectRepository.existsByCodeIgnoreCase(code)) {
            throw new AppException(ErrorCode.CONFLICT, "Mã môn học '" + code + "' đã tồn tại");
        }

        Faculty faculty = facultyRepository.findById(request.getFacultyId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy khoa có ID: " + request.getFacultyId()));
        // Chỉ được tạo môn học cho khoa mà giảng viên đang dạy
        teachingFacultyService.assertTeachesIn(userId, faculty.getId());

        Subject s = Subject.builder()
                .code(code)
                .name(request.getName().trim())
                .credits(request.getCredits())
                .totalSessions(request.getTotalSessions())
                .facultyId(faculty.getId())
                .createdBy(userId)
                .build();

        s = subjectRepository.save(s);
        return SubjectDto.from(s, faculty);
    }

    @Transactional
    public SubjectDto updateSubject(Long id, UpdateSubjectRequest request, Long userId) {
        Subject s = subjectRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy môn học có ID: " + id));

        String code = request.getCode().trim().toUpperCase();
        if (subjectRepository.existsByCodeIgnoreCaseAndIdNot(code, id)) {
            throw new AppException(ErrorCode.CONFLICT, "Mã môn học '" + code + "' đã tồn tại ở môn học khác");
        }

        Faculty faculty = facultyRepository.findById(request.getFacultyId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy khoa có ID: " + request.getFacultyId()));

        if (!faculty.getId().equals(s.getFacultyId())) {
            teachingFacultyService.assertTeachesIn(userId, faculty.getId());
        }

        s.setCode(code);
        s.setName(request.getName().trim());
        s.setCredits(request.getCredits());
        s.setTotalSessions(request.getTotalSessions());
        s.setFacultyId(faculty.getId());

        s = subjectRepository.save(s);
        return SubjectDto.from(s, faculty);
    }

    @Transactional
    public void deleteSubject(Long id) {
        Subject s = subjectRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy môn học có ID: " + id));

        if (courseSectionRepository.existsBySubjectId(id)) {
            throw new AppException(ErrorCode.CONFLICT, "Không thể xoá môn học vì đã được phân công vào lớp học phần");
        }

        subjectRepository.delete(s);
    }
}
