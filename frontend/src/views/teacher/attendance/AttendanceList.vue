<template>
  <div class="attendance-list-view">
    <PageHeader title="Điểm danh QR" description="Tất cả buổi điểm danh theo lớp học phần. Bấm Vào phòng để đặt vị trí, mở QR và xem tổng hợp chuyên cần">
      <template #actions>
        <el-button type="success" @click="openCreateModal()">
          <el-icon><Plus /></el-icon>
          <span>Tạo buổi điểm danh</span>
        </el-button>
      </template>
    </PageHeader>

    <div class="content-body">
      <!-- Bộ lọc đa chiều: môn học - học kỳ - khóa - lớp - buổi -->
      <div class="filter-bar">
        <el-select
          v-model="filters.subjectId"
          placeholder="Môn học"
          clearable
          filterable
          style="width: 240px"
          no-data-text="Không có môn học phù hợp"
          @change="schedule"
        >
          <el-option
            v-for="sub in options.subjects || []"
            :key="sub.id"
            :label="`${sub.name} (${sub.code})`"
            :value="sub.id"
          />
        </el-select>
        <el-select
          v-model="filters.term"
          placeholder="Học kỳ"
          clearable
          style="width: 210px"
          no-data-text="Không có học kỳ phù hợp"
          @change="schedule"
        >
          <el-option
            v-for="t in options.terms || []"
            :key="t"
            :label="formatTerm(t)"
            :value="t"
          />
        </el-select>
        <el-select
          v-model="filters.cohort"
          placeholder="Khóa"
          clearable
          style="width: 150px"
          no-data-text="Không có khóa phù hợp"
          @change="schedule"
        >
          <el-option
            v-for="co in options.cohorts || []"
            :key="co.id"
            :label="co.name"
            :value="co.id"
          />
        </el-select>
        <el-select
          v-model="filters.classId"
          placeholder="Lớp"
          clearable
          filterable
          style="width: 210px"
          no-data-text="Không có lớp phù hợp"
          @change="schedule"
        >
          <el-option
            v-for="c in options.classes || []"
            :key="c.id"
            :label="`${c.name} (${c.code})`"
            :value="c.id"
          />
        </el-select>
        <el-select
          v-model="filters.sessionNo"
          placeholder="Buổi"
          clearable
          filterable
          style="width: 140px"
          no-data-text="Không có buổi phù hợp"
          @change="schedule"
        >
          <el-option
            v-for="no in options.sessionNos || []"
            :key="no"
            :label="`Buổi ${no}`"
            :value="no"
          />
        </el-select>
        <el-button :disabled="!hasActiveFilter" @click="clearFilters">Xóa bộ lọc</el-button>
      </div>

      <DataTable
        :total="filteredSessions.length"
        :itemsCount="filteredSessions.length"
        :loading="loading"
        searchable
        search-placeholder="Tìm theo môn, lớp, tiêu đề buổi..."
        @search="searchKeyword = $event"
      >
        <template #filters>
          <el-radio-group v-model="statusFilter" size="small">
            <el-radio-button label="ALL">Tất cả ({{ sessions.length }})</el-radio-button>
            <el-radio-button label="OPEN">Đang mở</el-radio-button>
            <el-radio-button label="REVIEW">Rà soát</el-radio-button>
            <el-radio-button label="FINALIZED">Đã chốt</el-radio-button>
            <el-radio-button label="DRAFT">Bản nháp</el-radio-button>
          </el-radio-group>
        </template>

        <el-table
          v-loading="loading"
          :data="filteredSessions"
          style="width: 100%"
          row-key="id"
          stripe
        >
          <el-table-column label="Môn học" min-width="200">
            <template #default="{ row }">
              <div class="course-cell">
                <span class="course-title">{{ row.subjectName || '—' }}</span>
                <span class="course-sub">{{ row.subjectCode }}</span>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="Lớp học phần" min-width="190">
            <template #default="{ row }">
              <div class="course-cell">
                <span class="course-title">{{ row.className || '—' }}</span>
                <span class="course-sub">{{ formatTerm(row.term) }}</span>
              </div>
            </template>
          </el-table-column>

          <el-table-column prop="sessionNo" label="Buổi số" width="110" align="center">
            <template #default="{ row }">
              <span class="session-no-badge">#{{ row.sessionNo }}/{{ row.totalSessions ?? '?' }}</span>
            </template>
          </el-table-column>

          <el-table-column prop="title" label="Tiêu đề buổi học" min-width="220">
            <template #default="{ row }">
              <div class="session-cell">
                <span class="session-title-text">{{ row.title }}</span>
                <span class="session-meta-text">
                  <span v-if="row.geoRequired && row.geoLat != null" class="geo-indicator">📍 R = {{ row.geoRadiusM }}m</span>
                  <span v-else-if="row.geoRequired" class="no-geo">⚠ Chưa đặt vị trí</span>
                  <span v-if="row.lateAfter" class="time-indicator">⏰ Trễ sau {{ formatTime(row.lateAfter) }}</span>
                </span>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="Thống kê có mặt" min-width="200">
            <template #default="{ row }">
              <div class="stats-mini-row">
                <el-tooltip content="Có mặt đúng giờ">
                  <span class="stat-tag stat-tag--green">
                    <span class="dot"></span> {{ row.presentCount || 0 }}
                  </span>
                </el-tooltip>
                <el-tooltip content="Đi trễ">
                  <span class="stat-tag stat-tag--orange">
                    <span class="dot"></span> {{ row.lateCount || 0 }}
                  </span>
                </el-tooltip>
                <el-tooltip content="Vắng không phép">
                  <span class="stat-tag stat-tag--red">
                    <span class="dot"></span> {{ row.unexcusedCount || 0 }}
                  </span>
                </el-tooltip>
                <el-tooltip v-if="row.pendingCount > 0" content="Chờ giảng viên duyệt (thiếu GPS)">
                  <span class="stat-tag stat-tag--yellow">
                    <span class="dot"></span> {{ row.pendingCount }}
                  </span>
                </el-tooltip>
              </div>
            </template>
          </el-table-column>

          <el-table-column prop="status" label="Trạng thái" width="130" align="center">
            <template #default="{ row }">
              <span class="status-pill" :class="`status-pill--${getStatusColor(row.status)}`">
                <span class="status-pill__dot"></span>
                {{ getStatusLabel(row.status) }}
              </span>
            </template>
          </el-table-column>

          <el-table-column label="Hành động" width="230" fixed="right">
            <template #default="{ row }">
              <div class="actions-cell">
                <el-button
                  size="small"
                  type="primary"
                  plain
                  @click="$router.push(`/attendance/${row.id}`)"
                >
                  Vào phòng
                </el-button>

                <el-button
                  v-if="row.status === 'OPEN'"
                  size="small"
                  type="success"
                  plain
                  @click="$router.push(`/attendance/${row.id}/present`)"
                >
                  Chiếu
                </el-button>

                <el-button
                  v-if="row.status === 'DRAFT'"
                  size="small"
                  type="success"
                  @click="handleQuickOpen(row)"
                >
                  Mở
                </el-button>

                <el-dropdown trigger="click">
                  <el-button size="small" circle text>
                    <el-icon><MoreFilled /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item @click="handleExportRowSession(row, 'xlsx')">
                        <el-icon><Document /></el-icon> Xuất Excel (.xlsx)
                      </el-dropdown-item>
                      <el-dropdown-item @click="handleExportRowSession(row, 'docx')">
                        <el-icon><DocumentCopy /></el-icon> Xuất Word (.docx)
                      </el-dropdown-item>
                      <el-dropdown-item @click="handleExportRowSession(row, 'pdf')">
                        <el-icon><Tickets /></el-icon> Xuất PDF (.pdf)
                      </el-dropdown-item>
                      <el-dropdown-item
                        v-if="row.status === 'FINALIZED'"
                        divided
                        @click="handleUnlockPrompt(row)"
                      >
                        <el-icon><Unlock /></el-icon> Mở khoá buổi
                      </el-dropdown-item>
                      <el-dropdown-item
                        v-if="row.status !== 'FINALIZED'"
                        divided
                        style="color: var(--c-danger)"
                        @click="handleDelete(row)"
                      >
                        <el-icon><Delete /></el-icon> Xoá buổi
                      </el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </DataTable>
    </div>

    <!-- Modal Tạo Buổi Điểm Danh -->
    <el-dialog
      v-model="createModalVisible"
      title="Tạo buổi điểm danh mới"
      width="560px"
      destroy-on-close
    >
      <el-form
        ref="createFormRef"
        :model="createForm"
        :rules="createRules"
        label-position="top"
      >
        <el-form-item label="Lớp học phần" prop="courseSectionId">
          <el-select
            v-model="createForm.courseSectionId"
            placeholder="Chọn lớp học phần (môn — lớp — học kỳ)"
            style="width: 100%"
            filterable
            @change="handleSectionChange"
          >
            <el-option
              v-for="cs in courseSections"
              :key="cs.id"
              :label="`${cs.subjectCode} — ${cs.subjectName} · ${cs.className} · ${formatTerm(cs.term)}`"
              :value="cs.id"
            />
          </el-select>
          <div v-if="courseSections.length === 0" class="create-hint">
            Chưa có lớp học phần nào. Vào <strong>Môn học</strong> → <strong>Thêm lớp dạy</strong> để tạo trước.
          </div>
        </el-form-item>

        <el-form-item label="Tiêu đề buổi học" prop="title">
          <el-input v-model="createForm.title" placeholder="VD: Buổi 1: Giới thiệu môn học" />
        </el-form-item>

        <div class="form-row-2">
          <el-form-item
            :label="selectedSection ? `Buổi số (thứ tự / tổng ${selectedSection.totalSessions})` : 'Buổi số (thứ tự)'"
            prop="sessionNo"
          >
            <el-input-number
              v-model="createForm.sessionNo"
              :min="1"
              :max="selectedSection?.totalSessions || 100"
              style="width: 100%"
              @change="handleSessionNoChange"
            />
          </el-form-item>

          <el-form-item label="Tính đi muộn sau giờ" prop="lateAfter">
            <el-time-picker
              v-model="createForm.lateAfter"
              format="HH:mm"
              placeholder="Chọn giờ"
              style="width: 100%"
            />
          </el-form-item>
        </div>

        <el-divider content-position="left">Cấu hình định vị GPS (Geofence)</el-divider>

        <el-form-item>
          <el-checkbox v-model="createForm.geoRequired">
            Bắt buộc bật định vị GPS khi quét mã QR
          </el-checkbox>
          <div v-if="createForm.geoRequired" class="create-hint" style="width: 100%">
            Vị trí không lưu theo lớp học phần (mỗi buổi có thể học phòng khác). Sau khi tạo, vào <strong>Vào phòng → Vị trí</strong> để lấy GPS của buổi này trước khi mở QR.
          </div>
        </el-form-item>

        <div v-if="createForm.geoRequired">
          <el-form-item :label="`Bán kính cho phép: ${createForm.geoRadiusM} mét`">
            <el-slider v-model="createForm.geoRadiusM" :min="10" :max="200" :step="5" show-stops />
          </el-form-item>
        </div>
      </el-form>

      <template #footer>
        <el-button @click="createModalVisible = false">Huỷ</el-button>
        <el-button type="success" :loading="creating" @click="handleCreateSession">
          Tạo buổi
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import PageHeader from '@/components/ui/PageHeader.vue';
import DataTable from '@/components/ui/DataTable.vue';
import {
  Plus, MoreFilled, Unlock, Delete,
  Document, DocumentCopy, Tickets
} from '@element-plus/icons-vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { catalogApi, type CourseSectionItem } from '@/api/catalog';
import { attendanceApi, type AttendanceSessionDto } from '@/api/attendance';
import { useFacetFilters } from '@/composables/useFacetFilters';
import { formatTerm } from '@/utils/term';
import dayjs from 'dayjs';

