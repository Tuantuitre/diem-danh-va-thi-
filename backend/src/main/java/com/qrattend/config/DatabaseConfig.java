package com.qrattend.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Cấu hình DataSource linh hoạt và tự động thích ứng với mọi máy tính:
 * - Hỗ trợ XAMPP mặc định (mật khẩu root rỗng "")
 * - Hỗ trợ MySQL chuẩn (mật khẩu root = "123456" hoặc "root")
 * - Tự động thử fallback khi bị lỗi Access Denied (error 1045), tránh crash khi clone sang máy khác.
 */
@Slf4j
@Configuration
public class DatabaseConfig {

    @Value("${spring.datasource.url}")
    private String url;

    @Value("${spring.datasource.username:root}")
    private String username;

    @Value("${spring.datasource.password:123456}")
    private String configuredPassword;

    @Value("${spring.datasource.hikari.maximum-pool-size:60}")
    private int maxPoolSize;

    @Value("${spring.datasource.hikari.minimum-idle:20}")
    private int minIdle;

    @Value("${spring.datasource.hikari.connection-timeout:20000}")
    private long connectionTimeout;

    @Bean
    @Primary
    public DataSource dataSource() {
        String effectivePassword = resolveWorkingPassword(url, username, configuredPassword);

        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(url);
        config.setUsername(username);
        config.setPassword(effectivePassword);
        config.setMaximumPoolSize(maxPoolSize);
        config.setMinimumIdle(minIdle);
        config.setConnectionTimeout(connectionTimeout);
        config.setPoolName("QrAttendHikariPool");

        return new HikariDataSource(config);
    }

    /**
     * Tự động thử nghiệm các mật khẩu phổ biến (configured -> rỗng cho XAMPP -> root -> 123456)
     * nếu mật khẩu ban đầu bị lỗi Access Denied (error 1045 / SQLState 28000).
     */
    public static String resolveWorkingPassword(String jdbcUrl, String user, String defaultPass) {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException ignored) {
        }

        List<String> candidates = new ArrayList<>();
        if (defaultPass != null) {
            candidates.add(defaultPass);
        }
        // XAMPP chuẩn: root không mật khẩu ("")
        if (!candidates.contains("")) {
            candidates.add("");
        }
        // MySQL chuẩn trên máy cá nhân
        if (!candidates.contains("123456")) {
            candidates.add("123456");
        }
        if (!candidates.contains("root")) {
            candidates.add("root");
        }

        for (String candidate : candidates) {
            try (Connection conn = DriverManager.getConnection(jdbcUrl, user, candidate)) {
                if (!candidate.equals(defaultPass)) {
                    log.info("[DatabaseConfig] Kết nối MySQL thành công với mật khẩu '{}' (fallback thay cho mật khẩu cấu hình).",
                            candidate.isEmpty() ? "<rỗng (XAMPP)>" : candidate);
                } else {
                    log.info("[DatabaseConfig] Kết nối MySQL thành công với mật khẩu đã cấu hình: '{}'",
                            candidate.isEmpty() ? "<rỗng>" : "******");
                }
                return candidate;
            } catch (SQLException e) {
                // Error 1045 = ER_ACCESS_DENIED_ERROR, SQLState 28000
                if (e.getErrorCode() == 1045 || "28000".equals(e.getSQLState())) {
                    log.debug("[DatabaseConfig] Mật khẩu '{}' không khớp (Access denied), thử tiếp ứng viên khác...",
                            candidate.isEmpty() ? "<rỗng>" : candidate);
                    continue;
                }
                // Nếu là lỗi server chưa bật hoặc lỗi khác, dừng thử và dùng defaultPass
                log.warn("[DatabaseConfig] Không thể kiểm tra trước MySQL qua DriverManager ({}: {}). Dùng mật khẩu cấu hình mặc định.",
                        e.getClass().getSimpleName(), e.getMessage());
                break;
            } catch (Exception ex) {
                log.warn("[DatabaseConfig] Lỗi kiểm tra kết nối: {}. Dùng mật khẩu cấu hình mặc định.", ex.getMessage());
                break;
            }
        }
        return defaultPass != null ? defaultPass : "";
    }
}
