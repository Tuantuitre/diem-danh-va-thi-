import { api } from './client';

export interface HistoryTreeNode {
  id: string;
  label: string;
  type: 'FACULTY' | 'CLASS' | 'SUBJECT' | 'COURSE_SECTION' | 'EXAM' | 'ATTENDANCE_SESSION';
  status?: string;
  meta?: any;
  children?: HistoryTreeNode[];
}

export interface ExamHistoryItemDto {
  examId: number;
  title: string;
  type: string;
  status: string;
  durationMinutes: number;
  maxScore: number;
  courseSectionId: number;
  courseSectionName: string;
  subjectName?: string;
  className?: string;
  facultyName?: string;
  createdAt: string;
  startedAt?: string;
  endedAt?: string;
  finalizedAt?: string;
  totalAttempts: number;
  avgScore?: number;
  violationCount: number;
}

export interface AttendanceHistoryItemDto {
  sessionId: number;
  sessionNo: number;
  title?: string;
  status: string;
  sessionDate?: string;
  openedAt?: string;
  finalizedAt?: string;
  courseSectionId: number;
  courseSectionName: string;
  subjectName?: string;
  className?: string;
  facultyName?: string;
  totalStudents: number;
  presentCount: number;
  lateCount: number;
  absentCount: number;
  pendingCount: number;
}

export interface HistoryFilterParams {
  facultyId?: number;
  classId?: number;
  subjectId?: number;
  from?: string;
  to?: string;
  q?: string;
  view?: 'tree' | 'flat';
}

export async function getExamHistoryTree(params?: HistoryFilterParams): Promise<HistoryTreeNode[]> {
  const res = await api.get('/exams/history', {
    params: { ...params, view: 'tree' },
  });
  return res.data;
}

export async function getExamHistoryFlat(params?: HistoryFilterParams): Promise<ExamHistoryItemDto[]> {
  const res = await api.get('/exams/history', {
    params: { ...params, view: 'flat' },
  });
  return res.data;
}

export async function getAttendanceHistoryTree(params?: HistoryFilterParams): Promise<HistoryTreeNode[]> {
  const res = await api.get('/attendance/history', {
    params: { ...params, view: 'tree' },
  });
  return res.data;
}

export async function getAttendanceHistoryFlat(params?: HistoryFilterParams): Promise<AttendanceHistoryItemDto[]> {
  const res = await api.get('/attendance/history', {
    params: { ...params, view: 'flat' },
  });
  return res.data;
}
