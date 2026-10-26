<template>
  <div class="manager-grades-page">
    <PageHeader
      title="Bảng điểm & Phổ điểm Sinh viên"
      description="Theo dõi kết quả bài thi, điểm thi và xếp loại học tập của sinh viên các lớp thuộc Khoa"
    >
      <template #actions>
        <el-button plain :loading="loading" @click="loadData">
          <el-icon><Refresh /></el-icon>
          <span>Làm mới</span>
        </el-button>
      </template>
    </PageHeader>

    <div class="content-body">
      <!-- Quick Metric Summary Cards -->
      <div class="metrics-grid">
        <div class="metric-card">
          <div class="metric-label">Tổng lượt thi</div>
          <div class="metric-value">{{ items.length }}</div>
        </div>
        <div class="metric-card metric-card--success">
          <div class="metric-label">Giỏi / Xuất sắc</div>
          <div class="metric-value">{{ countByClassification('Giỏi') }}</div>
        </div>
        <div class="metric-card metric-card--primary">
          <div class="metric-label">Khá</div>
          <div class="metric-value">{{ countByClassification('Khá') }}</div>
        </div>
        <div class="metric-card metric-card--warning">
          <div class="metric-label">Trung bình</div>
          <div class="metric-value">{{ countByClassification('Trung bình') }}</div>
        </div>
        <div class="metric-card metric-card--danger">
          <div class="metric-label">Yếu / Kém</div>
          <div class="metric-value">{{ countByClassification('Yếu') + countByClassification('Kém') }}</div>
        </div>
        <div class="metric-card metric-card--info">
          <div class="metric-label">Điểm trung bình</div>
          <div class="metric-value">{{ averageScore }}</div>
        </div>
      </div>

      <!-- Filters -->
      <div class="filter-bar">
        <el-input
          v-model="searchQuery"
          placeholder="Tìm theo MSSV, họ tên, lớp, môn học, bài thi..."
          prefix-icon="Search"
          clearable
          style="width: 340px"
        />
        <el-select
          v-model="classificationFilter"
          placeholder="Tất cả xếp loại"
          clearable
          style="width: 200px"
        >
          <el-option label="Tất cả xếp loại" value="" />
          <el-option label="Giỏi (≥ 8.0)" value="Giỏi" />
          <el-option label="Khá (6.5 - 7.9)" value="Khá" />
          <el-option label="Trung bình (5.0 - 6.4)" value="Trung bình" />
          <el-option label="Yếu (3.5 - 4.9)" value="Yếu" />
          <el-option label="Kém (< 3.5)" value="Kém" />
        </el-select>
      </div>

      <!-- Main Results Table -->
      <el-table
        v-loading="loading"
        :data="filteredItems"
        style="width: 100%"
        class="custom-table"
        border
      >
        <el-table-column type="index" label="STT" width="60" align="center" />
        <el-table-column prop="studentCode" label="MSSV" width="130">
          <template #default="{ row }">
            <span class="code-badge">{{ row.studentCode }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="fullName" label="Họ và tên" min-width="170" />
        <el-table-column prop="className" label="Lớp dạy" min-width="130" />
        <el-table-column prop="subjectName" label="Môn học" min-width="170" />
        <el-table-column prop="examTitle" label="Bài thi" min-width="180" />
        <el-table-column prop="score" label="Điểm số" width="110" align="center">
          <template #default="{ row }">
            <span class="score-badge" :class="getScoreClass(row.score)">
              {{ row.score != null ? row.score.toFixed(1) : '—' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="gradeClassification" label="Xếp loại" width="130" align="center">
          <template #default="{ row }">
            <el-tag :type="getClassificationTagType(row.gradeClassification)" size="small" effect="light">
              {{ row.gradeClassification || 'Chưa xếp loại' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="Trạng thái" width="130" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'SUBMITTED' || row.status === 'GRADED' ? 'success' : 'info'">
              {{ formatStatus(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { ElMessage } from 'element-plus';
import { Refresh } from '@element-plus/icons-vue';
import PageHeader from '@/components/ui/PageHeader.vue';
import { managerApi, type ManagerExamResultItem } from '@/api/manager';

const loading = ref(false);
const items = ref<ManagerExamResultItem[]>([]);
const searchQuery = ref('');
const classificationFilter = ref('');

const filteredItems = computed(() => {
  return items.value.filter((i) => {
    const q = searchQuery.value.trim().toLowerCase();
    const matchQ =
      !q ||
      i.studentCode.toLowerCase().includes(q) ||
      i.fullName.toLowerCase().includes(q) ||
      i.className.toLowerCase().includes(q) ||
      i.subjectName.toLowerCase().includes(q) ||
      i.examTitle.toLowerCase().includes(q);

    const matchClass =
      !classificationFilter.value ||
      i.gradeClassification === classificationFilter.value;

    return matchQ && matchClass;
  });
});

function countByClassification(level: string): number {
  return items.value.filter((i) => i.gradeClassification === level).length;
}

const averageScore = computed(() => {
  if (items.value.length === 0) return '0.0';
  const total = items.value.reduce((acc, cur) => acc + (cur.score || 0), 0);
  return (total / items.value.length).toFixed(1);
});

function getScoreClass(score: number): string {
  if (score == null) return '';
  if (score >= 8.0) return 'score-excellent';
  if (score >= 6.5) return 'score-good';
  if (score >= 5.0) return 'score-average';
  return 'score-poor';
}

function getClassificationTagType(classification: string): 'success' | 'primary' | 'warning' | 'danger' | 'info' {
  switch (classification) {
    case 'Giỏi':
    case 'Xuất sắc':
      return 'success';
    case 'Khá':
      return 'primary';
    case 'Trung bình':
      return 'warning';
    case 'Yếu':
    case 'Kém':
      return 'danger';
    default:
      return 'info';
  }
}

function formatStatus(status: string): string {
  switch (status) {
    case 'SUBMITTED':
      return 'Đã nộp';
    case 'GRADED':
      return 'Đã chấm';
    case 'IN_PROGRESS':
      return 'Đang làm';
    default:
      return status || 'Hoàn thành';
  }
}

async function loadData() {
  loading.value = true;
  try {
    const res = await managerApi.getExamResults();
    items.value = res.data;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải bảng điểm của khoa');
  } finally {
    loading.value = false;
  }
}

onMounted(() => {
  loadData();
});
</script>

<style scoped>
.content-body {
  padding: 24px;
  max-width: var(--content-max);
}

.metrics-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 16px;
  margin-bottom: 24px;
}

.metric-card {
  background: #ffffff;
  border: 1px solid var(--c-border, #e2e8f0);
  border-radius: 8px;
  padding: 16px;
  text-align: center;
  transition: transform 0.2s, box-shadow 0.2s;
}

.metric-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.05);
}

.metric-card .metric-label {
  font-size: 12px;
  color: #64748b;
  font-weight: 500;
  margin-bottom: 6px;
}

.metric-card .metric-value {
  font-size: 24px;
  font-weight: 700;
  color: #0f172a;
}

.metric-card--success .metric-value { color: #16a34a; }
.metric-card--primary .metric-value { color: #0284c7; }
.metric-card--warning .metric-value { color: #d97706; }
.metric-card--danger .metric-value { color: #dc2626; }
.metric-card--info .metric-value { color: #0f766e; }

.filter-bar {
  margin-bottom: 16px;
  display: flex;
  gap: 12px;
}

.code-badge {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 4px;
  background: #f0fdf4;
  color: #0f766e;
  font-family: monospace;
  font-weight: 600;
  font-size: 13px;
}

.score-badge {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 6px;
  font-weight: 700;
  font-size: 13px;
}

.score-excellent {
  background: #dcfce7;
  color: #15803d;
}

.score-good {
  background: #e0f2fe;
  color: #0369a1;
}

.score-average {
  background: #fef3c7;
  color: #b45309;
}

.score-poor {
  background: #fee2e2;
  color: #b91c1c;
}
</style>
