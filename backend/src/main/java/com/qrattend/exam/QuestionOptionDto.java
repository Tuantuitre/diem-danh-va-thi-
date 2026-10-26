package com.qrattend.exam;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class QuestionOptionDto {

    private Long id;

    @NotBlank(message = "Nội dung đáp án không được để trống")
    private String content;

    private Boolean isCorrect;

    private Boolean pinLast;

    private Integer orderNo;

    public static QuestionOptionDto from(QuestionOption opt, boolean includeCorrect) {
        return QuestionOptionDto.builder()
                .id(opt.getId())
                .content(opt.getContent())
                .isCorrect(includeCorrect ? opt.getIsCorrect() : null)
                .pinLast(opt.getPinLast())
                .orderNo(opt.getOrderNo())
                .build();
    }
}
