package com.example.ecom.feature.product;
import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import androidx.annotation.*;
import androidx.lifecycle.ViewModelProvider;
import com.example.ecom.core.data.*;
import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.api.CartApi;
import org.json.JSONObject;
import com.example.ecom.core.ui.shop.ShopViews;
import com.example.ecom.core.ui.format.Formatter;
import com.google.android.material.bottomsheet.*;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.*;
/** A lifecycle-managed sheet, restored with quantity, mode and selected size. */
public class ProductOptionBottomSheet extends BottomSheetDialogFragment {
    private int quantity=1;
    private String size="";
    private ProductDetailViewModel detailViewModel;
    public static ProductOptionBottomSheet create(int id,boolean buy) {
        ProductOptionBottomSheet s=new ProductOptionBottomSheet();
        Bundle b=new Bundle();
        b.putInt("productId",id);
        b.putBoolean("buy",buy);
        s.setArguments(b);
        return s;
    }
    @Override public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        detailViewModel=new ViewModelProvider(requireParentFragment()).get(ProductDetailViewModel.class);
        if(state!=null) {
            quantity=state.getInt("quantity",1);
            size=state.getString("size","");
        } else {
            quantity=detailViewModel.selectedQuantity();
            size=detailViewModel.selectedSize();
        }
    }
    @Override public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("quantity",quantity);
        out.putString("size",size);
    }
    @NonNull @Override public View onCreateView(@NonNull LayoutInflater inflater,@Nullable ViewGroup parent,@Nullable Bundle state) {
        android.content.Context c=requireContext();
        // Ưu tiên sản phẩm màn chi tiết đã tải từ /products/details (có tồn kho mới nhất);
        // cache danh sách có thể chứa tồn kho cũ/0 nên chỉ dùng làm dự phòng.
        int productId=requireArguments().getInt("productId");
        ShopProduct p=null;
        if(getParentFragment()!=null) {
            ShopProduct loaded=new ViewModelProvider(requireParentFragment()).get(ProductDetailViewModel.class).product.getValue();
            if(loaded!=null&&loaded.id==productId)p=loaded;
        }
        if(p==null)p=ShopCatalog.get(productId);
        final ShopProduct product=p;
        boolean buy=requireArguments().getBoolean("buy");
        ScrollView scroll=new ScrollView(c);
        LinearLayout content=ShopViews.column(c);
        int pad=ShopViews.dp(c,20);
        content.setPadding(pad,ShopViews.dp(c,10),pad,pad);
        android.graphics.drawable.GradientDrawable contentShape=ShopViews.background(0xFFFFFFFF,24,c);
        float corner=ShopViews.dp(c,24);
        contentShape.setCornerRadii(new float[]{corner,corner,corner,corner,0,0,0,0});
        content.setBackground(contentShape);
        scroll.addView(content);
        View handle=new View(c);
        handle.setBackground(ShopViews.background(0xFFBDBDBD,3,c));
        LinearLayout.LayoutParams handleLp=new LinearLayout.LayoutParams(ShopViews.dp(c,40),ShopViews.dp(c,4));
        handleLp.gravity=Gravity.CENTER;
        handleLp.bottomMargin=ShopViews.dp(c,12);
        content.addView(handle,handleLp);
        // Không có tiêu đề drawer: vào thẳng ảnh + giá + lựa chọn
        if(product==null) {
            content.addView(ShopViews.text(c,"Không thể tải sản phẩm. Vui lòng đóng và mở lại.",14,false));
            return scroll;
        }
        int available = Math.min(product.stock, 1000);
        quantity=Math.max(1,Math.min(quantity,Math.max(1,available)));
        LinearLayout summary=ShopViews.row(c);
        // Cột ảnh: ảnh + "Tồn kho: N" ngay bên dưới (chữ nhỏ, mảnh; hết hàng thì đỏ)
        LinearLayout imageColumn=ShopViews.column(c);
        ImageView image=ShopViews.image(c,product,100);
        imageColumn.addView(image,new LinearLayout.LayoutParams(ShopViews.dp(c,100),ShopViews.dp(c,100)));
        TextView stock=ShopViews.text(c,"Tồn kho: "+Math.max(0,product.stock),11,false);
        stock.setTypeface(android.graphics.Typeface.create("sans-serif-light",android.graphics.Typeface.NORMAL));
        stock.setTextColor(product.stock>0?ShopViews.MUTED:0xFFD32F2F);
        stock.setPadding(0,ShopViews.dp(c,4),0,0);
        imageColumn.addView(stock);
        summary.addView(imageColumn);
        LinearLayout info=ShopViews.column(c);
        info.setPadding(ShopViews.dp(c,16),0,0,0);
        info.addView(ShopViews.text(c,product.name,15,true));
        TextView total=ShopViews.text(c,"",24,true);
        total.setTextColor(ShopViews.ORANGE);
        info.addView(total);
        summary.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        content.addView(summary);
        LinearLayout stepper=ShopViews.row(c);
        TextView minus=quantityButton(c,"−",R.string.product_decrease_quantity);
        TextView plus=quantityButton(c,"+",R.string.product_increase_quantity);
        TextView count=ShopViews.text(c,"",18,true);
        count.setGravity(Gravity.CENTER);
        int touchSize=ShopViews.dp(c,48);
        stepper.addView(minus,new LinearLayout.LayoutParams(touchSize,touchSize));
        stepper.addView(count,new LinearLayout.LayoutParams(ShopViews.dp(c,56),-2));
        stepper.addView(plus,new LinearLayout.LayoutParams(touchSize,touchSize));
        content.addView(stepper);
        Runnable render=()-> {
            detailViewModel.rememberOptions(quantity,size);
            count.setText(String.valueOf(quantity));
            total.setText(Formatter.money(product.price*quantity));
            minus.setEnabled(quantity>1);
            plus.setEnabled(quantity<available);
        }
        ;
        minus.setOnClickListener(v-> {
            quantity=Math.max(1,quantity-1);
            render.run();
        }
        );
        plus.setOnClickListener(v-> {
            quantity=Math.min(available,quantity+1);
            render.run();
        }
        );
        render.run();
        if (!product.sizes.isEmpty()) content.addView(ShopViews.heading(c,"Chọn size"));
        ChipGroup sizes=new ChipGroup(c);
        sizes.setSingleSelection(true);
        sizes.setSelectionRequired(true);
        int[][] sizeStates={{android.R.attr.state_checked},{}};
        ColorStateList sizeBackground=new ColorStateList(sizeStates,new int[]{ShopViews.ORANGE,0xFFEDEEF0});
        ColorStateList sizeText=new ColorStateList(sizeStates,new int[]{0xFFFFFFFF,ShopViews.TEXT});
        for (String label : product.sizes) {
            Chip chip=new Chip(c);
            chip.setId(View.generateViewId());
            chip.setText(label);
            chip.setCheckable(true);
            chip.setCheckedIconVisible(false);
            chip.setChipBackgroundColor(sizeBackground);
            chip.setTextColor(sizeText);
            chip.setChipStrokeWidth(0);
            chip.setChecked(label.equals(size));
            chip.setOnCheckedChangeListener((b,checked)-> {
                if(checked) { size=label; detailViewModel.rememberOptions(quantity,size); }
            }
            );
            sizes.addView(chip);
        }
        content.addView(sizes);
        View tryOn=inflater.inflate(R.layout.view_product_try_on_button,content,false);
        ((TextView)tryOn).setText("Thử đồ");
        tryOn.setOnClickListener(v->{
            detailViewModel.rememberOptions(quantity,size);
            dismiss();
            getParentFragmentManager().setFragmentResult("open_try_on",new Bundle());
        });
        content.addView(tryOn);
        TextView error=ShopViews.text(c,"",13,false);
        error.setTextColor(0xFFB3261E);
        content.addView(error);
        MaterialButton confirm=ShopViews.button(c,buy?"Mua ngay":"Thêm ngay");
        confirm.setEnabled(available>0);
        content.addView(confirm,new LinearLayout.LayoutParams(-1,-2));
        // Hết hàng: chữ đỏ ngay trên nút
        if(available==0) { error.setText("Sản phẩm đã hết hàng"); error.setTextColor(0xFFD32F2F); error.setPadding(0,ShopViews.dp(c,8),0,ShopViews.dp(c,4)); }
        confirm.setOnClickListener(v-> {
            if (!product.sizes.isEmpty() && !product.sizes.contains(size)) {
                error.setText("Vui lòng chọn size trước.");
                return;
            }
            if(quantity<1||quantity>available) {
                error.setText("Số lượng vượt tồn kho.");
                return;
            }
            if (!buy && !product.isSample()) {
                confirm.setEnabled(false);
                new CartApi(c).add(product.id, quantity, size, new ApiCallback<JSONObject>() {
                    @Override public void onSuccess(JSONObject cart) {
                        if (getView() != scroll) return;
                        UserActivityTracker.recordActivity(c, product.id, UserActivityTracker.ACTION_CART);
                        Toast.makeText(c, "Đã thêm vào giỏ hàng", Toast.LENGTH_SHORT).show();
                        dismiss();
                    }
                    @Override public void onError(String message, int code) {
                        if (getView() != scroll) return;
                        confirm.setEnabled(true);
                        error.setText(message);
                    }
                });
            }
            else if(product.isSample()) {
                error.setText("Đây là sản phẩm mẫu. Cần kết nối cửa hàng để đặt mua; chưa tạo đơn hàng.");
            }
            else {
                Bundle result=new Bundle();
                result.putInt("quantity",quantity);
                result.putString("size",size);
                getParentFragmentManager().setFragmentResult("purchase",result);
                dismiss();
            }
        }
        );
        return scroll;
    }

    private TextView quantityButton(Context context, String symbol, @StringRes int label) {
        TextView button=ShopViews.text(context,symbol,24,true);
        button.setGravity(Gravity.CENTER);
        button.setContentDescription(getString(label));
        button.setTextColor(new ColorStateList(
                new int[][]{{-android.R.attr.state_enabled},{}},
                new int[]{ShopViews.MUTED,0xFF000000}));
        TypedValue background=new TypedValue();
        if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground,background,true)) {
            button.setBackgroundResource(background.resourceId);
        }
        button.setFocusable(true);
        return button;
    }
    @Override public void onStart() {
        super.onStart();
        if(getDialog() instanceof BottomSheetDialog) {
            BottomSheetDialog d=(BottomSheetDialog)getDialog();
            android.widget.FrameLayout sheet=d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if(sheet!=null) {
                android.graphics.drawable.GradientDrawable shape=ShopViews.background(0xFFFFFFFF,24,requireContext());
                    float radius=ShopViews.dp(requireContext(),24);
                    shape.setCornerRadii(new float[]{radius,radius,radius,radius,0,0,0,0});
                    sheet.setBackground(shape);
                BottomSheetBehavior.from(sheet).setState(BottomSheetBehavior.STATE_EXPANDED);
                androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(sheet,(v,insets)-> {
                    androidx.core.graphics.Insets bars=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());
                    v.setPadding(bars.left,0,bars.right,bars.bottom);
                    return insets;
                }
                );
            }
            d.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            d.getWindow().setDimAmount(0.35f);
        }
    }
}
