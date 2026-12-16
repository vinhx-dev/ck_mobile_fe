package com.example.ecom.core.ui.shop;
import android.view.*;
import android.widget.FrameLayout;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.ecom.core.data.ShopProduct;
import java.util.*;
import java.util.function.Consumer;
/** Lưới sản phẩm: card được tạo 1 lần và bind lại khi cuộn (ảnh lấy từ cache, không tải lại). */
public final class ProductGridAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int TYPE_PRODUCT=0, TYPE_SKELETON=1, SKELETON_COUNT=6;
    private final List<ShopProduct> items=new ArrayList<>();
    private final Consumer<ShopProduct> click;
    private boolean skeleton;
    public ProductGridAdapter(Consumer<ShopProduct> click) {
        this.click=click;
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }
    public void submit(List<ShopProduct> data) {
        skeleton=false;
        items.clear();
        items.addAll(data);
        notifyDataSetChanged();
    }
    /** Hiện card skeleton khi đang tải lần đầu (chưa có sản phẩm nào). */
    public void showSkeleton(boolean show) {
        boolean v=show&&items.isEmpty();
        if(v==skeleton) return;
        skeleton=v;
        notifyDataSetChanged();
    }
    static final class Holder extends RecyclerView.ViewHolder {
        final ShopViews.Card card;
        Holder(View v,ShopViews.Card card) { super(v); this.card=card; }
    }
    private static FrameLayout frame(ViewGroup p) {
        FrameLayout f=new FrameLayout(p.getContext());
        int gap=ShopViews.dp(p.getContext(),6); // đủ chỗ cho bóng card
        f.setPadding(gap,gap,gap,gap);
        f.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));
        return f;
    }
    @Override public int getItemViewType(int pos) { return skeleton?TYPE_SKELETON:TYPE_PRODUCT; }
    @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup p,int type) {
        FrameLayout f=frame(p);
        if(type==TYPE_SKELETON) {
            f.addView(ShopViews.skeletonCard(p.getContext()));
            return new RecyclerView.ViewHolder(f) {};
        }
        ShopViews.Card card=ShopViews.createCard(p.getContext());
        f.addView(card.root);
        return new Holder(f,card);
    }
    @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h,int pos) {
        if(h instanceof Holder) ((Holder)h).card.bind(items.get(pos),click);
    }
    @Override public int getItemCount() {
        return skeleton?SKELETON_COUNT:items.size();
    }
}
