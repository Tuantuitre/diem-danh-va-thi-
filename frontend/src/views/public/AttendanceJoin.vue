<template>
  <div class="public-join-layout">
    <!-- Topbar -->
    <header class="public-header">
      <div class="public-header__logo">★</div>
      <div class="public-header__title">{{ sessionInfo.courseName || 'Điểm danh buổi học' }}</div>
    </header>

    <div class="public-container">
      <DeviceGate
        :require-geo="Boolean(sessionInfo.geoRequired)"
        :require-camera="Boolean(sessionInfo.faceEnabled)"
        :desktop-policy="sessionInfo.desktopPolicy || 'PENDING'"
      />

      <!-- QR Token Expired State -->
      <div v-if="qrTokenExpired" class="public-result-card closed">
        <div class="result-icon-circle orange-circle">
          <el-icon><Refresh /></el-icon>
        </div>
        <h2 class="result-title text-orange">Mã QR đã chuyển lượt mới</h2>
        <p class="result-subtitle">
          Mã QR trên màn hình giảng viên tự động xoay vòng để chống gian lận. Vui lòng quét mã QR đang hiển thị trên máy chiếu / màn hình giảng viên.
        </p>
      </div>

      <!-- Session Closed State -->
      <div v-else-if="sessionClosed" class="public-result-card closed">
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
          <RoomBadge
            :subject-name="sessionInfo.subjectName || sessionInfo.courseName"
            :class-name="sessionInfo.className"
            :room-label="sessionInfo.roomLabel"
          />
          <div class="session-meta">
            <span v-if="sessionInfo.geoRequired" class="geo-badge">📍 Yêu cầu vị trí GPS (R = {{ sessionInfo.geoRadiusM }}m)</span>
          </div>
        </div>

        <!-- Accuracy Warning Banner if user's GPS accuracy is low -->
        <div v-if="geoAccuracyWarning" class="accuracy-warning">
          <el-icon><Warning /></el-icon>
          <span>Độ chính xác GPS hiện tại: {{ currentAccuracyM }}m (> 30m). Bạn nên ra gần cửa sổ hoặc bật Wi-Fi để tăng độ chính xác, tránh bị chuyển sang Chờ duyệt.</span>
        </div>

        <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
          <el-form-item label="Mã số sinh viên (MSSV)" prop="studentCode">
            <el-input
              v-model="form.studentCode"
              placeholder="Nhập MSSV (vd: 20230001)"
              size="large"
              clearable
              inputmode="numeric"
              class="large-input"
              @change="form.studentCode = form.studentCode.trim().toUpperCase()"
            />
          </el-form-item>

          <el-form-item label="Họ và tên đầy đủ (Bắt buộc đối chiếu)" prop="fullName">
            <el-input
              v-model="form.fullName"
              placeholder="Nhập đúng Họ và tên trong danh sách lớp"
              size="large"
              clearable
              class="large-input"
            />
          </el-form-item>

          <FaceCaptureDialog
            v-if="sessionInfo.faceEnabled"
            v-model="form.faceImage"
          />

          <!-- Card lấy vị trí GPS trực tiếp (P1) -->
          <div v-if="sessionInfo.geoRequired" class="geo-control-box" :class="{ 'geo-ok': Boolean(userCoords?.lat), 'geo-warn': Boolean(geoErrorMessage) }">
            <div class="geo-status-row">
              <div class="geo-status-info">
                <el-icon class="geo-icon" :class="{ 'is-loading': isLocating, 'icon-ok': Boolean(userCoords?.lat), 'icon-err': Boolean(geoErrorMessage) }">
                  <Location v-if="!isLocating && Boolean(userCoords?.lat)" />
                  <Loading v-else-if="isLocating" />
                  <LocationInformation v-else />
                </el-icon>
                <div class="geo-status-texts">
                  <div class="geo-title">
                    <span v-if="isLocating">Đang lấy toạ độ GPS...</span>
                    <span v-else-if="userCoords?.lat" class="text-success">✅ Đã xác định toạ độ GPS</span>
                    <span v-else-if="geoErrorMessage" class="text-danger">❌ Chưa có toạ độ GPS</span>
                    <span v-else>📍 Bắt buộc vị trí GPS buổi học</span>
                  </div>
                  <div class="geo-desc">
                    <span v-if="userCoords?.lat">Sai số GPS hiện tại: <strong>{{ userCoords.accuracyM }}m</strong> (Bán kính lớp: {{ sessionInfo.geoRadiusM || 20 }}m)</span>
                    <span v-else-if="geoErrorMessage" class="text-danger-sub">{{ geoErrorMessage }}</span>
                    <span v-else>Điện thoại cần bật GPS và cấp quyền vị trí cho trình duyệt để đối chiếu khoảng cách.</span>
                  </div>
                </div>
              </div>
              <el-button
                :type="userCoords?.lat ? 'success' : 'primary'"
                :plain="Boolean(userCoords?.lat)"
                size="default"
                :loading="isLocating"
                @click="acquireGps(true)"
              >
                {{ userCoords?.lat ? 'Cập nhật lại GPS' : '📍 Lấy vị trí GPS' }}
              </el-button>
            </div>
          </div>

          <div v-else class="geo-notice">
            <el-icon><LocationInformation /></el-icon>
            <span>Trình duyệt sẽ yêu cầu quyền vị trí để đối chiếu khoảng cách với lớp học.</span>
          </div>

          <div class="action-wrap">
            <el-button
              type="primary"
              size="large"
              class="submit-checkin-btn"
              :loading="loading"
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
        <h2 class="result-title">{{ resultData.alreadyCheckedIn ? 'Bạn đã điểm danh rồi!' : 'Điểm danh thành công!' }}</h2>
        <p class="result-subtitle">
          {{ resultData.alreadyCheckedIn ? 'Hệ thống đã ghi nhận lượt điểm danh của bạn:' : 'Trạng thái ghi nhận:' }}
          <strong :class="resultData.status === 'LATE' ? 'text-warn' : 'text-success'">
            {{ resultData.status === 'LATE' ? 'ĐI MUỘN' : 'CÓ MẶT ĐÚNG GIỜ' }}
          </strong>
        </p>

        <el-alert
          v-if="resultData.faceStatus === 'ENROLLED'"
          type="success"
          :closable="false"
          show-icon
          style="margin-bottom: 16px; text-align: left;"
        >
          <template #title>
            <strong>Đăng ký khuôn mặt lần đầu thành công!</strong>
          </template>
          <span>Mẫu khuôn mặt của bạn đã được ghi nhận vào hệ thống để tự động đối chiếu danh tính cho các buổi học và kỳ thi tiếp theo.</span>
        </el-alert>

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
          <div class="detail-row" v-if="resultData.faceStatus && resultData.faceStatus !== 'NONE'">
            <span>Xác thực khuôn mặt:</span>
            <el-tag size="small" :type="faceTagType(resultData.faceStatus)">
              {{ faceTagText(resultData.faceStatus) }}
            </el-tag>
          </div>
        </div>
        <el-button size="small" type="info" plain @click="resetToForm" style="margin-top: 16px">
          Điểm danh lại
        </el-button>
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

        <el-alert
          v-if="resultData.faceStatus === 'ENROLLED'"
          type="success"
          :closable="false"
          show-icon
          style="margin-bottom: 16px; text-align: left;"
        >
          <template #title>
            <strong>Đăng ký khuôn mặt lần đầu thành công!</strong>
          </template>
          <span>Mẫu khuôn mặt của bạn đã được ghi nhận vào hệ thống để tự động đối chiếu danh tính cho các buổi học và kỳ thi tiếp theo.</span>
        </el-alert>

        <div class="result-details" v-if="resultData.fullName || resultData.faceStatus">
          <div class="detail-row" v-if="resultData.fullName">
            <span>Sinh viên:</span>
            <strong>{{ resultData.fullName }} ({{ form.studentCode }})</strong>
          </div>
          <div class="detail-row" v-if="resultData.faceStatus && resultData.faceStatus !== 'NONE'">
            <span>Xác thực khuôn mặt:</span>
            <el-tag size="small" :type="faceTagType(resultData.faceStatus)">
              {{ faceTagText(resultData.faceStatus) }}
            </el-tag>
          </div>
        </div>

        <p class="result-guide">
          Nếu bạn đang có mặt trong phòng học, vui lòng bật GPS chính xác cao và bấm Thử lại.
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

        <el-alert
          v-if="resultData.faceStatus === 'ENROLLED'"
          type="success"
          :closable="false"
          show-icon
          style="margin-bottom: 16px; text-align: left;"
        >
          <template #title>
            <strong>Đăng ký khuôn mặt lần đầu thành công!</strong>
          </template>
          <span>Mẫu khuôn mặt của bạn đã được ghi nhận vào hệ thống để tự động đối chiếu danh tính cho các buổi học và kỳ thi tiếp theo.</span>
        </el-alert>

        <div class="result-details" v-if="resultData.fullName || resultData.faceStatus">
          <div class="detail-row" v-if="resultData.fullName">
            <span>Sinh viên:</span>
            <strong>{{ resultData.fullName }} ({{ form.studentCode }})</strong>
          </div>
          <div class="detail-row" v-if="resultData.faceStatus && resultData.faceStatus !== 'NONE'">
            <span>Xác thực khuôn mặt:</span>
            <el-tag size="small" :type="faceTagType(resultData.faceStatus)">
              {{ faceTagText(resultData.faceStatus) }}
            </el-tag>
          </div>
        </div>

        <p class="result-guide">
          Điểm danh của bạn đã được lưu ở trạng thái chờ giảng viên xác minh thủ công. Bạn có thể bật GPS và thử lại ngay để được ghi nhận tự động.
        </p>
        <el-button type="primary" size="large" class="retry-btn" @click="resetToForm">
          Bật vị trí & Thử lại
        </el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { Check, Warning, Clock, LocationInformation, CircleClose, Location, Loading, Refresh } from '@element-plus/icons-vue';
