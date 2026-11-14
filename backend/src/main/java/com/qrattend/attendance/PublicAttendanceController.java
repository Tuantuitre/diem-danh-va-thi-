package com.qrattend.attendance;

import com.qrattend.attendance.dto.AttendanceRecordDto;
import com.qrattend.attendance.dto.PublicAttendanceDtos.CheckInRequest;
import com.qrattend.attendance.dto.PublicAttendanceDtos.CheckInResponse;
import com.qrattend.attendance.dto.PublicAttendanceDtos.PublicSessionInfoResponse;
import com.qrattend.device.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/public/attendance")
@RequiredArgsConstructor
public class PublicAttendanceController {

    private final AttendanceCheckInService checkInService;
    private final ClientIpResolver clientIpResolver;

    @GetMapping("/{qrToken}")
    public ResponseEntity<PublicSessionInfoResponse> getPublicSessionInfo(
            @PathVariable String qrToken,
            @RequestParam(name = "t", required = false) String checkInTicket
    ) {
        return ResponseEntity.ok(checkInService.getPublicSessionInfo(qrToken, checkInTicket));
    }

    @GetMapping("/{qrToken}/record")
    public ResponseEntity<AttendanceRecordDto> getStudentRecord(
            @PathVariable String qrToken,
            @RequestParam String studentCode
    ) {
        return checkInService.checkStudentRecord(qrToken, studentCode)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/{qrToken}/check-in")
    public ResponseEntity<CheckInResponse> checkIn(
            @PathVariable String qrToken,
            @Valid @RequestBody CheckInRequest request,
            HttpServletRequest httpRequest
    ) {
        String ip = clientIpResolver.resolve(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        return ResponseEntity.ok(checkInService.checkIn(qrToken, request, ip, userAgent));
    }
}
