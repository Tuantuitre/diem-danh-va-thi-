import { api } from './client';

export interface ExamGradingCandidateDto {
  attemptId: number;
  studentId?: number;
  studentCode: string;
  fullName: string;
  status: string;
  submitReason?: string;
  submittedAt?: string;
  violationCount: number;
  answeredCount: number;
  essayCount: number;
  gradedEssayCount: number;
  mcqScore?: number;
  essayScore?: number;
  totalScore?: number;
  gradingStatus: 'NONE' | 'PENDING' | 'GRADED' | 'FINAL';
  deviceClass?: string;
  deviceChanged?: boolean;
  faceStatus?: string;
}

export interface ExamGradingOverviewDto {
  examId: number;
  examTitle: string;
  courseSectionId: number;
  courseSectionName: string;
  subjectName?: string;
  className?: string;
  type: string;
  maxScore: number;
  status: string;
  resultsReleased: boolean;
  finalizedAt?: string;
  totalAttempts: number;
  pendingCount: number;
  gradedCount: number;
  finalCount: number;
  candidates: ExamGradingCandidateDto[];
}

export interface AttemptGradingOptionDto {
  id: number;
  content: string;
  isCorrect?: boolean;
  pinLast: boolean;
  orderNo: number;
}

export interface AttemptGradingQuestionDto {
  questionId: number;
  orderNo: number;
  kind: 'SINGLE' | 'MULTIPLE' | 'ESSAY';
  content: string;
  points: number;
  scaledMaxScore: number;
  referenceAnswer?: string;
  options: AttemptGradingOptionDto[];
  selectedOptionIds?: string;
  essayText?: string;
  isCorrect?: boolean;
  score?: number;
  teacherComment?: string;
  gradedBy?: number;
  gradedAt?: string;
}

export interface AttemptGradingDetailDto {
  attemptId: number;
  examId: number;
  studentCode: string;
  fullName: string;
  status: string;
  deviceClass?: string;
  deviceChanged?: boolean;
  faceStatus?: string;
  submitReason?: string;
  submittedAt?: string;
  violationCount: number;
  mcqScore?: number;
  essayScore?: number;
  totalScore?: number;
  maxScore: number;
  gradingStatus: 'NONE' | 'PENDING' | 'GRADED' | 'FINAL';
  questions: AttemptGradingQuestionDto[];
}

export async function getGradingOverview(examId: number): Promise<ExamGradingOverviewDto> {
  const res = await api.get(`/exams/${examId}/grading`);
  return res.data;
}

export async function getAttemptDetail(examId: number, attemptId: number): Promise<AttemptGradingDetailDto> {
  const res = await api.get(`/exams/${examId}/attempts/${attemptId}`);
  return res.data;
}

export async function gradeAnswer(
  examId: number,
  attemptId: number,
  questionId: number,
  score: number,
  comment?: string
): Promise<AttemptGradingDetailDto> {
  const res = await api.put(`/exams/${examId}/attempts/${attemptId}/answers/${questionId}/grade`, {
    score,
    comment,
  });
  return res.data;
}

export async function overrideScore(
  examId: number,
  attemptId: number,
  totalScore: number,
  reason: string
): Promise<AttemptGradingDetailDto> {
  const res = await api.put(`/exams/${examId}/attempts/${attemptId}/score`, {
    totalScore,
    reason,
  });
  return res.data;
}

export async function finalizeExam(examId: number): Promise<any> {
  const res = await api.post(`/exams/${examId}/finalize`);
  return res.data;
}

export async function unlockExam(examId: number, reason: string): Promise<any> {
  const res = await api.post(`/exams/${examId}/unlock`, { reason });
  return res.data;
}

export async function releaseResults(examId: number): Promise<any> {
  const res = await api.post(`/exams/${examId}/release-results`);
  return res.data;
}

export async function regradeMcq(examId: number): Promise<{ regradedCount: number; message: string }> {
  const res = await api.post(`/exams/${examId}/regrade-mcq`);
  return res.data;
}

export async function exportExamReport(examId: number, format: 'xlsx' | 'docx' | 'pdf'): Promise<Blob> {
  const res = await api.get(`/exams/${examId}/export?format=${format}`, {
    responseType: 'blob',
  });
  return res.data;
}

export async function exportAttemptDetailReport(
  examId: number,
  attemptId: number,
  format: 'xlsx' | 'docx' | 'pdf'
): Promise<Blob> {
  const res = await api.get(`/exams/${examId}/attempts/${attemptId}/export?format=${format}`, {
    responseType: 'blob',
  });
  return res.data;
}
