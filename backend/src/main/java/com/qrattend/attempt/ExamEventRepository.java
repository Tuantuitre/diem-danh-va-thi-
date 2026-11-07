package com.qrattend.attempt;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ExamEventRepository extends JpaRepository<ExamEvent, Long> {

    List<ExamEvent> findByAttemptIdOrderByServerTsAsc(Long attemptId);

    List<ExamEvent> findByExamIdOrderByServerTsDesc(Long examId, Pageable pageable);

    @Query("SELECT e FROM ExamEvent e WHERE e.attemptId = :attemptId AND e.counted = true ORDER BY e.serverTs DESC LIMIT 1")
    Optional<ExamEvent> findLastCountedEvent(@Param("attemptId") Long attemptId);

    long countByAttemptIdAndCountedTrue(Long attemptId);

    long countByExamIdAndCountedTrue(Long examId);

    List<ExamEvent> findByExamIdOrderByServerTsAsc(Long examId);

    void deleteByAttemptId(Long attemptId);
}
