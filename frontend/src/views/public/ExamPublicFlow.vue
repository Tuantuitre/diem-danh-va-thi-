<template>
  <div class="exam-public-flow">
    <!-- Topbar (Teal -> Cyan gradient) -->
    <header class="public-topbar">
      <div class="topbar-inner">
        <div class="topbar-left">
          <div class="app-brand">
            <span class="brand-star">★</span>
            <span class="brand-text">QR Attend & Exam</span>
          </div>
          <span class="topbar-divider">|</span>
          <span class="exam-title-trunc" :title="examInfo?.title || 'Bài thi trực tuyến'">
            {{ examInfo?.title || 'Đang tải thông tin bài thi...' }}
          </span>
        </div>
        <div class="topbar-right">
          <span v-if="currentStep === 'taking'" class="server-timer" :class="{ 'timer-warning': timeLeftSeconds <= 300, 'timer-danger': timeLeftSeconds <= 60 }">
            <el-icon class="timer-icon"><Timer /></el-icon>
            <span class="timer-text">{{ formattedTimeLeft }}</span>
          </span>
          <div class="connection-status" :class="{ 'is-online': isConnected || currentStep !== 'lobby' }">
            <span class="pulse-dot"></span>
            <span class="status-label">{{ isConnected ? 'Realtime' : 'Trực tuyến' }}</span>
          </div>
        </div>
      </div>
    </header>

    <main class="flow-container">
      <!-- STEP 1: JOIN FORM -->
      <section v-if="currentStep === 'join'" class="flow-card-wrapper animate-fade-in">
        <DeviceGate
          :require-geo="Boolean(examInfo?.geoRequired)"
          :require-camera="Boolean(examInfo?.faceEnabled)"
          :desktop-policy="examInfo?.desktopPolicy || 'PENDING'"
        />

        <div class="exam-meta-banner">
          <div class="exam-type-pill" :class="examInfo?.type === 'MCQ' ? 'pill-mcq' : 'pill-essay'">
            {{ examInfo?.type === 'MCQ' ? 'Trắc nghiệm tự động' : 'Tự luận' }}
          </div>
          <h1 class="exam-main-title">{{ examInfo?.title || 'Phòng thi trực tuyến' }}</h1>
          <RoomBadge
            :subject-name="examInfo?.subjectName || examInfo?.courseSectionName"
            :class-name="examInfo?.className"
            :room-label="examInfo?.roomLabel"
          />
          <div class="meta-row">
            <span class="meta-item"><el-icon><Calendar /></el-icon> {{ examInfo?.courseSectionName || 'Học phần' }}</span>
            <span class="meta-item"><el-icon><Clock /></el-icon> {{ examInfo?.durationMinutes }} phút</span>
            <span v-if="examInfo?.geoRequired" class="meta-item meta-geo"><el-icon><Location /></el-icon> Yêu cầu GPS (≤ {{ examInfo?.geoRadiusM }}m)</span>
          </div>
          <div v-if="examInfo?.rules" class="exam-rules-box">
            <div class="rules-header"><el-icon><InfoFilled /></el-icon> Quy chế phòng thi</div>
            <p class="rules-body">{{ examInfo.rules }}</p>
          </div>
        </div>

        <div class="join-card">
          <h2 class="card-heading">Xác thực thông tin thí sinh</h2>
          <p class="card-subheading">Vui lòng nhập chính xác Mã số sinh viên và Họ tên đầy đủ để đối chiếu danh sách lớp học phần.</p>

          <el-form label-position="top" class="join-form" @submit.prevent="handleJoin">
            <el-form-item label="Mã số sinh viên (MSSV)" required>
              <el-input
                v-model="studentCode"
                placeholder="Ví dụ: 210001, 2021001..."
                size="large"
                clearable
                :prefix-icon="User"
              />
            </el-form-item>

            <el-form-item label="Họ và tên đầy đủ (Bắt buộc đối chiếu)" required>
              <el-input
                v-model="fullName"
                placeholder="Nhập đúng Họ và tên trong danh sách lớp"
                size="large"
                clearable
              />
            </el-form-item>

            <FaceCaptureDialog
              v-if="examInfo?.faceEnabled"
              v-model="faceImage"
            />

            <!-- Hộp báo giám thị mở khoá thiết bị khi đổi máy giữa ca thi (R5.2) -->
            <div v-if="deviceConflictDetected" class="device-conflict-alert">
              <div class="conflict-title">⚠️ MSSV này đang gắn với một thiết bị khác trong ca thi</div>
              <p class="conflict-desc">
                Nếu điện thoại/máy tính cũ của bạn bị sập nguồn hoặc hỏng trình duyệt, hãy bấm nút bên dưới để gửi yêu cầu mở khoá thiết bị tới màn hình giám sát của giảng viên.
              </p>
              <el-button
                type="warning"
                size="default"
                :loading="requestingUnlock"
                @click="handleRequestDeviceUnlock"
              >
                Báo giám thị cho phép đổi máy
              </el-button>
            </div>

            <!-- Geolocation Status Box -->
            <div v-if="examInfo?.geoRequired" class="gps-status-card" :class="gpsCardClass">
              <div class="gps-header">
                <div class="gps-title">
                  <el-icon class="gps-icon"><LocationFilled /></el-icon>
                  <span>Xác thực vị trí phòng thi</span>
                </div>
                <el-button link type="primary" size="small" :loading="isLocating" @click="acquireLocation">
                  Lấy lại toạ độ
                </el-button>
              </div>
              <div class="gps-body">
                <div class="gps-badge" :class="gpsBadgeClass">{{ gpsStatusText }}</div>
                <div class="gps-details">
                  <span v-if="accuracyM !== null">Sai số GPS: <strong>±{{ accuracyM }}m</strong> (chuẩn ≤ 30m)</span>
                  <span v-else>Đang chờ cấp quyền truy cập vị trí trên trình duyệt...</span>
                </div>
              </div>
            </div>

            <el-button
              type="primary"
              size="large"
              class="submit-join-btn"
              :loading="joining"
              :disabled="joining"
              @click="handleJoin"
            >
              VÀO PHÒNG CHỜ THI
            </el-button>
          </el-form>
        </div>
      </section>

      <!-- STEP 2: LOBBY / WAITING / HOLD -->
      <section v-else-if="currentStep === 'lobby'" class="flow-card-wrapper animate-fade-in">
        <!-- HOLD STATE: Waiting for location verification / teacher approval -->
        <div v-if="attemptInfo?.status === 'HOLD'" class="lobby-hold-card">
          <div class="hold-icon-wrapper">
            <el-icon class="hold-icon"><WarningFilled /></el-icon>
          </div>
          <h2 class="hold-title">Đang chờ xác minh vị trí</h2>
          <p class="hold-desc">
            Vị trí hiện tại của thiết bị chưa đạt chuẩn phòng thi (<strong>{{ holdReasonText }}</strong>).
            Lượt thi của bạn đang được đưa vào danh sách chờ giảng viên duyệt hoặc bạn có thể thử lại vị trí.
          </p>

          <div class="hold-actions">
            <el-button type="primary" size="large" :loading="retryingGps" @click="handleRetryLocation">
              <el-icon><RefreshRight /></el-icon> Thử lại toạ độ GPS
            </el-button>
            <el-button plain size="large" @click="fetchAttempt">
              Kiểm tra trạng thái duyệt
            </el-button>
          </div>

          <div class="hold-tips">
            <div class="tip-title"><el-icon><InfoFilled /></el-icon> Mẹo định vị trong phòng:</div>
            <ul>
              <li>Bật định vị chính xác cao (GPS) trên điện thoại và đứng gần cửa sổ nếu tín hiệu yếu.</li>
              <li>Nếu dùng laptop qua Wi-Fi, vui lòng báo giám thị để được duyệt vào phòng thi qua quyền <em>Cho phép vào</em>.</li>
            </ul>
          </div>
        </div>

        <!-- JOINED STATE: Waiting for exam to start -->
        <div v-else-if="attemptInfo?.status === 'JOINED'" class="lobby-ready-card">
          <div class="ready-badge">
            <span class="green-dot"></span>
            <span>Đã sẵn sàng trong phòng thi</span>
          </div>

          <div class="student-profile-chip">
            <div class="avatar-circle">{{ attemptInfo.fullName?.charAt(0) || 'S' }}</div>
            <div class="profile-meta">
              <div class="profile-name">{{ attemptInfo.fullName }}</div>
              <div class="profile-code">MSSV: {{ attemptInfo.studentCode }}</div>
            </div>
          </div>

          <div class="countdown-pulse-box">
            <div class="radar-spinner"></div>
            <h3 class="waiting-headline">Đang chờ hiệu lệnh bắt đầu thi...</h3>
            <p class="waiting-sub">
              Giảng viên sẽ bấm <strong>"Bắt đầu thi"</strong> khi tất cả thí sinh đã có mặt.
              Màn hình thi sẽ tự động kích hoạt ngay lập tức mà không cần tải lại trang.
            </p>
          </div>

          <div class="rules-reminder-card">
            <h4><el-icon><Warning /></el-icon> Lưu ý trong khi làm bài:</h4>
            <ol>
              <li>Không chuyển tab hoặc thu nhỏ trình duyệt (hệ thống giám sát sẽ ghi nhận vi phạm).</li>
              <li>Đáp án được tự động lưu liên tục sau mỗi thao tác chọn.</li>
              <li>Đồng hồ được đồng bộ chính xác với máy chủ. Khi hết giờ, hệ thống sẽ tự động nộp bài.</li>
            </ol>
          </div>
        </div>
      </section>

      <!-- STEP 3: EXAM TAKING VIEW (IN_PROGRESS) -->
      <section v-else-if="currentStep === 'taking'" class="taking-view-wrapper animate-fade-in">
        <!-- Floating sticky toolbar -->
        <div class="taking-sticky-bar">
          <div class="bar-left">
            <span class="progress-label">Tiến độ bài làm:</span>
            <span class="progress-counter"><strong>{{ answeredCount }}</strong> / {{ questions.length }} câu</span>
            <el-progress :percentage="answeredPercentage" :stroke-width="8" :show-text="false" class="bar-progress" />
          </div>
          <div class="bar-right">
            <span class="autosave-tag" :class="{ 'is-saving': savingCount > 0 || pendingOutboxCount > 0 }">
              <el-icon v-if="savingCount > 0 || pendingOutboxCount > 0" class="spin-icon"><Loading /></el-icon>
              <el-icon v-else class="check-icon"><Check /></el-icon>
              <span>
                {{
                  savingCount > 0
                    ? 'Đang lưu...'
                    : pendingOutboxCount > 0
                    ? `Đang chờ mạng (${pendingOutboxCount} câu lưu trên máy)`
                    : 'Đã lưu tự động'
                }}
              </span>
            </span>
            <el-button type="success" class="finish-btn" @click="promptSubmit">
              <el-icon><Check /></el-icon> Nộp bài
            </el-button>
          </div>
        </div>

        <div class="taking-grid">
          <!-- Main questions scroll column -->
          <div class="questions-column">
            <article
              v-for="(q, index) in questions"
              :key="q.id"
              :id="`q-${q.id}`"
              class="question-card"
              :class="{ 'is-active': activeQuestionIndex === index }"
            >
              <header class="q-header">
                <div class="q-badge-row">
                  <span class="q-number-pill">Câu {{ index + 1 }}</span>
                  <span class="q-kind-tag">{{ getKindLabel(q.kind) }}</span>
                  <span class="q-points-tag">{{ q.points }} điểm</span>
                </div>
              </header>

              <div class="q-content-text">{{ q.content }}</div>

              <!-- SINGLE CHOICE (Radio) -->
              <div v-if="q.kind === 'SINGLE'" class="options-container">
                <label
                  v-for="opt in q.options"
                  :key="opt.id"
                  class="option-item"
                  :class="{ 'is-selected': isOptionSelected(q, opt.id) }"
                >
                  <input
                    type="radio"
                    :name="`q-single-${q.id}`"
                    :value="opt.id"
                    :checked="isOptionSelected(q, opt.id)"
                    @change="handleSingleSelect(q, opt.id)"
                  />
                  <span class="custom-radio"></span>
                  <span class="opt-content">{{ opt.content }}</span>
                </label>
              </div>

              <!-- MULTIPLE CHOICE (Checkbox) -->
              <div v-else-if="q.kind === 'MULTIPLE'" class="options-container">
                <div class="multi-hint"><em>(Chọn tất cả các đáp án đúng)</em></div>
                <label
                  v-for="opt in q.options"
                  :key="opt.id"
                  class="option-item"
                  :class="{ 'is-selected': isOptionSelected(q, opt.id) }"
                >
                  <input
                    type="checkbox"
                    :value="opt.id"
                    :checked="isOptionSelected(q, opt.id)"
                    @change="handleMultipleToggle(q, opt.id)"
                  />
                  <span class="custom-checkbox"></span>
                  <span class="opt-content">{{ opt.content }}</span>
                </label>
              </div>

              <!-- ESSAY (Textarea) -->
              <div v-else-if="q.kind === 'ESSAY'" class="essay-container">
                <el-input
                  type="textarea"
                  :rows="6"
                  placeholder="Nhập nội dung câu trả lời tự luận tại đây..."
                  v-model="q.essayText"
                  @input="handleEssayInput(q)"
                />
                <div class="essay-footer">
                  <span class="char-count">{{ (q.essayText || '').length }} ký tự</span>
                </div>
              </div>
            </article>
          </div>

          <!-- Question navigator sidebar -->
          <aside class="navigator-sidebar">
            <div class="nav-card">
              <h4 class="nav-heading">Bảng câu hỏi ({{ questions.length }})</h4>
              <div class="nav-grid">
                <button
                  v-for="(q, index) in questions"
                  :key="q.id"
                  type="button"
                  class="nav-cell"
                  :class="{
                    'is-answered': isQuestionAnswered(q),
                    'is-current': activeQuestionIndex === index
                  }"
                  @click="scrollToQuestion(q.id, index)"
                >
                  {{ index + 1 }}
                </button>
              </div>

              <div class="nav-legend">
                <div class="legend-item"><span class="legend-dot dot-answered"></span> Đã trả lời</div>
                <div class="legend-item"><span class="legend-dot dot-unanswered"></span> Chưa làm</div>
              </div>
            </div>
          </aside>
        </div>
      </section>

      <!-- STEP 4: DONE / SUBMISSION COMPLETED -->
      <section v-else-if="currentStep === 'done'" class="flow-card-wrapper animate-fade-in">
        <div class="done-card">
          <div class="done-icon-circle">
            <el-icon class="done-icon"><CircleCheckFilled /></el-icon>
          </div>
          <h1 class="done-title">Nộp bài thành công!</h1>
          <p class="done-sub">{{ submitResponse?.message || 'Hệ thống đã tiếp nhận toàn bộ bài làm của bạn.' }}</p>

          <!-- Instant Score Box for MCQ -->
          <div v-if="submitResponse?.totalScore !== null && submitResponse?.totalScore !== undefined" class="score-kpi-card">
            <div class="score-label">Điểm số đạt được</div>
            <div class="score-value">{{ submitResponse.totalScore }} <span class="score-max">/ {{ submitResponse.maxScore }}</span></div>
            <div class="score-correct-text">Đúng {{ submitResponse.correctCount }} / {{ submitResponse.totalQuestions }} câu</div>
          </div>

          <!-- Receipt Code Box -->
          <div class="receipt-box">
            <div class="receipt-label">MÃ BIÊN NHẬN BÀI LÀM (LƯU LẠI ĐỂ TRA CỨU)</div>
            <div class="receipt-code-row">
              <span class="code-val">{{ submitResponse?.lookupCode || 'EX-COMPLETED' }}</span>
              <el-button link type="primary" @click="copyLookupCode">
                <el-icon><CopyDocument /></el-icon> Sao chép
              </el-button>
            </div>
            <div class="receipt-time">Thời gian nộp: {{ formattedSubmittedTime }}</div>
          </div>

          <div class="done-actions">
            <el-button type="primary" size="large" @click="$router.push('/result')">
              Đến trang tra cứu kết quả
            </el-button>
          </div>
        </div>
      </section>

      <!-- MODAL: WARNING ACKNOWLEDGEMENT DIALOG (Phase 7) -->
      <el-dialog
        v-model="warningModalVisible"
        title="CẢNH BÁO VI PHẠM QUY CHẾ THI"
        width="480px"
        :close-on-click-modal="false"
        :close-on-press-escape="false"
        :show-close="false"
        class="exam-warning-dialog"
      >
        <div class="warning-dialog-body">
          <div class="warning-dialog-icon">
            <el-icon class="warn-big-icon"><WarningFilled /></el-icon>
          </div>
          <div class="warning-dialog-content">
            <h3 class="warning-dialog-title">{{ currentWarningMessage?.title || 'Phát hiện hành vi bất thường' }}</h3>
            <p class="warning-dialog-text">{{ currentWarningMessage?.message }}</p>
            <div v-if="currentWarningMessage?.violationCount" class="warning-count-chip">
              Số lần vi phạm: <strong>{{ currentWarningMessage.violationCount }} / {{ examInfo?.maxViolations || 3 }}</strong>
            </div>
            <p class="warning-dialog-subtext">Hành vi này đã được lưu vào nhật ký giám sát. Nếu tiếp tục vi phạm quá số lần quy định, bài thi sẽ bị ép nộp tự động.</p>
          </div>
        </div>
        <template #footer>
          <el-button type="danger" size="large" class="ack-warning-btn" @click="handleAcknowledgeWarning">
            Tôi đã hiểu và cam kết không vi phạm
          </el-button>
        </template>
      </el-dialog>

      <!-- MODAL: FULLSCREEN ENFORCEMENT PROMPT (Phase 7) -->
      <el-dialog
        v-model="showFullscreenPrompt"
        title="YÊU CẦU TOÀN MÀN HÌNH"
        width="460px"
        :close-on-click-modal="false"
        :close-on-press-escape="false"
        :show-close="false"
        class="fullscreen-prompt-dialog"
      >
        <div class="fullscreen-dialog-body">
          <el-icon class="fs-dialog-icon"><FullScreen /></el-icon>
          <h3>Bật toàn màn hình để tiếp tục làm bài</h3>
          <p>Quy chế bài thi yêu cầu duy trì chế độ toàn màn hình trong suốt thời gian làm bài. Mọi hành vi thoát toàn màn hình sẽ được ghi nhận là vi phạm.</p>
        </div>
        <template #footer>
          <el-button type="primary" size="large" class="enter-fs-btn" @click="requestFullscreen">
            BẬT TOÀN MÀN HÌNH ĐỂ TIẾP TỤC
          </el-button>
        </template>
      </el-dialog>
    </main>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import {
  Timer, Calendar, Clock, Location, LocationFilled, InfoFilled, User,
  WarningFilled, RefreshRight, Warning, Loading, Check, CircleCheckFilled, CopyDocument, FullScreen
} from '@element-plus/icons-vue';
import dayjs from 'dayjs';
import {
  getPublicExamInfo, joinExam, getMyAttempt, retryLocation,
  heartbeatAttempt, submitExam, ackMessage, requestDeviceUnlock,
  type PublicExamInfoDto, type AttemptInfoDto, type StudentQuestionDto, type SubmitExamResponse
} from '@/api/attempt';
import { useExamSocket, type ExamSocketEnvelope } from '@/composables/useExamSocket';
import { useExamGuard } from '@/composables/useExamGuard';
import { getOrCreateSharedDeviceId } from '@/composables/useDeviceProfile';
import { useServerClock } from '@/composables/useServerClock';
import { useAnswerOutbox } from '@/composables/useAnswerOutbox';
import DeviceGate from '@/components/ui/DeviceGate.vue';
import RoomBadge from '@/components/ui/RoomBadge.vue';
import FaceCaptureDialog from '@/components/ui/FaceCaptureDialog.vue';

