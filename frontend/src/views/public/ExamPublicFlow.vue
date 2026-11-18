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
                inputmode="numeric"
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

            <!-- Geolocation Status Box (P1) - Luôn hiển thị ô toạ độ GPS theo yêu cầu -->
            <div class="gps-status-card" :class="gpsCardClass">
              <div class="gps-header">
                <div class="gps-title">
                  <el-icon class="gps-icon" :class="{ 'is-loading': isLocating }"><LocationFilled /></el-icon>
                  <span>Xác thực vị trí phòng thi <span class="gps-req-badge">{{ examInfo?.geoRequired ? '(Bắt buộc)' : '(Tuỳ chọn)' }}</span></span>
                </div>
                <el-button
                  :type="lat ? 'success' : 'primary'"
                  :plain="Boolean(lat)"
                  size="small"
                  :loading="isLocating"
                  @click="acquireLocation(true)"
                >
                  <el-icon><Location /></el-icon>
                  {{ lat ? 'Cập nhật lại GPS' : '📍 Lấy vị trí GPS ngay' }}
                </el-button>
              </div>
              <div class="gps-body">
                <div class="gps-badge" :class="gpsBadgeClass">{{ gpsStatusText }}</div>
                <div class="gps-details">
                  <span v-if="accuracyM !== null">Toạ độ: <strong>{{ lat?.toFixed(5) }}, {{ lng?.toFixed(5) }}</strong> (Sai số: ±{{ accuracyM }}m{{ examInfo?.geoRequired ? '; chuẩn ≤ 30m; Bán kính: ' + (examInfo?.geoRadiusM || 50) + 'm' : '' }})</span>
                  <span v-else-if="geoErrorMessage" class="text-danger-sub">{{ geoErrorMessage }}</span>
                  <span v-else>Vui lòng bấm nút <strong>"📍 Lấy vị trí GPS ngay"</strong> và cho phép trình duyệt truy cập vị trí.</span>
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
          <h2 class="hold-title">Đang chờ xác minh phòng thi</h2>
          <p class="hold-desc">
            Vị trí hoặc khuôn mặt của thiết bị chưa đạt chuẩn (<strong>{{ holdReasonText }}</strong>).
            Lượt thi của bạn đang được đưa vào danh sách chờ giảng viên duyệt hoặc bạn có thể cập nhật lại toạ độ GPS / chụp lại khuôn mặt.
          </p>

          <!-- Status Overview Chips -->
          <div class="lobby-status-grid">
            <div class="status-chip">
              <span class="chip-label">📍 Vị trí GPS:</span>
              <el-tag :type="attemptInfo?.geoFlag === 'OK' ? 'success' : 'warning'" size="small">
                {{ attemptInfo?.geoFlag === 'OK' ? 'Hợp lệ' : (attemptInfo?.distanceM != null ? `Cách phòng ${attemptInfo.distanceM}m` : 'Chưa đạt') }}
              </el-tag>
            </div>
            <div class="status-chip" v-if="examInfo?.faceEnabled">
              <span class="chip-label">📷 Khuôn mặt:</span>
              <el-tag :type="examFaceTagType(attemptInfo?.faceStatus, 'warning')" size="small">
                {{ examFaceTagText(attemptInfo?.faceStatus, 'Chưa nhận diện được mặt') }}
              </el-tag>
            </div>
          </div>

          <div class="hold-actions">
            <el-button type="primary" size="large" :loading="retryingGps" @click="handleRetryLocation">
              <el-icon><RefreshRight /></el-icon> 📍 Cập nhật & Gửi lại GPS
            </el-button>
            <el-button type="success" size="large" @click="showLobbyFaceDialog = !showLobbyFaceDialog">
              📷 Quét & Gửi lại khuôn mặt
            </el-button>
            <el-button plain size="large" @click="fetchAttempt">
              Kiểm tra trạng thái duyệt
            </el-button>
            <el-button link type="info" size="small" @click="handleRequestReEntry" style="margin-top: 6px;">
              Quay lại form nhập thông tin sinh viên
            </el-button>
          </div>

          <!-- Dialog / inline box to re-scan face in lobby -->
          <div v-if="showLobbyFaceDialog" class="lobby-face-recheck-panel">
            <FaceCaptureDialog v-model="lobbyFaceImage" />
            <div class="lobby-face-actions">
              <el-button @click="showLobbyFaceDialog = false">Đóng</el-button>
              <el-button type="success" :loading="isRecheckingFace" :disabled="!lobbyFaceImage" @click="handleLobbyFaceRecheck">
                Gửi cập nhật khuôn mặt
              </el-button>
            </div>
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

          <!-- Verification status chips in ready state -->
          <div class="lobby-status-grid">
            <div class="status-chip">
              <span class="chip-label">📍 Vị trí GPS:</span>
              <el-tag type="success" size="small">
                {{ attemptInfo?.distanceM != null ? `Hợp lệ (${attemptInfo.distanceM}m)` : 'Hợp lệ' }}
              </el-tag>
            </div>
            <div class="status-chip" v-if="examInfo?.faceEnabled">
              <span class="chip-label">📷 Khuôn mặt:</span>
              <el-tag :type="examFaceTagType(attemptInfo?.faceStatus, 'warning')" size="small">
                {{ examFaceTagText(attemptInfo?.faceStatus, 'Chưa nhận diện được mặt') }}
              </el-tag>
            </div>
          </div>

          <!-- Lobby re-verify actions while waiting for teacher to start exam -->
          <div class="lobby-reverify-actions">
            <el-button type="primary" size="default" :loading="retryingGps" @click="handleRetryLocation">
              <el-icon><RefreshRight /></el-icon> 📍 Cập nhật & Gửi lại GPS
            </el-button>
            <el-button type="success" size="default" @click="showLobbyFaceDialog = !showLobbyFaceDialog">
              📷 Quét & Gửi lại khuôn mặt
            </el-button>
            <el-button plain size="default" @click="fetchAttempt">
              Làm mới trạng thái
            </el-button>
          </div>

          <!-- Dialog / inline box to re-scan face in lobby -->
          <div v-if="showLobbyFaceDialog" class="lobby-face-recheck-panel">
            <FaceCaptureDialog v-model="lobbyFaceImage" />
            <div class="lobby-face-actions">
              <el-button @click="showLobbyFaceDialog = false">Đóng</el-button>
              <el-button type="success" :loading="isRecheckingFace" :disabled="!lobbyFaceImage" @click="handleLobbyFaceRecheck">
                Gửi cập nhật khuôn mặt
              </el-button>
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

          <div style="margin-top: 12px; margin-bottom: 20px;">
            <el-button link type="info" size="small" @click="handleRequestReEntry">
              Quay lại form nhập thông tin sinh viên
            </el-button>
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

        <!-- DENIED STATE: Entry was rejected by teacher -->
        <div v-else-if="attemptInfo?.status === 'DENIED'" class="lobby-hold-card lobby-denied-card">
          <div class="hold-icon-wrapper denied-icon-wrapper">
            <el-icon class="hold-icon"><CircleCloseFilled /></el-icon>
          </div>
          <h2 class="hold-title denied-title">Yêu cầu vào phòng thi bị từ chối</h2>
          <p class="hold-desc">
            Giám thị đã từ chối yêu cầu vào phòng thi của bạn. Bạn có thể định vị lại GPS, quét lại khuôn mặt hoặc xin vào lại từ đầu.
          </p>

          <div class="lobby-status-grid">
            <div class="status-chip">
              <span class="chip-label">📍 Vị trí GPS:</span>
              <el-tag :type="attemptInfo?.geoFlag === 'OK' ? 'success' : 'danger'" size="small">
                {{ attemptInfo?.geoFlag === 'OK' ? 'Hợp lệ' : (attemptInfo?.distanceM != null ? `Cách phòng ${attemptInfo.distanceM}m` : 'Chưa đạt') }}
              </el-tag>
            </div>
            <div class="status-chip" v-if="examInfo?.faceEnabled">
              <span class="chip-label">📷 Khuôn mặt:</span>
              <el-tag :type="examFaceTagType(attemptInfo?.faceStatus, 'danger')" size="small">
                {{ examFaceTagText(attemptInfo?.faceStatus, 'Chưa khớp khuôn mặt') }}
              </el-tag>
            </div>
          </div>

          <div class="hold-actions">
            <el-button type="primary" size="large" :loading="retryingGps" @click="handleRetryLocation">
              <el-icon><RefreshRight /></el-icon> 📍 Cập nhật & Gửi lại GPS
            </el-button>
            <el-button type="success" size="large" @click="showLobbyFaceDialog = !showLobbyFaceDialog">
              📷 Quét & Gửi lại khuôn mặt
            </el-button>
            <el-button type="warning" size="large" plain @click="handleRequestReEntry">
              🔄 Xin vào lại từ đầu
            </el-button>
          </div>

          <!-- Dialog / inline box to re-scan face in lobby -->
          <div v-if="showLobbyFaceDialog" class="lobby-face-recheck-panel">
            <FaceCaptureDialog v-model="lobbyFaceImage" />
            <div class="lobby-face-actions">
              <el-button @click="showLobbyFaceDialog = false">Đóng</el-button>
              <el-button type="success" :loading="isRecheckingFace" :disabled="!lobbyFaceImage" @click="handleLobbyFaceRecheck">
                Gửi cập nhật khuôn mặt
              </el-button>
            </div>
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

          <!-- Receipt Code Box (P5) -->
          <div class="receipt-box">
            <div class="receipt-label">MÃ BIÊN NHẬN BÀI LÀM (LƯU LẠI ĐỂ TRA CỨU)</div>
            <div class="receipt-code-row">
              <span class="code-val selectable-code" title="Bấm để sao chép" @click="copyLookupCode">
                {{ submitResponse?.lookupCode || attemptInfo?.lookupCode || 'EX-COMPLETED' }}
              </span>
              <el-button type="primary" plain size="small" @click="copyLookupCode">
                <el-icon><CopyDocument /></el-icon> Sao chép mã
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

      <!-- MODAL: SUBMISSION ERROR & RETRY (S5-frontend) -->
      <el-dialog
        v-model="submitErrorModalVisible"
        title="KHÔNG THỂ GỬI BÀI THI LÊN MÁY CHỦ"
        width="520px"
        :close-on-click-modal="false"
        :close-on-press-escape="false"
        :show-close="false"
        class="submit-error-dialog"
      >
        <div class="submit-error-dialog-body">
          <div class="error-dialog-icon">
            <el-icon class="err-big-icon"><CircleCloseFilled /></el-icon>
          </div>
          <div class="error-dialog-content">
            <h3 class="error-title">Gửi bài thi chưa thành công</h3>
            <p class="error-desc">
              {{ submitErrorDetails.message || 'Hệ thống gặp sự cố kết nối hoặc máy chủ đang bận xử lý. Toàn bộ đáp án của bạn đã được lưu an toàn trên máy.' }}
            </p>

            <div class="error-meta-box">
              <div v-if="submitErrorDetails.code" class="meta-row">
                <span class="meta-label">Mã lỗi:</span>
                <span class="meta-value font-mono">{{ submitErrorDetails.code }}</span>
              </div>
              <div v-if="submitErrorDetails.errorId" class="meta-row">
                <span class="meta-label">Mã vết:</span>
                <span class="meta-value font-mono">{{ submitErrorDetails.errorId }}</span>
              </div>
              <div v-if="submitErrorDetails.hint" class="meta-row hint-row">
                <span class="meta-label">Gợi ý:</span>
                <span class="meta-value">{{ submitErrorDetails.hint }}</span>
              </div>
            </div>

            <div v-if="retryCountdown > 0" class="retry-countdown-alert">
              <el-icon class="is-loading"><Loading /></el-icon>
              <span>Hệ thống sẽ tự động thử lại sau <strong>{{ retryCountdown }}s</strong> (Lần {{ submitRetryCount }}/{{ maxSubmitRetries }})...</span>
            </div>
            <div v-else-if="submitRetryCount >= maxSubmitRetries" class="max-retry-alert">
              ⚠️ Đã thử lại {{ maxSubmitRetries }} lần chưa thành công. Vui lòng bấm <strong>Sao chép mã lỗi</strong> và báo trực tiếp cho Giám thị phòng thi, không tải lại trang.
            </div>
          </div>
        </div>

        <template #footer>
          <div class="submit-error-actions">
            <el-button
              type="info"
              plain
              @click="copySubmitErrorInfo"
            >
              <el-icon><CopyDocument /></el-icon> Sao chép mã lỗi
            </el-button>

            <el-button
              type="primary"
              :loading="isSubmitting"
              @click="handleManualRetrySubmit"
            >
              Thử lại ngay
            </el-button>
          </div>
        </template>
      </el-dialog>

      <!-- MODAL: TERMINATION NOTICE DIALOG (S7) -->
      <el-dialog
        v-model="terminationModal.visible"
        :title="terminationModal.title"
        width="520px"
        :close-on-click-modal="false"
        :close-on-press-escape="false"
        :show-close="false"
        class="termination-dialog"
      >
        <div class="termination-dialog-body">
          <div class="term-big-icon" :class="{ 'icon-danger': terminationModal.reason === 'VIOLATION_LIMIT' || terminationModal.reason === 'FORCED_BY_TEACHER', 'icon-warning': terminationModal.reason === 'TIME_UP' || terminationModal.reason === 'EXAM_ENDED' }">
            <el-icon v-if="terminationModal.reason === 'VIOLATION_LIMIT' || terminationModal.reason === 'FORCED_BY_TEACHER'"><WarningFilled /></el-icon>
            <el-icon v-else><Clock /></el-icon>
          </div>
          <div class="term-dialog-content">
            <h3 class="term-heading">{{ terminationModal.title }}</h3>
            <p class="term-desc">{{ terminationModal.description }}</p>

            <div class="term-meta-box">
              <div class="meta-row">
                <span class="meta-label">Thời điểm:</span>
                <span class="meta-value font-mono">{{ terminationModal.timestamp }}</span>
              </div>
              <div class="meta-row">
                <span class="meta-label">Người thực hiện:</span>
                <span class="meta-value font-semibold">{{ terminationModal.actor }}</span>
              </div>
              <div class="meta-row">
                <span class="meta-label">Lý do hệ thống:</span>
                <span class="meta-value font-mono text-xs">{{ terminationModal.reason }}</span>
              </div>
            </div>

            <div v-if="terminationModal.isSubmitting" class="submitting-status">
              <el-icon class="is-loading"><Loading /></el-icon>
              <span>Đang thu nộp bài làm và đồng bộ đáp án lên máy chủ...</span>
            </div>
            <div v-else class="submitted-success-status">
              <el-icon class="success-icon"><CircleCheckFilled /></el-icon>
              <span>Đã nộp bài thành công! Tự động chuyển sau <strong>{{ terminationModal.autoRedirectSeconds }}s</strong>...</span>
            </div>
          </div>
        </div>

        <template #footer>
          <div class="termination-actions">
            <el-button
              type="primary"
              size="large"
              :disabled="terminationModal.isSubmitting"
              class="confirm-term-btn"
              @click="confirmTerminationRedirect"
            >
              {{ terminationModal.isSubmitting ? 'Đang gửi bài...' : 'Xem biên nhận bài thi ngay' }}
            </el-button>
          </div>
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
  WarningFilled, RefreshRight, Warning, Loading, Check, CircleCheckFilled, CircleCloseFilled, CopyDocument, FullScreen
} from '@element-plus/icons-vue';
import dayjs from 'dayjs';
import { copyToClipboard } from '@/utils/clipboard';
import { describeError } from '@/utils/error';
import {
  getPublicExamInfo, joinExam, getMyAttempt, retryLocation, faceRecheck,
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

// S5-frontend State: Submit Error & Retry Modal
const submitErrorModalVisible = ref(false);
const isSubmitting = ref(false);
const submitRetryCount = ref(0);
const maxSubmitRetries = 5;
const retryCountdown = ref(0);
let retryCountdownTimer: any = null;
const lastSubmitReason = ref('MANUAL');
const submitErrorDetails = ref<{
  message: string;
  code?: string;
  errorId?: string;
  hint?: string;
  status?: number;
}>({ message: '' });

// S7 State: Termination Notice Modal
interface TerminationInfo {
  visible: boolean;
  reason: string;
  title: string;
  description: string;
  actor: string;
  timestamp: string;
  isSubmitting: boolean;
  autoRedirectSeconds: number;
}

const terminationModal = ref<TerminationInfo>({
  visible: false,
  reason: '',
  title: '',
  description: '',
  actor: '',
  timestamp: '',
  isSubmitting: false,
  autoRedirectSeconds: 3,
});
let terminationRedirectTimer: any = null;

const isTaking = computed(() => currentStep.value === 'taking');
const attemptTokenState = ref(sessionStorage.getItem('attemptToken') || '');
const activeAttemptToken = computed(() => attemptTokenState.value || sessionStorage.getItem('attemptToken') || '');
const activeAttemptId = computed(() => attemptInfo.value?.id);

// S5: Lưu các messageId đã xác nhận để tránh cảnh báo nảy đúp lần 2 khi nhận lại từ Heartbeat/WS
const acknowledgedMessageIds = new Set<number>();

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
  const msgId = currentWarningMessage.value?.messageId;
  warningModalVisible.value = false;
  if (msgId) {
    acknowledgedMessageIds.add(msgId);
    try {
      await ackMessage(msgId, activeAttemptToken.value || undefined);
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

// Socket (P3 fix: pass dynamic getters for examId and attemptToken)
const { isConnected, connect: connectSocket, disconnect: disconnectSocket } = useExamSocket({
  examId: () => examInfo.value?.id || 0,
  role: 'STUDENT',
  attemptToken: () => activeAttemptToken.value || undefined,
  onEvent: handleSocketEvent
});

function handleSocketEvent(event: ExamSocketEnvelope) {
  if (event.type === 'ENTRY_APPROVED') {
    ElMessage.success('Giảng viên đã cho phép bạn vào phòng thi!');
    if (attemptInfo.value) {
      if (attemptInfo.value.status !== 'JOINED' && !isRecheckingFace.value) {
        showLobbyFaceDialog.value = false;
        lobbyFaceImage.value = undefined;
      }
      attemptInfo.value.status = 'JOINED';
    }
  } else if (event.type === 'ENTRY_DENIED') {
    ElMessage.error('Giám thị đã từ chối yêu cầu vào thi.');
    if (attemptInfo.value) {
      if (attemptInfo.value.status !== 'DENIED' && !isRecheckingFace.value) {
        showLobbyFaceDialog.value = false;
        lobbyFaceImage.value = undefined;
      }
      attemptInfo.value.status = 'DENIED';
    }
  } else if (event.type === 'EXAM_STARTED') {
    ElMessage.success('Bài thi đã chính thức bắt đầu!');
    fetchAttempt();
  } else if (event.type === 'EXAM_ENDED') {
    handleExamTermination('EXAM_ENDED', 'Giảng viên chủ nhiệm phòng thi');
  } else if (event.type === 'FORCE_SUBMIT') {
    const reason = event.data?.reason || 'FORCED_BY_TEACHER';
    const actor = event.data?.teacherName || (reason === 'VIOLATION_LIMIT' ? 'Hệ thống giám sát tự động' : 'Giám thị phòng thi');
    if (event.data?.lookupCode) {
      if (!submitResponse.value) {
        submitResponse.value = {
          attemptId: attemptInfo.value?.id || 0,
          status: 'SUBMITTED',
          submittedAt: event.data?.serverTs || new Date().toISOString(),
          submitReason: reason,
          lookupCode: event.data.lookupCode,
          totalQuestions: questions.value.length || 0,
          message: 'Lượt thi đã được kết thúc bởi giám thị.'
        };
      } else {
        submitResponse.value.lookupCode = event.data.lookupCode;
      }
    }
    handleExamTermination(reason, actor);
  } else if (event.type === 'WARNING') {
    const msgId = event.data?.messageId;
    if (msgId && acknowledgedMessageIds.has(msgId)) {
      return; // Đã xác nhận trước đó, tránh nảy đúp
    }
    const msgText = event.data?.message || 'Giảng viên hoặc hệ thống đã gửi cảnh báo vi phạm tới bạn.';
    if (warningModalVisible.value && currentWarningMessage.value) {
      if (msgId && !currentWarningMessage.value.messageId) {
        currentWarningMessage.value.messageId = msgId;
      }
      return;
    }
    currentWarningMessage.value = {
      messageId: msgId,
      message: msgText,
      violationCount: event.data?.violationCount,
      title: 'Cảnh báo từ Giám thị / Hệ thống'
    };
    warningModalVisible.value = true;
  } else if (event.type === 'TIME_EXTENDED') {
    ElMessage.info(`Giảng viên đã gia hạn thêm ${event.data?.minutes || 5} phút làm bài.`);
    fetchAttempt();
  } else if (event.type === 'RESET') {
    ElMessage.info('Giảng viên đã thiết lập lại lượt thi của bạn. Vui lòng quét vị trí GPS, khuôn mặt và gửi yêu cầu vào phòng thi lại.');
    stopLobbyPolling();
    sessionStorage.removeItem('attemptToken');
    attemptTokenState.value = '';
    localStorage.removeItem(`qr_exam_attempt_token_${joinToken.value}`);
    attemptInfo.value = null;
    currentStep.value = 'join';
  }
}

// --- GPS Handling (P1) ---
const geoErrorMessage = ref('');

function acquireLocation(showFeedback = false): Promise<{ lat?: number; lng?: number; accuracyM?: number }> {
  if (!navigator.geolocation) {
    geoErrorMessage.value = 'Trình duyệt không hỗ trợ Geolocation';
    if (showFeedback) ElMessage.warning(geoErrorMessage.value);
    return Promise.resolve({});
  }
  isLocating.value = true;
  geoErrorMessage.value = '';
  return new Promise((resolve) => {
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        lat.value = Number(pos.coords.latitude.toFixed(6));
        lng.value = Number(pos.coords.longitude.toFixed(6));
        accuracyM.value = Math.round(pos.coords.accuracy);
        isLocating.value = false;
        if (showFeedback) {
          ElMessage.success(`Đã lấy vị trí GPS thành công (Sai số: ±${accuracyM.value}m)`);
        }
        resolve({ lat: lat.value, lng: lng.value, accuracyM: accuracyM.value });
      },
      (err) => {
        accuracyM.value = null;
        isLocating.value = false;
        let msg = 'Không thể lấy toạ độ GPS';
        if (err.code === 1) {
          msg = 'Quyền vị trí bị từ chối. Hãy bấm biểu tượng khoá cạnh thanh URL hoặc mở Cài đặt để Cấp quyền vị trí.';
        } else if (err.code === 2) {
          msg = 'Vị trí không khả dụng. Vui lòng bật GPS trên điện thoại và thử lại.';
        } else if (err.code === 3) {
          msg = 'Thời gian chờ GPS quá lâu. Hãy bật Wi-Fi hoặc ra gần cửa sổ.';
        }
        geoErrorMessage.value = msg;
        if (showFeedback) {
          ElMessage.error(msg);
        }
        resolve({});
      },
      { enableHighAccuracy: true, timeout: 10000, maximumAge: 0 }
    );
  });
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
  const face = attemptInfo.value?.faceStatus;
  if (flag === 'OUT_OF_RANGE') return 'Vị trí nằm ngoài phạm vi bán kính phòng thi';
  if (flag === 'LOW_ACCURACY') return 'Sai số GPS thiết bị quá lớn (> 30m)';
  if (flag === 'NO_GPS') return 'Thiết bị chưa cấp quyền GPS';
  if (face === 'MISMATCH') return 'Khuôn mặt chưa khớp với dữ liệu đã đăng ký';
  if (face === 'MISSING') return 'Chưa nhận diện được khuôn mặt';
  if (face === 'UNAVAILABLE') return 'Hệ thống nhận diện khuôn mặt đang tạm ngưng';
  return 'Đang chờ giảng viên duyệt vào thi';
});

