<template>
  <div class="exam-room-view">
    <PageHeader
      :title="exam?.title ? `Phòng thi: ${exam.title}` : 'Phòng thi & Giám sát Trực tiếp'"
      description="Giám sát hành vi thí sinh, phát hiện vi phạm quy chế realtime và điều khiển vòng đời bài thi"
    >
      <template #actions>
        <el-button plain @click="$router.push('/exams')">Quay lại danh sách</el-button>

        <!-- Exam State Controls -->
        <el-button
          v-if="exam?.status === 'PUBLISHED'"
          type="success"
          class="start-exam-btn"
          :loading="actionLoading"
          @click="handleStartExam"
        >
          <el-icon><VideoPlay /></el-icon> BẮT ĐẦU THI
        </el-button>

        <template v-else-if="exam?.status === 'RUNNING'">
          <el-dropdown @command="handleExtendCommand">
            <el-button plain type="warning">
              <el-icon><Timer /></el-icon> Gia hạn cả bài <el-icon class="el-icon--right"><ArrowDown /></el-icon>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item :command="5">+5 phút</el-dropdown-item>
                <el-dropdown-item :command="10">+10 phút</el-dropdown-item>
                <el-dropdown-item :command="15">+15 phút</el-dropdown-item>
                <el-dropdown-item :command="30">+30 phút</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>

          <el-button
            type="warning"
            plain
            :loading="actionLoading"
            @click="handleForceSubmitAll"
          >
            <el-icon><WarningFilled /></el-icon> Ép nộp tất cả
          </el-button>

          <el-button
            type="danger"
            :loading="actionLoading"
            @click="handleEndExam"
          >
            <el-icon><SwitchButton /></el-icon> KẾT THÚC THI
          </el-button>
        </template>

        <el-button
          v-if="exam?.status === 'ENDED' || exam?.status === 'GRADING' || exam?.status === 'FINALIZED'"
          :type="exam?.status === 'FINALIZED' && exam?.resultsReleased ? 'success' : 'primary'"
          @click="$router.push(`/exams/${examId}/grading`)"
        >
          <el-icon><EditPen /></el-icon>
          {{
            exam?.status === 'FINALIZED'
              ? (exam?.resultsReleased ? 'Xem kết quả (Đã hoàn thành)' : 'Xem bảng điểm (Đã chốt)')
              : 'Chấm điểm bài thi'
          }}
        </el-button>

        <el-button
          v-if="exam?.status === 'PUBLISHED' || exam?.status === 'RUNNING'"
          plain
          @click="showQrModal = true"
        >
          <el-icon><FullScreen /></el-icon> Chiếu QR
        </el-button>
      </template>
    </PageHeader>

    <div class="content-body">
      <!-- KPI StatCards (Fiori gradients) -->
      <div class="kpi-banner">
        <StatCard
          variant="gradient"
          gradientType="blue"
          label="Tổng thí sinh"
          :value="students.length"
          subLabel="Đã tham gia phòng"
        />
        <StatCard
          variant="gradient"
          gradientType="cyan"
          label="Đang làm bài"
          :value="inProgressCount"
          subLabel="Đang làm bài thi"
        />
        <StatCard
          variant="gradient"
          gradientType="orange"
          label="Có vi phạm"
          :value="violationCount"
          subLabel="Cảnh báo quy chế thi"
        />
        <StatCard
          variant="gradient"
          gradientType="green"
          label="Đã nộp bài"
          :value="submittedCount"
          subLabel="Hoàn thành nộp bài"
        />
        <StatCard
          variant="dark"
          label="Chờ duyệt (HOLD)"
          :value="holdCount"
          subLabel="Vị trí chưa hợp lệ"
        />
      </div>

      <!-- Main Cockpit Split Grid -->
      <div class="cockpit-layout">
        <!-- Left: Candidates Data Table -->
        <div class="cockpit-main">
          <!-- Filter Tabs & Actions -->
          <div class="room-filter-row">
            <el-radio-group v-model="filterTab" size="default">
              <el-radio-button value="ALL">Tất cả ({{ students.length }})</el-radio-button>
              <el-radio-button value="IN_PROGRESS">Đang làm ({{ inProgressCount }})</el-radio-button>
              <el-radio-button value="VIOLATION">
                <span :class="{ 'text-danger-bold': violationCount > 0 }">
                  Vi phạm ({{ violationCount }})
                </span>
              </el-radio-button>
              <el-radio-button value="OFFLINE">Ngoại tuyến ({{ offlineCount }})</el-radio-button>
              <el-radio-button value="HOLD">Chờ duyệt ({{ holdCount }})</el-radio-button>
              <el-radio-button value="SUBMITTED">Đã nộp ({{ submittedCount }})</el-radio-button>
            </el-radio-group>

            <div class="filter-search-box">
              <el-button
                v-if="holdCount > 0"
                type="success"
                size="default"
                :loading="actionLoading"
                @click="handleAllowAllHold"
              >
                Cho phép tất cả ({{ holdCount }}) vào thi
              </el-button>
              <el-input
                v-model="searchQuery"
                placeholder="Tìm MSSV, họ tên..."
                clearable
                size="default"
                style="width: 220px;"
              />
              <el-button plain size="default" :loading="loading" @click="loadData">
                <el-icon><Refresh /></el-icon> Làm mới
              </el-button>
            </div>
          </div>

          <!-- Students DataTable -->
          <div class="table-card">
            <el-table
              :data="filteredStudents"
              v-loading="loading"
              stripe
              empty-text="Chưa có thí sinh nào vào phòng thi"
              :row-class-name="tableRowClassName"
            >
              <el-table-column label="MSSV" prop="studentCode" width="125" sortable>
                <template #default="{ row }">
                  <div class="mssv-col">
                    <span class="mssv-badge">{{ row.studentCode }}</span>
                    <span v-if="row.deviceId" class="device-tag" :title="row.deviceId">
                      {{ row.deviceId.substring(0, 7) }}
                    </span>
                  </div>
                </template>
              </el-table-column>

              <el-table-column label="Họ và tên" prop="fullName" min-width="160">
                <template #default="{ row }">
                  <div class="student-name-col">
                    <div class="name-status-row">
                      <span class="online-indicator" :class="row.online ? 'is-online' : 'is-offline'" :title="row.online ? 'Đang kết nối trực tuyến' : 'Mất kết nối'"></span>
                      <span class="student-full-name">{{ row.fullName }}</span>
                    </div>
                  </div>
                </template>
              </el-table-column>

              <el-table-column label="Trạng thái" width="130" sortable prop="status">
                <template #default="{ row }">
                  <span class="status-pill" :class="getStatusPillClass(row.status)">
                    {{ getStatusLabel(row.status) }}
                  </span>
                </template>
              </el-table-column>

              <el-table-column label="Vi phạm" width="120" align="center" sortable prop="violationCount">
                <template #default="{ row }">
                  <span v-if="row.violationCount > 1" class="violation-pill pill-danger">
                    <el-icon><WarningFilled /></el-icon> {{ row.violationCount }} vi phạm
                  </span>
                  <span v-else-if="row.violationCount === 1" class="violation-pill pill-warn">
                    <el-icon><Warning /></el-icon> 1 vi phạm
                  </span>
                  <span v-else class="violation-pill pill-ok">
                    0 vi phạm
                  </span>
                </template>
              </el-table-column>

              <el-table-column label="Tiến độ" width="110" align="center">
                <template #default="{ row }">
                  <span v-if="row.status === 'IN_PROGRESS' || row.status === 'SUBMITTED'" class="progress-num">
                    {{ row.answeredCount || 0 }} câu
                  </span>
                  <span v-else class="text-muted">—</span>
                </template>
              </el-table-column>

              <el-table-column label="Điểm số" width="110" align="center">
                <template #default="{ row }">
                  <span v-if="row.totalScore !== null && row.totalScore !== undefined" class="score-badge">
                    {{ row.totalScore }}
                  </span>
                  <span v-else-if="row.gradingStatus === 'PENDING'" class="text-warning">Chờ chấm</span>
                  <span v-else class="text-muted">—</span>
                </template>
              </el-table-column>

              <el-table-column label="Vị trí & Thiết bị" min-width="190">
                <template #default="{ row }">
                  <div class="geo-cell">
                    <span class="geo-flag-badge" :class="getGeoFlagClass(row.geoFlag)">
                      {{ getGeoFlagLabel(row.geoFlag) }}
                    </span>
                    <span v-if="row.distanceM !== null && row.distanceM !== undefined" class="geo-dist">
                      {{ row.distanceM }}m (±{{ row.accuracyM || 0 }}m)
                    </span>
                    <div style="margin-top: 3px; display: flex; gap: 4px; flex-wrap: wrap;">
                      <el-tag v-if="row.deviceClass" size="small" type="info">{{ row.deviceClass }}</el-tag>
                      <el-tag
                        v-if="row.faceStatus"
                        size="small"
                        :type="row.faceStatus === 'VERIFIED' || row.faceStatus === 'ENROLLED' ? 'success' : (row.faceStatus === 'EXEMPT' || row.faceStatus === 'UNAVAILABLE' ? 'info' : 'warning')"
                      >
                        Mặt: {{ row.faceStatus === 'UNAVAILABLE' ? 'Tạm ngưng' : row.faceStatus }}
                      </el-tag>
                    </div>
                  </div>
                </template>
              </el-table-column>

              <el-table-column label="Thao tác" width="220" fixed="right">
                <template #default="{ row }">
                  <div class="action-buttons-cell">
                    <template v-if="exam?.status === 'PUBLISHED' || exam?.status === 'RUNNING'">
                      <!-- HOLD Actions -->
                      <template v-if="row.status === 'HOLD'">
                        <el-button type="success" size="small" @click="handleAllowEntry(row)">Cho phép</el-button>
                        <el-button type="danger" size="small" plain @click="handleDenyEntry(row)">Từ chối</el-button>
                        <el-button size="small" plain @click="handleResetStudent(row)">Reset</el-button>
                      </template>

                      <!-- JOINED Actions (Waiting in Lobby) -->
                      <template v-else-if="row.status === 'JOINED'">
                        <el-button type="danger" size="small" plain @click="handleDenyEntry(row)">Từ chối</el-button>
                        <el-button size="small" plain @click="handleResetStudent(row)">Reset lượt</el-button>
                      </template>

                      <!-- DENIED Actions -->
                      <template v-else-if="row.status === 'DENIED'">
                        <el-button type="success" size="small" @click="handleAllowEntry(row)">Cho phép lại</el-button>
                        <el-button size="small" plain @click="handleResetStudent(row)">Reset lượt</el-button>
                      </template>

                      <!-- Active Taking Actions -->
                      <template v-else-if="row.status === 'IN_PROGRESS'">
                        <el-button
                          type="warning"
                          size="small"
                          plain
                          title="Gửi cảnh báo tới màn hình thí sinh"
                          @click="openWarnDialog(row)"
                        >
                          Cảnh báo
                        </el-button>
                        <el-dropdown trigger="click" @command="(cmd: string) => handleStudentAction(cmd, row)">
                          <el-button size="small" plain>
                            Thêm <el-icon class="el-icon--right"><ArrowDown /></el-icon>
                          </el-button>
                          <template #dropdown>
                            <el-dropdown-menu>
                              <el-dropdown-item command="extend">Gia hạn riêng</el-dropdown-item>
                              <el-dropdown-item command="approve_device">Duyệt đổi thiết bị</el-dropdown-item>
                              <el-dropdown-item command="force_submit" divided style="color: #ef4444;">
                                Ép nộp bài
                              </el-dropdown-item>
                              <el-dropdown-item command="reset">Reset lượt</el-dropdown-item>
                            </el-dropdown-menu>
                          </template>
                        </el-dropdown>
                      </template>

                      <!-- Other Statuses (e.g. SUBMITTED) -->
                      <template v-else>
                        <el-button size="small" plain @click="handleResetStudent(row)">
                          Reset lượt
                        </el-button>
                      </template>
                    </template>

                    <!-- Always Allow Timeline -->
                    <el-button link type="primary" size="small" @click="openTimelineDrawer(row)">
                      Timeline
                    </el-button>
                  </div>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </div>

        <!-- Right: Realtime Activity & Violation Feed -->
        <aside class="cockpit-sidebar">
          <div class="feed-card">
            <div class="feed-header">
              <div class="feed-title">
                <span class="live-pulse-dot"></span>
                <span>Nhật ký vi phạm & Hoạt động</span>
              </div>
              <span class="feed-count">{{ recentEvents.length }}</span>
            </div>

            <div class="feed-stream" v-if="recentEvents.length > 0">
              <div
                v-for="ev in recentEvents"
                :key="ev.id + '-' + ev.serverTs"
                class="feed-item"
                :class="getFeedItemClass(ev)"
                @click="openTimelineByAttemptId(ev.attemptId, ev.studentCode, ev.fullName)"
              >
                <div class="feed-item-top">
                  <span class="feed-student">{{ ev.studentCode }} - {{ ev.fullName }}</span>
                  <span class="feed-time">{{ formatTime(ev.serverTs) }}</span>
                </div>
                <div class="feed-item-desc">
                  <span class="feed-badge" :class="getEventBadgeClass(ev.type)">{{ getEventLabel(ev.type) }}</span>
                  <span v-if="ev.meta" class="feed-meta">{{ ev.meta }}</span>
                </div>
              </div>
            </div>

            <div v-else class="feed-empty">
              <el-icon class="empty-icon"><InfoFilled /></el-icon>
              <span>Chưa có sự kiện nào được ghi nhận</span>
            </div>
          </div>
        </aside>
      </div>
    </div>

    <!-- QR Presentation Modal -->
    <el-dialog v-model="showQrModal" title="Mã QR Phòng Thi & Chế độ Máy Chiếu" width="480px" align-center>
      <div class="qr-presentation-body">
        <RotatingQrCard
          :join-url="joinUrl"
          :join-code="qrInfo?.joinCode || exam?.joinCode"
          :qr-url-warning="qrInfo?.warning"
          :rotating="Boolean(exam?.qrRotating)"
          :rotate-seconds="30"
          :subject-name="exam?.title"
          :class-name="exam?.courseSectionName"
          :room-label="exam?.roomLabel"
          @refresh="loadData"
        />
        <p class="join-url-text" style="margin-top: 8px;">{{ joinUrl }}</p>
        <el-button plain @click="copyJoinUrl">
          <el-icon><CopyDocument /></el-icon> Sao chép liên kết vào thi
        </el-button>
      </div>
    </el-dialog>

    <!-- Student Detail Timeline Drawer -->
    <el-drawer
      v-model="showTimelineDrawer"
      title="Dòng thời gian bài làm & Vi phạm"
      size="480px"
      direction="rtl"
    >
      <div v-if="selectedStudentForTimeline" class="drawer-student-header">
        <div class="drawer-name-row">
          <div class="drawer-avatar">{{ selectedStudentForTimeline.fullName.charAt(0) }}</div>
          <div class="drawer-info">
            <h3 class="drawer-fullname">{{ selectedStudentForTimeline.fullName }}</h3>
            <span class="drawer-mssv">{{ selectedStudentForTimeline.studentCode }}</span>
          </div>
        </div>
        <div class="drawer-stats-row">
          <div class="stat-box">
            <span class="stat-k">Trạng thái</span>
            <span class="stat-v">{{ getStatusLabel(selectedStudentForTimeline.status) }}</span>
          </div>
          <div class="stat-box">
            <span class="stat-k">Đã làm</span>
            <span class="stat-v">{{ selectedStudentForTimeline.answeredCount || 0 }} câu</span>
          </div>
          <div class="stat-box">
            <span class="stat-k">Vi phạm</span>
            <span class="stat-v text-danger-bold">{{ selectedStudentForTimeline.violationCount || 0 }} lần</span>
          </div>
        </div>
      </div>

      <div class="timeline-body" v-loading="timelineLoading">
        <el-timeline v-if="studentTimelineEvents.length > 0">
          <el-timeline-item
            v-for="item in studentTimelineEvents"
            :key="item.id"
            :timestamp="formatFullTime(item.serverTs)"
            :type="getTimelineItemType(item)"
            :hollow="!item.counted"
          >
            <div class="timeline-content">
              <div class="timeline-title-row">
                <span class="timeline-label" :class="item.counted ? 'text-danger-bold' : ''">
                  {{ getEventLabel(item.type) }}
                </span>
                <span v-if="item.counted" class="violation-tag">Tính vi phạm</span>
              </div>
              <p v-if="item.meta" class="timeline-meta">{{ item.meta }}</p>
            </div>
          </el-timeline-item>
        </el-timeline>
        <div v-else class="empty-timeline">
          <span>Chưa có dữ liệu sự kiện nào cho thí sinh này</span>
        </div>
      </div>
    </el-drawer>

    <!-- Teacher Warning Modal Dialog -->
    <el-dialog v-model="showWarnDialog" title="Gửi cảnh báo tới thí sinh" width="500px">
      <div v-if="selectedStudentForAction">
        <p class="action-target-desc">
          Gửi thông điệp cảnh báo tới: <strong>{{ selectedStudentForAction.fullName }}</strong> ({{ selectedStudentForAction.studentCode }})
        </p>
        <div style="margin-bottom: 10px;">
          <div style="font-size: 12px; color: #64748b; margin-bottom: 6px;">Mẫu câu nhắc nhở nhanh (bấm để điền):</div>
          <div style="display: flex; flex-wrap: wrap; gap: 6px;">
            <el-tag
              v-for="tpl in quickWarnTemplates"
              :key="tpl"
              effect="plain"
              type="warning"
              style="cursor: pointer;"
              @click="warnMessageText = tpl"
            >
              + {{ tpl }}
            </el-tag>
          </div>
        </div>
        <el-input
          v-model="warnMessageText"
          type="textarea"
          :rows="3"
          placeholder="Nhập nội dung cảnh báo..."
        />
      </div>
      <template #footer>
        <el-button @click="showWarnDialog = false">Huỷ</el-button>
        <el-button type="danger" :loading="actionLoading" @click="confirmSendWarning">
          Gửi cảnh báo ngay
        </el-button>
      </template>
    </el-dialog>

    <!-- Teacher Extend Time Modal Dialog -->
    <el-dialog v-model="showExtendDialog" title="Gia hạn thời gian riêng cho thí sinh" width="400px">
      <div v-if="selectedStudentForAction">
        <p class="action-target-desc">
          Gia hạn làm bài cho: <strong>{{ selectedStudentForAction.fullName }}</strong> ({{ selectedStudentForAction.studentCode }})
        </p>
        <el-radio-group v-model="extendMinutesValue" size="default">
          <el-radio-button :value="5">+5 phút</el-radio-button>
          <el-radio-button :value="10">+10 phút</el-radio-button>
          <el-radio-button :value="15">+15 phút</el-radio-button>
          <el-radio-button :value="20">+20 phút</el-radio-button>
          <el-radio-button :value="30">+30 phút</el-radio-button>
        </el-radio-group>
      </div>
      <template #footer>
        <el-button @click="showExtendDialog = false">Huỷ</el-button>
        <el-button type="primary" :loading="actionLoading" @click="confirmExtendStudent">
          Xác nhận gia hạn
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted, onUnmounted, nextTick } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessage, ElMessageBox, ElNotification } from 'element-plus';
import {
  VideoPlay, SwitchButton, Timer, ArrowDown, FullScreen, Refresh, CopyDocument,
  WarningFilled, Warning, InfoFilled, EditPen
} from '@element-plus/icons-vue';
import QRCode from 'qrcode';
import dayjs from 'dayjs';
import { copyToClipboard } from '@/utils/clipboard';
import PageHeader from '@/components/ui/PageHeader.vue';
import StatCard from '@/components/ui/StatCard.vue';
import RotatingQrCard from '@/components/ui/RotatingQrCard.vue';
import { examApi, type ExamDto } from '@/api/exam';
import {
  startExam, endExam, extendExam, allowEntry, allowAllHoldEntries, denyEntry,
  getMonitoringSnapshot, getAttemptEvents, warnStudent, forceSubmitStudent,
  forceSubmitAll, extendStudent, resetAttempt, approveDeviceReset,
  type LobbyStudentDto, type ExamEventResponseDto
} from '@/api/attempt';
import { useExamSocket, type ExamSocketEnvelope } from '@/composables/useExamSocket';

