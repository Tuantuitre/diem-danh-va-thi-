import { api } from './client';

export interface PublicExamInfoDto {
  id: number;
  title: string;
  type: string; // 'MCQ' | 'ESSAY'
  durationMinutes: number;
  status: string;
  requireFullscreen: boolean;
  rules?: string;
  geoRequired: boolean;
  geoRadiusM: number;
  roomLabel?: string;
  desktopPolicy?: string;
  faceEnabled?: boolean;
  faceRecheckCount?: number;
  captureNonce?: string;
  maxViolations?: number;
  serverNow: string;
  courseSectionName: string;
  subjectName?: string;
  className?: string;
}

export interface JoinExamRequest {
  studentCode: string;
  fullName: string;
  deviceId: string;
  lat?: number;
  lng?: number;
  accuracyM?: number;
  faceImage?: string;
  captureNonce?: string;
}

export interface StudentQuestionOptionDto {
  id: number;
  content: string;
}

export interface StudentQuestionDto {
  id: number;
  orderNo: number;
  kind: 'SINGLE' | 'MULTIPLE' | 'ESSAY';
  content: string;
  points: number;
  options?: StudentQuestionOptionDto[];
  selectedOptionIds?: number[];
  essayText?: string;
}

export interface AttemptInfoDto {
  id: number;
  examId: number;
  studentCode: string;
  fullName: string;
  status: 'JOINED' | 'HOLD' | 'IN_PROGRESS' | 'SUBMITTED' | 'DENIED';
  geoFlag?: 'OK' | 'NO_GPS' | 'LOW_ACCURACY' | 'OUT_OF_RANGE' | 'DESKTOP_NO_GPS';
  distanceM?: number;
  deviceClass?: string;
  faceStatus?: string;
  roomLabel?: string;
  desktopPolicy?: string;
  faceEnabled?: boolean;
  faceRecheckCount?: number;
  joinedAt: string;
  startedAt?: string;
  expiresAt?: string;
  submittedAt?: string;
  extraMinutes: number;
  answeredCount: number;
  totalQuestions: number;
  examTitle: string;
  examType: string;
  durationMinutes: number;
  requireFullscreen: boolean;
  rules?: string;
  serverNow: string;
  lookupCode?: string;
  totalScore?: number;
  questions?: StudentQuestionDto[];
}

export interface JoinExamResponse {
  attemptToken: string;
  attempt: AttemptInfoDto;
}

export interface SaveAnswerRequest {
  selectedOptionIds?: number[];
  essayText?: string;
  clientSeq?: number;
}

export interface SaveAnswerResponse {
  questionId: number;
  answeredCount: number;
  clientSeq?: number;
  savedAt: string;
}

export interface AnswerPayload {
  questionId: number;
  selectedOptionIds?: number[];
  essayText?: string;
  clientSeq?: number;
}

export interface RetryLocationRequest {
  lat?: number;
  lng?: number;
  accuracyM?: number;
}

export interface SubmitExamRequest {
  reason?: string;
  answers?: AnswerPayload[];
}

export interface SubmitExamResponse {
  attemptId: number;
  status: string;
  submittedAt: string;
  submitReason?: string;
  lookupCode?: string;
  gradingStatus?: string;
  mcqScore?: number;
  maxScore?: number;
  totalScore?: number;
  correctCount?: number;
  totalQuestions?: number;
  message?: string;
}

export interface LobbyStudentDto {
  attemptId: number;
  studentId?: number;
  studentCode: string;
  fullName: string;
  status: 'JOINED' | 'HOLD' | 'IN_PROGRESS' | 'SUBMITTED' | 'DENIED';
  geoFlag?: string;
  deviceClass?: string;
  faceStatus?: string;
  distanceM?: number;
  accuracyM?: number;
  joinedAt: string;
  online: boolean;
  deviceId?: string;
  answeredCount: number;
  violationCount: number;
  totalScore?: number;
  gradingStatus?: string;
}

export interface PublicResultResponse {
  studentCode: string;
  fullName: string;
  examTitle: string;
  courseName: string;
  mcqScore?: number;
  essayScore?: number;
  totalScore?: number;
  gradingStatus?: string;
  submittedAt: string;
  resultsReleased: boolean;
}

// --- Student Public API ---

