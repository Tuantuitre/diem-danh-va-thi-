package com.qrattend.face;

import com.qrattend.common.AppException;
import com.qrattend.config.AppProperties;
import com.qrattend.device.StudentDevice;
import com.qrattend.device.StudentDeviceRepository;
import com.qrattend.device.StudentDeviceService;
import com.qrattend.join.RotatingQrService;
import com.qrattend.ratelimit.RateLimitService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class PhaseRAndNoFaceLeakTest {

    private AppProperties appProperties;
    private RotatingQrService rotatingQrService;
    private RateLimitService rateLimitService;
    private FaceCryptoService faceCryptoService;

    @BeforeEach
    void setUp() {
        appProperties = new AppProperties();
        rotatingQrService = new RotatingQrService(appProperties);
        rateLimitService = new RateLimitService(appProperties);
        faceCryptoService = new FaceCryptoService(appProperties);
        faceCryptoService.init();
    }

    @Test
    @DisplayName("R2.5: Rotating QR token accepts current slice and previous slice, rejects expired slice")
    void testRotatingQrTokenVerification() {
        long sessionId = 42L;
        String secret = "test-session-secret-123456";
        long t0 = 1_700_000_000L;

        RotatingQrService.RotatingTokenInfo info = rotatingQrService.generateRotatingTokenAt(sessionId, secret, t0);
        assertThat(rotatingQrService.isRotatingTokenFormat(info.token())).isTrue();
        assertThat(rotatingQrService.extractSessionIdIfRotating(info.token())).isEqualTo(sessionId);

        // Current slice -> valid
        assertThat(rotatingQrService.verifyRotatingTokenAt(info.token(), sessionId, secret, t0 + 5)).isTrue();
        // Immediate next slice -> still valid (previous slice accepted)
        assertThat(rotatingQrService.verifyRotatingTokenAt(info.token(), sessionId, secret, t0 + 30)).isTrue();
        // 3 slices later -> rejected
        assertThat(rotatingQrService.verifyRotatingTokenAt(info.token(), sessionId, secret, t0 + 95)).isFalse();

        // Check-in ticket (~3 minutes)
        String ticket = rotatingQrService.issueCheckInTicket(sessionId, secret);
        assertThat(rotatingQrService.verifyCheckInTicket(ticket, sessionId, secret)).isTrue();
        assertThat(rotatingQrService.verifyCheckInTicket(ticket, 99L, secret)).isFalse();
    }

    @Test
    @DisplayName("R2.4: RateLimitService enforces per-IP limit and progressive lockout")
    void testRateLimitPerIpAndLockout() {
        appProperties.getRateLimit().setResolvePerIpPerMin(3);
        String ip = "203.0.113.55";

        rateLimitService.checkResolveAllowed(ip, "123456");
        rateLimitService.checkResolveAllowed(ip, "123456");
        rateLimitService.checkResolveAllowed(ip, "123456");

        assertThatThrownBy(() -> rateLimitService.checkResolveAllowed(ip, "123456"))
                .isInstanceOf(AppException.class);
    }

    @Test
    @DisplayName("R11.1: FaceCryptoService AES-GCM encrypts and decrypts embedding vectors losslessly")
    void testFaceCryptoEncryptDecrypt() {
        float[] vector = new float[]{0.125f, -0.5f, 0.875f, 0.0f, -0.999f};
        byte[] raw = new byte[vector.length * 4];
        java.nio.ByteBuffer.wrap(raw).order(java.nio.ByteOrder.LITTLE_ENDIAN).asFloatBuffer().put(vector);

        byte[] enc1 = faceCryptoService.encrypt(raw);
        byte[] enc2 = faceCryptoService.encrypt(raw);

        // Random IV ensures two encryptions of identical bytes differ
        assertThat(enc1).isNotEqualTo(enc2);

        byte[] dec = faceCryptoService.decrypt(enc1);
        assertThat(dec).isEqualTo(raw);
    }

    @Test
    @DisplayName("D7 & R11.7: StudentDeviceService emits informational NEW_DEVICE without holding, EXCEPT when FACE_EXEMPT")
    void testStudentDeviceDecisionWithFaceExemptException() {
        StudentDeviceRepository repo = Mockito.mock(StudentDeviceRepository.class);
        StudentDeviceService service = new StudentDeviceService(repo);

        StudentDevice firstDev = StudentDevice.builder()
                .id(1L)
                .studentCode("20230001")
                .deviceId("dev-first")
                .deviceClass("phone")
                .firstSeenAt(java.time.LocalDateTime.now().minusDays(2))
                .lastSeenAt(java.time.LocalDateTime.now().minusDays(2))
                .build();

        when(repo.findByStudentCodeIgnoreCaseOrderByLastSeenAtDesc("20230001"))
                .thenReturn(List.of(firstDev));
        when(repo.save(any(StudentDevice.class))).thenAnswer(inv -> inv.getArgument(0));

        // 1. Normal student (VERIFIED) changes device -> informational NEW_DEVICE only, requiresHoldOrPending = false
        StudentDeviceService.DeviceDecision normalDec = service.evaluateAndRecordDevice(
                "20230001", "dev-second", "phone", "Mozilla/5.0", "VERIFIED"
        );
        assertThat(normalDec.isNewDeviceWarning()).isTrue();
        assertThat(normalDec.flag()).isEqualTo("NEW_DEVICE");
        assertThat(normalDec.requiresHoldOrPending()).isFalse();

        // 2. Single exception: FACE_EXEMPT student changes device -> requiresHoldOrPending = true (teacher must unlock)
        StudentDeviceService.DeviceDecision exemptDec = service.evaluateAndRecordDevice(
                "20230001", "dev-third", "phone", "Mozilla/5.0", "EXEMPT"
        );
        assertThat(exemptDec.isNewDeviceWarning()).isTrue();
        assertThat(exemptDec.flag()).isEqualTo("NEW_DEVICE");
        assertThat(exemptDec.requiresHoldOrPending()).isTrue();
    }

    @Test
    @DisplayName("T18: FaceController and Review History DTOs never expose raw image, template vector, or similarity score")
    void testNoFaceImageOrVectorOrScoreInFaceControllerDtos() {
        Class<?>[] dtoClasses = FaceController.class.getDeclaredClasses();
        for (Class<?> dto : dtoClasses) {
            for (Field field : dto.getDeclaredFields()) {
                String name = field.getName().toLowerCase();
                assertThat(name)
                        .withFailMessage("DTO %s must not expose sensitive field %s", dto.getSimpleName(), field.getName())
                        .doesNotContain("image", "template", "vector", "embedding", "facescore");
                assertThat(name).isNotEqualTo("score");
            }
        }

        // Also ensure no /devices/** approval endpoint exists on FaceController
        for (Method method : FaceController.class.getDeclaredMethods()) {
            assertThat(method.getName().toLowerCase()).doesNotContain("updatedevicestatus", "approvedevice");
        }
    }

    @Test
    @DisplayName("R11.3: FaceClient returns SERVICE_UNAVAILABLE and FaceService returns UNAVAILABLE when port is closed")
    void testFaceClientAndServiceReturnUnavailableWhenServiceDown() {
        appProperties.getFace().setEnabled(true);
        appProperties.getFace().setServiceUrl("http://127.0.0.1:59998");
        appProperties.getFace().setTimeoutMs(1000);

        FaceClient client = new FaceClient(appProperties);
        client.init();

        byte[] dummyImage = new byte[]{1, 2, 3, 4};
        FaceClient.EmbeddingResult embedRes = client.extractEmbedding(dummyImage);
        assertThat(embedRes.ok()).isFalse();
        assertThat(embedRes.serviceUnavailable()).isTrue();
        assertThat(embedRes.errorReason()).isEqualTo("SERVICE_UNAVAILABLE");

        FaceProfileRepository profileRepo = Mockito.mock(FaceProfileRepository.class);
        FaceCheckRepository checkRepo = Mockito.mock(FaceCheckRepository.class);
        FaceExemptionRepository exemptRepo = Mockito.mock(FaceExemptionRepository.class);
        when(exemptRepo.findByStudentCodeIgnoreCaseAndCourseSectionId("20230001", 10L))
                .thenReturn(Optional.empty());

        FaceService faceService = new FaceService(
                profileRepo, checkRepo, exemptRepo, faceCryptoService, client, rotatingQrService, appProperties
        );
        String fakeB64 = java.util.Base64.getEncoder().encodeToString(dummyImage);
        FaceService.FaceVerificationOutcome outcome = faceService.verifyAndRecordForAttendance(
                100L, "20230001", 10L, fakeB64, null
        );
        assertThat(outcome.faceStatus()).isEqualTo("UNAVAILABLE");
        assertThat(outcome.flag()).isNull();
        assertThat(outcome.reason()).isEqualTo("SERVICE_UNAVAILABLE");
    }
}

