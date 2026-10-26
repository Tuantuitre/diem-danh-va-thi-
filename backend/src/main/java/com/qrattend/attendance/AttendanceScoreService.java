package com.qrattend.attendance;

import com.qrattend.attendance.dto.PublicAttendanceDtos.AttendanceSummaryResponse;
import com.qrattend.attendance.dto.PublicAttendanceDtos.StudentAttendanceSummaryDto;
import com.qrattend.catalog.*;
import com.qrattend.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AttendanceScoreService {

    private final AttendanceSessionRepository attendanceSessionRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final StudentRepository studentRepository;
    private final BanOverrideRepository banOverrideRepository;
    private final AppProperties appProperties;

    @Transactional(readOnly = true)
    public AttendanceSummaryResponse calculateSummary(CourseSection cs) {
        // 1. Get finalized sessions only
        List<AttendanceSession> finalizedSessions = attendanceSessionRepository
                .findByCourseSectionIdAndStatusAndDeletedAtIsNull(cs.getId(), "FINALIZED");

        List<Long> finalizedSessionIds = finalizedSessions.stream()
                .map(AttendanceSession::getId)
                .toList();

        // 2. Load all records for finalized sessions
        List<AttendanceRecord> records = finalizedSessionIds.isEmpty()
                ? Collections.emptyList()
                : attendanceRecordRepository.findBySessionIdIn(finalizedSessionIds);

        // Group records by studentCode (case-insensitive)
        Map<String, List<AttendanceRecord>> recordsByStudentCode = new HashMap<>();
        for (AttendanceRecord r : records) {
            recordsByStudentCode.computeIfAbsent(r.getStudentCode().toUpperCase(), k -> new ArrayList<>()).add(r);
        }

        // 3. Load class roster
        List<Student> rosterStudents = studentRepository.findByClassId(cs.getClassId());
        Set<String> processedStudentCodes = new HashSet<>();
        List<StudentAttendanceSummaryDto> summaryList = new ArrayList<>();

        // 4. Load ban overrides
        Map<Long, BanOverride> banOverrideMap = new HashMap<>();
        banOverrideRepository.findByCourseSectionId(cs.getId())
                .forEach(b -> banOverrideMap.put(b.getStudentId(), b));

        // Penalty weights
        BigDecimal penaltyLate = BigDecimal.valueOf(appProperties.getAttendance().getPenalty().getLate());
        BigDecimal penaltyExcused = BigDecimal.valueOf(appProperties.getAttendance().getPenalty().getExcused());
        BigDecimal penaltyUnexcused = BigDecimal.valueOf(appProperties.getAttendance().getPenalty().getUnexcused());

        int totalSessions = cs.getTotalSessions();
        BigDecimal maxAbsentPercent = cs.getMaxAbsentPercent();
        int maxAllowedAbsences = BigDecimal.valueOf(totalSessions)
                .multiply(maxAbsentPercent)
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.FLOOR)
                .intValue();
        int warnAt = Math.max(1, maxAllowedAbsences);
        boolean countExcusedInBan = Boolean.TRUE.equals(cs.getCountExcusedInBan());
        BigDecimal baseScore = cs.getAttendanceBaseScore();

        // Calculate for each roster student
        for (Student student : rosterStudents) {
            String code = student.getStudentCode().toUpperCase();
            processedStudentCodes.add(code);

            List<AttendanceRecord> studentRecords = recordsByStudentCode.getOrDefault(code, Collections.emptyList());
            StudentAttendanceSummaryDto dto = computeStudentScore(
                    student.getId(),
                    student.getStudentCode(),
                    student.getFullName(),
                    false,
                    studentRecords,
                    baseScore,
                    penaltyLate,
                    penaltyExcused,
                    penaltyUnexcused,
                    countExcusedInBan,
                    warnAt,
                    maxAllowedAbsences,
                    banOverrideMap.get(student.getId())
            );
            summaryList.add(dto);
        }

        // Calculate for guests (students with records who are not in roster)
        for (Map.Entry<String, List<AttendanceRecord>> entry : recordsByStudentCode.entrySet()) {
            if (!processedStudentCodes.contains(entry.getKey())) {
                List<AttendanceRecord> guestRecords = entry.getValue();
                AttendanceRecord first = guestRecords.get(0);
                Long studentId = first.getStudentId();
                StudentAttendanceSummaryDto dto = computeStudentScore(
                        studentId,
                        first.getStudentCode(),
                        first.getFullName(),
                        true,
                        guestRecords,
                        baseScore,
                        penaltyLate,
                        penaltyExcused,
                        penaltyUnexcused,
                        countExcusedInBan,
                        warnAt,
                        maxAllowedAbsences,
                        studentId != null ? banOverrideMap.get(studentId) : null
                );
                summaryList.add(dto);
            }
        }

        summaryList.sort(Comparator.comparing(StudentAttendanceSummaryDto::getStudentCode));

        return AttendanceSummaryResponse.builder()
                .courseSectionId(cs.getId())
                .totalSessions(cs.getTotalSessions())
                .maxAbsentPercent(cs.getMaxAbsentPercent())
                .countExcusedInBan(cs.getCountExcusedInBan())
                .attendanceBaseScore(cs.getAttendanceBaseScore())
                .finalizedSessionCount(finalizedSessions.size())
                .students(summaryList)
                .build();
    }

    private StudentAttendanceSummaryDto computeStudentScore(
            Long studentId,
            String studentCode,
            String fullName,
            boolean isGuest,
            List<AttendanceRecord> records,
            BigDecimal baseScore,
            BigDecimal penaltyLate,
            BigDecimal penaltyExcused,
            BigDecimal penaltyUnexcused,
            boolean countExcusedInBan,
            int warnAt,
            int maxAllowedAbsences,
            BanOverride banOverride
    ) {
        int presentCount = 0;
        int lateCount = 0;
        int excusedCount = 0;
        int unexcusedCount = 0;

        for (AttendanceRecord r : records) {
            switch (r.getStatus()) {
                case "PRESENT" -> presentCount++;
                case "LATE" -> lateCount++;
                case "EXCUSED" -> excusedCount++;
                case "UNEXCUSED" -> unexcusedCount++;
            }
        }

        BigDecimal penaltyTotal = BigDecimal.ZERO
                .add(penaltyLate.multiply(BigDecimal.valueOf(lateCount)))
                .add(penaltyExcused.multiply(BigDecimal.valueOf(excusedCount)))
                .add(penaltyUnexcused.multiply(BigDecimal.valueOf(unexcusedCount)));

        BigDecimal attendanceScore = baseScore.subtract(penaltyTotal);
        if (attendanceScore.compareTo(BigDecimal.ZERO) < 0) {
            attendanceScore = BigDecimal.ZERO;
        }

        int countedAbsences = unexcusedCount + (countExcusedInBan ? excusedCount : 0);

        String warningLevel;
        boolean examBanned;

        if (countedAbsences < warnAt) {
            warningLevel = "GREEN";
            examBanned = false;
        } else if (countedAbsences <= maxAllowedAbsences) {
            warningLevel = "YELLOW";
            examBanned = false;
        } else {
            warningLevel = "RED";
            examBanned = true;
        }

        // Apply ban override if any
        String overrideReason = null;
        if (banOverride != null) {
            overrideReason = banOverride.getReason();
            examBanned = false;
        }

        return StudentAttendanceSummaryDto.builder()
                .studentId(studentId)
                .studentCode(studentCode)
                .fullName(fullName)
                .isGuest(isGuest)
                .presentCount(presentCount)
                .lateCount(lateCount)
                .excusedCount(excusedCount)
                .unexcusedCount(unexcusedCount)
                .penaltyTotal(penaltyTotal.setScale(2, RoundingMode.HALF_UP))
                .attendanceScore(attendanceScore.setScale(2, RoundingMode.HALF_UP))
                .warningLevel(warningLevel)
                .examBanned(examBanned)
                .banOverrideReason(overrideReason)
                .build();
    }

    /**
     * Checks if a student is banned from taking the exam in this course section.
     */
    @Transactional(readOnly = true)
    public boolean isStudentBanned(Long courseSectionId, String studentCode) {
        CourseSection cs = courseSectionRepository.findById(courseSectionId).orElse(null);
        if (cs == null) return false;

        AttendanceSummaryResponse summary = calculateSummary(cs);
        return summary.getStudents().stream()
                .filter(s -> s.getStudentCode().equalsIgnoreCase(studentCode))
                .findFirst()
                .map(StudentAttendanceSummaryDto::isExamBanned)
                .orElse(false);
    }
}
