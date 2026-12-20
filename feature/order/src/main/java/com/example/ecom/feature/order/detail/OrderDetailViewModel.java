package com.example.ecom.feature.order.detail;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.ui.base.BaseViewModel;
import com.example.ecom.core.ui.base.UiState;
import com.example.ecom.feature.order.data.Order;
import com.example.ecom.feature.order.data.OrderApi;

/** ≈ useOrderDetail(orderId): chi tiết đơn + huỷ đơn. */
public class OrderDetailViewModel extends BaseViewModel {

    private final OrderApi orderApi;
    private final MutableLiveData<UiState<Order>> order = new MutableLiveData<>();
    private Integer loadedId = null;

    public OrderDetailViewModel(@NonNull Application app) {
        super(app);
        orderApi = new OrderApi(app);
    }

    public LiveData<UiState<Order>> getOrder() {
        return order;
    }

    /** Tải đơn. Đã tải rồi (vd. khi xoay màn hình) thì không gọi API lại. */
    public void load(int orderId) {
        if (loadedId != null && loadedId == orderId) return;
        loadedId = orderId;
        fetch(order, cb -> orderApi.getOrder(orderId, cb));
    }

    /** Huỷ đơn; thành công thì màn hình tự hiện trạng thái mới. */
    public void cancel(ApiCallback<Order> callback) {
        if (loadedId == null) return;
        orderApi.cancelOrder(loadedId, updateOnSuccess(order, callback));
    }

    /** Xác nhận đã nhận hàng (đơn đang giao). */
    public void confirmReceived(ApiCallback<Order> callback) {
        if (loadedId == null) return;
        orderApi.confirmReceived(loadedId, updateOnSuccess(order, callback));
    }

    /** Lấy link VNPAY mới, mở cổng thanh toán, xong thì tải lại đơn. */
    public void payAgain(android.content.Context context, ApiCallback<org.json.JSONObject> callback) {
        Order current = order.getValue() == null ? null : order.getValue().data;
        if (current == null || loadedId == null) return;
        int id = loadedId;
        com.example.ecom.feature.order.data.CheckoutApi api = new com.example.ecom.feature.order.data.CheckoutApi(context);
        api.retryVnpay(current.checkoutCode, current.id, new ApiCallback<org.json.JSONObject>() {
            @Override public void onSuccess(org.json.JSONObject result) {
                com.example.ecom.feature.order.checkout.VnpayPayment.open(context, result.optString("paymentUrl"),
                        new ApiCallback<org.json.JSONObject>() {
                            @Override public void onSuccess(org.json.JSONObject status) {
                                reload(id);
                                callback.onSuccess(status);
                            }
                            @Override public void onError(String message, int code) {
                                reload(id);
                                callback.onError(message, code);
                            }
                        });
            }
            @Override public void onError(String message, int code) {
                callback.onError(message, code);
            }
        });
    }

    private void reload(int orderId) {
        fetch(order, cb -> orderApi.getOrder(orderId, cb));
    }
}
