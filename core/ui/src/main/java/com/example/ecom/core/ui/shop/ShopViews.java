package com.example.ecom.core.ui.shop;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import com.example.ecom.core.data.*;
import com.example.ecom.core.ui.R;
import com.example.ecom.core.ui.format.Formatter;
import com.google.android.material.button.MaterialButton;
import java.util.function.Consumer;
public final class ShopViews {
    private ShopViews() {
    }
    public static final int ORANGE=Color.rgb(255,101,0), TEXT=Color.rgb(32,33,36), MUTED=Color.rgb(117,117,117);
    public static int dp(Context c,int n) {
        return Math.round(n*c.getResources().getDisplayMetrics().density);
    }
    public static LinearLayout column(Context c) {
        LinearLayout l=new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    public static LinearLayout row(Context c) {
        LinearLayout l=new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    public static TextView text(Context c,String s,int sp,boolean bold) {
        TextView t=new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(TEXT);
        if(bold)t.setTypeface(null,Typeface.BOLD);
        return t;
    }
    public static TextView heading(Context c,String s) {
        TextView t=text(c,s,18,false);
        t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        t.setPadding(0,dp(c,18),0,dp(c,10));
        return t;
    }
    public static GradientDrawable background(int color,int radius,Context c) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c,radius));
        d.setStroke(dp(c,1),Color.rgb(229,231,235));
        return d;
    }
    public static MaterialButton button(Context c,String title) {
        MaterialButton b=new MaterialButton(c);
        b.setText(title);
        b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ORANGE));
        b.setCornerRadius(dp(c,6));
        b.setAllCaps(false);
        b.setMinHeight(dp(c,48));
        return b;
    }
    public static int icon(String category) {
        switch(category) {
            case "Quần":return R.drawable.shop_pants;
            case "Váy":return R.drawable.shop_dress;
            case "Giày":return R.drawable.shop_shoe;
            case "Túi xách":return R.drawable.shop_bag;
            case "Phụ kiện":return R.drawable.shop_glasses;
            case "Đồng hồ":return R.drawable.shop_watch;
            case "Mũ":return R.drawable.shop_cap;
            default:return R.drawable.shop_shirt;
        }
    }
    public static ImageView image(Context c,ShopProduct p,int height) {
        ImageView i=new ImageView(c);
        i.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(c,height)));
        bindImage(i,p);
        return i;
    }
    /** Gán ảnh sản phẩm: skeleton khi đang tải, icon danh mục khi không có ảnh / lỗi. */
    public static void bindImage(ImageView i,ShopProduct p) {
        Context c=i.getContext();
        i.setContentDescription("Ảnh "+p.name);
        boolean has=p.imageUrl!=null && !p.imageUrl.isEmpty();
        int pad=has?0:dp(c,24);
        i.setPadding(pad,pad,pad,pad);
        i.setScaleType(has?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_CENTER);
        com.example.ecom.core.ui.image.InlineImageLoader.load(i,has?p.imageUrl:null,icon(p.category));
    }
    /** 950 -> "950", 1200 -> "1,2k", 15000 -> "15k" (giống cách ghi của sàn TMĐT). */
    static String soldLabel(int n) {
        if(n<1000) return String.valueOf(n);
        double k=n/1000.0;
        String v=k>=10?String.valueOf((int)k):String.format(java.util.Locale.ROOT,"%.1f",k).replace(".0","").replace('.',',');
        return v+"k";
    }
    /** Các view của một card sản phẩm, tạo 1 lần rồi bind lại khi RecyclerView tái sử dụng. */
    public static final class Card {
        public final LinearLayout root;
        final ImageView photo;
        final TextView price,name,sold;
        Card(LinearLayout root,ImageView photo,TextView price,TextView name,TextView sold) {
            this.root=root; this.photo=photo; this.price=price; this.name=name; this.sold=sold;
        }
        public void bind(ShopProduct p,Consumer<ShopProduct> click) {
            bindImage(photo,p);
            price.setText(Formatter.money(p.price));
            name.setText(p.name);
            sold.setText("Đã bán "+soldLabel(p.soldCount));
            root.setOnClickListener(v->click.accept(p));
            root.setContentDescription(p.name+", "+Formatter.money(p.price));
        }
    }
    private static LinearLayout cardShell(Context c) {
        // Card nền trắng, viền rất mảnh, bo 10dp, đổ bóng nhẹ: ảnh trên cùng, rồi giá, rồi tên.
        LinearLayout card=column(c);
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(c,10));
        bg.setStroke(Math.max(1,dp(c,1)/2),Color.argb(20,0,0,0)); // viền 0.5dp, đen 8%
        card.setBackground(bg);
        card.setClipToOutline(true); // ảnh bo theo góc card
        card.setElevation(dp(c,2));
        if(android.os.Build.VERSION.SDK_INT>=28) {
            card.setOutlineAmbientShadowColor(Color.argb(40,0,0,0));
            card.setOutlineSpotShadowColor(Color.argb(40,0,0,0));
        }
        return card;
    }
    public static Card createCard(Context c) {
        LinearLayout card=cardShell(c);
        ImageView photo=new ImageView(c);
        photo.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(c,220)));
        card.addView(photo);
        LinearLayout body=column(c);
        body.setPadding(dp(c,10),dp(c,8),dp(c,10),dp(c,10));
        TextView price=text(c,"",15,true);
        price.setTextColor(ORANGE);
        body.addView(price);
        TextView name=text(c,"",14,false);
        name.setMinLines(2);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setPadding(0,dp(c,4),0,0);
        body.addView(name);
        // Dòng cuối, căn phải: "Đã bán 12" chữ nhỏ, mảnh, xám
        TextView sold=text(c,"",11,false);
        sold.setTextColor(MUTED);
        sold.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));
        sold.setGravity(Gravity.END);
        sold.setPadding(0,dp(c,6),0,0);
        body.addView(sold,new LinearLayout.LayoutParams(-1,-2));
        card.addView(body);
        card.setFocusable(true);
        return new Card(card,photo,price,name,sold);
    }
    public static View card(Context c,ShopProduct p,Consumer<ShopProduct> click) {
        Card card=createCard(c);
        card.bind(p,click);
        return card.root;
    }
    /** Card skeleton (khung xám shimmer) cùng kích thước card thật, dùng khi đang tải danh sách. */
    public static View skeletonCard(Context c) {
        LinearLayout card=cardShell(c);
        View photo=new View(c);
        photo.setBackground(new com.example.ecom.core.ui.image.SkeletonDrawable());
        card.addView(photo,new LinearLayout.LayoutParams(-1,dp(c,220)));
        LinearLayout body=column(c);
        body.setPadding(dp(c,10),dp(c,10),dp(c,10),dp(c,12));
        int[][] bars={{60,16},{100,13},{80,13},{35,10}};
        for(int k=0;k<bars.length;k++) {
            LinearLayout line=row(c);
            line.setWeightSum(100);
            if(k==3) line.setGravity(Gravity.END);
            View bar=new View(c);
            bar.setBackground(new com.example.ecom.core.ui.image.SkeletonDrawable(dp(c,4)));
            line.addView(bar,new LinearLayout.LayoutParams(0,dp(c,bars[k][1]),bars[k][0]));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
            lp.topMargin=k==0?0:dp(c,k==3?10:6);
            body.addView(line,lp);
        }
        card.addView(body);
        card.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return card;
    }
    public static void showCart(Context c) {
        java.util.List<String> lines=LocalCart.lines(c);
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(c).setTitle("Giỏ hàng cục bộ").setMessage(lines.isEmpty()?"Giỏ hàng đang trống":android.text.TextUtils.join("\n\n",lines)).setPositiveButton("Đóng",null).show();
    }
}
