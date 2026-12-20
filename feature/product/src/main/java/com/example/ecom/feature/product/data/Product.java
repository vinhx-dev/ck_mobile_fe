package com.example.ecom.feature.product.data;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Thông tin đầy đủ của 1 sản phẩm (trang chi tiết). Thiếu dữ liệu thì để trống, không điền giá trị mẫu. */
public class Product {
    public final int id;
    public final String name;
    public final String description;
    public final long price;
    public final int stock;
    public final String imageUrl;
    public final String material;
    public final String color;
    public final String style;
    public final String sizeGuide;
    public final List<String> tags;

    public Product(int id, String name, String description, long price, int stock, String imageUrl,
                   String material, String color, String style, String sizeGuide, List<String> tags) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.price = price;
        this.stock = stock;
        this.imageUrl = imageUrl;
        this.material = material != null ? material : "";
        this.color = color != null ? color : "";
        this.style = style != null ? style : "";
        this.sizeGuide = sizeGuide != null ? sizeGuide : "";
        this.tags = tags != null ? tags : new ArrayList<>();
    }

    public static Product fromJson(JSONObject j) {
        List<String> tagList = new ArrayList<>();
        JSONArray tArr = j.optJSONArray("tags");
        if (tArr != null) {
            for (int i = 0; i < tArr.length(); i++) {
                tagList.add(tArr.optString(i));
            }
        }
        // Không tự bịa tag: server không gửi thì để trống.
        return new Product(
                j.optInt("id"),
                j.optString("name"),
                j.optString("description"),
                j.optLong("price"),
                j.optInt("quantity", j.optInt("stock")),
                com.example.ecom.core.api.Json.firstImage(j, j.has("image") ? "image" : "imageUrl"),
                j.optString("material", j.optString("chatLieu", "")),
                j.optString("color", j.optString("mauSac", "")),
                j.optString("style", j.optString("kieuDang", "")),
                j.optString("sizeGuide", j.optString("huongDanChonSize", "")),
                tagList
        );
    }
}
