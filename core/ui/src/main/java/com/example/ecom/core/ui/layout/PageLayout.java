package com.example.ecom.core.ui.layout;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import androidx.fragment.app.Fragment;

import com.example.ecom.core.navigation.AppPages;
import com.example.ecom.core.navigation.AppRouter;
import com.example.ecom.core.navigation.RouteTable;
import com.example.ecom.core.ui.R;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * Layout bọc quanh 1 trang. ≈ <MainLayout>{children}</MainLayout> trong React.
 *
 * BaseFragment tự tạo PageLayout cho mỗi trang: inflate file XML của layout,
 * đặt nội dung trang vào chỗ trống (layoutContent), rồi gắn sự kiện cho các phần có trong layout:
 *   - headerBack  : quay lại
 *   - editSearch  : tìm kiếm (chờ ngừng gõ rồi mới tìm)
 *   - bottomBar   : chuyển tab
 *   - layoutLoading: lớp loading phủ lên trang
 * Phần nào layout không có thì bỏ qua, nên mọi layout dùng chung 1 class này.
 */
public final class PageLayout {

    /** Lắng nghe thanh tìm kiếm trên header. */
    public interface SearchListener {
        void onSearchQuery(String query);
    }

    /** Chờ người dùng ngừng gõ 800ms mới tìm kiếm để không gián đoạn bộ gõ tiếng Việt. */
    private static final long SEARCH_DEBOUNCE_MS = 800;

    private final Fragment page;
    private final View root;
    private final ViewGroup content;
    private final View loading;
    private final EditText editSearch;

    private int loadingCount = 0;
    private SearchListener searchListener;
    private boolean ignoreSearchChange = false;
    /** Gõ xong (debounce) chỉ cập nhật dropdown gợi ý, không tải lại trang. */
    private final Runnable debouncedSearch = this::showSuggestions;
    /** Lớp phủ chế độ tìm kiếm: danh sách gợi ý full chiều rộng + nền mờ phía dưới. */
    private android.widget.PopupWindow searchOverlay;
    private android.widget.ListView suggestionList;
    private boolean searching;
    private int backVisibilityBefore = View.GONE;
    /** Thời điểm vừa thoát chế độ tìm kiếm: để cú chạm nút back đó không bị tính là "quay lại trang trước". */
    private long exitedSearchAt;

    public PageLayout(Fragment page, LayoutInflater inflater, ViewGroup container) {
        this.page = page;
        this.root = inflater.inflate(AppLayout.xmlOf(AppLayout.of(page.getArguments())), container, false);
        this.content = root.findViewById(R.id.layoutContent);
        this.loading = root.findViewById(R.id.layoutLoading);
        this.editSearch = root.findViewById(R.id.editSearch);

        View cart = root.findViewById(R.id.headerCart);
        if (cart != null) cart.setOnClickListener(v -> AppRouter.toCart(page));
        View camera = root.findViewById(R.id.iconCamera);
        if (camera != null) camera.setOnClickListener(v -> { exitSearchMode(); AppRouter.toImageSearch(page); });
        View search = root.findViewById(R.id.iconSearch);
        if (search != null) search.setOnClickListener(v -> submitSearch());
        setupBack();
        setupTitle();
        setupSearch();
        setupBottomBar();
    }

    public void dispose() {
        if (editSearch != null) editSearch.removeCallbacks(debouncedSearch);
        if (searchOverlay != null) searchOverlay.dismiss();
        searchListener = null;
    }

    public View root() {
        return root;
    }

    /** Chỗ đặt nội dung trang. */
    public ViewGroup content() {
        return content;
    }

    // ---------- Loading ----------

    /** Bật/tắt loading (hỗ trợ nhiều request song song). */
    public void setLoading(boolean show) {
        loadingCount = Math.max(0, loadingCount + (show ? 1 : -1));
        loading.setVisibility(loadingCount > 0 ? View.VISIBLE : View.GONE);
    }

    // ---------- Nút back ----------

    private void setupBack() {
        View back = root.findViewById(R.id.headerBack);
        if (back != null) back.setOnClickListener(v -> {
            // Đang ở chế độ tìm kiếm: back chỉ thoát chế độ tìm kiếm
            if (searching) { exitSearchMode(); return; }
            if (android.os.SystemClock.uptimeMillis() - exitedSearchAt < 600) return;
            AppRouter.back(page);
        });
    }

    private void setupTitle() {
        android.widget.TextView title = root.findViewById(R.id.headerTitle);
        Bundle args = page.getArguments();
        if (title != null && args != null) title.setText(args.getString(RouteTable.ARG_TITLE, ""));
    }

    // ---------- Thanh tìm kiếm ----------

