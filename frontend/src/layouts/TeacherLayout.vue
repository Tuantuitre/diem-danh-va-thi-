<template>
  <div class="layout-container">
    <!-- Sidebar -->
    <aside class="layout-sidebar" :class="{ 'is-collapsed': isCollapsed }">
      <!-- Logo -->
      <div class="layout-sidebar__logo">
        <div class="logo-icon">★</div>
        <span v-if="!isCollapsed" class="logo-text">QR Attend & Exam</span>
      </div>

      <!-- User Profile -->
      <div v-if="!isCollapsed" class="layout-sidebar__profile">
        <div class="profile-avatar-wrap">
          <div class="profile-avatar">{{ userInitial }}</div>
          <span class="profile-online-dot"></span>
        </div>
        <div class="profile-info">
          <div class="profile-name">{{ user?.fullName || 'Giảng viên' }}</div>
          <div class="profile-role">@{{ user?.username || 'teacher' }}</div>
        </div>
      </div>

      <!-- Green CTA "＋ Tạo mới" -->
      <div v-if="!isCollapsed" class="layout-sidebar__cta">
        <el-dropdown trigger="click" @command="handleQuickCreate">
          <el-button type="success" class="cta-create-btn btn-cta">
            <el-icon><Plus /></el-icon>
            <span>Tạo mới</span>
            <el-icon class="el-icon--right"><ArrowDown /></el-icon>
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="attendance">
                <el-icon><Calendar /></el-icon>
                <span>Tạo buổi điểm danh</span>
              </el-dropdown-item>
              <el-dropdown-item command="exam">
                <el-icon><DocumentChecked /></el-icon>
                <span>Tạo bài thi</span>
              </el-dropdown-item>
              <el-dropdown-item command="student">
                <el-icon><User /></el-icon>
                <span>Thêm sinh viên</span>
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>

      <!-- Navigation Menu -->
      <nav class="layout-sidebar__menu">
        <router-link to="/" class="menu-item" active-class="is-active" exact>
          <el-icon class="menu-icon"><DataBoard /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Dashboard</span>
        </router-link>

        <div class="menu-group-header" v-if="!isCollapsed">QUẢN LÝ DANH MỤC</div>

        <router-link to="/catalog/faculties" class="menu-item" active-class="is-active">
          <el-icon class="menu-icon"><OfficeBuilding /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Khoa đang dạy</span>
        </router-link>

        <router-link to="/catalog/subjects" class="menu-item" active-class="is-active">
          <el-icon class="menu-icon"><Reading /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Môn học</span>
        </router-link>

        <router-link to="/catalog/classes" class="menu-item" active-class="is-active">
          <el-icon class="menu-icon"><School /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Lớp dạy</span>
        </router-link>

        <router-link to="/catalog/students" class="menu-item" active-class="is-active">
          <el-icon class="menu-icon"><User /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Sinh viên</span>
        </router-link>

        <div class="menu-group-header" v-if="!isCollapsed">NGHIỆP VỤ CHÍNH</div>

        <router-link to="/attendance" class="menu-item" active-class="is-active">
          <el-icon class="menu-icon"><Calendar /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Điểm danh QR</span>
        </router-link>

        <router-link to="/exams" class="menu-item" active-class="is-active">
          <el-icon class="menu-icon"><DocumentChecked /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Bài thi & Giám sát</span>
        </router-link>

        <router-link to="/history" class="menu-item" active-class="is-active">
          <el-icon class="menu-icon"><Clock /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Lịch sử buổi học</span>
        </router-link>

        <router-link to="/reports" class="menu-item" active-class="is-active">
          <el-icon class="menu-icon"><TrendCharts /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Báo cáo & Thống kê</span>
        </router-link>

        <router-link to="/face" class="menu-item" active-class="is-active">
          <el-icon class="menu-icon"><Camera /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Khuôn mặt & Thiết bị</span>
        </router-link>

        <router-link to="/diag" target="_blank" class="menu-item">
          <el-icon class="menu-icon"><Connection /></el-icon>
          <span v-if="!isCollapsed" class="menu-text">Chẩn đoán /diag</span>
        </router-link>
      </nav>
    </aside>

    <!-- Main Content Area -->
    <div class="layout-main">
      <!-- Topbar with Star Admin Teal->Cyan->Blue Gradient -->
      <header class="layout-topbar">
        <div class="layout-topbar__left">
          <button class="topbar-toggle-btn" @click="isCollapsed = !isCollapsed">
            <el-icon><Fold v-if="!isCollapsed" /><Expand v-else /></el-icon>
          </button>
          <span class="topbar-breadcrumb">QR Attend & Exam / {{ currentRouteTitle }}</span>
        </div>

        <div class="layout-topbar__right">
          <!-- Notification Bell -->
          <div class="topbar-bell">
            <el-icon><Bell /></el-icon>
          </div>

          <!-- User Menu -->
          <el-dropdown trigger="click" @command="handleUserCommand">
            <div class="topbar-user">
              <div class="topbar-avatar">{{ userInitial }}</div>
              <span class="topbar-name">{{ user?.fullName || 'Giảng viên' }}</span>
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

      <!-- View Container -->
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

const userInitial = computed(() => {
  const name = user?.fullName || 'G';
  return name.trim().charAt(0).toUpperCase();
});

const currentRouteTitle = computed(() => {
  return (route.name as string) || 'Hệ thống';
});

function handleQuickCreate(cmd: string) {
  switch (cmd) {
    case 'attendance':
      router.push('/attendance?action=new');
      break;
    case 'exam':
      router.push('/exams?action=new');
      break;
    case 'student':
      router.push('/catalog/students?action=new');
      break;
  }
}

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
  background-color: var(--c-bg);
}

