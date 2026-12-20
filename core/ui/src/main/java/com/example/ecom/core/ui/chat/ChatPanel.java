package com.example.ecom.core.ui.chat;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.api.ApiClient;
import com.example.ecom.core.api.FilePart;
import com.example.ecom.core.data.ShopCatalog;
import com.example.ecom.core.data.ShopProduct;
import com.example.ecom.core.ui.R;
import com.example.ecom.core.ui.format.Formatter;
import com.example.ecom.core.ui.image.InlineImageLoader;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * Khung chat dùng chung cho khách (CSKH) và admin:
 *   [danh sách tin nhắn]
 *   [câu hỏi nhanh]        (chỉ khách, khi chưa có tin)
 *   [thẻ đính kèm sắp gửi]  (sản phẩm / đơn hàng mở từ trang khác)
 *   [ảnh][ô nhập][gửi]
 * Gửi qua REST; nhận tin mới qua ChatSocket (WebSocket).
 */
public final class ChatPanel implements ChatSocket.Listener {

    public static final class Config {
        /** "/chat" (khách) hoặc "/admin/chats/{customerId}" (admin). */
        public String basePath;
        public boolean adminSide;
        public long customerId;
        /** Thẻ đính kèm sẵn (0 = không). */
        public long productId, orderId;
        public java.util.function.LongConsumer onProduct, onOrder;
    }

    private static final String[] QUICK = {"Shop còn size không ạ?", "Bao lâu thì nhận được hàng?", "Đổi trả như thế nào?", "Tư vấn size giúp mình"};
    private static final int ORANGE = Color.rgb(255, 101, 0);

    private final Fragment host;
    private final Context c;
    private final Config cfg;
    private final ChatSocket socket;
    private final List<ChatMessage> items = new ArrayList<>();
    private final Adapter adapter = new Adapter();
    private final LinearLayout root;
    private final RecyclerView list;
    private final TextView status, empty;
    private final EditText input;
    private final HorizontalScrollView quick;
    private final LinearLayout attachment;
    private final ActivityResultLauncher<PickVisualMediaRequest> picker;
    private boolean loadingOlder, noMoreOlder, sending;
    private long pendingProduct, pendingOrder;

