package com.qrattend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String publicBaseUrl = "";
    private boolean joinByCodeEnabled = false;

    public String getEffectivePublicBaseUrl() {
        if (publicBaseUrl != null && !publicBaseUrl.isBlank()) {
            return publicBaseUrl;
        }
        return "http://localhost:5173";
    }

    private Jwt jwt = new Jwt();
    private Attendance attendance = new Attendance();
    private Exam exam = new Exam();
    private Auth auth = new Auth();
    private RateLimit rateLimit = new RateLimit();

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
    }
}
