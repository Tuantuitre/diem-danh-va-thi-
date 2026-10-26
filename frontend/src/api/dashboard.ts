import { api } from './client';

export interface RecentAttendanceTrendDto {
  sessionId: number;
  sessionNo: number;
  title?: string;
  sessionDate?: string;
  courseSectionName: string;
  presentRate: number;
  lateRate: number;
  absentRate: number;
}

export interface AttendanceRiskStudentDto {
  studentId: number;
  studentCode: string;
  fullName: string;
  courseSectionId: number;
  courseSectionName: string;
  absenceCount: number;
  penaltyPoints: number;
  attendanceScore: number;
  warningLevel: 'GREEN' | 'YELLOW' | 'RED';
  banned: boolean;
  banOverride: boolean;
  overrideReason?: string;
}

export interface DashboardSummaryDto {
  totalCourseSections: number;
  totalStudents: number;
  totalSessions: number;
  totalExams: number;
  overallAttendanceRate: number;
  statusDistribution: Record<string, number>;
  recentAttendanceTrend: RecentAttendanceTrendDto[];
  examScoreDistribution: Record<string, number>;
  attendanceRiskStudents: AttendanceRiskStudentDto[];
}

export async function getDashboardSummary(): Promise<DashboardSummaryDto> {
  const res = await api.get('/dashboard/summary');
  return res.data;
}
