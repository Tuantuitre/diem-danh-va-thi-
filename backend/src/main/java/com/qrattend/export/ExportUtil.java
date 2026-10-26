package com.qrattend.export;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.regex.Pattern;

public final class ExportUtil {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");

    private ExportUtil() {
    }

    /**
     * Converts raw text to ASCII-safe file name:
     * - Removes Vietnamese diacritical marks
     * - Replaces spaces and non-alphanumeric chars with underscore
     * - Trims consecutive underscores
     */
    public static String toSafeFileName(String text) {
        if (text == null || text.isBlank()) {
            return "report";
        }
        // Normalize and replace d/D with d/D
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFD);
        String noDiacritics = DIACRITICS.matcher(normalized).replaceAll("")
                .replace("đ", "d")
                .replace("Đ", "D");

        String safe = noDiacritics.replaceAll("[^a-zA-Z0-9.-]", "_")
                .replaceAll("_+", "_")
                .replaceAll("^_|_$", "");

        return safe.isEmpty() ? "report" : safe;
    }

    public static String buildContentDisposition(String filename) {
        String encoded = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        return "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + encoded;
    }
}
