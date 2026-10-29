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

    @Transactional(readOnly = true)
    public PageResponse<StudentDto> getStudents(String q, Integer cohort, Long classId, String term, Long subjectId,
                                                Long teacherId, Pageable pageable) {
        Page<Student> page = studentRepository.search(
                q, cohort, classId, CatalogFilterService.blankToNull(term), subjectId, teacherId, pageable);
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
                .cohort(request.getCohort())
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
        student.setCohort(request.getCohort());

        student = studentRepository.save(student);

        if (request.getClassId() != null) {
            classStudentRepository.deleteByStudentId(student.getId());
            classStudentRepository.save(new ClassStudent(new ClassStudentId(request.getClassId(), student.getId())));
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

        classStudentRepository.deleteByStudentId(id);
        studentRepository.delete(student);
    }
}

