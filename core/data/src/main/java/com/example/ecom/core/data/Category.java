package com.example.ecom.core.data;

import org.json.JSONObject;

public class Category {
    public final long id;
    public final String name;
    public final String image;

    public Category(long id, String name, String image) {
        this.id = id;
        this.name = name;
        this.image = image != null ? image : "";
    }

    public String getImage() {
        return image;
    }

    public static Category fromJson(JSONObject j) {
        return new Category(
                j.optLong("id", 0),
                j.optString("name", "Danh mục"),
                j.isNull("image") ? j.optString("imageUrl", "") : j.optString("image", "")
        );
    }
}