const route = useRoute();
const router = useRouter();

const courseSections = ref<CourseSectionItem[]>([]);
const sessions = ref<AttendanceSessionDto[]>([]);
const searchKeyword = ref('');
const statusFilter = ref('ALL');

// Lọc đa chiều: môn học ↔ học kỳ ↔ khóa ↔ lớp ↔ buổi
const { filters, options, loading, hasActiveFilter, refresh, schedule, clearFilters } = useFacetFilters<{
  subjectId: number | undefined;
  term: string | undefined;
  cohort: number | undefined;
  classId: number | undefined;
  sessionNo: number | undefined;
}>({
  initial: {
    subjectId: undefined,
    term: undefined,
    cohort: undefined,
    classId: undefined,
    sessionNo: undefined,
  },
  allowed: {
    subjectId: (o) => o.subjects?.map((s) => s.id),
    term: (o) => o.terms,
    cohort: (o) => o.cohorts?.map((c) => c.id),
    classId: (o) => o.classes?.map((c) => c.id),
    sessionNo: (o) => o.sessionNos,
  },
  fetchOptions: async (f, signal) => (await attendanceApi.getFilterOptions(f, signal)).data,
  fetchList: async (f, signal) => {
    const res = await attendanceApi.getSessions(f, signal);
    sessions.value = res.data;
  },
  onError: (err: any) => ElMessage.error(err.message || 'Lỗi khi tải danh sách buổi điểm danh'),
});

