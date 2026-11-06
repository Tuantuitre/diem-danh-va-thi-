/**
 * Safe clipboard copy with fallback to execCommand('copy')
 * Works in non-secure HTTP, mobile browsers, LAN, and Quick Tunnel (S2)
 */
export async function copyText(text: string): Promise<{ ok: boolean; method: string }> {
  if (!text) return { ok: false, method: 'none' };

  // 1. Try modern navigator.clipboard if available
  if (navigator?.clipboard?.writeText) {
    try {
      await navigator.clipboard.writeText(text);
      return { ok: true, method: 'clipboard-api' };
    } catch (err) {
      // Fall through to DOM fallback
    }
  }

  // 2. Fallback using textarea + document.execCommand('copy')
  try {
    const textArea = document.createElement('textarea');
    textArea.value = text;
    textArea.style.fontSize = '16px';
    textArea.style.position = 'fixed';
    textArea.style.left = '-9999px';
    textArea.style.top = '0';
    textArea.style.opacity = '0';
    document.body.appendChild(textArea);

    textArea.focus();
    textArea.select();
    if (textArea.setSelectionRange) {
      textArea.setSelectionRange(0, text.length);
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
