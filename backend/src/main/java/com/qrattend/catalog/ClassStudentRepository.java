package com.qrattend.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ClassStudentRepository extends JpaRepository<ClassStudent, ClassStudentId> {

    boolean existsByIdClassIdAndIdStudentId(Long classId, Long studentId);

    long countByIdClassId(Long classId);

    default long countByClassId(Long classId) {
        return countByIdClassId(classId);
    }

    @Query("SELECT cs.id.studentId FROM ClassStudent cs WHERE cs.id.classId = :classId")
    List<Long> findStudentIdsByClassId(@Param("classId") Long classId);

    @Modifying
    @Query("DELETE FROM ClassStudent cs WHERE cs.id.classId = :classId AND cs.id.studentId = :studentId")
    void deleteByClassIdAndStudentId(@Param("classId") Long classId, @Param("studentId") Long studentId);

    @Modifying
    @Query("DELETE FROM ClassStudent cs WHERE cs.id.classId = :classId")
    void deleteByClassId(@Param("classId") Long classId);

    @Modifying
    @Query("DELETE FROM ClassStudent cs WHERE cs.id.studentId = :studentId")
    void deleteByStudentId(@Param("studentId") Long studentId);

    @Query("SELECT cs.id.studentId, cg.name, cg.code FROM ClassGroup cg JOIN ClassStudent cs ON cs.id.classId = cg.id WHERE cs.id.studentId IN :studentIds")
    List<Object[]> findClassNamesByStudentIds(@Param("studentIds") List<Long> studentIds);

    @Query("SELECT cg.name FROM ClassGroup cg JOIN ClassStudent cs ON cs.id.classId = cg.id WHERE cs.id.studentId = :studentId")
    List<String> findClassNamesByStudentId(@Param("studentId") Long studentId);

    @Query("SELECT cg.id FROM ClassGroup cg JOIN ClassStudent cs ON cs.id.classId = cg.id WHERE cs.id.studentId = :studentId")
    List<Long> findClassIdsByStudentId(@Param("studentId") Long studentId);

    boolean existsByIdStudentId(Long studentId);
}

