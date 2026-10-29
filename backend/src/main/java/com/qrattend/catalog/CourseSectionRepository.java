package com.qrattend.catalog;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.qrattend.catalog.dto.FilterOptionDto;

import java.util.List;
import java.util.Optional;

@Repository
public interface CourseSectionRepository extends JpaRepository<CourseSection, Long> {

    Optional<CourseSection> findByIdAndTeacherId(Long id, Long teacherId);

    boolean existsBySubjectId(Long subjectId);

    boolean existsByClassId(Long classId);

    boolean existsBySubjectIdAndClassIdAndTeacherIdAndTerm(Long subjectId, Long classId, Long teacherId, String term);

    boolean existsBySubjectIdAndClassIdAndTeacherIdAndTermAndIdNot(Long subjectId, Long classId, Long teacherId, String term, Long id);

    @Query("SELECT cs FROM CourseSection cs WHERE cs.teacherId = :teacherId AND " +
           "(:term IS NULL OR :term = '' OR cs.term = :term) AND " +
           "(:subjectId IS NULL OR cs.subjectId = :subjectId) AND " +
           "(:classId IS NULL OR cs.classId = :classId) " +
           "ORDER BY cs.createdAt DESC")
    Page<CourseSection> searchByTeacher(
            @Param("teacherId") Long teacherId,
            @Param("term") String term,
            @Param("subjectId") Long subjectId,
            @Param("classId") Long classId,
            Pageable pageable
    );

    List<CourseSection> findByTeacherIdOrderByCreatedAtDesc(Long teacherId);

    List<CourseSection> findByClassId(Long classId);

    List<CourseSection> findByClassIdIn(List<Long> classIds);

    @Query("SELECT DISTINCT cs.term FROM CourseSection cs WHERE cs.classId = :classId ORDER BY cs.term DESC")
    List<String> findDistinctTermsByClassId(@Param("classId") Long classId);

    // ---------------- Facet (lọc đa chiều) ----------------
    // Mỗi facet tính theo các điều kiện CÒN LẠI, bỏ chính điều kiện của nó (tham số null = bỏ qua điều kiện đó).
    // Chạy trên index ix_cs_teacher + uq_cs + FK(class_id), kết quả nhỏ nên 1 truy vấn / facet là đủ nhanh.

    @Query("SELECT DISTINCT cs.term FROM CourseSection cs, ClassGroup cg " +
           "WHERE cg.id = cs.classId AND cs.teacherId = :teacherId AND " +
           "(:facultyId IS NULL OR cg.facultyId = :facultyId) AND " +
           "(:classId IS NULL OR cs.classId = :classId) AND " +
           "(:subjectId IS NULL OR cs.subjectId = :subjectId) " +
           "ORDER BY cs.term DESC")
    List<String> findFacetTerms(
            @Param("teacherId") Long teacherId,
            @Param("facultyId") Long facultyId,
            @Param("classId") Long classId,
            @Param("subjectId") Long subjectId
    );

    @Query("SELECT DISTINCT new com.qrattend.catalog.dto.FilterOptionDto(s.id, s.code, s.name) " +
           "FROM CourseSection cs, ClassGroup cg, Subject s " +
           "WHERE cg.id = cs.classId AND s.id = cs.subjectId AND cs.teacherId = :teacherId AND " +
           "(:facultyId IS NULL OR cg.facultyId = :facultyId) AND " +
           "(:classId IS NULL OR cs.classId = :classId) AND " +
           "(:term IS NULL OR cs.term = :term) " +
           "ORDER BY s.code")
    List<FilterOptionDto> findFacetSubjects(
            @Param("teacherId") Long teacherId,
            @Param("facultyId") Long facultyId,
            @Param("classId") Long classId,
            @Param("term") String term
    );

    @Query("SELECT DISTINCT new com.qrattend.catalog.dto.FilterOptionDto(cg.id, cg.code, cg.name) " +
           "FROM CourseSection cs, ClassGroup cg " +
           "WHERE cg.id = cs.classId AND cs.teacherId = :teacherId AND " +
           "(:term IS NULL OR cs.term = :term) AND " +
           "(:subjectId IS NULL OR cs.subjectId = :subjectId) " +
           "ORDER BY cg.code")
    List<FilterOptionDto> findFacetClasses(
            @Param("teacherId") Long teacherId,
            @Param("term") String term,
            @Param("subjectId") Long subjectId
    );

    @Query("SELECT DISTINCT cs.classId, s.id, s.code, s.name " +
           "FROM CourseSection cs, Subject s " +
           "WHERE s.id = cs.subjectId AND cs.classId IN :classIds AND cs.teacherId = :teacherId " +
           "ORDER BY s.code ASC")
    List<Object[]> findSubjectsByClassIdsAndTeacherId(@Param("classIds") List<Long> classIds, @Param("teacherId") Long teacherId);

    /** Số lớp dạy của giảng viên thuộc từng khoa (khoa của lớp sinh hoạt). */
    @Query("SELECT cg.facultyId, COUNT(cs) FROM CourseSection cs, ClassGroup cg " +
           "WHERE cg.id = cs.classId AND cs.teacherId = :teacherId GROUP BY cg.facultyId")
    List<Object[]> countSectionsByFaculty(@Param("teacherId") Long teacherId);
}
