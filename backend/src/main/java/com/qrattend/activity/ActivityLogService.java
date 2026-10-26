package com.qrattend.activity;

import com.qrattend.common.PageResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class ActivityLogService {

    private final ActivityLogRepository activityLogRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Long userId, String username, String role, String action,
                       String entityType, Long entityId, String detail) {
        try {
            String ip = extractClientIp();
            String ua = extractUserAgent();
            ActivityLog logEntry = ActivityLog.builder()
                    .userId(userId != null ? userId : 0L)
                    .username(username != null ? username : "anonymous")
                    .role(role != null ? role : "UNKNOWN")
                    .action(action)
                    .entityType(entityType)
                    .entityId(entityId)
                    .detail(detail)
                    .ipAddress(ip)
                    .userAgent(ua)
                    .build();
            activityLogRepository.save(logEntry);
        } catch (Exception ex) {
            log.error("Failed to write activity log: action={}, error={}", action, ex.getMessage());
        }
    }

    public PageResponse<ActivityLogDto> searchLogs(String role, String action, String q,
                                                   LocalDate fromDate, LocalDate toDate, Pageable pageable) {
        LocalDateTime fromTime = fromDate != null ? fromDate.atStartOfDay() : null;
        LocalDateTime toTime = toDate != null ? toDate.atTime(LocalTime.MAX) : null;
        String queryStr = (q != null && !q.isBlank()) ? q.trim() : null;
        String roleFilter = (role != null && !role.isBlank()) ? role.trim() : null;
        String actionFilter = (action != null && !action.isBlank()) ? action.trim() : null;

        Page<ActivityLog> page = activityLogRepository.searchLogs(roleFilter, actionFilter, queryStr, fromTime, toTime, pageable);
        return PageResponse.of(page, ActivityLogDto::fromEntity);
    }

    public PageResponse<ActivityLogDto> getLoginHistory(String q, Pageable pageable) {
        String queryStr = (q != null && !q.isBlank()) ? q.trim() : null;
        Page<ActivityLog> page = activityLogRepository.searchLoginHistory(queryStr, pageable);
        return PageResponse.of(page, ActivityLogDto::fromEntity);
    }

    private String extractClientIp() {
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs == null) return "127.0.0.1";
            HttpServletRequest request = attrs.getRequest();
            String xForwardedFor = request.getHeader("X-Forwarded-For");
            if (xForwardedFor != null && !xForwardedFor.isBlank()) {
                return xForwardedFor.split(",")[0].trim();
            }
            return request.getRemoteAddr();
        } catch (Exception e) {
            return "127.0.0.1";
        }
    }

    private String extractUserAgent() {
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs == null) return "Unknown";
            String ua = attrs.getRequest().getHeader("User-Agent");
            if (ua != null && ua.length() > 255) {
                return ua.substring(0, 255);
            }
            return ua != null ? ua : "Unknown";
        } catch (Exception e) {
            return "Unknown";
        }
    }
}