const route = useRoute();
const joinToken = computed(() => (route.params.joinToken as string) || '');

// --- State ---
const currentStep = ref<'join' | 'lobby' | 'taking' | 'done'>('join');
const examInfo = ref<PublicExamInfoDto | null>(null);
const attemptInfo = ref<AttemptInfoDto | null>(null);
const questions = ref<StudentQuestionDto[]>([]);
const submitResponse = ref<SubmitExamResponse | null>(null);

const studentCode = ref(localStorage.getItem('qr_student_code') || '');
const fullName = ref(localStorage.getItem('qr_full_name') || '');
const faceImage = ref<string | undefined>(undefined);
const joining = ref(false);
const deviceConflictDetected = ref(false);
const requestingUnlock = ref(false);

const { calibrateFromServerNow, syncServerClock, secondsUntil } = useServerClock();

// GPS State
const isLocating = ref(false);
const retryingGps = ref(false);
const lat = ref<number | undefined>(undefined);
const lng = ref<number | undefined>(undefined);
const accuracyM = ref<number | null>(null);

// Taking State
const activeQuestionIndex = ref(0);
const savingCount = ref(0);
const essayDebounceTimers = new Map<number, any>();
const timeLeftSeconds = ref(0);
let timerInterval: any = null;
let heartbeatInterval: any = null;
let pollLobbyInterval: any = null;

