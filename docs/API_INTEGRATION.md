# Kết nối Android với backend

Contract hiện tại theo `vinhx-dev/cuoi_ki_mobile_be`, nhánh `main`, commit
`f8cbcad` (03/12/2026). Backend dùng JDK 25, PostgreSQL và tiền tố `/api`.

## Địa chỉ server

Đặt trong `local.properties` rồi build lại app:

```properties
api.baseUrl=http://10.0.2.2:8080/api/
```

`10.0.2.2` là máy tính chạy backend khi dùng emulator. Với điện thoại USB,
dùng `http://localhost:8080/api/` và chạy `adb reverse tcp:8080 tcp:8080`.
Giá trị được đọc bởi `core/api/build.gradle.kts` và sinh vào `BuildConfig.BASE_URL`.

## Các lời gọi đang dùng

Màn hình gọi ViewModel, ViewModel gọi API hoặc repository. `ApiClient` và
Retrofit xác thực dùng chung OkHttp client, token và cơ chế refresh.
Các API nghiệp vụ gọi server thật qua `requestStrict`, `getAllPages` hoặc
`uploadJsonStrict`. Trang chủ có bộ sản phẩm mẫu được gắn nhãn khi lỗi kết nối.

| Chức năng | Endpoint |
|---|---|
| Xác thực | `POST /auth/register`, `/auth/verify-otp`, `/auth/resend-otp`, `/auth/login`, `/auth/refresh`, `/auth/logout`; `GET /auth/me` |
| Danh mục | `GET /categories` |
| Danh sách, tìm kiếm | `GET /products/search?keyword=...&categoryIds=1,2` |
| Chi tiết sản phẩm | `GET /products/details/{id}` |
| Giỏ hàng | `GET /cart`; `POST /cart/items`, `/cart/items/{id}/update`, `/cart/items/{id}/delete`, `/cart/clear` |
| Mua ngay, thanh toán giỏ | `POST /orders`, `/orders/checkout` |
| Đơn của tôi | `GET /orders`, `/orders/{id}`; `POST /orders/{id}/cancel` |
| Thống kê cá nhân | `GET /users/me/stats` |
| Quản trị sản phẩm | `POST /products`, `/products/{id}/update`, `/products/{id}/delete` |
| Quản trị đơn | `GET /admin/orders`, `/admin/orders/{id}`; `POST /admin/orders/{id}/status` |
| Quản trị người dùng | `GET /admin/users`, `/admin/users/{id}`; `POST /admin/users/{id}/status` |
| Thống kê quản trị | `GET /admin/stats/dashboard`, `/admin/stats/top-products`, `/admin/stats/categories` |

Các endpoint cần đăng nhập nhận `Authorization: Bearer <accessToken>`.
Admin cần `ROLE_ADMIN`; khách dùng `ROLE_USER`. Response có dạng
`{ "success": true, "message": "OK", "data": ... }`.
Refresh gửi cả access token và refresh token; chỉ một request thực hiện refresh
khi nhiều request cùng nhận 401. Token mới được lưu theo cặp.

## Phân trang

Danh sách sản phẩm, đơn và người dùng trả object trong `data`, gồm `items`,
`hasNext` và thông tin phân trang. `ApiClient.getAllPages` dùng cursor,
mặc định 100 mục/trang, giữ bộ lọc khi lấy trang tiếp và dừng khi `hasNext=false`.
Các màn hiện tại nhận danh sách tổng hợp nên vẫn tìm/lọc được toàn bộ kết quả.
Cursor thiếu hoặc lặp lại được báo là dữ liệu không hợp lệ.

Danh mục, giỏ hàng và thống kê vẫn đọc cấu trúc riêng, không dùng phân trang.
Search chỉ trả thông tin tóm tắt; trang quản trị lấy thêm chi tiết để có tồn kho,
danh mục và size, tối đa bốn request chi tiết đồng thời.

## Ảnh sản phẩm

Form chuẩn hóa ảnh đã chọn để xem trước. Khi lưu ảnh mới, `AdminApi.saveProduct`
chuyển dữ liệu ảnh thành file nhị phân rồi gọi `uploadJsonStrict`:

- Part `data`: JSON, có `Content-Type: application/json; charset=UTF-8`.
- Part `image`: file PNG/JPEG với MIME tương ứng.

Backend upload lên Cloudinary và trả URL ảnh. Form hiện chuẩn hóa ảnh xuống
tối đa 1600 pixel và 2 MiB; backend cho phép file tối đa 10 MB.
Ảnh không đổi thì bỏ trường `image`, xóa ảnh thì gửi `image=""` bằng JSON.
Ảnh cũ và URL mới đều được hiển thị bởi `InlineImageLoader`.

Backend cần ba biến `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`,
`CLOUDINARY_API_SECRET` trong `.env`, rồi khởi động lại để nạp cấu hình.
Backend bán hàng hiện tại không cung cấp `/try-on`. Nút thử đồ trong chi tiết
sản phẩm gọi dịch vụ Python độc lập tại `http://10.0.2.2:8081/api/try-on`, gửi
hai file `person` (JPEG) và `garment` (PNG từ ảnh sản phẩm). Đổi địa chỉ qua
`tryOn.baseUrl` trong `local.properties`, rồi build lại app. URL và khóa Colab
đặt trong `.env` của dịch vụ Python; app không gửi Bearer token bán hàng sang
dịch vụ này. Xem cách chạy dịch vụ trong [README](../README.md#thử-đồ-bằng-ảnh).

## Build và kiểm tra

```powershell
.\gradlew.bat :core:api:testDebugUnitTest :app:assembleDebug --offline --console=plain
.\gradlew.bat :app:assembleDebugAndroidTest '-PsmokeTestRunner=com.example.ecom.MinhFeaturesIntegrationTest' --offline --console=plain
```

Unit test kiểm tra refresh token đồng thời, giữ header multipart, byte ảnh và
không gửi lặp thao tác đặt hàng khi lỗi kết nối. Runner tích hợp khách kiểm tra
phân trang nhiều trang, bộ lọc, giỏ hàng, mua ngay/checkout, hủy đơn và thống kê.
`AdminIntegrationSmokeTest` kiểm tra danh sách, CRUD, phân quyền và giao diện admin.
Kiểm tra live tạo dữ liệu riêng rồi dọn sau khi chạy. Ảnh URL của fixture HTTP
cục bộ xác minh tải/hiển thị ảnh; kiểm tra này không xác nhận upload Cloudinary.
