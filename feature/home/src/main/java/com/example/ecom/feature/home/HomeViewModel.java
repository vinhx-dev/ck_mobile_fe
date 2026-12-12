package com.example.ecom.feature.home;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;

import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.data.ProductRecommendationEngine;
import com.example.ecom.core.data.ShopCatalog;
import com.example.ecom.core.data.ShopProduct;
import com.example.ecom.core.data.UserActivityTracker;
import com.example.ecom.core.ui.shop.CatalogRepository;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.List;

public class HomeViewModel extends AndroidViewModel {

    public final MutableLiveData<List<ShopProduct>> products = new MutableLiveData<>();
    public final MutableLiveData<String> message = new MutableLiveData<>("Bộ sưu tập sản phẩm");
    public final MutableLiveData<List<String>> categories = new MutableLiveData<>();
    /** Lỗi kết nối gần nhất; null = đang có kết nối. */
    public final MutableLiveData<String> offline = new MutableLiveData<>(null);
    public String query = "", category = "";
    /** true = trang kết quả tìm kiếm (có nút quay lại, tìm lại tại chỗ). */
    public boolean searchMode;
    /** Trang kết quả tìm bằng ảnh: id sản phẩm theo thứ tự giống nhất trước (không phân trang). */
    public List<Integer> imageIds = Collections.emptyList();
    private static final int PAGE_SIZE = 20, HOME_PAGE_SIZE = 50;
    /** true khi đang tải trang tiếp theo (hiện vòng xoay cuối lưới). */
    public final MutableLiveData<Boolean> loadingNext = new MutableLiveData<>(false);
    private String nextCursor;
    private boolean loadingMore;
    public final MutableLiveData<Boolean> hasMore = new MutableLiveData<>(false);
    private boolean loaded;
    private int request;
    private Map<String, Long> categoryIds = Collections.emptyMap();

    public HomeViewModel(@NonNull Application app) {
        super(app);
    }

    /** Lần đầu vào trang. Các lần sau (onResume, kéo làm mới) gọi refresh(). */
    public void load() {
        if (loaded) return;
        loaded = true;
        refresh();
    }

    public void search(String value) {
        if (query.equals(value)) return;
        query = value;
        refresh();
    }

    public void refresh() {
        int token = ++request;
        offline.setValue(null);
        message.setValue("Đang tải sản phẩm…");
        CatalogRepository repository = new CatalogRepository(getApplication());
        if (categoryIds.isEmpty()) {
            repository.categories(new ApiCallback<Map<String, Long>>() {
                @Override public void onSuccess(Map<String, Long> result) {
                    if (token != request) return;
                    categoryIds = result;
                    categories.setValue(new ArrayList<>(result.keySet()));
                    loadProducts(repository, token);
                }

                @Override public void onError(String error, int code) {
                    if (token != request) return;
                    if (category.isEmpty()) loadProducts(repository, token);
                    else showOffline(error);
                }
            });
        } else {
            loadProducts(repository, token);
        }
    }

    /**
     * Mọi chế độ (trang chủ / danh mục / kết quả tìm kiếm) đều dùng /products/search phân trang cursor:
     * tải trang đầu, cuộn tới cuối thì gọi trang tiếp (nextCursor), tải xong mới nối vào lưới.
     */
    private void loadProducts(CatalogRepository repository, int token) {
        if (!imageIds.isEmpty()) { loadByIds(repository, token); return; }
        Long categoryId = categoryIds.get(category);
        if (!category.isEmpty() && categoryId == null) {
            products.setValue(Collections.emptyList());
            message.setValue("");
            hasMore.setValue(false);
            return;
        }
        nextCursor = null;
        syncRoutine(repository, token, () -> loadPage(repository, token, null));
    }

    /**
     * Mỗi lần tải lại danh sách: GET /users/me/for-ai, gộp với 10 hoạt động trên máy (giữ 10 mới nhất),
     * POST lại lên server để đăng nhập máy khác vẫn được cá nhân hoá. Lỗi/chưa đăng nhập thì dùng dữ liệu trên máy.
     */
    private void syncRoutine(CatalogRepository repository, int token, Runnable then) {
        repository.routine(new ApiCallback<JSONArray>() {
            @Override public void onSuccess(JSONArray server) {
                if (token != request) return;
                JSONArray merged = UserActivityTracker.mergeWithServer(getApplication(), server);
                if (merged.length() > 0 && !merged.toString().equals(server.toString())) {
                    repository.saveRoutine(merged, new ApiCallback<JSONArray>() {
                        @Override public void onSuccess(JSONArray result) { }
                        @Override public void onError(String error, int code) { }
                    });
                }
                then.run();
            }

            @Override public void onError(String error, int code) {
                if (token == request) then.run();
            }
        });
    }

