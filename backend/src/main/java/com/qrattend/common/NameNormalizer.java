package com.qrattend.common;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Chuẩn hoá và so khớp họ tên (luật B1, docs/02 §7.1).
 *
 * <p>Các bước: NFC → bỏ ký tự rộng-bằng-không → gộp khoảng trắng + strip → lower (Locale.ROOT)
 * → {@code đ→d} → NFD rồi xoá dấu ({@code \p{M}}).
 * {@code đ} không phân rã bằng NFD nên phải thay riêng.
 *
 * <p>Chuỗi null / rỗng / chỉ khoảng trắng chuẩn hoá thành {@code ""} và <b>không bao giờ khớp</b> với bất kỳ chuỗi nào.
 */
public final class NameNormalizer {

    /** Mọi loại khoảng trắng: space, tab, xuống dòng, NBSP, khoảng trắng Unicode (\p{Z}). */
    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\p{Z}]+");
    /** Ký tự vô hình hay dính khi copy-paste: ZWSP, ZWNJ, ZWJ, word joiner, BOM. */
    private static final Pattern INVISIBLE = Pattern.compile("[\\u200B\\u200C\\u200D\\u2060\\uFEFF]");
    /** Dấu kết hợp (Mn/Mc/Me) sau khi phân rã NFD. */
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");

    private NameNormalizer() {}

    public static String normalize(String input) {
        if (input == null) return "";
        String s = Normalizer.normalize(input, Normalizer.Form.NFC);
        s = INVISIBLE.matcher(s).replaceAll("");
        s = WHITESPACE.matcher(s).replaceAll(" ").strip();
        if (s.isEmpty()) return "";
        s = s.toLowerCase(Locale.ROOT);
        s = s.replace('đ', 'd');
        s = Normalizer.normalize(s, Normalizer.Form.NFD);
        s = MARKS.matcher(s).replaceAll("");
        return s;
    }

    /** Hai họ tên khớp nhau sau chuẩn hoá. Rỗng/null ở một trong hai phía → {@code false}. */
    public static boolean matches(String a, String b) {
        String na = normalize(a);
        if (na.isEmpty()) return false;
        return na.equals(normalize(b));
    }
}
