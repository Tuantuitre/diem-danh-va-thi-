<template>
  <div class="rotating-qr-card">
    <!-- Header: Tiêu đề + Huy hiệu mạng tự động -->
    <div class="card-header">
      <div class="card-title-group">
        <span class="card-title">Mã QR Tham Gia</span>
        <span v-if="isHttps" class="net-pill net-pill--https" title="Đang chạy qua Cloudflare Tunnel (Hỗ trợ 100% GPS & Camera)">
          <span class="dot"></span> 🔒 HTTPS Trực tuyến
        </span>
        <span v-else-if="isLocalhost" class="net-pill net-pill--offline" title="Đang chạy máy cục bộ (Offline / Localhost)">
          <span class="dot"></span> 💻 Localhost (Offline)
        </span>
        <span v-else class="net-pill net-pill--lan" title="Đang dùng mạng nội bộ Wi-Fi (HTTP)">
          <span class="dot"></span> 📶 Wi-Fi LAN
        </span>
      </div>
    </div>

    <!-- Thanh chuyển đổi thiết bị thông minh (Tự động / Điện thoại / Máy tính) -->
    <div class="device-switch-wrap">
      <div class="device-segmented">
        <button
          type="button"
          class="device-seg-btn"
          :class="{ active: deviceMode === 'auto' }"
          @click="deviceMode = 'auto'"
        >
          <el-icon><MagicStick /></el-icon>
          <span>Tự động</span>
        </button>
        <button
          type="button"
          class="device-seg-btn"
          :class="{ active: deviceMode === 'mobile' }"
          @click="deviceMode = 'mobile'"
        >
          <el-icon><Cellphone /></el-icon>
          <span>Điện thoại</span>
        </button>
        <button
          type="button"
          class="device-seg-btn"
          :class="{ active: deviceMode === 'desktop' }"
          @click="deviceMode = 'desktop'"
        >
          <el-icon><Monitor /></el-icon>
          <span>Máy tính</span>
        </button>
      </div>

      <div class="device-hint-text">
        <span v-if="deviceMode === 'auto'">✨ <strong>1 mã duy nhất:</strong> Tự động nhận diện Điện thoại hay Máy tính khi quét.</span>
        <span v-else-if="deviceMode === 'mobile'">📱 <strong>Ép di động:</strong> Tối ưu cho Điện thoại (màn hình dọc, GPS, Camera selfie).</span>
        <span v-else>💻 <strong>Ép máy tính:</strong> Tối ưu cho Máy tính (Webcam laptop/PC, bàn phím gõ).</span>
      </div>
    </div>

    <!-- Thông tin phòng học / môn học -->
    <RoomBadge
      v-if="subjectName || className || roomLabel"
      :subject-name="subjectName"
      :class-name="className"
      :room-label="roomLabel"
      class="room-badge-wrap"
    />

    <!-- Khung mã QR căn giữa -->
    <div class="qr-canvas-box">
      <img v-if="qrDataUrl" :src="qrDataUrl" alt="QR tham gia" class="qr-image" />
      <div v-else class="qr-placeholder">
        <el-icon class="is-loading" style="font-size: 24px; margin-bottom: 8px;"><Refresh /></el-icon>
        <span>Đang khởi tạo mã QR...</span>
      </div>
    </div>

    <!-- Thanh đếm ngược vòng xoay QR (nếu bật QR động) -->
    <div v-if="rotating" class="rotate-bar">
      <div class="rotate-bar__meta">
        <span>🔄 Mã QR tự đổi chống chụp gửi ra ngoài</span>
        <strong>{{ countdownSec }}s</strong>
      </div>
      <el-progress
        :percentage="progressPercent"
        :stroke-width="6"
        :show-text="false"
        status="success"
      />
    </div>

    <!-- Khung URL và nút sao chép nhanh -->
    <div class="url-action-bar">
      <div class="url-text" :title="activeQrUrl">{{ activeQrUrl }}</div>
      <el-button size="small" plain @click="copyActiveUrl">
        <el-icon><CopyDocument /></el-icon>
        <span>Sao chép</span>
      </el-button>
    </div>

    <!-- Nút Chiếu toàn màn hình (Máy chiếu) -->
    <el-button class="projector-launch-btn" type="primary" @click="openProjector">
      <el-icon><FullScreen /></el-icon>
      <span>Chiếu toàn màn hình (Máy chiếu)</span>
    </el-button>

    <!-- Fullscreen Projector Overlay -->
    <teleport to="body">
      <div v-if="projectorOpen" class="projector-overlay" @keydown.esc="closeProjector" tabindex="0">
        <div class="projector-topbar">
          <div class="projector-room-info">
            <span v-if="roomLabel" class="projector-room-pill">PHÒNG: {{ roomLabel }}</span>
            <span class="projector-course-title">{{ subjectName || 'Điểm danh / Kiểm tra' }}</span>
            <span v-if="className" class="projector-class-sub">— Lớp {{ className }}</span>
          </div>
          <el-button type="danger" plain size="large" @click="closeProjector">
            Thoát chế độ chiếu (ESC)
          </el-button>
        </div>

        <div class="projector-stage">
          <div class="projector-qr-panel">
            <div class="projector-qr-frame">
              <img v-if="qrDataUrl" :src="qrDataUrl" alt="QR Máy chiếu" class="projector-qr-img" />
            </div>
            <div v-if="rotating" class="projector-rotate-bar">
              <div class="projector-rotate-meta">
                <span>🔄 Mã QR tự động làm mới sau</span>
                <strong>{{ countdownSec }} giây</strong>
              </div>
              <el-progress
                :percentage="progressPercent"
                :stroke-width="10"
                :show-text="false"
                status="success"
              />
            </div>
          </div>

          <div class="projector-code-panel">
            <div class="projector-step-badge projector-step-badge--accent">
              HƯỚNG DẪN THAM GIA
            </div>
            <p class="projector-instruction">
              Sinh viên dùng Camera điện thoại hoặc Trình duyệt máy tính quét mã QR bên trái để vào trực tiếp phòng.
            </p>

            <!-- Bộ chuyển đổi thiết bị trên máy chiếu -->
            <div class="projector-device-switch">
              <span class="projector-device-label">Chế độ hiển thị:</span>
              <el-radio-group v-model="deviceMode" size="large">
                <el-radio-button label="auto">✨ Tự động nhận diện</el-radio-button>
                <el-radio-button label="mobile">📱 Điện thoại</el-radio-button>
                <el-radio-button label="desktop">💻 Máy tính</el-radio-button>
              </el-radio-group>
            </div>

            <div class="projector-step-badge">HOẶC TRUY CẬP ĐƯỜNG DẪN TRỰC TIẾP</div>
            <div class="projector-join-url">{{ activeQrUrl }}</div>
          </div>
        </div>
      </div>
    </teleport>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted, onUnmounted } from 'vue';
