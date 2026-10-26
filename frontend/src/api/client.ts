import axios, { type AxiosError } from 'axios';

export interface ApiErrorResponse {
  timestamp: string;
  status: number;
  code: string;
  message: string;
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
    const teacherToken = sessionStorage.getItem('token');
    if (teacherToken) {
      config.headers.Authorization = `Bearer ${teacherToken}`;
    }

    const attemptToken = sessionStorage.getItem('attemptToken');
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
      sessionStorage.removeItem('token');
      sessionStorage.removeItem('user');
      if (!window.location.pathname.startsWith('/login') && !window.location.pathname.startsWith('/a/') && !window.location.pathname.startsWith('/e/')) {
        window.location.href = '/login';
      }
    }

    const message = errorData?.message || error.message || 'Lỗi kết nối máy chủ';
    return Promise.reject({
      status,
      code: errorData?.code || 'NETWORK_ERROR',
      message,
      fieldErrors: errorData?.fieldErrors,
      extra: errorData?.extra,
    });
  }
);

export async function fetchServerTime(): Promise<string> {
  const res = await api.get<{ serverNow: string }>('/public/time');
  return res.data.serverNow;
}
