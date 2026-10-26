package com.qrattend.attempt;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "exam_message")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExamMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exam_id", nullable = false)
    private Long examId;

    @Column(name = "attempt_id")
    private Long attemptId;

    @Column(name = "sender_type", nullable = false, length = 10)
    private String senderType; // SYSTEM | TEACHER

    @Column(name = "sender_id")
    private Long senderId;

    @Column(name = "kind", nullable = false, length = 20)
    private String kind; // WARNING | INFO | FORCE_SUBMIT

    @Column(name = "message", nullable = false, length = 500)
    private String message;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "ack_at")
    private LocalDateTime ackAt;

    @PrePersist
    public void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
