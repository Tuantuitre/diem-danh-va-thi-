import { reactive, ref, computed, onBeforeUnmount } from 'vue';
import type { FilterOptions } from '@/api/catalog';

type FilterValue = string | number | undefined;

interface FacetConfig<F extends Record<string, FilterValue>> {
  /** Giá trị ban đầu của các ô lọc (undefined = chưa chọn). */
  initial: F;
  /** Với ô cần kiểm tra hợp lệ: lấy danh sách giá trị còn hợp lệ từ kết quả filter-options. */
  allowed: { [K in keyof F]?: (o: FilterOptions) => FilterValue[] | undefined };
  fetchOptions: (filters: F, signal: AbortSignal) => Promise<FilterOptions>;
  fetchList: (filters: F, signal: AbortSignal) => Promise<void>;
  onError?: (err: any) => void;
  debounceMs?: number;
}

/**
 * Lọc đa chiều (faceted filtering) cho trang danh sách.
 *
 * - Mỗi lần đổi ô lọc / từ khoá: chờ ngắn (debounce) rồi gọi song song danh sách + các lựa chọn còn hợp lệ.
 * - "Latest wins": request cũ bị huỷ (AbortController) và kết quả trả muộn bị bỏ, nên bấm nhanh liên tục
 *   không bao giờ hiện dữ liệu của lần chọn trước.
 * - Nếu lựa chọn đang chọn không còn hợp lệ sau khi ô khác đổi thì tự bỏ chọn và tải lại.
 */
export function useFacetFilters<F extends Record<string, FilterValue>>(cfg: FacetConfig<F>) {
  const filters = reactive({ ...cfg.initial }) as F;
  const options = ref<FilterOptions>({});
  const loading = ref(false);

  let seq = 0;
  let controller: AbortController | null = null;
  let timer: ReturnType<typeof setTimeout> | undefined;

  const hasActiveFilter = computed(() =>
    Object.values(filters).some((v) => v !== undefined && v !== ''),
  );

  /** Tải ngay (không debounce). */
  async function refresh(depth = 0): Promise<void> {
    clearTimeout(timer);
    controller?.abort();
    controller = new AbortController();
    const signal = controller.signal;
    const mySeq = ++seq;
    loading.value = true;
    try {
      const snapshot = { ...filters } as F;
      const [opts] = await Promise.all([
        cfg.fetchOptions(snapshot, signal),
        cfg.fetchList(snapshot, signal),
      ]);
      if (mySeq !== seq) return;
      options.value = opts;

      let cleared = false;
      for (const key of Object.keys(cfg.allowed) as (keyof F)[]) {
        const selected = filters[key];
        if (selected === undefined || selected === '') continue;
        const valid = cfg.allowed[key]?.(opts);
        if (valid && !valid.includes(selected)) {
          (filters as Record<string, FilterValue>)[key as string] = undefined;
          cleared = true;
        }
      }
      if (cleared && depth < 3) {
        await refresh(depth + 1);
        return;
      }
    } catch (err) {
      if (mySeq !== seq || signal.aborted) return; // request đã bị thay thế
      cfg.onError?.(err);
    } finally {
      if (mySeq === seq) loading.value = false;
    }
  }

  /** Gọi khi người dùng đổi ô lọc hoặc gõ từ khoá. */
  function schedule() {
    clearTimeout(timer);
    timer = setTimeout(() => void refresh(), cfg.debounceMs ?? 150);
  }

  /** Nút "Xóa bộ lọc": bỏ chọn mọi ô (không đụng tới ô tìm kiếm chữ). */
  function clearFilters() {
    for (const key of Object.keys(filters)) {
      (filters as Record<string, FilterValue>)[key] = undefined;
    }
    void refresh();
  }

  onBeforeUnmount(() => {
    clearTimeout(timer);
    controller?.abort();
    seq++;
  });

  return { filters, options, loading, hasActiveFilter, refresh, schedule, clearFilters };
}
