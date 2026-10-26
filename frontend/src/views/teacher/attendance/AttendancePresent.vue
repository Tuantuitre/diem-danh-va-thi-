<template>
  <div class="present-fullscreen">
    <!-- Top Exit Bar -->
    <div class="present-topbar">
      <div class="present-title">
        <span>Buổi {{ session?.sessionNo }}: {{ session?.title }}</span>
        <span class="present-subtitle">
          Bán kính: {{ session?.geoRadiusM }}m • Bắt buộc GPS: {{ session?.geoRequired ? 'Bật' : 'Tắt' }}
        </span>
      </div>
      <el-button circle class="exit-btn" @click="$router.push(`/attendance/${sessionId}`)">
        <el-icon><Close /></el-icon>
      </el-button>
    </div>

    <!-- Center Stage -->
    <div class="present-center">
      <div class="present-qr-box">
        <canvas ref="canvasRef"></canvas>
      </div>

      <div class="present-code-wrap">
        <div class="code-number tabular-nums">{{ session?.joinCode || '------' }}</div>
        <div class="code-hint">Mã điểm danh (Hiển thị dưới QR)</div>
      </div>
    </div>

    <!-- Bottom KPI Glass Cards -->
    <div class="present-kpi-bar">
      <div class="glass-kpi">
        <span class="label">Có mặt</span>
        <span class="num tabular-nums">{{ counters.present }}</span>
      </div>
      <div class="glass-kpi">
        <span class="label">Đi muộn</span>
        <span class="num tabular-nums text-orange">{{ counters.late }}</span>
      </div>
      <div class="glass-kpi">
        <span class="label">Vắng</span>
        <span class="num tabular-nums text-red">{{ counters.unexcused }}</span>
      </div>
      <div class="glass-kpi">
        <span class="label">Chờ xác minh</span>
        <span class="num tabular-nums text-yellow">{{ counters.pending }}</span>
      </div>
      <div class="glass-kpi">
        <span class="label">Tổng SV đã quét</span>
        <span class="num tabular-nums">{{ counters.total }}</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, nextTick } from 'vue';
import { useRoute } from 'vue-router';
import QRCode from 'qrcode';
import { Close } from '@element-plus/icons-vue';
import { attendanceApi, type AttendanceSessionDto } from '@/api/attendance';
import { useAttendanceSocket, type SocketEventEnvelope } from '@/composables/useAttendanceSocket';

const route = useRoute();
const sessionId = Number(route.params.id);

const canvasRef = ref<HTMLCanvasElement | null>(null);
const session = ref<AttendanceSessionDto | null>(null);

const counters = ref({
  present: 0,
  late: 0,
  unexcused: 0,
  pending: 0,
  total: 0,
});

useAttendanceSocket(sessionId, (event: SocketEventEnvelope) => {
  if (event.type === 'COUNTERS') {
    counters.value = {
      present: event.data.presentCount || 0,
      late: event.data.lateCount || 0,
      unexcused: event.data.unexcusedCount || 0,
      pending: event.data.pendingCount || 0,
      total: event.data.totalRecords || 0,
    };
  } else if (event.type === 'SESSION_STATE') {
    if (session.value) {
      session.value.status = event.data.status;
    }
  }
});

async function loadData() {
  try {
    const res = await attendanceApi.getSession(sessionId);
    session.value = res.data;
    counters.value = {
      present: res.data.presentCount || 0,
      late: res.data.lateCount || 0,
      unexcused: res.data.unexcusedCount || 0,
      pending: res.data.pendingCount || 0,
      total: res.data.totalRecords || 0,
    };

    const qrRes = await attendanceApi.getQrInfo(sessionId);
    await nextTick();
    renderQr(qrRes.data.joinUrl);
  } catch (e) {
    console.error('Failed to load presentation session:', e);
  }
}

function renderQr(url: string) {
  if (!canvasRef.value) return;
  const size = Math.min(window.innerHeight * 0.46, window.innerWidth * 0.46, 380);
  QRCode.toCanvas(canvasRef.value, url, {
    width: size,
    margin: 2,
    color: {
      dark: '#000000',
      light: '#ffffff',
    },
  });
}

onMounted(() => {
  loadData();
});
</script>

<style scoped lang="scss">
.present-fullscreen {
  position: fixed;
  inset: 0;
  width: 100vw;
  height: 100vh;
  background: var(--g-hero);
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: 24px 36px;
  z-index: 9999;
  color: #ffffff;
  overflow: hidden;
}

.present-topbar {
  display: flex;
  justify-content: space-between;
  align-items: center;

  .present-title {
    display: flex;
    flex-direction: column;
    font-size: 22px;
    font-weight: 700;

    .present-subtitle {
      font-size: 14px;
      font-weight: 400;
      opacity: 0.85;
      margin-top: 4px;
    }
  }

  .exit-btn {
    background: rgba(255, 255, 255, 0.2);
    border: none;
    color: #ffffff;
    font-size: 20px;
    cursor: pointer;

    &:hover {
      background: rgba(255, 255, 255, 0.35);
    }
  }
}

.present-center {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 16px;

  .present-qr-box {
    background: #ffffff;
    padding: 16px;
    border-radius: var(--r-xl);
    box-shadow: 0 16px 48px rgba(0, 0, 0, 0.35);
  }

  .present-code-wrap {
    text-align: center;

    .code-number {
      font-family: var(--font-mono);
      font-size: 60px;
      font-weight: 700;
      letter-spacing: 0.25em;
      color: #ffffff;
      text-shadow: 0 2px 10px rgba(0, 0, 0, 0.25);
    }

    .code-hint {
      font-size: 15px;
      color: rgba(255, 255, 255, 0.8);
      margin-top: 4px;
    }
  }
}

.present-kpi-bar {
  display: flex;
  justify-content: center;
  gap: 16px;
  flex-wrap: wrap;

  .glass-kpi {
    background: rgba(255, 255, 255, 0.16);
    backdrop-filter: blur(10px);
    -webkit-backdrop-filter: blur(10px);
    border: 1px solid rgba(255, 255, 255, 0.25);
    border-radius: var(--r-md);
    padding: 12px 28px;
    display: flex;
    flex-direction: column;
    align-items: center;
    min-width: 140px;

    .label {
      font-size: 13px;
      color: rgba(255, 255, 255, 0.85);
      font-weight: 500;
    }

    .num {
      font-family: var(--font-head);
      font-size: 34px;
      font-weight: 700;
      color: #ffffff;
    }

    .text-orange { color: #ffd199; }
    .text-yellow { color: #fff3b0; }
    .text-red { color: #ffb4b4; }
  }
}
</style>