async function handleExportRowSession(row: AttendanceSessionDto, format: 'xlsx' | 'docx' | 'pdf') {
  try {
    await attendanceApi.exportSession(row.id, format);
    ElMessage.success(`Đã xuất báo cáo buổi ${row.sessionNo} (${format.toUpperCase()}) thành công`);
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi xuất báo cáo buổi');
  }
}

// Create modal
const createModalVisible = ref(false);
const creating = ref(false);
const createFormRef = ref();
const createForm = ref({
  courseSectionId: undefined as number | undefined,
  title: '',
  sessionNo: 1,
  lateAfter: null as Date | null,
  geoRequired: true,
  geoRadiusM: 20,
});
// true khi người dùng đã tự sửa tiêu đề -> không tự ghi đè "Buổi n"
const titleTouched = ref(false);

const createRules = {
  courseSectionId: [{ required: true, message: 'Vui lòng chọn lớp học phần', trigger: 'change' }],
  title: [{ required: true, message: 'Vui lòng nhập tiêu đề buổi học', trigger: 'blur' }],
};

const selectedSection = computed(() =>
  courseSections.value.find((c: CourseSectionItem) => c.id === createForm.value.courseSectionId)
);

const filteredSessions = computed(() => {
  const kw = searchKeyword.value.trim().toLowerCase();
  return sessions.value.filter((s) => {
    const matchStatus = statusFilter.value === 'ALL' || s.status === statusFilter.value;
    const matchKw =
      !kw ||
      (s.title || '').toLowerCase().includes(kw) ||
      (s.subjectName || '').toLowerCase().includes(kw) ||
      (s.subjectCode || '').toLowerCase().includes(kw) ||
      (s.className || '').toLowerCase().includes(kw) ||
      String(s.sessionNo).includes(kw);
    return matchStatus && matchKw;
  });
});

