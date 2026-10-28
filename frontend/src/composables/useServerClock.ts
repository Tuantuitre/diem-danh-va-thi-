import { ref } from 'vue';
import { publicJoinApi } from '@/api/face';

/**
 * R7.5 — Đồng bộ đồng hồ server-client theo kiểu NTP rút gọn (lấy 3 mẫu, chọn mẫu có RTT nhỏ nhất).
 * Mọi bộ đếm ngược bài thi và vòng xoay QR đều cộng clockOffsetMs vào Date.now() để miễn nhiễm
 * với máy sinh viên/giảng viên đặt sai giờ hệ thống.
 */
const sharedOffsetMs = ref<number>(0);
const synced = ref<boolean>(false);

export function useServerClock() {
  async function syncServerClock(samples = 3): Promise<number> {
    let bestRtt = Number.POSITIVE_INFINITY;
    let bestOffset = sharedOffsetMs.value;

    for (let i = 0; i < samples; i++) {
      const t0 = Date.now();
      try {
        const res = await publicJoinApi.getServerTime();
        const t1 = Date.now();
        const rtt = t1 - t0;
        const serverEpoch = res.data.epochMs || new Date(res.data.serverNow).getTime();
        const estimatedServerAtReceive = serverEpoch + rtt / 2;
        const offset = estimatedServerAtReceive - t1;
        if (rtt < bestRtt) {
          bestRtt = rtt;
          bestOffset = Math.round(offset);
        }
      } catch {
        // Bỏ qua mẫu lỗi mạng tạm thời
      }
    }

    sharedOffsetMs.value = bestOffset;
    synced.value = true;
    return sharedOffsetMs.value;
  }

  function calibrateFromServerNow(serverNowIso?: string | null) {
    if (!serverNowIso) return;
    const parsed = new Date(serverNowIso).getTime();
    if (!Number.isNaN(parsed)) {
      sharedOffsetMs.value = parsed - Date.now();
      synced.value = true;
    }
  }

  function nowMs(): number {
    return Date.now() + sharedOffsetMs.value;
  }

  function secondsUntil(isoTarget?: string | null): number {
    if (!isoTarget) return 0;
    const targetMs = new Date(isoTarget).getTime();
    if (Number.isNaN(targetMs)) return 0;
    return Math.max(0, Math.floor((targetMs - nowMs()) / 1000));
  }

  return {
    clockOffsetMs: sharedOffsetMs,
    synced,
    syncServerClock,
    calibrateFromServerNow,
    nowMs,
    secondsUntil,
  };
}
