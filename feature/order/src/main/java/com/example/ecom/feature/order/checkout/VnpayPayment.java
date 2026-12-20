package com.example.ecom.feature.order.checkout;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.feature.order.data.CheckoutApi;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/**
 * Mở cổng VNPAY trong WebView toàn màn hình. Khi VNPAY chuyển về return URL (có vnp_SecureHash),
 * app chặn lại, gửi query cho backend kiểm chữ ký rồi trả kết quả qua callback.
 * Kết quả: JSON PaymentStatusResponse ({paymentStatus: PAID | FAILED | UNPAID, orderIds, ...}).
 * Khách đóng cửa sổ giữa chừng -> onError với code 0.
 */
public final class VnpayPayment {

    private VnpayPayment() {}

    @SuppressLint("SetJavaScriptEnabled")
    public static void open(Context context, String paymentUrl, ApiCallback<JSONObject> cb) {
        Dialog dialog = new Dialog(context, android.R.style.Theme_DeviceDefault_Light_NoActionBar);
        WebView web = new WebView(context);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        boolean[] done = {false};
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handle(request.getUrl());
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                if (handle(Uri.parse(url))) view.stopLoading();
            }

            private boolean handle(Uri uri) {
                // Chỉ chặn trang trả về của backend (link cổng VNPAY cũng có vnp_SecureHash nên không dựa vào domain).
                String path = uri.getPath() == null ? "" : uri.getPath();
                if (done[0] || !path.endsWith("/payments/vnpay/return") || uri.getQueryParameter("vnp_SecureHash") == null) {
                    return false;
                }
                done[0] = true;
                Map<String, String> params = new HashMap<>();
                for (String name : uri.getQueryParameterNames()) params.put(name, uri.getQueryParameter(name));
                dialog.dismiss();
                new CheckoutApi(context).confirmVnpay(params, cb);
                return true;
            }
        });
        dialog.setOnCancelListener(d -> {
            if (!done[0]) {
                done[0] = true;
                cb.onError("Bạn đã đóng trang thanh toán. Có thể thanh toán lại trong chi tiết đơn hàng.", 0);
            }
        });
        dialog.setContentView(web);
        dialog.show();
        web.loadUrl(paymentUrl);
    }
}
