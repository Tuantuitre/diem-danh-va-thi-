<template>
  <div class="admin-users-view">
    <PageHeader
      title="Quản lý Tài khoản & Phân quyền"
      description="Quản lý người dùng, phân quyền ADMIN/TEACHER, tạo tài khoản mới, khoá và mở khoá tài khoản"
    >
      <template #actions>
        <el-button type="success" class="btn-cta" @click="openCreateDialog">
          <el-icon><Plus /></el-icon>
          <span>Tạo tài khoản mới</span>
        </el-button>
      </template>
    </PageHeader>

    <div class="content-body">
      <!-- Bộ lọc và tìm kiếm -->
      <div class="filter-bar">
        <el-input
          v-model="searchQuery"
          placeholder="Tìm theo username, họ tên, email..."
          prefix-icon="Search"
          clearable
          class="filter-search"
          @clear="loadUsers"
          @keyup.enter="loadUsers"
        />

        <el-select
          v-model="roleFilter"
          placeholder="Tất cả vai trò"
          clearable
          class="filter-select"
          @change="loadUsers"
        >
          <el-option label="Tất cả vai trò" value="" />
          <el-option label="Quản trị viên (ADMIN)" value="ADMIN" />
          <el-option label="Quản lý Khoa (MANAGER)" value="MANAGER" />
          <el-option label="Giảng viên (TEACHER)" value="TEACHER" />
        </el-select>

        <el-select
          v-model="statusFilter"
          placeholder="Tất cả trạng thái"
          clearable
          class="filter-select"
          @change="loadUsers"
        >
          <el-option label="Tất cả trạng thái" value="" />
          <el-option label="Hoạt động" value="ACTIVE" />
          <el-option label="Bị khoá" value="LOCKED" />
        </el-select>

        <el-button type="primary" plain @click="loadUsers">
          <el-icon><Refresh /></el-icon>
          <span>Làm mới</span>
        </el-button>
      </div>

      <!-- Bảng danh sách người dùng -->
      <DataTable
        :total="total"
        :items-count="users.length"
        :loading="loading"
        :current-page="currentPage"
        :page-size="pageSize"
        @page-change="handlePageChange"
        @size-change="handleSizeChange"
      >
        <el-table
          v-loading="loading"
          :data="users"
          style="width: 100%"
          class="custom-table"
        >
          <el-table-column prop="username" label="Tài khoản" min-width="150">
            <template #default="{ row }">
              <div class="user-cell">
                <span class="user-cell__username">{{ row.username }}</span>
                <el-tag
                  v-if="isCurrentUser(row)"
                  size="small"
                  type="primary"
                  effect="plain"
                  round
                  class="user-cell__self-tag"
                >
                  Bạn (Hiện tại)
                </el-tag>
              </div>
            </template>
          </el-table-column>

          <el-table-column prop="fullName" label="Họ và tên" min-width="180">
            <template #default="{ row }">
              <span class="font-medium text-slate-800">{{ row.fullName }}</span>
            </template>
          </el-table-column>

          <el-table-column prop="email" label="Email" min-width="180">
            <template #default="{ row }">
              <span class="text-secondary">{{ row.email || '—' }}</span>
            </template>
          </el-table-column>

          <el-table-column prop="role" label="Vai trò" width="140">
            <template #default="{ row }">
              <span
                class="status-pill"
                :class="row.role === 'ADMIN' ? 'status-pill--danger' : row.role === 'MANAGER' ? 'status-pill--warning' : 'status-pill--info'"
              >
                <span class="status-pill__dot"></span>
                {{ row.role }}
              </span>
            </template>
          </el-table-column>

          <el-table-column prop="facultyName" label="Khoa (chính)" min-width="150">
            <template #default="{ row }">
              <span>{{ getFacultyName(row.facultyId) }}</span>
            </template>
          </el-table-column>

          <el-table-column prop="status" label="Trạng thái" width="170">
            <template #default="{ row }">
              <span v-if="row.lockedUntil" class="status-pill status-pill--orange">
                <span class="status-pill__dot"></span>
                Khoá tạm (cấp {{ row.lockLevel }})
              </span>
              <span v-else-if="row.status === 'LOCKED'" class="status-pill status-pill--danger">
                <span class="status-pill__dot"></span>
                Bị khoá
              </span>
              <span v-else class="status-pill status-pill--success">
                <span class="status-pill__dot"></span>
                Hoạt động
              </span>
            </template>
          </el-table-column>

          <el-table-column label="Hành động" width="280" fixed="right" align="right">
            <template #default="{ row }">
              <div class="action-buttons">
                <!-- Nút Sửa thông tin -->
                <el-button
                  size="small"
                  plain
                  @click="openEditDialog(row)"
                >
                  <el-icon><Edit /></el-icon>
                  <span>Sửa</span>
                </el-button>

                <!-- Nút Đặt lại mật khẩu -->
                <el-button
                  size="small"
                  type="warning"
                  plain
                  @click="confirmResetPassword(row)"
                >
                  <el-icon><Key /></el-icon>
                  <span>Reset pass</span>
                </el-button>

                <!-- Nút Mở khoá (khi bị khoá hoặc tạm khoá) -->
                <el-button
                  v-if="row.status === 'LOCKED' || row.lockedUntil"
                  size="small"
                  type="success"
                  plain
                  @click="confirmUnlock(row)"
                >
                  <el-icon><Unlock /></el-icon>
                  <span>Mở khoá</span>
                </el-button>

                <!-- Nút Khoá (khi đang hoạt động) -->
                <template v-else>
                  <!-- Nếu là chính tài khoản admin đang đăng nhập: TUYỆT ĐỐI KHÔNG ĐƯỢC PHÉP TỰ KHOÁ -->
                  <el-tooltip
                    v-if="isCurrentUser(row)"
                    content="Quản trị viên tuyệt đối không được phép tự khoá tài khoản chính mình"
                    placement="top"
                  >
                    <span class="disabled-wrapper">
                      <el-button
                        size="small"
                        type="danger"
                        plain
                        disabled
                      >
                        <el-icon><Lock /></el-icon>
                        <span>Khoá</span>
                      </el-button>
                    </span>
                  </el-tooltip>

                  <!-- Tài khoản người khác: cho phép khoá -->
                  <el-button
                    v-else
                    size="small"
                    type="danger"
                    plain
                    @click="confirmLock(row)"
                  >
                    <el-icon><Lock /></el-icon>
                    <span>Khoá</span>
                  </el-button>
                </template>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </DataTable>
    </div>

    <!-- DIALOG: TẠO TÀI KHOẢN MỚI -->
    <el-dialog
      v-model="createDialogVisible"
      title="Tạo tài khoản người dùng mới"
      width="520px"
      destroy-on-close
    >
      <el-form
        ref="createFormRef"
        :model="createForm"
        :rules="createRules"
        label-position="top"
        class="custom-form"
      >
        <el-form-item label="Tên đăng nhập (Username)" prop="username">
          <el-input
            v-model="createForm.username"
            placeholder="Ví dụ: gv03, cb01, teacher_cntt..."
            maxlength="50"
            clearable
          />
        </el-form-item>

        <el-form-item label="Họ và tên" prop="fullName">
          <el-input
            v-model="createForm.fullName"
            placeholder="Ví dụ: ThS. Lê Văn C..."
            maxlength="150"
            clearable
          />
        </el-form-item>

        <el-form-item label="Địa chỉ Email" prop="email">
          <el-input
            v-model="createForm.email"
            placeholder="Ví dụ: levanc@school.edu.vn"
            maxlength="100"
            clearable
          />
        </el-form-item>

        <el-form-item label="Vai trò hệ thống" prop="role">
          <el-radio-group v-model="createForm.role">
            <el-radio value="TEACHER">
              <span class="font-medium">Giảng viên (TEACHER)</span>
            </el-radio>
            <el-radio value="MANAGER">
              <span class="font-medium text-warning">Quản lý Khoa (MANAGER)</span>
            </el-radio>
            <el-radio value="ADMIN">
              <span class="font-medium text-danger">Quản trị viên (ADMIN)</span>
            </el-radio>
          </el-radio-group>
        </el-form-item>

        <el-form-item
          v-if="createForm.role === 'TEACHER' || createForm.role === 'MANAGER'"
          :label="createForm.role === 'MANAGER' ? 'Khoa trực thuộc (Bắt buộc với Quản lý)' : 'Khoa đang dạy (khoa chính)'"
          prop="facultyId"
          :rules="createForm.role === 'MANAGER' ? [{ required: true, message: 'Vui lòng chọn khoa trực thuộc', trigger: 'change' }] : []"
        >
          <el-select
            v-model="createForm.facultyId"
            placeholder="Chọn khoa trực thuộc"
            clearable
            style="width: 100%"
          >
            <el-option
              v-for="f in faculties"
              :key="f.id"
              :label="`${f.code} - ${f.name}`"
              :value="f.id"
            />
          </el-select>
        </el-form-item>

        <el-form-item label="Mật khẩu ban đầu" prop="password">
          <el-input
            v-model="createForm.password"
            type="password"
            show-password
            placeholder="Mặc định: 123456 (để trống nếu muốn dùng mặc định)"
            maxlength="50"
          />
          <div class="form-tip">
            Người dùng sẽ bắt buộc phải đổi mật khẩu ở lần đăng nhập đầu tiên.
          </div>
        </el-form-item>
      </el-form>

      <template #footer>
        <span class="dialog-footer">
          <el-button @click="createDialogVisible = false">Huỷ</el-button>
          <el-button type="success" :loading="submitting" @click="handleCreateUser">
            Tạo tài khoản
          </el-button>
        </span>
      </template>
    </el-dialog>

    <!-- DIALOG: CHỈNH SỬA TÀI KHOẢN -->
    <el-dialog
      v-model="editDialogVisible"
      :title="`Chỉnh sửa tài khoản: ${editingUser?.username}`"
      width="520px"
      destroy-on-close
    >
      <el-form
        ref="editFormRef"
        :model="editForm"
        :rules="editRules"
        label-position="top"
        class="custom-form"
      >
        <el-form-item label="Tên đăng nhập (Username)" prop="username">
          <el-input
            v-model="editForm.username"
            :disabled="isCurrentUser(editingUser)"
            placeholder="Tên đăng nhập..."
            maxlength="50"
          />
          <div v-if="isCurrentUser(editingUser)" class="form-tip text-warning">
            Không thể tự đổi tên đăng nhập của tài khoản đang đăng nhập.
          </div>
          <div v-else class="form-tip">
            Đổi tên đăng nhập: người dùng phải dùng tên mới ở lần đăng nhập tới.
          </div>
        </el-form-item>

        <el-form-item label="Họ và tên" prop="fullName">
          <el-input
            v-model="editForm.fullName"
            placeholder="Nhập họ và tên..."
            maxlength="150"
            clearable
          />
        </el-form-item>

        <el-form-item label="Địa chỉ Email" prop="email">
          <el-input
            v-model="editForm.email"
            placeholder="Ví dụ: user@school.edu.vn"
            maxlength="100"
            clearable
          />
        </el-form-item>

        <el-form-item label="Vai trò" prop="role">
          <el-select
            v-model="editForm.role"
            :disabled="isCurrentUser(editingUser)"
            style="width: 100%"
          >
            <el-option label="Quản trị viên (ADMIN)" value="ADMIN" />
            <el-option label="Quản lý Khoa (MANAGER)" value="MANAGER" />
            <el-option label="Giảng viên (TEACHER)" value="TEACHER" />
          </el-select>
          <div v-if="isCurrentUser(editingUser)" class="form-tip text-warning">
            Không thể thay đổi vai trò của chính tài khoản quản trị đang đăng nhập.
          </div>
        </el-form-item>

        <el-form-item
          v-if="editForm.role === 'TEACHER' || editForm.role === 'MANAGER'"
          :label="editForm.role === 'MANAGER' ? 'Khoa trực thuộc (Bắt buộc với Quản lý)' : 'Khoa đang dạy (khoa chính)'"
          prop="facultyId"
          :rules="editForm.role === 'MANAGER' ? [{ required: true, message: 'Vui lòng chọn khoa trực thuộc', trigger: 'change' }] : []"
        >
          <el-select
            v-model="editForm.facultyId"
            placeholder="Chọn khoa"
            clearable
            style="width: 100%"
          >
            <el-option
              v-for="f in faculties"
              :key="f.id"
              :label="`${f.code} - ${f.name}`"
              :value="f.id"
            />
          </el-select>
        </el-form-item>
      </el-form>

      <template #footer>
        <span class="dialog-footer">
          <el-button @click="editDialogVisible = false">Huỷ</el-button>
          <el-button type="primary" :loading="submitting" @click="handleUpdateUser">
            Lưu thay đổi
          </el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue';