async function loadCourseSections() {
  try {
    const res = await catalogApi.getAllCourseSections();
    courseSections.value = res.data;
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi tải danh sách lớp học phần');
  }
}

function loadSessions() {
  return refresh();
}

function nextSessionNo(courseSectionId: number) {
  const nos = sessions.value.filter((s) => s.courseSectionId === courseSectionId).map((s) => s.sessionNo);
  return (nos.length > 0 ? Math.max(...nos) : 0) + 1;
}

function openCreateModal(courseSectionId?: number) {
  titleTouched.value = false;
  createForm.value = {
    courseSectionId,
    title: '',
    sessionNo: 1,
    lateAfter: null,
    geoRequired: true,
    geoRadiusM: 20,
  };
  if (courseSectionId) {
    void handleSectionChange(courseSectionId);
  }
  createModalVisible.value = true;
}

async function handleSectionChange(csId: number) {
  let no = nextSessionNo(csId);
  if (hasActiveFilter.value) {
    try {
      const res = await attendanceApi.getSessions({ courseSectionId: csId });
      const nos = res.data.map((s) => s.sessionNo);
      no = (nos.length > 0 ? Math.max(...nos) : 0) + 1;
    } catch {
      // fallback to local sessions
    }
  }
  if (createForm.value.courseSectionId !== csId) return;
  createForm.value.sessionNo = no;
  createForm.value.title = `Buổi ${no}`;
  titleTouched.value = false;
}

