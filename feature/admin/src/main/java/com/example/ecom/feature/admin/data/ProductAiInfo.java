package com.example.ecom.feature.admin.data;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.ArrayList;
import java.util.List;

/**
 * Đọc / ghi products.forAI theo cấu trúc của dịch vụ AI chạy nền (AI_search_img/embedding-service):
 *
 *   { "item": { "auto":   { embedding, category, sub_category, primary_color, error? },  <- worker tự điền từ ảnh
 *               "manual": { gender, style, material, tags[] } } }                       <- admin nhập trên form
 *
 * Khi lưu chỉ thay "manual"; "auto" và mọi khoá khác giữ nguyên để không xoá kết quả của worker.
 */
public final class ProductAiInfo {

    public String gender = "", style = "", material = "";
    public final List<String> tags = new ArrayList<>();

    // Phần auto (chỉ đọc)
    public String autoCategory = "", autoSubCategory = "", autoColor = "", autoError = "";

    private JSONObject root = new JSONObject();

    public static ProductAiInfo from(Object forAI) {
        ProductAiInfo info = new ProductAiInfo();
        info.root = toObject(forAI);
        JSONObject item = info.root.optJSONObject("item");
        JSONObject manual = item != null ? item.optJSONObject("manual") : null;
        JSONObject auto = item != null ? item.optJSONObject("auto") : null;
        if (manual != null) {
            info.gender = manual.optString("gender", "");
            info.style = manual.optString("style", "");
            info.material = manual.optString("material", "");
            JSONArray t = manual.optJSONArray("tags");
            if (t != null) for (int i = 0; i < t.length(); i++) {
                String tag = t.optString(i).trim();
                if (!tag.isEmpty()) info.tags.add(tag);
            }
        }
        if (auto != null) {
            info.autoCategory = auto.optString("category", "");
            info.autoSubCategory = auto.optString("sub_category", "");
            info.autoColor = auto.optString("primary_color", "");
            info.autoError = auto.optString("error", "");
        }
        return info;
    }

    public boolean hasAuto() {
        return !autoCategory.isEmpty() || !autoSubCategory.isEmpty() || !autoColor.isEmpty();
    }

    /** "a, b , ,c" -> [a, b, c] */
    public void setTags(String csv) {
        tags.clear();
        for (String tag : csv.split(",")) if (!tag.trim().isEmpty()) tags.add(tag.trim());
    }

    /** forAI gửi lên server: giữ nguyên mọi thứ, chỉ thay item.manual. */
    public JSONObject toForAI() {
        try {
            JSONObject result = new JSONObject(root.toString());
            JSONObject item = result.optJSONObject("item");
            if (item == null) { item = new JSONObject(); result.put("item", item); }
            JSONObject manual = new JSONObject();
            if (!gender.isEmpty()) manual.put("gender", gender);
            if (!style.isEmpty()) manual.put("style", style);
            if (!material.isEmpty()) manual.put("material", material);
            if (!tags.isEmpty()) manual.put("tags", new JSONArray(tags));
            item.put("manual", manual);
            return result;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Server có thể trả forAI dạng object hoặc chuỗi JSON. */
    private static JSONObject toObject(Object value) {
        if (value instanceof JSONObject) return (JSONObject) value;
        if (value instanceof String && !((String) value).trim().isEmpty()) {
            try {
                Object parsed = new JSONTokener((String) value).nextValue();
                if (parsed instanceof JSONObject) return (JSONObject) parsed;
            } catch (JSONException ignored) {
                // dữ liệu cũ không đúng định dạng: bắt đầu lại từ object rỗng
            }
        }
        return new JSONObject();
    }
}
