# Thử đồ Android → Spring Boot → Colab

Android: `D:\Mobie\cuoi_ki_mobile`. Backend: `D:\Mobie\cuoi_ki_mobile_be`.

## Hợp đồng đã nối

- Nút **Thử đồ** trên chi tiết sản phẩm truyền `productId` qua navigation hiện có.
- Màn hình Java dùng `ActivityResultContracts.OpenDocument` cho JPG/PNG, xem trước ảnh, đổi ảnh và thử lại. Kiểm tra **file gốc tối đa 10 MiB** trước khi giải mã; ảnh xem trước được định hướng theo EXIF và thu nhỏ trước khi mã hóa JPEG để tải lên.
- Android gọi **Spring Boot** tại `ApiConfig.BASE_URL + /try-on`, gửi multipart `person` (file) và `productId` (text). Dùng `AuthNetwork` + `AuthInterceptor` (401 thì tự refresh rồi gọi lại) để gửi JWT. Không có khóa Colab trong Android.
- Backend mapping `/try-on`; `server.servlet.context-path=/api` đã cung cấp tiền tố. URL ngoài là **POST `/api/try-on`**, không phải `/api/api/try-on`.
- `TryOnService` lấy đúng `product.tryOnImage`, kiểm tra PNG/JPG Base64 và giải mã thành byte ảnh gốc. Không lấy ảnh chính làm ảnh áo thay thế. Transaction DB kết thúc trước khi chờ AI.
- `TryOnAiClient` gửi multipart **`person` + `garment`** tới URL Colab đầy đủ; `garment` có filename `garment.png` hoặc `garment.jpg` và MIME tương ứng `image/png` hoặc `image/jpeg` theo nội dung ảnh. Header **`X-API-Key`** lấy từ `TRY_ON_API_TOKEN` của backend; không ghi khóa vào log.
- Colab trả PNG nhị phân. Backend kiểm tra rồi trả nguyên byte với `Content-Type: image/png`, `Cache-Control: no-store`. Android đọc `ResponseBody`, xác minh PNG rồi giải mã bitmap trên executor và hiển thị ở luồng giao diện. Không tạo kết quả thay thế nếu AI lỗi.
- Trong khi tạo ảnh, khóa nút gửi/đổi ảnh và hiện tiến trình; khi có lỗi, hiện thông báo và cho thử lại. Timeout Colab mặc định 180 giây; Android read timeout 210 giây, tổng thời gian gọi 240 giây.

## Chạy lần lượt

1. **Khởi động notebook Colab bằng GPU**, đặt secret `TRY_ON_API_TOKEN` theo cấu hình notebook, chạy model/API và mở ngrok. Giữ phiên Colab hoạt động.
2. Chờ GET `https://crushing-wreath-rebuttal.ngrok-free.dev/health` trả HTTP 200 và `model_ready: true`. Nếu ngrok đổi địa chỉ, dùng địa chỉ mới cho các bước tiếp theo. Ngày 30/11/2026 endpoint này đã trả `status: ready`, GPU `Tesla T4`.
3. Mở **`D:\Mobie\cuoi_ki_mobile_be\.env`**, giữ các mục khác, cập nhật:

   ```dotenv
   TRY_ON_AI_URL=https://crushing-wreath-rebuttal.ngrok-free.dev/api/try-on
   TRY_ON_AI_TIMEOUT=180s
   TRY_ON_API_TOKEN=
   ```

   **Bạn cần tự điền token vào dòng cuối, đúng bằng Colab Secrets.** Token hiện để trống vì dự án chưa có giá trị này. Không dùng chuỗi mô tả làm khóa; không thêm khóa vào Android/Git. `application.properties` và bản `.example` đã ánh xạ `app.try-on.api-token=${TRY_ON_API_TOKEN:}`.
4. Dừng phiên Spring Boot cũ nếu đang chạy. Mở PowerShell tại backend và chạy:

   ```powershell
   cd D:\Mobie\cuoi_ki_mobile_be
   .\run-local.ps1
   ```

   Script hiện có đọc `.env` trước khi chạy Maven. Khởi động lại sau mỗi lần đổi URL/token.
