<template>
  <div v-loading="loading" class="attendance-session-view">
    <PageHeader
      :title="session ? `Buổi #${session.sessionNo}/${session.totalSessions ?? '?'}: ${session.title}` : 'Đang tải buổi điểm danh...'"
      :description="sessionMetaDescription"
    >
      <template #actions>
        <!-- WebSocket Live Indicator -->
        <span class="live-pill" :class="{ 'live-pill--connected': isConnected }">
          <span class="live-pill__dot"></span>
          {{ isConnected ? 'Trực tiếp (STOMP)' : 'Đang kết nối...' }}
        </span>

        <!-- Vị trí GPS của riêng buổi này -->
        <el-button
          v-if="session && session.status !== 'FINALIZED'"
          :type="hasLocation ? 'default' : 'warning'"
          plain
          @click="openLocationDialog"
        >
          <el-icon><Location /></el-icon>
          <span>{{ hasLocation ? 'Vị trí' : 'Đặt vị trí' }}</span>
        </el-button>

        <!-- Bảng tổng hợp chuyên cần của lớp học phần -->
        <el-button v-if="session" plain @click="openSummaryDrawer">
          <el-icon><DataAnalysis /></el-icon>
          <span>Tổng hợp chuyên cần</span>
        </el-button>

        <!-- Action Buttons based on status -->
        <el-button
          v-if="session && session.status === 'DRAFT'"
          type="success"
          @click="handleOpenSession"
        >
          <el-icon><VideoPlay /></el-icon>
          <span>Mở điểm danh</span>
        </el-button>

        <el-button
          v-if="session && session.status === 'OPEN'"
          plain
          @click="$router.push(`/attendance/${session.id}/present`)"
        >
          <el-icon><FullScreen /></el-icon>
          <span>Chế độ chiếu</span>
        </el-button>

        <el-button
          v-if="session && session.status === 'OPEN'"
          type="primary"
          @click="handleCompleteSession"
        >
          <el-icon><Check /></el-icon>
          <span>Hoàn thành điểm danh</span>
        </el-button>

        <el-button
          v-if="session && session.status === 'REVIEW'"
          plain
          @click="handleReopenSession"
        >
          <el-icon><RefreshRight /></el-icon>
          <span>Mở lại quét QR</span>
        </el-button>

        <el-button
          v-if="session && session.status === 'REVIEW'"
          type="success"
          :loading="finalizing"
          @click="handleFinalizeSession"
        >
          <el-icon><Lock /></el-icon>
          <span>Chốt buổi</span>
        </el-button>

        <el-button
          v-if="session && session.status === 'FINALIZED'"
          type="warning"
          plain
          @click="handleUnlockSession"
        >
          <el-icon><Unlock /></el-icon>
          <span>Mở khoá</span>
        </el-button>

        <el-button
          v-if="session && session.status !== 'FINALIZED'"
          type="primary"
          plain
          @click="manualAddModalVisible = true"
        >
          <el-icon><Plus /></el-icon>
          <span>Thêm SV</span>
        </el-button>

        <!-- Xuất báo cáo buổi điểm danh (R1) -->
        <el-dropdown trigger="click" @command="handleExportSession">
          <el-button plain :loading="exporting">
            <el-icon><Download /></el-icon>
            <span>Xuất báo cáo</span>
            <el-icon class="el-icon--right"><ArrowDown /></el-icon>
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="xlsx">
                <el-icon><Document /></el-icon> Excel (.xlsx)
              </el-dropdown-item>
              <el-dropdown-item command="docx">
                <el-icon><DocumentCopy /></el-icon> Word (.docx)
              </el-dropdown-item>
              <el-dropdown-item command="pdf">
                <el-icon><Tickets /></el-icon> PDF (.pdf)
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </template>
    </PageHeader>

    <div v-if="session" class="content-body">
      <!-- Dải StatCard KPI Gradient (Fiori style) -->
      <div class="kpi-banner">
        <StatCard variant="gradient" gradientType="green" label="Có mặt" :value="stats.present" subLabel="Đúng giờ" />
        <StatCard variant="gradient" gradientType="orange" label="Đi muộn" :value="stats.late" subLabel="Sau giờ quy định" />
        <StatCard variant="gradient" gradientType="red" label="Vắng KP" :value="stats.unexcused" subLabel="Chưa quét / Ngoài phạm vi" />
        <StatCard variant="gradient" gradientType="violet" label="Chờ duyệt (PENDING)" :value="stats.pending" subLabel="Thiếu GPS / Cần xác minh" />
        <StatCard variant="gradient" gradientType="cyan" label="Tổng bản ghi" :value="stats.total" subLabel="Đã ghi nhận" />
      </div>

      <!-- Banner cảnh báo còn ô trống ở REVIEW -->
      <div v-if="session.status === 'REVIEW' && stats.pending > 0" class="pending-warning-banner">
        <el-icon class="banner-icon"><WarningFilled /></el-icon>
        <div class="banner-body">
          <div class="banner-title">
            Còn <strong>{{ stats.pending }}</strong> ô chưa quyết định trạng thái (PENDING)!
          </div>
          <div class="banner-desc">
            Quy định hệ thống: Vui lòng chọn trạng thái (Có mặt / Trễ / Phép / Vắng) cho tất cả sinh viên PENDING trước khi Chốt buổi.
          </div>
        </div>
        <div class="banner-actions">
          <el-button size="small" type="success" plain @click="batchResolvePending('PRESENT')">
            Duyệt tất cả Có mặt
          </el-button>
          <el-button size="small" type="danger" plain @click="batchResolvePending('UNEXCUSED')">
            Gán tất cả Vắng
          </el-button>
        </div>
      </div>

      <!-- R1.5: SV bị xoá khỏi danh sách lớp sau khi đã điểm danh (cờ NOT_IN_ROSTER) -->
      <div v-if="session.status !== 'FINALIZED' && notInRosterRecords.length > 0" class="pending-warning-banner roster-warning-banner">
        <el-icon class="banner-icon"><WarningFilled /></el-icon>
        <div class="banner-body">
          <div class="banner-title">
            <strong>{{ notInRosterRecords.length }}</strong> sinh viên đã bị xoá khỏi danh sách lớp sau khi điểm danh
          </div>
          <div class="banner-desc">
            {{ notInRosterRecords.map((r) => r.studentCode).join(', ') }} — hệ thống không tự đổi trạng thái. Hãy kiểm tra và xóa hoặc giữ bản ghi trước khi Chốt buổi.
          </div>
        </div>
      </div>

      <!-- 2 Cột: Trái QrCard, Phải Bảng Live -->
      <div class="attendance-main-grid">
        <div class="grid-left">
          <QrCard
            :joinUrl="joinUrl"
            :joinCode="session.joinCode || '------'"
            :status="session.status"
            :showPresent="session.status === 'OPEN'"
            @present="$router.push(`/attendance/${session.id}/present`)"
          />

          <div class="session-info-card">
            <h4 class="card-title">Cấu hình buổi học</h4>
            <div class="info-row">
              <span class="label">Môn học:</span>
              <strong>{{ session.subjectCode }} — {{ session.subjectName }}</strong>
            </div>
            <div class="info-row">
              <span class="label">Lớp học phần:</span>
              <strong>{{ session.className }} · {{ formatTerm(session.term) }}</strong>
            </div>
            <div class="info-row">
              <span class="label">Buổi số:</span>
              <strong>#{{ session.sessionNo }}/{{ session.totalSessions ?? '?' }}</strong>
            </div>
            <div class="info-row">
              <span class="label">Vị trí buổi này:</span>
              <strong v-if="hasLocation">{{ Number(session.geoLat).toFixed(6) }}, {{ Number(session.geoLng).toFixed(6) }}</strong>
              <strong v-else class="text-orange">{{ session.geoRequired ? 'Chưa đặt vị trí' : 'Không yêu cầu' }}</strong>
            </div>
            <div class="info-row">
              <span class="label">Bán kính quét:</span>
              <strong>{{ session.geoRadiusM }} mét</strong>
            </div>
            <div class="info-row">
              <span class="label">Bắt buộc GPS:</span>
              <strong>{{ session.geoRequired ? 'Có' : 'Không' }}</strong>
            </div>
            <div class="info-row" v-if="session.lateAfter">
              <span class="label">Tính trễ sau:</span>
              <strong>{{ formatTime(session.lateAfter) }}</strong>
            </div>
          </div>
        </div>

        <div class="grid-right">
          <DataTable
            :total="filteredRecords.length"
            :itemsCount="filteredRecords.length"
            searchable
            @search="searchQuery = $event"
          >
            <template #bulk-actions>
              <div class="record-tabs">
                <el-radio-group v-model="filterStatus" size="small">
                  <el-radio-button label="ALL">Tất cả ({{ records.length }})</el-radio-button>
                  <el-radio-button label="PENDING">Chờ duyệt ({{ stats.pending }})</el-radio-button>
                  <el-radio-button label="PRESENT">Có mặt ({{ stats.present }})</el-radio-button>
                  <el-radio-button label="LATE">Đi trễ ({{ stats.late }})</el-radio-button>
                  <el-radio-button label="UNEXCUSED">Vắng ({{ stats.unexcused }})</el-radio-button>
                </el-radio-group>
              </div>
            </template>

            <el-table
              :data="filteredRecords"
              style="width: 100%"
              row-key="id"
              :row-class-name="tableRowClassName"
            >
              <el-table-column prop="studentCode" label="MSSV" width="130" sortable>
                <template #default="{ row }">
                  <span class="code-text">{{ row.studentCode }}</span>
                </template>
              </el-table-column>

              <el-table-column prop="fullName" label="Họ và tên" min-width="180" sortable />

              <el-table-column label="Thời gian" width="110">
                <template #default="{ row }">
                  <span class="time-text">{{ row.checkedInAt ? formatTime(row.checkedInAt) : '—' }}</span>
                </template>
              </el-table-column>

              <el-table-column label="Vị trí & Khoảng cách" width="180">
                <template #default="{ row }">
                  <div class="geo-status-cell">
                    <span v-if="hasRecordFlag(row.flags, 'OUT_OF_RANGE')" class="text-orange">
                      ⚠️ Ngoài phạm vi ({{ row.distanceM }}m)
                    </span>
                    <span v-else-if="hasRecordFlag(row.flags, 'OUT_OF_RANGE_NEAR')" class="text-yellow">
                      ⚠️ Hơi xa ({{ row.distanceM }}m) — chờ GV quyết
                    </span>
                    <span v-else-if="hasRecordFlag(row.flags, 'NO_GPS')" class="text-muted">
                      ❌ Không có GPS
                    </span>
                    <span v-else-if="hasRecordFlag(row.flags, 'LOW_ACCURACY')" class="text-yellow">
                      ⚠️ Sai số GPS lớn
                    </span>
                    <span v-else-if="row.distanceM != null" class="text-success">
                      ✓ Hợp lệ ({{ row.distanceM }}m)
                    </span>
                    <span v-else class="text-muted">
                      {{ row.source === 'AUTO_ABSENT' ? 'Tự động vắng' : 'Thủ công' }}
                    </span>

                    <span v-if="row.flags && row.flags.includes('DEVICE_DUP')" class="dup-badge">
                      Trùng thiết bị!
                    </span>
                    <span v-if="row.flags && row.flags.includes('DEVICE_CONFLICT')" class="dup-badge">
                      Đổi thiết bị trong buổi!
                    </span>
                    <span v-if="row.flags && row.flags.includes('NOT_IN_ROSTER')" class="dup-badge">
                      Đã bị xoá khỏi danh sách lớp!
                    </span>
                  </div>
                </template>
              </el-table-column>

              <el-table-column label="Trạng thái" width="160" align="center">
                <template #default="{ row }">
                  <!-- If session is FINALIZED, read-only tag -->
                  <span v-if="session.status === 'FINALIZED'" class="status-pill" :class="`status-pill--${getStatusColor(row.status)}`">
                    <span class="status-pill__dot"></span>
                    {{ getStatusLabel(row.status) }}
                  </span>

                  <!-- If session is editable (OPEN or REVIEW), inline dropdown -->
                  <el-select
                    v-else
                    v-model="row.status"
                    size="small"
                    class="status-inline-select"
                    :class="`status-select--${row.status.toLowerCase()}`"
                    @change="handleRecordStatusChange(row)"
                  >
                    <el-option label="Có mặt" value="PRESENT" />
                    <el-option label="Đi trễ" value="LATE" />
                    <el-option label="Có phép" value="EXCUSED" />
                    <el-option label="Vắng KP" value="UNEXCUSED" />
                    <el-option label="Chờ duyệt" value="PENDING" />
                  </el-select>
                </template>
              </el-table-column>

              <el-table-column label="Thao tác" width="90" align="center" fixed="right">
                <template #default="{ row }">
                  <el-button
                    v-if="session.status !== 'FINALIZED'"
                    size="small"
                    type="danger"
                    circle
                    text
                    @click="handleDeleteRecord(row)"
                  >
                    <el-icon><Delete /></el-icon>
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
          </DataTable>
        </div>
      </div>
    </div>

    <!-- Modal Thêm Sinh Viên Thủ Công -->
    <el-dialog
      v-model="manualAddModalVisible"
      title="Thêm sinh viên vào buổi điểm danh"
      width="460px"
      destroy-on-close
    >
      <el-form ref="manualAddFormRef" :model="manualAddForm" :rules="manualAddRules" label-position="top">
        <el-form-item label="MSSV" prop="studentCode">
          <el-input v-model="manualAddForm.studentCode" placeholder="Nhập MSSV" />
        </el-form-item>
        <el-form-item label="Họ và tên" prop="fullName">
          <el-input v-model="manualAddForm.fullName" placeholder="Nhập họ và tên (tuỳ chọn)" />
        </el-form-item>
        <el-form-item label="Trạng thái" prop="status">
          <el-select v-model="manualAddForm.status" style="width: 100%">
            <el-option label="Có mặt (PRESENT)" value="PRESENT" />
            <el-option label="Đi trễ (LATE)" value="LATE" />
            <el-option label="Có phép (EXCUSED)" value="EXCUSED" />
            <el-option label="Vắng KP (UNEXCUSED)" value="UNEXCUSED" />
          </el-select>
        </el-form-item>
        <el-form-item label="Ghi chú" prop="note">
          <el-input v-model="manualAddForm.note" placeholder="Lý do thêm thủ công" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="manualAddModalVisible = false">Huỷ</el-button>
        <el-button type="primary" :loading="addingRecord" @click="handleManualAddRecord">
          Lưu sinh viên
        </el-button>
      </template>
    </el-dialog>

    <!-- Dialog đặt vị trí GPS cho buổi này -->
    <el-dialog
      v-model="locationDialogVisible"
      :title="`Vị trí điểm danh — Buổi ${session?.sessionNo ?? ''}`"
      width="540px"
      destroy-on-close
    >
      <div class="location-picker">
        <p class="location-hint">
          Toạ độ chỉ áp dụng cho <strong>buổi này</strong> (mỗi buổi có thể học ở phòng khác nhau). Hãy đứng tại phòng học rồi lấy GPS trước khi mở QR.
        </p>

        <div class="geo-action-btn">
          <el-button type="primary" :loading="geoDetecting" @click="detectCurrentLocation">
            <el-icon><Location /></el-icon> Lấy vị trí hiện tại của tôi (GPS)
          </el-button>
          <span v-if="geoAccuracy !== null" class="accuracy-tag">
            Sai số thiết bị: ~{{ Math.round(geoAccuracy) }}m
          </span>
        </div>

        <el-form label-position="top" style="margin-top: 16px">
          <el-row :gutter="16">
            <el-col :span="12">
              <el-form-item label="Vĩ độ (Latitude) *" required>
                <el-input v-model.number="locationForm.geoLat" placeholder="Ví dụ: 10.776889" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="Kinh độ (Longitude) *" required>
                <el-input v-model.number="locationForm.geoLng" placeholder="Ví dụ: 106.700806" />
              </el-form-item>
            </el-col>
          </el-row>

          <el-form-item label="Bán kính cho phép điểm danh (mét) *" required>
            <el-radio-group v-model="locationForm.geoRadiusM">
              <el-radio-button :value="20">20m</el-radio-button>
              <el-radio-button :value="30">30m</el-radio-button>
              <el-radio-button :value="50">50m</el-radio-button>
              <el-radio-button :value="100">100m</el-radio-button>
            </el-radio-group>
            <div style="margin-top: 8px">
              <el-input-number v-model="locationForm.geoRadiusM" :min="5" :max="500" style="width: 160px" /> mét (5 - 500m)
            </div>
          </el-form-item>
        </el-form>
      </div>
      <template #footer>
        <el-button @click="locationDialogVisible = false">Huỷ</el-button>
        <el-button type="primary" :loading="savingLocation" @click="saveLocation">
          {{ pendingOpenAfterLocation ? 'Lưu vị trí & mở QR' : 'Lưu vị trí' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- Drawer Bảng tổng hợp chuyên cần & cấm thi -->
    <el-drawer
      v-model="showSummaryDrawer"
      title="Bảng tổng hợp chuyên cần & Cấm thi"
      size="70%"
      destroy-on-close
    >
      <div v-loading="loadingSummary">
        <div v-if="summaryData" class="summary-content">
          <div class="summary-toolbar" style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px;">
            <span class="summary-course">
              {{ session?.subjectCode }} — {{ session?.subjectName }} · {{ session?.className }} · {{ formatTerm(session?.term) }}
            </span>
            <el-dropdown trigger="click" @command="handleExportSummary">
              <el-button type="primary" plain :loading="exportingSummary">
                <el-icon><Download /></el-icon>
                <span>Xuất bảng tổng hợp</span>
                <el-icon class="el-icon--right"><ArrowDown /></el-icon>
              </el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="xlsx"><el-icon><Document /></el-icon> Excel (.xlsx)</el-dropdown-item>
                  <el-dropdown-item command="docx"><el-icon><DocumentCopy /></el-icon> Word (.docx)</el-dropdown-item>
                  <el-dropdown-item command="pdf"><el-icon><Tickets /></el-icon> PDF (.pdf)</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>

          <div class="summary-hero-card">
            <div class="hero-item">
              <span class="label">Tổng số buổi quy định</span>
              <span class="value">{{ summaryData.totalSessions }}</span>
            </div>
            <div class="hero-item">
              <span class="label">Đã chốt (Finalized)</span>
              <span class="value">{{ summaryData.finalizedSessionCount }}</span>
            </div>
            <div class="hero-item">
              <span class="label">Giới hạn vắng</span>
              <span class="value">{{ summaryData.maxAbsentPercent }}% ({{ Math.floor(summaryData.totalSessions * summaryData.maxAbsentPercent / 100) }} buổi)</span>
            </div>
            <div class="hero-item">
              <span class="label">Điểm gốc</span>
              <span class="value">{{ summaryData.attendanceBaseScore }}</span>
            </div>
          </div>

          <el-table :data="summaryData.students" style="width: 100%" stripe>
            <el-table-column prop="studentCode" label="MSSV" width="120" sortable />
            <el-table-column prop="fullName" label="Họ và tên" min-width="180" sortable />
            <el-table-column prop="presentCount" label="Có mặt" width="90" align="center" />
            <el-table-column prop="lateCount" label="Trễ" width="80" align="center" />
            <el-table-column prop="excusedCount" label="Phép" width="80" align="center" />
            <el-table-column prop="unexcusedCount" label="Vắng KP" width="90" align="center" />
            <el-table-column prop="attendanceScore" label="Điểm CC" width="100" align="center">
              <template #default="{ row }">
                <strong :class="row.attendanceScore < 5 ? 'text-danger' : 'text-success'">
                  {{ row.attendanceScore }}
                </strong>
              </template>
            </el-table-column>
            <el-table-column label="Tình trạng" width="140" align="center">
              <template #default="{ row }">
                <el-tag v-if="row.examBanned" type="danger" effect="dark">CẤM THI</el-tag>
                <el-tag v-else-if="row.warningLevel === 'YELLOW'" type="warning">Cảnh báo</el-tag>
                <el-tag v-else type="success">Bình thường</el-tag>
                <div v-if="row.banOverrideReason" class="override-note">
                  Đặc cách: {{ row.banOverrideReason }}
                </div>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import PageHeader from '@/components/ui/PageHeader.vue';
import StatCard from '@/components/ui/StatCard.vue';
import QrCard from '@/components/ui/QrCard.vue';
import DataTable from '@/components/ui/DataTable.vue';
import {
  FullScreen, Check, Lock, Unlock, WarningFilled, Plus,
  VideoPlay, RefreshRight, Delete, Download, ArrowDown,
  Document, DocumentCopy, Tickets, Location, DataAnalysis
} from '@element-plus/icons-vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import {
  attendanceApi,
  type AttendanceSessionDto,
  type AttendanceRecordDto,
  type AttendanceSummaryResponse
} from '@/api/attendance';
import { formatTerm } from '@/utils/term';
import { useAttendanceSocket, type SocketEventEnvelope } from '@/composables/useAttendanceSocket';
import dayjs from 'dayjs';

const route = useRoute();
const router = useRouter();
const sessionId = Number(route.params.id);

const loading = ref(true);
const finalizing = ref(false);
const exporting = ref(false);
const session = ref<AttendanceSessionDto | null>(null);
const records = ref<AttendanceRecordDto[]>([]);
const newlyAddedIds = ref<Set<number>>(new Set());

async function handleExportSession(format: string) {
  exporting.value = true;
  try {
    await attendanceApi.exportSession(sessionId, format as 'xlsx' | 'docx' | 'pdf');
    ElMessage.success(`Đã xuất báo cáo ${format.toUpperCase()} thành công`);
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi tải báo cáo');
  } finally {
    exporting.value = false;
  }
}


const searchQuery = ref('');
const filterStatus = ref('ALL');

// Manual add modal
const manualAddModalVisible = ref(false);
const addingRecord = ref(false);
const manualAddFormRef = ref();
const manualAddForm = ref({
  studentCode: '',
  fullName: '',
  status: 'PRESENT',
  note: '',
});
const manualAddRules = {
  studentCode: [{ required: true, message: 'Vui lòng nhập MSSV', trigger: 'blur' }],
};

const sessionMetaDescription = computed(() => {
  if (!session.value) return '';
  return `Trạng thái: ${getStatusLabel(session.value.status)} • Buổi #${session.value.sessionNo}`;
});

const joinUrl = computed(() => {
  if (!session.value?.qrToken) return '';
  return `${window.location.origin}/a/${session.value.qrToken}`;
});

const stats = computed(() => {
  let present = 0;
  let late = 0;
  let unexcused = 0;
  let pending = 0;
  for (const r of records.value) {
    if (r.status === 'PRESENT') present++;
    else if (r.status === 'LATE') late++;
    else if (r.status === 'UNEXCUSED') unexcused++;
    else if (r.status === 'PENDING') pending++;
  }
  return {
    present,
    late,
    unexcused,
    pending,
    total: records.value.length,
  };
});

// R1.5: bản ghi của SV đã bị xoá khỏi danh sách lớp sau khi điểm danh (GV rà soát trước khi Chốt)
const notInRosterRecords = computed(() =>
  records.value.filter((r) => !!r.flags && r.flags.split(',').includes('NOT_IN_ROSTER'))
);

const filteredRecords = computed(() => {
  return records.value.filter((r) => {
    const matchStatus = filterStatus.value === 'ALL' || r.status === filterStatus.value;
    const matchSearch =
      !searchQuery.value ||
      r.studentCode.toLowerCase().includes(searchQuery.value.toLowerCase()) ||
      r.fullName.toLowerCase().includes(searchQuery.value.toLowerCase());
    return matchStatus && matchSearch;
  });
});

// WebSocket Integration
const { isConnected, connect } = useAttendanceSocket(sessionId, (event: SocketEventEnvelope) => {
  handleSocketEvent(event);
});

function handleSocketEvent(event: SocketEventEnvelope) {
  if (event.type === 'SESSION_STATE') {
    if (session.value) {
      session.value.status = event.data.status;
    }
  } else if (event.type === 'RECORD_CREATED') {
    const rec: AttendanceRecordDto = event.data;
    const idx = records.value.findIndex((r) => r.id === rec.id || r.studentCode.toUpperCase() === rec.studentCode.toUpperCase());
    if (idx >= 0) {
      records.value[idx] = rec;
    } else {
      records.value.unshift(rec);
      newlyAddedIds.value.add(rec.id);
      setTimeout(() => {
        newlyAddedIds.value.delete(rec.id);
      }, 3000);
    }
  } else if (event.type === 'RECORD_UPDATED') {
    const rec: AttendanceRecordDto = event.data;
    const idx = records.value.findIndex((r) => r.id === rec.id);
    if (idx >= 0) {
      records.value[idx] = rec;
    }
  } else if (event.type === 'RECORD_DELETED') {
    records.value = records.value.filter((r) => r.id !== event.data.recordId);
  } else if (event.type === 'DEVICE_ALERT') {
    // R1.4b / R12.4: SV điểm danh lại bằng thiết bị khác — chỉ báo cho GV, không chặn
    ElMessage({
      type: 'warning',
      showClose: true,
      duration: 8000,
      message: event.data?.message || `MSSV ${event.data?.studentCode ?? ''} đổi thiết bị`,
    });
  } else if (event.type === 'ROSTER_CHANGED') {
    // R1.5: danh sách lớp đổi ở SV đã điểm danh — bản ghi đã được RECORD_UPDATED cập nhật; tải lại qua REST
    // (REST là nguồn sự thật) để chắc chắn không lỡ sự kiện, rồi báo cho GV
    const removed = !!event.data?.removed;
    ElMessage({
      type: removed ? 'warning' : 'info',
      showClose: true,
      duration: 8000,
      message: removed
        ? `${event.data?.studentCode ?? ''} đã bị xoá khỏi danh sách lớp sau khi điểm danh`
        : `${event.data?.studentCode ?? ''} được thêm lại vào danh sách lớp`,
    });
    void reloadRecords();
  }
}

async function reloadRecords() {
  try {
    const recRes = await attendanceApi.getRecords(sessionId);
    records.value = recRes.data;
  } catch {
    // lần tải sau (hoặc event kế tiếp) sẽ đồng bộ lại
  }
}

async function loadData() {
  loading.value = true;
  try {
    const [sessRes, recRes] = await Promise.all([
      attendanceApi.getSession(sessionId),
      attendanceApi.getRecords(sessionId)
    ]);
    session.value = sessRes.data;
    records.value = recRes.data;
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi tải thông tin buổi điểm danh');
  } finally {
    loading.value = false;
  }
}

const hasLocation = computed(() => session.value?.geoLat != null && session.value?.geoLng != null);

async function handleOpenSession() {
  if (!session.value) return;
  // Buổi bắt buộc GPS mà chưa đặt vị trí -> mở hộp thoại đặt vị trí rồi mở QR luôn
  if (session.value.geoRequired && !hasLocation.value) {
    pendingOpenAfterLocation.value = true;
    openLocationDialog();
    return;
  }
  await doOpenSession();
}

async function doOpenSession() {
  try {
    const res = await attendanceApi.openSession(sessionId);
    session.value = res.data;
    ElMessage.success('Đã mở điểm danh và kích hoạt mã QR');
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi mở buổi điểm danh');
  }
}

// ---------- Vị trí GPS của buổi ----------
const locationDialogVisible = ref(false);
const savingLocation = ref(false);
const geoDetecting = ref(false);
const geoAccuracy = ref<number | null>(null);
const pendingOpenAfterLocation = ref(false);
const locationForm = ref({ geoLat: undefined as number | undefined, geoLng: undefined as number | undefined, geoRadiusM: 20 });

function openLocationDialog() {
  if (!session.value) return;
  locationForm.value = {
    geoLat: session.value.geoLat != null ? Number(session.value.geoLat) : undefined,
    geoLng: session.value.geoLng != null ? Number(session.value.geoLng) : undefined,
    geoRadiusM: session.value.geoRadiusM || 20,
  };
  geoAccuracy.value = null;
  locationDialogVisible.value = true;
}

function detectCurrentLocation() {
  if (!navigator.geolocation) {
    ElMessage.error('Trình duyệt không hỗ trợ Geolocation');
    return;
  }
  geoDetecting.value = true;
  navigator.geolocation.getCurrentPosition(
    (pos) => {
      locationForm.value.geoLat = Number(pos.coords.latitude.toFixed(6));
      locationForm.value.geoLng = Number(pos.coords.longitude.toFixed(6));
      geoAccuracy.value = pos.coords.accuracy;
      geoDetecting.value = false;
      ElMessage.success(`Đã lấy vị trí thành công (sai số ~${Math.round(pos.coords.accuracy)}m)`);
    },
    (err) => {
      geoDetecting.value = false;
      const msg =
        err.code === err.PERMISSION_DENIED
          ? 'Bạn đã từ chối quyền truy cập vị trí. Với điện thoại cần truy cập bằng HTTPS hoặc localhost.'
          : 'Không lấy được vị trí GPS, hãy nhập toạ độ thủ công.';
      ElMessage.error(msg);
    },
    { enableHighAccuracy: true, timeout: 15000, maximumAge: 0 }
  );
}

async function saveLocation() {
  const { geoLat, geoLng, geoRadiusM } = locationForm.value;
  if (typeof geoLat !== 'number' || typeof geoLng !== 'number' || Number.isNaN(geoLat) || Number.isNaN(geoLng)) {
    ElMessage.warning('Vui lòng nhập hoặc lấy đủ vĩ độ và kinh độ');
    return;
  }
  if (geoLat < -90 || geoLat > 90 || geoLng < -180 || geoLng > 180) {
    ElMessage.warning('Toạ độ không hợp lệ');
    return;
  }
  savingLocation.value = true;
  try {
    const res = await attendanceApi.updateLocation(sessionId, { geoLat, geoLng, geoRadiusM });
    session.value = res.data;
    locationDialogVisible.value = false;
    ElMessage.success('Đã lưu vị trí cho buổi điểm danh');
    if (pendingOpenAfterLocation.value) {
      pendingOpenAfterLocation.value = false;
      await doOpenSession();
    }
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể lưu vị trí');
  } finally {
    savingLocation.value = false;
  }
}

// ---------- Bảng tổng hợp chuyên cần (chuyển từ danh sách vào phòng) ----------
const showSummaryDrawer = ref(false);
const loadingSummary = ref(false);
const summaryData = ref<AttendanceSummaryResponse | null>(null);
const exportingSummary = ref(false);

async function openSummaryDrawer() {
  if (!session.value) return;
  showSummaryDrawer.value = true;
  loadingSummary.value = true;
  try {
    const res = await attendanceApi.getSummary(session.value.courseSectionId);
    summaryData.value = res.data;
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi tải bảng tổng hợp chuyên cần');
  } finally {
    loadingSummary.value = false;
  }
}

async function handleExportSummary(format: string) {
  if (!session.value) return;
  exportingSummary.value = true;
  try {
    await attendanceApi.exportSummary(session.value.courseSectionId, format as 'xlsx' | 'docx' | 'pdf');
    ElMessage.success(`Đã xuất bảng tổng hợp ${format.toUpperCase()} thành công`);
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi tải bảng tổng hợp');
  } finally {
    exportingSummary.value = false;
  }
}

async function handleCompleteSession() {
  try {
    const res = await attendanceApi.completeSession(sessionId);
    session.value = res.data;
    ElMessage.success('Đã hoàn thành quét QR, chuyển sang giai đoạn rà soát');
    // Refresh records to get auto-absent rows
    const recRes = await attendanceApi.getRecords(sessionId);
    records.value = recRes.data;
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi hoàn thành buổi điểm danh');
  }
}

async function handleReopenSession() {
  try {
    const res = await attendanceApi.reopenSession(sessionId);
    session.value = res.data;
    ElMessage.success('Đã mở lại buổi điểm danh cho sinh viên quét');
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi mở lại buổi điểm danh');
  }
}

async function handleFinalizeSession() {
  if (stats.value.pending > 0) {
    ElMessage.error(`Vui lòng chọn trạng thái cho ${stats.value.pending} ô PENDING trước khi chốt buổi`);
    filterStatus.value = 'PENDING';
    return;
  }

  try {
    await ElMessageBox.confirm(
      'Sau khi chốt, buổi điểm danh sẽ được khoá và ghi nhận vào điểm chuyên cần. Bạn có chắc chắn muốn chốt?',
      'Xác nhận chốt buổi điểm danh',
      { confirmButtonText: 'Chốt buổi', cancelButtonText: 'Huỷ', type: 'warning' }
    );
  } catch {
    return;
  }

  finalizing.value = true;
  try {
    const res = await attendanceApi.finalizeSession(sessionId);
    session.value = res.data;
    ElMessage.success('Buổi điểm danh đã được chốt thành công');
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi chốt buổi điểm danh');
  } finally {
    finalizing.value = false;
  }
}

async function handleUnlockSession() {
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
      const res = await attendanceApi.unlockSession(sessionId, reason);
      session.value = res.data;
      ElMessage.success('Đã mở khoá buổi điểm danh thành công');
    }
  } catch {
    // cancelled
  }
}

