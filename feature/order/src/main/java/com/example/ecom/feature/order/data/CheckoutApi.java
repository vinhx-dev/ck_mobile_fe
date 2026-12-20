package com.example.ecom.feature.order.data;

import android.content.Context;

import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.api.ApiClient;

import org.json.JSONObject;

import java.util.Map;

/** API trang thanh toán (backend: CheckoutController). */
public class CheckoutApi {

    private final ApiClient api;

    public CheckoutApi(Context context) {
        this.api = ApiClient.getInstance(context);
    }

    /** POST /orders/checkout/preview: các món, tổng tiền, thông tin giao hàng mặc định. */
    public void preview(JSONObject body, ApiCallback<JSONObject> cb) {
        api.post("/orders/checkout/preview", body, data -> (JSONObject) data, cb);
    }

    /** POST /orders/checkout: tạo đơn. Có paymentUrl nếu chọn VNPAY. */
    public void checkout(JSONObject body, ApiCallback<JSONObject> cb) {
        api.post("/orders/checkout", body, data -> (JSONObject) data, cb);
    }

    /** Gửi dữ liệu VNPAY trả về (query của return URL) để backend kiểm chữ ký và cập nhật. */
    public void confirmVnpay(Map<String, String> params, ApiCallback<JSONObject> cb) {
        api.post("/orders/checkout/vnpay-return", new JSONObject(params), data -> (JSONObject) data, cb);
    }

    /** Lấy link VNPAY mới để thanh toán riêng 1 đơn (không kéo theo các đơn khác cùng lần đặt). */
    public void retryVnpay(String checkoutCode, long orderId, ApiCallback<JSONObject> cb) {
        api.post("/orders/checkout/" + checkoutCode + "/vnpay?orderId=" + orderId, null, data -> (JSONObject) data, cb);
    }
}
