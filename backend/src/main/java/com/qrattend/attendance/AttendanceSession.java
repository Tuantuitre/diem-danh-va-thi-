package com.qrattend.attendance;

import com.qrattend.common.TimeUtil;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "attendance_session", uniqueConstraints = {
        @UniqueConstraint(name = "uq_as_no", columnNames = {"course_section_id", "session_no"})
}, indexes = {
        @Index(name = "ix_as_code", columnList = "join_code, status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AttendanceSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "course_section_id", nullable = false)
    private Long courseSectionId;

    @Column(name = "session_no", nullable = false)
    private Integer sessionNo;

    @Column(name = "title", length = 150)
    private String title;

    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private String status = "DRAFT"; // DRAFT | OPEN | REVIEW | FINALIZED

    @Column(name = "qr_token", unique = true, length = 32)
    @org.hibernate.annotations.JdbcTypeCode(java.sql.Types.CHAR)
    private String qrToken;

    @Column(name = "join_code", length = 6)
    @org.hibernate.annotations.JdbcTypeCode(java.sql.Types.CHAR)
    private String joinCode;

    @Column(name = "qr_rotate_seconds", nullable = false)
    @Builder.Default
    private Integer qrRotateSeconds = 30;

    @Column(name = "allow_manual_code", nullable = false)
    @Builder.Default
    private Boolean allowManualCode = true;

    @Column(name = "room_label", length = 80)
    private String roomLabel;

    @Column(name = "late_after")
    private LocalDateTime lateAfter;

    @Column(name = "geo_required", nullable = false)
    @Builder.Default
    private Boolean geoRequired = true;

    @Column(name = "geo_lat", precision = 9, scale = 6)
    private BigDecimal geoLat;

    @Column(name = "geo_lng", precision = 9, scale = 6)
    private BigDecimal geoLng;

    @Column(name = "geo_radius_m", nullable = false)
    @Builder.Default
    private Integer geoRadiusM = 20;

    @Column(name = "geo_max_accuracy_m", nullable = false)
    @Builder.Default
    private Integer geoMaxAccuracyM = 40;

    @Column(name = "desktop_policy", nullable = false, length = 10)
    @Builder.Default
    private String desktopPolicy = "PENDING"; // PENDING | RELAXED | BLOCK

    @Column(name = "opened_at")
    private LocalDateTime openedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "finalized_at")
    private LocalDateTime finalizedAt;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        if (status == null) status = "DRAFT";
        if (qrRotateSeconds == null) qrRotateSeconds = 30;
        if (allowManualCode == null) allowManualCode = true;
        if (geoRequired == null) geoRequired = true;
        if (geoRadiusM == null) geoRadiusM = 20;
        if (geoMaxAccuracyM == null) geoMaxAccuracyM = geoRadiusM * 2;
        if (desktopPolicy == null || desktopPolicy.isBlank()) desktopPolicy = "PENDING";
        LocalDateTime now = TimeUtil.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = TimeUtil.now();
    }

    public Boolean getQrRotating() {
        return qrRotateSeconds != null && qrRotateSeconds > 0;
    }

    public void setQrRotating(Boolean qrRotating) {
        this.qrRotateSeconds = Boolean.TRUE.equals(qrRotating)
                ? (this.qrRotateSeconds != null && this.qrRotateSeconds > 0 ? this.qrRotateSeconds : 30)
                : 0;
    }

    public String getQrSecret() {
        return this.qrToken;
    }

    public void setQrSecret(String qrSecret) {
        if (this.qrToken == null && qrSecret != null) {
            this.qrToken = qrSecret.length() > 32 ? qrSecret.substring(0, 32) : qrSecret;
        }
    }

    public static class AttendanceSessionBuilder {
        public AttendanceSessionBuilder qrRotating(Boolean qrRotating) {
            this.qrRotateSeconds$value = Boolean.TRUE.equals(qrRotating) ? 30 : 0;
            this.qrRotateSeconds$set = true;
            return this;
        }
    }
}