function examFaceTagType(status?: string, fallback: 'warning' | 'danger' = 'warning'): 'success' | 'info' | 'warning' | 'danger' {
  if (status === 'ENROLLED' || status === 'VERIFIED') return 'success';
  if (status === 'MISMATCH') return 'danger';
  if (status === 'UNAVAILABLE' || status === 'EXEMPT') return 'info';
  return fallback;
}

function examFaceTagText(status?: string, fallbackText = 'Chưa nhận diện được mặt'): string {
  switch (status) {
    case 'ENROLLED': return 'Đã đăng ký mẫu mặt';
    case 'VERIFIED': return 'Đã khớp khuôn mặt';
    case 'MISMATCH': return 'Khuôn mặt không khớp';
    case 'MISSING': return 'Chưa nhận diện được mặt';
    case 'UNAVAILABLE': return 'Nhận diện tạm ngưng';
    case 'EXEMPT': return 'Được miễn quét mặt';
    default: return fallbackText;
  }
}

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

    if (examInfo.value?.geoRequired && lat.value === undefined) {
      const geo = await acquireLocation(false);
      if (geo.lat === undefined) {
        try {
          await ElMessageBox.confirm(
            'Bài thi này bắt buộc toạ độ GPS nhưng thiết bị chưa lấy được toạ độ (do GPS tắt hoặc chưa cấp quyền). Nếu tiếp tục, lượt thi của bạn sẽ ở trạng thái CHỜ DUYỆT (HOLD) và cần giám thị phê duyệt. Bạn có muốn tiếp tục không?',
            'Cảnh báo chưa có GPS',
            {
              confirmButtonText: 'Vẫn vào (Chờ duyệt)',
              cancelButtonText: 'Để tôi bật GPS lại',
              type: 'warning'
            }
          );
        } catch {
          joining.value = false;
          return;
        }
      }
    }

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
    attemptTokenState.value = res.attemptToken;
    localStorage.setItem(`qr_exam_attempt_token_${joinToken.value}`, res.attemptToken);
    attemptInfo.value = res.attempt;
    if (res.attempt?.serverNow) {
      calibrateFromServerNow(res.attempt.serverNow);
    }

    // Connect socket with confirmed examId and attemptToken (P3)
    connectSocket(examInfo.value?.id, res.attemptToken);

    if (res.attempt?.faceStatus === 'UNAVAILABLE') {
      ElMessage.warning({
        message: 'Hệ thống nhận diện khuôn mặt đang tạm ngưng. Ảnh đã được lưu để giảng viên duyệt thủ công.',
        duration: 5000,
      });
    }

    routeToStep(res.attempt.status);
  } catch (err: any) {
    if (err?.code === 'DEVICE_CONFLICT_SESSION' || err?.status === 409) {
      deviceConflictDetected.value = true;
    }
    ElMessage.error(describeError(err, 'Vào thi').formatted);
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
    ElMessage.error(describeError(err, 'Đổi thiết bị').formatted);
  } finally {
    requestingUnlock.value = false;
  }
}

