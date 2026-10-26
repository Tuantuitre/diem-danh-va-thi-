package com.qrattend.exam;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class QuestionDto {

    private Long id;

    @NotBlank(message = "Loại câu hỏi không được để trống (SINGLE, MULTIPLE, ESSAY)")
    private String kind;

    @NotBlank(message = "Nội dung câu hỏi không được để trống")
    private String content;

    private BigDecimal points;

    private Integer orderNo;

    private String referenceAnswer;

    @Valid
    @Builder.Default
    private List<QuestionOptionDto> options = new ArrayList<>();

    public static QuestionDto from(Question q, List<QuestionOption> options, boolean includeAnswers) {
        List<QuestionOptionDto> optionDtos = new ArrayList<>();
        if (options != null) {
            for (QuestionOption opt : options) {
                optionDtos.add(QuestionOptionDto.from(opt, includeAnswers));
            }
        }
        return QuestionDto.builder()
                .id(q.getId())
                .kind(q.getKind())
                .content(q.getContent())
                .points(q.getPoints())
                .orderNo(q.getOrderNo())
                .referenceAnswer(includeAnswers ? q.getReferenceAnswer() : null)
                .options(optionDtos)
                .build();
    }
}
