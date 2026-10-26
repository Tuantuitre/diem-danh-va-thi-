package com.qrattend.attempt;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AttemptQuestionRepository extends JpaRepository<AttemptQuestion, AttemptQuestionId> {

    List<AttemptQuestion> findByIdAttemptIdOrderByOrderNoAsc(Long attemptId);

    Optional<AttemptQuestion> findByIdAttemptIdAndIdQuestionId(Long attemptId, Long questionId);

    boolean existsByIdAttemptId(Long attemptId);

    void deleteByIdAttemptId(Long attemptId);
}