// Warning & Security State (Phase 7)
const warningModalVisible = ref(false);
const currentWarningMessage = ref<{
  messageId?: number;
  message: string;
  violationCount?: number;
  title?: string;
} | null>(null);

const isTaking = computed(() => currentStep.value === 'taking');
const activeAttemptToken = computed(() => sessionStorage.getItem('attemptToken') || '');
const activeAttemptId = computed(() => attemptInfo.value?.id);

const {
  pendingCount: pendingOutboxCount,
  hydrateQuestionsFromOutbox,
  queueAnswer,
  flushAllPending,
  buildAllAnswersPayload,
  clearStorage: clearOutboxStorage,
} = useAnswerOutbox(activeAttemptId, activeAttemptToken, questions);

const { showFullscreenPrompt, requestFullscreen, logAction } = useExamGuard({
  requireFullscreen: computed(() => Boolean(examInfo.value?.requireFullscreen)),
  attemptToken: activeAttemptToken,
  attemptId: computed(() => attemptInfo.value?.id),
  isActive: isTaking,
  onViolation: (ev) => {
    if (!warningModalVisible.value && (ev.type === 'TAB_HIDDEN' || ev.type === 'FULLSCREEN_EXIT' || ev.type === 'MULTI_TAB')) {
      currentWarningMessage.value = {
        message: `Hệ thống ghi nhận hành động: ${ev.meta || ev.type}. Vui lòng quay lại làm bài ngay!`,
        title: 'Cảnh báo vi phạm quy chế'
      };
      warningModalVisible.value = true;
    }
  }
});

