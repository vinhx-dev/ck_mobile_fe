package com.example.ecom.feature.admin.data;

import org.json.*;
import java.math.BigDecimal;
import java.util.*;

/** Full admin DTO, preserving arbitrary sizes and the JSON type of forAI. */
public final class AdminProduct {
    public long id, categoryId;
    public int stock, soldCount;
    public String name = "", category = "", description = "", image = "";
    public BigDecimal price = BigDecimal.ZERO;
    public Object forAI = JSONObject.NULL;
    public boolean includeImage = true;
    public boolean hasTryOnImage, includeTryOnImage;
    /** Write-only: never supplied by product responses or saved in a Bundle. */
    public String tryOnImage = "";
    public final List<String> sizes = new ArrayList<>();
    /** Mọi ảnh từ server (link); image = ảnh đầu (đại diện). Khi lưu: các link được giữ lại, theo thứ tự. */
    public final List<String> images = new ArrayList<>();
    /** Ảnh mới chọn (data URL), upload kèm khi lưu; server thêm vào sau các ảnh trong {@link #images}. */
    public final List<String> newImages = new ArrayList<>();
    /** Ảnh dùng cho AI (tìm kiếm bằng ảnh + thử đồ) do server trả về. */
    public String aiImage = "";
    /** Khi lưu: vị trí ảnh AI trong danh sách cuối (images rồi newImages), -1 = dùng ảnh đại diện. */
    public int aiImageIndex = -1;

    public static AdminProduct fromJson(JSONObject j) throws JSONException {
        AdminProduct p = new AdminProduct();
        p.id = j.getLong("id"); p.name = j.getString("name");
        p.price = new BigDecimal(j.get("price").toString());
        p.stock = j.getInt("quantity"); p.soldCount = j.getInt("soldCount");
        p.categoryId = j.optLong("categoryId");
        p.category = AdminJson.text(j, "categoryName");
        p.description = AdminJson.text(j, "description"); p.image = readImages(j, p.images);
        p.hasTryOnImage = j.optBoolean("hasTryOnImage");
        p.aiImage = AdminJson.text(j, "aiImage");
        p.forAI = j.opt("forAI");
        JSONArray sizes = j.optJSONArray("size");
        if (sizes != null) for (int i = 0; i < sizes.length(); i++) p.sizes.add(sizes.getString(i));
        return p;
    }

    public JSONObject body() throws JSONException {
        JSONObject body = new JSONObject().put("name", name).put("price", price).put("quantity", stock)
                .put("description", description).put("size", new JSONArray(sizes))
                .put("categoryId", categoryId).put("soldCount", soldCount)
                .put("forAI", forAI == null ? JSONObject.NULL : forAI);
        if (includeImage) {
            // Link ảnh giữ lại (theo thứ tự); ảnh mới (newImages) gửi dạng file, server nối vào sau.
            JSONArray list = new JSONArray();
            for (String url : images) if (!url.isEmpty() && !url.startsWith("data:")) list.put(url);
            body.put("image", list);
            body.put("aiImageIndex", aiImageIndex);
        }
        return body;
    }

    /** "image" là mảng link (server mới) hoặc chuỗi (dữ liệu cũ). Trả về ảnh đầu. */
    static String readImages(JSONObject j, List<String> out) {
        JSONArray arr = j.optJSONArray("image");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) if (!arr.optString(i).isEmpty()) out.add(arr.optString(i));
        } else if (!AdminJson.text(j, "image").isEmpty()) {
            out.add(AdminJson.text(j, "image"));
        }
        return out.isEmpty() ? "" : out.get(0);
    }
}
