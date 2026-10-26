package com.qrattend.history;

import com.qrattend.attempt.ExamAttempt;
import com.qrattend.attempt.ExamAttemptRepository;
import com.qrattend.attendance.AttendanceRecord;
import com.qrattend.attendance.AttendanceRecordRepository;
import com.qrattend.attendance.AttendanceSession;
import com.qrattend.attendance.AttendanceSessionRepository;
import com.qrattend.catalog.*;
import com.qrattend.exam.Exam;
import com.qrattend.exam.ExamRepository;
import com.qrattend.history.HistoryDtos.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class HistoryService {

    private final CourseSectionRepository courseSectionRepository;
    private final SubjectRepository subjectRepository;
    private final ClassGroupRepository classGroupRepository;
    private final FacultyRepository facultyRepository;
    private final ExamRepository examRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final AttendanceSessionRepository attendanceSessionRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;

    @Transactional(readOnly = true)
    public List<HistoryTreeNode> getExamHistoryTree(
            Long teacherId,
            Long facultyId,
            Long classId,
            Long subjectId,
            LocalDate from,
            LocalDate to,
            String q
    ) {
        List<CourseSection> courseSections = getTeacherCourseSections(teacherId, facultyId, classId, subjectId);

        Map<Long, Subject> subjectMap = subjectRepository.findAll().stream().collect(Collectors.toMap(Subject::getId, s -> s));
        Map<Long, ClassGroup> classMap = classGroupRepository.findAll().stream().collect(Collectors.toMap(ClassGroup::getId, c -> c));
        Map<Long, Faculty> facultyMap = facultyRepository.findAll().stream().collect(Collectors.toMap(Faculty::getId, f -> f));

        // Group CourseSections by Faculty -> Class -> Subject
        Map<Long, List<CourseSection>> csByFaculty = new LinkedHashMap<>();
        for (CourseSection cs : courseSections) {
            ClassGroup cg = classMap.get(cs.getClassId());
            Long facId = (cg != null && cg.getFacultyId() != null) ? cg.getFacultyId() : 0L;
            csByFaculty.computeIfAbsent(facId, k -> new ArrayList<>()).add(cs);
        }

        List<HistoryTreeNode> facultyNodes = new ArrayList<>();

        for (Map.Entry<Long, List<CourseSection>> fEntry : csByFaculty.entrySet()) {
            Long facId = fEntry.getKey();
            Faculty fac = facultyMap.get(facId);
            String facName = fac != null ? fac.getName() : "Khoa khác";

            Map<Long, List<CourseSection>> csByClass = fEntry.getValue().stream()
                    .collect(Collectors.groupingBy(CourseSection::getClassId));

            List<HistoryTreeNode> classNodes = new ArrayList<>();

            for (Map.Entry<Long, List<CourseSection>> cEntry : csByClass.entrySet()) {
                Long cId = cEntry.getKey();
                ClassGroup cg = classMap.get(cId);
                String className = cg != null ? cg.getCode() + " - " + cg.getName() : "Lớp " + cId;

                Map<Long, List<CourseSection>> csBySubject = cEntry.getValue().stream()
                        .collect(Collectors.groupingBy(CourseSection::getSubjectId));

                List<HistoryTreeNode> subjectNodes = new ArrayList<>();

                for (Map.Entry<Long, List<CourseSection>> sEntry : csBySubject.entrySet()) {
                    Long sId = sEntry.getKey();
                    Subject subj = subjectMap.get(sId);
                    String subjName = subj != null ? subj.getName() : "Môn " + sId;

                    List<HistoryTreeNode> csNodes = new ArrayList<>();

                    for (CourseSection cs : sEntry.getValue()) {
                        List<Exam> exams = examRepository.findByCourseSectionIdAndDeletedAtIsNullOrderByCreatedAtDesc(cs.getId());

                        // Filter by query and date
                        if (q != null && !q.isBlank()) {
                            String lowerQ = q.trim().toLowerCase();
                            exams = exams.stream().filter(e -> e.getTitle().toLowerCase().contains(lowerQ)).toList();
                        }
                        if (from != null) {
                            exams = exams.stream().filter(e -> e.getCreatedAt() != null && !e.getCreatedAt().toLocalDate().isBefore(from)).toList();
                        }
                        if (to != null) {
                            exams = exams.stream().filter(e -> e.getCreatedAt() != null && !e.getCreatedAt().toLocalDate().isAfter(to)).toList();
                        }

                        if (exams.isEmpty()) continue;

                        List<HistoryTreeNode> examNodes = new ArrayList<>();
                        for (Exam e : exams) {
                            List<ExamAttempt> attempts = examAttemptRepository.findByExamIdAndStatus(e.getId(), "SUBMITTED");
                            BigDecimal sum = BigDecimal.ZERO;
                            for (ExamAttempt a : attempts) {
                                if (a.getTotalScore() != null) sum = sum.add(a.getTotalScore());
                            }
                            BigDecimal avg = attempts.isEmpty() ? null : sum.divide(BigDecimal.valueOf(attempts.size()), 2, RoundingMode.HALF_UP);

                            examNodes.add(HistoryTreeNode.builder()
                                    .id("exam-" + e.getId())
                                    .label(e.getTitle() + " (" + e.getType() + " - " + e.getDurationMinutes() + "p)")
                                    .type("EXAM")
                                    .status(e.getStatus())
                                    .meta(Map.of(
                                            "examId", e.getId(),
                                            "type", e.getType(),
                                            "status", e.getStatus(),
                                            "attemptsCount", attempts.size(),
                                            "avgScore", avg != null ? avg : "—",
                                            "createdAt", e.getCreatedAt() != null ? e.getCreatedAt().toString() : ""
                                    ))
                                    .build());
                        }

                        csNodes.add(HistoryTreeNode.builder()
                                .id("cs-" + cs.getId())
                                .label("Học phần: " + subjName + " (" + cs.getTerm() + ")")
                                .type("COURSE_SECTION")
                                .status("ACTIVE")
                                .children(examNodes)
                                .build());
                    }

                    if (!csNodes.isEmpty()) {
                        subjectNodes.add(HistoryTreeNode.builder()
                                .id("subj-" + sId)
                                .label(subjName)
                                .type("SUBJECT")
                                .children(csNodes)
                                .build());
                    }
                }

                if (!subjectNodes.isEmpty()) {
                    classNodes.add(HistoryTreeNode.builder()
                            .id("class-" + cId)
                            .label(className)
                            .type("CLASS")
                            .children(subjectNodes)
                            .build());
                }
            }

            if (!classNodes.isEmpty()) {
                facultyNodes.add(HistoryTreeNode.builder()
                        .id("faculty-" + facId)
                        .label(facName)
                        .type("FACULTY")
                        .children(classNodes)
                        .build());
            }
        }

        return facultyNodes;
    }

    @Transactional(readOnly = true)
    public List<ExamHistoryItemDto> getExamHistoryFlat(
            Long teacherId,
            Long facultyId,
            Long classId,
            Long subjectId,
            LocalDate from,
            LocalDate to,
            String q
    ) {
        List<CourseSection> courseSections = getTeacherCourseSections(teacherId, facultyId, classId, subjectId);
        Map<Long, Subject> subjectMap = subjectRepository.findAll().stream().collect(Collectors.toMap(Subject::getId, s -> s));
        Map<Long, ClassGroup> classMap = classGroupRepository.findAll().stream().collect(Collectors.toMap(ClassGroup::getId, c -> c));
        Map<Long, Faculty> facultyMap = facultyRepository.findAll().stream().collect(Collectors.toMap(Faculty::getId, f -> f));

        List<ExamHistoryItemDto> results = new ArrayList<>();

        for (CourseSection cs : courseSections) {
            Subject subj = subjectMap.get(cs.getSubjectId());
            ClassGroup cg = classMap.get(cs.getClassId());
            Faculty fac = (cg != null && cg.getFacultyId() != null) ? facultyMap.get(cg.getFacultyId()) : null;

            List<Exam> exams = examRepository.findByCourseSectionIdAndDeletedAtIsNullOrderByCreatedAtDesc(cs.getId());

            for (Exam e : exams) {
                if (q != null && !q.isBlank() && !e.getTitle().toLowerCase().contains(q.trim().toLowerCase())) {
                    continue;
                }
                if (from != null && e.getCreatedAt() != null && e.getCreatedAt().toLocalDate().isBefore(from)) {
                    continue;
                }
                if (to != null && e.getCreatedAt() != null && e.getCreatedAt().toLocalDate().isAfter(to)) {
                    continue;
                }

                List<ExamAttempt> attempts = examAttemptRepository.findByExamIdAndStatus(e.getId(), "SUBMITTED");
                BigDecimal sum = BigDecimal.ZERO;
                int violations = 0;
                for (ExamAttempt a : attempts) {
                    if (a.getTotalScore() != null) sum = sum.add(a.getTotalScore());
                    if (a.getViolationCount() != null) violations += a.getViolationCount();
                }
                BigDecimal avg = attempts.isEmpty() ? null : sum.divide(BigDecimal.valueOf(attempts.size()), 2, RoundingMode.HALF_UP);

                String csName = (subj != null ? subj.getName() : "") + (cg != null ? " - " + cg.getCode() : "");

                results.add(ExamHistoryItemDto.builder()
                        .examId(e.getId())
                        .title(e.getTitle())
                        .type(e.getType())
                        .status(e.getStatus())
                        .durationMinutes(e.getDurationMinutes())
                        .maxScore(e.getMaxScore())
                        .courseSectionId(cs.getId())
                        .courseSectionName(csName)
                        .subjectName(subj != null ? subj.getName() : null)
                        .className(cg != null ? cg.getCode() : null)
                        .facultyName(fac != null ? fac.getName() : null)
                        .createdAt(e.getCreatedAt())
                        .startedAt(e.getStartedAt())
                        .endedAt(e.getEndedAt())
                        .finalizedAt(e.getFinalizedAt())
                        .totalAttempts(attempts.size())
                        .avgScore(avg)
                        .violationCount(violations)
                        .build());
            }
        }

        return results;
    }

    @Transactional(readOnly = true)
    public List<HistoryTreeNode> getAttendanceHistoryTree(
            Long teacherId,
            Long facultyId,
            Long classId,
            Long subjectId,
            LocalDate from,
            LocalDate to,
            String q
    ) {
        List<CourseSection> courseSections = getTeacherCourseSections(teacherId, facultyId, classId, subjectId);

        Map<Long, Subject> subjectMap = subjectRepository.findAll().stream().collect(Collectors.toMap(Subject::getId, s -> s));
        Map<Long, ClassGroup> classMap = classGroupRepository.findAll().stream().collect(Collectors.toMap(ClassGroup::getId, c -> c));
        Map<Long, Faculty> facultyMap = facultyRepository.findAll().stream().collect(Collectors.toMap(Faculty::getId, f -> f));

        Map<Long, List<CourseSection>> csByFaculty = new LinkedHashMap<>();
        for (CourseSection cs : courseSections) {
            ClassGroup cg = classMap.get(cs.getClassId());
            Long facId = (cg != null && cg.getFacultyId() != null) ? cg.getFacultyId() : 0L;
            csByFaculty.computeIfAbsent(facId, k -> new ArrayList<>()).add(cs);
        }

        List<HistoryTreeNode> facultyNodes = new ArrayList<>();

        for (Map.Entry<Long, List<CourseSection>> fEntry : csByFaculty.entrySet()) {
            Long facId = fEntry.getKey();
            Faculty fac = facultyMap.get(facId);
            String facName = fac != null ? fac.getName() : "Khoa khác";

            Map<Long, List<CourseSection>> csByClass = fEntry.getValue().stream()
                    .collect(Collectors.groupingBy(CourseSection::getClassId));

            List<HistoryTreeNode> classNodes = new ArrayList<>();

            for (Map.Entry<Long, List<CourseSection>> cEntry : csByClass.entrySet()) {
                Long cId = cEntry.getKey();
                ClassGroup cg = classMap.get(cId);
                String className = cg != null ? cg.getCode() + " - " + cg.getName() : "Lớp " + cId;

                Map<Long, List<CourseSection>> csBySubject = cEntry.getValue().stream()
                        .collect(Collectors.groupingBy(CourseSection::getSubjectId));

                List<HistoryTreeNode> subjectNodes = new ArrayList<>();

                for (Map.Entry<Long, List<CourseSection>> sEntry : csBySubject.entrySet()) {
                    Long sId = sEntry.getKey();
                    Subject subj = subjectMap.get(sId);
                    String subjName = subj != null ? subj.getName() : "Môn " + sId;

                    List<HistoryTreeNode> csNodes = new ArrayList<>();

                    for (CourseSection cs : sEntry.getValue()) {
                        List<AttendanceSession> sessions = attendanceSessionRepository.findByCourseSectionIdAndStatus(cs.getId(), null);

                        if (q != null && !q.isBlank()) {
                            String lowerQ = q.trim().toLowerCase();
                            sessions = sessions.stream().filter(s -> (s.getTitle() != null && s.getTitle().toLowerCase().contains(lowerQ))
                                    || String.valueOf(s.getSessionNo()).contains(lowerQ)).toList();
                        }
                        if (from != null) {
                            sessions = sessions.stream().filter(s -> s.getCreatedAt() != null && !s.getCreatedAt().toLocalDate().isBefore(from)).toList();
                        }
                        if (to != null) {
                            sessions = sessions.stream().filter(s -> s.getCreatedAt() != null && !s.getCreatedAt().toLocalDate().isAfter(to)).toList();
                        }

                        if (sessions.isEmpty()) continue;

                        List<HistoryTreeNode> sessionNodes = new ArrayList<>();
                        for (AttendanceSession s : sessions) {
                            long present = attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "PRESENT");
                            long late = attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "LATE");
                            long total = attendanceRecordRepository.countBySessionId(s.getId());

                            sessionNodes.add(HistoryTreeNode.builder()
                                    .id("session-" + s.getId())
                                    .label("Buổi " + s.getSessionNo() + ": " + (s.getTitle() != null ? s.getTitle() : "Điểm danh"))
                                    .type("ATTENDANCE_SESSION")
                                    .status(s.getStatus())
                                    .meta(Map.of(
                                            "sessionId", s.getId(),
                                            "sessionNo", s.getSessionNo(),
                                            "status", s.getStatus(),
                                            "totalStudents", total,
                                            "presentCount", present + late,
                                            "createdAt", s.getCreatedAt() != null ? s.getCreatedAt().toString() : ""
                                    ))
                                    .build());
                        }

                        csNodes.add(HistoryTreeNode.builder()
                                .id("cs-" + cs.getId())
                                .label("Học phần: " + subjName + " (" + cs.getTerm() + ")")
                                .type("COURSE_SECTION")
                                .status("ACTIVE")
                                .children(sessionNodes)
                                .build());
                    }

                    if (!csNodes.isEmpty()) {
                        subjectNodes.add(HistoryTreeNode.builder()
                                .id("subj-" + sId)
                                .label(subjName)
                                .type("SUBJECT")
                                .children(csNodes)
                                .build());
                    }
                }

                if (!subjectNodes.isEmpty()) {
                    classNodes.add(HistoryTreeNode.builder()
                            .id("class-" + cId)
                            .label(className)
                            .type("CLASS")
                            .children(subjectNodes)
                            .build());
                }
            }

            if (!classNodes.isEmpty()) {
                facultyNodes.add(HistoryTreeNode.builder()
                        .id("faculty-" + facId)
                        .label(facName)
                        .type("FACULTY")
                        .children(classNodes)
                        .build());
            }
        }

        return facultyNodes;
    }

    @Transactional(readOnly = true)
    public List<AttendanceHistoryItemDto> getAttendanceHistoryFlat(
            Long teacherId,
            Long facultyId,
            Long classId,
            Long subjectId,
            LocalDate from,
            LocalDate to,
            String q
    ) {
        List<CourseSection> courseSections = getTeacherCourseSections(teacherId, facultyId, classId, subjectId);
        Map<Long, Subject> subjectMap = subjectRepository.findAll().stream().collect(Collectors.toMap(Subject::getId, s -> s));
        Map<Long, ClassGroup> classMap = classGroupRepository.findAll().stream().collect(Collectors.toMap(ClassGroup::getId, c -> c));
        Map<Long, Faculty> facultyMap = facultyRepository.findAll().stream().collect(Collectors.toMap(Faculty::getId, f -> f));

        List<AttendanceHistoryItemDto> results = new ArrayList<>();

        for (CourseSection cs : courseSections) {
            Subject subj = subjectMap.get(cs.getSubjectId());
            ClassGroup cg = classMap.get(cs.getClassId());
            Faculty fac = (cg != null && cg.getFacultyId() != null) ? facultyMap.get(cg.getFacultyId()) : null;

            List<AttendanceSession> sessions = attendanceSessionRepository.findByCourseSectionIdAndStatus(cs.getId(), null);

            for (AttendanceSession s : sessions) {
                if (q != null && !q.isBlank()) {
                    String lowerQ = q.trim().toLowerCase();
                    boolean match = (s.getTitle() != null && s.getTitle().toLowerCase().contains(lowerQ))
                            || String.valueOf(s.getSessionNo()).contains(lowerQ);
                    if (!match) continue;
                }
                if (from != null && s.getCreatedAt() != null && s.getCreatedAt().toLocalDate().isBefore(from)) {
                    continue;
                }
                if (to != null && s.getCreatedAt() != null && s.getCreatedAt().toLocalDate().isAfter(to)) {
                    continue;
                }

                long present = attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "PRESENT");
                long late = attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "LATE");
                long excused = attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "EXCUSED");
                long unexcused = attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "UNEXCUSED");
                long pending = attendanceRecordRepository.countBySessionIdAndStatus(s.getId(), "PENDING");
                long total = attendanceRecordRepository.countBySessionId(s.getId());

                String csName = (subj != null ? subj.getName() : "") + (cg != null ? " - " + cg.getCode() : "");

                results.add(AttendanceHistoryItemDto.builder()
                        .sessionId(s.getId())
                        .sessionNo(s.getSessionNo())
                        .title(s.getTitle())
                        .status(s.getStatus())
                        .sessionDate(s.getCreatedAt() != null ? s.getCreatedAt().toLocalDate() : null)
                        .openedAt(s.getOpenedAt())
                        .finalizedAt(s.getFinalizedAt())
                        .courseSectionId(cs.getId())
                        .courseSectionName(csName)
                        .subjectName(subj != null ? subj.getName() : null)
                        .className(cg != null ? cg.getCode() : null)
                        .facultyName(fac != null ? fac.getName() : null)
                        .totalStudents((int) total)
                        .presentCount((int) present)
                        .lateCount((int) late)
                        .absentCount((int) (excused + unexcused))
                        .pendingCount((int) pending)
                        .build());
            }
        }

        return results;
    }

    private List<CourseSection> getTeacherCourseSections(
            Long teacherId,
            Long facultyId,
            Long classId,
            Long subjectId
    ) {
        List<CourseSection> list = courseSectionRepository.findByTeacherIdOrderByCreatedAtDesc(teacherId);

        if (classId != null) {
            list = list.stream().filter(cs -> cs.getClassId().equals(classId)).toList();
        }
        if (subjectId != null) {
            list = list.stream().filter(cs -> cs.getSubjectId().equals(subjectId)).toList();
        }
        if (facultyId != null) {
            Map<Long, ClassGroup> classMap = classGroupRepository.findAll().stream().collect(Collectors.toMap(ClassGroup::getId, c -> c));
            list = list.stream().filter(cs -> {
                ClassGroup cg = classMap.get(cs.getClassId());
                return cg != null && facultyId.equals(cg.getFacultyId());
            }).toList();
        }

        return list;
    }
}
