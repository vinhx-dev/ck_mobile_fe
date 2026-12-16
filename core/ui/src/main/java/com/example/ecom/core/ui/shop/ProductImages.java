package com.example.ecom.core.ui.shop;

import android.widget.ImageView;

import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.data.ShopCatalog;
import com.example.ecom.core.data.ShopProduct;
import com.example.ecom.core.ui.image.InlineImageLoader;

/**
 * Hiện ảnh sản phẩm khi chỉ biết productId (đơn hàng, lịch sử...).
 * Thứ tự: ảnh có sẵn trong dữ liệu -> sản phẩm đã tải trước đó -> gọi /products/details/{id}.
 */
public final class ProductImages {

    private ProductImages() {}

    public static void load(ImageView view, int productId, String knownImage, int placeholder) {
        if (knownImage != null && !knownImage.isEmpty()) {
            InlineImageLoader.load(view, knownImage, placeholder);
            return;
        }
        ShopProduct cached = ShopCatalog.get(productId);
        if (cached != null && cached.imageUrl != null && !cached.imageUrl.isEmpty()) {
            InlineImageLoader.load(view, cached.imageUrl, placeholder);
            return;
        }
        Object request = new Object();
        view.setTag(request); // view trong RecyclerView có thể đã được dùng cho dòng khác khi API trả về
        view.setImageDrawable(new com.example.ecom.core.ui.image.SkeletonDrawable());
        new CatalogRepository(view.getContext()).detail(productId, new ApiCallback<ShopProduct>() {
            @Override public void onSuccess(ShopProduct p) {
                if (view.getTag() != request) return;
                InlineImageLoader.load(view, p.imageUrl, placeholder);
            }

            @Override public void onError(String message, int status) {
                if (view.getTag() == request) view.setImageResource(placeholder);
            }
        });
    }
}
