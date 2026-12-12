package com.example.ecom.feature.admin.data;

import android.content.Context;
import com.example.ecom.core.api.*;
import org.json.*;
import java.util.*;

/** Toàn bộ API của trang quản trị. Token / refresh / lỗi 401-403 do ApiClient lo. */
public final class AdminApi {
    private final ApiClient api;
    public AdminApi(Context context) { api = ApiClient.getInstance(context); }
    public void products(ApiCallback<List<AdminProduct>> cb) {
        api.getAllPages("/products/search", null,
                d -> Json.list(d, j -> j.getLong("id")), new ApiCallback<List<Long>>() {
                    @Override public void onSuccess(List<Long> ids) { loadProductDetails(ids, cb); }
                    @Override public void onError(String message, int code) { cb.onError(message, code); }
                });
    }
    /** Search returns summaries; inventory, category and sizes come from detail. */
    private void loadProductDetails(List<Long> ids, ApiCallback<List<AdminProduct>> cb) {
        if (ids.isEmpty()) { cb.onSuccess(Collections.emptyList()); return; }
        class Loader {
            final List<AdminProduct> products = new ArrayList<>(Collections.nCopies(ids.size(), null));
            int next, remaining = ids.size();
            boolean failed;
            void complete(int index, AdminProduct product) {
                if (failed) return;
                products.set(index, product);
                if (--remaining == 0) {
                    List<AdminProduct> result = new ArrayList<>();
                    for (AdminProduct item : products) if (item != null) result.add(item);
                    cb.onSuccess(result);
                } else loadNext();
            }
            void loadNext() {
                if (failed || next == ids.size()) return;
                int index = next++;
                product(ids.get(index), new ApiCallback<AdminProduct>() {
                    @Override public void onSuccess(AdminProduct value) { complete(index, value); }
                    @Override public void onError(String message, int code) {
                        // A product can be deleted between search and detail requests.
                        if (code == 404) complete(index, null);
                        else if (!failed) { failed = true; cb.onError(message, code); }
                    }
                });
            }
        }
        Loader loader = new Loader();
        for (int i = 0; i < Math.min(4, ids.size()); i++) loader.loadNext();
    }
    public void product(long id, ApiCallback<AdminProduct> cb) {
        api.get("/products/details/" + id, null, d -> AdminProduct.fromJson(Json.object(d)), cb);
    }
    public void categories(ApiCallback<List<AdminCategory>> cb) {
        api.get("/categories", null, d -> Json.list(d, AdminCategory::fromJson), cb);
    }
    public void saveProduct(AdminProduct p, ApiCallback<AdminProduct> cb) {
        try {
            String path = p.id == 0 ? "/products" : "/products/" + p.id + "/update";
            String newImage = p.includeImage ? p.image : null;
            save(path, p.body(), newImage, "product", d -> AdminProduct.fromJson(Json.object(d)), cb);
        } catch (JSONException e) {
            cb.onError("Dữ liệu sản phẩm không hợp lệ", HttpStatus.BAD_REQUEST);
        }
    }
    public void deleteProduct(long id, ApiCallback<Void> cb) {
        // A successful delete intentionally has data:null.
        api.post("/products/" + id + "/delete", null, null, cb);
    }
    // ---------- Danh mục ----------

    /**
     * Thêm (id = 0) hoặc sửa danh mục.
     * @param newImage ảnh mới dạng data URL, null = giữ nguyên ảnh
     * @param removeImage true = xoá ảnh hiện tại (gửi image rỗng)
     */
    public void saveCategory(long id, String name, String newImage, boolean removeImage, ApiCallback<AdminCategory> cb) {
        String path = id == 0 ? "/categories" : "/categories/" + id + "/update";
        JSONObject body = removeImage ? ApiClient.json("name", name, "image", "") : ApiClient.json("name", name);
        save(path, body, newImage, "category", d -> AdminCategory.fromJson(Json.object(d)), cb);
    }

    public void deleteCategory(long id, ApiCallback<Void> cb) {
        api.post("/categories/" + id + "/delete", null, null, cb);
    }

    // ---------- Tồn kho ----------

    /** Sản phẩm còn ≤ threshold cái. API này chỉ hỗ trợ phân trang offset nên lấy 1 trang tối đa 100 dòng. */
    public void lowStock(int threshold, ApiCallback<JSONArray> cb) {
        Map<String, String> query = new HashMap<>();
        query.put("threshold", String.valueOf(threshold));
        query.put("paginationType", "offset");
        query.put("size", "100");
        api.get("/admin/products/low-stock", query, d -> Json.object(d).getJSONArray("items"), cb);
    }

    // ---------- Đơn hàng / người dùng ----------

    public void orders(String status, Long userId, ApiCallback<List<AdminOrder>> cb) {
        Map<String, String> query = new HashMap<>();
        query.put("status", status); query.put("userId", userId == null ? null : userId.toString());
        api.getAllPages("/admin/orders", query, d -> Json.list(d, AdminOrder::fromJson), cb);
    }
    public void order(long id, ApiCallback<AdminOrder> cb) {
        api.get("/admin/orders/" + id, null, d -> AdminOrder.fromJson(Json.object(d)), cb);
    }
    public void orderStatus(long id, String status, ApiCallback<AdminOrder> cb) {
        api.post("/admin/orders/" + id + "/status", ApiClient.json("status", status),
                d -> AdminOrder.fromJson(Json.object(d)), cb);
    }
    public void users(String keyword, String status, ApiCallback<List<AdminCustomer>> cb) {
        Map<String, String> query = new HashMap<>(); query.put("keyword", keyword); query.put("status", status);
        api.getAllPages("/admin/users", query, d -> Json.list(d, AdminCustomer::fromJson), cb);
    }
    public void user(long id, ApiCallback<JSONObject> cb) { getObject("/admin/users/" + id, cb); }
    public void userStatus(long id, String status, ApiCallback<AdminCustomer> cb) {
        api.post("/admin/users/" + id + "/status", ApiClient.json("status", status),
                d -> AdminCustomer.fromJson(Json.object(d)), cb);
    }
    public void dashboard(ApiCallback<JSONObject> cb) { getObject("/admin/stats/dashboard", cb); }
    public void topProducts(ApiCallback<JSONArray> cb) { getArray("/admin/stats/top-products", cb); }
    public void categoryStats(ApiCallback<JSONArray> cb) { getArray("/admin/stats/categories", cb); }
    private void getObject(String path, ApiCallback<JSONObject> cb) {
        api.get(path, null, Json::object, cb);
    }
    private void getArray(String path, ApiCallback<JSONArray> cb) {
        api.get(path, null, d -> {
            if (!(d instanceof JSONArray)) throw new JSONException("Expected array");
            return (JSONArray) d;
        }, cb);
    }

    /** Có ảnh mới thì gửi multipart (part "data" + "image"), không thì gửi JSON thường. */
    private <T> void save(String path, JSONObject body, String newImage, String imageName,
                          ApiClient.Parser<T> parser, ApiCallback<T> cb) {
        if (!FilePart.isDataUrl(newImage)) {
            api.post(path, body, parser, cb);
            return;
        }
        body.remove("image");
        api.upload(path, body, Collections.singletonList(FilePart.fromDataUrl("image", imageName, newImage)), parser, cb);
    }
}
