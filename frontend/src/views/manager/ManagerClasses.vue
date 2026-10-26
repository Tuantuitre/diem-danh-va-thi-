<template>
  <div class="manager-classes-page">
    <PageHeader
      title="Danh sách Lớp dạy của Khoa"
      description="Quản lý và xem danh sách sinh viên trực thuộc các lớp sinh hoạt của Khoa"
    >
      <template #actions>
        <el-button plain :loading="loading" @click="loadClasses">
          <el-icon><Refresh /></el-icon>
          <span>Làm mới</span>
        </el-button>
      </template>
    </PageHeader>

    <div class="content-body">
      <div class="filter-bar">
        <el-input
          v-model="searchQuery"
          placeholder="Tìm theo mã lớp hoặc tên lớp..."
          prefix-icon="Search"
          clearable
          style="width: 320px"
        />
      </div>

      <el-table
        v-loading="loading"
        :data="filteredClasses"
        style="width: 100%"
        class="custom-table"
        border
      >
        <el-table-column type="index" label="STT" width="60" align="center" />
        <el-table-column prop="code" label="Mã lớp" width="160">
          <template #default="{ row }">
            <span class="code-badge">{{ row.code }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="name" label="Tên lớp dạy" min-width="240" />
        <el-table-column prop="schoolYear" label="Niên khoá" width="140">
          <template #default="{ row }">
            <span>{{ row.schoolYear || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="studentCount" label="Sĩ số" width="120" align="center">
          <template #default="{ row }">
            <el-tag type="info" size="small" round>{{ row.studentCount }} SV</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="Hành động" width="180" align="center">
          <template #default="{ row }">
            <el-button size="small" type="primary" plain @click="openRosterDrawer(row)">
              <el-icon><User /></el-icon>
              <span>Xem sinh viên</span>
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- Read-only Roster Drawer -->
    <el-drawer
      v-model="rosterVisible"
      :title="`Danh sách sinh viên — ${currentClass?.name} (${currentClass?.code})`"
      size="650px"
      destroy-on-close
    >
      <div v-loading="rosterLoading" class="roster-body">
        <div class="roster-meta">
          Tổng số sinh viên: <strong>{{ classStudents.length }}</strong>
        </div>
        <el-table :data="classStudents" size="small" border style="width: 100%" max-height="600">
          <el-table-column type="index" label="STT" width="55" align="center" />
          <el-table-column prop="studentCode" label="MSSV" width="130">
            <template #default="{ row }">
              <span class="code-badge">{{ row.studentCode }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="fullName" label="Họ và tên" min-width="180" />
          <el-table-column prop="email" label="Email" min-width="160">
            <template #default="{ row }">
              <span class="text-secondary">{{ row.email || '—' }}</span>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { ElMessage } from 'element-plus';
import { Refresh, User } from '@element-plus/icons-vue';
import PageHeader from '@/components/ui/PageHeader.vue';
import { managerApi, type ManagerClassItem, type ManagerStudentItem } from '@/api/manager';

const loading = ref(false);
const classes = ref<ManagerClassItem[]>([]);
const searchQuery = ref('');

const rosterVisible = ref(false);
const rosterLoading = ref(false);
const currentClass = ref<ManagerClassItem | null>(null);
const classStudents = ref<ManagerStudentItem[]>([]);

const filteredClasses = computed(() => {
  if (!searchQuery.value.trim()) return classes.value;
  const q = searchQuery.value.trim().toLowerCase();
  return classes.value.filter(
    (c) => c.code.toLowerCase().includes(q) || c.name.toLowerCase().includes(q)
  );
});

async function loadClasses() {
  loading.value = true;
  try {
    const res = await managerApi.getClasses();
    classes.value = res.data;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải danh sách lớp của khoa');
  } finally {
    loading.value = false;
  }
}

async function openRosterDrawer(item: ManagerClassItem) {
  currentClass.value = item;
  rosterVisible.value = true;
  rosterLoading.value = true;
  try {
    const res = await managerApi.getClassStudents(item.id);
    classStudents.value = res.data;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải danh sách sinh viên của lớp');
  } finally {
    rosterLoading.value = false;
  }
}

onMounted(() => {
  loadClasses();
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

.roster-meta {
  margin-bottom: 12px;
  font-size: 14px;
  color: #475569;
}

.text-secondary {
  color: #64748b;
  font-size: 13px;
}
</style>