const route = useRoute();
const examId = computed(() => Number(route.params.id) || 0);

const exam = ref<ExamDto | null>(null);
const students = ref<LobbyStudentDto[]>([]);
const recentEvents = ref<ExamEventResponseDto[]>([]);
const loading = ref(false);
const actionLoading = ref(false);
const filterTab = ref('ALL');
const searchQuery = ref('');

const showQrModal = ref(false);
const qrCanvas = ref<HTMLCanvasElement | null>(null);

// Interactive Drawers and Dialogs
const showTimelineDrawer = ref(false);
const timelineLoading = ref(false);
const selectedStudentForTimeline = ref<LobbyStudentDto | null>(null);
const studentTimelineEvents = ref<ExamEventResponseDto[]>([]);

const showWarnDialog = ref(false);
const warnMessageText = ref('Vui lòng tập trung làm bài, không chuyển tab hoặc thoát toàn màn hình!');
const quickWarnTemplates = [
  'Vui lòng tập trung làm bài, không chuyển tab hoặc thoát toàn màn hình!',
  'Còn 5 phút hết giờ, kiểm tra lại đáp án trước khi nộp bài!',
  'Giữ màn hình mở cho đến khi hiện thông báo Đã nộp bài thành công!',
  'Vui lòng ngồi ngay ngắn trước camera để hệ thống xác thực khuôn mặt!',
];
const selectedStudentForAction = ref<LobbyStudentDto | null>(null);

