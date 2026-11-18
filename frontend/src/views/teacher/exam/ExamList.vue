<template>
  <div class="exam-list-view">
    <PageHeader
      title="Quản lý Bài thi & Giám sát"
      description="Soạn đề thi trắc nghiệm & tự luận, xuất bản phòng thi, cấu hình toạ độ GPS và giám sát làm bài trực tiếp"
    >
      <template #actions>
        <el-button type="success" class="cta-create-btn" @click="openCreateModal">
          <el-icon><Plus /></el-icon>
          <span>＋ Tạo bài thi mới</span>
        </el-button>
      </template>
    </PageHeader>

    <div class="content-body">
      <!-- KPI StatCards (Fiori gradients) -->
      <div class="kpi-banner">
        <StatCard
          variant="gradient"
          gradientType="green"
          label="Tổng số bài thi"
          :value="stats.total"
          subLabel="Đã khởi tạo"
        />
        <StatCard
          variant="gradient"
          gradientType="cyan"
          label="Đang xuất bản"
          :value="stats.published"
          subLabel="Sẵn sàng hoặc đang thi"
        />
        <StatCard
          variant="gradient"
          gradientType="orange"
          label="Bản nháp (DRAFT)"
          :value="stats.draft"
          subLabel="Đang soạn câu hỏi"
        />
        <StatCard
          variant="gradient"
          gradientType="violet"
          label="Trắc nghiệm / Tự luận"
          :value="`${stats.mcq} / ${stats.essay}`"
          subLabel="Hình thức thi"
        />
      </div>

      <!-- Filters Toolbar -->
      <div class="filter-toolbar">
        <div class="filter-left">
          <el-select
            v-model="selectedCourseSectionId"
            placeholder="Lọc theo Lớp học phần"
            clearable
            style="width: 320px"
            @change="loadExams"
          >
            <el-option
              v-for="cs in courseSections"
              :key="cs.id"
              :label="`${cs.subjectName || 'Môn học'} - ${cs.className || ''} (${cs.term})`"
              :value="cs.id"
            />
          </el-select>

          <el-select
            v-model="statusFilter"
            placeholder="Trạng thái"
            style="width: 170px"
            @change="loadExams"
          >
            <el-option label="Tất cả trạng thái" value="ALL" />
            <el-option label="Bản nháp (DRAFT)" value="DRAFT" />
            <el-option label="Đã xuất bản (PUBLISHED)" value="PUBLISHED" />
            <el-option label="Đang thi (RUNNING)" value="RUNNING" />
            <el-option label="Đã kết thúc (ENDED)" value="ENDED" />
            <el-option label="Đang chấm (GRADING)" value="GRADING" />
            <el-option label="Đã chốt / Hoàn thành (FINALIZED)" value="FINALIZED" />
          </el-select>
        </div>

        <div class="filter-right">
          <el-input
            v-model="searchKeyword"
            placeholder="Tìm theo tiêu đề bài thi..."
            clearable
            prefix-icon="Search"
            style="width: 280px"
            @input="handleSearchDebounce"
          />
        </div>
      </div>

      <!-- Exams DataTable -->
      <DataTable
        :loading="loading"
        :total="exams.length"
        :itemsCount="exams.length"
        :showTotal="true"
      >
        <el-table :data="exams" style="width: 100%" stripe empty-text="Chưa có bài thi nào">
          <el-table-column prop="title" label="Tiêu đề bài thi" min-width="240">
            <template #default="{ row }">
              <div class="exam-title-cell">
                <span class="exam-title-text" @click="$router.push(`/exams/${row.id}/edit`)">
                  {{ row.title }}
                </span>
                <span v-if="row.description" class="exam-desc-text">
                  {{ row.description }}
                </span>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="Lớp học phần" min-width="200">
            <template #default="{ row }">
              <div class="cs-info">
                <strong>{{ row.subjectName || row.courseSectionName || 'Chưa liên kết' }}</strong>
                <span v-if="row.className" class="class-sub">{{ row.className }}</span>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="Hình thức" width="130" align="center">
            <template #default="{ row }">
              <el-tag
                :type="row.type === 'MCQ' ? 'primary' : 'warning'"
                effect="plain"
                class="type-tag"
              >
                {{ row.type === 'MCQ' ? 'Trắc nghiệm' : 'Tự luận' }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column label="Thời lượng" width="110" align="center">
            <template #default="{ row }">
              <span class="tabular-nums">{{ row.durationMinutes }} phút</span>
            </template>
          </el-table-column>

          <el-table-column label="Câu hỏi" width="100" align="center">
            <template #default="{ row }">
              <el-tag size="small" type="info">
                {{ row.questionCount }} câu
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column label="Định vị GPS" width="130" align="center">
            <template #default="{ row }">
              <span v-if="row.geoRequired" class="gps-badge gps-badge--on">
                <el-icon><Location /></el-icon> {{ row.geoRadiusM }}m
              </span>
              <span v-else class="gps-badge gps-badge--off">
                Không bật
              </span>
            </template>
          </el-table-column>

          <el-table-column label="Trạng thái" width="170" align="center">
            <template #default="{ row }">
              <span class="status-pill" :class="getStatusPillClass(row.status)">
                <span class="status-pill__dot"></span>
                {{ getStatusLabel(row.status, row.resultsReleased) }}
              </span>
            </template>
          </el-table-column>

          <el-table-column label="Hành động" width="300" fixed="right" align="center">
            <template #default="{ row }">
              <div class="row-actions">
                <!-- Soạn đề / Xem đề button -->
                <el-button
                  size="small"
                  :type="row.status === 'DRAFT' ? 'primary' : 'info'"
                  plain
                  @click="$router.push(`/exams/${row.id}/edit`)"
                >
                  <el-icon><EditPen v-if="row.status === 'DRAFT'" /><View v-else /></el-icon>
                  {{ row.status === 'DRAFT' ? 'Soạn đề' : 'Xem đề' }}
                </el-button>

                <!-- QR code button if published -->
                <el-button
                  v-if="row.status === 'PUBLISHED' || row.status === 'RUNNING'"
                  size="small"
                  plain
                  @click="openQrModal(row)"
                >
                  <el-icon><FullScreen /></el-icon>
                  QR
                </el-button>

                <!-- Publish / Unpublish button -->
                <el-button
                  v-if="row.status === 'DRAFT'"
                  size="small"
                  type="success"
                  @click="openPublishModal(row)"
                >
                  Xuất bản
                </el-button>

                <el-button
                  v-if="row.status === 'PUBLISHED'"
                  size="small"
                  type="warning"
                  plain
                  @click="handleUnpublish(row)"
                >
                  Thu hồi
                </el-button>

                <!-- Vào phòng thi button when RUNNING -->
                <el-button
                  v-if="row.status === 'RUNNING'"
                  size="small"
                  type="primary"
                  @click="$router.push(`/exams/${row.id}/room`)"
                >
                  <el-icon><Monitor /></el-icon>
                  Phòng thi
                </el-button>

                <!-- Chấm điểm button if ended or grading -->
                <el-button
                  v-else-if="row.status === 'ENDED' || row.status === 'GRADING'"
                  size="small"
                  type="success"
                  plain
                  @click="$router.push(`/exams/${row.id}/grading`)"
                >
                  <el-icon><Check /></el-icon>
                  Chấm điểm
                </el-button>

                <!-- Đã chốt điểm / Đã hoàn thành button when finalized -->
                <el-tooltip
                  v-else-if="row.status === 'FINALIZED'"
                  :content="row.resultsReleased ? 'Bài thi đã chốt điểm & công bố kết quả. Bấm để xem bảng điểm' : 'Bài thi đã chốt điểm (chưa công bố kết quả). Bấm để xem hoặc công bố'"
                  placement="top"
                >
                  <el-button
                    size="small"
                    :type="row.resultsReleased ? 'success' : 'info'"
                    plain
                    @click="$router.push(`/exams/${row.id}/grading`)"
                  >
                    <el-icon><CircleCheck /></el-icon>
                    {{ row.resultsReleased ? 'Đã hoàn thành' : 'Đã chốt điểm' }}
                  </el-button>
                </el-tooltip>

                <!-- More dropdown -->
                <el-dropdown trigger="click">
                  <el-button size="small" circle text>
                    <el-icon><MoreFilled /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item @click="openEditModal(row)">
                        <el-icon><Setting /></el-icon> Cài đặt bài thi
                      </el-dropdown-item>
                      <el-dropdown-item @click="$router.push(`/exams/${row.id}/edit`)">
                        <el-icon><View /></el-icon> Xem trước kiểu SV
                      </el-dropdown-item>
                      <el-dropdown-item
                        v-if="row.status === 'PUBLISHED' || row.status === 'RUNNING'"
                        @click="$router.push(`/exams/${row.id}/room`)"
                      >
                        <el-icon><Monitor /></el-icon> Phòng thi trực tiếp
                      </el-dropdown-item>
                      <el-dropdown-item
                        v-if="row.status === 'RUNNING' || row.status === 'ENDED' || row.status === 'GRADING'"
                        @click="$router.push(`/exams/${row.id}/grading`)"
                      >
                        <el-icon><Check /></el-icon> Chấm điểm &amp; Báo cáo
                      </el-dropdown-item>
                      <el-dropdown-item
                        v-else-if="row.status === 'FINALIZED'"
                        @click="$router.push(`/exams/${row.id}/grading`)"
                      >
                        <el-icon><CircleCheck /></el-icon> Xem kết quả &amp; Báo cáo
                      </el-dropdown-item>
                      <el-dropdown-item
                        v-if="row.status === 'DRAFT'"
                        divided
                        style="color: var(--c-danger)"
                        @click="handleDeleteExam(row)"
                      >
                        <el-icon><Delete /></el-icon> Xoá bài thi
                      </el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </DataTable>
    </div>

    <!-- Modal Tạo / Sửa Cài Đặt Bài Thi -->
    <el-dialog
      v-model="examModalVisible"
      :title="isEditing ? 'Cập nhật cài đặt bài thi' : 'Tạo bài thi mới'"
      width="640px"
      destroy-on-close
    >
      <el-form
        ref="examFormRef"
        :model="examForm"
        :rules="examRules"
        label-position="top"
      >
        <el-form-item v-if="!isEditing" label="Lớp học phần" prop="courseSectionId">
          <el-select
            v-model="examForm.courseSectionId"
            placeholder="Chọn lớp học phần"
            style="width: 100%"
            @change="handleCourseSectionChange"
          >
            <el-option
              v-for="cs in courseSections"
              :key="cs.id"
              :label="`${cs.subjectName || 'Môn học'} - ${cs.className || ''} (${cs.term})`"
              :value="cs.id"
            />
          </el-select>
        </el-form-item>

        <el-form-item label="Tiêu đề bài thi" prop="title">
          <el-input v-model="examForm.title" placeholder="VD: Kiểm tra giữa kỳ Lập trình Web" />
        </el-form-item>

        <el-form-item label="Mô tả / Ghi chú cho sinh viên">
          <el-input
            v-model="examForm.description"
            type="textarea"
            rows="2"
            placeholder="VD: Đề thi gồm 30 câu trắc nghiệm. Không được mở tab khác trong lúc làm bài."
          />
        </el-form-item>

        <div class="form-row-3">
          <el-form-item label="Hình thức" prop="type">
            <el-select v-model="examForm.type" style="width: 100%">
              <el-option label="Trắc nghiệm (MCQ)" value="MCQ" />
              <el-option label="Tự luận (ESSAY)" value="ESSAY" />
            </el-select>
          </el-form-item>

          <el-form-item label="Thời gian làm bài (phút)" prop="durationMinutes">
            <el-input-number v-model="examForm.durationMinutes" :min="1" :max="360" style="width: 100%" />
          </el-form-item>

          <el-form-item label="Thang điểm tối đa" prop="maxScore">
            <el-input-number v-model="examForm.maxScore" :min="1" :max="100" :precision="1" style="width: 100%" />
          </el-form-item>
        </div>

        <el-divider content-position="left">Cấu hình Bảo mật & Chống gian lận</el-divider>

        <div class="checkbox-grid">
          <el-checkbox v-model="examForm.shuffleQuestions">
            Xáo trộn thứ tự câu hỏi (Fisher-Yates)
          </el-checkbox>
          <el-checkbox v-model="examForm.shuffleOptions">
            Xáo trộn thứ tự các đáp án
          </el-checkbox>
          <el-checkbox v-model="examForm.requireFullscreen">
            Bắt buộc bật chế độ toàn màn hình
          </el-checkbox>
          <el-checkbox v-model="examForm.answersHidden">
            Bảo mật: Ẩn đáp án đúng trên giao diện GV
          </el-checkbox>
          <el-checkbox v-model="examForm.showScoreImmediately">
            Hiện điểm trắc nghiệm ngay sau khi nộp
          </el-checkbox>
          <el-checkbox v-model="examForm.countSoftEvents">
            Tính cả sự kiện mềm (blur, phím tắt) vào vi phạm
          </el-checkbox>
        </div>

        <div class="form-row-2" style="margin-top: 12px;">
          <el-form-item label="Số lần vi phạm tối đa cho phép">
            <el-input-number v-model="examForm.maxViolations" :min="1" :max="10" style="width: 100%" />
          </el-form-item>
          <el-form-item label="Cho phép vào muộn tối đa (phút)">
            <el-input-number v-model="examForm.lateJoinMinutes" :min="0" :max="30" style="width: 100%" />
          </el-form-item>
        </div>

        <el-divider content-position="left">Định vị GPS phòng thi (Geofence)</el-divider>

        <el-form-item>
          <el-checkbox v-model="examForm.geoRequired">
            Bắt buộc sinh viên phải ở đúng phòng thi (kiểm tra GPS lúc vào thi)
          </el-checkbox>
        </el-form-item>

        <div v-if="examForm.geoRequired" class="geo-config-box">
          <div style="margin-bottom: 12px; display: flex; gap: 8px; flex-wrap: wrap; align-items: center;">
            <el-button size="small" type="success" plain @click="setEautLocation">
              🏫 Cơ sở ĐH Công nghệ Đông Á (EAUT)
            </el-button>
            <el-button size="small" type="primary" plain @click="fetchCurrentLocation">
              <el-icon><Location /></el-icon>
              Lấy toạ độ vị trí của tôi
            </el-button>
          </div>

          <div class="form-row-2">
            <el-form-item label="Vĩ độ (Latitude) *">
              <el-input-number v-model="examForm.geoLat" :precision="6" :step="0.0001" :controls="false" style="width: 100%" placeholder="21.052725" />
            </el-form-item>
            <el-form-item label="Kinh độ (Longitude) *">
              <el-input-number v-model="examForm.geoLng" :precision="6" :step="0.0001" :controls="false" style="width: 100%" placeholder="105.738105" />
            </el-form-item>
          </div>

          <el-form-item :label="`Bán kính cho phép: ${examForm.geoRadiusM} mét`">
            <div style="display: flex; gap: 8px; margin-bottom: 8px;">
              <el-button size="small" :type="examForm.geoRadiusM === 20 ? 'primary' : ''" @click="examForm.geoRadiusM = 20">20m</el-button>
              <el-button size="small" :type="examForm.geoRadiusM === 30 ? 'primary' : ''" @click="examForm.geoRadiusM = 30">30m</el-button>
              <el-button size="small" :type="examForm.geoRadiusM === 50 ? 'primary' : ''" @click="examForm.geoRadiusM = 50">50m</el-button>
              <el-button size="small" :type="examForm.geoRadiusM === 100 ? 'primary' : ''" @click="examForm.geoRadiusM = 100">100m</el-button>
            </div>
            <el-slider v-model="examForm.geoRadiusM" :min="5" :max="500" :step="5" show-stops />
          </el-form-item>
        </div>

        <el-divider content-position="left">Phòng học, Thiết bị &amp; Xác thực Khuôn mặt</el-divider>

        <div class="form-row-2">
          <el-form-item label="Nhãn phòng học (Hiển thị chống vào nhầm phòng)">
            <el-input v-model="examForm.roomLabel" placeholder="VD: B1-302, Phòng máy 4" />
          </el-form-item>

          <el-form-item label="Chính sách máy tính (Laptop / PC)">
            <el-select v-model="examForm.desktopPolicy" style="width: 100%">
              <el-option label="Chờ giám thị duyệt (PENDING)" value="PENDING" />
              <el-option label="Nới lỏng sai số Wi-Fi (RELAXED)" value="RELAXED" />
              <el-option label="Chặn máy tính, chỉ cho điện thoại (BLOCK)" value="BLOCK" />
            </el-select>
          </el-form-item>
        </div>

        <div class="form-row-2">
          <el-form-item label="Cho phép nhập mã 6 số tại /join">
            <el-switch v-model="examForm.allowManualCode" />
          </el-form-item>

          <el-form-item label="Số lần chụp lại khuôn mặt giữa giờ">
            <el-input-number v-model="examForm.faceRecheckCount" :min="0" :max="3" />
          </el-form-item>
        </div>
      </el-form>

      <template #footer>
        <el-button @click="examModalVisible = false">Huỷ</el-button>
        <el-button type="success" :loading="savingExam" @click="handleSaveExam">
          {{ isEditing ? 'Lưu thay đổi' : 'Tạo bài thi' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- Modal Xuất Bản Bài Thi (Publish) -->
    <el-dialog
      v-model="publishModalVisible"
      title="Xuất bản bài thi"
      width="480px"
      destroy-on-close
    >
      <div v-if="targetExam" class="publish-dialog-body">
        <p>
          Bạn đang chuẩn bị xuất bản bài thi: <strong>{{ targetExam.title }}</strong> ({{ targetExam.questionCount }} câu hỏi).
        </p>
        <p class="publish-note">
          Sau khi xuất bản, bài thi sẽ được cấp mã QR và mã vào thi 6 số để sinh viên quét vào phòng thi.
        </p>

        <div v-if="targetExam.geoRequired" class="radius-selector-box">
          <div class="radius-label">
            Chọn bán kính GPS cho phòng thi: <strong>{{ publishRadiusM }} mét</strong>
          </div>
          <div class="radius-presets">
            <el-button
              v-for="r in [20, 30, 50, 100]"
              :key="r"
              size="small"
              :type="publishRadiusM === r ? 'primary' : 'default'"
              @click="publishRadiusM = r"
            >
              {{ r }}m
            </el-button>
          </div>
          <el-slider v-model="publishRadiusM" :min="5" :max="500" :step="5" />
        </div>
      </div>

      <template #footer>
        <el-button @click="publishModalVisible = false">Huỷ</el-button>
        <el-button type="success" :loading="publishing" @click="handleConfirmPublish">
          Xác nhận xuất bản
        </el-button>
      </template>
    </el-dialog>

    <!-- Modal Xem Mã QR Phòng Thi -->
    <el-dialog
      v-model="qrModalVisible"
      title="Mã QR & Mã vào phòng thi"
      width="440px"
      center
      destroy-on-close
    >
      <div v-if="qrInfo" class="qr-dialog-content">
        <div class="qr-canvas-wrapper">
          <canvas ref="qrCanvasRef"></canvas>
        </div>

        <div class="join-code-badge">
          <span class="code-label">MÃ PHÒNG THI</span>
          <span class="code-value tabular-nums">{{ qrInfo.joinCode }}</span>
        </div>

        <div class="join-url-box">
          <el-input v-model="qrInfo.joinUrl" readonly>
            <template #append>
              <el-button @click="copyJoinUrl">Sao chép</el-button>
            </template>
          </el-input>
        </div>
      </div>

      <template #footer>
        <el-button @click="qrModalVisible = false">Đóng</el-button>
        <el-button
          v-if="targetExam"
          type="primary"
          @click="$router.push(`/exams/${targetExam.id}/room`)"
        >
          <el-icon><Monitor /></el-icon>
          Vào phòng thi trực tiếp
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onActivated, nextTick } from 'vue';
import { useRouter } from 'vue-router';
import { copyToClipboard } from '@/utils/clipboard';
import PageHeader from '@/components/ui/PageHeader.vue';
import DataTable from '@/components/ui/DataTable.vue';
import StatCard from '@/components/ui/StatCard.vue';
import {
  Plus, EditPen, FullScreen, MoreFilled, Setting,
  View, Monitor, Delete, Location, Check, CircleCheck
} from '@element-plus/icons-vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { examApi, type ExamDto, type CreateExamRequest, type UpdateExamRequest, type ExamQrResponse } from '@/api/exam';
import { catalogApi, type CourseSectionItem } from '@/api/catalog';
import QRCode from 'qrcode';

const router = useRouter();

const loading = ref(false);
const exams = ref<ExamDto[]>([]);
const courseSections = ref<CourseSectionItem[]>([]);
const selectedCourseSectionId = ref<number | undefined>(undefined);
const statusFilter = ref('ALL');
const searchKeyword = ref('');

// KPI Stats
const stats = computed(() => {
  let published = 0;
  let draft = 0;
  let mcq = 0;
  let essay = 0;
  for (const e of exams.value) {
    if (e.status === 'PUBLISHED' || e.status === 'RUNNING') published++;
    if (e.status === 'DRAFT') draft++;
    if (e.type === 'MCQ') mcq++;
    else if (e.type === 'ESSAY') essay++;
  }
  return {
    total: exams.value.length,
    published,
    draft,
    mcq,
    essay,
  };
});

// Create / Edit Modal
const examModalVisible = ref(false);
const isEditing = ref(false);
const editingExamId = ref<number | null>(null);
const savingExam = ref(false);
const examFormRef = ref();

const examForm = ref({
  courseSectionId: undefined as number | undefined,
  title: '',
  description: '',
  type: 'MCQ' as 'MCQ' | 'ESSAY',
  durationMinutes: 45,
  maxScore: 10,
  shuffleQuestions: true,
  shuffleOptions: true,
  answersHidden: true,
  showScoreImmediately: true,
  requireFullscreen: true,
  maxViolations: 3,
  autoSubmitOnMax: false,
  countSoftEvents: false,
  lateJoinMinutes: 5,
  geoRequired: true,
  geoLat: undefined as number | undefined,
  geoLng: undefined as number | undefined,
  geoRadiusM: 20,
  geoMaxAccuracyM: 30,
  allowManualCode: true,
  roomLabel: '',
  desktopPolicy: 'PENDING',
  faceRecheckCount: 0,
});

const examRules = {
  courseSectionId: [{ required: true, message: 'Vui lòng chọn lớp học phần', trigger: 'change' }],
  title: [{ required: true, message: 'Vui lòng nhập tiêu đề bài thi', trigger: 'blur' }],
  durationMinutes: [{ required: true, message: 'Vui lòng nhập thời gian làm bài', trigger: 'blur' }],
};

// Publish Modal
const publishModalVisible = ref(false);
const targetExam = ref<ExamDto | null>(null);
const publishRadiusM = ref(20);
const publishing = ref(false);

// QR Modal
const qrModalVisible = ref(false);
const qrInfo = ref<ExamQrResponse | null>(null);
const qrCanvasRef = ref<HTMLCanvasElement | null>(null);

let searchTimeout: any = null;
function handleSearchDebounce() {
  clearTimeout(searchTimeout);
  searchTimeout = setTimeout(() => {
    loadExams();
  }, 300);
}

async function loadCourseSections() {
  try {
    const res = await catalogApi.getCourseSections();
    courseSections.value = res.data.items || [];
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi tải danh sách lớp học phần');
  }
}

async function loadExams() {
  loading.value = true;
  try {
    const res = await examApi.getExams(
      selectedCourseSectionId.value,
      statusFilter.value === 'ALL' ? undefined : statusFilter.value,
      searchKeyword.value || undefined
    );
    exams.value = res.data;
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi tải danh sách bài thi');
  } finally {
    loading.value = false;
  }
}

function openCreateModal() {
  isEditing.value = false;
  editingExamId.value = null;
  examForm.value = {
    courseSectionId: selectedCourseSectionId.value || (courseSections.value[0]?.id),
    title: '',
    description: '',
    type: 'MCQ',
    durationMinutes: 45,
    maxScore: 10,
    shuffleQuestions: true,
    shuffleOptions: true,
    answersHidden: true,
    showScoreImmediately: true,
    requireFullscreen: true,
    maxViolations: 3,
    autoSubmitOnMax: false,
    countSoftEvents: false,
    lateJoinMinutes: 5,
    geoRequired: true,
    geoLat: undefined,
    geoLng: undefined,
    geoRadiusM: 20,
    geoMaxAccuracyM: 30,
    allowManualCode: true,
    roomLabel: '',
    desktopPolicy: 'PENDING',
    faceRecheckCount: 0,
  };

  // Preset location from course section if available
  if (examForm.value.courseSectionId) {
    handleCourseSectionChange(examForm.value.courseSectionId);
  }

  examModalVisible.value = true;
}

function handleCourseSectionChange(_csId: number) {
  // Vị trí phòng thi do giảng viên tự đặt cho từng bài thi (không lấy từ lớp học phần)
}

function openEditModal(exam: ExamDto) {
  isEditing.value = true;
  editingExamId.value = exam.id;
  examForm.value = {
    courseSectionId: exam.courseSectionId,
    title: exam.title,
    description: exam.description || '',
    type: exam.type,
    durationMinutes: exam.durationMinutes,
    maxScore: exam.maxScore,
    shuffleQuestions: exam.shuffleQuestions,
    shuffleOptions: exam.shuffleOptions,
    answersHidden: exam.answersHidden,
    showScoreImmediately: exam.showScoreImmediately,
    requireFullscreen: exam.requireFullscreen,
    maxViolations: exam.maxViolations,
    autoSubmitOnMax: exam.autoSubmitOnMax,
    countSoftEvents: exam.countSoftEvents,
    lateJoinMinutes: exam.lateJoinMinutes,
    geoRequired: exam.geoRequired,
    geoLat: exam.geoLat,
    geoLng: exam.geoLng,
    geoRadiusM: exam.geoRadiusM || 20,
    geoMaxAccuracyM: exam.geoMaxAccuracyM || 30,
    allowManualCode: exam.allowManualCode ?? true,
    roomLabel: exam.roomLabel || '',
    desktopPolicy: exam.desktopPolicy || 'PENDING',
    faceRecheckCount: exam.faceRecheckCount ?? 0,
  };
  examModalVisible.value = true;
}

function setEautLocation() {
  examForm.value.geoLat = 21.052725;
  examForm.value.geoLng = 105.738105;
  examForm.value.geoRadiusM = Math.max(examForm.value.geoRadiusM || 30, 30);
  ElMessage.success('Đã áp dụng toạ độ chuẩn Cơ sở Trịnh Văn Bô - ĐH Công nghệ Đông Á (EAUT)');
}

function fetchCurrentLocation() {
  if (!navigator.geolocation) {
    ElMessage.warning('Trình duyệt không hỗ trợ định vị Geolocation');
    return;
  }
  navigator.geolocation.getCurrentPosition(
    (pos) => {
      examForm.value.geoLat = Number(pos.coords.latitude.toFixed(6));
      examForm.value.geoLng = Number(pos.coords.longitude.toFixed(6));
      const acc = Math.round(pos.coords.accuracy);
      if (acc > 40) {
        ElMessage.warning(`Vị trí từ Wi-Fi máy tính có sai số ~${acc}m. Bạn nên dùng nút "Cơ sở ĐH Công nghệ Đông Á (EAUT)" để chuẩn xác.`);
      } else {
        ElMessage.success('Đã lấy toạ độ GPS thành công');
      }
    },
    (err) => {
      ElMessage.error('Không thể lấy toạ độ GPS: ' + err.message);
    },
    { enableHighAccuracy: true, timeout: 10000 }
  );
}

async function handleSaveExam() {
  if (!examFormRef.value) return;
  await examFormRef.value.validate(async (valid: boolean) => {
    if (!valid) return;
    savingExam.value = true;
    try {
      if (isEditing.value && editingExamId.value) {
        await examApi.updateExam(editingExamId.value, examForm.value as UpdateExamRequest);
        ElMessage.success('Cập nhật cài đặt bài thi thành công');
      } else {
        const res = await examApi.createExam(examForm.value as CreateExamRequest);
        ElMessage.success('Tạo bài thi thành công! Chuyển tới trình soạn đề.');
        examModalVisible.value = false;
        router.push(`/exams/${res.data.id}/edit`);
        return;
      }
      examModalVisible.value = false;
      await loadExams();
    } catch (err: any) {
      ElMessage.error(err.message || 'Lỗi khi lưu bài thi');
    } finally {
      savingExam.value = false;
    }
  });
}

function openPublishModal(exam: ExamDto) {
  targetExam.value = exam;
  publishRadiusM.value = exam.geoRadiusM || 20;
  publishModalVisible.value = true;
}

async function handleConfirmPublish() {
  if (!targetExam.value) return;
  publishing.value = true;
  try {
    const res = await examApi.publishExam(targetExam.value.id, {
      geoRadiusM: publishRadiusM.value,
    });
    ElMessage.success('Đã xuất bản bài thi thành công');
    publishModalVisible.value = false;
    await loadExams();
    // Open QR view immediately
    openQrModal(res.data);
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi xuất bản bài thi');
  } finally {
    publishing.value = false;
  }
}

async function handleUnpublish(exam: ExamDto) {
  try {
    await ElMessageBox.confirm(
      `Bạn có chắc chắn muốn huỷ xuất bản bài thi "${exam.title}"? Mã QR cũ sẽ bị vô hiệu.`,
      'Xác nhận huỷ xuất bản',
      { type: 'warning', confirmButtonText: 'Huỷ xuất bản', cancelButtonText: 'Không' }
    );
    await examApi.unpublishExam(exam.id);
    ElMessage.success('Đã chuyển bài thi về trạng thái DRAFT');
    await loadExams();
  } catch (ignored) {}
}

async function openQrModal(exam: ExamDto) {
  targetExam.value = exam;
  try {
    const res = await examApi.getQr(exam.id);
    qrInfo.value = res.data;
    qrModalVisible.value = true;
    await nextTick();
    if (qrCanvasRef.value && qrInfo.value.joinUrl) {
      QRCode.toCanvas(qrCanvasRef.value, qrInfo.value.joinUrl, {
        width: 260,
        margin: 2,
        color: { dark: '#002B49', light: '#ffffff' },
      });
    }
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi tải thông tin mã QR');
  }
}

async function copyJoinUrl() {
  if (!qrInfo.value?.joinUrl) return;
  const ok = await copyToClipboard(qrInfo.value.joinUrl);
  if (ok) {
    ElMessage.success('Đã sao chép liên kết phòng thi');
  } else {
    ElMessage.warning(`Liên kết: ${qrInfo.value.joinUrl}`);
  }
}

async function handleDeleteExam(exam: ExamDto) {
  try {
    await ElMessageBox.confirm(
      `Bạn có chắc chắn muốn xoá bài thi "${exam.title}"?`,
      'Xác nhận xoá bài thi',
      { type: 'warning', confirmButtonText: 'Xoá', cancelButtonText: 'Huỷ' }
    );
    await examApi.deleteExam(exam.id);
    ElMessage.success('Đã xoá bài thi thành công');
    await loadExams();
  } catch (ignored) {}
}

function getStatusLabel(status: string, resultsReleased?: boolean): string {
  switch (status) {
    case 'DRAFT': return 'Bản nháp';
    case 'PUBLISHED': return 'Đã xuất bản';
    case 'RUNNING': return 'Đang thi';
    case 'ENDED': return 'Đã kết thúc';
    case 'GRADING': return 'Đang chấm';
    case 'FINALIZED': return resultsReleased ? 'Đã hoàn thành' : 'Đã chốt điểm';
    default: return status;
  }
}

function getStatusPillClass(status: string): string {
  switch (status) {
    case 'DRAFT': return 'status-pill--neutral';
    case 'PUBLISHED': return 'status-pill--success';
    case 'RUNNING': return 'status-pill--cyan status-pill--pulse';
    case 'ENDED': return 'status-pill--primary';
    case 'GRADING': return 'status-pill--warning';
    case 'FINALIZED': return 'status-pill--dark';
    default: return '';
  }
}

onMounted(async () => {
  await Promise.all([loadCourseSections(), loadExams()]);
});

onActivated(() => {
  void loadExams();
});
</script>

<style scoped>
.exam-list-view {
  min-height: 100%;
}

.content-body {
  padding: 24px;
  max-width: var(--content-max);
  margin: 0 auto;
}

.cta-create-btn {
  background-color: var(--c-primary-green) !important;
  border-color: var(--c-primary-green) !important;
  color: #fff !important;
  font-weight: 600;
}
.cta-create-btn:hover {
  background-color: var(--c-primary-green-hover) !important;
  border-color: var(--c-primary-green-hover) !important;
}

.kpi-banner {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  margin-bottom: 24px;
}

@media (max-width: 992px) {
  .kpi-banner {
    grid-template-columns: repeat(2, 1fr);
  }
}

.filter-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}

.filter-left {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}

.exam-title-cell {
  display: flex;
  flex-direction: column;
}

.exam-title-text {
  font-weight: 600;
  color: var(--c-text-primary);
  cursor: pointer;
}
.exam-title-text:hover {
  color: var(--c-primary);
  text-decoration: underline;
}

.exam-desc-text {
  font-size: 12px;
  color: var(--c-text-muted);
  margin-top: 2px;
}

.cs-info {
  display: flex;
  flex-direction: column;
  font-size: 13px;
}
.class-sub {
  font-size: 11px;
  color: var(--c-text-muted);
}

.type-tag {
  font-weight: 600;
  font-size: 11px;
}

.gps-badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  font-weight: 500;
}
.gps-badge--on {
  color: var(--c-success);
}
.gps-badge--off {
  color: var(--c-text-muted);
}

