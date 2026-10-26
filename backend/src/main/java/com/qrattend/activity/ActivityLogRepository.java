package com.qrattend.activity;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long>, JpaSpecificationExecutor<ActivityLog> {

    @Query("SELECT a FROM ActivityLog a WHERE " +
           "(:role IS NULL OR a.role = :role) AND " +
           "(:action IS NULL OR a.action = :action) AND " +
           "(:q IS NULL OR LOWER(a.username) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(a.detail) LIKE LOWER(CONCAT('%', :q, '%'))) AND " +
           "(:fromTime IS NULL OR a.createdAt >= :fromTime) AND " +
           "(:toTime IS NULL OR a.createdAt <= :toTime)")
    Page<ActivityLog> searchLogs(
            @Param("role") String role,
            @Param("action") String action,
            @Param("q") String q,
            @Param("fromTime") LocalDateTime fromTime,
            @Param("toTime") LocalDateTime toTime,
            Pageable pageable
    );

    @Query("SELECT a FROM ActivityLog a WHERE " +
           "a.action IN ('LOGIN', 'LOGIN_FAILED', 'LOGOUT') AND " +
           "(:q IS NULL OR LOWER(a.username) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(a.ipAddress) LIKE LOWER(CONCAT('%', :q, '%')))")
    Page<ActivityLog> searchLoginHistory(@Param("q") String q, Pageable pageable);
}
