package com.qrattend.export;

import com.qrattend.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class AttendanceExportController {

    private final AttendanceSessionExportService sessionExportService;
    private final AttendanceSummaryExportService summaryExportService;

    @GetMapping("/api/v1/attendance/sessions/{id}/export")
    public ResponseEntity<byte[]> exportSession(
            @PathVariable Long id,
            @RequestParam(defaultValue = "xlsx") String format,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        ExportFormat exportFormat = ExportFormat.fromString(format);
        AttendanceSessionExportService.ExportResult result = sessionExportService
                .exportSession(id, exportFormat, currentUser.getId());

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ExportUtil.buildContentDisposition(result.fileName()))
                .header(HttpHeaders.CONTENT_TYPE, result.format().getMediaType())
                .body(result.bytes());
    }

    @GetMapping("/api/v1/course-sections/{id}/export/attendance-summary")
    public ResponseEntity<byte[]> exportSummary(
            @PathVariable Long id,
            @RequestParam(defaultValue = "xlsx") String format,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        ExportFormat exportFormat = ExportFormat.fromString(format);
        AttendanceSummaryExportService.ExportResult result = summaryExportService
                .exportSummary(id, exportFormat, currentUser.getId());

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ExportUtil.buildContentDisposition(result.fileName()))
                .header(HttpHeaders.CONTENT_TYPE, result.format().getMediaType())
                .body(result.bytes());
    }
}
