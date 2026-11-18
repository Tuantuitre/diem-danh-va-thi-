import { api } from './client';

export interface ExamDto {
  id: number;
  courseSectionId: number;
  courseSectionName?: string;
  subjectName?: string;
  className?: string;
  title: string;
  description?: string;
  type: 'MCQ' | 'ESSAY';
  status: 'DRAFT' | 'PUBLISHED' | 'RUNNING' | 'ENDED' | 'GRADING' | 'FINALIZED';
  durationMinutes: number;
  maxScore: number;
  openAt?: string;
  closeAt?: string;
  joinToken?: string;
  joinCode?: string;
  shuffleQuestions: boolean;
  shuffleOptions: boolean;
  answersHidden: boolean;
  showScoreImmediately: boolean;
  resultsReleased: boolean;
  requireFullscreen: boolean;
  maxViolations: number;
  autoSubmitOnMax: boolean;
  countSoftEvents: boolean;
  lateJoinMinutes: number;
  geoRequired: boolean;
  geoLat?: number;
  geoLng?: number;
  geoRadiusM: number;
  geoMaxAccuracyM: number;
  allowManualCode?: boolean;
  qrRotating?: boolean;
  roomLabel?: string;
  desktopPolicy?: string;
  faceRecheckCount?: number;
  startedAt?: string;
  endedAt?: string;
  finalizedAt?: string;
  createdBy: number;
  createdAt: string;
  updatedAt: string;
  questionCount: number;
  editable?: boolean;
}

export interface QuestionOptionDto {
  id?: number;
  content: string;
  isCorrect?: boolean;
  pinLast?: boolean;
  orderNo?: number;
}

export interface QuestionDto {
  id?: number;
  kind: 'SINGLE' | 'MULTIPLE' | 'ESSAY';
  content: string;
  points: number;
  orderNo?: number;
  referenceAnswer?: string;
  hasCorrectAnswer?: boolean;
  options: QuestionOptionDto[];
}

export interface CreateExamRequest {
  courseSectionId: number;
  title: string;
  description?: string;
  type: 'MCQ' | 'ESSAY';
  durationMinutes: number;
  maxScore?: number;
  openAt?: string;
  closeAt?: string;
  shuffleQuestions?: boolean;
  shuffleOptions?: boolean;
  answersHidden?: boolean;
  showScoreImmediately?: boolean;
  requireFullscreen?: boolean;
  maxViolations?: number;
  autoSubmitOnMax?: boolean;
  countSoftEvents?: boolean;
  lateJoinMinutes?: number;
  geoRequired?: boolean;
  geoLat?: number;
  geoLng?: number;
  geoRadiusM?: number;
  geoMaxAccuracyM?: number;
  allowManualCode?: boolean;
  qrRotating?: boolean;
  roomLabel?: string;
  desktopPolicy?: string;
  faceRecheckCount?: number;
}

export interface UpdateExamRequest {
  title: string;
  description?: string;
  type: 'MCQ' | 'ESSAY';
  durationMinutes: number;
  maxScore?: number;
  openAt?: string;
  closeAt?: string;
  shuffleQuestions?: boolean;
  shuffleOptions?: boolean;
  answersHidden?: boolean;
  showScoreImmediately?: boolean;
  requireFullscreen?: boolean;
  maxViolations?: number;
  autoSubmitOnMax?: boolean;
  countSoftEvents?: boolean;
  lateJoinMinutes?: number;
  geoRequired?: boolean;
  geoLat?: number;
  geoLng?: number;
  geoRadiusM?: number;
  geoMaxAccuracyM?: number;
  allowManualCode?: boolean;
  qrRotating?: boolean;
  roomLabel?: string;
  desktopPolicy?: string;
  faceRecheckCount?: number;
}

export interface UpdateExamLocationRequest {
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

export interface ExamQrResponse {
  joinUrl: string;
  joinCode: string;
  joinToken: string;
  roomLabel?: string;
  subjectName?: string;
  className?: string;
  qrUrlWarning?: string;
  serverNow?: string;
}

export interface ExamPreviewDto {
  id: number;
  title: string;
  description?: string;
  type: string;
  durationMinutes: number;
  maxScore: number;
  requireFullscreen: boolean;
  questionCount: number;
  questions: QuestionDto[];
}

export const examApi = {
  getExams: (courseSectionId?: number, status?: string, q?: string) =>
    api.get<ExamDto[]>('/exams', {
      params: {
        courseSectionId: courseSectionId || undefined,
        status: status || undefined,
        q: q || undefined,
      },
    }),

  getExam: (id: number) =>
    api.get<ExamDto>(`/exams/${id}`),

  createExam: (payload: CreateExamRequest) =>
    api.post<ExamDto>('/exams', payload),

  updateExam: (id: number, payload: UpdateExamRequest) =>
    api.put<ExamDto>(`/exams/${id}`, payload),

  deleteExam: (id: number) =>
    api.delete(`/exams/${id}`),

  updateLocation: (id: number, payload: UpdateExamLocationRequest) =>
    api.put<ExamDto>(`/exams/${id}/location`, payload),

  getQuestions: (id: number) =>
    api.get<QuestionDto[]>(`/exams/${id}/questions`),

  saveQuestions: (id: number, questions: QuestionDto[]) =>
    api.post<QuestionDto[]>(`/exams/${id}/questions`, questions),

  addQuestion: (id: number, question: QuestionDto) =>
    api.post<QuestionDto>(`/exams/${id}/questions/single`, question),

  updateQuestion: (id: number, qid: number, question: QuestionDto) =>
    api.put<QuestionDto>(`/exams/${id}/questions/${qid}`, question),

  deleteQuestion: (id: number, qid: number) =>
    api.delete(`/exams/${id}/questions/${qid}`),

  reorderQuestions: (id: number, questionIds: number[]) =>
    api.put(`/exams/${id}/questions/reorder`, { questionIds }),

  revealAnswers: (id: number) =>
    api.post<QuestionDto[]>(`/exams/${id}/answers/reveal`),

  publishExam: (id: number, payload?: { geoRadiusM?: number }) =>
    api.post<ExamDto>(`/exams/${id}/publish`, payload),

  unpublishExam: (id: number) =>
    api.post<ExamDto>(`/exams/${id}/unpublish`),

  getQr: (id: number) =>
    api.get<ExamQrResponse>(`/exams/${id}/qr`),

  getPreview: (id: number) =>
    api.get<ExamPreviewDto>(`/exams/${id}/preview`),

  importQuestions: (id: number, file: File) => {
    const formData = new FormData();
    formData.append('file', file);
    return api.post<QuestionDto[]>(`/exams/${id}/questions/import`, formData, {
      headers: {
        'Content-Type': 'multipart/form-data',
      },
    });
  },
};
