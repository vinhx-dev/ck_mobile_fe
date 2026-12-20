package com.example.ecom.feature.order.list;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ecom.core.ui.format.Formatter;
import com.example.ecom.feature.order.R;
import com.example.ecom.core.ui.shop.ProductImages;
import com.example.ecom.feature.order.data.Order;
import com.example.ecom.feature.order.data.OrderItem;

import java.util.ArrayList;
import java.util.List;

/** Danh sách đơn hàng. ≈ <OrderList items onItemClick/> */
public class OrderAdapter extends RecyclerView.Adapter<OrderAdapter.VH> {

    public interface OnItemClick {
        void onClick(Order order);
    }

    public interface OnCancelClick {
        void onCancel(Order order);
    }

    public interface OnPayClick {
        void onPay(Order order);
    }

    private OnPayClick onPayClick;

    public void setOnPayClick(OnPayClick l) { onPayClick = l; }

    public interface OnReviewClick {
        void onReview(Order order);
    }

    private final List<Order> items = new ArrayList<>();
    /** Đơn đã đánh giá (đơn đã giao không có trong đây thì hiện nút "Đánh giá"). */
    private final java.util.Set<Integer> reviewed = new java.util.HashSet<>();
    private boolean reviewsLoaded;
    private OnReviewClick onReviewClick;

    public void setOnReviewClick(OnReviewClick l) { onReviewClick = l; }

    public void setReviewed(java.util.Collection<Integer> orderIds) {
        reviewed.clear();
        reviewed.addAll(orderIds);
        reviewsLoaded = true;
        notifyDataSetChanged();
    }

    public void markReviewed(int orderId) {
        reviewed.add(orderId);
        notifyDataSetChanged();
    }
    private final OnItemClick onItemClick;
    private final OnCancelClick onCancelClick;

    public OrderAdapter(OnItemClick onItemClick, OnCancelClick onCancelClick) {
        this.onItemClick = onItemClick;
        this.onCancelClick = onCancelClick;
    }

    public void submit(List<Order> data) {
        items.clear();
        items.addAll(data);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_order_status, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Order o = items.get(position);

        // Tên sản phẩm
        if (o.items != null && !o.items.isEmpty()) {
            String name = o.items.get(0).productName;
            if (o.items.size() > 1) {
                name += " (+ " + (o.items.size() - 1) + " sản phẩm khác)";
            }
            h.productName.setText(name);
            OrderItem first = o.items.get(0);
            ProductImages.load(h.image, first.productId, first.image, R.drawable.ic_placeholder_clothing);
        } else {
            h.image.setImageResource(R.drawable.ic_placeholder_clothing);
            h.productName.setText("Đơn hàng #" + o.id);
        }

        // Giá sản phẩm
        h.productPrice.setText(Formatter.money(o.total));

        // Trạng thái đơn hàng + Màu chấm tròn
        String statusText;
        int dotColor;

        if (Order.STATUS_PENDING.equals(o.status)) {
            statusText = "Đang xử lý";
            dotColor = 0xFFFFA000;
        } else if ("SHIPPING".equals(o.status)) {
            statusText = "Đang giao";
            dotColor = 0xFF1E88E5;
        } else if ("DELIVERED".equals(o.status)) {
            statusText = "Đã giao";
            dotColor = 0xFF4CAF50;
        } else if ("CANCELLED".equals(o.status)) {
            statusText = "Đã hủy";
            dotColor = 0xFFE53935;
        } else {
            statusText = Formatter.orderStatus(o.status);
            dotColor = 0xFF9E9E9E;
        }

        h.statusName.setText(statusText);
        if (h.statusDot != null && h.statusDot.getBackground() != null) {
            h.statusDot.getBackground().mutate().setTint(dotColor);
        }

        // Hàng nút dưới thẻ: Hủy đơn (chờ xử lý / đang giao) hoặc Đánh giá (đã giao, chưa đánh giá)
        boolean canReview = "DELIVERED".equals(o.status) && reviewsLoaded && !reviewed.contains(o.id) && onReviewClick != null;
        if (o.canCancel() && onCancelClick != null) {
            ((TextView) h.btnCancel).setText("Hủy đơn");
            h.btnCancel.setVisibility(View.VISIBLE);
            h.btnCancel.setOnClickListener(v -> onCancelClick.onCancel(o));
        } else if (canReview) {
            ((TextView) h.btnCancel).setText("Đánh giá");
            h.btnCancel.setVisibility(View.VISIBLE);
            h.btnCancel.setOnClickListener(v -> onReviewClick.onReview(o));
        } else {
            h.btnCancel.setVisibility(View.GONE);
        }

        // Đơn trực tuyến chưa thanh toán: hiện thêm nút "Thanh toán" cạnh "Hủy đơn"
        if (o.canPayAgain() && onPayClick != null) {
            h.btnPay.setVisibility(View.VISIBLE);
            h.btnPay.setOnClickListener(v -> onPayClick.onPay(o));
        } else {
            h.btnPay.setVisibility(View.GONE);
        }
        // Không có nút nào thì ẩn luôn hàng nút để thẻ gọn
        ((View) h.btnCancel.getParent()).setVisibility(
                h.btnCancel.getVisibility() == View.VISIBLE || h.btnPay.getVisibility() == View.VISIBLE ? View.VISIBLE : View.GONE);

        h.itemView.setOnClickListener(v -> onItemClick.onClick(o));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView productName, productPrice, statusName;
        final View statusDot, btnCancel, btnPay;
        final ImageView image;

        VH(View v) {
            super(v);
            image = v.findViewById(R.id.imgProduct);
            productName = v.findViewById(R.id.textProductName);
            productPrice = v.findViewById(R.id.textProductPrice);
            statusName = v.findViewById(R.id.textStatusName);
            statusDot = v.findViewById(R.id.viewStatusDot);
            btnCancel = v.findViewById(R.id.btnCancelOrder);
            btnPay = v.findViewById(R.id.btnPayOrder);
        }
    }
}
