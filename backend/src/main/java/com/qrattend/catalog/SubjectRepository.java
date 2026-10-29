package com.qrattend.catalog;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SubjectRepository extends JpaRepository<Subject, Long> {

    Optional<Subject> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);

    boolean existsByFacultyId(Long facultyId);

    @Query("SELECT s FROM Subject s WHERE " +
           "(:facultyId IS NULL OR s.facultyId = :facultyId) AND " +
           "(:credits IS NULL OR s.credits = :credits) AND " +
           "(:q IS NULL OR :q = '' OR LOWER(s.code) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(s.name) LIKE LOWER(CONCAT('%', :q, '%')))")
    Page<Subject> search(@Param("facultyId") Long facultyId,
                         @Param("credits") Integer credits,
                         @Param("q") String q,
                         Pageable pageable);

    @Query("SELECT DISTINCT s.credits FROM Subject s WHERE (:facultyId IS NULL OR s.facultyId = :facultyId) ORDER BY s.credits ASC")
    List<Integer> findFacetCredits(@Param("facultyId") Long facultyId);

    @Query("SELECT DISTINCT s.facultyId FROM Subject s WHERE (:credits IS NULL OR s.credits = :credits)")
    List<Long> findFacetFacultyIds(@Param("credits") Integer credits);

    List<Subject> findByFacultyIdOrderByNameAsc(Long facultyId);

    @Query("SELECT s.facultyId, COUNT(s) FROM Subject s WHERE s.facultyId IN :ids GROUP BY s.facultyId")
    List<Object[]> countByFacultyIds(@Param("ids") java.util.Collection<Long> ids);
}
