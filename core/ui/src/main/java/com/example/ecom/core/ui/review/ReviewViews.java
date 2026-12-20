package com.example.ecom.core.ui.review;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.api.ApiClient;
import com.example.ecom.core.ui.R;
import com.example.ecom.core.ui.image.InlineImageLoader;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

/** Giao diện đánh giá dùng chung: hàng sao, hộp thoại viết đánh giá, khu đánh giá ở trang sản phẩm. */
public final class ReviewViews {

    public static final int STAR = Color.rgb(255, 176, 32);
    private static final int STAR_OFF = Color.rgb(224, 224, 224);
    private static final int TEXT = Color.rgb(32, 33, 36), MUTED = Color.rgb(117, 117, 117);
    private static final String[] LABELS = {"", "Rất tệ", "Không hài lòng", "Bình thường", "Hài lòng", "Tuyệt vời"};

    private ReviewViews() {}

    public interface OnSubmit { void submit(int rating, String comment); }

    /** Hàng sao (làm tròn tới nửa sao bỏ, hiển thị số sao nguyên gần nhất). */
    public static LinearLayout stars(Context c, double rating, int sizeDp) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int full = (int) Math.round(rating);
        for (int i = 1; i <= 5; i++) {
            ImageView s = new ImageView(c);
            s.setImageResource(R.drawable.ic_star);
            s.setColorFilter(i <= full ? STAR : STAR_OFF);
            row.addView(s, new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        }
        return row;
    }

