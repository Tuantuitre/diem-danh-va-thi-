import { api } from './client';
import type { FilterOptions } from './catalog';

export interface AttendanceSessionFilterParams {
  courseSectionId?: number;
  status?: string;
  subjectId?: number;
  term?: string;
  cohort?: number;
  classId?: number;
  sessionNo?: number;
}

export interface AttendanceSessionDto {
  id: number;
  courseSectionId: number;
  // Thông tin lớp học phần (backend điền sẵn)
  subjectId?: number;
  subjectCode?: string;
  subjectName?: string;
  classId?: number;
  classCode?: string;
  className?: string;
  term?: string;
  totalSessions?: number;
  sessionNo: number;
  title: string;
  status: 'DRAFT' | 'OPEN' | 'REVIEW' | 'FINALIZED';
  qrToken?: string;
  joinCode?: string;
  qrRotating?: boolean;
  allowManualCode?: boolean;
  roomLabel?: string;
  desktopPolicy?: 'PENDING' | 'RELAXED' | 'BLOCK';
  lateAfter?: string;
  geoRequired: boolean;
  geoLat?: number;
  geoLng?: number;
  geoRadiusM: number;
  geoMaxAccuracyM: number;
  openedAt?: string;
  completedAt?: string;
  finalizedAt?: string;
  createdBy: number;
  createdAt: string;
  updatedAt: string;
  presentCount: number;
  lateCount: number;
  excusedCount: number;
  unexcusedCount: number;
  pendingCount: number;
  outOfRangeCount: number;
  totalRecords: number;
}

export interface AttendanceRecordDto {
  id: number;
  sessionId: number;
  studentId?: number;
  studentCode: string;
  fullName: string;
  status: 'PRESENT' | 'LATE' | 'EXCUSED' | 'UNEXCUSED' | 'PENDING';
  source: 'QR' | 'MANUAL' | 'AUTO_ABSENT';
  checkedInAt?: string;
  deviceId?: string;
  deviceClass?: string;
  ipAddress?: string;
  userAgent?: string;
  lat?: number;
  lng?: number;
  accuracyM?: number;
  distanceM?: number;
  flags?: string;
  faceStatus?: string;
  note?: string;
  updatedBy?: number;
  createdAt: string;
  updatedAt: string;
}

export interface CreateSessionRequest {
  courseSectionId: number;
  sessionNo?: number;
  title?: string;
  lateAfter?: string;
  geoRequired?: boolean;
  geoLat?: number;
  geoLng?: number;
  geoRadiusM?: number;
  geoMaxAccuracyM?: number;
  allowManualCode?: boolean;
  qrRotating?: boolean;
  roomLabel?: string;
  desktopPolicy?: string;
}

export interface SessionQrResponse {
  joinUrl: string;
  joinCode: string;
  qrToken: string;
  rotating?: boolean;
  rotateSeconds?: number;
  slot?: number;
  expiresAt?: string;
  serverNow?: string;
  roomLabel?: string;
  subjectName?: string;
  className?: string;
  warning?: string;
  qrUrlWarning?: string;
}

export interface StudentAttendanceSummaryDto {
  studentId?: number;
  studentCode: string;
  fullName: string;
  presentCount: number;
  lateCount: number;
  excusedCount: number;
  unexcusedCount: number;
  penaltyTotal: number;
  attendanceScore: number;
  warningLevel: 'GREEN' | 'YELLOW' | 'RED';
  examBanned: boolean;
  banOverrideReason?: string;
}

export interface AttendanceSummaryResponse {
  courseSectionId: number;
  totalSessions: number;
  maxAbsentPercent: number;
  countExcusedInBan: boolean;
  attendanceBaseScore: number;
  finalizedSessionCount: number;
  students: StudentAttendanceSummaryDto[];
}

export interface PublicSessionInfoResponse {
  id?: number;
  sessionId?: number;
  courseName: string;
  subjectName?: string;
  className: string;
  roomLabel?: string;
  sessionNo: number;
  title: string;
  status: string;
  geoRequired: boolean;
  geoRadiusM: number;
  desktopPolicy?: string;
  faceEnabled?: boolean;
  checkInTicket?: string;
  checkinTicket?: string;
  captureNonce?: string;
  serverNow: string;
}

export interface CheckInRequest {
  studentCode: string;
  fullName?: string;
  deviceId?: string;
  lat?: number;
  lng?: number;
  accuracyM?: number;
  checkInTicket?: string;
  ticket?: string;
  faceImage?: string;
  captureNonce?: string;
}

export interface CheckInResponse {
  status: string;
  checkedInAt: string;
  studentCode: string;
  fullName: string;
  locationStatus: 'OK' | 'OUT_OF_RANGE' | 'MISSING' | 'INACCURATE';
  faceStatus?: string;
  distanceM?: number;
  warning?: string;
  flags?: string;
  alreadyCheckedIn?: boolean;
}

