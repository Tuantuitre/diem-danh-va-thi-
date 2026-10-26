package com.qrattend;

import com.qrattend.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Enumeration;

import org.springframework.scheduling.annotation.EnableScheduling;

@Slf4j
@EnableScheduling
@SpringBootApplication
public class QrAttendExamApplication {

    public static void main(String[] args) {
        SpringApplication.run(QrAttendExamApplication.class, args);
    }

    @Bean
    public CommandLineRunner printStartupInfo(Environment env, AppProperties appProperties) {
        return args -> {
            String port = env.getProperty("server.port", "8080");
            boolean sslEnabled = Boolean.parseBoolean(env.getProperty("server.ssl.enabled", "false"));
            String protocol = sslEnabled ? "https" : "http";
            String lanIp = detectLanIp();

            log.info("=================================================================");
            log.info("  QR Attend & Exam Backend is running!");
            log.info("  Local URL:    {}://localhost:{}", protocol, port);
            log.info("  LAN URL:      {}://{}:{}", protocol, lanIp, port);
            if (appProperties.getPublicBaseUrl() != null && !appProperties.getPublicBaseUrl().isBlank()) {
                log.info("  Configured Public URL: {}", appProperties.getPublicBaseUrl());
            } else {
                log.info("  Effective Public URL:  {}://{}:{}", protocol, lanIp, port);
            }
            log.info("=================================================================");
        };
    }

    private String detectLanIp() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (ni.isLoopback() || !ni.isUp()) {
                    continue;
                }
                Enumeration<InetAddress> addresses = ni.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress addr = addresses.nextElement();
                    if (!addr.isLoopbackAddress() && addr.isSiteLocalAddress() && addr.getHostAddress().contains(".")) {
                        return addr.getHostAddress();
                    }
                }
            }
            return InetAddress.getLocalHost().getHostAddress();
        } catch (Exception e) {
            return "127.0.0.1";
        }
    }
}
