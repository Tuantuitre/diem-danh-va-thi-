<template>
  <div class="page-header">
    <div class="page-header__left">
      <div class="page-header__bar"></div>
      <div class="page-header__content">
        <h1 class="page-header__title">{{ title }}</h1>
        <p v-if="description" class="page-header__desc">{{ description }}</p>
      </div>
    </div>
    <div class="page-header__actions">
      <slot name="actions"></slot>
    </div>
  </div>
</template>

<script setup lang="ts">
defineProps<{
  title: string;
  description?: string;
}>();
</script>

<style scoped lang="scss">
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px 24px;
  background-color: var(--c-surface);
  border-bottom: 1px solid var(--c-border);
  position: sticky;
  top: 0;
  z-index: 10;

  &__left {
    display: flex;
    align-items: center;
    gap: 12px;
  }

  &__bar {
    width: 4px;
    height: 38px;
    border-radius: 2px;
    background: linear-gradient(180deg, var(--c-indigo), var(--c-violet));
    transform-origin: center top;
    animation: bar-grow 620ms var(--ease-out) 120ms both;
  }

  &__title {
    font-size: 20px;
    font-weight: 600;
    color: var(--c-text);
    margin: 0;
    line-height: 1.3;
  }

  &__desc {
    font-size: 13px;
    color: var(--c-text-2);
    margin: 2px 0 0;
  }

  &__actions {
    display: flex;
    align-items: center;
    gap: 10px;
  }
}

@keyframes bar-grow {
  from { transform: scaleY(0); opacity: 0; }
  to   { transform: scaleY(1); opacity: 1; }
}
</style>
