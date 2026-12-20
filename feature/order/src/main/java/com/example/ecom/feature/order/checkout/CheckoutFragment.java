package com.example.ecom.feature.order.checkout;

import android.content.Context;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.data.UserActivityTracker;
import com.example.ecom.core.navigation.AppPages;
import com.example.ecom.core.navigation.AppRouter;
import com.example.ecom.core.ui.base.BaseFragment;
import com.example.ecom.core.ui.format.Formatter;
import com.example.ecom.core.ui.shop.ProductImages;
import com.example.ecom.core.ui.shop.ShopViews;
import com.example.ecom.feature.order.R;
import com.example.ecom.feature.order.data.CheckoutApi;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Trang thanh toán: xem lại sản phẩm (size, số lượng, giá), nhập thông tin giao hàng,
 * chọn COD hoặc VNPAY rồi đặt hàng. Mở từ giỏ hàng (cartItemIds) hoặc Mua ngay (productId).
 */
public class CheckoutFragment extends BaseFragment {

    private CheckoutApi api;
    private LinearLayout content;
    private TextView totalText;
    private MaterialButton placeButton;
    private TextInputEditText noteInput;
    private RadioGroup paymentGroup;
    private final JSONArray productIds = new JSONArray();
    /** Sổ địa chỉ của người dùng; selected = địa chỉ đang chọn (null -> nhập tay). */
    private final java.util.List<JSONObject> addresses = new java.util.ArrayList<>();
    private JSONObject selected;
    private JSONObject preview;
    private LinearLayout shippingBox;
    private boolean busy;

    public CheckoutFragment() {
        super(R.layout.fragment_checkout);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        api = new CheckoutApi(requireContext());
        content = view.findViewById(R.id.checkoutContent);
        totalText = view.findViewById(R.id.textCheckoutTotal);
        placeButton = view.findViewById(R.id.btnPlaceOrder);
        placeButton.setOnClickListener(v -> placeOrder());
        loadPreview();
    }

    /** Quay lại từ trang sổ địa chỉ: tải lại danh sách để thấy địa chỉ vừa thêm/sửa. */
    @Override
    public void onResume() {
        super.onResume();
        if (preview != null) loadAddresses();
    }

    private void loadAddresses() {
        com.example.ecom.core.api.ApiClient.getInstance(requireContext()).get("/addresses", null,
                data -> (JSONArray) data, new ApiCallback<JSONArray>() {
                    @Override public void onSuccess(JSONArray arr) {
                        if (!isUiActive()) return;
                        addresses.clear();
                        for (int i = 0; i < arr.length(); i++) addresses.add(arr.optJSONObject(i));
                        // Giữ địa chỉ đang chọn nếu còn; không thì lấy mặc định (đứng đầu danh sách).
                        JSONObject keep = null;
                        for (JSONObject a : addresses) {
                            if (selected != null && a.optLong("id") == selected.optLong("id")) keep = a;
                        }
                        selected = keep != null ? keep : (addresses.isEmpty() ? null : addresses.get(0));
                        renderShipping();
                    }

                    @Override public void onError(String message, int code) {
                        if (isUiActive()) renderShipping();
                    }
                });
    }

    /** Nguồn hàng lấy từ tham số trang: giỏ hàng hoặc mua ngay. */
    private JSONObject source() throws JSONException {
        Bundle args = requireArguments();
        JSONObject body = new JSONObject();
        String productId = args.getString(AppPages.ARG_PRODUCT_ID, "");
        if (!productId.isEmpty()) {
            body.put("productId", Long.parseLong(productId));
            body.put("quantity", Integer.parseInt(args.getString(AppPages.ARG_QUANTITY, "1")));
            String size = args.getString(AppPages.ARG_SIZE, "");
            if (!size.isEmpty()) body.put("size", size);
        } else {
            JSONArray ids = new JSONArray();
            for (String id : args.getString(AppPages.ARG_CART_ITEM_IDS, "").split(",")) {
                if (!id.trim().isEmpty()) ids.put(Long.parseLong(id.trim()));
            }
            body.put("cartItemIds", ids);
        }
        return body;
    }

    private void loadPreview() {
        showLoading(true);
        try {
            api.preview(source(), apiCallback(data -> {
                showLoading(false);
                render(data);
            }));
        } catch (JSONException | NumberFormatException e) {
            toast("Dữ liệu đơn hàng không hợp lệ");
            AppRouter.back(this);
        }
    }

    // ---------- Giao diện ----------