import { ElMessage } from 'element-plus';
import {
  FullScreen, CopyDocument, Refresh,
  MagicStick, Cellphone, Monitor
} from '@element-plus/icons-vue';
import QRCode from 'qrcode';
import { copyToClipboard } from '@/utils/clipboard';
import RoomBadge from './RoomBadge.vue';

const props = withDefaults(
  defineProps<{
    joinUrl: string;
    joinCode?: string;
    rotating?: boolean;
    rotateSeconds?: number;
    subjectName?: string;
    className?: string;
    roomLabel?: string;
    qrUrlWarning?: string;
  }>(),
  {
    rotating: false,
    rotateSeconds: 30,
  }
);

const emit = defineEmits<{
  (e: 'refresh'): void;
}>();

// Chế độ thiết bị: 'auto' (mặc định), 'mobile', 'desktop'
const deviceMode = ref<'auto' | 'mobile' | 'desktop'>('auto');

const qrDataUrl = ref<string>('');
const countdownSec = ref<number>(props.rotateSeconds || 30);
const projectorOpen = ref(false);
let tickTimer: number | null = null;

const isHttps = computed(() => {
  return Boolean(props.joinUrl && props.joinUrl.toLowerCase().startsWith('https://'));
});

const isLocalhost = computed(() => {
  if (!props.joinUrl) return false;
  const lower = props.joinUrl.toLowerCase();
  return lower.includes('://localhost') || lower.includes('://127.0.0.1') || lower.includes('://[::1]');
});

