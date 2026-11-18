package com.qrattend.attempt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qrattend.common.ApiError;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.HashUtil;
import com.qrattend.common.TimeUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class AttemptTokenFilter extends OncePerRequestFilter {

    public static final String ATTEMPT_ATTR = "currentAttempt";
    public static final String HEADER_ATTEMPT_TOKEN = "X-Attempt-Token";

    private final ExamAttemptRepository examAttemptRepository;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String path = request.getRequestURI();
        if (!path.startsWith("/api/v1/public/attempts/me")) {
            filterChain.doFilter(request, response);
            return;
        }

        String rawToken = request.getHeader(HEADER_ATTEMPT_TOKEN);
        if (rawToken == null || rawToken.isBlank()) {
            writeErrorResponse(response, HttpServletResponse.SC_UNAUTHORIZED, ErrorCode.UNAUTHORIZED,
                    "Thiếu header X-Attempt-Token để xác thực lượt thi");
            return;
        }

        String tokenHash = HashUtil.sha256Hex(rawToken.trim());
        Optional<ExamAttempt> attemptOpt = examAttemptRepository.findByTokenHash(tokenHash);
        if (attemptOpt.isEmpty()) {
            for (int i = 0; i < 3; i++) {
                try {
                    Thread.sleep(30);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    break;
                }
                attemptOpt = examAttemptRepository.findByTokenHash(tokenHash);
                if (attemptOpt.isPresent()) break;
            }
        }
        if (attemptOpt.isEmpty()) {
            writeErrorResponse(response, HttpServletResponse.SC_UNAUTHORIZED, ErrorCode.UNAUTHORIZED,
                    "Phiên làm bài không tồn tại hoặc token không hợp lệ");
            return;
        }

        ExamAttempt attempt = attemptOpt.get();
        request.setAttribute(ATTEMPT_ATTR, attempt);

        AttemptPrincipal principal = new AttemptPrincipal(
                attempt.getId(),
                attempt.getExamId(),
                attempt.getStudentCode(),
                attempt.getFullName()
        );

        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                principal,
                null,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_STUDENT"))
        );
        SecurityContextHolder.getContext().setAuthentication(authentication);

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
