<template>
  <div v-loading="loading" class="exam-editor-view">
    <PageHeader
      :title="exam ? `Soạn đề: ${exam.title}` : 'Đang tải đề thi...'"
      :description="headerDescription"
    >
      <template #actions>
        <!-- 15s Auto-hide Reveal Button [AGENT-ADDED NEW-007] -->
        <el-button
          v-if="exam && exam.answersHidden"
          :type="revealCountdown > 0 ? 'warning' : 'default'"
          plain
          :loading="revealing"
          @click="handleToggleRevealAnswers"
        >
          <el-icon><View /></el-icon>
          <span v-if="revealCountdown > 0">
            Đang hiện đáp án ({{ revealCountdown }}s)
          </span>
          <span v-else>
            Hiện đáp án (15s)
          </span>
        </el-button>

        <!-- Student Preview Button [AGENT-ADDED NEW-011] -->
        <el-button plain @click="openStudentPreview">
          <el-icon><Cellphone /></el-icon>
          <span>Xem trước kiểu SV</span>
        </el-button>

        <!-- Excel Import Button [AGENT-ADDED NEW-010] -->
        <el-button
          v-if="isEditable"
          plain
          @click="importModalVisible = true"
        >
          <el-icon><Upload /></el-icon>
          <span>Nhập Excel</span>
        </el-button>

        <!-- Save Button -->
        <el-button
          v-if="isEditable"
          type="success"
          class="btn-save-primary"
          :loading="saving"
          @click="handleSaveQuestions"
        >
          <el-icon><Check /></el-icon>
          <span>Lưu đề thi</span>
        </el-button>

        <el-button @click="$router.push('/exams')">
          Đóng
        </el-button>
      </template>
    </PageHeader>

    <div v-if="exam" class="content-body">
      <!-- Status-aware Read-only Alert when not DRAFT -->
      <el-alert
        v-if="!isEditable"
        :title="statusBanner.title"
        :type="statusBanner.type"
        show-icon
        :closable="false"
        style="margin-bottom: 20px;"
      >
        <template #default>
          <div class="status-banner-content">
            <span>{{ statusBanner.description }}</span>
            <el-button
              v-if="statusBanner.actionLabel && statusBanner.actionRoute"
              size="small"
              :type="statusBanner.type === 'warning' ? 'warning' : 'primary'"
              plain
              @click="$router.push(statusBanner.actionRoute)"
            >
              {{ statusBanner.actionLabel }}
            </el-button>
          </div>
        </template>
      </el-alert>

      <!-- Summary Stat Bar -->
      <div class="summary-bar">
        <div class="summary-left">
          <span class="summary-item">
            Tổng số câu hỏi: <strong>{{ questions.length }} câu</strong>
          </span>
          <span class="summary-item">
            Tổng điểm:
            <strong :class="isScoreMismatch ? 'text-warning' : 'text-success'">
              {{ calculatedTotalPoints }} / {{ exam.maxScore }}
            </strong>
          </span>
          <span v-if="isScoreMismatch" class="mismatch-badge">
            <el-icon><WarningFilled /></el-icon> Chưa khớp thang điểm {{ exam.maxScore }}
          </span>
        </div>

        <div v-if="isEditable" class="summary-right">
          <el-button size="small" type="primary" plain @click="addQuestion('SINGLE')">
            <el-icon><Plus /></el-icon> Thêm Trắc nghiệm (1 đáp án)
          </el-button>
          <el-button size="small" type="primary" plain @click="addQuestion('MULTIPLE')">
            <el-icon><Plus /></el-icon> Thêm Trắc nghiệm (nhiều đáp án)
          </el-button>
          <el-button size="small" type="warning" plain @click="addQuestion('ESSAY')">
            <el-icon><Plus /></el-icon> Thêm Tự luận
          </el-button>
        </div>
      </div>

      <!-- Empty State -->
      <div v-if="questions.length === 0" class="empty-questions-box">
        <el-empty description="Đề thi chưa có câu hỏi nào">
          <template #extra>
            <div style="display: flex; gap: 12px; justify-content: center;">
              <el-button type="primary" @click="addQuestion('SINGLE')">
                <el-icon><Plus /></el-icon> Thêm câu hỏi đầu tiên
              </el-button>
              <el-button plain @click="importModalVisible = true">
                <el-icon><Upload /></el-icon> Nhập từ Excel
              </el-button>
            </div>
          </template>
        </el-empty>
      </div>

      <!-- Questions List -->
      <div v-else class="question-list">
        <div
          v-for="(q, qIndex) in questions"
          :id="`question-card-${qIndex}`"
          :key="getQuestionKey(q)"
          class="question-card"
          :class="{
            'question-card--essay': q.kind === 'ESSAY',
            'question-card--error': invalidQuestionIndex === qIndex
          }"
        >
          <!-- Card Header -->
          <div class="question-card-header">
            <div class="header-left">
              <span class="q-number-badge">Câu {{ qIndex + 1 }}</span>
              <el-select
                v-model="q.kind"
                size="small"
                style="width: 170px;"
                :disabled="!isEditable"
                @change="handleKindChange(q)"
              >
                <el-option label="Trắc nghiệm (1 ĐA)" value="SINGLE" />
                <el-option label="Trắc nghiệm (Nhiều ĐA)" value="MULTIPLE" />
                <el-option label="Tự luận (ESSAY)" value="ESSAY" />
              </el-select>

              <div class="points-input-wrap">
                <span class="label">Điểm:</span>
                <el-input-number
                  v-model="q.points"
                  size="small"
                  :min="0.25"
                  :max="10"
                  :step="0.25"
                  :precision="2"
                  :disabled="!isEditable"
                  style="width: 100px;"
                  @change="markDirty(qIndex)"
                />
              </div>
            </div>

            <div v-if="isEditable" class="header-right">
              <el-button
                size="small"
                circle
                :disabled="qIndex === 0"
                @click="moveQuestion(qIndex, -1)"
              >
                <el-icon><Top /></el-icon>
              </el-button>
              <el-button
                size="small"
                circle
                :disabled="qIndex === questions.length - 1"
                @click="moveQuestion(qIndex, 1)"
              >
                <el-icon><Bottom /></el-icon>
              </el-button>
              <el-button
                size="small"
                circle
                type="danger"
                plain
                @click="removeQuestion(qIndex)"
              >
                <el-icon><Delete /></el-icon>
              </el-button>
            </div>
          </div>

          <!-- Question Content -->
          <div class="question-content-box">
            <el-input
              v-model="q.content"
              type="textarea"
              :rows="2"
              placeholder="Nhập nội dung câu hỏi..."
              :disabled="!isEditable"
              @input="handleQuestionInput(qIndex)"
            />
          </div>

          <!-- MCQ Options Section -->
          <div v-if="q.kind !== 'ESSAY'" class="options-container">
            <div class="options-label">
              <span>Các phương án trả lời:</span>
              <span v-if="!isQuestionAnswersMasked(q)" class="answers-unmasked-hint">
                <el-icon><Check /></el-icon> Đang hiển thị đáp án đúng
              </span>
              <span v-else-if="questionHasSelectedAnswer(q)" class="answers-masked-ok">
                <el-icon><Lock /></el-icon> Đã có đáp án đúng (đang ẩn bảo mật)
              </span>
              <span v-else class="answers-masked-missing">
                <el-icon><WarningFilled /></el-icon> Chưa chọn đáp án đúng
              </span>
            </div>

            <div
              v-for="(opt, optIndex) in q.options"
              :key="opt.id || `opt_${optIndex}`"
              class="option-row"
            >
              <!-- Correct Selector -->
              <div class="opt-selector">
                <!-- Single MCQ: Radio button -->
                <el-radio
                  v-if="q.kind === 'SINGLE'"
                  v-model="singleCorrectIndices[qIndex]"
                  :label="optIndex"
                  :disabled="!isEditable"
                  @change="handleSingleRadioChange(qIndex, optIndex)"
                >
                  <span class="opt-letter">{{ getOptionLetter(optIndex) }}</span>
                </el-radio>

                <!-- Multiple MCQ: Checkbox -->
                <el-checkbox
                  v-else
                  v-model="opt.isCorrect"
                  :disabled="!isEditable"
                  @change="handleMultipleCheckboxChange(q, qIndex)"
                >
                  <span class="opt-letter">{{ getOptionLetter(optIndex) }}</span>
                </el-checkbox>
              </div>

              <!-- Option Content Input -->
              <el-input
                v-model="opt.content"
                placeholder="Nội dung phương án trả lời..."
                :disabled="!isEditable"
                class="opt-input"
                @input="handleQuestionInput(qIndex)"
              />

              <!-- Pin Last Switch [AGENT-ADDED NEW-014] -->
              <el-tooltip
                content="Ghim phương án này ở vị trí cuối cùng khi xáo (VD: 'Tất cả các đáp án trên')"
                placement="top"
              >
                <div class="pin-last-wrap">
                  <el-switch
                    v-model="opt.pinLast"
                    size="small"
                    :disabled="!isEditable"
                    active-text="Ghim cuối"
                    @change="markDirty(qIndex)"
                  />
                </div>
              </el-tooltip>

              <!-- Remove Option -->
              <el-button
                v-if="isEditable && q.options.length > 2"
                size="small"
                circle
                text
                type="danger"
                @click="removeOption(q, optIndex, qIndex)"
              >
                <el-icon><Close /></el-icon>
              </el-button>
            </div>

            <el-button
              v-if="isEditable && q.options.length < 8"
              size="small"
              plain
              class="btn-add-opt"
              @click="addOption(q, qIndex)"
            >
              <el-icon><Plus /></el-icon> Thêm phương án trả lời
            </el-button>
          </div>

          <!-- ESSAY Reference Answer Section -->
          <div v-else class="essay-container">
            <div class="essay-label">Gợi ý chấm / Đáp án mẫu (Không bắt buộc — không gửi cho sinh viên):</div>
            <el-input
              v-model="q.referenceAnswer"
              type="textarea"
              :rows="3"
              :placeholder="isQuestionAnswersMasked(q)
                ? 'Gợi ý chấm đang được ẩn bảo mật. Bấm Hiện đáp án (15s) để xem hoặc nhập mới để ghi đè (có thể bỏ trống)...'
                : 'Không bắt buộc. Có thể bỏ trống hoặc nhập tiêu chí chấm, các ý bắt buộc cần có trong bài làm...'"
              :disabled="!isEditable"
              @input="handleEssayRefInput(q, qIndex)"
            />
          </div>
        </div>

        <!-- Bottom Add Buttons -->
        <div v-if="isEditable" class="bottom-toolbar">
          <el-button type="primary" plain @click="addQuestion('SINGLE')">
            <el-icon><Plus /></el-icon> Thêm câu trắc nghiệm (1 ĐA)
          </el-button>
          <el-button type="primary" plain @click="addQuestion('MULTIPLE')">
            <el-icon><Plus /></el-icon> Thêm câu trắc nghiệm (Nhiều ĐA)
          </el-button>
          <el-button type="warning" plain @click="addQuestion('ESSAY')">
            <el-icon><Plus /></el-icon> Thêm câu tự luận
          </el-button>
          <el-button
            type="success"
            class="btn-save-primary"
            :loading="saving"
            @click="handleSaveQuestions"
          >
            <el-icon><Check /></el-icon> Lưu danh sách câu hỏi
          </el-button>
        </div>
      </div>
    </div>

    <!-- Drawer Xem Trước Kiểu Sinh Viên [AGENT-ADDED NEW-011] -->
    <el-drawer
      v-model="previewDrawerVisible"
      title="Xem trước đề thi (Giao diện sinh viên)"
      size="650px"
      destroy-on-close
    >
      <div v-if="previewData" class="preview-drawer-body">
        <div class="preview-hero">
          <h3>{{ previewData.title }}</h3>
          <div class="preview-meta">
            <span>Thời gian: {{ previewData.durationMinutes }} phút</span>
            <span>Số câu: {{ previewData.questionCount }} câu</span>
            <span>Thang điểm: {{ previewData.maxScore }}</span>
          </div>
        </div>

        <div class="preview-questions-list">
          <div
            v-for="(pq, pIndex) in previewData.questions"
            :key="pq.id || pIndex"
            class="preview-q-card"
          >
            <div class="pq-header">
              <span class="pq-num">Câu {{ pIndex + 1 }}</span>
              <span class="pq-points">({{ pq.points }} điểm)</span>
              <span class="pq-kind">
                {{ pq.kind === 'SINGLE' ? 'Chọn 1 đáp án' : pq.kind === 'MULTIPLE' ? 'Chọn nhiều đáp án' : 'Tự luận' }}
              </span>
            </div>

            <div class="pq-content">{{ pq.content }}</div>

            <!-- MCQ preview -->
            <div v-if="pq.kind !== 'ESSAY'" class="pq-options">
              <div
                v-for="(pOpt, oIndex) in pq.options"
                :key="pOpt.id || oIndex"
                class="pq-opt-item"
              >
                <div class="pq-opt-circle">{{ getOptionLetter(oIndex) }}</div>
                <div class="pq-opt-text">{{ pOpt.content }}</div>
              </div>
            </div>

            <!-- Essay preview -->
            <div v-else class="pq-essay-box">
              <el-input
                type="textarea"
                :rows="3"
                placeholder="Khu vực sinh viên nhập câu trả lời..."
                disabled
              />
            </div>
          </div>
        </div>
      </div>
    </el-drawer>

    <!-- Modal Nhập Câu Hỏi Từ Excel [AGENT-ADDED NEW-010] -->
    <el-dialog
      v-model="importModalVisible"
      title="Nhập câu hỏi từ file Excel (.xlsx)"
      width="680px"
      destroy-on-close
    >
      <div class="import-dialog-body">
        <el-alert
          title="Quy cách định dạng file Excel"
          type="info"
          :closable="false"
          style="margin-bottom: 16px;"
        >
          <template #default>
            <div style="font-size: 13px; line-height: 1.6;">
              Tệp Excel (.xlsx) gồm các cột từ A đến J (dòng 1 là tiêu đề):<br />
              • <strong>Cột A</strong>: Loại câu (<code>SINGLE</code>, <code>MULTIPLE</code>, <code>ESSAY</code>)<br />
              • <strong>Cột B</strong>: Nội dung câu hỏi<br />
              • <strong>Cột C</strong>: Điểm (VD: 1.0)<br />
              • <strong>Cột D, E, F, G</strong>: Phương án A, B, C, D (đối với trắc nghiệm)<br />
              • <strong>Cột H</strong>: Đáp án đúng (VD: <code>A</code> hoặc <code>A,C</code>)<br />
              • <strong>Cột I</strong>: Ghim ở cuối (VD: <code>D</code> hoặc <code>TRUE</code> để ghim đáp án cuối)<br />
              • <strong>Cột J</strong>: Gợi ý chấm tự luận (cho câu ESSAY)
            </div>
          </template>
        </el-alert>

        <el-upload
          ref="uploadRef"
          drag
          action="#"
          :auto-upload="false"
          :limit="1"
          accept=".xlsx"
          :on-change="handleFileSelected"
        >
          <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
          <div class="el-upload__text">
            Kéo thả tệp Excel vào đây hoặc <em>nhấp để chọn tệp</em>
          </div>
          <template #tip>
            <div class="el-upload__tip">
              Chỉ chấp nhận tệp định dạng .xlsx
            </div>
          </template>
        </el-upload>
      </div>

      <template #footer>
        <el-button @click="importModalVisible = false">Huỷ</el-button>
        <el-button
          type="primary"
          :loading="importing"
          :disabled="!selectedFile"
          @click="handleConfirmImport"
        >
          Tải lên và Nhập câu hỏi
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount } from 'vue';
import { useRoute } from 'vue-router';
import PageHeader from '@/components/ui/PageHeader.vue';
import {
  View, Cellphone, Upload, Check, WarningFilled,
  Plus, Top, Bottom, Delete, Close, Lock, UploadFilled
} from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import {
  examApi,
  type ExamDto,
  type QuestionDto,
  type ExamPreviewDto
} from '@/api/exam';