// URL thực tế nhúng trong mã QR (tự động gắn query param nếu giảng viên chọn chế độ riêng)
const activeQrUrl = computed(() => {
  if (!props.joinUrl) return '';
  if (deviceMode.value === 'auto') return props.joinUrl;
  try {
    const u = new URL(props.joinUrl);
    u.searchParams.set('device', deviceMode.value);
    return u.toString();
  } catch {
    const sep = props.joinUrl.includes('?') ? '&' : '?';
    return `${props.joinUrl}${sep}device=${deviceMode.value}`;
  }
});

const progressPercent = computed(() => {
  const total = Math.max(5, props.rotateSeconds || 30);
  return Math.max(0, Math.min(100, Math.round((countdownSec.value / total) * 100)));
});

async function renderQr(url: string) {
  if (!url) {
    qrDataUrl.value = '';
    return;
  }
  try {
    qrDataUrl.value = await QRCode.toDataURL(url, {
      width: 280,
      margin: 2,
      errorCorrectionLevel: 'M',
      color: {
        dark: '#0f172a',
        light: '#ffffff',
      },
    });
  } catch {
    qrDataUrl.value = '';
  }
}

watch(
  activeQrUrl,
  (newUrl) => {
    renderQr(newUrl);
  },
  { immediate: true }
);

watch(
  () => props.joinUrl,
  () => {
    countdownSec.value = props.rotateSeconds || 30;
  },
  { immediate: true }
);

async function copyActiveUrl() {
  if (!activeQrUrl.value) return;
  const ok = await copyToClipboard(activeQrUrl.value);
  if (ok) {
    ElMessage.success('Đã sao chép liên kết vào bộ nhớ tạm');
  }
}

function openProjector() {
  projectorOpen.value = true;
  try {
    if (document.documentElement.requestFullscreen) {
      document.documentElement.requestFullscreen().catch(() => {});
    }
  } catch {
    // ignore
  }
}

function closeProjector() {
  projectorOpen.value = false;
  try {
    if (document.fullscreenElement && document.exitFullscreen) {
      document.exitFullscreen().catch(() => {});
    }
  } catch {
    // ignore
  }
}

onMounted(() => {
  tickTimer = window.setInterval(() => {
    if (!props.rotating) return;
    if (countdownSec.value > 1) {
      countdownSec.value -= 1;
    } else {
      countdownSec.value = props.rotateSeconds || 30;
      emit('refresh');
    }
  }, 1000);
});

onUnmounted(() => {
  if (tickTimer) window.clearInterval(tickTimer);
});
</script>

<style scoped lang="scss">
.rotating-qr-card {
  width: 100%;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 16px;
  background: #ffffff;
  border-radius: 16px;
  border: 1px solid #e2e8f0;
  box-shadow: 0 4px 16px -2px rgba(15, 23, 42, 0.06);
  overflow: hidden;
}

.card-header {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 8px;
  border-bottom: 1px solid #f1f5f9;

  .card-title-group {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
  }

  .card-title {
    font-size: 15px;
    font-weight: 700;
    color: #0f172a;
  }
}

.net-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 700;
  letter-spacing: 0.2px;

  .dot {
    width: 6px;
    height: 6px;
    border-radius: 50%;
  }

  &--https {
    background: #ecfdf5;
    color: #047857;
    border: 1px solid #a7f3d0;
    .dot {
      background: #10b981;
      box-shadow: 0 0 6px #10b981;
    }
  }

  &--lan {
    background: #eff6ff;
    color: #1d4ed8;
    border: 1px solid #bfdbfe;
    .dot {
      background: #3b82f6;
    }
  }

  &--offline {
    background: #f8fafc;
    color: #475569;
    border: 1px solid #cbd5e1;
    .dot {
      background: #94a3b8;
    }
  }
}

.device-switch-wrap {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.device-segmented {
  width: 100%;
  display: flex;
  background: #f1f5f9;
  padding: 3px;
  border-radius: 10px;
  gap: 2px;

  .device-seg-btn {
    flex: 1;
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 5px;
    border: none;
    background: transparent;
    padding: 6px 4px;
    border-radius: 8px;
    font-size: 12px;
    font-weight: 600;
    color: #64748b;
    cursor: pointer;
    transition: all 0.18s ease;

    &:hover {
      color: #0f172a;
    }

    &.active {
      background: #ffffff;
      color: #2563eb;
      box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1);
      font-weight: 700;
    }
  }
}

