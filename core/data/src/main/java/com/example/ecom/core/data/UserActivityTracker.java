package com.example.ecom.core.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Lưu 10 hoạt động gần nhất của người dùng cho AI gợi ý (bộ đệm vòng: hoạt động thứ 11 đè hoạt động cũ nhất).
 * Lưu tạm trong SharedPreferences; mỗi lần tải lại danh sách sản phẩm sẽ gộp với server (/users/me/for-ai).
 *
 * Mỗi phần tử: {"type": "VIEW", "product_id": 12, "keyword": "", "score": 1, "time": 1733...}
 */
public final class UserActivityTracker {

    private static final String PREF_NAME = "shobi_user_activity_prefs";
    private static final String KEY_BUFFER = "activity_ring_json";
    public static final int CAPACITY = 10;

    // ===== Các hoạt động được chấm điểm (sửa điểm tại đây) =====
    public static final String ACTION_SEARCH = "SEARCH";     // tìm kiếm theo từ khoá
    public static final String ACTION_VIEW = "VIEW";         // bấm xem chi tiết sản phẩm
    public static final String ACTION_CART = "CART";         // thêm vào giỏ
    public static final String ACTION_BUY_NOW = "BUY_NOW";   // bấm Mua ngay và đặt đơn
    public static final String ACTION_PURCHASE = "PURCHASE"; // đặt hàng từ giỏ

    public static int scoreOf(String action) {
        if (action == null) return 0;
        switch (action) {
            case ACTION_SEARCH: return 2;
            case ACTION_VIEW: return 1;
            case ACTION_CART: return 2;
            case ACTION_BUY_NOW: return 3;
            case ACTION_PURCHASE: return 3;
            default: return 0;
        }
    }

    private UserActivityTracker() {}

    public static void recordActivity(Context context, long productId, String action) {
        record(context, action, productId, "");
    }

    public static void recordSearch(Context context, String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) return;
        record(context, ACTION_SEARCH, 0, keyword.trim());
    }

    private static synchronized void record(Context context, String action, long productId, String keyword) {
        if (context == null || scoreOf(action) == 0) return;
        try {
            JSONObject item = new JSONObject();
            item.put("type", action);
            item.put("product_id", productId);
            item.put("keyword", keyword);
            item.put("score", scoreOf(action));
            item.put("time", System.currentTimeMillis());
            List<JSONObject> list = toList(getLocalActivities(context));
            list.add(item);
            save(context, list);
        } catch (JSONException ignored) {
        }
    }

    /** 10 hoạt động gần nhất, cũ nhất trước. */
    public static JSONArray getLocalActivities(Context context) {
        if (context == null) return new JSONArray();
        try {
            return new JSONArray(prefs(context).getString(KEY_BUFFER, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    /**
     * Gộp hoạt động từ server với trên máy (bỏ trùng), giữ 10 cái mới nhất theo thời gian.
     * @return mảng đã gộp, dùng để gửi lại lên server
     */
    public static synchronized JSONArray mergeWithServer(Context context, JSONArray server) {
        List<JSONObject> all = toList(getLocalActivities(context));
        Set<String> seen = new HashSet<>();
        for (JSONObject o : all) seen.add(key(o));
        if (server != null) {
            for (int i = 0; i < server.length(); i++) {
                JSONObject o = server.optJSONObject(i);
                if (o != null && scoreOf(o.optString("type")) > 0 && seen.add(key(o))) all.add(o);
            }
        }
        all.sort((a, b) -> Long.compare(a.optLong("time"), b.optLong("time")));
        return save(context, all);
    }

    public static synchronized void clearBuffer(Context context) {
        if (context != null) prefs(context).edit().remove(KEY_BUFFER).apply();
    }

    private static String key(JSONObject o) {
        return o.optString("type") + "|" + o.optLong("product_id") + "|" + o.optString("keyword") + "|" + o.optLong("time");
    }

    private static JSONArray save(Context context, List<JSONObject> list) {
        int from = Math.max(0, list.size() - CAPACITY); // vượt 10 thì bỏ hoạt động cũ nhất
        JSONArray out = new JSONArray();
        for (int i = from; i < list.size(); i++) out.put(list.get(i));
        prefs(context).edit().putString(KEY_BUFFER, out.toString()).apply();
        return out;
    }

    private static List<JSONObject> toList(JSONArray arr) {
        List<JSONObject> list = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) list.add(o);
        }
        return list;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }
}
