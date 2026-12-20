package com.example.ecom.core.ui.shop;

import android.content.Context;
import com.example.ecom.core.api.*;
import com.example.ecom.core.data.*;
import org.json.*;
import java.util.*;

/** Real API remains the primary source. Samples are explicitly offered when it is unavailable. */
public final class CatalogRepository {
    private final ApiClient api;

    public CatalogRepository(Context c) {
        api = ApiClient.getInstance(c);
    }

    private ShopProduct parse(JSONObject j) {
        String category = j.optString("categoryName", "");
        Object raw = j.opt("category");
        if (raw instanceof JSONObject) category = ((JSONObject) raw).optString("name", category);
        else if (raw instanceof String) category = (String) raw;
        List<String> images = com.example.ecom.core.api.Json.images(j, j.has("image") ? "image" : "imageUrl");
        String image = images.isEmpty() ? "" : images.get(0);

        List<String> tagList = new ArrayList<>();
        JSONArray tArr = j.optJSONArray("tags");
        if (tArr != null) {
            for (int k = 0; k < tArr.length(); k++) tagList.add(tArr.optString(k));
        }

        // Response rút gọn (danh sách/tìm kiếm) thiếu một số trường: thiếu thì giữ giá trị đã cache
        // (từ /products/details) thay vì ghi đè bằng 0/rỗng, tránh báo nhầm hết hàng hay mất size.
        ShopProduct old = ShopCatalog.get(j.optInt("id"));
        boolean hasStock = j.has("quantity") || j.has("stock");
        int stock = hasStock ? j.optInt("quantity", j.optInt("stock")) : (old != null ? old.stock : 0);
        JSONArray sizeArr = j.optJSONArray("size");
        List<String> sizeList = sizeArr != null ? sizes(sizeArr) : (old != null ? old.sizes : new ArrayList<>());
        if (!j.has("tags") && old != null) tagList = new ArrayList<>(old.tags);
        if (category.isEmpty() && old != null) category = old.category;
        if (image.isEmpty() && old != null) { image = old.imageUrl; images = old.images; }
        String description = j.has("description") ? j.optString("description") : (old != null ? old.description : "");

        ShopProduct p = new ShopProduct(
                j.optInt("id"),
                j.optString("name"),
                j.optLong("price"),
                stock,
                category,
                description,
                image,
                sizeList,
                j.optString("material", j.optString("chatLieu", old != null ? old.material : "")),
                j.optString("color", j.optString("mauSac", old != null ? old.color : "")),
                j.optString("style", j.optString("kieuDang", old != null ? old.style : "")),
                j.optString("sizeGuide", j.optString("huongDanChonSize", old != null ? old.sizeGuide : "")),
                tagList
        );
        p.images = images;
        // Danh sách rút gọn không có aiImage: giữ giá trị đã cache từ trang chi tiết.
        p.aiImage = j.has("aiImage") && !j.isNull("aiImage") ? j.optString("aiImage", "") : (old != null ? old.aiImage : "");
        p.soldCount = j.optInt("soldCount", old != null ? old.soldCount : 0);
        p.categoryId = j.isNull("categoryId") ? 0 : j.optLong("categoryId", 0);
        if (p.categoryId == 0 && raw instanceof JSONObject) p.categoryId = ((JSONObject) raw).optLong("id", 0);
        if (p.categoryId == 0 && !j.has("categoryId") && !(raw instanceof JSONObject) && old != null) p.categoryId = old.categoryId;
        ShopCatalog.cache(p);

        Object rawForAi = j.opt("forAI");
        if (rawForAi == null || rawForAi == JSONObject.NULL) {
            rawForAi = j.opt("for_ai");
        }
        if (rawForAi != null && rawForAi != JSONObject.NULL) {
            String forAi = rawForAi.toString();
            if (!forAi.trim().isEmpty()) {
                ShopCatalog.putForAi(p.id, forAi);
            }
        }

        return p;
    }

    private List<String> sizes(JSONArray values) {
        List<String> result = new ArrayList<>();
        if (values != null) {
            for (int i = 0; i < values.length(); i++) result.add(values.optString(i));
        }
        return result;
    }

    /** Ảnh danh mục theo tên (lấy từ /categories), rỗng nếu danh mục không có ảnh. */
    private static final Map<String, String> CATEGORY_IMAGES = new java.util.concurrent.ConcurrentHashMap<>();

    public static String categoryImage(String name) {
        String image = name == null ? null : CATEGORY_IMAGES.get(name);
        return image != null ? image : "";
    }

    public void categories(ApiCallback<Map<String, Long>> cb) {
        api.get("/categories", null, data -> {
            Map<String, Long> categories = new LinkedHashMap<>();
            JSONArray array = (JSONArray) data;
            for (int i = 0; i < array.length(); i++) {
                JSONObject category = array.getJSONObject(i);
                String name = category.getString("name");
                categories.put(name, category.getLong("id"));
                Category parsed = Category.fromJson(category);
                CATEGORY_IMAGES.put(name, parsed.image);
            }
            return categories;
        }, cb);
    }

    /** Một trang kết quả của /products/search (phân trang cursor). nextCursor = null là trang cuối. */
    public static final class SearchPage {
        public final List<ShopProduct> items;
        public final String nextCursor;
        SearchPage(List<ShopProduct> items, String nextCursor) { this.items = items; this.nextCursor = nextCursor; }
    }

    /**
     * Tải từng trang (cuộn tới cuối mới tải trang sau):
     * GET /products/search?keyword=..&categoryIds=..&paginationType=cursor&size=..[&cursor=..]
     */
    public void searchPage(String query, Long categoryId, String cursor, int size, ApiCallback<SearchPage> cb) {
        Map<String, String> params = new HashMap<>();
        if (query != null && !query.trim().isEmpty()) params.put("keyword", query.trim());
        if (categoryId != null) params.put("categoryIds", categoryId.toString());
        params.put("paginationType", "cursor");
        params.put("size", String.valueOf(size));
        if (cursor != null) params.put("cursor", cursor);
        api.get("/products/search", params, data -> {
            JSONObject page = (JSONObject) data;
            JSONArray rows = page.getJSONArray("items");
            List<ShopProduct> items = new ArrayList<>();
            for (int i = 0; i < rows.length(); i++) items.add(parse(rows.getJSONObject(i)));
            String next = page.optBoolean("hasNext") ? page.optString("nextCursor", null) : null;
            if (next != null && (next.isEmpty() || next.equals(cursor))) next = null;
            return new SearchPage(items, next);
        }, cb);
    }

    public void detail(int id, ApiCallback<ShopProduct> cb) {
        if (id < 0) {
            ShopProduct p = ShopCatalog.get(id);
            if (p != null) cb.onSuccess(p);
            else cb.onError("Không tìm thấy sản phẩm", 404);
            return;
        }
        api.get("/products/details/" + id, null, data -> parse((JSONObject) data), cb);
    }

    /** Hành vi mua sắm đã lưu trên server cho AI gợi ý (GET /users/me/for-ai). */
    public void routine(ApiCallback<JSONArray> cb) {
        api.get("/users/me/for-ai", null, Json::array, cb);
    }

    /** Lưu 10 hoạt động gần nhất lên server (POST /users/me/for-ai, ghi đè toàn bộ). */
    public void saveRoutine(JSONArray routine, ApiCallback<JSONArray> cb) {
        JSONObject body = new JSONObject();
        try { body.put("routine", routine); } catch (JSONException ignored) { }
        api.post("/users/me/for-ai", body, Json::array, cb);
    }
}
