<template>
  <div
    class="route-progress"
    :style="{ transform: `scaleX(${progress})`, opacity: visible ? 1 : 0 }"
    aria-hidden="true"
  ></div>
</template>

<script setup lang="ts">
/**
 * Thanh tiến trình mảnh trên cùng khi chuyển trang (tải chunk của trang mới).
 * Chỉ hiện khi việc chuyển trang kéo dài > 120ms nên điều hướng nhanh không bị nháy.
 */
import { onBeforeUnmount, ref } from 'vue';
import { useRouter } from 'vue-router';

const router = useRouter();
const progress = ref(0);
const visible = ref(false);

let showTimer: ReturnType<typeof setTimeout> | undefined;
let trickleTimer: ReturnType<typeof setInterval> | undefined;
let hideTimer: ReturnType<typeof setTimeout> | undefined;

function start() {
  clearTimeout(hideTimer);
  clearTimeout(showTimer);
  clearInterval(trickleTimer);
  showTimer = setTimeout(() => {
    progress.value = 0.12;
    visible.value = true;
    trickleTimer = setInterval(() => {
      // tiến chậm dần, không bao giờ chạm 100% cho tới khi trang sẵn sàng
      progress.value = Math.min(0.92, progress.value + (1 - progress.value) * 0.12);
    }, 180);
  }, 120);
}

function finish() {
  clearTimeout(showTimer);
  clearInterval(trickleTimer);
  if (!visible.value) return;
  progress.value = 1;
  hideTimer = setTimeout(() => {
    visible.value = false;
    setTimeout(() => (progress.value = 0), 300);
  }, 220);
}

const offBefore = router.beforeEach((to, from) => {
  if (to.path !== from.path) start();
});
const offAfter = router.afterEach(finish);
const offError = router.onError(finish);

onBeforeUnmount(() => {
  offBefore();
  offAfter();
  offError();
  clearTimeout(showTimer);
  clearTimeout(hideTimer);
  clearInterval(trickleTimer);
});
</script>
