package com.example.ecom.feature.admin.fragments;
import android.view.View;
import android.widget.*;
import androidx.recyclerview.widget.*;
import com.example.ecom.feature.admin.R;
import com.example.ecom.feature.admin.AdminViewModel;
import com.example.ecom.feature.admin.adapters.*;
import com.example.ecom.feature.admin.utils.*;
import com.example.ecom.feature.admin.data.*;
import com.example.ecom.feature.admin.navigation.AdminRouter;
import java.util.*;

/** Danh sách sản phẩm: tìm theo tên + lọc danh mục trên server, phân trang offset, dùng cache của AdminViewModel. */
public class AdminProductsFragment extends AdminFragment {
    private AdminProductAdapter adapter;
    private EditText search;
    private AutoCompleteTextView filter;
    private long categoryId;
    private List<AdminCategory> categories = new ArrayList<>();
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable searchRequest = () -> { if (root != null) showProducts(); };
    @Override protected int layout() { return R.layout.fragment_admin_products; }
    @Override protected void bind(View view) {
        search = view.findViewById(R.id.inputSearch);
        adapter = new AdminProductAdapter(item -> AdminRouter.toAdminProductDetail(this, item.id));
        RecyclerView list = view.findViewById(R.id.adminList);
        list.setLayoutManager(new LinearLayoutManager(requireContext())); list.setAdapter(adapter);
        pageOnScroll(list);
        pullToRefresh(view.findViewById(R.id.adminRefresh));
        filter = view.findViewById(R.id.inputFilter);
        filter.setOnItemClickListener((a,b,index,id) -> {
            categoryId = index == 0 ? 0 : categories.get(index - 1).id; showProducts();
        });
        AdminUi.watch(search, () -> { handler.removeCallbacks(searchRequest); handler.postDelayed(searchRequest, 400); });
        view.findViewById(R.id.btnAddProduct).setOnClickListener(v -> AdminRouter.toAdminProductForm(this, 0));
        view.findViewById(R.id.btnCategories).setOnClickListener(v -> AdminRouter.toAdminCategories(this));
    }
    @Override protected void refresh() {
        this.<List<AdminCategory>>load(adminViewModel::categories, data -> {
            categories = data;
            List<String> choices = new ArrayList<>(); choices.add(getString(R.string.admin_all_categories));
            int selected = 0;
            for (AdminCategory c : categories) { choices.add(c.name); if (c.id == categoryId) selected = choices.size()-1; }
            if (selected == 0) categoryId = 0;
            AdminUi.dropdown(filter, choices); filter.setText(choices.get(selected), false);
            showProducts();
        });
    }
    private void showProducts() {
        handler.removeCallbacks(searchRequest);
        showPager(adminViewModel.productPager(search.getText().toString().trim(), categoryId), this::render);
    }
    private void render(AdminPager<AdminProduct> pager) {
        if (root == null || adapter == null) return;
        adapter.submit(new ArrayList<>(pager.items()));
        AdminUi.text(root, R.id.textResultCount, getString(R.string.admin_results, (int) pager.total()));
        root.findViewById(R.id.emptyState).setVisibility(pager.items().isEmpty() ? View.VISIBLE : View.GONE);
    }
    @Override public void onDestroyView() { handler.removeCallbacks(searchRequest); super.onDestroyView(); }
}