5. Cấu hình kết nối Android:

   - **Emulator**: mặc định hiện tại là `http://10.0.2.2:8080/api/`. Backend mặc định cổng 8080; nếu đổi `PORT`, sửa cổng Android tương ứng.
   - **Điện thoại thật**: laptop và điện thoại cùng LAN/Wi-Fi. Đặt `api.baseUrl=http://<IP-LAN-laptop>:8080/api/` trong `local.properties`, cho phép truy cập cổng backend trong Windows Firewall nếu cần rồi build/cài lại app.
   - Giữ `BASE_URL` trỏ tới Spring Boot. Link ngrok chỉ nằm ở backend.

6. Mở app → **đăng nhập** → chọn sản phẩm đã có `tryOnImage` → **Thử đồ** → chọn ảnh JPG/PNG tối đa 10 MiB → **Tạo ảnh thử đồ**. Chọn **Đổi ảnh** để thử ảnh khác. Admin có thể thêm ảnh PNG/JPG dùng để thử đồ theo [THU_DO_ANH_PNG.md](THU_DO_ANH_PNG.md).

## Thông báo lỗi

| Tình huống | Kết quả |
| --- | --- |
| Chưa chọn ảnh | Nút tạo ảnh chưa bật, màn hình hướng dẫn chọn ảnh |
| Chưa đăng nhập / JWT hết hạn không refresh được | Yêu cầu đăng nhập lại theo cơ chế hiện có |
| Ảnh gốc quá 10 MiB / định dạng khác JPG/PNG | Từ chối trên Android, hiện lý do; backend cũng kiểm tra giới hạn |
| Sản phẩm thiếu `tryOnImage` | HTTP 400: `Sản phẩm này chưa có ảnh dùng để thử đồ` |
| Chưa cấu hình URL/token | HTTP 503 với tên biến cấu hình cần nhập |
| Sai khóa Colab, upstream 401/403 | Backend trả 502 và yêu cầu kiểm tra token; giữ JWT Android |
| Colab/ngrok ngắt kết nối hoặc chưa sẵn sàng | 502/503, báo kiểm tra Colab/ngrok hoặc hiện thông báo của model |
| Chờ Colab quá lâu | HTTP 504; Android hiện lỗi và cho thử lại |
| HTTP thành công nhưng dữ liệu không phải PNG hợp lệ | Báo lỗi; không hiển thị ảnh giả |

## Kiểm chứng phiên này

- Android: `:app:assembleDebug`, `:app:assembleDebugAndroidTest`, `:core:api:testDebugUnitTest` đã thành công; **6 unit test qua** (JWT/refresh và bảo toàn header cho PNG/multipart).
- Backend: JDK 25, `mvnw.cmd -o test`: **16 test qua**, gồm 7 test hợp đồng thử đồ và 9 test Base64.
- Test backend dùng HTTP server cục bộ kiểm tra `X-API-Key`, tên multipart, byte PNG lấy từ `tryOnImage`, phản hồi controller, sai khóa, mất kết nối và timeout. Đây là fixture kiểm thử, không phải Colab.
- Emulator API 29: `TryOnNetworkContractTest` đã qua; thực thi mã upload và đọc `ResponseBody` của Android với transport fixture để kiểm tra JWT, multipart, PNG, xử lý nền, khóa nút, thử lại, chưa đăng nhập, PNG lỗi và giới hạn file gốc 10 MiB.
- `VirtualTryOnSmokeTest`: **8 tình huống giao diện qua**, gồm nút chi tiết/bảng chọn size truyền đúng productId, chọn/đổi/hủy ảnh, giữ ảnh khi tạo lại Activity, xem ảnh lớn và không gửi sản phẩm mẫu cục bộ lên backend.
- **Chưa kiểm thử tạo ảnh thật qua Colab trong phiên này vì token chưa được nhập.** `/health` sẵn sàng không chứng minh yêu cầu tạo ảnh đã thành công.

Lệnh build từ thư mục Android:

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :core:api:testDebugUnitTest --offline --console=plain
```

Các file chỉnh trong lần nối Colab: Android `TryOnApi`, `TryOnImages`, `VirtualTryOnViewModel`, `VirtualTryOnFragment`, `AuthInterceptor`, `try_on_strings.xml`; test `AuthInterceptorTest`, `TryOnNetworkContractTest`. Backend `TryOnAiClient`, `TryOnController`, `GlobalExceptionHandler`, `TryOnContractTest`, `application.properties`, `application.properties.example`, `.env`. `TryOnService`, màn hình/navigation và cấu hình mạng chung được tái sử dụng.
