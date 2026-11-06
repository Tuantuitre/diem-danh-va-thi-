<template>
  <div class="catalog-view">
    <PageHeader
      title="Quản lý Môn học"
      description="Danh sách môn học, số tín chỉ, tổng số buổi và các lớp dạy mở theo từng môn"
    />

    <div class="content-body">
      <!-- Thanh công cụ & Bộ lọc đa chiều: Khoa ↔ Tín chỉ (S10) -->
      <div class="filter-bar">
        <el-button type="success" class="btn-cta" @click="openCreateDialog">
          <el-icon><Plus /></el-icon>
          <span>Thêm môn học mới</span>
        </el-button>

        <el-select
          v-model="filters.facultyId"
          placeholder="Khoa / Viện"
          clearable
          filterable
          style="width: 240px"
          no-data-text="Không có khoa phù hợp"
          @change="schedule"
        >
          <el-option
            v-for="f in options.faculties || []"
            :key="f.id"
            :label="`${f.name} (${f.code})`"
            :value="f.id"
          />
        </el-select>

        <el-select
          v-model="filters.credits"
          placeholder="Tín chỉ"
          clearable
          style="width: 140px"
          no-data-text="Không có tín chỉ phù hợp"
          @change="schedule"
        >
          <el-option
            v-for="cr in options.credits || []"
            :key="cr"
            :label="`${cr} tín chỉ`"
            :value="cr"
          />
        </el-select>

        <el-button :disabled="!hasActiveFilter" @click="clearFilters">Xóa bộ lọc</el-button>
      </div>

      <DataTable
        :total="total"
        :items-count="subjects.length"
        :loading="loading"
        searchable
        search-placeholder="Tìm kiếm theo mã môn, tên môn..."
        @search="handleSearch"
      >
        <el-table
          v-loading="loading"
          :data="subjects"
          style="width: 100%"
          class="custom-table"
        >
          <el-table-column prop="code" label="Mã môn học" width="140">
            <template #default="{ row }">
              <span class="code-badge">{{ row.code }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="Tên môn học" min-width="220">
            <template #default="{ row }">
              <a href="javascript:void(0)" class="subject-name link-hover" @click="openSubjectDetail(row)">
                {{ row.name }}
              </a>
            </template>
          </el-table-column>
          <el-table-column prop="credits" label="Tín chỉ" width="90" align="center">
            <template #default="{ row }">
              <el-tag size="small" type="success" effect="plain" round>
                {{ row.credits }} TC
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="totalSessions" label="Tổng số buổi" width="120" align="center">
            <template #default="{ row }">
              <strong>{{ row.totalSessions }}</strong> buổi
            </template>
          </el-table-column>
          <el-table-column prop="facultyName" label="Khoa / Viện" min-width="180">
            <template #default="{ row }">
              <span>{{ row.facultyName || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="Hành động" width="450" fixed="right" align="right">
            <template #default="{ row }">
              <el-button size="small" type="success" plain @click="openSectionDialog(row)">
                <el-icon><Plus /></el-icon> Thêm lớp dạy
              </el-button>
              <el-button size="small" type="primary" plain @click="openSubjectDetail(row)">
                <el-icon><View /></el-icon> Xem lớp dạy
              </el-button>
              <el-button size="small" plain @click="openEditDialog(row)">
                <el-icon><Edit /></el-icon> Sửa
              </el-button>
              <el-button size="small" type="danger" plain @click="confirmDelete(row)">
                <el-icon><Delete /></el-icon>
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </DataTable>
    </div>

    <!-- Drawer Chi tiết môn học + danh sách lớp dạy -->
    <el-drawer
      v-model="detailDrawerVisible"
      :title="`Chi tiết môn học: ${detailSubject?.name || ''} (${detailSubject?.code || ''})`"
      size="760px"
      destroy-on-close
    >
      <div v-if="detailSubject" class="subject-detail-drawer">
        <el-descriptions :column="2" border size="small" style="margin-bottom: 20px">
          <el-descriptions-item label="Mã môn học">
            <span class="code-badge">{{ detailSubject.code }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="Số tín chỉ">
            <el-tag size="small" type="success">{{ detailSubject.credits }} tín chỉ</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="Tên môn học">
            <strong>{{ detailSubject.name }}</strong>
          </el-descriptions-item>
          <el-descriptions-item label="Tổng số buổi">
            <strong>{{ detailSubject.totalSessions }}</strong> buổi
          </el-descriptions-item>
          <el-descriptions-item label="Khoa / Viện trực thuộc" :span="2">
            {{ detailSubject.facultyName || '—' }}
          </el-descriptions-item>
        </el-descriptions>

        <div class="drawer-toolbar">
          <h4 style="margin: 0; font-weight: 600; color: var(--c-text);">
            Các lớp dạy của môn này ({{ subjectSections.length }})
          </h4>
          <el-button type="success" size="small" @click="openSectionDialog(detailSubject)">
            <el-icon><Plus /></el-icon> Thêm lớp dạy
          </el-button>
        </div>

        <el-table :data="subjectSections" v-loading="loadingSections" size="small" border style="width: 100%">
          <el-table-column label="Học kỳ" min-width="170">
            <template #default="{ row }">{{ formatTerm(row.term) }}</template>
          </el-table-column>
          <el-table-column prop="className" label="Lớp dạy" min-width="130" />
          <el-table-column prop="teacherName" label="Giảng viên" min-width="120" />
          <el-table-column prop="totalSessions" label="Số buổi" width="80" align="center" />
          <el-table-column label="Hành động" width="130" align="center">
            <template #default="{ row }">
              <el-button size="small" circle plain title="Sửa lớp dạy" @click="openSectionDialog(detailSubject, row)">
                <el-icon><Edit /></el-icon>
              </el-button>
              <el-button size="small" type="danger" circle plain title="Xoá lớp dạy" @click="deleteSection(row)">
                <el-icon><Delete /></el-icon>
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-drawer>

    <!-- Dialog Thêm / Sửa Môn học -->
    <el-dialog
      v-model="dialogVisible"
      :title="isEditing ? 'Chỉnh sửa Môn học' : 'Thêm mới Môn học'"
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
        <el-form-item label="Tên môn học" prop="name">
          <el-input
            v-model="form.name"
            placeholder="Ví dụ: Công nghệ phần mềm..."
            maxlength="150"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="Mã môn học" prop="code">
          <el-input
            v-model="form.code"
            placeholder="Ví dụ: IT3242, MI1110..."
            maxlength="30"
            show-word-limit
          />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="Số tín chỉ" prop="credits">
              <el-input-number
                v-model="form.credits"
                :min="1"
                :max="20"
                style="width: 100%"
                @change="handleCreditsChange"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="Tổng số buổi" prop="totalSessions">
              <el-input-number
                v-model="form.totalSessions"
                :min="1"
                :max="100"
                :controls="false"
                style="width: 100%"
                @change="totalSessionsTouched = true"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <div class="hint-text" style="margin: -8px 0 16px">
          Tổng số buổi tự nhập (gợi ý: tín chỉ × 5) vì một số thầy cô dạy môn đại cương cho ngành khác với số buổi khác nhau.
        </div>
        <el-form-item label="Khoa / Viện phụ trách" prop="facultyId">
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
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">Hủy</el-button>
          <el-button type="primary" :loading="saving" @click="saveSubject">
            {{ isEditing ? 'Lưu thay đổi' : 'Tạo mới' }}
          </el-button>
        </span>
      </template>
    </el-dialog>

    <!-- Dialog Thêm / Sửa Lớp dạy (lớp học phần) -->
    <el-dialog
      v-model="sectionDialogVisible"
      :title="sectionEditing ? 'Chỉnh sửa lớp dạy' : `Thêm lớp dạy — ${sectionSubject?.name || ''}`"
      width="640px"
      destroy-on-close
    >
      <el-form
        ref="sectionFormRef"
        :model="sectionForm"
        :rules="sectionRules"
        label-position="top"
        class="custom-form"
      >
        <el-form-item label="Môn học">
          <el-input :model-value="`${sectionSubject?.code} — ${sectionSubject?.name}`" disabled />
        </el-form-item>

        <!-- Lớp: chọn lớp có sẵn hoặc tạo lớp mới (chỉ khi thêm mới) -->
        <template v-if="!sectionEditing">
          <el-form-item label="Lớp dạy">
            <el-radio-group v-model="sectionForm.classMode">
              <el-radio-button value="existing">Chọn lớp có sẵn</el-radio-button>
              <el-radio-button value="new">Tạo lớp mới</el-radio-button>
            </el-radio-group>
          </el-form-item>

          <el-form-item v-if="sectionForm.classMode === 'existing'" label="Chọn lớp *" prop="classId">
            <el-select
              v-model="sectionForm.classId"
              placeholder="Chọn lớp"
              style="width: 100%"
              filterable
            >
              <el-option
                v-for="c in allClasses"
                :key="c.id"
                :label="`${c.name} (${c.code}) — ${c.facultyName || ''}`"
                :value="c.id"
              />
            </el-select>
          </el-form-item>

          <template v-else>
            <el-row :gutter="16">
              <el-col :span="12">
                <el-form-item label="Mã lớp *" prop="newClassCode">
                  <el-input v-model="sectionForm.newClassCode" placeholder="VD: CNTT-K18A" maxlength="30" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="Tên lớp *" prop="newClassName">
                  <el-input v-model="sectionForm.newClassName" placeholder="VD: Lớp CNTT K18A" maxlength="150" />
                </el-form-item>
              </el-col>
            </el-row>
            <el-row :gutter="16">
              <el-col :span="12">
                <el-form-item label="Khoa / Viện *" prop="newClassFacultyId">
                  <el-select v-model="sectionForm.newClassFacultyId" placeholder="Chọn khoa" style="width: 100%">
                    <el-option
                      v-for="f in teachingFacultyOptions"
                      :key="f.id"
                      :label="`${f.name} (${f.code})`"
                      :value="f.id"
                    />
                  </el-select>
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="Niên khoá" prop="newClassSchoolYear">
                  <el-input v-model="sectionForm.newClassSchoolYear" placeholder="VD: 2023-2027" maxlength="20" />
                </el-form-item>
              </el-col>
            </el-row>
          </template>
        </template>
        <el-form-item v-else label="Lớp dạy">
          <el-input :model-value="`${sectionEditingRow?.className} (${sectionEditingRow?.classCode})`" disabled />
        </el-form-item>

        <!-- Học kỳ: năm -> kỳ -> đợt -->
        <el-form-item label="Học kỳ *" required>
          <div class="term-row">
            <el-select v-model="sectionForm.year" placeholder="Năm học">
              <el-option v-for="y in yearList" :key="y" :label="y" :value="y" />
            </el-select>
            <el-select v-model="sectionForm.semester" placeholder="Kỳ" @change="handleSemesterChange">
              <el-option v-for="o in SEMESTER_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
            <el-select
              v-model="sectionForm.phase"
              placeholder="Đợt"
              :disabled="sectionForm.semester === 'HE'"
            >
              <el-option v-for="o in PHASE_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
            </el-select>
          </div>
          <div class="term-preview">
            Học kỳ: <strong>{{ formatTerm(currentTerm) }}</strong>
            <span v-if="sectionForm.semester === 'HE'"> (kỳ hè không chia đợt)</span>
          </div>
        </el-form-item>

        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="Tổng số buổi học *" prop="totalSessions">
              <el-input-number v-model="sectionForm.totalSessions" :min="1" :max="100" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="Điểm gốc chuyên cần *" prop="attendanceBaseScore">
              <el-input-number
                v-model="sectionForm.attendanceBaseScore"
                :min="0"
                :max="10"
                :step="0.5"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="Tỷ lệ vắng tối đa (%) *" prop="maxAbsentPercent">
              <el-input-number
                v-model="sectionForm.maxAbsentPercent"
                :min="5"
                :max="50"
                :step="5"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item>
          <el-checkbox v-model="sectionForm.countExcusedInBan">
            Tính cả số buổi nghỉ có phép vào điều kiện cấm thi (mặc định chỉ tính không phép)
          </el-checkbox>
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="sectionDialogVisible = false">Hủy</el-button>
          <el-button type="primary" :loading="savingSection" @click="saveSection">
            {{ sectionEditing ? 'Lưu thay đổi' : 'Tạo lớp dạy' }}
          </el-button>
        </span>
      </template>
    </el-dialog>

    <!-- Confirm Dialog Xoá môn -->
    <ConfirmDialog
      v-model="confirmDeleteVisible"
      type="danger"
      title="Xác nhận xoá môn học"
      :message="`Bạn có chắc chắn muốn xoá môn học '${selectedSubject?.name}' (${selectedSubject?.code})? Hành động này không thể hoàn tác.`"
      confirm-text="Xoá môn học"
      :loading="deleting"
      @confirm="executeDelete"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus';
import { Plus, Edit, Delete, View } from '@element-plus/icons-vue';
import PageHeader from '@/components/ui/PageHeader.vue';
import DataTable from '@/components/ui/DataTable.vue';
import ConfirmDialog from '@/components/ui/ConfirmDialog.vue';
import { useFacetFilters } from '@/composables/useFacetFilters';
import {
  catalogApi,
  type SubjectItem,
  type FacultyItem,
  type TeachingFacultyItem,
  type ClassGroupItem,
  type CourseSectionItem,
} from '@/api/catalog';
import {
  SEMESTER_OPTIONS,
  PHASE_OPTIONS,
  yearOptions,
  defaultYear,
  buildTerm,
  parseTerm,
  formatTerm,
  type SemesterCode,
} from '@/utils/term';

const route = useRoute();

const subjects = ref<SubjectItem[]>([]);
const total = ref(0);
const searchQuery = ref('');
const allFaculties = ref<FacultyItem[]>([]);
// Khoa giảng viên đang dạy: chỉ được tạo môn / lớp cho các khoa này
const teachingFaculties = ref<TeachingFacultyItem[]>([]);
const teachingFacultyOptions = computed<FacultyItem[]>(() =>
  teachingFaculties.value.map((f) => ({ id: f.facultyId, code: f.code, name: f.name, createdAt: '', updatedAt: '' }))
);
// Khi sửa môn thuộc khoa không còn trong danh sách đang dạy vẫn phải hiện khoa hiện tại
const dialogFaculties = computed<FacultyItem[]>(() => {
  const list = [...teachingFacultyOptions.value];
  const cur = form.value.facultyId;
  if (cur && !list.some((f) => f.id === cur)) {
    const f = allFaculties.value.find((x) => x.id === cur);
    if (f) list.push(f);
  }
  return list;
});
const allClasses = ref<ClassGroupItem[]>([]);

// Bộ lọc đa chiều: Khoa ↔ Tín chỉ (S10)
const { filters, options, loading, hasActiveFilter, refresh, schedule, clearFilters } = useFacetFilters<{
  facultyId: number | undefined;
  credits: number | undefined;
}>({
  initial: {
    facultyId: route.query.facultyId ? Number(route.query.facultyId) : undefined,
    credits: undefined,
  },
  allowed: {
    facultyId: (o) => o.faculties?.map((f) => f.id),
    credits: (o) => o.credits,
  },
  fetchOptions: async (f, signal) => (await catalogApi.getSubjectFilterOptions(f, signal)).data,
  fetchList: async (f, signal) => {
    const res = await catalogApi.getSubjects({ ...f, q: searchQuery.value, size: 50 }, signal);
    subjects.value = res.data.items;
    total.value = res.data.total;
  },
  onError: (err: any) => ElMessage.error(err.message || 'Không thể tải danh sách môn học'),
});

function loadSubjects() {
  return refresh();
}

function handleSearch(q: string) {
  searchQuery.value = q;
  schedule();
}

// ---------------- Drawer chi tiết + danh sách lớp dạy ----------------
const detailDrawerVisible = ref(false);
const detailSubject = ref<SubjectItem | null>(null);
const subjectSections = ref<CourseSectionItem[]>([]);
const loadingSections = ref(false);

async function loadSubjectSections() {
  if (!detailSubject.value) return;
  loadingSections.value = true;
  try {
    const res = await catalogApi.getCourseSections({ subjectId: detailSubject.value.id, size: 100 });
    subjectSections.value = res.data.items;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải danh sách lớp dạy');
  } finally {
    loadingSections.value = false;
  }
}

async function openSubjectDetail(row: SubjectItem) {
  detailSubject.value = row;
  detailDrawerVisible.value = true;
  await loadSubjectSections();
}

async function deleteSection(row: CourseSectionItem) {
  try {
    await ElMessageBox.confirm(
      `Xoá lớp dạy "${row.className}" — ${formatTerm(row.term)}? Chỉ xoá được khi chưa có buổi điểm danh hoặc bài thi.`,
      'Xác nhận xoá lớp dạy',
      { confirmButtonText: 'Xoá', cancelButtonText: 'Huỷ', type: 'warning' }
    );
  } catch {
    return;
  }
  try {
    await catalogApi.deleteCourseSection(row.id);
    ElMessage.success('Đã xoá lớp dạy');
    await loadSubjectSections();
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể xoá lớp dạy');
  }
}

// ---------------- Thêm / sửa môn học ----------------
const dialogVisible = ref(false);
const isEditing = ref(false);
const saving = ref(false);
const formRef = ref<FormInstance>();
const totalSessionsTouched = ref(false);

const form = ref({
  id: 0,
  code: '',
  name: '',
  credits: 3,
  totalSessions: 15,
  facultyId: undefined as number | undefined,
});

const rules: FormRules = {
  code: [
    { required: true, message: 'Vui lòng nhập mã môn học', trigger: 'blur' },
    { max: 30, message: 'Mã môn tối đa 30 ký tự', trigger: 'blur' },
  ],
  name: [
    { required: true, message: 'Vui lòng nhập tên môn học', trigger: 'blur' },
    { max: 150, message: 'Tên môn tối đa 150 ký tự', trigger: 'blur' },
  ],
  credits: [{ required: true, message: 'Vui lòng nhập số tín chỉ', trigger: 'change' }],
  totalSessions: [{ required: true, message: 'Vui lòng nhập tổng số buổi', trigger: 'change' }],
  facultyId: [{ required: true, message: 'Vui lòng chọn khoa / viện', trigger: 'change' }],
};

const confirmDeleteVisible = ref(false);
const selectedSubject = ref<SubjectItem | null>(null);
const deleting = ref(false);

async function loadDropdowns() {
  try {
    const [facRes, classRes, teachRes] = await Promise.all([
      catalogApi.getAllFaculties(),
      catalogApi.getAllClasses(),
      catalogApi.getTeachingFaculties(),
    ]);
    allFaculties.value = facRes.data;
    teachingFaculties.value = teachRes.data;
    allClasses.value = classRes.data;
  } catch (err) {
    console.error('Không thể tải danh sách chọn:', err);
  }
}

function handleCreditsChange(credits: number | undefined) {
  // Gợi ý tổng số buổi = tín chỉ × 5 chừng nào người dùng chưa tự nhập
  if (!totalSessionsTouched.value && credits) {
    form.value.totalSessions = credits * 5;
  }
}

function openCreateDialog() {
  isEditing.value = false;
  totalSessionsTouched.value = false;
  form.value = {
    id: 0,
    code: '',
    name: '',
    credits: 3,
    totalSessions: 15,
    facultyId: filters.facultyId || teachingFacultyOptions.value[0]?.id,
  };
  dialogVisible.value = true;
}

function openEditDialog(item: SubjectItem) {
  isEditing.value = true;
  totalSessionsTouched.value = true;
  form.value = {
    id: item.id,
    code: item.code,
    name: item.name,
    credits: item.credits,
    totalSessions: item.totalSessions ?? item.credits * 5,
    facultyId: item.facultyId,
  };
  dialogVisible.value = true;
}

async function saveSubject() {
  if (!formRef.value) return;
  await formRef.value.validate(async (valid) => {
    if (!valid) return;
    saving.value = true;
    try {
      const payload = {
        code: form.value.code.trim(),
        name: form.value.name.trim(),
        credits: form.value.credits,
        totalSessions: form.value.totalSessions,
        facultyId: form.value.facultyId!,
      };
      if (isEditing.value) {
        await catalogApi.updateSubject(form.value.id, payload);
        ElMessage.success('Cập nhật môn học thành công');
      } else {
        await catalogApi.createSubject(payload);
        ElMessage.success('Tạo mới môn học thành công');
      }
      dialogVisible.value = false;
      loadSubjects();
    } catch (err: any) {
      ElMessage.error(err.message || 'Thao tác thất bại');
    } finally {
      saving.value = false;
    }
  });
}

function confirmDelete(item: SubjectItem) {
  selectedSubject.value = item;
  confirmDeleteVisible.value = true;
}

async function executeDelete() {
  if (!selectedSubject.value) return;
  deleting.value = true;
  try {
    await catalogApi.deleteSubject(selectedSubject.value.id);
    ElMessage.success('Xoá môn học thành công');
    confirmDeleteVisible.value = false;
    loadSubjects();
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể xoá môn học');
  } finally {
    deleting.value = false;
  }
}

// ---------------- Thêm / sửa lớp dạy (lớp học phần) ----------------
const yearList = yearOptions();
const sectionDialogVisible = ref(false);
const savingSection = ref(false);
const sectionFormRef = ref<FormInstance>();
const sectionSubject = ref<SubjectItem | null>(null);
const sectionEditingRow = ref<CourseSectionItem | null>(null);
const sectionEditing = computed(() => !!sectionEditingRow.value);

const sectionForm = ref({
  classMode: 'existing' as 'existing' | 'new',
  classId: undefined as number | undefined,
  newClassCode: '',
  newClassName: '',
  newClassFacultyId: undefined as number | undefined,
  newClassSchoolYear: '',
  year: defaultYear(),
  semester: 'K1' as SemesterCode,
  phase: 1 as 1 | 2 | null,
  totalSessions: 15,
  maxAbsentPercent: 20,
  attendanceBaseScore: 10,
  countExcusedInBan: false,
});

const currentTerm = computed(() =>
  buildTerm({
    year: sectionForm.value.year,
    semester: sectionForm.value.semester,
    phase: sectionForm.value.semester === 'HE' ? null : (sectionForm.value.phase ?? 1),
  })
);

const sectionRules: FormRules = {
  classId: [{ required: true, message: 'Vui lòng chọn lớp', trigger: 'change' }],
  newClassCode: [{ required: true, message: 'Vui lòng nhập mã lớp', trigger: 'blur' }],
  newClassName: [{ required: true, message: 'Vui lòng nhập tên lớp', trigger: 'blur' }],
  newClassFacultyId: [{ required: true, message: 'Vui lòng chọn khoa', trigger: 'change' }],
  totalSessions: [{ required: true, message: 'Vui lòng nhập tổng số buổi', trigger: 'change' }],
  maxAbsentPercent: [{ required: true, message: 'Vui lòng nhập tỷ lệ vắng tối đa', trigger: 'change' }],
  attendanceBaseScore: [{ required: true, message: 'Vui lòng nhập điểm gốc', trigger: 'change' }],
};

function handleSemesterChange(sem: SemesterCode) {
  sectionForm.value.phase = sem === 'HE' ? null : (sectionForm.value.phase ?? 1);
}

function openSectionDialog(subject: SubjectItem, section?: CourseSectionItem) {
  sectionSubject.value = subject;
  sectionEditingRow.value = section || null;

  if (section) {
    const parts = parseTerm(section.term);
    sectionForm.value = {
      classMode: 'existing',
      classId: section.classId,
      newClassCode: '',
      newClassName: '',
      newClassFacultyId: undefined,
      newClassSchoolYear: '',
      year: parts?.year || defaultYear(),
      semester: parts?.semester || 'K1',
      phase: parts ? parts.phase : 1,
      totalSessions: section.totalSessions,
      maxAbsentPercent: Number(section.maxAbsentPercent),
      attendanceBaseScore: Number(section.attendanceBaseScore),
      countExcusedInBan: !!section.countExcusedInBan,
    };
  } else {
    sectionForm.value = {
      classMode: allClasses.value.length > 0 ? 'existing' : 'new',
      classId: undefined,
      newClassCode: '',
      newClassName: '',
      newClassFacultyId: teachingFacultyOptions.value.some((f) => f.id === subject.facultyId)
        ? subject.facultyId
        : teachingFacultyOptions.value[0]?.id,
      newClassSchoolYear: '',
      year: defaultYear(),
      semester: 'K1',
      phase: 1,
      totalSessions: subject.totalSessions || subject.credits * 5,
      maxAbsentPercent: 20,
      attendanceBaseScore: 10,
      countExcusedInBan: false,
    };
  }
  sectionDialogVisible.value = true;
}

async function saveSection() {
  if (!sectionFormRef.value || !sectionSubject.value) return;
  const valid = await sectionFormRef.value.validate().catch(() => false);
  if (!valid) return;

  savingSection.value = true;
  let createdClassId: number | null = null;
  try {
    const f = sectionForm.value;
    if (sectionEditingRow.value) {
      await catalogApi.updateCourseSection(sectionEditingRow.value.id, {
        term: currentTerm.value,
        totalSessions: f.totalSessions,
        maxAbsentPercent: f.maxAbsentPercent,
        countExcusedInBan: f.countExcusedInBan,
        attendanceBaseScore: f.attendanceBaseScore,
      });
      ElMessage.success('Cập nhật lớp dạy thành công');
    } else {
      let classId = f.classId;
      if (f.classMode === 'new') {
        const created = await catalogApi.createClass({
          code: f.newClassCode.trim(),
          name: f.newClassName.trim(),
          facultyId: f.newClassFacultyId!,
          schoolYear: f.newClassSchoolYear.trim() || undefined,
        });
        classId = created.data.id;
        createdClassId = classId;
      }
      await catalogApi.createCourseSection({
        subjectId: sectionSubject.value.id,
        classId: classId!,
        term: currentTerm.value,
        totalSessions: f.totalSessions,
        maxAbsentPercent: f.maxAbsentPercent,
        countExcusedInBan: f.countExcusedInBan,
        attendanceBaseScore: f.attendanceBaseScore,
      });
      ElMessage.success('Thêm lớp dạy thành công');
      if (f.classMode === 'new') {
        // lớp mới tạo xong -> làm mới danh sách lớp để lần sau chọn được
        const classRes = await catalogApi.getAllClasses();
        allClasses.value = classRes.data;
      }
    }
    sectionDialogVisible.value = false;
    if (detailDrawerVisible.value) await loadSubjectSections();
  } catch (err: any) {
    // Tạo lớp mới thành công nhưng tạo lớp dạy thất bại -> dọn lớp vừa tạo để không để lại lớp mồ côi
    if (createdClassId) {
      await catalogApi.deleteClass(createdClassId).catch(() => undefined);
    }
    ElMessage.error(err.message || 'Thao tác thất bại');
  } finally {
    savingSection.value = false;
  }
}

onMounted(async () => {
  await loadDropdowns();
  await loadSubjects();
});
</script>

<style scoped>
.content-body {
  padding: 24px;
  max-width: var(--content-max);
}


.filter-bar {
  margin-bottom: 16px;
  display: flex;
  align-items: center;
  gap: 12px;
}

.hint-warn {
  color: var(--c-warning, #b45309);
}

.hint-text {
  margin-top: 4px;
  font-size: 12px;
  color: var(--c-text-3, #64748b);
}

.term-row {
  display: grid;
  grid-template-columns: 1fr 1fr 1fr;
  gap: 12px;
  width: 100%;
}

.term-preview {
  margin-top: 6px;
  font-size: 12px;
  color: var(--c-text-2, #475569);
}

.drawer-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin: 16px 0 12px;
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

.subject-name {
  font-weight: 500;
  color: var(--c-text-primary, #0f172a);
}

.link-hover {
  color: var(--c-primary, #0284c7);
  text-decoration: none;
  cursor: pointer;
  font-weight: 600;
}

.link-hover:hover {
  text-decoration: underline;
  color: #0369a1;
}

.subject-detail-drawer {
  padding: 4px 12px;
}
</style>
