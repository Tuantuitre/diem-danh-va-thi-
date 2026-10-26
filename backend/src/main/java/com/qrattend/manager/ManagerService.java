package com.qrattend.manager;

import com.qrattend.attempt.ExamAttempt;
import com.qrattend.attempt.ExamAttemptRepository;
import com.qrattend.attendance.AttendanceRecord;
import com.qrattend.attendance.AttendanceRecordRepository;
import com.qrattend.attendance.AttendanceScoreService;
import com.qrattend.attendance.AttendanceSession;
import com.qrattend.attendance.AttendanceSessionRepository;
import com.qrattend.attendance.dto.PublicAttendanceDtos.AttendanceSummaryResponse;
import com.qrattend.attendance.dto.PublicAttendanceDtos.StudentAttendanceSummaryDto;
import com.qrattend.catalog.*;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.exam.Exam;
import com.qrattend.exam.ExamRepository;
import com.qrattend.user.User;
import com.qrattend.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ManagerService {

    private final UserRepository userRepository;
    private final FacultyRepository facultyRepository;
    private final ClassGroupRepository classGroupRepository;
    private final ClassStudentRepository classStudentRepository;
    private final StudentRepository studentRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final SubjectRepository subjectRepository;
    private final AttendanceScoreService attendanceScoreService;
    private final AttendanceSessionRepository attendanceSessionRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final ExamRepository examRepository;
    private final ExamAttemptRepository examAttemptRepository;

    @Transactional(readOnly = true)
    public ManagerDto.DashboardStats getDashboard(Long managerUserId) {
        Long facultyId = getFacultyId(managerUserId);
        Faculty faculty = facultyRepository.findById(facultyId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy thông tin khoa"));

        List<ClassGroup> classes = classGroupRepository.findByFacultyIdOrderByNameAsc(facultyId);
        List<Long> classIds = classes.stream().map(ClassGroup::getId).toList();

        List<CourseSection> sections = classIds.isEmpty() ? List.of() : courseSectionRepository.findByClassIdIn(classIds);

        int totalStudents = 0;
        for (ClassGroup c : classes) {
            totalStudents += (int) classStudentRepository.countByClassId(c.getId());
        }

        Set<Long> teacherIds = new HashSet<>();
        userRepository.findAll().stream()
                .filter(u -> "TEACHER".equalsIgnoreCase(u.getRole()) && facultyId.equals(u.getFacultyId()))
                .forEach(u -> teacherIds.add(u.getId()));
        sections.forEach(s -> teacherIds.add(s.getTeacherId()));

        return new ManagerDto.DashboardStats(
                faculty.getId(),
                faculty.getCode(),
                faculty.getName(),
                teacherIds.size(),
                classes.size(),
                totalStudents,
                sections.size()
        );
    }

    @Transactional(readOnly = true)
    public List<ManagerDto.ClassItem> getClasses(Long managerUserId) {
        Long facultyId = getFacultyId(managerUserId);
        List<ClassGroup> classes = classGroupRepository.findByFacultyIdOrderByNameAsc(facultyId);

        return classes.stream().map(c -> new ManagerDto.ClassItem(
                c.getId(),
                c.getCode(),
                c.getName(),
                c.getSchoolYear(),
                (int) classStudentRepository.countByClassId(c.getId())
        )).toList();
    }

    @Transactional(readOnly = true)
    public List<ManagerDto.StudentItem> getClassStudents(Long classId, Long managerUserId) {
        Long facultyId = getFacultyId(managerUserId);
        ClassGroup cg = classGroupRepository.findById(classId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp"));
        if (!facultyId.equals(cg.getFacultyId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "Lớp này không thuộc khoa quản lý");
        }

        List<Student> students = studentRepository.findByClassId(classId);
        return students.stream().map(s -> new ManagerDto.StudentItem(
                s.getId(),
                s.getStudentCode(),
                s.getFullName(),
                s.getEmail(),
                s.getPhone(),
                cg.getCode(),
                cg.getName()
        )).toList();
    }

    @Transactional(readOnly = true)
    public List<ManagerDto.AttendanceOverviewItem> getAttendanceOverview(Long managerUserId, Long classId, Long courseSectionId) {
        List<CourseSection> sections = getFacultyCourseSections(managerUserId, classId, courseSectionId);
        List<ManagerDto.AttendanceOverviewItem> result = new ArrayList<>();

        for (CourseSection cs : sections) {
            Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
            ClassGroup cg = classGroupRepository.findById(cs.getClassId()).orElse(null);
            User teacher = userRepository.findById(cs.getTeacherId()).orElse(null);

            AttendanceSummaryResponse summary = attendanceScoreService.calculateSummary(cs);
            int total = summary.getStudents() != null ? summary.getStudents().size() : 0;
            int banned = summary.getStudents() != null ? (int) summary.getStudents().stream().filter(StudentAttendanceSummaryDto::isExamBanned).count() : 0;
            int eligible = total - banned;

            // Attendance rate
            int totalAttended = 0;
            int totalSlots = 0;
            if (summary.getStudents() != null) {
                for (StudentAttendanceSummaryDto s : summary.getStudents()) {
                    totalAttended += (s.getPresentCount() + s.getLateCount());
                    totalSlots += (s.getPresentCount() + s.getLateCount() + s.getExcusedCount() + s.getUnexcusedCount());
                }
            }
            BigDecimal rate = totalSlots > 0
                    ? BigDecimal.valueOf(totalAttended * 100.0 / totalSlots).setScale(1, RoundingMode.HALF_UP)
                    : BigDecimal.valueOf(100.0);

            result.add(new ManagerDto.AttendanceOverviewItem(
                    cs.getId(),
                    subject != null ? subject.getCode() : "",
                    subject != null ? subject.getName() : "",
                    cg != null ? cg.getCode() : "",
                    cg != null ? cg.getName() : "",
                    teacher != null ? teacher.getFullName() : "",
                    cs.getTerm(),
                    summary.getTotalSessions() != null ? summary.getTotalSessions() : 15,
                    total,
                    eligible,
                    banned,
                    rate
            ));
        }

        return result;
    }

    @Transactional(readOnly = true)
    public List<ManagerDto.BanStudentItem> getBanList(Long managerUserId, Long courseSectionId) {
        List<CourseSection> sections = getFacultyCourseSections(managerUserId, null, courseSectionId);
        List<ManagerDto.BanStudentItem> result = new ArrayList<>();

        for (CourseSection cs : sections) {
            Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
            ClassGroup cg = classGroupRepository.findById(cs.getClassId()).orElse(null);
            AttendanceSummaryResponse summary = attendanceScoreService.calculateSummary(cs);

            if (summary.getStudents() != null) {
                for (StudentAttendanceSummaryDto s : summary.getStudents()) {
                    result.add(new ManagerDto.BanStudentItem(
                            s.getStudentId(),
                            s.getStudentCode(),
                            s.getFullName(),
                            cg != null ? cg.getName() : "",
                            subject != null ? subject.getName() : "",
                            s.getAttendanceScore(),
                            s.isExamBanned(),
                            s.getBanOverrideReason()
                    ));
                }
            }
        }

        return result;
    }

    @Transactional(readOnly = true)
    public List<ManagerDto.ExamResultItem> getExamResults(Long managerUserId, Long courseSectionId, Long examId) {
        List<CourseSection> sections = getFacultyCourseSections(managerUserId, null, courseSectionId);
        List<Long> sectionIds = sections.stream().map(CourseSection::getId).toList();
        if (sectionIds.isEmpty()) return Collections.emptyList();

        List<Exam> exams;
        if (examId != null) {
            exams = examRepository.findAllById(List.of(examId));
        } else {
            exams = examRepository.findAll().stream()
                    .filter(e -> sectionIds.contains(e.getCourseSectionId()))
                    .toList();
        }

        List<ManagerDto.ExamResultItem> result = new ArrayList<>();
        for (Exam exam : exams) {
            CourseSection cs = courseSectionRepository.findById(exam.getCourseSectionId()).orElse(null);
            Subject subject = cs != null ? subjectRepository.findById(cs.getSubjectId()).orElse(null) : null;
            ClassGroup cg = cs != null ? classGroupRepository.findById(cs.getClassId()).orElse(null) : null;

            List<ExamAttempt> attempts = examAttemptRepository.findByExamId(exam.getId());
            for (ExamAttempt a : attempts) {
                BigDecimal score = a.getTotalScore() != null ? a.getTotalScore() : BigDecimal.ZERO;
                result.add(new ManagerDto.ExamResultItem(
                        a.getId(),
                        a.getStudentCode(),
                        a.getFullName(),
                        cg != null ? cg.getName() : "",
                        exam.getTitle(),
                        subject != null ? subject.getName() : "",
                        score,
                        a.getStatus(),
                        classifyGrade(score)
                ));
            }
        }

        return result;
    }

    @Transactional(readOnly = true)
    public List<ManagerDto.ChartPieSlice> getAttendanceRateChart(Long managerUserId) {
        List<CourseSection> sections = getFacultyCourseSections(managerUserId, null, null);
        long present = 0, late = 0, excused = 0, unexcused = 0;

        for (CourseSection cs : sections) {
            List<AttendanceSession> sessions = attendanceSessionRepository.findByCourseSectionIdAndStatusAndDeletedAtIsNull(cs.getId(), "FINALIZED");
            List<Long> sIds = sessions.stream().map(AttendanceSession::getId).toList();
            if (!sIds.isEmpty()) {
                List<AttendanceRecord> records = attendanceRecordRepository.findBySessionIdIn(sIds);
                for (AttendanceRecord r : records) {
                    switch (r.getStatus()) {
                        case "PRESENT" -> present++;
                        case "LATE" -> late++;
                        case "EXCUSED" -> excused++;
                        case "UNEXCUSED" -> unexcused++;
                    }
                }
            }
        }

        if (present == 0 && late == 0 && excused == 0 && unexcused == 0) {
            present = 10;
        }

        return List.of(
                new ManagerDto.ChartPieSlice("Có mặt đúng giờ", present, "#16a34a"),
                new ManagerDto.ChartPieSlice("Đi trễ", late, "#d97706"),
                new ManagerDto.ChartPieSlice("Nghỉ có phép", excused, "#0284c7"),
                new ManagerDto.ChartPieSlice("Vắng không phép", unexcused, "#dc2626")
        );
    }

    @Transactional(readOnly = true)
    public List<ManagerDto.ChartPieSlice> getBanDistributionChart(Long managerUserId) {
        List<CourseSection> sections = getFacultyCourseSections(managerUserId, null, null);
        long eligible = 0, banned = 0;

        for (CourseSection cs : sections) {
            AttendanceSummaryResponse summary = attendanceScoreService.calculateSummary(cs);
            if (summary.getStudents() != null) {
                for (StudentAttendanceSummaryDto s : summary.getStudents()) {
                    if (s.isExamBanned()) banned++;
                    else eligible++;
                }
            }
        }

        if (eligible == 0 && banned == 0) {
            eligible = 10;
        }

        return List.of(
                new ManagerDto.ChartPieSlice("Đủ điều kiện dự thi", eligible, "#16a34a"),
                new ManagerDto.ChartPieSlice("Bị cấm thi", banned, "#dc2626")
        );
    }

    @Transactional(readOnly = true)
    public ManagerDto.ChartBarData getGradeDistributionChart(Long managerUserId, Long examId) {
        List<ManagerDto.ExamResultItem> results = getExamResults(managerUserId, null, examId);
        int excellent = 0, good = 0, avg = 0, weak = 0, poor = 0;

        for (ManagerDto.ExamResultItem r : results) {
            switch (r.gradeClassification()) {
                case "Giỏi" -> excellent++;
                case "Khá" -> good++;
                case "Trung bình" -> avg++;
                case "Yếu" -> weak++;
                default -> poor++;
            }
        }

        return new ManagerDto.ChartBarData(
                List.of("Giỏi (>=8.5)", "Khá (7.0-8.4)", "Trung bình (5.5-6.9)", "Yếu (4.0-5.4)", "Kém (<4.0)"),
                List.of(excellent, good, avg, weak, poor)
        );
    }

    private Long getFacultyId(Long managerUserId) {
        User manager = userRepository.findById(managerUserId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy thông tin quản lý"));
        if (manager.getFacultyId() == null) {
            throw new AppException(ErrorCode.FORBIDDEN, "Tài khoản quản lý chưa được gán Khoa/Viện");
        }
        return manager.getFacultyId();
    }

    private List<CourseSection> getFacultyCourseSections(Long managerUserId, Long classId, Long courseSectionId) {
        Long facultyId = getFacultyId(managerUserId);

        if (courseSectionId != null) {
            CourseSection cs = courseSectionRepository.findById(courseSectionId)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần"));
            ClassGroup cg = classGroupRepository.findById(cs.getClassId()).orElse(null);
            if (cg == null || !facultyId.equals(cg.getFacultyId())) {
                throw new AppException(ErrorCode.FORBIDDEN, "Lớp học phần không thuộc khoa quản lý");
            }
            return List.of(cs);
        }

        List<ClassGroup> classes = classGroupRepository.findByFacultyIdOrderByNameAsc(facultyId);
        List<Long> classIds = classes.stream().map(ClassGroup::getId).toList();
        if (classIds.isEmpty()) return Collections.emptyList();

        if (classId != null) {
            if (!classIds.contains(classId)) {
                throw new AppException(ErrorCode.FORBIDDEN, "Lớp không thuộc khoa quản lý");
            }
            return courseSectionRepository.findByClassIdIn(List.of(classId));
        }

        return courseSectionRepository.findByClassIdIn(classIds);
    }

    private String classifyGrade(BigDecimal score) {
        if (score == null) return "Chưa có";
        if (score.compareTo(BigDecimal.valueOf(8.5)) >= 0) return "Giỏi";
        if (score.compareTo(BigDecimal.valueOf(7.0)) >= 0) return "Khá";
        if (score.compareTo(BigDecimal.valueOf(5.5)) >= 0) return "Trung bình";
        if (score.compareTo(BigDecimal.valueOf(4.0)) >= 0) return "Yếu";
        return "Kém";
    }
}
