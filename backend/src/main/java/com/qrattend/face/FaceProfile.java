package com.qrattend.face;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "face_profile")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FaceProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_code", length = 32, nullable = false, unique = true)
    private String studentCode;

    /**
     * Dữ liệu mẫu đặc trưng đã mã hoá AES-GCM.
     * TUYỆT ĐỐI KHÔNG bao giờ ánh xạ sang bất kỳ DTO / JSON / log / báo cáo nào.
     */
    @Column(name = "template_enc", nullable = false, length = 2500)
    private byte[] templateEnc;

    @Column(name = "ref_image_enc", length = 255)
    private String refImageEnc;

    @Column(name = "enrolled_at", nullable = false)
    private LocalDateTime enrolledAt;

    @Column(name = "enrolled_source", length = 32, nullable = false)
    @Builder.Default
    private String enrolledSource = "FIRST_ATTENDANCE"; // FIRST_ATTENDANCE | FIRST_EXAM

    @Column(name = "reset_by")
    private Long resetBy;

    @Column(name = "reset_at")
    private LocalDateTime resetAt;

    @PrePersist
    protected void onCreate() {
        if (enrolledAt == null) {
            enrolledAt = LocalDateTime.now();
        }
        if (enrolledSource == null) {
            enrolledSource = "FIRST_ATTENDANCE";
        }
    }
}