async function handleAcknowledgeWarning() {
  warningModalVisible.value = false;
  if (currentWarningMessage.value?.messageId) {
    try {
      await ackMessage(currentWarningMessage.value.messageId);
    } catch (e) {
      console.warn('ackMessage error:', e);
    }
  }
  currentWarningMessage.value = null;
}

// Device ID
function getOrCreateDeviceId(): string {
  return getOrCreateSharedDeviceId();
}

// Socket
const { isConnected, connect: connectSocket, disconnect: disconnectSocket } = useExamSocket({
  examId: computed(() => examInfo.value?.id || 0).value,
  role: 'STUDENT',
  attemptToken: sessionStorage.getItem('attemptToken') || undefined,
  onEvent: handleSocketEvent
});

function handleSocketEvent(event: ExamSocketEnvelope) {
  if (event.type === 'ENTRY_APPROVED') {
    ElMessage.success('Giảng viên đã cho phép bạn vào phòng thi!');
    if (attemptInfo.value) {
      attemptInfo.value.status = 'JOINED';
    }
  } else if (event.type === 'ENTRY_DENIED') {
    ElMessage.error('Giám thị đã từ chối yêu cầu vào thi.');
    if (attemptInfo.value) {
      attemptInfo.value.status = 'DENIED';
    }
  } else if (event.type === 'EXAM_STARTED') {
    ElMessage.success('Bài thi đã chính thức bắt đầu!');
    fetchAttempt();
  } else if (event.type === 'EXAM_ENDED') {
    ElMessage.warning('Bài thi đã kết thúc. Đang tự động nộp bài...');
    doSubmit('EXAM_ENDED');
  } else if (event.type === 'FORCE_SUBMIT') {
    const reason = event.data?.reason || 'FORCED_BY_TEACHER';
    ElMessage.error(reason === 'VIOLATION_LIMIT'
      ? 'Bạn đã vượt quá số lần vi phạm cho phép. Bài thi tự động bị thu nộp!'
      : 'Giảng viên đã ép nộp bài của bạn.');
    doSubmit(reason);
  } else if (event.type === 'WARNING') {
    currentWarningMessage.value = {
      messageId: event.data?.messageId,
      message: event.data?.message || 'Giảng viên hoặc hệ thống đã gửi cảnh báo vi phạm tới bạn.',
      violationCount: event.data?.violationCount,
      title: 'Cảnh báo từ Giám thị / Hệ thống'
    };
    warningModalVisible.value = true;
  } else if (event.type === 'TIME_EXTENDED') {
    ElMessage.info(`Giảng viên đã gia hạn thêm ${event.data?.minutes || 5} phút làm bài.`);
    fetchAttempt();
  } else if (event.type === 'RESET') {
    ElMessage.warning('Giảng viên đã thiết lập lại lượt thi cho bạn.');
    fetchAttempt();
  }
}

// --- GPS Handling ---
function acquireLocation() {
  if (!navigator.geolocation) {
    ElMessage.warning('Trình duyệt không hỗ trợ Geolocation');
    return;
  }
  isLocating.value = true;
  navigator.geolocation.getCurrentPosition(
    (pos) => {
      lat.value = Number(pos.coords.latitude.toFixed(6));
      lng.value = Number(pos.coords.longitude.toFixed(6));
      accuracyM.value = Math.round(pos.coords.accuracy);
      isLocating.value = false;
    },
    (err) => {
      console.warn('GPS error:', err.message);
      accuracyM.value = null;
      isLocating.value = false;
    },
    { enableHighAccuracy: true, timeout: 8000 }
  );
}

const gpsBadgeClass = computed(() => {
  if (accuracyM.value === null) return 'badge-neutral';
  if (accuracyM.value <= 30) return 'badge-success';
  return 'badge-warning';
});

const gpsCardClass = computed(() => {
  if (accuracyM.value === null) return '';
  if (accuracyM.value <= 30) return 'card-gps-ok';
  return 'card-gps-warn';
});

const gpsStatusText = computed(() => {
  if (accuracyM.value === null) return 'Chưa có toạ độ';
  if (accuracyM.value <= 30) return 'Vị trí đạt chuẩn';
  return 'Độ chính xác thấp';
});

const holdReasonText = computed(() => {
  const flag = attemptInfo.value?.geoFlag;
  if (flag === 'OUT_OF_RANGE') return 'Vị trí nằm ngoài phạm vi bán kính phòng thi';
  if (flag === 'LOW_ACCURACY') return 'Sai số GPS thiết bị quá lớn (> 30m)';
  if (flag === 'NO_GPS') return 'Thiết bị chưa cấp quyền GPS';
  return 'Đang chờ giảng viên duyệt vào thi';
});

// --- Join Flow ---
async function handleJoin() {
  if (!studentCode.value.trim()) {
    ElMessage.warning('Vui lòng nhập Mã số sinh viên');
    return;
  }
  if (!fullName.value.trim()) {
    ElMessage.warning('Vui lòng nhập Họ và tên đầy đủ để đối chiếu danh sách lớp');
    return;
  }

  joining.value = true;
  deviceConflictDetected.value = false;
  try {
    localStorage.setItem('qr_student_code', studentCode.value.trim().toUpperCase());
    localStorage.setItem('qr_full_name', fullName.value.trim());

    const res = await joinExam(joinToken.value, {
      studentCode: studentCode.value.trim().toUpperCase(),
      fullName: fullName.value.trim(),
      deviceId: getOrCreateDeviceId(),
      lat: lat.value,
      lng: lng.value,
      accuracyM: accuracyM.value || undefined,
      faceImage: faceImage.value,
      captureNonce: examInfo.value?.captureNonce,
    });

    sessionStorage.setItem('attemptToken', res.attemptToken);
    attemptInfo.value = res.attempt;
    if (res.attempt?.serverNow) {
      calibrateFromServerNow(res.attempt.serverNow);
    }

    // Connect socket
    connectSocket();

    routeToStep(res.attempt.status);
  } catch (err: any) {
    if (err?.code === 'DEVICE_CONFLICT_SESSION' || err?.status === 409) {
      deviceConflictDetected.value = true;
    }
    ElMessage.error(err.message || 'Không thể vào phòng thi');
  } finally {
    joining.value = false;
  }
}

