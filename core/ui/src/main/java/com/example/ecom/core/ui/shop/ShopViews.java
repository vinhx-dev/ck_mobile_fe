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
        l.setOrientation(1);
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
        b.setCornerRadius(dp(c,12));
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
        i.setImageResource(icon(p.category));
        i.setScaleType(ImageView.ScaleType.CENTER_CROP);
        i.setContentDescription("Ảnh "+p.name);
        if(p.imageUrl!=null && !p.imageUrl.isEmpty()) {
            com.example.ecom.core.ui.image.InlineImageLoader.load(i,p.imageUrl,icon(p.category));
        } else {
            i.setPadding(dp(c,24),dp(c,24),dp(c,24),dp(c,24));
            i.setScaleType(ImageView.ScaleType.FIT_CENTER);
        }
        i.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(c,height)));
        return i;
    }
    /** 950 -> "950", 1200 -> "1,2k", 15000 -> "15k" (giống cách ghi của sàn TMĐT). */
    static String soldLabel(int n) {
        if(n<1000) return String.valueOf(n);
        double k=n/1000.0;
        String v=k>=10?String.valueOf((int)k):String.format(java.util.Locale.ROOT,"%.1f",k).replace(".0","").replace('.',',');
        return v+"k";
    }
    public static View card(Context c,ShopProduct p,Consumer<ShopProduct> click) {
        // Card nền trắng, viền rất mảnh, bo 10dp, đổ bóng nhẹ: ảnh trên cùng, rồi giá, rồi tên.
        LinearLayout card=column(c);
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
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
        ImageView photo=image(c,p,220);
        photo.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
                o.setRoundRect(0,0,v.getWidth(),v.getHeight(),dp(c,1));
            }
        });
        photo.setClipToOutline(true);
        card.addView(photo);
        LinearLayout body=column(c);
        body.setPadding(dp(c,10),dp(c,8),dp(c,10),dp(c,10));
        TextView price=text(c,Formatter.money(p.price),15,true);
        price.setTextColor(ORANGE);
        body.addView(price);
        TextView name=text(c,p.name,14,false);
        name.setMinLines(2);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setPadding(0,dp(c,4),0,0);
        body.addView(name);
        // Dòng cuối, căn phải: "Đã bán 12" chữ nhỏ, mảnh, xám
        TextView sold=text(c,"Đã bán "+soldLabel(p.soldCount),11,false);
        sold.setTextColor(MUTED);
        sold.setTypeface(android.graphics.Typeface.create("sans-serif-light",android.graphics.Typeface.NORMAL));
        sold.setGravity(android.view.Gravity.END);
        sold.setPadding(0,dp(c,6),0,0);
        body.addView(sold,new LinearLayout.LayoutParams(-1,-2));
        card.addView(body);
        card.setOnClickListener(v->click.accept(p));
        card.setFocusable(true);
        card.setContentDescription(p.name+", "+Formatter.money(p.price));
        return card;
    }
    public static void showCart(Context c) {
        java.util.List<String> lines=LocalCart.lines(c);
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(c).setTitle("Giỏ hàng cục bộ").setMessage(lines.isEmpty()?"Giỏ hàng đang trống":android.text.TextUtils.join("\n\n",lines)).setPositiveButton("Đóng",null).show();
    }
}
