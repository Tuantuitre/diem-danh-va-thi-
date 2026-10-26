package com.qrattend.activity;

import java.time.LocalDateTime;

public record ActivityLogDto(
        Long id,
        Long userId,
        String username,
        String role,
        String action,
        String entityType,
        Long entityId,
        String detail,
        String ipAddress,
        String userAgent,
        LocalDateTime createdAt
) {
    public static ActivityLogDto fromEntity(ActivityLog log) {
        return new ActivityLogDto(
                log.getId(),
                log.getUserId(),
                log.getUsername(),
                log.getRole(),
                log.getAction(),
                log.getEntityType(),
                log.getEntityId(),
                log.getDetail(),
                log.getIpAddress(),
                log.getUserAgent(),
                log.getCreatedAt()
        );
    }
}
