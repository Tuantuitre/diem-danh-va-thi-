package com.qrattend.user.dto;

import com.qrattend.common.TimeUtil;
import com.qrattend.user.User;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class AuthDto {

    public record LoginRequest(
            @NotBlank(message = "Tên đăng nhập không được để trống")
            String username,

            @NotBlank(message = "Mật khẩu không được để trống")
            String password
    ) {}

    public record LoginResponse(
            String token,
            UserDto user,
            boolean mustChangePassword
    ) {}

    public record ChangePasswordRequest(
            @NotBlank(message = "Mật khẩu hiện tại không được để trống")
            String oldPassword,

            @NotBlank(message = "Mật khẩu mới không được để trống")
            @Size(min = 6, message = "Mật khẩu mới phải có ít nhất 6 ký tự")
            String newPassword
    ) {}

    public record UserDto(
            Long id,
            String username,
            String fullName,
            String email,
            String role,
            Long facultyId,
            String status,
            boolean mustChangePassword,
            int failedLoginCount,
            int lockLevel,
            String lockedUntil
    ) {
        public static UserDto from(User user) {
            return new UserDto(
                    user.getId(),
                    user.getUsername(),
                    user.getFullName(),
                    user.getEmail(),
                    user.getRole(),
                    user.getFacultyId(),
                    user.getStatus(),
                    user.isMustChangePassword(),
                    user.getFailedLoginCount(),
                    user.getLockLevel(),
                    user.getLockedUntil() != null ? TimeUtil.formatIso(user.getLockedUntil()) : null
            );
        }
    }

    public record CreateUserRequest(
            @NotBlank(message = "Tên đăng nhập không được để trống")
            @Size(min = 3, max = 50, message = "Tên đăng nhập phải từ 3 đến 50 ký tự")
            String username,

            String password,

            @NotBlank(message = "Họ và tên không được để trống")
            String fullName,

            String email,

            @NotBlank(message = "Vai trò không được để trống")
            String role,

            Long facultyId
    ) {}

    public record UpdateUserRequest(
            // Tên đăng nhập: null/trống = giữ nguyên; có giá trị = đổi (admin không tự đổi của chính mình)
            @Size(min = 3, max = 50, message = "Tên đăng nhập phải từ 3 đến 50 ký tự")
            @Pattern(regexp = "^[a-zA-Z0-9_]*$", message = "Tên đăng nhập chỉ gồm chữ cái, số và dấu gạch dưới")
            String username,

            @NotBlank(message = "Họ và tên không được để trống")
            String fullName,

            String email,

            Long facultyId
    ) {}

    public record UpdateRoleRequest(
            @NotBlank(message = "Vai trò không được để trống")
            String role
    ) {}

    public record UpdateStatusRequest(
            @NotBlank(message = "Trạng thái không được để trống")
            String status
    ) {}

    public record UpdateFacultyRequest(
            Long facultyId
    ) {}

    public record ResetPasswordResponse(
            String tempPassword,
            String message
    ) {}
}
