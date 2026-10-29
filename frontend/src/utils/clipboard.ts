/**
 * Safe clipboard copy with fallback to execCommand('copy')
 * Works in non-secure HTTP, mobile browsers, LAN, and Quick Tunnel (S2)
 */
export async function copyText(text: string): Promise<{ ok: boolean; method: string }> {
  if (!text) return { ok: false, method: 'none' };

  // 1. Try modern navigator.clipboard if available in secure context
  try {
    if (navigator?.clipboard?.writeText && window.isSecureContext) {
      await navigator.clipboard.writeText(text);
      return { ok: true, method: 'clipboard-api' };
    }
  } catch (err) {
    console.warn('navigator.clipboard.writeText failed, trying execCommand fallback:', err);
  }

  // 2. Fallback using invisible textarea + document.execCommand('copy')
  try {
    const textArea = document.createElement('textarea');
    textArea.value = text;
    textArea.setAttribute('readonly', '');
    textArea.style.position = 'fixed';
    textArea.style.left = '-9999px';
    textArea.style.top = '-9999px';
    textArea.style.opacity = '0';
    document.body.appendChild(textArea);

    if (navigator.userAgent.match(/ipad|ipod|iphone/i)) {
      const range = document.createRange();
      range.selectNodeContents(textArea);
      const selection = window.getSelection();
      if (selection) {
        selection.removeAllRanges();
        selection.addRange(range);
      }
      textArea.setSelectionRange(0, 999999);
    } else {
      textArea.select();
    }

    const successful = document.execCommand('copy');
    document.body.removeChild(textArea);
    if (successful) {
      return { ok: true, method: 'execCommand' };
    }
  } catch (err) {
    console.error('Fallback execCommand copy failed:', err);
  }

  return { ok: false, method: 'failed' };
}

export async function copyToClipboard(text: string): Promise<boolean> {
  const res = await copyText(text);
  return res.ok;
}
