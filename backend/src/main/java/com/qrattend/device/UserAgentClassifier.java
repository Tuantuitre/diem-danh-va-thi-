package com.qrattend.device;

import org.springframework.stereotype.Component;

/**
 * R3.1 — Phân loại thiết bị từ chuỗi User-Agent phía server.
 * Kết quả: phone | tablet | desktop | unknown.
 */
@Component
public class UserAgentClassifier {

    public String classify(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return "unknown";
        }
        String ua = userAgent.toLowerCase();

        // Tablet detection first (iPad, Android without Mobile, Tablet, Kindle, Silk, PlayBook)
        if (ua.contains("ipad") || ua.contains("tablet") || ua.contains("playbook") || ua.contains("silk")
                || (ua.contains("android") && !ua.contains("mobile"))) {
            return "tablet";
        }

        // Phone detection (iPhone, iPod, Android + Mobile, Windows Phone, Mobi)
        if (ua.contains("iphone") || ua.contains("ipod") || ua.contains("windows phone")
                || (ua.contains("android") && ua.contains("mobile"))
                || ua.contains("mobi")) {
            return "phone";
        }

        // Desktop detection (Windows NT, Macintosh, X11, Linux x86_64, CrOS)
        if (ua.contains("windows nt") || ua.contains("macintosh") || ua.contains("mac os x")
                || ua.contains("x11") || ua.contains("cros") || ua.contains("linux x86_64")) {
            return "desktop";
        }

        return "unknown";
    }
}
