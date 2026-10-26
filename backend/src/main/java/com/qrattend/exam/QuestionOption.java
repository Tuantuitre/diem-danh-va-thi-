package com.qrattend.exam;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "question_option", indexes = {
        @Index(name = "ix_opt_q", columnList = "question_id, order_no")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuestionOption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "is_correct", nullable = false)
    @Builder.Default
    private Boolean isCorrect = false;

    @Column(name = "pin_last", nullable = false)
    @Builder.Default
    private Boolean pinLast = false;

    @Column(name = "order_no", nullable = false)
    private Integer orderNo;

    @PrePersist
    public void prePersist() {
        if (this.isCorrect == null) this.isCorrect = false;
        if (this.pinLast == null) this.pinLast = false;
    }
}
