package com.example.ecom.feature.admin.fragments;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.ecom.core.api.ApiClient;
import com.example.ecom.core.ui.chat.ChatMessage;
import com.example.ecom.core.ui.chat.ChatSocket;
import com.example.ecom.feature.admin.R;
import com.example.ecom.feature.admin.navigation.AdminRouter;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Danh sách khách đã nhắn CSKH, cuộc mới nhất ở trên, kèm số tin chưa đọc. */
public class AdminChatsFragment extends AdminFragment implements ChatSocket.Listener {

    private static final class Conversation {
        long customerId, unread;
        String name, email;
        ChatMessage last;
    }

    private LinearLayout list;
    private TextView empty;

    @Override protected int layout() { return R.layout.fragment_admin_chats; }

    @Override protected void bind(View view) {
        list = view.findViewById(R.id.chatList);
        empty = view.findViewById(R.id.chatEmpty);
    }

    @Override protected void refresh() {
        load(cb -> ApiClient.getInstance(requireContext()).get("/admin/chats", null, AdminChatsFragment::parse, cb), this::render);
    }

    @Override public void onStart() {
        super.onStart();
        ChatSocket.get(requireContext()).addListener(this);
    }

    @Override public void onStop() {
        ChatSocket.get(requireContext()).removeListener(this);
        super.onStop();
    }

    @Override public void onMessage(ChatMessage message) { if (root != null) refreshQuiet(); }

    @Override public void onRead(long customerId, boolean byAdmin) { if (root != null && byAdmin) refreshQuiet(); }

    private void refreshQuiet() {
        ApiClient.getInstance(requireContext()).get("/admin/chats", null, AdminChatsFragment::parse,
                new com.example.ecom.core.api.ApiCallback<List<Conversation>>() {
                    @Override public void onSuccess(List<Conversation> data) { if (root != null) render(data); }
                    @Override public void onError(String message, int statusCode) {}
                });
    }

    private static List<Conversation> parse(Object data) {
        List<Conversation> out = new ArrayList<>();
        JSONArray a = (JSONArray) data;
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            Conversation c = new Conversation();
            c.customerId = o.optLong("customerId");
            c.name = o.isNull("customerName") ? "" : o.optString("customerName");
            c.email = o.isNull("customerEmail") ? "" : o.optString("customerEmail");
            c.unread = o.optLong("unread");
            JSONObject last = o.optJSONObject("lastMessage");
            if (last != null) c.last = ChatMessage.from(last);
            out.add(c);
        }
        return out;
    }

    private void render(List<Conversation> data) {
        Context c = requireContext();
        list.removeAllViews();
        empty.setVisibility(data.isEmpty() ? View.VISIBLE : View.GONE);
        for (Conversation conv : data) {
            String name = conv.name.isEmpty() ? conv.email : conv.name;
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(12), dp(14), dp(12));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.WHITE);
            bg.setCornerRadius(dp(14));
            row.setBackground(bg);
            row.setOnClickListener(v -> AdminRouter.toAdminChat(this, conv.customerId, name));

            TextView avatar = new TextView(c);
            avatar.setText(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase());
            avatar.setGravity(Gravity.CENTER);
            avatar.setTextColor(Color.WHITE);
            avatar.setTextSize(16);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(Color.rgb(255, 101, 0));
            avatar.setBackground(circle);
            row.addView(avatar, new LinearLayout.LayoutParams(dp(42), dp(42)));

            LinearLayout texts = new LinearLayout(c);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(12), 0, dp(8), 0);
            TextView title = new TextView(c);
            title.setText(name);
            title.setTextSize(15);
            title.setTextColor(Color.rgb(32, 33, 36));
            title.setTypeface(null, conv.unread > 0 ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            title.setMaxLines(1);
            title.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(title);
            TextView preview = new TextView(c);
            preview.setText(conv.last == null ? "" : (conv.last.fromAdmin ? "Bạn: " : "") + conv.last.preview());
            preview.setTextSize(13);
            preview.setTextColor(conv.unread > 0 ? Color.rgb(32, 33, 36) : Color.rgb(95, 99, 104));
            preview.setMaxLines(1);
            preview.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(preview);
            row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));

            LinearLayout side = new LinearLayout(c);
            side.setOrientation(LinearLayout.VERTICAL);
            side.setGravity(Gravity.END);
            TextView time = new TextView(c);
            time.setText(conv.last == null ? "" : conv.last.day() + " " + conv.last.time());
            time.setTextSize(11);
            time.setTextColor(Color.rgb(128, 134, 139));
            side.addView(time);
            if (conv.unread > 0) {
                TextView badge = new TextView(c);
                badge.setText(String.valueOf(conv.unread));
                badge.setTextColor(Color.WHITE);
                badge.setTextSize(11);
                badge.setGravity(Gravity.CENTER);
                badge.setBackgroundResource(R.drawable.admin_chat_badge);
                badge.setPadding(dp(6), 0, dp(6), 0);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(18));
                lp.topMargin = dp(4);
                lp.gravity = Gravity.END;
                badge.setMinWidth(dp(18));
                side.addView(badge, lp);
            }
            row.addView(side);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(8);
            list.addView(row, lp);
        }
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
