<template>
  <div class="layout-container">
    <!-- Manager Sidebar -->
    <aside class="layout-sidebar" :class="{ 'is-collapsed': isCollapsed }">
      <div class="layout-sidebar__logo">
        <div class="logo-icon">🏛️</div>
        <span v-if="!isCollapsed" class="logo-text">QR Attend & Exam</span>
      </div>

      <div v-if="!isCollapsed" class="layout-sidebar__profile">
        <div class="profile-avatar-wrap">
          <div class="profile-avatar">M</div>
          <span class="profile-online-dot"></span>
        </div>
        <div class="profile-info">
          <div class="profile-name">{{ user?.fullName || 'Quản lý Khoa' }}</div>
          <div class="profile-role">@{{ user?.username || 'manager' }} (KHOA)</div>
        </div>
      </div>

      <nav class="layout-sidebar__menu">
        <div class="menu-group-header" v-if="!isCollapsed">QUẢN TRỊ KHOA / VIỆN</div>
        <router-link to="/manager" class="menu-item" active-class="is-active" exact>
          <el-icon class="menu-icon"><DataBoard /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Tổng quan Khoa</span>
        </router-link>
        <router-link to="/manager/classes" class="menu-item" active-class="is-active">
          <el-icon class="menu-icon"><School /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Lớp dạy của khoa</span>
        </router-link>
        <router-link to="/manager/attendance" class="menu-item" active-class="is-active">
          <el-icon class="menu-icon"><Calendar /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Thống kê điểm danh</span>
        </router-link>
        <router-link to="/manager/bans" class="menu-item" active-class="is-active">
          <el-icon class="menu-icon"><WarningFilled /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Danh sách cấm thi</span>
        </router-link>
        <router-link to="/manager/grades" class="menu-item" active-class="is-active">
          <el-icon class="menu-icon"><TrendCharts /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Bảng điểm & Phổ điểm</span>
        </router-link>
      </nav>
    </aside>

    <!-- Main Content Area -->
    <div class="layout-main">
      <header class="layout-topbar">
        <div class="layout-topbar__left">
          <button class="topbar-toggle-btn" @click="isCollapsed = !isCollapsed">
            <el-icon><Fold v-if="!isCollapsed" /><Expand v-else /></el-icon>
          </button>
          <span class="topbar-breadcrumb">Quản lý Khoa / {{ currentTitle }}</span>
        </div>

        <div class="layout-topbar__right">
          <el-dropdown trigger="click" @command="handleUserCommand">
            <div class="topbar-user">
              <div class="topbar-avatar">M</div>
              <span class="topbar-name">{{ user?.fullName || 'Quản lý Khoa' }}</span>
              <el-icon><CaretBottom /></el-icon>
            </div>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="changePassword">
                  <el-icon><Key /></el-icon>
                  <span>Đổi mật khẩu</span>
                </el-dropdown-item>
                <el-dropdown-item divided command="logout">
                  <el-icon><SwitchButton /></el-icon>
                  <span style="color: var(--c-danger);">Đăng xuất</span>
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>

      <main class="layout-content">
        <router-view v-slot="{ Component }">
          <transition name="page" mode="out-in" :duration="{ enter: 900, leave: 90 }">
            <component :is="Component" />
          </transition>
        </router-view>
      </main>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessageBox, ElMessage } from 'element-plus';

const route = useRoute();
const router = useRouter();
const isCollapsed = ref(false);

const userStr = localStorage.getItem('user') || sessionStorage.getItem('user');
const user = userStr ? JSON.parse(userStr) : null;

const currentTitle = computed(() => {
  const p = route.path;
  if (p.includes('/classes')) return 'Lớp dạy của khoa';
  if (p.includes('/attendance')) return 'Thống kê điểm danh';
  if (p.includes('/bans')) return 'Danh sách cấm thi';
  if (p.includes('/grades')) return 'Bảng điểm & Phổ điểm';
  return 'Tổng quan hoạt động Khoa';
});

async function handleUserCommand(cmd: string) {
  if (cmd === 'changePassword') {
    router.push('/change-password');
  } else if (cmd === 'logout') {
    try {
      await ElMessageBox.confirm('Bạn có chắc chắn muốn đăng xuất không?', 'Đăng xuất', {
        confirmButtonText: 'Đăng xuất',
        cancelButtonText: 'Huỷ',
        type: 'warning',
      });
      localStorage.removeItem('token');
      localStorage.removeItem('user');
      sessionStorage.clear();
      ElMessage.success('Đã đăng xuất thành công');
      router.push('/login');
    } catch {
      // cancel
    }
  }
}
</script>

