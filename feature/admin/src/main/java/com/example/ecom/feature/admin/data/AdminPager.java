package com.example.ecom.feature.admin.data;

import com.example.ecom.core.api.ApiCallback;
import java.util.ArrayList;
import java.util.List;

/**
 * Danh sách admin phân trang offset (page = 0, 1, 2...), giữ lại các trang đã tải để dùng làm cache.
 * Mỗi bộ lọc có một AdminPager riêng (AdminViewModel giữ); sửa/xoá dữ liệu thì AdminViewModel bỏ hết pager.
 */
public final class AdminPager<T> {
    public static final int PAGE_SIZE = 20;

    /** Gọi API lấy một trang. */
    public interface Fetch<T> { void page(int page, ApiCallback<Page<T>> cb); }

    /** Một trang server trả về. */
    public static final class Page<T> {
        public final List<T> items; public final boolean hasNext; public final long total;
        public Page(List<T> items, boolean hasNext, long total) { this.items = items; this.hasNext = hasNext; this.total = total; }
    }

    private final Fetch<T> fetch;
    private final List<T> items = new ArrayList<>();
    private int nextPage;
    private boolean hasNext = true, loading;
    private final List<ApiCallback<AdminPager<T>>> waiting = new ArrayList<>();
    private long total = -1;

    public AdminPager(Fetch<T> fetch) { this.fetch = fetch; }

    public List<T> items() { return items; }
    public boolean hasNext() { return hasNext; }
    public boolean loading() { return loading; }
    /** Đã tải ít nhất 1 trang (có thể dùng ngay, không cần gọi mạng). */
    public boolean loaded() { return total >= 0; }
    /** Tổng số dòng theo server (-1 = chưa biết). */
    public long total() { return total; }

    /** Có cache thì trả ngay, chưa có thì tải trang đầu. */
    public void ensureLoaded(ApiCallback<AdminPager<T>> cb) {
        if (loaded()) cb.onSuccess(this); else loadMore(cb);
    }

    /** Tải trang kế tiếp và nối vào cuối. Đang tải thì chờ chung kết quả; đã hết trang thì trả ngay. */
    public void loadMore(ApiCallback<AdminPager<T>> cb) {
        if (loaded() && !hasNext) { cb.onSuccess(this); return; }
        waiting.add(cb);
        if (loading) return;
        loading = true;
        fetch.page(nextPage, new ApiCallback<Page<T>>() {
            @Override public void onSuccess(Page<T> page) {
                loading = false; nextPage++;
                items.addAll(page.items); hasNext = page.hasNext; total = page.total;
                for (ApiCallback<AdminPager<T>> w : drain()) w.onSuccess(AdminPager.this);
            }
            @Override public void onError(String message, int status) {
                loading = false;
                for (ApiCallback<AdminPager<T>> w : drain()) w.onError(message, status);
            }
        });
    }

    private List<ApiCallback<AdminPager<T>>> drain() {
        List<ApiCallback<AdminPager<T>>> list = new ArrayList<>(waiting);
        waiting.clear();
        return list;
    }
}
