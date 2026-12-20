package com.example.ecom.core.data;

/** A single product model shared by catalogue, detail and cart. Negative IDs are local samples. */
public final class ShopProduct {
    public final int id, stock;
    public final String name, description, category, imageUrl;
    public final long price;
    public final java.util.List<String> sizes;
    public final String material, color, style, sizeGuide;
    public final java.util.List<String> tags;

    public ShopProduct(int id, String name, long price, int stock, String category, String description, String imageUrl) {
        // Không tự bịa size / chất liệu / màu: thiếu dữ liệu thì để trống.
        this(id, name, price, stock, category, description, imageUrl,
                java.util.Collections.emptyList(), "", "", "", "", java.util.Collections.emptyList());
    }

    public ShopProduct(int id, String name, long price, int stock, String category,
                       String description, String imageUrl, java.util.List<String> sizes,
                       String material, String color, String style, String sizeGuide, java.util.List<String> tags) {
        this.sizes = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(sizes));
        this.id = id;
        this.name = name;
        this.price = price;
        this.stock = stock;
        this.category = category;
        this.description = description;
        this.imageUrl = imageUrl;
        // Thiếu dữ liệu thì để trống, không tự điền giá trị mẫu.
        this.material = material != null ? material : "";
        this.color = color != null ? color : "";
        this.style = style != null ? style : "";
        this.sizeGuide = sizeGuide != null ? sizeGuide : "";
        this.tags = tags != null ? java.util.Collections.unmodifiableList(new java.util.ArrayList<>(tags)) : java.util.Collections.emptyList();
    }

    /** Ảnh admin gắn cờ dùng cho AI (thử đồ); rỗng = dùng ảnh đại diện. */
    public String aiImage = "";

    /** Ảnh dùng để ghép thử đồ: ảnh AI nếu có, không thì ảnh đại diện. */
    public String tryOnImage() {
        return aiImage != null && !aiImage.isEmpty() ? aiImage : imageUrl;
    }

    /** Mọi ảnh sản phẩm (ảnh đầu = imageUrl). Rỗng nếu server chưa gửi. */
    public java.util.List<String> images = java.util.Collections.emptyList();
    /** Số lượng đã bán (server: soldCount). */
    public int soldCount;
    /** Id danh mục trên server (0 = chưa phân loại / không rõ). */
    public long categoryId;

    public boolean isSample() {
        return id < 0;
    }
}
