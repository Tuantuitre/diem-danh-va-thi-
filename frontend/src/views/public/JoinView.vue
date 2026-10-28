<template>
  <div class="join-view-layout">
    <header class="public-header">
      <div class="public-header__logo">★</div>
      <div class="public-header__title">QR Attend &amp; Exam — Nhập mã 6 số tham gia</div>
    </header>

    <main class="join-container">
      <DeviceGate :require-geo="false" :require-camera="false" />

      <!-- Bước 1: Nhập mã 6 chữ số -->
      <section v-if="!resolvedRoom" class="join-card">
        <div class="card-badge">MÃ PHÒNG 6 SỐ</div>
        <h1 class="card-title">Tham gia Điểm danh hoặc Bài thi</h1>
        <p class="card-sub">
          Nhập mã gồm 6 chữ số đang hiển thị trên màn chiếu của giảng viên (ví dụ: <strong>482 915</strong>).
        </p>

        <el-form @submit.prevent="handleResolveCode" class="code-form">
          <el-input
            v-model="codeInput"
            maxlength="7"
            placeholder="Nhập mã 6 số (VD: 482915)"
            size="large"
            class="digit-input"
            clearable
            @input="sanitizeDigits"
          />

          <div v-if="errorMsg" class="error-box">
            {{ errorMsg }}
          </div>

          <el-button
            type="primary"
            size="large"
            class="resolve-btn"
            :loading="loading"
            :disabled="cleanCode.length !== 6"
            @click="handleResolveCode"
          >
            KIỂM TRA MÃ PHÒNG
          </el-button>
        </el-form>
      </section>

      <!-- Bước 2: Xác nhận Môn - Lớp - Phòng học trước khi vào (R2.8 chống nhập nhầm phòng) -->
      <section v-else class="join-card confirm-card">
        <div class="card-badge" :class="resolvedRoom.kind === 'EXAM' ? 'badge-exam' : 'badge-attend'">
          {{ resolvedRoom.kind === 'EXAM' ? 'PHÒNG THI TRỰC TUYẾN' : 'BUỔI ĐIỂM DANH' }}
        </div>
        <h2 class="card-title">{{ resolvedRoom.title }}</h2>

        <RoomBadge
          :subject-name="resolvedRoom.subjectName"
          :class-name="resolvedRoom.className"
          :room-label="resolvedRoom.roomLabel"
        />

        <div class="confirm-details">
          <div class="detail-row">
            <span>Môn học:</span>
            <strong>{{ resolvedRoom.subjectName }}</strong>
          </div>
          <div class="detail-row">
            <span>Lớp học phần:</span>
            <strong>{{ resolvedRoom.className }}</strong>
          </div>
          <div class="detail-row" v-if="resolvedRoom.roomLabel">
            <span>Phòng học:</span>
            <strong>{{ resolvedRoom.roomLabel }}</strong>
          </div>
          <div class="detail-row">
            <span>Mã vừa nhập:</span>
            <strong>{{ cleanCode }}</strong>
          </div>
        </div>

        <div class="confirm-actions">
          <el-button size="large" @click="resolvedRoom = null">
            Nhập lại mã khác
          </el-button>
          <el-button type="primary" size="large" class="enter-room-btn" @click="confirmAndEnter">
            Đúng lớp của tôi — Vào ngay
          </el-button>
        </div>
      </section>
    </main>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { publicJoinApi, type ResolveJoinResponse } from '@/api/face';
import DeviceGate from '@/components/ui/DeviceGate.vue';
import RoomBadge from '@/components/ui/RoomBadge.vue';

const route = useRoute();
const router = useRouter();

const codeInput = ref('');
const loading = ref(false);
const errorMsg = ref<string | null>(null);
const resolvedRoom = ref<ResolveJoinResponse | null>(null);

const cleanCode = computed(() => codeInput.value.replace(/\D/g, '').slice(0, 6));

function sanitizeDigits() {
  errorMsg.value = null;
  codeInput.value = codeInput.value.replace(/[^\d\s]/g, '');
}

async function handleResolveCode() {
  if (cleanCode.value.length !== 6) {
    errorMsg.value = 'Vui lòng nhập đủ 6 chữ số.';
    return;
  }
  loading.value = true;
  errorMsg.value = null;
  try {
    const res = await publicJoinApi.resolveCode(cleanCode.value);
    resolvedRoom.value = res.data;
  } catch (err: any) {
    errorMsg.value = err?.message || 'Mã 6 số không tồn tại hoặc buổi đã đóng.';
  } finally {
    loading.value = false;
  }
}

function confirmAndEnter() {
  if (!resolvedRoom.value) return;
  const target = resolvedRoom.value.targetUrl;
  if (target.startsWith('http://') || target.startsWith('https://')) {
    try {
      const u = new URL(target);
      router.push(u.pathname + u.search);
      return;
    } catch {
      window.location.href = target;
      return;
    }
  }
  router.push(target);
}

onMounted(() => {
  const paramCode = (route.params.code as string) || (route.query.code as string) || '';
  if (paramCode) {
    codeInput.value = paramCode.replace(/\D/g, '').slice(0, 6);
    if (cleanCode.value.length === 6) {
      handleResolveCode();
    }
  }
});
</script>

<style scoped lang="scss">
.join-view-layout {
  min-height: 100vh;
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

.join-container {
  width: 100%;
  max-width: 480px;
  padding: 24px 16px;
}

.join-card {
  background: #ffffff;
  border-radius: 16px;
  border: 1px solid #e2e8f0;
  box-shadow: 0 4px 16px rgba(15, 23, 42, 0.06);
  padding: 24px 20px;

  .card-badge {
    display: inline-block;
    padding: 3px 10px;
    border-radius: 999px;
    font-size: 11.5px;
    font-weight: 700;
    background: #e0f2fe;
    color: #0369a1;
    margin-bottom: 8px;

    &.badge-exam {
      background: #fef3c7;
      color: #b45309;
    }

    &.badge-attend {
      background: #dcfce7;
      color: #15803d;
    }
  }

  .card-title {
    font-size: 20px;
    font-weight: 700;
    color: #0f172a;
    margin: 0 0 8px;
  }

  .card-sub {
    font-size: 13.5px;
    color: #475569;
    line-height: 1.5;
    margin-bottom: 18px;
  }
}

.digit-input :deep(.el-input__inner) {
  text-align: center;
  font-size: 24px;
  font-weight: 800;
  letter-spacing: 6px;
  height: 54px;
}

.error-box {
  margin-top: 12px;
  background: #fef2f2;
  border: 1px solid #fecaca;
  color: #b91c1c;
  padding: 10px 12px;
  border-radius: 8px;
  font-size: 13px;
}

.resolve-btn {
  width: 100%;
  height: 50px;
  margin-top: 16px;
  font-weight: 700;
  font-size: 15px;
}

.confirm-details {
  background: #f8fafc;
  border-radius: 12px;
  padding: 14px;
  margin: 14px 0 20px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 13.5px;

  .detail-row {
    display: flex;
    justify-content: space-between;
    color: #475569;

    strong {
      color: #0f172a;
    }
  }
}

.confirm-actions {
  display: flex;
  gap: 10px;

  .enter-room-btn {
    flex: 1;
    font-weight: 700;
  }
}
</style>