const route = useRoute();
const examId = Number(route.params.id);

const loading = ref(true);
const saving = ref(false);
const revealing = ref(false);
const exam = ref<ExamDto | null>(null);
const questions = ref<QuestionDto[]>([]);
const singleCorrectIndices = ref<number[]>([]);
const invalidQuestionIndex = ref<number | null>(null);
const hasUnsavedChanges = ref(false);
const maskedQuestionIds = ref<Set<number>>(new Set());
const modifiedAnswerQuestionIds = ref<Set<number>>(new Set());
const clientKeys = new WeakMap<QuestionDto, string>();
let clientUidCounter = 0;

// 15-second reveal countdown timer
const revealCountdown = ref(0);
const answersRevealed = ref(false);
let revealTimer: any = null;

// Student preview drawer
const previewDrawerVisible = ref(false);
const previewData = ref<ExamPreviewDto | null>(null);

// Excel import modal
const importModalVisible = ref(false);
const importing = ref(false);
const selectedFile = ref<File | null>(null);

const headerDescription = computed(() => {
  if (!exam.value) return '';
  return `Lớp: ${exam.value.subjectName || exam.value.courseSectionName || 'N/A'} • Thời lượng: ${exam.value.durationMinutes} phút • Thang điểm: ${exam.value.maxScore}`;
});

