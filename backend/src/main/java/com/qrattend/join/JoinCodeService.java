package com.qrattend.join;

import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.TimeUtil;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Optional;

/**
 * R2.2 — Sinh và thu hồi mã tham gia 6 chữ số không trùng giữa điểm danh và bài thi đang mở.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class JoinCodeService {

    public static final String KIND_ATTENDANCE = "ATTENDANCE";
    public static final String KIND_EXAM = "EXAM";

    private final ActiveJoinCodeRepository activeJoinCodeRepository;
    private final JdbcTemplate jdbcTemplate;
    private final SecureRandom secureRandom = new SecureRandom();

    @PostConstruct
    public void cleanupOrphanCodesOnStartup() {
        try {
            int delAtt = jdbcTemplate.update(
                    "DELETE a FROM active_join_code a " +
                    "LEFT JOIN attendance_session s ON a.kind = 'ATTENDANCE' AND a.ref_id = s.id " +
                    "WHERE a.kind = 'ATTENDANCE' AND (s.id IS NULL OR s.deleted_at IS NOT NULL OR s.status <> 'OPEN')"
            );
            int delExam = jdbcTemplate.update(
                    "DELETE a FROM active_join_code a " +
                    "LEFT JOIN exam e ON a.kind = 'EXAM' AND a.ref_id = e.id " +
                    "WHERE a.kind = 'EXAM' AND (e.id IS NULL OR e.deleted_at IS NOT NULL OR e.status NOT IN ('PUBLISHED','RUNNING'))"
            );
            if (delAtt > 0 || delExam > 0) {
                log.info("Cleaned up orphan active_join_code rows: attendance={}, exam={}", delAtt, delExam);
            }
        } catch (Exception e) {
            log.warn("Could not cleanup orphan join codes on startup: {}", e.getMessage());
        }
    }

    @Transactional
    public String allocateCode(String kind, Long refId) {
        // Check if this (kind, refId) already has an active code
        Optional<ActiveJoinCode> existing = activeJoinCodeRepository.findByKindAndRefId(kind, refId);
        if (existing.isPresent()) {
            return existing.get().getCode();
        }

        for (int attempt = 0; attempt < 20; attempt++) {
            String code = String.valueOf(100000 + secureRandom.nextInt(900000));
            try {
                jdbcTemplate.update(
                        "INSERT INTO active_join_code (code, kind, ref_id, created_at) VALUES (?, ?, ?, ?)",
                        code, kind, refId, TimeUtil.now()
                );
                return code;
            } catch (DuplicateKeyException ignored) {
                // Retry on primary key or unique(kind, ref_id) collision
                Optional<ActiveJoinCode> raceExisting = activeJoinCodeRepository.findByKindAndRefId(kind, refId);
                if (raceExisting.isPresent()) {
                    return raceExisting.get().getCode();
                }
            }
        }

        throw new AppException(ErrorCode.CONFLICT, "Không thể cấp mã 6 số duy nhất sau 20 lần thử");
    }

    @Transactional
    public void releaseCode(String kind, Long refId) {
        jdbcTemplate.update("DELETE FROM active_join_code WHERE kind = ? AND ref_id = ?", kind, refId);
    }

    @Transactional(readOnly = true)
    public Optional<ActiveJoinCode> findActiveByCode(String code) {
        if (code == null || code.isBlank()) return Optional.empty();
        return activeJoinCodeRepository.findById(code.trim());
    }
}
