package com.qrattend.attempt;

import com.qrattend.common.TimeUtil;
import com.qrattend.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExamAttemptScheduler {

    private final ExamAttemptRepository examAttemptRepository;
    private final ExamEventRepository examEventRepository;
    private final ExamAttemptService examAttemptService;
    private final ExamRealtimePublisher realtimePublisher;
    private final AppProperties appProperties;
    private final PlatformTransactionManager transactionManager;

    private final Set<Long> loggedOfflineAttemptIds = ConcurrentHashMap.newKeySet();

    @Scheduled(fixedDelay = 5000)
    public void autoSubmitExpiredAttempts() {
        try {
            List<ExamAttempt> expiredList = examAttemptRepository
                    .findByStatusAndExpiresAtLessThanEqual("IN_PROGRESS", TimeUtil.now());

            TransactionTemplate requiresNewTx = new TransactionTemplate(transactionManager);
            requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

            for (ExamAttempt attempt : expiredList) {
                Long aid = attempt.getId();
                try {
                    requiresNewTx.executeWithoutResult(status -> {
                        ExamAttempt locked = examAttemptRepository.findByIdForUpdate(aid).orElse(null);
                        if (locked != null && "IN_PROGRESS".equals(locked.getStatus())) {
                            log.info("Auto-submitting expired attempt id={} for student={}", aid, locked.getStudentCode());
                            examAttemptService.submitExamInternal(locked, "TIME_UP", null);
                            realtimePublisher.sendForceSubmit(aid, "TIME_UP");
                        }
                    });
                } catch (Exception e) {
                    log.error("Failed to auto-submit attempt id={}: {}", aid, e.getMessage());
                }
            }
        } catch (Exception e) {
            log.warn("Error running autoSubmitExpiredAttempts: {}", e.getMessage());
        }
    }

    @Scheduled(fixedDelay = 10000)
    public void checkMissedHeartbeats() {
        try {
            LocalDateTime now = TimeUtil.now();
            int timeoutSec = Math.max(10, appProperties.getExam().getHeartbeatTimeoutSeconds());
            int graceSec = Math.max(timeoutSec, appProperties.getExam().getHeartbeatGraceSeconds());

            LocalDateTime offlineThreshold = now.minusSeconds(timeoutSec);
            LocalDateTime networkEventThreshold = now.minusSeconds(graceSec);

            List<ExamAttempt> staleAttempts = examAttemptRepository
                    .findByStatusAndOnlineTrueAndLastHeartbeatAtLessThan("IN_PROGRESS", offlineThreshold);

            TransactionTemplate requiresNewTx = new TransactionTemplate(transactionManager);
            requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

            for (ExamAttempt a : staleAttempts) {
                Long aid = a.getId();
                requiresNewTx.executeWithoutResult(status -> {
                    int updated = examAttemptRepository.markOfflineAtomic(aid);
                    if (updated > 0) {
                        ExamAttempt refreshed = examAttemptRepository.findById(aid).orElse(a);
                        realtimePublisher.publishAttemptUpdated(refreshed.getExamId(), examAttemptService.toLobbyDto(refreshed));
                    }
                });
            }

            // R5.3: Sau ngưỡng graceSeconds (45s), ghi nhận sự kiện NETWORK (INFO, counted=0) một lần cho mỗi lần đứt mạng
            List<ExamAttempt> inProgress = examAttemptRepository.findByStatusAndExpiresAtLessThanEqual("IN_PROGRESS", now.plusHours(12));
            for (ExamAttempt a : inProgress) {
                if (Boolean.TRUE.equals(a.getOnline())) {
                    loggedOfflineAttemptIds.remove(a.getId());
                } else if (a.getLastHeartbeatAt() != null && a.getLastHeartbeatAt().isBefore(networkEventThreshold)) {
                    if (loggedOfflineAttemptIds.add(a.getId())) {
                        requiresNewTx.executeWithoutResult(status -> {
                            examEventRepository.save(ExamEvent.builder()
                                    .examId(a.getExamId())
                                    .attemptId(a.getId())
                                    .type("NETWORK")
                                    .severity("INFO")
                                    .counted(false)
                                    .meta("Mất kết nối quá " + graceSec + " giây (không tính vi phạm)")
                                    .clientTs(now)
                                    .serverTs(now)
                                    .build());
                        });
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Error running checkMissedHeartbeats: {}", e.getMessage());
        }
    }
}
