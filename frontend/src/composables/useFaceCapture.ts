import { ref, onUnmounted } from 'vue';

/**
 * R11.4 — Composable mở camera trước (facingMode: 'user'), chụp 1 khung hình đã nén
 * kích thước cạnh lớn nhất <= 480px, JPEG quality = 0.75 (dung lượng ~25-45 KB),
 * trả về chuỗi base64 và tắt ngay camera sau khi chụp.
 */
export function useFaceCapture() {
  const isCameraOpen = ref(false);
  const cameraError = ref<string | null>(null);
  const capturedDataUrl = ref<string | null>(null);
  let activeStream: MediaStream | null = null;

  async function startCamera(videoEl: HTMLVideoElement | null): Promise<boolean> {
    cameraError.value = null;
    stopCamera();

    if (typeof navigator === 'undefined' || !navigator.mediaDevices?.getUserMedia) {
      cameraError.value = 'Trình duyệt chưa hỗ trợ Camera (cần mở qua HTTPS hoặc trình duyệt Chrome/Safari).';
      return false;
    }

    try {
      activeStream = await navigator.mediaDevices.getUserMedia({
        video: {
          facingMode: 'user',
          width: { ideal: 640 },
          height: { ideal: 480 },
        },
        audio: false,
      });
      if (videoEl) {
        videoEl.srcObject = activeStream;
        await videoEl.play().catch(() => {});
      }
      isCameraOpen.value = true;
      return true;
    } catch (err: any) {
      const name = err?.name || '';
      if (name === 'NotAllowedError' || name === 'PermissionDeniedError') {
        cameraError.value = 'Bạn đã từ chối quyền Camera. Vui lòng cho phép quyền Camera trên thanh địa chỉ trình duyệt hoặc bấm "Bỏ qua ảnh (chờ GV duyệt)".';
      } else if (name === 'NotFoundError') {
        cameraError.value = 'Không tìm thấy camera trước trên thiết bị.';
      } else {
        cameraError.value = 'Không thể khởi động camera: ' + (err?.message || 'Lỗi không xác định');
      }
      isCameraOpen.value = false;
      return false;
    }
  }

  function captureFrame(videoEl: HTMLVideoElement | null): string | null {
    if (!videoEl || !videoEl.videoWidth || !videoEl.videoHeight) {
      cameraError.value = 'Camera chưa sẵn sàng khung hình, vui lòng chờ 1 giây rồi chụp lại.';
      return null;
    }

    const srcW = videoEl.videoWidth;
    const srcH = videoEl.videoHeight;
    const maxDim = 480;
    let dstW = srcW;
    let dstH = srcH;

    if (srcW > maxDim || srcH > maxDim) {
      if (srcW >= srcH) {
        dstW = maxDim;
        dstH = Math.round((srcH * maxDim) / srcW);
      } else {
        dstH = maxDim;
        dstW = Math.round((srcW * maxDim) / srcH);
      }
    }

    const canvas = document.createElement('canvas');
    canvas.width = dstW;
    canvas.height = dstH;
    const ctx = canvas.getContext('2d');
    if (!ctx) return null;

    ctx.drawImage(videoEl, 0, 0, dstW, dstH);
    const dataUrl = canvas.toDataURL('image/jpeg', 0.75);
    capturedDataUrl.value = dataUrl;
    stopCamera();
    return dataUrl;
  }

  async function processImageFile(file: File): Promise<string | null> {
    cameraError.value = null;
    return new Promise((resolve) => {
      const reader = new FileReader();
      reader.onload = (e) => {
        const img = new Image();
        img.onload = () => {
          const maxDim = 480;
          let dstW = img.width;
          let dstH = img.height;
          if (dstW > maxDim || dstH > maxDim) {
            if (dstW >= dstH) {
              dstW = maxDim;
              dstH = Math.round((img.height * maxDim) / img.width);
            } else {
              dstH = maxDim;
              dstW = Math.round((img.width * maxDim) / img.height);
            }
          }
          const canvas = document.createElement('canvas');
          canvas.width = dstW;
          canvas.height = dstH;
          const ctx = canvas.getContext('2d');
          if (!ctx) {
            resolve(null);
            return;
          }
          ctx.drawImage(img, 0, 0, dstW, dstH);
          const dataUrl = canvas.toDataURL('image/jpeg', 0.75);
          capturedDataUrl.value = dataUrl;
          stopCamera();
          resolve(dataUrl);
        };
        img.onerror = () => {
          cameraError.value = 'Không thể đọc dữ liệu ảnh chụp.';
          resolve(null);
        };
        img.src = e.target?.result as string;
      };
      reader.onerror = () => {
        cameraError.value = 'Lỗi khi đọc file ảnh.';
        resolve(null);
      };
      reader.readAsDataURL(file);
    });
  }

  function clearCapture() {
    capturedDataUrl.value = null;
  }

  function stopCamera() {
    if (activeStream) {
      for (const track of activeStream.getTracks()) {
        track.stop();
      }
      activeStream = null;
    }
    isCameraOpen.value = false;
  }

  onUnmounted(() => {
    stopCamera();
  });

  return {
    isCameraOpen,
    cameraError,
    capturedDataUrl,
    startCamera,
    captureFrame,
    processImageFile,
    clearCapture,
    stopCamera,
  };
}
