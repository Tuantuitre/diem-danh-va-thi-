package com.qrattend.attendance;

import com.qrattend.attendance.dto.AttendanceRecordDto;
import com.qrattend.attendance.dto.AttendanceSessionDto;
import com.qrattend.common.TimeUtil;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceRealtimePublisher {

    private final SimpMessagingTemplate messagingTemplate;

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

    public void publishSessionState(Long sessionId, AttendanceSession session) {
        String dest = "/topic/attendance/" + sessionId;
        java.util.Map<String, Object> data = new java.util.HashMap<>();
        data.put("sessionId", sessionId);
        data.put("status", session.getStatus());
        data.put("openedAt", session.getOpenedAt() != null ? session.getOpenedAt().toString() : null);
        data.put("completedAt", session.getCompletedAt() != null ? session.getCompletedAt().toString() : null);
        data.put("finalizedAt", session.getFinalizedAt() != null ? session.getFinalizedAt().toString() : null);
        messagingTemplate.convertAndSend(dest, new EventEnvelope("SESSION_STATE", data));
    }

    public void publishRecordCreated(Long sessionId, AttendanceRecord record) {
        String dest = "/topic/attendance/" + sessionId;
        messagingTemplate.convertAndSend(dest, new EventEnvelope("RECORD_CREATED", AttendanceRecordDto.from(record)));
    }

    public void publishRecordUpdated(Long sessionId, AttendanceRecord record) {
        String dest = "/topic/attendance/" + sessionId;
        messagingTemplate.convertAndSend(dest, new EventEnvelope("RECORD_UPDATED", AttendanceRecordDto.from(record)));
    }

    public void publishRecordDeleted(Long sessionId, Long recordId) {
        String dest = "/topic/attendance/" + sessionId;
        java.util.Map<String, Object> data = new java.util.HashMap<>();
        data.put("recordId", recordId);
        messagingTemplate.convertAndSend(dest, new EventEnvelope("RECORD_DELETED", data));
    }

    public void publishCounters(Long sessionId, AttendanceSessionDto counters) {
        String dest = "/topic/attendance/" + sessionId;
        java.util.Map<String, Object> data = new java.util.HashMap<>();
        data.put("sessionId", sessionId);
        data.put("presentCount", counters.getPresentCount());
        data.put("lateCount", counters.getLateCount());
        data.put("excusedCount", counters.getExcusedCount());
        data.put("unexcusedCount", counters.getUnexcusedCount());
        data.put("pendingCount", counters.getPendingCount());
        data.put("outOfRangeCount", counters.getOutOfRangeCount());
        data.put("totalRecords", counters.getTotalRecords());
        messagingTemplate.convertAndSend(dest, new EventEnvelope("COUNTERS", data));
    }
}
