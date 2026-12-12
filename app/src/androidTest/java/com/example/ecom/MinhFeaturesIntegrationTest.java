package com.example.ecom;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.RecyclerView;
import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.api.ApiClient;
import com.example.ecom.core.api.auth.AuthRepository;
import com.example.ecom.core.data.LocalCart;
import com.example.ecom.core.data.ShopCatalog;
import com.example.ecom.core.data.User;
import com.example.ecom.core.ui.format.Formatter;
import com.example.ecom.feature.order.cart.CartAdapter;
import com.example.ecom.feature.order.data.Order;
import com.example.ecom.feature.order.data.OrderApi;
import com.example.ecom.feature.home.HomeViewModel;
import com.example.ecom.feature.product.ProductOptionBottomSheet;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Live tests against the configured local backend. Requires a saved admin session.
 * Creates uniquely named fixtures, cancels its own orders, and removes its cart/products/category.
 * Does not alter production classes or replace authentication with a test bypass.
 */
public final class MinhFeaturesIntegrationTest extends Instrumentation {
    private final List<String> results = new ArrayList<>();
    private final List<Long> orders = new ArrayList<>();
    private MainActivity activity;
    private NavController nav;
    private ApiClient api;
    private long categoryId, productId, noSizeId;
    private int originalCartCount;
    private String marker, categoryName, productName;
    private File output;
    private boolean routed;

    interface Checked { void run() throws Exception; }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    private Bundle testArguments;
    @Override public void onCreate(Bundle args) { super.onCreate(args); testArguments=args; start(); }

    @Override public void callActivityOnResume(Activity target) {
        super.callActivityOnResume(target);
        if (target instanceof MainActivity && !routed) {
            routed = true;
            activity = (MainActivity) target;
            nav = ((NavHostFragment) activity.getSupportFragmentManager()
                    .findFragmentById(R.id.navHostFragment)).getNavController();
            // Exercise customer screens with the real authenticated account before Splash role routing.
            nav.navigate("home");
        }
    }