const showExtendDialog = ref(false);
const extendMinutesValue = ref(10);

// Socket setup
const { isConnected, connect: connectSocket, disconnect: disconnectSocket } = useExamSocket({
  examId: () => examId.value,
  role: 'TEACHER',
  onEvent: handleSocketEvent
});

let wsDisconnectTimer: any = null;
let fallbackPollingTimer: any = null;

watch(isConnected, (connected, wasConnected) => {
  if (connected) {
    if (wsDisconnectTimer) {
      clearTimeout(wsDisconnectTimer);
      wsDisconnectTimer = null;
    }
    if (fallbackPollingTimer) {
      clearInterval(fallbackPollingTimer);
      fallbackPollingTimer = null;
    }
    // S3: Sau mỗi lần WS reconnect gọi lại REST snapshot (resync)
    if (wasConnected === false) {
      loadData();
    }
  } else {
    // S3: Bật polling dự phòng 3s tự động khi WS không kết nối được sau 5s (A41)
    if (!wsDisconnectTimer) {
      wsDisconnectTimer = setTimeout(() => {
        if (!isConnected.value && !fallbackPollingTimer) {
          fallbackPollingTimer = setInterval(() => {
            if (!isConnected.value) {
              loadData();
            }
          }, 3000);
        }
      }, 5000);
    }
  }
});