const isEditable = computed(() => Boolean(exam.value && (exam.value.editable ?? exam.value.status === 'DRAFT')));

const statusBanner = computed<{
  title: string;
  description: string;
  type: 'info' | 'warning' | 'success';
  actionLabel?: string;
  actionRoute?: string;
}>(() => {
  const st = exam.value?.status;
  const released = Boolean(exam.value?.resultsReleased);
  const id = exam.value?.id;
  if (st === 'PUBLISHED') {
    return {
      title: 'Đề thi đã xuất bản (Chế độ chỉ xem)',
      description: 'Để chỉnh sửa câu hỏi, vui lòng quay lại danh sách bài thi và bấm Thu hồi về Bản nháp (DRAFT).',
      type: 'info',
      actionLabel: 'Vào phòng thi',
      actionRoute: id ? `/exams/${id}/room` : undefined,
    };
  }
  if (st === 'RUNNING') {
    return {
      title: 'Bài thi đang diễn ra (Chế độ chỉ xem)',
      description: 'Thí sinh đang làm bài nên không thể chỉnh sửa đề thi.',
      type: 'warning',
      actionLabel: 'Phòng giám sát',
      actionRoute: id ? `/exams/${id}/room` : undefined,
    };
  }
  if (st === 'ENDED' || st === 'GRADING') {
    return {
      title: 'Bài thi đã kết thúc — đang chấm điểm (Chế độ chỉ xem)',
      description: 'Đề thi đã khoá chỉnh sửa sau khi kết thúc làm bài.',
      type: 'info',
      actionLabel: 'Đi tới chấm điểm',
      actionRoute: id ? `/exams/${id}/grading` : undefined,
    };
  }
  if (st === 'FINALIZED') {
    return {
      title: released
        ? 'Bài thi đã hoàn thành — Đã chốt điểm & công bố kết quả (Chế độ chỉ xem)'
        : 'Bài thi đã chốt điểm chính thức (Chế độ chỉ xem)',
      description: released
        ? 'Bài thi đã hoàn tất toàn bộ quy trình. Mọi chỉnh sửa đề thi đều bị khoá.'
        : 'Điểm bài thi đã được khoá chính thức. Mọi chỉnh sửa đề thi đều bị khoá.',
      type: 'success',
      actionLabel: released ? 'Xem kết quả' : 'Xem bảng điểm',
      actionRoute: id ? `/exams/${id}/grading` : undefined,
    };
  }
  return {
    title: 'Đề thi đang ở chế độ chỉ xem',
    description: 'Chỉ có thể chỉnh sửa câu hỏi khi bài thi ở trạng thái Bản nháp (DRAFT).',
    type: 'info',
  };
});

