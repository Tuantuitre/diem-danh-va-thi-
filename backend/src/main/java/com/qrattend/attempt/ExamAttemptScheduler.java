package com.qrattend.attempt;

import com.qrattend.common.TimeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExamAttemptScheduler {

    private final ExamAttemptRepository examAttemptRepository;
    private final ExamAttemptService examAttemptService;
    private final ExamRealtimePublisher realtimePublisher;

    @Scheduled(fixedDelay = 5000)
    public void autoSubmitExpiredAttempts() {
        try {
            List<ExamAttempt> expiredList = examAttemptRepository
                    .findByStatusAndExpiresAtLessThanEqual("IN_PROGRESS", TimeUtil.now());

            for (ExamAttempt attempt : expiredList) {
                log.info("Auto-submitting expired attempt id={} for student={}", attempt.getId(), attempt.getStudentCode());
                try {
                    examAttemptService.submitExam(attempt, "TIME_UP");
                    realtimePublisher.sendForceSubmit(attempt.getId(), "TIME_UP");
                } catch (Exception e) {
                    log.error("Failed to auto-submit attempt id={}: {}", attempt.getId(), e.getMessage());
                }
            }
        } catch (Exception e) {
            log.warn("Error running autoSubmitExpiredAttempts: {}", e.getMessage());
        }
    }

    @Scheduled(fixedDelay = 10000)
    public void checkMissedHeartbeats() {
        try {
            java.time.LocalDateTime threshold = TimeUtil.now().minusSeconds(20);
            List<ExamAttempt> staleAttempts = examAttemptRepository
                    .findByStatusAndOnlineTrueAndLastHeartbeatAtLessThan("IN_PROGRESS", threshold);

            for (ExamAttempt a : staleAttempts) {
                a.setOnline(false);
                examAttemptRepository.save(a);
                realtimePublisher.publishAttemptUpdated(a.getExamId(), examAttemptService.toLobbyDto(a));
            }
        } catch (Exception e) {
            log.warn("Error running checkMissedHeartbeats: {}", e.getMessage());
        }
    }
}
