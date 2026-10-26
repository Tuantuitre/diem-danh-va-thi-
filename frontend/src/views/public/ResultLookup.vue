<template>
  <div class="result-lookup-view">
    <header class="public-topbar">
      <div class="topbar-inner">
        <div class="app-brand" @click="$router.push('/')">
          <span class="brand-star">★</span>
          <span class="brand-text">QR Attend & Exam</span>
        </div>
        <div class="topbar-right">
          <el-button link class="back-link" @click="$router.push('/login')">Đăng nhập Giảng viên</el-button>
        </div>
      </div>
    </header>

    <main class="lookup-container">
      <div class="lookup-card animate-fade-in">
        <div class="card-hero">
          <div class="hero-icon-wrapper">
            <el-icon><DocumentChecked /></el-icon>
          </div>
          <h1 class="hero-title">Tra cứu kết quả bài thi</h1>
          <p class="hero-subtitle">Nhập chính xác Mã số sinh viên và Mã biên nhận bạn nhận được khi nộp bài để xem điểm.</p>
        </div>

        <el-form label-position="top" class="lookup-form" @submit.prevent="handleSearch">
          <el-form-item label="Mã số sinh viên (MSSV)" required>
            <el-input
              v-model="studentCode"
              placeholder="Nhập MSSV (ví dụ: 210001)"
              size="large"
              clearable
              :prefix-icon="User"
            />
          </el-form-item>

          <el-form-item label="Mã biên nhận bài làm" required>
            <el-input
              v-model="lookupCode"
              placeholder="Nhập mã 8 ký tự (ví dụ: A8K2F9XZ)"
              size="large"
              clearable
              :prefix-icon="Key"
            />
          </el-form-item>

          <el-button
            type="primary"
            size="large"
            class="submit-search-btn"
            :loading="loading"
            @click="handleSearch"
          >
            TRA CỨU KẾT QUẢ
          </el-button>
        </el-form>

        <!-- Search Result Box -->
        <div v-if="result" class="result-display-wrapper animate-fade-in">
          <div class="result-divider"></div>

          <div class="student-info-row">
            <div class="info-meta">
              <h3 class="exam-title-text">{{ result.examTitle }}</h3>
              <div class="course-name-text">{{ result.courseName }}</div>
              <div class="student-name-text">{{ result.fullName }} (MSSV: <strong>{{ result.studentCode }}</strong>)</div>
              <div class="submit-time-text">Thời gian nộp bài: {{ formatDateTime(result.submittedAt) }}</div>
            </div>
          </div>

          <!-- If Results Released -->
          <div v-if="result.resultsReleased" class="score-card-hero">
            <div class="score-title">Điểm số chính thức</div>
            <div class="score-number">{{ result.totalScore !== null && result.totalScore !== undefined ? result.totalScore : '—' }} <span class="score-scale">/ 10.0</span></div>
            <div class="score-sub-row">
              <span v-if="result.mcqScore !== null && result.mcqScore !== undefined">Trắc nghiệm: <strong>{{ result.mcqScore }}</strong></span>
              <span v-if="result.essayScore !== null && result.essayScore !== undefined">Tự luận: <strong>{{ result.essayScore }}</strong></span>
              <span class="grading-badge">{{ getGradingLabel(result.gradingStatus) }}</span>
            </div>
          </div>

          <!-- If Results NOT yet released -->
          <div v-else class="not-released-card">
            <el-icon class="pending-icon"><Clock /></el-icon>
            <div class="pending-text">
              <h4>Điểm thi chưa được công bố</h4>
              <p>Bài làm của bạn đã được lưu an toàn trên hệ thống. Giảng viên phụ trách môn học đang trong quá trình chấm điểm hoặc chưa phát hành kết quả. Vui lòng quay lại tra cứu sau.</p>
            </div>
          </div>
        </div>
      </div>
    </main>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessage } from 'element-plus';
import { DocumentChecked, User, Key, Clock } from '@element-plus/icons-vue';
import dayjs from 'dayjs';
import { getPublicResult, type PublicResultResponse } from '@/api/attempt';

const route = useRoute();

const studentCode = ref((route.query.studentCode as string) || localStorage.getItem('qr_student_code') || '');
const lookupCode = ref((route.query.lookupCode as string) || '');
const loading = ref(false);
const result = ref<PublicResultResponse | null>(null);

