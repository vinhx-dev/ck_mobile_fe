package com.example.ecom.feature.profile.review;

import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.ecom.core.api.ApiClient;
import com.example.ecom.core.navigation.AppRouter;
import com.example.ecom.core.ui.base.BaseFragment;
import com.example.ecom.core.ui.image.InlineImageLoader;
import com.example.ecom.core.ui.review.Review;
import com.example.ecom.core.ui.review.ReviewViews;
import com.example.ecom.feature.profile.R;

import java.util.List;

/** Những sản phẩm mình đã đánh giá; bấm vào để mở sản phẩm. */
public class MyReviewsFragment extends BaseFragment {

    public MyReviewsFragment() {
        super(R.layout.fragment_my_reviews);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        LinearLayout list = view.findViewById(R.id.myReviewList);
        TextView empty = view.findViewById(R.id.myReviewEmpty);
        ApiClient.getInstance(requireContext()).get("/reviews/mine", null, Review::list, apiCallback(items -> {
            empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            render(list, items);
        }));
    }

    private void render(LinearLayout list, List<Review> items) {
        Context c = requireContext();
        list.removeAllViews();
        for (Review r : items) {
            LinearLayout card = new LinearLayout(c);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundColor(Color.WHITE);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            card.setOnClickListener(v -> AppRouter.toProductDetail(this, (int) r.productId));

            LinearLayout head = new LinearLayout(c);
            head.setGravity(Gravity.CENTER_VERTICAL);
            ImageView img = new ImageView(c);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setBackgroundColor(Color.rgb(241, 243, 244));
            InlineImageLoader.load(img, r.productImage, com.example.ecom.core.ui.R.drawable.ic_image);
            head.addView(img, new LinearLayout.LayoutParams(dp(56), dp(56)));
            LinearLayout texts = new LinearLayout(c);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(12), 0, 0, 0);
            TextView name = new TextView(c);
            name.setText(r.productName);
            name.setTextSize(14);
            name.setTextColor(Color.rgb(32, 33, 36));
            name.setMaxLines(2);
            texts.addView(name);
            TextView meta = new TextView(c);
            meta.setText((r.size != null && !r.size.isEmpty() ? "Size " + r.size + " · " : "") + r.date());
            meta.setTextSize(12);
            meta.setTextColor(Color.rgb(128, 134, 139));
            texts.addView(meta);
            head.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
            card.addView(head);

            LinearLayout.LayoutParams starLp = new LinearLayout.LayoutParams(-2, -2);
            starLp.topMargin = dp(10);
            card.addView(ReviewViews.stars(c, r.rating, 16), starLp);
            if (r.comment != null && !r.comment.isEmpty()) {
                TextView comment = new TextView(c);
                comment.setText(r.comment);
                comment.setTextSize(14);
                comment.setTextColor(Color.rgb(32, 33, 36));
                comment.setPadding(0, dp(6), 0, 0);
                card.addView(comment);
            }
            TextView likes = new TextView(c);
            likes.setText(r.likeCount + " người thấy hữu ích");
            likes.setTextSize(12);
            likes.setTextColor(Color.rgb(128, 134, 139));
            likes.setPadding(0, dp(6), 0, 0);
            card.addView(likes);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(8);
            list.addView(card, lp);
        }
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
