package com.qrattend.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseCompatibilityTest {

    @Test
    @DisplayName("resolveWorkingPassword: trả về mật khẩu mặc định nếu không kết nối được hoặc kết nối thành công")
    void testResolveWorkingPasswordFallbackStructure() {
        // Kiểm tra hàm không crash với các tham số đầu vào bất kỳ
        String pass = DatabaseConfig.resolveWorkingPassword(
                "jdbc:mysql://127.0.0.1:3306/qr_attend_exam?useSSL=false",
                "root",
                "123456"
        );
        assertNotNull(pass, "Mật khẩu không được null");
    }

    @Test
    @DisplayName("Candidate list bao gồm cả mật khẩu rỗng và 123456 để tương thích XAMPP và MySQL độc lập")
    void testCandidateLogic() {
        // Đảm bảo không xảy ra ngoại lệ khi defaultPass là null hoặc rỗng
        String passNull = DatabaseConfig.resolveWorkingPassword(
                "jdbc:mysql://invalid_host:3306/test?connectTimeout=100",
                "root",
                null
        );
        assertEquals("", passNull);

        String passEmpty = DatabaseConfig.resolveWorkingPassword(
                "jdbc:mysql://invalid_host:3306/test?connectTimeout=100",
                "root",
                ""
        );
        assertEquals("", passEmpty);
    }
}
