package com.qrattend.attempt;

import com.qrattend.attempt.dto.AttemptDtos.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/public")
@RequiredArgsConstructor
public class PublicExamController {

    private final ExamAttemptService examAttemptService;
    private final ExamMonitoringService examMonitoringService;

    @GetMapping("/exams/{tokenOrCode}")
    public ResponseEntity<PublicExamInfoDto> getPublicExamInfo(@PathVariable String tokenOrCode) {
        return ResponseEntity.ok(examAttemptService.getPublicExamInfo(tokenOrCode));
    }

    @PostMapping("/exams/{tokenOrCode}/join")
    public ResponseEntity<JoinExamResponse> joinExam(
            @PathVariable String tokenOrCode,
            @Valid @RequestBody JoinExamRequest request,
            HttpServletRequest httpRequest
    ) {
        String ip = httpRequest.getRemoteAddr();
        String userAgent = httpRequest.getHeader("User-Agent");
        return ResponseEntity.ok(examAttemptService.joinExam(tokenOrCode, request, ip, userAgent));
    }

    @GetMapping("/attempts/me")
    public ResponseEntity<AttemptInfoDto> getMyAttempt(HttpServletRequest request) {
        ExamAttempt attempt = (ExamAttempt) request.getAttribute(AttemptTokenFilter.ATTEMPT_ATTR);
        return ResponseEntity.ok(examAttemptService.getAttemptInfo(attempt));
    }

    @PostMapping("/attempts/me/location")
    public ResponseEntity<AttemptInfoDto> retryLocation(
            @RequestBody RetryLocationRequest retryReq,
            HttpServletRequest request
    ) {
        ExamAttempt attempt = (ExamAttempt) request.getAttribute(AttemptTokenFilter.ATTEMPT_ATTR);
        return ResponseEntity.ok(examAttemptService.retryLocation(attempt, retryReq));
    }

    @PutMapping("/attempts/me/answers/{questionId}")
    public ResponseEntity<SaveAnswerResponse> saveAnswer(
            @PathVariable Long questionId,
            @RequestBody SaveAnswerRequest saveReq,
            HttpServletRequest request
    ) {
        ExamAttempt attempt = (ExamAttempt) request.getAttribute(AttemptTokenFilter.ATTEMPT_ATTR);
        return ResponseEntity.ok(examAttemptService.saveAnswer(attempt, questionId, saveReq));
    }

    @PostMapping("/attempts/me/heartbeat")
    public ResponseEntity<Map<String, Object>> heartbeat(HttpServletRequest request) {
        ExamAttempt attempt = (ExamAttempt) request.getAttribute(AttemptTokenFilter.ATTEMPT_ATTR);
        return ResponseEntity.ok(examAttemptService.heartbeat(attempt));
    }

    @PostMapping("/attempts/me/submit")
    public ResponseEntity<SubmitExamResponse> submitExam(
            @RequestBody(required = false) SubmitExamRequest submitReq,
            HttpServletRequest request
    ) {
        ExamAttempt attempt = (ExamAttempt) request.getAttribute(AttemptTokenFilter.ATTEMPT_ATTR);
        String reason = submitReq != null ? submitReq.getReason() : "MANUAL";
        return ResponseEntity.ok(examAttemptService.submitExam(attempt, reason));
    }

    @PostMapping("/attempts/me/events")
    public ResponseEntity<java.util.List<ExamEventResponseDto>> logEvents(
            @RequestBody ExamEventBatchRequest batchRequest,
            HttpServletRequest request
    ) {
        ExamAttempt attempt = (ExamAttempt) request.getAttribute(AttemptTokenFilter.ATTEMPT_ATTR);
        java.util.List<ClientEventDto> events = batchRequest != null ? batchRequest.getEvents() : java.util.Collections.emptyList();
        return ResponseEntity.ok(examMonitoringService.logEvents(attempt, events));
    }

    @PostMapping("/attempts/me/messages/{messageId}/ack")
    public ResponseEntity<Void> ackMessage(
            @PathVariable Long messageId,
            HttpServletRequest request
    ) {
        ExamAttempt attempt = (ExamAttempt) request.getAttribute(AttemptTokenFilter.ATTEMPT_ATTR);
        examMonitoringService.ackMessage(attempt, messageId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/attempts/me/messages")
    public ResponseEntity<java.util.List<ExamMessageDto>> getPendingMessages(HttpServletRequest request) {
        ExamAttempt attempt = (ExamAttempt) request.getAttribute(AttemptTokenFilter.ATTEMPT_ATTR);
        return ResponseEntity.ok(examMonitoringService.getPendingMessages(attempt));
    }

    @GetMapping("/results")
    public ResponseEntity<PublicResultResponse> getPublicResult(
            @RequestParam String studentCode,
            @RequestParam String lookupCode
    ) {
        return ResponseEntity.ok(examAttemptService.getPublicResult(studentCode, lookupCode));
    }
}
