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

    /** Chờ ngừng gõ một chút mới lọc gợi ý (lọc tại máy, không gọi API). */
    private static final long SEARCH_DEBOUNCE_MS = 250;
    private static final long ANIM_MS = 180;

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
    /**
     * Lớp phủ chế độ tìm kiếm: nằm NGAY TRONG trang (không phải PopupWindow) để bàn phím
     * không bị kết nối lại -> bộ gõ tiếng Việt (Telex/VNI) không bị ngắt khi đang ghép chữ.
     */
    private android.widget.FrameLayout searchOverlay;
    private View searchScrim;
    private android.widget.LinearLayout suggestionPanel;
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
        if (searchOverlay != null && searchOverlay.getParent() != null) {
            ((ViewGroup) searchOverlay.getParent()).removeView(searchOverlay);
        }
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

    private static final int MAX_SUGGESTIONS = 6;

    /**
     * Bấm vào ô tìm kiếm -> chế độ tìm kiếm:
     *   header chỉ còn [←][thanh tìm kiếm] (ẩn giỏ hàng); trang phía dưới phủ nền tối mờ (mờ dần vào),
     *   trên cùng là thẻ gợi ý bo góc (trượt nhẹ xuống). Chạm vào nền mờ để thoát.
     */
    private void enterSearchMode() {
        if (searching || page.getContext() == null) return;
        searching = true;
        View back = root.findViewById(R.id.headerBack);
        View cart = root.findViewById(R.id.headerCart);
        if (back != null) { backVisibilityBefore = back.getVisibility(); back.setVisibility(View.VISIBLE); }
        if (cart != null) cart.setVisibility(View.GONE);
        showOverlay();
        showSuggestions();
    }

    private void exitSearchMode() {
        if (!searching) return;
        searching = false;
        exitedSearchAt = android.os.SystemClock.uptimeMillis();
        editSearch.removeCallbacks(debouncedSearch);
        View back = root.findViewById(R.id.headerBack);
        View cart = root.findViewById(R.id.headerCart);
        if (back != null) back.setVisibility(backVisibilityBefore);
        if (cart != null) cart.setVisibility(View.VISIBLE);
        hideOverlay();
        if (editSearch.hasFocus()) hideKeyboard();
    }

    private int dp(int value) {
        return Math.round(value * root.getResources().getDisplayMetrics().density);
    }

    private void showOverlay() {
        android.content.Context c = page.requireContext();
        if (searchOverlay == null) {
            searchOverlay = new android.widget.FrameLayout(c);
            searchScrim = new View(c);
            searchScrim.setBackgroundColor(0x59000000); // đen 35%: đủ tách lớp, không quá nặng
            searchScrim.setOnClickListener(v -> exitSearchMode());
            searchOverlay.addView(searchScrim, new android.widget.FrameLayout.LayoutParams(-1, -1));

            suggestionPanel = new android.widget.LinearLayout(c);
            suggestionPanel.setOrientation(android.widget.LinearLayout.VERTICAL);
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setColor(0xFFFFFFFF);
            bg.setCornerRadii(new float[]{0, 0, 0, 0, dp(16), dp(16), dp(16), dp(16)}); // bo 2 góc dưới
            suggestionPanel.setBackground(bg);
            suggestionPanel.setElevation(dp(6));
            suggestionPanel.setPadding(0, dp(4), 0, dp(8));
            suggestionPanel.setClickable(true); // chạm vào khoảng trống trong thẻ không thoát
            searchOverlay.addView(suggestionPanel, new android.widget.FrameLayout.LayoutParams(-1, -2, android.view.Gravity.TOP));
        }
        // Đặt lớp phủ ngay trên nội dung trang (cùng khung với layoutContent), dưới header.
        ViewGroup host = (ViewGroup) content.getParent();
        if (searchOverlay.getParent() == null) host.addView(searchOverlay, new ViewGroup.LayoutParams(-1, -1));
        searchOverlay.setVisibility(View.VISIBLE);
        searchScrim.animate().cancel();
        suggestionPanel.animate().cancel();
        searchScrim.setAlpha(0f);
        searchScrim.animate().alpha(1f).setDuration(ANIM_MS).start();
        suggestionPanel.setAlpha(0f);
        suggestionPanel.setTranslationY(-dp(12));
        suggestionPanel.animate().alpha(1f).translationY(0).setDuration(ANIM_MS)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    private void hideOverlay() {
        if (searchOverlay == null || searchOverlay.getParent() == null) return;
        searchScrim.animate().alpha(0f).setDuration(ANIM_MS).start();
        suggestionPanel.animate().alpha(0f).translationY(-dp(12)).setDuration(ANIM_MS)
                .withEndAction(() -> { if (!searching) searchOverlay.setVisibility(View.GONE); }).start();
    }

    /** Gợi ý: tối đa 6 sản phẩm (ảnh, tên, giá), lọc trong sản phẩm app đã tải. */
    private void showSuggestions() {
        if (!searching || suggestionPanel == null || page.getContext() == null) return;
        android.content.Context c = page.requireContext();
        String query = currentQuery();
        suggestionPanel.removeAllViews();
        suggestionPanel.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
        if (query.isEmpty()) {
            return; // chưa gõ: chỉ có nền mờ, không hiện thẻ gợi ý
        }
        String needle = fold(query);
        int count = 0;
        for (com.example.ecom.core.data.ShopProduct p : com.example.ecom.core.data.ShopCatalog.real()) {
            if (p.name == null || !fold(p.name).contains(needle)) continue;
            int productId = p.id;
            suggestionPanel.addView(row(c, p, p.name, com.example.ecom.core.ui.format.Formatter.money(p.price), v -> {
                exitSearchMode();
                AppRouter.toProductDetail(page, productId);
            }));
            if (++count == MAX_SUGGESTIONS) break;
        }
        if (count == 0) suggestionPanel.addView(hintRow(c, "Không có sản phẩm phù hợp"));
    }

    /** 1 dòng gợi ý: [ảnh] tên ........ giá; cả dòng bấm được, có hiệu ứng chạm. */
    private View row(android.content.Context c, com.example.ecom.core.data.ShopProduct p, String title, String price,
                     View.OnClickListener click) {
        android.widget.LinearLayout r = new android.widget.LinearLayout(c);
        r.setGravity(android.view.Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(10), dp(16), dp(10));
        android.util.TypedValue tv = new android.util.TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        r.setBackgroundResource(tv.resourceId);
        r.setOnClickListener(click);

        android.widget.ImageView icon = new android.widget.ImageView(c);
        android.graphics.drawable.GradientDrawable box = new android.graphics.drawable.GradientDrawable();
        box.setColor(0xFFF1F3F4);
        box.setCornerRadius(dp(8));
        icon.setBackground(box);
        icon.setClipToOutline(true);
        icon.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        com.example.ecom.core.ui.image.InlineImageLoader.load(icon, p.imageUrl,
                com.example.ecom.core.ui.shop.ShopViews.icon(p.category));
        android.widget.LinearLayout.LayoutParams iconLp = new android.widget.LinearLayout.LayoutParams(dp(44), dp(44));
        iconLp.setMarginEnd(dp(12));
        r.addView(icon, iconLp);

        android.widget.TextView name = new android.widget.TextView(c);
        name.setText(title);
        name.setTextSize(15);
        name.setTextColor(0xFF202124);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.addView(name, new android.widget.LinearLayout.LayoutParams(0, -2, 1));

        android.widget.TextView priceView = new android.widget.TextView(c);
        priceView.setText(price);
        priceView.setTextSize(13);
        priceView.setTextColor(0xFF5F6368);
        priceView.setPadding(dp(8), 0, 0, 0);
        r.addView(priceView);
        return r;
    }

    private View hintRow(android.content.Context c, String text) {
        android.widget.TextView t = new android.widget.TextView(c);
        t.setText(text);
        t.setTextSize(14);
        t.setTextColor(0xFF80868B);
        t.setPadding(dp(16), dp(14), dp(16), dp(14));
        return t;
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
        Bundle args = page.getArguments();
        String route = args != null ? args.getString(RouteTable.ARG_ROUTE) : null;
        bindBottomBar(page, bar, route);
    }

    /**
     * Gắn bottom bar: đánh dấu tab hiện tại, bấm tab để chuyển trang, badge số tin CSKH chưa đọc.
     * Trang tự vẽ bottom bar (Đơn hàng, Tôi) cũng gọi hàm này.
     */
    public static void bindBottomBar(Fragment page, BottomNavigationView bar, String route) {
        for (Tab tab : TABS) {
            if (tab.route.equals(route)) bar.setSelectedItemId(tab.menuId);
        }
        bar.setOnItemSelectedListener(item -> {
            if (item.getItemId() == R.id.tabChat) { AppRouter.toChat(page); return false; }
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

        // Badge tin nhắn CSKH chưa đọc, cập nhật theo WebSocket khi trang đang hiển thị
        com.example.ecom.core.ui.chat.ChatSocket socket = com.example.ecom.core.ui.chat.ChatSocket.get(bar.getContext());
        com.example.ecom.core.ui.chat.ChatSocket.Listener badge = new com.example.ecom.core.ui.chat.ChatSocket.Listener() {
            @Override public void onMessage(com.example.ecom.core.ui.chat.ChatMessage message) {}
            @Override public void onUnread(int count) { showChatBadge(bar, count); }
        };
        bar.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                socket.addListener(badge);
                showChatBadge(bar, socket.unread());
                socket.start();
            }
            @Override public void onViewDetachedFromWindow(View v) { socket.removeListener(badge); }
        });
    }

    private static void showChatBadge(BottomNavigationView bar, int count) {
        if (count <= 0) { bar.removeBadge(R.id.tabChat); return; }
        com.google.android.material.badge.BadgeDrawable b = bar.getOrCreateBadge(R.id.tabChat);
        b.setBackgroundColor(0xFFE53935);
        b.setMaxCharacterCount(3);
        b.setNumber(count);
    }

    /** Trang cài interface này sẽ được gọi khi người dùng bấm lại tab đang mở trên bottom bar. */
    public interface OnTabReselected {
        void onTabReselected();
    }
}
