package com.qrattend.catalog;

import com.qrattend.catalog.dto.*;
import com.qrattend.common.PageResponse;
import com.qrattend.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/course-sections")
@RequiredArgsConstructor
public class CourseSectionController {

    private final CourseSectionService courseSectionService;

    @GetMapping
    public ResponseEntity<PageResponse<CourseSectionDto>> getCourseSections(
            @RequestParam(required = false) String term,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long classId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        return ResponseEntity.ok(courseSectionService.getCourseSections(currentUser.getId(), term, subjectId, classId, pageable));
    }

    @GetMapping("/all")
    public ResponseEntity<List<CourseSectionDto>> getAllTeacherCourseSections(
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(courseSectionService.getAllTeacherCourseSections(currentUser.getId()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CourseSectionDto> getCourseSection(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(courseSectionService.getCourseSection(id, currentUser.getId()));
    }

    @PostMapping
    public ResponseEntity<CourseSectionDto> createCourseSection(
            @Valid @RequestBody CreateCourseSectionRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        CourseSectionDto created = courseSectionService.createCourseSection(request, currentUser.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{id}")
    public ResponseEntity<CourseSectionDto> updateCourseSection(
            @PathVariable Long id,
            @Valid @RequestBody UpdateCourseSectionRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(courseSectionService.updateCourseSection(id, request, currentUser.getId()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteCourseSection(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        courseSectionService.deleteCourseSection(id, currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/ban-override/{studentId}")
    public ResponseEntity<Void> setBanOverride(
            @PathVariable Long id,
            @PathVariable Long studentId,
            @Valid @RequestBody BanOverrideRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        courseSectionService.setBanOverride(id, studentId, request, currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}/ban-override/{studentId}")
    public ResponseEntity<Void> deleteBanOverride(
            @PathVariable Long id,
            @PathVariable Long studentId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        courseSectionService.deleteBanOverride(id, studentId, currentUser.getId());
        return ResponseEntity.noContent().build();
    }
}