.layout-sidebar {
  width: var(--sidebar-w);
  background: var(--c-surface);
  border-right: 1px solid var(--c-border);
  display: flex;
  flex-direction: column;
  transition: width var(--dur) var(--ease);
  position: sticky;
  top: 0;
  height: 100vh;
  z-index: var(--z-sidebar);
  overflow-y: auto;

  &.is-collapsed {
    width: var(--sidebar-w-collapsed);
  }

  &__logo {
    height: 60px;
    display: flex;
    align-items: center;
    gap: 10px;
    padding: 0 20px;
    border-bottom: 1px solid var(--c-divider);

    .logo-icon {
      width: 32px;
      height: 32px;
      border-radius: var(--r-sm);
      background: var(--g-hero);
      color: #ffffff;
      display: flex;
      align-items: center;
      justify-content: center;
      font-size: 16px;
      font-weight: 700;
    }

    .logo-text {
      font-family: var(--font-head);
      font-size: 16px;
      font-weight: 700;
      color: var(--c-text);
      white-space: nowrap;
    }
  }

  &__profile {
    padding: 16px 20px;
    display: flex;
    align-items: center;
    gap: 12px;
    border-bottom: 1px solid var(--c-divider);

    .profile-avatar-wrap {
      position: relative;
    }

    .profile-avatar {
      width: 44px;
      height: 44px;
      border-radius: 50%;
      background: var(--c-indigo);
      color: #ffffff;
      display: flex;
      align-items: center;
      justify-content: center;
      font-size: 18px;
      font-weight: 600;
    }

    .profile-online-dot {
      position: absolute;
      bottom: 0;
      right: 0;
      width: 10px;
      height: 10px;
      border-radius: 50%;
      background-color: var(--c-success);
      border: 2px solid #ffffff;
    }

    .profile-info {
      overflow: hidden;
    }

    .profile-name {
      font-size: 14px;
      font-weight: 600;
      color: var(--c-text);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }

    .profile-role {
      font-size: 12px;
      color: var(--c-text-3);
    }
  }

  &__cta {
    padding: 14px 20px 8px;

    .el-dropdown {
      width: 100%;
    }

    .cta-create-btn {
      width: 100%;
      height: 40px;
      border-radius: var(--r-xs);
      font-weight: 600;
      display: flex;
      justify-content: space-between;
      padding: 0 16px;
    }
  }

  &__menu {
    padding: 10px 12px;
    display: flex;
    flex-direction: column;
    gap: 4px;

    .menu-group-header {
      font-size: 11px;
      font-weight: 600;
      color: var(--c-text-3);
      padding: 12px 10px 4px;
      letter-spacing: 0.05em;
    }

    .menu-item {
      height: 44px;
      display: flex;
      align-items: center;
      gap: 12px;
      padding: 0 12px;
      border-radius: var(--r-sm);
      color: var(--c-text-2);
      text-decoration: none;
      position: relative;
      transition: background-color var(--dur) var(--ease),
                  color var(--dur) var(--ease),
                  transform var(--dur) var(--ease-out);

      /* Vạch báo trang đang mở: trượt/giãn ra thay vì border (border làm nội dung lệch 3px) */
      &::before {
        content: '';
        position: absolute;
        left: 0;
        top: 10px;
        bottom: 10px;
        width: 3px;
        border-radius: 0 3px 3px 0;
        background: var(--c-primary);
        transform: scaleY(0);
        transition: transform 280ms var(--ease-spring);
      }

      .menu-icon {
        font-size: 18px;
        flex-shrink: 0;
        transition: transform var(--dur) var(--ease-spring);
      }

      .menu-text {
        font-size: 14px;
        font-weight: 500;
        white-space: nowrap;
      }

      &:hover {
        background-color: var(--c-primary-soft);
        color: var(--c-primary);
        transform: translateX(2px);

        .menu-icon { transform: scale(1.12); }
      }

      &.is-active {
        background-color: var(--c-primary-soft);
        color: var(--c-primary);
        font-weight: 600;

        &::before { transform: scaleY(1); }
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
  height: var(--topbar-h);
  background: var(--g-topbar);
  color: #ffffff;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
  position: sticky;
  top: 0;
  z-index: var(--z-topbar);
  box-shadow: 0 2px 8px rgba(0,0,0,0.08);

  &__left {
    display: flex;
    align-items: center;
    gap: 16px;
  }

  .topbar-toggle-btn {
    background: transparent;
    border: none;
    color: #ffffff;
    font-size: 20px;
    cursor: pointer;
    display: flex;
    align-items: center;
    justify-content: center;
  }

  .topbar-breadcrumb {
    font-size: 14px;
    font-weight: 500;
    text-shadow: 0 1px 2px rgba(0,0,0,0.18);
  }

  &__right {
    display: flex;
    align-items: center;
    gap: 18px;
  }

  .topbar-bell {
    font-size: 20px;
    cursor: pointer;
    color: #ffffff;
  }

  .topbar-user {
    display: flex;
    align-items: center;
    gap: 8px;
    cursor: pointer;
    color: #ffffff;

    .topbar-avatar {
      width: 32px;
      height: 32px;
      border-radius: 50%;
      background: rgba(255, 255, 255, 0.25);
      border: 1px solid rgba(255, 255, 255, 0.4);
      display: flex;
      align-items: center;
      justify-content: center;
      font-weight: 600;
      font-size: 14px;
    }

    .topbar-name {
      font-size: 14px;
      font-weight: 500;
      text-shadow: 0 1px 2px rgba(0,0,0,0.18);
    }
  }
}

.layout-content {
  flex: 1;
  padding: 0;
  min-width: 0;
}
</style>
