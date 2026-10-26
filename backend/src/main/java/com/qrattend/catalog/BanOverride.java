package com.qrattend.catalog;

import com.qrattend.common.TimeUtil;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "ban_override", uniqueConstraints = {
        @UniqueConstraint(name = "uq_ban_override", columnNames = {"course_section_id", "student_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BanOverride {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "course_section_id", nullable = false)
    private Long courseSectionId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "reason", nullable = false, length = 255)
    private String reason;

    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        this.createdAt = TimeUtil.now();
    }
}
