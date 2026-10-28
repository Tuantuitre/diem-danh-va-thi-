<template>
  <div class="diag-layout">
    <header class="public-header">
      <div class="public-header__logo">★</div>
      <div class="public-header__title">Chẩn đoán Thiết bị &amp; Kết nối Phòng học (/diag)</div>
    </header>

    <main class="diag-container">
      <DeviceGate :require-geo="true" :require-camera="true" />

      <div class="diag-card">
        <div class="diag-card__head">
          <h2>1. Trạng thái Máy chủ &amp; Đường dẫn QR</h2>
          <el-button size="small" :loading="loading" @click="loadDiag">Kiểm tra lại</el-button>
        </div>

        <div v-if="diag" class="diag-grid">
          <div class="diag-item">
            <span class="label">Kết nối bảo mật (HTTPS / Secure Context):</span>
            <el-tag :type="isSecureContextOk ? 'success' : 'danger'" size="small">
              {{ isSecureContextOk ? 'ĐẠT (Cho phép GPS & Camera)' : 'CHƯA CÓ HTTPS (Bị chặn GPS/Camera)' }}
            </el-tag>
          </div>
          <div class="diag-item">
            <span class="label">URL gốc tạo mã QR:</span>
            <code>{{ diag.resolvedBaseUrl }}</code>
          </div>
          <div class="diag-item" v-if="diag.qrUrlWarning">
            <span class="label">Cảnh báo QR:</span>
            <span class="text-danger">{{ diag.qrUrlWarning }}</span>
          </div>
          <div class="diag-item">
            <span class="label">Loại thiết bị nhận diện:</span>
            <strong>{{ diag.deviceClass }} ({{ deviceClass }})</strong>
          </div>
          <div class="diag-item">
            <span class="label">Địa chỉ IP máy khách:</span>
            <code>{{ diag.clientIp }}</code>
          </div>
          <div class="diag-item">
            <span class="label">Độ lệch đồng hồ máy chủ (NTP Offset):</span>
            <strong>{{ clockOffsetMs }} ms</strong>
          </div>
          <div class="diag-item">
            <span class="label">Dịch vụ khuôn mặt (face-service):</span>
            <el-tag :type="diag.faceServiceStatus === 'UP' ? 'success' : 'warning'" size="small">
              {{ diag.faceServiceStatus }}
            </el-tag>
          </div>
        </div>
      </div>

      <div class="diag-card">
        <div class="diag-card__head">
          <h2>2. Kiểm tra Định vị GPS</h2>
          <el-button type="primary" size="small" :loading="testingGps" @click="testGps">
            Lấy thử toạ độ GPS
          </el-button>
        </div>
        <p v-if="gpsResult" class="test-result" :class="gpsResult.ok ? 'res-ok' : 'res-err'">
          {{ gpsResult.text }}
        </p>
      </div>

      <div class="diag-card">
        <div class="diag-card__head">
          <h2>3. Kiểm tra Camera trước</h2>
        </div>
        <FaceCaptureDialog v-model="sampleFaceImage" />
      </div>
    </main>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { publicJoinApi, type DiagInfoResponse } from '@/api/face';
import { useDeviceProfile } from '@/composables/useDeviceProfile';
import { useServerClock } from '@/composables/useServerClock';
import DeviceGate from '@/components/ui/DeviceGate.vue';
import FaceCaptureDialog from '@/components/ui/FaceCaptureDialog.vue';

const { deviceClass, isSecureContextOk } = useDeviceProfile();
const { clockOffsetMs, syncServerClock } = useServerClock();

const loading = ref(false);
const diag = ref<DiagInfoResponse | null>(null);
const testingGps = ref(false);
const gpsResult = ref<{ ok: boolean; text: string } | null>(null);
const sampleFaceImage = ref<string | undefined>(undefined);

async function loadDiag() {
  loading.value = true;
  try {
    await syncServerClock(3);
    const res = await publicJoinApi.getDiag();
    diag.value = res.data;
  } finally {
    loading.value = false;
  }
}

function testGps() {
  if (!navigator.geolocation) {
    gpsResult.value = { ok: false, text: 'Trình duyệt không hỗ trợ Geolocation.' };
    return;
  }
  testingGps.value = true;
  navigator.geolocation.getCurrentPosition(
    (pos) => {
      testingGps.value = false;
      const acc = Math.round(pos.coords.accuracy);
      gpsResult.value = {
        ok: acc <= 40,
        text: `Lấy vị trí thành công: (${pos.coords.latitude.toFixed(6)}, ${pos.coords.longitude.toFixed(6)}) — Sai số ±${acc}m`,
      };
    },
    (err) => {
      testingGps.value = false;
      gpsResult.value = {
        ok: false,
        text: `Không lấy được vị trí GPS: ${err.message}`,
      };
    },
    { enableHighAccuracy: true, timeout: 9000, maximumAge: 0 }
  );
}

onMounted(() => {
  loadDiag();
});
</script>

<style scoped lang="scss">
.diag-layout {
  min-height: 100vh;
  background: var(--c-bg);
}

.public-header {
  width: 100%;
  height: 56px;
  background: var(--g-hero);
  color: #ffffff;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 0 20px;

  &__logo {
    width: 28px;
    height: 28px;
    border-radius: 6px;
    background: rgba(255, 255, 255, 0.25);
    display: flex;
    align-items: center;
    justify-content: center;
    font-weight: 700;
  }

  &__title {
    font-size: 15px;
    font-weight: 600;
  }
}

.diag-container {
  max-width: 680px;
  margin: 0 auto;
  padding: 20px 16px 40px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.diag-card {
  background: #ffffff;
  border-radius: 14px;
  border: 1px solid #e2e8f0;
  padding: 18px 20px;

  &__head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 12px;

    h2 {
      font-size: 16px;
      font-weight: 700;
      margin: 0;
      color: #0f172a;
    }
  }
}

.diag-grid {
  display: flex;
  flex-direction: column;
  gap: 10px;
  font-size: 13.5px;

  .diag-item {
    display: flex;
    flex-wrap: wrap;
    justify-content: space-between;
    align-items: center;
    padding: 8px 10px;
    background: #f8fafc;
    border-radius: 8px;

    .label {
      color: #475569;
    }

    .text-danger {
      color: #dc2626;
      font-weight: 600;
    }
  }
}

.test-result {
  padding: 10px 12px;
  border-radius: 8px;
  font-size: 13px;
  margin: 6px 0 0;

  &.res-ok {
    background: #ecfdf5;
    color: #047857;
    border: 1px solid #a7f3d0;
  }

  &.res-err {
    background: #fef2f2;
    color: #b91c1c;
    border: 1px solid #fecaca;
  }
}
</style>
