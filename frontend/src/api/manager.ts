import { api } from './client';

export interface ManagerDashboardStats {
  facultyId: number;
  facultyCode: string;
  facultyName: string;
  totalTeachers: number;
  totalClasses: number;
  totalStudents: number;
  totalCourseSections: number;
}

export interface ManagerClassItem {
  id: number;
  code: string;
  name: string;
  schoolYear?: string;
  studentCount: number;
}

export interface ManagerStudentItem {
  id: number;
  studentCode: string;
  fullName: string;
  email?: string;
  phone?: string;
  classCode: string;
  className: string;
}

export interface ManagerAttendanceItem {
  courseSectionId: number;
  subjectCode: string;
  subjectName: string;
  classCode: string;
  className: string;
  teacherName: string;
  term: string;
  totalSessions: number;
  totalStudents: number;
  eligibleCount: number;
  bannedCount: number;
  attendanceRatePercent: number;
}

export interface ManagerBanItem {
  studentId: number;
  studentCode: string;
  fullName: string;
  className: string;
  subjectName: string;
  attendanceScore: number;
  banned: boolean;
  banReason?: string;
}

export interface ManagerExamResultItem {
  attemptId: number;
  studentCode: string;
  fullName: string;
  className: string;
  examTitle: string;
  subjectName: string;
  score: number;
  status: string;
  gradeClassification: string;
}

export interface ChartPieSlice {
  name: string;
  value: number;
  color?: string;
}

export interface ChartBarData {
  categories: string[];
  series: number[];
}

export const managerApi = {
  getDashboard() {
    return api.get<ManagerDashboardStats>('/manager/dashboard');
  },

  getClasses() {
    return api.get<ManagerClassItem[]>('/manager/classes');
  },

  getClassStudents(classId: number) {
    return api.get<ManagerStudentItem[]>(`/manager/classes/${classId}/students`);
  },

  getAttendanceOverview(params?: { classId?: number; courseSectionId?: number }) {
    return api.get<ManagerAttendanceItem[]>('/manager/attendance-summary', { params });
  },

  getBanList(params?: { courseSectionId?: number }) {
    return api.get<ManagerBanItem[]>('/manager/ban-list', { params });
  },

  getExamResults(params?: { courseSectionId?: number; examId?: number }) {
    return api.get<ManagerExamResultItem[]>('/manager/exam-results', { params });
  },

  getAttendanceRateChart() {
    return api.get<ChartPieSlice[]>('/manager/charts/attendance-rate');
  },

  getBanDistributionChart() {
    return api.get<ChartPieSlice[]>('/manager/charts/ban-distribution');
  },

  getGradeDistributionChart(examId?: number) {
    return api.get<ChartBarData>('/manager/charts/grade-distribution', { params: { examId } });
  },
};
