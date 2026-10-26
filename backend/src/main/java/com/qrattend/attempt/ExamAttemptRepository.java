package com.qrattend.attempt;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ExamAttemptRepository extends JpaRepository<ExamAttempt, Long> {

    Optional<ExamAttempt> findByExamIdAndStudentCode(Long examId, String studentCode);

    Optional<ExamAttempt> findByTokenHash(String tokenHash);

    Optional<ExamAttempt> findByExamIdAndLookupCode(Long examId, String lookupCode);

    List<ExamAttempt> findByExamIdOrderByJoinedAtAsc(Long examId);

    List<ExamAttempt> findByExamId(Long examId);

    List<ExamAttempt> findByExamIdIn(List<Long> examIds);

    List<ExamAttempt> findByExamIdAndStatus(Long examId, String status);

    List<ExamAttempt> findByStatusAndExpiresAtLessThanEqual(String status, LocalDateTime time);

    List<ExamAttempt> findByStatusAndOnlineTrueAndLastHeartbeatAtLessThan(String status, LocalDateTime threshold);

    int countByExamId(Long examId);

    int countByExamIdAndStatus(Long examId, String status);

    int countByExamIdAndOnlineTrue(Long examId);

    Optional<ExamAttempt> findByStudentCodeAndLookupCode(String studentCode, String lookupCode);

    List<ExamAttempt> findByExamIdOrderByStudentCodeAsc(Long examId);

    int countByExamIdAndGradingStatus(Long examId, String gradingStatus);

    List<ExamAttempt> findByExamIdAndStatusAndGradingStatus(Long examId, String status, String gradingStatus);
}
