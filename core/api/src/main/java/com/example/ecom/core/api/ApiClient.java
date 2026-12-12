package com.example.ecom.core.api;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ===== HÀM GỌI API CHUNG CHO CẢ APP (≈ 1 instance axios dùng chung trong React) =====
 *
 *   api.get("/orders/5", null, parser, cb)                      GET, query trên URL (có thể null)
 *   api.post("/orders/5/cancel", ApiClient.json(...), parser, cb) POST JSON (body có thể null)
 *   api.upload("/categories", jsonData, files, parser, cb)      POST multipart: part "data" (JSON) + ảnh
 *   api.getAllPages("/orders", query, parser, cb)               tự đọc hết mọi trang (cursor)
 *
 * Tự lo cho mọi request:
 *  - Chạy ở background, trả kết quả về Main thread
 *  - Bóc envelope { success, message, data } và parse "data" thành model qua Parser
 *  - Token: AuthInterceptor gắn token, gặp 401 thì tự refresh + gọi lại (xem auth/AuthInterceptor)
 *  - Lỗi: cb.onError(message, status) với status theo HttpStatus
 *      401 = phiên hết hạn (đã refresh mà vẫn hỏng, app tự về Login), 403 = không có quyền
 */
public final class ApiClient {

    private static final String TAG = "ApiClient";
    private static volatile ApiClient instance;

    /** Chuyển "data" (JSONObject / JSONArray / số / chuỗi / null) thành model. */
    public interface Parser<T> {
        T parse(Object data) throws JSONException;
    }

    private final ApiTransport transport;
    private final ExecutorService executor = Executors.newFixedThreadPool(4);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private ApiClient(Context context) {
        this.transport = new HttpTransport(context);
    }

    public static ApiClient getInstance(Context context) {
        if (instance == null) {
            synchronized (ApiClient.class) {
                if (instance == null) instance = new ApiClient(context.getApplicationContext());
            }
        }
        return instance;
    }

    // ---------- Gọi API ----------

    public <T> void get(String path, Map<String, String> query, Parser<T> parser, ApiCallback<T> cb) {
        execute("GET", path, query, null, parser, cb);
    }

    public <T> void post(String path, JSONObject body, Parser<T> parser, ApiCallback<T> cb) {
        execute("POST", path, null, body != null ? new JsonBody(body) : null, parser, cb);
    }

    /** Backend nhận ảnh dạng multipart: part "data" là JSON, các part còn lại là file ảnh. */
    public <T> void upload(String path, JSONObject data, List<FilePart> files, Parser<T> parser, ApiCallback<T> cb) {
        execute("POST", path, null, MultipartBody.withJsonData(data.toString(), files), parser, cb);
    }

    /** Màn hình danh sách cần đủ dữ liệu: đọc lần lượt mọi trang theo cursor rồi trả 1 list. */
    public <T> void getAllPages(String path, Map<String, String> query,
                                Parser<List<T>> parser, ApiCallback<List<T>> cb) {
        Map<String, String> filters = query == null ? new HashMap<>() : new HashMap<>(query);
        filters.remove("page");
        filters.remove("cursor");
        filters.put("paginationType", "cursor");
        filters.putIfAbsent("size", "100");
        new PageLoader<>(path, filters, parser, cb).load(null);
    }

    // ---------- Tiện ích ----------

    /** Tạo JSON nhanh: json("phone", phone, "password", pass) -> {"phone":..., "password":...} */
    public static JSONObject json(Object... keyValues) {
        JSONObject obj = new JSONObject();
        try {
            for (int i = 0; i + 1 < keyValues.length; i += 2) {
                obj.put((String) keyValues[i], keyValues[i + 1]);
            }
        } catch (JSONException e) {
            throw new IllegalArgumentException(e);
        }
        return obj;
    }

    // ---------- Lõi ----------

    private <T> void execute(String method, String path, Map<String, String> query, RequestBody body,
                             Parser<T> parser, ApiCallback<T> cb) {
        executor.execute(() -> {
            RawResponse raw;
            try {
                raw = transport.execute(method, path, query, body);
            } catch (Exception e) {
                Log.e(TAG, "Network error: " + method + " " + path, e);
                fail(cb, HttpStatus.NETWORK_ERROR, null);
                return;
            }
            try {
                JSONObject envelope = new JSONObject(raw.body);
                String message = envelope.isNull("message") ? null : envelope.optString("message");
                boolean success = HttpStatus.isSuccess(raw.statusCode) && envelope.optBoolean("success", true);
                if (!success) {
                    fail(cb, raw.statusCode, message);
                    return;
                }
                Object data = envelope.isNull("data") ? null : envelope.get("data");
                T result = parser != null ? parser.parse(data) : null;
                mainHandler.post(() -> cb.onSuccess(result));
            } catch (JSONException e) {
                Log.e(TAG, "Parse error: " + method + " " + path + " (HTTP " + raw.statusCode + ")", e);
                if (HttpStatus.isSuccess(raw.statusCode)) fail(cb, HttpStatus.NETWORK_ERROR, "Dữ liệu trả về không hợp lệ");
                else fail(cb, raw.statusCode, null); // lỗi không có body JSON (vd. 403 của proxy)
            }
        });
    }

    private void fail(ApiCallback<?> cb, int status, String serverMessage) {
        String message = HttpStatus.message(status, serverMessage);
        mainHandler.post(() -> cb.onError(message, status));
    }

    /** Đọc tuần tự các trang { items, hasNext, nextCursor } cho tới hết. */
    private final class PageLoader<T> {
        private final String path;
        private final Map<String, String> filters;
        private final Parser<List<T>> parser;
        private final ApiCallback<List<T>> cb;
        private final List<T> items = new ArrayList<>();
        private final Set<String> seenCursors = new HashSet<>();

        PageLoader(String path, Map<String, String> filters, Parser<List<T>> parser, ApiCallback<List<T>> cb) {
            this.path = path;
            this.filters = filters;
            this.parser = parser;
            this.cb = cb;
        }

        void load(String cursor) {
            Map<String, String> params = new HashMap<>(filters);
            if (cursor != null) params.put("cursor", cursor);
            get(path, params, this::parsePage, new ApiCallback<Page<T>>() {
                @Override public void onSuccess(Page<T> page) {
                    items.addAll(page.items);
                    if (page.nextCursor == null) cb.onSuccess(items);
                    else load(page.nextCursor);
                }
                @Override public void onError(String message, int status) { cb.onError(message, status); }
            });
        }

        private Page<T> parsePage(Object data) throws JSONException {
            JSONObject page = Json.object(data);
            JSONArray rows = page.getJSONArray("items");
            String next = null;
            if (page.getBoolean("hasNext")) {
                next = page.getString("nextCursor");
                if (next.isEmpty() || !seenCursors.add(next)) throw new JSONException("Invalid pagination cursor");
            }
            return new Page<>(parser.parse(rows), next);
        }
    }

    private static final class Page<T> {
        final List<T> items;
        final String nextCursor;
        Page(List<T> items, String nextCursor) { this.items = items; this.nextCursor = nextCursor; }
    }
}
