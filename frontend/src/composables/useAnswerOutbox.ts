import { ref, computed, onMounted, onUnmounted, type Ref } from 'vue';
import { saveAnswer, type AnswerPayload, type StudentQuestionDto } from '@/api/attempt';

export interface OutboxEntry {
  questionId: number;
  selectedOptionIds?: number[];
  essayText?: string;
  clientSeq: number;
  dirty: boolean;
  updatedAt: number;
}

/**
 * R6 — Hàng đợi đáp án bền vững (localStorage Outbox + clientSeq tăng đơn điệu + flush khi có mạng / trước khi nộp bài).
 */
export function useAnswerOutbox(
  attemptIdRef: Ref<number | undefined>,
  attemptTokenRef: Ref<string>,
  questionsRef: Ref<StudentQuestionDto[]>
) {
  const entries = ref<Record<number, OutboxEntry>>({});
  const isFlushing = ref(false);
  const lastSyncError = ref<string | null>(null);
  let retryTimer: number | null = null;
  let retryBackoffMs = 1500;

  function getStorageKey(attemptId?: number): string | null {
    const id = attemptId ?? attemptIdRef.value;
    return id ? `qr_outbox_${id}` : null;
  }

  function loadFromStorage(attemptId?: number) {
    const key = getStorageKey(attemptId);
    if (!key) return;
    try {
      const raw = localStorage.getItem(key);
      if (raw) {
        const parsed = JSON.parse(raw) as Record<number, OutboxEntry>;
        entries.value = parsed || {};
      }
    } catch {
      entries.value = {};
    }
  }

  function persistToStorage() {
    const key = getStorageKey();
    if (!key) return;
    try {
      localStorage.setItem(key, JSON.stringify(entries.value));
    } catch {
      // Bỏ qua nếu đầy bộ nhớ
    }
  }

  function clearStorage(attemptId?: number) {
    const key = getStorageKey(attemptId);
    if (!key) return;
    try {
      localStorage.removeItem(key);
    } catch {
      // ignore
    }
    entries.value = {};
  }

  /**
   * Khôi phục các câu trả lời trong localStorage chưa kịp đồng bộ lên UI khi tải lại trang (F5 / rớt mạng).
   */
  function hydrateQuestionsFromOutbox(questions: StudentQuestionDto[]) {
    loadFromStorage();
    for (const q of questions) {
      const local = entries.value[q.id];
      if (local) {
        if (local.selectedOptionIds !== undefined) {
          q.selectedOptionIds = local.selectedOptionIds;
        }
        if (local.essayText !== undefined) {
          q.essayText = local.essayText;
        }
      }
    }
  }

  const pendingCount = computed(() =>
    Object.values(entries.value).filter((e) => e.dirty).length
  );

  async function queueAnswer(
    questionId: number,
    payload: { selectedOptionIds?: number[]; essayText?: string }
  ) {
    const prev = entries.value[questionId];
    const nextSeq = (prev?.clientSeq || 0) + 1;
    const entry: OutboxEntry = {
      questionId,
      selectedOptionIds: payload.selectedOptionIds,
      essayText: payload.essayText,
      clientSeq: nextSeq,
      dirty: true,
      updatedAt: Date.now(),
    };
    entries.value = {
      ...entries.value,
      [questionId]: entry,
    };
    persistToStorage();
    await flushSingle(questionId);
  }

  async function flushSingle(questionId: number): Promise<boolean> {
    const current = entries.value[questionId];
    if (!current || !current.dirty) return true;
    const sentSeq = current.clientSeq;

    try {
      await saveAnswer(
        questionId,
        {
          selectedOptionIds: current.selectedOptionIds,
          essayText: current.essayText,
          clientSeq: sentSeq,
        },
        attemptTokenRef.value || undefined
      );
      // Chỉ đánh dấu đã đồng bộ nếu trong lúc gửi người dùng không bấm chọn đáp án mới hơn
      if (entries.value[questionId] && entries.value[questionId].clientSeq === sentSeq) {
        entries.value[questionId].dirty = false;
        persistToStorage();
      }
      lastSyncError.value = null;
      retryBackoffMs = 1500;
      return true;
    } catch (err: any) {
      lastSyncError.value = err?.message || 'Chưa đồng bộ được đáp án, đang lưu tạm trên máy';
      scheduleRetry();
      return false;
    }
  }

  async function flushAllPending(): Promise<boolean> {
    if (isFlushing.value) return false;
    isFlushing.value = true;
    try {
      const dirtyList = Object.values(entries.value).filter((e) => e.dirty);
      let allOk = true;
      for (const item of dirtyList) {
        const ok = await flushSingle(item.questionId);
        if (!ok) allOk = false;
      }
      return allOk;
    } finally {
      isFlushing.value = false;
    }
  }

  function scheduleRetry() {
    if (retryTimer) window.clearTimeout(retryTimer);
    retryTimer = window.setTimeout(() => {
      flushAllPending();
      retryBackoffMs = Math.min(15000, Math.round(retryBackoffMs * 1.6));
    }, retryBackoffMs);
  }

  /**
   * Trả về danh sách toàn bộ câu trả lời hiện có (kết hợp từ UI + Outbox) để gửi kèm trong body POST /submit (R6.5).
   */
  function buildAllAnswersPayload(): AnswerPayload[] {
    const map = new Map<number, AnswerPayload>();

    for (const q of questionsRef.value || []) {
      const hasMcq = q.selectedOptionIds && q.selectedOptionIds.length > 0;
      const hasEssay = q.essayText && q.essayText.trim().length > 0;
      if (hasMcq || hasEssay) {
        const outboxEntry = entries.value[q.id];
        map.set(q.id, {
          questionId: q.id,
          selectedOptionIds: q.selectedOptionIds,
          essayText: q.essayText,
          clientSeq: outboxEntry?.clientSeq ?? 1,
        });
      }
    }

    for (const e of Object.values(entries.value)) {
      if (!map.has(e.questionId)) {
        map.set(e.questionId, {
          questionId: e.questionId,
          selectedOptionIds: e.selectedOptionIds,
          essayText: e.essayText,
          clientSeq: e.clientSeq,
        });
      }
    }

    return Array.from(map.values());
  }

  function handleOnline() {
    flushAllPending();
  }

  function handlePageHide() {
    persistToStorage();
    flushAllPending();
  }

  onMounted(() => {
    loadFromStorage();
    window.addEventListener('online', handleOnline);
    window.addEventListener('pagehide', handlePageHide);
  });

  onUnmounted(() => {
    if (retryTimer) window.clearTimeout(retryTimer);
    window.removeEventListener('online', handleOnline);
    window.removeEventListener('pagehide', handlePageHide);
  });

  return {
    entries,
    pendingCount,
    isFlushing,
    lastSyncError,
    loadFromStorage,
    clearStorage,
    hydrateQuestionsFromOutbox,
    queueAnswer,
    flushAllPending,
    buildAllAnswersPayload,
  };
}
