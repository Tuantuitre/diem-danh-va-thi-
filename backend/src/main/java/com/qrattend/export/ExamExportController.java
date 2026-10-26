package com.qrattend.export;

import com.qrattend.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/exams")
public class ExamExportController {

    private final ExamReportExportService examReportExportService;

    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> exportExamResults(
            @PathVariable Long id,
            @RequestParam(defaultValue = "xlsx") String format,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        ExportFormat exportFormat = ExportFormat.fromString(format);
        ExamReportExportService.ExportResult result = examReportExportService.exportExamResults(id, exportFormat, currentUser.getId());

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ExportUtil.buildContentDisposition(result.fileName()))
                .header(HttpHeaders.CONTENT_TYPE, result.format().getMediaType())
                .body(result.bytes());
    }

    @GetMapping("/{id}/attempts/{aid}/export")
    public ResponseEntity<byte[]> exportAttemptDetail(
            @PathVariable Long id,
            @PathVariable Long aid,
            @RequestParam(defaultValue = "xlsx") String format,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        ExportFormat exportFormat = ExportFormat.fromString(format);
        ExamReportExportService.ExportResult result = examReportExportService.exportAttemptDetail(id, aid, exportFormat, currentUser.getId());

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ExportUtil.buildContentDisposition(result.fileName()))
                .header(HttpHeaders.CONTENT_TYPE, result.format().getMediaType())
                .body(result.bytes());
    }
}
