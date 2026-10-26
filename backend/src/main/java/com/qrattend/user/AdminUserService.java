package com.qrattend.user;

import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.common.PageResponse;
import com.qrattend.security.CurrentUser;
import com.qrattend.user.dto.AuthDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;
    private final com.qrattend.activity.ActivityLogService activityLogService;

    public PageResponse<AuthDto.UserDto> listUsers(String query, String role, String status, Pageable pageable) {
        Page<User> page = userRepository.searchUsers(query, role, status, pageable);
        return PageResponse.of(page, AuthDto.UserDto::from);
    }

    public AuthDto.UserDto getUser(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy người dùng"));
        return AuthDto.UserDto.from(user);
    }

    @Transactional
    public AuthDto.UserDto createUser(AuthDto.CreateUserRequest request) {
        CurrentUser currentAdmin = authService.getCurrentUser();
        String username = request.username().trim();
        if (userRepository.existsByUsername(username)) {
            throw new AppException(ErrorCode.CONFLICT, "Tên đăng nhập '" + username + "' đã được sử dụng");
        }

        String rawPassword = (request.password() != null && !request.password().isBlank())
                ? request.password()
                : "123456";

        String role = request.role().toUpperCase();
        if ("MANAGER".equals(role) && request.facultyId() == null) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Tài khoản Quản lý Khoa (MANAGER) bắt buộc phải được gắn với một Khoa/Viện");
        }

        User user = User.builder()
                .username(username)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .fullName(request.fullName().trim())
                .email(request.email() != null ? request.email().trim() : null)
                .role(role)
                .facultyId(request.facultyId())
                .status("ACTIVE")
                .mustChangePassword(true) // Always true on new user
                .failedLoginCount(0)
                .lockLevel(0)
                .build();

        user = userRepository.save(user);
        log.info("Admin created new user: username={}, role={}", user.getUsername(), user.getRole());
        activityLogService.record(currentAdmin.getId(), currentAdmin.getUsername(), currentAdmin.getRole(),
                "CREATE_USER", "USER", user.getId(), "Tạo tài khoản: " + user.getUsername() + " (" + user.getRole() + ")");
        return AuthDto.UserDto.from(user);
    }

    @Transactional
    public AuthDto.UserDto updateUser(Long id, AuthDto.UpdateUserRequest request) {
        CurrentUser currentAdmin = authService.getCurrentUser();
        User user = userRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy người dùng"));

        String oldUsername = user.getUsername();
        String newUsername = request.username() != null ? request.username().trim() : "";
        boolean usernameChanged = !newUsername.isEmpty() && !newUsername.equals(oldUsername);
        if (usernameChanged) {
            // JWT dùng username làm subject -> admin tự đổi tên đăng nhập của mình sẽ làm token hiện tại mất hiệu lực
            if (currentAdmin.getId().equals(user.getId()) || currentAdmin.getUsername().equalsIgnoreCase(oldUsername)) {
                throw new AppException(ErrorCode.FORBIDDEN, "Quản trị viên không thể tự đổi tên đăng nhập của chính mình khi đang đăng nhập");
            }
            if (userRepository.existsByUsername(newUsername)) {
                throw new AppException(ErrorCode.CONFLICT, "Tên đăng nhập '" + newUsername + "' đã được sử dụng");
            }
            user.setUsername(newUsername);
        }

        user.setFullName(request.fullName().trim());
        user.setEmail(request.email() != null ? request.email().trim() : null);
        user.setFacultyId(request.facultyId());

        user = userRepository.save(user);
        String detail = usernameChanged
                ? "Cập nhật thông tin người dùng: " + oldUsername + " (đổi tên đăng nhập thành " + user.getUsername() + ")"
                : "Cập nhật thông tin người dùng: " + user.getUsername();
        activityLogService.record(currentAdmin.getId(), currentAdmin.getUsername(), currentAdmin.getRole(),
                "UPDATE_USER", "USER", user.getId(), detail);
        return AuthDto.UserDto.from(user);
    }

    @Transactional
    public AuthDto.UserDto updateFaculty(Long id, AuthDto.UpdateFacultyRequest request) {
        CurrentUser currentAdmin = authService.getCurrentUser();
        User user = userRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy người dùng"));
        user.setFacultyId(request.facultyId());
        user = userRepository.save(user);
        log.info("Admin updated faculty for user {}: facultyId={}", user.getUsername(), user.getFacultyId());
        activityLogService.record(currentAdmin.getId(), currentAdmin.getUsername(), currentAdmin.getRole(),
                "UPDATE_FACULTY", "USER", user.getId(), "Gán khoa cho người dùng: " + user.getUsername() + ", facultyId=" + user.getFacultyId());
        return AuthDto.UserDto.from(user);
    }

    @Transactional
    public AuthDto.UserDto updateRole(Long id, AuthDto.UpdateRoleRequest request) {
        CurrentUser currentAdmin = authService.getCurrentUser();
        User user = userRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy người dùng"));

        if (currentAdmin.getId().equals(user.getId()) || currentAdmin.getUsername().equalsIgnoreCase(user.getUsername())) {
            throw new AppException(ErrorCode.FORBIDDEN, "Quản trị viên không được tự thay đổi vai trò của chính mình");
        }

        String newRole = request.role().toUpperCase();
        if ("MANAGER".equals(newRole) && user.getFacultyId() == null) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Tài khoản Quản lý Khoa (MANAGER) bắt buộc phải được gắn với một Khoa/Viện");
        }

        user.setRole(newRole);
        user = userRepository.save(user);
        log.info("Admin updated role for user {}: {}", user.getUsername(), user.getRole());
        activityLogService.record(currentAdmin.getId(), currentAdmin.getUsername(), currentAdmin.getRole(),
                "UPDATE_ROLE", "USER", user.getId(), "Đổi vai trò người dùng: " + user.getUsername() + " sang " + user.getRole());
        return AuthDto.UserDto.from(user);
    }

    @Transactional
    public AuthDto.UserDto updateStatus(Long id, AuthDto.UpdateStatusRequest request) {
        CurrentUser currentAdmin = authService.getCurrentUser();
        User user = userRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy người dùng"));

        String newStatus = request.status().toUpperCase();
        if ("LOCKED".equalsIgnoreCase(newStatus)) {
            if (currentAdmin.getId().equals(user.getId()) || currentAdmin.getUsername().equalsIgnoreCase(user.getUsername())) {
                throw new AppException(ErrorCode.FORBIDDEN, "Quản trị viên tuyệt đối không được phép tự khoá tài khoản của chính mình");
            }
        }

        user.setStatus(newStatus);
        user = userRepository.save(user);
        log.info("Admin changed status for user {} to {}", user.getUsername(), newStatus);
        String action = "LOCKED".equalsIgnoreCase(newStatus) ? "LOCK_USER" : "UNLOCK_USER";
        activityLogService.record(currentAdmin.getId(), currentAdmin.getUsername(), currentAdmin.getRole(),
                action, "USER", user.getId(), "Chuyển trạng thái người dùng: " + user.getUsername() + " sang " + newStatus);
        return AuthDto.UserDto.from(user);
    }

    @Transactional
    public AuthDto.UserDto unlockUser(Long id) {
        CurrentUser currentAdmin = authService.getCurrentUser();
        User user = userRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy người dùng"));

        user.setStatus("ACTIVE");
        user.setLockedUntil(null);
        user.setLockLevel(0);
        user.setFailedLoginCount(0);

        user = userRepository.save(user);
        log.info("Admin fully unlocked user {}", user.getUsername());
        activityLogService.record(currentAdmin.getId(), currentAdmin.getUsername(), currentAdmin.getRole(),
                "UNLOCK_USER", "USER", user.getId(), "Mở khoá tài khoản người dùng: " + user.getUsername());
        return AuthDto.UserDto.from(user);
    }

    @Transactional
    public AuthDto.ResetPasswordResponse resetPassword(Long id) {
        CurrentUser currentAdmin = authService.getCurrentUser();
        User user = userRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy người dùng"));

        String tempPassword = generateTempPassword();
        user.setPasswordHash(passwordEncoder.encode(tempPassword));
        user.setMustChangePassword(true); // Mandatory change on next login
        user.setLockedUntil(null);
        user.setFailedLoginCount(0);
        user.setLockLevel(0);

        userRepository.save(user);
        log.info("Admin reset password for user {}", user.getUsername());
        activityLogService.record(currentAdmin.getId(), currentAdmin.getUsername(), currentAdmin.getRole(),
                "RESET_PASSWORD", "USER", user.getId(), "Đặt lại mật khẩu tạm cho người dùng: " + user.getUsername());

        return new AuthDto.ResetPasswordResponse(
                tempPassword,
                "Mật khẩu đã được đặt lại thành công. Người dùng sẽ phải đổi mật khẩu ở lần đăng nhập tiếp theo."
        );
    }

    private String generateTempPassword() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
        SecureRandom random = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        return sb.toString();
    }
}
