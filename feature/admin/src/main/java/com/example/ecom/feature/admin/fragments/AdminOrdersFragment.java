package com.example.ecom.feature.admin.fragments;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.recyclerview.widget.*;
import com.example.ecom.feature.admin.R;
import com.example.ecom.feature.admin.adapters.*;
import com.example.ecom.feature.admin.utils.*;
import com.example.ecom.feature.admin.data.*;
import com.example.ecom.feature.admin.navigation.AdminRouter;
import java.util.*;

public class AdminOrdersFragment extends AdminFragment {
    private AdminOrderAdapter adapter;
    private EditText search, userFilter;
    private int selected;
    private AdminPager<AdminOrder> pager;
    private static final String[] STATUSES = {"PENDING","SHIPPING","DELIVERED","CANCELLED"};
    @Override protected int layout() { return R.layout.fragment_admin_orders; }
    @Override protected void bind(View view) {
        search = view.findViewById(R.id.inputSearch);
        userFilter = view.findViewById(R.id.inputUserId);
        adapter = new AdminOrderAdapter(item -> AdminRouter.toAdminOrderDetail(this, item.id));
        RecyclerView list = view.findViewById(R.id.adminList);
        list.setLayoutManager(new LinearLayoutManager(requireContext())); list.setAdapter(adapter);
        pageOnScroll(list);
        pullToRefresh(view.findViewById(R.id.adminRefresh));
        AutoCompleteTextView filter = view.findViewById(R.id.inputFilter);
        List<String> choices = new ArrayList<>(); choices.add(getString(R.string.admin_all_statuses));
        for (String status : STATUSES) choices.add(AdminUi.status(requireContext(), status));
        AdminUi.dropdown(filter, choices); filter.setText(choices.get(selected), false);
        filter.setOnItemClickListener((a,b,index,id) -> { selected=index; refresh(); });
        AdminUi.watch(search, () -> { if (pager != null) render(pager); });
        view.findViewById(R.id.btnFilterOrders).setOnClickListener(v -> refresh());
        view.findViewById(R.id.btnToggleOrderFilters).setOnClickListener(v -> {
            View filters=root.findViewById(R.id.advancedOrderFilters);
            filters.setVisibility(filters.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);
        });
    }
    @Override protected void refresh() {
        Long userId = null;
        String text = userFilter.getText().toString().trim();
        if (!text.isEmpty()) {
            try { userId = Long.parseLong(text); if (userId <= 0) throw new NumberFormatException(); }
            catch (NumberFormatException e) { userFilter.setError(getString(R.string.admin_invalid_user_id)); return; }
        }
        final Long id = userId;
        showPager(adminViewModel.orderPager(selected==0?null:STATUSES[selected-1], id), this::render);
    }
    /** Lọc trạng thái/khách ở server (phân trang); ô tìm mã đơn/tên khách lọc trên các trang đã tải. */
    private void render(AdminPager<AdminOrder> pager) {
        if (root == null) return;
        this.pager = pager;
        String query = AdminUi.normalize(search.getText().toString());
        List<AdminOrder> result = new ArrayList<>();
        for (AdminOrder order : pager.items())
            if (AdminUi.normalize(getString(R.string.admin_order_code, order.id) + " " + order.userName).contains(query)) result.add(order);
        adapter.submit(result);
        AdminUi.text(root, R.id.textResultCount, getString(R.string.admin_results, query.isEmpty() ? (int) pager.total() : result.size()));
        root.findViewById(R.id.emptyState).setVisibility(result.isEmpty()?View.VISIBLE:View.GONE);
    }
}
