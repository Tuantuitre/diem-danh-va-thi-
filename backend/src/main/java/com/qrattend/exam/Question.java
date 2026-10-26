package com.qrattend.exam;

import com.qrattend.common.TimeUtil;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "question", indexes = {
        @Index(name = "ix_q_exam", columnList = "exam_id, order_no")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exam_id", nullable = false)
    private Long examId;

    @Column(name = "kind", nullable = false, length = 10)
    private String kind; // SINGLE | MULTIPLE | ESSAY

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "points", nullable = false, precision = 6, scale = 2)
    @Builder.Default
    private BigDecimal points = new BigDecimal("1.00");

    @Column(name = "order_no", nullable = false)
    private Integer orderNo;

    @Column(name = "reference_answer", columnDefinition = "TEXT")
    private String referenceAnswer;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        LocalDateTime now = TimeUtil.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.points == null) this.points = new BigDecimal("1.00");
    }

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = TimeUtil.now();
    }
}
