package com.qrattend.exam;

import lombok.*;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExamPreviewDto {

    private Long id;
    private String title;
    private String description;
    private String type;
    private Integer durationMinutes;
    private BigDecimal maxScore;
    private Boolean requireFullscreen;
    private Integer questionCount;
    private List<QuestionDto> questions;
}