import PageHeader from '@/components/ui/PageHeader.vue';
import DataTable from '@/components/ui/DataTable.vue';
import {
  Plus,
  Refresh,
  Lock,
  Unlock,
  Edit,
  Key,
} from '@element-plus/icons-vue';
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus';
import { adminApi, type AdminUserItem } from '@/api/admin';
import { catalogApi, type FacultyItem } from '@/api/catalog';

// State danh sách
const loading = ref(false);
const users = ref<AdminUserItem[]>([]);
const faculties = ref<FacultyItem[]>([]);
const total = ref(0);
const currentPage = ref(1);
const pageSize = ref(20);
const searchQuery = ref('');
const roleFilter = ref('');
const statusFilter = ref('');

// Lấy thông tin user hiện tại từ sessionStorage
const currentUserStr = sessionStorage.getItem('user');
const currentUser = currentUserStr ? JSON.parse(currentUserStr) : null;

function isCurrentUser(row?: AdminUserItem | null): boolean {
  if (!row || !currentUser) return false;
  return (
    row.username === currentUser.username ||
    (currentUser.id && row.id === currentUser.id)
  );
}

function getFacultyName(facultyId?: number): string {
  if (!facultyId) return '—';
  const found = faculties.value.find((f) => f.id === facultyId);
  return found ? `${found.code} - ${found.name}` : `#${facultyId}`;
}

