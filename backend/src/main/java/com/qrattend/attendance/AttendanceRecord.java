package com.qrattend.attendance;

import com.qrattend.common.TimeUtil;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.DynamicUpdate;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@DynamicUpdate
@Table(name = "attendance_record", uniqueConstraints = {
        @UniqueConstraint(name = "uq_ar", columnNames = {"session_id", "student_code"})
}, indexes = {
        @Index(name = "ix_ar_status", columnList = "session_id, status"),
        @Index(name = "ix_ar_student", columnList = "student_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AttendanceRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "student_id")
    private Long studentId;

    @Column(name = "student_code", nullable = false, length = 30)
    private String studentCode;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(name = "status", nullable = false, length = 20)
    private String status; // PRESENT | LATE | EXCUSED | UNEXCUSED | PENDING

    @Column(name = "source", nullable = false, length = 20)
    private String source; // QR | MANUAL | AUTO_ABSENT

    @Column(name = "checked_in_at")
    private LocalDateTime checkedInAt;

    @Column(name = "device_id", length = 64)
    private String deviceId;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(name = "user_agent", length = 255)
    private String userAgent;

    @Column(name = "device_class", length = 10)
    private String deviceClass; // phone | tablet | desktop | unknown

    @Column(name = "lat", precision = 9, scale = 6)
    private BigDecimal lat;

    @Column(name = "lng", precision = 9, scale = 6)
    private BigDecimal lng;

    @Column(name = "accuracy_m")
    private Integer accuracyM;

    @Column(name = "distance_m")
    private Integer distanceM;

    @Column(name = "flags", length = 160)
    private String flags; // DEVICE_DUP | DEVICE_CONFLICT | NEW_DEVICE | OUT_OF_RANGE_NEAR | OUT_OF_RANGE | NO_GPS | LOW_ACCURACY | NOT_IN_ROSTER

    @Column(name = "face_status", length = 16)
    private String faceStatus; // OK | ENROLLED | FACE_MISSING | FACE_FAILED | FACE_EXEMPT

    @Column(name = "face_score", precision = 5, scale = 4)
    private BigDecimal faceScore;

    @Column(name = "note", length = 255)
    private String note;

    @Column(name = "updated_by")
    private Long updatedBy;

    @Version
    @Column(name = "version", nullable = false)
    @Builder.Default
    private Long version = 0L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        if (studentCode != null) {
            studentCode = studentCode.trim().toUpperCase();
        }
        if (version == null) version = 0L;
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