    /**
     * Trang tự xử lý tìm kiếm: hiện sẵn từ khoá hiện tại và nhận từ khoá mới.
     * Trang không gọi hàm này thì bấm "Tìm" trên bàn phím sẽ mở trang chủ với từ khoá đó.
     */
    public void bindSearch(String currentQuery, SearchListener listener) {
        if (editSearch == null) return;
        searchListener = listener;
        if (editSearch.hasFocus() || editSearch.isFocused()) return;

        ignoreSearchChange = true;
        if (currentQuery != null && !editSearch.getText().toString().equals(currentQuery)) {
            editSearch.setText(currentQuery);
            editSearch.setSelection(editSearch.length());
        }
        ignoreSearchChange = false;
    }

    public void setSearchHint(CharSequence hint) {
        if (editSearch != null) editSearch.setHint(hint);
    }

    private void setupSearch() {
        if (editSearch == null) return;
        View btnClear = root.findViewById(R.id.btnClearSearch);

        editSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                btnClear.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
                if (ignoreSearchChange) return;

                editSearch.removeCallbacks(debouncedSearch);
                editSearch.postDelayed(debouncedSearch, SEARCH_DEBOUNCE_MS);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        // Bấm "Tìm" trên bàn phím: tìm ngay, không chờ
        editSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_SEARCH) return false;
            submitSearch();
            return true;
        });
        editSearch.setOnFocusChangeListener((v, focused) -> {
            if (focused) enterSearchMode(); else exitSearchMode();
        });

        btnClear.setOnClickListener(v -> editSearch.setText(""));
    }

    /**
     * Bấm "Tìm" (bàn phím hoặc icon kính lúp) mà không chọn gợi ý:
     *   - trang có xử lý tìm kiếm riêng (trang kết quả) -> tìm lại tại chỗ
     *   - các trang khác -> mở trang kết quả tìm kiếm
     */
    private void submitSearch() {
        editSearch.removeCallbacks(debouncedSearch);
        String query = currentQuery();
        if (query.isEmpty()) return;
        com.example.ecom.core.data.UserActivityTracker.recordSearch(editSearch.getContext(), query); // +2 điểm AI gợi ý
        hideKeyboard();
        if (searchListener != null) searchListener.onSearchQuery(query);
        else AppRouter.toSearch(page, query);
    }

    private static final int MAX_SUGGESTIONS = 8;

    /**
     * Bấm vào ô tìm kiếm -> chế độ tìm kiếm riêng:
     *   header chỉ còn [←][thanh tìm kiếm] (ẩn giỏ hàng), phía dưới là lớp phủ full màn hình:
     *   danh sách gợi ý full chiều rộng ở trên, phần còn lại là nền mờ che trang (chạm vào để thoát).
     */
    private void enterSearchMode() {
        if (searching || page.getContext() == null) return;
        searching = true;
        View back = root.findViewById(R.id.headerBack);
        View cart = root.findViewById(R.id.headerCart);
        if (back != null) { backVisibilityBefore = back.getVisibility(); back.setVisibility(View.VISIBLE); }
        if (cart != null) cart.setVisibility(View.GONE);
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            content.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(18f, 18f, android.graphics.Shader.TileMode.CLAMP));
        }
        showOverlay();
        showSuggestions();
    }

    private void exitSearchMode() {
        if (!searching) return;
        searching = false;
        exitedSearchAt = android.os.SystemClock.uptimeMillis();
        View back = root.findViewById(R.id.headerBack);
        View cart = root.findViewById(R.id.headerCart);
        if (back != null) back.setVisibility(backVisibilityBefore);
        if (cart != null) cart.setVisibility(View.VISIBLE);
        if (android.os.Build.VERSION.SDK_INT >= 31) content.setRenderEffect(null);
        if (searchOverlay != null) searchOverlay.dismiss();
        if (editSearch.hasFocus()) hideKeyboard();
    }

    private void showOverlay() {
        android.content.Context c = page.requireContext();
        View header = (View) root.findViewById(R.id.layoutSearchBar).getParent();
        if (searchOverlay == null) {
            android.widget.LinearLayout box = new android.widget.LinearLayout(c);
            box.setOrientation(android.widget.LinearLayout.VERTICAL);
            suggestionList = new android.widget.ListView(c);
            suggestionList.setBackgroundColor(0xFFFFFFFF);
            suggestionList.setDivider(new android.graphics.drawable.ColorDrawable(0xFFF0F0F0));
            suggestionList.setDividerHeight(1);
            box.addView(suggestionList, new android.widget.LinearLayout.LayoutParams(-1, -2));
            View scrim = new View(c);
            scrim.setBackgroundColor(0x66000000); // nền tối mờ phủ lên trang
            scrim.setOnClickListener(v -> exitSearchMode());
            box.addView(scrim, new android.widget.LinearLayout.LayoutParams(-1, 0, 1));
            searchOverlay = new android.widget.PopupWindow(box, -1, -1, false); // không lấy focus: vẫn gõ tiếp được
            searchOverlay.setInputMethodMode(android.widget.PopupWindow.INPUT_METHOD_NEEDED);
            searchOverlay.setOutsideTouchable(false);
            searchOverlay.setClippingEnabled(true);
        }
        int[] loc = new int[2];
        header.getLocationInWindow(loc);
        int height = root.getRootView().getHeight() - (loc[1] + header.getHeight());
        searchOverlay.setHeight(height);
        if (!searchOverlay.isShowing()) searchOverlay.showAsDropDown(header, 0, 0);
    }

    /** Danh sách tên sản phẩm gợi ý, lọc trong các sản phẩm app đã tải (không gọi API). */
    private void showSuggestions() {
        if (!searching || suggestionList == null || page.getContext() == null) return;
        String query = currentQuery();
        java.util.List<com.example.ecom.core.data.ShopProduct> matches = new java.util.ArrayList<>();
        if (!query.isEmpty()) {
            String needle = fold(query);
            for (com.example.ecom.core.data.ShopProduct p : com.example.ecom.core.data.ShopCatalog.real()) {
                if (p.name != null && fold(p.name).contains(needle)) matches.add(p);
                if (matches.size() == MAX_SUGGESTIONS) break;
            }
        }
        java.util.List<String> names = new java.util.ArrayList<>();
        for (com.example.ecom.core.data.ShopProduct p : matches) names.add(p.name);
        suggestionList.setAdapter(new android.widget.ArrayAdapter<String>(page.requireContext(), android.R.layout.simple_list_item_1, names) {
            @Override public View getView(int position, View convertView, android.view.ViewGroup parent) {
                android.widget.TextView t = (android.widget.TextView) super.getView(position, convertView, parent);
                t.setTextSize(15);
                t.setTextColor(0xFF202124);
                int pad = (int) (16 * t.getResources().getDisplayMetrics().density);
                t.setPadding(pad, 0, pad, 0);
                return t;
            }
        });
        suggestionList.setVisibility(names.isEmpty() ? View.GONE : View.VISIBLE);
        suggestionList.setOnItemClickListener((parent, v, position, id) -> {
            int productId = matches.get(position).id;
            exitSearchMode();
            AppRouter.toProductDetail(page, productId);
        });
    }

    /** Bỏ dấu + chữ thường để "ao thun" khớp "Áo thun". */
    private static String fold(String s) {
        String n = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.replace('đ', 'd').replace('Đ', 'D').toLowerCase(java.util.Locale.ROOT);
    }

    private void hideKeyboard() {
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                editSearch.getContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(editSearch.getWindowToken(), 0);
        editSearch.clearFocus();
    }

    private String currentQuery() {
        return editSearch.getText().toString().trim();
    }

    // ---------- Bottom bar ----------

    /** Tab nào mở trang nào. */
    private static final Tab[] TABS = {
            //      id trong main_bottom_bar_menu.xml   trang (AppPages)   đường dẫn để mở
            new Tab(R.id.tabHome,                       AppPages.HOME,     "home"),
            new Tab(R.id.tabOrders,                     AppPages.ORDERS,   "orders"),
            new Tab(R.id.tabProfile,                    AppPages.PROFILE,  "profile"),
    };

    private static final class Tab {
        final int menuId;
        final String route;
        final String path;

        Tab(int menuId, String route, String path) {
            this.menuId = menuId;
            this.route = route;
            this.path = path;
        }
    }

    private void setupBottomBar() {
        BottomNavigationView bar = root.findViewById(R.id.bottomBar);
        if (bar == null) return;

        // Đánh dấu tab của trang hiện tại
        Bundle args = page.getArguments();
        String route = args != null ? args.getString(RouteTable.ARG_ROUTE) : null;
        for (Tab tab : TABS) {
            if (tab.route.equals(route)) bar.setSelectedItemId(tab.menuId);
        }

        bar.setOnItemSelectedListener(item -> {
            for (Tab tab : TABS) {
                if (tab.menuId == item.getItemId()) AppRouter.toTab(page, tab.path);
            }
            // false: không đổi tab trên trang cũ; trang mới tự đánh dấu tab của nó
            return false;
        });
        bar.setOnItemReselectedListener(item -> {
            // Category results belong to Home, but pressing Home must still return to the catalogue.
            if (AppPages.PRODUCT_LIST.equals(route) && item.getItemId() == R.id.tabHome) {
                AppRouter.toTab(page, "home");
                return;
            }
            // Bấm lại tab đang mở (vd. Trang chủ lần 2): để trang tự xử lý (cuộn lên đầu + tải lại)
            if (page instanceof OnTabReselected) ((OnTabReselected) page).onTabReselected();
        });
    }

    /** Trang cài interface này sẽ được gọi khi người dùng bấm lại tab đang mở trên bottom bar. */
    public interface OnTabReselected {
        void onTabReselected();
    }
}
