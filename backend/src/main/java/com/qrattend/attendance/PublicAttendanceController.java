package com.qrattend.attendance;

import com.qrattend.attendance.dto.PublicAttendanceDtos.CheckInRequest;
import com.qrattend.attendance.dto.PublicAttendanceDtos.CheckInResponse;
import com.qrattend.attendance.dto.PublicAttendanceDtos.PublicSessionInfoResponse;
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

    @GetMapping("/{qrToken}")
    public ResponseEntity<PublicSessionInfoResponse> getPublicSessionInfo(@PathVariable String qrToken) {
        return ResponseEntity.ok(checkInService.getPublicSessionInfo(qrToken));
    }

    @PostMapping("/{qrToken}/check-in")
    public ResponseEntity<CheckInResponse> checkIn(
            @PathVariable String qrToken,
            @Valid @RequestBody CheckInRequest request,
            HttpServletRequest httpRequest
    ) {
        String ip = httpRequest.getRemoteAddr();
        String userAgent = httpRequest.getHeader("User-Agent");
        return ResponseEntity.ok(checkInService.checkIn(qrToken, request, ip, userAgent));
    }
}
