package com.example.ecom.core.ui.chat;

import android.annotation.SuppressLint;
import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.api.ApiClient;
import com.example.ecom.core.api.ApiConfig;
import com.example.ecom.core.data.TokenManager;
import com.example.ecom.core.data.User;

import org.json.JSONObject;

import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/**
 * Kết nối WebSocket chat CSKH (1 kết nối cho cả app, sống cùng tiến trình app).
 *   - Server chạy: nhận tin ngay, hiện thông báo khi không mở đúng cuộc trò chuyện đó.
 *   - Mất kết nối: tự thử lại (2s, 4s, ... tối đa 30s); gửi tin vẫn đi qua REST.
 * Người dùng thường nhận tin của cuộc trò chuyện của mình; admin nhận tin của mọi khách.
 */
public final class ChatSocket {

    public interface Listener {
        void onMessage(ChatMessage message);

        default void onRead(long customerId, boolean byAdmin) {}

        default void onUnread(int count) {}

        default void onConnection(boolean connected) {}
    }

    private static final String CHANNEL = "chat";
    private static ChatSocket instance;

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<Listener> listeners = new CopyOnWriteArraySet<>();
    private final OkHttpClient client = new OkHttpClient.Builder()
            .pingInterval(25, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build();

    private WebSocket socket;
    private String socketToken;
    private boolean connected, connecting;
    private int retry;
    private int unread;
    /** customerId của cuộc trò chuyện đang mở trên màn hình (-1: không mở). */
    private long viewing = -1;
    private int notificationId = 1000;

    private ChatSocket(Context context) {
        app = context.getApplicationContext();
    }

    public static synchronized ChatSocket get(Context context) {
        if (instance == null) instance = new ChatSocket(context);
        return instance;
    }

    public boolean isAdmin() {
        User u = new TokenManager(app).getUser();
        return u != null && "ROLE_ADMIN".equals(u.role);
    }

    public long myId() {
        User u = new TokenManager(app).getUser();
        return u == null ? 0 : u.id;
    }

    public boolean isConnected() { return connected; }

    public int unread() { return unread; }

    public void addListener(Listener l) { listeners.add(l); }

    public void removeListener(Listener l) { listeners.remove(l); }

    public void setViewing(long customerId) { viewing = customerId; }

    /** Gọi khi đã đăng nhập (mở app, mở trang có bottom bar, mở admin). Gọi nhiều lần không sao. */
    public void start() {
        main.post(() -> {
            String token = new TokenManager(app).getAccessToken();
            if (token == null || token.isEmpty()) { close(); return; }
            if (socket != null && token.equals(socketToken)) return;
            if (connecting) return;
            close();
            open();
        });
    }

    /** Đăng xuất. */
    public void stop() {
        main.post(() -> { close(); unread = 0; dispatchUnread(); });
    }

    private void close() {
        main.removeCallbacks(reconnect);
        if (socket != null) socket.close(1000, null);
        socket = null;
        socketToken = null;
        setConnected(false);
    }

    private void open() {
        connecting = true;
        // Gọi REST trước: vừa lấy số tin chưa đọc, vừa để AuthInterceptor làm mới token nếu đã hết hạn.
        ApiClient.getInstance(app).get(isAdmin() ? "/admin/chats/unread" : "/chat/unread", null,
                data -> data instanceof Number ? ((Number) data).intValue() : 0, new ApiCallback<Integer>() {
                    @Override public void onSuccess(Integer count) {
                        unread = count;
                        dispatchUnread();
                        openSocket();
                    }

                    @Override public void onError(String message, int status) {
                        connecting = false;
                        if (status != 401 && status != 403) scheduleReconnect();
                    }
                });
    }

    private void openSocket() {
        connecting = false;
        String token = new TokenManager(app).getAccessToken();
        if (token == null) return;
        String url = ApiConfig.BASE_URL.replaceFirst("^http", "ws");
        if (!url.endsWith("/")) url += "/";
        socketToken = token;
        socket = client.newWebSocket(new Request.Builder().url(url + "ws/chat?token=" + token).build(), new WebSocketListener() {
            @Override public void onOpen(WebSocket ws, Response response) {
                main.post(() -> { if (ws == socket) { retry = 0; setConnected(true); } });
            }

            @Override public void onMessage(WebSocket ws, String text) {
                main.post(() -> { if (ws == socket) handle(text); });
            }

            @Override public void onClosed(WebSocket ws, int code, String reason) { lost(ws); }

            @Override public void onFailure(WebSocket ws, Throwable t, Response response) { lost(ws); }
        });
    }

    private void lost(WebSocket ws) {
        main.post(() -> {
            if (ws != socket) return;
            socket = null;
            socketToken = null;
            setConnected(false);
            scheduleReconnect();
        });
    }

    private final Runnable reconnect = this::start;

    private void scheduleReconnect() {
        main.removeCallbacks(reconnect);
        long delay = Math.min(30_000, 2000L << Math.min(retry++, 4));
        main.postDelayed(reconnect, delay);
    }

    private void setConnected(boolean value) {
        if (connected == value) return;
        connected = value;
        for (Listener l : listeners) l.onConnection(value);
    }

    private void handle(String text) {
        try {
            JSONObject root = new JSONObject(text);
            JSONObject data = root.optJSONObject("data");
            if (data == null) return;
            String event = root.optString("event");
            boolean admin = isAdmin();
            if ("message".equals(event)) {
                ChatMessage m = ChatMessage.from(data);
                boolean fromOther = m.fromAdmin != admin;
                boolean onScreen = viewing == m.customerId;
                if (fromOther && !onScreen) {
                    unread++;
                    dispatchUnread();
                    notify(m, admin);
                }
                for (Listener l : listeners) l.onMessage(m);
            } else if ("read".equals(event)) {
                long customerId = data.optLong("customerId");
                boolean byAdmin = data.optBoolean("byAdmin");
                for (Listener l : listeners) l.onRead(customerId, byAdmin);
                if (byAdmin == admin) refreshUnread();
            }
        } catch (Exception ignored) {
        }
    }

    public void refreshUnread() {
        ApiClient.getInstance(app).get(isAdmin() ? "/admin/chats/unread" : "/chat/unread", null,
                data -> data instanceof Number ? ((Number) data).intValue() : 0, new ApiCallback<Integer>() {
                    @Override public void onSuccess(Integer count) { unread = count; dispatchUnread(); }
                    @Override public void onError(String message, int status) {}
                });
    }

    private void dispatchUnread() {
        for (Listener l : listeners) l.onUnread(unread);
    }

    @SuppressLint("MissingPermission") // đã kiểm tra POST_NOTIFICATIONS ở đầu hàm
    private void notify(ChatMessage m, boolean admin) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Tin nhắn CSKH", NotificationManager.IMPORTANCE_HIGH));
        }
        Intent open = app.getPackageManager().getLaunchIntentForPackage(app.getPackageName());
        PendingIntent pi = open == null ? null : PendingIntent.getActivity(app, 0, open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        NotificationCompat.Builder b = new NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(com.example.ecom.core.ui.R.drawable.ic_chat)
                .setContentTitle(admin ? "Tin nhắn mới từ khách #" + m.customerId : "Shobi CSKH")
                .setContentText(m.preview())
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pi);
        try {
            NotificationManagerCompat.from(app).notify(admin ? (int) (2000 + m.customerId) : notificationId, b.build());
        } catch (SecurityException ignored) {
        }
    }
}
