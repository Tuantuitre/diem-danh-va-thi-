<template>
  <!-- Variant A: Gradient (Fiori) -->
  <div
    v-if="variant === 'gradient'"
    class="stat-card stat-card--gradient"
    :style="{ background: gradientBg }"
    @click="$emit('click')"
  >
    <div class="stat-card__gradient-left">
      <span class="stat-card__label">{{ label }}</span>
      <span v-if="subLabel" class="stat-card__sublabel">{{ subLabel }}</span>
    </div>
    <div class="stat-card__gradient-right">
      <span class="stat-card__num tabular-nums">{{ formattedValue }}</span>
      <span v-if="unit" class="stat-card__unit">{{ unit }}</span>
    </div>
  </div>

  <!-- Variant B: Icon (Star Admin) -->
  <div
    v-else-if="variant === 'icon'"
    class="stat-card stat-card--icon"
    @click="$emit('click')"
  >
    <div class="stat-card__icon-box" :style="{ backgroundColor: iconBg || 'var(--c-primary)' }">
      <component :is="icon" v-if="icon" class="stat-card__icon" />
    </div>
    <div class="stat-card__icon-content">
      <div class="stat-card__label-text">{{ label }}</div>
      <div class="stat-card__num tabular-nums">{{ formattedValue }}</div>
      <div v-if="subLabel" class="stat-card__footnote">
        <span>{{ subLabel }}</span>
      </div>
    </div>
  </div>

  <!-- Variant C: Dark (Fiori) -->
  <div
    v-else-if="variant === 'dark'"
    class="stat-card stat-card--dark"
    @click="$emit('click')"
  >
    <div class="stat-card__dark-left">
      <span class="stat-card__label">{{ label }}</span>
      <span v-if="subLabel" class="stat-card__sublabel">{{ subLabel }}</span>
    </div>
    <div class="stat-card__dark-right">
      <span class="stat-card__num stat-card__num--dark tabular-nums">{{ formattedValue }}</span>
    </div>
  </div>

  <!-- Variant D: Text (Fiori) -->
  <div
    v-else
    class="stat-card stat-card--text"
    @click="$emit('click')"
  >
    <div class="stat-card__text-header" :style="{ color: textColor || 'var(--c-primary)' }">
      {{ label }}
    </div>
    <div class="stat-card__num tabular-nums" :style="{ color: textColor || 'var(--c-text)' }">
      {{ formattedValue }}
    </div>
    <div v-if="subLabel" class="stat-card__sublabel stat-card__sublabel--muted">
      {{ subLabel }}
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';

const props = withDefaults(
  defineProps<{
    variant?: 'gradient' | 'icon' | 'dark' | 'text';
    label: string;
    value: number | string;
    subLabel?: string;
    unit?: string;
    gradientType?: 'green' | 'cyan' | 'orange' | 'violet' | 'red' | 'blue';
    iconBg?: string;
    textColor?: string;
    icon?: any;
  }>(),
  {
    variant: 'icon',
    gradientType: 'blue',
  }
);

defineEmits(['click']);

const gradientBg = computed(() => {
  switch (props.gradientType) {
    case 'green':
      return 'var(--g-kpi-green)';
    case 'cyan':
      return 'var(--g-kpi-cyan)';
    case 'orange':
      return 'var(--g-kpi-orange)';
    case 'violet':
      return 'var(--g-kpi-violet)';
    case 'red':
      return 'var(--g-kpi-red)';
    case 'blue':
    default:
      return 'var(--g-kpi-blue)';
  }
});

/* Đếm số: số chạy mượt từ giá trị cũ tới giá trị mới (easeOutCubic, 700ms).
   Chỉ áp dụng cho số; chuỗi giữ nguyên. Tôn trọng "giảm chuyển động" của hệ điều hành. */
const display = ref<number | string>(typeof props.value === 'number' ? 0 : props.value);
let raf = 0;

function decimalsOf(n: number) {
  const s = String(n);
  return s.includes('.') ? Math.min(2, s.split('.')[1].length) : 0;
}

