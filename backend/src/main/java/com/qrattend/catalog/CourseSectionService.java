package com.qrattend.catalog;

import com.qrattend.catalog.dto.*;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.PageResponse;
import com.qrattend.user.User;
import com.qrattend.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CourseSectionService {

    private final CourseSectionRepository courseSectionRepository;
    private final SubjectRepository subjectRepository;
    private final ClassGroupRepository classGroupRepository;
    private final StudentRepository studentRepository;
    private final BanOverrideRepository banOverrideRepository;
    private final UserRepository userRepository;
    private final com.qrattend.attendance.AttendanceSessionRepository attendanceSessionRepository;
    private final com.qrattend.exam.ExamRepository examRepository;

    @Transactional(readOnly = true)
    public PageResponse<CourseSectionDto> getCourseSections(
            Long teacherId,
            String term,
            Long subjectId,
            Long classId,
            Pageable pageable
    ) {
        Page<CourseSection> page = courseSectionRepository.searchByTeacher(teacherId, term, subjectId, classId, pageable);
        Map<Long, Subject> subjectMap = new HashMap<>();
        Map<Long, ClassGroup> classMap = new HashMap<>();
        User teacher = userRepository.findById(teacherId).orElse(null);

        List<CourseSectionDto> dtoList = page.getContent().stream()
                .map(cs -> {
                    Subject subject = subjectMap.computeIfAbsent(cs.getSubjectId(),
                            id -> subjectRepository.findById(id).orElse(null));
                    ClassGroup cg = classMap.computeIfAbsent(cs.getClassId(),
                            id -> classGroupRepository.findById(id).orElse(null));
                    return CourseSectionDto.from(cs, subject, cg, teacher);
                })
                .toList();

        return PageResponse.of(dtoList, page.getNumber(), page.getSize(), page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<CourseSectionDto> getAllTeacherCourseSections(Long teacherId) {
        List<CourseSection> list = courseSectionRepository.findByTeacherIdOrderByCreatedAtDesc(teacherId);
        Map<Long, Subject> subjectMap = new HashMap<>();
        Map<Long, ClassGroup> classMap = new HashMap<>();
        User teacher = userRepository.findById(teacherId).orElse(null);

        return list.stream()
                .map(cs -> {
                    Subject subject = subjectMap.computeIfAbsent(cs.getSubjectId(),
                            id -> subjectRepository.findById(id).orElse(null));
                    ClassGroup cg = classMap.computeIfAbsent(cs.getClassId(),
                            id -> classGroupRepository.findById(id).orElse(null));
                    return CourseSectionDto.from(cs, subject, cg, teacher);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public CourseSectionDto getCourseSection(Long id, Long teacherId) {
        CourseSection cs = courseSectionRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần có ID: " + id));

        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền truy cập lớp học phần của giảng viên khác");
        }

        Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
        ClassGroup cg = classGroupRepository.findById(cs.getClassId()).orElse(null);
        User teacher = userRepository.findById(teacherId).orElse(null);

        return CourseSectionDto.from(cs, subject, cg, teacher);
    }

    @Transactional
    public CourseSectionDto createCourseSection(CreateCourseSectionRequest request, Long teacherId) {
        Subject subject = subjectRepository.findById(request.getSubjectId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy môn học có ID: " + request.getSubjectId()));

        ClassGroup cg = classGroupRepository.findById(request.getClassId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học có ID: " + request.getClassId()));

        User teacher = userRepository.findById(teacherId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy thông tin giảng viên"));

        String term = request.getTerm().trim();

        if (courseSectionRepository.existsBySubjectIdAndClassIdAndTeacherIdAndTerm(
                subject.getId(), cg.getId(), teacherId, term)) {
            throw new AppException(ErrorCode.CONFLICT, "Lớp học phần cho môn học, lớp và học kỳ này đã tồn tại");
        }

        int totalSessions = (request.getTotalSessions() != null && request.getTotalSessions() > 0)
                ? request.getTotalSessions()
                : (subject.getTotalSessions() != null && subject.getTotalSessions() > 0
                        ? subject.getTotalSessions()
                        : subject.getCredits() * 5);

        BigDecimal maxAbsent = request.getMaxAbsentPercent() != null
                ? request.getMaxAbsentPercent()
                : new BigDecimal("20.00");

        BigDecimal baseScore = request.getAttendanceBaseScore() != null
                ? request.getAttendanceBaseScore()
                : new BigDecimal("10.00");

        CourseSection cs = CourseSection.builder()
                .subjectId(subject.getId())
                .classId(cg.getId())
                .teacherId(teacherId)
                .term(term)
                .totalSessions(totalSessions)
                .maxAbsentPercent(maxAbsent)
                .countExcusedInBan(Boolean.TRUE.equals(request.getCountExcusedInBan()))
                .attendanceBaseScore(baseScore)
                .build();

        cs = courseSectionRepository.save(cs);
        return CourseSectionDto.from(cs, subject, cg, teacher);
    }

    @Transactional
    public CourseSectionDto updateCourseSection(Long id, UpdateCourseSectionRequest request, Long teacherId) {
        CourseSection cs = courseSectionRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần có ID: " + id));

        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền sửa lớp học phần của giảng viên khác");
        }

        String term = request.getTerm().trim();
        if (courseSectionRepository.existsBySubjectIdAndClassIdAndTeacherIdAndTermAndIdNot(
                cs.getSubjectId(), cs.getClassId(), teacherId, term, id)) {
            throw new AppException(ErrorCode.CONFLICT, "Lớp học phần cho môn học, lớp và học kỳ này đã tồn tại");
        }

        cs.setTerm(term);
        cs.setTotalSessions(request.getTotalSessions());
        cs.setMaxAbsentPercent(request.getMaxAbsentPercent());
        cs.setCountExcusedInBan(Boolean.TRUE.equals(request.getCountExcusedInBan()));
        cs.setAttendanceBaseScore(request.getAttendanceBaseScore());

        cs = courseSectionRepository.save(cs);
        Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
        ClassGroup cg = classGroupRepository.findById(cs.getClassId()).orElse(null);
        User teacher = userRepository.findById(teacherId).orElse(null);

        return CourseSectionDto.from(cs, subject, cg, teacher);
    }

    @Transactional
    public void deleteCourseSection(Long id, Long teacherId) {
        CourseSection cs = courseSectionRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần có ID: " + id));

        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền xoá lớp học phần của giảng viên khác");
        }

        if (attendanceSessionRepository.existsByCourseSectionId(id)) {
            throw new AppException(ErrorCode.CONFLICT, "Không thể xoá lớp dạy vì đã có buổi điểm danh. Hãy xoá các buổi điểm danh trước");
        }
        if (examRepository.existsByCourseSectionId(id)) {
            throw new AppException(ErrorCode.CONFLICT, "Không thể xoá lớp dạy vì đã có bài thi");
        }

        courseSectionRepository.delete(cs);
    }

    @Transactional
    public void setBanOverride(Long courseSectionId, Long studentId, BanOverrideRequest request, Long teacherId) {
        CourseSection cs = courseSectionRepository.findById(courseSectionId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần có ID: " + courseSectionId));

        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền quản lý ngoại lệ cấm thi của lớp học phần này");
        }

        if (!studentRepository.existsById(studentId)) {
            throw new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy sinh viên có ID: " + studentId);
        }

        BanOverride override = banOverrideRepository.findByCourseSectionIdAndStudentId(courseSectionId, studentId)
                .orElseGet(() -> BanOverride.builder()
                        .courseSectionId(courseSectionId)
                        .studentId(studentId)
                        .createdBy(teacherId)
                        .build());

        override.setReason(request.getReason().trim());
        banOverrideRepository.save(override);
    }

    @Transactional
    public void deleteBanOverride(Long courseSectionId, Long studentId, Long teacherId) {
        CourseSection cs = courseSectionRepository.findById(courseSectionId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần có ID: " + courseSectionId));

        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền quản lý ngoại lệ cấm thi của lớp học phần này");
        }

        banOverrideRepository.deleteByCourseSectionIdAndStudentId(courseSectionId, studentId);
    }
}