function handleSocketEvent(event: ExamSocketEnvelope) {
  if (event.type === 'STUDENT_REMOVED') {
    const data = event.data as { attemptId?: number; studentCode?: string };
    if (data?.attemptId) {
      students.value = students.value.filter(s => s.attemptId !== data.attemptId);
      ElMessage.info(`Thí sinh ${data.studentCode || ''} đã được reset/xoá lượt thi và sẽ xin vào lại.`);
    }
  } else if (event.type === 'STUDENT_JOINED' || event.type === 'STUDENT_HOLD' || event.type === 'STUDENT_DENIED') {
    const student = event.data as LobbyStudentDto;
    const existingIndex = students.value.findIndex(s => s.attemptId === student.attemptId);
    if (existingIndex >= 0) {
      students.value[existingIndex] = student;
    } else {
      students.value.push(student);
      if (event.type === 'STUDENT_HOLD') {
        ElMessage.warning(`Thí sinh ${student.studentCode} (${student.fullName}) đang chờ duyệt vị trí (HOLD).`);
      } else {
        ElMessage.success(`Thí sinh ${student.studentCode} (${student.fullName}) vừa vào phòng thi.`);
      }
    }
  } else if (event.type === 'ATTEMPT_UPDATED' || event.type === 'SUBMITTED') {
    const student = event.data as LobbyStudentDto;
    const idx = students.value.findIndex(s => s.attemptId === student.attemptId);
    if (idx >= 0) {
      students.value[idx] = { ...students.value[idx], ...student };
    }
  } else if (event.type === 'EVENT') {
    // S3: Nhận mọi sự kiện mềm/INFO/NETWORK/CLIENT_ERROR từ sinh viên (sự kiện counted=true sẽ được VIOLATION xử lý tránh trùng lặp)
    const ev = event.data as any;
    if (ev) {
      if (!ev.counted) {
        recentEvents.value.unshift({
          id: Date.now(),
          examId: examId.value,
          attemptId: ev.attemptId,
          studentCode: ev.studentCode,
          fullName: ev.fullName,
          type: ev.type,
          severity: ev.severity || 'INFO',
          counted: false,
          meta: ev.meta,
          serverTs: ev.serverTs || new Date().toISOString()
        });
        if (recentEvents.value.length > 50) recentEvents.value.pop();
      }

      if (ev.severity === 'ERROR' || ev.type === 'SUBMIT_FAILED' || ev.type === 'CLIENT_ERROR') {
        ElNotification({
          title: `Lỗi từ thí sinh ${ev.studentCode}`,
          message: `${ev.fullName}: ${ev.meta || getEventLabel(ev.type)}`,
          type: 'error',
          duration: 5000
        });
      }
    }
  } else if (event.type === 'VIOLATION') {
    const v = event.data as any;
    if (v) {
      recentEvents.value.unshift({
        id: Date.now(),
        examId: examId.value,
        attemptId: v.attemptId,
        studentCode: v.studentCode,
        fullName: v.fullName,
        type: v.type,
        severity: v.severity || 'WARN',
        counted: true,
        meta: v.meta,
        serverTs: v.serverTs || new Date().toISOString()
      });
      if (recentEvents.value.length > 50) recentEvents.value.pop();

      const st = students.value.find(s => s.attemptId === v.attemptId);
      if (st) {
        st.violationCount = v.violationCount;
      }

      ElNotification({
        title: `Cảnh báo: ${v.studentCode}`,
        message: `${v.fullName} vi phạm: ${getEventLabel(v.type)} (Lần ${v.violationCount}/${v.maxViolations})`,
        type: 'warning',
        duration: 4000
      });
    }
  } else if (event.type === 'FACE_ALERT') {
    const data = event.data as any;
    if (data) {
      ElNotification({
        title: `Cảnh báo khuôn mặt: ${data.studentCode || ''}`,
        message: data.message || `Thí sinh ${data.fullName || ''} xác thực khuôn mặt không khớp!`,
        type: 'error',
        duration: 6000
      });
    }
  } else if (event.type === 'DEVICE_ALERT') {
    const data = event.data as any;
    if (data) {
      ElNotification({
        title: `Cảnh báo thiết bị: ${data.studentCode || ''}`,
        message: data.message || `Thí sinh ${data.fullName || ''} có cảnh báo về thiết bị`,
        type: 'warning',
        duration: 5000
      });
    }
  } else if (event.type === 'EXAM_STARTED') {
    if (exam.value) exam.value.status = 'RUNNING';
  } else if (event.type === 'EXAM_ENDED') {
    if (exam.value) exam.value.status = 'ENDED';
  }
}