import { attendanceApi, type PublicSessionInfoResponse } from '@/api/attendance';
import { getOrCreateSharedDeviceId } from '@/composables/useDeviceProfile';
import { useAttendanceSocket, type SocketEventEnvelope } from '@/composables/useAttendanceSocket';
import DeviceGate from '@/components/ui/DeviceGate.vue';
import RoomBadge from '@/components/ui/RoomBadge.vue';
import FaceCaptureDialog from '@/components/ui/FaceCaptureDialog.vue';
import { describeError } from '@/utils/error';
import dayjs from 'dayjs';

const route = useRoute();
const router = useRouter();
const token = route.params.qrToken as string;

const viewState = ref<'FORM' | 'SUCCESS' | 'OUT_OF_RANGE' | 'PENDING'>('FORM');
const loading = ref(false);
const sessionClosed = ref(false);
const qrTokenExpired = ref(false);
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
  faceEnabled: true,
});

const { connect: connectSocket } = useAttendanceSocket(
  () => (sessionInfo.value?.id || sessionInfo.value?.sessionId) as number | undefined,
  (event: SocketEventEnvelope) => {
    if (event.type === 'RECORD_DELETED') {
      const curCode = form.studentCode?.trim().toUpperCase();
      const delCode = event.data?.studentCode?.trim().toUpperCase();
      if (delCode && curCode && delCode === curCode) {
        const effectiveSid = sessionInfo.value?.id || sessionInfo.value?.sessionId || (token.includes('.') ? token.split('.')[0] : null);
        if (effectiveSid) {
          localStorage.removeItem(`qr_att_record_${effectiveSid}`);
        }
        form.faceImage = undefined;
        resultData.value.alreadyCheckedIn = false;
        viewState.value = 'FORM';
        ElMessage.warning('Giảng viên đã xoá bản ghi điểm danh của bạn. Vui lòng điểm danh lại!');
      }
    } else if (event.type === 'SESSION_STATE') {
      if (event.data?.status === 'OPEN') {
        sessionClosed.value = false;
      } else if (event.data?.status && event.data.status !== 'OPEN') {
        sessionClosed.value = true;
      }
    }
  }
);

