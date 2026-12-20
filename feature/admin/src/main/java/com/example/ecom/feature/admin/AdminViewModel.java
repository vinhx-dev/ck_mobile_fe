package com.example.ecom.feature.admin;

import android.app.Application;
import android.content.*;
import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.ui.base.BaseViewModel;
import com.example.ecom.feature.admin.data.*;
import org.json.*;
import java.util.*;
import java.util.function.Consumer;

/** Only server data enters the live admin flow. Settings remain device-local. */
public final class AdminViewModel extends BaseViewModel {
    private final AdminApi api;
    private final SharedPreferences preferences;
    private final Set<String> mutations = new HashSet<>();
    /**
     * Cache dữ liệu admin: tải 1 lần rồi dùng lại (mở lại màn hình không gọi API).
     * Chỉ bị xoá khi admin sửa/xoá thành công ({@link #mutate}) hoặc kéo để làm mới ({@link #invalidate}).
     */
    private final Map<String, Object> cache = new HashMap<>();
    private final Map<String, AdminPager<?>> pagers = new HashMap<>();
    /** Tăng mỗi lần xoá cache: kết quả của request cũ về muộn không được ghi đè vào cache mới. */
    private int cacheVersion;
    public AdminViewModel(Application app) {
        super(app); api = new AdminApi(app);
        preferences = app.getSharedPreferences("admin_device_settings", Context.MODE_PRIVATE);
    }
    public boolean busy(String key) { return mutations.contains(key); }

    /** Bỏ toàn bộ cache: lần mở tiếp theo sẽ tải dữ liệu mới. */
    public void invalidate() { cache.clear(); pagers.clear(); cacheVersion++; }

    @SuppressWarnings("unchecked")
    private <T> void cached(String key, Consumer<ApiCallback<T>> load, ApiCallback<T> cb) {
        if (cache.containsKey(key)) { cb.onSuccess((T) cache.get(key)); return; }
        int version = cacheVersion;
        load.accept(new ApiCallback<T>() {
            public void onSuccess(T data) { if (version == cacheVersion) cache.put(key, data); cb.onSuccess(data); }
            public void onError(String message, int status) { cb.onError(message, status); }
        });
    }
    @SuppressWarnings("unchecked")
    private <T> AdminPager<T> pager(String key, AdminPager.Fetch<T> fetch) {
        AdminPager<T> pager = (AdminPager<T>) pagers.get(key);
        if (pager == null) { pager = new AdminPager<>(fetch); pagers.put(key, pager); }
        return pager;
    }
    public AdminPager<AdminProduct> productPager(String keyword, long categoryId) {
        return pager("products|" + keyword + "|" + categoryId, (page, cb) -> api.productsPage(keyword, categoryId, page, cb));
    }
    public AdminPager<AdminOrder> orderPager(String status, Long userId) {
        return pager("orders|" + status + "|" + userId, (page, cb) -> api.ordersPage(status, userId, page, cb));
    }
    public AdminPager<AdminCustomer> userPager(String keyword, String status) {
        return pager("users|" + keyword + "|" + status, (page, cb) -> api.usersPage(keyword, status, page, cb));
    }

