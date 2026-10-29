package com.qrattend.catalog;

import com.qrattend.catalog.dto.CreateSubjectRequest;
import com.qrattend.catalog.dto.SubjectDto;
import com.qrattend.catalog.dto.UpdateSubjectRequest;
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

import java.util.List;

@RestController
@RequestMapping("/api/v1/subjects")
@RequiredArgsConstructor
public class SubjectController {

    private final SubjectService subjectService;
    private final CatalogFilterService catalogFilterService;

    @GetMapping
    public ResponseEntity<PageResponse<SubjectDto>> getSubjects(
            @RequestParam(required = false) Long facultyId,
            @RequestParam(required = false) Integer credits,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "name") String sort,
            @RequestParam(defaultValue = "asc") String dir
    ) {
        Sort sortObj = dir.equalsIgnoreCase("desc") ? Sort.by(sort).descending() : Sort.by(sort).ascending();
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)), sortObj);
        return ResponseEntity.ok(subjectService.getSubjects(facultyId, credits, q, pageable));
    }

    /** Lựa chọn còn hợp lệ của các ô lọc Khoa / Tín chỉ (S10). */
    @GetMapping("/filter-options")
    public ResponseEntity<com.qrattend.catalog.dto.FilterOptionsDto> getFilterOptions(
            @RequestParam(required = false) Long facultyId,
            @RequestParam(required = false) Integer credits,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        Long teacherId = currentUser != null ? currentUser.getId() : null;
        return ResponseEntity.ok(catalogFilterService.subjectPageOptions(teacherId, facultyId, credits));
    }

    @GetMapping("/all")
    public ResponseEntity<List<SubjectDto>> getAllSubjects(@RequestParam(required = false) Long facultyId) {
        return ResponseEntity.ok(subjectService.getAllSubjects(facultyId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SubjectDto> getSubject(@PathVariable Long id) {
        return ResponseEntity.ok(subjectService.getSubject(id));
    }

    @PostMapping
    public ResponseEntity<SubjectDto> createSubject(
            @Valid @RequestBody CreateSubjectRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        Long userId = currentUser != null ? currentUser.getId() : null;
        SubjectDto created = subjectService.createSubject(request, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{id}")
    public ResponseEntity<SubjectDto> updateSubject(
            @PathVariable Long id,
            @Valid @RequestBody UpdateSubjectRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        Long userId = currentUser != null ? currentUser.getId() : null;
        return ResponseEntity.ok(subjectService.updateSubject(id, request, userId));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteSubject(@PathVariable Long id) {
        subjectService.deleteSubject(id);
        return ResponseEntity.noContent().build();
    }
}
