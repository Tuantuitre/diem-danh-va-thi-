package com.qrattend.catalog;

import com.qrattend.catalog.dto.AdminFacultyDto;
import com.qrattend.catalog.dto.CreateFacultyRequest;
import com.qrattend.catalog.dto.FacultyDto;
import com.qrattend.catalog.dto.UpdateFacultyRequest;
import com.qrattend.common.PageResponse;
import com.qrattend.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** CRUD khoa cho ADMIN (đã được /api/v1/admin/** giới hạn vai trò ADMIN ở WebSecurityConfig). */
@RestController
@RequestMapping("/api/v1/admin/faculties")
@RequiredArgsConstructor
public class AdminFacultyController {

    private final AdminFacultyService adminFacultyService;

    @GetMapping
    public ResponseEntity<PageResponse<AdminFacultyDto>> list(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)), Sort.by("name").ascending());
        return ResponseEntity.ok(adminFacultyService.list(q, pageable));
    }

    @PostMapping
    public ResponseEntity<FacultyDto> create(
            @Valid @RequestBody CreateFacultyRequest request,
            @AuthenticationPrincipal CurrentUser admin
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminFacultyService.create(request, admin));
    }

    @PutMapping("/{id}")
    public ResponseEntity<FacultyDto> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateFacultyRequest request,
            @AuthenticationPrincipal CurrentUser admin
    ) {
        return ResponseEntity.ok(adminFacultyService.update(id, request, admin));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal CurrentUser admin) {
        adminFacultyService.delete(id, admin);
        return ResponseEntity.noContent().build();
    }
}
