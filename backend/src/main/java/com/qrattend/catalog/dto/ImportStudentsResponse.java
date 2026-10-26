package com.qrattend.catalog.dto;

import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ImportStudentsResponse {

    private int created;
    private int updated;
    @Builder.Default
    private List<ImportRowError> errors = new ArrayList<>();

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ImportRowError {
        private int row;
        private String message;
    }
}
