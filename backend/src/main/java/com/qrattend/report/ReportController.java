package com.qrattend.report;

import com.qrattend.export.ExportFormat;
import com.qrattend.export.ExportUtil;
import com.qrattend.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/attendance-summary")
    public ReportDto.AttendanceBanSummary getAttendanceSummary(
            @RequestParam Long courseSectionId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return reportService.getAttendanceSummary(courseSectionId, currentUser.getId());
    }

    @GetMapping("/exam-results")
    public ReportDto.ExamGradeSummary getExamResults(
            @RequestParam Long courseSectionId,
            @RequestParam(required = false) Long examId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return reportService.getExamResults(courseSectionId, examId, currentUser.getId());
    }

    @GetMapping("/class-average")
    public ReportDto.ClassAverageSummary getClassAverage(
            @RequestParam Long courseSectionId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return reportService.getClassAverage(courseSectionId, currentUser.getId());
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportReport(
            @RequestParam String type,
            @RequestParam(defaultValue = "xlsx") String format,
            @RequestParam Long courseSectionId,
            @RequestParam(required = false) Long examId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        ExportFormat exportFormat = ExportFormat.fromString(format);
        ReportService.ExportResult result;

        if ("exam-results".equalsIgnoreCase(type) || "grade-distribution".equalsIgnoreCase(type)) {
            result = reportService.exportGradeDistribution(courseSectionId, examId, exportFormat, currentUser.getId());
        } else {
            result = reportService.exportBanList(courseSectionId, exportFormat, currentUser.getId());
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ExportUtil.buildContentDisposition(result.fileName()))
                .header(HttpHeaders.CONTENT_TYPE, result.format().getMediaType())
                .body(result.bytes());
    }
}
