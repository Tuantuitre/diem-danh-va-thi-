package com.qrattend.config;

import jakarta.servlet.http.HttpServletRequest;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.net.DatagramSocket;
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

    private static java.nio.file.Path getPublicUrlFilePath() {
        java.nio.file.Path rootCandidate = java.nio.file.Path.of("runtime", "public-url.txt");
        if (java.nio.file.Files.exists(rootCandidate)) {
            return rootCandidate;
        }
        java.nio.file.Path parentCandidate = java.nio.file.Path.of("..", "runtime", "public-url.txt");
        if (java.nio.file.Files.exists(parentCandidate)) {
            return parentCandidate;
        }
        if (java.nio.file.Files.exists(java.nio.file.Path.of("pom.xml"))) {
            return parentCandidate;
        }
        return rootCandidate;
    }

    private String readPublicUrlFromFile() {
        long now = System.currentTimeMillis();
        if (now - lastFileCheckTime < FILE_CACHE_TTL_MS && cachedFileUrl != null) {
            if (isStaleLanUrl(cachedFileUrl)) {
                log.warn("[AppProperties] Cached URL {} chứa IP LAN không còn tồn tại trên máy. Hủy cache.", cachedFileUrl);
                cachedFileUrl = null;
            } else {
                return cachedFileUrl;
            }
        }
        lastFileCheckTime = now;
        try {
            java.nio.file.Path p = getPublicUrlFilePath();
            if (java.nio.file.Files.exists(p)) {
                String line = java.nio.file.Files.readString(p).trim();
                if (!line.isBlank()) {
                    String clean = stripTrailingSlash(line);
                    if (isStaleLanUrl(clean)) {
                        log.warn("[AppProperties] IP LAN trong runtime/public-url.txt ({}) không còn tồn tại trên card mạng nào của máy. Tự động xóa file để nhận diện lại IP mạng mới.", clean);
                        try {
                            java.nio.file.Files.deleteIfExists(p);
                        } catch (Exception ignored) {}
                        cachedFileUrl = null;
                        return null;
                    }
                    cachedFileUrl = clean;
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
        java.nio.file.Path targetFile = getPublicUrlFilePath();
        if (cleanUrl == null) {
            cachedFileUrl = null;
            lastFileCheckTime = System.currentTimeMillis();
            try {
                java.nio.file.Files.deleteIfExists(targetFile);
                log.info("[AppProperties] Cleared public base URL (reverted to LAN detection)");
            } catch (Exception e) {
                log.warn("[AppProperties] Could not delete {}: {}", targetFile, e.getMessage());
            }
            return;
        }
        cachedFileUrl = cleanUrl;
        lastFileCheckTime = System.currentTimeMillis();
        try {
            java.nio.file.Path dir = targetFile.getParent();
            if (dir != null && !java.nio.file.Files.exists(dir)) {
                java.nio.file.Files.createDirectories(dir);
            }
            java.nio.file.Files.writeString(
                    targetFile,
                    cleanUrl,
                    java.nio.charset.StandardCharsets.UTF_8
            );
            log.info("[AppProperties] Updated public base URL in {}: {}", targetFile, cleanUrl);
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
                String sanitized = sanitizeBaseUrl(envBase.trim());
                if (isStaleLanUrl(sanitized)) {
                    log.warn("[AppProperties] Biến môi trường PUBLIC_BASE_URL ({}) chứa IP LAN không còn trên máy. Bỏ qua để tự động nhận IP LAN hiện tại.", sanitized);
                } else {
                    chosenUrl = sanitized;
                }
            } else if (publicBaseUrl != null && !publicBaseUrl.isBlank()) {
                String sanitized = sanitizeBaseUrl(publicBaseUrl.trim());
                if (isStaleLanUrl(sanitized)) {
                    log.warn("[AppProperties] Cấu hình app.public-base-url ({}) chứa IP LAN không còn trên máy. Bỏ qua để tự động nhận IP LAN hiện tại.", sanitized);
                } else {
                    chosenUrl = sanitized;
                }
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

        // 4. LAN IP auto-detection
        if (chosenUrl == null) {
            String lanIp = detectLanIpv4();
            String scheme = sslEnabled ? "https" : "http";
            if (lanIp != null && !isLocalhostHost(lanIp)) {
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

    private static final String[] IGNORED_INTERFACE_KEYWORDS = {
        "virtual", "vbox", "vmware", "wsl", "vethernet", "hyper-v",
        "radmin", "hamachi", "zerotier", "tailscale", "wireguard",
        "openvpn", "tap", "tun", "docker", "npcap", "bluetooth",
        "teredo", "wan miniport", "filter", "pseudo", "loopback",
        "p2p", "awdl", "llw", "kernel debug", "ip-https", "6to4"
    };

    public static boolean isIgnoredInterface(NetworkInterface ni) {
        if (ni == null) return true;
        try {
            if (ni.isLoopback() || !ni.isUp() || ni.isVirtual() || ni.isPointToPoint()) {
                return true;
            }
        } catch (Exception e) {
            return true;
        }
        String combined = ((ni.getName() != null ? ni.getName() : "") + " " +
                           (ni.getDisplayName() != null ? ni.getDisplayName() : "")).toLowerCase();
        for (String kw : IGNORED_INTERFACE_KEYWORDS) {
            if (combined.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isValidLanIpv4(InetAddress addr) {
        if (!(addr instanceof Inet4Address)) return false;
        if (addr.isLoopbackAddress() || addr.isAnyLocalAddress() || addr.isLinkLocalAddress()) return false;
        String ip = addr.getHostAddress();
        if (ip.startsWith("169.254.") || ip.startsWith("127.") || ip.startsWith("192.168.56.") || "0.0.0.0".equals(ip)) {
            return false;
        }
        return addr.isSiteLocalAddress();
    }

    public static boolean isIpv4Address(String host) {
        if (host == null) return false;
        String[] parts = host.split("\\.");
        if (parts.length != 4) return false;
        try {
            for (String p : parts) {
                int n = Integer.parseInt(p);
                if (n < 0 || n > 255) return false;
            }
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    public static boolean isPrivateOrLocalIpv4(String ip) {
        if (ip == null) return false;
        if (ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("127.") || ip.startsWith("169.254.")) {
            return true;
        }
        if (ip.startsWith("172.")) {
            String[] parts = ip.split("\\.");
            if (parts.length >= 2) {
                try {
                    int second = Integer.parseInt(parts[1]);
                    return second >= 16 && second <= 31;
                } catch (NumberFormatException ignored) {}
            }
        }
        return false;
    }

    public static boolean isCurrentHostIp(String ip) {
        if (ip == null || ip.isBlank()) return false;
        if ("127.0.0.1".equals(ip) || "localhost".equalsIgnoreCase(ip)) {
            return true;
        }
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (!ni.isUp()) continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && ip.equalsIgnoreCase(addr.getHostAddress())) {
                        return true;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static boolean isStaleLanUrl(String url) {
        if (url == null || url.isBlank()) return false;
        try {
            String raw = url.trim();
            int schemeIdx = raw.indexOf("://");
            String hostAndPort = schemeIdx >= 0 ? raw.substring(schemeIdx + 3) : raw;
            int slashIdx = hostAndPort.indexOf('/');
            if (slashIdx >= 0) hostAndPort = hostAndPort.substring(0, slashIdx);
            int colonIdx = hostAndPort.indexOf(':');
            String host = colonIdx >= 0 ? hostAndPort.substring(0, colonIdx) : hostAndPort;

            if (host.isBlank()) return false;

            // Tunnel domains and DNS names are never stale LAN IPs
            if (!isIpv4Address(host)) {
                return false;
            }

            // Only private RFC 1918 / local IPs can be stale LAN IPs
            if (isPrivateOrLocalIpv4(host) && !host.startsWith("127.")) {
                return !isCurrentHostIp(host);
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static String detectLanIpv4() {
        // Tier 1: Kernel routing table lookup via UDP socket connect
        String[] testTargets = {"8.8.8.8", "1.1.1.1"};
        for (String target : testTargets) {
            try (DatagramSocket socket = new DatagramSocket()) {
                socket.connect(InetAddress.getByName(target), 10002);
                InetAddress local = socket.getLocalAddress();
                if (isValidLanIpv4(local)) {
                    NetworkInterface ni = NetworkInterface.getByInetAddress(local);
                    if (ni != null && !isIgnoredInterface(ni)) {
                        log.info("[AppProperties] Dò được IP LAN qua bảng định tuyến kernel: {} ({})", local.getHostAddress(), ni.getDisplayName());
                        return local.getHostAddress();
                    }
                }
            } catch (Exception ignored) {
            }
        }

        // Tier 2: Physical interface enumeration with intelligent scoring
        String bestIp = null;
        int bestScore = -1;
        String bestAdapterName = null;
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (isIgnoredInterface(ni)) continue;

                String name = ((ni.getName() != null ? ni.getName() : "") + " " +
                               (ni.getDisplayName() != null ? ni.getDisplayName() : "")).toLowerCase();

                int baseScore = 50;
                if (name.contains("wi-fi") || name.contains("wifi") || name.contains("wireless") || name.contains("wlan")) {
                    baseScore = 100;
                } else if (name.contains("ethernet") || name.contains("eth") || name.contains("en")) {
                    baseScore = 80;
                }

                try {
                    if (ni.supportsMulticast()) baseScore += 10;
                } catch (Exception ignored) {}

                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (!isValidLanIpv4(addr)) continue;

                    int score = baseScore;
                    String host = addr.getHostAddress();
                    if (host.startsWith("192.168.")) score += 20;
                    else if (host.startsWith("10.")) score += 20;
                    else if (host.startsWith("172.")) score += 10;

                    if (score > bestScore) {
                        bestScore = score;
                        bestIp = host;
                        bestAdapterName = ni.getDisplayName();
                    }
                }
            }
        } catch (Exception ignored) {
        }

        if (bestIp != null) {
            log.info("[AppProperties] Dò được IP LAN vật lý: {} ({})", bestIp, bestAdapterName);
            return bestIp;
        }

        // Tier 3: Any UP interface with a site-local IPv4 (relaxing interface name filter)
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;
                String lower = (ni.getName() + " " + ni.getDisplayName()).toLowerCase();
                if (lower.contains("loopback") || lower.contains("pseudo") || lower.contains("filter")) continue;

                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (isValidLanIpv4(addr)) {
                        log.info("[AppProperties] Dò được IP LAN qua card dự phòng: {} ({})", addr.getHostAddress(), ni.getDisplayName());
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
        }

        // Tier 4: getLocalHost fallback
        try {
            InetAddress local = InetAddress.getLocalHost();
            if (isValidLanIpv4(local)) {
                log.info("[AppProperties] Dò được IP LAN qua getLocalHost: {}", local.getHostAddress());
                return local.getHostAddress();
            }
        } catch (Exception ignored) {
        }

        // Tier 5: Localhost fallback
        log.warn("[AppProperties] Không phát hiện thấy mạng LAN nào hoạt động. Fallback về 127.0.0.1 (Offline mode).");
        return "127.0.0.1";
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
        private boolean allowLocalhostQr = true;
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
        private double matchThreshold = 0.35;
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
