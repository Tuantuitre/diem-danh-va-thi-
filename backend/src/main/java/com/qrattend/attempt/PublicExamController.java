package com.qrattend.attempt;

import com.qrattend.attempt.dto.AttemptDtos.*;
import com.qrattend.device.ClientIpResolver;
import com.qrattend.face.FaceService;
import com.qrattend.join.RotatingQrService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/public")
@RequiredArgsConstructor
public class PublicExamController {

    private final ExamAttemptService examAttemptService;
    private final ExamMonitoringService examMonitoringService;
    private final ClientIpResolver clientIpResolver;
    private final FaceService faceService;
    private final RotatingQrService rotatingQrService;
    private final ExamAttemptRepository examAttemptRepository;
    private final com.qrattend.exam.ExamRepository examRepository;

    @Getter
    @Setter
    public static class FaceRecheckSubmitRequest {
        private String faceImage;
        private String captureNonce;
    }

    @Getter
    @Setter
    public static class ClientErrorRequest {
        private String errorType;
        private String errorCode;
        private String message;
        private String meta;
    }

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
        String ip = clientIpResolver.resolve(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        return ResponseEntity.ok(examAttemptService.joinExam(tokenOrCode, request, ip, userAgent));
    }

    @PostMapping("/exams/{tokenOrCode}/device-unlock-request")
    public ResponseEntity<Map<String, Object>> requestDeviceUnlock(
            @PathVariable String tokenOrCode,
            @RequestBody DeviceUnlockRequestDto request
    ) {
        return ResponseEntity.ok(examAttemptService.requestDeviceUnlock(tokenOrCode, request));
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

    @PostMapping("/attempts/me/face-recheck")
    public ResponseEntity<Map<String, Object>> submitFaceRecheck(
            @RequestBody FaceRecheckSubmitRequest recheckReq,
            HttpServletRequest request
    ) {
        ExamAttempt attempt = (ExamAttempt) request.getAttribute(AttemptTokenFilter.ATTEMPT_ATTR);
        if (attempt == null) {
            return ResponseEntity.status(401).build();
        }
        var examOpt = examRepository.findById(attempt.getExamId());
        Long csId = examOpt.map(com.qrattend.exam.Exam::getCourseSectionId).orElse(null);
        var outcome = faceService.verifyAndRecordForExam(
                attempt.getId(),
                attempt.getStudentCode(),
                csId,
                recheckReq != null ? recheckReq.getFaceImage() : null,
                recheckReq != null ? recheckReq.getCaptureNonce() : null,
                true
        );
        attempt.setFaceStatus(outcome.faceStatus());
        examAttemptRepository.save(attempt);
        return ResponseEntity.ok(Map.of(
                "faceStatus", outcome.faceStatus(),
                "nextCaptureNonce", rotatingQrService.issueCaptureNonce()
        ));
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
        String reason = (submitReq != null && submitReq.getReason() != null) ? submitReq.getReason() : "MANUAL";
        java.util.List<AnswerPayload> fallbackAnswers = submitReq != null ? submitReq.getAnswers() : null;
        return ResponseEntity.ok(examAttemptService.submitExam(attempt, reason, fallbackAnswers));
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

    @PostMapping("/attempts/me/client-error")
    public ResponseEntity<Void> logClientError(
            @RequestBody ClientErrorRequest errReq,
            HttpServletRequest request
    ) {
        ExamAttempt attempt = (ExamAttempt) request.getAttribute(AttemptTokenFilter.ATTEMPT_ATTR);
        if (errReq != null) {
            examMonitoringService.logClientError(attempt, errReq.getErrorType(), errReq.getErrorCode(), errReq.getMessage(), errReq.getMeta());
        }
        return ResponseEntity.ok().build();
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
            @RequestParam String lookupCode,
            HttpServletRequest httpRequest
    ) {
        String ip = clientIpResolver.resolve(httpRequest);
        return ResponseEntity.ok(examAttemptService.getPublicResult(studentCode, lookupCode, ip));
    }
}