const form = reactive({
  studentCode: localStorage.getItem('qr_student_code') || '',
  fullName: localStorage.getItem('qr_full_name') || '',
  faceImage: undefined as string | undefined,
});

const rules = {
  studentCode: [{ required: true, message: 'Vui lòng nhập MSSV', trigger: 'blur' }],
  fullName: [{ required: true, message: 'Vui lòng nhập đầy đủ Họ và tên để đối chiếu danh sách lớp', trigger: 'blur' }],
};

const resultData = ref({
  status: 'PRESENT',
  fullName: '',
  time: '',
  distanceM: null as number | null,
  alreadyCheckedIn: false,
  faceStatus: '' as string | undefined,
});

function faceTagType(status?: string): 'success' | 'info' | 'warning' {
  if (status === 'ENROLLED' || status === 'VERIFIED') return 'success';
  if (status === 'EXEMPT' || status === 'UNAVAILABLE') return 'info';
  return 'warning';
}

function faceTagText(status?: string): string {
  switch (status) {
    case 'ENROLLED': return 'Đã đăng ký mẫu khuôn mặt lần đầu thành công';
    case 'VERIFIED': return 'Khớp khuôn mặt đã đăng ký';
    case 'EXEMPT': return 'Được miễn quét mặt';
    case 'UNAVAILABLE': return 'Nhận diện tạm ngưng (Chờ GV duyệt)';
    default: return 'Chưa nhận diện được mặt (Chờ GV duyệt)';
  }
}

