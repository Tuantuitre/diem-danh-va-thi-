<template>
  <div class="manager-bans-page">
    <PageHeader
      title="Danh sách Sinh viên Cấm thi & Đủ điều kiện"
      description="Quản lý và tra cứu trạng thái đủ điều kiện thi / cấm thi của sinh viên các lớp thuộc Khoa"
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
          placeholder="Tìm theo MSSV, họ tên, lớp, môn học..."
          prefix-icon="Search"
          clearable
          style="width: 320px"
        />
        <el-select
          v-model="statusFilter"
          placeholder="Tất cả trạng thái"
          clearable
          style="width: 180px"
        >
          <el-option label="Tất cả trạng thái" value="" />
          <el-option label="Đủ điều kiện" value="eligible" />
          <el-option label="Bị cấm thi" value="banned" />
        </el-select>
      </div>

      <el-table
        v-loading="loading"
        :data="filteredItems"
        style="width: 100%"
        class="custom-table"
        border
      >
        <el-table-column type="index" label="STT" width="60" align="center" />
        <el-table-column prop="studentCode" label="MSSV" width="140">
          <template #default="{ row }">
            <span class="code-badge">{{ row.studentCode }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="fullName" label="Họ và tên" min-width="180" />
        <el-table-column prop="className" label="Lớp dạy" min-width="140" />
        <el-table-column prop="subjectName" label="Môn học" min-width="180" />
        <el-table-column prop="attendanceScore" label="Điểm CC" width="100" align="center">
          <template #default="{ row }">
            <strong :class="row.attendanceScore < 5 ? 'text-danger' : 'text-success'">
              {{ row.attendanceScore != null ? row.attendanceScore : '—' }}
            </strong>
          </template>
        </el-table-column>
        <el-table-column prop="banned" label="Trạng thái thi" width="160" align="center">
          <template #default="{ row }">
            <el-tag :type="row.banned ? 'danger' : 'success'" size="small">
              {{ row.banned ? 'CẤM THI' : 'ĐỦ ĐIỀU KIỆN' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="banReason" label="Lý do" min-width="200">
          <template #default="{ row }">
            <span v-if="row.banned" class="text-danger">{{ row.banReason || 'Vắng quá số buổi quy định' }}</span>
            <span v-else class="text-muted">—</span>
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
import { managerApi, type ManagerBanItem } from '@/api/manager';

const loading = ref(false);
const items = ref<ManagerBanItem[]>([]);
const searchQuery = ref('');
const statusFilter = ref('');

const filteredItems = computed(() => {
  return items.value.filter((i) => {
    const q = searchQuery.value.trim().toLowerCase();
    const matchQ =
      !q ||
      i.studentCode.toLowerCase().includes(q) ||
      i.fullName.toLowerCase().includes(q) ||
      i.className.toLowerCase().includes(q) ||
      i.subjectName.toLowerCase().includes(q);

    const matchStatus =
      !statusFilter.value ||
      (statusFilter.value === 'banned' && i.banned) ||
      (statusFilter.value === 'eligible' && !i.banned);

    return matchQ && matchStatus;
  });
});

async function loadData() {
  loading.value = true;
  try {
    const res = await managerApi.getBanList();
    items.value = res.data;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải danh sách cấm thi của khoa');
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

.text-success { color: #16a34a; }
.text-danger { color: #dc2626; }
.text-muted { color: #94a3b8; }
</style>
