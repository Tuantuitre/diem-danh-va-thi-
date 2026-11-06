package com.qrattend.attendance.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public class PublicAttendanceDtos {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CheckInRequest {
        @NotBlank(message = "Mã sinh viên không được để trống")
        private String studentCode;

        @NotBlank(message = "Họ và tên không được để trống")
        private String fullName;

        private String deviceId;
        private BigDecimal lat;
        private BigDecimal lng;
        private Integer accuracyM;

        @JsonProperty("checkInTicket")
        @JsonAlias({"ticket", "checkInTicket", "checkinTicket"})
        private String checkInTicket;

        private String faceImage;
        private String captureNonce;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CheckInResponse {
        private String status; // PRESENT | LATE | UNEXCUSED | PENDING
        private LocalDateTime checkedInAt;
        private String studentCode;
        private String fullName;
        private String locationStatus; // OK | OUT_OF_RANGE_NEAR | OUT_OF_RANGE | MISSING | INACCURATE
        private Integer distanceM;
        private String warning;
        private String faceStatus; // NONE | ENROLLED | VERIFIED | MISMATCH | MISSING | EXEMPT
        private String flags;
        private Boolean alreadyCheckedIn;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SessionQrResponse {
        private String joinUrl;
        private String joinCode;
        private String qrToken;
        private Boolean qrRotating;
        private Integer qrRotateSeconds;
        private Long validUntilEpochSec;
        private Boolean allowManualCode;
        private String roomLabel;
        private String warning;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PublicSessionInfoResponse {
        private Long id;
        private String courseName;
        private String className;
        private Integer sessionNo;
        private String title;
        private String status;
        private Boolean geoRequired;
        private Integer geoRadiusM;
        private String roomLabel;
        private String desktopPolicy;
        private Boolean faceEnabled;
        @JsonProperty("checkInTicket")
        private String checkInTicket;

        @JsonProperty("checkinTicket")
        public String getCheckinTicket() {
            return this.checkInTicket;
        }

        private String captureNonce;
        private LocalDateTime serverNow;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AttendanceSummaryResponse {
        private Long courseSectionId;
        private Integer totalSessions;
        private BigDecimal maxAbsentPercent;
        private Boolean countExcusedInBan;
        private BigDecimal attendanceBaseScore;
        private int finalizedSessionCount;
        private List<StudentAttendanceSummaryDto> students;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class StudentAttendanceSummaryDto {
        private Long studentId;
        private String studentCode;
        private String fullName;
        private int presentCount;
        private int lateCount;
        private int excusedCount;
        private int unexcusedCount;
        private BigDecimal penaltyTotal;
        private BigDecimal attendanceScore;
        private String warningLevel; // GREEN | YELLOW | RED
        private boolean examBanned;
        private String banOverrideReason;
    }
}
