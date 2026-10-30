package com.qrattend.common;

import com.qrattend.config.AppProperties;
import com.qrattend.device.ClientIpResolver;
import com.qrattend.device.UserAgentClassifier;
import com.qrattend.face.FaceClient;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * R7.5 & R7.6 — Đồng bộ giờ máy chủ, kiểm tra sức khoẻ hệ thống và chẩn đoán kết nối công khai.
 */
@RestController
@RequestMapping("/api/v1/public")
@RequiredArgsConstructor
public class PublicTimeController {

    private final JdbcTemplate jdbcTemplate;
    private final ClientIpResolver clientIpResolver;
    private final UserAgentClassifier userAgentClassifier;
    private final FaceClient faceClient;
    private final AppProperties appProperties;

    @GetMapping("/time")
    public Map<String, Object> getServerTime() {
        long epochMs = System.currentTimeMillis();
        String iso = OffsetDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"))
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("serverNow", TimeUtil.formatIso(TimeUtil.now()));
        resp.put("serverNowIso", iso);
        resp.put("serverEpochMs", epochMs);
        resp.put("tz", "Asia/Ho_Chi_Minh");
        return resp;
    }

    @GetMapping("/health")
    public Map<String, Object> getHealth() {
        String dbStatus = "UP";
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
        } catch (Exception e) {
            dbStatus = "DOWN";
        }
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("status", "UP".equals(dbStatus) ? "UP" : "DEGRADED");
        resp.put("db", dbStatus);
        resp.put("faceService", faceClient.getServiceStatus());
        resp.put("serverNow", TimeUtil.formatIso(TimeUtil.now()));
        resp.put("serverEpochMs", System.currentTimeMillis());
        return resp;
    }

    @GetMapping("/diagnostics")
    public Map<String, Object> getDiagnostics(HttpServletRequest request) {
        String ua = request.getHeader("User-Agent");
        String clientIp = clientIpResolver.resolve(request);
        String deviceClass = userAgentClassifier.classify(ua);
        AppProperties.ResolvedBaseUrl resolvedBase = appProperties.resolvePublicBaseUrl(request);

        String proto = request.getHeader("X-Forwarded-Proto");
        if (proto == null || proto.isBlank()) {
            proto = request.getScheme();
        }
        boolean isHttps = "https".equalsIgnoreCase(proto) || request.isSecure();
        boolean viaCloudflare = request.getHeader("CF-Connecting-IP") != null
                || request.getHeader("CF-Ray") != null;

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("serverNow", TimeUtil.formatIso(TimeUtil.now()));
        resp.put("serverEpochMs", System.currentTimeMillis());
        resp.put("tz", "Asia/Ho_Chi_Minh");
        resp.put("clientIp", clientIp);
        resp.put("deviceClass", deviceClass);
        resp.put("userAgent", ua != null ? ua : "");
        resp.put("protocol", proto);
        resp.put("https", isHttps);
        resp.put("viaCloudflare", viaCloudflare);
        resp.put("publicBaseUrl", resolvedBase.baseUrl());
        resp.put("baseUrlWarning", resolvedBase.warning());
        resp.put("joinByCodeEnabled", appProperties.isJoinByCodeEnabled());
        resp.put("faceEnabled", appProperties.getFace().isEnabled());
        resp.put("faceServiceStatus", faceClient.getServiceStatus());
        return resp;
    }

    @GetMapping("/config")
    public Map<String, Object> getPublicConfig(HttpServletRequest request) {
        AppProperties.ResolvedBaseUrl resolved = appProperties.resolvePublicBaseUrl(request);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("publicBaseUrl", resolved.baseUrl());
        resp.put("warnings", resolved.getWarnings());
        resp.put("isHttps", resolved.baseUrl() != null && resolved.baseUrl().toLowerCase().startsWith("https://"));
        return resp;
    }

    @PostMapping("/tunnel-url")
    public Map<String, Object> setTunnelUrl(@RequestBody(required = false) Map<String, String> body, HttpServletRequest request) {
        String url = body != null ? body.get("url") : null;
        appProperties.setManualPublicUrl(url);
        AppProperties.ResolvedBaseUrl resolved = appProperties.resolvePublicBaseUrl(request);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("publicBaseUrl", resolved.baseUrl());
        resp.put("warnings", resolved.getWarnings());
        resp.put("isHttps", resolved.baseUrl() != null && resolved.baseUrl().toLowerCase().startsWith("https://"));
        resp.put("message", (url == null || url.isBlank() || "reset".equalsIgnoreCase(url) || "lan".equalsIgnoreCase(url))
                ? "Đã chuyển về mạng LAN (HTTP) thành công"
                : "Đã cập nhật URL công khai thành công");
        return resp;
    }
}
