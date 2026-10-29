<template>
  <div class="qr-card">
    <div class="qr-card__header">
      <span class="qr-card__title">Mã QR tham gia</span>
      <span v-if="status" class="status-pill" :class="`status-pill--${statusColor}`">
        <span class="status-pill__dot"></span>
        {{ statusLabel }}
      </span>
    </div>

    <div class="qr-card__code-container">
      <canvas ref="canvasRef" class="qr-card__canvas"></canvas>
      <div v-if="isClosed" class="qr-card__closed-overlay">
        <span>Đã đóng</span>
      </div>
    </div>

    <div v-if="joinCode" class="qr-card__join-code">
      <span class="qr-card__code-number tabular-nums">{{ joinCode }}</span>
      <span class="qr-card__code-hint">Chưa dùng nhập</span>
    </div>

    <div class="qr-card__actions">
      <el-button plain size="small" @click="copyJoinUrl">
        <el-icon><CopyDocument /></el-icon>
        Sao chép link
      </el-button>
      <el-button v-if="showPresent" type="primary" size="small" @click="$emit('present')">
        <el-icon><FullScreen /></el-icon>
        Chiếu màn hình
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, watch, computed } from 'vue';
import QRCode from 'qrcode';
import { ElMessage } from 'element-plus';
import { copyToClipboard } from '@/utils/clipboard';

const props = defineProps<{
  joinUrl: string;
  joinCode?: string;
  status?: string;
  showPresent?: boolean;
}>();

defineEmits(['present']);

const canvasRef = ref<HTMLCanvasElement | null>(null);

const isClosed = computed(() => {
  return props.status && !['OPEN', 'RUNNING', 'PUBLISHED'].includes(props.status);
});

const statusColor = computed(() => {
  switch (props.status) {
    case 'OPEN':
    case 'RUNNING':
      return 'success';
    case 'REVIEW':
    case 'GRADING':
      return 'warning';
    case 'FINALIZED':
      return 'info';
    default:
      return 'info';
  }
});

const statusLabel = computed(() => {
  switch (props.status) {
    case 'OPEN':
      return 'Đang mở';
    case 'REVIEW':
      return 'Rà soát';
    case 'FINALIZED':
      return 'Đã chốt';
    case 'RUNNING':
      return 'Đang thi';
    case 'DRAFT':
      return 'Bản nháp';
    default:
      return props.status || '';
  }
});

function renderQr() {
  if (!canvasRef.value || !props.joinUrl) return;
  QRCode.toCanvas(canvasRef.value, props.joinUrl, {
    width: 220,
    margin: 2,
    color: {
      dark: '#000000',
      light: '#ffffff',
    },
  });
}

async function copyJoinUrl() {
  if (!props.joinUrl) return;
  const ok = await copyToClipboard(props.joinUrl);
  if (ok) {
    ElMessage.success('Đã sao chép liên kết vào bộ nhớ tạm');
  } else {
    ElMessage.info(props.joinUrl);
  }
}

onMounted(() => {
  renderQr();
});

watch(() => props.joinUrl, () => {
  renderQr();
});
</script>

<style scoped lang="scss">
.qr-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-xl);
  box-shadow: var(--sh-card);
  padding: 20px;
  display: flex;
  flex-direction: column;
  align-items: center;

  &__header {
    width: 100%;
    display: flex;
    justify-content: space-between;
    align-items: center;
    margin-bottom: 12px;
  }

  &__title {
    font-weight: 600;
    color: var(--c-text);
    font-size: 14px;
  }

  &__code-container {
    position: relative;
    padding: 10px;
    background: #ffffff;
    border-radius: var(--r-md);
    box-shadow: 0 1px 4px rgba(0,0,0,0.06);
  }

  &__canvas {
    display: block;
    max-width: 100%;
    height: auto;
  }

  &__closed-overlay {
    position: absolute;
    inset: 0;
    background: rgba(255, 255, 255, 0.85);
    display: flex;
    align-items: center;
    justify-content: center;
    font-weight: 600;
    font-size: 16px;
    color: var(--c-danger);
    border-radius: var(--r-md);
  }

  &__join-code {
    display: flex;
    flex-direction: column;
    align-items: center;
    margin: 14px 0 10px;
  }

  &__code-number {
    font-family: var(--font-mono);
    font-size: 26px;
    font-weight: 700;
    letter-spacing: 0.25em;
    color: var(--c-text);
  }

  &__code-hint {
    font-size: 11px;
    color: var(--c-text-3);
  }

  &__actions {
    display: flex;
    gap: 8px;
    margin-top: 6px;
  }
}
</style>
