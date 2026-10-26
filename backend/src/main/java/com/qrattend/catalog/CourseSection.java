package com.qrattend.catalog;

import com.qrattend.common.TimeUtil;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "course_section", uniqueConstraints = {
        @UniqueConstraint(name = "uq_cs", columnNames = {"subject_id", "class_id", "teacher_id", "term"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseSection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "subject_id", nullable = false)
    private Long subjectId;

    @Column(name = "class_id", nullable = false)
    private Long classId;

    @Column(name = "teacher_id", nullable = false)
    private Long teacherId;

    @Column(name = "term", nullable = false, length = 20)
    private String term;

    @Column(name = "total_sessions", nullable = false)
    private Integer totalSessions;

    @Column(name = "max_absent_percent", nullable = false, precision = 5, scale = 2)
    @Builder.Default
    private BigDecimal maxAbsentPercent = new BigDecimal("20.00");

    @Column(name = "count_excused_in_ban", nullable = false)
    @Builder.Default
    private Boolean countExcusedInBan = false;

    @Column(name = "attendance_base_score", nullable = false, precision = 4, scale = 2)
    @Builder.Default
    private BigDecimal attendanceBaseScore = new BigDecimal("10.00");

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        if (maxAbsentPercent == null) {
            maxAbsentPercent = new BigDecimal("20.00");
        }
        if (countExcusedInBan == null) {
            countExcusedInBan = false;
        }
        if (attendanceBaseScore == null) {
            attendanceBaseScore = new BigDecimal("10.00");
        }
        LocalDateTime now = TimeUtil.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = TimeUtil.now();
    }
}