function questionHasSelectedAnswer(q: QuestionDto): boolean {
  if (q.kind === 'ESSAY') return true;
  const isLocallyEdited = q.id == null || !isQuestionAnswersMasked(q) || modifiedAnswerQuestionIds.value.has(q.id);
  if (isLocallyEdited) {
    return (q.options || []).some((o) => o.isCorrect === true);
  }
  // Still masked and answers not edited locally -> rely on authoritative server flag (or fallback to any visible true)
  return Boolean(q.hasCorrectAnswer) || (q.options || []).some((o) => o.isCorrect === true);
}

const calculatedTotalPoints = computed(() => {
  const sum = questions.value.reduce((acc, q) => acc + (Number(q.points) || 0), 0);
  return Number(sum.toFixed(2));
});

const isScoreMismatch = computed(() => {
  if (!exam.value) return false;
  return Math.abs(calculatedTotalPoints.value - Number(exam.value.maxScore)) > 0.01;
});

function getOptionLetter(index: number): string {
  return String.fromCharCode(65 + index); // 0 -> A, 1 -> B, 2 -> C...
}

function getQuestionKey(q: QuestionDto): string | number {
  if (q.id != null) return q.id;
  let key = clientKeys.get(q);
  if (!key) {
    key = `new_${++clientUidCounter}`;
    clientKeys.set(q, key);
  }
  return key;
}

