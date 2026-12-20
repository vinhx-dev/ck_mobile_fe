package com.example.ecom.feature.order.detail;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.ecom.core.navigation.AppPages;
import com.example.ecom.core.navigation.AppRouter;
import com.example.ecom.core.ui.base.BaseFragment;
import com.example.ecom.core.ui.format.Formatter;
import com.example.ecom.core.ui.shop.ProductImages;
import com.example.ecom.feature.order.R;
import com.example.ecom.feature.order.data.OrderItem;

/** Chi tiết đơn hàng + huỷ đơn. ≈ OrderDetailPage.jsx */
public class OrderDetailFragment extends BaseFragment {

    public OrderDetailFragment() {
        super(R.layout.fragment_order_detail);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        OrderDetailViewModel vm = viewModel(OrderDetailViewModel.class);

        TextView textStatus = view.findViewById(R.id.textStatus);
        TextView textDate = view.findViewById(R.id.textDate);
        TextView textAddress = view.findViewById(R.id.textAddress);
        ViewGroup layoutItems = view.findViewById(R.id.layoutItems);
        TextView textTotal = view.findViewById(R.id.textTotal);
        Button btnCancel = view.findViewById(R.id.btnCancel);
        Button btnReceived = view.findViewById(R.id.btnReceived);
        Button btnPayAgain = view.findViewById(R.id.btnPayAgain);
        TextView textPayment = view.findViewById(R.id.textPayment);

        // Sự kiện
        btnCancel.setOnClickListener(v -> vm.cancel(apiCallback(order ->
                toast(getString(R.string.msg_order_cancelled)))));
        Button btnReview = view.findViewById(R.id.btnReview);
        TextView textMyReview = view.findViewById(R.id.textMyReview);
        int orderId = requireArguments().getInt(AppPages.ARG_ORDER_ID);
        // Đã nhận hàng -> nút chuyển thành "Đánh giá"; mở luôn hộp thoại đánh giá (có "Để sau" để thoát)
        btnReceived.setOnClickListener(v -> vm.confirmReceived(apiCallback(order -> {
            toast(getString(R.string.msg_order_received));
            openReview(orderId, btnReview, textMyReview);
        })));
        btnReview.setOnClickListener(v -> openReview(orderId, btnReview, textMyReview));

        btnPayAgain.setOnClickListener(v -> vm.payAgain(requireContext(), apiCallback(status ->
                toast("PAID".equals(status.optString("paymentStatus"))
                        ? "Thanh toán thành công" : "Thanh toán không thành công"))));

        // Render
        observe(vm.getOrder(), o -> {
            textStatus.setText(getString(R.string.order_status, Formatter.orderStatus(o.status)));
            textDate.setText(getString(R.string.order_date, Formatter.dateTime(o.createdAt)));
            textAddress.setVisibility(o.address.isEmpty() ? View.GONE : View.VISIBLE);
            textAddress.setText(getString(R.string.order_address, o.address));
            textPayment.setText(getString(R.string.order_payment, o.paymentText()));

            layoutItems.removeAllViews();
            LayoutInflater inflater = LayoutInflater.from(requireContext());
            for (OrderItem i : o.items) {
                View line = inflater.inflate(R.layout.item_order_detail_line, layoutItems, false);
                ((TextView) line.findViewById(R.id.textLineName)).setText(
                        i.size.isEmpty() ? i.productName : i.productName + " (Size " + i.size + ")");
                ((TextView) line.findViewById(R.id.textLineQuantity)).setText("x" + i.quantity);
                ((TextView) line.findViewById(R.id.textLinePrice)).setText(Formatter.money(i.price * i.quantity));
                ImageView image = line.findViewById(R.id.imgLine);
                ProductImages.load(image, i.productId, i.image, R.drawable.ic_placeholder_clothing);
                // Bấm ảnh -> mở trang chi tiết của sản phẩm đó
                image.setOnClickListener(v -> AppRouter.toProductDetail(this, i.productId));
                layoutItems.addView(line);
            }
            textTotal.setText(getString(R.string.order_total, Formatter.money(o.total)));
            btnCancel.setVisibility(o.canCancel() ? View.VISIBLE : View.GONE);
            btnReceived.setVisibility(o.canConfirmReceived() ? View.VISIBLE : View.GONE);
            if ("DELIVERED".equals(o.status)) loadReview(orderId, btnReview, textMyReview);
            else { btnReview.setVisibility(View.GONE); textMyReview.setVisibility(View.GONE); }
            btnPayAgain.setVisibility(o.canPayAgain() ? View.VISIBLE : View.GONE);
        });

        vm.load(requireArguments().getInt(AppPages.ARG_ORDER_ID));
    }

    /** Đơn đã giao: chưa đánh giá -> nút "Đánh giá"; đã đánh giá -> hiện lại đánh giá của mình. */
    private void loadReview(int orderId, Button btnReview, TextView textMyReview) {
        com.example.ecom.core.api.ApiClient.getInstance(requireContext()).get("/orders/" + orderId + "/review", null,
                d -> d == null ? null : com.example.ecom.core.ui.review.Review.from((org.json.JSONObject) d),
                new com.example.ecom.core.api.ApiCallback<com.example.ecom.core.ui.review.Review>() {
                    @Override public void onSuccess(com.example.ecom.core.ui.review.Review r) {
                        if (!isUiActive()) return;
                        showReview(r, btnReview, textMyReview);
                    }
                    @Override public void onError(String message, int status) {}
                });
    }

    private void showReview(com.example.ecom.core.ui.review.Review r, Button btnReview, TextView textMyReview) {
        btnReview.setVisibility(r == null ? View.VISIBLE : View.GONE);
        textMyReview.setVisibility(r == null ? View.GONE : View.VISIBLE);
        if (r != null) {
            StringBuilder stars = new StringBuilder();
            for (int i = 1; i <= 5; i++) stars.append(i <= r.rating ? "★" : "☆");
            String prefix = "Đánh giá của bạn: ";
            android.text.SpannableString text = new android.text.SpannableString(prefix + stars + (r.comment != null ? "\n" + r.comment : ""));
            text.setSpan(new android.text.style.ForegroundColorSpan(com.example.ecom.core.ui.review.ReviewViews.STAR),
                    prefix.length(), prefix.length() + 5, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            textMyReview.setText(text);
        }
    }

    private void openReview(int orderId, Button btnReview, TextView textMyReview) {
        if (!isUiActive()) return;
        com.example.ecom.core.ui.review.ReviewViews.showDialog(requireContext(), null, (rating, comment) ->
                com.example.ecom.core.api.ApiClient.getInstance(requireContext()).post("/orders/" + orderId + "/review",
                        com.example.ecom.core.api.ApiClient.json("rating", rating, "comment", comment),
                        d -> com.example.ecom.core.ui.review.Review.from((org.json.JSONObject) d),
                        apiCallback(r -> { toast("Cảm ơn bạn đã đánh giá!"); showReview(r, btnReview, textMyReview); })));
    }
}
