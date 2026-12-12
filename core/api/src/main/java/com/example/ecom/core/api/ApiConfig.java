package com.example.ecom.core.api;

/**
 * App chỉ gọi 1 địa chỉ là gateway (cấu hình server.url trong local.properties,
 * xem core/api/build.gradle.kts). Gateway chia đường tới từng service:
 *  - BASE_URL              {server}/api/        backend Spring (đăng nhập, sản phẩm, đơn hàng…)
 *  - TRY_ON_BASE_URL       {server}/tryon/api/  tạo ảnh thử đồ (AI_create_img)
 *  - IMAGE_SEARCH_BASE_URL {server}/search/     tìm kiếm bằng ảnh (AI_search_img, POST search-img)
 */
public final class ApiConfig {

    private ApiConfig() {}

    public static final String BASE_URL = BuildConfig.BASE_URL;
    public static final String TRY_ON_BASE_URL = BuildConfig.TRY_ON_BASE_URL;
    public static final String IMAGE_SEARCH_BASE_URL = BuildConfig.IMAGE_SEARCH_BASE_URL;

    /** Thời gian timeout kết nối (15 giây). */
    public static final int TIMEOUT_MS = 15_000;
}
