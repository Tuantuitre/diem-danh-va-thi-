package com.qrattend.exam;

import com.qrattend.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/exams")
public class ExamController {

    private final ExamService examService;
    private final com.qrattend.attendance.GeoStatsService geoStatsService;
    private final com.qrattend.face.FaceController faceController;

    // --- Exam Search & CRUD ---

    @GetMapping
    public ResponseEntity<List<ExamDto>> getExams(
            @RequestParam(required = false) Long courseSectionId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        boolean isAdmin = currentUser.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        return ResponseEntity.ok(examService.getExams(courseSectionId, status, q, currentUser.getId(), isAdmin));
    }

    @PostMapping
    public ResponseEntity<ExamDto> createExam(
            @Valid @RequestBody CreateExamRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(examService.createExam(request, currentUser.getId()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ExamDto> getExam(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        boolean isAdmin = currentUser.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        return ResponseEntity.ok(examService.getExamById(id, currentUser.getId(), isAdmin));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ExamDto> updateExam(
            @PathVariable Long id,
            @Valid @RequestBody UpdateExamRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examService.updateExam(id, request, currentUser.getId()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteExam(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        examService.deleteExam(id, currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/location")
    public ResponseEntity<ExamDto> updateLocation(
            @PathVariable Long id,
            @Valid @RequestBody UpdateExamLocationRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examService.updateLocation(id, request, currentUser.getId()));
    }

    @GetMapping("/{id}/geo-stats")
    public ResponseEntity<com.qrattend.attendance.GeoStatsService.GeoStatsResponseDto> getExamGeoStats(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(geoStatsService.getExamGeoStats(id, currentUser.getId()));
    }

    // --- Question Management & Masking ---

    @GetMapping("/{id}/questions")
    public ResponseEntity<List<QuestionDto>> getQuestions(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examService.getQuestions(id, currentUser.getId(), false));
    }

    @PostMapping("/{id}/questions")
    public ResponseEntity<List<QuestionDto>> saveQuestions(
            @PathVariable Long id,
            @RequestBody List<QuestionDto> questions,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examService.saveQuestions(id, questions, currentUser.getId()));
    }

    @PostMapping("/{id}/questions/single")
    public ResponseEntity<QuestionDto> addQuestion(
            @PathVariable Long id,
            @Valid @RequestBody QuestionDto question,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        question.setId(null);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(examService.saveQuestion(id, question, currentUser.getId()));
    }

    @PutMapping("/{id}/questions/{qid}")
    public ResponseEntity<QuestionDto> updateQuestion(
            @PathVariable Long id,
            @PathVariable Long qid,
            @Valid @RequestBody QuestionDto question,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        question.setId(qid);
        return ResponseEntity.ok(examService.saveQuestion(id, question, currentUser.getId()));
    }

    @DeleteMapping("/{id}/questions/{qid}")
    public ResponseEntity<Void> deleteQuestion(
            @PathVariable Long id,
            @PathVariable Long qid,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        examService.deleteQuestion(id, qid, currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/questions/reorder")
    public ResponseEntity<Void> reorderQuestions(
            @PathVariable Long id,
            @Valid @RequestBody ReorderQuestionsRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        examService.reorderQuestions(id, request.getQuestionIds(), currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/answers/reveal")
    public ResponseEntity<List<QuestionDto>> revealAnswers(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examService.revealAnswers(id, currentUser.getId()));
    }

    // --- Publish / Unpublish ---

    @PostMapping("/{id}/publish")
    public ResponseEntity<ExamDto> publishExam(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> payload,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        Integer geoRadiusM = null;
        if (payload != null && payload.get("geoRadiusM") != null) {
            geoRadiusM = ((Number) payload.get("geoRadiusM")).intValue();
        }
        return ResponseEntity.ok(examService.publishExam(id, geoRadiusM, currentUser.getId()));
    }

    @PostMapping("/{id}/unpublish")
    public ResponseEntity<ExamDto> unpublishExam(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examService.unpublishExam(id, currentUser.getId()));
    }

    // --- QR Code ---

    @GetMapping("/{id}/qr")
    public ResponseEntity<?> getQr(
            @PathVariable Long id,
            @RequestParam(defaultValue = "json") String format,
            @RequestParam(defaultValue = "400") int size,
            @AuthenticationPrincipal CurrentUser currentUser,
            jakarta.servlet.http.HttpServletRequest httpRequest
    ) {
        ExamQrResponse info = examService.getQrInfo(id, currentUser.getId(), httpRequest);
        if ("png".equalsIgnoreCase(format)) {
            byte[] imageBytes = examService.generateQrCodePng(info.getJoinUrl(), size, size);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.IMAGE_PNG_VALUE)
                    .body(imageBytes);
        }
        return ResponseEntity.ok(info);
    }

    // --- Preview [AGENT-ADDED NEW-011] ---

    @GetMapping("/{id}/preview")
    public ResponseEntity<ExamPreviewDto> getPreview(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examService.getPreview(id, currentUser.getId()));
    }

    // --- Excel Import [AGENT-ADDED NEW-010] ---

    @PostMapping("/{id}/questions/import")
    public ResponseEntity<List<QuestionDto>> importQuestions(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(examService.importQuestionsFromExcel(id, file, currentUser.getId()));
    }

    // --- B7 / R12.2: Lịch sử rà soát theo đề thi ---

    @GetMapping("/{id}/review-history")
    public ResponseEntity<com.qrattend.face.FaceController.ExamReviewHistoryDto> getExamReviewHistory(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(faceController.buildExamReviewHistory(id, currentUser.getId()));
    }
}
