<template>
  <div class="face-capture-box">
    <div class="face-header">
      <div class="face-title">
        <span>📷 Xác thực khuôn mặt tại lớp</span>
        <el-tag size="small" :type="capturedDataUrl ? 'success' : 'warning'">
          {{ capturedDataUrl ? 'Đã chụp ảnh' : 'Bắt buộc chụp trực tiếp' }}
        </el-tag>
      </div>
      <p class="face-privacy-note">
        Ảnh chỉ dùng để đối chiếu danh tính điểm danh/thi trong học phần này và tự động xoá khi kết thúc học kỳ.
      </p>
    </div>

    <!-- Khung xem trước ảnh đã chụp -->
    <div v-if="capturedDataUrl" class="preview-wrap">
      <img :src="capturedDataUrl" alt="Ảnh khuôn mặt vừa chụp" class="captured-img" />
      <div class="preview-actions">
        <el-button size="small" @click="retakePhoto">Chụp lại</el-button>
      </div>
    </div>

    <!-- Khung camera trực tiếp -->
    <div v-else class="camera-stage">
      <div v-show="isCameraOpen" class="video-container">
        <video ref="videoRef" autoplay playsinline muted class="camera-video"></video>
        <div class="oval-guide"></div>
      </div>

      <div v-if="cameraError" class="camera-error">
        {{ cameraError }}
      </div>

      <input
        ref="fileInputRef"
        type="file"
        accept="image/*"
        capture="user"
        style="display: none"
        @change="handleFileChange"
      />

      <div class="camera-controls">
        <template v-if="!isCameraOpen">
          <el-button
            type="primary"
            plain
            @click="openFrontCamera"
          >
            Bật Camera trực tiếp
          </el-button>
          <el-button
            type="warning"
            plain
            @click="triggerFileInput"
          >
            📷 Chụp bằng máy ảnh / Chọn ảnh
          </el-button>
        </template>
        <el-button
          v-else
          type="success"
          @click="takeSnapshot"
        >
          Chụp khuôn mặt ngay
        </el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, watch, nextTick } from 'vue';
import { useFaceCapture } from '@/composables/useFaceCapture';

const props = defineProps<{
  modelValue?: string;
}>();

const emit = defineEmits<{
  (e: 'update:modelValue', value: string | undefined): void;
}>();

const videoRef = ref<HTMLVideoElement | null>(null);
const fileInputRef = ref<HTMLInputElement | null>(null);
const {
  isCameraOpen,
  cameraError,
  capturedDataUrl,
  startCamera,
  captureFrame,
  processImageFile,
  clearCapture,
} = useFaceCapture();

watch(
  () => props.modelValue,
  (val) => {
    if (!val && capturedDataUrl.value) {
      clearCapture();
    }
  }
);

async function openFrontCamera() {
  await nextTick();
  await startCamera(videoRef.value);
}

function triggerFileInput() {
  if (fileInputRef.value) {
    fileInputRef.value.value = '';
    fileInputRef.value.click();
  }
}

async function handleFileChange(event: Event) {
  const target = event.target as HTMLInputElement;
  const file = target?.files?.[0];
  if (!file) return;
  const dataUrl = await processImageFile(file);
  if (dataUrl) {
    emit('update:modelValue', dataUrl);
  }
}

function takeSnapshot() {
  const dataUrl = captureFrame(videoRef.value);
  if (dataUrl) {
    emit('update:modelValue', dataUrl);
  }
}

async function retakePhoto() {
  clearCapture();
  emit('update:modelValue', undefined);
  await nextTick();
  await openFrontCamera();
}
</script>

<style scoped lang="scss">
.face-capture-box {
  border: 1px solid #cbd5e1;
  background: #f8fafc;
  border-radius: 12px;
  padding: 14px;
  margin: 12px 0;
}

.face-header {
  margin-bottom: 10px;

  .face-title {
    display: flex;
    align-items: center;
    justify-content: space-between;
    font-weight: 700;
    font-size: 14px;
    color: #0f172a;
  }

  .face-privacy-note {
    margin: 4px 0 0;
    font-size: 12px;
    color: #475569;
    line-height: 1.4;
  }
}

.preview-wrap {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;

  .captured-img {
    width: 180px;
    height: 180px;
    object-fit: cover;
    border-radius: 12px;
    border: 2px solid #10b981;
  }
}

.camera-stage {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;

  .video-container {
    position: relative;
    width: 220px;
    height: 220px;
    border-radius: 14px;
    overflow: hidden;
    background: #0f172a;

    .camera-video {
      width: 100%;
      height: 100%;
      object-fit: cover;
      transform: scaleX(-1);
    }

    .oval-guide {
      position: absolute;
      inset: 18px 32px;
      border: 2px dashed rgba(255, 255, 255, 0.85);
      border-radius: 50%;
      pointer-events: none;
    }
  }

  .camera-error {
    font-size: 12px;
    color: #b91c1c;
    background: #fef2f2;
    border: 1px solid #fecaca;
    padding: 8px 10px;
    border-radius: 8px;
    width: 100%;
  }
}
</style>
