import { ref, onUnmounted } from 'vue';
import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';

export interface SocketEventEnvelope {
  type: 'SESSION_STATE' | 'RECORD_CREATED' | 'RECORD_UPDATED' | 'RECORD_DELETED' | 'COUNTERS' | 'FACE_ALERT' | 'DEVICE_ALERT' | 'ROSTER_CHANGED';
  ts: string;
  data: any;
}

export function useAttendanceSocket(
  sessionId: number | (() => number | undefined),
  onEvent: (event: SocketEventEnvelope) => void
) {
  const isConnected = ref(false);
  let stompClient: Client | null = null;

  function connect(overrideId?: number) {
    const sid = overrideId ?? (typeof sessionId === 'function' ? sessionId() : sessionId);
    if (!sid) return;

    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    const wsUrl = `${protocol}//${window.location.host}/ws`;

    stompClient = new Client({
      brokerURL: wsUrl,
      webSocketFactory: () => new SockJS('/ws'),
      reconnectDelay: 3000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        isConnected.value = true;
        stompClient?.subscribe(`/topic/attendance/${sid}`, (message) => {
          try {
            const body: SocketEventEnvelope = JSON.parse(message.body);
            onEvent(body);
          } catch (e) {
            console.error('Failed to parse STOMP attendance message:', e);
          }
        });
      },
      onDisconnect: () => {
        isConnected.value = false;
      },
      onStompError: (frame) => {
        console.error('STOMP error:', frame);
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
