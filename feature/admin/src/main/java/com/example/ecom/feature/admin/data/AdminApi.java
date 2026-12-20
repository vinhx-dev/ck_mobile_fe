package com.example.ecom.feature.admin.data;

import android.content.Context;
import com.example.ecom.core.api.*;
import org.json.*;
import java.util.*;

/** Toàn bộ API của trang quản trị. Token / refresh / lỗi 401-403 do ApiClient lo. */
public final class AdminApi {
    private final ApiClient api;
    public AdminApi(Context context) { api = ApiClient.getInstance(context); }
    // ---------- Danh sách phân trang offset (dùng cho AdminPager) ----------

    /** Một trang sản phẩm: tìm theo tên (không phân biệt dấu) + lọc danh mục ngay trên server. */
    public void productsPage(String keyword, long categoryId, int page, ApiCallback<AdminPager.Page<AdminProduct>> cb) {
        Map<String, String> query = pageQuery(page);
        if (keyword != null && !keyword.isEmpty()) query.put("keyword", keyword);
        if (categoryId > 0) query.put("categoryIds", String.valueOf(categoryId));
        api.get("/products/search", query, d -> page(d, AdminProduct::fromJson), cb);
    }
    public void ordersPage(String status, Long userId, int page, ApiCallback<AdminPager.Page<AdminOrder>> cb) {
        Map<String, String> query = pageQuery(page);
        if (status != null) query.put("status", status);
        if (userId != null) query.put("userId", userId.toString());
        api.get("/admin/orders", query, d -> page(d, AdminOrder::fromJson), cb);
    }
    public void usersPage(String keyword, String status, int page, ApiCallback<AdminPager.Page<AdminCustomer>> cb) {
        Map<String, String> query = pageQuery(page);
        if (keyword != null && !keyword.isEmpty()) query.put("keyword", keyword);
        if (status != null) query.put("status", status);
        api.get("/admin/users", query, d -> page(d, AdminCustomer::fromJson), cb);
    }
    private static Map<String, String> pageQuery(int page) {
        Map<String, String> query = new HashMap<>();
        query.put("paginationType", "offset");
        query.put("page", String.valueOf(page));
        query.put("size", String.valueOf(AdminPager.PAGE_SIZE));
        return query;
    }
    /** data = { items, hasNext, totalItems } (PageResponse kiểu offset). */
    private static <T> AdminPager.Page<T> page(Object data, Json.ItemParser<T> mapper) throws JSONException {
        JSONObject j = Json.object(data);
        return new AdminPager.Page<>(Json.list(j.getJSONArray("items"), mapper), j.optBoolean("hasNext"), j.optLong("totalItems", 0));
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
            List<FilePart> files = new java.util.ArrayList<>();
            if (p.includeImage) for (String img : p.newImages) {
                if (FilePart.isDataUrl(img)) files.add(FilePart.fromDataUrl("image", "product", img));
            }
            if (files.isEmpty()) api.post(path, p.body(), d -> AdminProduct.fromJson(Json.object(d)), cb);
            else api.upload(path, p.body(), files, d -> AdminProduct.fromJson(Json.object(d)), cb);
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
        // Sản phẩm: giữ mảng ảnh phụ trong body; danh mục: image là chuỗi nên bỏ đi khi upload file.
        if (!(body.opt("image") instanceof org.json.JSONArray)) body.remove("image");
        api.upload(path, body, Collections.singletonList(FilePart.fromDataUrl("image", imageName, newImage)), parser, cb);
    }
}