// Computed KPIs
const inProgressCount = computed(() => students.value.filter(s => s.status === 'IN_PROGRESS').length);
const submittedCount = computed(() => students.value.filter(s => s.status === 'SUBMITTED').length);
const holdCount = computed(() => students.value.filter(s => s.status === 'HOLD').length);
const offlineCount = computed(() => students.value.filter(s => !s.online && s.status === 'IN_PROGRESS').length);
const violationCount = computed(() => students.value.filter(s => (s.violationCount || 0) > 0).length);

const filteredStudents = computed(() => {
  return students.value.filter(s => {
    if (filterTab.value === 'HOLD' && s.status !== 'HOLD') return false;
    if (filterTab.value === 'IN_PROGRESS' && s.status !== 'IN_PROGRESS') return false;
    if (filterTab.value === 'SUBMITTED' && s.status !== 'SUBMITTED') return false;
    if (filterTab.value === 'OFFLINE' && (s.online || s.status !== 'IN_PROGRESS')) return false;
    if (filterTab.value === 'VIOLATION' && (s.violationCount || 0) === 0) return false;

    if (searchQuery.value.trim()) {
      const q = searchQuery.value.trim().toLowerCase();
      const codeMatch = s.studentCode.toLowerCase().includes(q);
      const nameMatch = (s.fullName || '').toLowerCase().includes(q);
      return codeMatch || nameMatch;
    }
    return true;
  });
});

const qrInfo = ref<any>(null);

const joinUrl = computed(() => {
  return qrInfo.value?.joinUrl || '';
});

async function loadData() {
  if (!examId.value) return;
  loading.value = true;
  try {
    const [examRes, snapshot, qrRes] = await Promise.all([
      examApi.getExam(examId.value),
      getMonitoringSnapshot(examId.value),
      examApi.getQr(examId.value).catch(() => null)
    ]);
    exam.value = examRes.data;
    students.value = snapshot.candidates || [];
    recentEvents.value = snapshot.recentEvents || [];
    if (qrRes?.data) {
      qrInfo.value = qrRes.data;
    }

    if (showQrModal.value) {
      renderQr();
    }
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi tải dữ liệu phòng thi');
  } finally {
    loading.value = false;
  }
}

async function handleStartExam() {
  ElMessageBox.confirm(
    'Bắt đầu bài thi sẽ cho phép toàn bộ thí sinh trong phòng nhận đề và bắt đầu tính giờ làm bài. Tiếp tục?',
    'Xác nhận bắt đầu thi',
    { confirmButtonText: 'Bắt đầu ngay', cancelButtonText: 'Huỷ', type: 'success' }
  ).then(async () => {
    actionLoading.value = true;
    try {
      const updated = await startExam(examId.value);
      exam.value = updated;
      ElMessage.success('Đã bắt đầu bài thi thành công!');
      loadData();
    } catch (err: any) {
      ElMessage.error(err.message || 'Lỗi khi bắt đầu thi');
    } finally {
      actionLoading.value = false;
    }
  }).catch(() => {});
}

async function handleEndExam() {
  ElMessageBox.confirm(
    'Kết thúc bài thi sẽ ép nộp toàn bộ các bài đang làm và từ chối các thí sinh chưa vào. Bạn có chắc chắn muốn kết thúc?',
    'Cảnh báo kết thúc bài thi',
    { confirmButtonText: 'Kết thúc bài thi', cancelButtonText: 'Huỷ', type: 'warning' }
  ).then(async () => {
    actionLoading.value = true;
    try {
      const updated = await endExam(examId.value);
      exam.value = updated;
      ElMessage.success('Đã kết thúc bài thi!');
      loadData();
    } catch (err: any) {
      ElMessage.error(err.message || 'Lỗi khi kết thúc bài thi');
    } finally {
      actionLoading.value = false;
    }
  }).catch(() => {});
}

async function handleForceSubmitAll() {
  ElMessageBox.confirm(
    `Bạn có chắc chắn muốn ép nộp toàn bộ ${inProgressCount.value} thí sinh đang làm bài không?`,
    'Xác nhận ép nộp toàn bộ',
    { confirmButtonText: 'Ép nộp tất cả', cancelButtonText: 'Huỷ', type: 'error' }
  ).then(async () => {
    actionLoading.value = true;
    try {
      await forceSubmitAll(examId.value);
      ElMessage.success('Đã ép nộp bài cho toàn bộ thí sinh!');
      loadData();
    } catch (err: any) {
      ElMessage.error(err.message || 'Lỗi khi ép nộp bài');
    } finally {
      actionLoading.value = false;
    }
  }).catch(() => {});
}

async function handleExtendCommand(minutes: number) {
  try {
    await extendExam(examId.value, minutes);
    ElMessage.success(`Đã gia hạn thêm ${minutes} phút cho toàn bộ bài thi!`);
    loadData();
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi gia hạn bài thi');
  }
}

async function handleAllowEntry(row: LobbyStudentDto) {
  try {
    const updated = await allowEntry(examId.value, row.attemptId);
    const idx = students.value.findIndex(s => s.attemptId === row.attemptId);
    if (idx >= 0) students.value[idx] = updated;
    ElMessage.success(`Đã cho phép ${row.studentCode} (${row.fullName}) vào thi.`);
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi phê duyệt');
  }
}

async function handleAllowAllHold() {
  if (holdCount.value <= 0) return;
  try {
    await ElMessageBox.confirm(
      `Bạn có chắc chắn muốn cho phép tất cả ${holdCount.value} thí sinh đang chờ (HOLD) vào phòng thi cùng lúc?`,
      'Duyệt hàng loạt thí sinh HOLD',
      { confirmButtonText: 'Cho phép tất cả', cancelButtonText: 'Huỷ', type: 'success' }
    );
  } catch {
    return;
  }

  actionLoading.value = true;
  try {
    const approvedList = await allowAllHoldEntries(
      examId.value,
      'Giảng viên duyệt nhanh tất cả thí sinh HOLD tại phòng thi'
    );
    const map = new Map(approvedList.map((a) => [a.attemptId, a]));
    students.value = students.value.map((s) => map.get(s.attemptId) || s);
    ElMessage.success(`Đã duyệt ${approvedList.length} thí sinh vào phòng thi!`);
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi duyệt hàng loạt');
  } finally {
    actionLoading.value = false;
  }
}