export async function getPublicExamInfo(tokenOrCode: string): Promise<PublicExamInfoDto> {
  const res = await api.get<PublicExamInfoDto>(`/public/exams/${tokenOrCode}`);
  return res.data;
}

export async function joinExam(tokenOrCode: string, data: JoinExamRequest): Promise<JoinExamResponse> {
  const res = await api.post<JoinExamResponse>(`/public/exams/${tokenOrCode}/join`, data);
  return res.data;
}

export async function getMyAttempt(customToken?: string): Promise<AttemptInfoDto> {
  const headers = customToken ? { 'X-Attempt-Token': customToken } : undefined;
  const res = await api.get<AttemptInfoDto>('/public/attempts/me', { headers });
  return res.data;
}

export async function retryLocation(data: RetryLocationRequest, customToken?: string): Promise<AttemptInfoDto> {
  const headers = customToken ? { 'X-Attempt-Token': customToken } : undefined;
  const res = await api.post<AttemptInfoDto>('/public/attempts/me/location', data, { headers });
  return res.data;
}

export async function faceRecheck(
  data: { faceImage?: string; captureNonce?: string },
  customToken?: string
): Promise<{ faceStatus: string; status?: string; attempt?: AttemptInfoDto; nextCaptureNonce?: string }> {
  const headers = customToken ? { 'X-Attempt-Token': customToken } : undefined;
  const res = await api.post<{ faceStatus: string; status?: string; attempt?: AttemptInfoDto; nextCaptureNonce?: string }>(
    '/public/attempts/me/face-recheck',
    data,
    { headers, timeout: 25000 }
  );
  return res.data;
}

export async function saveAnswer(questionId: number, data: SaveAnswerRequest, customToken?: string): Promise<SaveAnswerResponse> {
  const headers = customToken ? { 'X-Attempt-Token': customToken } : undefined;
  const res = await api.put<SaveAnswerResponse>(`/public/attempts/me/answers/${questionId}`, data, { headers });
  return res.data;
}

export async function heartbeatAttempt(customToken?: string): Promise<{ serverNow: string; status: string; expiresAt?: string }> {
  const headers = customToken ? { 'X-Attempt-Token': customToken } : undefined;
  const res = await api.post<{ serverNow: string; status: string; expiresAt?: string }>('/public/attempts/me/heartbeat', {}, { headers });
  return res.data;
}

export async function submitExam(data?: SubmitExamRequest, customToken?: string): Promise<SubmitExamResponse> {
  const headers = customToken ? { 'X-Attempt-Token': customToken } : undefined;
  // S5.4: Timeout riêng cho submit >= 60s (tránh đứt mạng giả khi server đang chấm điểm / lock)
  const res = await api.post<SubmitExamResponse>('/public/attempts/me/submit', data || { reason: 'MANUAL' }, {
    headers,
    timeout: 60000
  });
  return res.data;
}

export async function getPublicResult(studentCode: string, lookupCode: string): Promise<PublicResultResponse> {
  const res = await api.get<PublicResultResponse>('/public/results', {
    params: { studentCode, lookupCode }
  });
  return res.data;
}

// --- Teacher Controls API ---

export async function startExam(id: number): Promise<any> {
  const res = await api.post(`/exams/${id}/start`);
  return res.data;
}

export async function endExam(id: number): Promise<any> {
  const res = await api.post(`/exams/${id}/end`);
  return res.data;
}

export async function extendExam(id: number, minutes: number): Promise<void> {
  await api.post(`/exams/${id}/extend`, { minutes });
}

export async function getLobby(id: number): Promise<LobbyStudentDto[]> {
  const res = await api.get<LobbyStudentDto[]>(`/exams/${id}/lobby`);
  return res.data;
}

export async function allowEntry(examId: number, attemptId: number): Promise<LobbyStudentDto> {
  const res = await api.post<LobbyStudentDto>(`/exams/${examId}/attempts/${attemptId}/allow-entry`);
  return res.data;
}

export async function allowAllHoldEntries(examId: number, reason?: string): Promise<LobbyStudentDto[]> {
  const res = await api.post<LobbyStudentDto[]>(`/exams/${examId}/monitor/hold/approve-all`, { reason });
  return res.data;
}

export async function denyEntry(examId: number, attemptId: number): Promise<LobbyStudentDto> {
  const res = await api.post<LobbyStudentDto>(`/exams/${examId}/attempts/${attemptId}/deny-entry`);
  return res.data;
}