.row-actions {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
}

.form-row-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.form-row-3 {
  display: grid;
  grid-template-columns: 1fr 1fr 1fr;
  gap: 16px;
}

.checkbox-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px 16px;
}

.geo-config-box {
  background: var(--c-bg-subtle);
  border: 1px solid var(--c-border);
  border-radius: var(--radius-md);
  padding: 12px 16px;
  margin-top: 8px;
}

.geo-coord-display {
  margin-left: 12px;
  font-size: 12px;
  color: var(--c-text-secondary);
}

.radius-presets {
  display: flex;
  gap: 8px;
  margin: 12px 0 8px 0;
}

.radius-selector-box {
  margin-top: 16px;
  background: var(--c-bg-subtle);
  border-radius: var(--radius-md);
  padding: 16px;
}

.publish-note {
  font-size: 13px;
  color: var(--c-text-secondary);
  margin-top: 6px;
}

.qr-dialog-content {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
}

.qr-canvas-wrapper {
  padding: 12px;
  background: #ffffff;
  border-radius: var(--radius-md);
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.08);
}

.join-code-badge {
  display: flex;
  flex-direction: column;
  align-items: center;
  background: linear-gradient(135deg, #002B49 0%, #007799 100%);
  color: #ffffff;
  padding: 8px 24px;
  border-radius: var(--radius-md);
}

.code-label {
  font-size: 11px;
  letter-spacing: 1px;
  opacity: 0.85;
}

.code-value {
  font-size: 28px;
  font-weight: 700;
  letter-spacing: 6px;
}

.join-url-box {
  width: 100%;
}
</style>
