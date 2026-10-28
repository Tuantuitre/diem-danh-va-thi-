<template>
  <div class="room-badge-bar" :class="{ 'room-badge-bar--compact': compact }">
    <div class="room-pill room-pill--subject" v-if="subjectName">
      <span class="pill-label">Môn:</span>
      <strong>{{ subjectName }}</strong>
    </div>
    <div class="room-pill room-pill--class" v-if="className">
      <span class="pill-label">Lớp:</span>
      <strong>{{ className }}</strong>
    </div>
    <div class="room-pill room-pill--room" v-if="roomLabel">
      <span class="pill-label">📍 Phòng:</span>
      <strong>{{ roomLabel }}</strong>
    </div>
  </div>
</template>

<script setup lang="ts">
defineProps<{
  subjectName?: string;
  className?: string;
  roomLabel?: string;
  compact?: boolean;
}>();
</script>

<style scoped lang="scss">
.room-badge-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin: 6px 0;

  &--compact {
    gap: 6px;
    .room-pill {
      padding: 3px 9px;
      font-size: 12px;
    }
  }
}

.room-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 5px 12px;
  border-radius: 999px;
  font-size: 13px;
  line-height: 1.3;

  .pill-label {
    opacity: 0.8;
  }

  &--subject {
    background: #ecfeff;
    color: #0f766e;
    border: 1px solid #99f6e4;
  }

  &--class {
    background: #eff6ff;
    color: #1d4ed8;
    border: 1px solid #bfdbfe;
  }

  &--room {
    background: #fef3c7;
    color: #b45309;
    border: 1px solid #fde68a;
  }
}
</style>
