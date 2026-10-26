import { ref, onUnmounted } from 'vue';
import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';

export interface ExamSocketEnvelope {
  type: string;
  ts: string;
  data: any;
}

export interface UseExamSocketOptions {
  examId: number;
  role: 'STUDENT' | 'TEACHER';
  attemptToken?: string;
  teacherToken?: string;
  onEvent: (event: ExamSocketEnvelope) => void;
}

export function useExamSocket(options: UseExamSocketOptions) {
  const isConnected = ref(false);
  let stompClient: Client | null = null;

  function connect() {
    if (!options.examId) return;

    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    const wsUrl = `${protocol}//${window.location.host}/ws`;

    const connectHeaders: Record<string, string> = {};
    if (options.role === 'STUDENT' && options.attemptToken) {
      connectHeaders['X-Attempt-Token'] = options.attemptToken;
    } else if (options.role === 'TEACHER') {
      const token = options.teacherToken || sessionStorage.getItem('token');
      if (token) {
        connectHeaders['Authorization'] = `Bearer ${token}`;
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

        if (options.role === 'STUDENT') {
          // Subscribe to public exam state
          stompClient?.subscribe(`/topic/exam/${options.examId}/state`, (message) => {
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
              options.onEvent(body);
            } catch (e) {
              console.error('Failed to parse private exam message:', e);
            }
          });
        } else if (options.role === 'TEACHER') {
          // Subscribe to lobby
          stompClient?.subscribe(`/topic/exam/${options.examId}/lobby`, (message) => {
            try {
              const body: ExamSocketEnvelope = JSON.parse(message.body);
              options.onEvent(body);
            } catch (e) {
              console.error('Failed to parse lobby message:', e);
            }
          });

          // Subscribe to monitor
          stompClient?.subscribe(`/topic/exam/${options.examId}/monitor`, (message) => {
            try {
              const body: ExamSocketEnvelope = JSON.parse(message.body);
              options.onEvent(body);
            } catch (e) {
              console.error('Failed to parse monitor message:', e);
            }
          });

          // Subscribe to state
          stompClient?.subscribe(`/topic/exam/${options.examId}/state`, (message) => {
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
      },
      onStompError: (frame) => {
        console.warn('STOMP error:', frame);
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
