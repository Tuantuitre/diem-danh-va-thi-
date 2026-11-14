<template>
  <div class="admin-activity-view">
    <PageHeader
      title="Nhật ký Hoạt động Hệ thống"
      description="Theo dõi toàn bộ lịch sử đăng nhập, thao tác của quản trị viên và nhật ký hoạt động của giảng viên"
    />

    <div class="content-body">
      <el-tabs v-model="activeTab" type="card" class="activity-tabs" @tab-change="handleTabChange">
        <!-- TAB 1: LỊCH SỬ ĐĂNG NHẬP -->
        <el-tab-pane label="Lịch sử đăng nhập" name="login">
          <div class="filter-bar">
            <el-input
              v-model="loginSearchQuery"
              placeholder="Tìm theo username hoặc địa chỉ IP..."
              prefix-icon="Search"
              clearable
              style="width: 320px"
              @clear="searchLogin"
              @keyup.enter="searchLogin"
            />
            <el-button type="primary" plain @click="searchLogin">
              <el-icon><Refresh /></el-icon>
              <span>Làm mới</span>
            </el-button>
          </div>

          <DataTable
            :total="loginTotal"
            :items-count="loginLogs.length"
            :loading="loginLoading"
            :page="loginPage"
            :size="LOG_PAGE_SIZE"
            @page-change="onLoginPage"
          >
            <el-table
              v-loading="loginLoading"
              :data="loginLogs"
              style="width: 100%"
              class="custom-table"
            >
              <el-table-column prop="createdAt" label="Thời gian" width="180">
                <template #default="{ row }">
                  <span class="time-text">{{ formatTime(row.createdAt) }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="username" label="Tài khoản" width="160">
                <template #default="{ row }">
                  <span class="code-badge">{{ row.username }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="role" label="Vai trò" width="130">
                <template #default="{ row }">
                  <el-tag :type="getRoleTagType(row.role)" size="small">
                    {{ row.role }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="action" label="Trạng thái" width="170">
                <template #default="{ row }">
                  <el-tag
                    v-if="row.action === 'LOGIN'"
                    type="success"
                    size="small"
                    effect="light"
                  >
                    Đăng nhập thành công
                  </el-tag>
                  <el-tag
                    v-else-if="row.action === 'LOGIN_FAILED'"
                    type="danger"
                    size="small"
                    effect="light"
                  >
                    Đăng nhập thất bại
                  </el-tag>
                  <el-tag
                    v-else
                    type="info"
                    size="small"
                    effect="light"
                  >
                    {{ row.action }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="detail" label="Chi tiết" min-width="240">
                <template #default="{ row }">
                  <span>{{ row.detail || '—' }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="ipAddress" label="Địa chỉ IP" width="140">
                <template #default="{ row }">
                  <span class="ip-text">{{ row.ipAddress || '127.0.0.1' }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="userAgent" label="Thiết bị / Trình duyệt" min-width="180" show-overflow-tooltip>
                <template #default="{ row }">
                  <span class="text-secondary">{{ row.userAgent || '—' }}</span>
                </template>
              </el-table-column>
            </el-table>
          </DataTable>
        </el-tab-pane>

        <!-- TAB 2: THAO TÁC QUẢN TRỊ VIÊN -->
        <el-tab-pane label="Thao tác Quản trị viên" name="admin">
          <div class="filter-bar">
            <el-input
              v-model="adminSearchQuery"
              placeholder="Tìm theo username hoặc nội dung..."
              prefix-icon="Search"
              clearable
              style="width: 300px"
              @clear="searchAdmin"
              @keyup.enter="searchAdmin"
            />
            <el-select
              v-model="adminActionFilter"
              placeholder="Tất cả hành động"
              clearable
              style="width: 200px"
              @change="searchAdmin"
            >
              <el-option label="Tất cả hành động" value="" />
              <el-option label="Tạo tài khoản" value="CREATE_USER" />
              <el-option label="Sửa thông tin" value="UPDATE_USER" />
              <el-option label="Gán khoa" value="UPDATE_FACULTY" />
              <el-option label="Tạo khoa" value="CREATE_FACULTY" />
              <el-option label="Sửa khoa" value="EDIT_FACULTY" />
              <el-option label="Xoá khoa" value="DELETE_FACULTY" />
              <el-option label="Đổi vai trò" value="UPDATE_ROLE" />
              <el-option label="Khoá tài khoản" value="LOCK_USER" />
              <el-option label="Mở khoá tài khoản" value="UNLOCK_USER" />
              <el-option label="Đặt lại mật khẩu" value="RESET_PASSWORD" />
            </el-select>
            <el-date-picker
              v-model="adminDateRange"
              type="daterange"
              range-separator="đến"
              start-placeholder="Từ ngày"
              end-placeholder="Đến ngày"
              value-format="YYYY-MM-DD"
              style="width: 260px"
              @change="searchAdmin"
            />
            <el-button type="primary" plain @click="searchAdmin">
              <el-icon><Refresh /></el-icon>
              <span>Làm mới</span>
            </el-button>
          </div>

          <DataTable
            :total="adminTotal"
            :items-count="adminLogs.length"
            :loading="adminLoading"
            :page="adminPage"
            :size="LOG_PAGE_SIZE"
            @page-change="onAdminPage"
          >
            <el-table
              v-loading="adminLoading"
              :data="adminLogs"
              style="width: 100%"
              class="custom-table"
            >
              <el-table-column prop="createdAt" label="Thời gian" width="180">
                <template #default="{ row }">
                  <span class="time-text">{{ formatTime(row.createdAt) }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="username" label="Quản trị viên" width="160">
                <template #default="{ row }">
                  <span class="code-badge">{{ row.username }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="action" label="Hành động" width="180">
                <template #default="{ row }">
                  <el-tag :type="getActionTagType(row.action)" size="small">
                    {{ formatActionName(row.action) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="detail" label="Nội dung chi tiết" min-width="280">
                <template #default="{ row }">
                  <span>{{ row.detail }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="ipAddress" label="Địa chỉ IP" width="140">
                <template #default="{ row }">
                  <span class="ip-text">{{ row.ipAddress || '127.0.0.1' }}</span>
                </template>
              </el-table-column>
            </el-table>
          </DataTable>
        </el-tab-pane>

        <!-- TAB 3: THAO TÁC GIẢNG VIÊN -->
        <el-tab-pane label="Thao tác Giảng viên" name="teacher">
          <div class="filter-bar">
            <el-input
              v-model="teacherSearchQuery"
              placeholder="Tìm theo tên GV hoặc nội dung..."
              prefix-icon="Search"
              clearable
              style="width: 300px"
              @clear="searchTeacher"
              @keyup.enter="searchTeacher"
            />
            <el-select
              v-model="teacherActionFilter"
              placeholder="Tất cả hành động"
              clearable
              style="width: 220px"
              @change="searchTeacher"
            >
              <el-option label="Tất cả hành động" value="" />
              <el-option label="Tạo buổi điểm danh" value="CREATE_SESSION" />
              <el-option label="Mở điểm danh QR" value="OPEN_SESSION" />
              <el-option label="Đóng điểm danh" value="COMPLETE_SESSION" />
              <el-option label="Mở lại buổi" value="REOPEN_SESSION" />
              <el-option label="Chốt sổ điểm danh" value="FINALIZE_SESSION" />
              <el-option label="Mở khoá buổi đã chốt" value="UNLOCK_SESSION" />
            </el-select>
            <el-date-picker
              v-model="teacherDateRange"
              type="daterange"
              range-separator="đến"
              start-placeholder="Từ ngày"
              end-placeholder="Đến ngày"
              value-format="YYYY-MM-DD"
              style="width: 260px"
              @change="searchTeacher"
            />
            <el-button type="primary" plain @click="searchTeacher">
              <el-icon><Refresh /></el-icon>
              <span>Làm mới</span>
            </el-button>
          </div>

          <DataTable
            :total="teacherTotal"
            :items-count="teacherLogs.length"
            :loading="teacherLoading"
            :page="teacherPage"
            :size="LOG_PAGE_SIZE"
            @page-change="onTeacherPage"
          >
            <el-table
              v-loading="teacherLoading"
              :data="teacherLogs"
              style="width: 100%"
              class="custom-table"
            >
              <el-table-column prop="createdAt" label="Thời gian" width="180">
                <template #default="{ row }">
                  <span class="time-text">{{ formatTime(row.createdAt) }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="username" label="Giảng viên" width="160">
                <template #default="{ row }">
                  <span class="code-badge">{{ row.username }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="action" label="Hành động" width="190">
                <template #default="{ row }">
                  <el-tag :type="getActionTagType(row.action)" size="small">
                    {{ formatActionName(row.action) }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="detail" label="Nội dung chi tiết" min-width="280">
                <template #default="{ row }">
                  <span>{{ row.detail }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="ipAddress" label="Địa chỉ IP" width="140">
                <template #default="{ row }">
                  <span class="ip-text">{{ row.ipAddress || '127.0.0.1' }}</span>
                </template>
              </el-table-column>
            </el-table>
          </DataTable>
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { ElMessage } from 'element-plus';
import { Refresh } from '@element-plus/icons-vue';
import PageHeader from '@/components/ui/PageHeader.vue';
import DataTable from '@/components/ui/DataTable.vue';
import { activityApi, type ActivityLogItem } from '@/api/activity';

const activeTab = ref('login');
const LOG_PAGE_SIZE = 50;

// --- Tab 1: Login History ---
const loginLogs = ref<ActivityLogItem[]>([]);
const loginTotal = ref(0);
const loginLoading = ref(false);
const loginSearchQuery = ref('');
const loginPage = ref(0);

async function loadLoginHistory() {
  loginLoading.value = true;
  try {
    const res = await activityApi.getLoginHistory({
      q: loginSearchQuery.value || undefined,
      page: loginPage.value,
      size: LOG_PAGE_SIZE,
    });
    loginLogs.value = res.data.items;
    loginTotal.value = res.data.total;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải lịch sử đăng nhập');
  } finally {
    loginLoading.value = false;
  }
}

// --- Tab 2: Admin Logs ---
const adminLogs = ref<ActivityLogItem[]>([]);
const adminTotal = ref(0);
const adminLoading = ref(false);
const adminSearchQuery = ref('');
const adminActionFilter = ref('');
const adminDateRange = ref<[string, string] | null>(null);
const adminPage = ref(0);

async function loadAdminLogs() {
  adminLoading.value = true;
  try {
    const res = await activityApi.getLogs({
      role: 'ADMIN',
      action: adminActionFilter.value || undefined,
      q: adminSearchQuery.value || undefined,
      fromDate: adminDateRange.value ? adminDateRange.value[0] : undefined,
      toDate: adminDateRange.value ? adminDateRange.value[1] : undefined,
      page: adminPage.value,
      size: LOG_PAGE_SIZE,
    });
    adminLogs.value = res.data.items;
    adminTotal.value = res.data.total;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải nhật ký quản trị viên');
  } finally {
    adminLoading.value = false;
  }
}

// --- Tab 3: Teacher Logs ---
const teacherLogs = ref<ActivityLogItem[]>([]);
const teacherTotal = ref(0);
const teacherLoading = ref(false);
const teacherSearchQuery = ref('');
const teacherActionFilter = ref('');
const teacherDateRange = ref<[string, string] | null>(null);
const teacherPage = ref(0);

async function loadTeacherLogs() {
  teacherLoading.value = true;
  try {
    const res = await activityApi.getLogs({
      role: 'TEACHER',
      action: teacherActionFilter.value || undefined,
      q: teacherSearchQuery.value || undefined,
      fromDate: teacherDateRange.value ? teacherDateRange.value[0] : undefined,
      toDate: teacherDateRange.value ? teacherDateRange.value[1] : undefined,
      page: teacherPage.value,
      size: LOG_PAGE_SIZE,
    });
    teacherLogs.value = res.data.items;
    teacherTotal.value = res.data.total;
  } catch (err: any) {
    ElMessage.error(err.message || 'Không thể tải nhật ký giảng viên');
  } finally {
    teacherLoading.value = false;
  }
}

function onLoginPage(p: number) { loginPage.value = p; loadLoginHistory(); }
function onAdminPage(p: number) { adminPage.value = p; loadAdminLogs(); }
function onTeacherPage(p: number) { teacherPage.value = p; loadTeacherLogs(); }

function searchLogin() { loginPage.value = 0; loadLoginHistory(); }
function searchAdmin() { adminPage.value = 0; loadAdminLogs(); }
function searchTeacher() { teacherPage.value = 0; loadTeacherLogs(); }

function handleTabChange(tabName: any) {
  if (tabName === 'login') loadLoginHistory();
  else if (tabName === 'admin') loadAdminLogs();
  else if (tabName === 'teacher') loadTeacherLogs();
}

function formatTime(val: string) {
  if (!val) return '—';
  const d = new Date(val);
  if (isNaN(d.getTime())) return val;
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
}

function getRoleTagType(role: string): any {
  if (role === 'ADMIN') return 'danger';
  if (role === 'TEACHER') return 'primary';
  if (role === 'MANAGER') return 'warning';
  return 'info';
}

function getActionTagType(action: string): any {
  if (action.includes('LOCK_USER') || action.includes('RESET') || action.includes('DELETE')) return 'danger';
  if (action.includes('CREATE') || action.includes('OPEN')) return 'success';
  if (action.includes('FINALIZE') || action.includes('COMPLETE')) return 'info';
  return 'primary';
}

function formatActionName(action: string): string {
  const map: Record<string, string> = {
    CREATE_USER: 'Tạo tài khoản',
    UPDATE_USER: 'Sửa tài khoản',
    UPDATE_FACULTY: 'Gán khoa',
    CREATE_FACULTY: 'Tạo khoa',
    EDIT_FACULTY: 'Sửa khoa',
    DELETE_FACULTY: 'Xoá khoa',
    UPDATE_ROLE: 'Đổi vai trò',
    LOCK_USER: 'Khoá tài khoản',
    UNLOCK_USER: 'Mở khoá',
    RESET_PASSWORD: 'Đặt lại MK',
    CREATE_SESSION: 'Tạo buổi điểm danh',
    OPEN_SESSION: 'Mở điểm danh QR',
    COMPLETE_SESSION: 'Đóng điểm danh',
    REOPEN_SESSION: 'Mở lại điểm danh',
    FINALIZE_SESSION: 'Chốt sổ điểm danh',
    UNLOCK_SESSION: 'Mở khoá buổi chốt',
  };
  return map[action] || action;
}

onMounted(() => {
  loadLoginHistory();
});
</script>

<style scoped>
.content-body {
  padding: 24px;
  max-width: var(--content-max);
}

.activity-tabs {
  background: #ffffff;
  padding: 16px;
  border-radius: 8px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.05);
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

.time-text {
  font-family: monospace;
  font-size: 13px;
  color: var(--c-text-primary, #0f172a);
}

.ip-text {
  font-family: monospace;
  font-size: 12px;
  color: var(--c-text-muted, #64748b);
}

.text-secondary {
  color: var(--c-text-muted, #64748b);
  font-size: 13px;
}
</style>
