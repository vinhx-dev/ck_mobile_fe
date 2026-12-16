package com.example.ecom.core.ui.image;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.*;
import java.lang.ref.WeakReference;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.*;

/** Decodes API images off the UI thread. Older public URLs never receive app credentials. */
public final class InlineImageLoader {
    private static final int INLINE_LIMIT=2*1024*1024, URL_LIMIT=8*1024*1024;
    private static final ExecutorService POOL=Executors.newFixedThreadPool(2);
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    // 1/6 bộ nhớ app cho ảnh đã giải mã: cuộn lên lại không phải tải/giải mã lại
    private static final LruCache<String,Bitmap> CACHE=new LruCache<String,Bitmap>((int)Math.min(Integer.MAX_VALUE,Runtime.getRuntime().maxMemory()/6)) {
        @Override protected int sizeOf(String key,Bitmap image) { return image.getAllocationByteCount(); }
    };
    private InlineImageLoader() {}

    public interface Callback { void onLoaded(Bitmap bitmap); }

    /** Hiện skeleton trong lúc tải; ảnh đã có trong cache thì hiện ngay; lỗi/không có ảnh thì dùng placeholder. */
    public static void load(ImageView view,String source,int placeholder) {
        Object request=new Object();
        view.setTag(request);
        if(source==null || source.trim().isEmpty()) { view.setImageResource(placeholder); return; }
        Bitmap cached=cached(source);
        if(cached!=null) { view.setImageBitmap(cached); return; }
        view.setImageDrawable(new SkeletonDrawable());
        WeakReference<ImageView> target=new WeakReference<>(view);
        fetch(source,bitmap -> {
            ImageView current=target.get();
            if(current==null || current.getTag()!=request) return;
            if(bitmap!=null) current.setImageBitmap(bitmap); else current.setImageResource(placeholder);
        });
    }

    /** Ảnh đã giải mã sẵn trong bộ nhớ (hoặc null). */
    public static Bitmap cached(String source) {
        if(source==null || source.trim().isEmpty()) return null;
        try { return CACHE.get(key(source)); } catch(Exception e) { return null; }
    }

    /** Returns a decoded image (or null), on the main thread, for screens that must validate it. */
    public static void fetch(String source,Callback callback) {
        if(source==null || source.trim().isEmpty()) {
            MAIN.post(() -> callback.onLoaded(null));
            return;
        }
        POOL.execute(() -> {
            Bitmap bitmap=null;
            try {
                String key=key(source);
                bitmap=CACHE.get(key);
                if(bitmap==null) {
                    bitmap=decode(read(source));
                    if(bitmap!=null) CACHE.put(key,bitmap);
                }
            } catch(Exception | OutOfMemoryError ignored) {
                // Invalid images are reported to the caller and keep existing placeholders.
            }
            Bitmap result=bitmap;
            MAIN.post(() -> callback.onLoaded(result));
        });
    }

    private static String key(String value) throws Exception {
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(hash,Base64.NO_WRAP);
    }

    private static byte[] read(String source) throws IOException {
        if(!source.startsWith("http://") && !source.startsWith("https://")) {
            if(source.length()>((INLINE_LIMIT+2)/3)*4+64) throw new IOException("Image too large");
            String encoded=source;
            if(source.regionMatches(true,0,"data:",0,5)) {
                int comma=source.indexOf(',');
                if(comma<0) throw new IOException("Invalid image data URI");
                String header=source.substring(0,comma).toLowerCase(java.util.Locale.ROOT);
                if(!header.equals("data:image/jpeg;base64") && !header.equals("data:image/jpg;base64")
                        && !header.equals("data:image/png;base64")) throw new IOException("Unsupported image");
                encoded=source.substring(comma+1);
            }
            byte[] bytes=Base64.decode(encoded,Base64.DEFAULT);
            if(bytes.length>INLINE_LIMIT) throw new IOException("Image too large");
            return bytes;
        }
        HttpURLConnection connection=(HttpURLConnection)new URL(source).openConnection();
        try {
            connection.setConnectTimeout(10000); connection.setReadTimeout(10000);
            if(connection.getResponseCode()!=200) throw new IOException("Image unavailable");
            try(InputStream input=connection.getInputStream(); ByteArrayOutputStream output=new ByteArrayOutputStream()) {
                byte[] buffer=new byte[8192]; int count;
                while((count=input.read(buffer))!=-1) {
                    if(output.size()+count>URL_LIMIT) throw new IOException("Image too large");
                    output.write(buffer,0,count);
                }
                return output.toByteArray();
            }
        } finally { connection.disconnect(); }
    }

    private static Bitmap decode(byte[] bytes) {
        BitmapFactory.Options options=new BitmapFactory.Options(); options.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
        if(options.outWidth<1 || options.outHeight<1) return null;
        options.inSampleSize=1;
        while(options.outWidth/options.inSampleSize>600 || options.outHeight/options.inSampleSize>600)
            options.inSampleSize*=2;
        options.inJustDecodeBounds=false;
        return BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
    }
}
