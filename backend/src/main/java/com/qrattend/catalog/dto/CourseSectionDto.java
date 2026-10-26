package com.qrattend.catalog.dto;

import com.qrattend.catalog.ClassGroup;
import com.qrattend.catalog.CourseSection;
import com.qrattend.catalog.Subject;
import com.qrattend.user.User;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseSectionDto {
    private Long id;
    private Long subjectId;
    private String subjectCode;
    private String subjectName;
    private Integer credits;
    private Long classId;
    private String classCode;
    private String className;
    private Long teacherId;
    private String teacherName;
    private String term;
    private Integer totalSessions;
    private BigDecimal maxAbsentPercent;
    private Boolean countExcusedInBan;
    private BigDecimal attendanceBaseScore;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static CourseSectionDto from(CourseSection cs, Subject subject, ClassGroup cg, User teacher) {
        return CourseSectionDto.builder()
                .id(cs.getId())
                .subjectId(cs.getSubjectId())
                .subjectCode(subject != null ? subject.getCode() : null)
                .subjectName(subject != null ? subject.getName() : null)
                .credits(subject != null ? subject.getCredits() : null)
                .classId(cs.getClassId())
                .classCode(cg != null ? cg.getCode() : null)
                .className(cg != null ? cg.getName() : null)
                .teacherId(cs.getTeacherId())
                .teacherName(teacher != null ? teacher.getFullName() : null)
                .term(cs.getTerm())
                .totalSessions(cs.getTotalSessions())
                .maxAbsentPercent(cs.getMaxAbsentPercent())
                .countExcusedInBan(cs.getCountExcusedInBan())
                .attendanceBaseScore(cs.getAttendanceBaseScore())
                .createdAt(cs.getCreatedAt())
                .updatedAt(cs.getUpdatedAt())
                .build();
    }
}
