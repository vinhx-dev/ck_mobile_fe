package com.example.ecom;

import android.app.Activity;
import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.util.Base64;
import com.example.ecom.feature.admin.utils.AdminTryOnImageEncoder;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Exercises the production encoder without an account, backend, or AI service. */
public final class AdminTryOnImageEncoderTest extends Instrumentation {
    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private byte[] image(Bitmap.CompressFormat format, boolean hasAlpha, int background, boolean garment) throws Exception {
        Bitmap image = Bitmap.createBitmap(80, 100, Bitmap.Config.ARGB_8888);
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            image.setHasAlpha(hasAlpha);
            image.eraseColor(background);
            if (garment) for (int x = 20; x < 60; x++) for (int y = 20; y < 80; y++)
                image.setPixel(x, y, 0xFFAA2266);
            check(image.compress(format, 100, output), "Cannot make fixture");
            return output.toByteArray();
        } finally { image.recycle(); }
    }

    private byte[] png(boolean hasAlpha, int background, boolean garment) throws Exception {
        return image(Bitmap.CompressFormat.PNG, hasAlpha, background, garment);
    }

    private void encode(byte[] input, String expectedMime, String expectedError) throws Exception {
        File file = File.createTempFile("tryon-white-", ".png", getTargetContext().getCacheDir());
        try {
            try (FileOutputStream output = new FileOutputStream(file)) { output.write(input); }
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<String> encoded = new AtomicReference<>();
            AtomicReference<String> error = new AtomicReference<>();
            AtomicReference<Boolean> onMain = new AtomicReference<>(false);
            AdminTryOnImageEncoder.encode(getTargetContext(), Uri.fromFile(file), (data, failure) -> {
                encoded.set(data); error.set(failure);
                onMain.set(Looper.myLooper() == Looper.getMainLooper());
                done.countDown();
            });
            check(done.await(15, TimeUnit.SECONDS), "Encoder timed out");
            check(onMain.get(), "Callback must run on main thread");
            if (expectedError != null) {
                check(encoded.get() == null && error.get() != null && error.get().contains(expectedError),
                        "Unexpected validation result: " + error.get());
            } else {
                check(error.get() == null && encoded.get() != null, "Image rejected: " + error.get());
                check(encoded.get().startsWith("data:" + expectedMime + ";base64,"), "Wrong upload MIME");
                byte[] actual = Base64.decode(encoded.get().substring(encoded.get().indexOf(',') + 1), Base64.DEFAULT);
                check(Arrays.equals(input, actual), "Upload changed source image bytes or background");
            }
        } finally { file.delete(); }
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            encode(png(false, 0xFFFFFFFF, true), "image/png", null);
            encode(png(true, 0xFFFFFFFF, true), "image/png", null);
            encode(png(true, 0, true), "image/png", null);
            encode(image(Bitmap.CompressFormat.JPEG, false, 0xFFFFFFFF, true), "image/jpeg", null);
            encode(png(true, 0, false), null, "hoàn toàn trong suốt");
            encode(new byte[]{1, 2, 3}, null, "phải là PNG/JPG");
            encode(new byte[2 * 1024 * 1024 + 1], null, "2 MB");
            result.putString("stream", "PASS: white JPG, RGB white PNG, RGBA white PNG, transparent PNG keep exact bytes and MIME; "
                    + "empty alpha, invalid images, and oversized uploads rejected.\nADMIN_TRYON_ENCODER_PASS\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            result.putString("stream", "FAIL: " + android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
