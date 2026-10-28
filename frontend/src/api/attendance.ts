import { api } from './client';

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
  isGuest: boolean;
  checkedInAt?: string;
  deviceId?: string;
  ipAddress?: string;
  userAgent?: string;
  lat?: number;
  lng?: number;
  accuracyM?: number;
  distanceM?: number;
  flags?: string;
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
}

export interface SessionQrResponse {
  joinUrl: string;
  joinCode: string;
  qrToken: string;
}

export interface StudentAttendanceSummaryDto {
  studentId?: number;
  studentCode: string;
  fullName: string;
  isGuest: boolean;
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
  courseName: string;
  className: string;
  sessionNo: number;
  title: string;
  status: string;
  geoRequired: boolean;
  geoRadiusM: number;
  serverNow: string;
}

export interface CheckInRequest {
  studentCode: string;
  fullName: string; // B1: bắt buộc, phải khớp danh sách lớp
  deviceId?: string;
  lat?: number;
  lng?: number;
  accuracyM?: number;
}

export interface CheckInResponse {
  status: string;
  checkedInAt: string;
  studentCode: string;
  fullName: string;
  locationStatus: 'OK' | 'OUT_OF_RANGE_NEAR' | 'OUT_OF_RANGE' | 'MISSING' | 'INACCURATE';
  distanceM?: number;
  warning?: string;
}

export const attendanceApi = {
  // courseSectionId bỏ trống = tất cả buổi của mọi lớp học phần của giảng viên
  getSessions: (courseSectionId?: number, status?: string) =>
    api.get<AttendanceSessionDto[]>('/attendance/sessions', {
      params: { courseSectionId: courseSectionId || undefined, status: status || undefined }
    }),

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

  getSummary: (courseSectionId: number) =>
    api.get<AttendanceSummaryResponse>(`/course-sections/${courseSectionId}/attendance-summary`),

  // Export reports
  exportSession: (id: number, format: 'xlsx' | 'docx' | 'pdf' = 'xlsx') =>
    downloadFile(`/attendance/sessions/${id}/export`, { format }, `diem_danh_buoi_${id}.${format}`),

  exportSummary: (courseSectionId: number, format: 'xlsx' | 'docx' | 'pdf' = 'xlsx') =>
    downloadFile(`/course-sections/${courseSectionId}/export/attendance-summary`, { format }, `tong_hop_diem_danh_${courseSectionId}.${format}`),

  // Public
  getPublicInfo: (qrToken: string) =>
    api.get<PublicSessionInfoResponse>(`/public/attendance/${qrToken}`),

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

