package com.qrattend.attendance;

import com.qrattend.catalog.RosterChangedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;

/**
 * R1.5 (B2): SV bị xoá khỏi danh sách lớp <b>sau khi đã điểm danh</b> → các bản ghi của SV đó ở những buổi chưa chốt
 * được gắn cờ {@value #FLAG_NOT_IN_ROSTER} để GV thấy khi rà soát (không tự xoá/đổi trạng thái). SV được thêm lại vào
 * lớp → gỡ cờ. Cờ này <b>không phải</b> "SV vãng lai" (D22): nó chỉ đánh dấu một thay đổi danh sách xảy ra sau điểm danh.
 *
 * <p>Nghe sự kiện <b>đồng bộ trong cùng transaction</b> với thao tác đổi danh sách (cờ và roster cùng commit/rollback);
 * đẩy WebSocket hoãn tới sau commit (R4.8) để GV không nhận sự kiện của dữ liệu chưa commit.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RosterChangeListener {

    /** Cờ cộng dồn trên {@code attendance_record.flags}. */
    public static final String FLAG_NOT_IN_ROSTER = "NOT_IN_ROSTER";

    private final AttendanceRecordRepository attendanceRecordRepository;
    private final AttendanceRealtimePublisher realtimePublisher;

    @EventListener
    public void onRosterChanged(RosterChangedEvent event) {
        if (event.classId() == null || event.studentCode() == null || event.studentCode().isBlank()) {
            return;
        }
        String code = event.studentCode().trim().toUpperCase();

        List<AttendanceRecord> changed = new ArrayList<>();
        for (AttendanceRecord r : attendanceRecordRepository.findOpenRecordsOfStudentInClass(event.classId(), code)) {
            boolean flagged = RecordFlags.contains(r.getFlags(), FLAG_NOT_IN_ROSTER);
            if (event.removed() && !flagged) {
                r.setFlags(RecordFlags.merge(r.getFlags(), List.of(FLAG_NOT_IN_ROSTER)));
                changed.add(r);
            } else if (!event.removed() && flagged) {
                r.setFlags(RecordFlags.remove(r.getFlags(), FLAG_NOT_IN_ROSTER));
                changed.add(r);
            }
        }
        if (changed.isEmpty()) {
            return;
        }
        attendanceRecordRepository.saveAll(changed);
        log.info("Roster lớp {} đổi ở MSSV {} ({}): {} bản ghi điểm danh được cập nhật cờ {}",
                event.classId(), code, event.removed() ? "bị xoá" : "được thêm lại", changed.size(), FLAG_NOT_IN_ROSTER);

        boolean removed = event.removed();
        runAfterCommit(() -> {
            for (AttendanceRecord r : changed) {
                try {
                    realtimePublisher.publishRecordUpdated(r.getSessionId(), r);
                    realtimePublisher.publishRosterChanged(r.getSessionId(), r.getStudentCode(), r.getFullName(), removed);
                } catch (Exception e) {
                    // đẩy realtime thất bại không được làm hỏng thao tác danh sách; GV vẫn thấy cờ khi tải lại
                    log.warn("Không đẩy được ROSTER_CHANGED cho buổi {}: {}", r.getSessionId(), e.getMessage());
                }
            }
        });
    }

    private static void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
