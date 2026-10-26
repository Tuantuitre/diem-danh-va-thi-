<template>
  <div class="manager-attendance-page">
    <PageHeader
      title="Thống kê Điểm danh & Chuyên cần Khoa"
      description="Theo dõi tỷ lệ chuyên cần, số buổi học và tình hình điểm danh của các lớp học phần thuộc Khoa"
    >
      <template #actions>
        <el-button plain :loading="loading" @click="loadData">
          <el-icon><Refresh /></el-icon>
          <span>Làm mới</span>
        </el-button>
      </template>
    </PageHeader>

    <div class="content-body">
      <div class="filter-bar">
        <el-input
          v-model="searchQuery"
          placeholder="Tìm theo môn học, lớp dạy, giảng viên..."
          prefix-icon="Search"
          clearable
          style="width: 320px"
        />
      </div>

      <el-table
        v-loading="loading"
        :data="filteredItems"
        style="width: 100%"
        class="custom-table"
        border
      >
        <el-table-column type="index" label="STT" width="60" align="center" />
        <el-table-column prop="subjectName" label="Môn học" min-width="200">
          <template #default="{ row }">
            <strong>{{ row.subjectName }}</strong>
            <div class="sub-code">{{ row.subjectCode }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="className" label="Lớp dạy" min-width="160" />
        <el-table-column prop="teacherName" label="Giảng viên" min-width="160" />
        <el-table-column prop="term" label="Học kỳ" width="100" align="center" />
        <el-table-column prop="totalSessions" label="Số buổi" width="90" align="center" />
        <el-table-column prop="totalStudents" label="Sĩ số" width="85" align="center" />
        <el-table-column prop="eligibleCount" label="Đủ ĐK" width="85" align="center">
          <template #default="{ row }">
            <span class="text-success font-bold">{{ row.eligibleCount }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="bannedCount" label="Cấm thi" width="85" align="center">
          <template #default="{ row }">
            <span :class="{ 'text-danger font-bold': row.bannedCount > 0 }">{{ row.bannedCount }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="attendanceRatePercent" label="Tỷ lệ chuyên cần" width="160" align="center">
          <template #default="{ row }">
            <el-progress
              :percentage="row.attendanceRatePercent"
              :status="row.attendanceRatePercent >= 80 ? 'success' : (row.attendanceRatePercent >= 60 ? 'warning' : 'exception')"
              :stroke-width="10"
            />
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
import { managerApi, type ManagerAttendanceItem } from '@/api/manager';

const loading = ref(false);
const items = ref<ManagerAttendanceItem[]>([]);
const searchQuery = ref('');

const filteredItems = computed(() => {
  if (!searchQuery.value.trim()) return items.value;
  const q = searchQuery.value.trim().toLowerCase();
  return items.value.filter(
    (i) =>
      i.subjectName.toLowerCase().includes(q) ||
      i.className.toLowerCase().includes(q) ||
      i.teacherName.toLowerCase().includes(q)
  );
});

async function loadData() {
  loading.value = true;
  try {
    const res = await managerApi.getAttendanceOverview();
    items.value = res.data;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải thống kê điểm danh của khoa');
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

.filter-bar {
  margin-bottom: 16px;
  display: flex;
  gap: 12px;
}

.sub-code {
  font-size: 11px;
  color: #64748b;
  font-family: monospace;
}

.text-success { color: #16a34a; }
.text-danger { color: #dc2626; }
.font-bold { font-weight: 700; }
</style>
