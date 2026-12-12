package com.example.ecom.feature.product.data;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Thông tin đầy đủ của 1 sản phẩm (trang chi tiết). */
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
        this.material = material != null ? material : "Cotton cao cấp thoáng mát, co giãn 4 chiều";
        this.color = color != null ? color : "Đa dạng (Trắng, Đen, Xám, Be)";
        this.style = style != null ? style : "Form dáng thời trang Hàn Quốc, trẻ trung lịch lãm";
        this.sizeGuide = sizeGuide != null ? sizeGuide : "S (45-55kg) | M (55-65kg) | L (65-75kg) | XL (75-85kg)";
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
        if (tagList.isEmpty()) {
            tagList.add("#Fashion");
            tagList.add("#ShobiStyle");
            tagList.add("#NewArrival");
            tagList.add("#Trending");
        }
        return new Product(
                j.optInt("id"),
                j.optString("name"),
                j.optString("description"),
                j.optLong("price"),
                j.optInt("quantity", j.optInt("stock")),
                j.optString("image", j.optString("imageUrl")),
                j.optString("material", j.optString("chatLieu", "Cotton cao cấp thoáng mát")),
                j.optString("color", j.optString("mauSac", "Đa dạng")),
                j.optString("style", j.optString("kieuDang", "Thời trang hiện đại")),
                j.optString("sizeGuide", j.optString("huongDanChonSize", "S | M | L | XL")),
                tagList
        );
    }
}
