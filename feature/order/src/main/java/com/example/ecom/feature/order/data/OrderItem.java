package com.example.ecom.feature.order.data;

import org.json.JSONObject;

public class OrderItem {
    public final int productId;
    public final String productName;
    public final long price;
    public final int quantity;
    /** Ảnh sản phẩm nếu server gửi kèm; rỗng thì màn hình tự tra theo productId. */
    public final String image;
    public final String size;

    public OrderItem(int productId, String productName, long price, int quantity, String image) {
        this(productId, productName, price, quantity, image, "");
    }

    public OrderItem(int productId, String productName, long price, int quantity, String image, String size) {
        this.productId = productId;
        this.productName = productName;
        this.price = price;
        this.quantity = quantity;
        this.image = image;
        this.size = size == null ? "" : size;
    }

    public static OrderItem fromJson(JSONObject j) {
        return new OrderItem(j.optInt("productId"), j.optString("productName"),
                j.optLong("price"), j.optInt("quantity"), image(j));
    }

    private static String image(JSONObject j) {
        for (String key : new String[]{"productImage", "image", "imageUrl"}) {
            if (!j.isNull(key) && !j.optString(key).isEmpty()) return j.optString(key);
        }
        JSONObject product = j.optJSONObject("product");
        return product != null ? image(product) : "";
    }
}
