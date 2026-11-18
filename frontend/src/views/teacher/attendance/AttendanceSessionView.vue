<template>
  <div v-loading="loading" class="attendance-session-view">
    <PageHeader
      :title="session ? `Buổi #${session.sessionNo}/${session.totalSessions ?? '?'}: ${session.title}` : 'Đang tải buổi điểm danh...'"
      :description="sessionMetaDescription"
    >
      <template #actions>
        <!-- Nút quay lại trang danh sách điểm danh -->
        <el-button
          plain
          @click="router.push('/attendance')"
        >
          <el-icon><Back /></el-icon>
          <span>Danh sách điểm danh</span>
        </el-button>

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

      <!-- Banner cảnh báo còn ô trống ở OPEN hoặc REVIEW (BA-T1 / NEW-019) -->
      <div v-if="session.status !== 'FINALIZED' && stats.pending > 0" class="pending-warning-banner">
        <el-icon class="banner-icon"><WarningFilled /></el-icon>
        <div class="banner-body">
          <div class="banner-title">
            Còn <strong>{{ stats.pending }}</strong> sinh viên đang ở trạng thái chờ xử lý (PENDING)!
          </div>
          <div class="banner-desc">
            Quy định hệ thống: Vui lòng chọn trạng thái (Có mặt / Trễ / Phép / Vắng) cho tất cả sinh viên PENDING trước khi Chốt buổi.
          </div>
        </div>
        <div class="banner-actions">
          <el-button size="small" type="primary" @click="openBatchResolveDialog('PRESENT')">
            Duyệt nhanh {{ stats.pending }} SV chờ xử lý
          </el-button>
          <el-button size="small" type="success" plain @click="openBatchResolveDialog('PRESENT')">
            Tất cả Có mặt
          </el-button>
          <el-button size="small" type="warning" plain @click="openBatchResolveDialog('LATE')">
            Tất cả Đi trễ
          </el-button>
          <el-button size="small" type="danger" plain @click="openBatchResolveDialog('UNEXCUSED')">
            Tất cả Vắng KP
          </el-button>
        </div>
      </div>

      <!-- 2 Cột: Trái QrCard, Phải Bảng Live -->
      <div class="attendance-main-grid">
        <div class="grid-left">
          <RotatingQrCard
            v-if="qrDetails"
            :join-url="qrDetails.joinUrl || joinUrl"
            :join-code="qrDetails.joinCode || session.joinCode"
            :rotating="Boolean(qrDetails.rotating)"
            :rotate-seconds="qrDetails.rotateSeconds || 30"
            :subject-name="qrDetails.subjectName || session.subjectName"
            :class-name="qrDetails.className || session.className"
            :room-label="qrDetails.roomLabel || session.roomLabel"
            :qr-url-warning="qrDetails.warning || qrDetails.qrUrlWarning"
            @refresh="refreshQrDetails"
            @present="$router.push(`/attendance/${session.id}/present`)"
          />
          <QrCard
            v-else
            :joinUrl="joinUrl"
            :joinCode="session.joinCode || '------'"
            :status="session.status"
            :showPresent="session.status === 'OPEN'"
            @present="$router.push(`/attendance/${session.id}/present`)"
          />

          <GeoStatsChart
            :stats="geoStats"
            :current-radius-m="session.geoRadiusM"
            @apply-radius="handleApplyRecommendedRadius"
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

              <el-table-column label="Vị trí & Thiết bị" width="210">
                <template #default="{ row }">
                  <div class="geo-status-cell">
                    <span v-if="row.flags && row.flags.includes('OUT_OF_RANGE')" class="text-orange">
                      ⚠️ Ngoài phạm vi ({{ row.distanceM }}m)
                    </span>
                    <span v-else-if="row.flags && row.flags.includes('DESKTOP_NO_GPS')" class="text-yellow">
                      💻 Máy tính chờ duyệt
                    </span>
                    <span v-else-if="row.flags && row.flags.includes('NO_GPS')" class="text-muted">
                      ❌ Không có GPS
                    </span>
                    <span v-else-if="row.flags && row.flags.includes('LOW_ACCURACY')" class="text-yellow">
                      ⚠️ Sai số GPS lớn
                    </span>
                    <span v-else-if="row.distanceM != null" class="text-success">
                      ✓ Hợp lệ ({{ row.distanceM }}m)
                    </span>
                    <span v-else class="text-muted">
                      {{ row.source === 'AUTO_ABSENT' ? 'Tự động vắng' : 'Thủ công' }}
                    </span>

                    <div style="margin-top: 3px; display: flex; flex-wrap: wrap; gap: 4px;">
                      <el-tag v-if="row.deviceClass" size="small" type="info">{{ row.deviceClass }}</el-tag>
                      <el-tag
                        v-if="row.faceStatus"
                        size="small"
                        :type="row.faceStatus === 'VERIFIED' || row.faceStatus === 'ENROLLED' ? 'success' : (row.faceStatus === 'EXEMPT' || row.faceStatus === 'UNAVAILABLE' ? 'info' : 'warning')"
                      >
                        Mặt: {{ row.faceStatus === 'UNAVAILABLE' ? 'Tạm ngưng' : row.faceStatus }}
                      </el-tag>
                    </div>

                    <span v-if="row.flags && row.flags.includes('DEVICE_DUP')" class="dup-badge">
                      Trùng thiết bị!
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

    <!-- Modal Duyệt Nhanh Hàng Loạt PENDING (BA-T1 / NEW-019) -->
    <el-dialog
      v-model="batchResolveModalVisible"
      :title="`Duyệt hàng loạt ${stats.pending} sinh viên chờ xử lý (PENDING)`"
      width="500px"
      destroy-on-close
    >
      <el-form label-position="top">
        <el-form-item label="Chuyển tất cả bản ghi PENDING sang trạng thái *" required>
          <el-radio-group v-model="batchResolveForm.targetStatus" size="default">
            <el-radio-button value="PRESENT">Có mặt (PRESENT)</el-radio-button>
            <el-radio-button value="LATE">Đi trễ (LATE)</el-radio-button>
            <el-radio-button value="EXCUSED">Có phép (EXCUSED)</el-radio-button>
            <el-radio-button value="UNEXCUSED">Vắng KP (UNEXCUSED)</el-radio-button>
          </el-radio-group>
        </el-form-item>

        <el-form-item label="Gợi ý lý do nhanh (bấm để chọn)">
          <div style="display: flex; flex-wrap: wrap; gap: 6px;">
            <el-tag
              v-for="preset in batchReasonPresets"
              :key="preset"
              effect="plain"
              style="cursor: pointer;"
              @click="batchResolveForm.note = preset"
            >
              + {{ preset }}
            </el-tag>
          </div>
        </el-form-item>

        <el-form-item label="Lý do xử lý hàng loạt (lưu vào Audit Log) *" required>
          <el-input
            v-model="batchResolveForm.note"
            type="textarea"
            :rows="2"
            placeholder="Nhập lý do duyệt hàng loạt..."
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="batchResolveModalVisible = false">Huỷ</el-button>
        <el-button type="primary" :loading="batchResolving" @click="submitBatchResolve">
          Xác nhận xử lý ({{ stats.pending }} SV)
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

        <!-- Điền nhanh toạ độ chuẩn trường & đồng bộ từ điện thoại quét -->
        <div class="geo-presets-bar">
          <span class="preset-label">Toạ độ chuẩn &amp; Đồng bộ nhanh:</span>
          <div class="preset-buttons">
            <el-button type="success" size="small" plain @click="setEautLocation">
              🏫 Cơ sở ĐH Công nghệ Đông Á (EAUT)
            </el-button>
            <el-button
              v-if="latestScanCoords"
              type="primary"
              size="small"
              plain
              @click="syncFromLatestScan"
            >
              📱 Lấy từ điện thoại vừa quét (±{{ Math.round(latestScanCoords.accuracyM || 0) }}m)
            </el-button>
          </div>
        </div>

        <div class="geo-action-btn">
          <el-button type="primary" :loading="geoDetecting" @click="detectCurrentLocation">
            <el-icon><Location /></el-icon> Lấy vị trí từ thiết bị của tôi (GPS)
          </el-button>
          <span v-if="geoAccuracy !== null" class="accuracy-tag" :class="{ 'accuracy-warn': geoAccuracy > 50 }">
            Sai số thiết bị: ~{{ Math.round(geoAccuracy) }}m
          </span>
        </div>

        <div v-if="geoAccuracy !== null && geoAccuracy > 50" class="laptop-gps-alert">
          ⚠️ <strong>Bạn đang dùng Máy tính / Laptop (không có chip GPS vệ tinh):</strong>
          Vị trí ước tính qua Wi-Fi bị lệch ~{{ Math.round(geoAccuracy) }}m.
          Bạn nên bấm nút <strong>"🏫 Cơ sở ĐH Công nghệ Đông Á (EAUT)"</strong> hoặc <strong>"📱 Lấy từ điện thoại vừa quét"</strong> để toạ độ chuẩn xác nhất!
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
import { ref, computed, watch, onMounted, onUnmounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import PageHeader from '@/components/ui/PageHeader.vue';
import StatCard from '@/components/ui/StatCard.vue';
import QrCard from '@/components/ui/QrCard.vue';
import RotatingQrCard from '@/components/ui/RotatingQrCard.vue';
import GeoStatsChart from '@/components/ui/GeoStatsChart.vue';
import DataTable from '@/components/ui/DataTable.vue';
import {
  FullScreen, Check, Lock, Unlock, WarningFilled, Plus,
  VideoPlay, RefreshRight, Delete, Download, ArrowDown,
  Document, DocumentCopy, Tickets, Location, DataAnalysis, Back
} from '@element-plus/icons-vue';
import { ElMessage, ElMessageBox, ElNotification } from 'element-plus';
import {
  attendanceApi,
  type AttendanceSessionDto,
  type AttendanceRecordDto,
  type AttendanceSummaryResponse,
  type SessionQrResponse
} from '@/api/attendance';
import { geoStatsApi, type GeoStatsResponse } from '@/api/face';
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
const qrDetails = ref<SessionQrResponse | null>(null);
const geoStats = ref<GeoStatsResponse | null>(null);
const newlyAddedIds = ref<Set<number>>(new Set());

async function refreshQrDetails() {
  if (!session.value || session.value.status !== 'OPEN') return;
  try {
    const res = await attendanceApi.getQrInfo(sessionId);
    qrDetails.value = res.data;
  } catch {
    // ignore
  }
}

async function refreshGeoStats() {
  try {
    const res = await geoStatsApi.getSessionGeoStats(sessionId);
    geoStats.value = res.data;
  } catch {
    // ignore
  }
}

async function handleApplyRecommendedRadius(radiusM: number) {
  if (!session.value) return;
  try {
    const res = await attendanceApi.updateLocation(sessionId, {
      geoRadiusM: radiusM,
      geoLat: session.value.geoLat,
      geoLng: session.value.geoLng,
    });
    session.value = res.data;
    ElMessage.success(`Đã áp dụng bán kính ${radiusM}m`);
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể cập nhật bán kính');
  }
}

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
  if (qrDetails.value?.joinUrl) return qrDetails.value.joinUrl;
  if (session.value?.qrToken) {
    return `${window.location.origin}/a/${session.value.qrToken}`;
  }
  return '';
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
      if (event.data.status === 'OPEN') {
        refreshQrDetails();
      }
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
  } else if (event.type === 'FACE_ALERT') {
    const data = event.data;
    if (data) {
      ElNotification({
        title: `Cảnh báo khuôn mặt: ${data.studentCode || ''}`,
        message: data.message || `Sinh viên ${data.fullName || ''} xác thực khuôn mặt không khớp!`,
        type: 'error',
        duration: 6000
      });
    }
  } else if (event.type === 'DEVICE_ALERT') {
    const data = event.data;
    if (data) {
      ElNotification({
        title: `Cảnh báo thiết bị: ${data.studentCode || ''}`,
        message: data.message || `Sinh viên ${data.fullName || ''} điểm danh trên thiết bị mới`,
        type: 'warning',
        duration: 5000
      });
    }
  }
}