async function handleDenyEntry(row: LobbyStudentDto) {
  try {
    const updated = await denyEntry(examId.value, row.attemptId);
    const idx = students.value.findIndex(s => s.attemptId === row.attemptId);
    if (idx >= 0) students.value[idx] = updated;
    ElMessage.warning(`Đã từ chối ${row.studentCode} (${row.fullName}).`);
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi từ chối');
  }
}

function openWarnDialog(row: LobbyStudentDto) {
  selectedStudentForAction.value = row;
  warnMessageText.value = 'Vui lòng tập trung làm bài, không chuyển tab hoặc thoát toàn màn hình!';
  showWarnDialog.value = true;
}

async function confirmSendWarning() {
  if (!selectedStudentForAction.value || !warnMessageText.value.trim()) return;
  actionLoading.value = true;
  try {
    await warnStudent(examId.value, selectedStudentForAction.value.attemptId, warnMessageText.value.trim());
    ElMessage.success('Đã gửi cảnh báo tới thí sinh');
    showWarnDialog.value = false;
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi gửi cảnh báo');
  } finally {
    actionLoading.value = false;
  }
}

function handleStudentAction(command: string, row: LobbyStudentDto) {
  selectedStudentForAction.value = row;
  if (command === 'extend') {
    extendMinutesValue.value = 10;
    showExtendDialog.value = true;
  } else if (command === 'force_submit') {
    ElMessageBox.confirm(
      `Bạn có chắc chắn muốn ép thu bài của thí sinh ${row.fullName} (${row.studentCode}) không?`,
      'Xác nhận ép nộp bài',
      { confirmButtonText: 'Ép nộp bài', cancelButtonText: 'Huỷ', type: 'error' }
    ).then(async () => {
      try {
        await forceSubmitStudent(examId.value, row.attemptId);
        ElMessage.success(`Đã ép nộp bài của ${row.studentCode}`);
        loadData();
      } catch (e: any) {
        ElMessage.error(e.message || 'Lỗi ép nộp bài');
      }
    }).catch(() => {});
  } else if (command === 'approve_device') {
    approveDeviceReset(examId.value, row.attemptId)
      .then(() => {
        ElMessage.success(`Đã mở khoá thiết bị cho ${row.studentCode}. Thí sinh có thể bấm Vào phòng thi trên máy mới.`);
        loadData();
      })
      .catch((e: any) => ElMessage.error(e.message || 'Lỗi mở khoá thiết bị'));
  } else if (command === 'reset') {
    handleResetStudent(row);
  }
}

async function confirmExtendStudent() {
  if (!selectedStudentForAction.value) return;
  actionLoading.value = true;
  try {
    await extendStudent(examId.value, selectedStudentForAction.value.attemptId, extendMinutesValue.value);
    ElMessage.success(`Đã gia hạn ${extendMinutesValue.value} phút cho ${selectedStudentForAction.value.studentCode}`);
    showExtendDialog.value = false;
    loadData();
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi gia hạn');
  } finally {
    actionLoading.value = false;
  }
}

async function handleResetStudent(row: LobbyStudentDto) {
  ElMessageBox.confirm(
    `Thiết lập lại sẽ xoá lượt thi hiện tại của thí sinh ${row.fullName} (${row.studentCode}) để thí sinh quét mã, lấy vị trí/khuôn mặt và xin duyệt vào lại từ đầu (như Điểm danh). Bạn có chắc chắn?`,
    'Xác nhận Reset lượt thi',
    { confirmButtonText: 'Đồng ý Reset', cancelButtonText: 'Huỷ', type: 'warning' }
  ).then(async () => {
    try {
      await resetAttempt(examId.value, row.attemptId);
      ElMessage.success(`Đã xoá lượt thi của ${row.studentCode} để thí sinh xin vào lại.`);
      students.value = students.value.filter(s => s.attemptId !== row.attemptId);
      loadData();
    } catch (e: any) {
      ElMessage.error(e.message || 'Lỗi khi reset lượt thi');
    }
  }).catch(() => {});
}

async function openTimelineDrawer(row: LobbyStudentDto) {
  selectedStudentForTimeline.value = row;
  showTimelineDrawer.value = true;
  timelineLoading.value = true;
  try {
    studentTimelineEvents.value = await getAttemptEvents(examId.value, row.attemptId);
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi tải timeline');
  } finally {
    timelineLoading.value = false;
  }
}

function openTimelineByAttemptId(attemptId: number, studentCode: string, fullName: string) {
  const found = students.value.find(s => s.attemptId === attemptId) || {
    attemptId,
    studentCode,
    fullName,
    status: 'IN_PROGRESS',
    answeredCount: 0,
    violationCount: 0,
    online: true,
    joinedAt: ''
  };
  openTimelineDrawer(found as LobbyStudentDto);
}

// Helpers
function getStatusLabel(st: string): string {
  switch (st) {
    case 'JOINED': return 'Đã vào phòng';
    case 'HOLD': return 'Chờ duyệt vị trí';
    case 'IN_PROGRESS': return 'Đang làm bài';
    case 'SUBMITTED': return 'Đã nộp bài';
    case 'DENIED': return 'Bị từ chối';
    default: return st;
  }
}

function getStatusPillClass(st: string): string {
  switch (st) {
    case 'JOINED': return 'pill-joined';
    case 'HOLD': return 'pill-hold';
    case 'IN_PROGRESS': return 'pill-inprogress';
    case 'SUBMITTED': return 'pill-submitted';
    case 'DENIED': return 'pill-denied';
    default: return '';
  }
}

function getGeoFlagLabel(f?: string): string {
  if (!f || f === 'OK') return 'Vị trí hợp lệ';
  if (f === 'OUT_OF_RANGE') return 'Ngoài phạm vi';
  if (f === 'LOW_ACCURACY') return 'Sai số lớn';
  if (f === 'NO_GPS') return 'Chưa có toạ độ';
  return f;
}

function getGeoFlagClass(f?: string): string {
  if (!f || f === 'OK') return 'flag-ok';
  if (f === 'OUT_OF_RANGE') return 'flag-danger';
  return 'flag-warn';
}

function getEventLabel(type: string): string {
  switch (type) {
    case 'TAB_HIDDEN': return 'Rời tab bài thi';
    case 'FULLSCREEN_EXIT': return 'Thoát toàn màn hình';
    case 'PAGE_RELOAD': return 'Tải lại trang';
    case 'MULTI_TAB': return 'Mở nhiều tab thi';
    case 'DEVICE_CHANGED': return 'Đổi thiết bị thi';
    case 'WINDOW_BLUR': return 'Mất tiêu điểm cửa sổ';
    case 'COPY': return 'Sao chép nội dung';
    case 'CUT': return 'Cắt nội dung';
    case 'PASTE': return 'Dán nội dung';
    case 'DEVTOOLS_KEY': return 'Phím tắt DevTools';
    case 'PRINT_SCREEN': return 'Chụp màn hình';
    case 'QUESTION_VIEW': return 'Xem câu hỏi';
    case 'ANSWER_CHANGE': return 'Đổi câu trả lời';
    case 'SUBMITTED': return 'Nộp bài thi';
    default: return type;
  }
}

