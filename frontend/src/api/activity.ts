import { api } from './client';
import type { PageResult } from './catalog';

export interface ActivityLogItem {
  id: number;
  userId: number;
  username: string;
  role: string;
  action: string;
  entityType?: string;
  entityId?: number;
  detail?: string;
  ipAddress?: string;
  userAgent?: string;
  createdAt: string;
}

export const activityApi = {
  getLogs(params?: {
    role?: string;
    action?: string;
    q?: string;
    fromDate?: string;
    toDate?: string;
    page?: number;
    size?: number;
  }) {
    return api.get<PageResult<ActivityLogItem>>('/admin/activity-log', { params });
  },

  getLoginHistory(params?: {
    q?: string;
    page?: number;
    size?: number;
  }) {
    return api.get<PageResult<ActivityLogItem>>('/admin/activity-log/login-history', { params });
  },
};
