<template>
  <div class="public-join-layout">
    <!-- Topbar -->
    <header class="public-header">
      <div class="public-header__logo">★</div>
      <div class="public-header__title">{{ sessionInfo.courseName || 'Điểm danh buổi học' }}</div>
    </header>

    <div class="public-container">
      <!-- Session Closed State -->
      <div v-if="sessionClosed" class="public-result-card closed">
        <div class="result-icon-circle red-circle">
          <el-icon><CircleClose /></el-icon>
        </div>
        <h2 class="result-title text-danger">Buổi điểm danh đã đóng!</h2>
        <p class="result-subtitle">
          Giảng viên đã kết thúc lượt quét QR cho buổi học này.
        </p>
      </div>

      <!-- 1. Form Check-in State -->
      <div v-else-if="viewState === 'FORM'" class="public-card">
        <div class="session-brief">
          <div class="session-badge">Buổi {{ sessionInfo.sessionNo || 1 }}</div>
          <h2 class="session-title">{{ sessionInfo.title || 'Đang tải thông tin buổi...' }}</h2>
          <div class="session-meta">
            <span>Lớp: {{ sessionInfo.className }}</span>
            <span v-if="sessionInfo.geoRequired" class="geo-badge">📍 Yêu cầu vị trí GPS (R = {{ sessionInfo.geoRadiusM }}m)</span>
          </div>
        </div>

        <!-- Accuracy Warning Banner if user's GPS accuracy is low -->
        <div v-if="geoAccuracyWarning" class="accuracy-warning">
          <el-icon><Warning /></el-icon>
          <span>Độ chính xác GPS hiện tại: {{ currentAccuracyM }}m (> 30m). Bạn nên ra gần cửa sổ hoặc bật Wi-Fi để tăng độ chính xác, tránh bị chuyển sang Chờ duyệt.</span>
        </div>

        <el-form ref="formRef" :model="form" :rules="rules" label-position="top" autocomplete="off" @submit.prevent>
          <el-form-item label="Họ và tên" prop="fullName">
            <el-input
              v-model="form.fullName"
              placeholder="Nhập họ tên đầy đủ (vd: Nguyễn Văn An)"
              size="large"
              clearable
              class="large-input"
              autocomplete="off"
              maxlength="150"
              @input="identityError = ''"
              @blur="form.fullName = form.fullName.trim()"
            />
          </el-form-item>

          <el-form-item label="Mã số sinh viên (MSSV)" prop="studentCode">
            <el-input
              v-model="form.studentCode"
              placeholder="Nhập MSSV (vd: 20230001)"
              size="large"
              clearable
              class="large-input"
              autocomplete="off"
              maxlength="30"
              @input="identityError = ''"
              @change="form.studentCode = form.studentCode.trim().toUpperCase()"
            />
          </el-form-item>

          <!-- B1: một thông báo chung, không chỉ ra trường nào sai -->
          <el-alert v-if="identityError" :title="identityError" type="error" show-icon :closable="false" class="identity-alert" />

          <div class="geo-notice">
            <el-icon><LocationInformation /></el-icon>
            <span>Trình duyệt sẽ yêu cầu quyền vị trí để đối chiếu khoảng cách với lớp học.</span>
          </div>

          <div class="action-wrap">
            <el-button
              type="primary"
              size="large"
              class="submit-checkin-btn"
              :loading="loading"
              :disabled="!form.fullName.trim() || !form.studentCode.trim()"
              @click="handleCheckIn"
            >
              GỬI ĐIỂM DANH
            </el-button>
          </div>
        </el-form>
      </div>

      <!-- 2. Success State -->
      <div v-else-if="viewState === 'SUCCESS'" class="public-result-card success">
        <div class="result-icon-circle success-circle">
          <el-icon><Check /></el-icon>
        </div>
        <h2 class="result-title">Điểm danh thành công!</h2>
        <p class="result-subtitle">
          Trạng thái ghi nhận:
          <strong :class="resultData.status === 'LATE' ? 'text-warn' : 'text-success'">
            {{ resultData.status === 'LATE' ? 'ĐI MUỘN' : 'CÓ MẶT ĐÚNG GIỜ' }}
          </strong>
        </p>
        <div class="result-details">
          <div class="detail-row">
            <span>Sinh viên:</span>
            <strong>{{ resultData.fullName }} ({{ form.studentCode }})</strong>
          </div>
          <div class="detail-row">
            <span>Thời gian:</span>
            <strong>{{ resultData.time }}</strong>
          </div>
          <div class="detail-row" v-if="resultData.distanceM != null">
            <span>Khoảng cách tới lớp:</span>
            <strong>{{ resultData.distanceM }} m</strong>
          </div>
        </div>
      </div>

      <!-- 3. Out of Range Warning State -->
      <div v-else-if="viewState === 'OUT_OF_RANGE'" class="public-result-card out-of-range">
        <div class="result-icon-circle orange-circle">
          <el-icon><Warning /></el-icon>
        </div>
        <h2 class="result-title text-orange">Ngoài phạm vi lớp học!</h2>
        <p class="result-subtitle">
          Bạn đang cách lớp <strong>{{ resultData.distanceM }} m</strong> (bán kính cho phép {{ sessionInfo.geoRadiusM || 20 }} m) nên bị ghi nhận <strong>VẮNG KHÔNG PHÉP</strong>.
        </p>
        <p class="result-guide">
          Nếu bạn đang có mặt trong phòng học, vui lòng bật GPS chính xác cao và bấm Thử lại.
        </p>
        <el-button type="primary" size="large" class="retry-btn" @click="resetToForm">
          Thử lại điểm danh
        </el-button>
      </div>

      <!-- 3b. Buffer zone (R1.6): r < d ≤ 2r → PENDING, GV quyết định — không tự phạt -->
      <div v-else-if="viewState === 'NEAR'" class="public-result-card near-range">
        <div class="result-icon-circle yellow-circle">
          <el-icon><Clock /></el-icon>
        </div>
        <h2 class="result-title text-yellow">Bạn hơi xa vị trí lớp học</h2>
        <p class="result-subtitle">
          Bạn cách lớp <strong>{{ resultData.distanceM }} m</strong> (cho phép {{ sessionInfo.geoRadiusM || 20 }} m).
          Điểm danh của bạn đã được lưu và <strong>đang chờ giảng viên xác nhận</strong>.
        </p>
        <p class="result-guide">
          Nếu bạn đang ở trong phòng học, hãy bật GPS chính xác cao, đứng gần cửa sổ và bấm Thử lại để được ghi nhận tự động.
        </p>
        <el-button type="primary" size="large" class="retry-btn" @click="resetToForm">
          Thử lại điểm danh
        </el-button>
      </div>

      <!-- 4. Pending / Missing GPS State -->
      <div v-else-if="viewState === 'PENDING'" class="public-result-card pending">
        <div class="result-icon-circle yellow-circle">
          <el-icon><Clock /></el-icon>
        </div>
        <h2 class="result-title text-yellow">Đang chờ giảng viên xác nhận</h2>
        <p class="result-subtitle">
          Chưa xác minh được toạ độ GPS chính xác (GPS tắt, từ chối quyền hoặc sai số lớn).
        </p>
        <p class="result-guide">
          Điểm danh của bạn đã được lưu ở trạng thái chờ giảng viên xác minh thủ công. Bạn có thể bật GPS và thử lại ngay để được ghi nhận tự động.
        </p>
        <el-button type="primary" size="large" class="retry-btn" @click="resetToForm">
          Bật vị trí & Thử lại
        </el-button>
      </div>
      <!-- 5. Device conflict (R1.4b): MSSV này đã điểm danh bằng thiết bị khác trong buổi -->
      <div v-else-if="viewState === 'DEVICE_CONFLICT'" class="public-result-card device-conflict">
        <div class="result-icon-circle orange-circle">
          <el-icon><Warning /></el-icon>
        </div>
        <h2 class="result-title text-orange">MSSV này đã điểm danh bằng thiết bị khác</h2>
        <p class="result-subtitle">
          {{ deviceConflictMessage }}
        </p>
        <p class="result-guide">
          Giảng viên đã được báo. Nếu bạn vừa đổi điện thoại hoặc xoá dữ liệu trình duyệt, hãy báo trực tiếp để giảng viên xác nhận.
        </p>
        <el-button size="large" class="retry-btn" @click="resetToForm">
          Quay lại
        </el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessage } from 'element-plus';
