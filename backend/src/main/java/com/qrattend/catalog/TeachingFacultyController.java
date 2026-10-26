package com.qrattend.catalog;

import com.qrattend.catalog.dto.AddTeachingFacultyRequest;
import com.qrattend.catalog.dto.FacultyDto;
import com.qrattend.catalog.dto.TeachingFacultyDto;
import com.qrattend.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** "Khoa đang dạy" của giảng viên đăng nhập. Chỉ vai trò TEACHER (xem WebSecurityConfig). */
@RestController
@RequestMapping("/api/v1/teaching-faculties")
@RequiredArgsConstructor
public class TeachingFacultyController {

    private final TeachingFacultyService teachingFacultyService;

    @GetMapping
    public ResponseEntity<List<TeachingFacultyDto>> list(@AuthenticationPrincipal CurrentUser me) {
        return ResponseEntity.ok(teachingFacultyService.list(me.getId()));
    }

    @GetMapping("/available")
    public ResponseEntity<List<FacultyDto>> available(@AuthenticationPrincipal CurrentUser me) {
        return ResponseEntity.ok(teachingFacultyService.available(me.getId()));
    }

    @PostMapping
    public ResponseEntity<TeachingFacultyDto> add(
            @Valid @RequestBody AddTeachingFacultyRequest request,
            @AuthenticationPrincipal CurrentUser me
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(teachingFacultyService.add(me.getId(), request.getFacultyId()));
    }

    @DeleteMapping("/{facultyId}")
    public ResponseEntity<Void> remove(@PathVariable Long facultyId, @AuthenticationPrincipal CurrentUser me) {
        teachingFacultyService.remove(me.getId(), facultyId);
        return ResponseEntity.noContent().build();
    }
}
