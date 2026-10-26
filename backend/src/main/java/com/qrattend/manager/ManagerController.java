package com.qrattend.manager;

import com.qrattend.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/manager")
@RequiredArgsConstructor
public class ManagerController {

    private final ManagerService managerService;

    @GetMapping("/dashboard")
    public ManagerDto.DashboardStats getDashboard(@AuthenticationPrincipal CurrentUser currentUser) {
        return managerService.getDashboard(currentUser.getId());
    }

    @GetMapping("/classes")
    public List<ManagerDto.ClassItem> getClasses(@AuthenticationPrincipal CurrentUser currentUser) {
        return managerService.getClasses(currentUser.getId());
    }

    @GetMapping("/classes/{id}/students")
    public List<ManagerDto.StudentItem> getClassStudents(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return managerService.getClassStudents(id, currentUser.getId());
    }

    @GetMapping("/attendance-summary")
    public List<ManagerDto.AttendanceOverviewItem> getAttendanceOverview(
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) Long courseSectionId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return managerService.getAttendanceOverview(currentUser.getId(), classId, courseSectionId);
    }

    @GetMapping("/ban-list")
    public List<ManagerDto.BanStudentItem> getBanList(
            @RequestParam(required = false) Long courseSectionId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return managerService.getBanList(currentUser.getId(), courseSectionId);
    }

    @GetMapping("/exam-results")
    public List<ManagerDto.ExamResultItem> getExamResults(
            @RequestParam(required = false) Long courseSectionId,
            @RequestParam(required = false) Long examId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return managerService.getExamResults(currentUser.getId(), courseSectionId, examId);
    }

    @GetMapping("/charts/attendance-rate")
    public List<ManagerDto.ChartPieSlice> getAttendanceRateChart(@AuthenticationPrincipal CurrentUser currentUser) {
        return managerService.getAttendanceRateChart(currentUser.getId());
    }

    @GetMapping("/charts/ban-distribution")
    public List<ManagerDto.ChartPieSlice> getBanDistributionChart(@AuthenticationPrincipal CurrentUser currentUser) {
        return managerService.getBanDistributionChart(currentUser.getId());
    }

    @GetMapping("/charts/grade-distribution")
    public ManagerDto.ChartBarData getGradeDistributionChart(
            @RequestParam(required = false) Long examId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return managerService.getGradeDistributionChart(currentUser.getId(), examId);
    }
}
