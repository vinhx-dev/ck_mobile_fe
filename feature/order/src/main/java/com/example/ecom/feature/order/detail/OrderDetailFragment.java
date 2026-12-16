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

        // Sự kiện
        btnCancel.setOnClickListener(v -> vm.cancel(apiCallback(order ->
                toast(getString(R.string.msg_order_cancelled)))));
        btnReceived.setOnClickListener(v -> vm.confirmReceived(apiCallback(order ->
                toast(getString(R.string.msg_order_received)))));

        // Render
        observe(vm.getOrder(), o -> {
            textStatus.setText(getString(R.string.order_status, Formatter.orderStatus(o.status)));
            textDate.setText(getString(R.string.order_date, Formatter.dateTime(o.createdAt)));
            textAddress.setVisibility(o.address.isEmpty() ? View.GONE : View.VISIBLE);
            textAddress.setText(getString(R.string.order_address, o.address));

            layoutItems.removeAllViews();
            LayoutInflater inflater = LayoutInflater.from(requireContext());
            for (OrderItem i : o.items) {
                View line = inflater.inflate(R.layout.item_order_detail_line, layoutItems, false);
                ((TextView) line.findViewById(R.id.textLineName)).setText(i.productName);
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
        });

        vm.load(requireArguments().getInt(AppPages.ARG_ORDER_ID));
    }
}
