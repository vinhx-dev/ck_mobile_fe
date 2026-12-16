package com.example.ecom.feature.product;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.annotation.*;
import com.example.ecom.core.data.*;
import com.example.ecom.core.navigation.*;
import com.example.ecom.core.ui.base.BaseFragment;
import com.example.ecom.core.ui.shop.*;
import com.example.ecom.core.ui.format.Formatter;
import com.google.android.material.button.MaterialButton;
import com.example.ecom.feature.product.tryon.TryOnImages;
public class ProductDetailFragment extends BaseFragment {
    private boolean preparingTryOn;
    private int tryOnRequest;
    public ProductDetailFragment() {
        super(R.layout.fragment_product_detail);
    }
    @Override public void onViewCreated(@NonNull View view,@Nullable Bundle state) {
        super.onViewCreated(view,state);
        android.content.Context c=requireContext();
        ProductDetailViewModel vm=viewModel(ProductDetailViewModel.class);
        LinearLayout host=view.findViewById(R.id.shopContent);
        ScrollView scroll=new ScrollView(c);
        scroll.setFillViewport(true);
        LinearLayout content=ShopViews.column(c);
        int pad=ShopViews.dp(c,16);
        // Chừa đáy để nút Thử đồ nổi không che nội dung cuối
        content.setPadding(pad,pad,pad,ShopViews.dp(c,88));
        content.setClipToPadding(false); // để ảnh tràn ra hết chiều ngang
        scroll.addView(content);
        host.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=ShopViews.row(c);
        actions.setPadding(pad,ShopViews.dp(c,6),pad,ShopViews.dp(c,6));
        actions.setBackgroundColor(0xFFFFFFFF);
        // Hàng nút dưới cùng: [Giỏ hàng: viền cam] [Mua ngay: nền cam đặc]
        // Nút Thử đồ (khai báo trong fragment_product_detail.xml) là nút tròn nổi phía trên hàng nút này.
        android.view.View tryOn=view.findViewById(R.id.btnVirtualTryOn);
        MaterialButton cart=iconButton(c,com.example.ecom.core.ui.R.drawable.shop_cart,"Thêm vào giỏ hàng",ShopViews.ORANGE);
        actions.addView(cart,new LinearLayout.LayoutParams(ShopViews.dp(c,64),-2));
        MaterialButton buy=ShopViews.button(c,"Mua ngay");
        LinearLayout.LayoutParams buyLp=new LinearLayout.LayoutParams(0,-2,1);
        buyLp.setMarginStart(ShopViews.dp(c,8));
        actions.addView(buy,buyLp);
        ((LinearLayout)view.findViewById(R.id.productPurchaseActions)).addView(actions);
        tryOn.setEnabled(false);
        tryOn.setOnClickListener(v->openTryOn());
        getChildFragmentManager().setFragmentResultListener("open_try_on",getViewLifecycleOwner(),(key,result)->openTryOn());
        cart.setEnabled(false);
        buy.setEnabled(false);
        cart.setOnClickListener(v->openOptions(false));
        buy.setOnClickListener(v->openOptions(true));
        getChildFragmentManager().setFragmentResultListener("purchase",getViewLifecycleOwner(),(key,result)->vm.placeOrder(result.getInt("quantity"),result.getString("size"),apiCallback(id-> {
            UserActivityTracker.recordActivity(c, requireArguments().getInt(AppPages.ARG_PRODUCT_ID), UserActivityTracker.ACTION_BUY_NOW);
            toast("Đã tạo đơn #"+id);
            AppRouter.toOrderDetail(this,id);
        }
        )));
        vm.product.observe(getViewLifecycleOwner(),p-> {
            content.removeAllViews();
            tryOn.setEnabled(!preparingTryOn);
            // Ảnh full chiều ngang, sát mép trên: margin âm bù padding của content
            android.widget.ImageView photo=ShopViews.image(c,p,400);
            LinearLayout.LayoutParams photoLp=new LinearLayout.LayoutParams(-1,ShopViews.dp(c,400));
            photoLp.setMargins(-pad,-pad,-pad,0);
            content.addView(photo,photoLp);
            fitPhoto(photo,p);
            // Hàng giá: [giá] ............ [Đã bán N] (chữ nhỏ, căn phải)
            LinearLayout priceRow=ShopViews.row(c);
            priceRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView price=ShopViews.heading(c,Formatter.money(p.price));
            price.setTextColor(ShopViews.ORANGE);
            priceRow.addView(price,new LinearLayout.LayoutParams(0,-2,1));
            TextView sold=ShopViews.text(c,"Đã bán "+p.soldCount,12,false);
            sold.setTextColor(ShopViews.MUTED);
            priceRow.addView(sold);
            content.addView(priceRow);
            // Hàng tên: [tên + tồn kho] .... [nút Thử đồ] (giống flex, space-between, căn giữa dọc)
            LinearLayout titleRow=ShopViews.row(c);
            titleRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
            LinearLayout titleText=ShopViews.column(c);
            titleText.addView(ShopViews.text(c,p.name,24,true));
            // Hết hàng thì vẫn báo ở đây; số lượng còn lại chỉ hiện trong sheet Mua ngay / Thêm vào giỏ.
            if(p.stock<=0) {
                TextView stock=ShopViews.text(c,"Tạm hết hàng",13,false);
                stock.setPadding(0,ShopViews.dp(c,8),0,0);
                stock.setTextColor(ShopViews.MUTED);
                titleText.addView(stock);
            }
            titleRow.addView(titleText,new LinearLayout.LayoutParams(0,-2,1));
            // Nút Thử đồ: nút tròn nổi ở góc dưới, ngay trên nút Mua ngay
            tryOn.setVisibility(View.VISIBLE);
            content.addView(titleRow);
            if (p.description != null && !p.description.trim().isEmpty()) {
                TextView description=ShopViews.text(c,p.description,15,false);
                description.setLineSpacing(ShopViews.dp(c,4),1);
                description.setPadding(0,ShopViews.dp(c,12),0,0);
                content.addView(description);
            }
            addProductInfo(c,p,content);

            content.addView(ShopViews.heading(c,"Sản phẩm tương tự"));
            LinearLayout related=ShopViews.column(c);
            content.addView(related);
            loadSimilar(p,related);
            boolean enabled=p.stock>0&&!Boolean.TRUE.equals(vm.ordering.getValue());
            cart.setEnabled(enabled);
            buy.setEnabled(enabled);
        }
        );
        vm.ordering.observe(getViewLifecycleOwner(),busy-> {
            ShopProduct p=vm.product.getValue();
            cart.setEnabled(!busy&&p!=null&&p.stock>0);
            buy.setEnabled(!busy&&p!=null&&p.stock>0);
            buy.setText(busy?"Đang xử lý…":"Mua ngay");
        }
        );
        vm.error.observe(getViewLifecycleOwner(),error-> {
            if(error!=null&&!error.isEmpty()) {
                content.removeAllViews();
                content.addView(ShopViews.heading(c,"Không thể tải sản phẩm"));
                content.addView(ShopViews.text(c,error,14,false));
                MaterialButton retry=ShopViews.button(c,"Thử lại");
                retry.setOnClickListener(v->vm.load(requireArguments().getInt(AppPages.ARG_PRODUCT_ID)));
                content.addView(retry);
            }
        }
        );
        int targetId = requireArguments().getInt(AppPages.ARG_PRODUCT_ID);
        vm.load(targetId);
        if (targetId > 0) {
            UserActivityTracker.recordActivity(c, targetId, UserActivityTracker.ACTION_VIEW);
        }
    }
    private void openOptions(boolean buy) {
        if(getChildFragmentManager().findFragmentByTag("product_options")!=null)return;
        ShopProduct p=viewModel(ProductDetailViewModel.class).product.getValue();
        if(p!=null)ProductOptionBottomSheet.create(p.id,buy).show(getChildFragmentManager(),"product_options");
    }
    /**
     * Bảng "Thông tin sản phẩm" dưới mô tả, lấy từ forAI:
     *   manual: gender, style, material, tags (admin nhập)
     *   auto:   category/sub_category, primary_color (AI nhận diện từ ảnh)
     * Bỏ embedding/error; trường nào trống thì không hiện.
     */
    private static void addProductInfo(android.content.Context c,ShopProduct p,LinearLayout content) {
        String raw=ShopCatalog.getForAi(p.id);
        if(raw==null||raw.trim().isEmpty()) return;
        org.json.JSONObject item;
        try { item=new org.json.JSONObject(raw).optJSONObject("item"); } catch(org.json.JSONException e) { return; }
        if(item==null) return;
        org.json.JSONObject manual=item.optJSONObject("manual"), auto=item.optJSONObject("auto");
        java.util.LinkedHashMap<String,String> rows=new java.util.LinkedHashMap<>();
        rows.put("Loại sản phẩm",p.category);
        if(auto!=null) {
            String type=auto.optString("sub_category","").trim();
            if(type.isEmpty()) type=auto.optString("category","").trim();
            rows.put("Kiểu sản phẩm",type);
            rows.put("Màu chủ đạo",auto.optString("primary_color",""));
        }
        if(manual!=null) {
            rows.put("Phong cách",manual.optString("style",""));
            rows.put("Chất liệu",manual.optString("material",""));
            rows.put("Dành cho",manual.optString("gender",""));
            org.json.JSONArray tags=manual.optJSONArray("tags");
            if(tags!=null&&tags.length()>0) {
                StringBuilder b=new StringBuilder();
                for(int i=0;i<tags.length();i++) { String t=tags.optString(i).trim(); if(t.isEmpty()) continue; if(b.length()>0) b.append(", "); b.append(t); }
                rows.put("Phù hợp",b.toString());
            }
        }
        LinearLayout table=ShopViews.column(c);
        for(java.util.Map.Entry<String,String> e:rows.entrySet()) {
            String v=e.getValue()==null?"":e.getValue().trim();
            if(v.isEmpty()||"null".equals(v)) continue;
            LinearLayout row=ShopViews.row(c);
            row.setPadding(0,ShopViews.dp(c,6),0,ShopViews.dp(c,6));
            TextView k=ShopViews.text(c,e.getKey(),14,false);
            k.setTextColor(ShopViews.MUTED);
            row.addView(k,new LinearLayout.LayoutParams(ShopViews.dp(c,120),-2));
            row.addView(ShopViews.text(c,v,14,false),new LinearLayout.LayoutParams(0,-2,1));
            table.addView(row);
        }
        if(table.getChildCount()==0) return;
        content.addView(ShopViews.heading(c,"Thông tin sản phẩm"));
        content.addView(table);
    }

