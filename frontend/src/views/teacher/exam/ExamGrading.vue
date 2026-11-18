<template>
  <div class="exam-grading-page">
    <PageHeader
      :title="overview ? `Chấm điểm: ${overview.examTitle}` : 'Chấm điểm bài thi'"
      :description="overview ? `${overview.courseSectionName} • Loại: ${overview.type} • Điểm tối đa: ${overview.maxScore}` : 'Đang tải dữ liệu...'"
    >
      <template #actions>
        <el-button plain @click="$router.push('/exams')">
          <el-icon><ArrowLeft /></el-icon>
          <span>Quay lại danh sách</span>
        </el-button>

        <el-button plain @click="$router.push(`/exams/${examId}/room`)">
          <el-icon><Monitor /></el-icon>
          <span>Phòng giám sát</span>
        </el-button>

        <!-- Release Results Toggle -->
        <el-tooltip
          :content="overview?.status !== 'FINALIZED' && !overview?.resultsReleased
            ? 'Cần chốt điểm bài thi trước khi công bố kết quả cho thí sinh'
            : (overview?.resultsReleased ? 'Đang công bố kết quả cho thí sinh tra cứu' : 'Chưa công bố kết quả')"
          placement="bottom"
        >
          <el-button
            :type="overview?.resultsReleased ? 'success' : 'info'"
            plain
            :disabled="!canToggleRelease"
            :loading="togglingRelease"
            @click="handleToggleRelease"
          >
            <el-icon><Check /></el-icon>
            <span>{{ overview?.resultsReleased ? 'Đã công bố kết quả' : 'Công bố kết quả' }}</span>
          </el-button>
        </el-tooltip>

        <!-- Export Dropdown -->
        <el-dropdown trigger="click" @command="handleExport">
          <el-button type="primary" plain :loading="exporting">
            <el-icon><Download /></el-icon>
            <span>Xuất báo cáo</span>
            <el-icon class="el-icon--right"><ArrowDown /></el-icon>
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="r3-xlsx">Bảng điểm bài thi (Excel .xlsx)</el-dropdown-item>
              <el-dropdown-item command="r3-docx">Bảng điểm bài thi (Word .docx)</el-dropdown-item>
              <el-dropdown-item command="r3-pdf">Bảng điểm bài thi (PDF .pdf)</el-dropdown-item>
              <el-dropdown-item divided :disabled="!selectedAttempt" command="r4-xlsx">
                Phiếu bài làm sinh viên (Excel .xlsx)
              </el-dropdown-item>
              <el-dropdown-item :disabled="!selectedAttempt" command="r4-docx">
                Phiếu bài làm sinh viên (Word .docx)
              </el-dropdown-item>
              <el-dropdown-item :disabled="!selectedAttempt" command="r4-pdf">
                Phiếu bài làm sinh viên (PDF .pdf)
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>

        <!-- B7 / R12.3: Lịch sử rà soát Thiết bị & Khuôn mặt của Đề thi trước khi Chốt điểm -->
        <el-button type="info" plain @click="openReviewHistoryDrawer">
          <span>Lịch sử rà soát Thiết bị &amp; Mặt (B7)</span>
        </el-button>

        <!-- Finalize / Unlock Actions -->
        <el-button
          v-if="overview?.status !== 'FINALIZED'"
          type="warning"
          plain
          :loading="regradingMcq"
          @click="handleRegradeMcq"
        >
          <span>🔄 Chấm lại trắc nghiệm tự động</span>
        </el-button>

        <el-button
          v-if="overview?.status === 'FINALIZED'"
          type="warning"
          plain
          @click="openUnlockDialog"
        >
          <el-icon><Unlock /></el-icon>
          <span>Mở khoá điểm bài thi</span>
        </el-button>

        <el-tooltip
          v-else
          :disabled="canFinalizeExam"
          content="Chỉ có thể chốt điểm khi bài thi đang diễn ra hoặc đã kết thúc"
          placement="bottom"
        >
          <el-button
            type="success"
            :disabled="!canFinalizeExam"
            :loading="finalizing"
            @click="handleFinalize"
          >
            <el-icon><Lock /></el-icon>
            <span>Chốt điểm bài thi</span>
          </el-button>
        </el-tooltip>
      </template>
    </PageHeader>

    <div class="grading-container" v-loading="loadingOverview">
      <!-- Top Stat Cards -->
      <div class="stat-cards-grid">
        <StatCard
          variant="icon"
          label="Tổng thí sinh"
          :value="overview?.totalAttempts || 0"
          subLabel="Đã tham gia lượt thi"
          iconBg="var(--c-primary)"
          :icon="UserFilled"
        />
        <StatCard
          variant="icon"
          label="Chờ chấm tự luận"
          :value="overview?.pendingCount || 0"
          subLabel="Cần giảng viên chấm"
          iconBg="var(--c-warning)"
          :icon="EditPen"
        />
        <StatCard
          variant="icon"
          label="Đã hoàn thành chấm"
          :value="(overview?.gradedCount || 0) + (overview?.finalCount || 0)"
          subLabel="Điểm đã tính toán đủ"
          iconBg="var(--c-info)"
          :icon="DocumentChecked"
        />
        <StatCard
          variant="icon"
          label="Trạng thái bài thi"
          :value="examStatusDisplay.label"
          :subLabel="examStatusDisplay.subLabel"
          :iconBg="examStatusDisplay.iconBg"
          :icon="overview?.status === 'FINALIZED' ? Lock : Clock"
        />
      </div>

      <!-- Main Master-Detail Layout -->
      <div class="master-detail-wrapper">
        <!-- Left Panel: Candidate List -->
        <div class="candidates-panel">
          <div class="panel-header">
            <el-input
              v-model="candidateSearch"
              placeholder="Tìm theo MSSV hoặc họ tên..."
              clearable
              prefix-icon="Search"
              size="default"
            />
            <el-radio-group v-model="filterStatus" size="small" class="status-filter-group">
              <el-radio-button value="ALL">Tất cả ({{ overview?.candidates.length || 0 }})</el-radio-button>
              <el-radio-button value="PENDING">Chờ chấm ({{ overview?.pendingCount || 0 }})</el-radio-button>
              <el-radio-button value="GRADED">Đã chấm ({{ (overview?.gradedCount || 0) + (overview?.finalCount || 0) }})</el-radio-button>
            </el-radio-group>
          </div>

          <div class="candidates-list custom-scrollbar">
            <div
              v-for="c in filteredCandidates"
              :key="c.attemptId"
              class="candidate-card"
              :class="{ active: selectedAttempt?.attemptId === c.attemptId }"
              @click="selectCandidate(c)"
            >
              <div class="candidate-header">
                <span class="cand-name">{{ c.fullName }}</span>
                <el-tag
                  size="small"
                  :type="getCandidateTagType(c)"
                >
                  {{ getCandidateTagLabel(c) }}
                </el-tag>
              </div>

              <div class="candidate-meta">
                <span class="cand-code">MSSV: <strong>{{ c.studentCode }}</strong></span>
                <span class="cand-score" v-if="c.totalScore != null">
                  <strong>{{ c.totalScore }}</strong> / {{ overview?.maxScore }}
                </span>
                <span class="cand-score pending" v-else>Chưa có điểm</span>
              </div>

              <div class="candidate-sub-meta">
                <span v-if="c.essayCount > 0" class="essay-progress">
                  Tự luận: {{ c.gradedEssayCount }}/{{ c.essayCount }} câu
                </span>
                <span v-if="c.violationCount > 0" class="violation-badge">
                  {{ c.violationCount }} vi phạm
                </span>
                <el-tag v-if="c.deviceChanged" type="warning" size="small" effect="plain">
                  Đổi thiết bị
                </el-tag>
                <el-tag
                  v-if="c.faceStatus && c.faceStatus !== 'NONE'"
                  :type="faceBadgeType(c.faceStatus)"
                  size="small"
                  effect="plain"
                >
                  {{ formatFaceLabel(c.faceStatus) }}
                </el-tag>
                <span class="submit-time">{{ formatTime(c.submittedAt) }}</span>
              </div>
            </div>

            <el-empty v-if="filteredCandidates.length === 0" description="Không có thí sinh phù hợp" />
          </div>
        </div>

        <!-- Right Panel: Grading Detail & Questions -->
        <div class="detail-panel custom-scrollbar" v-loading="loadingDetail">
          <div v-if="selectedAttempt" class="attempt-grading-container">
            <!-- Top Candidate Navigation Bar -->
            <div class="candidate-nav-bar">
              <div class="candidate-nav-info">
                <span class="nav-index-badge" v-if="currentCandidateIndex >= 0">
                  Thí sinh {{ currentCandidateIndex + 1 }} / {{ filteredCandidates.length }}
                </span>
                <el-tag
                  size="small"
                  :type="getCandidateTagType(selectedAttempt)"
                >
                  {{ getCandidateTagLabel(selectedAttempt) }}
                </el-tag>
              </div>
              <div class="candidate-nav-actions">
                <el-button
                  size="default"
                  plain
                  :disabled="!hasPrevCandidate"
                  @click="selectAdjacentCandidate(-1)"
                >
                  ← SV trước
                </el-button>
                <el-button
                  size="default"
                  type="primary"
                  plain
                  :disabled="!hasNextCandidate"
                  @click="selectAdjacentCandidate(1)"
                >
                  SV kế tiếp →
                </el-button>
              </div>
            </div>

            <!-- Student Header Banner -->
            <div class="student-grading-header">
              <div class="student-info-left">
                <h2 class="st-name">{{ selectedAttempt.fullName }}</h2>
                <div class="st-tags">
                  <span class="st-meta-item">MSSV: <strong>{{ selectedAttempt.studentCode }}</strong></span>
                  <span class="st-meta-item">Giờ nộp: <strong>{{ formatDateTime(selectedAttempt.submittedAt) }}</strong></span>
                  <span class="st-meta-item">Lý do nộp: <strong>{{ selectedAttempt.submitReason || 'MANUAL' }}</strong></span>
                  <span v-if="selectedAttempt.deviceClass" class="st-meta-item">
                    Thiết bị: <strong>{{ selectedAttempt.deviceClass }}</strong>
                  </span>
                  <el-tag v-if="selectedAttempt.deviceChanged" type="warning" size="small">
                    Thiết bị đã thay đổi so với lần đầu
                  </el-tag>
                  <el-tag
                    v-if="selectedAttempt.faceStatus && selectedAttempt.faceStatus !== 'NONE'"
                    :type="faceBadgeType(selectedAttempt.faceStatus)"
                    size="small"
                  >
                    Khuôn mặt: {{ formatFaceLabel(selectedAttempt.faceStatus) }}
                  </el-tag>
                  <el-tag v-if="selectedAttempt.violationCount > 0" type="danger" size="small">
                    {{ selectedAttempt.violationCount }} cảnh báo vi phạm
                  </el-tag>
                </div>
              </div>
            </div>

            <!-- Status Notice Banners -->
            <el-alert
              v-if="selectedAttempt.status !== 'SUBMITTED'"
              type="warning"
              show-icon
              :closable="false"
              title="Thí sinh chưa nộp bài thi"
              :description="`Lượt thi hiện đang ở trạng thái ${selectedAttempt.status}. Chỉ có thể chấm hoặc sửa điểm khi thí sinh đã nộp bài (SUBMITTED).`"
            />
            <el-alert
              v-else-if="overview?.status === 'FINALIZED'"
              type="success"
              show-icon
              :closable="false"
              :title="overview?.resultsReleased ? 'Bài thi đã hoàn thành (Đã chốt điểm & công bố kết quả)' : 'Bài thi đã chốt điểm chính thức'"
              description="Bảng điểm đang được khoá. Nếu cần điều chỉnh, bấm 'Mở khoá điểm bài thi' ở góc trên."
            />

            <!-- Questions List -->
            <div class="questions-grading-list">
              <div
                v-for="q in selectedAttempt.questions"
                :key="q.questionId"
                class="question-grade-item"
                :class="`kind-${q.kind.toLowerCase()}`"
              >
                <!-- Question Header -->
                <div class="q-grade-header">
                  <div class="q-title-left">
                    <span class="q-badge">Câu {{ q.orderNo }}</span>
                    <el-tag size="small" :type="q.kind === 'ESSAY' ? 'warning' : 'info'">
                      {{ q.kind === 'ESSAY' ? 'Tự luận' : q.kind === 'SINGLE' ? 'Trắc nghiệm đơn' : 'Trắc nghiệm nhiều' }}
                    </el-tag>
                    <span class="q-max-score">Điểm tối đa: {{ q.scaledMaxScore }}đ</span>
                  </div>

                  <div class="q-score-right">
                    <div v-if="q.kind !== 'ESSAY'" class="mcq-score-display">
                      <span class="score-label">Điểm đạt:</span>
                      <strong :class="{ 'score-positive': (q.score || 0) > 0 }">{{ q.score != null ? q.score : 0 }}đ</strong>
                    </div>
                  </div>
                </div>

                <!-- Question Content -->
                <div class="q-content-text">{{ q.content }}</div>

                <!-- MCQ Options Display -->
                <div v-if="q.kind !== 'ESSAY'" class="mcq-options-container">
                  <div
                    v-for="opt in q.options"
                    :key="opt.id"
                    class="mcq-opt-item"
                    :class="{
                      selected: isOptionSelected(q, opt.id),
                      correct: opt.isCorrect,
                      wrong: isOptionSelected(q, opt.id) && !opt.isCorrect,
                    }"
                  >
                    <div class="opt-checkbox">
                      <span v-if="opt.isCorrect && isOptionSelected(q, opt.id)">✓</span>
                      <span v-else-if="isOptionSelected(q, opt.id)">✗</span>
                      <span v-else-if="opt.isCorrect">★</span>
                    </div>
                    <span class="opt-text">{{ opt.content }}</span>
                    <span v-if="opt.isCorrect" class="opt-correct-tag">Đáp án đúng</span>
                    <span v-if="isOptionSelected(q, opt.id)" class="opt-chosen-tag">Thí sinh đã chọn</span>
                  </div>

                  <!-- MCQ Teacher Override Form (S8) -->
                  <div v-if="canGradeAttempt" class="mcq-scoring-form" style="margin-top: 12px; padding: 12px; background: #f8fafc; border: 1px dashed #cbd5e1; border-radius: 8px;">
                    <div style="font-weight: 600; font-size: 13px; color: #475569; margin-bottom: 8px;">
                      🛠️ Điều chỉnh kết quả câu trắc nghiệm này:
                    </div>
                    <div style="display: flex; gap: 12px; align-items: flex-end; flex-wrap: wrap;">
                      <div style="width: 160px;">
                        <label style="font-size: 12px; color: #64748b; display: block; margin-bottom: 4px;">Điểm (tối đa {{ q.scaledMaxScore }}đ):</label>
                        <el-input-number
                          v-model="mcqScores[q.questionId]"
                          :min="0"
                          :max="Number(q.scaledMaxScore ?? 0)"
                          :step="0.25"
                          :precision="2"
                          size="default"
                          style="width: 100%;"
                        />
                      </div>
                      <div style="display: flex; gap: 6px;">
                        <el-button size="default" :type="mcqScores[q.questionId] === 0 ? 'danger' : 'default'" plain @click="mcqScores[q.questionId] = 0">
                          0đ (Sai)
                        </el-button>
                        <el-button size="default" :type="mcqScores[q.questionId] === q.scaledMaxScore ? 'success' : 'default'" plain @click="mcqScores[q.questionId] = q.scaledMaxScore">
                          {{ q.scaledMaxScore }}đ (Đúng)
                        </el-button>
                      </div>
                      <div style="flex: 1; min-width: 200px;">
                        <label style="font-size: 12px; color: #64748b; display: block; margin-bottom: 4px;">Lý do điều chỉnh (Bắt buộc):</label>
                        <el-input
                          v-model="mcqComments[q.questionId]"
                          placeholder="Nhập lý do sửa điểm trắc nghiệm..."
                          size="default"
                        />
                      </div>
                      <el-button
                        type="warning"
                        size="default"
                        :loading="savingMcq[q.questionId]"
                        @click="saveMcqGrade(q)"
                      >
                        Lưu điều chỉnh
                      </el-button>
                    </div>
                  </div>
                </div>

                <!-- Essay Grading Interface -->
                <div v-else class="essay-grading-box">
                  <!-- Candidate Essay Answer -->
                  <div class="essay-answer-section">
                    <div class="sec-label">Bài làm của thí sinh:</div>
                    <div class="essay-text-content">
                      {{ q.essayText || '(Thí sinh không nhập câu trả lời cho câu hỏi này)' }}
                    </div>
                  </div>

                  <!-- Reference Answer -->
                  <div v-if="q.referenceAnswer" class="essay-reference-section">
                    <el-collapse>
                      <el-collapse-item title="Gợi ý chấm & Đáp án tham chiếu của giảng viên" name="1">
                        <div class="ref-answer-text">{{ q.referenceAnswer }}</div>
                      </el-collapse-item>
                    </el-collapse>
                  </div>

                  <!-- Grading Input Form -->
                  <div class="essay-scoring-form">
                    <div class="scoring-row">
                      <div class="score-input-col">
                        <label class="input-label">Điểm chấm (0 - {{ q.scaledMaxScore }}đ):</label>
                        <el-input-number
                          v-model="essayScores[q.questionId]"
                          :min="0"
                          :max="Number(q.scaledMaxScore ?? 0)"
                          :step="0.25"
                          :precision="2"
                          size="default"
                          :disabled="!canGradeAttempt"
                        />
                        <!-- BA-T4 / NEW-022: Mốc điểm nhanh -->
                        <div v-if="canGradeAttempt" style="display: flex; flex-wrap: wrap; gap: 4px; margin-top: 6px;">
                          <el-button size="small" plain @click="setQuickEssayScore(q, 0)">0đ</el-button>
                          <el-button size="small" plain @click="setQuickEssayScore(q, 0.25)">25%</el-button>
                          <el-button size="small" plain @click="setQuickEssayScore(q, 0.5)">50%</el-button>
                          <el-button size="small" plain @click="setQuickEssayScore(q, 0.75)">75%</el-button>
                          <el-button size="small" type="success" plain @click="setQuickEssayScore(q, 1)">
                            100% ({{ q.scaledMaxScore }}đ)
                          </el-button>
                        </div>
                      </div>

                      <div class="comment-input-col">
                        <label class="input-label">Nhận xét của giảng viên:</label>
                        <el-input
                          v-model="essayComments[q.questionId]"
                          type="textarea"
                          :rows="2"
                          placeholder="Nhập nhận xét / lý do trừ điểm..."
                          :disabled="!canGradeAttempt"
                        />
                      </div>

                      <div class="action-col" style="display: flex; flex-direction: column; gap: 6px;">
                        <el-button
                          type="primary"
                          :disabled="!canGradeAttempt"
                          :loading="savingEssay[q.questionId]"
                          @click="saveEssayGrade(q, false)"
                        >
                          Lưu điểm câu này
                        </el-button>
                        <el-button
                          v-if="hasNextCandidate"
                          type="success"
                          plain
                          size="small"
                          :disabled="!canGradeAttempt"
                          :loading="savingEssay[q.questionId]"
                          @click="saveEssayGrade(q, true)"
                        >
                          Lưu &amp; Chuyển SV tiếp →
                        </el-button>
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </div>

            <!-- Bottom Total Score Summary Card (Placed below the last graded question) -->
            <div class="attempt-summary-card">
              <div class="summary-card-left">
                <div class="summary-card-title">
                  Tổng kết điểm bài làm — {{ selectedAttempt.fullName }} ({{ selectedAttempt.studentCode }})
                </div>
                <div class="score-pill-group">
                  <div class="score-pill">
                    <span class="pill-label">Trắc nghiệm</span>
                    <span class="pill-val">{{ selectedAttempt.mcqScore != null ? selectedAttempt.mcqScore : '—' }}</span>
                  </div>
                  <div class="score-pill">
                    <span class="pill-label">Tự luận</span>
                    <span class="pill-val">{{ selectedAttempt.essayScore != null ? selectedAttempt.essayScore : '—' }}</span>
                  </div>
                  <div class="score-pill total">
                    <span class="pill-label">Tổng điểm</span>
                    <span class="pill-val highlight">
                      {{ selectedAttempt.totalScore != null ? selectedAttempt.totalScore : '—' }}
                    </span>
                    <span class="pill-max">/ {{ selectedAttempt.maxScore }}</span>
                  </div>
                </div>
              </div>

              <div class="summary-card-actions">
                <el-button
                  v-if="overview?.status !== 'FINALIZED'"
                  type="primary"
                  size="default"
                  plain
                  :disabled="!canGradeAttempt"
                  @click="openOverrideDialog"
                >
                  <el-icon><Edit /></el-icon>
                  <span>Sửa điểm tổng</span>
                </el-button>
                <el-tag v-else type="success" size="large" effect="light">
                  <el-icon><Lock /></el-icon>
                  <span style="margin-left: 4px;">{{ overview?.resultsReleased ? 'Đã hoàn thành' : 'Đã khoá điểm' }}</span>
                </el-tag>
              </div>
            </div>
          </div>

          <div v-else class="empty-state-wrapper">
            <el-empty description="Chọn một thí sinh từ danh sách bên trái để tiến hành chấm điểm" />
          </div>
        </div>
      </div>
    </div>

    <!-- Override Total Score Dialog -->
    <el-dialog
      v-model="overrideDialogVisible"
      title="Sửa điểm tổng bài thi"
      width="480px"
      append-to-body
    >
      <el-form label-position="top">
        <el-form-item label="Thí sinh">
          <el-input :value="`${selectedAttempt?.studentCode} - ${selectedAttempt?.fullName}`" disabled />
        </el-form-item>

        <el-form-item label="Điểm tổng mới" required>
          <el-input-number
            v-model="overrideScoreVal"
            :min="0"
            :max="Number(overview?.maxScore ?? 10)"
            :step="0.25"
            :precision="2"
            size="large"
            style="width: 100%"
          />
        </el-form-item>

        <el-form-item label="Lý do sửa điểm (Bắt buộc lưu audit log)" required>
          <el-input
            v-model="overrideReasonVal"
            type="textarea"
            :rows="3"
            placeholder="Ví dụ: Cộng điểm phát biểu bài học / Điều chỉnh theo đơn phúc khảo..."
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="overrideDialogVisible = false">Huỷ bỏ</el-button>
        <el-button type="primary" :loading="savingOverride" @click="submitOverrideScore">
          Cập nhật điểm
        </el-button>
      </template>
    </el-dialog>

    <!-- Unlock Exam Dialog -->
    <el-dialog
      v-model="unlockDialogVisible"
      title="Mở khoá điểm bài thi"
      width="480px"
      append-to-body
    >
      <p class="unlock-desc">
        Khi mở khoá, bài thi sẽ quay lại trạng thái <strong>ĐANG CHẤM (GRADING)</strong> để giảng viên có thể sửa điểm.
      </p>

      <el-form label-position="top">
        <el-form-item label="Lý do mở khoá (Bắt buộc)" required>
          <el-input
            v-model="unlockReasonVal"
            type="textarea"
            :rows="3"
            placeholder="Nhập lý do mở khoá..."
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="unlockDialogVisible = false">Huỷ bỏ</el-button>
        <el-button type="warning" :loading="unlocking" @click="submitUnlock">
          Mở khoá bài thi
        </el-button>
      </template>
    </el-dialog>

    <!-- B7 / R12.2 & R12.3: Ngăn kéo Lịch sử rà soát Thiết bị & Khuôn mặt của Đề thi trước khi Chốt điểm -->
    <el-drawer
      v-model="reviewDrawerVisible"
      :title="`Lịch sử rà soát Thiết bị & Khuôn mặt — ${overview?.examTitle || 'Đề thi'}`"
      size="720px"
      append-to-body
    >
      <p style="margin: 0 0 12px; font-size: 13px; color: #64748b;">
        Giảng viên xem đối chiếu thiết bị dùng, cảnh báo đổi máy so với lần đầu và kết quả quét khuôn mặt (lúc vào thi + các lần quét lại ngẫu nhiên trong giờ thi) trước khi bấm <strong>Chốt điểm bài thi</strong>. Dữ liệu này không xuất ra file và không chứa hình ảnh.
      </p>
      <el-table :data="examReviewHistory?.attempts || []" v-loading="loadingReviewHistory" stripe border size="small">
        <el-table-column prop="studentCode" label="MSSV" width="115" />
        <el-table-column prop="fullName" label="Họ và tên" min-width="150" />
        <el-table-column label="Thiết bị dùng" width="165">
          <template #default="{ row }">
            <div>{{ row.deviceClass || 'Không rõ' }}</div>
            <el-tag v-if="row.deviceChanged" type="warning" size="small" effect="plain">
              Thiết bị đã thay đổi so với lần đầu
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="Quét mặt lúc vào thi" width="130" align="center">
          <template #default="{ row }">
            <el-tag :type="faceBadgeType(row.faceStatus)" size="small">
              {{ formatFaceLabel(row.faceStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="Quét lại trong giờ thi (EXAM_RECHECK)" min-width="180">
          <template #default="{ row }">
            <span v-if="!row.rechecks || row.rechecks.length === 0" style="color: #94a3b8; font-size: 12px;">
              Không có lượt quét lại
            </span>
            <div v-else style="display: flex; flex-direction: column; gap: 3px;">
              <div v-for="(rc, idx) in row.rechecks" :key="rc.checkId" style="font-size: 12px;">
                Lần #{{ idx + 1 }}:
                <el-tag :type="faceBadgeType(rc.status)" size="small">
                  {{ formatFaceLabel(rc.status) }}
                </el-tag>
              </div>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, reactive, onMounted } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import {
  ArrowLeft,
  Monitor,
  Check,
  Download,
  Lock,
  Unlock,
  ArrowDown,
  UserFilled,
  EditPen,
  DocumentChecked,
  Clock,
  Edit,
} from '@element-plus/icons-vue';
import PageHeader from '@/components/ui/PageHeader.vue';
import StatCard from '@/components/ui/StatCard.vue';
import {
  getGradingOverview,
  getAttemptDetail,
  gradeAnswer,
  overrideScore,
  finalizeExam,
  unlockExam,
  releaseResults,
  regradeMcq,
  exportExamReport,
  exportAttemptDetailReport,
  type ExamGradingOverviewDto,
  type ExamGradingCandidateDto,
  type AttemptGradingDetailDto,
  type AttemptGradingQuestionDto,
} from '@/api/grading';
import { faceManagementApi, type ExamReviewHistoryDto } from '@/api/face';
import { endExam } from '@/api/attempt';
import dayjs from 'dayjs';

const route = useRoute();
const examId = Number(route.params.id);

const overview = ref<ExamGradingOverviewDto | null>(null);
const selectedAttempt = ref<AttemptGradingDetailDto | null>(null);

const loadingOverview = ref(false);
const loadingDetail = ref(false);
const togglingRelease = ref(false);
const finalizing = ref(false);
const unlocking = ref(false);
const exporting = ref(false);

const candidateSearch = ref('');
const filterStatus = ref<'ALL' | 'PENDING' | 'GRADED'>('ALL');

// Essay editing state
const essayScores = reactive<Record<number, number>>({});
const essayComments = reactive<Record<number, string>>({});
const savingEssay = reactive<Record<number, boolean>>({});

// MCQ editing state (S8)
const mcqScores = reactive<Record<number, number>>({});
const mcqComments = reactive<Record<number, string>>({});
const savingMcq = reactive<Record<number, boolean>>({});
const regradingMcq = ref(false);

// Override score state
const overrideDialogVisible = ref(false);
const overrideScoreVal = ref(0);
const overrideReasonVal = ref('');
const savingOverride = ref(false);

// Unlock exam state
const unlockDialogVisible = ref(false);
const unlockReasonVal = ref('');

// B7 / R12 Exam Review History drawer state
const reviewDrawerVisible = ref(false);
const loadingReviewHistory = ref(false);
const examReviewHistory = ref<ExamReviewHistoryDto | null>(null);

function getErrorMessage(err: any, fallback: string): string {
  return err?.response?.data?.message || err?.message || fallback;
}

const canGradeAttempt = computed(
  () => overview.value?.status !== 'FINALIZED' && selectedAttempt.value?.status === 'SUBMITTED'
);

const canFinalizeExam = computed(
  () =>
    overview.value?.status === 'ENDED' ||
    overview.value?.status === 'GRADING' ||
    overview.value?.status === 'RUNNING'
);

const canToggleRelease = computed(
  () => overview.value?.status === 'FINALIZED' || Boolean(overview.value?.resultsReleased)
);

const examStatusDisplay = computed(() => {
  const st = overview.value?.status;
  const released = Boolean(overview.value?.resultsReleased);
  if (st === 'RUNNING') {
    return {
      label: 'ĐANG THI',
      subLabel: 'Cần bấm Kết thúc thi trước khi chấm & chốt',
      iconBg: 'var(--c-warning)',
    };
  }
  if (st === 'ENDED') {
    return {
      label: 'CHỜ CHẤM',
      subLabel: 'Đã kết thúc thi, chờ chấm & chốt điểm',
      iconBg: 'var(--c-cyan)',
    };
  }
  if (st === 'GRADING') {
    return {
      label: 'ĐANG CHẤM',
      subLabel: 'Chưa chốt điểm chính thức',
      iconBg: 'var(--c-cyan)',
    };
  }
  if (st === 'FINALIZED') {
    return released
      ? {
          label: 'ĐÃ HOÀN THÀNH',
          subLabel: 'Đã khoá điểm & công bố kết quả',
          iconBg: 'var(--c-success)',
        }
      : {
          label: 'ĐÃ CHỐT ĐIỂM',
          subLabel: 'Đã khoá điểm — bấm Công bố kết quả để hoàn thành',
          iconBg: 'var(--c-success)',
        };
  }
  return {
    label: st || 'CHƯA BẮT ĐẦU',
    subLabel: 'Bài thi chưa diễn ra',
    iconBg: 'var(--c-info)',
  };
});

function getCandidateTagType(c: { status: string; gradingStatus: string }): 'success' | 'primary' | 'warning' | 'info' {
  if (c.status !== 'SUBMITTED') return 'info';
  if (c.gradingStatus === 'FINAL') return 'success';
  if (c.gradingStatus === 'GRADED') return 'primary';
  return 'warning';
}

function getCandidateTagLabel(c: { status: string; gradingStatus: string }): string {
  if (c.status !== 'SUBMITTED') return 'Chưa nộp';
  if (c.gradingStatus === 'FINAL') {
    return overview.value?.resultsReleased ? 'Đã hoàn thành' : 'Đã chốt';
  }
  if (c.gradingStatus === 'GRADED') return 'Đã chấm';
  return 'Chờ chấm';
}

function syncAttemptInputs(attempt: AttemptGradingDetailDto) {
  attempt.questions.forEach((q) => {
    if (q.kind === 'ESSAY') {
      essayScores[q.questionId] = q.score != null ? Number(q.score) : 0;
      essayComments[q.questionId] = q.teacherComment || '';
    } else {
      mcqScores[q.questionId] = q.score != null ? Number(q.score) : 0;
      mcqComments[q.questionId] = q.teacherComment || '';
    }
  });
}

async function openReviewHistoryDrawer() {
  reviewDrawerVisible.value = true;
  loadingReviewHistory.value = true;
  try {
    const res = await faceManagementApi.getExamReviewHistory(examId);
    examReviewHistory.value = res.data;
  } catch (err: any) {
    ElMessage.error(getErrorMessage(err, 'Không thể tải lịch sử rà soát đề thi'));
  } finally {
    loadingReviewHistory.value = false;
  }
}

function formatFaceLabel(st?: string) {
  if (!st || st === 'NONE') return 'Chưa quét';
  switch (st.toUpperCase()) {
    case 'VERIFIED':
    case 'OK':
      return 'Khớp';
    case 'ENROLLED':
      return 'ĐK mới';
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

function faceBadgeType(st?: string): 'success' | 'warning' | 'danger' | 'info' {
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

const filteredCandidates = computed(() => {
  if (!overview.value?.candidates) return [];
  let list = overview.value.candidates;

  if (filterStatus.value === 'PENDING') {
    list = list.filter((c) => c.gradingStatus === 'PENDING');
  } else if (filterStatus.value === 'GRADED') {
    list = list.filter((c) => c.gradingStatus === 'GRADED' || c.gradingStatus === 'FINAL');
  }

  if (candidateSearch.value.trim()) {
    const q = candidateSearch.value.trim().toLowerCase();
    list = list.filter(
      (c) => c.studentCode.toLowerCase().includes(q) || c.fullName.toLowerCase().includes(q)
    );
  }

  return list;
});

async function loadOverview() {
  loadingOverview.value = true;
  try {
    overview.value = await getGradingOverview(examId);
    if (!selectedAttempt.value && overview.value.candidates.length > 0) {
      const firstSubmitted =
        overview.value.candidates.find((c) => c.status === 'SUBMITTED') ||
        overview.value.candidates[0];
      selectCandidate(firstSubmitted);
    }
  } catch (err: any) {
    ElMessage.error(getErrorMessage(err, 'Không thể tải thông tin bài thi'));
  } finally {
    loadingOverview.value = false;
  }
}

async function selectCandidate(c: ExamGradingCandidateDto) {
  loadingDetail.value = true;
  try {
    selectedAttempt.value = await getAttemptDetail(examId, c.attemptId);
    syncAttemptInputs(selectedAttempt.value);
  } catch (err: any) {
    ElMessage.error(getErrorMessage(err, 'Không thể tải chi tiết bài làm'));
  } finally {
    loadingDetail.value = false;
  }
}

function isOptionSelected(q: AttemptGradingQuestionDto, optId: number): boolean {
  if (!q.selectedOptionIds) return false;
  const ids = q.selectedOptionIds.split(',').map((s) => s.trim());
  return ids.includes(String(optId));
}

const currentCandidateIndex = computed(() => {
  if (!selectedAttempt.value) return -1;
  return filteredCandidates.value.findIndex((c) => c.attemptId === selectedAttempt.value?.attemptId);
});

const hasPrevCandidate = computed(() => currentCandidateIndex.value > 0);
const hasNextCandidate = computed(
  () => currentCandidateIndex.value >= 0 && currentCandidateIndex.value < filteredCandidates.value.length - 1
);

function selectAdjacentCandidate(offset: number) {
  const nextIdx = currentCandidateIndex.value + offset;
  if (nextIdx >= 0 && nextIdx < filteredCandidates.value.length) {
    selectCandidate(filteredCandidates.value[nextIdx]);
  }
}

function setQuickEssayScore(q: AttemptGradingQuestionDto, ratio: number) {
  const max = Number(q.scaledMaxScore || 0);
  const val = Math.round(max * ratio * 4) / 4; // làm tròn bậc 0.25đ
  essayScores[q.questionId] = Math.min(max, Math.max(0, Number(val.toFixed(2))));
}

async function saveEssayGrade(q: AttemptGradingQuestionDto, advanceToNext = false) {
  if (!selectedAttempt.value) return;
  const attemptId = selectedAttempt.value.attemptId;
  const score = Number(essayScores[q.questionId] ?? 0);
  const comment = essayComments[q.questionId] || '';
  const nextCandidate =
    advanceToNext && hasNextCandidate.value
      ? filteredCandidates.value[currentCandidateIndex.value + 1]
      : null;

  savingEssay[q.questionId] = true;
  try {
    const updated = await gradeAnswer(examId, attemptId, q.questionId, score, comment);
    selectedAttempt.value = updated;
    syncAttemptInputs(updated);
    ElMessage.success(`Đã lưu điểm cho Câu ${q.orderNo}`);
    await loadOverview();
    if (nextCandidate) {
      const refreshedNext =
        overview.value?.candidates.find((c) => c.attemptId === nextCandidate.attemptId) || nextCandidate;
      await selectCandidate(refreshedNext);
    }
  } catch (err: any) {
    ElMessage.error(getErrorMessage(err, 'Lỗi khi lưu điểm'));
  } finally {
    savingEssay[q.questionId] = false;
  }
}

async function saveMcqGrade(q: AttemptGradingQuestionDto) {
  if (!selectedAttempt.value) return;
  const attemptId = selectedAttempt.value.attemptId;
  const score = Number(mcqScores[q.questionId] != null ? mcqScores[q.questionId] : (q.score || 0));
  const comment = (mcqComments[q.questionId] || '').trim();

  if (!comment) {
    ElMessage.warning('Bắt buộc nhập lý do khi điều chỉnh điểm trắc nghiệm (theo quy chế S8)!');
    return;
  }

  savingMcq[q.questionId] = true;
  try {
    const updated = await gradeAnswer(examId, attemptId, q.questionId, score, comment);
    selectedAttempt.value = updated;
    syncAttemptInputs(updated);
    ElMessage.success(`Đã cập nhật điểm câu #${q.orderNo}: ${score}đ`);
    await loadOverview();
  } catch (err: any) {
    ElMessage.error(getErrorMessage(err, 'Không thể lưu điểm câu hỏi'));
  } finally {
    savingMcq[q.questionId] = false;
  }
}

async function handleRegradeMcq() {
  try {
    await ElMessageBox.confirm(
      'Hệ thống sẽ đối chiếu lại toàn bộ câu trả lời trắc nghiệm của sinh viên với đáp án đúng và tính lại điểm tự động cho các bài thi đã nộp. Tiếp tục?',
      'Xác nhận chấm lại trắc nghiệm tự động',
      { type: 'warning', confirmButtonText: 'Chấm lại ngay', cancelButtonText: 'Huỷ' }
    );
  } catch {
    return;
  }

  regradingMcq.value = true;
  try {
    const res = await regradeMcq(examId);
    ElMessage.success(res.message || 'Đã chấm lại tự động thành công');
    await loadOverview();
    if (selectedAttempt.value) {
      selectedAttempt.value = await getAttemptDetail(examId, selectedAttempt.value.attemptId);
      syncAttemptInputs(selectedAttempt.value);
    }
  } catch (err: any) {
    ElMessage.error(getErrorMessage(err, 'Lỗi khi chấm lại trắc nghiệm'));
  } finally {
    regradingMcq.value = false;
  }
}

function openOverrideDialog() {
  if (!selectedAttempt.value) return;
  overrideScoreVal.value = Number(selectedAttempt.value.totalScore ?? 0);
  overrideReasonVal.value = '';
  overrideDialogVisible.value = true;
}

async function submitOverrideScore() {
  if (!selectedAttempt.value) return;
  if (overrideScoreVal.value == null || Number.isNaN(Number(overrideScoreVal.value))) {
    ElMessage.warning('Vui lòng nhập điểm tổng hợp lệ');
    return;
  }
  if (!overrideReasonVal.value.trim()) {
    ElMessage.warning('Vui lòng nhập lý do sửa điểm');
    return;
  }

  savingOverride.value = true;
  try {
    const updated = await overrideScore(
      examId,
      selectedAttempt.value.attemptId,
      Number(overrideScoreVal.value),
      overrideReasonVal.value.trim()
    );
    selectedAttempt.value = updated;
    syncAttemptInputs(updated);
    overrideDialogVisible.value = false;
    ElMessage.success('Đã cập nhật điểm tổng thành công!');
    await loadOverview();
  } catch (err: any) {
    ElMessage.error(getErrorMessage(err, 'Lỗi khi cập nhật điểm'));
  } finally {
    savingOverride.value = false;
  }
}

async function handleFinalize() {
  if (!overview.value) return;

  if (overview.value.pendingCount > 0) {
    ElMessageBox.alert(
      `Hiện vẫn còn ${overview.value.pendingCount} thí sinh chưa được chấm điểm đầy đủ. Bạn cần chấm xong tất cả các câu tự luận trước khi chốt điểm.`,
      'Không thể chốt điểm',
      { type: 'warning' }
    );
    return;
  }

  const isRunning = overview.value.status === 'RUNNING';
  const confirmMsg = isRunning
    ? 'Bài thi đang ở trạng thái diễn ra. Chốt điểm sẽ kết thúc bài thi và khoá bảng điểm chính thức. Bạn có chắc chắn muốn chốt điểm không?'
    : 'Sau khi chốt điểm, bảng điểm sẽ được khoá chính thức. Bạn có chắc chắn muốn chốt điểm bài thi này không?';

  try {
    await ElMessageBox.confirm(
      confirmMsg,
      isRunning ? 'Xác nhận kết thúc & chốt điểm' : 'Xác nhận chốt điểm',
      { confirmButtonText: 'Chốt điểm', cancelButtonText: 'Huỷ', type: 'warning' }
    );

    finalizing.value = true;
    if (isRunning) {
      try {
        await endExam(examId);
      } catch (ignored) {
        // Backend finalizeExam also auto-ends exam if all students already submitted
      }
    }
    await finalizeExam(examId);
    ElMessage.success('Đã chốt điểm bài thi thành công!');
    await loadOverview();
    if (selectedAttempt.value) {
      const match = overview.value?.candidates.find((c) => c.attemptId === selectedAttempt.value?.attemptId);
      if (match) await selectCandidate(match);
    }
  } catch (err: any) {
    if (err !== 'cancel') {
      ElMessage.error(getErrorMessage(err, 'Lỗi khi chốt điểm bài thi'));
    }
  } finally {
    finalizing.value = false;
  }
}

function openUnlockDialog() {
  unlockReasonVal.value = '';
  unlockDialogVisible.value = true;
}

async function submitUnlock() {
  if (!unlockReasonVal.value.trim()) {
    ElMessage.warning('Vui lòng nhập lý do mở khoá');
    return;
  }

  unlocking.value = true;
  try {
    await unlockExam(examId, unlockReasonVal.value.trim());
    unlockDialogVisible.value = false;
    ElMessage.success('Đã mở khoá điểm bài thi và tự động thu hồi công bố kết quả!');
    await loadOverview();
    if (selectedAttempt.value) {
      const match = overview.value?.candidates.find((c) => c.attemptId === selectedAttempt.value?.attemptId);
      if (match) await selectCandidate(match);
    }
  } catch (err: any) {
    ElMessage.error(getErrorMessage(err, 'Lỗi khi mở khoá'));
  } finally {
    unlocking.value = false;
  }
}

async function handleToggleRelease() {
  togglingRelease.value = true;
  try {
    const res = await releaseResults(examId);
    if (overview.value) {
      overview.value.resultsReleased = res.resultsReleased;
    }
    ElMessage.success(
      overview.value?.resultsReleased
        ? 'Đã công bố kết quả cho thí sinh!'
        : 'Đã ẩn công bố kết quả'
    );
  } catch (err: any) {
    ElMessage.error(getErrorMessage(err, 'Lỗi khi cập nhật công bố'));
  } finally {
    togglingRelease.value = false;
  }
}

async function handleExport(cmd: string) {
  exporting.value = true;
  try {
    if (cmd.startsWith('r3-')) {
      const format = cmd.replace('r3-', '') as 'xlsx' | 'docx' | 'pdf';
      const blob = await exportExamReport(examId, format);
      downloadFile(blob, `KetQuaThi_${examId}.${format}`);
      ElMessage.success('Xuất bảng kết quả bài thi thành công!');
    } else if (cmd.startsWith('r4-') && selectedAttempt.value) {
      const format = cmd.replace('r4-', '') as 'xlsx' | 'docx' | 'pdf';
      const blob = await exportAttemptDetailReport(examId, selectedAttempt.value.attemptId, format);
      downloadFile(blob, `PhucKhao_${selectedAttempt.value.studentCode}.${format}`);
      ElMessage.success('Xuất phiếu bài làm chi tiết thành công!');
    }
  } catch (err: any) {
    ElMessage.error('Lỗi khi xuất file báo cáo: ' + getErrorMessage(err, ''));
  } finally {
    exporting.value = false;
  }
}

function downloadFile(blob: Blob, defaultName: string) {
  const url = window.URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = defaultName;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  window.URL.revokeObjectURL(url);
}

function formatDateTime(dt?: string) {
  return dt ? dayjs(dt).format('HH:mm:ss DD/MM/YYYY') : '—';
}

function formatTime(dt?: string) {
  return dt ? dayjs(dt).format('HH:mm') : '—';
}

onMounted(() => {
  loadOverview();
});
</script>

<style scoped lang="scss">
.exam-grading-page {
  padding-bottom: 40px;
}

.grading-container {
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 20px;
  max-width: var(--content-max);
}

.stat-cards-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(190px, 1fr));
  gap: 16px;
}

.master-detail-wrapper {
  display: flex;
  gap: 20px;
  height: calc(100vh - 280px);
  min-height: 560px;
  min-width: 0;

  @media (max-width: 960px) {
    flex-direction: column;
    height: auto;
  }
}

.candidates-panel {
  width: 340px;
  max-width: 100%;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  display: flex;
  flex-direction: column;
  flex-shrink: 0;

  @media (max-width: 960px) {
    width: 100%;
    max-height: 360px;
  }

  .panel-header {
    padding: 16px;
    border-bottom: 1px solid var(--c-border);
    display: flex;
    flex-direction: column;
    gap: 12px;
  }

  .status-filter-group {
    width: 100%;
    display: flex;
    :deep(.el-radio-button) {
      flex: 1;
      .el-radio-button__inner {
        width: 100%;
        padding: 6px 4px;
        font-size: 12px;
      }
    }
  }

  .candidates-list {
    flex: 1;
    overflow-y: auto;
    padding: 12px;
    display: flex;
    flex-direction: column;
    gap: 8px;
  }
}

.candidate-card {
  padding: 12px 14px;
  background: var(--c-bg);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: all 0.2s ease;

  &:hover {
    border-color: var(--c-primary);
    transform: translateY(-1px);
  }

  &.active {
    background: rgba(30, 200, 200, 0.08);
    border-color: var(--c-primary);
    box-shadow: 0 0 0 1px var(--c-primary);
  }

  .candidate-header {
    display: flex;
    justify-content: space-between;
    align-items: center;
    margin-bottom: 6px;

    .cand-name {
      font-weight: 600;
      font-size: 14px;
      color: var(--c-text-primary);
    }
  }

  .candidate-meta {
    display: flex;
    justify-content: space-between;
    font-size: 13px;
    color: var(--c-text-secondary);
    margin-bottom: 6px;

    .cand-score {
      font-weight: 700;
      color: var(--c-primary);

      &.pending {
        color: var(--c-warning);
        font-weight: 500;
      }
    }
  }

  .candidate-sub-meta {
    display: flex;
    flex-wrap: wrap;
    gap: 6px 8px;
    align-items: center;
    font-size: 11px;
    color: var(--c-text-muted);

    .essay-progress {
      background: rgba(245, 158, 11, 0.12);
      color: #b45309;
      padding: 1px 6px;
      border-radius: 4px;
      font-weight: 500;
    }

    .violation-badge {
      background: rgba(239, 68, 68, 0.12);
      color: #b91c1c;
      padding: 1px 6px;
      border-radius: 4px;
      font-weight: 500;
    }

    .submit-time {
      margin-left: auto;
    }
  }
}

.detail-panel {
  flex: 1;
  min-width: 0;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  overflow-y: auto;
  display: flex;
  flex-direction: column;
}

.attempt-grading-container {
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 18px;
  min-width: 0;
  box-sizing: border-box;
}

.candidate-nav-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  padding: 12px 16px;
  background: var(--c-bg);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);

  .candidate-nav-info {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 10px;

    .nav-index-badge {
      font-size: 13px;
      font-weight: 600;
      color: var(--c-text-secondary);
    }
  }

  .candidate-nav-actions {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 8px;
  }
}

.student-grading-header {
  padding: 18px 20px;
  background: var(--c-bg);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  min-width: 0;

  .student-info-left {
    flex: 1;
    min-width: 0;

    .st-name {
      margin: 0 0 8px 0;
      font-size: 18px;
      color: var(--c-text-primary);
      word-break: break-word;
    }

    .st-tags {
      display: flex;
      flex-wrap: wrap;
      gap: 8px 16px;
      font-size: 13px;
      color: var(--c-text-secondary);
      align-items: center;
    }
  }
}

.attempt-summary-card {
  padding: 18px 20px;
  background: var(--c-bg);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  min-width: 0;
  box-sizing: border-box;

  .summary-card-left {
    display: flex;
    flex-direction: column;
    gap: 10px;
    min-width: 0;
    max-width: 100%;

    .summary-card-title {
      font-size: 14px;
      font-weight: 600;
      color: var(--c-text-primary);
      word-break: break-word;
    }
  }

  .score-pill-group {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 12px 16px;
    background: var(--c-surface);
    padding: 10px 16px;
    border-radius: var(--r-md);
    border: 1px solid var(--c-border);
    max-width: 100%;
    box-sizing: border-box;

    .score-pill {
      display: flex;
      flex-direction: column;
      align-items: center;
      min-width: 72px;

      .pill-label {
        font-size: 11px;
        text-transform: uppercase;
        color: var(--c-text-muted);
      }

      .pill-val {
        font-size: 15px;
        font-weight: 600;
        color: var(--c-text-primary);

        &.highlight {
          color: var(--c-primary);
          font-size: 20px;
          font-weight: 700;
        }
      }

      &.total {
        flex-direction: row;
        gap: 6px;
        align-items: baseline;
        padding-left: 14px;
        border-left: 1px solid var(--c-border);
        .pill-label { margin-right: 4px; }
        .pill-max { font-size: 13px; color: var(--c-text-muted); }
      }
    }
  }

  .summary-card-actions {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 8px;
  }
}

.questions-grading-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.question-grade-item {
  padding: 18px;
  background: var(--c-bg);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  display: flex;
  flex-direction: column;
  gap: 12px;

  &.kind-essay {
    border-left: 4px solid var(--c-warning);
  }

  .q-grade-header {
    display: flex;
    flex-wrap: wrap;
    justify-content: space-between;
    align-items: center;
    gap: 8px;

    .q-title-left {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 10px;

      .q-badge {
        font-weight: 700;
        font-size: 14px;
        color: var(--c-text-primary);
      }

      .q-max-score {
        font-size: 12px;
        color: var(--c-text-muted);
      }
    }

    .q-score-right {
      .mcq-score-display {
        font-size: 14px;
        .score-label { color: var(--c-text-muted); margin-right: 6px; }
        .score-positive { color: var(--c-success); }
      }
    }
  }

  .q-content-text {
    font-size: 14px;
    line-height: 1.6;
    color: var(--c-text-primary);
    white-space: pre-wrap;
  }
}

.mcq-options-container {
  display: flex;
  flex-direction: column;
  gap: 8px;

  .mcq-opt-item {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 8px 12px;
    background: var(--c-surface);
    border: 1px solid var(--c-border);
    border-radius: var(--r-sm);
    font-size: 13px;

    .opt-checkbox {
      width: 20px;
      height: 20px;
      border-radius: 4px;
      border: 1px solid var(--c-border);
      display: flex;
      align-items: center;
      justify-content: center;
      font-size: 12px;
      font-weight: bold;
    }

    &.correct {
      border-color: rgba(34, 197, 94, 0.4);
      background: rgba(34, 197, 94, 0.06);
      .opt-checkbox {
        background: #22c55e;
        color: white;
        border-color: #22c55e;
      }
    }

    &.wrong {
      border-color: rgba(239, 68, 68, 0.4);
      background: rgba(239, 68, 68, 0.06);
      .opt-checkbox {
        background: #ef4444;
        color: white;
        border-color: #ef4444;
      }
    }

    .opt-correct-tag {
      margin-left: auto;
      font-size: 11px;
      color: #16a34a;
      font-weight: 600;
    }

    .opt-chosen-tag {
      font-size: 11px;
      color: var(--c-primary);
      font-weight: 500;
      margin-left: 8px;
    }
  }
}

.essay-grading-box {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin-top: 6px;

  .essay-answer-section {
    background: var(--c-surface);
    border: 1px solid var(--c-border);
    border-radius: var(--r-sm);
    padding: 14px;

    .sec-label {
      font-size: 12px;
      font-weight: 600;
      color: var(--c-text-muted);
      margin-bottom: 8px;
      text-transform: uppercase;
    }

    .essay-text-content {
      font-size: 14px;
      line-height: 1.7;
      color: var(--c-text-primary);
      white-space: pre-wrap;
    }
  }

  .essay-reference-section {
    :deep(.el-collapse) {
      border: none;
      .el-collapse-item__header {
        background: rgba(30, 200, 200, 0.06);
        border: 1px solid var(--c-border);
        border-radius: var(--r-sm);
        padding: 0 14px;
        font-weight: 500;
        font-size: 13px;
        color: var(--c-primary);
      }
      .el-collapse-item__content {
        padding: 12px 14px;
        background: var(--c-surface);
        border: 1px solid var(--c-border);
        border-top: none;
        border-radius: 0 0 var(--r-sm) var(--r-sm);
        font-size: 13px;
        line-height: 1.6;
        color: var(--c-text-secondary);
      }
    }
  }

  .essay-scoring-form {
    background: var(--c-surface);
    border: 1px solid var(--c-border);
    border-radius: var(--r-sm);
    padding: 14px;

    .scoring-row {
      display: flex;
      flex-wrap: wrap;
      gap: 16px;
      align-items: flex-end;

      .score-input-col {
        width: 170px;
        display: flex;
        flex-direction: column;
        gap: 6px;
      }

      .comment-input-col {
        flex: 1;
        min-width: 220px;
        display: flex;
        flex-direction: column;
        gap: 6px;
      }

      .action-col {
        padding-bottom: 2px;
      }

      .input-label {
        font-size: 12px;
        font-weight: 500;
        color: var(--c-text-secondary);
      }
    }
  }
}

.empty-state-wrapper {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
}

.custom-scrollbar {
  &::-webkit-scrollbar {
    width: 6px;
  }
  &::-webkit-scrollbar-thumb {
    background: rgba(0, 0, 0, 0.15);
    border-radius: 4px;
  }
}

.unlock-desc {
  font-size: 14px;
  color: var(--c-text-secondary);
  line-height: 1.6;
  margin-bottom: 16px;
}
</style>
