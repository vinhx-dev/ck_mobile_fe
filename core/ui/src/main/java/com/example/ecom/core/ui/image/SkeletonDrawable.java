package com.example.ecom.core.ui.image;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.view.animation.LinearInterpolator;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** Khối xám có dải sáng chạy ngang (shimmer) dùng làm skeleton khi đang tải ảnh / card. */
public final class SkeletonDrawable extends Drawable implements Animatable {
    private static final int BASE = 0xFFE9EBEE, HIGHLIGHT = 0xFFF5F6F8;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private final ValueAnimator animator = ValueAnimator.ofFloat(-1f, 2f);
    private final float radius;
    private LinearGradient shader;

    public SkeletonDrawable() { this(0); }

    public SkeletonDrawable(float cornerRadiusPx) {
        radius = cornerRadiusPx;
        animator.setDuration(1200);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> { if (getCallback() == null) stop(); else invalidateSelf(); });
    }

    @Override protected void onBoundsChange(@NonNull Rect b) {
        float w = Math.max(1, b.width());
        shader = new LinearGradient(0, 0, w, 0, new int[]{BASE, HIGHLIGHT, BASE},
                new float[]{0.3f, 0.5f, 0.7f}, Shader.TileMode.CLAMP);
        paint.setShader(shader);
    }

    @Override public void draw(@NonNull Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        if (shader != null) {
            matrix.setTranslate(b.left + b.width() * ((Float) animator.getAnimatedValue() - 0.5f), 0);
            shader.setLocalMatrix(matrix);
        }
        if (!animator.isStarted()) start();
        canvas.drawRoundRect(new RectF(b), radius, radius, paint);
    }

    @Override public boolean setVisible(boolean visible, boolean restart) {
        boolean changed = super.setVisible(visible, restart);
        if (visible) start(); else stop();
        return changed;
    }

    @Override public void start() { if (!animator.isStarted()) animator.start(); }
    @Override public void stop() { animator.cancel(); }
    @Override public boolean isRunning() { return animator.isRunning(); }
    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(@Nullable ColorFilter cf) { paint.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