    /**
     * Ảnh chi tiết không bị cắt: co cả ảnh vào khung (FIT_CENTER), nền trắng.
     * Khung cao tối đa 400dp; ảnh ngang thì khung thấp lại đúng tỉ lệ ảnh nên mép trên/dưới luôn khít khung,
     * ảnh dọc/vuông thì khít trên-dưới, 2 bên để trắng. Ảnh nhỏ được phóng to cho vừa khung.
     */
    private void fitPhoto(android.widget.ImageView photo,ShopProduct p) {
        if(p.imageUrl==null||p.imageUrl.isEmpty()) return; // không có ảnh: giữ icon danh mục
        photo.setBackgroundColor(0xFFFFFFFF);
        com.example.ecom.core.ui.image.InlineImageLoader.fetch(p.imageUrl,bitmap->{
            if(bitmap==null||!isUiActive()||photo.getParent()==null) return;
            photo.setTag(null); // bỏ lượt tải cũ của ShopViews.image
            photo.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            photo.setPadding(0,0,0,0);
            photo.setImageBitmap(bitmap);
            photo.post(()->{
                int w=photo.getWidth();
                if(w<=0||bitmap.getWidth()<=0) return;
                int max=ShopViews.dp(photo.getContext(),400);
                int h=Math.min(max,Math.round((float)w*bitmap.getHeight()/bitmap.getWidth()));
                android.view.ViewGroup.LayoutParams lp=photo.getLayoutParams();
                if(lp.height!=h) { lp.height=h; photo.setLayoutParams(lp); }
            });
        });
    }

