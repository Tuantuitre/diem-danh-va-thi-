package com.qrattend.common;

import com.qrattend.attempt.ExamAttempt;
import java.math.BigDecimal;

/**
 * S8: Nguồn điểm duy nhất cho toàn hệ thống
 * Điểm hiển thị = total_score CHỈ KHI status = 'SUBMITTED'; ngược lại là null.
 * Tuyệt đối không tự động ép null thành 0.00.
 */
public final class ScoreResolver {

    private ScoreResolver() {}

    public static BigDecimal resolveDisplayScore(ExamAttempt attempt) {
        if (attempt == null) return null;
        if (!"SUBMITTED".equals(attempt.getStatus())) {
            return null;
        }
        return attempt.getTotalScore();
    }

    public static BigDecimal resolveDisplayScore(String status, BigDecimal totalScore) {
        if (!"SUBMITTED".equals(status)) {
            return null;
        }
        return totalScore;
    }

    public static boolean hasValidSubmittedScore(ExamAttempt attempt) {
        return attempt != null && "SUBMITTED".equals(attempt.getStatus()) && attempt.getTotalScore() != null;
    }
}
