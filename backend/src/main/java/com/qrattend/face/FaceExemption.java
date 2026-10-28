package com.qrattend.face;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "face_exemption",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_face_exemption", columnNames = {"student_code", "course_section_id"})
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FaceExemption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_code", length = 32, nullable = false)
    private String studentCode;

    @Column(name = "course_section_id", nullable = false)
    private Long courseSectionId;

    @Column(name = "scope", length = 16, nullable = false)
    @Builder.Default
    private String scope = "SEMESTER"; // TODAY | SEMESTER

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "reason", length = 255, nullable = false)
    private String reason;

    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (scope == null) {
            scope = "SEMESTER";
        }
    }
}
