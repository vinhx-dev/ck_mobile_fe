package com.example.ecom.feature.product.tryon;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import com.example.ecom.core.ui.image.InlineImageLoader;
import com.example.ecom.feature.product.R;
import android.provider.OpenableColumns;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local previews; both photos are uploaded only after Generate is pressed. */
public final class TryOnImages {
    public static final int MAX_PERSON_BYTES = 10 * 1024 * 1024;
    private static final int MAX_EDGE = 1600;
    private static final ExecutorService IO = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public interface SourceCallback { void ready(String source); }
    public interface PhotoCallback { void ready(Bitmap bitmap, int errorResource); }
    private TryOnImages() {}

    /** The API also supplies Base64 images. Save those locally instead of parceling megabytes in navigation. */
    public static void prepareNavigation(Context context, String source, SourceCallback callback) {
        if (source == null || source.isEmpty() || source.startsWith("https://") || source.startsWith("http://")) {
            callback.ready(source == null ? "" : source);
            return;
        }
        Context app = context.getApplicationContext();
        InlineImageLoader.fetch(source, bitmap -> {
            if (bitmap == null) { callback.ready(""); return; }
            IO.execute(() -> {
                String result = "";
                File file = null;
                try {
                    File directory = new File(app.getCacheDir(), "try-on-garments");
                    if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cache unavailable");
                    file = new File(directory, UUID.randomUUID() + ".png");
                    try (FileOutputStream output = new FileOutputStream(file)) {
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) throw new IOException("Image unavailable");
                    }
                    result = Uri.fromFile(file).toString();
                } catch (IOException ignored) {
                    if (file != null) file.delete();
                }
                String resolved = result;
                MAIN.post(() -> callback.ready(resolved));
            });
        });
    }

    public static void garment(Context context, String source, InlineImageLoader.Callback callback) {
        if (source != null && source.startsWith("file:")) {
            Uri uri = Uri.parse(source);
            Context app = context.getApplicationContext();
            IO.execute(() -> {
                Bitmap bitmap = null;
                try {
                    File directory = new File(app.getCacheDir(), "try-on-garments");
                    File file = new File(uri.getPath());
                    if (!file.getCanonicalPath().startsWith(directory.getCanonicalPath() + File.separator))
                        throw new IOException("Not a garment preview");
                    bitmap = read(app, uri);
                } catch (Exception | OutOfMemoryError ignored) {}
                Bitmap result = bitmap;
                MAIN.post(() -> callback.onLoaded(result));
            });
        } else {
            InlineImageLoader.fetch(source, callback);
        }
    }

    public static void person(Context context, Uri uri, InlineImageLoader.Callback callback) {
        readPerson(context, uri, (bitmap, errorResource) -> callback.onLoaded(bitmap));
    }

    public static void readPerson(Context context, Uri uri, PhotoCallback callback) {
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            Bitmap bitmap = null;
            int error = R.string.try_on_photo_unreadable;
            try {
                if (!"content".equals(uri.getScheme())) throw new IOException("Select a document");
                String type = app.getContentResolver().getType(uri);
                if (type != null && !"image/jpeg".equals(type) && !"image/png".equals(type))
                    throw new PhotoException(R.string.try_on_photo_format);
                // Providers may not report a size. The streaming limit below is authoritative.
                try (android.database.Cursor row = app.getContentResolver().query(uri,
                        new String[]{OpenableColumns.SIZE}, null, null, null)) {
                    if (row != null && row.moveToFirst() && !row.isNull(0) && row.getLong(0) > MAX_PERSON_BYTES)
                        throw new PhotoException(R.string.try_on_photo_too_large);
                }
                bitmap = read(app, uri);
            } catch (PhotoException e) {
                error = e.errorResource;
            } catch (Exception | OutOfMemoryError ignored) {}
            Bitmap result = bitmap;
            int failure = error;
            MAIN.post(() -> callback.ready(result, result == null ? failure : 0));
        });
    }

    private static Bitmap read(Context app, Uri uri) throws IOException {
        byte[] bytes;
        try (InputStream input = app.getContentResolver().openInputStream(uri);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (input == null) throw new IOException("Unreadable image");
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > MAX_PERSON_BYTES) throw new PhotoException(R.string.try_on_photo_too_large);
                output.write(buffer, 0, count);
            }
            bytes = output.toByteArray();
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (options.outWidth < 1 || options.outHeight < 1) throw new IOException("Invalid image");
        if (!"image/jpeg".equals(options.outMimeType) && !"image/png".equals(options.outMimeType))
            throw new PhotoException(R.string.try_on_photo_format);
        options.inSampleSize = 1;
        while (options.outWidth / options.inSampleSize > MAX_EDGE || options.outHeight / options.inSampleSize > MAX_EDGE)
            options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (bitmap == null) throw new IOException("Invalid image");
        Matrix matrix = new Matrix();
        try (InputStream input = new ByteArrayInputStream(bytes)) {
            int orientation = new ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            switch (orientation) {
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: matrix.setScale(-1, 1); break;
                case ExifInterface.ORIENTATION_ROTATE_180: matrix.setRotate(180); break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL: matrix.setScale(1, -1); break;
                case ExifInterface.ORIENTATION_TRANSPOSE: matrix.setRotate(90); matrix.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_ROTATE_90: matrix.setRotate(90); break;
                case ExifInterface.ORIENTATION_TRANSVERSE: matrix.setRotate(-90); matrix.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_ROTATE_270: matrix.setRotate(-90); break;
                default: break;
            }
        } catch (IOException ignored) { /* Images without EXIF need no rotation. */ }
        if (!matrix.isIdentity()) {
            Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
            if (rotated != bitmap) bitmap.recycle();
            bitmap = rotated;
        }
        return bitmap;
    }

    private static final class PhotoException extends IOException {
        final int errorResource;
        PhotoException(int errorResource) { this.errorResource = errorResource; }
    }
}
