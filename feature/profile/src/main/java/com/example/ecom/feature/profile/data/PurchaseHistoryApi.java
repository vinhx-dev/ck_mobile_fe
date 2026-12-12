package com.example.ecom.feature.profile.data;

import android.content.Context;

import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.api.ApiClient;
import com.example.ecom.core.api.Json;

import java.util.List;

/** API lịch sử mua hàng của người dùng đang đăng nhập (/purchase-history). */
public class PurchaseHistoryApi {

    private final ApiClient api;

    public PurchaseHistoryApi(Context context) {
        api = ApiClient.getInstance(context);
    }

    public void getAll(ApiCallback<List<PurchaseHistoryItem>> cb) {
        api.getAllPages("/purchase-history", null, data -> Json.list(data, PurchaseHistoryItem::fromJson), cb);
    }

    public void delete(long id, ApiCallback<Void> cb) {
        api.post("/purchase-history/" + id + "/delete", null, null, cb);
    }

    public void clear(ApiCallback<Void> cb) {
        api.post("/purchase-history/clear", null, null, cb);
    }
}
