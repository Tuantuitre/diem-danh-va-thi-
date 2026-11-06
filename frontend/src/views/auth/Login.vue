<template>
  <div class="login-wrapper">
    <div class="login-card">
      <div class="login-card__brand">
        <div class="login-card__logo">★</div>
        <h1 class="login-card__title">QR Attend & Exam</h1>
        <p class="login-card__subtitle">Hệ thống Điểm danh QR & Thi trực tuyến LAN</p>
      </div>

      <!-- Temporary Lock Banner -->
      <div v-if="lockRemainingSeconds > 0" class="login-card__lock-banner">
        <el-icon><WarningFilled /></el-icon>
        <div class="lock-banner-text">
          Tài khoản bị tạm khoá do nhập sai nhiều lần. Thử lại sau:
          <span class="lock-countdown tabular-nums">{{ formattedCountdown }}</span>
        </div>
      </div>

      <!-- Permanent Admin Lock Banner -->
      <div v-if="isPermanentlyLocked" class="login-card__perm-lock-banner">
        <el-icon><CircleCloseFilled /></el-icon>
        <span>Tài khoản đã bị quản trị viên khoá. Vui lòng liên hệ quản trị viên.</span>
      </div>

      <!-- Login Form -->
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        @keyup.enter="handleLogin"
      >
        <el-form-item label="Tên đăng nhập" prop="username">
          <el-input
            v-model="form.username"
            placeholder="Nhập username (admin / gv01...)"
            :disabled="loading || lockRemainingSeconds > 0"
            size="large"
            clearable
          >
            <template #prefix>
              <el-icon><User /></el-icon>
            </template>
          </el-input>
        </el-form-item>

        <el-form-item label="Mật khẩu" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="Nhập mật khẩu"
            show-password
            :disabled="loading || lockRemainingSeconds > 0"
            size="large"
          >
            <template #prefix>
              <el-icon><Lock /></el-icon>
            </template>
          </el-input>
        </el-form-item>

        <div class="login-card__submit">
          <el-button
            type="primary"
            size="large"
            class="submit-btn"
            :loading="loading"
            :disabled="lockRemainingSeconds > 0"
            @click="handleLogin"
          >
            Đăng nhập
          </el-button>
        </div>
      </el-form>

      <div class="login-card__footer">
        <span>Sinh viên tham gia điểm danh / thi qua mã QR của giảng viên</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onUnmounted } from 'vue';
import { useRouter, useRoute } from 'vue-router';
import type { FormInstance, FormRules } from 'element-plus';
import { ElMessage } from 'element-plus';
import { api } from '@/api/client';

const router = useRouter();
const route = useRoute();

const formRef = ref<FormInstance>();
const loading = ref(false);
const lockRemainingSeconds = ref(0);
const isPermanentlyLocked = ref(false);
let timer: number | null = null;

const form = reactive({
  username: '',
  password: '',
});

const rules: FormRules = {
  username: [{ required: true, message: 'Vui lòng nhập tên đăng nhập', trigger: 'blur' }],
  password: [{ required: true, message: 'Vui lòng nhập mật khẩu', trigger: 'blur' }],
};

const formattedCountdown = computed(() => {
  const m = Math.floor(lockRemainingSeconds.value / 60);
  const s = lockRemainingSeconds.value % 60;
  return `${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}`;
});

function startCountdown(seconds: number) {
  lockRemainingSeconds.value = seconds;
  if (timer) clearInterval(timer);
  timer = window.setInterval(() => {
    if (lockRemainingSeconds.value > 0) {
      lockRemainingSeconds.value--;
    } else {
      if (timer) clearInterval(timer);
      timer = null;
    }
  }, 1000);
}

onUnmounted(() => {
  if (timer) clearInterval(timer);
});

async function handleLogin() {
  if (!formRef.value) return;
  const valid = await formRef.value.validate().catch(() => false);
  if (!valid) return;

  loading.value = true;
  isPermanentlyLocked.value = false;

  try {
    const res = await api.post('/auth/login', {
      username: form.username.trim(),
      password: form.password,
    });

    const { token, user, mustChangePassword } = res.data;
    localStorage.setItem('token', token);
    localStorage.setItem('user', JSON.stringify({ ...user, mustChangePassword }));
    sessionStorage.setItem('token', token);
    sessionStorage.setItem('user', JSON.stringify({ ...user, mustChangePassword }));

    ElMessage.success('Đăng nhập thành công');

    if (mustChangePassword) {
      router.push('/change-password');
      return;
    }

    const defaultPath = user.role === 'ADMIN' ? '/admin/users' : user.role === 'MANAGER' ? '/manager' : '/';
    const redirect = (route.query.redirect as string) || defaultPath;
    router.push(redirect);
  } catch (err: any) {
    if (err.code === 'ACCOUNT_TEMP_LOCKED') {
      const retrySec = err.extra?.retryAfterSeconds || 60;
      startCountdown(retrySec);
      ElMessage.error(`Tài khoản tạm bị khoá. Vui lòng thử lại sau ${retrySec} giây.`);
    } else if (err.code === 'ACCOUNT_LOCKED') {
      isPermanentlyLocked.value = true;
      ElMessage.error('Tài khoản đã bị khoá bởi quản trị viên.');
    } else {
      ElMessage.error(err.message || 'Tên đăng nhập hoặc mật khẩu không chính xác');
    }
  } finally {
    loading.value = false;
  }
}
</script>

<style scoped lang="scss">
.login-wrapper {
  min-height: 100vh;
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--g-hero);
  padding: 20px;
}

.login-card {
  width: 100%;
  max-width: 420px;
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-dialog);
  padding: 36px 32px;

  &__brand {
    text-align: center;
    margin-bottom: 24px;
  }

  &__logo {
    width: 48px;
    height: 48px;
    margin: 0 auto 12px;
    border-radius: var(--r-md);
    background: var(--g-hero);
    color: #ffffff;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 24px;
    font-weight: 700;
  }

  &__title {
    font-size: 22px;
    font-weight: 700;
    color: var(--c-text);
    margin: 0;
  }

  &__subtitle {
    font-size: 13px;
    color: var(--c-text-2);
    margin-top: 4px;
  }

  &__lock-banner {
    display: flex;
    align-items: center;
    gap: 10px;
    background-color: var(--c-orange-soft);
    border: 1px solid var(--c-orange);
    color: #b84f0b;
    padding: 10px 14px;
    border-radius: var(--r-sm);
    font-size: 13px;
    margin-bottom: 20px;

    .lock-countdown {
      font-weight: 700;
      margin-left: 4px;
      color: var(--c-danger);
    }
  }

  &__perm-lock-banner {
    display: flex;
    align-items: center;
    gap: 10px;
    background-color: var(--c-danger-soft);
    border: 1px solid var(--c-danger);
    color: var(--c-danger);
    padding: 10px 14px;
    border-radius: var(--r-sm);
    font-size: 13px;
    margin-bottom: 20px;
  }

  &__submit {
    margin-top: 10px;

    .submit-btn {
      width: 100%;
      height: 46px;
      font-size: 15px;
      font-weight: 600;
      border-radius: var(--r-sm);
    }
  }

  &__footer {
    text-align: center;
    font-size: 12px;
    color: var(--c-text-3);
    margin-top: 24px;
    padding-top: 16px;
    border-top: 1px solid var(--c-divider);
  }
}
</style>
