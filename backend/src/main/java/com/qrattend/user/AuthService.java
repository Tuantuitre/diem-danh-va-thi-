package com.qrattend.user;

import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.TimeUtil;
import com.qrattend.config.AppProperties;
import com.qrattend.security.CurrentUser;
import com.qrattend.security.JwtService;
import com.qrattend.user.dto.AuthDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AppProperties appProperties;
    private final com.qrattend.activity.ActivityLogService activityLogService;

    @Transactional
    public AuthDto.LoginResponse login(AuthDto.LoginRequest request) {
        String username = request.username().trim();

        // 1. Look up user. If not found, throw generic UNAUTHORIZED (do not reveal existence, do not count)
        User user = userRepository.findByUsername(username)
                .orElseGet(() -> {
                    activityLogService.record(0L, username, "UNKNOWN", "LOGIN_FAILED", "USER", null, "Đăng nhập thất bại: Tài khoản không tồn tại");
                    throw new AppException(ErrorCode.UNAUTHORIZED, "Sai tên đăng nhập hoặc mật khẩu");
                });

        LocalDateTime now = LocalDateTime.now();

        // 2. Check permanent lock
        if ("LOCKED".equalsIgnoreCase(user.getStatus())) {
            activityLogService.record(user.getId(), user.getUsername(), user.getRole(), "LOGIN_FAILED", "USER", user.getId(), "Đăng nhập thất bại: Tài khoản bị khoá vĩnh viễn");
            throw new AppException(ErrorCode.ACCOUNT_LOCKED, "Tài khoản đã bị quản trị viên khoá. Vui lòng liên hệ quản trị viên.");
        }

        // 3. Check temporary lock
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            long remainingSeconds = Duration.between(now, user.getLockedUntil()).getSeconds();
            if (remainingSeconds < 1) remainingSeconds = 1;
            activityLogService.record(user.getId(), user.getUsername(), user.getRole(), "LOGIN_FAILED", "USER", user.getId(), "Đăng nhập thất bại: Tài khoản đang bị tạm khoá (" + remainingSeconds + "s)");
            throw new AppException(
                    ErrorCode.ACCOUNT_TEMP_LOCKED,
                    "Tài khoản đang bị tạm khoá. Vui lòng thử lại sau " + remainingSeconds + " giây.",
                    Map.of("retryAfterSeconds", remainingSeconds)
            );
        }

        // 4. Verify password
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            activityLogService.record(user.getId(), user.getUsername(), user.getRole(), "LOGIN_FAILED", "USER", user.getId(), "Đăng nhập thất bại: Sai mật khẩu");
            handleFailedLogin(user, now);
            throw new AppException(ErrorCode.UNAUTHORIZED, "Sai tên đăng nhập hoặc mật khẩu");
        }

        // 5. Password correct: reset failed login count, lock level, and locked_until
        user.setFailedLoginCount(0);
        user.setLockLevel(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(now);
        userRepository.save(user);

        // Record successful login
        activityLogService.record(user.getId(), user.getUsername(), user.getRole(), "LOGIN", "USER", user.getId(), "Đăng nhập thành công vào hệ thống");

        // 6. Generate JWT
        String token = jwtService.generateToken(user.getUsername(), user.getRole(), user.isMustChangePassword());

        return new AuthDto.LoginResponse(
                token,
                AuthDto.UserDto.from(user),
                user.isMustChangePassword()
        );
    }

    private void handleFailedLogin(User user, LocalDateTime now) {
        int maxAttempts = appProperties.getAuth().getMaxFailedAttempts();
        List<Integer> lockMinutes = appProperties.getAuth().getLockMinutes();

        int currentFailed = user.getFailedLoginCount() + 1;

        if (currentFailed >= maxAttempts) {
            int level = user.getLockLevel();
            int minutes = (level < lockMinutes.size())
                    ? lockMinutes.get(level)
                    : lockMinutes.get(lockMinutes.size() - 1);

            user.setLockedUntil(now.plusMinutes(minutes));
            user.setLockLevel(level + 1);
            user.setFailedLoginCount(0);
            userRepository.save(user);

            log.warn("User {} temporarily locked for {} minutes (level {})", user.getUsername(), minutes, level + 1);
            long retrySeconds = (long) minutes * 60;
            throw new AppException(
                    ErrorCode.ACCOUNT_TEMP_LOCKED,
                    "Tài khoản bị tạm khoá " + minutes + " phút do nhập sai mật khẩu " + maxAttempts + " lần.",
                    Map.of("retryAfterSeconds", retrySeconds)
            );
        } else {
            user.setFailedLoginCount(currentFailed);
            userRepository.save(user);
        }
    }

    @Transactional
    public void changePassword(AuthDto.ChangePasswordRequest request) {
        CurrentUser currentUser = getCurrentUser();
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy thông tin tài khoản"));

        if (!passwordEncoder.matches(request.oldPassword(), user.getPasswordHash())) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Mật khẩu hiện tại không chính xác");
        }

        if (request.oldPassword().equals(request.newPassword())) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Mật khẩu mới phải khác mật khẩu hiện tại");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        userRepository.save(user);

        log.info("User {} successfully changed password", user.getUsername());
    }

    public CurrentUser getCurrentUser() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof CurrentUser currentUser) {
            return currentUser;
        }
        throw new AppException(ErrorCode.UNAUTHORIZED, "Chưa đăng nhập hoặc phiên làm việc đã hết hạn");
    }

    public AuthDto.UserDto getMe() {
        CurrentUser currentUser = getCurrentUser();
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy thông tin tài khoản"));
        return AuthDto.UserDto.from(user);
    }
}
