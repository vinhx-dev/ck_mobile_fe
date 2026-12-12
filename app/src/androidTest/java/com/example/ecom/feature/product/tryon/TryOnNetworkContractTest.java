package com.example.ecom.feature.product.tryon;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.provider.MediaStore;
import androidx.lifecycle.SavedStateHandle;
import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.api.auth.AuthNetwork;
import com.example.ecom.core.data.TokenManager;
import com.example.ecom.core.data.User;
import com.example.ecom.feature.product.R;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.*;
import okio.Buffer;

/** Device contract tests with an explicit transport fixture, never Colab inference. */
public final class TryOnNetworkContractTest extends Instrumentation {
    private final List<Uri> photos = new ArrayList<>();
    private final List<String> passed = new ArrayList<>();
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private static void await(CountDownLatch latch) throws Exception {
        check(latch.await(12, TimeUnit.SECONDS), "Callback timed out");
    }
    private Uri photo(byte[] bytes) throws Exception {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, "TryOnContract-" + System.nanoTime() + ".png");
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        Uri uri = getTargetContext().getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        check(uri != null, "Cannot create test photo"); photos.add(uri);
        try (OutputStream out = getTargetContext().getContentResolver().openOutputStream(uri)) { out.write(bytes); }
        return uri;
    }
    private String error(TryOnApi api, Bitmap person, int expectedCode) throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        AtomicReference<String> result = new AtomicReference<>();
        api.generate(7, person, person, new ApiCallback<Bitmap>() {
            @Override public void onSuccess(Bitmap bitmap) { result.set("UNEXPECTED_SUCCESS"); ready.countDown(); }
            @Override public void onError(String message, int code) {
                result.set(code == expectedCode ? message : "WRONG_CODE:" + code); ready.countDown();
            }
        });
        await(ready); return result.get();
    }
    @Override public void onStart() {
        Bundle report = new Bundle(); boolean success = false;
        TokenManager tokens = AuthNetwork.get(getTargetContext()).tokens;
        String oldAccess = tokens.getAccessToken(), oldRefresh = tokens.getRefreshToken(); User oldUser = tokens.getUser();
        Bitmap input = Bitmap.createBitmap(24, 32, Bitmap.Config.ARGB_8888); input.eraseColor(0xFF336699);
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(); input.compress(Bitmap.CompressFormat.PNG, 100, bytes);
            byte[] png = bytes.toByteArray(); Uri selected = photo(png);
            tokens.save("contract-jwt", "contract-refresh", oldUser);
            AtomicReference<Request> captured = new AtomicReference<>();
            AtomicReference<String> multipart = new AtomicReference<>();
            AtomicReference<Throwable> transportError = new AtomicReference<>();
            CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
            OkHttpClient fixture = new OkHttpClient.Builder().addInterceptor(chain -> {
                try {
                    check(Looper.myLooper() != Looper.getMainLooper(), "Upload ran on UI thread");
                    Request request = chain.request(); captured.set(request);
                    Buffer body = new Buffer(); request.body().writeTo(body); multipart.set(body.readUtf8());
                    MultipartBody upload = (MultipartBody) request.body();
                    check(upload.parts().size() == 2, "Relay requires exactly two photos");
                    Buffer garment = new Buffer(); upload.part(1).body().writeTo(garment);
                    byte[] garmentBytes = garment.readByteArray();
                    Bitmap decoded = android.graphics.BitmapFactory.decodeByteArray(garmentBytes, 0, garmentBytes.length);
                    check(decoded != null && decoded.hasAlpha(), "Garment PNG alpha lost"); decoded.recycle();
                    entered.countDown();
                    check(release.await(10, TimeUnit.SECONDS), "Test response gate timed out");
                    return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                            .body(ResponseBody.create(MediaType.parse("image/png"), png)).build();
                } catch (Throwable e) { transportError.set(e); throw new java.io.IOException("Fixture failed", e); }
            }).build();
            TryOnApi api = new TryOnApi(getTargetContext(), fixture, "http://127.0.0.1/api/");
            AtomicReference<VirtualTryOnViewModel> holder = new AtomicReference<>();
            CountDownLatch loaded = new CountDownLatch(1), completed = new CountDownLatch(1);
            runOnMainSync(() -> {
                VirtualTryOnViewModel model = new VirtualTryOnViewModel((Application)getTargetContext().getApplicationContext(), new SavedStateHandle(), api);
                holder.set(model); model.initialize(7, "data:image/png;base64," + android.util.Base64.encodeToString(png, android.util.Base64.NO_WRAP));
                model.changes.observeForever(ignored -> {
                    if (model.canGenerate()) loaded.countDown();
                    if (model.result() != null || model.resultError() != null) completed.countDown();
                });
                check(!model.canGenerate(), "Generate enabled without selected photo"); model.selectPerson(selected);
            });
            await(loaded); runOnMainSync(() -> holder.get().generate()); await(entered);
            runOnMainSync(() -> check(holder.get().generating() && !holder.get().canGenerate(), "Busy state not locked"));
            release.countDown(); await(completed);
            check(transportError.get() == null, "Transport fixture failed: " + transportError.get());
            check("/api/try-on".equals(captured.get().url().encodedPath()), "Duplicate /api in URL");
            check(captured.get().header("Authorization") == null, "Shopping JWT sent to relay");
            check("image/png, application/json".equals(captured.get().header("Accept")), "PNG Accept overwritten");
            check(captured.get().header("X-API-Key") == null, "Colab key sent by Android");
            check(multipart.get().contains("name=\"person\"; filename=\"person.jpg\""), "Wrong person part");
            check(!multipart.get().contains("name=\"productId\""), "Relay does not accept productId");
            check(multipart.get().contains("name=\"garment\"; filename=\"garment.png\""), "Missing garment photo");
            runOnMainSync(() -> check(holder.get().result() != null && holder.get().result().getWidth() == 24
                    && holder.get().canGenerate() && !holder.get().generating(), "Binary PNG was not decoded / UI not unlocked"));
            passed.add("PASS: two-photo multipart, garment PNG alpha, no shopping JWT or Colab key, PNG decoding, background work and busy state");

            OkHttpClient failed = new OkHttpClient.Builder().addInterceptor(chain ->
                    new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(502).message("Bad Gateway")
                            .body(ResponseBody.create(MediaType.parse("application/json"), "{\"detail\":\"Khóa truy cập Colab không hợp lệ\"}")).build()).build();
            check(error(new TryOnApi(getTargetContext(), failed, "http://127.0.0.1/api/"), input, 502).contains("Colab"), "Backend error lost");
            check(tokens.isLoggedIn(), "Colab error cleared Android JWT");
            OkHttpClient unauthorized = new OkHttpClient.Builder().addInterceptor(chain ->
                    new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(401).message("Unauthorized")
                            .body(ResponseBody.create(MediaType.parse("application/json"), "{\"detail\":\"X-Service-Key không đúng.\"}")).build()).build();
            check(error(new TryOnApi(getTargetContext(), unauthorized, "http://127.0.0.1/api/"), input, 401)
                    .contains("X-Service-Key"), "Relay authentication error lost");
            check("contract-jwt".equals(tokens.getAccessToken()), "Relay 401 cleared shopping session");
            OkHttpClient invalid = new OkHttpClient.Builder().addInterceptor(chain ->
                    new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                            .body(ResponseBody.create(MediaType.parse("image/png"), "invalid-png")).build()).build();
            check(error(new TryOnApi(getTargetContext(), invalid, "http://127.0.0.1/api/"), input, -1)
                    .equals(getTargetContext().getString(R.string.try_on_invalid_result)), "Invalid PNG accepted");
            tokens.clear();
            check(error(new TryOnApi(getTargetContext(), fixture, "http://127.0.0.1/api/"), input, 401)
                    .equals(getTargetContext().getString(R.string.try_on_login_required)), "Missing login not handled");
            passed.add("PASS: FastAPI detail errors; relay 401 and Colab failure keep shopping session; malformed PNG and missing login rejected");

            byte[] oversized = new byte[TryOnImages.MAX_PERSON_BYTES + 1]; Uri tooLarge = photo(oversized);
            CountDownLatch checked = new CountDownLatch(1); AtomicReference<Integer> problem = new AtomicReference<>();
            TryOnImages.readPerson(getTargetContext(), tooLarge, (bitmap, error) -> { problem.set(error); checked.countDown(); });
            await(checked); check(problem.get() == R.string.try_on_photo_too_large, "Original file >10 MiB accepted");
            passed.add("PASS: original photo over 10 MiB rejected before upload"); success = true;
        } catch (Throwable e) { passed.add("FAIL: " + android.util.Log.getStackTraceString(e)); }
        finally {
            input.recycle();
            for (Uri uri : photos) try { getTargetContext().getContentResolver().delete(uri, null, null); } catch (Exception ignored) {}
            tokens.save(oldAccess, oldRefresh, oldUser);
        }
        report.putString("stream", String.join("\n", passed) + "\n");
        finish(success ? Activity.RESULT_OK : Activity.RESULT_CANCELED, report);
    }
}
