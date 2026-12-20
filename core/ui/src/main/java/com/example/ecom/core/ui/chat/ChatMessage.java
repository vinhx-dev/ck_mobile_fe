package com.example.ecom.core.ui.chat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 1 tin nhắn CSKH (khớp ChatMessageResponse của backend). */
public final class ChatMessage {
    public long id, customerId, refId;
    public boolean fromAdmin;
    public String type, content, refTitle, refImage, refStatus, createdAt, readAt;
    public long refPrice;

    public static ChatMessage from(JSONObject j) {
        ChatMessage m = new ChatMessage();
        m.id = j.optLong("id");
        m.customerId = j.optLong("customerId");
        m.fromAdmin = j.optBoolean("fromAdmin");
        m.type = j.optString("type", "TEXT");
        m.content = str(j, "content");
        m.refId = j.optLong("refId");
        m.refTitle = str(j, "refTitle");
        m.refImage = str(j, "refImage");
        m.refStatus = str(j, "refStatus");
        m.refPrice = Math.round(j.optDouble("refPrice", 0));
        m.createdAt = str(j, "createdAt");
        m.readAt = str(j, "readAt");
        return m;
    }

    public static List<ChatMessage> list(Object data) {
        List<ChatMessage> out = new ArrayList<>();
        if (!(data instanceof JSONArray)) return out;
        JSONArray a = (JSONArray) data;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) out.add(from(o));
        }
        return out;
    }

    /** Dòng xem trước trong danh sách / thông báo. */
    public String preview() {
        switch (type) {
            case "IMAGE": return "[Hình ảnh]";
            case "PRODUCT": return "[Sản phẩm] " + (refTitle == null ? "" : refTitle);
            case "ORDER": return "[Đơn hàng #" + refId + "]";
            default: return content == null ? "" : content;
        }
    }

    /** "2026-12-19T15:42:10.123" -> "15:42". */
    public String time() {
        if (createdAt == null || createdAt.length() < 16) return "";
        return createdAt.substring(11, 16);
    }

    public String day() {
        if (createdAt == null || createdAt.length() < 10) return "";
        return createdAt.substring(8, 10) + "/" + createdAt.substring(5, 7);
    }

    private static String str(JSONObject j, String k) {
        return j.isNull(k) ? null : j.optString(k, null);
    }
}
