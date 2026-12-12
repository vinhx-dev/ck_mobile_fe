package com.example.ecom.feature.admin.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Sends original JPEG/PNG bytes, preserving the background, PNG alpha, and EXIF metadata. */
public final class AdminTryOnImageEncoder {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private AdminTryOnImageEncoder() {}

    public static void encode(Context context, Uri uri, AdminImageEncoder.Callback callback) {
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            try {
                String data = read(app, uri);
                MAIN.post(() -> callback.complete(data, null));
            } catch (IOException e) {
                MAIN.post(() -> callback.complete(null, e.getMessage()));
            } catch (Exception | OutOfMemoryError e) {
                MAIN.post(() -> callback.complete(null, "Không đọc được ảnh thử đồ. Hãy chọn lại ảnh PNG/JPG."));
            }
        });
    }

    private static String read(Context context, Uri uri) throws IOException {
        byte[] bytes;
        try (InputStream input = context.getContentResolver().openInputStream(uri);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (input == null) throw new IOException("Không đọc được ảnh thử đồ.");
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > MAX_BYTES) throw new IOException("Ảnh thử đồ không được vượt quá 2 MB.");
                output.write(buffer, 0, count);
            }
            bytes = output.toByteArray();
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        String mime = options.outMimeType;
        if ((!"image/png".equals(mime) && !"image/jpeg".equals(mime)) || options.outWidth < 1 || options.outHeight < 1)
            throw new IOException("Ảnh thử đồ phải là PNG/JPG có nội dung hợp lệ, không chỉ đổi đuôi tệp.");
        if (options.outWidth > 4096 || options.outHeight > 4096 || (long) options.outWidth * options.outHeight > 16_000_000)
            throw new IOException("Ảnh thử đồ tối đa 4096 mỗi chiều và 16 triệu điểm ảnh.");
        options.inJustDecodeBounds = false;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (bitmap == null) throw new IOException("Không giải mã được ảnh thử đồ.");
        boolean visible = false;
        try {
            int[] row = new int[bitmap.getWidth()];
            for (int y = 0; y < bitmap.getHeight() && !visible; y++) {
                bitmap.getPixels(row, 0, row.length, 0, y, row.length, 1);
                for (int pixel : row) {
                    if ((pixel >>> 24) > 0) {
                        visible = true;
                        break;
                    }
                }
            }
        } finally { bitmap.recycle(); }
        if (!visible) throw new IOException("Ảnh thử đồ hoàn toàn trong suốt. Hãy chọn lại ảnh có trang phục.");
        return "data:" + mime + ";base64," + Base64.encodeToString(bytes, Base64.NO_WRAP);
    }
}
