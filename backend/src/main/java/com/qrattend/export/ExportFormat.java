package com.qrattend.export;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;

@Getter
@RequiredArgsConstructor
public enum ExportFormat {
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    PDF("pdf", MediaType.APPLICATION_PDF_VALUE);

    private final String extension;
    private final String mediaType;

    public static ExportFormat fromString(String val) {
        if (val == null || val.isBlank()) return XLSX;
        String clean = val.trim().toUpperCase();
        try {
            return ExportFormat.valueOf(clean);
        } catch (IllegalArgumentException e) {
            return XLSX;
        }
    }
}
