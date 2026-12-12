package com.example.ecom.feature.profile.data;

import com.example.ecom.core.api.Json;

import org.json.JSONException;
import org.json.JSONObject;

/** 1 dòng lịch sử mua hàng, khớp PurchaseHistoryResponse. */
public class PurchaseHistoryItem {
    public final long id;
    public final long orderId;
    public final long productId;
    public final String name;
    public final String image;
    public final String size;
    public final int quantity;
    public final long totalPrice;
    public final long purchasedAt; // millis

    private PurchaseHistoryItem(JSONObject j) throws JSONException {
        id = j.getLong("id");
        orderId = j.optLong("orderId");
        productId = j.optLong("productId");
        name = Json.string(j, "name");
        image = Json.string(j, "image");
        size = Json.string(j, "size");
        quantity = j.optInt("quantity");
        totalPrice = j.optLong("totalPrice");
        purchasedAt = Json.dateMillis(j, "purchasedAt");
    }

    public static PurchaseHistoryItem fromJson(JSONObject j) throws JSONException {
        return new PurchaseHistoryItem(j);
    }
}
