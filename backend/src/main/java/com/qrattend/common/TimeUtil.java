package com.qrattend.common;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public final class TimeUtil {

    public static final ZoneId ZONE_VN = ZoneId.of("Asia/Ho_Chi_Minh");
    public static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private TimeUtil() {
    }

    public static LocalDateTime now() {
        return LocalDateTime.now(ZONE_VN);
    }

    public static OffsetDateTime nowOffset() {
        return OffsetDateTime.now(ZONE_VN);
    }

    public static String nowIso() {
        return formatIso(nowOffset());
    }

    public static String formatIso(LocalDateTime dateTime) {
        if (dateTime == null) {
            return null;
        }
        return dateTime.atZone(ZONE_VN).toOffsetDateTime().format(ISO_FORMATTER);
    }

    public static String formatIso(OffsetDateTime offsetDateTime) {
        if (offsetDateTime == null) {
            return null;
        }
        return offsetDateTime.format(ISO_FORMATTER);
    }

    public static String formatIso(Instant instant) {
        if (instant == null) {
            return null;
        }
        return instant.atZone(ZONE_VN).toOffsetDateTime().format(ISO_FORMATTER);
    }

    public static LocalDateTime toLocalDateTime(OffsetDateTime offsetDateTime) {
        if (offsetDateTime == null) {
            return null;
        }
        return offsetDateTime.atZoneSameInstant(ZONE_VN).toLocalDateTime();
    }
}
