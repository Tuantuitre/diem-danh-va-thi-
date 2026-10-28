package com.qrattend.exam;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExamQrResponse {

    private String joinUrl;
    private String joinCode;
    private String joinToken;
    private Boolean allowManualCode;
    private String roomLabel;
    private String warning;
}
