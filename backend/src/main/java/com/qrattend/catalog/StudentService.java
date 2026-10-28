package com.qrattend.catalog;

import com.qrattend.catalog.dto.CreateStudentRequest;
import com.qrattend.catalog.dto.StudentDto;
import com.qrattend.catalog.dto.UpdateStudentRequest;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class StudentService {

    private final StudentRepository studentRepository;
    private final ClassStudentRepository classStudentRepository;
    /** R1.5: báo cho attendance biết danh sách lớp đổi (phát đồng bộ, cùng transaction). */
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public PageResponse<StudentDto> getStudents(String q, Long classId, String term, Long subjectId,
                                                Long teacherId, Pageable pageable) {
        Page<Student> page = studentRepository.search(
                q, classId, CatalogFilterService.blankToNull(term), subjectId, teacherId, pageable);
        List<Long> studentIds = page.getContent().stream().map(Student::getId).toList();
        java.util.Map<Long, String> classMap = new java.util.HashMap<>();
        if (!studentIds.isEmpty()) {
            List<Object[]> rows = classStudentRepository.findClassNamesByStudentIds(studentIds);
            for (Object[] row : rows) {
                Long sId = ((Number) row[0]).longValue();
                String cName = (String) row[1];
                classMap.compute(sId, (k, v) -> v == null ? cName : v + ", " + cName);
            }
        }

        List<StudentDto> dtoList = page.getContent().stream()
                .map(s -> {
                    StudentDto dto = StudentDto.from(s);
                    dto.setClassName(classMap.get(s.getId()));
                    return dto;
                })
                .toList();
        return PageResponse.of(dtoList, page.getNumber(), page.getSize(), page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public StudentDto getStudent(Long id) {
        Student student = studentRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy sinh viên có ID: " + id));
        StudentDto dto = StudentDto.from(student);
        List<String> classNames = classStudentRepository.findClassNamesByStudentId(id);
        List<Long> classIds = classStudentRepository.findClassIdsByStudentId(id);
        if (!classNames.isEmpty()) dto.setClassName(String.join(", ", classNames));
        if (!classIds.isEmpty()) dto.setClassId(classIds.get(0));
        return dto;
    }

    @Transactional
    public StudentDto createStudent(CreateStudentRequest request) {
        String code = request.getStudentCode().trim().toUpperCase();
        if (studentRepository.existsByStudentCodeIgnoreCase(code)) {
            throw new AppException(ErrorCode.CONFLICT, "Mã sinh viên '" + code + "' đã tồn tại");
        }

        Student student = Student.builder()
                .studentCode(code)
                .fullName(request.getFullName().trim())
                .email(request.getEmail() != null ? request.getEmail().trim() : null)
                .phone(request.getPhone() != null ? request.getPhone().trim() : null)
                .build();

        student = studentRepository.save(student);

        if (request.getClassId() != null) {
            classStudentRepository.save(new ClassStudent(new ClassStudentId(request.getClassId(), student.getId())));
        }

        StudentDto dto = StudentDto.from(student);
        if (request.getClassId() != null) {
            List<String> classNames = classStudentRepository.findClassNamesByStudentId(student.getId());
            if (!classNames.isEmpty()) dto.setClassName(classNames.get(0));
            dto.setClassId(request.getClassId());
        }
        return dto;
    }

    @Transactional
    public StudentDto updateStudent(Long id, UpdateStudentRequest request) {
        Student student = studentRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy sinh viên có ID: " + id));

        student.setFullName(request.getFullName().trim());
        student.setEmail(request.getEmail() != null ? request.getEmail().trim() : null);
        student.setPhone(request.getPhone() != null ? request.getPhone().trim() : null);

        student = studentRepository.save(student);

        if (request.getClassId() != null) {
            // R1.5: đổi lớp = xoá khỏi các lớp cũ (trừ lớp mới) + thêm vào lớp mới → đánh dấu / gỡ cờ tương ứng
            List<Long> oldClassIds = classStudentRepository.findClassIdsByStudentId(student.getId());
            Long newClassId = request.getClassId();
            classStudentRepository.deleteByStudentId(student.getId());
            classStudentRepository.save(new ClassStudent(new ClassStudentId(newClassId, student.getId())));
            for (Long oldId : oldClassIds) {
                if (!oldId.equals(newClassId)) {
                    eventPublisher.publishEvent(new RosterChangedEvent(oldId, student.getId(), student.getStudentCode(), true));
                }
            }
            if (!oldClassIds.contains(newClassId)) {
                eventPublisher.publishEvent(new RosterChangedEvent(newClassId, student.getId(), student.getStudentCode(), false));
            }
        }

        StudentDto dto = StudentDto.from(student);
        List<String> classNames = classStudentRepository.findClassNamesByStudentId(id);
        List<Long> classIds = classStudentRepository.findClassIdsByStudentId(id);
        if (!classNames.isEmpty()) dto.setClassName(String.join(", ", classNames));
        if (!classIds.isEmpty()) dto.setClassId(classIds.get(0));
        return dto;
    }

    @Transactional
    public void deleteStudent(Long id) {
        Student student = studentRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy sinh viên có ID: " + id));

        List<Long> oldClassIds = classStudentRepository.findClassIdsByStudentId(id);
        classStudentRepository.deleteByStudentId(id);
        studentRepository.delete(student);
        // R1.5: SV bị xoá hẳn → bản ghi điểm danh chưa chốt ở mọi lớp của SV được đánh dấu (MSSV còn trên bản ghi)
        for (Long classId : oldClassIds) {
            eventPublisher.publishEvent(new RosterChangedEvent(classId, id, student.getStudentCode(), true));
        }
    }
}

