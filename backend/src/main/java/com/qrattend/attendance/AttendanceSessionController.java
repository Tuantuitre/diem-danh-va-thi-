package com.qrattend.attendance;

import com.qrattend.attendance.dto.*;
import com.qrattend.attendance.dto.PublicAttendanceDtos.AttendanceSummaryResponse;
import com.qrattend.attendance.dto.PublicAttendanceDtos.SessionQrResponse;
import com.qrattend.catalog.CatalogFilterService;
import com.qrattend.catalog.CourseSection;
import com.qrattend.catalog.CourseSectionRepository;
import com.qrattend.catalog.dto.FilterOptionsDto;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class AttendanceSessionController {

    private final AttendanceSessionService attendanceSessionService;
    private final AttendanceScoreService attendanceScoreService;
    private final GeoStatsService geoStatsService;
    private final CourseSectionRepository courseSectionRepository;
    private final CatalogFilterService catalogFilterService;

    @GetMapping("/api/v1/attendance/sessions")
    public ResponseEntity<List<AttendanceSessionDto>> getSessions(
            @RequestParam(required = false) Long courseSectionId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) String term,
            @RequestParam(required = false) Integer cohort,
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) Integer sessionNo,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(attendanceSessionService.getSessions(
                courseSectionId, status, subjectId, term, cohort, classId, sessionNo, currentUser.getId()));
    }

    /** Lựa chọn còn hợp lệ của các ô lọc Môn học / Học kỳ / Khóa / Lớp / Buổi cho trang Điểm danh QR. */
    @GetMapping("/api/v1/attendance/sessions/filter-options")
    public ResponseEntity<FilterOptionsDto> getFilterOptions(
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) String term,
            @RequestParam(required = false) Integer cohort,
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) Integer sessionNo,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(catalogFilterService.attendanceSessionOptions(
                currentUser.getId(), subjectId, term, cohort, classId, sessionNo));
    }

    @PostMapping("/api/v1/attendance/sessions")
    public ResponseEntity<AttendanceSessionDto> createSession(
            @Valid @RequestBody CreateSessionRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(attendanceSessionService.createSession(request, currentUser.getId()));
    }

    @GetMapping("/api/v1/attendance/sessions/{id}")
    public ResponseEntity<AttendanceSessionDto> getSession(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(attendanceSessionService.getSession(id, currentUser.getId()));
    }

    @DeleteMapping("/api/v1/attendance/sessions/{id}")
    public ResponseEntity<Void> deleteSession(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        attendanceSessionService.deleteSession(id, currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/attendance/sessions/{id}/open")
    public ResponseEntity<AttendanceSessionDto> openSession(
            @PathVariable Long id,
            @RequestBody(required = false) OpenSessionRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(attendanceSessionService.openSession(id, request, currentUser.getId()));
    }

    @PutMapping("/api/v1/attendance/sessions/{id}/location")
    public ResponseEntity<AttendanceSessionDto> updateLocation(
            @PathVariable Long id,
            @Valid @RequestBody UpdateSessionLocationRequest.LocationPayload request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(attendanceSessionService.updateLocation(id, request, currentUser.getId()));
    }

    @GetMapping("/api/v1/attendance/sessions/{id}/geo-stats")
    public ResponseEntity<GeoStatsService.GeoStatsResponseDto> getSessionGeoStats(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(geoStatsService.getSessionGeoStats(id, currentUser.getId()));
    }

    @GetMapping("/api/v1/attendance/sessions/{id}/qr")
    public ResponseEntity<?> getQr(
            @PathVariable Long id,
            @RequestParam(defaultValue = "json") String format,
            @RequestParam(defaultValue = "400") int size,
            @AuthenticationPrincipal CurrentUser currentUser,
            jakarta.servlet.http.HttpServletRequest httpRequest
    ) {
        SessionQrResponse info = attendanceSessionService.getQrInfo(id, currentUser.getId(), httpRequest);
        if ("png".equalsIgnoreCase(format)) {
            byte[] imageBytes = attendanceSessionService.generateQrCodePng(info.getJoinUrl(), size, size);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.IMAGE_PNG_VALUE)
                    .body(imageBytes);
        }
        return ResponseEntity.ok(info);
    }

    @PostMapping("/api/v1/attendance/sessions/{id}/complete")
    public ResponseEntity<AttendanceSessionDto> completeSession(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(attendanceSessionService.completeSession(id, currentUser.getId()));
    }

    @PostMapping("/api/v1/attendance/sessions/{id}/reopen")
    public ResponseEntity<AttendanceSessionDto> reopenSession(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(attendanceSessionService.reopenSession(id, currentUser.getId()));
    }

    @PostMapping("/api/v1/attendance/sessions/{id}/finalize")
    public ResponseEntity<AttendanceSessionDto> finalizeSession(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(attendanceSessionService.finalizeSession(id, currentUser.getId()));
    }

    @PostMapping("/api/v1/attendance/sessions/{id}/unlock")
    public ResponseEntity<AttendanceSessionDto> unlockSession(
            @PathVariable Long id,
            @Valid @RequestBody UpdateSessionLocationRequest.UnlockPayload request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(attendanceSessionService.unlockSession(id, request.getReason(), currentUser.getId()));
    }

    // --- Records ---

    @GetMapping("/api/v1/attendance/sessions/{id}/records")
    public ResponseEntity<List<AttendanceRecordDto>> getRecords(
            @PathVariable Long id,
            @RequestParam(required = false) String status,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(attendanceSessionService.getRecords(id, status, currentUser.getId()));
    }

    @PostMapping("/api/v1/attendance/sessions/{id}/records")
    public ResponseEntity<AttendanceRecordDto> createRecord(
            @PathVariable Long id,
            @Valid @RequestBody CreateRecordRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(attendanceSessionService.createRecord(id, request, currentUser.getId()));
    }

    @PutMapping("/api/v1/attendance/records/{id}")
    public ResponseEntity<AttendanceRecordDto> updateRecord(
            @PathVariable Long id,
            @Valid @RequestBody UpdateRecordRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(attendanceSessionService.updateRecord(id, request, currentUser.getId()));
    }

    @DeleteMapping("/api/v1/attendance/records/{id}")
    public ResponseEntity<Void> deleteRecord(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        attendanceSessionService.deleteRecord(id, currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/attendance/sessions/{id}/records/batch-resolve")
    public ResponseEntity<List<AttendanceRecordDto>> batchResolvePending(
            @PathVariable Long id,
            @Valid @RequestBody UpdateSessionLocationRequest.BatchResolvePayload request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(attendanceSessionService.batchResolvePending(id, request, currentUser.getId()));
    }

    // --- Summary ---

    @GetMapping("/api/v1/course-sections/{id}/attendance-summary")
    public ResponseEntity<AttendanceSummaryResponse> getAttendanceSummary(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        CourseSection cs = courseSectionRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần có ID: " + id));

        if (!cs.getTeacherId().equals(currentUser.getId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền xem tổng hợp điểm danh của lớp học phần này");
        }

        return ResponseEntity.ok(attendanceScoreService.calculateSummary(cs));
    }
}