async function handleRequestDeviceUnlock() {
  if (!studentCode.value.trim()) return;
  requestingUnlock.value = true;
  try {
    const res = await requestDeviceUnlock(joinToken.value, {
      studentCode: studentCode.value.trim().toUpperCase(),
      fullName: fullName.value.trim(),
      deviceId: getOrCreateDeviceId(),
      reason: 'Thí sinh báo đổi thiết bị trực tiếp tại phòng thi',
    });
    ElMessage.success(res.message || 'Đã gửi yêu cầu đổi thiết bị cho giám thị. Sau khi giám thị bấm Duyệt, hãy bấm Vào phòng thi lại!');
  } catch (err: any) {
    ElMessage.error(err.message || 'Không gửi được yêu cầu đổi máy');
  } finally {
    requestingUnlock.value = false;
  }
}

async function handleRetryLocation() {
  retryingGps.value = true;
  acquireLocation();
  // Wait briefly for GPS sample
  setTimeout(async () => {
    try {
      const res = await retryLocation({
        lat: lat.value,
        lng: lng.value,
        accuracyM: accuracyM.value || undefined
      });
      attemptInfo.value = res;
      if (res.status === 'JOINED') {
        ElMessage.success('Xác minh vị trí thành công! Đã vào phòng thi.');
      } else {
        ElMessage.warning('Vị trí vẫn chưa đạt yêu cầu. Vui lòng thử lại hoặc chờ giảng viên phê duyệt.');
      }
      routeToStep(res.status);
    } catch (err: any) {
      ElMessage.error(err.message || 'Lỗi khi gửi toạ độ');
    } finally {
      retryingGps.value = false;
    }
  }, 1000);
}

function routeToStep(status: string) {
  if (status === 'HOLD' || status === 'JOINED') {
    currentStep.value = 'lobby';
    startLobbyPolling();
  } else if (status === 'IN_PROGRESS') {
    stopLobbyPolling();
    currentStep.value = 'taking';
    setupTaking();
  } else if (status === 'SUBMITTED') {
    stopLobbyPolling();
    currentStep.value = 'done';
  }
}

// --- Lobby Polling Fallback ---
function startLobbyPolling() {
  stopLobbyPolling();
  pollLobbyInterval = setInterval(async () => {
    if (currentStep.value === 'lobby') {
      await fetchAttempt();
    }
  }, 3000);
}

function stopLobbyPolling() {
  if (pollLobbyInterval) {
    clearInterval(pollLobbyInterval);
    pollLobbyInterval = null;
  }
}

async function fetchAttempt() {
  try {
    const data = await getMyAttempt();
    attemptInfo.value = data;
    if (data.status === 'IN_PROGRESS') {
      stopLobbyPolling();
      currentStep.value = 'taking';
      questions.value = data.questions || [];
      setupTaking();
    } else if (data.status === 'SUBMITTED') {
      stopLobbyPolling();
      currentStep.value = 'done';
    }
  } catch (err) {
    console.warn('fetchAttempt failed:', err);
  }
}

// --- Taking Flow ---
function setupTaking() {
  if (attemptInfo.value?.questions) {
    questions.value = attemptInfo.value.questions;
    hydrateQuestionsFromOutbox(questions.value);
  }
  if (attemptInfo.value?.serverNow) {
    calibrateFromServerNow(attemptInfo.value.serverNow);
  }

  // Calculate remaining seconds from calibrated server clock (R7.5)
  if (attemptInfo.value?.expiresAt) {
    timeLeftSeconds.value = secondsUntil(attemptInfo.value.expiresAt);
  }

  // Timer loop
  if (timerInterval) clearInterval(timerInterval);
  timerInterval = setInterval(() => {
    if (attemptInfo.value?.expiresAt) {
      timeLeftSeconds.value = secondsUntil(attemptInfo.value.expiresAt);
    } else if (timeLeftSeconds.value > 0) {
      timeLeftSeconds.value--;
    }
    if (timeLeftSeconds.value === 0) {
      ElMessage.warning('Hết thời gian làm bài! Đang tự động nộp bài...');
      doSubmit('TIME_UP');
    }
  }, 1000);

  // Heartbeat loop every 5s
  if (heartbeatInterval) clearInterval(heartbeatInterval);
  heartbeatInterval = setInterval(async () => {
    try {
      const hb = await heartbeatAttempt();
      if (hb?.serverNow) {
        calibrateFromServerNow(hb.serverNow);
      }
      if (hb?.expiresAt && attemptInfo.value) {
        attemptInfo.value.expiresAt = hb.expiresAt;
      }
    } catch (e) {
      console.warn('Heartbeat error:', e);
    }
  }, 5000);
}

const formattedTimeLeft = computed(() => {
  const m = Math.floor(timeLeftSeconds.value / 60);
  const s = timeLeftSeconds.value % 60;
  return `${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}`;
});

const answeredCount = computed(() => {
  return questions.value.filter(isQuestionAnswered).length;
});

const answeredPercentage = computed(() => {
  if (!questions.value.length) return 0;
  return Math.round((answeredCount.value / questions.value.length) * 100);
});

function isQuestionAnswered(q: StudentQuestionDto): boolean {
  if (q.kind === 'SINGLE' || q.kind === 'MULTIPLE') {
    return Boolean(q.selectedOptionIds && q.selectedOptionIds.length > 0);
  }
  if (q.kind === 'ESSAY') {
    return Boolean(q.essayText && q.essayText.trim().length > 0);
  }
  return false;
}

function isOptionSelected(q: StudentQuestionDto, optId: number): boolean {
  return Boolean(q.selectedOptionIds && q.selectedOptionIds.includes(optId));
}

function handleSingleSelect(q: StudentQuestionDto, optId: number) {
  q.selectedOptionIds = [optId];
  logAction('ANSWER_CHANGE', { questionId: q.id });
  triggerAutosave(q.id, { selectedOptionIds: q.selectedOptionIds });
}

function handleMultipleToggle(q: StudentQuestionDto, optId: number) {
  const current = new Set(q.selectedOptionIds || []);
  if (current.has(optId)) {
    current.delete(optId);
  } else {
    current.add(optId);
  }
  q.selectedOptionIds = Array.from(current);
  logAction('ANSWER_CHANGE', { questionId: q.id });
  triggerAutosave(q.id, { selectedOptionIds: q.selectedOptionIds });
}

function handleEssayInput(q: StudentQuestionDto) {
  if (essayDebounceTimers.has(q.id)) {
    clearTimeout(essayDebounceTimers.get(q.id));
  }
  logAction('ANSWER_CHANGE', { questionId: q.id });
  const timer = setTimeout(() => {
    triggerAutosave(q.id, { essayText: q.essayText });
  }, 800);
  essayDebounceTimers.set(q.id, timer);
}

async function triggerAutosave(questionId: number, data: { selectedOptionIds?: number[]; essayText?: string }) {
  savingCount.value++;
  try {
    await queueAnswer(questionId, data);
  } finally {
    savingCount.value = Math.max(0, savingCount.value - 1);
  }
}

