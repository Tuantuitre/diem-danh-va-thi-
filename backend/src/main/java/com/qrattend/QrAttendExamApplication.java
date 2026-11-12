package com.qrattend;

import com.qrattend.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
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
            String port = env.getProperty("server.port", String.valueOf(appProperties.getServerPort()));
            boolean sslEnabled = appProperties.isSslEnabled();
            String protocol = sslEnabled ? "https" : "http";
            String lanIp = AppProperties.detectLanIpv4();
            String effectiveUrl = appProperties.getEffectivePublicBaseUrl();

            log.info("=================================================================");
            log.info("  QR Attend & Exam Backend is running!");
            log.info("  Local URL:     {}://localhost:{}", protocol, port);
            log.info("  LAN URL:       {}://{}:{}", protocol, lanIp, port);
            log.info("  Effective URL: {}", effectiveUrl);
            log.info("=================================================================");
            printTerminalQrCode(effectiveUrl);
        };
    }

    private void printTerminalQrCode(String url) {
        if (url == null || url.isBlank()) return;
        try {
            var writer = new com.google.zxing.qrcode.QRCodeWriter();
            var hints = java.util.Map.of(
                    com.google.zxing.EncodeHintType.MARGIN, 1,
                    com.google.zxing.EncodeHintType.ERROR_CORRECTION, com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M
            );
            var matrix = writer.encode(url, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0, hints);
            int width = matrix.getWidth();
            int height = matrix.getHeight();

            StringBuilder sb = new StringBuilder();
            sb.append("\n  =================================================================\n");
            sb.append("    [MA QR KET NOI LAN - QUET TRUC TIEP BANG CAMERA DIEN THOAI]\n");
            sb.append("  =================================================================\n");
            for (int y = 0; y < height; y += 2) {
                sb.append("    ");
                for (int x = 0; x < width; x++) {
                    boolean top = matrix.get(x, y);
                    boolean bottom = (y + 1 < height) && matrix.get(x, y + 1);
                    if (top && bottom) {
                        sb.append("█");
                    } else if (top) {
                        sb.append("▀");
                    } else if (bottom) {
                        sb.append("▄");
                    } else {
                        sb.append(" ");
                    }
                }
                sb.append("\n");
            }
            sb.append("    URL ket noi: ").append(url).append("\n");
            sb.append("  =================================================================\n");
            System.out.println(sb.toString());
        } catch (Exception e) {
            log.debug("Could not render terminal QR: {}", e.getMessage());
        }
    }
}
