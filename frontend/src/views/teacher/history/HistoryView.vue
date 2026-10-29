<template>
  <div class="history-page">
    <PageHeader
      title="Lịch sử hoạt động & Báo cáo"
      description="Tra cứu lịch sử tổ chức thi, các buổi điểm danh theo cây phân cấp Khoa → Lớp → Môn hoặc bảng danh sách"
    >
      <template #actions>
        <el-radio-group v-model="viewMode" size="default">
          <el-radio-button value="tree">
            <el-icon><Grid /></el-icon>
            <span style="margin-left: 4px">Cây phân cấp</span>
          </el-radio-button>
          <el-radio-button value="flat">
            <el-icon><Menu /></el-icon>
            <span style="margin-left: 4px">Bảng danh sách</span>
          </el-radio-button>
        </el-radio-group>
      </template>
    </PageHeader>

    <div class="history-content">
      <!-- Tabs: Exams / Attendance -->
      <el-tabs v-model="activeTab" class="history-tabs" @tab-change="handleTabChange">
        <el-tab-pane label="Lịch sử Bài thi" name="EXAMS" />
        <el-tab-pane label="Lịch sử Điểm danh" name="ATTENDANCE" />
      </el-tabs>

      <!-- Filter Toolbar -->
      <div class="filter-toolbar">
        <div class="filter-inputs">
          <el-input
            v-model="searchQuery"
            placeholder="Tìm theo tiêu đề hoặc từ khoá..."
            clearable
            prefix-icon="Search"
            style="width: 280px"
            @input="debouncedSearch"
          />

          <el-date-picker
            v-model="dateRange"
            type="daterange"
            range-separator="đến"
            start-placeholder="Từ ngày"
            end-placeholder="Đến ngày"
            value-format="YYYY-MM-DD"
            style="width: 260px"
            @change="loadData"
          />
        </div>

        <div class="filter-actions">
          <el-button plain @click="resetFilters">
            <el-icon><Refresh /></el-icon>
            <span>Làm mới</span>
          </el-button>
        </div>
      </div>

      <!-- Main Display -->
      <div class="view-container" v-loading="loading">
        <!-- Skeleton when initial loading (S13) -->
        <div v-if="loading && isDataEmpty" style="padding: 24px; background: white; border-radius: 8px;">
          <el-skeleton :rows="8" animated />
        </div>

        <!-- 1. TREE VIEW -->
        <div v-else-if="viewMode === 'tree'" class="tree-wrapper">
          <el-tree
            v-if="treeData.length > 0"
            :data="treeData"
            node-key="id"
            default-expand-all
            :expand-on-click-node="false"
            class="history-tree"
          >
            <template #default="{ data }">
              <div class="tree-node-item" :class="`node-${data.type.toLowerCase()}`">
                <div class="node-left">
                  <!-- Type Icon -->
                  <span class="type-icon">
                    <span v-if="data.type === 'FACULTY'">🏛️</span>
                    <span v-else-if="data.type === 'CLASS'">👥</span>
                    <span v-else-if="data.type === 'SUBJECT'">📚</span>
                    <span v-else-if="data.type === 'COURSE_SECTION'">🎓</span>
                    <span v-else-if="data.type === 'EXAM'">📝</span>
                    <span v-else-if="data.type === 'ATTENDANCE_SESSION'">⏱️</span>
                  </span>

                  <span class="node-label">{{ data.label }}</span>

                  <!-- Status Tag for Leaf Nodes -->
                  <el-tag
                    v-if="data.status"
                    size="small"
                    :type="getStatusTagType(data.status)"
                    class="node-status-tag"
                  >
                    {{ data.status }}
                  </el-tag>
                </div>

                <!-- Action Button for Leaf Nodes -->
                <div class="node-right" v-if="data.meta">
                  <span v-if="data.meta.avgScore" class="meta-badge score">
                    Điểm TB: <strong>{{ data.meta.avgScore }}</strong>
                  </span>
                  <span v-if="data.meta.attemptsCount != null" class="meta-badge">
                    {{ data.meta.attemptsCount }} bài nộp
                  </span>
                  <span v-if="data.meta.totalStudents != null" class="meta-badge">
                    {{ data.meta.presentCount }}/{{ data.meta.totalStudents }} có mặt
                  </span>

                  <el-button
                    v-if="data.type === 'EXAM'"
                    size="small"
                    type="primary"
                    link
                    @click="navigateToExamGrading(data.meta.examId)"
                  >
                    Chấm điểm / Kết quả →
                  </el-button>

                  <el-button
                    v-if="data.type === 'ATTENDANCE_SESSION'"
                    size="small"
                    type="primary"
                    link
                    @click="navigateToSession(data.meta.sessionId)"
                  >
                    Xem buổi học →
                  </el-button>
                </div>
              </div>
            </template>
          </el-tree>

          <el-empty v-else description="Không tìm thấy lịch sử phù hợp với điều kiện tìm kiếm" />
        </div>

        <!-- 2. FLAT TABLE VIEW -->
        <div v-else class="flat-table-wrapper">
          <!-- Exams Flat Table -->
          <el-table
            v-if="activeTab === 'EXAMS'"
            :data="examFlatData"
            stripe
            border
            style="width: 100%"
          >
            <el-table-column prop="title" label="Tiêu đề bài thi" min-width="200">
              <template #default="{ row }">
                <span class="exam-title-cell" @click="navigateToExamGrading(row.examId)">
                  {{ row.title }}
                </span>
                <div class="sub-cell-text">{{ row.courseSectionName }}</div>
              </template>
            </el-table-column>

            <el-table-column prop="type" label="Loại" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="row.type === 'ESSAY' ? 'warning' : 'info'">
                  {{ row.type }}
                </el-tag>
              </template>
            </el-table-column>

            <el-table-column prop="status" label="Trạng thái" width="130">
              <template #default="{ row }">
                <el-tag size="small" :type="getStatusTagType(row.status)">
                  {{ row.status }}
                </el-tag>
              </template>
            </el-table-column>

            <el-table-column prop="totalAttempts" label="Số bài nộp" width="110" align="center" />

            <el-table-column prop="avgScore" label="Điểm TB" width="100" align="center">
              <template #default="{ row }">
                <strong v-if="row.avgScore != null" class="avg-score-val">{{ row.avgScore }}</strong>
                <span v-else>—</span>
              </template>
            </el-table-column>

            <el-table-column prop="createdAt" label="Ngày tạo" width="160">
              <template #default="{ row }">
                {{ formatDateTime(row.createdAt) }}
              </template>
            </el-table-column>

            <el-table-column label="Thao tác" width="160" align="center" fixed="right">
              <template #default="{ row }">
                <el-button size="small" type="primary" plain @click="navigateToExamGrading(row.examId)">
                  Chấm điểm
                </el-button>
              </template>
            </el-table-column>
          </el-table>

          <!-- Attendance Sessions Flat Table -->
          <el-table
            v-else
            :data="attendanceFlatData"
            stripe
            border
            style="width: 100%"
          >
            <el-table-column prop="sessionNo" label="Buổi" width="80" align="center">
              <template #default="{ row }">
                <strong>#{{ row.sessionNo }}</strong>
              </template>
            </el-table-column>

            <el-table-column prop="title" label="Tiêu đề buổi" min-width="180">
              <template #default="{ row }">
                <span class="session-title-cell" @click="navigateToSession(row.sessionId)">
                  {{ row.title || `Buổi điểm danh số ${row.sessionNo}` }}
                </span>
                <div class="sub-cell-text">{{ row.courseSectionName }}</div>
              </template>
            </el-table-column>

            <el-table-column prop="status" label="Trạng thái" width="120">
              <template #default="{ row }">
                <el-tag size="small" :type="getStatusTagType(row.status)">
                  {{ row.status }}
                </el-tag>
              </template>
            </el-table-column>

            <el-table-column prop="totalStudents" label="Sĩ số" width="90" align="center" />
            <el-table-column prop="presentCount" label="Có mặt" width="90" align="center">
              <template #default="{ row }">
                <span class="present-val">{{ row.presentCount }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="absentCount" label="Vắng" width="90" align="center">
              <template #default="{ row }">
                <span :class="{ 'absent-val': row.absentCount > 0 }">{{ row.absentCount }}</span>
              </template>
            </el-table-column>

            <el-table-column prop="sessionDate" label="Ngày học" width="130" align="center">
              <template #default="{ row }">
                {{ row.sessionDate || '—' }}
              </template>
            </el-table-column>

            <el-table-column label="Thao tác" width="150" align="center" fixed="right">
              <template #default="{ row }">
                <el-button size="small" type="primary" plain @click="navigateToSession(row.sessionId)">
                  Xem chi tiết
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { Grid, Menu, Refresh } from '@element-plus/icons-vue';
import PageHeader from '@/components/ui/PageHeader.vue';
import {
  getExamHistoryTree,
  getExamHistoryFlat,
  getAttendanceHistoryTree,
  getAttendanceHistoryFlat,
  type HistoryTreeNode,
  type ExamHistoryItemDto,
  type AttendanceHistoryItemDto,
} from '@/api/history';
import dayjs from 'dayjs';

const router = useRouter();

const activeTab = ref<'EXAMS' | 'ATTENDANCE'>('EXAMS');
const viewMode = ref<'tree' | 'flat'>('tree');
const loading = ref(false);

const searchQuery = ref('');
const dateRange = ref<[string, string] | null>(null);

const treeData = ref<HistoryTreeNode[]>([]);
const examFlatData = ref<ExamHistoryItemDto[]>([]);
const attendanceFlatData = ref<AttendanceHistoryItemDto[]>([]);

let debounceTimeout: any = null;
let currentRequestId = 0;

const isDataEmpty = computed(() => {
  if (viewMode.value === 'tree') return treeData.value.length === 0;
  if (activeTab.value === 'EXAMS') return examFlatData.value.length === 0;
  return attendanceFlatData.value.length === 0;
});

// S13: Tự động tải lại dữ liệu khi chuyển đổi giữa chế độ Cây và Bảng
watch(viewMode, () => {
  loadData();
});

function debouncedSearch() {
  clearTimeout(debounceTimeout);
  debounceTimeout = setTimeout(() => {
    loadData();
  }, 350);
}

function handleTabChange() {
  loadData();
}

function resetFilters() {
  searchQuery.value = '';
  dateRange.value = null;
  loadData();
}

async function loadData() {
  const reqId = ++currentRequestId;
  loading.value = true;
  const from = dateRange.value ? dateRange.value[0] : undefined;
  const to = dateRange.value ? dateRange.value[1] : undefined;
  const q = searchQuery.value.trim() || undefined;

  try {
    if (activeTab.value === 'EXAMS') {
      if (viewMode.value === 'tree') {
        const res = await getExamHistoryTree({ from, to, q });
        if (reqId === currentRequestId) treeData.value = res;
      } else {
        const res = await getExamHistoryFlat({ from, to, q });
        if (reqId === currentRequestId) examFlatData.value = res;
      }
    } else {
      if (viewMode.value === 'tree') {
        const res = await getAttendanceHistoryTree({ from, to, q });
        if (reqId === currentRequestId) treeData.value = res;
      } else {
        const res = await getAttendanceHistoryFlat({ from, to, q });
        if (reqId === currentRequestId) attendanceFlatData.value = res;
      }
    }
  } catch (err: any) {
    if (reqId === currentRequestId) {
      ElMessage.error(err.response?.data?.message || 'Không thể tải dữ liệu lịch sử');
    }
  } finally {
    if (reqId === currentRequestId) {
      loading.value = false;
    }
  }
}

function getStatusTagType(status: string) {
  switch (status) {
    case 'FINALIZED':
      return 'success';
    case 'RUNNING':
    case 'OPEN':
      return 'primary';
    case 'GRADING':
    case 'REVIEW':
      return 'warning';
    case 'ENDED':
      return 'info';
    default:
      return 'info';
  }
}

function formatDateTime(dt?: string) {
  return dt ? dayjs(dt).format('HH:mm DD/MM/YYYY') : '—';
}

function navigateToExamGrading(examId: number) {
  router.push(`/exams/${examId}/grading`);
}

function navigateToSession(sessionId: number) {
  router.push(`/attendance/${sessionId}`);
}

onMounted(() => {
  loadData();
});
</script>

<style scoped lang="scss">
.history-page {
  padding-bottom: 40px;
}

.history-content {
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  max-width: var(--content-max);
}

.history-tabs {
  :deep(.el-tabs__item) {
    font-size: 15px;
    font-weight: 600;
  }
}

.filter-toolbar {
  padding: 14px 18px;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  display: flex;
  justify-content: space-between;
  align-items: center;

  .filter-inputs {
    display: flex;
    gap: 12px;
    align-items: center;
  }
}

.view-container {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  padding: 20px;
  min-height: 480px;
}

.tree-wrapper {
  .history-tree {
    background: transparent;

    :deep(.el-tree-node__content) {
      height: auto;
      padding: 6px 0;
      border-radius: var(--r-sm);
      &:hover {
        background: rgba(30, 200, 200, 0.05);
      }
    }
  }

  .tree-node-item {
    display: flex;
    justify-content: space-between;
    align-items: center;
    width: 100%;
    padding-right: 16px;

    .node-left {
      display: flex;
      align-items: center;
      gap: 10px;

      .type-icon {
        font-size: 16px;
      }

      .node-label {
        font-size: 14px;
        color: var(--c-text-primary);
      }

      .node-status-tag {
        font-size: 11px;
      }
    }

    &.node-faculty .node-label {
      font-weight: 700;
      font-size: 15px;
      color: var(--c-primary);
    }

    &.node-class .node-label {
      font-weight: 600;
      color: var(--c-text-primary);
    }

    &.node-subject .node-label {
      font-weight: 500;
      color: var(--c-text-secondary);
    }

    .node-right {
      display: flex;
      align-items: center;
      gap: 12px;

      .meta-badge {
        font-size: 12px;
        background: var(--c-bg);
        border: 1px solid var(--c-border);
        padding: 2px 8px;
        border-radius: 4px;
        color: var(--c-text-secondary);

        &.score {
          border-color: rgba(34, 197, 94, 0.4);
          color: #16a34a;
          strong { font-weight: 700; }
        }
      }
    }
  }
}

.flat-table-wrapper {
  .exam-title-cell,
  .session-title-cell {
    font-weight: 600;
    color: var(--c-primary);
    cursor: pointer;
    &:hover {
      text-decoration: underline;
    }
  }

  .sub-cell-text {
    font-size: 12px;
    color: var(--c-text-muted);
    margin-top: 2px;
  }

  .avg-score-val {
    color: var(--c-primary);
  }

  .present-val {
    color: var(--c-success);
    font-weight: 600;
  }

  .absent-val {
    color: var(--c-danger);
    font-weight: 600;
  }
}
</style>
