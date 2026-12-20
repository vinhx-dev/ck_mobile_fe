package com.example.ecom.feature.profile.data;

import android.content.Context;

import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.api.ApiClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

/** Sổ địa chỉ (backend: AddressController /addresses). */
public class AddressApi {

    private final ApiClient api;

    public AddressApi(Context context) {
        api = ApiClient.getInstance(context);
    }

    public void list(ApiCallback<List<Address>> cb) {
        api.get("/addresses", null, data -> Address.listFromJson((JSONArray) data), cb);
    }

    /** id <= 0 -> thêm mới, ngược lại cập nhật. */
    public void save(long id, JSONObject body, ApiCallback<Address> cb) {
        api.post(id > 0 ? "/addresses/" + id + "/update" : "/addresses", body,
                data -> Address.fromJson((JSONObject) data), cb);
    }

    public void delete(long id, ApiCallback<Void> cb) {
        api.post("/addresses/" + id + "/delete", null, null, cb);
    }

    public void setDefault(long id, ApiCallback<Address> cb) {
        api.post("/addresses/" + id + "/default", null, data -> Address.fromJson((JSONObject) data), cb);
    }
}
