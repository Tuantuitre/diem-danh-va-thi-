package com.qrattend.attendance;

import lombok.Builder;
import lombok.Getter;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class GeoService {

    private static final double EARTH_RADIUS_METERS = 6371000.0;

    public enum LocationStatus {
        OK,
        OUT_OF_RANGE_NEAR,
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
     * Evaluates student's check-in location against classroom geofence with buffer zone (R1.6):
     * - d <= r       -> OK
     * - r < d <= 2r  -> OUT_OF_RANGE_NEAR (PENDING / HOLD)
     * - d > 2r       -> OUT_OF_RANGE (UNEXCUSED / HOLD)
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
                    .flag("NO_GPS")
                    .warning("Chưa xác minh được vị trí nên điểm danh của bạn đang chờ giảng viên xác nhận. Bật GPS và thử lại để được ghi nhận ngay.")
                    .build();
        }

        // Case 2: Inaccurate GPS (accuracy > max allowed accuracy)
        if (accuracyM != null && accuracyM > maxAccuracyM) {
            return LocationEvaluation.builder()
                    .status(LocationStatus.INACCURATE)
                    .distanceM(null)
                    .flag("LOW_ACCURACY")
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

        // Case 3: Within geofence radius (d <= r)
        if (distanceM <= radiusM) {
            return LocationEvaluation.builder()
                    .status(LocationStatus.OK)
                    .distanceM(distanceM)
                    .flag(null)
                    .warning(null)
                    .build();
        }

        // Case 4: Within buffer zone (r < d <= 2r) -> PENDING / HOLD
        if (distanceM <= radiusM * 2) {
            return LocationEvaluation.builder()
                    .status(LocationStatus.OUT_OF_RANGE_NEAR)
                    .distanceM(distanceM)
                    .flag("OUT_OF_RANGE_NEAR")
                    .warning("Bạn hơi xa vị trí lớp (" + distanceM + " m, cho phép " + radiusM + " m); điểm danh đang chờ giảng viên xác nhận.")
                    .build();
        }

        // Case 5: Beyond buffer zone (d > 2r) -> UNEXCUSED / HOLD
        return LocationEvaluation.builder()
                .status(LocationStatus.OUT_OF_RANGE)
                .distanceM(distanceM)
                .flag("OUT_OF_RANGE")
                .warning("Bạn cách lớp " + distanceM + " m (cho phép " + radiusM + " m) nên bị ghi vắng. Nếu đang trong lớp, hãy bật GPS chính xác cao và điểm danh lại.")
                .build();
    }
}
