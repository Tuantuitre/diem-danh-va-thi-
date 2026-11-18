package com.qrattend.attendance;

import com.qrattend.attendance.dto.AttendanceRecordDto;
import com.qrattend.attendance.dto.AttendanceSessionDto;
import com.qrattend.common.TimeUtil;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.HashMap;
import java.util.Map;

/**
 * R4.7 — Toàn bộ STOMP broadcast được đẩy sau khi transaction DB đã COMMIT thành công.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceRealtimePublisher {

    private final SimpMessagingTemplate messagingTemplate;
    private final ApplicationEventPublisher eventPublisher;

    @Getter
    public static class EventEnvelope {
        private final String type;
        private final String ts;
        private final Object data;

        public EventEnvelope(String type, Object data) {
            this.type = type;
            this.ts = TimeUtil.nowIso();
            this.data = data;
        }
    }

    public record OutboundWsMessage(String destination, EventEnvelope envelope) {}

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAfterCommit(OutboundWsMessage msg) {
        try {
            messagingTemplate.convertAndSend(msg.destination(), msg.envelope());
        } catch (Exception e) {
            log.warn("Failed to publish attendance WS message to {}: {}", msg.destination(), e.getMessage());
        }
    }

    private void enqueue(String dest, String type, Object data) {
        eventPublisher.publishEvent(new OutboundWsMessage(dest, new EventEnvelope(type, data)));
    }

    public void publishSessionState(Long sessionId, AttendanceSession session) {
        String dest = "/topic/attendance/" + sessionId;
        Map<String, Object> data = new HashMap<>();
        data.put("sessionId", sessionId);
        data.put("status", session.getStatus());
        data.put("openedAt", session.getOpenedAt() != null ? session.getOpenedAt().toString() : null);
        data.put("completedAt", session.getCompletedAt() != null ? session.getCompletedAt().toString() : null);
        data.put("finalizedAt", session.getFinalizedAt() != null ? session.getFinalizedAt().toString() : null);
        enqueue(dest, "SESSION_STATE", data);
    }

    public void publishRecordCreated(Long sessionId, AttendanceRecord record) {
        String dest = "/topic/attendance/" + sessionId;
        enqueue(dest, "RECORD_CREATED", AttendanceRecordDto.from(record));
    }

    public void publishRecordUpdated(Long sessionId, AttendanceRecord record) {
        String dest = "/topic/attendance/" + sessionId;
        enqueue(dest, "RECORD_UPDATED", AttendanceRecordDto.from(record));
    }

    public void publishRecordDeleted(Long sessionId, Long recordId) {
        publishRecordDeleted(sessionId, recordId, null);
    }

    public void publishRecordDeleted(Long sessionId, Long recordId, String studentCode) {
        String dest = "/topic/attendance/" + sessionId;
        Map<String, Object> data = new HashMap<>();
        data.put("recordId", recordId);
        if (studentCode != null && !studentCode.isBlank()) {
            data.put("studentCode", studentCode.trim().toUpperCase());
        }
        enqueue(dest, "RECORD_DELETED", data);
    }

    public void publishCounters(Long sessionId, AttendanceSessionDto counters) {
        String dest = "/topic/attendance/" + sessionId;
        Map<String, Object> data = new HashMap<>();
        data.put("sessionId", sessionId);
        data.put("presentCount", counters.getPresentCount());
        data.put("lateCount", counters.getLateCount());
        data.put("excusedCount", counters.getExcusedCount());
        data.put("unexcusedCount", counters.getUnexcusedCount());
        data.put("pendingCount", counters.getPendingCount());
        data.put("outOfRangeCount", counters.getOutOfRangeCount());
        data.put("totalRecords", counters.getTotalRecords());
        enqueue(dest, "COUNTERS", data);
    }

    public void publishDeviceAlert(Long sessionId, String studentCode, String fullName, String alertType, String message) {
        String dest = "/topic/attendance/" + sessionId;
        Map<String, Object> data = new HashMap<>();
        data.put("sessionId", sessionId);
        data.put("studentCode", studentCode);
        data.put("fullName", fullName);
        data.put("alertType", alertType);
        data.put("message", message);
        enqueue(dest, "DEVICE_ALERT", data);
    }

    public void publishFaceAlert(Long sessionId, String studentCode, String fullName, String alertType, String message) {
        String dest = "/topic/attendance/" + sessionId;
        Map<String, Object> data = new HashMap<>();
        data.put("sessionId", sessionId);
        data.put("studentCode", studentCode);
        data.put("fullName", fullName);
        data.put("alertType", alertType);
        data.put("message", message);
        enqueue(dest, "FACE_ALERT", data);
    }

    public void publishRosterChanged(Long sessionId, String studentCode, String action) {
        String dest = "/topic/attendance/" + sessionId;
        Map<String, Object> data = new HashMap<>();
        data.put("sessionId", sessionId);
        data.put("studentCode", studentCode);
        data.put("action", action);
        enqueue(dest, "ROSTER_CHANGED", data);
    }
}
