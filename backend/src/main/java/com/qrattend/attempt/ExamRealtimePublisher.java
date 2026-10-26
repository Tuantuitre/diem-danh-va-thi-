package com.qrattend.attempt;

import com.qrattend.common.TimeUtil;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExamRealtimePublisher {

    private final SimpMessagingTemplate messagingTemplate;

    @Getter
    @Builder
    public static class EventEnvelope {
        private String type;
        private String ts;
        private Object data;
    }

    private void sendTopic(String destination, String type, Object data) {
        try {
            EventEnvelope env = EventEnvelope.builder()
                    .type(type)
                    .ts(TimeUtil.formatIso(TimeUtil.now()))
                    .data(data)
                    .build();
            messagingTemplate.convertAndSend(destination, env);
        } catch (Exception e) {
            log.warn("Failed to publish topic message to {}: {}", destination, e.getMessage());
        }
    }

    private void sendToAttempt(Long attemptId, String type, Object data) {
        try {
            EventEnvelope env = EventEnvelope.builder()
                    .type(type)
                    .ts(TimeUtil.formatIso(TimeUtil.now()))
                    .data(data)
                    .build();
            messagingTemplate.convertAndSendToUser("attempt:" + attemptId, "/queue/exam", env);
        } catch (Exception e) {
            log.warn("Failed to publish private message to attempt {}: {}", attemptId, e.getMessage());
        }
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

    // --- Private Student Messages ---

    public void sendEntryApproved(Long attemptId) {
        sendToAttempt(attemptId, "ENTRY_APPROVED", Map.of("message", "Giảng viên đã cho phép bạn vào phòng thi"));
    }

    public void sendEntryDenied(Long attemptId) {
        sendToAttempt(attemptId, "ENTRY_DENIED", Map.of("message", "Yêu cầu vào phòng thi đã bị từ chối"));
    }

    public void sendWarning(Long attemptId, String message) {
        sendToAttempt(attemptId, "WARNING", Map.of("message", message));
    }

    public void sendForceSubmit(Long attemptId, String reason) {
        sendToAttempt(attemptId, "FORCE_SUBMIT", Map.of("reason", reason));
    }

    public void sendTimeExtended(Long attemptId, int minutes) {
        sendToAttempt(attemptId, "TIME_EXTENDED", Map.of("minutes", minutes));
    }

    public void sendReset(Long attemptId) {
        sendToAttempt(attemptId, "RESET", Map.of("message", "Giảng viên đã thiết lập lại lượt thi cho bạn"));
    }
}