function animateTo(target: number) {
  cancelAnimationFrame(raf);
  const reduce = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
  const from = typeof display.value === 'number' ? display.value : 0;
  if (reduce || from === target) {
    display.value = target;
    return;
  }
  const start = performance.now();
  const duration = 700;
  const decimals = decimalsOf(target);
  const factor = Math.pow(10, decimals);
  const tick = (now: number) => {
    const p = Math.min(1, (now - start) / duration);
    const eased = 1 - Math.pow(1 - p, 3);
    const v = from + (target - from) * eased;
    display.value = Math.round(v * factor) / factor;
    if (p < 1) raf = requestAnimationFrame(tick);
    else display.value = target;
  };
  raf = requestAnimationFrame(tick);
}

onMounted(() => {
  if (typeof props.value === 'number') animateTo(props.value);
});

watch(
  () => props.value,
  (v) => {
    if (typeof v === 'number') animateTo(v);
    else display.value = v;
  }
);

onBeforeUnmount(() => cancelAnimationFrame(raf));

const formattedValue = computed(() => {
  if (typeof display.value === 'number') {
    return display.value.toLocaleString();
  }
  return display.value;
});
</script>

<style scoped lang="scss">
.stat-card {
  transition: transform var(--dur) var(--ease-out), box-shadow var(--dur) var(--ease-out);
  cursor: default;

  &:hover {
    transform: translateY(-3px);
    box-shadow: var(--sh-hover);
  }

  &--gradient {
    height: 72px;
    padding: 0 16px;
    border-radius: var(--r-xs);
    display: flex;
    align-items: center;
    justify-content: space-between;
    color: #ffffff;
    box-shadow: var(--sh-card);

    .stat-card__gradient-left {
      display: flex;
      flex-direction: column;
      gap: 2px;
    }

    .stat-card__label {
      font-size: 13px;
      font-weight: 600;
      color: rgba(255, 255, 255, 0.95);
    }

    .stat-card__sublabel {
      font-size: 11px;
      color: rgba(255, 255, 255, 0.75);
    }

    .stat-card__gradient-right {
      display: flex;
      align-items: baseline;
      gap: 2px;
    }

    .stat-card__num {
      font-family: var(--font-head);
      font-size: 26px;
      font-weight: 600;
    }

    .stat-card__unit {
      font-size: 14px;
      font-weight: 500;
    }
  }

  &--icon {
    background: var(--c-surface);
    border-radius: var(--r-md);
    box-shadow: var(--sh-card);
    border: 1px solid var(--c-divider);
    padding: 16px 20px;
    display: flex;
    align-items: center;
    gap: 16px;

    .stat-card__icon-box {
      width: 48px;
      height: 48px;
      border-radius: var(--r-sm);
      display: flex;
      align-items: center;
      justify-content: center;
      color: #ffffff;
      flex-shrink: 0;
    }

    .stat-card__icon {
      width: 24px;
      height: 24px;
    }

    .stat-card__icon-content {
      flex: 1;
    }

    .stat-card__label-text {
      font-size: 13px;
      color: var(--c-text-2);
      font-weight: 500;
    }

    .stat-card__num {
      font-family: var(--font-head);
      font-size: 24px;
      font-weight: 600;
      color: var(--c-text);
      line-height: 1.2;
    }

    .stat-card__footnote {
      font-size: 12px;
      color: var(--c-text-3);
      margin-top: 2px;
    }
  }

  &--dark {
    background: var(--c-dark);
    border-radius: var(--r-md);
    padding: 16px 20px;
    display: flex;
    align-items: center;
    justify-content: space-between;
    color: #ffffff;

    .stat-card__dark-left {
      display: flex;
      flex-direction: column;
    }

    .stat-card__label {
      font-size: 13px;
      font-weight: 600;
      color: rgba(255, 255, 255, 0.9);
    }

    .stat-card__sublabel {
      font-size: 12px;
      color: rgba(255, 255, 255, 0.6);
    }

    .stat-card__num--dark {
      font-family: var(--font-head);
      font-size: 30px;
      font-weight: 600;
      color: var(--c-on-dark-accent);
    }
  }

  &--text {
    background: var(--c-surface);
    border-radius: var(--r-md);
    box-shadow: var(--sh-card);
    border: 1px solid var(--c-divider);
    padding: 16px 20px;

    .stat-card__text-header {
      font-size: 14px;
      font-weight: 600;
      margin-bottom: 4px;
    }

    .stat-card__num {
      font-family: var(--font-head);
      font-size: 30px;
      font-weight: 600;
    }

    .stat-card__sublabel--muted {
      font-size: 12px;
      color: var(--c-text-3);
    }
  }
}
</style>
