<template>
  <RouteProgress />
  <router-view v-slot="{ Component }">
    <!-- Chỉ chạy khi đổi layout (đăng nhập ↔ khu làm việc). Chuyển trang trong layout do từng layout lo. -->
    <transition name="route-fade" mode="out-in">
      <component :is="Component" />
    </transition>
  </router-view>
</template>

<script setup lang="ts">
import RouteProgress from '@/components/ui/RouteProgress.vue';
</script>
