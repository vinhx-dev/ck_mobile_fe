# Ảnh PNG/JPG riêng cho thử đồ

Luồng Colab/ngrok hiện tại và hướng dẫn chạy mới nằm ở [THU_DO_COLAB.md](THU_DO_COLAB.md). Các kết quả kiểm chứng dịch vụ AI local dưới đây là lịch sử triển khai trước, không phải kiểm thử Colab hiện tại. Backend hiện yêu cầu thêm `TRY_ON_API_TOKEN`; token phải được cấu hình trong `.env` trước khi chạy.

Android: `D:\Mobie\cuoi_ki_mobile`. Spring Boot: `D:\Mobie\cuoi_ki_mobile_be`.

## Hoạt động

Admin chọn ảnh chính như trước và chọn thêm **Ảnh dùng để thử đồ**. Phần ảnh thử đồ chỉ hiện trạng thái và các nút chọn/đổi/xóa, không có ảnh xem trước. Bộ chọn dùng `OpenDocument`, nhận `image/png` và `image/jpeg`; đọc và mã hóa Base64 trên executor, giữ nguyên byte ảnh, metadata và alpha của PNG. Saved state chỉ chứa URI và cờ thao tác.

`products.try_on_image` là cột `TEXT` nullable, chứa `data:image/png;base64,...` hoặc `data:image/jpeg;base64,...`, tách khỏi `image` và `for_ai`. Chấp nhận JPG/PNG nền trắng và PNG nền trong suốt; app và backend giữ nguyên byte ảnh, không tách nền. Giới hạn: 2 MiB, 4096 mỗi chiều, 16 triệu pixel. Backend đọc nội dung ảnh thực, từ chối MIME khai báo sai, ảnh hoàn toàn trong suốt và dữ liệu không giải mã được.

POST `/api/products` và PUT `/api/products/{id}` nhận thêm `tryOnImage`:

| Giá trị | Kết quả |
| --- | --- |
| Bỏ trường hoặc `null` | Giữ nguyên; sản phẩm mới chưa có ảnh |
| `""` | Xóa ảnh thử đồ |
| PNG/JPG Base64 hợp lệ | Thay ảnh thử đồ |

DTO chi tiết công khai và admin trả `hasTryOnImage`; không trả `tryOnImage`. Ảnh sản phẩm thông thường vẫn nằm ở `image`.

Android gửi POST `/api/try-on`, dùng bearer/refresh token hiện có, với đúng hai trường multipart: `person` và `productId`. Ảnh người được định hướng theo EXIF khi đọc và mã hóa JPEG ở luồng nền; ảnh sản phẩm trên màn hình chỉ phục vụ xem trước. Tải ảnh xem trước thất bại không chặn thử đồ khi đã có productId và ảnh người hợp lệ.

Controller Spring mapping `/try-on` vì context path đã là `/api`. Backend tra sản phẩm, kiểm tra và giải mã ảnh trong `try_on_image`, gửi multipart `person` và `garment` tới FastAPI. Phần `garment` dùng đúng MIME và filename (`garment.png` hoặc `garment.jpg`) theo nội dung ảnh. Không giữ transaction CSDL trong lúc AI xử lý. Không lưu ảnh người vào sản phẩm. Nếu thiếu ảnh, trả HTTP 400 với thông báo **Sản phẩm này chưa có ảnh dùng để thử đồ**.

FastAPI trả ảnh nhị phân `image/png`; backend kiểm tra kết quả, trả nguyên byte với `Cache-Control: no-store`. Android hiện tiến trình, khóa tạo lại/đổi ảnh khi đang xử lý, hiển thị bitmap AI hoặc thông báo lỗi. Không có kết quả thay thế khi AI lỗi.

## Chạy

1. Trong `D:\Mobie\cuoi_ki_mobile_be\Ai_taoanh`, dùng môi trường `.venv` đã cài theo `README_TRYON.md`, đủ mã nguồn DM-VTON, CUDA/CuPy và hai checkpoint warp/gen:

   ```powershell
   .\.venv\Scripts\python.exe -m uvicorn tryon_api:app --host 127.0.0.1 --port 8000
   ```

   GET `http://127.0.0.1:8000/health` phải trả 200 và `model_ready: true`. Nếu trả 503, đọc `error.message` để biết thiếu checkpoint, dependency hoặc lỗi CUDA.

2. Trong terminal backend, cấu hình **URL đầy đủ** trước khi chạy:

   ```powershell
   $env:TRY_ON_AI_URL = 'http://127.0.0.1:8000/api/try-on'
   $env:TRY_ON_AI_TIMEOUT = '180s'
   .\run-local.ps1
   ```

   Có thể lưu hai biến này vào `.env` mà `run-local.ps1` đang đọc. Nếu URL trống, backend trả 503 kèm hướng dẫn cấu hình. Backend chỉ gọi URL cấu hình, không tự chọn ảnh chính làm trang phục.

3. CSDL phát triển dùng `spring.jpa.hibernate.ddl-auto=update`: khởi động backend tự thêm cột nullable và giữ sản phẩm cũ. Nếu môi trường dùng `validate`/`none`, chạy `database/migrations/20261128_try_on_image.sql` trước. Không cần chạy SQL này lại trên CSDL phát triển đã khởi động thành công.

4. Android mặc định gọi `http://10.0.2.2:8080/api/` trên emulator. Nếu dùng máy thật, đặt `api.baseUrl` trong `local.properties` theo hướng dẫn dự án rồi build:

   ```powershell
   .\gradlew.bat :app:assembleDebug --offline --console=plain
   ```

## File triển khai

Trong Android:

- `feature/admin/src/main/java/com/example/ecom/feature/admin/data/AdminProduct.java`
- `feature/admin/src/main/java/com/example/ecom/feature/admin/fragments/AdminProductFormFragment.java`
- `feature/admin/src/main/java/com/example/ecom/feature/admin/utils/AdminTryOnImageEncoder.java`
- `feature/admin/src/main/res/layout/fragment_admin_product_form.xml`
- `feature/admin/src/main/res/values/admin_try_on_strings.xml`
- `feature/product/src/main/java/com/example/ecom/feature/product/tryon/TryOnApi.java`
- `feature/product/src/main/java/com/example/ecom/feature/product/tryon/VirtualTryOnViewModel.java`
- `feature/product/src/main/java/com/example/ecom/feature/product/tryon/VirtualTryOnFragment.java`
- `feature/product/src/main/java/com/example/ecom/feature/product/tryon/TryOnImages.java`
- `feature/product/src/main/res/layout/fragment_virtual_try_on.xml`
- `feature/product/src/main/res/values/try_on_strings.xml`
- `app/src/androidTest/java/com/example/ecom/TryOnImageIntegrationTest.java`
- `app/src/androidTest/java/com/example/ecom/VirtualTryOnSmokeTest.java`: cập nhật kiểm tra mẫu cục bộ theo quy tắc chỉ productId thật mới gọi backend.

Luồng `AdminApi`, `ProductDetailFragment`, `AppRouter` và ảnh chính hiện có được tái sử dụng.

Trong Spring Boot:

- `src/main/java/com/example/ecom/backend/entity/product/Product.java`
- `src/main/java/com/example/ecom/backend/dto/product/request/ProductRequest.java`
- `src/main/java/com/example/ecom/backend/dto/product/response/ProductResponse.java`
- `src/main/java/com/example/ecom/backend/dto/product/response/ProductDetailResponse.java`
- `src/main/java/com/example/ecom/backend/service/product/impl/ProductServiceImpl.java`
- `src/main/java/com/example/ecom/backend/util/Base64Image.java`
- `src/main/java/com/example/ecom/backend/controller/tryon/TryOnController.java`
- `src/main/java/com/example/ecom/backend/service/tryon/TryOnService.java`
- `src/main/java/com/example/ecom/backend/service/tryon/TryOnAiClient.java`
- `src/main/resources/application.properties` và `application.properties.example`
- `database/migrations/20261128_try_on_image.sql`
- `src/test/java/com/example/ecom/backend/tryon/TryOnContractTest.java`

FastAPI đã có sẵn hợp đồng `/api/try-on` nhận `person`/`garment`; phiên triển khai này tái sử dụng dịch vụ đó.

## Kiểm chứng

- Android `assembleDebug` và `assembleDebugAndroidTest`: thành công.
- Backend JDK 25, `mvnw.cmd -o test`: 17 test qua, gồm 9 test ảnh và 8 test hợp đồng thử đồ; xác nhận JPG/PNG được lưu và gửi multipart nguyên byte, đúng MIME và filename.
- `AdminTryOnImageEncoderTest` trên emulator: JPG nền trắng, PNG RGB nền trắng, PNG RGBA nền trắng và PNG nền trong suốt đều được giữ nguyên byte và MIME; vẫn từ chối ảnh hoàn toàn trong suốt, dữ liệu không phải JPEG/PNG và ảnh quá 2 MiB.
- FastAPI: 11 test qua trong `.venv`; các trường hợp mô hình không sẵn sàng được kiểm tra bằng fixture, không giả ảnh trong luồng ứng dụng.
- Kiểm thử HTTP/PostgreSQL thật: đăng nhập tài khoản admin tạm, POST sản phẩm với hai ảnh, kiểm tra kiểu cột `text` và SHA-256 PNG sau giải mã; bỏ trường/null giữ ảnh; đổi PNG; xóa; kiểm tra API không lộ Base64; yêu cầu không xác thực trả 401; thiếu PNG trả đúng thông báo.
- HTTP test nhận trực tiếp multipart ở đầu AI và so sánh byte phần `garment` với PNG lấy từ sản phẩm, khác ảnh chính. Kết quả AI trả về được so sánh nguyên byte.
- Emulator Android API 29 (kết quả trước khi bổ sung ảnh nền trắng): chọn ảnh qua luồng `OpenDocument`, tạo/mở lại form, hủy chọn, sửa giá, đổi/xóa PNG, từ chối ảnh nền đặc và ảnh rỗng; tái tạo Activity giữ lựa chọn; khóa bấm lặp; gọi backend/AI thật và nhận ảnh PNG `192×256`.
- Tài khoản, sản phẩm và ảnh MediaStore kiểm thử được xóa; phiên ứng dụng trước kiểm thử được khôi phục.

Artifact cục bộ trong `build/qa/`: `tryon-integration-report.txt`, `tryon-image-status.png`, `tryon-live-ai-result.png` và `tryon-ai-result-screen.png` (khi kiểm thử hiển thị ảnh AI thành công). Driver tái chạy `tryon_live_check.py` dùng JDK 25, JDBC/BCrypt từ Maven cache, Pillow, PostgreSQL cục bộ và backend đang chạy; thêm `--android` để cài APK kiểm thử và chạy trên emulator. Driver/tài khoản hỗ trợ chỉ dùng cho kiểm chứng cục bộ, không thuộc luồng ứng dụng.

Ảnh kiểm thử là hình tổng hợp, dùng xác minh đường truyền và hiển thị; chưa đánh giá độ chính xác/thẩm mỹ với ảnh người và quần áo thực tế, máy Android vật lý hoặc môi trường triển khai từ xa.
