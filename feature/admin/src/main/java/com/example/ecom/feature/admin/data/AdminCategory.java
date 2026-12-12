package com.example.ecom.feature.admin.data;

import com.example.ecom.core.api.Json;

import org.json.JSONException;
import org.json.JSONObject;

/** Danh mục sản phẩm, khớp CategoryResponse { id, name, image }. */
public final class AdminCategory {
    public long id;
    public String name;
    public String image = "";

    public static AdminCategory fromJson(JSONObject j) throws JSONException {
        AdminCategory c = new AdminCategory();
        c.id = j.getLong("id");
        c.name = j.getString("name");
        c.image = Json.string(j, "image");
        return c;
    }

    /** Hiển thị trong ô chọn danh mục. */
    @Override public String toString() { return name; }
}
