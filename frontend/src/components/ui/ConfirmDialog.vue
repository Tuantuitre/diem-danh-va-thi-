<template>
  <el-dialog
    v-model="visible"
    :title="title"
    :width="width || '460px'"
    :close-on-click-modal="false"
    :before-close="handleCancel"
    class="confirm-dialog"
  >
    <div class="confirm-dialog__body">
      <div class="confirm-dialog__icon" :class="`confirm-dialog__icon--${variant}`">
        <el-icon v-if="variant === 'default'"><QuestionFilled /></el-icon>
        <el-icon v-else><WarningFilled /></el-icon>
      </div>
      <div class="confirm-dialog__content">
        <p class="confirm-dialog__message">{{ message }}</p>
        <p v-if="subMessage" class="confirm-dialog__submessage">{{ subMessage }}</p>
      </div>
    </div>

    <!-- Mandatory Reason Input for audit variant -->
    <div v-if="variant === 'audit'" class="confirm-dialog__audit">
      <label class="confirm-dialog__audit-label">
        Lý do thao tác <span class="required">*</span>
      </label>
      <el-input
        v-model="reason"
        type="textarea"
        :rows="3"
        placeholder="Nhập lý do bắt buộc (tối thiểu 5 ký tự)..."
      />
      <span v-if="reasonError" class="confirm-dialog__error">{{ reasonError }}</span>
    </div>

    <template #footer>
      <div class="confirm-dialog__footer">
        <el-button @click="handleCancel">{{ cancelText || 'Huỷ bỏ' }}</el-button>
        <el-button
          :type="variant === 'default' ? 'primary' : 'danger'"
          :loading="loading"
          @click="handleConfirm"
        >
          {{ confirmText || 'Xác nhận' }}
        </el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue';

const props = withDefaults(
  defineProps<{
    modelValue: boolean;
    title?: string;
    message: string;
    subMessage?: string;
    variant?: 'default' | 'danger' | 'audit';
    confirmText?: string;
    cancelText?: string;
    width?: string;
    loading?: boolean;
  }>(),
  {
    variant: 'default',
    title: 'Xác nhận thao tác',
    confirmText: 'Xác nhận',
    cancelText: 'Huỷ bỏ',
    loading: false,
  }
);

const emit = defineEmits(['update:modelValue', 'confirm', 'cancel']);

const visible = ref(props.modelValue);
const reason = ref('');
const reasonError = ref('');

watch(
  () => props.modelValue,
  (val) => {
    visible.value = val;
    if (val) {
      reason.value = '';
      reasonError.value = '';
    }
  }
);

function handleCancel() {
  emit('update:modelValue', false);
  emit('cancel');
}

function handleConfirm() {
  if (props.variant === 'audit') {
    if (!reason.value || reason.value.trim().length < 5) {
      reasonError.value = 'Vui lòng nhập lý do tối thiểu 5 ký tự';
      return;
    }
  }
  emit('confirm', reason.value.trim());
}
</script>

<style scoped lang="scss">
.confirm-dialog {
  &__body {
    display: flex;
    gap: 16px;
    align-items: flex-start;
  }

  &__icon {
    width: 44px;
    height: 44px;
    border-radius: 50%;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 24px;
    flex-shrink: 0;

    &--default {
      background-color: var(--c-info-soft);
      color: var(--c-info);
    }

    &--danger, &--audit {
      background-color: var(--c-danger-soft);
      color: var(--c-danger);
    }
  }

  &__content {
    flex: 1;
  }

  &__message {
    font-size: 14px;
    font-weight: 500;
    color: var(--c-text);
    margin: 0;
    line-height: 1.5;
  }

  &__submessage {
    font-size: 13px;
    color: var(--c-text-2);
    margin: 6px 0 0;
  }

  &__audit {
    margin-top: 16px;
  }

  &__audit-label {
    display: block;
    font-size: 13px;
    font-weight: 500;
    color: var(--c-text);
    margin-bottom: 6px;

    .required {
      color: var(--c-danger);
    }
  }

  &__error {
    display: block;
    font-size: 12px;
    color: var(--c-danger);
    margin-top: 4px;
  }

  &__footer {
    display: flex;
    justify-content: flex-end;
    gap: 10px;
  }
}
</style>
