package com.qrattend.attendance;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RecordFlagsTest {

    @Test
    @DisplayName("Cờ mới được cộng dồn vào cờ cũ, không ghi đè")
    void mergeKeepsExistingFlags() {
        String merged = RecordFlags.merge("NO_GPS,DEVICE_DUP", List.of("LOW_ACCURACY"));
        assertThat(merged).isEqualTo("NO_GPS,DEVICE_DUP,LOW_ACCURACY");
    }

    @Test
    @DisplayName("Không trùng cờ, giữ thứ tự cũ → mới, bỏ khoảng trắng và phần tử rỗng")
    void mergeDeduplicatesAndKeepsOrder() {
        String merged = RecordFlags.merge(" NO_GPS , ,DEVICE_DUP", List.of("DEVICE_DUP", " ", "NO_GPS", "DEVICE_CONFLICT"));
        assertThat(merged).isEqualTo("NO_GPS,DEVICE_DUP,DEVICE_CONFLICT");
    }

    @Test
    @DisplayName("Không có cờ nào → null (không ghi chuỗi rỗng vào DB)")
    void mergeEmptyReturnsNull() {
        assertThat(RecordFlags.merge(null, List.of())).isNull();
        assertThat(RecordFlags.merge("", null)).isNull();
        assertThat(RecordFlags.merge("  ,  ", List.of(" "))).isNull();
    }

    @Test
    @DisplayName("Nâng cấp PENDING → đạt: cờ GPS cũ vẫn còn (lỗi ghi đè flags ở R1.4a)")
    void upgradeDoesNotDropOldGeoFlags() {
        String afterUpgrade = RecordFlags.merge("NO_GPS", new ArrayList<>());
        assertThat(afterUpgrade).isEqualTo("NO_GPS");
    }

    @Test
    @DisplayName("Tất cả cờ đã biết (8 cờ) vừa trong 160 ký tự — và không bị mất cờ nào")
    void allKnownFlagsFit() {
        List<String> all = List.of("OUT_OF_RANGE_NEAR", "NO_GPS", "LOW_ACCURACY", "DEVICE_DUP",
                "DEVICE_CONFLICT", "NEW_DEVICE", "NOT_IN_ROSTER", "OUT_OF_RANGE");
        String merged = RecordFlags.merge(null, all);
        assertThat(merged).isNotNull();
        assertThat(merged.length()).isLessThanOrEqualTo(RecordFlags.MAX_LENGTH);
        assertThat(merged.split(",")).containsExactlyElementsOf(all);
    }

    @Test
    @DisplayName("Vượt giới hạn: bỏ nguyên cờ vượt, không cắt ngang cờ nào, không vượt MAX_LENGTH")
    void overflowDropsWholeFlagNeverTruncates() {
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            many.add("FLAG_NUMBER_" + i);
        }
        String merged = RecordFlags.merge("NO_GPS", many);
        assertThat(merged).isNotNull();
        assertThat(merged.length()).isLessThanOrEqualTo(RecordFlags.MAX_LENGTH);
        assertThat(merged).startsWith("NO_GPS,FLAG_NUMBER_0");
        for (String part : merged.split(",")) {
            assertThat(part).matches("NO_GPS|FLAG_NUMBER_\\d+"); // không có cờ bị cắt dở
        }
    }

    @Test
    @DisplayName("contains so khớp nguyên cờ, không so khớp chuỗi con")
    void containsMatchesWholeFlagOnly() {
        assertThat(RecordFlags.contains("OUT_OF_RANGE_NEAR,NO_GPS", "NO_GPS")).isTrue();
        assertThat(RecordFlags.contains("OUT_OF_RANGE_NEAR", "OUT_OF_RANGE")).isFalse();
        assertThat(RecordFlags.contains(null, "NO_GPS")).isFalse();
        assertThat(RecordFlags.contains("NO_GPS", null)).isFalse();
    }

    @Test
    @DisplayName("remove gỡ đúng cờ, giữ thứ tự các cờ còn lại (R1.5: thêm lại SV vào lớp gỡ NOT_IN_ROSTER)")
    void removeDropsOnlyThatFlag() {
        assertThat(RecordFlags.remove("NO_GPS,NOT_IN_ROSTER,DEVICE_DUP", "NOT_IN_ROSTER"))
                .isEqualTo("NO_GPS,DEVICE_DUP");
        // không gỡ nhầm cờ có tên là chuỗi con
        assertThat(RecordFlags.remove("OUT_OF_RANGE_NEAR", "OUT_OF_RANGE")).isEqualTo("OUT_OF_RANGE_NEAR");
    }

    @Test
    @DisplayName("remove: cờ không có thì giữ nguyên; gỡ cờ cuối cùng → null (không ghi chuỗi rỗng vào DB)")
    void removeEdgeCases() {
        assertThat(RecordFlags.remove("NO_GPS", "NOT_IN_ROSTER")).isEqualTo("NO_GPS");
        assertThat(RecordFlags.remove("NOT_IN_ROSTER", "NOT_IN_ROSTER")).isNull();
        assertThat(RecordFlags.remove(null, "NOT_IN_ROSTER")).isNull();
        assertThat(RecordFlags.remove("NO_GPS", null)).isEqualTo("NO_GPS");
    }
}
