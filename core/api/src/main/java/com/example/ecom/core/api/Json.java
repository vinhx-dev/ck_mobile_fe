package com.example.ecom.core.api;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Hàm đọc "data" của API dùng chung cho mọi feature (thay vì mỗi nơi tự ép kiểu). */
public final class Json {

    private Json() {}

    /** Parse 1 phần tử JSONObject thành model. */
    public interface ItemParser<T> {
        T parse(JSONObject item) throws JSONException;
    }

    public static JSONObject object(Object data) throws JSONException {
        if (!(data instanceof JSONObject)) throw new JSONException("Expected JSON object");
        return (JSONObject) data;
    }

    public static JSONArray array(Object data) throws JSONException {
        if (!(data instanceof JSONArray)) throw new JSONException("Expected JSON array");
        return (JSONArray) data;
    }

    /** JSONArray -> List<T>. Dùng được trực tiếp làm parser: data -> Json.list(data, Category::fromJson) */
    public static <T> List<T> list(Object data, ItemParser<T> parser) throws JSONException {
        JSONArray array = array(data);
        List<T> result = new ArrayList<>(array.length());
        for (int i = 0; i < array.length(); i++) result.add(parser.parse(array.getJSONObject(i)));
        return result;
    }

    /**
     * Ngày giờ server trả về (LocalDateTime "2026-12-06T10:15:30", có thể kèm phần lẻ giây) -> millis.
     * Cũng nhận sẵn số millis. Không đọc được thì trả 0.
     */
    public static long dateMillis(JSONObject json, String key) {
        Object value = json.opt(key);
        if (value instanceof Number) return ((Number) value).longValue();
        if (!(value instanceof String) || ((String) value).length() < 19) return 0;
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT);
        format.setLenient(false);
        try {
            return format.parse(((String) value).substring(0, 19)).getTime();
        } catch (ParseException e) {
            return 0;
        }
    }

    /** Chuỗi có thể null trong JSON ("phone": null -> ""). */
    public static String string(JSONObject json, String key) {
        return json.isNull(key) ? "" : json.optString(key, "");
    }
}
