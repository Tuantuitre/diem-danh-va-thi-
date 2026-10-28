import { api } from './client';

export interface ResolveJoinResponse {
  kind: 'ATTENDANCE' | 'EXAM';
  targetUrl: string;
  subjectName: string;
  className: string;
  roomLabel?: string;
  title: string;
  sessionNo?: number;
}

export interface DiagInfoResponse {
  status: string;
  serverNow: string;
  epochMs: number;
  resolvedBaseUrl: string;
  qrUrlWarning?: string;
  isHttps: boolean;
  clientIp: string;
  deviceClass: string;
  joinByCodeEnabled: boolean;
  faceServiceStatus: string;
  faceEnabled: boolean;
}

export interface DeviceSummaryDto {
  id: number;
  deviceIdShort: string;
  deviceClass: string;
  firstSeenAt: string;
  lastSeenAt: string;
  note?: string;
}

export interface StudentFaceOverviewDto {
  studentId: number;
  studentCode: string;
  fullName: string;
  profileStatus: 'NOT_ENROLLED' | 'ENROLLED' | 'EXEMPT';
  enrolledAt?: string;
  enrolledSource?: string;
  exemptionId?: number;
  exemptionScope?: string;
  exemptionReason?: string;
  exemptionExpiresAt?: string;
  devices: DeviceSummaryDto[];
}

export interface SessionHeaderDto {
  sessionId: number;
  sessionNo: number;
  title?: string;
  status: string;
  openedAt?: string;
}

export interface ExamHeaderDto {
  examId: number;
  title: string;
  type: string;
  status: string;
  startedAt?: string;
}

export interface SessionReviewCellDto {
  sessionId: number;
  sessionNo: number;
  sessionTitle?: string;
  recordId: number;
  attendanceStatus: string;
  faceStatus?: string;
  deviceClass?: string;
  deviceChanged: boolean;
  deviceDup: boolean;
  flags?: string;
  checkedInAt?: string;
}

export interface RecheckSummaryDto {
  checkId: number;
  status: string;
  reason?: string;
  checkedAt: string;
}

export interface ExamReviewCellDto {
  examId: number;
  examTitle: string;
  attemptId: number;
  studentCode: string;
  fullName: string;
  attemptStatus: string;
  gradingStatus: string;
  totalScore?: number;
  faceStatus?: string;
  deviceClass?: string;
  deviceChanged: boolean;
  recheckTotal: number;
  recheckMismatchCount: number;
  rechecks: RecheckSummaryDto[];
  joinedAt?: string;
  submittedAt?: string;
}

export interface StudentReviewRowDto {
  studentId: number;
  studentCode: string;
  fullName: string;
  profileStatus: 'NOT_ENROLLED' | 'ENROLLED' | 'EXEMPT';
  devices: DeviceSummaryDto[];
  sessionCells: Record<number, SessionReviewCellDto>;
  examCells: Record<number, ExamReviewCellDto>;
}

export interface CourseSectionReviewHistoryDto {
  courseSectionId: number;
  classCode: string;
  className: string;
  classStatus: 'TEACHING' | 'COMPLETED';
  readOnly: boolean;
  sessions: SessionHeaderDto[];
  exams: ExamHeaderDto[];
  students: StudentReviewRowDto[];
}

export interface ExamReviewHistoryDto {
  examId: number;
  examTitle: string;
  examStatus: string;
  courseSectionId: number;
  readOnly: boolean;
  attempts: ExamReviewCellDto[];
}

export interface StudentDetailReviewDto {
  studentCode: string;
  fullName: string;
  profileStatus: 'NOT_ENROLLED' | 'ENROLLED' | 'EXEMPT';
  readOnly: boolean;
  devices: DeviceSummaryDto[];
  attendanceHistory: SessionReviewCellDto[];
  examHistory: ExamReviewCellDto[];
}

export interface GeoStatsResponse {
  kind: string;
  refId: number;
  sampleCount: number;
  medianDistanceM: number;
  p90DistanceM: number;
  maxDistanceM: number;
  medianAccuracyM: number;
  p90AccuracyM: number;
  outOfRangeCount: number;
  lowAccuracyCount: number;
  missingGpsCount: number;
  recommendedRadiusM: number;
}

export const publicJoinApi = {
  resolveCode: (code: string) =>
    api.post<ResolveJoinResponse>('/public/join/resolve', { code }),

  getServerTime: () =>
    api.get<{ serverNow: string; epochMs: number }>('/public/time'),

  getDiag: () =>
    api.get<DiagInfoResponse>('/public/diag'),
};

export const faceManagementApi = {
  getSectionFaceStatus: (courseSectionId: number) =>
    api.get<StudentFaceOverviewDto[]>('/face/students', {
      params: { courseSectionId },
    }),

  resetFaceAndDevices: (studentCode: string, courseSectionId: number) =>
    api.post(`/face/students/${encodeURIComponent(studentCode)}/reset`, null, {
      params: { courseSectionId },
    }),

  setExemption: (payload: {
    studentCode: string;
    courseSectionId: number;
    scope: 'SESSION' | 'EXAM' | 'TODAY' | 'SEMESTER';
    reason: string;
  }) => api.post('/face/exemptions', payload),

  removeExemption: (exemptionId: number) =>
    api.delete(`/face/exemptions/${exemptionId}`),

  resolveIssue: (
    kind: 'ATTENDANCE' | 'EXAM',
    refId: number,
    payload: { action: 'ACCEPT' | 'REJECT'; note?: string }
  ) => api.post(`/face/issues/${kind}/${refId}/resolve`, payload),

  getCourseSectionReviewHistory: (courseSectionId: number) =>
    api.get<CourseSectionReviewHistoryDto>(
      `/face/review/course-sections/${courseSectionId}`
    ),

  getExamReviewHistory: (examId: number) =>
    api.get<ExamReviewHistoryDto>(`/exams/${examId}/review-history`),

  getStudentReviewDetail: (studentCode: string, courseSectionId: number) =>
    api.get<StudentDetailReviewDto>(
      `/face/review/students/${encodeURIComponent(studentCode)}`,
      { params: { courseSectionId } }
    ),
};

export const geoStatsApi = {
  getSessionGeoStats: (sessionId: number) =>
    api.get<GeoStatsResponse>(`/attendance/sessions/${sessionId}/geo-stats`),

  getExamGeoStats: (examId: number) =>
    api.get<GeoStatsResponse>(`/exams/${examId}/geo-stats`),
};