function isQuestionAnswersMasked(q: QuestionDto): boolean {
  return Boolean(
    exam.value?.answersHidden &&
    !answersRevealed.value &&
    q.id != null &&
    maskedQuestionIds.value.has(q.id)
  );
}

function markDirty(qIndex?: number) {
  hasUnsavedChanges.value = true;
  if (qIndex === undefined || invalidQuestionIndex.value === qIndex) {
    invalidQuestionIndex.value = null;
  }
}

async function loadData() {
  loading.value = true;
  try {
    const [examRes, qRes] = await Promise.all([
      examApi.getExam(examId),
      examApi.getQuestions(examId),
    ]);
    exam.value = examRes.data;
    questions.value = qRes.data || [];
    answersRevealed.value = false;
    invalidQuestionIndex.value = null;
    hasUnsavedChanges.value = false;
    modifiedAnswerQuestionIds.value = new Set();
    if (exam.value?.answersHidden) {
      maskedQuestionIds.value = new Set(
        questions.value.filter((q) => q.id != null).map((q) => q.id as number)
      );
    } else {
      maskedQuestionIds.value = new Set();
    }
    initSingleRadioIndices();
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi tải thông tin đề thi');
  } finally {
    loading.value = false;
  }
}

function initSingleRadioIndices() {
  singleCorrectIndices.value = questions.value.map((q) => {
    if (q.kind === 'SINGLE' && q.options) {
      const idx = q.options.findIndex((o) => o.isCorrect === true);
      return idx >= 0 ? idx : -1;
    }
    return -1;
  });
}

function handleSingleRadioChange(qIndex: number, optIndex: number) {
  const q = questions.value[qIndex];
  if (!q || !q.options) return;
  singleCorrectIndices.value[qIndex] = optIndex;
  q.options.forEach((opt, idx) => {
    opt.isCorrect = idx === optIndex;
  });
  q.hasCorrectAnswer = q.options.some((o) => o.isCorrect === true);
  if (q.id != null) {
    maskedQuestionIds.value.delete(q.id);
    modifiedAnswerQuestionIds.value.add(q.id);
  }
  markDirty(qIndex);
}

function handleMultipleCheckboxChange(q: QuestionDto, qIndex: number) {
  q.hasCorrectAnswer = (q.options || []).some((o) => o.isCorrect === true);
  if (q.id != null) {
    modifiedAnswerQuestionIds.value.add(q.id);
    if (q.options && q.options.every((o) => typeof o.isCorrect === 'boolean')) {
      maskedQuestionIds.value.delete(q.id);
    }
  }
  markDirty(qIndex);
}

function handleEssayRefInput(q: QuestionDto, qIndex: number) {
  if (q.id != null) {
    maskedQuestionIds.value.delete(q.id);
    modifiedAnswerQuestionIds.value.add(q.id);
  }
  markDirty(qIndex);
}

function handleQuestionInput(qIndex: number) {
  markDirty(qIndex);
}

