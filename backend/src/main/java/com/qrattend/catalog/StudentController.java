package com.qrattend.catalog;

import com.qrattend.catalog.dto.CreateStudentRequest;
import com.qrattend.catalog.dto.FilterOptionsDto;
import com.qrattend.security.CurrentUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.qrattend.catalog.dto.StudentDto;
import com.qrattend.catalog.dto.UpdateStudentRequest;
import com.qrattend.common.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/students")
@RequiredArgsConstructor
public class StudentController {

    private final StudentService studentService;
    private final CatalogFilterService catalogFilterService;

    @GetMapping
    public ResponseEntity<PageResponse<StudentDto>> getStudents(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer cohort,
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) String term,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "default") String sort,
            @RequestParam(defaultValue = "asc") String dir,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        Sort sortObj;
        if ("default".equalsIgnoreCase(sort) || "cohort".equalsIgnoreCase(sort)) {
            sortObj = Sort.by(Sort.Order.desc("cohort").nullsLast(), Sort.Order.asc("studentCode"));
        } else {
            sortObj = dir.equalsIgnoreCase("desc") ? Sort.by(sort).descending() : Sort.by(sort).ascending();
        }
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)), sortObj);
        return ResponseEntity.ok(studentService.getStudents(q, cohort, classId, term, subjectId, currentUser.getId(), pageable));
    }

    /** Lựa chọn còn hợp lệ của các ô lọc Khóa / Lớp / Học kỳ / Môn học. */
    @GetMapping("/filter-options")
    public ResponseEntity<FilterOptionsDto> getFilterOptions(
            @RequestParam(required = false) Integer cohort,
            @RequestParam(required = false) Long classId,
            @RequestParam(required = false) String term,
            @RequestParam(required = false) Long subjectId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(catalogFilterService.studentPageOptions(currentUser.getId(), cohort, classId, term, subjectId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<StudentDto> getStudent(@PathVariable Long id) {
        return ResponseEntity.ok(studentService.getStudent(id));
    }

    @PostMapping
    public ResponseEntity<StudentDto> createStudent(@Valid @RequestBody CreateStudentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(studentService.createStudent(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<StudentDto> updateStudent(
            @PathVariable Long id,
            @Valid @RequestBody UpdateStudentRequest request
    ) {
        return ResponseEntity.ok(studentService.updateStudent(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteStudent(@PathVariable Long id) {
        studentService.deleteStudent(id);
        return ResponseEntity.noContent().build();
    }
}
