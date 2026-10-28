package com.qrattend.face;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "face_check")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FaceCheck {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "kind", length = 16, nullable = false)
    private String kind; // ATTENDANCE | EXAM | EXAM_RECHECK

    @Column(name = "ref_id", nullable = false)
    private Long refId; // attendance_record.id hoặc exam_attempt.id

    @Column(name = "student_code", length = 32, nullable = false)
    private String studentCode;

    @Column(name = "status", length = 16, nullable = false)
    private String status; // ENROLLED | VERIFIED | MISMATCH | MISSING | EXEMPT

    /**
     * Chỉ dùng nội bộ để đối chiếu ngưỡng; KHÔNG xuất ra bất kỳ DTO / API / báo cáo nào.
     */
    @Column(name = "score", precision = 5, scale = 4)
    private BigDecimal score;

    @Column(name = "reason", length = 64)
    private String reason; // NO_FACE | MULTI_FACE | LOW_QUALITY | NO_CAMERA | TIMEOUT | BELOW_THRESHOLD

    @Column(name = "override_by")
    private Long overrideBy;

    @Column(name = "override_action", length = 16)
    private String overrideAction; // ACCEPT | REJECT

    @Column(name = "override_note", length = 255)
    private String overrideNote;

    @Column(name = "checked_at", nullable = false)
    private LocalDateTime checkedAt;

    @PrePersist
    protected void onCreate() {
        if (checkedAt == null) {
            checkedAt = LocalDateTime.now();
        }
    }
}