    /** Gọi trong onViewCreated (trước onStart) vì có đăng ký chọn ảnh. */
    public ChatPanel(Fragment host, Config cfg) {
        this.host = host;
        this.c = host.requireContext();
        this.cfg = cfg;
        this.socket = ChatSocket.get(c);
        pendingProduct = cfg.productId;
        pendingOrder = cfg.orderId;
        picker = host.registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), this::sendImage);

        root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(245, 246, 248));

        status = new TextView(c);
        status.setText("Đang kết nối máy chủ chat…");
        status.setTextSize(12);
        status.setGravity(Gravity.CENTER);
        status.setTextColor(Color.rgb(95, 99, 104));
        status.setBackgroundColor(Color.rgb(255, 243, 224));
        status.setPadding(0, dp(6), 0, dp(6));
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout listBox = new FrameLayout(c);
        list = new RecyclerView(c);
        LinearLayoutManager lm = new LinearLayoutManager(c);
        lm.setStackFromEnd(true);
        list.setLayoutManager(lm);
        list.setAdapter(adapter);
        list.setClipToPadding(false);
        list.setPadding(0, dp(8), 0, dp(8));
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                if (dy < 0 && !rv.canScrollVertically(-1)) loadOlder();
            }
        });
        listBox.addView(list, new FrameLayout.LayoutParams(-1, -1));
        empty = new TextView(c);
        empty.setText(cfg.adminSide ? "Chưa có tin nhắn" : "Xin chào! Shop có thể giúp gì cho bạn?");
        empty.setGravity(Gravity.CENTER);
        empty.setTextColor(Color.rgb(128, 134, 139));
        empty.setTextSize(14);
        empty.setPadding(dp(32), 0, dp(32), 0);
        empty.setVisibility(View.GONE);
        listBox.addView(empty, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        root.addView(listBox, new LinearLayout.LayoutParams(-1, 0, 1));

        quick = new HorizontalScrollView(c);
        quick.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(c);
        chips.setPadding(dp(12), dp(6), dp(12), dp(6));
        for (String q : QUICK) {
            TextView chip = new TextView(c);
            chip.setText(q);
            chip.setTextSize(13);
            chip.setTextColor(ORANGE);
            chip.setPadding(dp(12), dp(7), dp(12), dp(7));
            chip.setBackground(round(Color.WHITE, 16, ORANGE));
            chip.setOnClickListener(v -> sendText(q));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMarginEnd(dp(8));
            chips.addView(chip, lp);
        }
        quick.addView(chips);
        quick.setVisibility(View.GONE);
        root.addView(quick);

        attachment = new LinearLayout(c);
        attachment.setGravity(Gravity.CENTER_VERTICAL);
        attachment.setBackgroundColor(Color.WHITE);
        attachment.setPadding(dp(12), dp(8), dp(8), dp(8));
        root.addView(attachment);
        renderAttachment();

        LinearLayout bar = new LinearLayout(c);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Color.WHITE);
        bar.setPadding(dp(4), dp(6), dp(8), dp(6));
        ImageButton image = iconButton(R.drawable.ic_image, Color.rgb(95, 99, 104), "Gửi ảnh");
        image.setOnClickListener(v -> picker.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()));
        bar.addView(image, new LinearLayout.LayoutParams(dp(44), dp(44)));
        input = new EditText(c);
        input.setHint("Nhập tin nhắn…");
        input.setTextSize(15);
        input.setMaxLines(4);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setBackground(round(Color.rgb(241, 243, 244), 20, 0));
        input.setPadding(dp(14), dp(9), dp(14), dp(9));
        bar.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton send = iconButton(R.drawable.ic_send, ORANGE, "Gửi");
        send.setOnClickListener(v -> sendText(input.getText().toString()));
        bar.addView(send, new LinearLayout.LayoutParams(dp(44), dp(44)));
        root.addView(bar);
    }

    public View view() { return root; }

    /** onStart của trang. */
    public void start() {
        socket.addListener(this);
        socket.setViewing(cfg.customerId);
        socket.start();
        onConnection(socket.isConnected());
        reload();
    }

    /** onStop của trang. */
    public void stop() {
        socket.removeListener(this);
        socket.setViewing(-1);
    }

    // ---------- Dữ liệu ----------

    private void reload() {
        ApiClient.getInstance(c).get(cfg.basePath + "/messages", null, ChatMessage::list, new ApiCallback<List<ChatMessage>>() {
            @Override public void onSuccess(List<ChatMessage> data) {
                if (!host.isAdded()) return;
                items.clear();
                Collections.reverse(data);
                items.addAll(data);
                noMoreOlder = data.size() < 30;
                adapter.notifyDataSetChanged();
                scrollToEnd();
                refreshEmpty();
                markRead();
            }

            @Override public void onError(String message, int statusCode) {
                if (host.isAdded()) toast(message);
            }
        });
    }

    private void loadOlder() {
        if (loadingOlder || noMoreOlder || items.isEmpty()) return;
        loadingOlder = true;
        Map<String, String> q = new HashMap<>();
        q.put("before", String.valueOf(items.get(0).id));
        ApiClient.getInstance(c).get(cfg.basePath + "/messages", q, ChatMessage::list, new ApiCallback<List<ChatMessage>>() {
            @Override public void onSuccess(List<ChatMessage> data) {
                loadingOlder = false;
                if (!host.isAdded()) return;
                noMoreOlder = data.size() < 30;
                Collections.reverse(data);
                items.addAll(0, data);
                adapter.notifyItemRangeInserted(0, data.size());
            }

            @Override public void onError(String message, int statusCode) { loadingOlder = false; }
        });
    }

    private void markRead() {
        ApiClient.getInstance(c).post(cfg.basePath + "/read", null, null, new ApiCallback<Object>() {
            @Override public void onSuccess(Object data) { socket.refreshUnread(); }
            @Override public void onError(String message, int statusCode) {}
        });
    }

    private void add(ChatMessage m) {
        for (int i = items.size() - 1; i >= 0; i--) if (items.get(i).id == m.id) return; // REST + WebSocket trùng
        int at = items.size();
        while (at > 0 && items.get(at - 1).id > m.id) at--;
        items.add(at, m);
        adapter.notifyItemInserted(at);
        if (at > 0) adapter.notifyItemChanged(at - 1); // dòng "Đã xem" chỉ ở tin cuối
        scrollToEnd();
        refreshEmpty();
    }

    private void scrollToEnd() {
        if (!items.isEmpty()) list.scrollToPosition(items.size() - 1);
    }

    private void refreshEmpty() {
        empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        quick.setVisibility(!cfg.adminSide && items.isEmpty() ? View.VISIBLE : View.GONE);
    }

    // ---------- Gửi ----------

    private void sendText(String raw) {
        String text = raw == null ? "" : raw.trim();
        if (text.isEmpty() && pendingProduct == 0 && pendingOrder == 0) return;
        if (sending) return;
        // Thẻ đính kèm gửi trước, rồi tới chữ
        if (pendingProduct != 0) { long id = pendingProduct; pendingProduct = 0; renderAttachment(); post("PRODUCT", null, id); }
        if (pendingOrder != 0) { long id = pendingOrder; pendingOrder = 0; renderAttachment(); post("ORDER", null, id); }
        if (!text.isEmpty()) { input.setText(""); post("TEXT", text, 0); }
    }

    private void post(String type, String content, long refId) {
        JSONObject body = ApiClient.json("type", type, "content", content == null ? JSONObject.NULL : content,
                "refId", refId == 0 ? JSONObject.NULL : refId);
        ApiClient.getInstance(c).post(cfg.basePath + "/messages", body, d -> ChatMessage.from((JSONObject) d), new ApiCallback<ChatMessage>() {
            @Override public void onSuccess(ChatMessage m) { if (host.isAdded()) add(m); }

            @Override public void onError(String message, int statusCode) {
                if (!host.isAdded()) return;
                toast(message);
                if ("TEXT".equals(type) && input.getText().length() == 0) input.setText(content); // giữ lại để gửi lại
            }
        });
    }

    private void sendImage(Uri uri) {
        if (uri == null) return;
        sending = true;
        toast("Đang gửi ảnh…");
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                FilePart part = FilePart.fromUri(c, "image", uri);
                List<FilePart> files = new ArrayList<>();
                files.add(part);
                ApiClient.getInstance(c).upload(cfg.basePath + "/images", new JSONObject(), files,
                        d -> ChatMessage.from((JSONObject) d), new ApiCallback<ChatMessage>() {
                            @Override public void onSuccess(ChatMessage m) { sending = false; if (host.isAdded()) add(m); }
                            @Override public void onError(String message, int statusCode) { sending = false; if (host.isAdded()) toast(message); }
                        });
            } catch (Exception e) {
                sending = false;
                root.post(() -> toast("Không đọc được ảnh"));
            }
        });
    }

    private void renderAttachment() {
        attachment.removeAllViews();
        if (pendingProduct == 0 && pendingOrder == 0) { attachment.setVisibility(View.GONE); return; }
        attachment.setVisibility(View.VISIBLE);
        ImageView img = new ImageView(c);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setBackground(round(Color.rgb(241, 243, 244), 8, 0));
        img.setClipToOutline(true);
        String title;
        if (pendingProduct != 0) {
            ShopProduct p = ShopCatalog.get((int) pendingProduct);
            title = p != null ? p.name : "Sản phẩm #" + pendingProduct;
            InlineImageLoader.load(img, p != null ? p.imageUrl : null, R.drawable.ic_image);
        } else {
            title = "Đơn hàng #" + pendingOrder;
            img.setImageResource(R.drawable.ic_chat);
        }
        attachment.addView(img, new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextColor(Color.rgb(32, 33, 36));
        t.setTextSize(14);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(dp(10), 0, dp(8), 0);
        attachment.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        TextView sendBtn = new TextView(c);
        sendBtn.setText("Gửi");
        sendBtn.setTextColor(Color.WHITE);
        sendBtn.setTextSize(13);
        sendBtn.setPadding(dp(14), dp(6), dp(14), dp(6));
        sendBtn.setBackground(round(ORANGE, 6, 0));
        sendBtn.setOnClickListener(v -> sendText(""));
        attachment.addView(sendBtn);
        ImageButton close = iconButton(R.drawable.ic_close, Color.rgb(128, 134, 139), "Bỏ");
        close.setOnClickListener(v -> { pendingProduct = 0; pendingOrder = 0; renderAttachment(); });
        attachment.addView(close, new LinearLayout.LayoutParams(dp(36), dp(36)));
    }

    // ---------- Sự kiện WebSocket ----------

    @Override public void onMessage(ChatMessage m) {
        if (m.customerId != cfg.customerId || !host.isAdded()) return;
        add(m);
        if (m.fromAdmin != cfg.adminSide) markRead();
    }

    @Override public void onRead(long customerId, boolean byAdmin) {
        if (customerId != cfg.customerId || byAdmin == cfg.adminSide) return;
        for (ChatMessage m : items) if (m.fromAdmin == cfg.adminSide && m.readAt == null) m.readAt = "x";
        adapter.notifyDataSetChanged();
    }

    @Override public void onConnection(boolean connected) {
        status.setVisibility(connected ? View.GONE : View.VISIBLE);
    }

    // ---------- Hiển thị tin ----------

    private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override public int getItemCount() { return items.size(); }

        @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new RecyclerView.ViewHolder(row) {};
        }

        @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            LinearLayout row = (LinearLayout) holder.itemView;
            row.removeAllViews();
            ChatMessage m = items.get(position);
            boolean mine = m.fromAdmin == cfg.adminSide;
            row.setGravity(mine ? Gravity.END : Gravity.START);
            row.setPadding(dp(12), dp(3), dp(12), dp(3));

            if (position == 0 || !items.get(position - 1).day().equals(m.day())) {
                TextView day = new TextView(c);
                day.setText(m.day());
                day.setTextSize(11);
                day.setTextColor(Color.rgb(128, 134, 139));
                day.setGravity(Gravity.CENTER);
                day.setPadding(0, dp(8), 0, dp(6));
                row.addView(day, new LinearLayout.LayoutParams(-1, -2));
            }
            row.addView(bubble(m, mine), wrap());

            TextView meta = new TextView(c);
            boolean lastMine = mine && isLastMine(position);
            meta.setText(m.time() + (lastMine && m.readAt != null ? " · Đã xem" : ""));
            meta.setTextSize(10);
            meta.setTextColor(Color.rgb(154, 160, 166));
            meta.setPadding(dp(4), dp(2), dp(4), 0);
            row.addView(meta, wrap());
        }

        private boolean isLastMine(int position) {
            for (int i = position + 1; i < items.size(); i++) if (items.get(i).fromAdmin == cfg.adminSide) return false;
            return true;
        }
    }

    private View bubble(ChatMessage m, boolean mine) {
        int maxW = (int) (c.getResources().getDisplayMetrics().widthPixels * 0.72);
        switch (m.type) {
            case "IMAGE": {
                ImageView img = new ImageView(c);
                img.setAdjustViewBounds(true);
                img.setMaxWidth(dp(220));
                img.setMaxHeight(dp(280));
                img.setMinimumWidth(dp(120));
                img.setMinimumHeight(dp(120));
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                img.setBackground(round(Color.rgb(232, 234, 237), 14, 0));
                img.setClipToOutline(true);
                InlineImageLoader.load(img, m.content, R.drawable.ic_image);
                img.setLayoutParams(new LinearLayout.LayoutParams(dp(200), dp(200)));
                return img;
            }
            case "PRODUCT":
            case "ORDER": {
                boolean product = "PRODUCT".equals(m.type);
                LinearLayout card = new LinearLayout(c);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(dp(8), dp(8), dp(12), dp(8));
                card.setBackground(round(Color.WHITE, 14, Color.rgb(232, 234, 237)));
                ImageView img = new ImageView(c);
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                img.setBackground(round(Color.rgb(241, 243, 244), 8, 0));
                img.setClipToOutline(true);
                InlineImageLoader.load(img, m.refImage, R.drawable.ic_image);
                card.addView(img, new LinearLayout.LayoutParams(dp(56), dp(56)));
                LinearLayout texts = new LinearLayout(c);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setPadding(dp(10), 0, 0, 0);
                TextView label = new TextView(c);
                label.setText(product ? "Sản phẩm" : "Đơn hàng #" + m.refId);
                label.setTextSize(11);
                label.setTextColor(ORANGE);
                texts.addView(label);
                TextView title = new TextView(c);
                title.setText(m.refTitle == null ? (product ? "Sản phẩm đã bị xoá" : "Đơn hàng") : m.refTitle);
                title.setTextSize(14);
                title.setTextColor(Color.rgb(32, 33, 36));
                title.setMaxLines(2);
                title.setEllipsize(TextUtils.TruncateAt.END);
                texts.addView(title);
                TextView sub = new TextView(c);
                sub.setText(Formatter.money(m.refPrice) + (m.refStatus != null ? " · " + status(m.refStatus) : ""));
                sub.setTextSize(12);
                sub.setTextColor(Color.rgb(95, 99, 104));
                texts.addView(sub);
                card.addView(texts, new LinearLayout.LayoutParams(Math.min(maxW - dp(76), dp(200)), -2));
                java.util.function.LongConsumer open = product ? cfg.onProduct : cfg.onOrder;
                if (open != null && m.refTitle != null) card.setOnClickListener(v -> open.accept(m.refId));
                return card;
            }
            default: {
                TextView t = new TextView(c);
                t.setText(m.content);
                t.setTextSize(15);
                t.setMaxWidth(maxW);
                t.setTextIsSelectable(true);
                t.setTextColor(mine ? Color.WHITE : Color.rgb(32, 33, 36));
                t.setPadding(dp(14), dp(9), dp(14), dp(9));
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(mine ? ORANGE : Color.WHITE);
                float r = dp(18), s = dp(4);
                bg.setCornerRadii(mine ? new float[]{r, r, s, s, r, r, r, r} : new float[]{s, s, r, r, r, r, r, r});
                t.setBackground(bg);
                return t;
            }
        }
    }

    private static String status(String s) {
        switch (s) {
            case "PENDING": return "Chờ xác nhận";
            case "CONFIRMED": return "Đã xác nhận";
            case "SHIPPING": return "Đang giao";
            case "DELIVERED": return "Đã giao";
            case "CANCELLED": return "Đã huỷ";
            default: return s;
        }
    }

    // ---------- Tiện ích ----------

    private LinearLayout.LayoutParams wrap() { return new LinearLayout.LayoutParams(-2, -2); }

    private ImageButton iconButton(int icon, int tint, String desc) {
        ImageButton b = new ImageButton(c);
        b.setImageResource(icon);
        b.setColorFilter(tint);
        b.setContentDescription(desc);
        android.util.TypedValue tv = new android.util.TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        b.setBackgroundResource(tv.resourceId);
        return b;
    }

    private GradientDrawable round(int color, int radiusDp, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    private int dp(int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    private void toast(String s) { Toast.makeText(c, s, Toast.LENGTH_SHORT).show(); }
}
