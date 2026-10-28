package com.qrattend.attendance.dto;

import com.qrattend.attendance.AttendanceRecord;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AttendanceRecordDto {
    private Long id;
    private Long sessionId;
    private Long studentId;
    private String studentCode;
    private String fullName;
    private String status;
    private String source;
    private LocalDateTime checkedInAt;
    private String deviceId;
    private String deviceClass;
    private String faceStatus;
    private String ipAddress;
    private BigDecimal lat;
    private BigDecimal lng;
    private Integer accuracyM;
    private Integer distanceM;
    private String flags;
    private String note;
    private Long updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static AttendanceRecordDto from(AttendanceRecord r) {
        return AttendanceRecordDto.builder()
                .id(r.getId())
                .sessionId(r.getSessionId())
                .studentId(r.getStudentId())
                .studentCode(r.getStudentCode())
                .fullName(r.getFullName())
                .status(r.getStatus())
                .source(r.getSource())
                .checkedInAt(r.getCheckedInAt())
                .deviceId(r.getDeviceId())
                .deviceClass(r.getDeviceClass())
                .faceStatus(r.getFaceStatus())
                .ipAddress(r.getIpAddress())
                .lat(r.getLat())
                .lng(r.getLng())
                .accuracyM(r.getAccuracyM())
                .distanceM(r.getDistanceM())
                .flags(r.getFlags())
                .note(r.getNote())
                .updatedBy(r.getUpdatedBy())
                .createdAt(r.getCreatedAt())
                .updatedAt(r.getUpdatedAt())
                .build();
    }
}
