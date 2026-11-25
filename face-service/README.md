# Dịch vụ Xác thực Khuôn mặt Cục bộ (`face-service`) — Đợt R11 (cập nhật 2026-11-25)

Dịch vụ Python FastAPI chạy cục bộ trên `127.0.0.1:8099` (CPU), phục vụ kiểm tra chất lượng ảnh (cân bằng sáng CLAHE, vị trí khuôn mặt trung tâm khung hình) và trích xuất đặc trưng khuôn mặt 512 chiều (`float32` L2-normalized) cho Spring Boot backend.

## Quy tắc quyền riêng tư & Giao thức kỹ thuật
1. Dịch vụ chỉ lắng nghe trên loopback `127.0.0.1:8099`, xác thực nội bộ với Spring Boot qua header `X-Face-Secret`.
2. Ảnh gửi lên `/embed` (multipart) hoặc `/embed-base64` (JSON Base64 qua **HTTP/1.1** từ `FaceClient.java`) chỉ được giải mã và xử lý **trên RAM**, tuyệt đối không ghi ảnh xuống đĩa.
3. Ngưỡng so khớp cosine similarity mặc định ở backend: `app.face.match-threshold=0.55`.
4. Nếu có file `face-service/models/w600k_mbf.onnx`, dịch vụ dùng MobileFaceNet/InsightFace ONNX (`onnxLoaded: true` trên `/health`). Nếu chưa chép file ONNX khi sang máy mới, dịch vụ tự động chuyển sang bộ trích xuất dự phòng `DCT + HOG` 512 chiều để không làm gián đoạn điểm danh/thi.

## Khởi chạy nhanh
- Windows: chạy `run-face-service.bat` ở thư mục gốc dự án (hoặc tự động bật kèm khi chạy `run-tunnel.bat`).
- Linux / macOS: chạy `./run-face-service.sh`.
