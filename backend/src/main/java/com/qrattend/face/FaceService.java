package com.qrattend.face;

import com.qrattend.common.TimeUtil;
import com.qrattend.config.AppProperties;
import com.qrattend.join.RotatingQrService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;

/**
 * R11.2 / R11.4 / R11.5 — Dịch vụ đăng ký lần đầu và đối sánh khuôn mặt ẩn danh.
 * Ảnh chỉ được xử lý trong bộ nhớ (RAM) rồi huỷ ngay; kết quả trả về cho hệ thống chỉ là trạng thái chữ.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FaceService {

    private final FaceProfileRepository faceProfileRepository;
    private final FaceCheckRepository faceCheckRepository;
    private final FaceExemptionRepository faceExemptionRepository;
    private final FaceCryptoService faceCryptoService;
    private final FaceClient faceClient;
    private final RotatingQrService rotatingQrService;
    private final AppProperties appProperties;

    public record FaceVerificationOutcome(
            String faceStatus, // NONE | ENROLLED | VERIFIED | MISMATCH | MISSING | EXEMPT
            String flag,       // null | FACE_MISMATCH | FACE_MISSING
            String reason      // null | NO_FACE | MULTI_FACE | LOW_QUALITY | NO_CAMERA | TIMEOUT | BELOW_THRESHOLD
    ) {}

    public boolean isFaceEnabled() {
        return appProperties.getFace().isEnabled();
    }

    public boolean isStudentExempt(String studentCode, Long courseSectionId) {
        if (studentCode == null || courseSectionId == null) return false;
        Optional<FaceExemption> exOpt = faceExemptionRepository
                .findByStudentCodeIgnoreCaseAndCourseSectionId(studentCode.trim(), courseSectionId);
        if (exOpt.isEmpty()) return false;
        FaceExemption ex = exOpt.get();
        if (ex.getExpiresAt() != null && TimeUtil.now().isAfter(ex.getExpiresAt())) {
            return false;
        }
        return true;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public FaceVerificationOutcome verifyAndRecordForAttendance(
            Long recordId,
            String studentCode,
            Long courseSectionId,
            String base64Image,
            String captureNonce
    ) {
        return evaluateAndRecord("ATTENDANCE", recordId, studentCode, courseSectionId, base64Image, captureNonce, "FIRST_ATTENDANCE");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public FaceVerificationOutcome verifyAndRecordForExam(
            Long attemptId,
            String studentCode,
            Long courseSectionId,
            String base64Image,
            String captureNonce,
            boolean isRecheck
    ) {
        String kind = isRecheck ? "EXAM_RECHECK" : "EXAM";
        return evaluateAndRecord(kind, attemptId, studentCode, courseSectionId, base64Image, captureNonce, "FIRST_EXAM");
    }

    private FaceVerificationOutcome evaluateAndRecord(
            String kind,
            Long refId,
            String studentCode,
            Long courseSectionId,
            String base64Image,
            String captureNonce,
            String enrollSource
    ) {
        if (!appProperties.getFace().isEnabled()) {
            return new FaceVerificationOutcome("NONE", null, null);
        }

        String cleanCode = studentCode.trim().toUpperCase();

        // 1. Check exemption
        if (isStudentExempt(cleanCode, courseSectionId)) {
            if (refId != null) {
                saveFaceCheck(kind, refId, cleanCode, "EXEMPT", null, null);
            }
            return new FaceVerificationOutcome("EXEMPT", null, null);
        }

        // 2. Check if image provided
        byte[] imageBytes = decodeBase64Image(base64Image);
        if (imageBytes == null || imageBytes.length == 0) {
            if (refId != null) {
                saveFaceCheck(kind, refId, cleanCode, "MISSING", null, "NO_CAMERA");
            }
            return new FaceVerificationOutcome("MISSING", "FACE_MISSING", "NO_CAMERA");
        }

        // Consume captureNonce if supplied (optional if student retried within same form)
        if (captureNonce != null && !captureNonce.isBlank()) {
            rotatingQrService.consumeCaptureNonce(captureNonce);
        }

        // 3. Call Python face-service
        FaceClient.EmbeddingResult embedRes = faceClient.extractEmbedding(imageBytes);
        if (!embedRes.ok() || embedRes.vector() == null) {
            String reason = embedRes.errorReason() != null ? embedRes.errorReason() : "NO_FACE";
            if (embedRes.serviceUnavailable() || "SERVICE_UNAVAILABLE".equals(reason) || "TIMEOUT".equals(reason)) {
                log.warn("Face microservice unavailable/timeout ({}) for student {}", reason, cleanCode);
                if (refId != null) {
                    saveFaceCheck(kind, refId, cleanCode, "UNAVAILABLE", null, reason);
                }
                return new FaceVerificationOutcome("UNAVAILABLE", null, reason);
            }
            if (refId != null) {
                saveFaceCheck(kind, refId, cleanCode, "MISSING", null, reason);
            }
            return new FaceVerificationOutcome("MISSING", "FACE_MISSING", reason);
        }

        float[] liveVector = embedRes.vector();
        Optional<FaceProfile> profileOpt = faceProfileRepository.findByStudentCodeIgnoreCase(cleanCode);

        // 4. First-time enrollment!
        if (profileOpt.isEmpty()) {
            byte[] templateBytes = faceCryptoService.floatsToBytes(liveVector);
            byte[] templateEnc = faceCryptoService.encrypt(templateBytes);
            String refFile = faceCryptoService.saveEncryptedReferenceImage(cleanCode, imageBytes);

            FaceProfile created = FaceProfile.builder()
                    .studentCode(cleanCode)
                    .templateEnc(templateEnc)
                    .refImageEnc(refFile)
                    .enrolledAt(TimeUtil.now())
                    .enrolledSource(enrollSource)
                    .build();
            faceProfileRepository.save(created);

            if (refId != null) {
                saveFaceCheck(kind, refId, cleanCode, "ENROLLED", BigDecimal.ONE, null);
            }
            return new FaceVerificationOutcome("ENROLLED", null, null);
        }

        // 5. Compare against enrolled template
        FaceProfile profile = profileOpt.get();
        byte[] decryptedBytes = faceCryptoService.decrypt(profile.getTemplateEnc());
        float[] storedVector = faceCryptoService.bytesToFloats(decryptedBytes);

        double similarity = FaceClient.cosineSimilarity(storedVector, liveVector);
        double threshold = appProperties.getFace().getCosineThreshold();
        BigDecimal scoreBd = BigDecimal.valueOf(Math.max(-1.0, Math.min(1.0, similarity)))
                .setScale(4, RoundingMode.HALF_UP);

        if (similarity >= threshold) {
            if (refId != null) {
                saveFaceCheck(kind, refId, cleanCode, "VERIFIED", scoreBd, null);
            }
            return new FaceVerificationOutcome("VERIFIED", null, null);
        } else {
            if (refId != null) {
                saveFaceCheck(kind, refId, cleanCode, "MISMATCH", scoreBd, "BELOW_THRESHOLD");
            }
            return new FaceVerificationOutcome("MISMATCH", "FACE_MISMATCH", "BELOW_THRESHOLD");
        }
    }

    private void saveFaceCheck(String kind, Long refId, String studentCode, String status, BigDecimal score, String reason) {
        faceCheckRepository.save(FaceCheck.builder()
                .kind(kind)
                .refId(refId)
                .studentCode(studentCode)
                .status(status)
                .score(score)
                .reason(reason)
                .checkedAt(LocalDateTime.now())
                .build());
    }

    private byte[] decodeBase64Image(String base64Image) {
        if (base64Image == null || base64Image.isBlank()) return null;
        try {
            String clean = base64Image.trim();
            int commaIdx = clean.indexOf(',');
            if (commaIdx >= 0) {
                clean = clean.substring(commaIdx + 1);
            }
            return Base64.getDecoder().decode(clean);
        } catch (Exception e) {
            return null;
        }
    }
}
