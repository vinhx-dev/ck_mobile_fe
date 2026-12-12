package com.example.ecom.core.api;

import java.util.Map;

/**
 * Lớp "vận chuyển" request, chạy trên background thread. Cài đặt: HttpTransport (OkHttp).
 * Token không truyền ở đây: AuthInterceptor của OkHttp tự gắn và tự refresh.
 */
public interface ApiTransport {
    /** @param body JsonBody, MultipartBody hoặc null (không có body) */
    RawResponse execute(String method, String path, Map<String, String> query, RequestBody body) throws Exception;
}