.device-hint-text {
  font-size: 11.5px;
  color: #64748b;
  text-align: center;
  line-height: 1.4;
  padding: 0 4px;
}

.room-badge-wrap {
  width: 100%;
}

.qr-canvas-box {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 10px;
  background: #f8fafc;
  border: 1px solid #f1f5f9;
  border-radius: 12px;

  .qr-image {
    width: 240px;
    height: 240px;
    max-width: 100%;
    display: block;
    border-radius: 8px;
    box-shadow: 0 2px 8px rgba(15, 23, 42, 0.06);
  }

  .qr-placeholder {
    width: 240px;
    height: 240px;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    color: #64748b;
    font-size: 13px;
  }
}

.rotate-bar {
  width: 100%;

  &__meta {
    display: flex;
    justify-content: space-between;
    font-size: 12px;
    color: #475569;
    margin-bottom: 4px;
    font-weight: 500;
  }
}

.url-action-bar {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 6px 10px;

  .url-text {
    flex: 1;
    font-size: 12px;
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
    color: #2563eb;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
}

.projector-launch-btn {
  width: 100%;
  font-weight: 700;
  height: 38px;
  border-radius: 10px;
  background: linear-gradient(135deg, #2563eb 0%, #1d4ed8 100%);
  border: none;

  &:hover {
    background: linear-gradient(135deg, #3b82f6 0%, #2563eb 100%);
  }
}

/* Fullscreen Projector Overlay */
.projector-overlay {
  position: fixed;
  inset: 0;
  z-index: 9999;
  background: #0f172a;
  color: #f8fafc;
  display: flex;
  flex-direction: column;
  padding: 28px 40px;
  box-sizing: border-box;
}

.projector-topbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-bottom: 20px;
  border-bottom: 1px solid #1e293b;
}

.projector-room-info {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
}

.projector-room-pill {
  background: #2563eb;
  color: #ffffff;
  font-weight: 800;
  font-size: 20px;
  padding: 6px 16px;
  border-radius: 999px;
  letter-spacing: 0.5px;
}

.projector-course-title {
  font-size: 26px;
  font-weight: 800;
  color: #f8fafc;
}

.projector-class-sub {
  font-size: 22px;
  font-weight: 600;
  color: #94a3b8;
}

.projector-stage {
  flex: 1;
  display: grid;
  grid-template-columns: 460px 1fr;
  gap: 56px;
  align-items: center;
  max-width: 1400px;
  width: 100%;
  margin: 0 auto;
}

.projector-qr-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 20px;
}

.projector-qr-frame {
  background: #ffffff;
  padding: 24px;
  border-radius: 24px;
  box-shadow: 0 20px 50px rgba(0, 0, 0, 0.45);
}

.projector-qr-img {
  width: 380px;
  height: 380px;
  display: block;
}

.projector-rotate-bar {
  width: 100%;
  max-width: 420px;
}

.projector-rotate-meta {
  display: flex;
  justify-content: space-between;
  font-size: 16px;
  color: #cbd5e1;
  margin-bottom: 8px;
}

.projector-code-panel {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.projector-step-badge {
  display: inline-block;
  align-self: flex-start;
  background: #1e293b;
  color: #cbd5e1;
  font-weight: 700;
  font-size: 15px;
  padding: 8px 16px;
  border-radius: 8px;
  letter-spacing: 0.6px;

  &--accent {
    background: #1d4ed8;
    color: #ffffff;
  }
}

.projector-instruction {
  color: #cbd5e1;
  font-size: 20px;
  line-height: 1.6;
  margin: 0;
}

.projector-device-switch {
  display: flex;
  align-items: center;
  gap: 12px;
  background: rgba(30, 41, 59, 0.7);
  padding: 12px 18px;
  border-radius: 12px;
  border: 1px solid rgba(255, 255, 255, 0.1);

  .projector-device-label {
    font-size: 15px;
    font-weight: 600;
    color: #94a3b8;
  }
}

.projector-join-url {
  font-size: 24px;
  font-weight: 800;
  color: #38bdf8;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  word-break: break-all;
  background: #1e293b;
  padding: 12px 18px;
  border-radius: 10px;
  border: 1px dashed rgba(56, 189, 248, 0.4);
}
</style>