function handleSessionNoChange(no: number | undefined) {
  if (no && !titleTouched.value && /^Buổi \d+$/.test(createForm.value.title)) {
    createForm.value.title = `Buổi ${no}`;
  }
}

async function handleCreateSession() {
  try {
    await createFormRef.value.validate();
  } catch {
    return;
  }

  creating.value = true;
  try {
    let lateAfterIso: string | undefined = undefined;
    if (createForm.value.lateAfter) {
      const d = dayjs(createForm.value.lateAfter);
      const today = dayjs();
      lateAfterIso = today.hour(d.hour()).minute(d.minute()).second(0).format('YYYY-MM-DDTHH:mm:ss');
    }

    const res = await attendanceApi.createSession({
      courseSectionId: createForm.value.courseSectionId!,
      title: createForm.value.title,
      sessionNo: createForm.value.sessionNo,
      lateAfter: lateAfterIso,
      geoRequired: createForm.value.geoRequired,
      geoRadiusM: createForm.value.geoRadiusM,
    });

    ElMessage.success('Tạo buổi điểm danh thành công');
    createModalVisible.value = false;
    if (createForm.value.geoRequired) {
      // Vào thẳng phòng để đặt vị trí GPS của buổi này
      router.push({ path: `/attendance/${res.data.id}`, query: { setLocation: '1' } });
    } else {
      await loadSessions();
    }
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi tạo buổi điểm danh');
  } finally {
    creating.value = false;
  }
}

async function handleQuickOpen(row: AttendanceSessionDto) {
  // Buổi cần GPS mà chưa đặt vị trí -> vào phòng để lấy toạ độ trước
  if (row.geoRequired && (row.geoLat == null || row.geoLng == null)) {
    ElMessage.info('Buổi này chưa có vị trí. Hãy đặt vị trí GPS trước khi mở QR.');
    router.push({ path: `/attendance/${row.id}`, query: { setLocation: '1' } });
    return;
  }
  try {
    await attendanceApi.openSession(row.id);
    ElMessage.success(`Đã mở điểm danh Buổi ${row.sessionNo}`);
    await loadSessions();
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi mở buổi điểm danh');
  }
}

async function handleUnlockPrompt(row: AttendanceSessionDto) {
  try {
    const { value: reason } = await ElMessageBox.prompt(
      'Vui lòng nhập lý do mở khoá buổi điểm danh đã chốt (để ghi vào nhật ký kiểm toán):',
      'Mở khoá buổi điểm danh',
      {
        confirmButtonText: 'Mở khoá',
        cancelButtonText: 'Huỷ',
        inputPattern: /.+/,
        inputErrorMessage: 'Bắt buộc nhập lý do mở khoá',
      }
    );
    if (reason) {
      await attendanceApi.unlockSession(row.id, reason);
      ElMessage.success('Đã mở khoá buổi điểm danh và chuyển về trạng thái rà soát');
      await loadSessions();
    }
  } catch {
    // cancelled
  }
}

