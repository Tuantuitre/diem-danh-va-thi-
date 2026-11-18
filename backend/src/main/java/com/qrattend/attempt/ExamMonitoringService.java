package com.qrattend.attempt;

import com.qrattend.attempt.dto.AttemptDtos.*;
import com.qrattend.attendance.AuditLog;
import com.qrattend.attendance.AuditLogRepository;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.TimeUtil;
import com.qrattend.exam.Exam;
import com.qrattend.exam.ExamRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExamMonitoringService {

    private final ExamRepository examRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final ExamEventRepository examEventRepository;
    private final ExamMessageRepository examMessageRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final AttemptQuestionRepository attemptQuestionRepository;
    private final com.qrattend.face.FaceCheckRepository faceCheckRepository;
    private final AuditLogRepository auditLogRepository;
    private final ExamAttemptService examAttemptService;
    private final ExamRealtimePublisher realtimePublisher;

    private static final Set<String> HARD_VIOLATIONS = Set.of(
            "TAB_HIDDEN",
            "FULLSCREEN_EXIT",
            "MULTI_TAB",
            "DEVICE_CHANGED"
    );

    private static final Set<String> SOFT_VIOLATIONS = Set.of(
            "WINDOW_BLUR",
            "COPY",
            "CUT",
            "PASTE",
            "DEVTOOLS_KEY",
            "PRINT_SCREEN"
    );

    @Transactional
    public List<ExamEventResponseDto> logEvents(ExamAttempt attempt, List<ClientEventDto> clientEvents) {
        if (attempt == null) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Phiên làm bài không hợp lệ");
        }

        if (clientEvents == null || clientEvents.isEmpty()) {
            return Collections.emptyList();
        }

        Exam exam = examRepository.findByIdAndDeletedAtIsNull(attempt.getExamId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        LocalDateTime now = TimeUtil.now();
        List<ExamEvent> toSave = new ArrayList<>();
        List<ExamEventResponseDto> responses = new ArrayList<>();

        Optional<ExamEvent> lastCountedOpt = examEventRepository.findLastCountedEvent(attempt.getId());
        LocalDateTime lastCountedTs = lastCountedOpt.map(ExamEvent::getServerTs).orElse(null);

        int countedDelta = 0;

        for (ClientEventDto dto : clientEvents) {
            if (dto.getType() == null || dto.getType().isBlank()) continue;

            String type = dto.getType().trim().toUpperCase();
            String severity = dto.getSeverity() != null ? dto.getSeverity().trim().toUpperCase() : "INFO";

            // S4: Tải lại trang (PAGE_RELOAD) không phải là hành vi vi phạm, luôn ghi với mức INFO và không đếm
            if ("PAGE_RELOAD".equals(type)) {
                severity = "INFO";
            }

            boolean isEligibleForCount = !"PAGE_RELOAD".equals(type) && isCountable(type, Boolean.TRUE.equals(exam.getCountSoftEvents()));
            boolean counted = false;

            if (isEligibleForCount && "IN_PROGRESS".equals(attempt.getStatus())) {
                // Debounce check: 2 seconds
                if (lastCountedTs == null || Duration.between(lastCountedTs, now).abs().toMillis() >= 2000) {
                    counted = true;
                    lastCountedTs = now;
                } else {
                    log.debug("Debouncing event {} for attempt {} (within 2s of last violation)", type, attempt.getId());
                }
            }

            ExamEvent event = ExamEvent.builder()
                    .examId(exam.getId())
                    .attemptId(attempt.getId())
                    .type(type)
                    .severity(severity)
                    .counted(counted)
                    .meta(dto.getMeta())
                    .clientTs(dto.getClientTs() != null ? dto.getClientTs() : now)
                    .serverTs(now)
                    .build();

            toSave.add(event);

            // S3: Phát EVENT lên /topic/exam/{id}/monitor cho mọi sự kiện
            realtimePublisher.publishExamEvent(exam.getId(), Map.of(
                    "attemptId", attempt.getId(),
                    "studentCode", attempt.getStudentCode(),
                    "fullName", attempt.getFullName(),
                    "type", type,
                    "severity", severity,
                    "counted", counted,
                    "meta", dto.getMeta() != null ? dto.getMeta() : "",
                    "serverTs", TimeUtil.formatIso(now)
            ));

            if (counted) {
                countedDelta++;
                int newCount = (attempt.getViolationCount() != null ? attempt.getViolationCount() : 0) + countedDelta;

                // Create warning message
                String msgText = "Cảnh báo: Phát hiện hành vi " + getVietnameseLabel(type) +
                        " (Lần " + newCount + "/" + exam.getMaxViolations() + ")";

                ExamMessage msg = ExamMessage.builder()
                        .examId(exam.getId())
                        .attemptId(attempt.getId())
                        .senderType("SYSTEM")
                        .kind("WARNING")
                        .message(msgText)
                        .createdAt(now)
                        .build();
                examMessageRepository.save(msg);

                // Publish private message to student with messageId and violationCount
                realtimePublisher.sendWarning(attempt.getId(), msg.getId(), msgText, newCount);

                // Publish violation to teacher monitor
                realtimePublisher.publishViolation(exam.getId(), Map.of(
                        "attemptId", attempt.getId(),
                        "studentCode", attempt.getStudentCode(),
                        "fullName", attempt.getFullName(),
                        "type", type,
                        "severity", severity,
                        "violationCount", newCount,
                        "maxViolations", exam.getMaxViolations(),
                        "meta", dto.getMeta() != null ? dto.getMeta() : "",
                        "serverTs", TimeUtil.formatIso(now)
                ));
            }
        }

        examEventRepository.saveAll(toSave);

        if (countedDelta > 0) {
            // R4.2: Atomic SQL increment for violation_count
            examAttemptRepository.incrementViolationCountAtomic(attempt.getId(), countedDelta);
            attempt = examAttemptRepository.findById(attempt.getId()).orElse(attempt);
            int currentCount = attempt.getViolationCount() != null ? attempt.getViolationCount() : 0;

            if (currentCount >= exam.getMaxViolations() && Boolean.TRUE.equals(exam.getAutoSubmitOnMax())) {
                try {
                    examAttemptService.submitExam(attempt, "VIOLATION_LIMIT");
                    realtimePublisher.sendForceSubmit(attempt.getId(), "VIOLATION_LIMIT");
                    attempt.setStatus("SUBMITTED");
                    attempt.setSubmitReason("VIOLATION_LIMIT");

                    auditLogRepository.save(AuditLog.builder()
                            .actorId(null)
                            .action("AUTO_SUBMIT_VIOLATION")
                            .entity("EXAM_ATTEMPT")
                            .entityId(attempt.getId())
                            .detail("Tự động nộp bài do vượt quá số lần vi phạm (" + currentCount + "/" + exam.getMaxViolations() + ")")
                            .build());
                } catch (Exception e) {
                    log.error("Failed to auto-submit attempt {} on max violations: {}", attempt.getId(), e.getMessage());
                }
            }
            realtimePublisher.publishAttemptUpdated(exam.getId(), examAttemptService.toLobbyDto(attempt));
        }

        for (ExamEvent e : toSave) {
            responses.add(ExamEventResponseDto.builder()
                    .id(e.getId())
                    .examId(e.getExamId())
                    .attemptId(e.getAttemptId())
                    .studentCode(attempt.getStudentCode())
                    .fullName(attempt.getFullName())
                    .type(e.getType())
                    .severity(e.getSeverity())
                    .counted(e.getCounted())
                    .meta(e.getMeta())
                    .clientTs(e.getClientTs())
                    .serverTs(e.getServerTs())
                    .build());
        }

        return responses;
    }

    @Transactional
    public void ackMessage(ExamAttempt attempt, Long messageId) {
        if (attempt == null) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Phiên làm bài không hợp lệ");
        }

        ExamMessage msg = examMessageRepository.findById(messageId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy thông báo"));

        if (!attempt.getId().equals(msg.getAttemptId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "Thông báo không thuộc về lượt thi này");
        }

        if (msg.getAckAt() == null) {
            msg.setAckAt(TimeUtil.now());
            examMessageRepository.save(msg);
        }
    }

    /**
     * S3: POST /public/attempts/me/client-error để SV báo lỗi lên GV
     */
    @Transactional
    public void logClientError(ExamAttempt attempt, String errorType, String errorCode, String message, String metaInfo) {
        if (attempt == null) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Phiên làm bài không hợp lệ");
        }

        LocalDateTime now = TimeUtil.now();
        String type = (errorType != null && !errorType.isBlank()) ? errorType.trim().toUpperCase() : "CLIENT_ERROR";
        String meta = (errorCode != null ? "[" + errorCode + "] " : "")
                + (message != null ? message : "")
                + (metaInfo != null && !metaInfo.isBlank() ? " (" + metaInfo + ")" : "");
        if (meta.length() > 500) {
            meta = meta.substring(0, 500);
        }

        ExamEvent event = ExamEvent.builder()
                .examId(attempt.getExamId())
                .attemptId(attempt.getId())
                .type(type)
                .severity("WARN")
                .counted(false)
                .meta(meta)
                .clientTs(now)
                .serverTs(now)
                .build();
        examEventRepository.save(event);

        realtimePublisher.publishExamEvent(attempt.getExamId(), Map.of(
                "attemptId", attempt.getId(),
                "studentCode", attempt.getStudentCode(),
                "fullName", attempt.getFullName(),
                "type", type,
                "severity", "WARN",
                "counted", false,
                "meta", meta,
                "serverTs", TimeUtil.formatIso(now)
        ));
    }

    @Transactional(readOnly = true)
    public List<ExamMessageDto> getPendingMessages(ExamAttempt attempt) {
        if (attempt == null) return Collections.emptyList();

        return examMessageRepository.findByAttemptIdAndAckAtIsNullOrderByCreatedAtDesc(attempt.getId())
                .stream()
                .map(m -> ExamMessageDto.builder()
                        .id(m.getId())
                        .examId(m.getExamId())
                        .attemptId(m.getAttemptId())
                        .senderType(m.getSenderType())
                        .senderId(m.getSenderId())
                        .kind(m.getKind())
                        .message(m.getMessage())
                        .createdAt(m.getCreatedAt())
                        .ackAt(m.getAckAt())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public ExamMonitoringSnapshotDto getMonitoringSnapshot(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        List<ExamAttempt> attempts = examAttemptRepository.findByExamIdOrderByJoinedAtAsc(examId);
        Map<Long, ExamAttempt> attemptMap = attempts.stream()
                .collect(Collectors.toMap(ExamAttempt::getId, a -> a));

        List<LobbyStudentDto> candidates = attempts.stream()
                .map(examAttemptService::toLobbyDto)
                .toList();

        // Calculate stats
        int total = candidates.size();
        int joined = 0;
        int inProgress = 0;
        int submitted = 0;
        int hold = 0;
        int denied = 0;
        int online = 0;
        int violationCandidateCount = 0;

        for (ExamAttempt a : attempts) {
            String st = a.getStatus();
            if ("JOINED".equals(st)) joined++;
            else if ("IN_PROGRESS".equals(st)) inProgress++;
            else if ("SUBMITTED".equals(st)) submitted++;
            else if ("HOLD".equals(st)) hold++;
            else if ("DENIED".equals(st)) denied++;

            if (Boolean.TRUE.equals(a.getOnline())) online++;
            if (a.getViolationCount() != null && a.getViolationCount() > 0) {
                violationCandidateCount++;
            }
        }

        // Recent events (last 40)
        List<ExamEvent> recentEventsList = examEventRepository
                .findByExamIdOrderByServerTsDesc(examId, PageRequest.of(0, 40));

        List<ExamEventResponseDto> recentEvents = recentEventsList.stream()
                .map(e -> {
                    ExamAttempt a = attemptMap.get(e.getAttemptId());
                    return ExamEventResponseDto.builder()
                            .id(e.getId())
                            .examId(e.getExamId())
                            .attemptId(e.getAttemptId())
                            .studentCode(a != null ? a.getStudentCode() : "N/A")
                            .fullName(a != null ? a.getFullName() : "N/A")
                            .type(e.getType())
                            .severity(e.getSeverity())
                            .counted(e.getCounted())
                            .meta(e.getMeta())
                            .clientTs(e.getClientTs())
                            .serverTs(e.getServerTs())
                            .build();
                })
                .toList();

        return ExamMonitoringSnapshotDto.builder()
                .examId(exam.getId())
                .examTitle(exam.getTitle())
                .examStatus(exam.getStatus())
                .startedAt(exam.getStartedAt())
                .closeAt(exam.getCloseAt())
                .durationMinutes(exam.getDurationMinutes())
                .maxViolations(exam.getMaxViolations())
                .autoSubmitOnMax(exam.getAutoSubmitOnMax())
                .countSoftEvents(exam.getCountSoftEvents())
                .totalCandidates(total)
                .joinedCount(joined)
                .inProgressCount(inProgress)
                .submittedCount(submitted)
                .holdCount(hold)
                .deniedCount(denied)
                .onlineCount(online)
                .violationCandidateCount(violationCandidateCount)
                .candidates(candidates)
                .recentEvents(recentEvents)
                .build();
    }

    @Transactional(readOnly = true)
    public List<ExamEventResponseDto> getAttemptEvents(Long examId, Long attemptId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        ExamAttempt attempt = examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));

        if (!attempt.getExamId().equals(examId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Lượt thi không thuộc về bài thi này");
        }

        List<ExamEvent> events = examEventRepository.findByAttemptIdOrderByServerTsAsc(attemptId);
        return events.stream()
                .map(e -> ExamEventResponseDto.builder()
                        .id(e.getId())
                        .examId(e.getExamId())
                        .attemptId(e.getAttemptId())
                        .studentCode(attempt.getStudentCode())
                        .fullName(attempt.getFullName())
                        .type(e.getType())
                        .severity(e.getSeverity())
                        .counted(e.getCounted())
                        .meta(e.getMeta())
                        .clientTs(e.getClientTs())
                        .serverTs(e.getServerTs())
                        .build())
                .toList();
    }

    @Transactional
    public void warnStudent(Long examId, Long attemptId, String message, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        ExamAttempt attempt = examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));

        if (!attempt.getExamId().equals(examId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Lượt thi không thuộc bài thi này");
        }

        ExamMessage msg = ExamMessage.builder()
                .examId(examId)
                .attemptId(attemptId)
                .senderType("TEACHER")
                .senderId(teacherId)
                .kind("WARNING")
                .message(message)
                .createdAt(TimeUtil.now())
                .build();
        examMessageRepository.save(msg);

        realtimePublisher.sendWarning(attemptId, msg.getId(), message, attempt.getViolationCount());

        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("WARN_STUDENT")
                .entity("EXAM_ATTEMPT")
                .entityId(attemptId)
                .detail("Giảng viên gửi cảnh báo tới sinh viên " + attempt.getStudentCode() + ": " + message)
                .build());
    }

    @Transactional
    public void forceSubmitStudent(Long examId, Long attemptId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        ExamAttempt attempt = examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));

        if (!attempt.getExamId().equals(examId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Lượt thi không thuộc bài thi này");
        }

        if (!"IN_PROGRESS".equals(attempt.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể ép nộp khi lượt thi đang làm bài");
        }

        SubmitExamResponse sub = examAttemptService.submitExam(attempt, "FORCED_BY_TEACHER");
        realtimePublisher.sendForceSubmit(attemptId, "FORCED_BY_TEACHER", sub != null ? sub.getLookupCode() : null);

        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("FORCE_SUBMIT_STUDENT")
                .entity("EXAM_ATTEMPT")
                .entityId(attemptId)
                .detail("Giảng viên ép sinh viên " + attempt.getStudentCode() + " nộp bài")
                .build());
    }

    @Transactional
    public void forceSubmitAll(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        List<ExamAttempt> inProgress = examAttemptRepository.findByExamIdAndStatus(examId, "IN_PROGRESS");
        for (ExamAttempt a : inProgress) {
            try {
                SubmitExamResponse sub = examAttemptService.submitExam(a, "FORCED_BY_TEACHER");
                realtimePublisher.sendForceSubmit(a.getId(), "FORCED_BY_TEACHER", sub != null ? sub.getLookupCode() : null);
            } catch (Exception e) {
                log.error("Failed to force submit attempt {}: {}", a.getId(), e.getMessage());
            }
        }

        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("FORCE_SUBMIT_ALL")
                .entity("EXAM")
                .entityId(examId)
                .detail("Giảng viên ép nộp toàn bộ " + inProgress.size() + " thí sinh đang làm bài")
                .build());
    }

    @Transactional
    public void extendStudent(Long examId, Long attemptId, int minutes, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        ExamAttempt attempt = examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));

        if (!attempt.getExamId().equals(examId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Lượt thi không thuộc bài thi này");
        }

        if (!"IN_PROGRESS".equals(attempt.getStatus())) {
            throw new AppException(ErrorCode.STATE_INVALID, "Chỉ có thể gia hạn khi lượt thi đang IN_PROGRESS");
        }

        attempt.setExtraMinutes((attempt.getExtraMinutes() != null ? attempt.getExtraMinutes() : 0) + minutes);
        if (attempt.getExpiresAt() != null) {
            attempt.setExpiresAt(attempt.getExpiresAt().plusMinutes(minutes));
        }
        examAttemptRepository.save(attempt);

        realtimePublisher.sendTimeExtended(attemptId, minutes);
        realtimePublisher.publishAttemptUpdated(examId, examAttemptService.toLobbyDto(attempt));

        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("EXTEND_STUDENT_TIME")
                .entity("EXAM_ATTEMPT")
                .entityId(attemptId)
                .detail("Giảng viên gia hạn riêng " + minutes + " phút cho sinh viên " + attempt.getStudentCode())
                .build());
    }

    @Transactional
    public void resetAttempt(Long examId, Long attemptId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        verifyOwnership(exam, teacherId);

        ExamAttempt attempt = examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));

        if (!attempt.getExamId().equals(examId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Lượt thi không thuộc bài thi này");
        }

        String studentCode = attempt.getStudentCode();

        // 1. Gửi thông báo WebSocket tới thí sinh để xóa token và quay về trang nhập thông tin ban đầu
        realtimePublisher.sendReset(attemptId);

        // 2. Phát thông báo xóa thí sinh khỏi bảng giám sát / lobby của giảng viên realtime (giống điểm danh)
        realtimePublisher.publishStudentRemoved(examId, attemptId, studentCode);

        // 3. Xóa toàn bộ dữ liệu phụ thuộc của lượt thi
        attemptAnswerRepository.deleteByAttemptId(attemptId);
        attemptQuestionRepository.deleteByIdAttemptId(attemptId);
        examEventRepository.deleteByAttemptId(attemptId);
        examMessageRepository.deleteByAttemptId(attemptId);
        faceCheckRepository.deleteByKindInAndRefId(List.of("EXAM", "EXAM_RECHECK"), attemptId);

        // 4. Xóa bản ghi ExamAttempt để sinh viên có thể quét mã và gửi yêu cầu vào lại từ đầu
        examAttemptRepository.delete(attempt);

        auditLogRepository.save(AuditLog.builder()
                .actorId(teacherId)
                .action("RESET_STUDENT_ATTEMPT")
                .entity("EXAM_ATTEMPT")
                .entityId(attemptId)
                .detail("Giảng viên thiết lập lại (xóa lượt thi) cho sinh viên " + studentCode)
                .build());
    }

    private boolean isCountable(String type, boolean countSoftEvents) {
        if (HARD_VIOLATIONS.contains(type)) return true;
        if (countSoftEvents && SOFT_VIOLATIONS.contains(type)) return true;
        return false;
    }

    private String getVietnameseLabel(String type) {
        return switch (type) {
            case "TAB_HIDDEN" -> "rời tab bài thi";
            case "WINDOW_BLUR" -> "mất tiêu điểm cửa sổ";
            case "FULLSCREEN_EXIT" -> "thoát chế độ toàn màn hình";
            case "PAGE_RELOAD" -> "tải lại trang thi";
            case "MULTI_TAB" -> "mở nhiều tab thi cùng lúc";
            case "DEVICE_CHANGED" -> "đổi thiết bị trong lúc thi";
            case "COPY", "CUT", "PASTE" -> "sao chép/dán nội dung";
            case "DEVTOOLS_KEY" -> "mở công cụ nhà phát triển (DevTools)";
            case "PRINT_SCREEN" -> "chụp ảnh màn hình";
            default -> type;
        };
    }

    private void verifyOwnership(Exam exam, Long teacherId) {
        if (!exam.getCreatedBy().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền quản lý bài thi của giảng viên khác");
        }
    }
}
