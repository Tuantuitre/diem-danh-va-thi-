package com.qrattend.attempt;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "attempt_question", indexes = {
        @Index(name = "ix_aq_order", columnList = "attempt_id, order_no")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AttemptQuestion {

    @EmbeddedId
    private AttemptQuestionId id;

    @Column(name = "order_no", nullable = false)
    private Integer orderNo;

    @Column(name = "option_order", length = 255)
    private String optionOrder;
}