function handleKindChange(q: QuestionDto) {
  if (q.kind === 'ESSAY') {
    q.options = [];
    q.hasCorrectAnswer = true;
    if (q.id != null) {
      maskedQuestionIds.value.delete(q.id);
      modifiedAnswerQuestionIds.value.add(q.id);
    }
  } else if (!q.options || q.options.length === 0) {
    q.options = [
      { content: '', isCorrect: false, pinLast: false },
      { content: '', isCorrect: false, pinLast: false },
      { content: '', isCorrect: false, pinLast: false },
      { content: '', isCorrect: false, pinLast: false },
    ];
    q.hasCorrectAnswer = false;
    if (q.id != null) {
      maskedQuestionIds.value.delete(q.id);
      modifiedAnswerQuestionIds.value.add(q.id);
    }
  } else if (q.kind === 'SINGLE') {
    let foundFirst = false;
    q.options.forEach((opt) => {
      if (opt.isCorrect === true) {
        if (!foundFirst) {
          foundFirst = true;
        } else {
          opt.isCorrect = false;
        }
      }
    });
    if (!isQuestionAnswersMasked(q)) {
      q.hasCorrectAnswer = foundFirst;
    }
  }
  initSingleRadioIndices();
  markDirty();
}

function addQuestion(kind: 'SINGLE' | 'MULTIPLE' | 'ESSAY') {
  const nextOrder = questions.value.length + 1;
  const newQ: QuestionDto = {
    kind,
    content: '',
    points: 1.0,
    orderNo: nextOrder,
    options: kind === 'ESSAY' ? [] : [
      { content: '', isCorrect: false, pinLast: false },
      { content: '', isCorrect: false, pinLast: false },
      { content: '', isCorrect: false, pinLast: false },
      { content: '', isCorrect: false, pinLast: false },
    ],
  };
  questions.value.push(newQ);
  initSingleRadioIndices();
  markDirty();
}

function removeQuestion(index: number) {
  const removed = questions.value[index];
  if (removed?.id != null) {
    maskedQuestionIds.value.delete(removed.id);
    modifiedAnswerQuestionIds.value.delete(removed.id);
  }
  questions.value.splice(index, 1);
  initSingleRadioIndices();
  markDirty();
}

function moveQuestion(index: number, delta: number) {
  const targetIndex = index + delta;
  if (targetIndex < 0 || targetIndex >= questions.value.length) return;
  const item = questions.value.splice(index, 1)[0];
  questions.value.splice(targetIndex, 0, item);
  initSingleRadioIndices();
  markDirty();
}

function addOption(q: QuestionDto, qIndex?: number) {
  q.options.push({
    content: '',
    isCorrect: false,
    pinLast: false,
  });
  markDirty(qIndex);
}

function removeOption(q: QuestionDto, optIndex: number, qIndex?: number) {
  q.options.splice(optIndex, 1);
  initSingleRadioIndices();
  markDirty(qIndex);
}

function focusInvalidQuestion(index: number, message: string) {
  invalidQuestionIndex.value = index;
  ElMessage.warning(message);
  const el = document.getElementById(`question-card-${index}`);
  if (el) {
    el.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }
}

async function handleSaveQuestions() {
  invalidQuestionIndex.value = null;

  // Validate sequentially from question 1 to N (lowest to highest)
  for (let i = 0; i < questions.value.length; i++) {
    const q = questions.value[i];
    if (!q.content || !q.content.trim()) {
      focusInvalidQuestion(i, `Câu số ${i + 1}: Vui lòng nhập nội dung câu hỏi`);
      return;
    }
    if (q.kind !== 'ESSAY') {
      if (!q.options || q.options.length < 2) {
        focusInvalidQuestion(i, `Câu số ${i + 1}: Phải có ít nhất 2 đáp án`);
        return;
      }
      const hasEmptyOpt = q.options.some((o) => !o.content || !o.content.trim());
      if (hasEmptyOpt) {
        focusInvalidQuestion(i, `Câu số ${i + 1}: Nội dung phương án không được để trống`);
        return;
      }
      if (!questionHasSelectedAnswer(q)) {
        focusInvalidQuestion(i, `Câu số ${i + 1}: Chưa chọn đáp án đúng`);
        return;
      }
      if (q.kind === 'SINGLE') {
        const explicitCorrectCount = q.options.filter((o) => o.isCorrect === true).length;
        if (explicitCorrectCount > 1) {
          focusInvalidQuestion(i, `Câu số ${i + 1}: Câu hỏi chọn 1 đáp án chỉ được chọn 1 đáp án đúng`);
          return;
        }
      }
    }
  }

  const localSnapshots = questions.value.map((q) => ({
    wasMasked: isQuestionAnswersMasked(q),
    referenceAnswer: q.referenceAnswer,
    hasCorrectAnswer: q.hasCorrectAnswer,
    options: (q.options || []).map((o) => ({ isCorrect: o.isCorrect })),
  }));

  const payload: QuestionDto[] = questions.value.map((q, idx) => ({
    ...q,
    orderNo: idx + 1,
    options: q.kind === 'ESSAY' ? [] : (q.options || []),
  }));

  saving.value = true;
  try {
    const res = await examApi.saveQuestions(examId, payload);
    const savedList = res.data || [];

    if (exam.value?.answersHidden && !answersRevealed.value) {
      const nextMaskedIds = new Set<number>();
      savedList.forEach((savedQ, idx) => {
        const snap = localSnapshots[idx];
        if (snap?.wasMasked) {
          if (savedQ.id != null) {
            nextMaskedIds.add(savedQ.id);
          }
        } else if (snap) {
          if (savedQ.kind === 'ESSAY') {
            savedQ.referenceAnswer = snap.referenceAnswer;
          } else if (savedQ.options) {
            savedQ.options.forEach((opt, optIdx) => {
              opt.isCorrect = snap.options[optIdx]?.isCorrect;
            });
          }
        }
      });
      maskedQuestionIds.value = nextMaskedIds;
    } else {
      maskedQuestionIds.value = new Set();
    }

    questions.value = savedList;
    hasUnsavedChanges.value = false;
    modifiedAnswerQuestionIds.value = new Set();
    initSingleRadioIndices();
    ElMessage.success('Đã lưu danh sách câu hỏi thành công');
  } catch (err: any) {
    const msg = err.message || 'Lỗi khi lưu câu hỏi';
    const match = typeof msg === 'string' ? msg.match(/Câu số (\d+)/) : null;
    if (match) {
      const idx = Number(match[1]) - 1;
      if (idx >= 0 && idx < questions.value.length) {
        invalidQuestionIndex.value = idx;
        const el = document.getElementById(`question-card-${idx}`);
        if (el) {
          el.scrollIntoView({ behavior: 'smooth', block: 'center' });
        }
      }
    }
    ElMessage.error(msg);
  } finally {
    saving.value = false;
  }
}

