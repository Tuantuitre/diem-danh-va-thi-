package com.qrattend.device;

import com.qrattend.common.TimeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * R11.7 & D7 (cập nhật 2026-10-28) — Ghi nhận thiết bị của sinh viên xuyên các buổi học và kỳ thi.
 * Đã bỏ nhánh duyệt thiết bị (cross-session-enforce, cột status/approved).
 * Khi sinh viên dùng máy khác lần đầu: chỉ gắn cờ thông tin NEW_DEVICE ("Thiết bị đã thay đổi so với lần đầu").
 * Ngoại lệ duy nhất giữ lại: sinh viên đang được miễn quét mặt (FACE_EXEMPT) mà đổi thiết bị thì giảng viên phải mở khoá.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StudentDeviceService {

    private final StudentDeviceRepository studentDeviceRepository;

    public record DeviceDecision(
            StudentDevice device,
            boolean isNewDeviceWarning,
            boolean requiresHoldOrPending,
            boolean isBlocked,
            String flag
    ) {}

    @Transactional
    public DeviceDecision evaluateAndRecordDevice(
            String studentCode,
            String deviceId,
            String deviceClass,
            String userAgent,
            String faceStatus
    ) {
        if (studentCode == null || studentCode.isBlank() || deviceId == null || deviceId.isBlank()) {
            return new DeviceDecision(null, false, false, false, null);
        }

        String cleanCode = studentCode.trim().toUpperCase();
        String cleanDev = deviceId.trim();
        String cleanClass = (deviceClass != null && !deviceClass.isBlank()) ? deviceClass : "unknown";
        String cleanUa = userAgent != null && userAgent.length() > 250 ? userAgent.substring(0, 250) : userAgent;
        LocalDateTime now = TimeUtil.now();

        List<StudentDevice> existingDevices = studentDeviceRepository.findByStudentCodeIgnoreCaseOrderByLastSeenAtDesc(cleanCode);
        Optional<StudentDevice> matchOpt = existingDevices.stream()
                .filter(d -> d.getDeviceId().equals(cleanDev))
                .findFirst();

        boolean faceMismatch = "MISMATCH".equalsIgnoreCase(faceStatus) || "FACE_FAILED".equalsIgnoreCase(faceStatus);
        boolean faceExempt = "EXEMPT".equalsIgnoreCase(faceStatus) || "FACE_EXEMPT".equalsIgnoreCase(faceStatus);

        if (matchOpt.isPresent()) {
            StudentDevice dev = matchOpt.get();
            dev.setLastSeenAt(now);
            dev.setDeviceClass(cleanClass);
            if (cleanUa != null) dev.setUserAgent(cleanUa);
            dev = studentDeviceRepository.save(dev);

            // Check if this device was the student's very first device
            StudentDevice firstDev = existingDevices.stream()
                    .min(Comparator.comparing(StudentDevice::getFirstSeenAt))
                    .orElse(dev);
            boolean changedFromFirst = !dev.getDeviceId().equals(firstDev.getDeviceId());
            boolean hold = faceMismatch || (changedFromFirst && faceExempt);
            String flag = changedFromFirst ? "NEW_DEVICE" : null;
            return new DeviceDecision(dev, changedFromFirst, hold, false, flag);
        }

        // First device ever for this student
        if (existingDevices.isEmpty()) {
            StudentDevice first = saveIdempotent(StudentDevice.builder()
                    .studentCode(cleanCode)
                    .deviceId(cleanDev)
                    .deviceClass(cleanClass)
                    .userAgent(cleanUa)
                    .firstSeenAt(now)
                    .lastSeenAt(now)
                    .note("Thiết bị đầu tiên")
                    .build());
            return new DeviceDecision(first, false, faceMismatch, false, null);
        }

        // Student already has an earlier device -> This is a different device for the first time!
        // Record the new device and emit NEW_DEVICE ("Thiết bị đã thay đổi so với lần đầu").
        // Only hold/pending if the student is FACE_EXEMPT (single exception) or face mismatched.
        StudentDevice newDev = saveIdempotent(StudentDevice.builder()
                .studentCode(cleanCode)
                .deviceId(cleanDev)
                .deviceClass(cleanClass)
                .userAgent(cleanUa)
                .firstSeenAt(now)
                .lastSeenAt(now)
                .note(faceExempt
                        ? "Đổi thiết bị khi đang miễn quét mặt — cần giảng viên mở khoá"
                        : "Thiết bị đã thay đổi so với lần đầu")
                .build());

        boolean requireHold = faceExempt || faceMismatch;
        return new DeviceDecision(newDev, true, requireHold, false, "NEW_DEVICE");
    }

    @Transactional
    public void resetDevicesForStudent(String studentCode) {
        if (studentCode == null || studentCode.isBlank()) return;
        studentDeviceRepository.deleteByStudentCodeIgnoreCase(studentCode.trim());
    }

    private StudentDevice saveIdempotent(StudentDevice device) {
        try {
            return studentDeviceRepository.save(device);
        } catch (DataIntegrityViolationException e) {
            return studentDeviceRepository
                    .findByStudentCodeIgnoreCaseAndDeviceId(device.getStudentCode(), device.getDeviceId())
                    .orElse(device);
        }
    }
}
