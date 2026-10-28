package com.qrattend.attendance;

import lombok.Builder;
import lombok.Getter;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class GeoService {

    private static final double EARTH_RADIUS_METERS = 6371000.0;

    /**
     * Cờ ghi vào {@code attendance_record.flags} (cộng dồn) / {@code exam_attempt.geo_flag} ({@code VARCHAR(20)} — cờ dài
     * nhất {@link #FLAG_OUT_OF_RANGE_NEAR} có 17 ký tự). Luôn so khớp NGUYÊN cờ (xem {@link RecordFlags#contains}), không
     * dùng {@code contains("OUT_OF_RANGE")} vì đó là tiền tố của {@link #FLAG_OUT_OF_RANGE_NEAR}.
     */
    public static final String FLAG_NO_GPS = "NO_GPS";
    public static final String FLAG_LOW_ACCURACY = "LOW_ACCURACY";
    public static final String FLAG_OUT_OF_RANGE_NEAR = "OUT_OF_RANGE_NEAR";
    public static final String FLAG_OUT_OF_RANGE = "OUT_OF_RANGE";

    /** Vùng đệm GPS (D13, R1.6): chủ dự án chốt dung sai không quá gấp đôi bán kính. */
    public static final int NEAR_ZONE_FACTOR = 2;

    public enum LocationStatus {
        /** {@code d ≤ r} */
        OK,
        /** {@code r < d ≤ 2r} — vùng đệm: điểm danh → PENDING, thi → HOLD (GV quyết). */
        OUT_OF_RANGE_NEAR,
        /** {@code d > 2r} — điểm danh → UNEXCUSED, thi → HOLD. */
        OUT_OF_RANGE,
        MISSING,
        INACCURATE
    }

    @Getter
    @Builder
    public static class LocationEvaluation {
        private final LocationStatus status;
        private final Integer distanceM;
        private final String flag;
        private final String warning;
    }

    /**
     * Calculates distance in meters between two coordinates using Haversine formula.
     */
    public double haversine(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);

        double radLat1 = Math.toRadians(lat1);
        double radLat2 = Math.toRadians(lat2);

        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.sin(dLng / 2) * Math.sin(dLng / 2) * Math.cos(radLat1) * Math.cos(radLat2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));

        return EARTH_RADIUS_METERS * c;
    }

    /**
     * Đánh giá vị trí SV so với geofence. Thứ tự xét (docs/02 §7.2), {@code r} = {@code radiusM},
     * {@code A} = {@code maxAccuracyM}, {@code d} = khoảng cách làm tròn đến mét (đúng số SV nhìn thấy):
     * <ol>
     *   <li>thiếu toạ độ → {@link LocationStatus#MISSING}</li>
     *   <li>{@code accuracy > A} → {@link LocationStatus#INACCURATE} (bằng {@code A} vẫn đạt)</li>
     *   <li>chưa đặt toạ độ lớp → {@link LocationStatus#OK}</li>
     *   <li>{@code d ≤ r} → {@link LocationStatus#OK}</li>
     *   <li>{@code r < d ≤ 2r} → {@link LocationStatus#OUT_OF_RANGE_NEAR}</li>
     *   <li>{@code d > 2r} → {@link LocationStatus#OUT_OF_RANGE}</li>
     * </ol>
     * {@code desktop_policy=RELAXED} (R3.3, A24) chỉ nới {@code A} lên 150 m do NGƯỜI GỌI truyền vào; các ngưỡng khoảng
     * cách {@code r}/{@code 2r} luôn giữ nguyên.
     */
    public LocationEvaluation evaluate(
            BigDecimal classLat,
            BigDecimal classLng,
            int radiusM,
            int maxAccuracyM,
            BigDecimal studentLat,
            BigDecimal studentLng,
            Integer accuracyM
    ) {
        // Case 1: Missing GPS coordinates
        if (studentLat == null || studentLng == null) {
            return LocationEvaluation.builder()
                    .status(LocationStatus.MISSING)
                    .distanceM(null)
                    .flag(FLAG_NO_GPS)
                    .warning("Chưa xác minh được vị trí nên điểm danh của bạn đang chờ giảng viên xác nhận. Bật GPS và thử lại để được ghi nhận ngay.")
                    .build();
        }

        // Case 2: Inaccurate GPS (accuracy > max allowed accuracy)
        if (accuracyM != null && accuracyM > maxAccuracyM) {
            return LocationEvaluation.builder()
                    .status(LocationStatus.INACCURATE)
                    .distanceM(null)
                    .flag(FLAG_LOW_ACCURACY)
                    .warning("Sai số định vị thiết bị quá lớn (" + accuracyM + "m > " + maxAccuracyM + "m). Vui lòng ra vị trí thoáng hoặc bật chế độ chính xác cao và thử lại.")
                    .build();
        }

        // If classroom coordinates are not configured, treat as OK
        if (classLat == null || classLng == null) {
            return LocationEvaluation.builder()
                    .status(LocationStatus.OK)
                    .distanceM(0)
                    .flag(null)
                    .warning(null)
                    .build();
        }

        // Compute distance
        double dist = haversine(classLat.doubleValue(), classLng.doubleValue(),
                studentLat.doubleValue(), studentLng.doubleValue());
        int distanceM = (int) Math.round(dist);

        // Case 3: Within geofence radius  (d ≤ r)
        if (distanceM <= radiusM) {
            return LocationEvaluation.builder()
                    .status(LocationStatus.OK)
                    .distanceM(distanceM)
                    .flag(null)
                    .warning(null)
                    .build();
        }

        // Case 4: Buffer zone  (r < d ≤ 2r) — không tự phạt, để giảng viên quyết định (R1.6)
        if (distanceM <= radiusM * NEAR_ZONE_FACTOR) {
            return LocationEvaluation.builder()
                    .status(LocationStatus.OUT_OF_RANGE_NEAR)
                    .distanceM(distanceM)
                    .flag(FLAG_OUT_OF_RANGE_NEAR)
                    .warning("Bạn hơi xa vị trí lớp (" + distanceM + " m, cho phép " + radiusM + " m); điểm danh đang chờ giảng viên xác nhận.")
                    .build();
        }

        // Case 5: Far outside  (d > 2r)
        return LocationEvaluation.builder()
                .status(LocationStatus.OUT_OF_RANGE)
                .distanceM(distanceM)
                .flag(FLAG_OUT_OF_RANGE)
                .warning("Bạn cách lớp " + distanceM + "m (cho phép " + radiusM + "m) nên bị ghi vắng. Nếu đang ở trong lớp, hãy bật GPS chính xác cao và điểm danh lại.")
                .build();
    }
}