// --- Phase 7: Anti-cheating & Monitoring Types and API ---

export interface ClientEventDto {
  type: string;
  severity?: 'INFO' | 'WARN' | 'CRITICAL';
  meta?: string;
  clientTs?: string;
}

export interface ExamEventResponseDto {
  id: number;
  examId: number;
  attemptId: number;
  studentCode: string;
  fullName: string;
  type: string;
  severity: string;
  counted: boolean;
  meta?: string;
  clientTs?: string;
  serverTs: string;
}

export interface ExamMessageDto {
  id: number;
  examId: number;
  attemptId?: number;
  senderType: 'SYSTEM' | 'TEACHER';
  senderId?: number;
  kind: 'WARNING' | 'INFO' | 'FORCE_SUBMIT';
  message: string;
  createdAt: string;
  ackAt?: string;
}

export interface ExamMonitoringSnapshotDto {
  examId: number;
  examTitle: string;
  examStatus: string;
  startedAt?: string;
  closeAt?: string;
  durationMinutes: number;
  maxViolations: number;
  autoSubmitOnMax: boolean;
  countSoftEvents: boolean;
  totalCandidates: number;
  joinedCount: number;
  inProgressCount: number;
  submittedCount: number;
  holdCount: number;
  deniedCount: number;
  onlineCount: number;
  violationCandidateCount: number;
  candidates: LobbyStudentDto[];
  recentEvents: ExamEventResponseDto[];
}

export async function logEvents(events: ClientEventDto[], customToken?: string): Promise<ExamEventResponseDto[]> {
  const headers = customToken ? { 'X-Attempt-Token': customToken } : undefined;
  const res = await api.post<ExamEventResponseDto[]>('/public/attempts/me/events', { events }, { headers });
  return res.data;
}

export async function ackMessage(messageId: number, customToken?: string): Promise<void> {
  const headers = customToken ? { 'X-Attempt-Token': customToken } : undefined;
  await api.post(`/public/attempts/me/messages/${messageId}/ack`, {}, { headers });
}

export async function getPendingMessages(customToken?: string): Promise<ExamMessageDto[]> {
  const headers = customToken ? { 'X-Attempt-Token': customToken } : undefined;
  const res = await api.get<ExamMessageDto[]>('/public/attempts/me/messages', { headers });
  return res.data;
}

export async function getMonitoringSnapshot(id: number): Promise<ExamMonitoringSnapshotDto> {
  const res = await api.get<ExamMonitoringSnapshotDto>(`/exams/${id}/monitor`);
  return res.data;
}

export async function getAttemptEvents(examId: number, attemptId: number): Promise<ExamEventResponseDto[]> {
  const res = await api.get<ExamEventResponseDto[]>(`/exams/${examId}/attempts/${attemptId}/events`);
  return res.data;
}

export async function warnStudent(examId: number, attemptId: number, message: string): Promise<void> {
  await api.post(`/exams/${examId}/attempts/${attemptId}/warn`, { message });
}

export async function forceSubmitStudent(examId: number, attemptId: number): Promise<void> {
  await api.post(`/exams/${examId}/attempts/${attemptId}/force-submit`);
}

export async function forceSubmitAll(examId: number): Promise<void> {
  await api.post(`/exams/${examId}/force-submit-all`);
}

export async function extendStudent(examId: number, attemptId: number, minutes: number): Promise<void> {
  await api.post(`/exams/${examId}/attempts/${attemptId}/extend`, { minutes });
}

export async function resetAttempt(examId: number, attemptId: number): Promise<void> {
  await api.post(`/exams/${examId}/attempts/${attemptId}/reset`);
}

export async function requestDeviceUnlock(
  tokenOrCode: string,
  payload: { studentCode: string; fullName?: string; deviceId: string; reason?: string }
): Promise<{ message: string; attemptId: number }> {
  const res = await api.post<{ message: string; attemptId: number }>(`/public/exams/${tokenOrCode}/request-device-unlock`, payload);
  return res.data;
}

export async function approveDeviceReset(examId: number, attemptId: number): Promise<LobbyStudentDto> {
  const res = await api.post<LobbyStudentDto>(`/exams/${examId}/attempts/${attemptId}/approve-device-reset`);
  return res.data;
}


