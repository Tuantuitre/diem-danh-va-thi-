<template>
  <div class="reports-page">
    <PageHeader
      title="Báo cáo & Thống kê Giảng viên"
      description="Xem thống kê sinh viên cấm thi, đủ điều kiện dự thi, phổ điểm thi và xuất báo cáo Excel, PDF, Word"
    />

    <div class="content-body">
      <!-- Section Selector Bar -->
      <div class="section-selector-card">
        <div class="selector-label">Chọn lớp học phần báo cáo:</div>
        <el-select
          v-model="selectedSectionId"
          placeholder="-- Chọn lớp học phần --"
          filterable
          style="width: 420px"
          @change="onSectionChange"
        >
          <el-option
            v-for="s in courseSections"
            :key="s.id"
            :label="`${s.subjectName || 'Môn'} — ${s.className || 'Lớp'} (${s.term})`"
            :value="s.id"
          />
        </el-select>
        <el-button
          v-if="selectedSectionId"
          plain
          :loading="loading"
          @click="loadAllReportData"
        >
          <el-icon><Refresh /></el-icon>
          <span>Làm mới</span>
        </el-button>
      </div>

      <div v-if="selectedSectionId" v-loading="loading">
        <!-- 4 KPI Summary Cards -->
        <div class="stats-grid">
          <div class="kpi-card">
            <div class="kpi-label">Tổng số sinh viên</div>
            <div class="kpi-value text-primary">{{ attSummary?.totalStudents || 0 }}</div>
            <div class="kpi-sub">Sĩ số lớp học phần</div>
          </div>
          <div class="kpi-card">
            <div class="kpi-label">Đủ điều kiện dự thi</div>
            <div class="kpi-value text-success">{{ attSummary?.eligibleCount || 0 }}</div>
            <div class="kpi-sub">
              {{ attSummary?.totalStudents ? Math.round((attSummary.eligibleCount / attSummary.totalStudents) * 100) : 0 }}% sĩ số
            </div>
          </div>
          <div class="kpi-card">
            <div class="kpi-label">Bị cấm thi</div>
            <div class="kpi-value text-danger">{{ attSummary?.bannedCount || 0 }}</div>
            <div class="kpi-sub">Vắng quá quy định</div>
          </div>
          <div class="kpi-card">
            <div class="kpi-label">Điểm trung bình lớp</div>
            <div class="kpi-value text-warning">
              {{ classAverage?.averageExamScore && classAverage.averageExamScore > 0 ? classAverage.averageExamScore : (classAverage?.averageAttendanceScore || '—') }}
            </div>
            <div class="kpi-sub">
              {{ classAverage?.averageExamScore && classAverage.averageExamScore > 0 ? 'Điểm thi TB' : 'Điểm chuyên cần TB' }}
            </div>
          </div>
        </div>

        <!-- Main Tabs -->
        <el-tabs v-model="activeTab" type="card" class="report-tabs">
          <!-- TAB 1: CHUYÊN CẦN & CẤM THI -->
          <el-tab-pane label="Chuyên cần & Cấm thi (R5)" name="attendance">
            <div class="tab-toolbar">
              <div class="toolbar-left">
                <el-input
                  v-model="attSearchQuery"
                  placeholder="Tìm theo MSSV hoặc họ tên..."
                  prefix-icon="Search"
                  clearable
                  style="width: 280px"
                />
                <el-select
                  v-model="attStatusFilter"
                  placeholder="Trạng thái thi"
                  clearable
                  style="width: 180px"
                >
                  <el-option label="Tất cả trạng thái" value="" />
                  <el-option label="Đủ điều kiện" value="eligible" />
                  <el-option label="Bị cấm thi" value="banned" />
                </el-select>
              </div>

              <!-- Export Dropdown R5 -->
              <div class="toolbar-right">
                <el-dropdown @command="handleExportBanList">
                  <el-button type="primary">
                    <el-icon><Download /></el-icon>
                    <span>Xuất báo cáo Cấm thi</span>
                    <el-icon class="el-icon--right"><ArrowDown /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="xlsx">
                        <el-icon><Document /></el-icon> Xuất file Excel (.xlsx)
                      </el-dropdown-item>
                      <el-dropdown-item command="docx">
                        <el-icon><DocumentCopy /></el-icon> Xuất file Word (.docx)
                      </el-dropdown-item>
                      <el-dropdown-item command="pdf">
                        <el-icon><Files /></el-icon> Xuất file PDF (.pdf)
                      </el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </div>
            </div>

            <!-- Attendance Table -->
            <el-table
              :data="filteredAttendanceStudents"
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
              <el-table-column prop="fullName" label="Họ và tên" min-width="200" />
              <el-table-column prop="totalSessions" label="Tổng buổi" width="100" align="center" />
              <el-table-column prop="unexcusedCount" label="Vắng KP" width="100" align="center">
                <template #default="{ row }">
                  <span :class="{ 'text-danger font-bold': row.unexcusedCount > 0 }">{{ row.unexcusedCount }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="excusedCount" label="Vắng CP" width="100" align="center" />
              <el-table-column prop="attendanceScore" label="Điểm CC" width="100" align="center">
                <template #default="{ row }">
                  <strong :class="row.attendanceScore < 5 ? 'text-danger' : 'text-success'">
                    {{ row.attendanceScore != null ? row.attendanceScore : '—' }}
                  </strong>
                </template>
              </el-table-column>
              <el-table-column prop="banned" label="Trạng thái thi" width="160" align="center">
                <template #default="{ row }">
                  <el-tag :type="row.banned ? 'danger' : 'success'" size="small" effect="light">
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
          </el-tab-pane>

          <!-- TAB 2: ĐIỂM SỐ & PHỔ ĐIỂM -->
          <el-tab-pane label="Điểm số & Phổ điểm (R6)" name="grades">
            <div class="tab-toolbar">
              <div class="toolbar-left">
                <div class="exam-title-badge" v-if="examSummary?.examTitle">
                  Bài thi: <strong>{{ examSummary.examTitle }}</strong> ({{ examSummary.examType }})
                </div>
              </div>

              <!-- Export Dropdown R6 -->
              <div class="toolbar-right">
                <el-dropdown @command="handleExportGradeDistribution">
                  <el-button type="success">
                    <el-icon><Download /></el-icon>
                    <span>Xuất báo cáo Phổ điểm</span>
                    <el-icon class="el-icon--right"><ArrowDown /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="xlsx">
                        <el-icon><Document /></el-icon> Xuất file Excel (.xlsx)
                      </el-dropdown-item>
                      <el-dropdown-item command="docx">
                        <el-icon><DocumentCopy /></el-icon> Xuất file Word (.docx)
                      </el-dropdown-item>
                      <el-dropdown-item command="pdf">
                        <el-icon><Files /></el-icon> Xuất file PDF (.pdf)
                      </el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </div>
            </div>

            <!-- Grade distribution breakdown cards -->
            <div class="distribution-grid" v-if="examSummary?.distribution">
              <div class="dist-card dist-excellent">
                <div class="dist-tier">Giỏi (8.5 - 10.0)</div>
                <div class="dist-count">{{ examSummary.distribution.excellentCount }} SV</div>
                <div class="dist-pct">
                  {{ examSummary.totalAttempts ? Math.round((examSummary.distribution.excellentCount / examSummary.totalAttempts) * 100) : 0 }}%
                </div>
              </div>
              <div class="dist-card dist-good">
                <div class="dist-tier">Khá (7.0 - 8.4)</div>
                <div class="dist-count">{{ examSummary.distribution.goodCount }} SV</div>
                <div class="dist-pct">
                  {{ examSummary.totalAttempts ? Math.round((examSummary.distribution.goodCount / examSummary.totalAttempts) * 100) : 0 }}%
                </div>
              </div>
              <div class="dist-card dist-average">
                <div class="dist-tier">Trung bình (5.5 - 6.9)</div>
                <div class="dist-count">{{ examSummary.distribution.averageCount }} SV</div>
                <div class="dist-pct">
                  {{ examSummary.totalAttempts ? Math.round((examSummary.distribution.averageCount / examSummary.totalAttempts) * 100) : 0 }}%
                </div>
              </div>
              <div class="dist-card dist-weak">
                <div class="dist-tier">Yếu (4.0 - 5.4)</div>
                <div class="dist-count">{{ examSummary.distribution.weakCount }} SV</div>
                <div class="dist-pct">
                  {{ examSummary.totalAttempts ? Math.round((examSummary.distribution.weakCount / examSummary.totalAttempts) * 100) : 0 }}%
                </div>
              </div>
              <div class="dist-card dist-poor">
                <div class="dist-tier">Kém (&lt; 4.0)</div>
                <div class="dist-count">{{ examSummary.distribution.poorCount }} SV</div>
                <div class="dist-pct">
                  {{ examSummary.totalAttempts ? Math.round((examSummary.distribution.poorCount / examSummary.totalAttempts) * 100) : 0 }}%
                </div>
              </div>
            </div>

            <!-- Grade List Table -->
            <el-table
              :data="examSummary?.students || []"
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
              <el-table-column prop="fullName" label="Họ và tên" min-width="220" />
              <el-table-column prop="totalScore" label="Điểm số" width="120" align="center">
                <template #default="{ row }">
                  <strong>{{ row.totalScore != null ? row.totalScore : '0.0' }}</strong>
                </template>
              </el-table-column>
              <el-table-column prop="gradeClassification" label="Xếp loại" width="140" align="center">
                <template #default="{ row }">
                  <el-tag :type="getGradeTagType(row.gradeClassification)" size="small">
                    {{ row.gradeClassification }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="status" label="Trạng thái bài nộp" width="160" align="center">
                <template #default="{ row }">
                  <el-tag size="small" type="info">{{ row.status }}</el-tag>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
        </el-tabs>
      </div>

      <div v-else class="empty-placeholder">
        <el-empty description="Vui lòng chọn một lớp học phần ở trên để xem thống kê & báo cáo" />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { ElMessage } from 'element-plus';
import { Refresh, Download, ArrowDown, Document, DocumentCopy, Files } from '@element-plus/icons-vue';
import PageHeader from '@/components/ui/PageHeader.vue';
import { catalogApi, type CourseSectionItem } from '@/api/catalog';
import {
  reportApi,
  type AttendanceBanSummary,
  type ExamGradeSummary,
  type ClassAverageSummary,
} from '@/api/report';

const courseSections = ref<CourseSectionItem[]>([]);
const selectedSectionId = ref<number | undefined>(undefined);
const loading = ref(false);
const activeTab = ref('attendance');

// Data
const attSummary = ref<AttendanceBanSummary | null>(null);
const examSummary = ref<ExamGradeSummary | null>(null);
const classAverage = ref<ClassAverageSummary | null>(null);

// Filters
const attSearchQuery = ref('');
const attStatusFilter = ref('');

const filteredAttendanceStudents = computed(() => {
  if (!attSummary.value?.students) return [];
  return attSummary.value.students.filter((s) => {
    const matchQ = !attSearchQuery.value.trim() ||
      s.studentCode.toLowerCase().includes(attSearchQuery.value.trim().toLowerCase()) ||
      s.fullName.toLowerCase().includes(attSearchQuery.value.trim().toLowerCase());
    const matchStatus = !attStatusFilter.value ||
      (attStatusFilter.value === 'banned' && s.banned) ||
      (attStatusFilter.value === 'eligible' && !s.banned);
    return matchQ && matchStatus;
  });
});

async function loadSections() {
  try {
    const res = await catalogApi.getAllCourseSections();
    courseSections.value = res.data;
    if (res.data.length > 0) {
      selectedSectionId.value = res.data[0].id;
      loadAllReportData();
    }
  } catch (err) {
    console.error('Không thể tải danh sách lớp học phần:', err);
  }
}

function onSectionChange() {
  loadAllReportData();
}

async function loadAllReportData() {
  if (!selectedSectionId.value) return;
  loading.value = true;
  try {
    const [attRes, examRes, avgRes] = await Promise.all([
      reportApi.getAttendanceSummary(selectedSectionId.value),
      reportApi.getExamResults(selectedSectionId.value),
      reportApi.getClassAverage(selectedSectionId.value),
    ]);
    attSummary.value = attRes.data;
    examSummary.value = examRes.data;
    classAverage.value = avgRes.data;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải số liệu báo cáo');
  } finally {
    loading.value = false;
  }
}

async function handleExportBanList(format: string) {
  if (!selectedSectionId.value) return;
  try {
    ElMessage.info('Đang tạo file báo cáo...');
    const res = await reportApi.exportReport({
      type: 'attendance-ban',
      format: format as any,
      courseSectionId: selectedSectionId.value,
    });
    downloadBlob(res.data, `DanhSachCamThi_${selectedSectionId.value}.${format}`);
    ElMessage.success('Tải xuống báo cáo thành công');
  } catch (err: any) {
    ElMessage.error(err.message || 'Xuất báo cáo thất bại');
  }
}

async function handleExportGradeDistribution(format: string) {
  if (!selectedSectionId.value) return;
  try {
    ElMessage.info('Đang tạo file báo cáo...');
    const res = await reportApi.exportReport({
      type: 'grade-distribution',
      format: format as any,
      courseSectionId: selectedSectionId.value,
      examId: examSummary.value?.examId,
    });
    downloadBlob(res.data, `PhoDiemThi_${selectedSectionId.value}.${format}`);
    ElMessage.success('Tải xuống báo cáo thành công');
  } catch (err: any) {
    ElMessage.error(err.message || 'Xuất báo cáo thất bại');
  }
}

function downloadBlob(blobData: any, defaultFileName: string) {
  const blob = new Blob([blobData]);
  const url = window.URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = defaultFileName;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  window.URL.revokeObjectURL(url);
}

function getGradeTagType(cls: string): any {
  if (cls === 'Giỏi') return 'success';
  if (cls === 'Khá') return 'primary';
  if (cls === 'Trung bình') return 'warning';
  return 'danger';
}

onMounted(() => {
  loadSections();
});
</script>

<style scoped>
.content-body {
  padding: 24px;
  max-width: var(--content-max);
}

.section-selector-card {
  background: #ffffff;
  padding: 16px 20px;
  border-radius: 8px;
  margin-bottom: 20px;
  display: flex;
  align-items: center;
  gap: 16px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.05);
}

.selector-label {
  font-weight: 600;
  color: var(--c-text-primary);
}

.stats-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  margin-bottom: 20px;
}

