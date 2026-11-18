package com.qrattend.attempt;

import com.qrattend.common.TimeUtil;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * R4.7 — Toàn bộ STOMP broadcast phòng thi được đẩy sau khi transaction DB đã COMMIT thành công.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExamRealtimePublisher {

    private final SimpMessagingTemplate messagingTemplate;
    private final ApplicationEventPublisher eventPublisher;

    @Getter
    @Builder
    public static class EventEnvelope {
        private String type;
        private String ts;
        private Object data;
    }

    public record OutboundTopicEvent(String destination, EventEnvelope envelope) {}
    public record OutboundUserEvent(String user, String destination, EventEnvelope envelope) {}

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTopicAfterCommit(OutboundTopicEvent ev) {
        try {
            messagingTemplate.convertAndSend(ev.destination(), ev.envelope());
        } catch (Exception e) {
            log.warn("Failed to publish topic message to {}: {}", ev.destination(), e.getMessage());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserAfterCommit(OutboundUserEvent ev) {
        try {
            messagingTemplate.convertAndSendToUser(ev.user(), ev.destination(), ev.envelope());
        } catch (Exception e) {
            log.warn("Failed to publish private message to {}: {}", ev.user(), e.getMessage());
        }
    }

    private void sendTopic(String destination, String type, Object data) {
        EventEnvelope env = EventEnvelope.builder()
                .type(type)
                .ts(TimeUtil.formatIso(TimeUtil.now()))
                .data(data)
                .build();
        eventPublisher.publishEvent(new OutboundTopicEvent(destination, env));
    }

    private void sendToAttempt(Long attemptId, String type, Object data) {
        EventEnvelope env = EventEnvelope.builder()
                .type(type)
                .ts(TimeUtil.formatIso(TimeUtil.now()))
                .data(data)
                .build();
        eventPublisher.publishEvent(new OutboundUserEvent("attempt:" + attemptId, "/queue/exam", env));
    }

    // --- Lobby Events ---

    public void publishStudentJoined(Long examId, Object studentData) {
        sendTopic("/topic/exam/" + examId + "/lobby", "STUDENT_JOINED", studentData);
    }

    public void publishStudentHold(Long examId, Object studentData) {
        sendTopic("/topic/exam/" + examId + "/lobby", "STUDENT_HOLD", studentData);
    }

    public void publishStudentDenied(Long examId, Object studentData) {
        sendTopic("/topic/exam/" + examId + "/lobby", "STUDENT_DENIED", studentData);
    }

    public void publishStudentRemoved(Long examId, Long attemptId, String studentCode) {
        Map<String, Object> data = Map.of(
                "attemptId", attemptId,
                "studentCode", studentCode != null ? studentCode : ""
        );
        sendTopic("/topic/exam/" + examId + "/lobby", "STUDENT_REMOVED", data);
        sendTopic("/topic/exam/" + examId + "/monitor", "STUDENT_REMOVED", data);
    }

    // --- State Events ---

    public void publishExamStarted(Long examId, LocalDateTime startedAt, LocalDateTime closeAt) {
        sendTopic("/topic/exam/" + examId + "/state", "EXAM_STARTED", Map.of(
                "startedAt", TimeUtil.formatIso(startedAt),
                "closeAt", TimeUtil.formatIso(closeAt),
                "serverNow", TimeUtil.formatIso(TimeUtil.now())
        ));
    }

    public void publishExamEnded(Long examId) {
        sendTopic("/topic/exam/" + examId + "/state", "EXAM_ENDED", Map.of(
                "endedAt", TimeUtil.formatIso(TimeUtil.now())
        ));
    }

    public void publishTimeSync(Long examId, LocalDateTime closeAt) {
        sendTopic("/topic/exam/" + examId + "/state", "TIME_SYNC", Map.of(
                "closeAt", TimeUtil.formatIso(closeAt),
                "serverNow", TimeUtil.formatIso(TimeUtil.now())
        ));
    }

    // --- Monitor Events ---

    public void publishStudentSubmitted(Long examId, Object submissionData) {
        sendTopic("/topic/exam/" + examId + "/monitor", "SUBMITTED", submissionData);
    }

    public void publishAttemptUpdated(Long examId, Object progressData) {
        sendTopic("/topic/exam/" + examId + "/monitor", "ATTEMPT_UPDATED", progressData);
    }

    public void publishViolation(Long examId, Object violationData) {
        sendTopic("/topic/exam/" + examId + "/monitor", "VIOLATION", violationData);
    }

    public void publishExamEvent(Long examId, Object eventData) {
        sendTopic("/topic/exam/" + examId + "/monitor", "EVENT", eventData);
    }

    public void publishDeviceAlert(Long examId, Object alertData) {
        sendTopic("/topic/exam/" + examId + "/monitor", "DEVICE_ALERT", alertData);
    }

    public void publishFaceAlert(Long examId, Object alertData) {
        sendTopic("/topic/exam/" + examId + "/monitor", "FACE_ALERT", alertData);
        sendTopic("/topic/exam/" + examId + "/lobby", "FACE_ALERT", alertData);
    }

    // --- Private Student Messages ---

    public void sendEntryApproved(Long attemptId) {
        sendToAttempt(attemptId, "ENTRY_APPROVED", Map.of("message", "Giảng viên đã cho phép bạn vào phòng thi"));
    }

    public void sendEntryDenied(Long attemptId) {
        sendToAttempt(attemptId, "ENTRY_DENIED", Map.of("message", "Yêu cầu vào phòng thi đã bị từ chối"));
    }

    public void sendWarning(Long attemptId, String message) {
        sendWarning(attemptId, null, message, null);
    }

    public void sendWarning(Long attemptId, Long messageId, String message) {
        sendWarning(attemptId, messageId, message, null);
    }

    public void sendWarning(Long attemptId, Long messageId, String message, Integer violationCount) {
        Map<String, Object> data = new HashMap<>();
        data.put("message", message);
        if (messageId != null) {
            data.put("messageId", messageId);
        }
        if (violationCount != null) {
            data.put("violationCount", violationCount);
        }
        sendToAttempt(attemptId, "WARNING", data);
    }

    public void sendForceSubmit(Long attemptId, String reason) {
        sendForceSubmit(attemptId, reason, null);
    }

    public void sendForceSubmit(Long attemptId, String reason, String lookupCode) {
        Map<String, Object> data = new HashMap<>();
        data.put("reason", reason);
        data.put("serverTs", TimeUtil.formatIso(TimeUtil.now()));
        if (lookupCode != null) {
            data.put("lookupCode", lookupCode);
        }
        sendToAttempt(attemptId, "FORCE_SUBMIT", data);
    }

    public void sendTimeExtended(Long attemptId, int minutes) {
        sendToAttempt(attemptId, "TIME_EXTENDED", Map.of("minutes", minutes));
    }

    public void sendReset(Long attemptId) {
        sendToAttempt(attemptId, "RESET", Map.of("message", "Giảng viên đã thiết lập lại lượt thi cho bạn"));
    }

    public void sendFaceRecheckRequest(Long attemptId, String captureNonce) {
        sendToAttempt(attemptId, "FACE_RECHECK_REQUEST", Map.of(
                "captureNonce", captureNonce,
                "message", "Vui lòng chụp ảnh khuôn mặt xác nhận trong quá trình làm bài"
        ));
    }
}