async function hideAnswersPreservingDraft() {
  stopRevealTimer();
  if (!isEditable.value || !hasUnsavedChanges.value) {
    await loadData();
    return;
  }
  const nextMaskedIds = new Set<number>();
  questions.value.forEach((lq) => {
    if (lq.id != null && !modifiedAnswerQuestionIds.value.has(lq.id)) {
      lq.referenceAnswer = undefined;
      if (lq.options) {
        lq.options.forEach((opt) => {
          opt.isCorrect = undefined;
        });
      }
      nextMaskedIds.add(lq.id);
    }
  });
  maskedQuestionIds.value = nextMaskedIds;
  initSingleRadioIndices();
}

// 15s Auto-hide Reveal Answers [AGENT-ADDED NEW-007]
async function handleToggleRevealAnswers() {
  if (revealCountdown.value > 0) {
    // Manually hide answers early
    await hideAnswersPreservingDraft();
    ElMessage.info('Đã ẩn đáp án đúng');
    return;
  }

  revealing.value = true;
  try {
    const res = await examApi.revealAnswers(examId);
    if (hasUnsavedChanges.value) {
      const serverMap = new Map((res.data || []).map((sq) => [sq.id, sq]));
      questions.value.forEach((lq) => {
        if (lq.id != null && serverMap.has(lq.id)) {
          const sq = serverMap.get(lq.id)!;
          const isModified = modifiedAnswerQuestionIds.value.has(lq.id);
          if (!isModified && sq.referenceAnswer !== undefined) {
            lq.referenceAnswer = sq.referenceAnswer;
          }
          if (lq.options && sq.options) {
            const sqOptMap = new Map(sq.options.map((so) => [so.id, so]));
            lq.options.forEach((lo) => {
              if (lo.id != null && sqOptMap.has(lo.id) && (!isModified || lo.isCorrect === undefined)) {
                lo.isCorrect = sqOptMap.get(lo.id)!.isCorrect;
              }
            });
          }
        }
      });
    } else {
      questions.value = res.data || [];
    }
    maskedQuestionIds.value = new Set();
    initSingleRadioIndices();
    answersRevealed.value = true;
    revealCountdown.value = 15;

    clearInterval(revealTimer);
    revealTimer = setInterval(() => {
      revealCountdown.value--;
      if (revealCountdown.value <= 0) {
        void hideAnswersPreservingDraft();
        ElMessage.info('Hết 15 giây. Hệ thống đã tự động che giấu lại đáp án đúng.');
      }
    }, 1000);

    ElMessage.success('Đã hiển thị đáp án đúng. Tự động ẩn lại sau 15 giây.');
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi hiển thị đáp án đúng');
  } finally {
    revealing.value = false;
  }
}

function stopRevealTimer() {
  clearInterval(revealTimer);
  revealCountdown.value = 0;
  answersRevealed.value = false;
}

// Student Preview Drawer [AGENT-ADDED NEW-011]
async function openStudentPreview() {
  try {
    const res = await examApi.getPreview(examId);
    previewData.value = res.data;
    previewDrawerVisible.value = true;
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi tải xem trước đề thi');
  }
}

// Excel Import [AGENT-ADDED NEW-010]
function handleFileSelected(uploadFile: any) {
  selectedFile.value = uploadFile.raw;
}

async function handleConfirmImport() {
  if (!selectedFile.value) return;
  importing.value = true;
  try {
    const res = await examApi.importQuestions(examId, selectedFile.value);
    ElMessage.success(`Đã nhập thành công ${res.data.length} câu hỏi từ tệp Excel`);
    importModalVisible.value = false;
    selectedFile.value = null;
    await loadData();
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi nhập câu hỏi từ Excel');
  } finally {
    importing.value = false;
  }
}

