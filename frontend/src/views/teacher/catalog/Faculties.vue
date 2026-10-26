<template>
  <div class="catalog-view">
    <PageHeader
      title="Khoa đang dạy"
      description="Các khoa / viện bạn đang giảng dạy. Dạy thêm khoa khác (vd. môn đại cương) thì thêm vào đây."
    >
      <template #actions>
        <el-button type="success" class="btn-cta" :disabled="available.length === 0 && !loadingAvailable" @click="openAddDialog">
          <el-icon><Plus /></el-icon>
          <span>Thêm khoa đang dạy</span>
        </el-button>
      </template>
    </PageHeader>

    <div class="content-body">
      <el-alert
        v-if="!loading && faculties.length === 0"
        type="warning"
        show-icon
        :closable="false"
        class="empty-alert"
        title="Bạn chưa có khoa đang dạy nào"
        description="Hãy thêm ít nhất một khoa để tạo môn học và lớp dạy. Nếu không thấy khoa cần chọn, nhờ quản trị viên thêm khoa vào danh mục."
      />

      <DataTable :total="faculties.length" :items-count="faculties.length" :loading="loading">
        <el-table v-loading="loading" :data="faculties" style="width: 100%" class="custom-table" row-key="facultyId">
          <el-table-column prop="code" label="Mã khoa" width="150">
            <template #default="{ row }">
              <span class="code-badge">{{ row.code }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="Tên khoa / Viện" min-width="240">
            <template #default="{ row }">
              <span class="faculty-name">{{ row.name }}</span>
              <el-tag v-if="row.primary" size="small" type="success" effect="light" class="primary-tag">Khoa chính</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="Môn học" width="100" align="center">
            <template #default="{ row }">{{ row.subjectCount }}</template>
          </el-table-column>
          <el-table-column label="Lớp sinh hoạt" width="130" align="center">
            <template #default="{ row }">{{ row.classCount }}</template>
          </el-table-column>
          <el-table-column label="Lớp dạy của tôi" width="140" align="center">
            <template #default="{ row }">{{ row.sectionCount }}</template>
          </el-table-column>
          <el-table-column label="Hành động" width="260" fixed="right" align="right">
            <template #default="{ row }">
              <el-button size="small" type="primary" plain @click="$router.push(`/catalog/subjects?facultyId=${row.facultyId}`)">
                <el-icon><View /></el-icon> Xem môn học
              </el-button>
              <el-tooltip
                v-if="row.primary"
                content="Khoa chính do quản trị viên gán cho tài khoản, không thể tự gỡ"
                placement="top"
              >
                <span>
                  <el-button size="small" type="danger" plain disabled>
                    <el-icon><Delete /></el-icon> Gỡ
                  </el-button>
                </span>
              </el-tooltip>
              <el-button v-else size="small" type="danger" plain @click="confirmRemove(row)">
                <el-icon><Delete /></el-icon> Gỡ
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </DataTable>
    </div>

    <!-- Thêm khoa đang dạy: chọn từ danh mục khoa do quản trị viên tạo -->
    <el-dialog v-model="dialogVisible" title="Thêm khoa đang dạy" width="480px" destroy-on-close>
      <el-form label-position="top" class="custom-form" @submit.prevent="addFaculty">
        <el-form-item label="Khoa / Viện">
          <el-select
            v-model="selectedFacultyId"
            filterable
            placeholder="Chọn khoa / viện bạn dạy thêm"
            style="width: 100%"
            :loading="loadingAvailable"
            no-data-text="Không còn khoa nào để thêm"
          >
            <el-option v-for="f in available" :key="f.id" :label="`${f.name} (${f.code})`" :value="f.id" />
          </el-select>
          <div class="hint-text">
            Danh mục khoa do quản trị viên quản lý. Chưa thấy khoa cần dạy? Nhờ quản trị viên thêm khoa mới.
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">Hủy</el-button>
          <el-button type="primary" :loading="saving" :disabled="!selectedFacultyId" @click="addFaculty">
            Thêm vào khoa đang dạy
          </el-button>
        </span>
      </template>
    </el-dialog>

    <ConfirmDialog
      v-model="confirmVisible"
      variant="danger"
      title="Gỡ khoa khỏi danh sách đang dạy"
      :message="`Gỡ khoa '${selected?.name}' (${selected?.code}) khỏi danh sách khoa đang dạy của bạn? Môn học và lớp của khoa vẫn được giữ nguyên.`"
      confirm-text="Gỡ khoa"
      :loading="removing"
      @confirm="executeRemove"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { ElMessage } from 'element-plus';
import { View, Plus, Delete } from '@element-plus/icons-vue';
import PageHeader from '@/components/ui/PageHeader.vue';
import DataTable from '@/components/ui/DataTable.vue';
import ConfirmDialog from '@/components/ui/ConfirmDialog.vue';
import { catalogApi, type FacultyItem, type TeachingFacultyItem } from '@/api/catalog';

const loading = ref(false);
const faculties = ref<TeachingFacultyItem[]>([]);

const dialogVisible = ref(false);
const loadingAvailable = ref(false);
const available = ref<FacultyItem[]>([]);
const selectedFacultyId = ref<number | undefined>(undefined);
const saving = ref(false);

const confirmVisible = ref(false);
const selected = ref<TeachingFacultyItem | null>(null);
const removing = ref(false);

async function loadFaculties() {
  loading.value = true;
  try {
    const res = await catalogApi.getTeachingFaculties();
    faculties.value = res.data;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải danh sách khoa đang dạy');
  } finally {
    loading.value = false;
  }
}

async function loadAvailable() {
  loadingAvailable.value = true;
  try {
    const res = await catalogApi.getAvailableFaculties();
    available.value = res.data;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải danh mục khoa');
  } finally {
    loadingAvailable.value = false;
  }
}

async function openAddDialog() {
  selectedFacultyId.value = undefined;
  dialogVisible.value = true;
  await loadAvailable();
}

async function addFaculty() {
  if (!selectedFacultyId.value) return;
  saving.value = true;
  try {
    await catalogApi.addTeachingFaculty(selectedFacultyId.value);
    ElMessage.success('Đã thêm khoa vào danh sách đang dạy');
    dialogVisible.value = false;
    await loadFaculties();
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể thêm khoa');
  } finally {
    saving.value = false;
  }
}

function confirmRemove(item: TeachingFacultyItem) {
  selected.value = item;
  confirmVisible.value = true;
}

async function executeRemove() {
  if (!selected.value) return;
  removing.value = true;
  try {
    await catalogApi.removeTeachingFaculty(selected.value.facultyId);
    ElMessage.success('Đã gỡ khoa khỏi danh sách đang dạy');
    confirmVisible.value = false;
    await loadFaculties();
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể gỡ khoa');
  } finally {
    removing.value = false;
  }
}

onMounted(() => {
  loadFaculties();
  loadAvailable();
});
</script>

<style scoped>
.content-body {
  padding: 24px;
  max-width: var(--content-max);
}

.empty-alert {
  margin-bottom: 16px;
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

.primary-tag {
  margin-left: 8px;
}

.hint-text {
  margin-top: 6px;
  font-size: 12px;
  color: var(--c-text-3);
}
</style>
