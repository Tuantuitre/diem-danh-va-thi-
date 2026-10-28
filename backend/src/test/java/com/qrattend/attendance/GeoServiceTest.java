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

    // ------------------------------------------------------------------ R1.6: vùng đệm (r = 20 m, A = 40 m)

    private static final double METERS_PER_DEGREE_LAT = 111194.93; // R = 6 371 000 m

    /** Điểm cách tâm lớp {@code meters} m về phía Bắc (kinh độ giữ nguyên). */
    private BigDecimal northOf(double meters) {
        return BigDecimal.valueOf(classLat.doubleValue() + meters / METERS_PER_DEGREE_LAT)
                .setScale(9, java.math.RoundingMode.HALF_UP);
    }

    private LocationEvaluation evalAt(double meters) {
        return geoService.evaluate(classLat, classLng, 20, 40, northOf(meters), classLng, 5);
    }

    @Test
    void testBufferZone_ExampleFromSpec_15_35_60() {
        // r = 20 m: 15 m → đạt; 35 m → PENDING (vùng đệm); 60 m → UNEXCUSED (> 2r)
        LocationEvaluation ok = evalAt(15);
        assertThat(ok.getStatus()).isEqualTo(LocationStatus.OK);
        assertThat(ok.getFlag()).isNull();

        LocationEvaluation near = evalAt(35);
        assertThat(near.getStatus()).isEqualTo(LocationStatus.OUT_OF_RANGE_NEAR);
        assertThat(near.getFlag()).isEqualTo(GeoService.FLAG_OUT_OF_RANGE_NEAR);
        assertThat(near.getDistanceM()).isBetween(34, 36);
        assertThat(near.getWarning()).contains("chờ giảng viên xác nhận");

        LocationEvaluation far = evalAt(60);
        assertThat(far.getStatus()).isEqualTo(LocationStatus.OUT_OF_RANGE);
        assertThat(far.getFlag()).isEqualTo(GeoService.FLAG_OUT_OF_RANGE);
    }

    @Test
    void testBufferZone_Boundaries_dEqualsR_andDEquals2R() {
        assertThat(evalAt(20).getDistanceM()).isEqualTo(20);
        assertThat(evalAt(20).getStatus()).as("d == r vẫn đạt").isEqualTo(LocationStatus.OK);
        assertThat(evalAt(21).getStatus()).as("d = r + 1 → vùng đệm").isEqualTo(LocationStatus.OUT_OF_RANGE_NEAR);

        assertThat(evalAt(40).getDistanceM()).isEqualTo(40);
        assertThat(evalAt(40).getStatus()).as("d == 2r vẫn là vùng đệm").isEqualTo(LocationStatus.OUT_OF_RANGE_NEAR);
        assertThat(evalAt(41).getStatus()).as("d = 2r + 1 → ngoài").isEqualTo(LocationStatus.OUT_OF_RANGE);
    }

    @Test
    void testAccuracy_EqualToMax_StillPasses_OverMax_Inaccurate() {
        // accuracy == A → đạt; accuracy == A + 1 → INACCURATE (ưu tiên hơn khoảng cách)
        LocationEvaluation equal = geoService.evaluate(classLat, classLng, 20, 40, northOf(5), classLng, 40);
        assertThat(equal.getStatus()).isEqualTo(LocationStatus.OK);

        LocationEvaluation over = geoService.evaluate(classLat, classLng, 20, 40, northOf(5), classLng, 41);
        assertThat(over.getStatus()).isEqualTo(LocationStatus.INACCURATE);
        assertThat(over.getFlag()).isEqualTo("LOW_ACCURACY");
    }

    @Test
    void testRelaxedDesktopPolicy_OnlyWidensAccuracy_NotDistanceThresholds() {
        // A24: RELAXED do người gọi truyền maxAccuracy = 150; ngưỡng khoảng cách r/2r không đổi
        LocationEvaluation acc120 = geoService.evaluate(classLat, classLng, 20, 150, northOf(5), classLng, 120);
        assertThat(acc120.getStatus()).as("sai số 120 m ≤ 150 m thì không bị INACCURATE").isEqualTo(LocationStatus.OK);

        LocationEvaluation far = geoService.evaluate(classLat, classLng, 20, 150, northOf(60), classLng, 120);
        assertThat(far.getStatus()).as("60 m vẫn > 2r dù sai số được nới").isEqualTo(LocationStatus.OUT_OF_RANGE);
    }

    @Test
    void testFlagLengthsFitExamGeoFlagColumn() {
        // exam_attempt.geo_flag là VARCHAR(20)
        assertThat(GeoService.FLAG_OUT_OF_RANGE_NEAR.length()).isLessThanOrEqualTo(20);
    }
}
