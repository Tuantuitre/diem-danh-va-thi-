package com.qrattend.exam;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface QuestionOptionRepository extends JpaRepository<QuestionOption, Long> {

    List<QuestionOption> findByQuestionIdOrderByOrderNoAsc(Long questionId);

    List<QuestionOption> findByQuestionIdInOrderByOrderNoAsc(List<Long> questionIds);

    void deleteByQuestionId(Long questionId);

    void deleteByQuestionIdIn(List<Long> questionIds);

    @org.springframework.data.jpa.repository.Query("SELECT o FROM QuestionOption o WHERE o.questionId IN (SELECT q.id FROM Question q WHERE q.examId = :examId)")
    List<QuestionOption> findByExamId(@org.springframework.data.repository.query.Param("examId") Long examId);
}
