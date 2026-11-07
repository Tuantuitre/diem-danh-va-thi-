package com.qrattend.attempt;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ExamMessageRepository extends JpaRepository<ExamMessage, Long> {

    List<ExamMessage> findByAttemptIdOrderByCreatedAtDesc(Long attemptId);

    List<ExamMessage> findByAttemptIdAndAckAtIsNullOrderByCreatedAtDesc(Long attemptId);

    List<ExamMessage> findByExamIdOrderByCreatedAtDesc(Long examId);

    void deleteByAttemptId(Long attemptId);
}