const isLocating = ref(false);
const userCoords = ref<{ lat?: number; lng?: number; accuracyM?: number } | null>(null);
const geoErrorMessage = ref<string>('');

function acquireGps(showFeedback = true): Promise<{ lat?: number; lng?: number; accuracyM?: number }> {
  if (!navigator.geolocation) {
    geoErrorMessage.value = 'Trình duyệt không hỗ trợ Geolocation';
    if (showFeedback) ElMessage.warning(geoErrorMessage.value);
    return Promise.resolve({});
  }
  isLocating.value = true;
  geoErrorMessage.value = '';
  return new Promise((resolve) => {
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const acc = Math.round(pos.coords.accuracy);
        currentAccuracyM.value = acc;
        geoAccuracyWarning.value = acc > 30;
        const res = {
          lat: Number(pos.coords.latitude.toFixed(6)),
          lng: Number(pos.coords.longitude.toFixed(6)),
          accuracyM: acc,
        };
        userCoords.value = res;
        isLocating.value = false;
        if (showFeedback) {
          ElMessage.success(`Đã lấy vị trí GPS thành công (Sai số: ±${acc}m)`);
        }
        resolve(res);
      },
      (err) => {
        isLocating.value = false;
        let msg = 'Không thể lấy toạ độ GPS';
        if (err.code === 1) {
          msg = 'Quyền vị trí bị từ chối. Hãy bấm vào biểu tượng khoá cạnh thanh URL hoặc mở Cài đặt để Cấp quyền vị trí.';
        } else if (err.code === 2) {
          msg = 'Vị trí không khả dụng. Vui lòng bật GPS trên điện thoại và thử lại.';
        } else if (err.code === 3) {
          msg = 'Hết thời gian chờ lấy GPS. Hãy ra gần cửa sổ hoặc bật Wi-Fi để tăng tốc định vị.';
        }
        geoErrorMessage.value = msg;
        if (showFeedback) {
          ElMessage.error(msg);
        }
        resolve({});
      },
      { enableHighAccuracy: true, timeout: 10000, maximumAge: 0 }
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
  try {
    localStorage.setItem('qr_student_code', form.studentCode.trim().toUpperCase());
    localStorage.setItem('qr_full_name', form.fullName.trim());

    let geo = userCoords.value;
    if (!geo?.lat && sessionInfo.value.geoRequired) {
      geo = await acquireGps(false);
    }

    if (sessionInfo.value.geoRequired && !geo?.lat) {
      try {
        await ElMessageBox.confirm(
          'Thiết bị chưa lấy được toạ độ GPS (do GPS tắt hoặc quyền bị chặn). Điểm danh của bạn sẽ được chuyển sang trạng thái CHỜ GIẢNG VIÊN DUYỆT (PENDING). Bạn có muốn gửi ngay không?',
          'Cảnh báo chưa có GPS',
          {
            confirmButtonText: 'Vẫn gửi (Chờ duyệt)',
            cancelButtonText: 'Để tôi bật GPS lại',
            type: 'warning'
          }
        );
      } catch {
        loading.value = false;
        return;
      }
    }

    if (sessionInfo.value.faceEnabled && !form.faceImage) {
      ElMessage.warning('Vui lòng chụp ảnh khuôn mặt trước khi gửi điểm danh');
      loading.value = false;
      return;
    }

    const deviceId = getOrCreateSharedDeviceId();
    const queryTicket = typeof route.query.t === 'string' ? route.query.t : undefined;
    const effectiveTicket = queryTicket || sessionInfo.value.checkInTicket || (sessionInfo.value as any).checkinTicket;

    const res = await attendanceApi.checkIn(token, {
      studentCode: form.studentCode.trim().toUpperCase(),
      fullName: form.fullName.trim(),
      deviceId,
      lat: geo?.lat,
      lng: geo?.lng,
      accuracyM: geo?.accuracyM,
      checkInTicket: effectiveTicket,
      ticket: effectiveTicket,
      faceImage: form.faceImage,
      captureNonce: sessionInfo.value.captureNonce,
    });

    const data = res.data;
    resultData.value = {
      status: data.status,
      fullName: data.fullName,
      time: dayjs(data.checkedInAt).format('HH:mm:ss DD/MM/YYYY'),
      distanceM: data.distanceM ?? null,
      alreadyCheckedIn: Boolean(data.alreadyCheckedIn),
      faceStatus: data.faceStatus,
    };

    if (data.faceStatus === 'ENROLLED') {
      ElMessage.success({
        message: 'Đăng ký khuôn mặt lần đầu thành công! Dữ liệu khuôn mặt đã được lưu trữ vào hệ thống.',
        duration: 5000,
      });
    } else if (data.faceStatus === 'VERIFIED') {
      ElMessage.success('Xác thực khuôn mặt thành công!');
    } else if (data.faceStatus === 'UNAVAILABLE') {
      ElMessage.warning({
        message: 'Hệ thống nhận diện khuôn mặt đang tạm ngưng. Ảnh đã được lưu để giảng viên duyệt thủ công.',
        duration: 5000,
      });
    }

    const sid = sessionInfo.value?.id || sessionInfo.value?.sessionId || (token.includes('.') ? token.split('.')[0] : null);
    if (sid) {
      const stateToSave = (data.locationStatus === 'OUT_OF_RANGE') ? 'OUT_OF_RANGE' :
        (data.status === 'PENDING' || data.locationStatus === 'MISSING' || data.locationStatus === 'INACCURATE') ? 'PENDING' : 'SUCCESS';
      try {
        localStorage.setItem(`qr_att_record_${sid}`, JSON.stringify({
          sessionId: sid,
          studentCode: form.studentCode.trim().toUpperCase(),
          fullName: data.fullName,
          status: data.status,
          time: dayjs(data.checkedInAt).format('HH:mm:ss DD/MM/YYYY'),
          distanceM: data.distanceM ?? null,
          viewState: stateToSave,
          alreadyCheckedIn: true,
          faceStatus: data.faceStatus,
          savedAt: Date.now()
        }));
      } catch (e) {}
    }

    if (data.locationStatus === 'OUT_OF_RANGE') {
      viewState.value = 'OUT_OF_RANGE';
    } else if (data.status === 'PENDING' || data.locationStatus === 'MISSING' || data.locationStatus === 'INACCURATE') {
      viewState.value = 'PENDING';
    } else {
      viewState.value = 'SUCCESS';
    }
  } catch (err: any) {
    ElMessage.error(describeError(err, 'Điểm danh').formatted);
  } finally {
    loading.value = false;
  }
}

function resetToForm() {
  const effectiveSid = sessionInfo.value?.id || sessionInfo.value?.sessionId || (token.includes('.') ? token.split('.')[0] : null);
  if (effectiveSid) {
    localStorage.removeItem(`qr_att_record_${effectiveSid}`);
  }
  form.faceImage = undefined;
  resultData.value.alreadyCheckedIn = false;
  viewState.value = 'FORM';
}

onMounted(async () => {
  const sid = token.includes('.') ? token.split('.')[0] : null;

  try {
    // 1. Luôn tải thông tin buổi từ server trước để có cấu hình chính xác (môn, lớp, faceEnabled, GPS...)
    //    Gửi kèm vé check-in (nếu có trong URL) để tải lại trang sau khi QR đã xoay lượt vẫn vào được.
    const urlTicket = typeof route.query.t === 'string' ? route.query.t : undefined;
    const res = await attendanceApi.getPublicInfo(token, urlTicket);
    sessionInfo.value = res.data;

    // Ghi vé mới vào URL (không tạo history entry) để F5 / tải lại vẫn hợp lệ trong thời hạn vé
    const freshTicket = res.data.checkInTicket || (res.data as any).checkinTicket;
    if (freshTicket && freshTicket !== urlTicket) {
      router.replace({ query: { ...route.query, t: freshTicket } }).catch(() => {});
    }

    const effectiveSid = res.data.id || sid;
    if (effectiveSid) {
      connectSocket(Number(effectiveSid));
    }

    if (res.data.status !== 'OPEN') {
      sessionClosed.value = true;
      return;
    }

    if (res.data.geoRequired) {
      acquireGps(false);
    }

    // 2. Kiểm tra xem trên máy này đã có bản ghi điểm danh trước đó chưa
    if (effectiveSid) {
      try {
        const cachedStr = localStorage.getItem(`qr_att_record_${effectiveSid}`);
        if (cachedStr) {
          const cached = JSON.parse(cachedStr);
          if (cached.studentCode) {
            form.studentCode = cached.studentCode;
          }
          if (cached.fullName) {
            form.fullName = cached.fullName;
          }

          // 3. Đối soát với server thời gian thực: Giảng viên đã xoá bản ghi này chưa?
          if (cached.studentCode) {
            try {
              const recRes = await attendanceApi.getStudentRecord(token, cached.studentCode);
              if (recRes && recRes.data && recRes.data.id) {
                // Bản ghi còn tồn tại trên server -> Hiển thị kết quả thực tế
                const serverRec = recRes.data;
                resultData.value = {
                  status: serverRec.status,
                  fullName: serverRec.fullName,
                  time: dayjs(serverRec.checkedInAt).format('HH:mm:ss DD/MM/YYYY'),
                  distanceM: serverRec.distanceM ?? cached.distanceM ?? null,
                  alreadyCheckedIn: true,
                  faceStatus: serverRec.faceStatus || cached.faceStatus || undefined,
                };
                const stateToSave = (serverRec.status === 'UNEXCUSED' && (serverRec.flags?.includes('OUT_OF_RANGE'))) ? 'OUT_OF_RANGE' :
                  (serverRec.status === 'PENDING') ? 'PENDING' : 'SUCCESS';
                viewState.value = stateToSave;
                return;
              } else {
                // Giảng viên đã xoá bản ghi trên server -> Xoá cache và mở lại form điểm danh!
                localStorage.removeItem(`qr_att_record_${effectiveSid}`);
                resultData.value.alreadyCheckedIn = false;
                form.faceImage = undefined;
                viewState.value = 'FORM';
                ElMessage.info('Lượt điểm danh đã được làm mới, vui lòng điểm danh lại.');
                return;
              }
            } catch {
              // Mạng lỗi tạm thời -> dùng tạm cache nếu trong vòng 8 tiếng
              if (Date.now() - (cached.savedAt || 0) < 8 * 3600 * 1000) {
                resultData.value = {
                  status: cached.status,
                  fullName: cached.fullName,
                  time: cached.time,
                  distanceM: cached.distanceM,
                  alreadyCheckedIn: true,
                  faceStatus: cached.faceStatus || undefined,
                };
                viewState.value = cached.viewState || 'SUCCESS';
                return;
              }
            }
          }
        }
      } catch (e) {}
    }
  } catch (err: any) {
    const errMsg = err?.message || '';
    const errCode = err?.code || '';
    if (errCode === 'SESSION_CLOSED' && (errMsg.includes('hết hạn') || errMsg.includes('xoay vòng'))) {
      // Rotating QR token expired → check if student already checked in via localStorage
      const sid = token.includes('.') ? token.split('.')[0] : null;
      if (sid) {
        try {
          const cachedStr = localStorage.getItem(`qr_att_record_${sid}`);
          if (cachedStr) {
            const cached = JSON.parse(cachedStr);
            if (cached.studentCode && cached.alreadyCheckedIn && Date.now() - (cached.savedAt || 0) < 8 * 3600 * 1000) {
              // Restore student info
              if (cached.studentCode) form.studentCode = cached.studentCode;
              if (cached.fullName) form.fullName = cached.fullName;

              // Try to verify with server using the session ID directly
              try {
                const recRes = await attendanceApi.getStudentRecord(token, cached.studentCode);
                if (recRes && recRes.data && recRes.data.id) {
                  const serverRec = recRes.data;
                  resultData.value = {
                    status: serverRec.status,
                    fullName: serverRec.fullName,
                    time: dayjs(serverRec.checkedInAt).format('HH:mm:ss DD/MM/YYYY'),
                    distanceM: serverRec.distanceM ?? cached.distanceM ?? null,
                    alreadyCheckedIn: true,
                    faceStatus: serverRec.faceStatus || cached.faceStatus || undefined,
                  };
                  const stateToSave = (serverRec.status === 'UNEXCUSED' && (serverRec.flags?.includes('OUT_OF_RANGE'))) ? 'OUT_OF_RANGE' :
                    (serverRec.status === 'PENDING') ? 'PENDING' : 'SUCCESS';
                  viewState.value = stateToSave;
                  return;
                }
              } catch {
                // Server check failed → use cached data
              }

              // Fallback to cached data
              resultData.value = {
                status: cached.status,
                fullName: cached.fullName,
                time: cached.time,
                distanceM: cached.distanceM,
                alreadyCheckedIn: true,
                faceStatus: cached.faceStatus || undefined,
              };
              viewState.value = cached.viewState || 'SUCCESS';
              return;
            }
          }
        } catch (e) {}
      }
      qrTokenExpired.value = true;
    } else {
      sessionClosed.value = true;
    }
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

  .geo-control-box {
    background: var(--c-surface-2, #f8fafc);
    border: 1px solid var(--c-border, #e2e8f0);
    border-radius: var(--r-md, 8px);
    padding: 12px 14px;
    margin: 14px 0 20px;
    transition: all 0.2s ease;

    &.geo-ok {
      background: #f0fdf4;
      border-color: #86efac;
    }

    &.geo-warn {
      background: #fef2f2;
      border-color: #fca5a5;
    }

    .geo-status-row {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 12px;
      flex-wrap: wrap;
    }

    .geo-status-info {
      display: flex;
      align-items: flex-start;
      gap: 10px;
      flex: 1;
      min-width: 200px;
    }

    .geo-icon {
      font-size: 22px;
      margin-top: 2px;
      color: var(--c-primary);

      &.icon-ok { color: #16a34a; }
      &.icon-err { color: #dc2626; }
    }

    .geo-status-texts {
      display: flex;
      flex-direction: column;
      gap: 2px;
    }

    .geo-title {
      font-size: 13.5px;
      font-weight: 600;
      color: var(--c-text);
    }

    .geo-desc {
      font-size: 11.5px;
      color: var(--c-text-2, #64748b);
      line-height: 1.35;
    }

    .text-danger-sub {
      color: #dc2626;
      font-weight: 500;
    }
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