async function handleSearch() {
  if (!studentCode.value.trim()) {
    ElMessage.warning('Vui lòng nhập Mã số sinh viên');
    return;
  }
  if (!lookupCode.value.trim()) {
    ElMessage.warning('Vui lòng nhập Mã biên nhận bài làm');
    return;
  }

  loading.value = true;
  result.value = null;

  try {
    const data = await getPublicResult(studentCode.value.trim(), lookupCode.value.trim());
    result.value = data;
    ElMessage.success('Đã tìm thấy thông tin bài thi!');
  } catch (err: any) {
    ElMessage.error(err.message || 'Không tìm thấy kết quả phù hợp với MSSV và Mã biên nhận này');
  } finally {
    loading.value = false;
  }
}

function formatDateTime(iso: string): string {
  if (!iso) return '';
  return dayjs(iso).format('HH:mm:ss DD/MM/YYYY');
}

function getGradingLabel(status?: string): string {
  switch (status) {
    case 'GRADED': return 'Đã chấm điểm';
    case 'FINAL': return 'Điểm đã chốt';
    case 'PENDING': return 'Đang chấm tự luận';
    default: return 'Đã nộp bài';
  }
}

onMounted(() => {
  if (studentCode.value && lookupCode.value) {
    handleSearch();
  }
});
</script>

<style scoped lang="scss">
.result-lookup-view {
  min-height: 100vh;
  background: var(--c-bg);
  display: flex;
  flex-direction: column;
}

.public-topbar {
  background: var(--g-hero);
  color: #fff;
  height: 60px;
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

  .app-brand {
    display: flex;
    align-items: center;
    gap: 6px;
    font-weight: 700;
    cursor: pointer;
    .brand-star { color: #f59e0b; }
  }

  .back-link {
    color: rgba(255, 255, 255, 0.9);
    font-size: 13px;
    &:hover { color: #fff; }
  }
}

.lookup-container {
  flex: 1;
  display: flex;
  justify-content: center;
  padding: 40px 16px;
}

.lookup-card {
  width: 100%;
  max-width: 520px;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  padding: 32px 28px;
  box-shadow: var(--sh-card);
}

.card-hero {
  text-align: center;
  margin-bottom: 28px;

  .hero-icon-wrapper {
    width: 60px;
    height: 60px;
    margin: 0 auto 14px;
    background: #e0f2fe;
    color: #0284c7;
    border-radius: 50%;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 32px;
  }

  .hero-title { font-size: 22px; font-weight: 700; margin: 0 0 8px; color: var(--c-text); }
  .hero-subtitle { font-size: 13px; color: var(--c-text-2); margin: 0; line-height: 1.5; }
}

.submit-search-btn {
  width: 100%;
  height: 48px;
  font-size: 15px;
  font-weight: 700;
  letter-spacing: 0.5px;
  background: var(--g-hero);
  border: none;
  margin-top: 8px;
}

.result-divider {
  height: 1px;
  background: var(--c-border);
  margin: 28px 0;
}

.student-info-row {
  margin-bottom: 20px;

  .exam-title-text { font-size: 18px; font-weight: 700; color: #0f172a; margin: 0 0 4px; }
  .course-name-text { font-size: 13px; font-weight: 600; color: #0284c7; margin-bottom: 6px; }
  .student-name-text { font-size: 14px; color: #334155; margin-bottom: 4px; }
  .submit-time-text { font-size: 12px; color: #64748b; }
}

.score-card-hero {
  background: linear-gradient(135deg, #0f766e, #0e7490);
  color: #fff;
  border-radius: var(--r-md);
  padding: 24px;
  text-align: center;

  .score-title { font-size: 13px; font-weight: 600; opacity: 0.9; margin-bottom: 6px; }
  .score-number {
    font-size: 46px;
    font-weight: 800;
    line-height: 1.1;
    .score-scale { font-size: 20px; font-weight: 500; opacity: 0.8; }
  }

  .score-sub-row {
    margin-top: 14px;
    display: flex;
    justify-content: center;
    align-items: center;
    gap: 16px;
    font-size: 13px;

    .grading-badge {
      background: rgba(255, 255, 255, 0.2);
      padding: 2px 8px;
      border-radius: 4px;
      font-size: 11px;
    }
  }
}

.not-released-card {
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: var(--r-md);
  padding: 18px;
  display: flex;
  gap: 14px;

  .pending-icon { font-size: 28px; color: #d97706; margin-top: 2px; flex-shrink: 0; }
  .pending-text {
    h4 { font-size: 14px; font-weight: 700; margin: 0 0 6px; color: #0f172a; }
    p { font-size: 13px; color: #475569; margin: 0; line-height: 1.5; }
  }
}
</style>
