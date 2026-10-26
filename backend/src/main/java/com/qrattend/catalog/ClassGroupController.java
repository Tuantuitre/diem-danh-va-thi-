package com.qrattend.catalog;

import com.qrattend.catalog.dto.*;
import com.qrattend.common.PageResponse;
import com.qrattend.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/classes")
@RequiredArgsConstructor
public class ClassGroupController {

    private final ClassGroupService classGroupService;
    private final CatalogFilterService catalogFilterService;

    @GetMapping
    public ResponseEntity<PageResponse<ClassGroupDto>> getClasses(
            @RequestParam(required = false) Long facultyId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String term,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "name") String sort,
            @RequestParam(defaultValue = "asc") String dir,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        Sort sortObj = dir.equalsIgnoreCase("desc") ? Sort.by(sort).descending() : Sort.by(sort).ascending();
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)), sortObj);
        return ResponseEntity.ok(classGroupService.getClasses(
                facultyId, q, term, subjectId, currentUser.getId(), pageable));
    }

    /** Lựa chọn còn hợp lệ của các ô lọc Học kỳ / Môn học theo khoa + ô còn lại đang chọn. */
    @GetMapping("/filter-options")
    public ResponseEntity<FilterOptionsDto> getFilterOptions(
            @RequestParam(required = false) Long facultyId,
            @RequestParam(required = false) String term,
            @RequestParam(required = false) Long subjectId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(catalogFilterService.classPageOptions(currentUser.getId(), facultyId, term, subjectId));
    }

    @GetMapping("/all")
    public ResponseEntity<List<ClassGroupDto>> getAllClasses(@RequestParam(required = false) Long facultyId) {
        return ResponseEntity.ok(classGroupService.getAllClasses(facultyId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ClassGroupDto> getClassGroup(@PathVariable Long id) {
        return ResponseEntity.ok(classGroupService.getClassGroup(id));
    }

    @PostMapping
    public ResponseEntity<ClassGroupDto> createClassGroup(
            @Valid @RequestBody CreateClassGroupRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        Long userId = currentUser != null ? currentUser.getId() : null;
        ClassGroupDto created = classGroupService.createClassGroup(request, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{id}")
    public ResponseEntity<ClassGroupDto> updateClassGroup(
            @PathVariable Long id,
            @Valid @RequestBody UpdateClassGroupRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        Long userId = currentUser != null ? currentUser.getId() : null;
        return ResponseEntity.ok(classGroupService.updateClassGroup(id, request, userId));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteClassGroup(@PathVariable Long id, @AuthenticationPrincipal CurrentUser currentUser) {
        classGroupService.deleteClassGroup(id, currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/delete-impact")
    public ResponseEntity<ClassDeleteImpactDto> getDeleteImpact(@PathVariable Long id, @AuthenticationPrincipal CurrentUser currentUser) {
        return ResponseEntity.ok(classGroupService.getDeleteImpact(id, currentUser.getId()));
    }

    /** Hoàn thành (chốt) lớp dạy: sau đó không xoá được. */
    @PostMapping("/{id}/complete")
    public ResponseEntity<ClassGroupDto> completeClassGroup(@PathVariable Long id) {
        return ResponseEntity.ok(classGroupService.completeClassGroup(id));
    }

    @GetMapping("/{id}/students")
    public ResponseEntity<List<StudentDto>> getStudentsInClass(@PathVariable Long id) {
        return ResponseEntity.ok(classGroupService.getStudentsInClass(id));
    }

    @PostMapping("/{id}/students")
    public ResponseEntity<StudentDto> addStudentToClass(
            @PathVariable Long id,
            @RequestBody AddStudentToClassRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(classGroupService.addStudentToClass(id, request));
    }

    @DeleteMapping("/{id}/students/{studentId}")
    public ResponseEntity<Void> removeStudentFromClass(
            @PathVariable Long id,
            @PathVariable Long studentId
    ) {
        classGroupService.removeStudentFromClass(id, studentId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/{id}/students/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportStudentsResponse> importStudents(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.ok(classGroupService.importStudentsFromExcel(id, file));
    }
}