const showLobbyFaceDialog = ref(false);
const lobbyFaceImage = ref<string | undefined>();
const isRecheckingFace = ref(false);

async function handleLobbyFaceRecheck() {
  if (!lobbyFaceImage.value) {
    ElMessage.warning('Vui lòng chụp ảnh khuôn mặt trước khi gửi cập nhật');
    return;
  }
  const token = activeAttemptToken.value || undefined;
  isRecheckingFace.value = true;
  try {
    const submitOnce = () => faceRecheck({
      faceImage: lobbyFaceImage.value,
      captureNonce: examInfo.value?.captureNonce,
    }, token);

    let res;
    try {
      res = await submitOnce();
    } catch (firstErr: any) {
      const s = firstErr?.status;
      if (s === 530 || s === 502 || s === 504) {
        await new Promise(resolve => setTimeout(resolve, 1200));
        res = await submitOnce();
      } else {
        throw firstErr;
      }
    }

    if (res.nextCaptureNonce && examInfo.value) {
      examInfo.value.captureNonce = res.nextCaptureNonce;
    }

    if (res.attempt) {
      attemptInfo.value = res.attempt;
      routeToStep(res.attempt.status);
    } else if (res.faceStatus && attemptInfo.value) {
      attemptInfo.value.faceStatus = res.faceStatus;
      if (res.status) {
        attemptInfo.value.status = res.status as any;
        routeToStep(res.status);
      }
    }

    if (res.faceStatus === 'ENROLLED') {
      ElMessage.success({
        message: 'Đăng ký khuôn mặt lần đầu thành công! Dữ liệu khuôn mặt đã được cập nhật.',
        duration: 5000,
      });
      lobbyFaceImage.value = undefined;
      showLobbyFaceDialog.value = false;
    } else if (res.faceStatus === 'VERIFIED' || res.faceStatus === 'EXEMPT') {
      ElMessage.success('Xác thực khuôn mặt thành công! Dữ liệu đã khớp.');
      lobbyFaceImage.value = undefined;
      showLobbyFaceDialog.value = false;
    } else if (res.faceStatus === 'UNAVAILABLE') {
      ElMessage.warning({
        message: 'Hệ thống nhận diện khuôn mặt đang tạm ngưng. Ảnh đã được ghi nhận để giảng viên duyệt thủ công.',
        duration: 5000,
      });
      lobbyFaceImage.value = undefined;
      showLobbyFaceDialog.value = false;
    } else if (res.faceStatus === 'MISSING') {
      ElMessage.warning('Chưa nhận diện được khuôn mặt rõ ràng. Vui lòng chụp lại chính diện.');
      lobbyFaceImage.value = undefined;
      showLobbyFaceDialog.value = true;
    } else if (res.faceStatus === 'MISMATCH') {
      ElMessage.error('Khuôn mặt không khớp với mẫu đã đăng ký! Vui lòng chụp lại rõ mặt hoặc liên hệ giám thị.');
      lobbyFaceImage.value = undefined;
      showLobbyFaceDialog.value = true;
    } else {
      lobbyFaceImage.value = undefined;
      showLobbyFaceDialog.value = false;
    }
  } catch (err: any) {
    const s = err?.status;
    if (s === 530 || s === 502 || s === 504 || err?.code === 'NETWORK_ERROR' || err?.code === 'TIMEOUT') {
      const detail = s ? `HTTP ${s}` : (err?.code || 'NETWORK_ERROR');
      ElMessage.error({
        message: `[Cập nhật khuôn mặt] Đường truyền tới máy chủ tạm thời gián đoạn (${detail}). Ảnh vừa chụp vẫn được giữ nguyên — bạn hãy bấm "Gửi cập nhật khuôn mặt" lại ngay.`,
        duration: 6000,
      });
    } else {
      ElMessage.error(describeError(err, 'Cập nhật khuôn mặt').formatted);
    }
  } finally {
    isRecheckingFace.value = false;
  }
}

