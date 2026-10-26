<template>
  <div class="admin-faculties-view">
    <PageHeader
      title="Quản lý Khoa / Viện"
      description="Thêm, sửa, xoá khoa / viện. Khoa chỉ xoá được khi chưa có lớp, môn học hoặc tài khoản thuộc khoa."
    >
      <template #actions>
        <el-button type="success" class="btn-cta" @click="openCreateDialog">
          <el-icon><Plus /></el-icon>
          <span>Thêm khoa mới</span>
        </el-button>
      </template>
    </PageHeader>

    <div class="content-body">
      <DataTable
        :total="total"
        :items-count="faculties.length"
        :loading="loading"
        searchable
        search-placeholder="Tìm theo mã khoa, tên khoa..."
        @search="handleSearch"
      >
        <el-table v-loading="loading" :data="faculties" style="width: 100%" class="custom-table">
          <el-table-column prop="code" label="Mã khoa" width="150">
            <template #default="{ row }">
              <span class="code-badge">{{ row.code }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="Tên khoa / Viện" min-width="240">
            <template #default="{ row }">
              <span class="faculty-name">{{ row.name }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="classCount" label="Số lớp" width="100" align="center" />
          <el-table-column prop="subjectCount" label="Số môn" width="100" align="center" />
          <el-table-column prop="userCount" label="Tài khoản" width="110" align="center" />
          <el-table-column prop="createdAt" label="Ngày tạo" width="130">
            <template #default="{ row }">
              <span class="text-secondary">{{ formatDate(row.createdAt) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="Hành động" width="200" fixed="right" align="right">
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

    <!-- Dialog Thêm / Sửa khoa -->
    <el-dialog
      v-model="dialogVisible"
      :title="isEditing ? 'Chỉnh sửa Khoa / Viện' : 'Thêm mới Khoa / Viện'"
      width="480px"
      destroy-on-close
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="custom-form"
        @submit.prevent
      >
        <el-form-item label="Mã khoa" prop="code">
          <el-input v-model="form.code" placeholder="Ví dụ: CNTT, DTVT..." maxlength="30" show-word-limit />
        </el-form-item>
        <el-form-item label="Tên khoa / Viện" prop="name">
          <el-input
            v-model="form.name"
            placeholder="Ví dụ: Khoa Công nghệ thông tin"
            maxlength="150"
            show-word-limit
            @keyup.enter="saveFaculty"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">Huỷ</el-button>
          <el-button type="primary" :loading="saving" @click="saveFaculty">
            {{ isEditing ? 'Lưu thay đổi' : 'Tạo mới' }}
          </el-button>
        </span>
      </template>
    </el-dialog>

    <!-- Xác nhận xoá -->
    <ConfirmDialog
      v-model="confirmDeleteVisible"
      type="danger"
      title="Xác nhận xoá khoa"
      :message="`Bạn có chắc chắn muốn xoá khoa '${selectedFaculty?.name}' (${selectedFaculty?.code})?`"
      :sub-message="deleteWarning"
      confirm-text="Xoá khoa"
      :loading="deleting"
      @confirm="executeDelete"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue';
import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
import { Plus, Edit, Delete } from '@element-plus/icons-vue';
import PageHeader from '@/components/ui/PageHeader.vue';
import DataTable from '@/components/ui/DataTable.vue';
import ConfirmDialog from '@/components/ui/ConfirmDialog.vue';
import { adminApi, type AdminFacultyItem } from '@/api/admin';

const loading = ref(false);
const faculties = ref<AdminFacultyItem[]>([]);
const total = ref(0);
const searchQuery = ref('');

async function loadFaculties() {
  loading.value = true;
  try {
    const res = await adminApi.getFaculties({ q: searchQuery.value, size: 50 });
    faculties.value = res.data.items;
    total.value = res.data.total;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải danh sách khoa');
  } finally {
    loading.value = false;
  }
}

function handleSearch(q: string) {
  searchQuery.value = q;
  loadFaculties();
}

// --- Thêm / sửa ---
const dialogVisible = ref(false);
const isEditing = ref(false);
const saving = ref(false);
const formRef = ref<FormInstance>();
const form = ref({ id: 0, code: '', name: '' });

const rules: FormRules = {
  code: [
    { required: true, message: 'Vui lòng nhập mã khoa', trigger: 'blur' },
    { max: 30, message: 'Mã khoa tối đa 30 ký tự', trigger: 'blur' },
  ],
  name: [
    { required: true, message: 'Vui lòng nhập tên khoa / viện', trigger: 'blur' },
    { max: 150, message: 'Tên khoa tối đa 150 ký tự', trigger: 'blur' },
  ],
};

function openCreateDialog() {
  isEditing.value = false;
  form.value = { id: 0, code: '', name: '' };
  dialogVisible.value = true;
}

function openEditDialog(item: AdminFacultyItem) {
  isEditing.value = true;
  form.value = { id: item.id, code: item.code, name: item.name };
  dialogVisible.value = true;
}

async function saveFaculty() {
  if (!formRef.value) return;
  const valid = await formRef.value.validate().catch(() => false);
  if (!valid) return;

  saving.value = true;
  const payload = { code: form.value.code.trim(), name: form.value.name.trim() };
  try {
    if (isEditing.value) {
      await adminApi.editFaculty(form.value.id, payload);
      ElMessage.success('Cập nhật khoa thành công');
    } else {
      await adminApi.createFaculty(payload);
      ElMessage.success('Thêm khoa thành công');
    }
    dialogVisible.value = false;
    await loadFaculties();
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể lưu khoa');
  } finally {
    saving.value = false;
  }
}

// --- Xoá ---
const confirmDeleteVisible = ref(false);
const deleting = ref(false);
const selectedFaculty = ref<AdminFacultyItem | null>(null);

const deleteWarning = computed(() => {
  const f = selectedFaculty.value;
  if (!f) return '';
  const used: string[] = [];
  if (f.classCount) used.push(`${f.classCount} lớp`);
  if (f.subjectCount) used.push(`${f.subjectCount} môn học`);
  if (f.userCount) used.push(`${f.userCount} tài khoản`);
  return used.length
    ? `Khoa đang có ${used.join(', ')} nên hệ thống sẽ không cho xoá.`
    : 'Khoa chưa có dữ liệu liên quan, có thể xoá an toàn.';
});

function confirmDelete(item: AdminFacultyItem) {
  selectedFaculty.value = item;
  confirmDeleteVisible.value = true;
}

async function executeDelete() {
  if (!selectedFaculty.value) return;
  deleting.value = true;
  try {
    await adminApi.deleteFaculty(selectedFaculty.value.id);
    ElMessage.success('Đã xoá khoa');
    confirmDeleteVisible.value = false;
    await loadFaculties();
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể xoá khoa');
    confirmDeleteVisible.value = false;
  } finally {
    deleting.value = false;
  }
}

function formatDate(dateStr?: string) {
  if (!dateStr) return '—';
  return new Date(dateStr).toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' });
}

onMounted(loadFaculties);
</script>

<style scoped>
.content-body {
  padding: 24px;
  max-width: var(--content-max);
}


.code-badge {
  display: inline-block;
  padding: 2px 8px;
  background: var(--bg-hover);
  color: var(--c-primary);
  border-radius: 4px;
  font-family: var(--font-mono, monospace);
  font-weight: 600;
  font-size: 13px;
}

.faculty-name {
  font-weight: 500;
  color: var(--text-primary);
}

.text-secondary {
  color: var(--text-secondary);
  font-size: 13px;
}
</style>