// Tải danh sách người dùng từ API
async function loadUsers() {
  loading.value = true;
  try {
    const res = await adminApi.getUsers({
      q: searchQuery.value.trim() || undefined,
      role: roleFilter.value || undefined,
      status: statusFilter.value || undefined,
      page: currentPage.value - 1,
      size: pageSize.value,
    });
    users.value = res.data.items || [];
    total.value = res.data.total || 0;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải danh sách tài khoản');
  } finally {
    loading.value = false;
  }
}

// Tải danh sách khoa
async function loadFaculties() {
  try {
    const res = await catalogApi.getAllFaculties();
    faculties.value = res.data || [];
  } catch {
    // Không bắt buộc chặn nếu lỗi load faculties
  }
}

function handlePageChange(page: number) {
  currentPage.value = page;
  loadUsers();
}

function handleSizeChange(size: number) {
  pageSize.value = size;
  currentPage.value = 1;
  loadUsers();
}

// --- TẠO TÀI KHOẢN MỚI ---
const createDialogVisible = ref(false);
const submitting = ref(false);
const createFormRef = ref<FormInstance>();
const createForm = reactive({
  username: '',
  fullName: '',
  email: '',
  role: 'TEACHER',
  facultyId: null as number | null,
  password: '',
});

const createRules: FormRules = {
  username: [
    { required: true, message: 'Vui lòng nhập tên đăng nhập', trigger: 'blur' },
    { min: 3, max: 50, message: 'Tên đăng nhập từ 3 đến 50 ký tự', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]+$/, message: 'Tên đăng nhập chỉ gồm chữ cái, số và dấu gạch dưới', trigger: 'blur' },
  ],
  fullName: [
    { required: true, message: 'Vui lòng nhập họ và tên', trigger: 'blur' },
  ],
  email: [
    { type: 'email', message: 'Địa chỉ email không hợp lệ', trigger: 'blur' },
  ],
  role: [
    { required: true, message: 'Vui lòng chọn vai trò', trigger: 'change' },
  ],
};

