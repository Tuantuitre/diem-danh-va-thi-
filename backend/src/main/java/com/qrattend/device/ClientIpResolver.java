package com.qrattend.device;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * R2.4 / R7.2 — Trích xuất IP thật của client.
 * Chỉ tin header CF-Connecting-IP / X-Forwarded-For khi request đi qua reverse proxy nội bộ (loopback).
 */
@Component
public class ClientIpResolver {

    public String resolve(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String remoteAddr = request.getRemoteAddr();
        if (isLoopback(remoteAddr)) {
            String cfIp = request.getHeader("CF-Connecting-IP");
            if (cfIp != null && !cfIp.isBlank()) {
                return cfIp.trim();
            }
            String xff = request.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                int commaIdx = xff.indexOf(',');
                String first = commaIdx >= 0 ? xff.substring(0, commaIdx) : xff;
                if (!first.isBlank()) {
                    return first.trim();
                }
            }
        }
        return remoteAddr != null ? remoteAddr : "unknown";
    }

    public static boolean isLoopback(String ip) {
        if (ip == null) return false;
        String clean = ip.trim();
        return "127.0.0.1".equals(clean)
                || "::1".equals(clean)
                || "0:0:0:0:0:0:0:1".equals(clean)
                || clean.startsWith("127.");
    }
}
