package com.qrattend.attempt;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AttemptAnswerRepository extends JpaRepository<AttemptAnswer, Long> {

    List<AttemptAnswer> findByAttemptId(Long attemptId);

    Optional<AttemptAnswer> findByAttemptIdAndQuestionId(Long attemptId, Long questionId);

    int countByAttemptId(Long attemptId);

    void deleteByAttemptId(Long attemptId);

    /**
     * R4.2 & R6.3 — Atomic upsert cho attempt_answer có kiểm tra client_seq chống ghi đè bởi gói tin cũ đến muộn.
     */
    @Modifying
    @Query(
            value = "INSERT INTO attempt_answer (attempt_id, question_id, selected_option_ids, essay_text, client_seq, answered_at) " +
                    "VALUES (:attemptId, :questionId, :selectedOptionIds, :essayText, :clientSeq, NOW(3)) " +
                    "ON DUPLICATE KEY UPDATE " +
                    "selected_option_ids = IF(:clientSeq >= client_seq, VALUES(selected_option_ids), selected_option_ids), " +
                    "essay_text = IF(:clientSeq >= client_seq, VALUES(essay_text), essay_text), " +
                    "answered_at = IF(:clientSeq >= client_seq, NOW(3), answered_at), " +
                    "client_seq = GREATEST(client_seq, :clientSeq)",
            nativeQuery = true
    )
    int upsertAnswerWithClientSeq(
            @Param("attemptId") Long attemptId,
            @Param("questionId") Long questionId,
            @Param("selectedOptionIds") String selectedOptionIds,
            @Param("essayText") String essayText,
            @Param("clientSeq") int clientSeq
    );
}
