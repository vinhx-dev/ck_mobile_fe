package com.example.ecom.feature.product.search;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.api.ApiConfig;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import okhttp3.*;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Gọi THẲNG service tìm kiếm bằng ảnh (AI_search_img), không qua backend:
 *   POST {IMAGE_SEARCH_BASE_URL}search-img   body {"img": "<base64 JPEG>"}   ->   {"ids": [3, 8, 1]}
 * ids đã xếp theo độ giống giảm dần (chỉ gồm sản phẩm giống > 0.90).
 */
public final class ImageSearchApi {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** Cạnh dài tối đa khi gửi ảnh: CLIP chỉ dùng 224px nên gửi 640px là đủ, nhẹ mạng. */
    private static final int MAX_SIDE = 640;
    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build();
    private volatile Call call;

    public void search(Bitmap image, ApiCallback<List<Integer>> cb) {
        IO.execute(() -> {
            try {
                Bitmap scaled = scale(image);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, out);
                String body = new JSONObject().put("img", Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)).toString();
                Request request = new Request.Builder()
                        .url(ApiConfig.IMAGE_SEARCH_BASE_URL + "search-img")
                        .post(RequestBody.create(body, MediaType.get("application/json")))
                        .build();
                call = client.newCall(request);
                try (Response response = call.execute()) {
                    String text = response.body() == null ? "" : response.body().string();
                    if (!response.isSuccessful()) {
                        String detail = new JSONObject(text.isEmpty() ? "{}" : text).optString("detail", "");
                        post(() -> cb.onError(detail.isEmpty() ? "Không tìm được bằng ảnh này (lỗi " + response.code() + ")" : detail, response.code()));
                        return;
                    }
                    JSONArray ids = new JSONObject(text).optJSONArray("ids");
                    List<Integer> result = new ArrayList<>();
                    if (ids != null) for (int i = 0; i < ids.length(); i++) result.add(ids.getInt(i));
                    post(() -> cb.onSuccess(result));
                }
            } catch (java.io.IOException e) {
                if (call != null && call.isCanceled()) return;
                post(() -> cb.onError("Không kết nối được dịch vụ tìm kiếm bằng ảnh", 0));
            } catch (Exception e) {
                post(() -> cb.onError("Ảnh không hợp lệ", 400));
            }
        });
    }

    public void cancel() {
        Call c = call;
        if (c != null) c.cancel();
    }

    private static Bitmap scale(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight(), max = Math.max(w, h);
        if (max <= MAX_SIDE) return b;
        float k = MAX_SIDE / (float) max;
        return Bitmap.createScaledBitmap(b, Math.round(w * k), Math.round(h * k), true);
    }

    private static void post(Runnable r) { MAIN.post(r); }
}