<style scoped lang="scss">
.layout-container {
  display: flex;
  min-height: 100vh;
  width: 100%;
  background-color: var(--c-bg, #f8fafc);
}

.layout-sidebar {
  width: var(--sidebar-w, 240px);
  background: var(--c-surface, #ffffff);
  border-right: 1px solid var(--c-border, #e2e8f0);
  display: flex;
  flex-direction: column;
  transition: width 0.3s ease;
  position: sticky;
  top: 0;
  height: 100vh;
  z-index: 100;
  overflow-y: auto;

  &.is-collapsed {
    width: 64px;
  }

  &__logo {
    height: var(--header-h, 60px);
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 0 16px;
    border-bottom: 1px solid var(--c-border, #e2e8f0);

    .logo-icon {
      font-size: 20px;
    }

    .logo-text {
      font-weight: 700;
      font-size: 16px;
      color: var(--c-teal-dark, #0f766e);
      letter-spacing: -0.3px;
      white-space: nowrap;
    }
  }

  &__profile {
    padding: 16px;
    display: flex;
    align-items: center;
    gap: 12px;
    border-bottom: 1px solid var(--c-border, #e2e8f0);
    background: #f8fafc;

    .profile-avatar-wrap {
      position: relative;

      .profile-avatar {
        width: 40px;
        height: 40px;
        border-radius: 8px;
        background: linear-gradient(135deg, #0284c7, #0f766e);
        color: #ffffff;
        display: flex;
        align-items: center;
        justify-content: center;
        font-weight: 700;
        font-size: 16px;
      }

      .profile-online-dot {
        position: absolute;
        bottom: -2px;
        right: -2px;
        width: 10px;
        height: 10px;
        border-radius: 50%;
        background: #16a34a;
        border: 2px solid #ffffff;
      }
    }

    .profile-info {
      overflow: hidden;

      .profile-name {
        font-size: 13px;
        font-weight: 600;
        color: #0f172a;
        white-space: nowrap;
        overflow: hidden;
        text-overflow: ellipsis;
      }

      .profile-role {
        font-size: 11px;
        color: #64748b;
        font-family: monospace;
      }
    }
  }

  &__menu {
    padding: 12px 8px;
    display: flex;
    flex-direction: column;
    gap: 4px;

    .menu-group-header {
      font-size: 10px;
      font-weight: 700;
      color: #94a3b8;
      letter-spacing: 0.8px;
      padding: 12px 12px 6px;
      text-transform: uppercase;
    }

    .menu-item {
      display: flex;
      align-items: center;
      gap: 12px;
      padding: 10px 12px;
      border-radius: 6px;
      color: #475569;
      text-decoration: none;
      font-size: 13px;
      font-weight: 500;
      position: relative;
      transition: background-color var(--dur) var(--ease),
                  color var(--dur) var(--ease),
                  transform var(--dur) var(--ease-out);

      &::before {
        content: '';
        position: absolute;
        left: 0;
        top: 9px;
        bottom: 9px;
        width: 3px;
        border-radius: 0 3px 3px 0;
        background: #0f766e;
        transform: scaleY(0);
        transition: transform 280ms var(--ease-spring);
      }

      &:hover {
        background: #f1f5f9;
        color: #0f766e;
        transform: translateX(2px);
      }

      &.is-active {
        background: #f0fdf4;
        color: #0f766e;
        font-weight: 600;

        &::before { transform: scaleY(1); }

        .menu-icon {
          color: #0f766e;
        }
      }

      .menu-icon {
        font-size: 18px;
        flex-shrink: 0;
      }

      .menu-text {
        white-space: nowrap;
      }
    }
  }
}

.layout-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.layout-topbar {
  height: var(--header-h, 60px);
  background: #ffffff;
  border-bottom: 1px solid var(--c-border, #e2e8f0);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
  position: sticky;
  top: 0;
  z-index: 90;

  &__left {
    display: flex;
    align-items: center;
    gap: 16px;

    .topbar-toggle-btn {
      background: none;
      border: none;
      font-size: 20px;
      color: #64748b;
      cursor: pointer;
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 4px;
      border-radius: 4px;

      &:hover {
        background: #f1f5f9;
        color: #0f172a;
      }
    }

    .topbar-breadcrumb {
      font-size: 13px;
      color: #64748b;
      font-weight: 500;
    }
  }

  &__right {
    display: flex;
    align-items: center;
    gap: 16px;

    .topbar-user {
      display: flex;
      align-items: center;
      gap: 10px;
      cursor: pointer;
      padding: 4px 8px;
      border-radius: 6px;

      &:hover {
        background: #f1f5f9;
      }

      .topbar-avatar {
        width: 32px;
        height: 32px;
        border-radius: 6px;
        background: linear-gradient(135deg, #0284c7, #0f766e);
        color: #ffffff;
        display: flex;
        align-items: center;
        justify-content: center;
        font-weight: 700;
        font-size: 14px;
      }

      .topbar-name {
        font-size: 13px;
        font-weight: 600;
        color: #0f172a;
      }
    }
  }
}

.layout-content {
  flex: 1;
  min-width: 0;
  background: var(--c-bg, #f8fafc);
}
</style>