async function handleRecordStatusChange(row: AttendanceRecordDto) {
  try {
    await attendanceApi.updateRecord(row.id, { status: row.status });
    ElMessage.success(`Đã cập nhật ${row.studentCode} -> ${getStatusLabel(row.status)}`);
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi cập nhật trạng thái');
  }
}

async function batchResolvePending(targetStatus: 'PRESENT' | 'UNEXCUSED') {
  const pendingRecords = records.value.filter((r) => r.status === 'PENDING');
  if (pendingRecords.length === 0) return;

  try {
    await Promise.all(
      pendingRecords.map((r) => {
        r.status = targetStatus;
        return attendanceApi.updateRecord(r.id, { status: targetStatus });
      })
    );
    ElMessage.success(`Đã gán ${pendingRecords.length} sinh viên PENDING thành ${getStatusLabel(targetStatus)}`);
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi cập nhật hàng loạt');
  }
}

async function handleDeleteRecord(row: AttendanceRecordDto) {
  try {
    await ElMessageBox.confirm(
      `Bạn có chắc muốn xoá bản ghi điểm danh của ${row.studentCode} - ${row.fullName}?`,
      'Xác nhận xoá bản ghi',
      { confirmButtonText: 'Xoá', cancelButtonText: 'Huỷ', type: 'warning' }
    );
    await attendanceApi.deleteRecord(row.id);
    records.value = records.value.filter((r) => r.id !== row.id);
    ElMessage.success('Đã xoá bản ghi');
  } catch {
    // cancelled
  }
}

