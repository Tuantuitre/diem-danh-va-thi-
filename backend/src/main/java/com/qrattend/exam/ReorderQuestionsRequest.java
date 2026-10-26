package com.qrattend.exam;

import jakarta.validation.constraints.NotEmpty;
import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ReorderQuestionsRequest {

    @NotEmpty(message = "Danh sách ID câu hỏi không được để trống")
    private List<Long> questionIds;
}