import { Check, Warning, Clock, LocationInformation, CircleClose } from '@element-plus/icons-vue';
import { attendanceApi, type PublicSessionInfoResponse } from '@/api/attendance';
import dayjs from 'dayjs';

const route = useRoute();
const token = route.params.qrToken as string;

const viewState = ref<'FORM' | 'SUCCESS' | 'OUT_OF_RANGE' | 'NEAR' | 'PENDING' | 'DEVICE_CONFLICT'>('FORM');
const loading = ref(false);
const sessionClosed = ref(false);
const formRef = ref();

const geoAccuracyWarning = ref(false);
const currentAccuracyM = ref<number | null>(null);

const sessionInfo = ref<Partial<PublicSessionInfoResponse>>({
  courseName: 'Môn học',
  className: 'Lớp',
  sessionNo: 1,
  title: 'Buổi điểm danh',
  geoRequired: true,
  geoRadiusM: 20,
});

const form = reactive({
  fullName: '',
  studentCode: '',
});

// Lỗi định danh chung (B1) — không lộ trường nào sai
const identityError = ref('');
// R1.4b: 409 DEVICE_MISMATCH — cùng MSSV nhưng thiết bị khác thiết bị đã điểm danh trong buổi
const deviceConflictMessage = ref('');

const rules = {
  fullName: [{ required: true, whitespace: true, message: 'Vui lòng nhập họ tên', trigger: 'blur' }],
  studentCode: [{ required: true, whitespace: true, message: 'Vui lòng nhập MSSV', trigger: 'blur' }],
};

