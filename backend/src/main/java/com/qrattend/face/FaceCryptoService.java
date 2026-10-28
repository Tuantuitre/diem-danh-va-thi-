package com.qrattend.face;

import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.config.AppProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * R11.2 — Mã hoá AES-GCM cho mẫu đặc trưng khuôn mặt (template_enc) và file ảnh quy chiếu (.enc).
 * Bảo đảm không có file ảnh thuần (.jpg/.png) hay vector rõ trên ổ đĩa / DB.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FaceCryptoService {

    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;

    private final AppProperties appProperties;
    private final SecureRandom secureRandom = new SecureRandom();
    private SecretKeySpec secretKeySpec;

    @PostConstruct
    public void init() {
        try {
            Path dataDir = getFaceDataDir();
            Files.createDirectories(dataDir);
            byte[] keyBytes = loadOrGenerateKey(dataDir);
            this.secretKeySpec = new SecretKeySpec(keyBytes, "AES");
        } catch (Exception e) {
            log.warn("Could not initialize FaceCryptoService key from disk, using fallback SHA-256 key: {}", e.getMessage());
            try {
                byte[] fallback = MessageDigest.getInstance("SHA-256")
                        .digest("qr-attend-exam-face-fallback-key".getBytes(StandardCharsets.UTF_8));
                this.secretKeySpec = new SecretKeySpec(fallback, "AES");
            } catch (Exception ignored) {
            }
        }
    }

    public Path getFaceDataDir() {
        String configured = appProperties.getFace().getDataDir();
        Path path = Paths.get(configured != null ? configured : "./data/face");
        if (!path.isAbsolute()) {
            // If running inside ./backend, store at ../data/face or ./data/face consistently
            Path parentCandidate = Paths.get("..", configured != null ? configured : "data/face").normalize();
            if (Files.exists(Paths.get("pom.xml"))) {
                return parentCandidate.toAbsolutePath().normalize();
            }
        }
        return path.toAbsolutePath().normalize();
    }

    private byte[] loadOrGenerateKey(Path dataDir) throws Exception {
        String envKey = System.getenv("FACE_DATA_KEY");
        if (envKey != null && !envKey.isBlank()) {
            try {
                byte[] decoded = Base64.getDecoder().decode(envKey.trim());
                if (decoded.length == 32) {
                    return decoded;
                }
            } catch (IllegalArgumentException ignored) {
            }
            return MessageDigest.getInstance("SHA-256").digest(envKey.trim().getBytes(StandardCharsets.UTF_8));
        }

        Path keyFile = dataDir.resolve(".key");
        if (Files.exists(keyFile)) {
            String content = Files.readString(keyFile, StandardCharsets.UTF_8).trim();
            byte[] decoded = Base64.getDecoder().decode(content);
            if (decoded.length == 32) {
                return decoded;
            }
        }

        byte[] newKey = new byte[32];
        secureRandom.nextBytes(newKey);
        Files.writeString(keyFile, Base64.getEncoder().encodeToString(newKey), StandardCharsets.UTF_8);
        return newKey;
    }

    public byte[] encrypt(byte[] plainBytes) {
        if (plainBytes == null) return null;
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, secretKeySpec, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] cipherText = cipher.doFinal(plainBytes);

            byte[] combined = new byte[iv.length + cipherText.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(cipherText, 0, combined, iv.length, cipherText.length);
            return combined;
        } catch (Exception e) {
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Lỗi mã hoá dữ liệu khuôn mặt: " + e.getMessage());
        }
    }

    public byte[] decrypt(byte[] encryptedBytes) {
        if (encryptedBytes == null || encryptedBytes.length <= GCM_IV_LENGTH) return null;
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            System.arraycopy(encryptedBytes, 0, iv, 0, GCM_IV_LENGTH);
            byte[] cipherText = new byte[encryptedBytes.length - GCM_IV_LENGTH];
            System.arraycopy(encryptedBytes, GCM_IV_LENGTH, cipherText, 0, cipherText.length);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, secretKeySpec, new GCMParameterSpec(GCM_TAG_BITS, iv));
            return cipher.doFinal(cipherText);
        } catch (Exception e) {
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Lỗi giải mã dữ liệu khuôn mặt: " + e.getMessage());
        }
    }

    public byte[] floatsToBytes(float[] vector) {
        ByteBuffer buf = ByteBuffer.allocate(vector.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (float v : vector) {
            buf.putFloat(v);
        }
        return buf.array();
    }

    public float[] bytesToFloats(byte[] bytes) {
        if (bytes == null || bytes.length % 4 != 0) return new float[0];
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        float[] vec = new float[bytes.length / 4];
        for (int i = 0; i < vec.length; i++) {
            vec[i] = buf.getFloat();
        }
        return vec;
    }

    public String saveEncryptedReferenceImage(String studentCode, byte[] rawJpegBytes) {
        if (rawJpegBytes == null || rawJpegBytes.length == 0) return null;
        try {
            Path dir = getFaceDataDir();
            Files.createDirectories(dir);
            String safeCode = studentCode.trim().replaceAll("[^a-zA-Z0-9_-]", "_").toUpperCase();
            String fileName = safeCode + ".enc";
            Path target = dir.resolve(fileName);
            byte[] enc = encrypt(rawJpegBytes);
            Files.write(target, enc);
            return fileName;
        } catch (Exception e) {
            log.warn("Could not save encrypted reference image for {}: {}", studentCode, e.getMessage());
            return null;
        }
    }

    public void deleteEncryptedReferenceImage(String refImageEnc, String studentCode) {
        try {
            Path dir = getFaceDataDir();
            if (refImageEnc != null && !refImageEnc.isBlank()) {
                Path p = dir.resolve(Paths.get(refImageEnc).getFileName());
                Files.deleteIfExists(p);
            }
            if (studentCode != null && !studentCode.isBlank()) {
                String safeCode = studentCode.trim().replaceAll("[^a-zA-Z0-9_-]", "_").toUpperCase();
                Files.deleteIfExists(dir.resolve(safeCode + ".enc"));
            }
        } catch (Exception e) {
            log.warn("Could not delete encrypted reference image: {}", e.getMessage());
        }
    }
}
