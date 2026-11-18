package com.qrattend.exam;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ExamRepository extends JpaRepository<Exam, Long> {

    boolean existsByCourseSectionId(Long courseSectionId);

    Optional<Exam> findByIdAndDeletedAtIsNull(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Exam e WHERE e.id = :id AND e.deletedAt IS NULL")
    Optional<Exam> findByIdForUpdate(@Param("id") Long id);

    List<Exam> findByCourseSectionIdAndDeletedAtIsNullOrderByCreatedAtDesc(Long courseSectionId);

    List<Exam> findByCourseSectionId(Long courseSectionId);

    List<Exam> findByCourseSectionIdIn(List<Long> courseSectionIds);

    List<Exam> findByCreatedByAndDeletedAtIsNullOrderByCreatedAtDesc(Long createdBy);

    Optional<Exam> findByJoinTokenAndDeletedAtIsNull(String joinToken);

    Optional<Exam> findByJoinCodeAndDeletedAtIsNull(String joinCode);

    boolean existsByJoinCodeAndStatusAndDeletedAtIsNull(String joinCode, String status);

    @Query("SELECT e FROM Exam e WHERE e.deletedAt IS NULL " +
           "AND (:courseSectionId IS NULL OR e.courseSectionId = :courseSectionId) " +
           "AND (:status IS NULL OR e.status = :status) " +
           "AND (:teacherId IS NULL OR e.createdBy = :teacherId) " +
           "AND (:q IS NULL OR LOWER(e.title) LIKE LOWER(CONCAT('%', :q, '%'))) " +
           "ORDER BY e.createdAt DESC")
    List<Exam> searchExams(
            @Param("courseSectionId") Long courseSectionId,
            @Param("status") String status,
            @Param("teacherId") Long teacherId,
            @Param("q") String q
    );
}
