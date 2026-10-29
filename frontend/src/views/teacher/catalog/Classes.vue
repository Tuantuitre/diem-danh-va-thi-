<template>
  <div class="catalog-view">
    <PageHeader
      title="Quản lý Lớp dạy"
      description="Danh sách các lớp dạy và quản lý danh sách sinh viên trực thuộc lớp"
    >
      <template #actions>
        <el-button type="success" class="btn-cta" @click="openCreateDialog">
          <el-icon><Plus /></el-icon>
          <span>Thêm lớp dạy mới</span>
        </el-button>
      </template>
    </PageHeader>

    <div class="content-body">
      <!-- Toolbar Filters -->
      <div class="filter-bar">
        <el-button type="success" class="btn-cta" @click="openCreateDialog">
          <el-icon><Plus /></el-icon>
          <span>Thêm lớp dạy</span>
        </el-button>
        <el-select
          v-model="filters.facultyId"
          placeholder="Lọc theo Khoa / Viện"
          clearable
          style="width: 240px"
          @change="schedule"
        >
          <el-option
            v-for="f in allFaculties"
            :key="f.id"
            :label="`${f.name} (${f.code})`"
            :value="f.id"
          />
        </el-select>
        <el-select
          v-model="filters.term"
          placeholder="Học kỳ"
          clearable
          style="width: 220px"
          no-data-text="Không có học kỳ phù hợp"
          @change="schedule"
        >
          <el-option
            v-for="t in options.terms || []"
            :key="t"
            :label="formatTerm(t)"
            :value="t"
          />
        </el-select>
        <el-select
          v-model="filters.subjectId"
          placeholder="Môn học"
          clearable
          filterable
          style="width: 260px"
          no-data-text="Không có môn học phù hợp"
          @change="schedule"
        >
          <el-option
            v-for="sub in options.subjects || []"
            :key="sub.id"
            :label="`${sub.name} (${sub.code})`"
            :value="sub.id"
          />
        </el-select>
        <el-button :disabled="!hasActiveFilter" @click="clearFilters">Xóa bộ lọc</el-button>
      </div>

      <DataTable
        :total="total"
        :items-count="classes.length"
        :loading="loading"
        searchable
        search-placeholder="Tìm kiếm theo mã lớp, tên lớp..."
        @search="handleSearch"
      >
        <el-table
          v-loading="loading"
          :data="classes"
          style="width: 100%"
          class="custom-table"
        >
          <el-table-column prop="code" label="Mã lớp" width="130">
            <template #default="{ row }">
              <span class="code-badge">{{ row.code }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="facultyName" label="Khoa / Viện" min-width="140">
            <template #default="{ row }">
              <span>{{ row.facultyName || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="Môn học" min-width="160">
            <template #default="{ row }">
              <div v-if="row.subjects && row.subjects.length" style="display: flex; flex-wrap: wrap; gap: 4px;">
                <el-tag
                  v-for="s in row.subjects.slice(0, 2)"
                  :key="s.id"
                  size="small"
                  type="success"
                  effect="plain"
                  round
                >
                  {{ s.code }}
                </el-tag>
                <el-tooltip
                  v-if="row.subjects.length > 2"
                  :content="row.subjects.map((s: any) => `${s.name} (${s.code})`).join(', ')"
                  placement="top"
                >
                  <el-tag size="small" type="info" round effect="plain">
                    +{{ row.subjects.length - 2 }}
                  </el-tag>
                </el-tooltip>
              </div>
              <span v-else class="text-secondary">—</span>
            </template>
          </el-table-column>
          <el-table-column label="Học kỳ" min-width="140">
            <template #default="{ row }">
              <div v-if="row.terms && row.terms.length" class="term-tags">
                <el-tag v-for="t in row.terms" :key="t" size="small" type="primary" effect="plain" round>
                  {{ formatTerm(t) }}
                </el-tag>
              </div>
              <span v-else class="text-secondary">Chưa có lớp dạy</span>
            </template>
          </el-table-column>
          <el-table-column prop="studentCount" label="Sĩ số" width="90" align="center">
            <template #default="{ row }">
              <el-tag size="small" type="info" round>{{ row.studentCount }} SV</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="Trạng thái" width="120" align="center">
            <template #default="{ row }">
              <el-tooltip
                v-if="row.status === 'COMPLETED'"
                :content="row.completedAt ? `Hoàn thành lúc ${formatDateTime(row.completedAt)}` : 'Đã hoàn thành'"
                placement="top"
              >
                <el-tag size="small" type="info" effect="dark" round>
                  <el-icon class="status-icon"><CircleCheckFilled /></el-icon> Đã xong
                </el-tag>
              </el-tooltip>
              <el-tag v-else size="small" type="success" effect="light" round>
                <span class="status-dot"></span> Đang dạy
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="Hành động" width="130" align="right">
            <template #default="{ row }">
              <div style="display: inline-flex; align-items: center; gap: 4px;">
                <el-tooltip content="Danh sách sinh viên" placement="top">
                  <el-button size="small" type="primary" plain circle @click="openRosterDrawer(row)">
                    <el-icon><User /></el-icon>
                  </el-button>
                </el-tooltip>
                <el-tooltip content="Chỉnh sửa lớp" placement="top">
                  <el-button size="small" plain circle @click="openEditDialog(row)">
                    <el-icon><Edit /></el-icon>
                  </el-button>
                </el-tooltip>
                <el-dropdown trigger="click">
                  <el-button size="small" plain circle>
                    <el-icon><MoreFilled /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item v-if="row.status !== 'COMPLETED'" @click="confirmComplete(row)">
                        <el-icon><Select /></el-icon> Hoàn thành lớp
                      </el-dropdown-item>
                      <el-dropdown-item
                        v-if="row.status !== 'COMPLETED'"
                        :divided="true"
                        style="color: var(--el-color-danger);"
                        @click="confirmDelete(row)"
                      >
                        <el-icon><Delete /></el-icon> Xoá lớp
                      </el-dropdown-item>
                      <el-dropdown-item v-else disabled>
                        Lớp đã chốt hoàn thành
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

    <!-- Dialog Thêm / Sửa Lớp -->
    <el-dialog
      v-model="dialogVisible"
      :title="isEditing ? 'Chỉnh sửa Lớp dạy' : 'Thêm mới Lớp dạy'"
      width="520px"
      destroy-on-close
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="custom-form"
      >
        <el-form-item label="Khoa / Viện trực thuộc" prop="facultyId">
          <el-select
            v-model="form.facultyId"
            placeholder="Chọn khoa / viện"
            style="width: 100%"
          >
            <el-option
              v-for="f in dialogFaculties"
              :key="f.id"
              :label="`${f.name} (${f.code})`"
              :value="f.id"
            />
          </el-select>
          <div v-if="teachingFaculties.length === 0" class="hint-text hint-warn">
            Bạn chưa có khoa đang dạy. Hãy thêm khoa ở menu <b>Khoa đang dạy</b> trước.
          </div>
        </el-form-item>
        <el-form-item label="Mã lớp" prop="code">
          <el-input
            v-model="form.code"
            placeholder="Ví dụ: CNTT-K18A, DTVT-K19..."
            maxlength="30"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="Tên lớp" prop="name">
          <el-input
            v-model="form.name"
            placeholder="Ví dụ: Lớp Công nghệ thông tin K18A..."
            maxlength="150"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="Niên khoá" prop="schoolYear">
          <el-input
            v-model="form.schoolYear"
            placeholder="Ví dụ: 2023-2027"
            maxlength="20"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">Hủy</el-button>
          <el-button type="primary" :loading="saving" @click="saveClass">
            {{ isEditing ? 'Lưu thay đổi' : 'Tạo mới' }}
          </el-button>
        </span>
      </template>
    </el-dialog>

    <!-- Drawer Quản lý Roster Danh sách SV -->
    <el-drawer
      v-model="rosterVisible"
      :title="`Danh sách sinh viên — ${currentClass?.name} (${currentClass?.code})`"
      size="720px"
      destroy-on-close
    >
      <div class="roster-container">
        <!-- Roster actions -->
        <div class="roster-toolbar">
          <el-button type="success" size="small" @click="openAddStudentDialog">
            <el-icon><Plus /></el-icon> Thêm SV
          </el-button>
          <el-button type="primary" size="small" plain @click="openImportDialog">
            <el-icon><Upload /></el-icon> Nhập từ Excel (.xlsx)
          </el-button>
        </div>

        <el-table
          v-loading="rosterLoading"
          :data="rosterStudents"
          style="width: 100%"
          max-height="600"
        >
          <el-table-column prop="studentCode" label="MSSV" width="130">
            <template #default="{ row }">
              <span class="code-badge">{{ row.studentCode }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="fullName" label="Họ và tên" min-width="180" />
          <el-table-column prop="email" label="Email" min-width="160">
            <template #default="{ row }">
              <span class="text-secondary">{{ row.email || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="Hành động" width="110" align="center">
            <template #default="{ row }">
              <el-button
                size="small"
                circle
                plain
                title="Chỉnh sửa thông tin sinh viên"
                @click="openEditStudentDialog(row)"
              >
                <el-icon><Edit /></el-icon>
              </el-button>
              <el-button
                size="small"
                type="danger"
                circle
                plain
                title="Xoá khỏi lớp"
                @click="removeStudentFromRoster(row)"
              >
                <el-icon><Delete /></el-icon>
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-drawer>

    <!-- Dialog Chỉnh sửa SV trong roster -->
    <el-dialog
      v-model="editStudentVisible"
      title="Chỉnh sửa thông tin sinh viên"
      width="460px"
      append-to-body
    >
      <el-form label-position="top">
        <el-form-item label="Mã số sinh viên (MSSV)">
          <el-input :model-value="editStudentForm.studentCode" disabled />
        </el-form-item>
        <el-form-item label="Họ và tên sinh viên *" required>
          <el-input v-model="editStudentForm.fullName" placeholder="Ví dụ: Nguyễn Văn An" />
        </el-form-item>
        <el-form-item label="Email (tuỳ chọn)">
          <el-input v-model="editStudentForm.email" placeholder="Ví dụ: an.nv@school.edu.vn" />
        </el-form-item>
        <el-form-item label="Số điện thoại (tuỳ chọn)">
          <el-input v-model="editStudentForm.phone" placeholder="Ví dụ: 0912345678" />
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="editStudentVisible = false">Hủy</el-button>
          <el-button type="primary" :loading="savingEditStudent" @click="saveEditStudent">Lưu thay đổi</el-button>
        </span>
      </template>
    </el-dialog>

    <!-- Dialog Thêm SV vào lớp -->
    <el-dialog
      v-model="addStudentVisible"
      title="Thêm sinh viên vào lớp"
      width="460px"
      append-to-body
    >
      <el-form label-position="top">
        <el-form-item label="Mã số sinh viên (MSSV) *" required>
          <el-input v-model="studentForm.studentCode" placeholder="Ví dụ: 20230001" />
        </el-form-item>
        <el-form-item label="Họ và tên sinh viên *" required>
          <el-input v-model="studentForm.fullName" placeholder="Ví dụ: Nguyễn Văn An" />
        </el-form-item>
        <el-form-item label="Email (tuỳ chọn)">
          <el-input v-model="studentForm.email" placeholder="Ví dụ: an.nv@school.edu.vn" />
        </el-form-item>
        <el-form-item label="Số điện thoại (tuỳ chọn)">
          <el-input v-model="studentForm.phone" placeholder="Ví dụ: 0912345678" />
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="addStudentVisible = false">Hủy</el-button>
          <el-button type="primary" :loading="addingStudent" @click="saveStudentToClass">Thêm vào lớp</el-button>
        </span>
      </template>
    </el-dialog>

    <!-- Dialog Import Excel -->
    <el-dialog
      v-model="importVisible"
      title="Nhập danh sách sinh viên từ file Excel (.xlsx)"
      width="600px"
      append-to-body
    >
      <div class="import-modal-content">
        <p class="import-hint">
          Tập tin Excel cần có các cột: <strong>Mã sinh viên (MSSV)</strong>, <strong>Họ và tên</strong>, (tuỳ chọn: <em>Email</em>, <em>SĐT</em>). Hệ thống sẽ tự động tạo mới hoặc cập nhật thông tin sinh viên và gán vào lớp.
        </p>

        <el-upload
          ref="uploadRef"
          drag
          action="#"
          :auto-upload="false"
          :limit="1"
          accept=".xlsx,.xls"
          :on-change="handleFileChange"
        >
          <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
          <div class="el-upload__text">
            Kéo thả tập tin Excel vào đây hoặc <em>nhấp chuột để chọn</em>
          </div>
          <template #tip>
            <div class="el-upload__tip">Chỉ hỗ trợ định dạng .xlsx, .xls</div>
          </template>
        </el-upload>

        <!-- Import result breakdown -->
        <div v-if="importResult" class="import-result-summary">
          <el-alert
            :title="`Nhập thành công: ${importResult.created} thêm mới, ${importResult.updated} cập nhật.`"
            type="success"
            :closable="false"
            show-icon
          />

          <div v-if="importResult.errors && importResult.errors.length > 0" class="error-breakdown">
            <h4>Danh sách dòng lỗi ({{ importResult.errors.length }} dòng):</h4>
            <el-table :data="importResult.errors" size="small" style="width: 100%" max-height="200">
              <el-table-column prop="row" label="Dòng" width="80" />
              <el-table-column prop="message" label="Nguyên nhân lỗi" />
            </el-table>
          </div>
        </div>
      </div>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="importVisible = false">Đóng</el-button>
          <el-button type="primary" :disabled="!selectedFile" :loading="importing" @click="executeImport">
            Bắt đầu tải lên
          </el-button>
        </span>
      </template>
    </el-dialog>

    <!-- Confirm Dialog Xoá -->
    <ConfirmDialog
      v-model="confirmDeleteVisible"
      variant="danger"
      title="Xác nhận xoá lớp dạy"
      :message="deleteMessage"
      :sub-message="deleteSubMessage"
      confirm-text="Xoá lớp dạy"
      :loading="deleting"
      @confirm="executeDelete"
    />

    <ConfirmDialog
      v-model="confirmCompleteVisible"
      variant="danger"
      title="Hoàn thành lớp dạy"
      :message="`Hoàn thành (chốt) lớp dạy '${selectedClass?.name}' (${selectedClass?.code})? Sau khi hoàn thành, bạn KHÔNG THỂ xoá lớp này nữa.`"
      sub-message="Thao tác này không thể hoàn tác. Chỉ chốt khi lớp đã dạy xong và dữ liệu điểm danh, thi đã đầy đủ."
      confirm-text="Hoàn thành lớp"
      :loading="completing"
      @confirm="executeComplete"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
import { Plus, Edit, Delete, User, Upload, UploadFilled, Select, CircleCheckFilled, MoreFilled } from '@element-plus/icons-vue';
import PageHeader from '@/components/ui/PageHeader.vue';
import DataTable from '@/components/ui/DataTable.vue';
import ConfirmDialog from '@/components/ui/ConfirmDialog.vue';
import { formatTerm } from '@/utils/term';
import { useFacetFilters } from '@/composables/useFacetFilters';
import {
  catalogApi,
  type ClassGroupItem,
  type FacultyItem,
  type TeachingFacultyItem,
  type ClassDeleteImpact,
  type StudentItem,
  type ImportStudentsResult,
} from '@/api/catalog';

const route = useRoute();

const classes = ref<ClassGroupItem[]>([]);
const total = ref(0);
const searchQuery = ref('');
const allFaculties = ref<FacultyItem[]>([]);

const dialogVisible = ref(false);
const isEditing = ref(false);
const saving = ref(false);
const formRef = ref<FormInstance>();

const form = ref({
  id: 0,
  code: '',
  name: '',
  facultyId: undefined as number | undefined,
  schoolYear: '',
});

const rules: FormRules = {
  code: [
    { required: true, message: 'Vui lòng nhập mã lớp', trigger: 'blur' },
    { max: 30, message: 'Mã lớp tối đa 30 ký tự', trigger: 'blur' },
  ],
  name: [
    { required: true, message: 'Vui lòng nhập tên lớp', trigger: 'blur' },
    { max: 150, message: 'Tên lớp tối đa 150 ký tự', trigger: 'blur' },
  ],
  facultyId: [
    { required: true, message: 'Vui lòng chọn khoa / viện', trigger: 'change' },
  ],
};

const confirmDeleteVisible = ref(false);
const confirmCompleteVisible = ref(false);
const selectedClass = ref<ClassGroupItem | null>(null);
const deleting = ref(false);
const completing = ref(false);
const impactLoadingId = ref<number | null>(null);
const deleteImpact = ref<ClassDeleteImpact | null>(null);

const deleteMessage = computed(
  () => `Bạn có chắc chắn muốn xoá lớp dạy '${selectedClass.value?.name}' (${selectedClass.value?.code})? Hành động này không thể hoàn tác.`
);

// Liệt kê dữ liệu sẽ mất kèm theo để người dùng cân nhắc
const deleteSubMessage = computed(() => {
  const i = deleteImpact.value;
  if (!i) return undefined;
  const parts: string[] = [];
  if (i.sectionCount) parts.push(`${i.sectionCount} lớp học phần`);
  if (i.sessionCount) parts.push(`${i.sessionCount} buổi điểm danh (${i.recordCount} lượt điểm danh)`);
  if (i.examCount) parts.push(`${i.examCount} bài thi (${i.attemptCount} bài làm)`);
  if (i.studentCount) parts.push(`danh sách ${i.studentCount} sinh viên của lớp`);
  return parts.length ? `Sẽ xoá kèm: ${parts.join(', ')}.` : undefined;
});

// Roster drawer
const rosterVisible = ref(false);
const rosterLoading = ref(false);
const currentClass = ref<ClassGroupItem | null>(null);
const rosterStudents = ref<StudentItem[]>([]);

// Edit student dialog
const editStudentVisible = ref(false);
const savingEditStudent = ref(false);
const editStudentForm = ref({
  id: 0,
  studentCode: '',
  fullName: '',
  email: '',
  phone: '',
});

function openEditStudentDialog(row: StudentItem) {
  editStudentForm.value = {
    id: row.id,
    studentCode: row.studentCode,
    fullName: row.fullName,
    email: row.email || '',
    phone: row.phone || '',
  };
  editStudentVisible.value = true;
}

async function saveEditStudent() {
  if (!editStudentForm.value.fullName.trim()) {
    ElMessage.warning('Vui lòng nhập họ và tên');
    return;
  }
  savingEditStudent.value = true;
  try {
    await catalogApi.updateStudent(editStudentForm.value.id, {
      fullName: editStudentForm.value.fullName,
      email: editStudentForm.value.email,
      phone: editStudentForm.value.phone,
    });
    ElMessage.success('Cập nhật thông tin sinh viên thành công');
    editStudentVisible.value = false;
    loadRosterStudents();
    loadClasses();
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể cập nhật sinh viên');
  } finally {
    savingEditStudent.value = false;
  }
}

// Add student dialog
const addStudentVisible = ref(false);
const addingStudent = ref(false);
const studentForm = ref({
  studentCode: '',
  fullName: '',
  email: '',
  phone: '',
});

// Import dialog
const importVisible = ref(false);
const importing = ref(false);
const selectedFile = ref<File | null>(null);
const importResult = ref<ImportStudentsResult | null>(null);

// Khoa giảng viên đang dạy: chỉ được tạo lớp cho các khoa này
const teachingFaculties = ref<TeachingFacultyItem[]>([]);
const teachingFacultyOptions = computed<FacultyItem[]>(() =>
  teachingFaculties.value.map((f) => ({ id: f.facultyId, code: f.code, name: f.name, createdAt: '', updatedAt: '' }))
);
// Khi sửa lớp thuộc khoa không còn trong danh sách đang dạy vẫn phải hiện khoa hiện tại
const dialogFaculties = computed<FacultyItem[]>(() => {
  const list = [...teachingFacultyOptions.value];
  const cur = form.value.facultyId;
  if (cur && !list.some((f) => f.id === cur)) {
    const f = allFaculties.value.find((x) => x.id === cur);
    if (f) list.push(f);
  }
  return list;
});

async function loadFacultiesList() {
  try {
    const [res, teach] = await Promise.all([catalogApi.getAllFaculties(), catalogApi.getTeachingFaculties()]);
    allFaculties.value = res.data;
    teachingFaculties.value = teach.data;
  } catch (err) {
    console.error('Không thể tải danh sách khoa:', err);
  }
}

// Lọc đa chiều: khoa → học kỳ ↔ môn học (xem composables/useFacetFilters.ts)
const { filters, options, loading, hasActiveFilter, refresh, schedule, clearFilters } = useFacetFilters<{
  facultyId: number | undefined;
  term: string | undefined;
  subjectId: number | undefined;
}>({
  initial: { facultyId: undefined, term: undefined, subjectId: undefined },
  allowed: {
    term: (o) => o.terms,
    subjectId: (o) => o.subjects?.map((s) => s.id),
  },
  fetchOptions: async (f, signal) => (await catalogApi.getClassFilterOptions(f, signal)).data,
  fetchList: async (f, signal) => {
    const res = await catalogApi.getClasses({ ...f, q: searchQuery.value, size: 50 }, signal);
    classes.value = res.data.items;
    total.value = res.data.total;
  },
  onError: (err: any) => ElMessage.error(err.message || 'Không thể tải danh sách lớp'),
});

function loadClasses() {
  return refresh();
}

function handleSearch(q: string) {
  searchQuery.value = q;
  schedule();
}

function openCreateDialog() {
  isEditing.value = false;
  form.value = {
    id: 0,
    code: '',
    name: '',
    facultyId: teachingFacultyOptions.value.some((f) => f.id === filters.facultyId)
      ? filters.facultyId
      : teachingFacultyOptions.value[0]?.id,
    schoolYear: '',
  };
  dialogVisible.value = true;
}

function openEditDialog(item: ClassGroupItem) {
  isEditing.value = true;
  form.value = {
    id: item.id,
    code: item.code,
    name: item.name,
    facultyId: item.facultyId,
    schoolYear: item.schoolYear || '',
  };
  dialogVisible.value = true;
}

async function saveClass() {
  if (!formRef.value) return;
  await formRef.value.validate(async (valid) => {
    if (!valid) return;
    saving.value = true;
    try {
      if (isEditing.value) {
        await catalogApi.updateClass(form.value.id, {
          code: form.value.code,
          name: form.value.name,
          facultyId: form.value.facultyId!,
          schoolYear: form.value.schoolYear,
        });
        ElMessage.success('Cập nhật lớp thành công');
      } else {
        await catalogApi.createClass({
          code: form.value.code,
          name: form.value.name,
          facultyId: form.value.facultyId!,
          schoolYear: form.value.schoolYear,
        });
        ElMessage.success('Tạo mới lớp thành công');
      }
      dialogVisible.value = false;
      loadClasses();
    } catch (err: any) {
      ElMessage.error(err.message || 'Thao tác thất bại');
    } finally {
      saving.value = false;
    }
  });
}

async function confirmDelete(item: ClassGroupItem) {
  selectedClass.value = item;
  deleteImpact.value = null;
  impactLoadingId.value = item.id;
  try {
    const res = await catalogApi.getClassDeleteImpact(item.id);
    deleteImpact.value = res.data;
    if (res.data.otherTeacherSectionCount > 0) {
      ElMessage.warning(
        `Lớp còn ${res.data.otherTeacherSectionCount} lớp học phần do giảng viên khác phụ trách nên bạn không thể xoá`
      );
      return;
    }
    confirmDeleteVisible.value = true;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể kiểm tra dữ liệu liên quan của lớp');
  } finally {
    impactLoadingId.value = null;
  }
}

function formatDateTime(iso: string) {
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? iso : d.toLocaleString('vi-VN');
}

function confirmComplete(item: ClassGroupItem) {
  selectedClass.value = item;
  confirmCompleteVisible.value = true;
}

async function executeComplete() {
  if (!selectedClass.value) return;
  completing.value = true;
  try {
    await catalogApi.completeClass(selectedClass.value.id);
    ElMessage.success('Đã hoàn thành lớp dạy');
    confirmCompleteVisible.value = false;
    loadClasses();
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể hoàn thành lớp dạy');
  } finally {
    completing.value = false;
  }
}

async function executeDelete() {
  if (!selectedClass.value) return;
  deleting.value = true;
  try {
    await catalogApi.deleteClass(selectedClass.value.id);
    ElMessage.success('Xoá lớp thành công');
    confirmDeleteVisible.value = false;
    loadClasses();
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể xoá lớp');
  } finally {
    deleting.value = false;
  }
}

// Roster methods
async function openRosterDrawer(item: ClassGroupItem) {
  currentClass.value = item;
  rosterVisible.value = true;
  await loadRosterStudents();
}

async function loadRosterStudents() {
  if (!currentClass.value) return;
  rosterLoading.value = true;
  try {
    const res = await catalogApi.getClassStudents(currentClass.value.id);
    rosterStudents.value = res.data;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải danh sách sinh viên');
  } finally {
    rosterLoading.value = false;
  }
}

function openAddStudentDialog() {
  studentForm.value = { studentCode: '', fullName: '', email: '', phone: '' };
  addStudentVisible.value = true;
}

async function saveStudentToClass() {
  if (!studentForm.value.studentCode.trim() || !studentForm.value.fullName.trim()) {
    ElMessage.warning('Vui lòng nhập MSSV và Họ tên');
    return;
  }
  if (!currentClass.value) return;

  addingStudent.value = true;
  try {
    await catalogApi.addStudentToClass(currentClass.value.id, {
      studentCode: studentForm.value.studentCode,
      fullName: studentForm.value.fullName,
      email: studentForm.value.email,
      phone: studentForm.value.phone,
    });
    ElMessage.success('Thêm sinh viên thành công');
    addStudentVisible.value = false;
    loadRosterStudents();
    loadClasses();
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể thêm sinh viên');
  } finally {
    addingStudent.value = false;
  }
}

async function removeStudentFromRoster(row: StudentItem) {
  if (!currentClass.value) return;
  try {
    await catalogApi.removeStudentFromClass(currentClass.value.id, row.id);
    ElMessage.success(`Đã xoá ${row.fullName} khỏi lớp`);
    loadRosterStudents();
    loadClasses();
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể xoá sinh viên');
  }
}

// Import Excel
function openImportDialog() {
  selectedFile.value = null;
  importResult.value = null;
  importVisible.value = true;
}

function handleFileChange(uploadFile: any) {
  selectedFile.value = uploadFile.raw;
}

async function executeImport() {
  if (!selectedFile.value || !currentClass.value) return;
  importing.value = true;
  try {
    const res = await catalogApi.importStudents(currentClass.value.id, selectedFile.value);
    importResult.value = res.data;
    if (res.data.created > 0 || res.data.updated > 0) {
      ElMessage.success(`Đã nhập xong: ${res.data.created} thêm mới, ${res.data.updated} cập nhật`);
      loadRosterStudents();
      loadClasses();
    }
  } catch (err: any) {
    ElMessage.error(err.message || 'Nhập file Excel thất bại');
  } finally {
    importing.value = false;
  }
}

onMounted(async () => {
  if (route.query.facultyId) {
    filters.facultyId = Number(route.query.facultyId);
  }
  await loadFacultiesList();
  await loadClasses();
});
</script>

<style scoped>
.content-body {
  padding: 24px;
  max-width: var(--content-max);
}


.inline-block { display: inline-block; }

.status-icon { margin-right: 2px; vertical-align: -2px; }

.status-dot {
  display: inline-block;
  width: 6px;
  height: 6px;
  margin-right: 5px;
  border-radius: 50%;
  background: var(--c-success);
  vertical-align: 1px;
}

.hint-warn {
  margin-top: 6px;
  font-size: 12px;
  color: var(--c-warning, #b45309);
}

.filter-bar {
  margin-bottom: 16px;
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.code-badge {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 4px;
  background: var(--c-bg-subtle, #f0fdf4);
  color: var(--c-teal-dark, #0f766e);
  font-family: monospace;
  font-weight: 600;
  font-size: 13px;
}

.class-name {
  font-weight: 500;
  color: var(--c-text-primary, #0f172a);
}

.text-secondary {
  color: var(--c-text-muted, #64748b);
  font-size: 13px;
}

.roster-container {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.roster-toolbar {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

.import-modal-content {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.import-hint {
  font-size: 14px;
  color: var(--c-text-muted, #64748b);
  line-height: 1.5;
}

.import-result-summary {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-top: 10px;
}

.error-breakdown h4 {
  font-size: 14px;
  margin-bottom: 8px;
  color: var(--c-danger, #ef4444);
}

.term-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}
</style>
