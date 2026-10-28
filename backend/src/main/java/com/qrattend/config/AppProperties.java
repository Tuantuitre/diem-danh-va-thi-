package com.qrattend.config;

import jakarta.servlet.http.HttpServletRequest;
import lombok.Getter;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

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

    public ResolvedBaseUrl resolvePublicBaseUrl(HttpServletRequest request) {
        List<String> warnings = new ArrayList<>();
        if (publicBaseUrl != null && !publicBaseUrl.isBlank()) {
            String cleaned = stripTrailingSlash(publicBaseUrl.trim());
            if (isLocalhostUrl(cleaned)) {
                warnings.add("QR_BASE_URL_LOCALHOST");
            }
            return new ResolvedBaseUrl(cleaned, warnings);
        }

        if (request != null) {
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
                return new ResolvedBaseUrl(scheme + "://" + host.trim(), warnings);
            }
        }

        String lanIp = detectLanIpv4();
        String scheme = sslEnabled ? "https" : "http";
        if (lanIp != null) {
            return new ResolvedBaseUrl(scheme + "://" + lanIp + ":" + serverPort, warnings);
        }

        warnings.add("QR_BASE_URL_LOCALHOST");
        return new ResolvedBaseUrl(scheme + "://localhost:" + serverPort, warnings);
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