function openCreateDialog() {
  createForm.username = '';
  createForm.fullName = '';
  createForm.email = '';
  createForm.role = 'TEACHER';
  createForm.facultyId = null;
  createForm.password = '';
  createDialogVisible.value = true;
}

async function handleCreateUser() {
  if (!createFormRef.value) return;
  const valid = await createFormRef.value.validate().catch(() => false);
  if (!valid) return;

  submitting.value = true;
  try {
    await adminApi.createUser({
      username: createForm.username.trim(),
      fullName: createForm.fullName.trim(),
      email: createForm.email.trim() || undefined,
      role: createForm.role,
      facultyId: (createForm.role === 'TEACHER' || createForm.role === 'MANAGER') ? createForm.facultyId : null,
      password: createForm.password.trim() || undefined,
    });

    const initialPwd = createForm.password.trim() || '123456';
    ElMessage.success({
      message: `Tạo tài khoản "${createForm.username}" thành công! Mật khẩu khởi tạo: ${initialPwd}`,
      duration: 6000,
    });
    createDialogVisible.value = false;
    await loadUsers();
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi tạo tài khoản');
  } finally {
    submitting.value = false;
  }
}

// --- CHỈNH SỬA TÀI KHOẢN ---
const editDialogVisible = ref(false);
const editingUser = ref<AdminUserItem | null>(null);
const editFormRef = ref<FormInstance>();
const editForm = reactive({
  username: '',
  fullName: '',
  email: '',
  role: 'TEACHER',
  facultyId: null as number | null,
});

