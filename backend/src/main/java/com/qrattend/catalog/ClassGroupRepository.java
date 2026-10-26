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
public interface ClassGroupRepository extends JpaRepository<ClassGroup, Long> {

    Optional<ClassGroup> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);

    boolean existsByFacultyId(Long facultyId);

    /**
     * Tìm lớp theo khoa / từ khoá; nếu có term hoặc subjectId thì chỉ giữ lớp mà GV (teacherId)
     * có lớp học phần khớp. EXISTS dừng ngay khi gặp dòng khớp đầu tiên (semi-join), không sinh trùng dòng.
     */
    @Query("SELECT c FROM ClassGroup c WHERE " +
           "(:facultyId IS NULL OR c.facultyId = :facultyId) AND " +
           "(:q IS NULL OR :q = '' OR LOWER(c.code) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(c.name) LIKE LOWER(CONCAT('%', :q, '%'))) AND " +
           "((:term IS NULL AND :subjectId IS NULL) OR EXISTS (" +
           "SELECT 1 FROM CourseSection cs WHERE cs.classId = c.id AND cs.teacherId = :teacherId AND " +
           "(:term IS NULL OR cs.term = :term) AND (:subjectId IS NULL OR cs.subjectId = :subjectId)))")
    Page<ClassGroup> search(@Param("facultyId") Long facultyId,
                            @Param("q") String q,
                            @Param("term") String term,
                            @Param("subjectId") Long subjectId,
                            @Param("teacherId") Long teacherId,
                            Pageable pageable);

    @Query("SELECT new com.qrattend.catalog.dto.FilterOptionDto(c.id, c.code, c.name) FROM ClassGroup c ORDER BY c.code")
    List<com.qrattend.catalog.dto.FilterOptionDto> findAllOptions();

    @Query("SELECT c.facultyId, COUNT(c) FROM ClassGroup c WHERE c.facultyId IN :ids GROUP BY c.facultyId")
    List<Object[]> countByFacultyIds(@Param("ids") java.util.Collection<Long> ids);

    List<ClassGroup> findByFacultyIdOrderByNameAsc(Long facultyId);
}
