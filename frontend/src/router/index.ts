import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router';

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/auth/Login.vue'),
    meta: { public: true },
  },
  {
    path: '/change-password',
    name: 'ChangePassword',
    component: () => import('@/views/auth/ChangePassword.vue'),
    meta: { requiresAuth: true },
  },
  {
    path: '/admin',
    component: () => import('@/layouts/AdminLayout.vue'),
    meta: { requiresAuth: true, role: 'ADMIN' },
    children: [
      {
        path: 'users',
        name: 'AdminUsers',
        component: () => import('@/views/admin/Users.vue'),
      },
      {
        path: 'faculties',
        name: 'AdminFaculties',
        component: () => import('@/views/admin/Faculties.vue'),
      },
      {
        path: 'activity-log',
        name: 'AdminActivityLog',
        component: () => import('@/views/admin/ActivityLog.vue'),
      },
      {
        path: '',
        redirect: '/admin/users',
      },
    ],
  },
  {
    path: '/manager',
    component: () => import('@/layouts/ManagerLayout.vue'),
    meta: { requiresAuth: true, role: 'MANAGER' },
    children: [
      {
        path: '',
        name: 'ManagerDashboard',
        component: () => import('@/views/manager/ManagerDashboard.vue'),
      },
      {
        path: 'classes',
        name: 'ManagerClasses',
        component: () => import('@/views/manager/ManagerClasses.vue'),
      },
      {
        path: 'attendance',
        name: 'ManagerAttendance',
        component: () => import('@/views/manager/ManagerAttendance.vue'),
      },
      {
        path: 'bans',
        name: 'ManagerBans',
        component: () => import('@/views/manager/ManagerBans.vue'),
      },
      {
        path: 'grades',
        name: 'ManagerGrades',
        component: () => import('@/views/manager/ManagerGrades.vue'),
      },
    ],
  },
  {
    path: '/',
    component: () => import('@/layouts/TeacherLayout.vue'),
    meta: { requiresAuth: true, role: 'TEACHER' },
    children: [
      {
        path: '',
        name: 'Dashboard',
        component: () => import('@/views/teacher/Dashboard.vue'),
      },
      {
        path: 'catalog/faculties',
        name: 'Faculties',
        component: () => import('@/views/teacher/catalog/Faculties.vue'),
      },
      {
        path: 'catalog/classes',
        name: 'Classes',
        component: () => import('@/views/teacher/catalog/Classes.vue'),
      },
      {
        path: 'catalog/subjects',
        name: 'Subjects',
        component: () => import('@/views/teacher/catalog/Subjects.vue'),
      },
      {
        path: 'catalog/students',
        name: 'Students',
        component: () => import('@/views/teacher/catalog/Students.vue'),
      },
      {
        // Lớp học phần không còn menu riêng: tạo từ "Môn học" -> "Thêm lớp dạy"
        path: 'catalog/sections',
        redirect: '/catalog/subjects',
      },
      {
        path: 'attendance',
        name: 'AttendanceList',
        component: () => import('@/views/teacher/attendance/AttendanceList.vue'),
      },
      {
        path: 'attendance/:id',
        name: 'AttendanceDetail',
        component: () => import('@/views/teacher/attendance/AttendanceSessionView.vue'),
      },
      {
        path: 'exams',
        name: 'ExamList',
        component: () => import('@/views/teacher/exam/ExamList.vue'),
      },
      {
        path: 'exams/:id/edit',
        name: 'ExamEditor',
        component: () => import('@/views/teacher/exam/ExamEditor.vue'),
      },
      {
        path: 'exams/:id/room',
        name: 'ExamRoom',
        component: () => import('@/views/teacher/exam/ExamRoom.vue'),
      },
      {
        path: 'exams/:id/grading',
        name: 'ExamGrading',
        component: () => import('@/views/teacher/exam/ExamGrading.vue'),
      },
      {
        path: 'history',
        name: 'History',
        component: () => import('@/views/teacher/history/HistoryView.vue'),
      },
      {
        path: 'reports',
        name: 'TeacherReports',
        component: () => import('@/views/teacher/report/Reports.vue'),
      },
      {
        path: 'face',
        name: 'FaceManagement',
        component: () => import('@/views/teacher/face/FaceManagement.vue'),
      },
    ],
  },
  {
    path: '/attendance/:id/present',
    name: 'AttendancePresent',
    component: () => import('@/views/teacher/attendance/AttendancePresent.vue'),
    meta: { requiresAuth: true, role: 'TEACHER' },
  },
  {
    path: '/join',
    name: 'PublicJoin',
    component: () => import('@/views/public/JoinView.vue'),
    meta: { public: true },
  },
  {
    path: '/j/:code',
    name: 'PublicJoinCode',
    component: () => import('@/views/public/JoinView.vue'),
    meta: { public: true },
  },
  {
    path: '/diag',
    name: 'PublicDiag',
    component: () => import('@/views/public/DiagView.vue'),
    meta: { public: true },
  },
  {
    path: '/a/:qrToken',
    name: 'AttendanceJoin',
    component: () => import('@/views/public/AttendanceJoin.vue'),
    meta: { public: true },
  },
  {
    path: '/e/:joinToken',
    name: 'ExamJoin',
    component: () => import('@/views/public/ExamPublicFlow.vue'),
    meta: { public: true },
  },
  {
    path: '/result',
    name: 'ResultLookup',
    component: () => import('@/views/public/ResultLookup.vue'),
    meta: { public: true },
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/',
  },
];

const router = createRouter({
  history: createWebHistory(),
  routes,
});

router.beforeEach((to, _from, next) => {
  const token = localStorage.getItem('token') || sessionStorage.getItem('token');
  const userStr = localStorage.getItem('user') || sessionStorage.getItem('user');
  const user = userStr ? JSON.parse(userStr) : null;

  if (to.meta.public) {
    next();
    return;
  }

  if (!token) {
    if (to.path === '/') {
      const isMobile = /Android|iPhone|iPad|iPod|Mobi/i.test(navigator.userAgent);
      const isTunnel = window.location.hostname.includes('trycloudflare.com');
      if (isMobile || isTunnel) {
        next('/join');
        return;
      }
      next('/login');
      return;
    }

    next({ path: '/login', query: { redirect: to.fullPath } });
    return;
  }

  // Force change password
  if (user?.mustChangePassword && to.path !== '/change-password') {
    next('/change-password');
    return;
  }

  // Role check
  if (to.meta.role && user?.role !== to.meta.role) {
    if (user?.role === 'ADMIN') {
      next('/admin/users');
    } else if (user?.role === 'MANAGER') {
      next('/manager');
    } else {
      next('/');
    }
    return;
  }

  next();
});

export default router;
