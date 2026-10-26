package com.qrattend.user;

import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.config.AppProperties;
import com.qrattend.security.JwtService;
import com.qrattend.user.dto.AuthDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private com.qrattend.activity.ActivityLogService activityLogService;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AppProperties appProperties;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        appProperties = new AppProperties();
        appProperties.getJwt().setSecret("c7f8a9e0123456789abcdef0123456789abcdef0123456789abcdef012345678");
        appProperties.getAuth().setMaxFailedAttempts(5);
        appProperties.getAuth().setLockMinutes(List.of(1, 3, 5, 10, 20));

        jwtService = new JwtService(appProperties);
        authService = new AuthService(userRepository, passwordEncoder, jwtService, appProperties, activityLogService);
    }

    @Test
    void testSampleDataHash() {
        boolean matches = passwordEncoder.matches("123456", "$2a$10$xdCqIIM4mXRb4MUd9vYUOeJRh8GRROeOxxBXU4h7BLjHtaXf7eXDK");
        System.out.println("=== HASH MATCHES 123456: " + matches + " ===");
        assertThat(matches).isTrue();
    }

    @Test
    void testProgressiveLockout_Cycle1_LocksFor1Minute() {
        User user = User.builder()
                .id(1L)
                .username("testuser")
                .passwordHash(passwordEncoder.encode("correct-password"))
                .fullName("Test User")
                .role("TEACHER")
                .status("ACTIVE")
                .failedLoginCount(4) // 4 previous failures
                .lockLevel(0)
                .build();

        when(userRepository.findByUsername("testuser")).thenReturn(Optional.of(user));

        // 5th failed attempt should trigger level 1 lockout (1 minute)
        AuthDto.LoginRequest wrongRequest = new AuthDto.LoginRequest("testuser", "wrong-password");
        AppException ex = assertThrows(AppException.class, () -> authService.login(wrongRequest));

        assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_TEMP_LOCKED);
        assertThat(user.getLockLevel()).isEqualTo(1);
        assertThat(user.getLockedUntil()).isNotNull();
        assertThat(user.getFailedLoginCount()).isEqualTo(0);
        verify(userRepository).save(user);
    }

    @Test
    void testProgressiveLockout_Cycle2_LocksFor3Minutes() {
        User user = User.builder()
                .id(1L)
                .username("testuser")
                .passwordHash(passwordEncoder.encode("correct-password"))
                .fullName("Test User")
                .role("TEACHER")
                .status("ACTIVE")
                .failedLoginCount(4)
                .lockLevel(1) // Already at level 1
                .build();

        when(userRepository.findByUsername("testuser")).thenReturn(Optional.of(user));

        AuthDto.LoginRequest wrongRequest = new AuthDto.LoginRequest("testuser", "wrong-password");
        AppException ex = assertThrows(AppException.class, () -> authService.login(wrongRequest));

        assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_TEMP_LOCKED);
        assertThat(user.getLockLevel()).isEqualTo(2); // Progresses to level 2 (3 mins)
        verify(userRepository).save(user);
    }

    @Test
    void testPermanentLock_RejectsImmediately() {
        User user = User.builder()
                .id(1L)
                .username("lockeduser")
                .passwordHash(passwordEncoder.encode("password"))
                .fullName("Locked User")
                .role("TEACHER")
                .status("LOCKED")
                .build();

        when(userRepository.findByUsername("lockeduser")).thenReturn(Optional.of(user));

        AuthDto.LoginRequest request = new AuthDto.LoginRequest("lockeduser", "password");
        AppException ex = assertThrows(AppException.class, () -> authService.login(request));

        assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ACCOUNT_LOCKED);
    }

    @Test
    void testSuccessfulLogin_ResetsLockoutCounters() {
        User user = User.builder()
                .id(1L)
                .username("validuser")
                .passwordHash(passwordEncoder.encode("correct-password"))
                .fullName("Valid User")
                .role("TEACHER")
                .status("ACTIVE")
                .failedLoginCount(3)
                .lockLevel(2)
                .mustChangePassword(false)
                .build();

        when(userRepository.findByUsername("validuser")).thenReturn(Optional.of(user));

        AuthDto.LoginRequest request = new AuthDto.LoginRequest("validuser", "correct-password");
        AuthDto.LoginResponse response = authService.login(request);

        assertThat(response.token()).isNotNull();
        assertThat(user.getFailedLoginCount()).isEqualTo(0);
        assertThat(user.getLockLevel()).isEqualTo(0);
        assertThat(user.getLockedUntil()).isNull();
        verify(userRepository).save(user);
    }
}
