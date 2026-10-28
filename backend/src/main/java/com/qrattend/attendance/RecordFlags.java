package com.qrattend.attendance;

import lombok.extern.slf4j.Slf4j;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Cờ của bản ghi điểm danh lưu dạng chuỗi phân tách dấu phẩy ({@code attendance_record.flags}).
 * Quy tắc R1.4: cờ luôn <b>cộng dồn</b> — nâng cấp trạng thái (PENDING → đạt) không được làm mất cờ cũ.
 */
@Slf4j
public final class RecordFlags {

    /** Khớp {@code attendance_record.flags VARCHAR(160)} (R1.4c). */
    public static final int MAX_LENGTH = 160;

    private RecordFlags() {
    }

    /**
     * Gộp {@code additions} vào chuỗi cờ {@code existing}: giữ thứ tự cũ → mới, bỏ trùng, bỏ rỗng.
     * Cờ nào làm tổng vượt {@link #MAX_LENGTH} thì bị bỏ (kèm log) — không bao giờ cắt ngang một cờ.
     *
     * @return chuỗi cờ, hoặc {@code null} nếu không có cờ nào
     */
    public static String merge(String existing, Collection<String> additions) {
        Set<String> set = new LinkedHashSet<>();
        collect(set, existing);
        if (additions != null) {
            for (String a : additions) {
                if (a != null && !a.isBlank()) {
                    set.add(a.trim());
                }
            }
        }
        if (set.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (String flag : set) {
            int needed = (sb.length() == 0 ? 0 : 1) + flag.length();
            if (sb.length() + needed > MAX_LENGTH) {
                log.warn("Bỏ cờ '{}' vì chuỗi cờ vượt {} ký tự: {}", flag, MAX_LENGTH, sb);
                continue;
            }
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(flag);
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    /**
     * Bỏ đúng cờ {@code flag} khỏi chuỗi cờ (giữ nguyên thứ tự các cờ còn lại). Dùng khi một cờ có thể hết hiệu lực,
     * vd {@code NOT_IN_ROSTER} khi SV được thêm lại vào danh sách lớp (R1.5).
     *
     * @return chuỗi cờ còn lại, hoặc {@code null} nếu không còn cờ nào
     */
    public static String remove(String existing, String flag) {
        Set<String> set = new LinkedHashSet<>();
        collect(set, existing);
        if (flag != null) {
            set.remove(flag.trim());
        }
        return set.isEmpty() ? null : String.join(",", set);
    }

    /** Chuỗi cờ có chứa đúng cờ {@code flag} (so khớp nguyên cờ, không so khớp chuỗi con). */
    public static boolean contains(String flags, String flag) {
        if (flags == null || flag == null) {
            return false;
        }
        Set<String> set = new LinkedHashSet<>();
        collect(set, flags);
        return set.contains(flag.trim());
    }

    private static void collect(Set<String> into, String flags) {
        if (flags == null || flags.isBlank()) {
            return;
        }
        for (String part : flags.split(",")) {
            String p = part.trim();
            if (!p.isEmpty()) {
                into.add(p);
            }
        }
    }
}