    /** Chỉ trang chủ (không tìm kiếm, không lọc danh mục) mới sắp xếp theo AI gợi ý. */
    private boolean personalized() {
        return !searchMode && category.isEmpty() && query.isEmpty();
    }

    /**
     * for_ai của sản phẩm đã tương tác nhưng không nằm trong trang hiện tại (vd. vừa mở app) thì tải chi tiết
     * để AI có đủ trường chấm điểm, xong mới sắp xếp.
     */
    private void rankPage(CatalogRepository repository, List<ShopProduct> items, ApiCallback<List<ShopProduct>> cb) {
        JSONArray acts = UserActivityTracker.getLocalActivities(getApplication());
        java.util.Set<Integer> missing = new java.util.HashSet<>();
        for (int i = 0; i < acts.length(); i++) {
            int id = (int) acts.optJSONObject(i).optLong("product_id");
            if (id > 0 && ShopCatalog.getForAi(id) == null) missing.add(id);
        }
        for (ShopProduct p : items) missing.remove(p.id);
        if (missing.isEmpty()) { cb.onSuccess(ProductRecommendationEngine.rank(acts, items)); return; }
        int[] pending = {missing.size()};
        Runnable done = () -> { if (--pending[0] == 0) cb.onSuccess(ProductRecommendationEngine.rank(acts, items)); };
        for (int id : missing) {
            repository.detail(id, new ApiCallback<ShopProduct>() {
                @Override public void onSuccess(ShopProduct p) { done.run(); }
                @Override public void onError(String error, int code) { done.run(); }
            });
        }
    }

    /** Trang chủ chỉ lấy 10 sản phẩm mỗi lần; danh mục và kết quả tìm kiếm 20. */
    private int pageSize() {
        return !searchMode && category.isEmpty() ? HOME_PAGE_SIZE : PAGE_SIZE;
    }

    /** Tải chi tiết từng id song song, giữ đúng thứ tự service tìm ảnh trả về; id lỗi/đã xoá thì bỏ qua. */
    private void loadByIds(CatalogRepository repository, int token) {
        nextCursor = null;
        hasMore.setValue(false);
        ShopProduct[] found = new ShopProduct[imageIds.size()];
        int[] pending = {imageIds.size()};
        for (int i = 0; i < imageIds.size(); i++) {
            final int index = i;
            repository.detail(imageIds.get(i), new ApiCallback<ShopProduct>() {
                @Override public void onSuccess(ShopProduct p) { found[index] = p; done(); }
                @Override public void onError(String error, int code) { done(); }
                private void done() {
                    if (token != request || --pending[0] > 0) return;
                    List<ShopProduct> list = new ArrayList<>();
                    for (ShopProduct p : found) if (p != null) list.add(p);
                    message.setValue("");
                    products.setValue(list);
                }
            });
        }
    }

    /** Gọi khi lưới cuộn gần tới cuối. Đang tải hoặc đã hết trang thì bỏ qua. */
    public void loadMore() {
        if (loadingMore || nextCursor == null) return;
        loadPage(new CatalogRepository(getApplication()), request, nextCursor);
    }

    private void loadPage(CatalogRepository repository, int token, String cursor) {
        loadingMore = true;
        if (cursor != null) loadingNext.setValue(true);
        Long categoryId = category.isEmpty() ? null : categoryIds.get(category);
        repository.searchPage(query, categoryId, cursor, pageSize(), new ApiCallback<CatalogRepository.SearchPage>() {
            @Override public void onSuccess(CatalogRepository.SearchPage page) {
                if (token != request) return;
                loadingMore = false;
                loadingNext.setValue(false);
                nextCursor = page.nextCursor;
                if (!personalized()) { show(page.items); return; }
                // Mỗi trang được AI chấm và sắp xếp riêng rồi nối vào cuối, lưới không bị nhảy
                rankPage(repository, page.items, new ApiCallback<List<ShopProduct>>() {
                    @Override public void onSuccess(List<ShopProduct> ranked) { if (token == request) show(ranked); }
                    @Override public void onError(String error, int code) { }
                });
            }

            private void show(List<ShopProduct> items) {
                List<ShopProduct> all = new ArrayList<>();
                if (cursor != null && products.getValue() != null) all.addAll(products.getValue());
                all.addAll(items);
                message.setValue("");
                hasMore.setValue(nextCursor != null);
                products.setValue(all);
            }

            @Override public void onError(String error, int code) {
                if (token != request) return;
                loadingMore = false;
                loadingNext.setValue(false);
                if (cursor == null) showOffline(error);
            }
        });
    }

    /** Không gọi được server: không hiện sản phẩm mẫu, chỉ báo mất kết nối để người dùng thử lại. */
    private void showOffline(String error) {
        offline.setValue(error);
        message.setValue("");
        products.setValue(Collections.emptyList());
    }
}