    public void categories(ApiCallback<List<AdminCategory>> cb) { cached("categories", api::categories, cb); }
    public void product(long id, ApiCallback<AdminProduct> cb) { cached("product|" + id, c -> api.product(id, c), cb); }
    public void saveProduct(AdminProduct p, ApiCallback<AdminProduct> cb) { api.saveProduct(p, cb); }
    public void deleteProduct(long id, ApiCallback<Void> cb) { api.deleteProduct(id, cb); }
    public void order(long id, ApiCallback<AdminOrder> cb) { cached("order|" + id, c -> api.order(id, c), cb); }
    public void orderStatus(long id, String status, ApiCallback<AdminOrder> cb) { api.orderStatus(id, status, cb); }
    public void saveCategory(long id, String name, String newImage, boolean removeImage, ApiCallback<AdminCategory> cb) {
        api.saveCategory(id, name, newImage, removeImage, cb);
    }
    public void deleteCategory(long id, ApiCallback<Void> cb) { api.deleteCategory(id, cb); }
    public static final class Catalog {
        public List<AdminCategory> categories;
        public AdminProduct product;
    }
    public static final class UserDetail {
        public AdminCustomer user;
        public JSONObject stats;
        public List<AdminOrder> orders;
    }
    public static final class Dashboard {
        public JSONObject stats;
        public JSONArray lowStock;
    }
    public static final class Revenue {
        public JSONObject dashboard;
        public JSONArray topProducts, categories;
    }
    private static <T> ApiCallback<T> then(ApiCallback<?> target, Consumer<T> next) {
        return new ApiCallback<T>() {
            public void onSuccess(T data) { next.accept(data); }
            public void onError(String message, int status) { target.onError(message, status); }
        };
    }
    public void form(long id, ApiCallback<Catalog> cb) {
        Catalog result = new Catalog();
        categories(then(cb, categories -> {
            result.categories = categories;
            if (id == 0) { result.product = new AdminProduct(); cb.onSuccess(result); }
            else product(id, then(cb, product -> { result.product = product; cb.onSuccess(result); }));
        }));
    }
    public void userDetail(long id, ApiCallback<UserDetail> cb) { cached("user|" + id, c -> loadUserDetail(id, c), cb); }
    private void loadUserDetail(long id, ApiCallback<UserDetail> cb) {
        UserDetail result = new UserDetail();
        api.user(id, then(cb, data -> {
            try { result.user = AdminCustomer.fromJson(data.getJSONObject("user")); result.stats = data.getJSONObject("stats"); }
            catch (JSONException e) { cb.onError("Dữ liệu người dùng không hợp lệ", -1); return; }
            api.orders(null, id, then(cb, orders -> { result.orders = orders; cb.onSuccess(result); }));
        }));
    }
    /** Số liệu tổng quan + danh sách sản phẩm còn ≤ threshold cái. */
    public void dashboard(int lowStockThreshold, ApiCallback<Dashboard> cb) {
        cached("dashboard|" + lowStockThreshold, c -> loadDashboard(lowStockThreshold, c), cb);
    }
    private void loadDashboard(int lowStockThreshold, ApiCallback<Dashboard> cb) {
        Dashboard result = new Dashboard();
        api.dashboard(then(cb, stats -> {
            result.stats = stats;
            api.lowStock(lowStockThreshold, then(cb, low -> { result.lowStock = low; cb.onSuccess(result); }));
        }));
    }
    public void revenue(ApiCallback<Revenue> cb) { cached("revenue", this::loadRevenue, cb); }
    private void loadRevenue(ApiCallback<Revenue> cb) {
        Revenue result = new Revenue();
        api.dashboard(then(cb, dashboard -> {
            result.dashboard = dashboard;
            api.topProducts(then(cb, top -> {
                result.topProducts = top;
                api.categoryStats(then(cb, categories -> { result.categories = categories; cb.onSuccess(result); }));
            }));
        }));
    }
    public <T> void mutate(String key, Consumer<ApiCallback<T>> request, ApiCallback<T> cb) {
        if (!mutations.add(key)) { cb.onError(getApplication().getString(R.string.admin_busy), -1); return; }
        request.accept(new ApiCallback<T>() {
            public void onSuccess(T data) { mutations.remove(key); invalidate(); cb.onSuccess(data); }
            public void onError(String message, int status) { mutations.remove(key); cb.onError(message, status); }
        });
    }
    public String setting(String key, String fallback) { return preferences.getString(key, fallback); }
    public boolean notifications() { return preferences.getBoolean("notifications", true); }
    public void saveSettings(String name, String email, boolean notifications) {
        preferences.edit().putString("name", name).putString("email", email).putBoolean("notifications", notifications).apply();
    }
}
