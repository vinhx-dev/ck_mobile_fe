package com.example.ecom.feature.order.list;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ecom.core.navigation.AppRouter;
import com.example.ecom.core.ui.base.BaseFragment;
import com.example.ecom.feature.order.R;
import com.example.ecom.feature.order.data.Order;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/** Trang Trạng thái đơn hàng. ≈ OrdersPage.jsx */
public class OrdersFragment extends BaseFragment {

    /** Tabs: {khóa lọc, nhãn}. "ALL" = tất cả, "UNPAID" = chờ thanh toán, còn lại = mã trạng thái đơn. */
    private static final String[][] TABS = {
            {"ALL", "Tất cả"}, {"UNPAID", "Chờ thanh toán"}, {Order.STATUS_PENDING, "Đang xử lý"},
            {Order.STATUS_SHIPPING, "Đang giao"}, {"DELIVERED", "Đã giao"}, {"CANCELLED", "Đã hủy"}};
    private String selectedTab = "ALL";
    private java.util.List<Order> allOrders = java.util.Collections.emptyList();

    private static boolean matches(Order o, String tab) {
        if ("ALL".equals(tab)) return true;
        if ("UNPAID".equals(tab)) return o.canPayAgain();
        return tab.equals(o.status);
    }

    public OrdersFragment() {
        super(R.layout.fragment_order_status);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        OrdersViewModel vm = viewModel(OrdersViewModel.class);

        // Thiết lập Bottom Navigation Bar
        BottomNavigationView bottomBar = view.findViewById(com.example.ecom.core.ui.R.id.bottomBar);
        if (bottomBar != null) com.example.ecom.core.ui.layout.PageLayout.bindBottomBar(this, bottomBar, com.example.ecom.core.navigation.AppPages.ORDERS);

        TextView textEmpty = view.findViewById(R.id.textEmpty);
        RecyclerView recycler = view.findViewById(R.id.recyclerOrderStatus);

        OrderAdapter adapter = new OrderAdapter(
                order -> AppRouter.toOrderDetail(this, order.id),
                this::confirmCancelOrder
        );
        adapter.setOnReviewClick(order -> com.example.ecom.core.ui.review.ReviewViews.showDialog(requireContext(), null, (rating, comment) ->
                com.example.ecom.core.api.ApiClient.getInstance(requireContext()).post("/orders/" + order.id + "/review",
                        com.example.ecom.core.api.ApiClient.json("rating", rating, "comment", comment), null,
                        apiCallback(r -> { toast("Cảm ơn bạn đã đánh giá!"); adapter.markReviewed(order.id); }))));
        adapter.setOnPayClick(order -> payOrder(order, vm));
        // Đơn nào đã đánh giá -> không hiện nút "Đánh giá"
        com.example.ecom.core.api.ApiClient.getInstance(requireContext()).get("/reviews/mine", null,
                com.example.ecom.core.ui.review.Review::list,
                new com.example.ecom.core.api.ApiCallback<java.util.List<com.example.ecom.core.ui.review.Review>>() {
                    @Override public void onSuccess(java.util.List<com.example.ecom.core.ui.review.Review> list) {
                        if (!isUiActive()) return;
                        java.util.List<Integer> ids = new java.util.ArrayList<>();
                        for (com.example.ecom.core.ui.review.Review r : list) ids.add((int) r.orderId);
                        adapter.setReviewed(ids);
                    }
                    @Override public void onError(String message, int status) {}
                });
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        recycler.setAdapter(adapter);

        // Tabs lọc theo trạng thái (lọc ngay trên danh sách đã tải, không gọi lại server)
        com.google.android.material.chip.ChipGroup tabs = view.findViewById(R.id.chipOrderTabs);
        Runnable render = () -> {
            java.util.List<Order> shown = new java.util.ArrayList<>();
            for (Order o : allOrders) if (matches(o, selectedTab)) shown.add(o);
            adapter.submit(shown);
            if (textEmpty != null) {
                textEmpty.setText(allOrders.isEmpty() ? "Bạn chưa có đơn hàng nào" : "Không có đơn hàng nào ở mục này");
                textEmpty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
            }
        };
        for (int i = 0; i < TABS.length; i++) {
            com.google.android.material.chip.Chip chip = new com.google.android.material.chip.Chip(requireContext());
            chip.setId(View.generateViewId());
            chip.setText(TABS[i][1]);
            chip.setCheckable(true);
            chip.setCheckedIconVisible(false);
            chip.setChipStrokeWidth(0);
            chip.setChipBackgroundColorResource(R.color.order_tab_bg);
            chip.setTextColor(androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.order_tab_text));
            String key = TABS[i][0];
            chip.setChecked(key.equals(selectedTab));
            chip.setOnCheckedChangeListener((b, checked) -> {
                if (!checked) return;
                selectedTab = key;
                render.run();
                b.getParent().requestChildFocus(b, b); // kéo tab vừa chọn vào tầm nhìn
            });
            tabs.addView(chip);
        }

        // Render
        observe(vm.getOrders(), orders -> {
            allOrders = orders;
            render.run();
        });

        vm.refresh();
    }

    /** Lấy link VNPAY mới cho đơn chưa thanh toán, mở cổng thanh toán, xong thì tải lại danh sách. */
    private void payOrder(Order order, OrdersViewModel vm) {
        android.content.Context c = requireContext();
        new com.example.ecom.feature.order.data.CheckoutApi(c).retryVnpay(order.checkoutCode, order.id, apiCallback(result ->
                com.example.ecom.feature.order.checkout.VnpayPayment.open(c, result.optString("paymentUrl"),
                        new com.example.ecom.core.api.ApiCallback<org.json.JSONObject>() {
                            @Override public void onSuccess(org.json.JSONObject status) {
                                if (!isUiActive()) return;
                                toast("Thanh toán thành công");
                                vm.refresh();
                            }
                            @Override public void onError(String message, int code) {
                                if (!isUiActive()) return;
                                toast(message);
                                vm.refresh();
                            }
                        })));
    }

    private void confirmCancelOrder(Order order) {
        OrdersViewModel vm = viewModel(OrdersViewModel.class);
        new AlertDialog.Builder(requireContext())
                .setTitle("Xác nhận hủy đơn")
                .setMessage("Bạn có chắc chắn muốn hủy đơn hàng #" + order.id + " này không?")
                .setPositiveButton("Hủy đơn", (dialog, which) -> {
                    vm.cancelOrder(order.id, apiCallback(res -> {
                        toast("Đã hủy đơn hàng #" + order.id + " thành công");
                        vm.refresh();
                    }));
                })
                .setNegativeButton("Bỏ qua", null)
                .show();
    }
}