async function handleManualAddRecord() {
  try {
    await manualAddFormRef.value.validate();
  } catch {
    return;
  }

  addingRecord.value = true;
  try {
    const res = await attendanceApi.createRecord(sessionId, {
      studentCode: manualAddForm.value.studentCode,
      fullName: manualAddForm.value.fullName,
      status: manualAddForm.value.status,
      note: manualAddForm.value.note,
    });
    records.value.unshift(res.data);
    manualAddModalVisible.value = false;
    manualAddForm.value = { studentCode: '', fullName: '', status: 'PRESENT', note: '' };
    ElMessage.success('Đã thêm sinh viên vào buổi điểm danh');
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi thêm sinh viên');
  } finally {
    addingRecord.value = false;
  }
}

// R1.6: so khớp NGUYÊN cờ (OUT_OF_RANGE là tiền tố của OUT_OF_RANGE_NEAR nên không dùng includes trên chuỗi)
function hasRecordFlag(flags: string | null | undefined, flag: string): boolean {
  return !!flags && flags.split(',').some((f) => f.trim() === flag);
}

function tableRowClassName({ row }: { row: AttendanceRecordDto }) {
  if (newlyAddedIds.value.has(row.id)) return 'row--just-added';
  if (row.status === 'PENDING') return 'row--pending';
  return '';
}

