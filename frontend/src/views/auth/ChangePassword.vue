<template>
  <div class="change-pwd-wrapper">
    <div class="change-pwd-card">
      <div class="change-pwd-card__header">
        <div class="logo-box">★</div>
        <h2>Đổi mật khẩu bắt buộc</h2>
        <p class="subtitle">
          Tài khoản của bạn cần đổi mật khẩu trước khi tiếp tục sử dụng hệ thống.
        </p>
      </div>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        @keyup.enter="handleChangePassword"
      >
        <el-form-item label="Mật khẩu hiện tại" prop="oldPassword">
          <el-input
            v-model="form.oldPassword"
            type="password"
            placeholder="Nhập mật khẩu hiện tại"
            show-password
            size="large"
          />
        </el-form-item>

        <el-form-item label="Mật khẩu mới" prop="newPassword">
          <el-input
            v-model="form.newPassword"
            type="password"
            placeholder="Nhập mật khẩu mới (tối thiểu 6 ký tự)"
            show-password
            size="large"
          />
        </el-form-item>

        <el-form-item label="Xác nhận mật khẩu mới" prop="confirmPassword">
          <el-input
            v-model="form.confirmPassword"
            type="password"
            placeholder="Nhập lại mật khẩu mới"
            show-password
            size="large"
          />
        </el-form-item>

        <div class="change-pwd-card__actions">
          <el-button
            size="large"
            class="cancel-btn"
            :disabled="loading"
            @click="handleCancel"
          >
            Hủy
          </el-button>
          <el-button
            type="primary"
            size="large"
            class="submit-btn"
            :loading="loading"
            @click="handleChangePassword"
          >
            Lưu mật khẩu mới & Tiếp tục
          </el-button>
        </div>
        <p v-if="mustChange" class="cancel-hint">
          Tài khoản bắt buộc đổi mật khẩu: bấm "Hủy" sẽ đăng xuất và quay về trang đăng nhập.
        </p>
      </el-form>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive } from 'vue';
import { useRouter } from 'vue-router';
import type { FormInstance, FormRules } from 'element-plus';
import { ElMessage } from 'element-plus';
import { api } from '@/api/client';

const router = useRouter();
const formRef = ref<FormInstance>();

function readUser(): any | null {
  const userStr = sessionStorage.getItem('user');
  return userStr ? JSON.parse(userStr) : null;
}

// Tài khoản đang bị bắt buộc đổi mật khẩu (lần đầu / sau khi admin reset)
const mustChange = ref<boolean>(!!readUser()?.mustChangePassword);

function homeOf(role?: string) {
  if (role === 'ADMIN') return '/admin/users';
  if (role === 'MANAGER') return '/manager';
  return '/';
}

function handleCancel() {
  if (mustChange.value) {
    // Bắt buộc đổi mật khẩu nhưng người dùng từ chối -> đăng xuất, không cho vào hệ thống
    sessionStorage.clear();
    router.replace('/login');
    return;
  }
  // Đổi mật khẩu tự nguyện: quay lại trang trước, nếu không có thì về trang chủ theo vai trò
  if (window.history.length > 1) {
    router.back();
  } else {
    router.replace(homeOf(readUser()?.role));
  }
}
const loading = ref(false);

const form = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: '',
});

const validateConfirm = (_rule: any, value: string, callback: any) => {
  if (value !== form.newPassword) {
    callback(new Error('Mật khẩu xác nhận không khớp'));
  } else {
    callback();
  }
};

const rules: FormRules = {
  oldPassword: [{ required: true, message: 'Vui lòng nhập mật khẩu cũ', trigger: 'blur' }],
  newPassword: [
    { required: true, message: 'Vui lòng nhập mật khẩu mới', trigger: 'blur' },
    { min: 6, message: 'Mật khẩu mới phải có ít nhất 6 ký tự', trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: 'Vui lòng xác nhận mật khẩu mới', trigger: 'blur' },
    { validator: validateConfirm, trigger: 'blur' },
  ],
};

async function handleChangePassword() {
  if (!formRef.value) return;
  const valid = await formRef.value.validate().catch(() => false);
  if (!valid) return;

  loading.value = true;
  try {
    await api.post('/auth/change-password', {
      oldPassword: form.oldPassword,
      newPassword: form.newPassword,
    });

    ElMessage.success('Đổi mật khẩu thành công!');

    const userStr = sessionStorage.getItem('user');
    if (userStr) {
      const user = JSON.parse(userStr);
      user.mustChangePassword = false;
      sessionStorage.setItem('user', JSON.stringify(user));
      router.push(user.role === 'ADMIN' ? '/admin/users' : '/');
    } else {
      router.push('/login');
    }
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể đổi mật khẩu, vui lòng thử lại');
  } finally {
    loading.value = false;
  }
}
</script>

<style scoped lang="scss">
.change-pwd-wrapper {
  min-height: 100vh;
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--g-hero);
  padding: 20px;
}

.change-pwd-card {
  width: 100%;
  max-width: 440px;
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-dialog);
  padding: 36px 32px;

  &__header {
    text-align: center;
    margin-bottom: 24px;

    .logo-box {
      width: 44px;
      height: 44px;
      margin: 0 auto 12px;
      border-radius: var(--r-md);
      background: var(--g-hero);
      color: #ffffff;
      display: flex;
      align-items: center;
      justify-content: center;
      font-size: 22px;
      font-weight: 700;
    }

    h2 {
      font-size: 20px;
      font-weight: 700;
      color: var(--c-text);
      margin: 0;
    }

    .subtitle {
      font-size: 13px;
      color: var(--c-text-2);
      margin-top: 6px;
    }
  }

  &__actions {
    margin-top: 14px;
    display: flex;
    gap: 12px;

    .cancel-btn {
      height: 46px;
      min-width: 90px;
      font-size: 15px;
    }

    .submit-btn {
      flex: 1;
      height: 46px;
      font-size: 15px;
      font-weight: 600;
      margin-left: 0;
    }
  }

  .cancel-hint {
    margin: 10px 0 0;
    font-size: 12px;
    color: var(--c-text-3);
    text-align: center;
  }
}
</style>