watch(
  () => session.value?.status,
  (newStatus) => {
    if (newStatus === 'OPEN') {
      refreshQrDetails();
    }
  }
);

async function loadData() {
  loading.value = true;
  try {
    const [sessRes, recRes] = await Promise.all([
      attendanceApi.getSession(sessionId),
      attendanceApi.getRecords(sessionId)
    ]);
    session.value = sessRes.data;
    records.value = recRes.data;
    await Promise.all([refreshQrDetails(), refreshGeoStats()]);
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
    await refreshQrDetails();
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

// Tìm toạ độ của sinh viên / điện thoại vừa quét gần nhất để cho phép giảng viên đồng bộ nhanh
const latestScanCoords = computed(() => {
  const found = records.value.find((r: any) => r.lat != null && r.lng != null);
  if (found) {
    return {
      lat: Number(found.lat),
      lng: Number(found.lng),
      accuracyM: found.accuracyM ? Number(found.accuracyM) : null,
      studentName: found.fullName || found.studentCode,
    };
  }
  return null;
});

function setEautLocation() {
  locationForm.value.geoLat = 21.052725;
  locationForm.value.geoLng = 105.738105;
  locationForm.value.geoRadiusM = 50;
  geoAccuracy.value = 15;
  ElMessage.success('Đã áp dụng toạ độ chuẩn Cơ sở Trịnh Văn Bô - ĐH Công nghệ Đông Á (EAUT)');
}

function syncFromLatestScan() {
  if (!latestScanCoords.value) return;
  locationForm.value.geoLat = latestScanCoords.value.lat;
  locationForm.value.geoLng = latestScanCoords.value.lng;
  locationForm.value.geoRadiusM = 50;
  geoAccuracy.value = latestScanCoords.value.accuracyM || 16;
  ElMessage.success(`Đã lấy toạ độ chuẩn từ điện thoại của ${latestScanCoords.value.studentName} (Sai số ±${Math.round(latestScanCoords.value.accuracyM || 16)}m)`);
}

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
      if (pos.coords.accuracy > 50) {
        locationForm.value.geoRadiusM = Math.max(locationForm.value.geoRadiusM, 100);
        ElMessage.warning(`Vị trí ước tính từ máy tính có sai số ~${Math.round(pos.coords.accuracy)}m. Nên dùng nút Cơ sở EAUT hoặc Điện thoại.`);
      } else {
        ElMessage.success(`Đã lấy vị trí thành công (sai số ~${Math.round(pos.coords.accuracy)}m)`);
      }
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
    ElMessage.success('Đã lưu toạ độ và tự động tính lại khoảng cách điểm danh cho cả lớp!');
    await loadData();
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
    await refreshQrDetails();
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

const batchResolveModalVisible = ref(false);
const batchResolving = ref(false);
const batchResolveForm = ref({
  targetStatus: 'PRESENT' as 'PRESENT' | 'LATE' | 'EXCUSED' | 'UNEXCUSED',
  note: 'Có mặt tại lớp, sóng GPS phòng học yếu',
});
const batchReasonPresets = [
  'Có mặt tại lớp, sóng GPS phòng học yếu',
  'Giảng viên điểm danh xác nhận trực tiếp tại lớp',
  'Sinh viên dùng laptop tại phòng máy thực hành',
  'Quét ngoài phạm vi / không có mặt tại phòng học',
];

function openBatchResolveDialog(defaultStatus: 'PRESENT' | 'LATE' | 'EXCUSED' | 'UNEXCUSED' = 'PRESENT') {
  batchResolveForm.value.targetStatus = defaultStatus;
  if (defaultStatus === 'UNEXCUSED') {
    batchResolveForm.value.note = 'Quét ngoài phạm vi / không có mặt tại phòng học';
  } else {
    batchResolveForm.value.note = 'Có mặt tại lớp, sóng GPS phòng học yếu';
  }
  batchResolveModalVisible.value = true;
}

async function submitBatchResolve() {
  const note = batchResolveForm.value.note.trim();
  if (!note) {
    ElMessage.warning('Vui lòng nhập lý do xử lý hàng loạt');
    return;
  }
  batchResolving.value = true;
  try {
    const res = await attendanceApi.batchResolvePending(sessionId, {
      targetStatus: batchResolveForm.value.targetStatus,
      note,
    });
    const updatedList = res.data || [];
    const updatedMap = new Map(updatedList.map((u) => [u.id, u]));
    records.value = records.value.map((r) => updatedMap.get(r.id) || r);
    batchResolveModalVisible.value = false;
    ElMessage.success(
      `Đã duyệt hàng loạt ${updatedList.length} sinh viên PENDING -> ${getStatusLabel(batchResolveForm.value.targetStatus)}`
    );
  } catch (err: any) {
    ElMessage.error(err.response?.data?.message || err.message || 'Lỗi khi xử lý hàng loạt');
  } finally {
    batchResolving.value = false;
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

let attendancePollTimer: any = null;

async function pollRecordsBackground() {
  if (!session.value || session.value.status !== 'OPEN' || document.visibilityState === 'hidden') return;
  try {
    const recRes = await attendanceApi.getRecords(sessionId);
    if (recRes?.data) {
      records.value = recRes.data;
    }
  } catch {
    // silent background poll
  }
}

onMounted(async () => {
  await loadData();
  connect();
  // P4: Tự động cập nhật danh sách điểm danh 3s một lần khi buổi đang mở
  attendancePollTimer = setInterval(pollRecordsBackground, 3000);

  // Từ danh sách / tạo buổi mới: tự mở hộp thoại đặt vị trí nếu buổi cần GPS mà chưa có toạ độ
  if (route.query.setLocation && session.value && session.value.status !== 'FINALIZED') {
    if (session.value.geoRequired && !hasLocation.value) {
      openLocationDialog();
    }
    router.replace({ path: route.path });
  }
});

onUnmounted(() => {
  if (attendancePollTimer) clearInterval(attendancePollTimer);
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
  white-space: nowrap;
  flex-shrink: 0;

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

.attendance-main-grid {
  display: grid;
  grid-template-columns: minmax(340px, 380px) 1fr;
  gap: 20px;
  align-items: start;

  @media (max-width: 1024px) {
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

  .geo-presets-bar {
    background: #f8fafc;
    border: 1px solid #e2e8f0;
    border-radius: 8px;
    padding: 10px 12px;
    margin-bottom: 12px;
    display: flex;
    flex-direction: column;
    gap: 8px;

    .preset-label {
      font-size: 12.5px;
      font-weight: 600;
      color: #334155;
    }

    .preset-buttons {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
    }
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

    &.accuracy-warn {
      color: #b45309;
      font-weight: 600;
    }
  }

  .laptop-gps-alert {
    margin-top: 10px;
    padding: 10px 12px;
    background: #fffbeb;
    border: 1px solid #fde68a;
    border-radius: 8px;
    font-size: 12.5px;
    color: #92400e;
    line-height: 1.5;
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
