package com.example.ecom.feature.profile.data;

import android.content.Context;

import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.api.ApiClient;
import com.example.ecom.core.api.Json;
import com.example.ecom.core.api.auth.AuthRepository;

import org.json.JSONObject;

/** API của trang cá nhân: /users/me (xem, sửa, thống kê) và đăng xuất. */
public class ProfileApi {

    public static class ShoppingStats {
        public final long totalOrdersCount;
        public final long totalPaidAmount;
        public final long activeOrdersCount;

        ShoppingStats(long totalOrdersCount, long totalPaidAmount, long activeOrdersCount) {
            this.totalOrdersCount = totalOrdersCount;
            this.totalPaidAmount = totalPaidAmount;
            this.activeOrdersCount = activeOrdersCount;
        }
    }

    private final ApiClient api;
    private final AuthRepository auth;

    public ProfileApi(Context context) {
        api = ApiClient.getInstance(context);
        auth = new AuthRepository(context);
    }

    public void getMe(ApiCallback<User> cb) {
        api.get("/users/me", null, data -> User.fromJson(Json.object(data)), cb);
    }

    /** Gửi trường nào sửa trường đó; phone/address là chuỗi rỗng thì server xoá. */
    public void updateProfile(String fullName, String phone, String address, ApiCallback<User> cb) {
        JSONObject body = ApiClient.json("fullName", fullName, "phone", phone, "address", address);
        api.post("/users/me", body, data -> User.fromJson(Json.object(data)), cb);
    }

    /** Đổi ảnh đại diện (multipart part "avatar"). */
    public void uploadAvatar(com.example.ecom.core.api.FilePart file, ApiCallback<User> cb) {
        java.util.List<com.example.ecom.core.api.FilePart> files = new java.util.ArrayList<>();
        files.add(file);
        api.upload("/users/me/avatar", new JSONObject(), files, data -> User.fromJson(Json.object(data)), cb);
    }

    public void getShoppingStats(ApiCallback<ShoppingStats> cb) {
        api.get("/users/me/stats", null, data -> {
            JSONObject stats = Json.object(data);
            return new ShoppingStats(stats.getLong("purchasedOrders"), stats.getLong("totalSpent"),
                    stats.getLong("pendingOrders") + stats.getLong("shippingOrders"));
        }, cb);
    }

    public void logout(ApiCallback<Object> cb) {
        auth.logout(cb);
    }
}