function scrollToQuestion(qid: number, index: number) {
  activeQuestionIndex.value = index;
  logAction('QUESTION_VIEW', { questionId: qid, orderNo: index + 1 });
  const el = document.getElementById(`q-${qid}`);
  if (el) {
    el.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }
}

function getKindLabel(kind: string): string {
  if (kind === 'SINGLE') return 'Trắc nghiệm (1 đáp án)';
  if (kind === 'MULTIPLE') return 'Nhiều đáp án đúng';
  return 'Tự luận';
}

// --- Submit Dialog ---
function promptSubmit() {
  const unanswered = questions.value.length - answeredCount.value;
  const msg = unanswered > 0
    ? `Bạn còn ${unanswered} câu chưa trả lời. Bạn có chắc chắn muốn nộp bài ngay bây giờ không?`
    : `Bạn đã hoàn thành tất cả ${questions.value.length} câu. Bạn có muốn nộp bài không?`;

  ElMessageBox.confirm(msg, 'Xác nhận nộp bài', {
    confirmButtonText: 'Đồng ý nộp bài',
    cancelButtonText: 'Kiểm tra lại',
    type: unanswered > 0 ? 'warning' : 'success',
  }).then(() => {
    doSubmit('MANUAL');
  }).catch(() => {});
}

async function doSubmit(reason = 'MANUAL') {
  if (timerInterval) clearInterval(timerInterval);
  if (heartbeatInterval) clearInterval(heartbeatInterval);

  try {
    await flushAllPending();
    const allAnswers = buildAllAnswersPayload();
    const res = await submitExam({ reason, answers: allAnswers });
    clearOutboxStorage();
    submitResponse.value = res;
    currentStep.value = 'done';
    ElMessage.success('Đã nộp bài thi thành công!');
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi nộp bài');
  }
}

function copyLookupCode() {
  if (submitResponse.value?.lookupCode) {
    navigator.clipboard.writeText(submitResponse.value.lookupCode);
    ElMessage.success('Đã sao chép mã biên nhận!');
  }
}

const formattedSubmittedTime = computed(() => {
  if (!submitResponse.value?.submittedAt) return dayjs().format('HH:mm:ss DD/MM/YYYY');
  return dayjs(submitResponse.value.submittedAt).format('HH:mm:ss DD/MM/YYYY');
});

// --- Lifecycle ---
onMounted(async () => {
  if (!joinToken.value) {
    ElMessage.error('Đường dẫn bài thi không hợp lệ');
    return;
  }

  acquireLocation();
  syncServerClock(3);

  try {
    const info = await getPublicExamInfo(joinToken.value);
    examInfo.value = info;
    if (info.serverNow) {
      calibrateFromServerNow(info.serverNow);
    }

    // Check if student already has a session token in sessionStorage
    const existingToken = sessionStorage.getItem('attemptToken');
    if (existingToken) {
      try {
        const attempt = await getMyAttempt();
        attemptInfo.value = attempt;
        connectSocket();
        routeToStep(attempt.status);
      } catch (e) {
        sessionStorage.removeItem('attemptToken');
      }
    }
  } catch (err: any) {
    ElMessage.error(err.message || 'Không tìm thấy thông tin bài thi');
  }
});

onUnmounted(() => {
  if (timerInterval) clearInterval(timerInterval);
  if (heartbeatInterval) clearInterval(heartbeatInterval);
  stopLobbyPolling();
  disconnectSocket();
});
</script>

<style scoped lang="scss">
.exam-public-flow {
  min-height: 100vh;
  background: var(--c-bg);
  display: flex;
  flex-direction: column;
}

