package com.qrattend.attempt;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ExamAttemptRepository extends JpaRepository<ExamAttempt, Long> {

    Optional<ExamAttempt> findByExamIdAndStudentCode(Long examId, String studentCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM ExamAttempt a WHERE a.id = :id")
    Optional<ExamAttempt> findByIdForUpdate(@Param("id") Long id);

    @Query(value = "SELECT * FROM exam_attempt WHERE token_hash = :tokenHash LIMIT 1", nativeQuery = true)
    Optional<ExamAttempt> findByTokenHash(@Param("tokenHash") String tokenHash);

    Optional<ExamAttempt> findByExamIdAndLookupCode(Long examId, String lookupCode);

    List<ExamAttempt> findByExamIdOrderByJoinedAtAsc(Long examId);

    List<ExamAttempt> findByExamId(Long examId);

    List<ExamAttempt> findByExamIdIn(List<Long> examIds);

    List<ExamAttempt> findByExamIdAndStatus(Long examId, String status);

    @Query("SELECT a FROM ExamAttempt a WHERE a.examId = :examId AND a.status = :status ORDER BY a.id ASC")
    List<ExamAttempt> findByExamIdAndStatusOrderByIdAsc(@Param("examId") Long examId, @Param("status") String status);

    @Query("SELECT a FROM ExamAttempt a WHERE a.status = :status AND a.expiresAt <= :time ORDER BY a.id ASC")
    List<ExamAttempt> findByStatusAndExpiresAtLessThanEqual(@Param("status") String status, @Param("time") LocalDateTime time);

    @Query("SELECT a FROM ExamAttempt a WHERE a.status = :status AND a.online = true AND a.lastHeartbeatAt < :threshold ORDER BY a.id ASC")
    List<ExamAttempt> findByStatusAndOnlineTrueAndLastHeartbeatAtLessThan(@Param("status") String status, @Param("threshold") LocalDateTime threshold);

    @Modifying
    @Query("UPDATE ExamAttempt a SET a.lastHeartbeatAt = :now, a.online = true WHERE a.id = :id AND a.status IN ('JOINED','IN_PROGRESS')")
    int updateHeartbeatAtomic(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Modifying
    @Query("UPDATE ExamAttempt a SET a.violationCount = a.violationCount + :delta WHERE a.id = :id")
    int incrementViolationCountAtomic(@Param("id") Long id, @Param("delta") int delta);

    @Modifying
    @Query("UPDATE ExamAttempt a SET a.online = false WHERE a.id = :id AND a.online = true")
    int markOfflineAtomic(@Param("id") Long id);

    int countByExamId(Long examId);

    int countByExamIdAndStatus(Long examId, String status);

    int countByExamIdAndOnlineTrue(Long examId);

    Optional<ExamAttempt> findByStudentCodeAndLookupCode(String studentCode, String lookupCode);

    List<ExamAttempt> findByExamIdOrderByStudentCodeAsc(Long examId);

    int countByExamIdAndGradingStatus(Long examId, String gradingStatus);

    List<ExamAttempt> findByExamIdAndStatusAndGradingStatus(Long examId, String status, String gradingStatus);
}
