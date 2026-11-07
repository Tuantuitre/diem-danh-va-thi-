import axios, { type AxiosError } from 'axios';

export interface ApiErrorResponse {
  timestamp: string;
  status: number;
  code: string;
  message: string;
  errorId?: string;
  hint?: string;
  path?: string;
  fieldErrors?: Array<{ field: string; message: string }>;
  extra?: Record<string, any>;
}

export const api = axios.create({
  baseURL: '/api/v1',
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json',
  },
});

// Request interceptor: attach JWT or Attempt-Token
api.interceptors.request.use(
  (config) => {
    const teacherToken = localStorage.getItem('token') || sessionStorage.getItem('token');
    if (teacherToken) {
      config.headers.Authorization = `Bearer ${teacherToken}`;
    }

    let attemptToken = sessionStorage.getItem('attemptToken');
    if (!attemptToken) {
      try {
        for (let i = 0; i < localStorage.length; i++) {
          const key = localStorage.key(i);
          if (key && key.startsWith('qr_exam_attempt_token_')) {
            const val = localStorage.getItem(key);
            if (val) {
              attemptToken = val;
              sessionStorage.setItem('attemptToken', val);
              break;
            }
          }
        }
      } catch (e) {
        // ignore localStorage access error
      }
    }
    if (attemptToken) {
      config.headers['X-Attempt-Token'] = attemptToken;
    }

    return config;
  },
  (error) => Promise.reject(error)
);

// Response interceptor: handle errors uniformly
api.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ApiErrorResponse>) => {
    const errorData = error.response?.data;
    const status = error.response?.status;

    if (status === 401) {
      // Clear token and redirect to login if not already on login/public page
      localStorage.removeItem('token');
      localStorage.removeItem('user');
      sessionStorage.removeItem('token');
      sessionStorage.removeItem('user');
      const publicPrefixes = ['/login', '/a/', '/e/', '/join', '/j/', '/result', '/diag'];
      const isPublic = publicPrefixes.some(p => window.location.pathname.startsWith(p));
      if (!isPublic) {
        window.location.href = '/login';
      }
    }

    const message = errorData?.message || error.message || 'Lỗi kết nối máy chủ';
    const code = errorData?.code || (error.code === 'ECONNABORTED' ? 'TIMEOUT' : 'NETWORK_ERROR');
    return Promise.reject({
      status,
      code,
      message,
      errorId: errorData?.errorId,
      hint: errorData?.hint,
      path: errorData?.path,
      fieldErrors: errorData?.fieldErrors,
      extra: errorData?.extra,
      raw: error,
    });
  }
);

export async function fetchServerTime(): Promise<string> {
  const res = await api.get<{ serverNow: string }>('/public/time');
  return res.data.serverNow;
}
