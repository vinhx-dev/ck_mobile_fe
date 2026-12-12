package com.example.ecom.core.api.auth;

import com.example.ecom.core.api.HttpStatus;
import com.example.ecom.core.data.TokenStore;

import java.io.IOException;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Chạy quanh MỌI request gửi tới backend:
 *   1. Gắn header Accept và "Authorization: Bearer <accessToken>"
 *   2. Đọc status trả về:
 *      - 401 -> access token hết hạn: refresh, lưu token mới rồi GỌI LẠI request đó 1 lần
 *      - 403 -> không có quyền: trả nguyên lỗi cho màn hình, giữ phiên đăng nhập
 *      - còn lại -> trả về bình thường
 */
public final class AuthInterceptor implements Interceptor {

    private final TokenStore tokens;
    private final TokenRefresher refresher;

    public AuthInterceptor(TokenStore tokens, TokenRefresher refresher) {
        this.tokens = tokens;
        this.refresher = refresher;
    }

    /** Các API đăng nhập / đăng ký / refresh không cần token, và 401 của chúng không phải "hết hạn". */
    public static boolean requiresAuth(Request request) {
        String path = request.url().encodedPath();
        return !(path.endsWith("/auth/login") || path.endsWith("/auth/register")
                || path.endsWith("/auth/verify-otp") || path.endsWith("/auth/resend-otp")
                || path.endsWith("/auth/refresh"));
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request request = withDefaultHeaders(chain.request());
        if (!requiresAuth(request)) return chain.proceed(request);

        String token = tokens.getAccessToken();
        Response response = chain.proceed(withToken(request, token));

        switch (response.code()) {
            case HttpStatus.UNAUTHORIZED:
                return retryWithFreshToken(chain, request, token, response);
            case HttpStatus.FORBIDDEN: // token còn hạn nhưng không đủ quyền -> không refresh
            default:
                return response;
        }
    }

    private Response retryWithFreshToken(Chain chain, Request request, String expired, Response unauthorized)
            throws IOException {
        if (expired == null) return unauthorized; // chưa đăng nhập thì không có gì để refresh

        String fresh = refresher.refresh(expired);
        if (fresh == null) return unauthorized;   // refresh thất bại, phiên đã kết thúc

        unauthorized.close();
        Response retried = chain.proceed(withToken(request, fresh));
        if (retried.code() == HttpStatus.UNAUTHORIZED) refresher.expire(fresh);
        return retried;
    }

    private static Request withToken(Request request, String token) {
        if (token == null) return request;
        return request.newBuilder().header("Authorization", "Bearer " + token).build();
    }

    private static Request withDefaultHeaders(Request request) {
        Request.Builder builder = request.newBuilder();
        if (request.header("Accept") == null) builder.header("Accept", "application/json");
        MediaType type = request.body() == null ? null : request.body().contentType();
        if (type == null || "json".equals(type.subtype())) builder.header("Content-Type", "application/json");
        return builder.build();
    }
}