const editRules: FormRules = {
  username: [
    { required: true, message: 'Vui lòng nhập tên đăng nhập', trigger: 'blur' },
    { min: 3, max: 50, message: 'Tên đăng nhập từ 3 đến 50 ký tự', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_]+$/, message: 'Tên đăng nhập chỉ gồm chữ cái, số và dấu gạch dưới', trigger: 'blur' },
  ],
  fullName: [
    { required: true, message: 'Vui lòng nhập họ và tên', trigger: 'blur' },
  ],
  email: [
    { type: 'email', message: 'Địa chỉ email không hợp lệ', trigger: 'blur' },
  ],
};

function openEditDialog(row: AdminUserItem) {
  editingUser.value = row;
  editForm.username = row.username;
  editForm.fullName = row.fullName;
  editForm.email = row.email || '';
  editForm.role = row.role;
  editForm.facultyId = row.facultyId || null;
  editDialogVisible.value = true;
}

async function handleUpdateUser() {
  if (!editFormRef.value || !editingUser.value) return;
  const valid = await editFormRef.value.validate().catch(() => false);
  if (!valid) return;

  submitting.value = true;
  try {
    await adminApi.updateUser(editingUser.value.id, {
      username: isCurrentUser(editingUser.value) ? undefined : editForm.username.trim(),
      fullName: editForm.fullName.trim(),
      email: editForm.email.trim() || undefined,
      facultyId: (editForm.role === 'TEACHER' || editForm.role === 'MANAGER') ? editForm.facultyId : null,
    });

    // Cập nhật vai trò nếu thay đổi và không phải tài khoản chính mình
    if (editForm.role !== editingUser.value.role && !isCurrentUser(editingUser.value)) {
      await adminApi.updateRole(editingUser.value.id, editForm.role);
    }

    ElMessage.success('Cập nhật tài khoản thành công!');
    editDialogVisible.value = false;
    await loadUsers();
  } catch (err: any) {
    ElMessage.error(err.message || 'Lỗi khi cập nhật tài khoản');
  } finally {
    submitting.value = false;
  }
}

