package com.qrattend.face;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.config.AppProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * R11.3 — Client gọi dịch vụ nội bộ Python (127.0.0.1:8099) để trích xuất đặc trưng khuôn mặt.
 * Quản lý Semaphore maxConcurrency, timeout ngắn (3s), và tự phát hiện trạng thái UP / UNAVAILABLE / DISABLED.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FaceClient {

    private final AppProperties appProperties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private HttpClient httpClient;
    private Semaphore semaphore;
    private volatile String lastKnownServiceState = "UNKNOWN";
    private volatile long lastHealthCheckMs = 0;

    public record EmbeddingResult(
            boolean ok,
            float[] vector,
            String errorReason, // NO_FACE | MULTI_FACE | LOW_QUALITY | SERVICE_UNAVAILABLE | TIMEOUT
            boolean serviceUnavailable
    ) {}

    @PostConstruct
    public void init() {
        int maxConc = Math.max(1, appProperties.getFace().getMaxConcurrency());
        this.semaphore = new Semaphore(maxConc);
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(1500))
                .build();
    }

    public String getServiceStatus() {
        if (!appProperties.getFace().isEnabled()) {
            return "DISABLED";
        }
        long now = System.currentTimeMillis();
        if (now - lastHealthCheckMs < 5000 && !"UNKNOWN".equals(lastKnownServiceState)) {
            return lastKnownServiceState;
        }
        boolean up = pingHealth();
        lastKnownServiceState = up ? "UP" : "UNAVAILABLE";
        lastHealthCheckMs = now;
        return lastKnownServiceState;
    }

    public boolean pingHealth() {
        if (!appProperties.getFace().isEnabled()) {
            return false;
        }
        try {
            String baseUrl = appProperties.getFace().getServiceUrl();
            String secret = appProperties.getFace().getServiceSecret();
            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl.replaceAll("/+$", "") + "/health"))
                    .timeout(Duration.ofMillis(1200))
                    .GET();
            if (secret != null && !secret.isBlank()) {
                reqBuilder.header("X-Face-Secret", secret.trim());
            }
            HttpRequest req = reqBuilder.build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            return resp.statusCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Gửi ảnh sang Python face-service để nhận về vector 512 chiều đã chuẩn hoá L2.
     * Nếu vượt quá maxConcurrency -> ném 503 FACE_BUSY kèm Retry-After: 2.
     */
    public EmbeddingResult extractEmbedding(byte[] imageBytes) {
        if (!appProperties.getFace().isEnabled()) {
            return new EmbeddingResult(false, null, "DISABLED", true);
        }
        if (imageBytes == null || imageBytes.length == 0) {
            return new EmbeddingResult(false, null, "NO_CAMERA", false);
        }

        boolean acquired;
        try {
            acquired = semaphore.tryAcquire(250, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            acquired = false;
        }

        if (!acquired) {
            throw new AppException(
                    ErrorCode.FACE_BUSY,
                    HttpStatus.SERVICE_UNAVAILABLE,
                    ErrorCode.FACE_BUSY.getDefaultMessage(),
                    null,
                    2
            );
        }

        try {
            String baseUrl = appProperties.getFace().getServiceUrl().replaceAll("/+$", "");
            int timeoutMs = Math.max(1000, appProperties.getFace().getTimeoutMs());
            String secret = appProperties.getFace().getServiceSecret();
            String b64 = Base64.getEncoder().encodeToString(imageBytes);
            String jsonBody = "{\"imageBase64\":\"" + b64 + "\"}";

            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/embed-base64"))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("Content-Type", "application/json");
            if (secret != null && !secret.isBlank()) {
                reqBuilder.header("X-Face-Secret", secret.trim());
            }
            HttpRequest req = reqBuilder
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            lastKnownServiceState = "UP";
            lastHealthCheckMs = System.currentTimeMillis();

            if (resp.statusCode() != 200) {
                log.error("Face service /embed-base64 returned HTTP {}: {}", resp.statusCode(), resp.body());
                return new EmbeddingResult(false, null, "SERVICE_ERROR", false);
            }

            JsonNode root = objectMapper.readTree(resp.body());
            boolean ok = root.path("ok").asBoolean(false);
            if (!ok) {
                String reason = root.path("reason").asText("NO_FACE");
                return new EmbeddingResult(false, null, reason, false);
            }

            JsonNode vecNode = root.path("embedding");
            if (!vecNode.isArray() || vecNode.isEmpty()) {
                return new EmbeddingResult(false, null, "NO_FACE", false);
            }
            float[] vec = new float[vecNode.size()];
            for (int i = 0; i < vec.length; i++) {
                vec[i] = (float) vecNode.get(i).asDouble();
            }
            return new EmbeddingResult(true, normalizeL2(vec), null, false);
        } catch (java.net.http.HttpTimeoutException te) {
            log.warn("Face-service bi timeout tai {}: {}", appProperties.getFace().getServiceUrl(), te.toString());
            return new EmbeddingResult(false, null, "TIMEOUT", true);
        } catch (Exception e) {
            log.warn("Khong goi duoc face-service tai {}: {}", appProperties.getFace().getServiceUrl(), e.toString());
            lastKnownServiceState = "UNAVAILABLE";
            lastHealthCheckMs = System.currentTimeMillis();
            return new EmbeddingResult(false, null, "SERVICE_UNAVAILABLE", true);
        } finally {
            semaphore.release();
        }
    }

    public static float[] normalizeL2(float[] vec) {
        if (vec == null || vec.length == 0) return vec;
        double sumSq = 0.0;
        for (float v : vec) {
            sumSq += (double) v * v;
        }
        double norm = Math.sqrt(sumSq);
        if (norm < 1e-9) return vec;
        float[] out = new float[vec.length];
        for (int i = 0; i < vec.length; i++) {
            out[i] = (float) (vec[i] / norm);
        }
        return out;
    }

    public static double cosineSimilarity(float[] a, float[] b) {
        if (a == null || b == null || a.length == 0 || a.length != b.length) {
            return 0.0;
        }
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
            normA += (double) a[i] * a[i];
            normB += (double) b[i] * b[i];
        }
        if (normA < 1e-9 || normB < 1e-9) return 0.0;
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}
