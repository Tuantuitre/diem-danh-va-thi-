package com.qrattend.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

public class NetworkConfigTest {

    private final Path runtimeDir = Path.of("runtime");
    private final Path publicUrlFile = runtimeDir.resolve("public-url.txt");

    @BeforeEach
    void setUp() throws IOException {
        if (!Files.exists(runtimeDir)) {
            Files.createDirectories(runtimeDir);
        }
        Files.deleteIfExists(publicUrlFile);
    }

    @AfterEach
    void tearDown() throws IOException {
        Files.deleteIfExists(publicUrlFile);
    }

    @Test
    void testDetectLanIpv4ReturnsValidAddress() {
        String ip = AppProperties.detectLanIpv4();
        assertNotNull(ip, "LAN IP should never be null");
        assertFalse(ip.isBlank(), "LAN IP should not be blank");
        assertTrue(AppProperties.isIpv4Address(ip), "LAN IP should be a valid IPv4 address: " + ip);
        assertNotEquals("169.254.", ip.substring(0, Math.min(8, ip.length())), "LAN IP should not be link-local APIPA");
    }

    @Test
    void testStaleLanUrlDetection() {
        // A dummy private IP that does not exist on this machine
        String staleUrl = "http://192.168.254.253:8088";
        assertTrue(AppProperties.isStaleLanUrl(staleUrl), "Non-existent LAN IP should be marked stale");

        // Cloudflare tunnel URL is never stale
        String tunnelUrl = "https://demo-exam-session.trycloudflare.com";
        assertFalse(AppProperties.isStaleLanUrl(tunnelUrl), "Cloudflare tunnel URL should not be marked stale");

        // Localhost is never stale
        String localhostUrl = "http://localhost:8088";
        assertFalse(AppProperties.isStaleLanUrl(localhostUrl), "Localhost should not be marked stale");
        assertFalse(AppProperties.isStaleLanUrl("http://127.0.0.1:8088"), "127.0.0.1 should not be marked stale");

        // Real current machine LAN IP should not be stale
        String currentLanIp = AppProperties.detectLanIpv4();
        if (!"127.0.0.1".equals(currentLanIp)) {
            String currentUrl = "http://" + currentLanIp + ":8088";
            assertFalse(AppProperties.isStaleLanUrl(currentUrl), "Current machine IP should not be marked stale");
        }
    }

    @Test
    void testStaleFileAutoDeletedAndFallbackToLan() throws IOException {
        AppProperties props = new AppProperties();
        props.setServerPort(8088);

        // Write a stale IP to public-url.txt
        String staleUrl = "http://192.168.254.253:8088";
        Files.writeString(publicUrlFile, staleUrl);

        // Resolving public base URL should discard the stale file and fall back to real LAN IP
        AppProperties.ResolvedBaseUrl resolved = props.resolvePublicBaseUrl(null);
        assertNotNull(resolved.baseUrl());
        assertNotEquals(staleUrl, resolved.baseUrl(), "Should NOT use stale LAN IP from file");

        // Verify the stale file was automatically deleted
        assertFalse(Files.exists(publicUrlFile), "Stale public-url.txt should have been deleted");
    }

    @Test
    void testValidTunnelFilePreserved() throws IOException {
        AppProperties props = new AppProperties();
        props.setServerPort(8088);

        // Write a valid tunnel URL to public-url.txt
        String tunnelUrl = "https://my-exam-room.trycloudflare.com";
        Files.writeString(publicUrlFile, tunnelUrl);

        AppProperties.ResolvedBaseUrl resolved = props.resolvePublicBaseUrl(null);
        assertEquals(tunnelUrl, resolved.baseUrl(), "Valid tunnel URL should be preserved");
        assertTrue(Files.exists(publicUrlFile), "Tunnel public-url.txt should be kept");
    }

    @Test
    void testSanitizeBaseUrl() {
        assertEquals("http://192.168.1.50:8088", AppProperties.sanitizeBaseUrl("http://192.168.1.50:8088/"));
        assertEquals("https://test.trycloudflare.com", AppProperties.sanitizeBaseUrl("https://test.trycloudflare.com/path/abc"));
        assertNull(AppProperties.sanitizeBaseUrl("reset"));
        assertNull(AppProperties.sanitizeBaseUrl("lan"));
        assertNull(AppProperties.sanitizeBaseUrl(""));
    }
}
