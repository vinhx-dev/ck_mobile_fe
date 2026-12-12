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
        String image = j.isNull("image") ? j.optString("imageUrl", "") : j.optString("image", "");

        List<String> tagList = new ArrayList<>();
        JSONArray tArr = j.optJSONArray("tags");
        if (tArr != null) {
            for (int k = 0; k < tArr.length(); k++) tagList.add(tArr.optString(k));
        }

        ShopProduct p = new ShopProduct(
                j.optInt("id"),
                j.optString("name"),
                j.optLong("price"),
                j.optInt("quantity", j.optInt("stock")),
                category,
                j.optString("description"),
                image,
                sizes(j.optJSONArray("size")),
                j.optString("material", j.optString("chatLieu", "")),
                j.optString("color", j.optString("mauSac", "")),
                j.optString("style", j.optString("kieuDang", "")),
                j.optString("sizeGuide", j.optString("huongDanChonSize", "")),
                tagList
        );
        p.soldCount = j.optInt("soldCount", 0);
        p.categoryId = j.isNull("categoryId") ? 0 : j.optLong("categoryId", 0);
        if (p.categoryId == 0 && raw instanceof JSONObject) p.categoryId = ((JSONObject) raw).optLong("id", 0);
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

    public void categories(ApiCallback<Map<String, Long>> cb) {
        api.get("/categories", null, data -> {
            Map<String, Long> categories = new LinkedHashMap<>();
            JSONArray array = (JSONArray) data;
            for (int i = 0; i < array.length(); i++) {
                JSONObject category = array.getJSONObject(i);
                categories.put(category.getString("name"), category.getLong("id"));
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
