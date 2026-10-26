package com.qrattend.user;

import com.qrattend.common.PageResponse;
import com.qrattend.user.dto.AuthDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminUserService adminUserService;

    @GetMapping
    public PageResponse<AuthDto.UserDto> listUsers(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        return adminUserService.listUsers(q, role, status, pageable);
    }

    @GetMapping("/{id}")
    public AuthDto.UserDto getUser(@PathVariable Long id) {
        return adminUserService.getUser(id);
    }

    @PostMapping
    public AuthDto.UserDto createUser(@Valid @RequestBody AuthDto.CreateUserRequest request) {
        return adminUserService.createUser(request);
    }

    @PutMapping("/{id}")
    public AuthDto.UserDto updateUser(@PathVariable Long id, @Valid @RequestBody AuthDto.UpdateUserRequest request) {
        return adminUserService.updateUser(id, request);
    }

    @PutMapping("/{id}/faculty")
    public AuthDto.UserDto updateFaculty(@PathVariable Long id, @Valid @RequestBody AuthDto.UpdateFacultyRequest request) {
        return adminUserService.updateFaculty(id, request);
    }

    @PatchMapping("/{id}/role")
    public AuthDto.UserDto updateRole(@PathVariable Long id, @Valid @RequestBody AuthDto.UpdateRoleRequest request) {
        return adminUserService.updateRole(id, request);
    }

    @PatchMapping("/{id}/status")
    public AuthDto.UserDto updateStatus(@PathVariable Long id, @Valid @RequestBody AuthDto.UpdateStatusRequest request) {
        return adminUserService.updateStatus(id, request);
    }

    @PostMapping("/{id}/unlock")
    public AuthDto.UserDto unlockUser(@PathVariable Long id) {
        return adminUserService.unlockUser(id);
    }

    @PostMapping("/{id}/reset-password")
    public AuthDto.ResetPasswordResponse resetPassword(@PathVariable Long id) {
        return adminUserService.resetPassword(id);
    }
}