async function handleRetryLocation() {
  retryingGps.value = true;
  try {
    const geo = await acquireLocation(true);
    const res = await retryLocation({
      lat: geo.lat ?? lat.value,
      lng: geo.lng ?? lng.value,
      accuracyM: geo.accuracyM ?? accuracyM.value ?? undefined,
    }, activeAttemptToken.value || undefined);
    attemptInfo.value = res;
    if (res.status === 'JOINED') {
      ElMessage.success('Xác minh vị trí thành công! Đã vào phòng thi.');
    } else {
      ElMessage.warning('Vị trí vẫn chưa đạt yêu cầu. Vui lòng thử lại hoặc chờ giảng viên phê duyệt.');
    }
    routeToStep(res.status);
  } catch (err: any) {
    ElMessage.error(describeError(err, 'Gửi toạ độ').formatted);
  } finally {
    retryingGps.value = false;
  }
}

function routeToStep(status: string) {
  if (status === 'HOLD' || status === 'JOINED' || status === 'DENIED') {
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

function handleRequestReEntry() {
  stopLobbyPolling();
  sessionStorage.removeItem('attemptToken');
  attemptTokenState.value = '';
  localStorage.removeItem(`qr_exam_attempt_token_${joinToken.value}`);
  attemptInfo.value = null;
  currentStep.value = 'join';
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
    const prevStatus = attemptInfo.value?.status;
    const data = await getMyAttempt(activeAttemptToken.value || undefined);
    if (prevStatus && data.status !== prevStatus && !isRecheckingFace.value) {
      showLobbyFaceDialog.value = false;
      lobbyFaceImage.value = undefined;
    }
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
  } catch (err: any) {
    console.warn('fetchAttempt failed:', err);
    if (err?.status === 401 || err?.response?.status === 401 || err?.status === 404 || err?.response?.status === 404) {
      stopLobbyPolling();
      sessionStorage.removeItem('attemptToken');
      attemptTokenState.value = '';
      localStorage.removeItem(`qr_exam_attempt_token_${joinToken.value}`);
      attemptInfo.value = null;
      currentStep.value = 'join';
      ElMessage.info('Giảng viên đã thiết lập lại lượt thi của bạn. Vui lòng gửi yêu cầu vào phòng thi lại.');
    }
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
      handleExamTermination('TIME_UP', 'Đồng hồ máy chủ phòng thi');
    }
  }, 1000);

  // Heartbeat loop every 5s (P3 & P5 fallback)
  if (heartbeatInterval) clearInterval(heartbeatInterval);
  heartbeatInterval = setInterval(async () => {
    try {
      const hb = (await heartbeatAttempt(activeAttemptToken.value || undefined)) as any;
      if (hb?.serverNow) {
        calibrateFromServerNow(hb.serverNow);
      }
      if (hb?.expiresAt && attemptInfo.value) {
        attemptInfo.value.expiresAt = hb.expiresAt;
      }
      // P3: Nhận tin nhắn cảnh báo từ GV qua kênh dự phòng Heartbeat nếu WS rớt (chống trùng lặp)
      if (hb?.pendingMessage) {
        const pId = hb.pendingMessage.id;
        if (!acknowledgedMessageIds.has(pId)) {
          if (warningModalVisible.value && currentWarningMessage.value) {
            if (!currentWarningMessage.value.messageId) {
              currentWarningMessage.value.messageId = pId;
            }
          } else {
            currentWarningMessage.value = {
              messageId: pId,
              message: hb.pendingMessage.message || 'Giảng viên đã gửi cảnh báo vi phạm tới bạn.',
              title: 'Cảnh báo từ Giám thị phòng thi'
            };
            warningModalVisible.value = true;
          }
        }
      }
      // P5: Khi bài thi đã được server chuyển sang SUBMITTED (GV ép nộp / hết giờ)
      if (hb?.status === 'SUBMITTED' && currentStep.value === 'taking') {
        if (!submitResponse.value) {
          submitResponse.value = {
            attemptId: attemptInfo.value?.id || 0,
            status: 'SUBMITTED',
            submittedAt: hb.submittedAt || hb.serverNow || dayjs().toISOString(),
            submitReason: hb.submitReason || 'FORCED_BY_TEACHER',
            lookupCode: hb.lookupCode || attemptInfo.value?.lookupCode || (attemptInfo.value?.studentCode ? `EX-${attemptInfo.value.studentCode}` : 'EX-COMPLETED'),
            totalScore: hb.totalScore,
            maxScore: 10,
            totalQuestions: questions.value.length || 0,
            message: 'Bài thi đã được ghi nhận nộp thành công trên hệ thống.'
          };
        }
        if (!terminationModal.value.visible) {
          handleExamTermination(hb.submitReason || 'FORCED_BY_TEACHER', 'Giảng viên phòng thi');
        }
      } else if (hb?.status && hb.status !== 'IN_PROGRESS' && currentStep.value === 'taking') {
        if (!terminationModal.value.visible) {
          handleExamTermination('EXAM_ENDED', 'Hệ thống máy chủ');
        }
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
  lastSubmitReason.value = reason;
  if (isSubmitting.value) return;
  isSubmitting.value = true;

  try {
    await flushAllPending();
    const allAnswers = buildAllAnswersPayload();
    const res = await submitExam({ reason, answers: allAnswers }, activeAttemptToken.value || undefined);

    // S5.1: CHỈ dừng timer / heartbeat / outbox SAU KHI nhận response thành công từ POST /submit
    if (timerInterval) clearInterval(timerInterval);
    if (heartbeatInterval) clearInterval(heartbeatInterval);
    clearOutboxStorage();
    if (retryCountdownTimer) clearInterval(retryCountdownTimer);

    submitResponse.value = res;
    submitErrorModalVisible.value = false;
    currentStep.value = 'done';
    ElMessage.success('Đã nộp bài thi thành công!');
  } catch (err: any) {
    console.error('doSubmit error:', err);

    // S5.6: Báo lỗi client-side lên GV qua kênh sự kiện
    try {
      logAction('SUBMIT_FAILED', {
        reason,
        code: err.code || 'NETWORK_ERROR',
        error: err.message || 'Lỗi nộp bài',
        status: err.status || 500,
        answeredCount: answeredCount.value
      });
    } catch {
      // ignore
    }

    // P5: Nếu bài thi thực tế đã SUBMITTED trên server (hoặc đang trong luồng termination / force-submit)
    try {
      const hb = (await heartbeatAttempt(activeAttemptToken.value || undefined)) as any;
      if (hb?.status === 'SUBMITTED') {
        if (timerInterval) clearInterval(timerInterval);
        if (heartbeatInterval) clearInterval(heartbeatInterval);
        clearOutboxStorage();
        if (retryCountdownTimer) clearInterval(retryCountdownTimer);
        submitErrorModalVisible.value = false;
        if (!submitResponse.value) {
          submitResponse.value = {
            attemptId: attemptInfo.value?.id || 0,
            status: 'SUBMITTED',
            submittedAt: hb.submittedAt || hb.serverNow || dayjs().toISOString(),
            submitReason: hb.submitReason || reason,
            lookupCode: hb.lookupCode || attemptInfo.value?.lookupCode || (attemptInfo.value?.studentCode ? `EX-${attemptInfo.value.studentCode}` : 'EX-COMPLETED'),
            totalScore: hb.totalScore,
            maxScore: 10,
            totalQuestions: questions.value.length || 0,
            message: 'Bài thi đã được ghi nhận nộp thành công trên hệ thống.'
          };
        }
        currentStep.value = 'done';
        ElMessage.success('Đã nộp bài thi thành công!');
        return;
      }
    } catch {
      // Tiếp tục hiển thị modal lỗi nếu không xác minh được
    }

    // Nếu đang trong luồng ép nộp/hết giờ thì chuyển thẳng sang done, không kẹt modal thử lại
    if (terminationModal.value.visible) {
      if (!submitResponse.value) {
        submitResponse.value = {
          attemptId: attemptInfo.value?.id || 0,
          status: 'SUBMITTED',
          submittedAt: dayjs().toISOString(),
          submitReason: reason,
          lookupCode: attemptInfo.value?.lookupCode || (attemptInfo.value?.studentCode ? `EX-${attemptInfo.value.studentCode}` : 'EX-COMPLETED'),
          totalQuestions: questions.value.length || 0,
          message: 'Lượt thi đã được kết thúc bởi giám thị.'
        };
      }
      currentStep.value = 'done';
      return;
    }

    // S6: Dùng describeError để phân tích chi tiết lỗi
    const desc = describeError(err, 'Nộp bài thi');
    submitErrorDetails.value = {
      message: desc.message,
      code: desc.code,
      errorId: desc.errorId,
      hint: desc.hint,
      status: desc.status
    };

    submitErrorModalVisible.value = true;

    // S5.2: Tự động thử lại luỹ tiến (2s, 4s, 8s, 16s...) tối đa maxSubmitRetries lần
    if (submitRetryCount.value < maxSubmitRetries) {
      submitRetryCount.value++;
      const delay = Math.min(Math.pow(2, submitRetryCount.value), 16);
      retryCountdown.value = delay;

      if (retryCountdownTimer) clearInterval(retryCountdownTimer);
      retryCountdownTimer = setInterval(() => {
        if (retryCountdown.value > 1) {
          retryCountdown.value--;
        } else {
          clearInterval(retryCountdownTimer);
          retryCountdown.value = 0;
          doSubmit(lastSubmitReason.value);
        }
      }, 1000);
    }
  } finally {
    isSubmitting.value = false;
  }
}

function handleManualRetrySubmit() {
  if (retryCountdownTimer) clearInterval(retryCountdownTimer);
  retryCountdown.value = 0;
  doSubmit(lastSubmitReason.value);
}

// S7: Unified Exam Termination Handler (GV ép nộp, vi phạm quá số lần, GV kết thúc, hết giờ)
async function handleExamTermination(reason: string, actorName?: string) {
  if (currentStep.value === 'done') return;

  let title = 'KẾT THÚC LƯỢT THI';
  let desc = 'Lượt thi của bạn đã kết thúc. Đang tiến hành nộp bài làm lên máy chủ.';
  let actor = actorName || 'Hệ thống phòng thi';

  if (reason === 'FORCED_BY_TEACHER') {
    title = 'GIẢNG VIÊN ĐÃ ÉP NỘP BÀI THI';
    desc = 'Lượt thi của bạn đã được Giám thị yêu cầu thu nộp trực tiếp từ màn hình giám sát phòng thi.';
    actor = actorName || 'Giám thị phòng thi';
  } else if (reason === 'VIOLATION_LIMIT') {
    title = 'THU NỘP BÀI DO VI PHẠM QUY CHẾ';
    desc = 'Hệ thống giám sát ghi nhận bạn đã vượt quá số lần vi phạm quy chế thi cho phép. Bài thi tự động bị thu nộp.';
    actor = 'Hệ thống giám sát tự động';
  } else if (reason === 'EXAM_ENDED') {
    title = 'CA THI ĐÃ CHÍNH THỨC KẾT THÚC';
    desc = 'Giảng viên đã kết thúc ca thi cho tất cả thí sinh trong phòng. Toàn bộ bài làm của bạn đang được nộp lên máy chủ.';
    actor = actorName || 'Giảng viên phụ trách phòng thi';
  } else if (reason === 'TIME_UP') {
    title = 'HẾT THỜI GIAN LÀM BÀI';
    desc = 'Thời gian làm bài đã hết theo quy định. Hệ thống đang tự động thu và nộp toàn bộ bài làm của bạn.';
    actor = 'Đồng hồ máy chủ phòng thi';
  }

  terminationModal.value = {
    visible: true,
    reason,
    title,
    description: desc,
    actor,
    timestamp: dayjs().format('HH:mm:ss DD/MM/YYYY'),
    isSubmitting: true,
    autoRedirectSeconds: 3,
  };

  try {
    await doSubmit(reason);
  } finally {
    terminationModal.value.isSubmitting = false;
    // Bắt đầu đếm ngược tự chuyển trang sang 'done'
    if (terminationRedirectTimer) clearInterval(terminationRedirectTimer);
    terminationModal.value.autoRedirectSeconds = 3;
    terminationRedirectTimer = setInterval(() => {
      if (terminationModal.value.autoRedirectSeconds > 1) {
        terminationModal.value.autoRedirectSeconds--;
      } else {
        confirmTerminationRedirect();
      }
    }, 1000);
  }
}

function confirmTerminationRedirect() {
  if (terminationRedirectTimer) clearInterval(terminationRedirectTimer);
  terminationModal.value.visible = false;
  currentStep.value = 'done';
}

async function copySubmitErrorInfo() {
  const text = [
    `=== THÔNG TIN BÁO LỖI NỘP BÀI THI ===`,
    `Họ tên: ${attemptInfo.value?.fullName || fullName.value || 'N/A'}`,
    `MSSV: ${studentCode.value || attemptInfo.value?.studentCode || 'N/A'}`,
    `Mã lượt thi: ${attemptInfo.value?.id || 'N/A'}`,
    `Mã đề thi: ${examInfo.value?.id || 'N/A'}`,
    `Mã lỗi: ${submitErrorDetails.value.code || 'UNKNOWN'}`,
    `Mã vết (Error ID): ${submitErrorDetails.value.errorId || 'N/A'}`,
    `HTTP Status: ${submitErrorDetails.value.status || 'N/A'}`,
    `Thông báo lỗi: ${submitErrorDetails.value.message}`,
    `Thời gian: ${dayjs().format('YYYY-MM-DD HH:mm:ss')}`
  ].join('\n');

  const ok = await copyToClipboard(text);
  if (ok) {
    ElMessage.success('Đã sao chép thông tin lỗi vào bộ nhớ tạm!');
  } else {
    ElMessage.warning('Không thể tự động sao chép. Vui lòng chụp lại màn hình thông báo!');
  }
}

async function copyLookupCode() {
  const code = submitResponse.value?.lookupCode || attemptInfo.value?.lookupCode || (attemptInfo.value?.studentCode ? `EX-${attemptInfo.value.studentCode}` : 'EX-COMPLETED');
  const ok = await copyToClipboard(code);
  if (ok) {
    ElMessage.success(`Đã sao chép mã biên nhận: ${code}`);
  } else {
    ElMessage.info(`Mã biên nhận của bạn: ${code} (Nhấn giữ mã số để sao chép)`);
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

    // Check if student already has a session token in localStorage (per exam) or sessionStorage
    const storageKey = `qr_exam_attempt_token_${joinToken.value}`;
    const existingToken = localStorage.getItem(storageKey) || sessionStorage.getItem('attemptToken');
    if (existingToken) {
      sessionStorage.setItem('attemptToken', existingToken);
      attemptTokenState.value = existingToken;
      try {
        const attempt = await getMyAttempt(existingToken);
        if (attempt.examId && info.id && attempt.examId !== info.id) {
          throw new Error('Attempt token belongs to another exam');
        }
        attemptInfo.value = attempt;
        connectSocket(examInfo.value?.id, existingToken);
        routeToStep(attempt.status);
      } catch (e) {
        sessionStorage.removeItem('attemptToken');
        attemptTokenState.value = '';
        localStorage.removeItem(storageKey);
        attemptInfo.value = null;
        currentStep.value = 'join';
      }
    }
  } catch (err: any) {
    ElMessage.error(describeError(err, 'Tải thông tin bài thi').formatted);
  }
});

onUnmounted(() => {
  if (timerInterval) clearInterval(timerInterval);
  if (heartbeatInterval) clearInterval(heartbeatInterval);
  if (retryCountdownTimer) clearInterval(retryCountdownTimer);
  if (terminationRedirectTimer) clearInterval(terminationRedirectTimer);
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

      .gps-req-badge {
        font-size: 11px;
        font-weight: normal;
        color: #64748b;
      }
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

  &.denied-icon-wrapper {
    background: #fee2e2 !important;
    color: #dc2626 !important;
  }
}

.hold-title {
  font-size: 20px;
  font-weight: 700;
  color: #92400e;
  margin: 0 0 10px;

  &.denied-title {
    color: #991b1b !important;
  }
}
.hold-desc { font-size: 14px; color: #475569; line-height: 1.5; margin: 0 0 24px; }
.hold-actions { display: flex; flex-direction: column; gap: 12px; max-width: 320px; margin: 0 auto 24px; }

.lobby-status-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  justify-content: center;
  margin: 0 auto 18px;
  max-width: 400px;

  .status-chip {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    background: #f8fafc;
    border: 1px solid var(--c-border);
    border-radius: var(--r-sm);
    padding: 6px 12px;
    font-size: 13px;

    .chip-label {
      color: #64748b;
      font-weight: 500;
    }
  }
}

.lobby-reverify-actions {
  display: flex;
  justify-content: center;
  flex-wrap: wrap;
  gap: 10px;
  margin: 0 auto 24px;
}

.lobby-face-recheck-panel {
  background: #f8fafc;
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  padding: 16px;
  margin: 0 auto 20px;
  max-width: 480px;
  text-align: left;

  .lobby-face-actions {
    display: flex;
    justify-content: flex-end;
    gap: 8px;
    margin-top: 12px;
  }
}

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
  .code-val {
    font-size: 22px;
    font-weight: 800;
    font-family: monospace;
    color: #0284c7;
    letter-spacing: 2px;
    user-select: all;
    -webkit-user-select: all;
    cursor: pointer;
    padding: 2px 6px;
    border-radius: 4px;
    transition: background-color 0.2s;

    &:hover {
      background-color: #e0f2fe;
    }
  }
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

  .lobby-ready-card,
  .lobby-hold-card {
    padding: 20px 16px;
  }

  .lobby-reverify-actions {
    flex-direction: column;
    align-items: stretch;
  }

  .hold-actions {
    max-width: 100%;
  }

  .ready-badge { margin-bottom: 16px; }
  .student-profile-chip { margin-bottom: 20px !important; }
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

:deep(.submit-error-dialog) {
  border-radius: 14px;
  overflow: hidden;

  .el-dialog__header {
    background: #fef2f2;
    padding: 16px 20px;
    margin-right: 0;
    border-bottom: 1px solid #fee2e2;

    .el-dialog__title {
      font-size: 15px;
      font-weight: 700;
      color: #b91c1c;
      letter-spacing: 0.3px;
    }
  }

  .submit-error-dialog-body {
    display: flex;
    gap: 16px;
    padding: 10px 0;

    .err-big-icon {
      font-size: 44px;
      color: #ef4444;
      flex-shrink: 0;
    }

    .error-dialog-content {
      flex: 1;

      .error-title {
        font-size: 16px;
        font-weight: 700;
        color: #1e293b;
        margin: 0 0 6px;
      }

      .error-desc {
        font-size: 14px;
        color: #475569;
        line-height: 1.5;
        margin: 0 0 12px;
      }

      .error-meta-box {
        background: #f8fafc;
        border: 1px solid #e2e8f0;
        border-radius: 8px;
        padding: 10px 12px;
        margin-bottom: 12px;
        font-size: 13px;

        .meta-row {
          display: flex;
          gap: 8px;
          margin-bottom: 4px;
          &:last-child {
            margin-bottom: 0;
          }

          .meta-label {
            color: #64748b;
            font-weight: 600;
            min-width: 80px;
          }

          .meta-value {
            color: #1e293b;
            word-break: break-all;
            &.font-mono {
              font-family: monospace;
              color: #dc2626;
              font-weight: 600;
            }
          }

          &.hint-row {
            margin-top: 6px;
            padding-top: 6px;
            border-top: 1px dashed #e2e8f0;
            .meta-label {
              color: #0284c7;
            }
            .meta-value {
              color: #0369a1;
            }
          }
        }
      }

      .retry-countdown-alert {
        display: flex;
        align-items: center;
        gap: 8px;
        padding: 8px 12px;
        background: #eff6ff;
        color: #1d4ed8;
        border-radius: 6px;
        font-size: 13px;
        border: 1px solid #dbeafe;
      }

      .max-retry-alert {
        padding: 8px 12px;
        background: #fef2f2;
        color: #991b1b;
        border-radius: 6px;
        font-size: 13px;
        border: 1px solid #fee2e2;
        line-height: 1.4;
      }
    }
  }

  .submit-error-actions {
    display: flex;
    justify-content: flex-end;
    gap: 12px;
    width: 100%;
  }
}

:deep(.termination-dialog) {
  border-radius: 14px;
  overflow: hidden;

  .el-dialog__header {
    background: #fff7ed;
    padding: 16px 20px;
    margin-right: 0;
    border-bottom: 1px solid #fed7aa;

    .el-dialog__title {
      font-size: 15px;
      font-weight: 700;
      color: #c2410c;
      letter-spacing: 0.3px;
    }
  }

  .termination-dialog-body {
    display: flex;
    gap: 16px;
    padding: 10px 0;

    .term-big-icon {
      font-size: 44px;
      flex-shrink: 0;
      &.icon-danger {
        color: #ef4444;
      }
      &.icon-warning {
        color: #f97316;
      }
    }

    .term-dialog-content {
      flex: 1;

      .term-heading {
        font-size: 16px;
        font-weight: 700;
        color: #1e293b;
        margin: 0 0 6px;
      }

      .term-desc {
        font-size: 14px;
        color: #475569;
        line-height: 1.5;
        margin: 0 0 12px;
      }

      .term-meta-box {
        background: #f8fafc;
        border: 1px solid #e2e8f0;
        border-radius: 8px;
        padding: 10px 12px;
        margin-bottom: 12px;
        font-size: 13px;

        .meta-row {
          display: flex;
          gap: 8px;
          margin-bottom: 4px;
          &:last-child {
            margin-bottom: 0;
          }

          .meta-label {
            color: #64748b;
            font-weight: 600;
            min-width: 110px;
          }

          .meta-value {
            color: #1e293b;
            &.font-semibold {
              font-weight: 600;
            }
            &.font-mono {
              font-family: monospace;
            }
            &.text-xs {
              font-size: 12px;
              color: #64748b;
            }
          }
        }
      }

      .submitting-status {
        display: flex;
        align-items: center;
        gap: 8px;
        padding: 8px 12px;
        background: #eff6ff;
        color: #1d4ed8;
        border-radius: 6px;
        font-size: 13px;
        border: 1px solid #dbeafe;
      }

      .submitted-success-status {
        display: flex;
        align-items: center;
        gap: 8px;
        padding: 8px 12px;
        background: #f0fdf4;
        color: #15803d;
        border-radius: 6px;
        font-size: 13px;
        border: 1px solid #bbf7d0;

        .success-icon {
          font-size: 16px;
          color: #16a34a;
        }
      }
    }
  }

  .termination-actions {
    width: 100%;
    .confirm-term-btn {
      width: 100%;
      font-weight: 700;
    }
  }
}
</style>
