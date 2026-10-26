package com.qrattend.attendance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {

    Optional<AttendanceRecord> findBySessionIdAndStudentCodeIgnoreCase(Long sessionId, String studentCode);

    boolean existsBySessionIdAndStudentCodeIgnoreCase(Long sessionId, String studentCode);

    List<AttendanceRecord> findBySessionIdOrderByStudentCodeAsc(Long sessionId);

    List<AttendanceRecord> findBySessionIdAndStatusOrderByStudentCodeAsc(Long sessionId, String status);

    @Query("SELECT r.id FROM AttendanceRecord r WHERE r.sessionId = :sessionId AND r.status = 'PENDING'")
    List<Long> findPendingRecordIds(@Param("sessionId") Long sessionId);

    long countBySessionId(Long sessionId);

    long countBySessionIdAndStatus(Long sessionId, String status);

    @Query("SELECT COUNT(r) > 0 FROM AttendanceRecord r WHERE r.sessionId = :sessionId AND r.deviceId = :deviceId AND LOWER(r.studentCode) <> LOWER(:studentCode)")
    boolean existsOtherStudentWithSameDevice(
            @Param("sessionId") Long sessionId,
            @Param("deviceId") String deviceId,
            @Param("studentCode") String studentCode
    );

    @Modifying
    @Query("DELETE FROM AttendanceRecord r WHERE r.sessionId = :sessionId AND r.source = 'AUTO_ABSENT'")
    void deleteAutoAbsentRecords(@Param("sessionId") Long sessionId);

    @Modifying
    @Query("DELETE FROM AttendanceRecord r WHERE r.sessionId = :sessionId")
    void deleteBySessionId(@Param("sessionId") Long sessionId);

    List<AttendanceRecord> findBySessionIdIn(List<Long> sessionIds);


    @Query("SELECT r FROM AttendanceRecord r WHERE r.sessionId IN :sessionIds AND r.studentCode = :studentCode")
    List<AttendanceRecord> findBySessionIdsAndStudentCode(
            @Param("sessionIds") List<Long> sessionIds,
            @Param("studentCode") String studentCode
    );
}
