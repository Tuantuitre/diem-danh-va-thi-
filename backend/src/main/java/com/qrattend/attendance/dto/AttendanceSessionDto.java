package com.qrattend.attendance.dto;

import com.qrattend.attendance.AttendanceSession;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AttendanceSessionDto {
    private Long id;
    private Long courseSectionId;

    // Thông tin lớp học phần (điền khi trả về cho giảng viên)
    private Long subjectId;
    private String subjectCode;
    private String subjectName;
    private Long classId;
    private String classCode;
    private String className;
    private String term;
    private Integer totalSessions;

    private Integer sessionNo;
    private String title;
    private String status;
    private String qrToken;
    private String joinCode;
    private Boolean allowManualCode;
    private Boolean qrRotating;
    private String roomLabel;
    private String desktopPolicy;
    private LocalDateTime lateAfter;
    private Boolean geoRequired;
    private BigDecimal geoLat;
    private BigDecimal geoLng;
    private Integer geoRadiusM;
    private Integer geoMaxAccuracyM;
    private LocalDateTime openedAt;
    private LocalDateTime completedAt;
    private LocalDateTime finalizedAt;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // Counters
    private long presentCount;
    private long lateCount;
    private long excusedCount;
    private long unexcusedCount;
    private long pendingCount;
    private long outOfRangeCount;
    private long totalRecords;

    public static AttendanceSessionDto from(AttendanceSession s) {
        return AttendanceSessionDto.builder()
                .id(s.getId())
                .courseSectionId(s.getCourseSectionId())
                .sessionNo(s.getSessionNo())
                .title(s.getTitle())
                .status(s.getStatus())
                .qrToken(s.getQrToken())
                .joinCode(s.getJoinCode())
                .allowManualCode(s.getAllowManualCode())
                .qrRotating(s.getQrRotating())
                .roomLabel(s.getRoomLabel())
                .desktopPolicy(s.getDesktopPolicy())
                .lateAfter(s.getLateAfter())
                .geoRequired(s.getGeoRequired())
                .geoLat(s.getGeoLat())
                .geoLng(s.getGeoLng())
                .geoRadiusM(s.getGeoRadiusM())
                .geoMaxAccuracyM(s.getGeoMaxAccuracyM())
                .openedAt(s.getOpenedAt())
                .completedAt(s.getCompletedAt())
                .finalizedAt(s.getFinalizedAt())
                .createdBy(s.getCreatedBy())
                .createdAt(s.getCreatedAt())
                .updatedAt(s.getUpdatedAt())
                .build();
    }
}
