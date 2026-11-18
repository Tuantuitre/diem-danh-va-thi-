import { ref, onMounted, onUnmounted, watch, type Ref } from 'vue';
import { logEvents, type ClientEventDto } from '@/api/attempt';

export interface UseExamGuardOptions {
  requireFullscreen: Ref<boolean> | boolean;
  attemptToken: Ref<string> | string;
  attemptId?: Ref<number | undefined> | number;
  isActive: Ref<boolean>;
  onViolation?: (event: ClientEventDto) => void;
}

export function useExamGuard(options: UseExamGuardOptions) {
  const isFullscreen = ref(false);
  const showFullscreenPrompt = ref(false);
  const eventQueue = ref<ClientEventDto[]>([]);
  const isFlushing = ref(false);

  const STORAGE_KEY = 'qr_exam_offline_events';
  let batchTimer: number | null = null;
  let blurTimer: number | null = null;
  let visibilityTimer: number | null = null;
  let broadcastChannel: BroadcastChannel | null = null;

  function getToken(): string {
    const raw = typeof options.attemptToken === 'string' ? options.attemptToken : options.attemptToken.value;
    if (raw) return raw;
    try {
      return sessionStorage.getItem('attemptToken') || '';
    } catch {
      return '';
    }
  }

  function getIsActive(): boolean {
    return options.isActive.value;
  }

  function getRequireFullscreen(): boolean {
    const raw = typeof options.requireFullscreen === 'boolean'
      ? options.requireFullscreen
      : options.requireFullscreen.value;
    if (!raw) return false;
    // R3.5: Điện thoại / iOS Safari không hỗ trợ Fullscreen API cho trang web thông thường;
    // chỉ cưỡng bức Fullscreen trên máy tính (Desktop/Laptop) có hỗ trợ API.
    const ua = typeof navigator !== 'undefined' ? navigator.userAgent || '' : '';
    const isMobileOrTablet = /Mobi|Android|iPhone|iPad|iPod/i.test(ua);
    const docEl = typeof document !== 'undefined' ? (document.documentElement as any) : null;
    const fsSupported = Boolean(docEl && (docEl.requestFullscreen || docEl.webkitRequestFullscreen));
    return !isMobileOrTablet && fsSupported;
  }

  // --- Offline Storage Queue Helpers ---

  function loadOfflineQueue(): ClientEventDto[] {
    try {
      const raw = sessionStorage.getItem(STORAGE_KEY);
      return raw ? JSON.parse(raw) : [];
    } catch {
      return [];
    }
  }

  function saveOfflineQueue(queue: ClientEventDto[]) {
    try {
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify(queue));
    } catch {
      // Ignore quota exceeded
    }
  }

  // --- Queue and Flush ---

  async function flushEvents() {
    if (isFlushing.value) return;

    const token = getToken();
    if (!token) return;

    const offlineEvents = loadOfflineQueue();
    const allToSend = [...offlineEvents, ...eventQueue.value];
    if (allToSend.length === 0) return;

    eventQueue.value = [];
    isFlushing.value = true;

    try {
      if (navigator.onLine) {
        await logEvents(allToSend, token);
        sessionStorage.removeItem(STORAGE_KEY);
      } else {
        saveOfflineQueue(allToSend);
      }
    } catch (err) {
      console.warn('Failed to send events, saving to offline buffer:', err);
      saveOfflineQueue(allToSend);
    } finally {
      isFlushing.value = false;
    }
  }

  function enqueueEvent(event: ClientEventDto, immediate: boolean = false) {
    if (!getIsActive()) return;

    event.clientTs = event.clientTs || new Date().toISOString();
    eventQueue.value.push(event);

    if (options.onViolation && (event.severity === 'WARN' || event.severity === 'CRITICAL')) {
      options.onViolation(event);
    }

    if (immediate) {
      flushEvents();
    }
  }

  // --- Fullscreen API Helpers ---

  async function requestFullscreen(): Promise<boolean> {
    try {
      const docEl = document.documentElement as any;
      if (docEl.requestFullscreen) {
        await docEl.requestFullscreen();
      } else if (docEl.webkitRequestFullscreen) {
        await docEl.webkitRequestFullscreen();
      } else if (docEl.msRequestFullscreen) {
        await docEl.msRequestFullscreen();
      }
      isFullscreen.value = true;
      showFullscreenPrompt.value = false;
      return true;
    } catch (err) {
      console.warn('Failed to enter fullscreen:', err);
      return false;
    }
  }

  function checkFullscreenState() {
    const doc = document as any;
    const fsEl = doc.fullscreenElement || doc.webkitFullscreenElement || doc.mozFullScreenElement || doc.msFullscreenElement;
    const wasFullscreen = isFullscreen.value;
    isFullscreen.value = !!fsEl;

    if (getRequireFullscreen() && getIsActive()) {
      if (!fsEl) {
        showFullscreenPrompt.value = true;
        if (wasFullscreen) {
          enqueueEvent({
            type: 'FULLSCREEN_EXIT',
            severity: 'WARN',
            meta: 'Thoát chế độ toàn màn hình'
          }, true);
        }
      } else {
        showFullscreenPrompt.value = false;
      }
    }
  }

  // --- Listeners ---

  function handlePageHide() {
    try {
      sessionStorage.setItem('qr_exam_unloading', '1');
    } catch {}
    if (visibilityTimer) {
      clearTimeout(visibilityTimer);
      visibilityTimer = null;
    }
    if (blurTimer) {
      clearTimeout(blurTimer);
      blurTimer = null;
    }
  }

  function handleVisibilityChange() {
    if (!getIsActive()) return;
    if (sessionStorage.getItem('qr_exam_unloading') === '1') return;

    if (document.visibilityState === 'hidden') {
      if (visibilityTimer) clearTimeout(visibilityTimer);
      // S4: Trì hoãn 250ms để nếu là sự kiện tải lại trang hoặc điều hướng (pagehide), cờ qr_exam_unloading kịp bật, không sinh nhầm TAB_HIDDEN
      visibilityTimer = window.setTimeout(() => {
        if (document.visibilityState === 'hidden' && getIsActive() && sessionStorage.getItem('qr_exam_unloading') !== '1') {
          enqueueEvent({
            type: 'TAB_HIDDEN',
            severity: 'WARN',
            meta: 'Chuyển tab hoặc ẩn trình duyệt'
          }, true);
        }
      }, 250);
    } else if (document.visibilityState === 'visible') {
      if (visibilityTimer) {
        clearTimeout(visibilityTimer);
        visibilityTimer = null;
      }
    }
  }

  function handleBlur() {
    if (!getIsActive()) return;
    if (sessionStorage.getItem('qr_exam_unloading') === '1') return;
    if (blurTimer) clearTimeout(blurTimer);

    // Wait 3 seconds to avoid transient blurs
    blurTimer = window.setTimeout(() => {
      if (document.visibilityState !== 'hidden' && getIsActive() && sessionStorage.getItem('qr_exam_unloading') !== '1') {
        enqueueEvent({
          type: 'WINDOW_BLUR',
          severity: 'WARN',
          meta: 'Mất tiêu điểm cửa sổ hơn 3 giây'
        }, false);
      }
    }, 3000);
  }

  function handleFocus() {
    if (blurTimer) {
      clearTimeout(blurTimer);
      blurTimer = null;
    }
  }

  function handleClipboard(e: ClipboardEvent, type: 'COPY' | 'CUT' | 'PASTE') {
    if (!getIsActive()) return;
    // Don't prevent paste inside inputs if not explicitly restricted, but block copy/cut to prevent leaking questions
    if (type === 'COPY' || type === 'CUT') {
      e.preventDefault();
    }
    enqueueEvent({
      type,
      severity: 'WARN',
      meta: `Thao tác clipboard: ${type}`
    }, true);
  }

  function handleContextMenu(e: MouseEvent) {
    if (!getIsActive()) return;
    e.preventDefault();
    enqueueEvent({
      type: 'CONTEXT_MENU',
      severity: 'INFO',
      meta: 'Nhấp chuột phải'
    }, false);
  }

  function handleKeyDown(e: KeyboardEvent) {
    if (!getIsActive()) return;

    // S4: Phát hiện phím F5 hoặc Ctrl+R tải lại trang -> đánh dấu cờ unloading để không bắt nhầm TAB_HIDDEN
    const isReloadKey = e.key === 'F5' || e.keyCode === 116 || (e.ctrlKey && (e.key === 'r' || e.key === 'R'));
    if (isReloadKey) {
      try {
        sessionStorage.setItem('qr_exam_unloading', '1');
      } catch {}
    }

    // F12 or DevTools shortcuts
    const isF12 = e.key === 'F12' || e.keyCode === 123;
    const isInspect = e.ctrlKey && e.shiftKey && (e.key === 'I' || e.key === 'i' || e.key === 'J' || e.key === 'j' || e.key === 'C' || e.key === 'c');
    const isViewSource = e.ctrlKey && (e.key === 'u' || e.key === 'U');

    if (isF12 || isInspect || isViewSource) {
      e.preventDefault();
      enqueueEvent({
        type: 'DEVTOOLS_KEY',
        severity: 'WARN',
        meta: `Phím tắt DevTools: ${e.key}`
      }, true);
    }
  }

  function handleKeyUp(e: KeyboardEvent) {
    if (!getIsActive()) return;

    // PrintScreen
    if (e.key === 'PrintScreen' || e.key === 'Snapshot') {
      e.preventDefault();
      enqueueEvent({
        type: 'PRINT_SCREEN',
        severity: 'WARN',
        meta: 'Nhấn phím chụp màn hình (PrintScreen)'
      }, true);
    }
  }

  function handleOnline() {
    flushEvents();
  }

  // --- Multi-Tab Detection ---

  function initMultiTabDetection(attId: number) {
    try {
      broadcastChannel = new BroadcastChannel(`qr_exam_tab_${attId}`);
      broadcastChannel.onmessage = (event) => {
        if (event.data === 'PING') {
          broadcastChannel?.postMessage('PONG');
          if (getIsActive()) {
            enqueueEvent({
              type: 'MULTI_TAB',
              severity: 'CRITICAL',
              meta: 'Phát hiện tab thi thứ hai đang mở'
            }, true);
          }
        } else if (event.data === 'PONG') {
          if (getIsActive()) {
            enqueueEvent({
              type: 'MULTI_TAB',
              severity: 'CRITICAL',
              meta: 'Phát hiện mở nhiều tab làm bài cùng lúc'
            }, true);
          }
        }
      };

      // Announce our presence
      broadcastChannel.postMessage('PING');
    } catch (e) {
      console.warn('BroadcastChannel not supported:', e);
    }
  }

  // --- Public API ---

  function logAction(type: string, meta?: any) {
    enqueueEvent({
      type,
      severity: 'INFO',
      meta: typeof meta === 'object' ? JSON.stringify(meta) : (meta ? String(meta) : undefined)
    }, false);
  }

  // --- Lifecycle Setup ---

  onMounted(() => {
    document.addEventListener('visibilitychange', handleVisibilityChange);
    window.addEventListener('blur', handleBlur);
    window.addEventListener('focus', handleFocus);
    window.addEventListener('pagehide', handlePageHide);
    document.addEventListener('fullscreenchange', checkFullscreenState);
    document.addEventListener('webkitfullscreenchange', checkFullscreenState);

    document.addEventListener('copy', (e) => handleClipboard(e, 'COPY'));
    document.addEventListener('cut', (e) => handleClipboard(e, 'CUT'));
    document.addEventListener('paste', (e) => handleClipboard(e, 'PASTE'));
    document.addEventListener('contextmenu', handleContextMenu);
    window.addEventListener('keydown', handleKeyDown);
    window.addEventListener('keyup', handleKeyUp);
    window.addEventListener('online', handleOnline);

    // Batch flush timer every 5 seconds (05 §1.1)
    batchTimer = window.setInterval(flushEvents, 5000);

    // Initial fullscreen check
    checkFullscreenState();

    const attId = typeof options.attemptId === 'object' ? options.attemptId?.value : options.attemptId;
    if (attId) {
      initMultiTabDetection(attId);
    } else if (typeof options.attemptId === 'object' && options.attemptId !== null) {
      watch(options.attemptId, (newId) => {
        if (newId && !broadcastChannel) {
          initMultiTabDetection(newId);
        }
      });
    }
  });

  onUnmounted(() => {
    document.removeEventListener('visibilitychange', handleVisibilityChange);
    window.removeEventListener('blur', handleBlur);
    window.removeEventListener('focus', handleFocus);
    window.removeEventListener('pagehide', handlePageHide);
    document.removeEventListener('fullscreenchange', checkFullscreenState);
    document.removeEventListener('webkitfullscreenchange', checkFullscreenState);

    document.removeEventListener('contextmenu', handleContextMenu);
    window.removeEventListener('keydown', handleKeyDown);
    window.removeEventListener('keyup', handleKeyUp);
    window.removeEventListener('online', handleOnline);

    if (batchTimer) clearInterval(batchTimer);
    if (blurTimer) clearTimeout(blurTimer);
    if (visibilityTimer) clearTimeout(visibilityTimer);
    if (broadcastChannel) broadcastChannel.close();

    // Flush any remaining events
    flushEvents();
  });

  // S4: Kiểm tra tải lại trang (PAGE_RELOAD) không phải vi phạm, severity INFO, dọn cờ unloading
  const wasUnloading = sessionStorage.getItem('qr_exam_unloading') === '1';
  sessionStorage.removeItem('qr_exam_unloading');

  let isReloadNav = false;
  try {
    const navEntries = performance.getEntriesByType('navigation') as PerformanceNavigationTiming[];
    if (navEntries.length > 0) {
      isReloadNav = navEntries[0].type === 'reload';
    } else if ((performance as any)?.navigation) {
      isReloadNav = (performance as any).navigation.type === 1; // TYPE_RELOAD
    }
  } catch {
    // ignore
  }

  const isReload = isReloadNav || wasUnloading;

  if (isReload && sessionStorage.getItem('qr_exam_in_progress') === '1') {
    enqueueEvent({
      type: 'PAGE_RELOAD',
      severity: 'INFO',
      meta: 'Thí sinh tải lại trang bài thi'
    }, false);
  }

  watch(options.isActive, (active) => {
    if (active) {
      sessionStorage.setItem('qr_exam_in_progress', '1');
      if (getRequireFullscreen() && !isFullscreen.value) {
        showFullscreenPrompt.value = true;
      }
    } else {
      sessionStorage.removeItem('qr_exam_in_progress');
      showFullscreenPrompt.value = false;
    }
  });

  return {
    isFullscreen,
    showFullscreenPrompt,
    requestFullscreen,
    logAction,
    flushEvents
  };
}
