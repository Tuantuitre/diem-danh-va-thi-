<template>
  <div class="rotating-qr-card">
    <!-- Cảnh báo nếu URL nhúng trong QR không có HTTPS trên thiết bị thật (S1) -->
    <div v-if="hasInsecureWarning && !devBypass" class="qr-insecure-alert">
      <div class="alert-title">💡 Thông báo đường dẫn</div>
      <p class="alert-desc">
        Đang dùng mạng LAN: <code>{{ joinUrl }}</code>. Quét QR để vào thi trực tiếp. (Muốn dùng HTTPS để mở camera WebRTC, chạy <code>run-tunnel.bat</code>).
      </p>
    </div>

    <!-- Cảnh báo nếu URL nhúng trong QR đang trỏ localhost -->
    <div v-else-if="qrUrlWarning === 'QR_BASE_URL_LOCALHOST'" class="qr-localhost-warn">
      <strong>⚠️ Cảnh báo địa chỉ QR:</strong> Đang dùng localhost
      <div class="warn-sub">
        Điện thoại sinh viên quét mã localhost sẽ không mở được trang. Hãy chạy <code>run-tunnel.bat</code> hoặc đặt biến môi trường
        <code>PUBLIC_BASE_URL</code>.
      </div>
    </div>

    <RoomBadge
      :subject-name="subjectName"
      :class-name="className"
      :room-label="roomLabel"
    />

    <div class="qr-canvas-box">
      <img v-if="qrDataUrl" :src="qrDataUrl" alt="QR tham gia" class="qr-image" />
      <div v-else class="qr-placeholder">Đang tạo mã QR...</div>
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

    <!-- Hiển thị link đầy đủ cạnh mã 6 số (S1) -->
    <div v-if="joinUrl" class="join-link-box">
      <div class="link-label">ĐƯỜNG DẪN TRỰC TIẾP CHO THÍ SINH:</div>
      <a :href="joinUrl" target="_blank" class="link-url">{{ joinUrl }}</a>
    </div>

    <!-- Mã 6 số dự phòng hiển thị to rõ trên máy chiếu -->
    <div v-if="joinCode" class="join-code-banner">
      <div class="code-caption">Không quét được QR? Mở <strong>/join</strong> và nhập mã 6 số:</div>
      <div class="code-digits">{{ formattedCode }}</div>
    </div>

    <!-- Nút mở Chế độ Máy chiếu toàn màn hình (NEW-020 / BA-T2) -->
    <el-button class="projector-btn" type="primary" plain size="small" @click="openProjector">
      🖥️ Chiếu toàn màn hình (Máy chiếu)
    </el-button>

    <!-- Fullscreen Projector Overlay (FE-impeccable Operate Mode) -->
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
            <div class="projector-step-badge">CÁCH 1: QUÉT MÃ QR BÊN TRÁI</div>
            <div class="projector-divider">HOẶC</div>
            <div class="projector-step-badge projector-step-badge--accent">
              CÁCH 2: MỞ TRÌNH DUYỆT VÀO ĐỊA CHỈ
            </div>
            <div class="projector-join-url">{{ originHost }}/join</div>

            <div v-if="joinCode" class="projector-code-box">
              <div class="projector-code-label">NHẬP MÃ PHÒNG 6 SỐ:</div>
              <div class="projector-code-digits">{{ formattedCode }}</div>
            </div>
          </div>
        </div>
      </div>
    </teleport>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted, onUnmounted } from 'vue';
import QRCode from 'qrcode';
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

const qrDataUrl = ref<string>('');
const countdownSec = ref<number>(props.rotateSeconds || 30);
const projectorOpen = ref(false);
const devBypass = ref(false);
let tickTimer: number | null = null;

const hasInsecureWarning = computed(() => {
  if (props.qrUrlWarning === 'INSECURE_HTTP') return true;
  if (!props.joinUrl) return false;
  return props.joinUrl.startsWith('http://') &&
    !props.joinUrl.includes('localhost') &&
    !props.joinUrl.includes('127.0.0.1');
});

const originHost = computed(() => {
  try {
    if (props.joinUrl) {
      const u = new URL(props.joinUrl);
      return u.origin;
    }
  } catch {
    // ignore
  }
  return window.location.origin;
});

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

const formattedCode = computed(() => {
  const raw = (props.joinCode || '').trim();
  if (raw.length === 6) {
    return `${raw.slice(0, 3)} ${raw.slice(3)}`;
  }
  return raw;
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
      width: 320,
      margin: 2,
      errorCorrectionLevel: 'M',
    });
  } catch {
    qrDataUrl.value = '';
  }
}

watch(
  () => props.joinUrl,
  (newUrl) => {
    renderQr(newUrl);
    countdownSec.value = props.rotateSeconds || 30;
  },
  { immediate: true }
);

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
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 16px;
  background: #ffffff;
  border-radius: 14px;
  border: 1px solid #e2e8f0;
}

.qr-localhost-warn {
  width: 100%;
  background: #fef2f2;
  border: 1px solid #fca5a5;
  color: #991b1b;
  padding: 10px 12px;
  border-radius: 8px;
  font-size: 12.5px;
  line-height: 1.4;

  .warn-sub {
    margin-top: 4px;
    font-size: 12px;
  }
}

.qr-canvas-box {
  padding: 10px;
  background: #ffffff;
  border-radius: 12px;
  box-shadow: 0 2px 10px rgba(15, 23, 42, 0.06);

  .qr-image {
    width: 260px;
    height: 260px;
    display: block;
  }

  .qr-placeholder {
    width: 260px;
    height: 260px;
    display: flex;
    align-items: center;
    justify-content: center;
    color: #64748b;
    font-size: 13px;
  }
}

.rotate-bar {
  width: 100%;
  max-width: 280px;

  &__meta {
    display: flex;
    justify-content: space-between;
    font-size: 12px;
    color: #475569;
    margin-bottom: 4px;
  }
}

.join-code-banner {
  width: 100%;
  text-align: center;
  background: #f8fafc;
  border: 1px dashed #94a3b8;
  border-radius: 10px;
  padding: 10px 14px;

  .code-caption {
    font-size: 12px;
    color: #475569;
    margin-bottom: 4px;
  }

  .code-digits {
    font-size: 28px;
    font-weight: 800;
    letter-spacing: 4px;
    color: #0f172a;
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  }
}

.projector-btn {
  width: 100%;
  font-weight: 600;
}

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
  grid-template-columns: 1fr 1fr;
  gap: 48px;
  align-items: center;
  max-width: 1360px;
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
  width: 400px;
  height: 400px;
  display: block;
}

.projector-rotate-bar {
  width: 100%;
  max-width: 440px;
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

.projector-divider {
  font-size: 16px;
  font-weight: 700;
  color: #64748b;
  letter-spacing: 2px;
}

.projector-join-url {
  font-size: 32px;
  font-weight: 800;
  color: #38bdf8;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  word-break: break-all;
}

.projector-code-box {
  background: #1e293b;
  border: 2px solid #334155;
  border-radius: 20px;
  padding: 24px 32px;
  margin-top: 8px;
}

.projector-code-label {
  font-size: 16px;
  font-weight: 700;
  color: #94a3b8;
  margin-bottom: 8px;
  letter-spacing: 1px;
}

.projector-code-digits {
  font-size: 72px;
  font-weight: 900;
  letter-spacing: 10px;
  color: #facc15;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  line-height: 1.1;
}
</style>