    private static final int SIMILAR_LIMIT=4;

    /** Sản phẩm tương tự = cùng danh mục: chỉ 1 trang /products/search?categoryIds=..&size=5 (dư 1 để loại chính nó), tối đa 4, lưới 2 cột. */
    private void loadSimilar(ShopProduct p,LinearLayout target) {
        android.content.Context c=requireContext();
        if(p.categoryId<=0) { target.addView(ShopViews.text(c,"Chưa có sản phẩm tương tự",14,false)); return; }
        // Skeleton 2 card trong lúc chờ API
        LinearLayout skeletonRow=ShopViews.row(c);
        for(int k=0;k<2;k++) {
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
            lp.setMargins(ShopViews.dp(c,6),ShopViews.dp(c,6),ShopViews.dp(c,6),ShopViews.dp(c,6));
            skeletonRow.addView(ShopViews.skeletonCard(c),lp);
        }
        target.addView(skeletonRow);
        new com.example.ecom.core.ui.shop.CatalogRepository(c).searchPage("",p.categoryId,null,SIMILAR_LIMIT+1,new com.example.ecom.core.api.ApiCallback<com.example.ecom.core.ui.shop.CatalogRepository.SearchPage>() {
            @Override public void onSuccess(com.example.ecom.core.ui.shop.CatalogRepository.SearchPage page) {
                java.util.List<ShopProduct> list=page.items;
                if(!isUiActive()||target.getParent()==null) return;
                target.removeAllViews();
                java.util.List<ShopProduct> others=new java.util.ArrayList<>();
                for(ShopProduct other:list) if(other.id!=p.id && others.size()<SIMILAR_LIMIT) others.add(other);
                if(others.isEmpty()) { target.addView(ShopViews.text(c,"Chưa có sản phẩm tương tự",14,false)); return; }
                for(int i=0;i<others.size();i+=2) {
                    LinearLayout row=ShopViews.row(c);
                    for(int j=i;j<i+2;j++) {
                        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
                        // Cách nhau đều 12dp (ngang + dọc) và chừa chỗ cho bóng card
                        lp.setMargins(ShopViews.dp(c,6),ShopViews.dp(c,6),ShopViews.dp(c,6),ShopViews.dp(c,6));
                        if(j<others.size()) row.addView(ShopViews.card(c,others.get(j),item->AppRouter.toProductDetail(ProductDetailFragment.this,item.id)),lp);
                        else row.addView(new android.view.View(c),lp); // giữ 2 cột khi lẻ
                    }
                    row.setGravity(android.view.Gravity.TOP);
                    target.addView(row);
                }
            }
            @Override public void onError(String message,int status) {
                if(!isUiActive()||target.getParent()==null) return;
                target.removeAllViews();
                target.addView(ShopViews.text(c,"Không tải được sản phẩm tương tự",14,false));
            }
        });
    }