    /** Hộp thoại đánh giá: chọn sao + nhận xét; "Để sau" để thoát, không bắt buộc đánh giá. */
    public static void showDialog(Context c, String productName, OnSubmit onSubmit) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(c, 24), dp(c, 8), dp(c, 24), 0);
        if (productName != null) {
            TextView name = text(c, productName, 14, MUTED);
            name.setMaxLines(2);
            box.addView(name);
        }
        int[] rating = {5};
        LinearLayout starRow = new LinearLayout(c);
        starRow.setGravity(Gravity.CENTER);
        starRow.setPadding(0, dp(c, 16), 0, dp(c, 4));
        TextView label = text(c, LABELS[5], 14, STAR);
        label.setGravity(Gravity.CENTER);
        ImageView[] stars = new ImageView[5];
        for (int i = 0; i < 5; i++) {
            final int value = i + 1;
            ImageView s = new ImageView(c);
            s.setImageResource(R.drawable.ic_star);
            s.setColorFilter(STAR);
            s.setPadding(dp(c, 4), 0, dp(c, 4), 0);
            s.setContentDescription(value + " sao");
            s.setOnClickListener(v -> {
                rating[0] = value;
                for (int k = 0; k < 5; k++) stars[k].setColorFilter(k < value ? STAR : STAR_OFF);
                label.setText(LABELS[value]);
            });
            stars[i] = s;
            starRow.addView(s, new LinearLayout.LayoutParams(dp(c, 44), dp(c, 36)));
        }
        box.addView(starRow);
        box.addView(label);
        EditText comment = new EditText(c);
        comment.setHint("Chia sẻ cảm nhận về sản phẩm");
        comment.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        comment.setMinLines(3);
        comment.setGravity(Gravity.TOP);
        comment.setTextSize(14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(c, 12);
        box.addView(comment, lp);
        new MaterialAlertDialogBuilder(c)
                .setTitle("Đánh giá sản phẩm")
                .setView(box)
                .setNegativeButton("Để sau", null)
                .setPositiveButton("Gửi đánh giá", (d, w) -> onSubmit.submit(rating[0], comment.getText().toString().trim()))
                .show();
    }

    /** Khu "Đánh giá sản phẩm" ở trang chi tiết: điểm chung, số sao, danh sách, nút thích. Tự tải dữ liệu. */
    public static View productSection(Fragment host, long productId) {
        Context c = host.requireContext();
        LinearLayout section = new LinearLayout(c);
        section.setOrientation(LinearLayout.VERTICAL);
        section.setPadding(0, dp(c, 20), 0, 0);
        TextView title = text(c, "Đánh giá sản phẩm", 18, TEXT);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        section.addView(title);
        TextView loading = text(c, "Đang tải đánh giá…", 13, MUTED);
        loading.setPadding(0, dp(c, 8), 0, 0);
        section.addView(loading);
        ApiClient.getInstance(c).get("/reviews/product/" + productId, null, d -> (JSONObject) d, new ApiCallback<JSONObject>() {
            @Override public void onSuccess(JSONObject data) {
                if (!host.isAdded()) return;
                section.removeView(loading);
                renderProduct(host, section, data);
            }

            @Override public void onError(String message, int status) {
                if (host.isAdded()) loading.setText("Không tải được đánh giá");
            }
        });
        return section;
    }

    private static void renderProduct(Fragment host, LinearLayout section, JSONObject data) {
        Context c = host.requireContext();
        double avg = data.optDouble("average", 0);
        long count = data.optLong("count");
        JSONArray stars = data.optJSONArray("stars");

        LinearLayout summary = new LinearLayout(c);
        summary.setGravity(Gravity.CENTER_VERTICAL);
        summary.setPadding(0, dp(c, 12), 0, dp(c, 4));
        LinearLayout left = new LinearLayout(c);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView big = text(c, count == 0 ? "0" : String.format(java.util.Locale.ROOT, "%.1f", avg), 36, TEXT);
        big.setTypeface(null, android.graphics.Typeface.BOLD);
        left.addView(big);
        left.addView(stars(c, avg, 16));
        TextView total = text(c, count + " đánh giá", 12, MUTED);
        total.setPadding(0, dp(c, 4), 0, 0);
        left.addView(total);
        summary.addView(left, new LinearLayout.LayoutParams(dp(c, 110), -2));

        LinearLayout bars = new LinearLayout(c);
        bars.setOrientation(LinearLayout.VERTICAL);
        for (int s = 5; s >= 1; s--) {
            long n = stars == null ? 0 : stars.optLong(s - 1);
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(text(c, s + "★", 12, MUTED), new LinearLayout.LayoutParams(dp(c, 26), -2));
            LinearLayout track = new LinearLayout(c);
            track.setBackground(round(c, Color.rgb(238, 238, 238), 3));
            View fill = new View(c);
            fill.setBackground(round(c, STAR, 3));
            float w = count == 0 ? 0 : (float) n / count;
            track.setWeightSum(1);
            track.addView(fill, new LinearLayout.LayoutParams(0, -1, w));
            row.addView(track, new LinearLayout.LayoutParams(0, dp(c, 6), 1));
            TextView num = text(c, String.valueOf(n), 12, MUTED);
            num.setGravity(Gravity.END);
            row.addView(num, new LinearLayout.LayoutParams(dp(c, 28), -2));
            bars.addView(row, new LinearLayout.LayoutParams(-1, dp(c, 18)));
        }
        summary.addView(bars, new LinearLayout.LayoutParams(0, -2, 1));
        section.addView(summary);


        List<Review> items = Review.list(data.optJSONArray("items"));
        if (items.isEmpty()) {
            TextView empty = text(c, "Sản phẩm chưa có đánh giá nào.", 14, MUTED);
            empty.setPadding(0, dp(c, 12), 0, 0);
            section.addView(empty);
            return;
        }
        LinearLayout list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        section.addView(list);
        int first = Math.min(3, items.size());
        for (int i = 0; i < first; i++) list.addView(reviewRow(host, items.get(i)));
        if (items.size() > first) {
            TextView more = text(c, "Xem tất cả " + items.size() + " đánh giá", 14, Color.rgb(255, 101, 0));
            more.setGravity(Gravity.CENTER);
            more.setPadding(0, dp(c, 12), 0, dp(c, 12));
            more.setOnClickListener(v -> {
                for (int i = first; i < items.size(); i++) list.addView(reviewRow(host, items.get(i)));
                section.removeView(more);
            });
            section.addView(more);
        }
    }

    private static View reviewRow(Fragment host, Review r) {
        Context c = host.requireContext();
        LinearLayout row = new LinearLayout(c);
        row.setPadding(0, dp(c, 14), 0, dp(c, 4));
        ImageView avatar = new ImageView(c);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.rgb(238, 238, 238));
        avatar.setBackground(circle);
        avatar.setClipToOutline(true);
        InlineImageLoader.load(avatar, r.userAvatar, R.drawable.ic_person);
        row.addView(avatar, new LinearLayout.LayoutParams(dp(c, 32), dp(c, 32)));

        LinearLayout body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(c, 10), 0, 0, 0);
        body.addView(text(c, r.userName + (r.mine ? " (bạn)" : ""), 13, TEXT));
        LinearLayout.LayoutParams starLp = new LinearLayout.LayoutParams(-2, -2);
        starLp.topMargin = dp(c, 2);
        body.addView(stars(c, r.rating, 12), starLp);
        TextView meta = text(c, r.date() + (r.size != null && !r.size.isEmpty() ? " | Phân loại: Size " + r.size : ""), 11, MUTED);
        meta.setPadding(0, dp(c, 2), 0, 0);
        body.addView(meta);
        if (r.comment != null && !r.comment.isEmpty()) {
            TextView comment = text(c, r.comment, 14, TEXT);
            comment.setPadding(0, dp(c, 6), 0, 0);
            body.addView(comment);
        }
        // Nút thích: không thích được đánh giá của chính mình
        LinearLayout like = new LinearLayout(c);
        like.setGravity(Gravity.CENTER_VERTICAL);
        like.setPadding(0, dp(c, 8), dp(c, 8), dp(c, 4));
        ImageView thumb = new ImageView(c);
        thumb.setImageResource(R.drawable.ic_thumb_up);
        TextView likeText = text(c, "", 12, MUTED);
        likeText.setPadding(dp(c, 6), 0, 0, 0);
        like.addView(thumb, new LinearLayout.LayoutParams(dp(c, 16), dp(c, 16)));
        like.addView(likeText);
        Runnable paint = () -> {
            int color = r.likedByMe ? Color.rgb(255, 101, 0) : MUTED;
            thumb.setColorFilter(r.mine ? STAR_OFF : color);
            likeText.setTextColor(color);
            likeText.setText(r.likeCount > 0 ? "Hữu ích (" + r.likeCount + ")" : "Hữu ích?");
        };
        paint.run();
        if (!r.mine) like.setOnClickListener(v -> {
            like.setEnabled(false);
            ApiClient.getInstance(c).post("/reviews/" + r.id + "/like", null, d -> Review.from((JSONObject) d), new ApiCallback<Review>() {
                @Override public void onSuccess(Review updated) {
                    like.setEnabled(true);
                    r.likedByMe = updated.likedByMe;
                    r.likeCount = updated.likeCount;
                    paint.run();
                }

                @Override public void onError(String message, int status) {
                    like.setEnabled(true);
                    Toast.makeText(c, message, Toast.LENGTH_SHORT).show();
                }
            });
        });
        body.addView(like, new LinearLayout.LayoutParams(-2, -2));
        row.addView(body, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    static TextView text(Context c, String s, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private static GradientDrawable round(Context c, int color, int r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, r));
        return g;
    }

    public static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
}