const resultData = ref({
  status: 'PRESENT',
  fullName: '',
  time: '',
  distanceM: null as number | null,
});

function getDeviceId(): string {
  let id = localStorage.getItem('qr_device_id');
  if (!id) {
    id = 'dev-' + Math.random().toString(36).substring(2, 12) + '-' + Date.now();
    localStorage.setItem('qr_device_id', id);
  }
  return id;
}

function getGeoLocation(): Promise<{ lat?: number; lng?: number; accuracyM?: number }> {
  return new Promise((resolve) => {
    if (!navigator.geolocation) {
      resolve({});
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const acc = Math.round(pos.coords.accuracy);
        currentAccuracyM.value = acc;
        if (acc > 30) {
          geoAccuracyWarning.value = true;
        }
        resolve({
          lat: pos.coords.latitude,
          lng: pos.coords.longitude,
          accuracyM: acc,
        });
      },
      () => {
        resolve({});
      },
      { enableHighAccuracy: true, timeout: 9000, maximumAge: 0 }
    );
  });
}

async function handleCheckIn() {
  try {
    await formRef.value.validate();
  } catch {
    return;
  }

  loading.value = true;
  identityError.value = '';
  try {
    const geo = await getGeoLocation();
    const deviceId = getDeviceId();

    const res = await attendanceApi.checkIn(token, {
      studentCode: form.studentCode.trim().toUpperCase(),
      fullName: form.fullName.trim(),
      deviceId,
      lat: geo.lat,
      lng: geo.lng,
      accuracyM: geo.accuracyM,
    });

    const data = res.data;
    resultData.value = {
      status: data.status,
      fullName: data.fullName,
      time: dayjs(data.checkedInAt).format('HH:mm:ss DD/MM/YYYY'),
      distanceM: data.distanceM ?? null,
    };

    if (data.locationStatus === 'OUT_OF_RANGE') {
      viewState.value = 'OUT_OF_RANGE';
    } else if (data.locationStatus === 'OUT_OF_RANGE_NEAR') {
      viewState.value = 'NEAR';
    } else if (data.status === 'PENDING' || data.locationStatus === 'MISSING' || data.locationStatus === 'INACCURATE') {
      viewState.value = 'PENDING';
    } else {
      viewState.value = 'SUCCESS';
    }
  } catch (err: any) {
    if (err?.code === 'IDENTITY_MISMATCH') {
      identityError.value = err.message || 'Thông tin không khớp danh sách lớp';
    } else if (err?.code === 'DEVICE_MISMATCH') {
      deviceConflictMessage.value = err.message
        || 'MSSV này đã điểm danh bằng một thiết bị khác trong buổi học.';
      viewState.value = 'DEVICE_CONFLICT';
    } else {
      ElMessage.error(err.message || 'Lỗi khi điểm danh');
    }
  } finally {
    loading.value = false;
  }
}

function resetToForm() {
  viewState.value = 'FORM';
}

