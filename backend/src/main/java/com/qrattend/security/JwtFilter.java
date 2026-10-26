package com.qrattend.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qrattend.common.ApiError;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.TimeUtil;
import com.qrattend.user.User;
import com.qrattend.user.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7).trim();
        if (!jwtService.validateToken(token)) {
            filterChain.doFilter(request, response);
            return;
        }

        String username = jwtService.extractUsername(token);
        if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            Optional<User> userOpt = userRepository.findByUsername(username);
            if (userOpt.isEmpty()) {
                filterChain.doFilter(request, response);
                return;
            }

            User user = userOpt.get();

            // Check if user is permanently locked
            if ("LOCKED".equalsIgnoreCase(user.getStatus())) {
                writeErrorResponse(response, HttpServletResponse.SC_FORBIDDEN, ErrorCode.ACCOUNT_LOCKED,
                        "Tài khoản đã bị quản trị viên khoá. Vui lòng liên hệ quản trị viên.");
                return;
            }

            // Check if user is temporarily locked
            if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(LocalDateTime.now())) {
                writeErrorResponse(response, 423, ErrorCode.ACCOUNT_TEMP_LOCKED,
                        "Tài khoản đang bị tạm khoá do nhập sai nhiều lần.");
                return;
            }

            // Check if password change is required
            String requestUri = request.getRequestURI();
            boolean isAllowedPwdChangeEndpoint = requestUri.endsWith("/auth/me")
                    || requestUri.endsWith("/auth/change-password")
                    || requestUri.endsWith("/auth/logout");

            if (user.isMustChangePassword() && !isAllowedPwdChangeEndpoint) {
                writeErrorResponse(response, HttpServletResponse.SC_FORBIDDEN, ErrorCode.MUST_CHANGE_PASSWORD,
                        "Bắt buộc đổi mật khẩu trước khi tiếp tục truy cập hệ thống.");
                return;
            }

            CurrentUser currentUser = new CurrentUser(
                    user.getId(),
                    user.getUsername(),
                    user.getFullName(),
                    user.getRole(),
                    user.isMustChangePassword()
            );

            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    currentUser,
                    null,
                    currentUser.getAuthorities()
            );
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        filterChain.doFilter(request, response);
    }

    private void writeErrorResponse(
            HttpServletResponse response,
            int httpStatus,
            ErrorCode errorCode,
            String message
    ) throws IOException {
        response.setStatus(httpStatus);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");

        ApiError apiError = ApiError.builder()
                .timestamp(TimeUtil.formatIso(TimeUtil.now()))
                .status(httpStatus)
                .code(errorCode.name())
                .message(message)
                .build();

        response.getWriter().write(objectMapper.writeValueAsString(apiError));
    }
}
