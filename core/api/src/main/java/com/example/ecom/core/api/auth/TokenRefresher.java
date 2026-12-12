package com.example.ecom.core.api.auth;

import com.example.ecom.core.api.HttpStatus;
import com.example.ecom.core.data.TokenManager;
import com.example.ecom.core.data.TokenStore;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import retrofit2.Response;

/**
 * Đổi refresh token lấy cặp token mới (POST /auth/refresh) và lưu lại.
 *
 * Nhiều request có thể cùng nhận 401 một lúc. Tất cả xếp hàng qua TokenManager.LOCK:
 * request đầu tiên refresh, các request sau thấy token đã đổi thì dùng luôn token mới.
 * Refresh token chỉ dùng được 1 lần nên tuyệt đối không gửi lại sau khi đã thất bại.
 */
public final class TokenRefresher {

    private final TokenStore tokens;
    private final AuthService refreshService;
    private final Runnable onSessionExpired;

    /**
     * @param refreshService Retrofit service chạy trên client KHÔNG có AuthInterceptor (tránh gọi vòng)
     * @param onSessionExpired chạy đúng 1 lần khi phiên đăng nhập kết thúc
     */
    public TokenRefresher(TokenStore tokens, AuthService refreshService, Runnable onSessionExpired) {
        this.tokens = tokens;
        this.refreshService = refreshService;
        this.onSessionExpired = onSessionExpired;
    }

    /**
     * @param expiredAccess access token vừa bị server trả 401
     * @return access token mới để gọi lại, hoặc null nếu phiên đã kết thúc
     */
    public String refresh(String expiredAccess) {
        synchronized (TokenManager.LOCK) {
            String access = tokens.getAccessToken();
            if (access == null) return null;                          // đã đăng xuất / phiên đã bị xoá
            if (!access.equals(expiredAccess)) return access;        // request khác vừa refresh xong

            String refresh = tokens.getRefreshToken();
            if (refresh == null) return endSession();

            Response<ApiResponse<AuthResponse>> result;
            try {
                result = refreshService.refresh(body(access, refresh)).execute();
            } catch (IOException e) {
                // Server có thể đã dùng mất refresh token trước khi đứt kết nối -> không thể thử lại.
                return endSession();
            }

            ApiResponse<AuthResponse> envelope = result.body();
            boolean valid = result.code() == HttpStatus.OK && envelope != null && envelope.success
                    && envelope.data != null && envelope.data.accessToken != null && envelope.data.refreshToken != null;
            if (!valid) return endSession(); // 401: refresh token hết hạn, 403: tài khoản bị khoá...

            AuthResponse fresh = envelope.data;
            tokens.save(fresh.accessToken, fresh.refreshToken, fresh.user != null ? fresh.user : tokens.getUser());
            return fresh.accessToken;
        }
    }

    /** Token mới vẫn bị 401: phiên không còn dùng được. Chỉ xoá nếu chưa ai thay token khác. */
    public void expire(String rejectedAccess) {
        synchronized (TokenManager.LOCK) {
            if (rejectedAccess.equals(tokens.getAccessToken())) endSession();
        }
    }

    private String endSession() {
        tokens.clear();
        onSessionExpired.run();
        return null;
    }

    private static Map<String, String> body(String access, String refresh) {
        Map<String, String> body = new HashMap<>();
        body.put("accessToken", access);
        body.put("refreshToken", refresh);
        return body;
    }
}
