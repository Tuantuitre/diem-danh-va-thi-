package com.qrattend.attendance;

import com.qrattend.attendance.GeoService.LocationEvaluation;
import com.qrattend.attendance.GeoService.LocationStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

class GeoServiceTest {

    private GeoService geoService;

    // Center coordinates (e.g. Hanoi University of Science and Technology)
    private final BigDecimal classLat = new BigDecimal("21.005000");
    private final BigDecimal classLng = new BigDecimal("105.843000");
    private final int radiusM = 20;
    private final int maxAccuracyM = 30;

    @BeforeEach
    void setUp() {
        geoService = new GeoService();
    }

    @Test
    void testHaversineDistance_Accurate() {
        // Points ~111 meters apart (0.001 degree lat ~ 111.19m)
        double dist = geoService.haversine(21.005000, 105.843000, 21.006000, 105.843000);
        assertThat(dist).isCloseTo(111.19, offset(2.0));
    }

    @Test
    void testEvaluate_MissingGps_ReturnsPendingAndMissing() {
        LocationEvaluation eval = geoService.evaluate(
                classLat, classLng, radiusM, maxAccuracyM,
                null, null, null
        );

        assertThat(eval.getStatus()).isEqualTo(LocationStatus.MISSING);
        assertThat(eval.getDistanceM()).isNull();
        assertThat(eval.getFlag()).isEqualTo("NO_GPS");
        assertThat(eval.getWarning()).contains("Chưa xác minh được vị trí");
    }

    @Test
    void testEvaluate_InaccurateGps_ReturnsPendingAndInaccurate() {
        // Accuracy 45m > max allowed 30m
        LocationEvaluation eval = geoService.evaluate(
                classLat, classLng, radiusM, maxAccuracyM,
                classLat, classLng, 45
        );

        assertThat(eval.getStatus()).isEqualTo(LocationStatus.INACCURATE);
        assertThat(eval.getDistanceM()).isNull();
        assertThat(eval.getFlag()).isEqualTo("LOW_ACCURACY");
        assertThat(eval.getWarning()).contains("Sai số định vị thiết bị quá lớn");
    }

    @Test
    void testEvaluate_WithinRadius_ReturnsOk() {
        // Exact same location, accuracy 10m <= 30m
        LocationEvaluation eval = geoService.evaluate(
                classLat, classLng, radiusM, maxAccuracyM,
                classLat, classLng, 10
        );

        assertThat(eval.getStatus()).isEqualTo(LocationStatus.OK);
        assertThat(eval.getDistanceM()).isEqualTo(0);
        assertThat(eval.getFlag()).isNull();
        assertThat(eval.getWarning()).isNull();
    }

    @Test
    void testEvaluate_OutOfRange_ReturnsUnexcused() {
        // ~111m away > 20m radius, accuracy 10m <= 30m
        BigDecimal studentLat = new BigDecimal("21.006000");
        BigDecimal studentLng = new BigDecimal("105.843000");

        LocationEvaluation eval = geoService.evaluate(
                classLat, classLng, radiusM, maxAccuracyM,
                studentLat, studentLng, 10
        );

        assertThat(eval.getStatus()).isEqualTo(LocationStatus.OUT_OF_RANGE);
        assertThat(eval.getDistanceM()).isGreaterThan(20);
        assertThat(eval.getFlag()).isEqualTo("OUT_OF_RANGE");
        assertThat(eval.getWarning()).contains("bị ghi vắng");
    }
}
