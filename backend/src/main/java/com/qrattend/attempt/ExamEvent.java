package com.qrattend.attempt;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "exam_event")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExamEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exam_id", nullable = false)
    private Long examId;

    @Column(name = "attempt_id", nullable = false)
    private Long attemptId;

    @Column(name = "type", nullable = false, length = 30)
    private String type;

    @Column(name = "severity", nullable = false, length = 10)
    private String severity; // INFO | WARN | CRITICAL

    @Column(name = "counted", nullable = false)
    private Boolean counted;

    @Column(name = "meta", columnDefinition = "TEXT")
    private String meta;

    @Column(name = "client_ts")
    private LocalDateTime clientTs;

    @Column(name = "server_ts", nullable = false)
    private LocalDateTime serverTs;

    @PrePersist
    public void prePersist() {
        if (serverTs == null) {
            serverTs = LocalDateTime.now();
        }
        if (counted == null) {
            counted = false;
        }
    }
}
