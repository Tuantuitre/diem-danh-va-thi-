package com.qrattend.dashboard;

import com.qrattend.dashboard.DashboardDtos.DashboardSummaryDto;
import com.qrattend.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping("/summary")
    public ResponseEntity<DashboardSummaryDto> getSummary(@AuthenticationPrincipal CurrentUser currentUser) {
        return ResponseEntity.ok(dashboardService.getDashboardSummary(currentUser.getId()));
    }

    @GetMapping
    public ResponseEntity<DashboardSummaryDto> getDashboard(@AuthenticationPrincipal CurrentUser currentUser) {
        return ResponseEntity.ok(dashboardService.getDashboardSummary(currentUser.getId()));
    }
}
