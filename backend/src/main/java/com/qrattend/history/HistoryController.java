package com.qrattend.history;

import com.qrattend.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequiredArgsConstructor
public class HistoryController {

    private final HistoryService historyService;

    @GetMapping("/api/v1/exams/history")
    public ResponseEntity<?> getExamHistory(
            @RequestParam(required = false) Long facultyId,
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "tree") String view,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        if ("flat".equalsIgnoreCase(view)) {
            return ResponseEntity.ok(historyService.getExamHistoryFlat(
                    currentUser.getId(), facultyId, classId, subjectId, from, to, q
            ));
        }
        return ResponseEntity.ok(historyService.getExamHistoryTree(
                currentUser.getId(), facultyId, classId, subjectId, from, to, q
        ));
    }

    @GetMapping("/api/v1/attendance/history")
    public ResponseEntity<?> getAttendanceHistory(
            @RequestParam(required = false) Long facultyId,
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "tree") String view,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        if ("flat".equalsIgnoreCase(view)) {
            return ResponseEntity.ok(historyService.getAttendanceHistoryFlat(
                    currentUser.getId(), facultyId, classId, subjectId, from, to, q
            ));
        }
        return ResponseEntity.ok(historyService.getAttendanceHistoryTree(
                currentUser.getId(), facultyId, classId, subjectId, from, to, q
        ));
    }
}
