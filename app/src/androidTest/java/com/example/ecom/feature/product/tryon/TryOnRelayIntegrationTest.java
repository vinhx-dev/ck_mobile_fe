package com.example.ecom.feature.product.tryon;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentValues;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.View;
import android.widget.TextView;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import com.example.ecom.MainActivity;
import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.api.ApiConfig;
import com.example.ecom.core.api.auth.AuthRepository;
import com.example.ecom.core.data.ShopProduct;
import com.example.ecom.core.data.TokenManager;
import com.example.ecom.core.data.User;
import com.example.ecom.core.ui.shop.CatalogRepository;
import com.example.ecom.feature.product.ProductDetailFragment;
import com.example.ecom.feature.product.R;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Real catalogue, photo picker callback and Colab inference; never creates server records.
 * Requires a saved login or disposable email/password arguments, plus person.jpg
 * in external-files/tryon-relay-qa. Restores the previous app session afterwards.
 */
public final class TryOnRelayIntegrationTest extends Instrumentation {
    private MainActivity activity;
    private NavController nav;
    private boolean routed;
    private Uri person;
    private File output;
    private Bundle arguments;
    private final List<String> passed = new ArrayList<>();
    interface Checked { void run() throws Exception; }
    @Override public void onCreate(Bundle args) { super.onCreate(args); arguments = args; start(); }
    @Override public void callActivityOnResume(Activity target) {
        super.callActivityOnResume(target);
        if (target instanceof MainActivity && !routed) {
            routed = true;
            activity = (MainActivity) target;
            nav = ((NavHostFragment) activity.getSupportFragmentManager()
                    .findFragmentById(com.example.ecom.R.id.navHostFragment)).getNavController();
            nav.navigate("home");
        }
    }
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    private void ui(Checked action) {
        AtomicReference<Throwable> error = new AtomicReference<>();
        runOnMainSync(() -> { try { action.run(); } catch (Throwable problem) { error.set(problem); } });
        if (error.get() != null) throw new AssertionError(error.get());
    }
    private void await(BooleanSupplier condition, int seconds, String message) {
        long deadline = SystemClock.uptimeMillis() + seconds * 1000L;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ok = new AtomicReference<>(false);
            ui(() -> ok.set(condition.getAsBoolean()));
            if (ok.get()) return;
            SystemClock.sleep(100);
        }
        throw new AssertionError(message);
    }
    private <T> T request(Consumer<ApiCallback<T>> call) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<T> value = new AtomicReference<>();
        AtomicReference<String> error = new AtomicReference<>();
        call.accept(new ApiCallback<T>() {
            public void onSuccess(T data) { value.set(data); done.countDown(); }
            public void onError(String message, int code) { error.set(code + ": " + message); done.countDown(); }
        });
        check(done.await(30, TimeUnit.SECONDS), "API timed out");
        check(error.get() == null, "API error: " + error.get());
        return value.get();
    }
    private androidx.fragment.app.Fragment page() {
        return ((NavHostFragment) activity.getSupportFragmentManager()
                .findFragmentById(com.example.ecom.R.id.navHostFragment))
                .getChildFragmentManager().getPrimaryNavigationFragment();
    }
    private VirtualTryOnViewModel model() {
        return new ViewModelProvider(page()).get(VirtualTryOnViewModel.class);
    }
    private View root() { return activity.getWindow().getDecorView(); }
    private void press(int id) {
        ui(() -> { View button = root().findViewById(id);
            check(button != null && button.isShown() && button.isEnabled(), "Button unavailable: " + id);
            button.performClick(); });
    }
    private void shot(String name) throws Exception {
        waitForIdleSync();
        SystemClock.sleep(250);
        Bitmap bitmap = getUiAutomation().takeScreenshot();
        check(bitmap != null, "Screenshot unavailable");
        try (FileOutputStream stream = new FileOutputStream(new File(output, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
        } finally { bitmap.recycle(); }
    }
    private Uri document() throws Exception {
        File source = new File(output, "person.jpg");
        check(source.isFile(), "Push the public person.jpg fixture before running this test");
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, "TryOnRelayQA-" + System.nanoTime() + ".jpg");
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        Uri uri = getTargetContext().getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        check(uri != null, "Cannot create test document");
        person = uri;
        try (FileInputStream input = new FileInputStream(source);
             OutputStream stream = getTargetContext().getContentResolver().openOutputStream(uri)) {
            byte[] buffer = new byte[8192]; int count;
            while ((count = input.read(buffer)) != -1) stream.write(buffer, 0, count);
        }
        return uri;
    }
    @Override public void onStart() {
        Bundle report = new Bundle(); boolean success = false;
        TokenManager tokens = new TokenManager(getTargetContext());
        String oldAccess = tokens.getAccessToken(), oldRefresh = tokens.getRefreshToken();
        User oldUser = tokens.getUser();
        output = new File(getTargetContext().getExternalFilesDir(null), "tryon-relay-qa"); output.mkdirs();
        try {
            if (arguments != null && arguments.getString("email") != null) {
                this.<com.example.ecom.core.api.auth.AuthResponse>request(cb -> new AuthRepository(getTargetContext())
                        .login(arguments.getString("email"), arguments.getString("password"), cb));
            }
            User me = this.<User>request(cb -> new AuthRepository(getTargetContext()).me(cb));
            check(me != null, "Saved login required");
            List<ShopProduct> products = this.<CatalogRepository.SearchPage>request(cb -> new CatalogRepository(getTargetContext()).searchPage("", null, null, 100, cb)).items;
            ShopProduct selected = null;
            for (ShopProduct product : products) {
                if (product.id > 0 && product.imageUrl != null && !product.imageUrl.isEmpty()) {
                    if (selected == null) selected = product;
                    if (product.name.toLowerCase(java.util.Locale.ROOT).contains("áo")) { selected = product; break; }
                }
            }
            check(selected != null, "No real product with an image");
            int productId = selected.id;
            passed.add("PASS: real authenticated catalogue; product " + productId + " / " + selected.name);
            document();
            startActivitySync(new Intent(getTargetContext(), MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            ui(() -> nav.navigate("product/" + productId));
            await(() -> page() instanceof ProductDetailFragment && root().findViewById(R.id.btnVirtualTryOn) != null
                    && root().findViewById(R.id.btnVirtualTryOn).isEnabled(), 30, "Product detail did not load");
            press(R.id.btnVirtualTryOn);
            await(() -> page() instanceof VirtualTryOnFragment && !model().loadingGarment(), 30, "Garment did not settle");
            ui(() -> check(model().garment() != null, "Cannot download the actual product image"));
            check(!root().findViewById(R.id.btnGenerateTryOn).isEnabled(), "Generate enabled without a photo");
            IntentFilter filter = new IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
            filter.addCategory(Intent.CATEGORY_OPENABLE); filter.addDataType("*/*");
            ActivityMonitor picker = addMonitor(filter, new ActivityResult(Activity.RESULT_OK,
                    new Intent().setData(person).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)), true);
            try {
                press(R.id.btnChoosePerson);
                await(() -> picker.getHits() == 1 && model().canGenerate(), 20, "Photo picker result did not load");
            } finally { removeMonitor(picker); }
            passed.add("PASS: visible try-on entry, actual garment download, photo document loading and Generate validation");
            shot("01-inputs");
            press(R.id.btnGenerateTryOn);
            ui(() -> check(model().generating() && !model().canGenerate(), "Generate did not lock while running"));
            await(() -> !model().generating(), 250, "Inference did not complete before the client timeout");
            ui(() -> check(model().result() != null, "Live relay error: " + model().resultError()));
            try (FileOutputStream stream = new FileOutputStream(new File(output, "result.png"))) {
                model().result().compress(Bitmap.CompressFormat.PNG, 100, stream);
            }
            ui(() -> {
                check(root().findViewById(R.id.tryOnResultImage).getVisibility() == View.VISIBLE, "Result hidden");
                check(((TextView) root().findViewById(R.id.tryOnResultMessage)).getText().toString()
                        .equals(getTargetContext().getString(R.string.try_on_result_ready)), "Wrong result state");
            });
            waitForIdleSync();
            ui(() -> {
                androidx.core.widget.NestedScrollView scroll = root().findViewById(R.id.tryOnScroll);
                scroll.scrollTo(0, scroll.getChildAt(0).getHeight());
            });
            await(() -> {
                View image = root().findViewById(R.id.tryOnResultImage);
                android.graphics.Rect bounds = new android.graphics.Rect();
                return image.getGlobalVisibleRect(bounds) && bounds.height() >= image.getHeight() / 2;
            }, 5, "Result did not scroll into view");
            shot("02-result");
            passed.add("PASS: real Colab inference through " + ApiConfig.TRY_ON_BASE_URL + "try-on; PNG "
                    + model().result().getWidth() + "x" + model().result().getHeight() + " displayed in the app");
            this.<User>request(cb -> new AuthRepository(getTargetContext()).me(cb));
            passed.add("PASS: shopping backend session still valid after inference");
            success = true;
        } catch (Throwable error) {
            passed.add("FAIL: " + android.util.Log.getStackTraceString(error));
            if (activity != null) try { shot("failure"); } catch (Exception ignored) { }
        } finally {
            if (person != null) try { getTargetContext().getContentResolver().delete(person, null, null); } catch (Exception ignored) { }
            if (arguments != null && arguments.getString("email") != null) tokens.save(oldAccess, oldRefresh, oldUser);
        }
        report.putString("stream", String.join("\n", passed) + "\n");
        finish(success ? Activity.RESULT_OK : Activity.RESULT_CANCELED, report);
    }
}
