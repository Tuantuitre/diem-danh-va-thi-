package com.qrattend.catalog;

/**
 * Sự kiện nội bộ: danh sách (roster) của một lớp dạy vừa đổi ở một sinh viên (R1.5).
 * Catalog chỉ phát sự kiện; module attendance nghe và đánh dấu các bản ghi điểm danh liên quan
 * (cờ {@code NOT_IN_ROSTER}) — nhờ vậy catalog không phụ thuộc ngược vào attendance.
 *
 * <p>Phát <b>đồng bộ, trong cùng transaction</b> với thao tác đổi danh sách để cờ và roster luôn nhất quán
 * (rollback thì cờ cũng rollback). Việc đẩy WebSocket do listener hoãn tới sau khi commit (R4.8).
 *
 * @param classId     lớp dạy bị đổi danh sách
 * @param studentId   id sinh viên
 * @param studentCode MSSV (UPPER)
 * @param removed     {@code true} = SV bị xoá khỏi danh sách lớp; {@code false} = SV được thêm (lại) vào lớp
 */
public record RosterChangedEvent(Long classId, Long studentId, String studentCode, boolean removed) {
}
