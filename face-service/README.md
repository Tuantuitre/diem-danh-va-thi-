# Dịch vụ Xác thực Khuôn mặt Cục bộ (`face-service`) — Đợt R11

Dịch vụ Python FastAPI chạy cục bộ trên `127.0.0.1:8099` (CPU), phục vụ trích xuất đặc trưng khuôn mặt 512 chiều (`float32` L2-normalized) cho Spring Boot backend.

## Quy tắc quyền riêng tư (Bắt buộc)
1. Dịch vụ chỉ lắng nghe trên `127.0.0.1:8099`, xác thực với Spring Boot qua header `X-Face-Secret`.
2. Ảnh gửi lên `/embed` chỉ được giải mã và xử lý **trên RAM**, tuyệt đối không ghi xuống đĩa.
3. Để nâng độ chính xác nhận diện với mô hình MobileFaceNet/InsightFace ONNX, đặt file `w600k_mbf.onnx` vào thư mục `face-service/models/w600k_mbf.onnx`.

## Khởi chạy nhanh
- Windows: chạy `run-face-service.bat` ở thư mục gốc dự án.
- Linux / macOS: chạy `./run-face-service.sh`.