    private void render(JSONObject data) {
        Context c = requireContext();
        content.removeAllViews();

        preview = data;
        // Thông tin giao hàng: địa chỉ chọn từ sổ địa chỉ, hoặc nhập tay nếu sổ trống
        LinearLayout shipping = section(c, getString(R.string.checkout_shipping));
        shippingBox = ShopViews.column(c);
        shipping.addView(shippingBox);
        renderShipping();
        loadAddresses();

        // Sản phẩm: ảnh, tên, size, số lượng, thành tiền
        LinearLayout items = section(c, getString(R.string.checkout_items));
        JSONArray lines = data.optJSONArray("lines");
        for (int i = 0; lines != null && i < lines.length(); i++) {
            JSONObject l = lines.optJSONObject(i);
            productIds.put(l.optLong("productId"));
            items.addView(line(c, l));
        }

        // Phương thức thanh toán
        LinearLayout payment = section(c, getString(R.string.checkout_payment));
        paymentGroup = new RadioGroup(c);
        RadioButton cod = radio(c, R.string.checkout_cod);
        RadioButton vnpay = radio(c, R.string.checkout_vnpay);
        paymentGroup.addView(cod);
        paymentGroup.addView(vnpay);
        cod.setChecked(true);
        paymentGroup.setOnCheckedChangeListener((g, id) -> placeButton.setText(
                id == vnpay.getId() ? R.string.checkout_pay_vnpay : R.string.checkout_place_order));
        payment.addView(paymentGroup);

        totalText.setText(Formatter.money(data.optLong("totalAmount")));
        placeButton.setEnabled(true);
    }