onMounted(async () => {
  try {
    const res = await attendanceApi.getPublicInfo(token);
    sessionInfo.value = res.data;
    if (res.data.status !== 'OPEN') {
      sessionClosed.value = true;
    }
  } catch (err: any) {
    sessionClosed.value = true;
  }
});
</script>

<style scoped lang="scss">
.public-join-layout {
  min-height: 100vh;
  width: 100%;
  background: var(--c-bg);
  display: flex;
  flex-direction: column;
  align-items: center;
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
  box-shadow: var(--sh-card);

  &__logo {
    width: 28px;
    height: 28px;
    border-radius: var(--r-sm);
    background: rgba(255, 255, 255, 0.25);
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 14px;
    font-weight: 700;
  }

  &__title {
    font-size: 15px;
    font-weight: 600;
  }
}

.public-container {
  width: 100%;
  max-width: 480px;
  padding: 20px 16px 40px;
}

.accuracy-warning {
  background: var(--c-warning-soft);
  color: #8c6307;
  padding: 10px 14px;
  border-radius: var(--r-sm);
  font-size: 12px;
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin-bottom: 16px;

  .el-icon {
    font-size: 16px;
    margin-top: 1px;
    color: var(--c-warning);
  }
}

.public-card {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-card);
  padding: 24px 20px;
  border: 1px solid var(--c-border);

  .session-brief {
    margin-bottom: 20px;

    .session-badge {
      display: inline-block;
      font-size: 12px;
      font-weight: 600;
      color: var(--c-primary);
      background: var(--c-primary-soft);
      padding: 2px 8px;
      border-radius: var(--r-pill);
      margin-bottom: 6px;
    }

    .session-title {
      font-size: 18px;
      font-weight: 700;
      color: var(--c-text);
      margin: 0;
    }

    .session-meta {
      display: flex;
      flex-direction: column;
      gap: 4px;
      font-size: 13px;
      color: var(--c-text-2);
      margin-top: 6px;

      .geo-badge {
        color: var(--c-violet);
        font-weight: 500;
      }
    }
  }

  .large-input :deep(.el-input__wrapper) {
    height: 48px;
    font-size: 16px;
  }

  .identity-alert {
    margin: 4px 0 8px;
  }

  .geo-notice {
    display: flex;
    align-items: flex-start;
    gap: 8px;
    font-size: 12px;
    color: var(--c-text-2);
    margin: 12px 0 20px;
    line-height: 1.4;

    .el-icon {
      font-size: 16px;
      margin-top: 2px;
      color: var(--c-primary);
    }
  }

  .submit-checkin-btn {
    width: 100%;
    height: 52px;
    font-size: 16px;
    font-weight: 700;
    border-radius: var(--r-sm);
  }
}

.public-result-card {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-card);
  padding: 36px 24px;
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;

  .result-icon-circle {
    width: 72px;
    height: 72px;
    border-radius: 50%;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 36px;
    margin-bottom: 18px;
  }

  .success-circle {
    background: var(--c-success-soft);
    color: var(--c-success-600);
  }

  .orange-circle {
    background: var(--c-orange-soft);
    color: var(--c-orange);
  }

  .yellow-circle {
    background: var(--c-warning-soft);
    color: var(--c-warning-600);
  }

  .red-circle {
    background: var(--c-danger-soft);
    color: var(--c-danger-600);
  }

  .result-title {
    font-size: 20px;
    font-weight: 700;
    margin: 0 0 8px;
  }

  .result-subtitle {
    font-size: 14px;
    color: var(--c-text-2);
    line-height: 1.5;
    margin-bottom: 16px;
  }

  .result-guide {
    font-size: 13px;
    color: var(--c-text-3);
    margin-bottom: 24px;
  }

  .result-details {
    width: 100%;
    background: var(--c-surface-2);
    border-radius: var(--r-md);
    padding: 14px;
    display: flex;
    flex-direction: column;
    gap: 8px;
    font-size: 13px;
    margin-top: 10px;

    .detail-row {
      display: flex;
      justify-content: space-between;
      color: var(--c-text-2);

      strong {
        color: var(--c-text);
      }
    }
  }

  .retry-btn {
    width: 100%;
    height: 48px;
    font-size: 15px;
    font-weight: 600;
  }

  .text-success { color: var(--c-success-600); }
  .text-warn { color: var(--c-warning-600); }
  .text-orange { color: var(--c-orange); }
  .text-yellow { color: var(--c-warning-600); }
  .text-danger { color: var(--c-danger-600); }
}
</style>
