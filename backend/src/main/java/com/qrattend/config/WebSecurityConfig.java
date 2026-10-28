package com.qrattend.config;

import com.qrattend.security.JwtFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class WebSecurityConfig {

    private final CorsConfigurationSource corsConfigurationSource;
    private final JwtFilter jwtFilter;
    private final com.qrattend.attempt.AttemptTokenFilter attemptTokenFilter;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // 1. Admin API routes only
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")

                        // 2. Manager API routes only
                        .requestMatchers("/api/v1/manager/**").hasRole("MANAGER")

                        // 3. Shared read-only routes for catalogs
                        .requestMatchers(org.springframework.http.HttpMethod.GET,
                                "/api/v1/faculties/**",
                                "/api/v1/classes/**",
                                "/api/v1/subjects/**",
                                "/api/v1/course-sections/**"
                        ).hasAnyRole("ADMIN", "TEACHER", "MANAGER")

                        // 3b. Danh mục khoa gốc (thêm / sửa / xoá) CHỈ do ADMIN quản lý qua /api/v1/admin/faculties.
                        //     Giảng viên chỉ được xem danh mục và tự bổ sung "khoa đang dạy" (/api/v1/teaching-faculties).
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/faculties/**").denyAll()
                        .requestMatchers(org.springframework.http.HttpMethod.PUT, "/api/v1/faculties/**").denyAll()
                        .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/v1/faculties/**").denyAll()

                        // 4. Teacher API routes only
                        .requestMatchers(
                                "/api/v1/teaching-faculties/**",
                                "/api/v1/attendance/**",
                                "/api/v1/exams/**",
                                "/api/v1/face/**",
                                "/api/v1/faculties/**",
                                "/api/v1/classes/**",
                                "/api/v1/subjects/**",
                                "/api/v1/students/**",
                                "/api/v1/course-sections/**",
                                "/api/v1/dashboard/**",
                                "/api/v1/history/**",
                                "/api/v1/reports/**"
                        ).hasRole("TEACHER")

                        // 4. Public API & Login endpoint (Must come BEFORE /api/v1/auth/**)
                        .requestMatchers(
                                "/api/v1/public/**",
                                "/api/v1/auth/login"
                        ).permitAll()

                        // 5. Authenticated user common endpoints (/me, /change-password, etc.)
                        .requestMatchers("/api/v1/auth/**").authenticated()

                        // 6. SPA Frontend & Static Assets (non-API)
                        .requestMatchers(
                                "/",
                                "/index.html",
                                "/favicon.ico",
                                "/assets/**",
                                "/*.js",
                                "/*.css",
                                "/*.png",
                                "/*.svg",
                                "/*.ico",
                                "/*.woff",
                                "/*.woff2",
                                "/*.ttf",
                                "/ws/**",
                                "/error",
                                "/login",
                                "/change-password",
                                "/admin",
                                "/admin/**",
                                "/catalog/**",
                                "/attendance",
                                "/attendance/**",
                                "/exams",
                                "/exams/**",
                                "/history",
                                "/face",
                                "/face/**",
                                "/join",
                                "/j/**",
                                "/diag",
                                "/a/**",
                                "/e/**",
                                "/result",
                                "/result/**"
                        ).permitAll()

                        // 7. Any other endpoint
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(attemptTokenFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
