package com.example.ecom.core.data;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Persistent cart scoped to the signed-in user; quantities are checked across all sizes. */
public final class LocalCart {

    public static class CartItem {
        public final int productId;
        public final String size;
        public final String key;
        public final ShopProduct product;
        public int quantity;
        public boolean checked;

        public CartItem(int productId, String size, String key, ShopProduct product, int quantity) {
            this.productId = productId;
            this.size = size;
            this.key = key;
            this.product = product;
            this.quantity = quantity;
            this.checked = false;
        }

        public long getTotalPrice() {
            return product != null ? product.price * quantity : 0;
        }
    }

    private static SharedPreferences prefs(Context c) {
        User owner = new TokenManager(c).getUser();
        String name = owner == null || owner.fullName == null ? "" : owner.fullName;
        return c.getSharedPreferences("customer_cart_" + name, Context.MODE_PRIVATE);
    }

    public static synchronized int quantity(Context c, int id) {
        int count = 0;
        for (Map.Entry<String, ?> e : prefs(c).getAll().entrySet()) {
            if (e.getKey().startsWith(id + ":") && e.getValue() instanceof Integer) {
                count += (Integer) e.getValue();
            }
        }
        return count;
    }

    public static synchronized boolean add(Context c, ShopProduct p, String size, int qty) {
        // Size tự do do admin nhập: chỉ cần thuộc danh sách size của chính sản phẩm (không có size thì bỏ qua)
        boolean validSize = p.sizes.isEmpty() || p.sizes.contains(size);
        if (qty < 1 || !validSize || quantity(c, p.id) + qty > p.stock) {
            return false;
        }
        SharedPreferences sp = prefs(c);
        String key = p.id + ":" + size;
        sp.edit().putInt(key, sp.getInt(key, 0) + qty).apply();
        return true;
    }

    public static synchronized List<CartItem> getItems(Context c) {
        List<CartItem> list = new ArrayList<>();
        Map<String, ?> all = prefs(c).getAll();

        for (Map.Entry<String, ?> e : all.entrySet()) {
            if (e.getValue() instanceof Integer) {
                String[] keyParts = e.getKey().split(":");
                if (keyParts.length >= 2) {
                    try {
                        int pId = Integer.parseInt(keyParts[0]);
                        String size = keyParts[1];
                        int qty = (Integer) e.getValue();
                        ShopProduct p = ShopCatalog.get(pId);
                        if (p != null) {
                            list.add(new CartItem(pId, size, e.getKey(), p, qty));
                        }
                    } catch (Exception ignored) {}
                }
            }
        }
        return list;
    }

    public static synchronized void updateQuantity(Context c, String key, int newQty) {
        if (newQty <= 0) {
            remove(c, key);
        } else {
            prefs(c).edit().putInt(key, newQty).apply();
        }
    }

    public static synchronized void remove(Context c, String key) {
        prefs(c).edit().remove(key).apply();
    }

    public static synchronized void removeMultiple(Context c, List<String> keys) {
        if (keys == null || keys.isEmpty()) return;
        SharedPreferences.Editor editor = prefs(c).edit();
        for (String key : keys) {
            editor.remove(key);
        }
        editor.apply();
    }

    public static synchronized void clear(Context c) {
        prefs(c).edit().clear().apply();
    }

    public static List<String> lines(Context c) {
        List<String> r = new ArrayList<>();
        for (Map.Entry<String, ?> e : prefs(c).getAll().entrySet()) {
            String[] key = e.getKey().split(":");
            ShopProduct p = ShopCatalog.get(Integer.parseInt(key[0]));
            r.add((p == null ? "Sản phẩm #" + key[0] : p.name) + " · Size " + key[1] + " · SL " + e.getValue());
        }
        return r;
    }
}