export const attendanceApi = {
  // courseSectionId bỏ trống = tất cả buổi của mọi lớp học phần của giảng viên
  getSessions: (params?: AttendanceSessionFilterParams, signal?: AbortSignal) =>
    api.get<AttendanceSessionDto[]>('/attendance/sessions', { params, signal }),

  getFilterOptions: (
    params: Omit<AttendanceSessionFilterParams, 'courseSectionId' | 'status'>,
    signal?: AbortSignal,
  ) =>
    api.get<FilterOptions>('/attendance/sessions/filter-options', { params, signal }),

  getSession: (id: number) =>
    api.get<AttendanceSessionDto>(`/attendance/sessions/${id}`),

  createSession: (payload: CreateSessionRequest) =>
    api.post<AttendanceSessionDto>('/attendance/sessions', payload),

  deleteSession: (id: number) =>
    api.delete(`/attendance/sessions/${id}`),

  openSession: (id: number, payload?: { geoRadiusM?: number; geoLat?: number; geoLng?: number }) =>
    api.post<AttendanceSessionDto>(`/attendance/sessions/${id}/open`, payload),

  completeSession: (id: number) =>
    api.post<AttendanceSessionDto>(`/attendance/sessions/${id}/complete`),

  reopenSession: (id: number) =>
    api.post<AttendanceSessionDto>(`/attendance/sessions/${id}/reopen`),

  finalizeSession: (id: number) =>
    api.post<AttendanceSessionDto>(`/attendance/sessions/${id}/finalize`),

  unlockSession: (id: number, reason: string) =>
    api.post<AttendanceSessionDto>(`/attendance/sessions/${id}/unlock`, { reason }),

  updateLocation: (id: number, payload: { geoRadiusM: number; geoLat?: number; geoLng?: number }) =>
    api.put<AttendanceSessionDto>(`/attendance/sessions/${id}/location`, payload),

  getQrInfo: (id: number) =>
    api.get<SessionQrResponse>(`/attendance/sessions/${id}/qr`),

  getRecords: (sessionId: number, status?: string) =>
    api.get<AttendanceRecordDto[]>(`/attendance/sessions/${sessionId}/records`, {
      params: { status: status || undefined }
    }),

  createRecord: (sessionId: number, payload: { studentCode: string; fullName?: string; status: string; note?: string }) =>
    api.post<AttendanceRecordDto>(`/attendance/sessions/${sessionId}/records`, payload),

  updateRecord: (recordId: number, payload: { status: string; fullName?: string; note?: string }) =>
    api.put<AttendanceRecordDto>(`/attendance/records/${recordId}`, payload),

  deleteRecord: (recordId: number) =>
    api.delete(`/attendance/records/${recordId}`),

  batchResolvePending: (
    sessionId: number,
    payload: { recordIds?: number[]; targetStatus: string; note: string }
  ) =>
    api.post<AttendanceRecordDto[]>(`/attendance/sessions/${sessionId}/records/batch-resolve`, payload),

  getSummary: (courseSectionId: number) =>
    api.get<AttendanceSummaryResponse>(`/course-sections/${courseSectionId}/attendance-summary`),

  // Export reports
  exportSession: (id: number, format: 'xlsx' | 'docx' | 'pdf' = 'xlsx') =>
    downloadFile(`/attendance/sessions/${id}/export`, { format }, `diem_danh_buoi_${id}.${format}`),

  exportSummary: (courseSectionId: number, format: 'xlsx' | 'docx' | 'pdf' = 'xlsx') =>
    downloadFile(`/course-sections/${courseSectionId}/export/attendance-summary`, { format }, `tong_hop_diem_danh_${courseSectionId}.${format}`),

  // Public
  getPublicInfo: (qrToken: string, ticket?: string) =>
    api.get<PublicSessionInfoResponse>(`/public/attendance/${qrToken}`, {
      params: ticket ? { t: ticket } : undefined,
    }),

  getStudentRecord: (qrToken: string, studentCode: string) =>
    api.get<AttendanceRecordDto | null>(`/public/attendance/${qrToken}/record`, {
      params: { studentCode },
      validateStatus: (status) => status === 200 || status === 204,
    }),

  checkIn: (qrToken: string, payload: CheckInRequest) =>
    api.post<CheckInResponse>(`/public/attendance/${qrToken}/check-in`, payload)
};

export async function downloadFile(url: string, params?: Record<string, any>, defaultFilename = 'download'): Promise<void> {
  const response = await api.get(url, {
    params,
    responseType: 'blob',
  });

  const contentDisposition = (response.headers && (response.headers['content-disposition'] || response.headers['Content-Disposition'])) || '';
  let filename = defaultFilename;
  if (contentDisposition) {
    const utf8Match = contentDisposition.match(/filename\*=UTF-8''([^;]+)/i);
    if (utf8Match && utf8Match[1]) {
      filename = decodeURIComponent(utf8Match[1]);
    } else {
      const regularMatch = contentDisposition.match(/filename="?([^";]+)"?/i);
      if (regularMatch && regularMatch[1]) {
        filename = regularMatch[1];
      }
    }
  }

  const contentType = response.headers['content-type'];
  const blob = new Blob([response.data], {
    type: typeof contentType === 'string' ? contentType : 'application/octet-stream',
  });
  const downloadUrl = window.URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = downloadUrl;
  link.setAttribute('download', filename);
  document.body.appendChild(link);
  link.click();
  link.remove();
  window.URL.revokeObjectURL(downloadUrl);
}

