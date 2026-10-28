package com.qrattend.exam;

import com.qrattend.common.TimeUtil;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;

import java.math.BigDecimal;
import java.sql.Types;
import java.time.LocalDateTime;

@Entity
@Table(name = "exam", indexes = {
        @Index(name = "ix_exam_cs", columnList = "course_section_id"),
        @Index(name = "ix_exam_creator", columnList = "created_by, status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Exam {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "course_section_id", nullable = false)
    private Long courseSectionId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "type", nullable = false, length = 10)
    private String type; // MCQ | ESSAY

    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private String status = "DRAFT"; // DRAFT | PUBLISHED | RUNNING | ENDED | GRADING | FINALIZED

    @Column(name = "duration_minutes", nullable = false)
    private Integer durationMinutes;

    @Column(name = "max_score", nullable = false, precision = 5, scale = 2)
    @Builder.Default
    private BigDecimal maxScore = new BigDecimal("10.00");

    @Column(name = "open_at")
    private LocalDateTime openAt;

    @Column(name = "close_at")
    private LocalDateTime closeAt;

    @Column(name = "join_token", unique = true, length = 32)
    @JdbcTypeCode(Types.CHAR)
    private String joinToken;

    @Column(name = "join_code", length = 6)
    @JdbcTypeCode(Types.CHAR)
    private String joinCode;

    @Column(name = "allow_manual_code", nullable = false)
    @Builder.Default
    private Boolean allowManualCode = true;

    @Column(name = "room_label", length = 80)
    private String roomLabel;

    @Column(name = "shuffle_questions", nullable = false)
    @Builder.Default
    private Boolean shuffleQuestions = true;

    @Column(name = "shuffle_options", nullable = false)
    @Builder.Default
    private Boolean shuffleOptions = true;

    @Column(name = "answers_hidden", nullable = false)
    @Builder.Default
    private Boolean answersHidden = true;

    @Column(name = "show_score_immediately", nullable = false)
    @Builder.Default
    private Boolean showScoreImmediately = true;

    @Column(name = "results_released", nullable = false)
    @Builder.Default
    private Boolean resultsReleased = false;

    @Column(name = "require_fullscreen", nullable = false)
    @Builder.Default
    private Boolean requireFullscreen = true;

    @Column(name = "max_violations", nullable = false)
    @Builder.Default
    private Integer maxViolations = 3;

    @Column(name = "auto_submit_on_max", nullable = false)
    @Builder.Default
    private Boolean autoSubmitOnMax = false;

    @Column(name = "count_soft_events", nullable = false)
    @Builder.Default
    private Boolean countSoftEvents = false;

    @Column(name = "late_join_minutes", nullable = false)
    @Builder.Default
    private Integer lateJoinMinutes = 5;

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

    @Column(name = "face_recheck_count", nullable = false)
    @JdbcTypeCode(Types.TINYINT)
    @Builder.Default
    private Integer faceRecheckCount = 0;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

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
        LocalDateTime now = TimeUtil.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.status == null) this.status = "DRAFT";
        if (this.maxScore == null) this.maxScore = new BigDecimal("10.00");
        if (this.allowManualCode == null) this.allowManualCode = true;
        if (this.shuffleQuestions == null) this.shuffleQuestions = true;
        if (this.shuffleOptions == null) this.shuffleOptions = true;
        if (this.answersHidden == null) this.answersHidden = true;
        if (this.showScoreImmediately == null) this.showScoreImmediately = true;
        if (this.resultsReleased == null) this.resultsReleased = false;
        if (this.requireFullscreen == null) this.requireFullscreen = true;
        if (this.maxViolations == null) this.maxViolations = 3;
        if (this.autoSubmitOnMax == null) this.autoSubmitOnMax = false;
        if (this.countSoftEvents == null) this.countSoftEvents = false;
        if (this.lateJoinMinutes == null) this.lateJoinMinutes = 5;
        if (this.geoRequired == null) this.geoRequired = true;
        if (this.geoRadiusM == null) this.geoRadiusM = 20;
        if (this.geoMaxAccuracyM == null) this.geoMaxAccuracyM = this.geoRadiusM * 2;
        if (this.desktopPolicy == null || this.desktopPolicy.isBlank()) this.desktopPolicy = "PENDING";
        if (this.faceRecheckCount == null) this.faceRecheckCount = 0;
    }

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = TimeUtil.now();
    }
}