function getStatusColor(status: string) {
  if (status === 'PRESENT') return 'success';
  if (status === 'LATE') return 'warning';
  if (status === 'UNEXCUSED') return 'danger';
  if (status === 'PENDING') return 'orange';
  return 'info';
}

function getStatusLabel(status: string) {
  if (status === 'PRESENT') return 'Có mặt';
  if (status === 'LATE') return 'Đi trễ';
  if (status === 'EXCUSED') return 'Có phép';
  if (status === 'UNEXCUSED') return 'Vắng KP';
  if (status === 'PENDING') return 'Chờ duyệt';
  return status;
}

function formatTime(dt: string) {
  return dayjs(dt).format('HH:mm');
}

onMounted(async () => {
  await loadData();
  connect();
  // Từ danh sách / tạo buổi mới: tự mở hộp thoại đặt vị trí nếu buổi cần GPS mà chưa có toạ độ
  if (route.query.setLocation && session.value && session.value.status !== 'FINALIZED') {
    if (session.value.geoRequired && !hasLocation.value) {
      openLocationDialog();
    }
    router.replace({ path: route.path });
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

.live-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  font-weight: 600;
  padding: 4px 10px;
  border-radius: var(--r-pill);
  background: var(--c-surface-2);
  color: var(--c-text-3);

  &__dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background: var(--c-text-3);
  }

  &--connected {
    background: var(--c-success-soft);
    color: var(--c-success-600);

    .live-pill__dot {
      background: var(--c-success-600);
      animation: pulse 1.8s infinite;
    }
  }
}

@keyframes pulse {
  0% { transform: scale(0.9); opacity: 1; }
  50% { transform: scale(1.3); opacity: 0.6; }
  100% { transform: scale(0.9); opacity: 1; }
}

.kpi-banner {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 16px;

  @media (max-width: 1200px) {
    grid-template-columns: repeat(3, 1fr);
  }
  @media (max-width: 768px) {
    grid-template-columns: 1fr;
  }
}

.pending-warning-banner {
  background-color: var(--c-warning-soft);
  border-left: 4px solid var(--c-warning);
  padding: 14px 18px;
  border-radius: var(--r-sm);
  display: flex;
  align-items: center;
  gap: 16px;
  color: #8c6307;

  .banner-icon {
    font-size: 24px;
    color: var(--c-warning);
  }

  .banner-body {
    flex: 1;
    .banner-title {
      font-size: 14px;
      font-weight: 700;
      margin-bottom: 2px;
    }
    .banner-desc {
      font-size: 13px;
      opacity: 0.9;
    }
  }

  .banner-actions {
    display: flex;
    gap: 8px;
  }
}

.roster-warning-banner {
  background-color: var(--c-orange-soft);
  border-left-color: var(--c-orange);
  color: var(--c-text);

  .banner-icon {
    color: var(--c-orange);
  }
}

.attendance-main-grid {
  display: grid;
  grid-template-columns: 320px 1fr;
  gap: 20px;

  @media (max-width: 900px) {
    grid-template-columns: 1fr;
  }
}

.session-info-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  padding: 16px;
  margin-top: 16px;

  .card-title {
    font-size: 14px;
    font-weight: 700;
    margin: 0 0 12px;
    color: var(--c-text);
  }

  .info-row {
    display: flex;
    justify-content: space-between;
    font-size: 13px;
    padding: 6px 0;
    border-bottom: 1px dashed var(--c-border);

    &:last-child {
      border-bottom: none;
    }

    .label {
      color: var(--c-text-2);
    }
  }
}

