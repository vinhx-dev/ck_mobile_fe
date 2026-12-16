package com.example.ecom.feature.home;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.annotation.*;
import androidx.recyclerview.widget.*;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import com.example.ecom.core.data.*;
import com.example.ecom.core.navigation.*;
import com.example.ecom.core.ui.base.BaseFragment;
import com.example.ecom.core.ui.shop.*;
/** Home and category results share one catalogue and the same reusable product grid. */
public class HomeFragment extends BaseFragment implements com.example.ecom.core.ui.layout.PageLayout.OnTabReselected {
    private RecyclerView grid;
    private SwipeRefreshLayout swipe;
    public HomeFragment() {
        super(R.layout.fragment_home);
    }
    @Override public void onViewCreated(@NonNull View view,@Nullable Bundle state) {
        super.onViewCreated(view,state);
        android.content.Context c=requireContext();
        HomeViewModel vm=viewModel(HomeViewModel.class);
        vm.category=requireArguments().getString("category","");
        vm.searchMode=AppPages.SEARCH.equals(requireArguments().getString(RouteTable.ARG_ROUTE));
        boolean imageMode=AppPages.IMAGE_RESULTS.equals(requireArguments().getString(RouteTable.ARG_ROUTE));
        if(imageMode) {
            java.util.List<Integer> ids=new java.util.ArrayList<>();
            for(String part:requireArguments().getString(AppPages.ARG_IDS,"").split(",")) {
                try { ids.add(Integer.parseInt(part.trim())); } catch(NumberFormatException ignored) {}
            }
            vm.imageIds=ids;
        }
        if(state!=null)vm.query=state.getString("search",vm.query);
        else if(vm.query.isEmpty())vm.query=requireArguments().getString(AppPages.ARG_QUERY,"");

        SwipeRefreshLayout swipeRefresh = view.findViewById(R.id.swipeRefreshLayout);
        swipe = swipeRefresh;
        if (swipeRefresh != null) {
            swipeRefresh.setOnRefreshListener(vm::refresh);
        }

        LinearLayout host=view.findViewById(R.id.shopContent);
        RecyclerView grid=new RecyclerView(c);
        this.grid=grid;
        grid.setClipToPadding(false);
        grid.setPadding(ShopViews.dp(c,11),0,ShopViews.dp(c,11),ShopViews.dp(c,96)); // chừa chỗ cho bottom bar nổi
        host.addView(grid,new LinearLayout.LayoutParams(-1,-1));
        LinearLayout header=ShopViews.column(c);
        header.setPadding(ShopViews.dp(c,5),0,ShopViews.dp(c,5),0);
        TextView resultTitle=ShopViews.heading(c,"");
        if(imageMode) {
            view.findViewById(com.example.ecom.core.ui.R.id.headerBack).setVisibility(View.VISIBLE);
            // Kết quả tìm bằng ảnh: không tiêu đề, chỉ lưới sản phẩm
        }
        else if(vm.searchMode) {
            // Trang kết quả tìm kiếm: có nút quay lại, không có danh mục
            view.findViewById(com.example.ecom.core.ui.R.id.headerBack).setVisibility(View.VISIBLE);
        }
        else if(vm.category.isEmpty()) {
            TextView categoriesTitle=ShopViews.heading(c,"Danh mục");
            header.addView(categoriesTitle);
            GridLayout categories=new GridLayout(c);
            categories.setColumnCount(4);
            vm.categories.observe(getViewLifecycleOwner(), names -> {
                categories.removeAllViews();
                categoriesTitle.setVisibility(names.isEmpty()?View.GONE:View.VISIBLE);
                for (String category : names) {
                    LinearLayout item=ShopViews.column(c);
                    item.setGravity(Gravity.CENTER);
                    item.setPadding(0,0,0,ShopViews.dp(c,14));
                    ImageView icon=new ImageView(c);
                    String image=CatalogRepository.categoryImage(category);
                    if(image.isEmpty()) {
                        // Danh mục chưa có ảnh: dùng icon mặc định
                        icon.setImageResource(ShopViews.icon(category));
                        icon.setPadding(ShopViews.dp(c,14),ShopViews.dp(c,14),ShopViews.dp(c,14),ShopViews.dp(c,14));
                    } else {
                        // Ảnh của danh mục, cắt tròn
                        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        icon.setClipToOutline(true);
                        com.example.ecom.core.ui.image.InlineImageLoader.load(icon,image,ShopViews.icon(category));
                    }
                    // Viền tròn mảnh quanh icon danh mục (không nền màu)
                    android.graphics.drawable.GradientDrawable ring=new android.graphics.drawable.GradientDrawable();
                    ring.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                    ring.setColor(0xFFFFFFFF);
                    ring.setStroke(ShopViews.dp(c,1),0xFFE6E6E6);
                    icon.setBackground(ring);
                    item.addView(icon,new LinearLayout.LayoutParams(ShopViews.dp(c,56),ShopViews.dp(c,56)));
                    TextView label=ShopViews.text(c,category,12,false);
                    label.setPadding(0,ShopViews.dp(c,6),0,0);
                    label.setGravity(Gravity.CENTER);
                    item.addView(label,new LinearLayout.LayoutParams(-1,-2));
                    GridLayout.LayoutParams lp=new GridLayout.LayoutParams();
                    lp.width=0;
                    lp.setGravity(Gravity.FILL_HORIZONTAL);
                    lp.columnSpec=GridLayout.spec(GridLayout.UNDEFINED,1f);
                    item.setLayoutParams(lp);
                    item.setOnClickListener(v->AppRouter.toProductList(this,category));
                    item.setFocusable(true);
                    item.setContentDescription("Xem danh mục "+category);
                    categories.addView(item);
                }
            });
            header.addView(categories);
            header.addView(ShopViews.heading(c,"Sản phẩm"));
        }
        else {
            view.findViewById(com.example.ecom.core.ui.R.id.headerBack).setVisibility(View.VISIBLE);
            header.addView(ShopViews.heading(c,"Sản phẩm: "+vm.category));
        }
        TextView note=ShopViews.text(c,"",12,false);
        note.setTextColor(ShopViews.MUTED);
        note.setPadding(0,0,0,ShopViews.dp(c,12));
        header.addView(note);
        // Note click listener removed as requested.
        TextView empty=ShopViews.text(c,"",14,false);
        header.addView(empty);
        // Mất kết nối: không hiện dữ liệu mẫu, chỉ báo lỗi + nút thử lại
        LinearLayout offlineBox=ShopViews.column(c);
        offlineBox.setGravity(Gravity.CENTER_HORIZONTAL);
        offlineBox.setPadding(0,ShopViews.dp(c,48),0,ShopViews.dp(c,24));
        TextView offlineTitle=ShopViews.text(c,"Mất kết nối",17,true);
        offlineTitle.setGravity(Gravity.CENTER);
        offlineBox.addView(offlineTitle);
        TextView offlineMessage=ShopViews.text(c,"",13,false);
        offlineMessage.setTextColor(ShopViews.MUTED);
        offlineMessage.setGravity(Gravity.CENTER);
        offlineMessage.setPadding(0,ShopViews.dp(c,6),0,ShopViews.dp(c,16));
        offlineBox.addView(offlineMessage);
        com.google.android.material.button.MaterialButton retry=ShopViews.button(c,"Thử lại");
        retry.setOnClickListener(v->vm.refresh());
        offlineBox.addView(retry,new LinearLayout.LayoutParams(ShopViews.dp(c,160),-2));
        offlineBox.setVisibility(View.GONE);
        header.addView(offlineBox);
        vm.offline.observe(getViewLifecycleOwner(),error -> {
            boolean isOffline=error!=null;
            offlineBox.setVisibility(isOffline?View.VISIBLE:View.GONE);
            offlineMessage.setText(isOffline?error+"\nKiểm tra mạng hoặc máy chủ rồi thử lại.":"");
            if (isOffline) empty.setVisibility(View.GONE);
        });
        RecyclerView.Adapter<RecyclerView.ViewHolder> headerAdapter=new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup p,int t) {
                return new RecyclerView.ViewHolder(header) {
                }
                ;
            }
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h,int p) {
            }
            public int getItemCount() {
                return 1;
            }
        }
        ;
        ProductGridAdapter products=new ProductGridAdapter(p->AppRouter.toProductDetail(this,p.id));
        // Vòng xoay cuối lưới khi đang tải trang tiếp theo
        ProgressBar spinner=new ProgressBar(c);
        FrameLayout footer=new FrameLayout(c);
        footer.setPadding(0,ShopViews.dp(c,12),0,ShopViews.dp(c,12));
        footer.addView(spinner,new FrameLayout.LayoutParams(ShopViews.dp(c,28),ShopViews.dp(c,28),Gravity.CENTER));
        footer.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));
        FooterAdapter footerAdapter=new FooterAdapter(footer);
        vm.loadingNext.observe(getViewLifecycleOwner(),footerAdapter::setVisible);
        ConcatAdapter all=new ConcatAdapter(headerAdapter,products,footerAdapter);
        GridLayoutManager manager=new GridLayoutManager(c,2);
        manager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            public int getSpanSize(int p) {
                return p==0||p==all.getItemCount()-1&&footerAdapter.getItemCount()==1?2:1;
            }
        }
        );
        grid.setLayoutManager(manager);
        // Cuộn xuống: trượt ẩn bottom bar; kéo lên: hiện lại.
        // (Nested scroll không tới được CoordinatorLayout vì lưới nằm sâu bên trong, nên điều khiển trực tiếp.)
        grid.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView rv,int dx,int dy) {
                View bar=view.getRootView().findViewById(com.example.ecom.core.ui.R.id.bottomBar);
                if(bar==null||dy==0) return;
                if(!(bar.getLayoutParams() instanceof androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams)) return;
                Object b=((androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams)bar.getLayoutParams()).getBehavior();
                if(!(b instanceof com.google.android.material.behavior.HideBottomViewOnScrollBehavior)) return;
                @SuppressWarnings("unchecked")
                com.google.android.material.behavior.HideBottomViewOnScrollBehavior<View> hide=(com.google.android.material.behavior.HideBottomViewOnScrollBehavior<View>)b;
                if(dy>0&&hide.isScrolledUp()) hide.slideDown(bar);
                else if(dy<0&&hide.isScrolledDown()) hide.slideUp(bar);
                // Trang kết quả: còn 6 ô nữa là hết thì tải trang tiếp (cursor)
                // Cuộn tới gần cuối: tải trang tiếp (cursor); tải xong mới nối thêm vào lưới
                if(dy>0&&manager.findLastVisibleItemPosition()>=all.getItemCount()-3) vm.loadMore();
            }
        });
        grid.setAdapter(all);
        vm.products.observe(getViewLifecycleOwner(),list-> {
            products.submit(list);
            if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
            empty.setVisibility(list.isEmpty()&&vm.offline.getValue()==null?View.VISIBLE:View.GONE);
            empty.setText(list.isEmpty()&&!"Đang tải sản phẩm…".equals(vm.message.getValue())?"Chưa có sản phẩm phù hợp. Hãy thử từ khóa hoặc danh mục khác.":"");
            if(vm.searchMode) resultTitle.setText("Kết quả cho “"+vm.query+"”");
        }
        );
        vm.message.observe(getViewLifecycleOwner(),msg -> {
            boolean loading="Đang tải sản phẩm…".equals(msg);
            // Đang tải lần đầu: hiện card skeleton thay cho dòng chữ
            products.showSkeleton(loading);
            note.setText(msg);
            note.setVisibility(msg==null||msg.isEmpty()||loading?View.GONE:View.VISIBLE);
            if (swipeRefresh != null && !"Đang tải sản phẩm…".equals(msg)) {
                swipeRefresh.setRefreshing(false);
            }
        });
        // Chỉ trang kết quả tự xử lý tìm kiếm (tìm lại tại chỗ).
        // Trang chủ / danh mục: bấm Tìm sẽ mở trang kết quả (PageLayout.submitSearch).
        if(vm.searchMode) bindSearchBar(vm.query,vm::search);
        vm.load();
    }
    /** Bấm tab Trang chủ khi đang ở trang chủ: cuộn mượt lên đầu rồi gọi lại API. */
    @Override public void onTabReselected() {
        if (grid == null || getView() == null) return;
        RecyclerView.LayoutManager lm = grid.getLayoutManager();
        // Đang ở quá xa thì nhảy gần lên trước để cuộn mượt không quá lâu
        if (lm instanceof GridLayoutManager && ((GridLayoutManager) lm).findFirstVisibleItemPosition() > 20) grid.scrollToPosition(20);
        grid.smoothScrollToPosition(0);
        if (swipe != null) swipe.setRefreshing(true);
        viewModel(HomeViewModel.class).refresh();
    }
    @Override public void onDestroyView() {
        super.onDestroyView();
        grid = null;
        swipe = null;
    }
    @Override public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("search",viewModel(HomeViewModel.class).query);
    }

    /** 0 hoặc 1 dòng chứa vòng xoay "đang tải thêm". */
    private static final class FooterAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final View footer;
        private boolean visible;
        FooterAdapter(View footer) { this.footer = footer; }
        void setVisible(Boolean show) {
            boolean v = Boolean.TRUE.equals(show);
            if (v == visible) return;
            visible = v;
            if (v) notifyItemInserted(0); else notifyItemRemoved(0);
        }
        @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup p, int t) {
            if (footer.getParent() != null) ((ViewGroup) footer.getParent()).removeView(footer);
            return new RecyclerView.ViewHolder(footer) {};
        }
        @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int p) {}
        @Override public int getItemCount() { return visible ? 1 : 0; }
    }
}
