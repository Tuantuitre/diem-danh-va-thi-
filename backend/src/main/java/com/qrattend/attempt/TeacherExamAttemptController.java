package com.qrattend.attempt;

import com.qrattend.exam.Exam;
import com.qrattend.exam.ExamRepository;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.attempt.dto.AttemptDtos.ExtendExamRequest;
import com.qrattend.attempt.dto.AttemptDtos.LobbyStudentDto;
import com.qrattend.exam.ExamDto;
import com.qrattend.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/exams")
@RequiredArgsConstructor
public class TeacherExamAttemptController {

    private final ExamAttemptService examAttemptService;
    private final ExamMonitoringService examMonitoringService;
    private final ExamGradingService examGradingService;
    private final ExamRepository examRepository;

    @PostMapping("/{id}/start")
    public ResponseEntity<ExamDto> startExam(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ExamDto.from(examAttemptService.startExam(id, currentUser.getId())));
    }

    @PostMapping("/{id}/end")
    public ResponseEntity<ExamDto> endExam(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ExamDto.from(examAttemptService.endExam(id, currentUser.getId())));
    }

    @PostMapping("/{id}/extend")
    public ResponseEntity<Void> extendExam(
            @PathVariable Long id,
            @RequestBody ExtendExamRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        int minutes = request.getMinutes() != null ? request.getMinutes() : 5;
        examAttemptService.extendExam(id, minutes, currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/lobby")
    public ResponseEntity<List<LobbyStudentDto>> getLobby(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examAttemptService.getLobby(id, currentUser.getId()));
    }

    @PostMapping("/{id}/attempts/{aid}/allow-entry")
    public ResponseEntity<LobbyStudentDto> allowEntry(
            @PathVariable Long id,
            @PathVariable Long aid,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examAttemptService.allowEntry(id, aid, currentUser.getId()));
    }

    @PostMapping({"/{id}/monitor/hold/approve-all", "/{id}/attempts/allow-entry-all"})
    public ResponseEntity<List<LobbyStudentDto>> allowAllHoldEntries(
            @PathVariable Long id,
            @RequestBody(required = false) java.util.Map<String, String> body,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        String reason = body != null ? body.get("reason") : null;
        return ResponseEntity.ok(examAttemptService.allowAllHoldEntries(id, reason, currentUser.getId()));
    }

    @PostMapping("/{id}/attempts/{aid}/deny-entry")
    public ResponseEntity<LobbyStudentDto> denyEntry(
            @PathVariable Long id,
            @PathVariable Long aid,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examAttemptService.denyEntry(id, aid, currentUser.getId()));
    }

    @GetMapping("/{id}/monitor")
    public ResponseEntity<com.qrattend.attempt.dto.AttemptDtos.ExamMonitoringSnapshotDto> getMonitoringSnapshot(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examMonitoringService.getMonitoringSnapshot(id, currentUser.getId()));
    }

    @GetMapping("/{id}/attempts/{aid}/events")
    public ResponseEntity<List<com.qrattend.attempt.dto.AttemptDtos.ExamEventResponseDto>> getAttemptEvents(
            @PathVariable Long id,
            @PathVariable Long aid,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examMonitoringService.getAttemptEvents(id, aid, currentUser.getId()));
    }

    @PostMapping("/{id}/attempts/{aid}/warn")
    public ResponseEntity<Void> warnStudent(
            @PathVariable Long id,
            @PathVariable Long aid,
            @RequestBody com.qrattend.attempt.dto.AttemptDtos.TeacherWarnRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        examMonitoringService.warnStudent(id, aid, request.getMessage(), currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/attempts/{aid}/force-submit")
    public ResponseEntity<Void> forceSubmitStudent(
            @PathVariable Long id,
            @PathVariable Long aid,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        examMonitoringService.forceSubmitStudent(id, aid, currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/force-submit-all")
    public ResponseEntity<Void> forceSubmitAll(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        examMonitoringService.forceSubmitAll(id, currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/attempts/{aid}/extend")
    public ResponseEntity<Void> extendStudent(
            @PathVariable Long id,
            @PathVariable Long aid,
            @RequestBody ExtendExamRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        int minutes = request.getMinutes() != null ? request.getMinutes() : 5;
        examMonitoringService.extendStudent(id, aid, minutes, currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/attempts/{aid}/reset")
    public ResponseEntity<Void> resetAttempt(
            @PathVariable Long id,
            @PathVariable Long aid,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        examMonitoringService.resetAttempt(id, aid, currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping({"/{id}/attempts/{aid}/approve-device-unlock", "/{id}/attempts/{aid}/approve-device-reset"})
    public ResponseEntity<LobbyStudentDto> approveDeviceUnlock(
            @PathVariable Long id,
            @PathVariable Long aid,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examAttemptService.approveDeviceUnlock(id, aid, currentUser.getId()));
    }

    // --- Grading & Finalize ---

    @GetMapping("/{id}/grading")
    public ResponseEntity<com.qrattend.exam.dto.ExamGradingDtos.ExamGradingOverviewDto> getGradingOverview(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examGradingService.getGradingOverview(id, currentUser.getId()));
    }

    @GetMapping("/{id}/attempts/{aid}")
    public ResponseEntity<com.qrattend.exam.dto.ExamGradingDtos.AttemptGradingDetailDto> getAttemptDetail(
            @PathVariable Long id,
            @PathVariable Long aid,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examGradingService.getAttemptDetail(id, aid, currentUser.getId()));
    }

    @PutMapping("/{id}/attempts/{aid}/answers/{qid}/grade")
    public ResponseEntity<com.qrattend.exam.dto.ExamGradingDtos.AttemptGradingDetailDto> gradeAnswer(
            @PathVariable Long id,
            @PathVariable Long aid,
            @PathVariable Long qid,
            @jakarta.validation.Valid @RequestBody com.qrattend.exam.dto.ExamGradingDtos.GradeAnswerRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examGradingService.gradeAnswer(id, aid, qid, request, currentUser.getId()));
    }

    @PutMapping("/{id}/attempts/{aid}/score")
    public ResponseEntity<com.qrattend.exam.dto.ExamGradingDtos.AttemptGradingDetailDto> overrideScore(
            @PathVariable Long id,
            @PathVariable Long aid,
            @jakarta.validation.Valid @RequestBody com.qrattend.exam.dto.ExamGradingDtos.OverrideScoreRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examGradingService.overrideTotalScore(id, aid, request, currentUser.getId()));
    }

    @PostMapping("/{id}/finalize")
    public ResponseEntity<ExamDto> finalizeExam(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));
        if ("RUNNING".equals(exam.getStatus())) {
            examAttemptService.endExam(id, currentUser.getId());
        }
        return ResponseEntity.ok(examGradingService.finalizeExam(id, currentUser.getId()));
    }

    @PostMapping("/{id}/unlock")
    public ResponseEntity<ExamDto> unlockExam(
            @PathVariable Long id,
            @jakarta.validation.Valid @RequestBody com.qrattend.exam.dto.ExamGradingDtos.UnlockExamRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examGradingService.unlockExam(id, request.getReason(), currentUser.getId()));
    }

    @PostMapping("/{id}/release-results")
    public ResponseEntity<ExamDto> releaseResults(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examGradingService.toggleReleaseResults(id, currentUser.getId()));
    }

    @PostMapping("/{id}/regrade-mcq")
    public ResponseEntity<java.util.Map<String, Object>> regradeMcq(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examGradingService.regradeMcq(id, currentUser.getId()));
    }
}
