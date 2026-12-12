package com.example.ecom;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentValues;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcel;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import com.example.ecom.core.data.ShopCatalog;
import com.example.ecom.core.data.ShopProduct;
import com.example.ecom.core.navigation.AppPages;
import com.example.ecom.core.navigation.AppRouter;
import com.example.ecom.feature.product.ProductDetailFragment;
import com.example.ecom.feature.product.tryon.VirtualTryOnFragment;
import com.example.ecom.feature.product.tryon.VirtualTryOnViewModel;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.json.JSONArray;
import org.json.JSONObject;

/** API-29 device smoke test: controlled document results plus real system picker cancellation.
 * Uses disposable local images and a local catalogue fixture, never creates a try-on result or server records.
 */
public final class VirtualTryOnSmokeTest extends Instrumentation {
    private static final int PRODUCT_ID = -97001;
    private static final String PRODUCT_NAME = "Áo thử đồ / xanh & trắng? #1";
    private final List<String> results = new ArrayList<>();
    private final List<Uri> photos = new ArrayList<>();
    private MainActivity activity;
    private NavController nav;
    private File output;
    private Uri first, second, invalid;
    private String prefix;
    private boolean launched;
    private int passCount;
    interface Checked { void run() throws Exception; }

    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    @Override public void callActivityOnResume(Activity target) {
        super.callActivityOnResume(target);
        if (target instanceof MainActivity) {
            activity = (MainActivity) target;
            nav = ((NavHostFragment)activity.getSupportFragmentManager().findFragmentById(R.id.navHostFragment)).getNavController();
            // UI-only fixture session, as in CustomerUiSmokeTest; production authentication is unchanged.
            AppRouter.install(nav, () -> true);
            com.example.ecom.core.api.auth.AuthNetwork.get(activity).setSessionExpiredListener(null);
            if (!launched) { launched = true; nav.navigate("product/" + PRODUCT_ID); }
        }
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private void ui(Checked action) {
        AtomicReference<Throwable> error = new AtomicReference<>();
        runOnMainSync(() -> { try { action.run(); } catch (Throwable problem) { error.set(problem); } });
        if (error.get() != null) throw new AssertionError(error.get());
    }
    private void await(BooleanSupplier condition, String message) {
        long deadline = SystemClock.uptimeMillis() + 16000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> ok = new AtomicReference<>(false);
            ui(() -> ok.set(condition.getAsBoolean()));
            if (ok.get()) return;
            SystemClock.sleep(100);
        }
        throw new AssertionError(message);
    }
    private View root() { return activity.getWindow().getDecorView(); }
    private Fragment page() {
        return ((NavHostFragment)activity.getSupportFragmentManager().findFragmentById(R.id.navHostFragment))
                .getChildFragmentManager().getPrimaryNavigationFragment();
    }
    private VirtualTryOnViewModel model() { return new ViewModelProvider(page()).get(VirtualTryOnViewModel.class); }
    private View text(View v, String expected) {
        if (v instanceof TextView && expected.equals(((TextView)v).getText().toString())) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup)v).getChildCount(); i++) {
            View found = text(((ViewGroup)v).getChildAt(i), expected); if (found != null) return found;
        }
        return null;
    }
    private View sheet() {
        DialogFragment dialog = (DialogFragment)page().getChildFragmentManager().findFragmentByTag("product_options");
        return dialog == null || dialog.getDialog() == null ? null : dialog.getDialog().getWindow().getDecorView();
    }
    private void press(int id) { ui(() -> { View v = root().findViewById(id); check(v != null && v.isEnabled(), "Button unavailable"); v.performClick(); }); }
    private void shot(String name) throws Exception {
        waitForIdleSync(); SystemClock.sleep(250);
        Bitmap bitmap = getUiAutomation().takeScreenshot();
        try (FileOutputStream stream = new FileOutputStream(new File(output, name + ".png"))) {
            check(bitmap != null && bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream), "Screenshot unavailable");
        } finally { if (bitmap != null) bitmap.recycle(); }
    }
    private void step(String name, Checked action) throws Exception {
        try { action.run(); results.add("PASS | " + name); passCount++; }
        catch (Throwable error) {
            results.add("FAIL | " + name + " | " + android.util.Log.getStackTraceString(error));
            try { shot("failure"); } catch (Exception ignored) {}
            throw new Exception(name, error);
        }
        android.util.Log.i("VirtualTryOnQA", results.get(results.size()-1));
    }
    private Uri photo(String name, int color, boolean corrupt) throws Exception {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/TryOnQA");
        values.put(MediaStore.Images.Media.DATE_ADDED, System.currentTimeMillis() / 1000);
        values.put(MediaStore.Images.Media.DATE_MODIFIED, System.currentTimeMillis() / 1000);
        values.put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis());
        values.put(MediaStore.Images.Media.IS_PENDING, 1);
        Uri uri = getTargetContext().getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        check(uri != null, "Cannot create disposable photo"); photos.add(uri);
        try (OutputStream stream = getTargetContext().getContentResolver().openOutputStream(uri)) {
            if (corrupt) stream.write("not an image".getBytes(StandardCharsets.UTF_8));
            else {
                Bitmap image = Bitmap.createBitmap(180, 280, Bitmap.Config.ARGB_8888); image.eraseColor(color);
                image.compress(Bitmap.CompressFormat.PNG, 100, stream); image.recycle();
            }
        }
        values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0);
        getTargetContext().getContentResolver().update(uri, values, null, null);
        if (!corrupt) {
            try (android.database.Cursor row = getTargetContext().getContentResolver().query(uri,
                    new String[]{MediaStore.Images.Media.DATA}, null, null, null)) {
                if (row != null && row.moveToFirst()) {
                    CountDownLatch scanned = new CountDownLatch(1);
                    android.media.MediaScannerConnection.scanFile(getTargetContext(), new String[]{row.getString(0)},
                            new String[]{"image/png"}, (path, scannedUri) -> scanned.countDown());
                    check(scanned.await(12, TimeUnit.SECONDS), "MediaStore photo indexing timed out");
                }
            }
        }
        return uri;
    }
    private void pickerResult(Uri uri) {
        pickerResult(uri, com.example.ecom.feature.product.R.id.btnChangePerson);
    }
    private void pickerResult(Uri uri, int buttonId) {
        Intent data = uri == null ? null : new Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ActivityMonitor monitor = addMonitor(documentFilter(),
                new ActivityResult(uri == null ? Activity.RESULT_CANCELED : Activity.RESULT_OK, data), true);
        try {
            press(buttonId);
            await(() -> monitor.getHits() == 1, "OpenDocument picker was not launched");
        } finally { removeMonitor(monitor); }
    }
    private IntentFilter documentFilter() {
        IntentFilter filter = new IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
        filter.addCategory(Intent.CATEGORY_OPENABLE);
        try { filter.addDataType("*/*"); }
        catch (IntentFilter.MalformedMimeTypeException impossible) { throw new AssertionError(impossible); }
        return filter;
    }
    @Override public void onStart() {
        Bundle result = new Bundle();
        prefix = "TryOn-QA-" + System.currentTimeMillis();
        output = new File(getTargetContext().getExternalFilesDir(null), "virtual-try-on-qa"); output.mkdirs();
        try {
            check(Build.VERSION.SDK_INT == 29, "Run this suite on the requested API 29 emulator");
            android.accessibilityservice.AccessibilityServiceInfo info = getUiAutomation().getServiceInfo();
            info.packageNames = null;
            info.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                    | android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                    | android.accessibilityservice.AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
            getUiAutomation().setServiceInfo(info);
            Bitmap garment = Bitmap.createBitmap(80, 100, Bitmap.Config.ARGB_8888); garment.eraseColor(0xFFFF6500);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(); garment.compress(Bitmap.CompressFormat.PNG, 100, bytes); garment.recycle();
            String image = "data:image/png;base64," + android.util.Base64.encodeToString(bytes.toByteArray(), android.util.Base64.NO_WRAP);
            ShopCatalog.cache(new ShopProduct(PRODUCT_ID, PRODUCT_NAME, 150000, 10, "Áo", "Test fixture", image));
            first = photo(prefix + "-1.png", 0xFF159B70, false);
            second = photo(prefix + "-2.png", 0xFF4063D8, false);
            invalid = photo(prefix + "-invalid.png", 0, true);
            startActivitySync(new Intent(getTargetContext(), MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            await(() -> page() instanceof ProductDetailFragment && text(root(), PRODUCT_NAME) != null, "Detail did not load fixture");

            step("Detail button and size-sheet entry preserve M / quantity 2 on return", () -> {
                check(root().findViewById(com.example.ecom.feature.product.R.id.btnVirtualTryOn) != null, "Detail entry missing");
                ui(() -> text(root(), "Mua ngay").performClick()); await(() -> sheet() != null, "Options sheet missing");
                ui(() -> { text(sheet(), "M").performClick(); text(sheet(), "+").performClick();
                    sheet().findViewById(com.example.ecom.feature.product.R.id.btnVirtualTryOn).performClick(); });
                await(() -> page() instanceof VirtualTryOnFragment && model().garment() != null, "Try-on did not load garment");
                ui(() -> {
                    check(page().requireArguments().getInt(AppPages.ARG_PRODUCT_ID) == PRODUCT_ID, "Wrong product ID");
                    check(PRODUCT_NAME.equals(page().requireArguments().getString(AppPages.ARG_PRODUCT_NAME)), "Wrong product name");
                    Parcel parcel = Parcel.obtain(); parcel.writeBundle(page().requireArguments());
                    check(parcel.dataSize() < 10000, "Image data incorrectly embedded in back stack"); parcel.recycle();
                });
                shot("01-empty");
                press(com.example.ecom.feature.product.R.id.tryOnBack);
                await(() -> page() instanceof ProductDetailFragment, "Back did not return to product detail");
                ui(() -> text(root(), "Mua ngay").performClick()); await(() -> sheet() != null, "Restored options missing");
                ui(() -> {
                    check(((com.google.android.material.chip.Chip)text(sheet(), "M")).isChecked(), "Selected size was lost");
                    check(text(sheet(), "300.000 ₫") != null, "Quantity was lost");
                    ((DialogFragment)page().getChildFragmentManager().findFragmentByTag("product_options")).dismissNow();
                });
                press(com.example.ecom.feature.product.R.id.btnVirtualTryOn);
                await(() -> page() instanceof VirtualTryOnFragment && model().garment() != null, "Detail entry failed");
                check(!root().findViewById(com.example.ecom.feature.product.R.id.btnGenerateTryOn).isEnabled(), "Generate enabled without person photo");
            });
            step("API 29 OpenDocument result previews a valid MediaStore photo", () -> {
                pickerResult(first, com.example.ecom.feature.product.R.id.btnChoosePerson);
                await(() -> model().person() != null && !model().loadingPerson(), "Selected document did not preview");
                ui(() -> check(model().person().getPixel(0,0) == 0xFF159B70, "Wrong photo preview"));
                ui(() -> check(!model().canGenerate(), "Local samples must not be sent as backend product IDs"));
                shot("02-selected");
            });
            step("Cancelling system picker preserves selected photo", () -> {
                AtomicReference<String> before = new AtomicReference<>(); ui(() -> before.set(model().personUri().toString()));
                press(com.example.ecom.feature.product.R.id.btnChangePerson);
                SystemClock.sleep(700);
                check(getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK), "System Back failed");
                await(() -> getUiAutomation().getRootInActiveWindow() != null
                        && "com.example.ecom".contentEquals(getUiAutomation().getRootInActiveWindow().getPackageName()), "Picker did not close");
                ui(() -> check(before.get().equals(model().personUri().toString()), "Cancel replaced the previous image"));
            });
            step("Change photo and reject a corrupt document while keeping last good preview", () -> {
                pickerResult(second); await(() -> !model().loadingPerson() && model().person().getPixel(0,0) == 0xFF4063D8, "Replacement image missing");
                pickerResult(invalid); await(() -> !model().loadingPerson() && !model().personError().isEmpty(), "Corrupt image was accepted");
                ui(() -> check(model().person().getPixel(0,0) == 0xFF4063D8 && second.equals(model().personUri()), "Invalid photo destroyed last valid image"));
                pickerResult(null);
                ui(() -> check(second.equals(model().personUri()), "Controlled cancel changed URI"));
            });
            step("Photo preview survives Activity recreation and opens enlarged", () -> {
                MainActivity previous = activity;
                ui(() -> activity.recreate());
                await(() -> activity != previous && page() instanceof VirtualTryOnFragment && model().person() != null && !model().loadingPerson(), "Photo lost on recreation");
                ui(() -> check(second.equals(model().personUri()), "Wrong restored URI"));
                press(com.example.ecom.feature.product.R.id.tryOnPersonPreview);
                await(() -> page().getChildFragmentManager().findFragmentByTag("try_on_preview") != null, "Large preview did not open");
                ui(() -> ((DialogFragment)page().getChildFragmentManager().findFragmentByTag("try_on_preview")).dismissNow());
            });
            step("Local sample requires a real backend productId before generation", () -> {
                ui(() -> check(!model().canGenerate() && model().result()==null && model().resultError()==null,
                        "Local sample incorrectly generated or reported a server response"));
                ui(() -> ((androidx.core.widget.NestedScrollView)root().findViewById(com.example.ecom.feature.product.R.id.tryOnScroll)).fullScroll(View.FOCUS_DOWN));
                shot("03-local-sample");
            });
            step("Missing preview still preserves the local sample restriction", () -> {
                press(com.example.ecom.feature.product.R.id.tryOnBack);
                await(() -> page() instanceof ProductDetailFragment, "Detail unavailable");
                ui(() -> AppRouter.toVirtualTryOn(page(), PRODUCT_ID, PRODUCT_NAME, ""));
                await(() -> page() instanceof VirtualTryOnFragment && !model().loadingGarment(), "Missing-image state did not settle");
                ActivityMonitor monitor = addMonitor(documentFilter(),
                        new ActivityResult(Activity.RESULT_OK, new Intent().setData(first)), true);
                try { press(com.example.ecom.feature.product.R.id.btnChoosePerson);
                    await(() -> model().person() != null, "Person not selected for missing-garment test"); }
                finally { removeMonitor(monitor); }
                ui(() -> check(!model().canGenerate() && !root().findViewById(com.example.ecom.feature.product.R.id.btnGenerateTryOn).isEnabled(), "Generate enabled without garment image"));
                shot("04-missing-garment");
            });
            step("Manifest has no broad photo-library permissions", () -> {
                String[] permissions = getTargetContext().getPackageManager().getPackageInfo("com.example.ecom", android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions;
                if (permissions != null) for (String permission : permissions)
                    check(!permission.equals("android.permission.READ_EXTERNAL_STORAGE") && !permission.equals("android.permission.READ_MEDIA_IMAGES")
                            && !permission.equals("android.permission.MANAGE_EXTERNAL_STORAGE"), "Unexpected broad library permission");
            });
        } catch (Throwable failure) {
            if (results.isEmpty() || !results.get(results.size()-1).startsWith("FAIL")) results.add("FAIL | Setup | " + android.util.Log.getStackTraceString(failure));
        } finally {
            for (Uri uri : photos) try { getTargetContext().getContentResolver().delete(uri, null, null); } catch (Exception ignored) {}
            try {
                JSONObject report = new JSONObject().put("api", Build.VERSION.SDK_INT).put("passes", passCount)
                        .put("backend", "Live backend/AI covered by TryOnImageIntegrationTest").put("results", new JSONArray(results));
                try (FileOutputStream stream = new FileOutputStream(new File(output, "report.json"))) { stream.write(report.toString(2).getBytes(StandardCharsets.UTF_8)); }
            } catch (Exception error) { results.add("FAIL | report | " + error); }
            result.putString("stream", String.join("\n", results) + "\n");
            finish(results.stream().anyMatch(line -> line.startsWith("FAIL")) ? Activity.RESULT_CANCELED : Activity.RESULT_OK, result);
        }
    }
}