    private <T> T request(Consumer<ApiCallback<T>> call) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<T> value = new AtomicReference<>();
        AtomicReference<String> error = new AtomicReference<>();
        call.accept(new ApiCallback<T>() {
            @Override public void onSuccess(T result) { value.set(result); latch.countDown(); }
            @Override public void onError(String message, int code) {
                error.set("HTTP " + code + ": " + message); latch.countDown();
            }
        });
        check(latch.await(25, TimeUnit.SECONDS), "API timeout");
        check(error.get() == null, error.get());
        return value.get();
    }
    private Object raw(String method, String path, JSONObject body) throws Exception {
        return request(cb -> {
            if ("GET".equals(method)) api.get(path, null, data -> data, cb);
            else api.post(path, body, data -> data, cb);
        });
    }
    private JSONObject object(String method, String path, JSONObject body) throws Exception {
        return (JSONObject) raw(method, path, body);
    }
    private JSONArray array(String path) throws Exception {
        List<JSONObject> values = request(cb -> api.getAllPages(path, null, data -> {
            JSONArray rows = (JSONArray) data;
            List<JSONObject> result = new ArrayList<>();
            for (int i = 0; i < rows.length(); i++) result.add(rows.getJSONObject(i));
            return result;
        }, cb));
        return new JSONArray(values);
    }
    private JSONObject cart() throws Exception { return object("GET", "/cart", null); }
    private void ui(Checked action) {
        AtomicReference<Throwable> error = new AtomicReference<>();
        runOnMainSync(() -> { try { action.run(); } catch (Throwable failure) { error.set(failure); } });
        if (error.get() != null) throw new AssertionError(error.get());
    }
    private void await(BooleanSupplier condition, String message) {
        long deadline = SystemClock.uptimeMillis() + 12000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ok = new AtomicReference<>(false);
            ui(() -> ok.set(condition.getAsBoolean()));
            if (ok.get()) return;
            SystemClock.sleep(100);
        }
        throw new AssertionError(message);
    }
    private Fragment page() {
        return ((NavHostFragment) activity.getSupportFragmentManager().findFragmentById(R.id.navHostFragment))
                .getChildFragmentManager().getPrimaryNavigationFragment();
    }
    private View text(View view, String expected) {
        if (view instanceof TextView && expected.equals(((TextView) view).getText().toString())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = text(group.getChildAt(i), expected);
                if (found != null) return found;
            }
        }
        return null;
    }
    private View root() { return activity.getWindow().getDecorView(); }
    private View sheetRoot() {
        DialogFragment sheet = (DialogFragment) page().getChildFragmentManager().findFragmentByTag("product_options");
        return sheet == null || sheet.getDialog() == null ? null : sheet.getDialog().getWindow().getDecorView();
    }
    private void clickText(String value) {
        await(() -> text(root(), value) != null, "Missing text: " + value);
        ui(() -> {
            View target = text(root(), value);
            while (target != null && !target.isClickable()) target = (View) target.getParent();
            check(target != null && target.isEnabled(), "Disabled: " + value);
            target.performClick();
        });
    }
    private void navigate(String route) {
        ui(() -> {
            if (sheetRoot() != null) ((DialogFragment) page().getChildFragmentManager()
                    .findFragmentByTag("product_options")).dismissNow();
            nav.navigate(route);
        });
        waitForIdleSync();
    }
    private void loadedHome() {
        await(() -> page() instanceof com.example.ecom.feature.home.HomeFragment
                && new androidx.lifecycle.ViewModelProvider(page()).get(HomeViewModel.class).products.getValue() != null
                && "".equals(new androidx.lifecycle.ViewModelProvider(page()).get(HomeViewModel.class).message.getValue()),
                "Home did not finish real API loading");
    }
    private void screenshot(String name) throws Exception {
        Bitmap bitmap = getUiAutomation().takeScreenshot();
        if (bitmap == null) return;
        try (FileOutputStream stream = new FileOutputStream(new File(output, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
        } finally { bitmap.recycle(); }
    }
    private void scenario(String name, Checked action) {
        try {
            action.run(); results.add("PASS | " + name);
        } catch (Throwable error) {
            results.add("FAIL | " + name + " | " + error.getMessage());
            android.util.Log.e("MinhFeaturesQA", name, error);
            try { screenshot("failure-" + results.size()); } catch (Exception ignored) {}
        }
        android.util.Log.i("MinhFeaturesQA", results.get(results.size() - 1));
    }
    private CartAdapter adapter() {
        return (CartAdapter) ((RecyclerView) root().findViewById(com.example.ecom.feature.order.R.id.recyclerCart)).getAdapter();
    }
    private LocalCart.CartItem cartItem(long id) {
        for (LocalCart.CartItem item : adapter().getItems()) if (item.productId == id) return item;
        return null;
    }
    private View cartRow(long id) {
        RecyclerView list = root().findViewById(com.example.ecom.feature.order.R.id.recyclerCart);
        List<LocalCart.CartItem> items = adapter().getItems();
        for (int i = 0; i < items.size(); i++) if (items.get(i).productId == id) {
            RecyclerView.ViewHolder holder = list.findViewHolderForAdapterPosition(i);
            if (holder == null) list.scrollToPosition(i);
            return holder == null ? null : holder.itemView;
        }
        return null;
    }
    private void cartLoaded(long id) {
        await(() -> page() instanceof com.example.ecom.feature.order.cart.CartFragment && cartItem(id) != null,
                "Cart did not display test product");
        await(() -> cartRow(id) != null, "Cart row not attached");
    }
    private void selectOnly(long id) {
        ui(() -> adapter().setAllChecked(false));
        waitForIdleSync();
        await(() -> cartRow(id) != null, "Selected cart row did not rebind");
        ui(() -> cartRow(id).findViewById(com.example.ecom.feature.order.R.id.cbItem).performClick());
    }
    private void positiveDialog() {
        await(() -> getUiAutomation().getRootInActiveWindow() != null, "No active dialog");
        // AlertDialog is owned by the fragment's Activity; select the actual positive button in its window.
        android.view.accessibility.AccessibilityNodeInfo active = getUiAutomation().getRootInActiveWindow();
        List<android.view.accessibility.AccessibilityNodeInfo> buttons = active.findAccessibilityNodeInfosByViewId("android:id/button1");
        check(!buttons.isEmpty(), "Confirmation button not found");
        check(buttons.get(0).performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK), "Confirm click failed");
    }
    private void add(long id, int quantity, String size) throws Exception {
        raw("POST", "/cart/items", ApiClient.json("productId", id, "quantity", quantity, "size", size));
    }
    private void removeOwnCart() throws Exception {
        JSONArray rows = cart().getJSONArray("items");
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            if (row.getLong("productId") == productId || row.getLong("productId") == noSizeId)
                raw("POST", "/cart/items/" + row.getLong("id") + "/delete", null);
        }
    }
    private List<Long> ownOrders() throws Exception {
        List<Long> ids = new ArrayList<>();
        JSONArray values = array("/orders");
        for (int i = 0; i < values.length(); i++) {
            JSONObject order = values.getJSONObject(i);
            if (order.getLong("productId") == productId || order.getLong("productId") == noSizeId) ids.add(order.getLong("id"));
        }
        return ids;
    }
    private void cancelOwnOrders() throws Exception {
        for (long id : ownOrders()) {
            JSONObject order = object("GET", "/orders/" + id, null);
            if ("PENDING".equals(order.getString("status"))) raw("POST", "/orders/" + id + "/cancel", null);
            if (!orders.contains(id)) orders.add(id);
        }
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        output = new File(getTargetContext().getExternalFilesDir(null), "minh-features-qa");
        output.mkdirs();
        api = ApiClient.getInstance(getTargetContext());
        android.accessibilityservice.AccessibilityServiceInfo serviceInfo = getUiAutomation().getServiceInfo();
        serviceInfo.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        getUiAutomation().setServiceInfo(serviceInfo);
        marker = testArguments != null && testArguments.getString("fixturePrefix") != null
                ? testArguments.getString("fixturePrefix") : "QA Minh " + System.currentTimeMillis();
        categoryName = marker + " Category";
        productName = marker + " Áo Cotton";
        try {
            if (testArguments != null && testArguments.getString("email") != null) {
                this.<com.example.ecom.core.api.auth.AuthResponse>request(cb -> new AuthRepository(getTargetContext())
                        .login(testArguments.getString("email"), testArguments.getString("password"), cb));
            }
            User me = this.<User>request(cb -> new AuthRepository(getTargetContext()).me(cb));
            check(me.isAdmin(), "Saved admin session required to create disposable fixtures");
            results.add("PASS | Real server authentication (saved ROLE_ADMIN session)");
            originalCartCount = cart().getJSONArray("items").length();
            String fixtureImage = testArguments.getString("fixtureImageUrl", "http://10.0.2.2:9091/fixture.png");
            categoryId = object("POST", "/categories", ApiClient.json("name", categoryName, "image", fixtureImage)).getLong("id");
            productId = object("POST", "/products", ApiClient.json("name", productName, "price", 150000,
                    "quantity", 8, "size", new JSONArray().put("M").put("L"), "categoryId", categoryId,
                    "description", "Disposable integration fixture", "image", fixtureImage)).getLong("id");
            noSizeId = object("POST", "/products", ApiClient.json("name", marker + " Túi", "price", 210000,
                    "quantity", 8, "size", new JSONArray(), "categoryId", categoryId, "image", fixtureImage)).getLong("id");
            scenario("Cursor pagination loads subsequent pages and keeps keyword/category filters", () -> {
                java.util.Map<String,String> filters = new java.util.HashMap<>();
                filters.put("keyword", marker); filters.put("categoryIds", String.valueOf(categoryId));
                filters.put("paginationType", "cursor");
                filters.put("size", "1");
                JSONObject first = this.<JSONObject>request(cb -> api.get("/products/search", filters, data -> (JSONObject) data, cb));
                check(first.getJSONArray("items").length() == 1 && first.getBoolean("hasNext")
                        && !first.getString("nextCursor").isEmpty(), "First page metadata missing");
                List<Long> ids = this.<List<Long>>request(cb -> api.getAllPages("/products/search", filters, data -> {
                    JSONArray rows = (JSONArray) data; List<Long> values = new ArrayList<>();
                    for (int i = 0; i < rows.length(); i++) values.add(rows.getJSONObject(i).getLong("id"));
                    return values;
                }, cb));
                check(ids.size() == 2 && ids.contains(productId) && ids.contains(noSizeId), "Missing or duplicated cursor results");
                filters.put("categoryIds", "0");
                List<Long> empty = this.<List<Long>>request(cb -> api.getAllPages("/products/search", filters, data -> {
                    check(((JSONArray) data).length() == 0, "Category filter ignored"); return new ArrayList<Long>();
                }, cb));
                check(empty.isEmpty(), "Empty page mapping");
            });
            startActivitySync(new Intent(getTargetContext(), MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            loadedHome();

            scenario("Home recommendations contain available server products", () -> {
                JSONArray search = array("/products/search");
                screenshot("01-home");
                check(search.length() > 0, "Home must display products from /products/search");
            });
            scenario("Category filter and keyword search use live API", () -> {
                navigate("products?category=" + android.net.Uri.encode(categoryName)); loadedHome();
                await(() -> text(root(), productName) != null, "Category missing matching product");
                ui(() -> ((EditText) root().findViewById(com.example.ecom.core.ui.R.id.editSearch)).setText("Áo Cotton"));
                SystemClock.sleep(1100); loadedHome();
                await(() -> text(root(), productName) != null, "Search missing matching product");
                ui(() -> check("Áo Cotton".equals(((EditText) root().findViewById(com.example.ecom.core.ui.R.id.editSearch))
                        .getText().toString()), "Search input changed unexpectedly"));
                screenshot("02-search-category");
            });
            scenario("Pull-down refresh reloads changed server data", () -> {
                navigate("products?category=" + android.net.Uri.encode(categoryName)); loadedHome();
                raw("POST", "/products/" + productId + "/update", ApiClient.json("name", productName, "price", 151000, "quantity", 8));
                ui(() -> {
                    ViewGroup swipe = root().findViewById(com.example.ecom.feature.home.R.id.swipeRefreshLayout);
                    long time = SystemClock.uptimeMillis();
                    swipe.dispatchTouchEvent(MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, 180, 20, 0));
                    for (int i = 1; i <= 10; i++) swipe.dispatchTouchEvent(MotionEvent.obtain(time, time + 20L*i,
                            MotionEvent.ACTION_MOVE, 180, 20 + i*45, 0));
                    swipe.dispatchTouchEvent(MotionEvent.obtain(time, time + 240, MotionEvent.ACTION_UP, 180, 470, 0));
                });
                await(() -> text(root(), Formatter.money(151000)) != null, "Refresh did not display updated price");
                screenshot("03-refresh");
                raw("POST", "/products/" + productId + "/update", ApiClient.json("name", productName, "price", 150000, "quantity", 8));
            });
            scenario("Local sample search supports unaccented and joined Vietnamese words", () -> {
                check(ShopCatalog.matchesSearch("Áo Khoác Cotton", "ao khoac"), "Unaccented query");
                check(ShopCatalog.matchesSearch("Áo Khoác Cotton", "aokhoac"), "Joined query");
                check(!ShopCatalog.matchesSearch("Áo Khoác Cotton", "giay"), "Unrelated query");
            });
            raw("POST", "/products/" + productId + "/update", ApiClient.json("name", productName, "price", 150000, "quantity", 8));
            scenario("Detail, real image, dynamic size validation and add-to-cart UI", () -> {
                navigate("product/" + productId);
                await(() -> text(root(), productName) != null, "Detail product missing");
                await(() -> text(root(), "📌 Thông tin chi tiết sản phẩm") != null, "Specifications missing");
                screenshot("04-detail");
                ui(() -> {
                    View cartButton = findDescription(root(), "Thêm vào giỏ hàng");
                    check(cartButton != null && cartButton.isEnabled(), "Cart button missing/disabled");
                    cartButton.performClick();
                });
                await(() -> sheetRoot() != null, "Product sheet missing");
                ui(() -> {
                    text(sheetRoot(), "Xác nhận").performClick();
                    check(text(sheetRoot(), "Vui lòng chọn size trước khi xác nhận.") != null, "Size guard missing");
                    check(text(sheetRoot(), "M") != null && text(sheetRoot(), "L") != null, "Backend sizes missing");
                    check(text(sheetRoot(), "XL") == null, "Unexpected hardcoded size");
                    text(sheetRoot(), "M").performClick(); text(sheetRoot(), "+").performClick();
                    check(text(sheetRoot(), Formatter.money(300000)) != null, "Quantity total mismatch");
                    text(sheetRoot(), "Xác nhận").performClick();
                });
                await(() -> sheetRoot() == null, "Add to cart failed; sheet still open");
                JSONArray rows = cart().getJSONArray("items"); boolean found = false;
                for (int i = 0; i < rows.length(); i++) if (rows.getJSONObject(i).getLong("productId") == productId) {
                    check(rows.getJSONObject(i).getInt("quantity") == 2, "Server cart quantity"); found = true;
                }
                check(found, "Product was not persisted to server cart");
            });
            scenario("Cart image, quantity update, checked total and single delete", () -> {
                navigate("cart"); cartLoaded(productId);
                await(() -> ((ImageView) cartRow(productId).findViewById(com.example.ecom.feature.order.R.id.imgProduct))
                        .getDrawable() instanceof BitmapDrawable, "Real cart image did not decode");
                ui(() -> cartRow(productId).findViewById(com.example.ecom.feature.order.R.id.btnPlus).performClick());
                await(() -> cartItem(productId).quantity == 3, "Increment not persisted/reflected");
                ui(() -> cartRow(productId).findViewById(com.example.ecom.feature.order.R.id.btnMinus).performClick());
                await(() -> cartItem(productId).quantity == 2, "Decrement not persisted/reflected");
                selectOnly(productId);
                await(() -> text(root(), Formatter.money(300000)) != null, "Selected total mismatch");
                screenshot("05-cart");
                ui(() -> cartRow(productId).findViewById(com.example.ecom.feature.order.R.id.btnDeleteItem).performClick());
                SystemClock.sleep(300); positiveDialog();
                await(() -> cartItem(productId) == null, "Single delete did not refresh UI");
            });
            scenario("Product without size can be added through UI", () -> {
                navigate("product/" + noSizeId);
                await(() -> text(root(), marker + " Túi") != null, "No-size detail missing");
                ui(() -> findDescription(root(), "Thêm vào giỏ hàng").performClick());
                await(() -> sheetRoot() != null, "No-size sheet missing");
                ui(() -> { check(text(sheetRoot(), "Chọn size") == null, "Size forced for no-size product"); text(sheetRoot(), "Xác nhận").performClick(); });
                await(() -> sheetRoot() == null, "No-size add failed");
                navigate("cart"); cartLoaded(noSizeId);
                ui(() -> check(cartRow(noSizeId).findViewById(com.example.ecom.feature.order.R.id.textProductSize)
                        .getVisibility() == View.GONE, "Empty size label should be hidden"));
            });
            scenario("Delete selected cart item preserves unselected item", () -> {
                add(productId, 1, "M"); navigate("cart"); cartLoaded(productId); cartLoaded(noSizeId);
                selectOnly(productId);
                ui(() -> root().findViewById(com.example.ecom.feature.order.R.id.btnDeleteSelected).performClick());
                SystemClock.sleep(300); positiveDialog();
                await(() -> cartItem(productId) == null && cartItem(noSizeId) != null, "Partial deletion changed wrong items");
            });
            scenario("Checkout selected cart item creates server order and preserves unselected", () -> {
                add(productId, 2, "L"); navigate("cart"); cartLoaded(productId); cartLoaded(noSizeId);
                selectOnly(productId);
                ui(() -> root().findViewById(com.example.ecom.feature.order.R.id.btnCheckout).performClick());
                SystemClock.sleep(300); positiveDialog();
                await(() -> page() instanceof com.example.ecom.feature.order.list.OrdersFragment
                        && text(root(), productName) != null, "Checkout did not open populated orders list");
                List<Long> current = ownOrders(); check(!current.isEmpty(), "No persisted server order"); orders.addAll(current);
                JSONArray rows = cart().getJSONArray("items"); boolean preserved = false;
                for (int i = 0; i < rows.length(); i++) {
                    long id = rows.getJSONObject(i).getLong("productId");
                    check(id != productId, "Purchased item remains in cart"); if (id == noSizeId) preserved = true;
                }
                check(preserved, "Unselected product removed by checkout"); screenshot("06-orders");
            });
            scenario("Order detail, date/amount mapping and cancellation restore inventory", () -> {
                List<Order> values = this.<List<Order>>request(cb -> new OrderApi(getTargetContext()).getMyOrders(cb));
                Order own = null; for (Order value : values) if (orders.contains((long)value.id)) { own = value; break; }
                check(own != null && own.total == 300000 && own.createdAt > 0 && own.items.size() == 1, "Order DTO mismatch");
                long id = own.id; navigate("order/" + id);
                await(() -> text(root(), "Hủy đơn hàng") != null, "Order cancellation button missing");
                screenshot("07-order-detail");
                ui(() -> root().findViewById(com.example.ecom.feature.order.R.id.btnCancel).performClick());
                await(() -> root().findViewById(com.example.ecom.feature.order.R.id.btnCancel).getVisibility() == View.GONE, "Cancel did not refresh UI");
                check("CANCELLED".equals(object("GET", "/orders/" + id, null).getString("status")), "Cancel not persisted");
                check(object("GET", "/products/details/" + productId, null).getInt("quantity") == 8, "Stock not restored");
            });
            scenario("Buy-now creates order through product option sheet", () -> {
                cancelOwnOrders(); removeOwnCart(); int before = ownOrders().size(); navigate("product/" + productId);
                await(() -> text(root(), productName) != null, "Detail unavailable"); clickText("Mua ngay");
                await(() -> sheetRoot() != null, "Buy sheet missing");
                ui(() -> { text(sheetRoot(), "M").performClick(); text(sheetRoot(), "Xác nhận").performClick(); });
                await(() -> page() instanceof com.example.ecom.feature.order.detail.OrderDetailFragment, "Buy now did not open order detail");
                List<Long> current = ownOrders(); check(current.size() == before + 1, "Buy order not persisted");
                for (long id : current) if (!orders.contains(id)) orders.add(id);
            });
            scenario("Profile shows exact live shopping statistics", () -> {
                JSONObject stats = object("GET", "/users/me/stats", null);
                navigate("profile");
                String purchased = stats.getLong("purchasedOrders") + " đơn";
                String active = (stats.getLong("pendingOrders") + stats.getLong("shippingOrders")) + " đơn";
                await(() -> purchased.equals(((TextView) root().findViewById(com.example.ecom.feature.profile.R.id.textTotalOrdersCount)).getText().toString())
                        && active.equals(((TextView) root().findViewById(com.example.ecom.feature.profile.R.id.textActiveOrdersCount)).getText().toString())
                        && Formatter.money(stats.optLong("totalSpent")).equals(((TextView) root().findViewById(com.example.ecom.feature.profile.R.id.textTotalPaidAmount)).getText().toString()),
                        "Profile statistics differ from backend"); screenshot("08-profile");
            });
            scenario("Admin order status uses the new POST contract", () -> {
                List<Long> current = ownOrders();
                check(!current.isEmpty(), "Buy-now order is required for status transition");
                long id = current.get(0);
                com.example.ecom.feature.admin.data.AdminApi admin = new com.example.ecom.feature.admin.data.AdminApi(getTargetContext());
                com.example.ecom.feature.admin.data.AdminOrder shipping = this.<com.example.ecom.feature.admin.data.AdminOrder>request(
                        cb -> admin.orderStatus(id, "SHIPPING", cb));
                check("SHIPPING".equals(shipping.status), "Admin shipping transition failed");
                this.<com.example.ecom.feature.admin.data.AdminOrder>request(cb -> admin.orderStatus(id, "CANCELLED", cb));
                check(object("GET", "/products/details/" + productId, null).getInt("quantity") == 8, "Admin cancel did not restore inventory");
            });
            scenario("Delete all cart items and disable empty checkout", () -> {
                check(originalCartCount == 0, "Skipped destructive whole-cart test: pre-existing cart is not empty");
                cancelOwnOrders(); removeOwnCart(); add(productId, 1, "M"); add(noSizeId, 1, "");
                navigate("cart"); cartLoaded(productId); cartLoaded(noSizeId);
                ui(() -> { adapter().setAllChecked(true); root().findViewById(com.example.ecom.feature.order.R.id.btnDeleteSelected).performClick(); });
                SystemClock.sleep(300); positiveDialog();
                await(() -> adapter().getItemCount() == 0 && !root().findViewById(com.example.ecom.feature.order.R.id.btnCheckout).isEnabled(), "Empty cart state incorrect");
                check(cart().getJSONArray("items").length() == 0, "Cart not cleared on server");
            });
        } catch (Throwable failure) {
            results.add("FAIL | Setup or runner | " + android.util.Log.getStackTraceString(failure));
        } finally {
            scenario("Cleanup test fixtures and restore original cart count", () -> {
                cancelOwnOrders(); removeOwnCart();
                if (productId != 0) raw("POST", "/products/" + productId + "/delete", null);
                if (noSizeId != 0) raw("POST", "/products/" + noSizeId + "/delete", null);
                if (categoryId != 0) raw("POST", "/categories/" + categoryId + "/delete", null);
                check(cart().getJSONArray("items").length() == originalCartCount, "Original cart count changed");
            });
            try {
                JSONObject report = new JSONObject().put("commit", "74d2c6c").put("fixturePrefix", marker)
                        .put("accountRole", "ROLE_ADMIN").put("results", new JSONArray(results)).put("cancelledTestOrders", new JSONArray(orders));
                try (FileOutputStream stream = new FileOutputStream(new File(output, "report.json"))) {
                    stream.write(report.toString(2).getBytes(StandardCharsets.UTF_8));
                }
            } catch (Exception error) { results.add("FAIL | Write report | " + error); }
            result.putString("stream", String.join("\n", results) + "\n");
            finish(results.stream().anyMatch(line -> line.startsWith("FAIL")) ? Activity.RESULT_CANCELED : Activity.RESULT_OK, result);
        }
    }
    private View findDescription(View view, String description) {
        if (description.contentEquals(view.getContentDescription() == null ? "" : view.getContentDescription())) return view;
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup)view).getChildCount(); i++) {
            View found = findDescription(((ViewGroup)view).getChildAt(i), description); if (found != null) return found;
        }
        return null;
    }
}