function getEventBadgeClass(type: string): string {
  if (['TAB_HIDDEN', 'FULLSCREEN_EXIT', 'MULTI_TAB', 'DEVICE_CHANGED'].includes(type)) {
    return 'badge-danger';
  }
  if (['WINDOW_BLUR', 'COPY', 'CUT', 'PASTE', 'DEVTOOLS_KEY', 'PRINT_SCREEN'].includes(type)) {
    return 'badge-warn';
  }
  return 'badge-info';
}

function getFeedItemClass(ev: ExamEventResponseDto): string {
  if (ev.counted) return 'feed-danger';
  if (ev.severity === 'WARN') return 'feed-warn';
  return 'feed-info';
}

function getTimelineItemType(item: ExamEventResponseDto): '' | 'primary' | 'success' | 'warning' | 'danger' | 'info' {
  if (item.counted) return 'danger';
  if (item.severity === 'WARN') return 'warning';
  if (item.type === 'SUBMITTED') return 'success';
  return 'info';
}

function tableRowClassName({ row }: { row: LobbyStudentDto }) {
  if (row.violationCount > 1) return 'row-danger-violation';
  if (row.status === 'HOLD') return 'row-hold-highlight';
  return '';
}

function formatTime(val?: string): string {
  if (!val) return '—';
  return dayjs(val).format('HH:mm:ss');
}

function formatFullTime(val?: string): string {
  if (!val) return '—';
  return dayjs(val).format('HH:mm:ss DD/MM/YYYY');
}

async function copyJoinUrl() {
  if (joinUrl.value) {
    const ok = await copyToClipboard(joinUrl.value);
    if (ok) {
      ElMessage.success('Đã sao chép liên kết vào thi!');
    } else {
      ElMessage.warning(`Liên kết: ${joinUrl.value}`);
    }
  }
}

async function renderQr() {
  await nextTick();
  if (qrCanvas.value && joinUrl.value) {
    try {
      await QRCode.toCanvas(qrCanvas.value, joinUrl.value, {
        width: 280,
        margin: 2,
        color: { dark: '#0f172a', light: '#ffffff' }
      });
    } catch (e) {
      console.warn('QR render error:', e);
    }
  }
}

let autoPollTimer: any = null;

async function pollMonitoringSnapshot() {
  if (!examId.value || document.visibilityState === 'hidden') return;
  try {
    const snapshot = await getMonitoringSnapshot(examId.value);
    if (snapshot) {
      if (snapshot.candidates) {
        students.value = snapshot.candidates;
      }
      if (snapshot.recentEvents && snapshot.recentEvents.length > 0) {
        recentEvents.value = snapshot.recentEvents;
      }
    }
  } catch {
    // silent background polling
  }
}

watch(examId, (newId) => {
  if (newId) {
    loadData();
    connectSocket(newId);
  }
});

onMounted(() => {
  loadData();
  if (examId.value) {
    connectSocket(examId.value);
  }
  // P4: Tự động cập nhật 3s một lần (không cần reload trang)
  autoPollTimer = setInterval(pollMonitoringSnapshot, 3000);
});

onUnmounted(() => {
  disconnectSocket();
  if (wsDisconnectTimer) clearTimeout(wsDisconnectTimer);
  if (fallbackPollingTimer) clearInterval(fallbackPollingTimer);
  if (autoPollTimer) clearInterval(autoPollTimer);
});
</script>

<style scoped lang="scss">
.exam-room-view {
  display: flex;
  flex-direction: column;
  gap: 20px;
  min-width: 0;
  container-type: inline-size;
  container-name: exam-room;
}

.content-body {
  min-width: 0;
  width: 100%;
  max-width: 1680px;
  margin: 0 auto;
  padding: 20px 24px;
  box-sizing: border-box;
}

.kpi-banner {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 16px;
  margin-bottom: 20px;
}

.start-exam-btn {
  background: #10b981 !important;
  border-color: #10b981 !important;
  font-weight: 700;
  color: #fff !important;
}

/* Split Cockpit Layout */
.cockpit-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 340px;
  gap: 20px;
  align-items: start;
  min-width: 0;
}

.cockpit-main {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
}

.room-filter-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}

.filter-search-box {
  display: flex;
  gap: 8px;
}

.text-danger-bold {
  color: #ef4444;
  font-weight: 700;
}

/* Table Card */
.table-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  overflow-x: auto;
  overflow-y: hidden;
  min-width: 0;
  box-shadow: var(--sh-card);
}

