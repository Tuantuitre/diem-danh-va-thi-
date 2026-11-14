<template>
  <div class="face-mgmt-page">
    <div class="page-header">
      <div>
        <h1 class="page-title">Khuôn mặt, Thiết bị &amp; Lịch sử Rà soát</h1>
        <p class="page-sub">
          Hệ thống tự động so khớp — tuyệt đối không trả hoặc hiển thị ảnh/vector khuôn mặt. Khi sinh viên đổi máy so với lần đầu, hệ thống chỉ ghi nhận cảnh báo thông tin (trừ sinh viên đang miễn quét mặt thì cần giảng viên mở khoá).
        </p>
      </div>

      <div class="header-actions">
        <el-select
          v-model="selectedSectionId"
          placeholder="Chọn lớp học phần..."
          style="width: 340px"
          @change="loadAll"
        >
          <el-option
            v-for="sec in sections"
            :key="sec.id"
            :label="`${sec.subjectName} — ${sec.className} (${sec.term || 'HK'})`"
            :value="sec.id"
          />
        </el-select>
      </div>
    </div>

    <!-- Read-only Banner when Class is COMPLETED (B7 / R12.4) -->
    <el-alert
      v-if="isReadOnly"
      type="info"
      show-icon
      :closable="false"
      class="readonly-banner"
      title="Lớp dạy đã hoàn thành (COMPLETED) — Chế độ Chỉ đọc"
      description="Màn rà soát vẫn mở để giảng viên tra cứu lại thiết bị dùng và kết quả quét mặt của từng buổi học / đề thi khi sinh viên thắc mắc sau học kỳ, nhưng không thể chỉnh sửa hay đặt lại dữ liệu."
    />

    <el-card shadow="never" class="table-card" v-loading="loading">
      <el-tabs v-model="activeTab">
        <!-- TAB 1: Quản lý trạng thái khuôn mặt & thiết bị -->
        <el-tab-pane label="1. Hồ sơ Khuôn mặt & Miễn quét" name="overview">
          <el-table :data="students" stripe>
            <el-table-column prop="studentCode" label="MSSV" width="130" />
            <el-table-column prop="fullName" label="Họ và tên" min-width="180" />

            <el-table-column label="Trạng thái khuôn mặt" width="210">
              <template #default="{ row }">
                <el-tag v-if="row.profileStatus === 'ENROLLED'" type="success" size="small">
                  Đã đăng ký ({{ row.enrolledSource === 'FIRST_EXAM' ? 'Ca thi' : 'Điểm danh' }})
                </el-tag>
                <el-tag v-else-if="row.profileStatus === 'EXEMPT'" type="warning" size="small">
                  Đang được miễn quét
                </el-tag>
                <el-tag v-else type="info" size="small">Chưa đăng ký</el-tag>
              </template>
            </el-table-column>

            <el-table-column label="Chi tiết miễn quét" min-width="200">
              <template #default="{ row }">
                <div v-if="row.profileStatus === 'EXEMPT'">
                  <el-tag type="warning" size="small">
                    Phạm vi: {{ formatScope(row.exemptionScope) }}
                  </el-tag>
                  <div class="exempt-reason">{{ row.exemptionReason }}</div>
                </div>
                <span v-else class="text-muted">Không miễn</span>
              </template>
            </el-table-column>

            <el-table-column label="Thiết bị đã dùng" width="180">
              <template #default="{ row }">
                <el-tag :type="row.devices?.length > 1 ? 'warning' : 'info'" size="small">
                  {{ row.devices?.length || 0 }} thiết bị
                  <span v-if="row.devices?.length > 1"> (Đã đổi máy)</span>
                </el-tag>
              </template>
            </el-table-column>

            <el-table-column label="Thao tác" min-width="320" align="right">
              <template #default="{ row }">
                <el-button
                  v-if="row.profileStatus === 'ENROLLED' || (row.devices && row.devices.length > 0)"
                  size="small"
                  type="warning"
                  plain
                  :disabled="isReadOnly"
                  @click="handleResetFaceAndDevices(row)"
                >
                  Reset ảnh &amp; thiết bị
                </el-button>

                <el-button
                  v-if="row.profileStatus !== 'EXEMPT'"
                  size="small"
                  type="primary"
                  plain
                  :disabled="isReadOnly"
                  @click="openExemptionDialog(row)"
                >
                  Miễn quét
                </el-button>
                <el-button
                  v-else
                  size="small"
                  type="info"
                  plain
                  :disabled="isReadOnly"
                  @click="handleRemoveExemption(row)"
                >
                  Bỏ miễn
                </el-button>

                <el-button size="small" @click="openStudentDetailDrawer(row.studentCode)">
                  Chi tiết &amp; Các bài thi
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- TAB 2: Ma trận lịch sử rà soát Điểm danh tăng dần theo buổi (B7 / R12.1) -->
        <el-tab-pane label="2. Lịch sử rà soát Điểm danh (Theo buổi)" name="attendance">
          <div class="matrix-legend">
            <el-tag size="small" type="success">Khớp / ĐK mới</el-tag>
            <el-tag size="small" type="danger">Không khớp / Thiếu quét</el-tag>
            <el-tag size="small" type="warning">Miễn quét / Đổi thiết bị lần đầu</el-tag>
            <span class="legend-hint">Bấm vào dòng sinh viên để mở ngăn kéo chi tiết điểm danh &amp; các bài thi.</span>
          </div>

          <el-table
            :data="reviewHistory?.students || []"
            border
            stripe
            size="small"
            @row-click="(r: StudentReviewRowDto) => openStudentDetailDrawer(r.studentCode)"
          >
            <el-table-column prop="studentCode" label="MSSV" width="120" fixed />
            <el-table-column prop="fullName" label="Họ và tên" width="170" fixed />
            <el-table-column
              v-for="sess in reviewHistory?.sessions || []"
              :key="sess.sessionId"
              :label="`Buổi ${sess.sessionNo}`"
              min-width="145"
              align="center"
            >
              <template #default="{ row }">
                <div v-if="row.sessionCells && row.sessionCells[sess.sessionId]" class="review-cell">
                  <div>
                    <el-tag :type="faceStatusTagType(row.sessionCells[sess.sessionId].faceStatus)" size="small">
                      {{ formatFaceStatus(row.sessionCells[sess.sessionId].faceStatus) }}
                    </el-tag>
                  </div>
                  <div class="cell-sub">
                    <span>{{ formatDeviceClass(row.sessionCells[sess.sessionId].deviceClass) }}</span>
                    <el-tag
                      v-if="row.sessionCells[sess.sessionId].deviceChanged"
                      type="warning"
                      size="small"
                      effect="plain"
                      class="mini-tag"
                    >
                      Đổi máy
                    </el-tag>
                    <el-tag
                      v-if="row.sessionCells[sess.sessionId].deviceDup"
                      type="danger"
                      size="small"
                      effect="plain"
                      class="mini-tag"
                    >
                      Trùng máy
                    </el-tag>
                  </div>
                </div>
                <span v-else class="text-muted">—</span>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- TAB 3: Lịch sử rà soát theo từng Đề thi (B7 / R12.2) -->
        <el-tab-pane label="3. Lịch sử rà soát Thi (Theo đề)" name="exams">
          <el-empty
            v-if="!reviewHistory?.exams || reviewHistory.exams.length === 0"
            description="Lớp học phần này chưa có đề thi nào"
          />
          <div v-else>
            <el-table
              :data="reviewHistory.students"
              border
              stripe
              size="small"
              @row-click="(r: StudentReviewRowDto) => openStudentDetailDrawer(r.studentCode)"
            >
              <el-table-column prop="studentCode" label="MSSV" width="120" fixed />
              <el-table-column prop="fullName" label="Họ và tên" width="175" fixed />
              <el-table-column
                v-for="ex in reviewHistory.exams"
                :key="ex.examId"
                :label="ex.title"
                min-width="210"
                align="center"
              >
                <template #default="{ row }">
                  <div v-if="row.examCells && row.examCells[ex.examId]" class="review-cell">
                    <div>
                      <el-tag :type="faceStatusTagType(row.examCells[ex.examId].faceStatus)" size="small">
                        Vào thi: {{ formatFaceStatus(row.examCells[ex.examId].faceStatus) }}
                      </el-tag>
                    </div>
                    <div class="cell-sub">
                      <span>{{ formatDeviceClass(row.examCells[ex.examId].deviceClass) }}</span>
                      <el-tag
                        v-if="row.examCells[ex.examId].deviceChanged"
                        type="warning"
                        size="small"
                        effect="plain"
                        class="mini-tag"
                      >
                        Thiết bị đổi so với lần đầu
                      </el-tag>
                    </div>
                    <div v-if="row.examCells[ex.examId].recheckTotal > 0" class="cell-sub">
                      <el-tag
                        :type="row.examCells[ex.examId].recheckMismatchCount > 0 ? 'danger' : 'success'"
                        size="small"
                        effect="plain"
                      >
                        Quét lại: {{ row.examCells[ex.examId].recheckTotal }} lần
                        <span v-if="row.examCells[ex.examId].recheckMismatchCount > 0">
                          ({{ row.examCells[ex.examId].recheckMismatchCount }} lỗi)
                        </span>
                      </el-tag>
                    </div>
                  </div>
                  <span v-else class="text-muted">Chưa dự thi</span>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <!-- Hộp thoại cấp miễn kiểm khuôn mặt -->
    <el-dialog v-model="exemptionDialogVisible" title="Cấp miễn quét khuôn mặt (Hỏng camera / Ngoại lệ)" width="460px">
      <el-form label-position="top">
        <el-form-item label="Sinh viên">
          <strong>{{ activeStudent?.fullName }} ({{ activeStudent?.studentCode }})</strong>
        </el-form-item>
        <el-form-item label="Phạm vi miễn (mặc định chỉ trong buổi/đề hôm nay)">
          <el-radio-group v-model="exemptionForm.scope">
            <el-radio value="SESSION">Chỉ buổi/đề hôm nay (SESSION/EXAM)</el-radio>
            <el-radio value="SEMESTER">Đến khi bỏ miễn (UNTIL_REMOVED)</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="Lý do miễn (bắt buộc)" required>
          <el-input v-model="exemptionForm.reason" placeholder="VD: Điện thoại hỏng camera trước, giảng viên đã kiểm thẻ SV" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="exemptionDialogVisible = false">Huỷ</el-button>
        <el-button type="primary" :disabled="isReadOnly" @click="submitExemption">Lưu miễn quét</el-button>
      </template>
    </el-dialog>

    <!-- Ngăn kéo chi tiết từng sinh viên: Thiết bị + Điểm danh + Các bài thi (B7 / R12.3) -->
    <el-drawer
      v-model="detailDrawerVisible"
      :title="`Lịch sử rà soát: ${studentDetail?.fullName || ''} (${studentDetail?.studentCode || ''})`"
      size="640px"
    >
      <div v-if="studentDetail" class="drawer-body">
        <h3 class="drawer-section-title">1. Thiết bị đã ghi nhận ({{ studentDetail.devices.length }})</h3>
        <el-table :data="studentDetail.devices" stripe size="small" border>
          <el-table-column prop="deviceClass" label="Loại máy" width="100">
            <template #default="{ row }">{{ formatDeviceClass(row.deviceClass) }}</template>
          </el-table-column>
          <el-table-column prop="deviceIdShort" label="Mã thiết bị (rút gọn)" width="150" />
          <el-table-column prop="note" label="Ghi nhận" min-width="200" />
        </el-table>

        <h3 class="drawer-section-title">2. Lịch sử Điểm danh các buổi ({{ studentDetail.attendanceHistory.length }})</h3>
        <el-table :data="studentDetail.attendanceHistory" stripe size="small" border>
          <el-table-column label="Buổi" width="90">
            <template #default="{ row }">Buổi {{ row.sessionNo }}</template>
          </el-table-column>
          <el-table-column label="Điểm danh" width="110">
            <template #default="{ row }">{{ row.attendanceStatus }}</template>
          </el-table-column>
          <el-table-column label="Thiết bị" width="170">
            <template #default="{ row }">
              <span>{{ formatDeviceClass(row.deviceClass) }}</span>
              <el-tag v-if="row.deviceChanged" type="warning" size="small" class="mini-tag">
                Thiết bị đã thay đổi so với lần đầu
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="Quét khuôn mặt" min-width="140">
            <template #default="{ row }">
              <el-tag :type="faceStatusTagType(row.faceStatus)" size="small">
                {{ formatFaceStatus(row.faceStatus) }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>

        <h3 class="drawer-section-title">3. Các bài thi ({{ studentDetail.examHistory.length }})</h3>
        <el-empty v-if="studentDetail.examHistory.length === 0" description="Chưa có lượt thi nào" :image-size="60" />
        <el-table v-else :data="studentDetail.examHistory" stripe size="small" border>
          <el-table-column prop="examTitle" label="Đề thi" min-width="150" />
          <el-table-column label="Thiết bị dùng" width="175">
            <template #default="{ row }">
              <div>{{ formatDeviceClass(row.deviceClass) }}</div>
              <el-tag v-if="row.deviceChanged" type="warning" size="small" class="mini-tag">
                Thiết bị đã thay đổi so với lần đầu
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="Khuôn mặt (Vào thi & Quét lại)" min-width="195">
            <template #default="{ row }">
              <div>
                <el-tag :type="faceStatusTagType(row.faceStatus)" size="small">
                  Vào thi: {{ formatFaceStatus(row.faceStatus) }}
                </el-tag>
              </div>
              <div v-if="row.rechecks && row.rechecks.length > 0" class="recheck-list">
                <div v-for="(rc, idx) in row.rechecks" :key="rc.checkId" class="recheck-item">
                  Lần quét lại #{{ idx + 1 }}:
                  <el-tag :type="faceStatusTagType(rc.status)" size="small">
                    {{ formatFaceStatus(rc.status) }}
                  </el-tag>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="Điểm" width="85" align="center">
            <template #default="{ row }">
              {{ row.totalScore != null ? row.totalScore : '—' }}
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { api } from '@/api/client';
import {
  faceManagementApi,
  type StudentFaceOverviewDto,
  type CourseSectionReviewHistoryDto,
  type StudentReviewRowDto,
  type StudentDetailReviewDto,
} from '@/api/face';

interface CourseSectionBrief {
  id: number;
  subjectName: string;
  className: string;
  term?: string;
}

const sections = ref<CourseSectionBrief[]>([]);
const selectedSectionId = ref<number | undefined>(undefined);
const loading = ref(false);
const activeTab = ref<'overview' | 'attendance' | 'exams'>('overview');

const students = ref<StudentFaceOverviewDto[]>([]);
const reviewHistory = ref<CourseSectionReviewHistoryDto | null>(null);

const isReadOnly = computed(() => Boolean(reviewHistory.value?.readOnly));

const activeStudent = ref<StudentFaceOverviewDto | null>(null);
const exemptionDialogVisible = ref(false);
const exemptionForm = reactive<{ scope: 'SESSION' | 'SEMESTER'; reason: string }>({
  scope: 'SESSION',
  reason: '',
});

const detailDrawerVisible = ref(false);
const studentDetail = ref<StudentDetailReviewDto | null>(null);

async function loadSections() {
  const res = await api.get<any>('/course-sections');
  sections.value = res.data?.items || res.data || [];
  if (sections.value.length > 0 && !selectedSectionId.value) {
    selectedSectionId.value = sections.value[0].id;
    await loadAll();
  }
}

async function loadAll() {
  if (!selectedSectionId.value) return;
  loading.value = true;
  try {
    const [stRes, revRes] = await Promise.all([
      faceManagementApi.getSectionFaceStatus(selectedSectionId.value),
      faceManagementApi.getCourseSectionReviewHistory(selectedSectionId.value),
    ]);
    students.value = stRes.data || [];
    reviewHistory.value = revRes.data || null;
  } finally {
    loading.value = false;
  }
}

async function handleResetFaceAndDevices(row: StudentFaceOverviewDto) {
  if (!selectedSectionId.value || isReadOnly.value) return;
  try {
    await ElMessageBox.confirm(
      `Xoá mẫu khuôn mặt và danh sách thiết bị đã ghi nhận của ${row.fullName} (${row.studentCode}) để sinh viên đăng ký lại như buổi đầu?`,
      'Reset ảnh khuôn mặt & thiết bị',
      { type: 'warning' }
    );
    await faceManagementApi.resetFaceAndDevices(row.studentCode, selectedSectionId.value);
    ElMessage.success('Đã đặt lại mẫu khuôn mặt và thiết bị của sinh viên');
    await loadAll();
  } catch {
    // cancelled
  }
}

function openExemptionDialog(row: StudentFaceOverviewDto) {
  if (isReadOnly.value) return;
  activeStudent.value = row;
  exemptionForm.scope = 'SESSION';
  exemptionForm.reason = 'Hỏng camera trước, giảng viên đã kiểm tra trực tiếp tại lớp';
  exemptionDialogVisible.value = true;
}

async function submitExemption() {
  if (!activeStudent.value || !selectedSectionId.value || isReadOnly.value) return;
  if (!exemptionForm.reason.trim()) {
    ElMessage.warning('Vui lòng nhập lý do miễn');
    return;
  }
  await faceManagementApi.setExemption({
    studentCode: activeStudent.value.studentCode,
    courseSectionId: selectedSectionId.value,
    scope: exemptionForm.scope,
    reason: exemptionForm.reason.trim(),
  });
  exemptionDialogVisible.value = false;
  ElMessage.success('Đã cấp miễn quét khuôn mặt');
  await loadAll();
}

async function handleRemoveExemption(row: StudentFaceOverviewDto) {
  if (!row.exemptionId || isReadOnly.value) return;
  await faceManagementApi.removeExemption(row.exemptionId);
  ElMessage.success('Đã bỏ miễn quét khuôn mặt');
  await loadAll();
}

async function openStudentDetailDrawer(studentCode: string) {
  if (!selectedSectionId.value) return;
  detailDrawerVisible.value = true;
  const res = await faceManagementApi.getStudentReviewDetail(studentCode, selectedSectionId.value);
  studentDetail.value = res.data;
}

function formatScope(scope?: string) {
  if (!scope) return 'Buổi này';
  if (scope === 'TODAY' || scope === 'SESSION' || scope === 'EXAM') return 'Chỉ buổi/đề này';
  return 'Đến khi bỏ miễn';
}

function formatDeviceClass(dc?: string) {
  if (!dc) return 'Không rõ';
  switch (dc.toLowerCase()) {
    case 'phone':
      return 'Điện thoại';
    case 'tablet':
      return 'Máy tính bảng';
    case 'desktop':
      return 'Laptop/PC';
    default:
      return dc;
  }
}

function formatFaceStatus(st?: string) {
  if (!st || st === 'NONE') return 'Chưa quét';
  switch (st.toUpperCase()) {
    case 'VERIFIED':
    case 'OK':
      return 'Khớp';
    case 'ENROLLED':
      return 'Đăng ký mới';
    case 'MISMATCH':
    case 'FACE_FAILED':
      return 'Không khớp';
    case 'MISSING':
    case 'FACE_MISSING':
      return 'Thiếu quét';
    case 'UNAVAILABLE':
      return 'Tạm ngưng';
    case 'EXEMPT':
    case 'FACE_EXEMPT':
      return 'Miễn quét';
    default:
      return st;
  }
}

function faceStatusTagType(st?: string): 'success' | 'warning' | 'danger' | 'info' {
  if (!st || st === 'NONE') return 'info';
  switch (st.toUpperCase()) {
    case 'VERIFIED':
    case 'OK':
    case 'ENROLLED':
      return 'success';
    case 'EXEMPT':
    case 'FACE_EXEMPT':
      return 'warning';
    case 'MISMATCH':
    case 'FACE_FAILED':
    case 'MISSING':
    case 'FACE_MISSING':
      return 'danger';
    default:
      return 'info';
  }
}

onMounted(() => {
  loadSections();
});
</script>

<style scoped lang="scss">
.face-mgmt-page {
  padding: 24px;
}

.page-header {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;

  .page-title {
    margin: 0 0 4px;
    font-size: 20px;
    font-weight: 700;
  }

  .page-sub {
    margin: 0;
    font-size: 13px;
    color: #64748b;
    max-width: 780px;
  }

  .header-actions {
    display: flex;
    gap: 10px;
    align-items: center;
  }
}

.readonly-banner {
  margin-bottom: 16px;
}

.exempt-reason {
  font-size: 11.5px;
  color: #64748b;
  margin-top: 3px;
}

.text-muted {
  color: #94a3b8;
  font-size: 12px;
}

.matrix-legend {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;

  .legend-hint {
    font-size: 12px;
    color: #64748b;
    margin-left: auto;
  }
}

.review-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;
  align-items: center;
  font-size: 12px;

  .cell-sub {
    display: flex;
    flex-wrap: wrap;
    gap: 4px;
    align-items: center;
    justify-content: center;
    color: #475569;
  }
}

.mini-tag {
  font-size: 11px;
}

.drawer-section-title {
  margin: 18px 0 8px;
  font-size: 14px;
  font-weight: 600;
  color: #1e293b;
}

.recheck-list {
  margin-top: 4px;
  font-size: 11.5px;
  display: flex;
  flex-direction: column;
  gap: 2px;
}
</style>
