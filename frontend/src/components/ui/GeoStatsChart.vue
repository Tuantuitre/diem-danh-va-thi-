<template>
  <div v-if="stats" class="geo-stats-card">
    <div class="geo-stats-header">
      <div>
        <h4 class="geo-stats-title">📡 Thống kê tín hiệu GPS thực tế tại phòng</h4>
        <span class="geo-stats-sub">Đã thu thập {{ stats.sampleCount }} mẫu thiết bị có toạ độ</span>
      </div>
      <el-button
        v-if="stats.recommendedRadiusM && stats.recommendedRadiusM !== currentRadiusM"
        type="primary"
        size="small"
        plain
        @click="$emit('apply-radius', stats.recommendedRadiusM)"
      >
        Áp dụng bán kính gợi ý ({{ stats.recommendedRadiusM }}m)
      </el-button>
    </div>

    <div class="geo-metrics-grid">
      <div class="metric-item">
        <span class="metric-label">Khoảng cách trung vị (P50)</span>
        <strong class="metric-val">{{ stats.medianDistanceM }} m</strong>
      </div>
      <div class="metric-item">
        <span class="metric-label">Khoảng cách P90 (90% SV)</span>
        <strong class="metric-val text-primary">{{ stats.p90DistanceM }} m</strong>
      </div>
      <div class="metric-item">
        <span class="metric-label">Sai số GPS P90</span>
        <strong class="metric-val">±{{ stats.p90AccuracyM }} m</strong>
      </div>
      <div class="metric-item">
        <span class="metric-label">Ngoài bán kính / Thiếu GPS</span>
        <strong class="metric-val text-warn">{{ stats.outOfRangeCount }} / {{ stats.missingGpsCount }}</strong>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import type { GeoStatsResponse } from '@/api/face';

defineProps<{
  stats: GeoStatsResponse | null;
  currentRadiusM?: number;
}>();

defineEmits<{
  (e: 'apply-radius', recommendedRadiusM: number): void;
}>();
</script>

<style scoped lang="scss">
.geo-stats-card {
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  padding: 14px 16px;
  margin: 12px 0;
}

.geo-stats-header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 12px;

  .geo-stats-title {
    margin: 0;
    font-size: 14px;
    font-weight: 700;
    color: #0f172a;
  }

  .geo-stats-sub {
    font-size: 12px;
    color: #64748b;
  }
}

.geo-metrics-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 10px;

  .metric-item {
    background: #ffffff;
    border: 1px solid #e2e8f0;
    border-radius: 8px;
    padding: 8px 12px;
    display: flex;
    flex-direction: column;
    gap: 2px;

    .metric-label {
      font-size: 11.5px;
      color: #64748b;
    }

    .metric-val {
      font-size: 16px;
      font-weight: 700;
      color: #0f172a;
    }

    .text-primary {
      color: #0284c7;
    }

    .text-warn {
      color: #d97706;
    }
  }
}
</style>