// --- KHOÁ TÀI KHOẢN ---
async function confirmLock(row: AdminUserItem) {
  // BẢO VỆ TUYỆT ĐỐI: Không cho phép tự khoá tài khoản chính mình
  if (isCurrentUser(row)) {
    ElMessage.error('Quản trị viên tuyệt đối không được phép tự khoá tài khoản của chính mình!');
    return;
  }

  try {
    await ElMessageBox.confirm(
      `Bạn có chắc chắn muốn khoá tài khoản "${row.username}" (${row.fullName})? Sau khi khoá, người dùng sẽ không thể đăng nhập vào hệ thống.`,
      'Xác nhận khoá tài khoản',
      {
        confirmButtonText: 'Khoá tài khoản',
        cancelButtonText: 'Huỷ bỏ',
        type: 'warning',
      }
    );

    await adminApi.updateStatus(row.id, 'LOCKED');
    ElMessage.warning(`Đã khoá tài khoản "${row.username}" thành công`);
    await loadUsers();
  } catch (err: any) {
    if (err !== 'cancel') {
      ElMessage.error(err.message || 'Lỗi khi khoá tài khoản');
    }
  }
}

// --- MỞ KHOÁ TÀI KHOẢN ---
async function confirmUnlock(row: AdminUserItem) {
  try {
    await ElMessageBox.confirm(
      `Mở khoá cho tài khoản "${row.username}"? Bộ đếm lần nhập sai mật khẩu cũng sẽ được đặt lại về 0.`,
      'Xác nhận mở khoá',
      {
        confirmButtonText: 'Mở khoá',
        cancelButtonText: 'Huỷ bỏ',
        type: 'info',
      }
    );

    await adminApi.unlockUser(row.id);
    ElMessage.success(`Đã mở khoá tài khoản "${row.username}" thành công`);
    await loadUsers();
  } catch (err: any) {
    if (err !== 'cancel') {
      ElMessage.error(err.message || 'Lỗi khi mở khoá tài khoản');
    }
  }
}

// --- ĐẶT LẠI MẬT KHẨU ---
async function confirmResetPassword(row: AdminUserItem) {
  try {
    await ElMessageBox.confirm(
      `Đặt lại mật khẩu cho tài khoản "${row.username}"? Hệ thống sẽ sinh một mật khẩu tạm ngẫu nhiên và yêu cầu đổi mật khẩu ở lần đăng nhập tới.`,
      'Đặt lại mật khẩu',
      {
        confirmButtonText: 'Đặt lại mật khẩu',
        cancelButtonText: 'Huỷ',
        type: 'warning',
      }
    );

    const res = await adminApi.resetPassword(row.id);
    const tempPass = res.data.tempPassword;

    await ElMessageBox.alert(
      `<div style="font-size: 14px; line-height: 1.6;">
        <p>Mật khẩu tạm thời mới của <strong>${row.username}</strong> là:</p>
        <div style="font-size: 18px; font-weight: 700; color: #16a34a; background: #f0fdf4; padding: 10px; border-radius: 6px; border: 1px dashed #86efac; text-align: center; margin: 12px 0;">
          ${tempPass}
        </div>
        <p style="color: #64748b; font-size: 13px;">Hãy sao chép và gửi mật khẩu này cho người dùng. Người dùng sẽ được yêu cầu đổi mật khẩu ngay sau khi đăng nhập.</p>
      </div>`,
      'Đặt lại mật khẩu thành công',
      {
        dangerouslyUseHTMLString: true,
        confirmButtonText: 'Đã sao chép & Đóng',
      }
    );
    await loadUsers();
  } catch (err: any) {
    if (err !== 'cancel') {
      ElMessage.error(err.message || 'Lỗi khi đặt lại mật khẩu');
    }
  }
}

onMounted(() => {
  loadUsers();
  loadFaculties();
});
</script>

<style scoped lang="scss">
.content-body {
  padding: 24px;
  max-width: var(--content-max);
}

.filter-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  margin-bottom: 20px;

  .filter-search {
    flex: 1;
    min-width: 260px;
  }

  .filter-select {
    width: 180px;
  }
}

.user-cell {
  display: flex;
  align-items: center;
  gap: 8px;

  &__username {
    font-weight: 600;
    color: #1e293b;
  }

  &__self-tag {
    font-size: 11px;
    height: 20px;
    line-height: 18px;
    padding: 0 6px;
  }
}

.action-buttons {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 6px;
}

.disabled-wrapper {
  display: inline-block;
  cursor: not-allowed;
}

.form-tip {
  font-size: 12px;
  color: #64748b;
  margin-top: 4px;
}
</style>