.kpi-card {
  background: #ffffff;
  padding: 18px 20px;
  border-radius: 8px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.05);
}

.kpi-label {
  font-size: 13px;
  color: var(--c-text-muted, #64748b);
  margin-bottom: 8px;
}

.kpi-value {
  font-size: 28px;
  font-weight: 700;
  line-height: 1.2;
}

.kpi-sub {
  font-size: 12px;
  color: var(--c-text-muted, #94a3b8);
  margin-top: 6px;
}

.report-tabs {
  background: #ffffff;
  padding: 16px;
  border-radius: 8px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.05);
}

.tab-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
  flex-wrap: wrap;
  gap: 12px;
}

.toolbar-left {
  display: flex;
  gap: 12px;
  align-items: center;
}

.exam-title-badge {
  background: #f1f5f9;
  padding: 6px 14px;
  border-radius: 6px;
  font-size: 14px;
  color: #334155;
}

.distribution-grid {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 12px;
  margin-bottom: 20px;
}

.dist-card {
  padding: 14px;
  border-radius: 8px;
  text-align: center;
}

.dist-excellent { background: #f0fdf4; border: 1px solid #bbf7d0; color: #15803d; }
.dist-good { background: #eff6ff; border: 1px solid #bfdbfe; color: #1d4ed8; }
.dist-average { background: #fefce8; border: 1px solid #fef08a; color: #a16207; }
.dist-weak { background: #fff7ed; border: 1px solid #fed7aa; color: #c2410c; }
.dist-poor { background: #fef2f2; border: 1px solid #fecaca; color: #b91c1c; }

.dist-tier { font-size: 12px; font-weight: 600; margin-bottom: 4px; }
.dist-count { font-size: 20px; font-weight: 700; }
.dist-pct { font-size: 12px; opacity: 0.8; margin-top: 2px; }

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

.text-primary { color: #0284c7; }
.text-success { color: #16a34a; }
.text-danger { color: #dc2626; }
.text-warning { color: #d97706; }
.font-bold { font-weight: 700; }
.text-muted { color: #94a3b8; }

.empty-placeholder {
  background: #ffffff;
  padding: 60px 20px;
  border-radius: 8px;
  text-align: center;
}
</style>