.mssv-col {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.mssv-badge {
  font-weight: 700;
  font-family: monospace;
  font-size: 13px;
  color: #0369a1;
}

.device-tag {
  font-size: 10px;
  color: #94a3b8;
  font-family: monospace;
}

.name-status-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.student-full-name {
  font-weight: 600;
  color: #0f172a;
}

.online-indicator {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  display: inline-block;

  &.is-online {
    background: #10b981;
    box-shadow: 0 0 0 2px rgba(16, 185, 129, 0.2);
    animation: pulse-green 2s infinite;
  }
  &.is-offline {
    background: #cbd5e1;
  }
}

.status-pill {
  display: inline-block;
  padding: 3px 10px;
  border-radius: 20px;
  font-size: 12px;
  font-weight: 600;

  &.pill-joined { background: #dcfce7; color: #15803d; }
  &.pill-hold { background: #fef3c7; color: #b45309; }
  &.pill-inprogress { background: #e0f2fe; color: #0369a1; }
  &.pill-submitted { background: #f1f5f9; color: #475569; }
  &.pill-denied { background: #fee2e2; color: #b91c1c; }
}

.violation-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 8px;
  border-radius: 6px;
  font-size: 11px;
  font-weight: 700;

  &.pill-ok { background: #f0fdf4; color: #16a34a; }
  &.pill-warn { background: #fffbeb; color: #d97706; }
  &.pill-danger {
    background: #fef2f2;
    color: #dc2626;
    animation: pulse-danger 1.5s infinite;
  }
}

.geo-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;

  .geo-flag-badge {
    display: inline-block;
    font-size: 11px;
    font-weight: 600;
    width: fit-content;
    padding: 1px 6px;
    border-radius: 4px;

    &.flag-ok { background: #dcfce7; color: #15803d; }
    &.flag-danger { background: #fee2e2; color: #b91c1c; }
    &.flag-warn { background: #fef3c7; color: #b45309; }
  }

  .geo-dist { font-size: 11px; color: #64748b; }
}

.progress-num { font-weight: 700; color: #0284c7; }
.score-badge { font-weight: 800; color: #059669; font-size: 14px; }
.text-muted { color: #94a3b8; }
.text-warning { color: #d97706; font-size: 12px; font-weight: 600; }

.action-buttons-cell {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

/* Sidebar Feed */
.cockpit-sidebar {
  position: sticky;
  top: 80px;
  width: 340px;
  min-width: 340px;
  max-width: 340px;
  flex-shrink: 0;
  align-self: start;
  height: calc(100vh - 100px);
  max-height: calc(100vh - 100px);
  display: flex;
  flex-direction: column;

  .feed-card {
    background: var(--c-surface);
    border: 1px solid var(--c-border);
    border-radius: var(--r-lg);
    overflow: hidden;
    box-shadow: var(--sh-card);
    display: flex;
    flex-direction: column;
    height: 100%;
    max-height: 100%;
  }

  .feed-header {
    display: flex;
    justify-content: space-between;
    align-items: center;
    flex-shrink: 0;
    padding: 14px 16px;
    background: #f8fafc;
    border-bottom: 1px solid var(--c-border);

    .feed-title {
      display: flex;
      align-items: center;
      gap: 8px;
      font-size: 13px;
      font-weight: 700;
      color: #1e293b;
      min-width: 0;
    }

    .feed-count {
      background: #e2e8f0;
      color: #475569;
      font-size: 11px;
      font-weight: 700;
      padding: 2px 7px;
      border-radius: 10px;
      flex-shrink: 0;
    }
  }

  .feed-stream {
    flex: 1;
    min-height: 0;
    max-height: calc(100vh - 160px);
    overflow-y: auto;
    padding: 10px;
    display: flex;
    flex-direction: column;
    gap: 8px;
  }

  .feed-item {
    padding: 10px 12px;
    border-radius: 8px;
    border: 1px solid var(--c-border);
    cursor: pointer;
    transition: all 0.2s ease;

    &:hover {
      transform: translateX(-2px);
      box-shadow: 0 4px 10px rgba(0, 0, 0, 0.05);
    }

    &.feed-danger {
      background: #fef2f2;
      border-color: #fecaca;
    }
    &.feed-warn {
      background: #fffbeb;
      border-color: #fde68a;
    }
    &.feed-info {
      background: #f8fafc;
      border-color: #e2e8f0;
    }

    .feed-item-top {
      display: flex;
      justify-content: space-between;
      align-items: center;
      margin-bottom: 4px;

      .feed-student {
        font-size: 12px;
        font-weight: 700;
        color: #0f172a;
      }
      .feed-time {
        font-size: 11px;
        color: #94a3b8;
      }
    }

    .feed-item-desc {
      display: flex;
      align-items: center;
      gap: 6px;
      flex-wrap: wrap;

      .feed-badge {
        font-size: 11px;
        font-weight: 600;
        padding: 1px 6px;
        border-radius: 4px;

        &.badge-danger { background: #fee2e2; color: #b91c1c; }
        &.badge-warn { background: #fef3c7; color: #b45309; }
        &.badge-info { background: #e0f2fe; color: #0369a1; }
      }

      .feed-meta {
        font-size: 11px;
        color: #64748b;
        max-width: 170px;
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
      }
    }
  }

  .feed-empty {
    padding: 30px 16px;
    text-align: center;
    color: #94a3b8;
    font-size: 12px;
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 8px;

    .empty-icon { font-size: 24px; color: #cbd5e1; }
  }
}

/* Drawer Timeline */
.drawer-student-header {
  background: #f8fafc;
  border-radius: 10px;
  padding: 14px;
  margin-bottom: 20px;

  .drawer-name-row {
    display: flex;
    align-items: center;
    gap: 12px;
    margin-bottom: 12px;

    .drawer-avatar {
      width: 40px;
      height: 40px;
      border-radius: 50%;
      background: linear-gradient(135deg, #0284c7, #06b6d4);
      color: #fff;
      display: flex;
      align-items: center;
      justify-content: center;
      font-weight: 800;
      font-size: 16px;
    }

    .drawer-fullname {
      margin: 0;
      font-size: 15px;
      font-weight: 700;
      color: #0f172a;
    }
    .drawer-mssv {
      font-size: 12px;
      color: #64748b;
      font-family: monospace;
    }
  }

  .drawer-stats-row {
    display: grid;
    grid-template-columns: repeat(3, 1fr);
    gap: 8px;

    .stat-box {
      background: #fff;
      border: 1px solid #e2e8f0;
      border-radius: 6px;
      padding: 6px 10px;
      text-align: center;

      .stat-k { font-size: 11px; color: #64748b; display: block; }
      .stat-v { font-size: 13px; font-weight: 700; color: #0f172a; }
    }
  }
}

.timeline-content {
  .timeline-title-row {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-bottom: 2px;

    .timeline-label { font-size: 13px; font-weight: 600; color: #1e293b; }
    .violation-tag {
      background: #fee2e2;
      color: #b91c1c;
      font-size: 10px;
      font-weight: 700;
      padding: 1px 6px;
      border-radius: 4px;
    }
  }
  .timeline-meta { font-size: 12px; color: #64748b; margin: 0; }
}

.empty-timeline {
  text-align: center;
  padding: 40px 0;
  color: #94a3b8;
  font-size: 13px;
}

.action-target-desc {
  font-size: 13px;
  color: #334155;
  margin-bottom: 12px;
}

/* Row highlights */
:deep(.row-danger-violation) {
  background-color: #fff1f2 !important;
}
:deep(.row-hold-highlight) {
  background-color: #fffbeb !important;
}

/* Animations */
@keyframes pulse-green {
  0%, 100% { transform: scale(1); opacity: 1; }
  50% { transform: scale(1.3); opacity: 0.6; }
}
@keyframes pulse-danger {
  0%, 100% { transform: scale(1); }
  50% { transform: scale(1.05); }
}

.live-pulse-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #ef4444;
  animation: pulse-danger 1s infinite;
  display: inline-block;
}

@container exam-room (max-width: 820px) {
  .cockpit-layout {
    grid-template-columns: minmax(0, 1fr);
  }
  .cockpit-sidebar {
    position: static;
    width: 100%;
    min-width: 0;
    max-width: 100%;
    height: auto;
    max-height: 440px;

    .feed-card {
      height: 440px;
      max-height: 440px;
    }

    .feed-stream {
      max-height: 360px;
    }
  }
}

@media (max-width: 820px) {
  .cockpit-layout {
    grid-template-columns: minmax(0, 1fr);
  }
  .cockpit-sidebar {
    position: static;
    width: 100%;
    min-width: 0;
    max-width: 100%;
    height: auto;
    max-height: 440px;

    .feed-card {
      height: 440px;
      max-height: 440px;
    }

    .feed-stream {
      max-height: 360px;
    }
  }
}
</style>
