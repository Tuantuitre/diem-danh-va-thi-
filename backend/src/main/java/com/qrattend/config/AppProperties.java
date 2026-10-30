package com.qrattend.config;

import jakarta.servlet.http.HttpServletRequest;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

@Slf4j
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    @Value("${server.port:8088}")
    private int serverPort = 8088;

    @Value("${server.ssl.enabled:false}")
    private boolean sslEnabled = false;

    private String publicBaseUrl = "";
    private boolean joinByCodeEnabled = true;
    private int checkinTicketTtlSeconds = 180;

    public record ResolvedBaseUrl(String baseUrl, List<String> warnings) {
        public String getBaseUrl() {
            return baseUrl;
        }

        public List<String> getWarnings() {
            return warnings;
        }

        public String warning() {
            return (warnings != null && !warnings.isEmpty()) ? warnings.get(0) : null;
        }
    }

    public String getEffectivePublicBaseUrl() {
        return resolvePublicBaseUrl(null).baseUrl();
    }

    private static volatile String cachedFileUrl = null;
    private static volatile long lastFileCheckTime = 0;
    private static final long FILE_CACHE_TTL_MS = 3000;

    private String readPublicUrlFromFile() {
        long now = System.currentTimeMillis();
        if (now - lastFileCheckTime < FILE_CACHE_TTL_MS && cachedFileUrl != null) {
            return cachedFileUrl;
        }
        lastFileCheckTime = now;
        try {
            java.nio.file.Path p = java.nio.file.Path.of("runtime", "public-url.txt");
            if (java.nio.file.Files.exists(p)) {
                String line = java.nio.file.Files.readString(p).trim();
                if (!line.isBlank()) {
                    cachedFileUrl = stripTrailingSlash(line);
                    return cachedFileUrl;
                }
            }
        } catch (Exception e) {
            log.debug("Could not read runtime/public-url.txt: {}", e.getMessage());
        }
        cachedFileUrl = null;
        return null;
    }

    public static String sanitizeBaseUrl(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String trimmed = raw.trim();
        if ("reset".equalsIgnoreCase(trimmed) || "lan".equalsIgnoreCase(trimmed) || "clear".equalsIgnoreCase(trimmed)) {
            return null;
        }
        try {
            java.net.URI uri = java.net.URI.create(trimmed);
            String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase() : null;
            String host = uri.getHost();
            if (scheme == null || host == null) {
                if (trimmed.startsWith("10.") || trimmed.startsWith("192.168.") || trimmed.startsWith("localhost")) {
                    uri = java.net.URI.create("http://" + trimmed);
                } else {
                    uri = java.net.URI.create("https://" + trimmed);
                }
                scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase() : "https";
                host = uri.getHost();
            }
            if (host != null) {
                int port = uri.getPort();
                if (port > 0 && !(("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443))) {
                    return scheme + "://" + host + ":" + port;
                } else {
                    return scheme + "://" + host;
                }
            }
        } catch (Exception ignored) {
        }
        // Fallback: strip any path starting from first single slash after scheme
        int schemeIdx = trimmed.indexOf("://");
        if (schemeIdx > 0) {
            int slashAfter = trimmed.indexOf('/', schemeIdx + 3);
            if (slashAfter > 0) {
                return trimmed.substring(0, slashAfter);
            }
        }
        return stripTrailingSlash(trimmed);
    }

    public synchronized void setManualPublicUrl(String url) {
        String cleanUrl = sanitizeBaseUrl(url);
        if (cleanUrl == null) {
            cachedFileUrl = null;
            lastFileCheckTime = System.currentTimeMillis();
            try {
                java.nio.file.Files.deleteIfExists(java.nio.file.Path.of("runtime", "public-url.txt"));
                log.info("[AppProperties] Cleared public base URL (reverted to LAN detection)");
            } catch (Exception e) {
                log.warn("[AppProperties] Could not delete runtime/public-url.txt: {}", e.getMessage());
            }
            return;
        }
        cachedFileUrl = cleanUrl;
        lastFileCheckTime = System.currentTimeMillis();
        try {
            java.nio.file.Path dir = java.nio.file.Path.of("runtime");
            if (!java.nio.file.Files.exists(dir)) {
                java.nio.file.Files.createDirectories(dir);
            }
            java.nio.file.Files.writeString(
                    dir.resolve("public-url.txt"),
                    cleanUrl,
                    java.nio.charset.StandardCharsets.UTF_8
            );
            log.info("[AppProperties] Updated public base URL in runtime/public-url.txt: {}", cleanUrl);
        } catch (Exception e) {
            log.warn("[AppProperties] Could not write runtime/public-url.txt: {}", e.getMessage());
        }
    }

    private void persistDiscoveredTunnelUrl(String url) {
        String clean = sanitizeBaseUrl(url);
        if (clean == null || isLocalhostUrl(clean)) {
            return;
        }
        if (cachedFileUrl != null && cachedFileUrl.equalsIgnoreCase(clean)) {
            return;
        }
        setManualPublicUrl(clean);
    }

    public ResolvedBaseUrl resolvePublicBaseUrl(HttpServletRequest request) {
        List<String> warnings = new ArrayList<>();
        String chosenUrl = null;

        // 0. Auto-detect from live incoming Cloudflare Tunnel request
        if (request != null) {
            String proto = firstHeaderValue(request.getHeader("X-Forwarded-Proto"));
            if (proto == null || proto.isBlank()) {
                proto = request.getScheme();
            }
            String host = firstHeaderValue(request.getHeader("X-Forwarded-Host"));
            if (host == null || host.isBlank()) {
                host = firstHeaderValue(request.getHeader("Host"));
            }
            boolean viaCf = request.getHeader("CF-Connecting-IP") != null
                    || request.getHeader("CF-Ray") != null
                    || (host != null && host.toLowerCase().contains(".trycloudflare.com"));
            if (viaCf && host != null && !host.isBlank() && !isLocalhostHost(host) && isAllowedHost(host)) {
                String tunnelUrl = "https://" + host.split(":")[0].trim();
                persistDiscoveredTunnelUrl(tunnelUrl);
                chosenUrl = tunnelUrl;
            }
        }

        // 1. Env PUBLIC_BASE_URL
        if (chosenUrl == null) {
            String envBase = System.getenv("PUBLIC_BASE_URL");
            if (envBase != null && !envBase.isBlank()) {
                chosenUrl = sanitizeBaseUrl(envBase.trim());
            } else if (publicBaseUrl != null && !publicBaseUrl.isBlank()) {
                chosenUrl = sanitizeBaseUrl(publicBaseUrl.trim());
            }
        }

        // 2. runtime/public-url.txt (S1)
        if (chosenUrl == null) {
            chosenUrl = sanitizeBaseUrl(readPublicUrlFromFile());
        }

        // 3. X-Forwarded-* (generic proxy)
        if (chosenUrl == null && request != null) {
            String proto = firstHeaderValue(request.getHeader("X-Forwarded-Proto"));
            if (proto == null || proto.isBlank()) {
                proto = request.getScheme();
            }
            String host = firstHeaderValue(request.getHeader("X-Forwarded-Host"));
            if (host == null || host.isBlank()) {
                host = firstHeaderValue(request.getHeader("Host"));
            }
            if (host != null && !host.isBlank() && isAllowedHost(host) && !isLocalhostHost(host)) {
                String scheme = (proto != null && proto.equalsIgnoreCase("https")) ? "https" : "http";
                chosenUrl = sanitizeBaseUrl(scheme + "://" + host.trim());
                if ("https".equalsIgnoreCase(scheme)) {
                    persistDiscoveredTunnelUrl(chosenUrl);
                }
            }
        }

        // 4. LAN IP
        if (chosenUrl == null) {
            String lanIp = detectLanIpv4();
            String scheme = sslEnabled ? "https" : "http";
            if (lanIp != null) {
                chosenUrl = scheme + "://" + lanIp + ":" + serverPort;
            }
        }

        // 5. Localhost fallback
        if (chosenUrl == null) {
            String scheme = sslEnabled ? "https" : "http";
            chosenUrl = scheme + "://localhost:" + serverPort;
        }

        // S1 Warnings
        if (isLocalhostUrl(chosenUrl)) {
            warnings.add("QR_BASE_URL_LOCALHOST");
        } else if (chosenUrl.toLowerCase().startsWith("http://")) {
            warnings.add("INSECURE_HTTP");
        }

        return new ResolvedBaseUrl(chosenUrl, warnings);
    }

    private boolean isAllowedHost(String hostWithPort) {
        String allowed = publicConfig.getAllowedHosts();
        if (allowed == null || allowed.isBlank()) {
            return true;
        }
        String hostOnly = hostWithPort.split(":")[0].trim().toLowerCase();
        for (String pattern : allowed.split(",")) {
            String p = pattern.trim().toLowerCase();
            if (p.isEmpty()) continue;
            if (p.equals("*")) return true;
            if (p.startsWith("*.")) {
                String suffix = p.substring(1); // .trycloudflare.com
                if (hostOnly.endsWith(suffix) && hostOnly.length() > suffix.length()) {
                    return true;
                }
            } else if (hostOnly.equals(p)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isLocalhostHost(String hostWithPort) {
        if (hostWithPort == null) return true;
        String h = hostWithPort.split(":")[0].trim().toLowerCase();
        return h.equals("localhost") || h.equals("127.0.0.1") || h.equals("::1") || h.equals("[::1]") || h.equals("0.0.0.0");
    }

    public static boolean isLocalhostUrl(String url) {
        if (url == null) return true;
        String lower = url.toLowerCase();
        return lower.contains("://localhost") || lower.contains("://127.0.0.1") || lower.contains("://[::1]");
    }

    private static String firstHeaderValue(String raw) {
        if (raw == null || raw.isBlank()) return null;
        int idx = raw.indexOf(',');
        return (idx >= 0 ? raw.substring(0, idx) : raw).trim();
    }

    private static String stripTrailingSlash(String s) {
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    private static String detectLanIpv4() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress() && addr.isSiteLocalAddress()) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private Jwt jwt = new Jwt();
    private Attendance attendance = new Attendance();
    private Exam exam = new Exam();
    private Auth auth = new Auth();
    private RateLimit rateLimit = new RateLimit();
    private Qr qr = new Qr();
    private PublicConfig publicConfig = new PublicConfig();
    private Face face = new Face();

    @Getter
    @Setter
    public static class Jwt {
        private String secret = "c7f8a9e0123456789abcdef0123456789abcdef0123456789abcdef012345678";
        private int expireHours = 8;
    }

    @Getter
    @Setter
    public static class Attendance {
        private Penalty penalty = new Penalty();
        private int defaultSessionsPerCredit = 5;
        private Geo geo = new Geo();
        private Qr qr = new Qr();
        private int checkinTicketTtlSeconds = 180;

        @Getter
        @Setter
        public static class Penalty {
            private double late = 0.5;
            private double excused = 0.5;
            private double unexcused = 1.0;
        }

        @Getter
        @Setter
        public static class Geo {
            private int defaultRadiusM = 20;
            private int maxAccuracyM = 30;
            private int minRadiusM = 5;
            private int maxRadiusM = 500;
        }
    }

    @Getter
    @Setter
    public static class Exam {
        private int heartbeatTimeoutSeconds = 20;
        private int heartbeatGraceSeconds = 45;
        private int essayMaxChars = 20000;
        private boolean fallbackPollingEnabled = false;
    }

    @Getter
    @Setter
    public static class Auth {
        private int maxFailedAttempts = 5;
        private List<Integer> lockMinutes = List.of(1, 3, 5, 10, 20);
    }

    @Getter
    @Setter
    public static class RateLimit {
        private int publicPerMinute = 10;
        private int joinFailPerMinute = 10;
        private int resolvePerIpPerMin = 10;
        private int resolvePerCodePerMin = 20;
        private int checkinPerIpPerMin = 10;
        private int failThresholdBeforeLock = 5;
        private List<Integer> lockMinutes = List.of(1, 3, 5, 10);

        public int getCheckinSubmitPerMinute() {
            return publicPerMinute;
        }

        public void setCheckinSubmitPerMinute(int v) {
            this.publicPerMinute = v;
        }

        public int getCodeResolveFailMax() {
            return joinFailPerMinute;
        }

        public void setCodeResolveFailMax(int v) {
            this.joinFailPerMinute = v;
        }
    }

    @Getter
    @Setter
    public static class Qr {
        private int rotateDefaultSeconds = 30;
        private int graceSeconds = 5;

        public int getRotateSeconds() {
            return rotateDefaultSeconds;
        }

        public void setRotateSeconds(int s) {
            this.rotateDefaultSeconds = s;
        }

        public boolean isRotatingDefault() {
            return rotateDefaultSeconds > 0;
        }

        public void setRotatingDefault(boolean b) {
            this.rotateDefaultSeconds = b ? 30 : 0;
        }
    }

    @Getter
    @Setter
    public static class PublicConfig {
        private String allowedHosts = "";
        private boolean allowLocalhostQr = false;
    }

    @Getter
    @Setter
    public static class Face {
        private boolean enabled = true;
        private String serviceUrl = "http://127.0.0.1:8099";
        private String serviceSecret = "local-dev-face-secret";
        private String dataKey = "";
        private String dataDir = "data/face";
        private int captureNonceTtlSeconds = 180;
        private double matchThreshold = 0.45;
        private int maxAttempts = 5;
        private int maxConcurrency = Math.max(2, Runtime.getRuntime().availableProcessors());
        private int pythonWorkers = 2;
        private int recheckDefault = 0;
        private int timeoutMs = 3000;

        public double getSimilarityThreshold() {
            return matchThreshold;
        }

        public void setSimilarityThreshold(double v) {
            this.matchThreshold = v;
        }

        public double getCosineThreshold() {
            return matchThreshold;
        }

        public void setCosineThreshold(double v) {
            this.matchThreshold = v;
        }
    }
}
