package com.example.ecom.core.ui.review;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Khớp ReviewResponse của backend. */
public final class Review {
    public long id, productId, orderId;
    public String productName, productImage, size, userName, userAvatar, comment, createdAt;
    public int rating, likeCount;
    public boolean likedByMe, mine;

    public static Review from(JSONObject j) {
        if (j == null) return null;
        Review r = new Review();
        r.id = j.optLong("id");
        r.productId = j.optLong("productId");
        r.orderId = j.optLong("orderId");
        r.productName = s(j, "productName");
        r.productImage = s(j, "productImage");
        r.size = s(j, "size");
        r.userName = s(j, "userName");
        r.userAvatar = s(j, "userAvatar");
        r.comment = s(j, "comment");
        r.createdAt = s(j, "createdAt");
        r.rating = j.optInt("rating");
        r.likeCount = j.optInt("likeCount");
        r.likedByMe = j.optBoolean("likedByMe");
        r.mine = j.optBoolean("mine");
        return r;
    }

    public static List<Review> list(Object data) {
        List<Review> out = new ArrayList<>();
        if (data instanceof JSONArray) for (int i = 0; i < ((JSONArray) data).length(); i++) out.add(from(((JSONArray) data).optJSONObject(i)));
        return out;
    }

    /** "2026-12-19T15:42:10" -> "19/12/2026" */
    public String date() {
        if (createdAt == null || createdAt.length() < 10) return "";
        return createdAt.substring(8, 10) + "/" + createdAt.substring(5, 7) + "/" + createdAt.substring(0, 4);
    }

    private static String s(JSONObject j, String k) { return j.isNull(k) ? null : j.optString(k, null); }
}