    /** Nút chỉ có icon: viền + icon cùng màu, không nền. */
    private static MaterialButton iconButton(android.content.Context c,int icon,String description,int color) {
        MaterialButton b=ShopViews.button(c,"");
        b.setContentDescription(description);
        b.setIconResource(icon);
        b.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        b.setIconPadding(0);
        b.setIconTint(android.content.res.ColorStateList.valueOf(color));
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0x00000000));
        b.setStrokeColor(android.content.res.ColorStateList.valueOf(color));
        b.setStrokeWidth(ShopViews.dp(c,1));
        b.setPadding(0,0,0,0);
        return b;
    }

    private void openTryOn() {
        ShopProduct p=viewModel(ProductDetailViewModel.class).product.getValue();
        if(p==null || preparingTryOn) return;
        View original=getView();
        int request=++tryOnRequest;
        preparingTryOn=true;
        original.findViewById(R.id.btnVirtualTryOn).setEnabled(false);
        TryOnImages.prepareNavigation(requireContext(),p.imageUrl,source->{
            if(request!=tryOnRequest) return;
            preparingTryOn=false;
            if(getView()!=original) return;
            original.findViewById(R.id.btnVirtualTryOn).setEnabled(true);
            if(!isResumed()) return;
            AppRouter.toVirtualTryOn(this,p.id,p.name,source);
        });
    }
    @Override public void onDestroyView() {
        tryOnRequest++;
        preparingTryOn=false;
        super.onDestroyView();
    }
}
