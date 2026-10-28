package com.qrattend.attempt;

import com.qrattend.common.TimeUtil;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;

import java.math.BigDecimal;
import java.sql.Types;
import java.time.LocalDateTime;

@Entity
@DynamicUpdate
@Table(name = "exam_attempt", uniqueConstraints = {
        @UniqueConstraint(name = "uq_attempt", columnNames = {"exam_id", "student_code"})
}, indexes = {
        @Index(name = "ix_attempt_exam", columnList = "exam_id, status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExamAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exam_id", nullable = false)
    private Long examId;

    @Column(name = "student_id")
    private Long studentId;

    @Column(name = "student_code", nullable = false, length = 30)
    private String studentCode;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private String status = "JOINED"; // JOINED | IN_PROGRESS | SUBMITTED | HOLD | DENIED

    @Column(name = "submit_reason", length = 20)
    private String submitReason; // MANUAL | TIME_UP | FORCED_BY_TEACHER | VIOLATION_LIMIT | EXAM_ENDED

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    @JdbcTypeCode(Types.CHAR)
    private String tokenHash;

    @Column(name = "lookup_code", length = 8)
    @JdbcTypeCode(Types.CHAR)
    private String lookupCode;

    @Column(name = "device_id", length = 64)
    private String deviceId;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(name = "user_agent", length = 255)
    private String userAgent;

    @Column(name = "device_class", length = 10)
    private String deviceClass;

    @Column(name = "first_join_ip", length = 45)
    private String firstJoinIp;

    @Column(name = "first_join_ua", length = 255)
    private String firstJoinUa;

    @Column(name = "device_changed", nullable = false)
    @Builder.Default
    private Boolean deviceChanged = false;

    @Column(name = "lat", precision = 9, scale = 6)
    private BigDecimal lat;

    @Column(name = "lng", precision = 9, scale = 6)
    private BigDecimal lng;

    @Column(name = "accuracy_m")
    private Integer accuracyM;

    @Column(name = "distance_m")
    private Integer distanceM;

    @Column(name = "geo_flag", length = 20)
    private String geoFlag; // OK | NO_GPS | LOW_ACCURACY | OUT_OF_RANGE_NEAR | OUT_OF_RANGE

    @Column(name = "geo_override", nullable = false)
    @Builder.Default
    private Boolean geoOverride = false;

    @Column(name = "face_status", length = 16)
    private String faceStatus; // OK | ENROLLED | FACE_MISSING | FACE_FAILED | FACE_EXEMPT

    @Column(name = "face_score", precision = 5, scale = 4)
    private BigDecimal faceScore;

    @Column(name = "shuffle_seed")
    private Long shuffleSeed;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private LocalDateTime joinedAt;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "extra_minutes", nullable = false)
    @Builder.Default
    private Integer extraMinutes = 0;

    @Column(name = "answered_count", nullable = false)
    @Builder.Default
    private Integer answeredCount = 0;

    @Column(name = "violation_count", nullable = false)
    @Builder.Default
    private Integer violationCount = 0;

    @Column(name = "online", nullable = false)
    @Builder.Default
    private Boolean online = false;

    @Column(name = "last_heartbeat_at")
    private LocalDateTime lastHeartbeatAt;

    @Column(name = "mcq_score", precision = 7, scale = 2)
    private BigDecimal mcqScore;

    @Column(name = "essay_score", precision = 7, scale = 2)
    private BigDecimal essayScore;

    @Column(name = "total_score", precision = 7, scale = 2)
    private BigDecimal totalScore;

    @Column(name = "grading_status", nullable = false, length = 20)
    @Builder.Default
    private String gradingStatus = "NONE"; // NONE | PENDING | GRADED | FINAL

    @Version
    @Column(name = "version", nullable = false)
    @Builder.Default
    private Long version = 0L;

    @PrePersist
    public void prePersist() {
        if (this.joinedAt == null) {
            this.joinedAt = TimeUtil.now();
        }
        if (this.deviceChanged == null) this.deviceChanged = false;
        if (this.status == null) this.status = "JOINED";
        if (this.geoOverride == null) this.geoOverride = false;
        if (this.extraMinutes == null) this.extraMinutes = 0;
        if (this.answeredCount == null) this.answeredCount = 0;
        if (this.violationCount == null) this.violationCount = 0;
        if (this.online == null) this.online = false;
        if (this.gradingStatus == null) this.gradingStatus = "NONE";
        if (this.version == null) this.version = 0L;
    }
}
