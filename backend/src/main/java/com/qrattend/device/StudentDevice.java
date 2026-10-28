package com.qrattend.device;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "student_device",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_student_device_code_dev", columnNames = {"student_code", "device_id"})
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudentDevice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_code", length = 32, nullable = false)
    private String studentCode;

    @Column(name = "device_id", length = 64, nullable = false)
    private String deviceId;

    @Column(name = "device_class", length = 16, nullable = false)
    @Builder.Default
    private String deviceClass = "unknown";

    @Column(name = "user_agent", length = 255)
    private String userAgent;

    @Column(name = "first_seen_at", nullable = false, updatable = false)
    private LocalDateTime firstSeenAt;

    @Column(name = "last_seen_at", nullable = false)
    private LocalDateTime lastSeenAt;

    @Column(name = "note", length = 255)
    private String note;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (firstSeenAt == null) firstSeenAt = now;
        if (lastSeenAt == null) lastSeenAt = now;
        if (deviceClass == null) deviceClass = "unknown";
    }
}
