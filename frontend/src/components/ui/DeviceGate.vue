<template>
  <div class="device-gate">
    <!-- 1. Cảnh báo mở bằng trình duyệt nhúng trong Zalo / Facebook / Messenger / TikTok -->
    <div v-if="isInAppBrowser" class="gate-banner gate-banner--inapp">
      <div class="gate-banner__head">
        <span class="gate-icon">⚠️</span>
        <div>
          <div class="gate-title">Bạn đang mở trang trong {{ inAppAppName }}</div>
          <div class="gate-sub">
            Trình duyệt nhúng của {{ inAppAppName }} thường chặn GPS, Camera và xoá phiên làm bài khi chuyển ứng dụng.
            Hãy mở bằng <strong>Safari</strong> (iPhone) hoặc <strong>Chrome</strong> (Android).
          </div>
        </div>
      </div>
      <div class="gate-actions">
        <el-button type="warning" size="small" @click="copyCurrentUrl">
          Sao chép đường dẫn
        </el-button>
        <a
          v-if="isAndroid"
          :href="buildAndroidIntentUrl()"
          class="intent-btn"
        >
          Mở ngay bằng Chrome
        </a>
        <span v-else-if="isIos" class="ios-hint">
          Bấm biểu tượng <strong>⋯</strong> ở góc trên phải → chọn <strong>Mở bằng trình duyệt / Safari</strong>
        </span>
      </div>
    </div>

    <!-- 2. Cảnh báo kết nối HTTP thuần (không phải HTTPS / localhost) -->
    <div v-if="!isSecureContextOk && (requireGeo || requireCamera)" class="gate-banner gate-banner--https">
      <div class="gate-banner__head">
        <span class="gate-icon">🔒</span>
        <div>
          <div class="gate-title">Kết nối chưa có HTTPS (GPS &amp; Camera bị trình duyệt khoá)</div>
          <div class="gate-sub">
            Trình duyệt di động chỉ cho phép lấy vị trí GPS và chụp ảnh khuôn mặt khi mở qua địa chỉ
            <strong>https://</strong> (Cloudflare Tunnel / HTTPS LAN). Bạn vẫn có thể gửi yêu cầu để giảng viên duyệt thủ công.
          </div>
        </div>
      </div>
    </div>

    <!-- 3. Thông báo chính sách thiết bị máy tính (Desktop / Laptop) -->
    <div v-if="deviceClass === 'desktop' && desktopPolicy === 'BLOCK'" class="gate-banner gate-banner--block">
      <div class="gate-banner__head">
        <span class="gate-icon">📵</span>
        <div>
          <div class="gate-title">Buổi này chỉ cho phép tham gia bằng điện thoại / máy tính bảng</div>
          <div class="gate-sub">
            Giảng viên đã bật chế độ bắt buộc thiết bị di động có GPS thật. Vui lòng dùng điện thoại quét mã QR hoặc nhập mã 6 số tại <strong>/join</strong>.
          </div>
        </div>
      </div>
    </div>

    <div v-else-if="deviceClass === 'desktop' && requireGeo && desktopPolicy !== 'RELAXED'" class="gate-banner gate-banner--desktop">
      <div class="gate-banner__head">
        <span class="gate-icon">💻</span>
        <div>
          <div class="gate-title">Bạn đang dùng Máy tính (Laptop / PC)</div>
          <div class="gate-sub">
            Máy tính dùng Wi-Fi thường sai số vị trí lớn (100–2000m). Nếu bị báo chờ xác minh vị trí, hệ thống sẽ tự động gắn nhãn
            <strong>Máy tính chờ duyệt</strong> để giảng viên xác nhận tại lớp.
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ElMessage } from 'element-plus';
import { copyToClipboard } from '@/utils/clipboard';
import { useDeviceProfile } from '@/composables/useDeviceProfile';

withDefaults(
  defineProps<{
    requireGeo?: boolean;
    requireCamera?: boolean;
    desktopPolicy?: string;
  }>(),
  {
    requireGeo: true,
    requireCamera: false,
    desktopPolicy: 'PENDING',
  }
);

const {
  deviceClass,
  isInAppBrowser,
  inAppAppName,
  isIos,
  isAndroid,
  isSecureContextOk,
  buildAndroidIntentUrl,
} = useDeviceProfile();

async function copyCurrentUrl() {
  const ok = await copyToClipboard(window.location.href);
  if (ok) {
    ElMessage.success('Đã sao chép đường dẫn! Hãy dán vào Safari hoặc Chrome.');
  } else {
    ElMessage.info('Hãy sao chép địa chỉ trên thanh trình duyệt và dán vào Safari/Chrome.');
  }
}
</script>

<style scoped lang="scss">
.device-gate {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 14px;
}

.gate-banner {
  border-radius: 10px;
  padding: 12px 14px;
  font-size: 13px;
  line-height: 1.45;
  border: 1px solid transparent;

  &__head {
    display: flex;
    align-items: flex-start;
    gap: 10px;
  }

  .gate-icon {
    font-size: 18px;
    line-height: 1.2;
    flex-shrink: 0;
  }

  .gate-title {
    font-weight: 700;
    margin-bottom: 3px;
  }

  .gate-sub {
    font-size: 12.5px;
    opacity: 0.92;
  }

  &--inapp {
    background: #fff7ed;
    border-color: #fdba74;
    color: #9a3412;
  }

  &--https {
    background: #fef2f2;
    border-color: #fca5a5;
    color: #991b1b;
  }

  &--block {
    background: #fef2f2;
    border-color: #f87171;
    color: #991b1b;
  }

  &--desktop {
    background: #eff6ff;
    border-color: #93c5fd;
    color: #1e40af;
  }
}

.gate-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 10px;
  padding-left: 28px;

  .intent-btn {
    display: inline-flex;
    align-items: center;
    padding: 5px 12px;
    border-radius: 6px;
    background: #ea580c;
    color: #fff;
    font-weight: 600;
    font-size: 12px;
    text-decoration: none;
  }

  .ios-hint {
    font-size: 12px;
    color: #7c2d12;
  }
}
</style>