.code-text {
  font-family: var(--font-mono);
  font-weight: 600;
}


.time-text {
  font-family: var(--font-mono);
  font-size: 13px;
}

.geo-status-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 12px;

  .dup-badge {
    color: var(--c-danger-600);
    font-weight: 700;
    font-size: 11px;
  }
}

.text-orange { color: var(--c-orange); font-weight: 500; }
.text-yellow { color: #b8860b; font-weight: 500; }
.text-muted { color: var(--c-text-3); }
.text-success { color: var(--c-success-600); }

.status-inline-select {
  width: 120px;
}

:deep(.row--just-added) {
  background-color: rgba(40, 167, 69, 0.15) !important;
  transition: background-color 1.5s ease;
}

:deep(.row--pending) {
  background-color: rgba(255, 193, 7, 0.12) !important;
}

.text-orange {
  color: var(--c-orange);
}

.location-picker {
  .location-hint {
    margin: 0 0 12px;
    font-size: 13px;
    color: var(--c-text-2);
  }

  .geo-action-btn {
    display: flex;
    align-items: center;
    gap: 12px;
    flex-wrap: wrap;
  }

  .accuracy-tag {
    font-size: 12px;
    color: var(--c-text-3);
  }
}

.summary-course {
  font-weight: 600;
  color: var(--c-text);
}

.summary-hero-card {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  background: var(--c-surface-2);
  padding: 16px 20px;
  border-radius: var(--r-md);
  margin-bottom: 20px;

  .hero-item {
    display: flex;
    flex-direction: column;
    gap: 4px;

    .label {
      font-size: 12px;
      color: var(--c-text-2);
      font-weight: 500;
    }

    .value {
      font-size: 20px;
      font-weight: 700;
      color: var(--c-text);
      font-family: var(--font-head);
    }
  }
}

.override-note {
  font-size: 11px;
  color: var(--c-text-3);
  margin-top: 2px;
}
</style>
