package com.qrattend.attendance.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

public class UpdateSessionLocationRequest {

    @Getter
    @Setter
    public static class LocationPayload {
        @NotNull(message = "Bán kính không được để trống")
        @Min(value = 5, message = "Bán kính tối thiểu 5m")
        @Max(value = 500, message = "Bán kính tối đa 500m")
        private Integer geoRadiusM;

        private BigDecimal geoLat;
        private BigDecimal geoLng;
        private Integer geoMaxAccuracyM;
        private Boolean allowManualCode;
        private Boolean qrRotating;
        private String roomLabel;
        private String desktopPolicy;
    }

    @Getter
    @Setter
    public static class UnlockPayload {
        @NotBlank(message = "Lý do mở khoá không được để trống")
        private String reason;
    }

    @Getter
    @Setter
    public static class BatchResolvePayload {
        private List<Long> recordIds;
        @NotBlank(message = "Trạng thái đích không được để trống")
        private String targetStatus;
        @NotBlank(message = "Bắt buộc nhập lý do xử lý hàng loạt")
        private String note;
    }
}
