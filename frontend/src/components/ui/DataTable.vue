<template>
  <div class="data-table-wrapper">
    <!-- Toolbar -->
    <div v-if="$slots.toolbar || searchable" class="data-table-toolbar">
      <div class="data-table-toolbar__left">
        <el-input
          v-if="searchable"
          v-model="searchQuery"
          :placeholder="searchPlaceholder || 'Tìm kiếm...'"
          clearable
          class="data-table-search-pill"
          @input="$emit('search', searchQuery)"
        >
          <template #prefix>
            <el-icon><Search /></el-icon>
          </template>
        </el-input>
        <slot name="filters"></slot>
      </div>
      <div class="data-table-toolbar__right">
        <slot name="actions"></slot>
      </div>
    </div>

    <!-- Table -->
    <div class="data-table-container" :class="{ 'is-loading': loading }">
      <slot></slot>
    </div>

    <!-- Empty State -->
    <div v-if="empty && !loading" class="data-table-empty">
      <div class="data-table-empty__icon">📁</div>
      <div class="data-table-empty__title">{{ emptyText || 'Chưa có dữ liệu' }}</div>
      <div v-if="emptyDescription" class="data-table-empty__desc">{{ emptyDescription }}</div>
      <slot name="empty-action"></slot>
    </div>

    <!-- Pagination -->
    <div v-if="total > 0" class="data-table-pagination">
      <div class="data-table-pagination__info">
        Hiển thị {{ itemsCount }} / {{ total }} bản ghi
      </div>
      <el-pagination
        :current-page="page + 1"
        :page-size="size"
        :total="total"
        layout="prev, pager, next"
        background
        @current-change="(p: number) => $emit('page-change', p - 1)"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue';

withDefaults(
  defineProps<{
    total?: number;
    page?: number;
    size?: number;
    loading?: boolean;
    empty?: boolean;
    emptyText?: string;
    emptyDescription?: string;
    searchable?: boolean;
    searchPlaceholder?: string;
    itemsCount?: number;
  }>(),
  {
    total: 0,
    page: 0,
    size: 20,
    loading: false,
    empty: false,
    searchable: false,
    itemsCount: 0,
  }
);

defineEmits(['search', 'page-change']);

const searchQuery = ref('');
</script>

<style scoped lang="scss">
.data-table-wrapper {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  box-shadow: var(--sh-card);
  overflow: hidden;
}

.data-table-toolbar {
  padding: 14px 20px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  border-bottom: 1px solid var(--c-divider);
  gap: 12px;
  flex-wrap: wrap;

  &__left {
    display: flex;
    align-items: center;
    gap: 10px;
    flex: 1;
  }

  &__right {
    display: flex;
    align-items: center;
    gap: 10px;
  }
}

.data-table-search-pill {
  width: 240px;

  :deep(.el-input__wrapper) {
    border-radius: var(--r-pill);
    background-color: var(--c-surface-2);
    box-shadow: none;
    border: 1px solid var(--c-border);

    &:focus-within {
      background-color: var(--c-surface);
      border-color: var(--c-primary);
      box-shadow: var(--ring);
    }
  }
}

.data-table-container {
  width: 100%;
  overflow-x: auto;

  :deep(.el-table) {
    --el-table-header-bg-color: var(--c-surface-2);
    --el-table-row-hover-bg-color: var(--c-primary-soft);
    --el-table-border-color: var(--c-divider);

    th.el-table__cell {
      height: 44px;
      font-weight: 600;
      color: var(--c-text-2);
      font-size: 13px;
    }

    td.el-table__cell {
      height: 52px;
      font-size: 13px;
      color: var(--c-text);
      border-bottom: 1px solid var(--c-divider);
    }
  }
}

.data-table-empty {
  padding: 48px 20px;
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;

  &__icon {
    font-size: 40px;
  }

  &__title {
    font-size: 15px;
    font-weight: 600;
    color: var(--c-text);
  }

  &__desc {
    font-size: 13px;
    color: var(--c-text-3);
  }
}

.data-table-pagination {
  padding: 12px 20px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  border-top: 1px solid var(--c-divider);

  &__info {
    font-size: 13px;
    color: var(--c-text-2);
  }
}
</style>