onMounted(() => {
  loadData();
});

onBeforeUnmount(() => {
  clearInterval(revealTimer);
});
</script>

<style scoped>
.exam-editor-view {
  min-height: 100%;
}

.content-body {
  padding: 24px;
  max-width: var(--content-max);
  margin: 0 auto;
}

.btn-save-primary {
  background-color: var(--c-primary-green) !important;
  border-color: var(--c-primary-green) !important;
  color: #fff !important;
  font-weight: 600;
}
.btn-save-primary:hover {
  background-color: var(--c-primary-green-hover) !important;
  border-color: var(--c-primary-green-hover) !important;
}

.summary-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--radius-md);
  padding: 12px 20px;
  margin-bottom: 20px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.05);
}

.summary-left {
  display: flex;
  align-items: center;
  gap: 20px;
}

.summary-item {
  font-size: 14px;
  color: var(--c-text-primary);
}

.mismatch-badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--c-warning);
  font-weight: 600;
}

.empty-questions-box {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--radius-md);
  padding: 40px;
}

.question-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.question-card {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--radius-md);
  padding: 16px 20px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.04);
  transition: all 0.2s ease;
}
.question-card:hover {
  border-color: var(--c-primary-cyan);
}
.question-card--essay {
  border-left: 4px solid var(--c-warning);
}
.question-card--error {
  border-color: var(--el-color-danger, #f56c6c);
  box-shadow: 0 0 0 2px rgba(245, 108, 108, 0.2);
}

.question-card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.q-number-badge {
  font-size: 13px;
  font-weight: 700;
  color: var(--c-primary);
  background: rgba(0, 150, 180, 0.08);
  padding: 4px 10px;
  border-radius: var(--radius-sm);
}

.points-input-wrap {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--c-text-secondary);
}

.question-content-box {
  margin-bottom: 14px;
}

.options-container {
  display: flex;
  flex-direction: column;
  gap: 10px;
  background: var(--c-bg-subtle);
  border: 1px solid var(--c-border);
  border-radius: var(--radius-sm);
  padding: 14px 16px;
}

.options-label {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
  font-weight: 600;
  color: var(--c-text-secondary);
  margin-bottom: 4px;
}

.answers-unmasked-hint {
  color: var(--c-success);
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.answers-masked-hint {
  color: var(--c-text-muted);
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.answers-masked-ok {
  color: var(--c-success);
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.answers-masked-missing {
  color: var(--c-warning);
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.status-banner-content {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}

.option-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.opt-selector {
  min-width: 60px;
}

.opt-letter {
  font-weight: 700;
  font-size: 14px;
}

.opt-input {
  flex: 1;
}

.pin-last-wrap {
  min-width: 100px;
}

.btn-add-opt {
  align-self: flex-start;
  margin-top: 4px;
}

.essay-container {
  background: var(--c-bg-subtle);
  border: 1px solid var(--c-border);
  border-radius: var(--radius-sm);
  padding: 14px 16px;
}

.essay-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--c-text-secondary);
  margin-bottom: 6px;
}

.bottom-toolbar {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 12px;
  margin-top: 12px;
  padding: 16px;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--radius-md);
}

/* Student Preview Drawer Styles */
.preview-drawer-body {
  padding: 10px 0;
}

.preview-hero {
  background: linear-gradient(135deg, #002B49 0%, #007799 100%);
  color: #ffffff;
  border-radius: var(--radius-md);
  padding: 16px 20px;
  margin-bottom: 20px;
}
.preview-hero h3 {
  margin: 0 0 8px 0;
  font-size: 18px;
}

.preview-meta {
  display: flex;
  gap: 16px;
  font-size: 13px;
  opacity: 0.9;
}

.preview-questions-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.preview-q-card {
  border: 1px solid var(--c-border);
  border-radius: var(--radius-md);
  padding: 16px;
  background: var(--c-surface);
}

.pq-header {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}

.pq-num {
  font-weight: 700;
  color: var(--c-primary);
}

.pq-points {
  font-size: 12px;
  color: var(--c-text-muted);
}

.pq-kind {
  margin-left: auto;
  font-size: 11px;
  background: var(--c-bg-subtle);
  padding: 2px 8px;
  border-radius: var(--radius-sm);
  color: var(--c-text-secondary);
}

.pq-content {
  font-size: 14px;
  line-height: 1.6;
  margin-bottom: 14px;
  color: var(--c-text-primary);
  white-space: pre-wrap;
}

.pq-options {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.pq-opt-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 12px;
  border: 1px solid var(--c-border);
  border-radius: var(--radius-sm);
  background: var(--c-bg-subtle);
}

.pq-opt-circle {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: rgba(0, 150, 180, 0.1);
  color: var(--c-primary);
  font-weight: 700;
  font-size: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.pq-opt-text {
  font-size: 13px;
}

.import-dialog-body {
  padding: 10px 0;
}
</style>
