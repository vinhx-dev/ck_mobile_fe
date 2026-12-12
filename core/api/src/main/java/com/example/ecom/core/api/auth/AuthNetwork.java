package com.example.ecom.core.api.auth;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.example.ecom.core.api.ApiConfig;
import com.example.ecom.core.data.TokenManager;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Bộ kết nối HTTP dùng chung cho cả app (ApiClient và AuthRepository đều đi qua đây),
 * nên mọi request đều được gắn token và tự refresh khi gặp 401.
 */
public final class AuthNetwork {

    private static AuthNetwork instance;

    public final OkHttpClient client;
    public final AuthService service;
    public final TokenManager tokens;

    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile Runnable sessionExpiredListener;

    public static synchronized AuthNetwork get(Context context) {
        if (instance == null) instance = new AuthNetwork(context.getApplicationContext());
        return instance;
    }

    /** Màn hình đang mở đăng ký để quay về Login khi phiên hết hạn (gọi trên Main thread). */
    public void setSessionExpiredListener(Runnable listener) {
        this.sessionExpiredListener = listener;
    }

    private AuthNetwork(Context context) {
        tokens = new TokenManager(context);

        OkHttpClient base = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .callTimeout(30, TimeUnit.SECONDS)
                .build();

        // Refresh chạy trên client "trần" (không có AuthInterceptor) để không tự gọi vòng chính nó.
        TokenRefresher refresher = new TokenRefresher(tokens,
                retrofit(base).create(AuthService.class), this::notifySessionExpired);

        HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
        logging.setLevel(HttpLoggingInterceptor.Level.BASIC);
        logging.redactHeader("Authorization");

        client = base.newBuilder()
                .addInterceptor(new AuthInterceptor(tokens, refresher))
                .addInterceptor(logging)
                .build();
        service = retrofit(client).create(AuthService.class);
    }

    private void notifySessionExpired() {
        main.post(() -> {
            Runnable listener = sessionExpiredListener;
            if (listener != null) listener.run();
        });
    }

    private static Retrofit retrofit(OkHttpClient client) {
        return new Retrofit.Builder()
                .baseUrl(ApiConfig.BASE_URL.replaceAll("/+$", "") + "/")
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build();
    }
}
