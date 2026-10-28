package com.qrattend.join;

import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * R2.5 & R11.4 — Sinh/xác thực token QR xoay vòng `{sessionId}.{slice}.{mac}`,
 * cấp `checkInTicket` (TTL 180s) và `captureNonce` (TTL 300s, dùng 1 lần).
 */
@Service
@RequiredArgsConstructor
public class RotatingQrService {

    private final AppProperties appProperties;
    private final SecureRandom secureRandom = new SecureRandom();
    private final ConcurrentHashMap<String, Long> captureNonces = new ConcurrentHashMap<>();

    public record RotatingTokenInfo(String token, long validUntilEpochSec, int rotateSeconds) {}

    public RotatingTokenInfo generateRotatingToken(Long sessionId, String sessionSecret) {
        long nowSec = System.currentTimeMillis() / 1000L;
        return generateRotatingTokenAt(sessionId, sessionSecret, nowSec);
    }

    public RotatingTokenInfo generateRotatingTokenAt(Long sessionId, String sessionSecret, long epochSeconds) {
        int rotateSec = Math.max(5, appProperties.getAttendance().getQr().getRotateSeconds());
        long slice = epochSeconds / rotateSec;
        long validUntil = (slice + 1) * rotateSec;
        String mac = computeMac(sessionSecret, sessionId + "." + slice, 16);
        String token = sessionId + "." + slice + "." + mac;
        return new RotatingTokenInfo(token, validUntil, rotateSec);
    }

    public boolean isRotatingTokenFormat(String token) {
        if (token == null) return false;
        String[] parts = token.split("\\.");
        if (parts.length != 3) return false;
        try {
            Long.parseLong(parts[0]);
            Long.parseLong(parts[1]);
            return parts[2].length() >= 8;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public Long extractSessionIdIfRotating(String token) {
        if (!isRotatingTokenFormat(token)) return null;
        return Long.parseLong(token.split("\\.")[0]);
    }

    public boolean verifyRotatingToken(String token, Long expectedSessionId, String sessionSecret) {
        long nowSec = System.currentTimeMillis() / 1000L;
        return verifyRotatingTokenAt(token, expectedSessionId, sessionSecret, nowSec);
    }

    public boolean verifyRotatingTokenAt(String token, Long expectedSessionId, String sessionSecret, long nowEpochSec) {
        if (!isRotatingTokenFormat(token) || sessionSecret == null) {
            return false;
        }
        String[] parts = token.split("\\.");
        long sessionId = Long.parseLong(parts[0]);
        long slice = Long.parseLong(parts[1]);
        String mac = parts[2];

        if (expectedSessionId != null && !expectedSessionId.equals(sessionId)) {
            return false;
        }

        int rotateSec = Math.max(5, appProperties.getAttendance().getQr().getRotateSeconds());
        int graceSec = Math.max(0, appProperties.getAttendance().getQr().getGraceSeconds());

        long currentSlice = nowEpochSec / rotateSec;
        long prevSlice = (nowEpochSec - graceSec) / rotateSec;

        // Accept current slice, immediate previous slice (slice - 1), or slice within grace window
        boolean sliceAllowed = (slice == currentSlice)
                || (slice == currentSlice - 1)
                || (slice >= prevSlice && slice <= currentSlice);
        if (!sliceAllowed) {
            return false;
        }

        String expectedMac = computeMac(sessionSecret, sessionId + "." + slice, 16);
        return MessageDigest.isEqual(
                mac.getBytes(StandardCharsets.UTF_8),
                expectedMac.getBytes(StandardCharsets.UTF_8)
        );
    }

    public String issueCheckInTicket(Long sessionId, String sessionSecret) {
        long nowSec = System.currentTimeMillis() / 1000L;
        int ttl = Math.max(30, appProperties.getAttendance().getCheckinTicketTtlSeconds());
        long expSec = nowSec + ttl;
        String payload = "T." + sessionId + "." + expSec;
        String sig = computeMac(sessionSecret, payload, 24);
        return payload + "." + sig;
    }

    public boolean verifyCheckInTicket(String ticket, Long expectedSessionId, String sessionSecret) {
        long nowSec = System.currentTimeMillis() / 1000L;
        return verifyCheckInTicketAt(ticket, expectedSessionId, sessionSecret, nowSec);
    }

    public boolean verifyCheckInTicketAt(String ticket, Long expectedSessionId, String sessionSecret, long nowEpochSec) {
        if (ticket == null || ticket.isBlank() || sessionSecret == null) {
            return false;
        }
        String[] parts = ticket.trim().split("\\.");
        if (parts.length != 4 || !"T".equals(parts[0])) {
            return false;
        }
        try {
            long sessionId = Long.parseLong(parts[1]);
            long expSec = Long.parseLong(parts[2]);
            String sig = parts[3];

            if (expectedSessionId != null && !expectedSessionId.equals(sessionId)) {
                return false;
            }
            if (nowEpochSec > expSec) {
                return false;
            }
            String payload = "T." + sessionId + "." + expSec;
            String expectedSig = computeMac(sessionSecret, payload, 24);
            return MessageDigest.isEqual(
                    sig.getBytes(StandardCharsets.UTF_8),
                    expectedSig.getBytes(StandardCharsets.UTF_8)
            );
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public String issueCaptureNonce() {
        cleanupExpiredNonces();
        byte[] bytes = new byte[16];
        secureRandom.nextBytes(bytes);
        StringBuilder sb = new StringBuilder(32);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        String nonce = sb.toString();
        long ttlSec = Math.max(60, appProperties.getFace().getCaptureNonceTtlSeconds());
        captureNonces.put(nonce, System.currentTimeMillis() + ttlSec * 1000L);
        return nonce;
    }

    public boolean consumeCaptureNonce(String nonce) {
        if (nonce == null || nonce.isBlank()) {
            return false;
        }
        Long expMs = captureNonces.remove(nonce.trim());
        if (expMs == null) {
            return false;
        }
        return System.currentTimeMillis() <= expMs;
    }

    private void cleanupExpiredNonces() {
        if (captureNonces.size() < 500) return;
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, Long>> it = captureNonces.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue() < now) {
                it.remove();
            }
        }
    }

    private String computeMac(String secret, String message, int hexLen) {
        try {
            String key = (secret != null && !secret.isBlank()) ? secret : "qr-attend-default-rotating-secret";
            Mac hmac = Mac.getInstance("HmacSHA256");
            hmac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = hmac.doFinal(message.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(raw.length * 2);
            for (byte b : raw) {
                sb.append(String.format("%02x", b));
            }
            return sb.substring(0, Math.min(hexLen, sb.length()));
        } catch (Exception e) {
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Lỗi ký HMAC token: " + e.getMessage());
        }
    }
}