    private void renderShipping() {
        if (shippingBox == null || preview == null) return;
        Context c = requireContext();
        shippingBox.removeAllViews();
        if (selected != null) {
            TextView who = ShopViews.text(c, opt(selected, "receiverName") + "  |  " + opt(selected, "receiverPhone"), 15, true);
            shippingBox.addView(who);
            TextView where = ShopViews.text(c, (opt(selected, "label").isEmpty() ? "" : "[" + opt(selected, "label") + "] ")
                    + opt(selected, "address"), 14, false);
            where.setPadding(0, ShopViews.dp(c, 4), 0, 0);
            shippingBox.addView(where);
            shippingBox.addView(link(c, getString(R.string.checkout_change_address), v -> pickAddress()));
            return;
        }
        // Chưa có địa chỉ: không nhập tay, bấm để sang trang thêm địa chỉ
        LinearLayout add = ShopViews.row(c);
        add.setGravity(Gravity.CENTER_VERTICAL);
        int pad = ShopViews.dp(c, 14);
        add.setPadding(pad, pad, pad, pad);
        android.graphics.drawable.GradientDrawable dash = new android.graphics.drawable.GradientDrawable();
        dash.setCornerRadius(ShopViews.dp(c, 6));
        dash.setStroke(ShopViews.dp(c, 1), ShopViews.ORANGE, ShopViews.dp(c, 6), ShopViews.dp(c, 4));
        add.setBackground(dash);
        TextView plus = ShopViews.text(c, "+  Thêm địa chỉ giao hàng", 15, true);
        plus.setTextColor(ShopViews.ORANGE);
        add.addView(plus);
        add.setOnClickListener(v -> AppRouter.toAddressEdit(this, 0));
        shippingBox.addView(add, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Hộp thoại chọn 1 địa chỉ trong sổ, kèm nút mở trang quản lý. */
    private void pickAddress() {
        String[] items = new String[addresses.size()];
        int checked = -1;
        for (int i = 0; i < items.length; i++) {
            JSONObject a = addresses.get(i);
            items[i] = opt(a, "receiverName") + " | " + opt(a, "receiverPhone") + "\n" + opt(a, "address")
                    + (a.optBoolean("isDefault") ? "\n(" + getString(R.string.checkout_default_address) + ")" : "");
            if (selected != null && a.optLong("id") == selected.optLong("id")) checked = i;
        }
        new androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle(R.string.checkout_pick_address)
                .setSingleChoiceItems(items, checked, (d, which) -> {
                    selected = addresses.get(which);
                    renderShipping();
                    d.dismiss();
                })
                .setNeutralButton(R.string.checkout_manage_address, (d, w) -> AppRouter.toAddresses(this))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private TextView link(Context c, String text, View.OnClickListener click) {
        TextView t = ShopViews.text(c, text, 14, true);
        t.setTextColor(ShopViews.ORANGE);
        t.setPadding(0, ShopViews.dp(c, 10), 0, ShopViews.dp(c, 4));
        t.setOnClickListener(click);
        return t;
    }

    private View line(Context c, JSONObject l) {
        LinearLayout row = ShopViews.row(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, ShopViews.dp(c, 6), 0, ShopViews.dp(c, 6));
        ImageView image = new ImageView(c);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        ProductImages.load(image, (int) l.optLong("productId"), opt(l, "image"), R.drawable.ic_placeholder_clothing);
        int size = ShopViews.dp(c, 64);
        row.addView(image, new LinearLayout.LayoutParams(size, size));

        LinearLayout info = ShopViews.column(c);
        info.setPadding(ShopViews.dp(c, 12), 0, 0, 0);
        TextView name = ShopViews.text(c, opt(l, "name"), 15, true);
        name.setMaxLines(2);
        info.addView(name);
        String variant = (opt(l, "size").isEmpty() ? "" : "Size: " + opt(l, "size") + "   ")
                + "x" + l.optInt("quantity") + "   " + Formatter.money(l.optLong("unitPrice"));
        TextView meta = ShopViews.text(c, variant, 13, false);
        meta.setTextColor(ShopViews.MUTED);
        info.addView(meta);
        row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));

        TextView subtotal = ShopViews.text(c, Formatter.money(l.optLong("subtotal")), 14, true);
        subtotal.setTextColor(ShopViews.ORANGE);
        row.addView(subtotal);
        return row;
    }

    private LinearLayout section(Context c, String title) {
        LinearLayout box = ShopViews.column(c);
        int pad = ShopViews.dp(c, 16);
        box.setPadding(pad, pad, pad, pad);
        box.setBackgroundColor(0xFFFFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = ShopViews.dp(c, 10);
        content.addView(box, lp);
        TextView heading = ShopViews.text(c, title, 16, true);
        heading.setPadding(0, 0, 0, ShopViews.dp(c, 8));
        box.addView(heading);
        return box;
    }

    private TextInputEditText input(LinearLayout parent, int hint, String value, int type) {
        TextInputLayout layout = new TextInputLayout(requireContext());
        layout.setHint(getString(hint));
        TextInputEditText edit = new TextInputEditText(layout.getContext());
        edit.setInputType(type);
        edit.setText(value);
        layout.addView(edit);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = ShopViews.dp(requireContext(), 6);
        parent.addView(layout, lp);
        return edit;
    }

    private RadioButton radio(Context c, int text) {
        RadioButton r = new RadioButton(c);
        r.setId(View.generateViewId());
        r.setText(text);
        r.setTextSize(15);
        return r;
    }

    // ---------- Đặt hàng ----------

    private void placeOrder() {
        if (busy || paymentGroup == null) return;
        if (selected == null) { toast("Vui lòng thêm địa chỉ giao hàng"); return; }
        boolean vnpay = paymentGroup.getCheckedRadioButtonId() != paymentGroup.getChildAt(0).getId();
        JSONObject body;
        try {
            body = source();
            body.put("addressId", selected.optLong("id"));
            body.put("note", "");
            body.put("paymentMethod", vnpay ? "VNPAY" : "COD");
        } catch (JSONException e) {
            return;
        }
        setBusy(true);
        api.checkout(body, new ApiCallback<JSONObject>() {
            @Override public void onSuccess(JSONObject result) {
                trackPurchase();
                String url = result.optString("paymentUrl", "");
                if (!isUiActive()) return;
                if (url.isEmpty() || result.isNull("paymentUrl")) {
                    setBusy(false);
                    toast("Đặt hàng thành công");
                    AppRouter.toTab(CheckoutFragment.this, "orders");
                    return;
                }
                VnpayPayment.open(requireContext(), url, new ApiCallback<JSONObject>() {
                    @Override public void onSuccess(JSONObject status) {
                        if (!isUiActive()) return;
                        setBusy(false);
                        toast("PAID".equals(status.optString("paymentStatus"))
                                ? "Thanh toán thành công" : "Thanh toán không thành công, bạn có thể thanh toán lại trong đơn hàng");
                        AppRouter.toTab(CheckoutFragment.this, "orders");
                    }

                    @Override public void onError(String message, int code) {
                        if (!isUiActive()) return;
                        setBusy(false);
                        toast(message);
                        // Đơn đã tạo (chưa thanh toán): sang danh sách đơn để thanh toán lại sau.
                        AppRouter.toTab(CheckoutFragment.this, "orders");
                    }
                });
            }

            @Override public void onError(String message, int code) {
                if (!isUiActive()) return;
                setBusy(false);
                toast(message);
            }
        });
    }

    private void trackPurchase() {
        Context c = getContext();
        if (c == null) return;
        String action = requireArguments().getString(AppPages.ARG_PRODUCT_ID, "").isEmpty()
                ? UserActivityTracker.ACTION_PURCHASE : null;
        if (action == null) return; // Mua ngay đã được ghi ở trang sản phẩm
        for (int i = 0; i < productIds.length(); i++) {
            UserActivityTracker.recordActivity(c, (int) productIds.optLong(i), action);
        }
    }

    private void setBusy(boolean value) {
        busy = value;
        placeButton.setEnabled(!value);
        showLoading(value);
    }

    private static String text(TextInputEditText edit) {
        return edit.getText() == null ? "" : edit.getText().toString().trim();
    }

    private static String opt(JSONObject j, String key) {
        return j.isNull(key) ? "" : j.optString(key, "");
    }
}
