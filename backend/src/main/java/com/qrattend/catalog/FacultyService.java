package com.qrattend.catalog;

import com.qrattend.catalog.dto.CreateFacultyRequest;
import com.qrattend.catalog.dto.FacultyDto;
import com.qrattend.catalog.dto.UpdateFacultyRequest;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.PageResponse;
import com.qrattend.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class FacultyService {

    private final FacultyRepository facultyRepository;
    private final ClassGroupRepository classGroupRepository;
    private final SubjectRepository subjectRepository;
    private final UserRepository userRepository;
    private final TeachingFacultyRepository teachingFacultyRepository;

    @Transactional(readOnly = true)
    public PageResponse<FacultyDto> getFaculties(String q, Pageable pageable) {
        Page<Faculty> page = facultyRepository.search(q, pageable);
        List<FacultyDto> dtoList = page.getContent().stream()
                .map(FacultyDto::from)
                .toList();
        return PageResponse.of(dtoList, page.getNumber(), page.getSize(), page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<FacultyDto> getAllFaculties() {
        return facultyRepository.findAllOrderByName().stream()
                .map(FacultyDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public FacultyDto getFaculty(Long id) {
        Faculty faculty = facultyRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy khoa có ID: " + id));
        return FacultyDto.from(faculty);
    }

    @Transactional
    public FacultyDto createFaculty(CreateFacultyRequest request, Long userId) {
        String code = request.getCode().trim().toUpperCase();
        if (facultyRepository.existsByCodeIgnoreCase(code)) {
            throw new AppException(ErrorCode.CONFLICT, "Mã khoa '" + code + "' đã tồn tại");
        }

        Faculty faculty = Faculty.builder()
                .code(code)
                .name(request.getName().trim())
                .createdBy(userId)
                .build();

        faculty = facultyRepository.save(faculty);
        return FacultyDto.from(faculty);
    }

    @Transactional
    public FacultyDto updateFaculty(Long id, UpdateFacultyRequest request) {
        Faculty faculty = facultyRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy khoa có ID: " + id));

        String code = request.getCode().trim().toUpperCase();
        if (facultyRepository.existsByCodeIgnoreCaseAndIdNot(code, id)) {
            throw new AppException(ErrorCode.CONFLICT, "Mã khoa '" + code + "' đã tồn tại ở khoa khác");
        }

        faculty.setCode(code);
        faculty.setName(request.getName().trim());
        faculty = facultyRepository.save(faculty);
        return FacultyDto.from(faculty);
    }

    @Transactional
    public void deleteFaculty(Long id) {
        Faculty faculty = facultyRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy khoa có ID: " + id));

        if (classGroupRepository.existsByFacultyId(id)) {
            throw new AppException(ErrorCode.CONFLICT, "Không thể xoá khoa vì đang có lớp học thuộc khoa này");
        }
        if (subjectRepository.existsByFacultyId(id)) {
            throw new AppException(ErrorCode.CONFLICT, "Không thể xoá khoa vì đang có môn học thuộc khoa này");
        }
        if (userRepository.existsByFacultyId(id)) {
            throw new AppException(ErrorCode.CONFLICT, "Không thể xoá khoa vì đang có giảng viên thuộc khoa này");
        }

        // Khoa đang dạy bổ sung của giảng viên trỏ tới khoa này không còn ý nghĩa nữa
        teachingFacultyRepository.deleteByFacultyId(id);
        facultyRepository.delete(faculty);
    }
}
