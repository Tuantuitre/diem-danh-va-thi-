package com.qrattend.common;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class NameNormalizerTest {

    @Test
    void normalize_removesDiacriticsAndLowercases() {
        assertThat(NameNormalizer.normalize("Nguyễn Văn An")).isEqualTo("nguyen van an");
    }

    @Test
    void normalize_collapsesAndTrimsWhitespace() {
        assertThat(NameNormalizer.normalize("  Trần   Văn  Bình ")).isEqualTo("tran van binh");
    }

    @Test
    void normalize_nullAndBlankBecomeEmpty() {
        assertThat(NameNormalizer.normalize(null)).isEmpty();
        assertThat(NameNormalizer.normalize("")).isEmpty();
        assertThat(NameNormalizer.normalize("   \t \u00A0 ")).isEmpty();
    }

    @Test
    void normalize_dStrokeUpperAndLower() {
        assertThat(NameNormalizer.normalize("ĐINH VĂN ĐẠT")).isEqualTo("dinh van dat");
        assertThat(NameNormalizer.normalize("đặng thị hoa")).isEqualTo("dang thi hoa");
    }

    @Test
    void normalize_hornedVowels() {
        // Ư/Ơ phân rã thành u/o + dấu móc (U+031B) → phải bị xoá
        assertThat(NameNormalizer.normalize("Lương Thị Hường")).isEqualTo("luong thi huong");
        assertThat(NameNormalizer.normalize("Hồ Thị Ơn")).isEqualTo("ho thi on");
    }

    @Test
    void normalize_isIdempotent() {
        String once = NameNormalizer.normalize("  Nguyễn  Thị  Minh  Khai ");
        assertThat(NameNormalizer.normalize(once)).isEqualTo(once);
    }

    @Test
    void matches_caseAndDiacriticsInsensitive() {
        assertThat(NameNormalizer.matches("Nguyễn Văn An", "nguyen van an")).isTrue();
        assertThat(NameNormalizer.matches("Nguyễn Văn An", "NGUYỄN VĂN AN")).isTrue();
        assertThat(NameNormalizer.matches("nguyen van an", "NGUYỄN   VĂN  AN ")).isTrue();
    }

    @Test
    void matches_extraWhitespaceTabAndNbsp() {
        assertThat(NameNormalizer.matches("Trần Văn  Bình", "Trần Văn Bình")).isTrue();
        assertThat(NameNormalizer.matches("Nguyễn\tVăn\u00A0An", "Nguyễn Văn An")).isTrue();
        assertThat(NameNormalizer.matches(" \nNguyễn Văn An\r\n", "Nguyễn Văn An")).isTrue();
    }

    @Test
    void matches_dStroke() {
        assertThat(NameNormalizer.matches("Đặng Thị Hoa", "dang thi hoa")).isTrue();
        assertThat(NameNormalizer.matches("Đỗ Văn Đức", "do van duc")).isTrue();
        assertThat(NameNormalizer.matches("Đỗ Văn Đức", "Do Van Duc")).isTrue();
    }

    @Test
    void matches_multiWordNames() {
        assertThat(NameNormalizer.matches("Nguyễn Thị Minh Khai", "nguyen thi minh khai")).isTrue();
        assertThat(NameNormalizer.matches("Nguyễn Thị Minh Khai", "nguyen thi khai")).isFalse();
    }

    @Test
    void matches_decomposedNfdFromMacKeyboardEqualsNfc() {
        // "Nguyễn Văn An" gõ bằng dấu rời: e + ^ + ~ ; a + ˘
        String nfd = "Nguye\u0302\u0303n Va\u0306n An";
        assertThat(NameNormalizer.matches(nfd, "Nguyễn Văn An")).isTrue();
        assertThat(NameNormalizer.matches("Nguyễn Văn An", nfd)).isTrue();
    }

    @Test
    void matches_oneCharacterDifferenceDoesNotMatch() {
        assertThat(NameNormalizer.matches("Nguyễn Văn An", "Nguyễn Văn Anh")).isFalse();
        assertThat(NameNormalizer.matches("Nguyễn Văn An", "Nguyễn Văn Ân")).isTrue(); // hệ quả chấp nhận của B1
        assertThat(NameNormalizer.matches("Nguyễn Văn An", "Nguyen Van Ana")).isFalse();
    }

    @Test
    void matches_wordOrderMatters() {
        assertThat(NameNormalizer.matches("Nguyễn Văn An", "An Văn Nguyễn")).isFalse();
    }

    @Test
    void matches_nullOrBlankNeverMatches() {
        assertThat(NameNormalizer.matches(null, null)).isFalse();
        assertThat(NameNormalizer.matches("", "")).isFalse();
        assertThat(NameNormalizer.matches("   ", "   ")).isFalse();
        assertThat(NameNormalizer.matches("Nguyễn Văn An", null)).isFalse();
        assertThat(NameNormalizer.matches(null, "Nguyễn Văn An")).isFalse();
        assertThat(NameNormalizer.matches("Nguyễn Văn An", "  ")).isFalse();
    }

    @Test
    void matches_ignoresInvisibleCharactersFromCopyPaste() {
        assertThat(NameNormalizer.matches("Nguyễn\u200B Văn An\uFEFF", "Nguyễn Văn An")).isTrue();
    }

    @Test
    void normalize_isIndependentOfDefaultLocale() {
        // Locale Thổ Nhĩ Kỳ: "I".toLowerCase() = "ı" nếu quên Locale.ROOT
        Locale old = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertThat(NameNormalizer.normalize("PHAN THỊ LINH")).isEqualTo("phan thi linh");
            assertThat(NameNormalizer.matches("Phan Thi LINH", "phan thị linh")).isTrue();
        } finally {
            Locale.setDefault(old);
        }
    }
}
