<template>
  <div class="page-header">
    <div class="page-header__left">
      <div class="page-header__bar"></div>
      <div class="page-header__content">
        <h1 class="page-header__title" :title="title">{{ title }}</h1>
        <p v-if="description" class="page-header__desc" :title="description">{{ description }}</p>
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
  gap: 12px 20px;
  padding: 16px 24px;
  background-color: var(--c-surface);
  border-bottom: 1px solid var(--c-border);
  position: sticky;
  top: 0;
  z-index: 10;
  max-width: 100%;
  box-sizing: border-box;

  &__left {
    display: flex;
    align-items: center;
    gap: 12px;
    flex: 1 1 0%;
    min-width: 0;
  }

  &__bar {
    width: 4px;
    height: 38px;
    flex-shrink: 0;
    border-radius: 2px;
    background: linear-gradient(180deg, var(--c-indigo), var(--c-violet));
    transform-origin: center top;
    animation: bar-grow 620ms var(--ease-out) 120ms both;
  }

  &__content {
    flex: 1;
    min-width: 0;
  }

  &__title {
    font-size: 20px;
    font-weight: 600;
    color: var(--c-text);
    margin: 0;
    line-height: 1.3;
    overflow-wrap: anywhere;
    word-break: break-word;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;
  }

  &__desc {
    font-size: 13px;
    color: var(--c-text-2);
    margin: 2px 0 0;
    overflow-wrap: anywhere;
    word-break: break-word;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;
  }

  &__actions {
    display: flex;
    align-items: center;
    justify-content: flex-end;
    flex-wrap: wrap;
    gap: 8px;
    flex: 0 1 auto;
    max-width: 62%;
    min-width: 0;

    &:empty {
      display: none;
    }

    :deep(.el-button + .el-button) {
      margin-left: 0;
    }
  }

  @media (max-width: 960px) {
    flex-direction: column;
    align-items: stretch;

    &__actions {
      max-width: 100%;
      justify-content: flex-start;
    }
  }
}

@keyframes bar-grow {
  from { transform: scaleY(0); opacity: 0; }
  to   { transform: scaleY(1); opacity: 1; }
}
</style>