async function handleDelete(row: AttendanceSessionDto) {
  try {
    await ElMessageBox.confirm(
      `Bạn có chắc muốn xoá buổi số ${row.sessionNo}: "${row.title}"?`,
      'Xác nhận xoá buổi điểm danh',
      { confirmButtonText: 'Xoá', cancelButtonText: 'Huỷ', type: 'warning' }
    );
    await attendanceApi.deleteSession(row.id);
    ElMessage.success('Đã xoá buổi điểm danh');
    await loadSessions();
  } catch {
    // cancelled
  }
}

function getStatusColor(status: string) {
  if (status === 'OPEN') return 'success';
  if (status === 'REVIEW') return 'warning';
  if (status === 'FINALIZED') return 'info';
  return 'draft';
}

function getStatusLabel(status: string) {
  if (status === 'OPEN') return 'Đang mở';
  if (status === 'REVIEW') return 'Rà soát';
  if (status === 'FINALIZED') return 'Đã chốt';
  if (status === 'DRAFT') return 'Bản nháp';
  return status;
}

function formatTime(dt: string) {
  return dayjs(dt).format('HH:mm');
}

onMounted(async () => {
  await Promise.all([loadCourseSections(), loadSessions()]);
  // Từ menu "Tạo nhanh" (?action=new) hoặc link kèm courseSectionId
  const csId = route.query.courseSectionId ? Number(route.query.courseSectionId) : undefined;
  if (route.query.action === 'new' || csId) {
    openCreateModal(csId);
  }
});
</script>

<style scoped lang="scss">
.content-body {
  padding: 24px;
  max-width: var(--content-max);
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.filter-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
}

.filter-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  padding: 16px 20px;
}

.filter-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 16px;
}

.filter-group {
  display: flex;
  align-items: center;
  gap: 12px;

  .filter-label {
    font-weight: 600;
    color: var(--c-text-2);
    font-size: 14px;
  }

  .section-select {
    min-width: 380px;
  }
}

.section-badge-info {
  display: flex;
  align-items: center;
  gap: 12px;
}

.session-no-badge {
  font-family: var(--font-mono);
  font-weight: 700;
  color: var(--c-primary);
  background: var(--c-primary-soft);
  padding: 4px 8px;
  border-radius: var(--r-sm);
}

.session-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;

  .session-title-text {
    font-weight: 600;
    color: var(--c-text);
  }

  .session-meta-text {
    display: flex;
    gap: 10px;
    font-size: 12px;
    color: var(--c-text-3);

    .geo-indicator {
      color: var(--c-violet);
    }
  }
}

.stats-mini-row {
  display: flex;
  gap: 8px;
  align-items: center;

  .stat-tag {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    padding: 2px 8px;
    border-radius: var(--r-pill);
    font-size: 12px;
    font-weight: 600;

    .dot {
      width: 6px;
      height: 6px;
      border-radius: 50%;
    }

    &--green {
      background: var(--c-success-soft);
      color: var(--c-success-600);
      .dot { background: var(--c-success-600); }
    }

    &--orange {
      background: var(--c-orange-soft);
      color: var(--c-orange);
      .dot { background: var(--c-orange); }
    }

    &--red {
      background: var(--c-danger-soft);
      color: var(--c-danger-600);
      .dot { background: var(--c-danger-600); }
    }

    &--yellow {
      background: var(--c-warning-soft);
      color: var(--c-warning-600);
      .dot { background: var(--c-warning-600); }
    }
  }
}

.actions-cell {
  display: flex;
  align-items: center;
  gap: 6px;
}

.form-row-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.course-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;

  .course-title {
    font-weight: 600;
    color: var(--c-text);
  }

  .course-sub {
    font-size: 12px;
    color: var(--c-text-3);
  }
}

.no-geo {
  color: var(--c-orange);
  font-weight: 600;
}

.create-hint {
  font-size: 12px;
  color: var(--c-text-3);
  margin-top: 4px;
}
</style>