/* Topbar */
.public-topbar {
  background: var(--g-hero);
  color: #fff;
  height: 60px;
  position: sticky;
  top: 0;
  z-index: 100;
  box-shadow: var(--sh-nav);

  .topbar-inner {
    max-width: var(--content-max);
    height: 100%;
    margin: 0 auto;
    padding: 0 20px;
    display: flex;
    align-items: center;
    justify-content: space-between;
  }

  .topbar-left {
    display: flex;
    align-items: center;
    gap: 12px;
    overflow: hidden;

    .app-brand {
      display: flex;
      align-items: center;
      gap: 6px;
      font-weight: 700;
      letter-spacing: 0.5px;
      .brand-star { color: #f59e0b; }
    }

    .topbar-divider { opacity: 0.4; }
    .exam-title-trunc {
      font-size: 14px;
      font-weight: 600;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      max-width: 400px;
    }
  }

  .topbar-right {
    display: flex;
    align-items: center;
    gap: 16px;
  }

  .server-timer {
    display: flex;
    align-items: center;
    gap: 6px;
    background: rgba(0, 0, 0, 0.25);
    padding: 6px 14px;
    border-radius: var(--r-pill);
    font-size: 16px;
    font-weight: 700;
    letter-spacing: 1px;
    border: 1px solid rgba(255, 255, 255, 0.2);

    &.timer-warning {
      background: #d97706;
      animation: pulse-warn 1.5s infinite;
    }

    &.timer-danger {
      background: #dc2626;
      animation: flash-danger 0.8s infinite;
    }
  }

  .connection-status {
    display: flex;
    align-items: center;
    gap: 6px;
    font-size: 12px;
    background: rgba(255, 255, 255, 0.15);
    padding: 4px 10px;
    border-radius: var(--r-pill);

    .pulse-dot {
      width: 8px;
      height: 8px;
      border-radius: 50%;
      background: #94a3b8;
    }

    &.is-online .pulse-dot {
      background: #10b981;
      box-shadow: 0 0 6px #10b981;
    }
  }
}

.flow-container {
  flex: 1;
  display: flex;
  justify-content: center;
  padding: 24px 16px 40px;
}

.flow-card-wrapper {
  width: 100%;
  max-width: 580px;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

/* Meta Banner */
.exam-meta-banner {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  padding: 24px;
  box-shadow: var(--sh-card);

  .exam-type-pill {
    display: inline-block;
    font-size: 12px;
    font-weight: 700;
    padding: 4px 12px;
    border-radius: var(--r-pill);
    margin-bottom: 12px;

    &.pill-mcq { background: #dbeafe; color: #1e40af; }
    &.pill-essay { background: #fef3c7; color: #92400e; }
  }

  .exam-main-title {
    font-size: 22px;
    font-weight: 700;
    color: var(--c-text);
    margin: 0 0 12px;
    line-height: 1.3;
  }

  .meta-row {
    display: flex;
    flex-wrap: wrap;
    gap: 16px;
    font-size: 13px;
    color: var(--c-text-2);

    .meta-item {
      display: flex;
      align-items: center;
      gap: 6px;
    }

    .meta-geo {
      color: #0284c7;
      font-weight: 600;
    }
  }

  .exam-rules-box {
    margin-top: 16px;
    padding: 12px 14px;
    background: #f8fafc;
    border-left: 3px solid #0284c7;
    border-radius: 4px;

    .rules-header {
      font-size: 13px;
      font-weight: 600;
      color: #0f172a;
      display: flex;
      align-items: center;
      gap: 6px;
      margin-bottom: 4px;
    }

    .rules-body {
      font-size: 12px;
      color: #475569;
      margin: 0;
      white-space: pre-wrap;
    }
  }
}

/* Join Card */
.join-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  padding: 24px;
  box-shadow: var(--sh-card);

  .card-heading {
    font-size: 18px;
    font-weight: 700;
    margin: 0 0 6px;
  }

  .card-subheading {
    font-size: 13px;
    color: var(--c-text-2);
    margin: 0 0 20px;
  }

  .submit-join-btn {
    width: 100%;
    height: 48px;
    font-size: 15px;
    font-weight: 700;
    letter-spacing: 0.5px;
    background: var(--g-hero);
    border: none;
    margin-top: 10px;
  }
}

/* GPS Box */
.gps-status-card {
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  padding: 14px;
  background: #f8fafc;
  margin-bottom: 20px;

  &.card-gps-ok { border-color: #a7f3d0; background: #ecfdf5; }
  &.card-gps-warn { border-color: #fde68a; background: #fffbeb; }

  .gps-header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 8px;

    .gps-title {
      font-size: 13px;
      font-weight: 600;
      display: flex;
      align-items: center;
      gap: 6px;
    }
  }

  .gps-body {
    display: flex;
    align-items: center;
    gap: 12px;

    .gps-badge {
      font-size: 11px;
      font-weight: 700;
      padding: 3px 8px;
      border-radius: var(--r-pill);
      white-space: nowrap;

      &.badge-neutral { background: #e2e8f0; color: #475569; }
      &.badge-success { background: #10b981; color: #fff; }
      &.badge-warning { background: #f59e0b; color: #fff; }
    }

    .gps-details {
      font-size: 12px;
      color: var(--c-text-2);
    }
  }
}

/* LOBBY CARDS */
.lobby-hold-card, .lobby-ready-card, .done-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  padding: 32px 24px;
  box-shadow: var(--sh-card);
  text-align: center;
}

.hold-icon-wrapper {
  width: 64px;
  height: 64px;
  margin: 0 auto 16px;
  border-radius: 50%;
  background: #fef3c7;
  color: #d97706;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 32px;
}

.hold-title { font-size: 20px; font-weight: 700; color: #92400e; margin: 0 0 10px; }
.hold-desc { font-size: 14px; color: #475569; line-height: 1.5; margin: 0 0 24px; }
.hold-actions { display: flex; flex-direction: column; gap: 12px; max-width: 320px; margin: 0 auto 24px; }

.hold-tips {
  background: #f8fafc;
  border-radius: 8px;
  padding: 14px;
  text-align: left;
  font-size: 12px;
  color: #475569;

  .tip-title { font-weight: 600; margin-bottom: 6px; display: flex; align-items: center; gap: 4px; color: #0f172a; }
  ul { margin: 0; padding-left: 20px; }
  li { margin-bottom: 4px; }
}

.ready-badge {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  background: #ecfdf5;
  color: #065f46;
  padding: 6px 16px;
  border-radius: var(--r-pill);
  font-size: 13px;
  font-weight: 700;
  margin-bottom: 24px;

  .green-dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background: #10b981;
    animation: pulse-green 1.5s infinite;
  }
}

.student-profile-chip {
  display: flex;
  align-items: center;
  gap: 14px;
  background: #f8fafc;
  padding: 12px 18px;
  border-radius: var(--r-md);
  max-width: 340px;
  margin: 0 auto 28px;
  text-align: left;

  .avatar-circle {
    width: 44px;
    height: 44px;
    border-radius: 50%;
    background: var(--g-hero);
    color: #fff;
    font-size: 18px;
    font-weight: 700;
    display: flex;
    align-items: center;
    justify-content: center;
  }

  .profile-name { font-size: 15px; font-weight: 700; color: #0f172a; }
  .profile-code { font-size: 12px; color: #64748b; }
}

.countdown-pulse-box {
  margin-bottom: 28px;
  .radar-spinner {
    width: 40px;
    height: 40px;
    margin: 0 auto 14px;
    border: 3px solid #e2e8f0;
    border-top-color: #0ea5e9;
    border-radius: 50%;
    animation: spin 1s linear infinite;
  }
  .waiting-headline { font-size: 18px; font-weight: 700; margin: 0 0 6px; }
  .waiting-sub { font-size: 13px; color: #64748b; margin: 0; max-width: 440px; margin: 0 auto; line-height: 1.5; }
}

.rules-reminder-card {
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: 8px;
  padding: 16px;
  text-align: left;
  font-size: 12px;
  color: #78350f;

  h4 { margin: 0 0 8px; font-size: 13px; display: flex; align-items: center; gap: 6px; }
  ol { margin: 0; padding-left: 20px; line-height: 1.6; }
}

/* TAKING VIEW LAYOUT */
.taking-view-wrapper {
  width: 100%;
  max-width: 1080px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.taking-sticky-bar {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  padding: 12px 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  box-shadow: var(--sh-card);
  position: sticky;
  top: 72px;
  z-index: 50;

  .bar-left {
    display: flex;
    align-items: center;
    gap: 12px;
    font-size: 13px;

    .progress-counter { color: #0f172a; }
    .bar-progress { width: 140px; }
  }

  .bar-right {
    display: flex;
    align-items: center;
    gap: 16px;
  }

  .autosave-tag {
    display: flex;
    align-items: center;
    gap: 6px;
    font-size: 12px;
    color: #10b981;
    font-weight: 600;

    &.is-saving { color: #0284c7; }
    .spin-icon { animation: spin 1s linear infinite; }
  }

  .finish-btn {
    font-weight: 700;
    padding: 0 20px;
    height: 38px;
    background: #10b981;
    border-color: #10b981;
  }
}

.taking-grid {
  display: grid;
  grid-template-columns: 1fr 280px;
  gap: 20px;
  align-items: start;
}

.questions-column {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.question-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  padding: 24px;
  box-shadow: var(--sh-card);
  transition: border-color 0.2s, box-shadow 0.2s;

  &.is-active {
    border-color: #0284c7;
    box-shadow: 0 0 0 1px #0284c7, var(--sh-card);
  }

  .q-header {
    margin-bottom: 14px;
    .q-badge-row {
      display: flex;
      align-items: center;
      gap: 10px;
    }
    .q-number-pill {
      font-size: 13px;
      font-weight: 700;
      background: var(--g-hero);
      color: #fff;
      padding: 3px 10px;
      border-radius: var(--r-pill);
    }
    .q-kind-tag {
      font-size: 12px;
      color: #475569;
      background: #f1f5f9;
      padding: 2px 8px;
      border-radius: 4px;
    }
    .q-points-tag {
      font-size: 12px;
      font-weight: 600;
      color: #059669;
    }
  }

  .q-content-text {
    font-size: 15px;
    font-weight: 500;
    color: #1e293b;
    line-height: 1.6;
    margin-bottom: 20px;
    white-space: pre-wrap;
  }
}

.options-container {
  display: flex;
  flex-direction: column;
  gap: 10px;

  .multi-hint {
    font-size: 12px;
    color: #64748b;
    margin-bottom: 4px;
  }
}

.option-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
  border: 1.5px solid var(--c-border);
  border-radius: var(--r-md);
  background: #fff;
  cursor: pointer;
  transition: all 0.15s ease;

  input { display: none; }

  .custom-radio {
    width: 18px;
    height: 18px;
    border-radius: 50%;
    border: 2px solid #94a3b8;
    position: relative;
    flex-shrink: 0;
  }

  .custom-checkbox {
    width: 18px;
    height: 18px;
    border-radius: 4px;
    border: 2px solid #94a3b8;
    position: relative;
    flex-shrink: 0;
  }

  .opt-content {
    font-size: 14px;
    color: #1e293b;
    line-height: 1.4;
  }

  &:hover {
    border-color: #93c5fd;
    background: #f8fafc;
  }

  &.is-selected {
    border-color: #0284c7;
    background: #f0f9ff;

    .custom-radio {
      border-color: #0284c7;
      &::after {
        content: '';
        position: absolute;
        width: 8px;
        height: 8px;
        background: #0284c7;
        border-radius: 50%;
        top: 3px;
        left: 3px;
      }
    }

    .custom-checkbox {
      border-color: #0284c7;
      background: #0284c7;
      &::after {
        content: '✓';
        position: absolute;
        color: #fff;
        font-size: 12px;
        font-weight: 700;
        top: -1px;
        left: 3px;
      }
    }
  }
}

.essay-container {
  display: flex;
  flex-direction: column;
  gap: 6px;
  .essay-footer {
    display: flex;
    justify-content: flex-end;
    font-size: 12px;
    color: #64748b;
  }
}

/* Navigator Sidebar */
.navigator-sidebar {
  position: sticky;
  top: 144px;

  .nav-card {
    background: var(--c-surface);
    border: 1px solid var(--c-border);
    border-radius: var(--r-lg);
    padding: 18px;
    box-shadow: var(--sh-card);
  }

  .nav-heading {
    font-size: 14px;
    font-weight: 700;
    margin: 0 0 14px;
  }

  .nav-grid {
    display: grid;
    grid-template-columns: repeat(5, 1fr);
    gap: 8px;
    margin-bottom: 16px;
  }

  .nav-cell {
    height: 38px;
    border-radius: 6px;
    border: 1.5px solid #cbd5e1;
    background: #f8fafc;
    color: #334155;
    font-size: 13px;
    font-weight: 700;
    cursor: pointer;
    transition: all 0.15s;

    &.is-answered {
      background: #10b981;
      border-color: #10b981;
      color: #fff;
    }

    &.is-current {
      border-color: #0284c7;
      box-shadow: 0 0 0 2px rgba(2, 132, 199, 0.4);
    }

    &:hover {
      transform: translateY(-1px);
    }
  }

  .nav-legend {
    display: flex;
    justify-content: space-between;
    font-size: 11px;
    color: #64748b;

    .legend-item { display: flex; align-items: center; gap: 6px; }
    .legend-dot { width: 8px; height: 8px; border-radius: 50%; }
    .dot-answered { background: #10b981; }
    .dot-unanswered { background: #cbd5e1; }
  }
}

/* DONE SCREEN */
.done-icon-circle {
  width: 72px;
  height: 72px;
  margin: 0 auto 18px;
  background: #ecfdf5;
  color: #10b981;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 44px;
}

.done-title { font-size: 24px; font-weight: 700; color: #065f46; margin: 0 0 8px; }
.done-sub { font-size: 14px; color: #475569; margin: 0 0 24px; }

.score-kpi-card {
  background: linear-gradient(135deg, #0f766e, #0e7490);
  color: #fff;
  border-radius: var(--r-lg);
  padding: 24px;
  margin-bottom: 24px;

  .score-label { font-size: 13px; font-weight: 600; opacity: 0.9; margin-bottom: 4px; }
  .score-value { font-size: 44px; font-weight: 800; line-height: 1.1; .score-max { font-size: 20px; font-weight: 500; opacity: 0.8; } }
  .score-correct-text { font-size: 13px; opacity: 0.9; margin-top: 6px; }
}

.receipt-box {
  background: #f8fafc;
  border: 1px dashed #cbd5e1;
  border-radius: 8px;
  padding: 16px;
  margin-bottom: 24px;
  text-align: center;

  .receipt-label { font-size: 11px; font-weight: 700; color: #64748b; letter-spacing: 0.5px; margin-bottom: 8px; }
  .receipt-code-row { display: flex; align-items: center; justify-content: center; gap: 10px; margin-bottom: 6px; }
  .code-val { font-size: 22px; font-weight: 800; font-family: monospace; color: #0284c7; letter-spacing: 2px; }
  .receipt-time { font-size: 12px; color: #94a3b8; }
}

.done-actions { display: flex; justify-content: center; }

/* Keyframes */
@keyframes spin { 100% { transform: rotate(360deg); } }
@keyframes pulse-green { 0%, 100% { opacity: 1; transform: scale(1); } 50% { opacity: 0.4; transform: scale(0.9); } }
@keyframes pulse-warn { 0%, 100% { transform: scale(1); } 50% { transform: scale(1.03); } }
@keyframes flash-danger { 0%, 100% { opacity: 1; } 50% { opacity: 0.5; } }

/* Responsive */
@media (max-width: 768px) {
  .taking-grid { grid-template-columns: 1fr; }
  .navigator-sidebar { position: static; order: -1; }
  .taking-sticky-bar { top: 60px; padding: 10px 14px; }
  .bar-progress { display: none; }
}

/* Phase 7: Warning Dialog & Fullscreen Prompt */
:deep(.exam-warning-dialog) {
  border-radius: 14px;
  overflow: hidden;
  box-shadow: 0 20px 40px rgba(220, 38, 38, 0.25);

  .el-dialog__header {
    background: #fef2f2;
    padding: 16px 20px;
    margin-right: 0;
    border-bottom: 1px solid #fee2e2;
    .el-dialog__title {
      color: #b91c1c;
      font-weight: 800;
      font-size: 15px;
      letter-spacing: 0.5px;
    }
  }

  .warning-dialog-body {
    display: flex;
    gap: 16px;
    padding: 10px 0;

    .warn-big-icon {
      font-size: 44px;
      color: #ef4444;
      flex-shrink: 0;
      animation: pulse-warn 1.5s infinite;
    }

    .warning-dialog-title {
      font-size: 16px;
      font-weight: 700;
      color: #1e293b;
      margin: 0 0 6px;
    }

    .warning-dialog-text {
      font-size: 14px;
      color: #475569;
      line-height: 1.5;
      margin: 0 0 10px;
    }

    .warning-count-chip {
      display: inline-block;
      padding: 4px 10px;
      background: #fee2e2;
      color: #b91c1c;
      border-radius: 6px;
      font-size: 13px;
      margin-bottom: 10px;
    }

    .warning-dialog-subtext {
      font-size: 12px;
      color: #94a3b8;
      line-height: 1.4;
      margin: 0;
    }
  }

  .ack-warning-btn {
    width: 100%;
    font-weight: 700;
    letter-spacing: 0.5px;
  }
}

:deep(.fullscreen-prompt-dialog) {
  border-radius: 14px;
  overflow: hidden;
  text-align: center;

  .fullscreen-dialog-body {
    padding: 20px 10px;
    .fs-dialog-icon {
      font-size: 48px;
      color: #0284c7;
      margin-bottom: 12px;
    }
    h3 {
      font-size: 17px;
      font-weight: 700;
      color: #0f172a;
      margin: 0 0 8px;
    }
    p {
      font-size: 13px;
      color: #64748b;
      line-height: 1.5;
      margin: 0;
    }
  }

  .enter-fs-btn {
    width: 100%;
    font-weight: 700;
  }
}
</style>
