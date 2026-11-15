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
public interface StudentRepository extends JpaRepository<Student, Long> {

    Optional<Student> findByStudentCodeIgnoreCase(String studentCode);

    boolean existsByStudentCodeIgnoreCase(String studentCode);

    boolean existsByStudentCodeIgnoreCaseAndIdNot(String studentCode, Long id);

    /**
     * Lọc sinh viên theo khóa / lớp / học kỳ / môn. Sinh viên thuộc lớp (class_student) và lớp đó có lớp học phần
     * của GV (teacherId) khớp học kỳ + môn. Khi chọn cả lớp thì lớp học phần phải đúng lớp đó.
     */
    @Query("SELECT s FROM Student s WHERE " +
           "(:q IS NULL OR :q = '' " +
           "OR LOWER(s.studentCode) LIKE LOWER(CONCAT('%', :q, '%')) " +
           "OR LOWER(s.fullName) LIKE LOWER(CONCAT('%', :q, '%')) " +
           "OR LOWER(s.email) LIKE LOWER(CONCAT('%', :q, '%'))) AND " +
           "(:cohort IS NULL OR (:cohort = -1 AND s.cohort IS NULL) OR CAST(s.cohort AS integer) = :cohort) AND " +
           "(:classId IS NULL OR EXISTS (SELECT 1 FROM ClassStudent a WHERE a.id.studentId = s.id AND a.id.classId = :classId)) AND " +
           "((:term IS NULL AND :subjectId IS NULL) OR EXISTS (" +
           "SELECT 1 FROM ClassStudent b, CourseSection cs WHERE b.id.studentId = s.id AND cs.classId = b.id.classId AND " +
           "cs.teacherId = :teacherId AND (:classId IS NULL OR b.id.classId = :classId) AND " +
           "(:term IS NULL OR cs.term = :term) AND (:subjectId IS NULL OR cs.subjectId = :subjectId)))")
    Page<Student> search(@Param("q") String q,
                         @Param("cohort") Integer cohort,
                         @Param("classId") Long classId,
                         @Param("term") String term,
                         @Param("subjectId") Long subjectId,
                         @Param("teacherId") Long teacherId,
                         Pageable pageable);

    @Query("SELECT DISTINCT CAST(s.cohort AS integer) FROM Student s WHERE s.cohort IS NOT NULL ORDER BY s.cohort DESC")
    List<Integer> findDistinctCohorts();

    @Query("SELECT COUNT(s) FROM Student s WHERE s.cohort IS NULL")
    long countStudentsWithoutCohort();

    @Query("SELECT DISTINCT cs.id.classId FROM ClassStudent cs, Student s WHERE cs.id.studentId = s.id AND ((:cohort = -1 AND s.cohort IS NULL) OR CAST(s.cohort AS integer) = :cohort)")
    List<Long> findClassIdsByCohort(@Param("cohort") Integer cohort);

    @Query("SELECT DISTINCT cs.id.classId, CAST(s.cohort AS integer) " +
           "FROM ClassStudent cs, Student s " +
           "WHERE cs.id.studentId = s.id AND cs.id.classId IN :classIds")
    List<Object[]> findDistinctClassIdAndCohortByClassIdIn(@Param("classIds") java.util.Collection<Long> classIds);

    @Query("SELECT s FROM Student s WHERE s.id IN " +
           "(SELECT cs.id.studentId FROM ClassStudent cs WHERE cs.id.classId = :classId) " +
           "ORDER BY s.studentCode ASC")
    List<Student> findByClassId(@Param("classId") Long classId);

    @Query("SELECT s FROM Student s WHERE s.studentCode IN :studentCodes")
    List<Student> findByStudentCodeIn(@Param("studentCodes") List<String> studentCodes);
}
