package com.example.ecom.feature.profile.address;

import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.ecom.core.navigation.AppRouter;
import com.example.ecom.core.ui.base.BaseFragment;
import com.example.ecom.core.ui.shop.ShopViews;
import com.example.ecom.feature.profile.R;
import com.example.ecom.feature.profile.data.Address;
import com.example.ecom.feature.profile.data.AddressApi;

import java.util.List;

/** Sổ địa chỉ: xem, thêm, sửa, xóa, đặt mặc định. */
public class AddressListFragment extends BaseFragment {

    private AddressApi api;
    private LinearLayout list;

    public AddressListFragment() {
        super(R.layout.fragment_address_list);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        api = new AddressApi(requireContext());
        list = view.findViewById(R.id.addressList);
        view.findViewById(R.id.btnAddAddress).setOnClickListener(v -> AppRouter.toAddressEdit(this, 0));
    }

    /** Tải lại mỗi lần quay về (sau khi thêm/sửa). */
    @Override
    public void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        showLoading(true);
        api.list(apiCallback(addresses -> {
            showLoading(false);
            render(addresses);
        }));
    }

    private void render(List<Address> addresses) {
        Context c = requireContext();
        list.removeAllViews();
        if (addresses.isEmpty()) {
            TextView empty = ShopViews.text(c, getString(R.string.address_empty), 15, false);
            empty.setGravity(Gravity.CENTER);
            empty.setTextColor(ShopViews.MUTED);
            empty.setPadding(0, ShopViews.dp(c, 48), 0, 0);
            list.addView(empty, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        for (Address a : addresses) list.addView(card(c, a));
    }

    private View card(Context c, Address a) {
        LinearLayout box = ShopViews.column(c);
        int pad = ShopViews.dp(c, 16);
        box.setPadding(pad, pad, pad, ShopViews.dp(c, 8));
        box.setBackground(ShopViews.background(0xFFFFFFFF, 12, c));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = ShopViews.dp(c, 10);
        box.setLayoutParams(lp);

        LinearLayout head = ShopViews.row(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(ShopViews.text(c, a.receiverName + "  |  " + a.receiverPhone, 15, true),
                new LinearLayout.LayoutParams(0, -2, 1));
        if (a.isDefault) {
            TextView badge = ShopViews.text(c, getString(R.string.address_default), 12, true);
            badge.setTextColor(ShopViews.ORANGE);
            head.addView(badge);
        }
        box.addView(head);
        if (!a.label.isEmpty()) {
            TextView label = ShopViews.text(c, a.label, 13, false);
            label.setTextColor(ShopViews.MUTED);
            box.addView(label);
        }
        TextView address = ShopViews.text(c, a.address, 14, false);
        address.setPadding(0, ShopViews.dp(c, 4), 0, 0);
        box.addView(address);
        if (a.latitude != null) {
            TextView pin = ShopViews.text(c, "📍 " + getString(R.string.address_has_location), 12, false);
            pin.setTextColor(ShopViews.MUTED);
            box.addView(pin);
        }

        LinearLayout actions = ShopViews.row(c);
        actions.setGravity(Gravity.END);
        actions.addView(action(c, R.string.address_edit, v -> AppRouter.toAddressEdit(this, a.id)));
        if (!a.isDefault) {
            actions.addView(action(c, R.string.address_set_default, v ->
                    api.setDefault(a.id, apiCallback(x -> load()))));
        }
        actions.addView(action(c, R.string.address_delete, v -> new AlertDialog.Builder(c)
                .setMessage(R.string.address_delete_confirm)
                .setPositiveButton(R.string.address_delete, (d, w) -> api.delete(a.id, apiCallback(x -> load())))
                .setNegativeButton(android.R.string.cancel, null)
                .show()));
        box.addView(actions);
        return box;
    }

    private TextView action(Context c, int text, View.OnClickListener click) {
        TextView t = ShopViews.text(c, getString(text), 14, true);
        t.setTextColor(ShopViews.ORANGE);
        int p = ShopViews.dp(c, 10);
        t.setPadding(p, p, p, p);
        t.setOnClickListener(click);
        return t;
    }
}
