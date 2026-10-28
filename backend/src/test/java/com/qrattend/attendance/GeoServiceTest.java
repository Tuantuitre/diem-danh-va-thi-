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
    private final int maxAccuracyM = 40;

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
        // Accuracy 45m > max allowed 40m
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
    void testEvaluate_ExactBoundaryAccuracy_ReturnsOk() {
        LocationEvaluation eval = geoService.evaluate(
                classLat, classLng, radiusM, maxAccuracyM,
                classLat, classLng, maxAccuracyM
        );
        assertThat(eval.getStatus()).isEqualTo(LocationStatus.OK);
    }

    @Test
    void testEvaluate_WithinRadius15m_ReturnsOk() {
        // 0.000135 deg lat ~ 15m <= 20m
        BigDecimal studentLat = new BigDecimal("21.005135");
        LocationEvaluation eval = geoService.evaluate(
                classLat, classLng, radiusM, maxAccuracyM,
                studentLat, classLng, 10
        );

        assertThat(eval.getStatus()).isEqualTo(LocationStatus.OK);
        assertThat(eval.getDistanceM()).isEqualTo(15);
        assertThat(eval.getFlag()).isNull();
        assertThat(eval.getWarning()).isNull();
    }

    @Test
    void testEvaluate_BufferZone35m_ReturnsOutOfRangeNear() {
        // 0.000315 deg lat ~ 35m (20m < 35m <= 40m)
        BigDecimal studentLat = new BigDecimal("21.005315");
        LocationEvaluation eval = geoService.evaluate(
                classLat, classLng, radiusM, maxAccuracyM,
                studentLat, classLng, 10
        );

        assertThat(eval.getStatus()).isEqualTo(LocationStatus.OUT_OF_RANGE_NEAR);
        assertThat(eval.getDistanceM()).isEqualTo(35);
        assertThat(eval.getFlag()).isEqualTo("OUT_OF_RANGE_NEAR");
        assertThat(eval.getWarning()).contains("hơi xa vị trí lớp");
    }

    @Test
    void testEvaluate_BeyondDoubleRadius60m_ReturnsOutOfRange() {
        // 0.000540 deg lat ~ 60m (> 40m)
        BigDecimal studentLat = new BigDecimal("21.005540");
        LocationEvaluation eval = geoService.evaluate(
                classLat, classLng, radiusM, maxAccuracyM,
                studentLat, classLng, 10
        );

        assertThat(eval.getStatus()).isEqualTo(LocationStatus.OUT_OF_RANGE);
        assertThat(eval.getDistanceM()).isEqualTo(60);
        assertThat(eval.getFlag()).isEqualTo("OUT_OF_RANGE");
        assertThat(eval.getWarning()).contains("bị ghi vắng");
    }
}
