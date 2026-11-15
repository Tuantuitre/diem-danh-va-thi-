import { api } from './client';

export interface PageResult<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
}

export interface TeachingFacultyItem {
  facultyId: number;
  code: string;
  name: string;
  /** true = khoa chính do quản trị viên gán (không tự gỡ được) */
  primary: boolean;
  subjectCount: number;
  classCount: number;
  sectionCount: number;
}

export interface FacultyItem {
  id: number;
  code: string;
  name: string;
  createdAt: string;
  updatedAt: string;
}

export interface ClassGroupItem {
  id: number;
  code: string;
  name: string;
  facultyId: number;
  facultyCode?: string;
  facultyName?: string;
  schoolYear?: string;
  studentCount: number;
  terms?: string[];
  subjects?: FilterOption[];
  /** TEACHING = Đang dạy · COMPLETED = Đã hoàn thành (không xoá được) */
  status: 'TEACHING' | 'COMPLETED';
  completedAt?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ClassDeleteImpact {
  classId: number;
  completed: boolean;
  studentCount: number;
  sectionCount: number;
  otherTeacherSectionCount: number;
  sessionCount: number;
  recordCount: number;
  examCount: number;
  attemptCount: number;
}

export interface SubjectItem {
  id: number;
  code: string;
  name: string;
  credits: number;
  totalSessions: number;
  facultyId: number;
  facultyCode?: string;
  facultyName?: string;
  createdAt: string;
  updatedAt: string;
}

export interface StudentItem {
  id: number;
  studentCode: string;
  fullName: string;
  cohort?: number;
  email?: string;
  phone?: string;
  classId?: number;
  classCode?: string;
  className?: string;
  createdAt: string;
  updatedAt: string;
}

export interface CourseSectionItem {
  id: number;
  subjectId: number;
  subjectCode?: string;
  subjectName?: string;
  credits?: number;
  classId: number;
  classCode?: string;
  className?: string;
  teacherId: number;
  teacherName?: string;
  term: string;
  totalSessions: number;
  maxAbsentPercent: number;
  countExcusedInBan: boolean;
  attendanceBaseScore: number;
  createdAt: string;
  updatedAt: string;
}

export interface ImportStudentsResult {
  created: number;
  updated: number;
  errors: Array<{ row: number; message: string }>;
}

/** Một lựa chọn trong ô lọc (môn học / lớp). */
export interface FilterOption {
  id: number;
  code: string;
  name: string;
}

/** Các lựa chọn còn hợp lệ của từng ô lọc (ô nào trang không dùng thì không có). */
export interface FilterOptions {
  terms?: string[];
  subjects?: FilterOption[];
  classes?: FilterOption[];
  cohorts?: FilterOption[];
  faculties?: FilterOption[];
  credits?: number[];
  sessionNos?: number[];
}

export const catalogApi = {
  // --- Faculties ---
  getFaculties(params?: { q?: string; page?: number; size?: number }) {
    return api.get<PageResult<FacultyItem>>('/faculties', { params });
  },
  getAllFaculties() {
    return api.get<FacultyItem[]>('/faculties/all');
  },
  // --- Khoa đang dạy của giảng viên đăng nhập (danh mục khoa gốc do ADMIN quản lý) ---
  getTeachingFaculties() {
    return api.get<TeachingFacultyItem[]>('/teaching-faculties');
  },
  getAvailableFaculties() {
    return api.get<FacultyItem[]>('/teaching-faculties/available');
  },
  addTeachingFaculty(facultyId: number) {
    return api.post<TeachingFacultyItem>('/teaching-faculties', { facultyId });
  },
  removeTeachingFaculty(facultyId: number) {
    return api.delete(`/teaching-faculties/${facultyId}`);
  },

  // --- Classes ---
  getClasses(
    params?: { facultyId?: number; q?: string; term?: string; subjectId?: number; page?: number; size?: number },
    signal?: AbortSignal,
  ) {
    return api.get<PageResult<ClassGroupItem>>('/classes', { params, signal });
  },
  getClassFilterOptions(
    params: { facultyId?: number; term?: string; subjectId?: number },
    signal?: AbortSignal,
  ) {
    return api.get<FilterOptions>('/classes/filter-options', { params, signal });
  },
  getAllClasses(facultyId?: number) {
    return api.get<ClassGroupItem[]>('/classes/all', { params: { facultyId } });
  },
  getClass(id: number) {
    return api.get<ClassGroupItem>(`/classes/${id}`);
  },
  createClass(data: { code: string; name: string; facultyId: number; schoolYear?: string }) {
    return api.post<ClassGroupItem>('/classes', data);
  },
  updateClass(id: number, data: { code: string; name: string; facultyId: number; schoolYear?: string }) {
    return api.put<ClassGroupItem>(`/classes/${id}`, data);
  },
  getClassDeleteImpact(id: number) {
    return api.get<ClassDeleteImpact>(`/classes/${id}/delete-impact`);
  },
  completeClass(id: number) {
    return api.post<ClassGroupItem>(`/classes/${id}/complete`);
  },
  deleteClass(id: number) {
    return api.delete(`/classes/${id}`);
  },
  getClassStudents(classId: number) {
    return api.get<StudentItem[]>(`/classes/${classId}/students`);
  },
  addStudentToClass(classId: number, data: { studentId?: number; studentCode?: string; fullName?: string; email?: string; phone?: string }) {
    return api.post<StudentItem>(`/classes/${classId}/students`, data);
  },
  removeStudentFromClass(classId: number, studentId: number) {
    return api.delete(`/classes/${classId}/students/${studentId}`);
  },
  importStudents(classId: number, file: File) {
    const formData = new FormData();
    formData.append('file', file);
    return api.post<ImportStudentsResult>(`/classes/${classId}/students/import`, formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
  },

  // --- Subjects ---
  getSubjects(
    params?: { facultyId?: number; credits?: number; q?: string; page?: number; size?: number },
    signal?: AbortSignal,
  ) {
    return api.get<PageResult<SubjectItem>>('/subjects', { params, signal });
  },
  getSubjectFilterOptions(
    params: { facultyId?: number; credits?: number },
    signal?: AbortSignal,
  ) {
    return api.get<FilterOptions>('/subjects/filter-options', { params, signal });
  },
  getAllSubjects(facultyId?: number) {
    return api.get<SubjectItem[]>('/subjects/all', { params: { facultyId } });
  },
  getSubject(id: number) {
    return api.get<SubjectItem>(`/subjects/${id}`);
  },
  createSubject(data: { code: string; name: string; credits: number; totalSessions: number; facultyId: number }) {
    return api.post<SubjectItem>('/subjects', data);
  },
  updateSubject(id: number, data: { code: string; name: string; credits: number; totalSessions: number; facultyId: number }) {
    return api.put<SubjectItem>(`/subjects/${id}`, data);
  },
  deleteSubject(id: number) {
    return api.delete(`/subjects/${id}`);
  },

  // --- Students ---
  getStudents(
    params?: { q?: string; cohort?: number; classId?: number; term?: string; subjectId?: number; page?: number; size?: number },
    signal?: AbortSignal,
  ) {
    return api.get<PageResult<StudentItem>>('/students', { params, signal });
  },
  getStudentFilterOptions(
    params: { cohort?: number; classId?: number; term?: string; subjectId?: number },
    signal?: AbortSignal,
  ) {
    return api.get<FilterOptions>('/students/filter-options', { params, signal });
  },
  getStudent(id: number) {
    return api.get<StudentItem>(`/students/${id}`);
  },
  createStudent(data: { studentCode: string; fullName: string; cohort?: number; email?: string; phone?: string; classId?: number }) {
    return api.post<StudentItem>('/students', data);
  },
  updateStudent(id: number, data: { fullName: string; cohort?: number; email?: string; phone?: string; classId?: number }) {
    return api.put<StudentItem>(`/students/${id}`, data);
  },
  deleteStudent(id: number) {
    return api.delete(`/students/${id}`);
  },

  // --- Course Sections ---
  getCourseSections(params?: { term?: string; subjectId?: number; classId?: number; page?: number; size?: number }) {
    return api.get<PageResult<CourseSectionItem>>('/course-sections', { params });
  },
  getAllCourseSections() {
    return api.get<CourseSectionItem[]>('/course-sections/all');
  },
  getCourseSection(id: number) {
    return api.get<CourseSectionItem>(`/course-sections/${id}`);
  },
  createCourseSection(data: Partial<CourseSectionItem>) {
    return api.post<CourseSectionItem>('/course-sections', data);
  },
  updateCourseSection(id: number, data: Partial<CourseSectionItem>) {
    return api.put<CourseSectionItem>(`/course-sections/${id}`, data);
  },
  deleteCourseSection(id: number) {
    return api.delete(`/course-sections/${id}`);
  },
};
