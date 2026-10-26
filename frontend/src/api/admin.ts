import { api } from './client';
import type { PageResult } from './catalog';

export interface AdminUserItem {
  id: number;
  username: string;
  fullName: string;
  email?: string;
  role: 'ADMIN' | 'TEACHER' | 'MANAGER';
  facultyId?: number;
  facultyName?: string;
  status: 'ACTIVE' | 'LOCKED';
  mustChangePassword: boolean;
  failedLoginCount: number;
  lockLevel: number;
  lockedUntil?: string | null;
  createdAt?: string;
}

export interface CreateUserPayload {
  username: string;
  fullName: string;
  email?: string;
  role: string;
  facultyId?: number | null;
  password?: string;
}

export interface UpdateUserPayload {
  username?: string;
  fullName: string;
  email?: string;
  facultyId?: number | null;
}

/** Khoa kèm số liệu liên quan (trang Quản lý khoa của ADMIN). */
export interface AdminFacultyItem {
  id: number;
  code: string;
  name: string;
  classCount: number;
  subjectCount: number;
  userCount: number;
  createdAt?: string;
  updatedAt?: string;
}

export const adminApi = {
  // --- Quản lý khoa (CRUD) ---
  getFaculties(params?: { q?: string; page?: number; size?: number }) {
    return api.get<PageResult<AdminFacultyItem>>('/admin/faculties', { params });
  },
  createFaculty(data: { code: string; name: string }) {
    return api.post<{ id: number; code: string; name: string }>('/admin/faculties', data);
  },
  editFaculty(id: number, data: { code: string; name: string }) {
    return api.put<{ id: number; code: string; name: string }>(`/admin/faculties/${id}`, data);
  },
  deleteFaculty(id: number) {
    return api.delete<void>(`/admin/faculties/${id}`);
  },

  getUsers(params?: { q?: string; role?: string; status?: string; page?: number; size?: number }) {
    return api.get<PageResult<AdminUserItem>>('/admin/users', { params });
  },

  createUser(payload: CreateUserPayload) {
    return api.post<AdminUserItem>('/admin/users', payload);
  },

  updateUser(id: number, payload: UpdateUserPayload) {
    return api.put<AdminUserItem>(`/admin/users/${id}`, payload);
  },

  updateFaculty(id: number, facultyId: number | null) {
    return api.put<AdminUserItem>(`/admin/users/${id}/faculty`, { facultyId });
  },

  updateRole(id: number, role: string) {
    return api.patch<AdminUserItem>(`/admin/users/${id}/role`, { role });
  },

  updateStatus(id: number, status: string) {
    return api.patch<AdminUserItem>(`/admin/users/${id}/status`, { status });
  },

  unlockUser(id: number) {
    return api.post<AdminUserItem>(`/admin/users/${id}/unlock`);
  },

  resetPassword(id: number) {
    return api.post<{ tempPassword: string; message: string }>(`/admin/users/${id}/reset-password`);
  },
};
