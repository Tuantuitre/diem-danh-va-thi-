<template>
  <div class="catalog-view">
    <PageHeader
      title="Quản lý Sinh viên"
      description="Danh sách toàn bộ sinh viên đã được ghi nhận trong hệ thống"
    >
      <template #actions>
        <el-button type="success" class="btn-cta" @click="openCreateDialog">
          <el-icon><Plus /></el-icon>
          <span>Thêm sinh viên</span>
        </el-button>
      </template>
    </PageHeader>

    <div class="content-body">
      <!-- Bộ lọc đa chiều: khóa → lớp ↔ học kỳ ↔ môn học -->
      <div class="filter-bar">
        <el-select
          v-model="filters.cohort"
          placeholder="Khóa"
          clearable
          style="width: 170px"
          no-data-text="Không có khóa phù hợp"
          @change="schedule"
        >
          <el-option
            v-for="co in options.cohorts || []"
            :key="co.id"
            :label="co.name"
            :value="co.id"
          />
        </el-select>
        <el-select
          v-model="filters.classId"
          placeholder="Lớp"
          clearable
          filterable
          style="width: 240px"
          no-data-text="Không có lớp phù hợp"
          @change="schedule"
        >
          <el-option
            v-for="c in options.classes || []"
            :key="c.id"
            :label="`${c.name} (${c.code})`"
            :value="c.id"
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
        :items-count="students.length"
        :loading="loading"
        searchable
        search-placeholder="Tìm theo MSSV, họ tên, email..."
        @search="handleSearch"
      >
        <el-table
          v-loading="loading"
          :data="students"
          style="width: 100%"
          class="custom-table"
        >
          <el-table-column prop="studentCode" label="MSSV" width="160">
            <template #default="{ row }">
              <span class="code-badge">{{ row.studentCode }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="cohort" label="Khóa" width="90" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.cohort" size="small" type="success">K{{ row.cohort }}</el-tag>
              <span v-else class="text-secondary">—</span>
            </template>
          </el-table-column>
          <el-table-column prop="fullName" label="Họ và tên" min-width="200">
            <template #default="{ row }">
              <span class="student-name">{{ row.fullName }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="className" label="Lớp dạy" min-width="160">
            <template #default="{ row }">
              <el-tag v-if="row.className" size="small" type="info">{{ row.className }}</el-tag>
              <span v-else class="text-secondary">—</span>
            </template>
          </el-table-column>
          <el-table-column prop="email" label="Email" min-width="180">
            <template #default="{ row }">
              <span class="text-secondary">{{ row.email || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="phone" label="Số điện thoại" width="150">
            <template #default="{ row }">
              <span class="text-secondary">{{ row.phone || '—' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="Hành động" width="160" fixed="right" align="right">
            <template #default="{ row }">
              <el-button size="small" plain @click="openEditDialog(row)">
                <el-icon><Edit /></el-icon> Sửa
              </el-button>
              <el-button size="small" type="danger" plain @click="confirmDelete(row)">
                <el-icon><Delete /></el-icon> Xoá
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </DataTable>
    </div>

    <!-- Dialog Thêm / Sửa Sinh viên -->
    <el-dialog
      v-model="dialogVisible"
      :title="isEditing ? 'Chỉnh sửa Sinh viên' : 'Thêm mới Sinh viên'"
      width="500px"
      destroy-on-close
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="custom-form"
      >
        <el-form-item label="Mã số sinh viên (MSSV)" prop="studentCode">
          <el-input
            v-model="form.studentCode"
            placeholder="Ví dụ: 20230001..."
            maxlength="30"
            :disabled="isEditing"
          />
        </el-form-item>
        <el-form-item label="Họ và tên sinh viên" prop="fullName">
          <el-input
            v-model="form.fullName"
            placeholder="Ví dụ: Nguyễn Văn An..."
            maxlength="150"
          />
        </el-form-item>
        <el-form-item label="Khóa (K)" prop="cohort">
          <el-input-number
            v-model="form.cohort"
            :min="1"
            :max="99"
            placeholder="Ví dụ: 18 (K18)..."
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="Lớp dạy trực thuộc" prop="classId">
          <el-select
            v-model="form.classId"
            placeholder="Chọn lớp trực thuộc (tuỳ chọn)"
            clearable
            filterable
            style="width: 100%"
          >
            <el-option
              v-for="c in allClasses"
              :key="c.id"
              :label="`${c.name} (${c.code})`"
              :value="c.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="Địa chỉ Email" prop="email">
          <el-input
            v-model="form.email"
            placeholder="Ví dụ: an.nv@school.edu.vn"
            maxlength="100"
          />
        </el-form-item>
        <el-form-item label="Số điện thoại" prop="phone">
          <el-input
            v-model="form.phone"
            placeholder="Ví dụ: 0912345678"
            maxlength="20"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">Hủy</el-button>
          <el-button type="primary" :loading="saving" @click="saveStudent">
            {{ isEditing ? 'Lưu thay đổi' : 'Tạo mới' }}
          </el-button>
        </span>
      </template>
    </el-dialog>

    <!-- Confirm Dialog Xoá -->
    <ConfirmDialog
      v-model="confirmDeleteVisible"
      type="danger"
      title="Xác nhận xoá sinh viên"
      :message="`Bạn có chắc chắn muốn xoá sinh viên '${selectedStudent?.fullName}' (${selectedStudent?.studentCode}) khỏi hệ thống?`"
      confirm-text="Xoá sinh viên"
      :loading="deleting"
      @confirm="executeDelete"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
import { Plus, Edit, Delete } from '@element-plus/icons-vue';
import PageHeader from '@/components/ui/PageHeader.vue';
import DataTable from '@/components/ui/DataTable.vue';
import ConfirmDialog from '@/components/ui/ConfirmDialog.vue';
import { formatTerm } from '@/utils/term';
import { useFacetFilters } from '@/composables/useFacetFilters';
import { catalogApi, type StudentItem, type ClassGroupItem } from '@/api/catalog';

const students = ref<StudentItem[]>([]);
const total = ref(0);
const searchQuery = ref('');
const allClasses = ref<ClassGroupItem[]>([]);

const dialogVisible = ref(false);
const isEditing = ref(false);
const saving = ref(false);
const formRef = ref<FormInstance>();

const form = ref({
  id: 0,
  studentCode: '',
  fullName: '',
  cohort: undefined as number | undefined,
  email: '',
  phone: '',
  classId: undefined as number | undefined,
});

const rules: FormRules = {
  studentCode: [
    { required: true, message: 'Vui lòng nhập MSSV', trigger: 'blur' },
    { max: 30, message: 'MSSV tối đa 30 ký tự', trigger: 'blur' },
  ],
  fullName: [
    { required: true, message: 'Vui lòng nhập họ và tên', trigger: 'blur' },
    { max: 150, message: 'Họ tên tối đa 150 ký tự', trigger: 'blur' },
  ],
};

const confirmDeleteVisible = ref(false);
const selectedStudent = ref<StudentItem | null>(null);
const deleting = ref(false);

async function loadClasses() {
  try {
    const res = await catalogApi.getAllClasses();
    allClasses.value = res.data;
  } catch (err) {
    console.error('Không thể tải danh sách lớp:', err);
  }
}

// Lọc đa chiều: khóa → lớp ↔ học kỳ ↔ môn học (xem composables/useFacetFilters.ts)
const { filters, options, loading, hasActiveFilter, refresh, schedule, clearFilters } = useFacetFilters<{
  cohort: number | undefined;
  classId: number | undefined;
  term: string | undefined;
  subjectId: number | undefined;
}>({
  initial: { cohort: undefined, classId: undefined, term: undefined, subjectId: undefined },
  allowed: {
    cohort: (o) => o.cohorts?.map((c) => c.id),
    classId: (o) => o.classes?.map((c) => c.id),
    term: (o) => o.terms,
    subjectId: (o) => o.subjects?.map((s) => s.id),
  },
  fetchOptions: async (f, signal) => (await catalogApi.getStudentFilterOptions(f, signal)).data,
  fetchList: async (f, signal) => {
    const res = await catalogApi.getStudents({ ...f, q: searchQuery.value, size: 50 }, signal);
    students.value = res.data.items;
    total.value = res.data.total;
  },
  onError: (err: any) => ElMessage.error(err.message || 'Không thể tải danh sách sinh viên'),
});

function loadStudents() {
  return refresh();
}

function handleSearch(q: string) {
  searchQuery.value = q;
  schedule();
}

function openCreateDialog() {
  isEditing.value = false;
  form.value = { id: 0, studentCode: '', fullName: '', cohort: undefined, email: '', phone: '', classId: undefined };
  dialogVisible.value = true;
}

function openEditDialog(item: StudentItem) {
  isEditing.value = true;
  form.value = {
    id: item.id,
    studentCode: item.studentCode,
    fullName: item.fullName,
    cohort: item.cohort,
    email: item.email || '',
    phone: item.phone || '',
    classId: item.classId,
  };
  dialogVisible.value = true;
}

async function saveStudent() {
  if (!formRef.value) return;
  await formRef.value.validate(async (valid) => {
    if (!valid) return;
    saving.value = true;
    try {
      if (isEditing.value) {
        await catalogApi.updateStudent(form.value.id, {
          fullName: form.value.fullName,
          cohort: form.value.cohort,
          email: form.value.email,
          phone: form.value.phone,
          classId: form.value.classId,
        });
        ElMessage.success('Cập nhật sinh viên thành công');
      } else {
        await catalogApi.createStudent({
          studentCode: form.value.studentCode,
          fullName: form.value.fullName,
          cohort: form.value.cohort,
          email: form.value.email,
          phone: form.value.phone,
          classId: form.value.classId,
        });
        ElMessage.success('Thêm mới sinh viên thành công');
      }
      dialogVisible.value = false;
      loadStudents();
    } catch (err: any) {
      ElMessage.error(err.message || 'Thao tác thất bại');
    } finally {
      saving.value = false;
    }
  });
}

function confirmDelete(item: StudentItem) {
  selectedStudent.value = item;
  confirmDeleteVisible.value = true;
}

async function executeDelete() {
  if (!selectedStudent.value) return;
  deleting.value = true;
  try {
    await catalogApi.deleteStudent(selectedStudent.value.id);
    ElMessage.success('Xoá sinh viên thành công');
    confirmDeleteVisible.value = false;
    loadStudents();
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể xoá sinh viên');
  } finally {
    deleting.value = false;
  }
}

onMounted(() => {
  loadStudents();
  loadClasses();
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

.student-name {
  font-weight: 500;
  color: var(--c-text-primary, #0f172a);
}

.text-secondary {
  color: var(--c-text-muted, #64748b);
  font-size: 13px;
}
</style>
