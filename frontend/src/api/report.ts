import { api } from './client';

export interface StudentAttendanceItem {
  studentId: number;
  studentCode: string;
  fullName: string;
  isGuest: boolean;
  totalSessions: number;
  presentCount: number;
  lateCount: number;
  excusedCount: number;
  unexcusedCount: number;
  attendanceScore: number;
  banned: boolean;
  banReason?: string;
}

export interface AttendanceBanSummary {
  courseSectionId: number;
  subjectCode: string;
  subjectName: string;
  classCode: string;
  className: string;
  term: string;
  totalSessions: number;
  maxAllowedAbsences: number;
  totalStudents: number;
  eligibleCount: number;
  bannedCount: number;
  students: StudentAttendanceItem[];
}

export interface GradeDistribution {
  excellentCount: number;
  goodCount: number;
  averageCount: number;
  weakCount: number;
  poorCount: number;
}

export interface StudentGradeItem {
  studentCode: string;
  fullName: string;
  totalScore: number;
  status: string;
  gradeClassification: string;
}

export interface ExamGradeSummary {
  courseSectionId: number;
  examId?: number;
  examTitle: string;
  examType: string;
  totalAttempts: number;
  averageScore: number;
  maxScore: number;
  minScore: number;
  distribution: GradeDistribution;
  students: StudentGradeItem[];
}

export interface ClassAverageSummary {
  courseSectionId: number;
  subjectName: string;
  className: string;
  totalStudents: number;
  averageAttendanceScore: number;
  averageExamScore: number;
  overallAverageScore: number;
}

export const reportApi = {
  getAttendanceSummary(courseSectionId: number) {
    return api.get<AttendanceBanSummary>('/reports/attendance-summary', {
      params: { courseSectionId },
    });
  },

  getExamResults(courseSectionId: number, examId?: number) {
    return api.get<ExamGradeSummary>('/reports/exam-results', {
      params: { courseSectionId, examId },
    });
  },

  getClassAverage(courseSectionId: number) {
    return api.get<ClassAverageSummary>('/reports/class-average', {
      params: { courseSectionId },
    });
  },

  exportReport(params: {
    type: 'attendance-ban' | 'exam-results' | 'grade-distribution';
    format: 'xlsx' | 'pdf' | 'docx';
    courseSectionId: number;
    examId?: number;
  }) {
    return api.get('/reports/export', {
      params,
      responseType: 'blob',
    });
  },
};
