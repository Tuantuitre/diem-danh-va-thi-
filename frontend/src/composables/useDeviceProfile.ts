import { computed, ref } from 'vue';

export type DeviceClass = 'phone' | 'tablet' | 'desktop' | 'unknown';

export function useDeviceProfile() {
  const ua = typeof navigator !== 'undefined' ? navigator.userAgent || '' : '';

  const isInAppBrowser = computed<boolean>(() => {
    return /Zalo|FBAN|FBAV|FB_IAB|Instagram|BytedanceWebview|TikTok|Line\/|MicroMessenger/i.test(ua);
  });

  const inAppAppName = computed<string>(() => {
    if (/Zalo/i.test(ua)) return 'Zalo';
    if (/FBAN|FBAV|FB_IAB/i.test(ua)) return 'Facebook / Messenger';
    if (/TikTok|BytedanceWebview/i.test(ua)) return 'TikTok';
    if (/Instagram/i.test(ua)) return 'Instagram';
    if (/Line\//i.test(ua)) return 'LINE';
    return 'Ứng dụng nhắn tin';
  });

  const isIos = computed<boolean>(() => /iPhone|iPad|iPod/i.test(ua));
  const isAndroid = computed<boolean>(() => /Android/i.test(ua));

  const deviceClass = computed<DeviceClass>(() => {
    if (typeof window !== 'undefined') {
      try {
        const params = new URLSearchParams(window.location.search);
        const forced = params.get('device') || params.get('target');
        if (forced === 'mobile' || forced === 'phone') return 'phone';
        if (forced === 'desktop') return 'desktop';
        if (forced === 'tablet') return 'tablet';
      } catch {
        // ignore
      }
    }

    if (!ua) return 'unknown';
    if (/iPad|Tablet|PlayBook|Silk/i.test(ua) || (/Android/i.test(ua) && !/Mobile/i.test(ua))) {
      return 'tablet';
    }
    if (/Mobi|Android|iPhone|iPod/i.test(ua)) {
      return 'phone';
    }
    if (typeof window !== 'undefined' && window.innerWidth < 768) {
      return 'phone';
    }
    if (/Windows NT|Macintosh|X11|CrOS|Linux x86_64/i.test(ua)) {
      return 'desktop';
    }
    return 'unknown';
  });

  const isMobile = computed<boolean>(() => {
    return deviceClass.value === 'phone' || deviceClass.value === 'tablet';
  });

  const isDesktop = computed<boolean>(() => {
    return deviceClass.value === 'desktop';
  });

  const isSecureContextOk = computed<boolean>(() => {
    if (typeof window === 'undefined') return true;
    const host = window.location.hostname;
    const isLoopback = host === 'localhost' || host === '127.0.0.1' || host === '[::1]';
    return window.location.protocol === 'https:' || isLoopback || Boolean(window.isSecureContext);
  });

  const deviceId = ref<string>(getOrCreateSharedDeviceId());

  function buildAndroidIntentUrl(targetUrl?: string): string {
    const raw = targetUrl || (typeof window !== 'undefined' ? window.location.href : '');
    try {
      const u = new URL(raw);
      const scheme = u.protocol.replace(':', '');
      return `intent://${u.host}${u.pathname}${u.search}${u.hash}#Intent;scheme=${scheme};package=com.android.chrome;end`;
    } catch {
      return raw;
    }
  }

  return {
    ua,
    deviceClass,
    isMobile,
    isDesktop,
    isInAppBrowser,
    inAppAppName,
    isIos,
    isAndroid,
    isSecureContextOk,
    deviceId,
    buildAndroidIntentUrl,
  };
}

export function getOrCreateSharedDeviceId(): string {
  try {
    let id = localStorage.getItem('qr_device_id') || localStorage.getItem('qr_exam_device_id');
    if (!id) {
      id = 'dev-' + Math.random().toString(36).substring(2, 12) + '-' + Date.now();
    }
    localStorage.setItem('qr_device_id', id);
    localStorage.setItem('qr_exam_device_id', id);
    return id;
  } catch {
    return 'dev-ephemeral-' + Date.now();
  }
}
