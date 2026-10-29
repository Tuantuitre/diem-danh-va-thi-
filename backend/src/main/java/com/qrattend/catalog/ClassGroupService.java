package com.qrattend.catalog;

import com.qrattend.catalog.dto.*;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.PageResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ClassGroupService {

    private final ClassGroupRepository classGroupRepository;
    private final FacultyRepository facultyRepository;
    private final TeachingFacultyService teachingFacultyService;
    private final ClassStudentRepository classStudentRepository;
    private final StudentRepository studentRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final com.qrattend.attendance.AttendanceSessionRepository attendanceSessionRepository;
    private final com.qrattend.attendance.AttendanceRecordRepository attendanceRecordRepository;
    private final com.qrattend.attendance.AttendanceRealtimePublisher attendanceRealtimePublisher;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Transactional(readOnly = true)
    public PageResponse<ClassGroupDto> getClasses(Long facultyId, String q, String term, Long subjectId,
                                                  Long teacherId, Pageable pageable) {
        Page<ClassGroup> page = classGroupRepository.search(
                facultyId, q, CatalogFilterService.blankToNull(term), subjectId, teacherId, pageable);
        Map<Long, Faculty> facultyMap = new HashMap<>();

        List<Long> classIds = page.getContent().stream().map(ClassGroup::getId).toList();
        Map<Long, List<FilterOptionDto>> subjectsMap = new HashMap<>();
        if (!classIds.isEmpty() && teacherId != null) {
            List<Object[]> rows = courseSectionRepository.findSubjectsByClassIdsAndTeacherId(classIds, teacherId);
            for (Object[] row : rows) {
                Long cId = ((Number) row[0]).longValue();
                Long sId = ((Number) row[1]).longValue();
                String sCode = (String) row[2];
                String sName = (String) row[3];
                subjectsMap.computeIfAbsent(cId, k -> new ArrayList<>())
                        .add(new FilterOptionDto(sId, sCode, sName));
            }
        }

        List<ClassGroupDto> dtoList = page.getContent().stream()
                .map(cg -> {
                    Faculty faculty = facultyMap.computeIfAbsent(cg.getFacultyId(),
                            id -> facultyRepository.findById(id).orElse(null));
                    long count = classStudentRepository.countByIdClassId(cg.getId());
                    ClassGroupDto dto = withTerms(ClassGroupDto.from(cg, faculty, count));
                    dto.setSubjects(subjectsMap.getOrDefault(cg.getId(), List.of()));
                    return dto;
                })
                .toList();
        return PageResponse.of(dtoList, page.getNumber(), page.getSize(), page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<ClassGroupDto> getAllClasses(Long facultyId) {
        List<ClassGroup> list = facultyId != null
                ? classGroupRepository.findByFacultyIdOrderByNameAsc(facultyId)
                : classGroupRepository.findAll();

        Map<Long, Faculty> facultyMap = new HashMap<>();
        return list.stream()
                .map(cg -> {
                    Faculty faculty = facultyMap.computeIfAbsent(cg.getFacultyId(),
                            id -> facultyRepository.findById(id).orElse(null));
                    long count = classStudentRepository.countByIdClassId(cg.getId());
                    return withTerms(ClassGroupDto.from(cg, faculty, count));
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public ClassGroupDto getClassGroup(Long id) {
        ClassGroup cg = classGroupRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học có ID: " + id));
        Faculty faculty = facultyRepository.findById(cg.getFacultyId()).orElse(null);
        long count = classStudentRepository.countByIdClassId(cg.getId());
        return withTerms(ClassGroupDto.from(cg, faculty, count));
    }

    private ClassGroupDto withTerms(ClassGroupDto dto) {
        dto.setTerms(courseSectionRepository.findDistinctTermsByClassId(dto.getId()));
        return dto;
    }

    @Transactional
    public ClassGroupDto createClassGroup(CreateClassGroupRequest request, Long userId) {
        String code = request.getCode().trim().toUpperCase();
        if (classGroupRepository.existsByCodeIgnoreCase(code)) {
            throw new AppException(ErrorCode.CONFLICT, "Mã lớp '" + code + "' đã tồn tại");
        }

        Faculty faculty = facultyRepository.findById(request.getFacultyId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy khoa có ID: " + request.getFacultyId()));
        // Chỉ được tạo lớp cho khoa mà giảng viên đang dạy
        teachingFacultyService.assertTeachesIn(userId, faculty.getId());

        ClassGroup cg = ClassGroup.builder()
                .code(code)
                .name(request.getName().trim())
                .facultyId(faculty.getId())
                .schoolYear(request.getSchoolYear() != null ? request.getSchoolYear().trim() : null)
                .createdBy(userId)
                .build();

        cg = classGroupRepository.save(cg);
        return ClassGroupDto.from(cg, faculty, 0);
    }

    @Transactional
    public ClassGroupDto updateClassGroup(Long id, UpdateClassGroupRequest request, Long userId) {
        ClassGroup cg = classGroupRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học có ID: " + id));

        String code = request.getCode().trim().toUpperCase();
        if (classGroupRepository.existsByCodeIgnoreCaseAndIdNot(code, id)) {
            throw new AppException(ErrorCode.CONFLICT, "Mã lớp '" + code + "' đã tồn tại ở lớp khác");
        }

        Faculty faculty = facultyRepository.findById(request.getFacultyId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy khoa có ID: " + request.getFacultyId()));

        if (!faculty.getId().equals(cg.getFacultyId())) {
            teachingFacultyService.assertTeachesIn(userId, faculty.getId());
        }

        cg.setCode(code);
        cg.setName(request.getName().trim());
        cg.setFacultyId(faculty.getId());
        cg.setSchoolYear(request.getSchoolYear() != null ? request.getSchoolYear().trim() : null);

        cg = classGroupRepository.save(cg);
        long count = classStudentRepository.countByIdClassId(cg.getId());
        return ClassGroupDto.from(cg, faculty, count);
    }

    /** Số liệu sẽ bị xoá kèm khi xoá lớp (hiện trong hộp cảnh báo trước khi xoá). */
    @Transactional(readOnly = true)
    public ClassDeleteImpactDto getDeleteImpact(Long id, Long teacherId) {
        ClassGroup cg = classGroupRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học có ID: " + id));
        return ClassDeleteImpactDto.builder()
                .classId(id)
                .completed(ClassGroup.STATUS_COMPLETED.equals(cg.getStatus()))
                .studentCount(classStudentRepository.countByIdClassId(id))
                .sectionCount(count("SELECT COUNT(*) FROM course_section WHERE class_id = ?", id))
                .otherTeacherSectionCount(count(
                        "SELECT COUNT(*) FROM course_section WHERE class_id = ? AND teacher_id <> ?", id, teacherId))
                .sessionCount(count("SELECT COUNT(*) FROM attendance_session s JOIN course_section cs "
                        + "ON s.course_section_id = cs.id WHERE cs.class_id = ?", id))
                .recordCount(count("SELECT COUNT(*) FROM attendance_record r JOIN attendance_session s ON r.session_id = s.id "
                        + "JOIN course_section cs ON s.course_section_id = cs.id WHERE cs.class_id = ?", id))
                .examCount(count("SELECT COUNT(*) FROM exam e JOIN course_section cs "
                        + "ON e.course_section_id = cs.id WHERE cs.class_id = ?", id))
                .attemptCount(count("SELECT COUNT(*) FROM exam_attempt a JOIN exam e ON a.exam_id = e.id "
                        + "JOIN course_section cs ON e.course_section_id = cs.id WHERE cs.class_id = ?", id))
                .build();
    }

    /**
     * Xoá lớp dạy. Lớp ĐÃ HOÀN THÀNH thì không xoá được. Lớp chưa chốt xoá được kể cả khi đã có lớp học phần:
     * các lớp học phần của lớp, buổi điểm danh, bài thi và bài làm liên quan bị xoá kèm theo
     * (trừ khi còn lớp học phần do giảng viên khác phụ trách).
     */
    @Transactional
    public void deleteClassGroup(Long id, Long teacherId) {
        ClassGroup cg = classGroupRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học có ID: " + id));

        if (ClassGroup.STATUS_COMPLETED.equals(cg.getStatus())) {
            throw new AppException(ErrorCode.CONFLICT, "Lớp dạy đã hoàn thành (đã chốt) nên không thể xoá");
        }
        long others = count("SELECT COUNT(*) FROM course_section WHERE class_id = ? AND teacher_id <> ?", id, teacherId);
        if (others > 0) {
            throw new AppException(ErrorCode.CONFLICT,
                    "Lớp còn " + others + " lớp học phần do giảng viên khác phụ trách nên bạn không thể xoá");
        }

        // Thứ tự theo khoá ngoại: bài làm -> bài thi -> buổi điểm danh (bản ghi xoá theo) -> lớp học phần
        jdbc.update("DELETE a FROM exam_attempt a JOIN exam e ON a.exam_id = e.id "
                + "JOIN course_section cs ON e.course_section_id = cs.id WHERE cs.class_id = ?", id);
        jdbc.update("DELETE e FROM exam e JOIN course_section cs ON e.course_section_id = cs.id WHERE cs.class_id = ?", id);
        jdbc.update("DELETE s FROM attendance_session s JOIN course_section cs "
                + "ON s.course_section_id = cs.id WHERE cs.class_id = ?", id);
        jdbc.update("DELETE FROM course_section WHERE class_id = ?", id);

        classStudentRepository.deleteByClassId(id);
        classGroupRepository.delete(cg);
        log.info("Giảng viên {} đã xoá lớp dạy {} ({})", teacherId, cg.getCode(), id);
    }

    /** Chốt lớp dạy: chuyển sang "Đã hoàn thành" và từ đó không xoá được nữa. */
    @Transactional
    public ClassGroupDto completeClassGroup(Long id) {
        ClassGroup cg = classGroupRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học có ID: " + id));
        if (ClassGroup.STATUS_COMPLETED.equals(cg.getStatus())) {
            throw new AppException(ErrorCode.CONFLICT, "Lớp dạy này đã hoàn thành rồi");
        }
        cg.setStatus(ClassGroup.STATUS_COMPLETED);
        cg.setCompletedAt(com.qrattend.common.TimeUtil.now());
        cg = classGroupRepository.save(cg);
        Faculty faculty = facultyRepository.findById(cg.getFacultyId()).orElse(null);
        long count = classStudentRepository.countByIdClassId(cg.getId());
        return withTerms(ClassGroupDto.from(cg, faculty, count));
    }

    private long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    @Transactional(readOnly = true)
    public List<StudentDto> getStudentsInClass(Long classId) {
        if (!classGroupRepository.existsById(classId)) {
            throw new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học có ID: " + classId);
        }
        return studentRepository.findByClassId(classId).stream()
                .map(StudentDto::from)
                .toList();
    }

    @Transactional
    public StudentDto addStudentToClass(Long classId, AddStudentToClassRequest request) {
        if (!classGroupRepository.existsById(classId)) {
            throw new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học có ID: " + classId);
        }

        Student student;
        if (request.getStudentId() != null) {
            student = studentRepository.findById(request.getStudentId())
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy sinh viên có ID: " + request.getStudentId()));
        } else {
            if (request.getStudentCode() == null || request.getStudentCode().isBlank()) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Mã sinh viên không được để trống");
            }
            if (request.getFullName() == null || request.getFullName().isBlank()) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Họ và tên không được để trống");
            }

            String code = request.getStudentCode().trim().toUpperCase();
            student = studentRepository.findByStudentCodeIgnoreCase(code)
                    .orElseGet(() -> studentRepository.save(Student.builder()
                            .studentCode(code)
                            .fullName(request.getFullName().trim())
                            .email(request.getEmail() != null ? request.getEmail().trim() : null)
                            .phone(request.getPhone() != null ? request.getPhone().trim() : null)
                            .build()));
        }

        if (!classStudentRepository.existsByIdClassIdAndIdStudentId(classId, student.getId())) {
            classStudentRepository.save(new ClassStudent(new ClassStudentId(classId, student.getId())));
        }

        return StudentDto.from(student);
    }

    @Transactional
    public void removeStudentFromClass(Long classId, Long studentId) {
        if (!classGroupRepository.existsById(classId)) {
            throw new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học có ID: " + classId);
        }
        Optional<Student> studentOpt = studentRepository.findById(studentId);
        classStudentRepository.deleteByClassIdAndStudentId(classId, studentId);

        // R1.5: Gắn cờ NOT_IN_ROSTER cho các bản ghi điểm danh của SV này trong các buổi chưa FINALIZED thuộc lớp
        if (studentOpt.isPresent()) {
            String studentCode = studentOpt.get().getStudentCode().toUpperCase();
            List<CourseSection> sections = courseSectionRepository.findByClassId(classId);
            for (CourseSection cs : sections) {
                List<com.qrattend.attendance.AttendanceSession> sessions =
                        attendanceSessionRepository.findByCourseSectionIdAndStatus(cs.getId(), null);
                for (com.qrattend.attendance.AttendanceSession session : sessions) {
                    if (!"FINALIZED".equals(session.getStatus())) {
                        attendanceRecordRepository.findBySessionIdAndStudentCodeIgnoreCase(session.getId(), studentCode)
                                .ifPresent(rec -> {
                                    Set<String> flags = new LinkedHashSet<>();
                                    if (rec.getFlags() != null && !rec.getFlags().isBlank()) {
                                        for (String f : rec.getFlags().split(",")) {
                                            if (!f.trim().isEmpty()) flags.add(f.trim());
                                        }
                                    }
                                    flags.add("NOT_IN_ROSTER");
                                    rec.setFlags(String.join(",", flags));
                                    attendanceRecordRepository.save(rec);
                                    attendanceRealtimePublisher.publishRecordUpdated(session.getId(), rec);
                                    attendanceRealtimePublisher.publishRosterChanged(session.getId(), studentCode, "REMOVED");
                                });
                    }
                }
            }
        }
    }

    @Transactional
    public ImportStudentsResponse importStudentsFromExcel(Long classId, MultipartFile file) {
        if (!classGroupRepository.existsById(classId)) {
            throw new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học có ID: " + classId);
        }

        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Tập tin Excel trống hoặc không tồn tại");
        }

        int created = 0;
        int updated = 0;
        List<ImportStudentsResponse.ImportRowError> errors = new ArrayList<>();
        Set<String> seenCodesInFile = new HashSet<>();

        try (InputStream is = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(is)) {

            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Tập tin không chứa sheet dữ liệu");
            }

            int codeCol = 0;
            int nameCol = 1;
            int emailCol = -1;
            int phoneCol = -1;
            int cohortCol = -1;
            int startRow = 0;

            // Header detection
            Row headerRow = sheet.getRow(0);
            if (headerRow != null) {
                boolean foundHeader = false;
                for (int c = 0; c < headerRow.getLastCellNum(); c++) {
                    Cell cell = headerRow.getCell(c);
                    if (cell == null) continue;
                    String val = getCellValueAsString(cell).trim().toLowerCase();
                    if (val.contains("mssv") || val.contains("mã sv") || val.contains("mã sinh viên") || val.contains("student code")) {
                        codeCol = c;
                        foundHeader = true;
                    } else if (val.contains("họ và tên") || val.contains("họ tên") || val.contains("họ và tên sv") || val.contains("tên") || val.contains("full name")) {
                        nameCol = c;
                        foundHeader = true;
                    } else if (val.contains("email")) {
                        emailCol = c;
                    } else if (val.contains("phone") || val.contains("sđt") || val.contains("điện thoại")) {
                        phoneCol = c;
                    } else if (val.contains("khóa") || val.contains("khoá") || val.contains("cohort")) {
                        cohortCol = c;
                    }
                }
                if (foundHeader) {
                    startRow = 1;
                }
            }

            for (int r = startRow; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;

                int displayRowNum = r + 1;
                Cell codeCell = row.getCell(codeCol);
                Cell nameCell = row.getCell(nameCol);

                String studentCode = codeCell != null ? getCellValueAsString(codeCell).trim().toUpperCase() : "";
                String fullName = nameCell != null ? getCellValueAsString(nameCell).trim() : "";

                if (studentCode.isBlank() && fullName.isBlank()) {
                    continue; // skip empty line
                }

                if (studentCode.isBlank()) {
                    errors.add(new ImportStudentsResponse.ImportRowError(displayRowNum, "Mã sinh viên không được để trống"));
                    continue;
                }
                if (fullName.isBlank()) {
                    errors.add(new ImportStudentsResponse.ImportRowError(displayRowNum, "Họ và tên không được để trống"));
                    continue;
                }

                if (seenCodesInFile.contains(studentCode)) {
                    errors.add(new ImportStudentsResponse.ImportRowError(displayRowNum, "Mã sinh viên '" + studentCode + "' bị trùng trong file"));
                    continue;
                }
                seenCodesInFile.add(studentCode);

                String email = emailCol >= 0 && row.getCell(emailCol) != null ? getCellValueAsString(row.getCell(emailCol)).trim() : null;
                String phone = phoneCol >= 0 && row.getCell(phoneCol) != null ? getCellValueAsString(row.getCell(phoneCol)).trim() : null;
                Integer cohort = null;
                if (cohortCol >= 0 && row.getCell(cohortCol) != null) {
                    String rawCohort = getCellValueAsString(row.getCell(cohortCol)).trim();
                    if (!rawCohort.isBlank()) {
                        cohort = parseCohort(rawCohort);
                        if (cohort == null) {
                            errors.add(new ImportStudentsResponse.ImportRowError(displayRowNum, "Khóa '" + rawCohort + "' không hợp lệ (phải từ 1 đến 99 hoặc K1-K99)"));
                            continue;
                        }
                    }
                }

                Optional<Student> opt = studentRepository.findByStudentCodeIgnoreCase(studentCode);
                Student student;
                if (opt.isPresent()) {
                    student = opt.get();
                    student.setFullName(fullName);
                    if (email != null && !email.isBlank()) student.setEmail(email);
                    if (phone != null && !phone.isBlank()) student.setPhone(phone);
                    if (cohort != null) student.setCohort(cohort);
                    studentRepository.save(student);
                    updated++;
                } else {
                    student = studentRepository.save(Student.builder()
                            .studentCode(studentCode)
                            .fullName(fullName)
                            .email(email != null && !email.isBlank() ? email : null)
                            .phone(phone != null && !phone.isBlank() ? phone : null)
                            .cohort(cohort)
                            .build());
                    created++;
                }

                if (!classStudentRepository.existsByIdClassIdAndIdStudentId(classId, student.getId())) {
                    classStudentRepository.save(new ClassStudent(new ClassStudentId(classId, student.getId())));
                }
            }

        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            log.error("Lỗi khi đọc file Excel: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Không thể đọc file Excel: " + e.getMessage());
        }

        return ImportStudentsResponse.builder()
                .created(created)
                .updated(updated)
                .errors(errors)
                .build();
    }

    private String getCellValueAsString(Cell cell) {
        if (cell == null) return "";
        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> {
                if (DateUtil.isCellDateFormatted(cell)) {
                    yield cell.getLocalDateTimeCellValue().toLocalDate().toString();
                } else {
                    double num = cell.getNumericCellValue();
                    if (num == Math.floor(num)) {
                        yield String.valueOf((long) num);
                    } else {
                        yield String.valueOf(num);
                    }
                }
            }
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case FORMULA -> {
                try {
                    yield cell.getStringCellValue();
                } catch (Exception e) {
                    yield String.valueOf(cell.getNumericCellValue());
                }
            }
            default -> "";
        };
    }

    private Integer parseCohort(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String cleaned = raw.replaceAll("(?i)^k", "").trim();
        try {
            int val = Integer.parseInt(cleaned);
            if (val >= 1 && val <= 99) {
                return val;
            }
        } catch (NumberFormatException ignored) {}
        return null;
    }
}
