package com.qrattend.catalog;

import com.qrattend.common.TimeUtil;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "student")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Student {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_code", nullable = false, unique = true, length = 30)
    private String studentCode;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(name = "email", length = 100)
    private String email;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "cohort")
    private Short cohort;

    public Integer getCohort() {
        return cohort == null ? null : cohort.intValue();
    }

    public void setCohort(Integer cohort) {
        this.cohort = cohort == null ? null : cohort.shortValue();
    }

    public void setCohort(Short cohort) {
        this.cohort = cohort;
    }

    public static class StudentBuilder {
        public StudentBuilder cohort(Integer cohort) {
            this.cohort = cohort == null ? null : cohort.shortValue();
            return this;
        }

        public StudentBuilder cohort(Short cohort) {
            this.cohort = cohort;
            return this;
        }
    }

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        if (studentCode != null) {
            studentCode = studentCode.trim().toUpperCase();
        }
        LocalDateTime now = TimeUtil.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    public void preUpdate() {
        if (studentCode != null) {
            studentCode = studentCode.trim().toUpperCase();
        }
        this.updatedAt = TimeUtil.now();
    }
}
