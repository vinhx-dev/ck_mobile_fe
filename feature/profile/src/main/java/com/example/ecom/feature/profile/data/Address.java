package com.example.ecom.feature.profile.data;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 1 địa chỉ trong sổ địa chỉ (backend: AddressResponse). */
public class Address {
    public long id;
    public String label = "", receiverName = "", receiverPhone = "", address = "";
    /** null nếu chưa chọn vị trí trên bản đồ. */
    public Double latitude, longitude;
    public boolean isDefault;

    public static Address fromJson(JSONObject j) {
        Address a = new Address();
        a.id = j.optLong("id");
        a.label = text(j, "label");
        a.receiverName = text(j, "receiverName");
        a.receiverPhone = text(j, "receiverPhone");
        a.address = text(j, "address");
        a.latitude = j.isNull("latitude") ? null : j.optDouble("latitude");
        a.longitude = j.isNull("longitude") ? null : j.optDouble("longitude");
        a.isDefault = j.optBoolean("isDefault");
        return a;
    }

    public static List<Address> listFromJson(JSONArray arr) throws JSONException {
        List<Address> list = new ArrayList<>();
        for (int i = 0; arr != null && i < arr.length(); i++) list.add(fromJson(arr.getJSONObject(i)));
        return list;
    }

    public JSONObject toJson(boolean makeDefault) throws JSONException {
        JSONObject j = new JSONObject();
        j.put("label", label);
        j.put("receiverName", receiverName);
        j.put("receiverPhone", receiverPhone);
        j.put("address", address);
        j.put("latitude", latitude == null ? JSONObject.NULL : latitude);
        j.put("longitude", longitude == null ? JSONObject.NULL : longitude);
        j.put("isDefault", makeDefault);
        return j;
    }

    private static String text(JSONObject j, String key) {
        return j.isNull(key) ? "" : j.optString(key, "");
    }
}
