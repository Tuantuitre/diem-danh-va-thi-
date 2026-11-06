import { ref, onUnmounted, type Ref, type ComputedRef } from 'vue';
import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';

export interface ExamSocketEnvelope {
  type: string;
  ts: string;
  data: any;
}

export type DynamicValue<T> = T | Ref<T> | ComputedRef<T> | (() => T);

export interface UseExamSocketOptions {
  examId: DynamicValue<number>;
  role: 'STUDENT' | 'TEACHER';
  attemptToken?: DynamicValue<string | undefined>;
  teacherToken?: DynamicValue<string | undefined>;
  onEvent: (event: ExamSocketEnvelope) => void;
}

function unwrapDynamic<T>(v: DynamicValue<T> | undefined): T | undefined {
  if (typeof v === 'function') {
    return (v as () => T)();
  }
  if (v !== null && typeof v === 'object' && 'value' in v) {
    return (v as Ref<T>).value;
  }
  return v as T;
}

export function useExamSocket(options: UseExamSocketOptions) {
  const isConnected = ref(false);
  let stompClient: Client | null = null;

  function connect(overrideExamId?: number, overrideAttemptToken?: string) {
    const rawExamId = overrideExamId ?? unwrapDynamic(options.examId);
    const examId = Number(rawExamId) || 0;
    if (!examId) {
      console.warn('[useExamSocket] Missing valid examId, skipping socket connect:', rawExamId);
      return;
    }

    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    const wsUrl = `${protocol}//${window.location.host}/ws`;

    const connectHeaders: Record<string, string> = {};
    if (options.role === 'STUDENT') {
      const token = overrideAttemptToken ?? unwrapDynamic(options.attemptToken) ?? sessionStorage.getItem('attemptToken');
      if (token) {
        connectHeaders['X-Attempt-Token'] = String(token).trim();
      }
    } else if (options.role === 'TEACHER') {
      const token = unwrapDynamic(options.teacherToken) ?? localStorage.getItem('token') ?? sessionStorage.getItem('token');
      if (token) {
        connectHeaders['Authorization'] = `Bearer ${String(token).trim()}`;
      }
    }

    stompClient = new Client({
      brokerURL: wsUrl,
      webSocketFactory: () => new SockJS('/ws'),
      connectHeaders,
      reconnectDelay: 3000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        isConnected.value = true;
        console.log(`[useExamSocket] Connected successfully as ${options.role} for exam ${examId}`);

        if (options.role === 'STUDENT') {
          // Subscribe to public exam state
          stompClient?.subscribe(`/topic/exam/${examId}/state`, (message) => {
            try {
              const body: ExamSocketEnvelope = JSON.parse(message.body);
              options.onEvent(body);
            } catch (e) {
              console.error('Failed to parse exam state message:', e);
            }
          });

          // Subscribe to private student queue
          stompClient?.subscribe('/user/queue/exam', (message) => {
            try {
              const body: ExamSocketEnvelope = JSON.parse(message.body);
              console.log('[useExamSocket] Received private student message:', body.type);
              options.onEvent(body);
            } catch (e) {
              console.error('Failed to parse private exam message:', e);
            }
          });
        } else if (options.role === 'TEACHER') {
          // Subscribe to lobby
          stompClient?.subscribe(`/topic/exam/${examId}/lobby`, (message) => {
            try {
              const body: ExamSocketEnvelope = JSON.parse(message.body);
              options.onEvent(body);
            } catch (e) {
              console.error('Failed to parse lobby message:', e);
            }
          });

          // Subscribe to monitor
          stompClient?.subscribe(`/topic/exam/${examId}/monitor`, (message) => {
            try {
              const body: ExamSocketEnvelope = JSON.parse(message.body);
              options.onEvent(body);
            } catch (e) {
              console.error('Failed to parse monitor message:', e);
            }
          });

          // Subscribe to state
          stompClient?.subscribe(`/topic/exam/${examId}/state`, (message) => {
            try {
              const body: ExamSocketEnvelope = JSON.parse(message.body);
              options.onEvent(body);
            } catch (e) {
              console.error('Failed to parse state message:', e);
            }
          });
        }
      },
      onDisconnect: () => {
        isConnected.value = false;
        console.warn('[useExamSocket] Disconnected from STOMP broker');
      },
      onStompError: (frame) => {
        console.warn('[useExamSocket] STOMP error frame:', frame);
      }
    });

    stompClient.activate();
  }

  function disconnect() {
    if (stompClient) {
      stompClient.deactivate();
      stompClient = null;
    }
    isConnected.value = false;
  }

  onUnmounted(() => {
    disconnect();
  });

  return {
    isConnected,
    connect,
    disconnect
  };
}
