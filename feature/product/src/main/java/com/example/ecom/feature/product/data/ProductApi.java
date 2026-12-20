package com.example.ecom.feature.product.data;

import android.content.Context;

import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.api.ApiClient;

import org.json.JSONObject;

/** Các API trang chi tiết sản phẩm dùng. */
public class ProductApi {

    private final ApiClient api;

    public ProductApi(Context context) {
        this.api = ApiClient.getInstance(context);
    }

    /** GET /products/details/{id} */
    public void getProduct(int id, ApiCallback<Product> cb) {
        api.get("/products/details/" + id, null, data -> Product.fromJson((JSONObject) data), cb);
    }


}
