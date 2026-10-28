package com.qrattend.common;

import org.junit.jupiter.api.Test;

import java.text.Normalizer;

import static org.junit.jupiter.api.Assertions.*;

class NameNormalizerTest {

    @Test
    void exactAndCaseInsensitiveMatch() {
        assertTrue(NameNormalizer.matches("Nguyễn Văn An", "Nguyễn Văn An"));
        assertTrue(NameNormalizer.matches("Nguyễn Văn An", "NGUYỄN VĂN AN"));
        assertTrue(NameNormalizer.matches("Nguyễn Văn An", "nguyễn văn an"));
    }

    @Test
    void diacriticInsensitiveMatch() {
        assertTrue(NameNormalizer.matches("Nguyễn Văn An", "nguyen van an"));
        assertTrue(NameNormalizer.matches("Trần Thị Bích Ngọc", "Tran Thi Bich Ngoc"));
        assertTrue(NameNormalizer.matches("Lê Hoàng Phúc", "le hoang phuc"));
    }

    @Test
    void vietnameseDStrokeMatch() {
        assertTrue(NameNormalizer.matches("Đặng Thị Hoa", "dang thi hoa"));
        assertTrue(NameNormalizer.matches("Đinh Quốc Đạt", "Dinh Quoc Dat"));
        assertEquals("dang thi đon".replace('đ', 'd'), NameNormalizer.normalize("Đặng Thị Đôn"));
    }

    @Test
    void whitespaceAndNbspNormalization() {
        assertTrue(NameNormalizer.matches("  Nguyễn   Văn\tAn  ", "Nguyễn Văn An"));
        assertTrue(NameNormalizer.matches("Trần\u00A0Văn\u00A0\u00A0Bình", "Trần Văn Bình"));
        assertTrue(NameNormalizer.matches("\n\t Lê   Thị  Mai \r\n", "le thi mai"));
    }

    @Test
    void macNfdDecomposedInputMatchesNfc() {
        String nfc = "Nguyễn Đỗ Quỳnh Như";
        String nfd = Normalizer.normalize(nfc, Normalizer.Form.NFD);
        assertNotEquals(nfc, nfd);
        assertTrue(NameNormalizer.matches(nfc, nfd));
    }

    @Test
    void multiWordNamesMatch() {
        assertTrue(NameNormalizer.matches("Nguyễn Phúc Huyền Trân", "nguyen   phuc huyen tran"));
        assertTrue(NameNormalizer.matches("Tôn Nữ Khánh Đoan", "TON NU KHANH DOAN"));
    }

    @Test
    void nullAndBlankNeverMatch() {
        assertFalse(NameNormalizer.matches(null, "Nguyễn Văn An"));
        assertFalse(NameNormalizer.matches("Nguyễn Văn An", null));
        assertFalse(NameNormalizer.matches(null, null));
        assertFalse(NameNormalizer.matches("", ""));
        assertFalse(NameNormalizer.matches("   \t\u00A0 ", "   "));
        assertEquals("", NameNormalizer.normalize(null));
        assertEquals("", NameNormalizer.normalize("   \t "));
    }

    @Test
    void singleCharacterDifferenceDoesNotMatch() {
        assertFalse(NameNormalizer.matches("Nguyễn Văn An", "Nguyễn Văn Anh"));
        assertFalse(NameNormalizer.matches("Trần Văn Bình", "Trần Văn Bỉnhx"));
        assertFalse(NameNormalizer.matches("Lê Văn Tài", "Lê Văn Sơn"));
    }
}
