package com.qrattend.attendance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AttendanceSessionRepository extends JpaRepository<AttendanceSession, Long> {

    Optional<AttendanceSession> findByIdAndDeletedAtIsNull(Long id);

    Optional<AttendanceSession> findByQrTokenAndDeletedAtIsNull(String qrToken);

    Optional<AttendanceSession> findByJoinCodeAndStatusAndDeletedAtIsNull(String joinCode, String status);

    boolean existsByJoinCodeAndStatusAndDeletedAtIsNull(String joinCode, String status);

    boolean existsByCourseSectionId(Long courseSectionId);

    boolean existsByCourseSectionIdAndSessionNoAndDeletedAtIsNull(Long courseSectionId, Integer sessionNo);

    Optional<AttendanceSession> findByCourseSectionIdAndSessionNo(Long courseSectionId, Integer sessionNo);


    @Query("SELECT s FROM AttendanceSession s WHERE s.courseSectionId = :csId AND s.deletedAt IS NULL " +
           "AND (:status IS NULL OR :status = '' OR s.status = :status) " +
           "ORDER BY s.sessionNo ASC")
    List<AttendanceSession> findByCourseSectionIdAndStatus(
            @Param("csId") Long courseSectionId,
            @Param("status") String status
    );

    @Query("SELECT s FROM AttendanceSession s WHERE s.courseSectionId IN :csIds AND s.deletedAt IS NULL " +
           "AND (:status IS NULL OR :status = '' OR s.status = :status) " +
           "ORDER BY s.createdAt DESC, s.sessionNo DESC")
    List<AttendanceSession> findByCourseSectionIdsAndStatus(
            @Param("csIds") java.util.Collection<Long> courseSectionIds,
            @Param("status") String status
    );

    @Query("SELECT COALESCE(MAX(s.sessionNo), 0) FROM AttendanceSession s WHERE s.courseSectionId = :csId AND s.deletedAt IS NULL")
    Integer findMaxSessionNo(@Param("csId") Long courseSectionId);

    List<AttendanceSession> findByCourseSectionIdAndStatusAndDeletedAtIsNull(Long courseSectionId, String status);
}
