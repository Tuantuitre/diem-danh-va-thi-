package com.qrattend.common;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Chuẩn hoá và so khớp họ tên sinh viên theo luật B1 (docs/02 §7.1):
 * Unicode NFC -> trim -> gộp khoảng trắng -> lower (Locale.ROOT) -> NFD bỏ dấu (\p{M}) -> đ->d.
 */
public final class NameNormalizer {

    private NameNormalizer() {
    }

    public static String normalize(String input) {
        if (input == null) {
            return "";
        }
        String nfc = Normalizer.normalize(input, Normalizer.Form.NFC);
        String trimmed = nfc.trim().replaceAll("[\\s\\u00A0\\u2007\\u202F]+", " ");
        if (trimmed.isEmpty()) {
            return "";
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        String nfd = Normalizer.normalize(lower, Normalizer.Form.NFD);
        String withoutDiacritics = nfd.replaceAll("\\p{M}+", "");
        return withoutDiacritics.replace('đ', 'd').replace('Đ', 'd');
    }

    public static boolean matches(String a, String b) {
        String normA = normalize(a);
        String normB = normalize(b);
        if (normA.isEmpty() || normB.isEmpty()) {
            return false;
        }
        return normA.equals(normB);
    }
}
