package com.qrattend.attempt;

import com.qrattend.common.TimeUtil;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "attempt_answer", uniqueConstraints = {
        @UniqueConstraint(name = "uq_answer", columnNames = {"attempt_id", "question_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AttemptAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "attempt_id", nullable = false)
    private Long attemptId;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "selected_option_ids", length = 255)
    private String selectedOptionIds; // "id1,id2"

    @Column(name = "essay_text", columnDefinition = "MEDIUMTEXT")
    private String essayText;

    @Column(name = "is_correct")
    private Boolean isCorrect;

    @Column(name = "score", precision = 6, scale = 2)
    private BigDecimal score;

    @Column(name = "teacher_comment", length = 1000)
    private String teacherComment;

    @Column(name = "graded_by")
    private Long gradedBy;

    @Column(name = "graded_at")
    private LocalDateTime gradedAt;

    @Column(name = "answered_at", nullable = false)
    private LocalDateTime answeredAt;

    @Column(name = "client_seq", nullable = false)
    @Builder.Default
    private Long clientSeq = 0L;

    @PrePersist
    public void prePersist() {
        if (this.answeredAt == null) {
            this.answeredAt = TimeUtil.now();
        }
        if (this.clientSeq == null) {
            this.clientSeq = 0L;
        }
    }

    @PreUpdate
    public void preUpdate() {
        this.answeredAt = TimeUtil.now();
    }
}
