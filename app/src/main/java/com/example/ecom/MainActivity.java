package com.example.ecom;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.example.ecom.core.api.auth.AuthNetwork;
import com.example.ecom.core.data.TokenManager;
import com.example.ecom.core.navigation.AppRouter;

/**
 * ===== TRANG DUY NHẤT CỦA APP: CHỈ HIỂN THỊ NAVIGATION (≈ <RouterProvider> trong React) =====
 *
 *  - Chứa NavHost: nơi trang hiện tại được hiển thị
 *  - Nạp danh sách trang đã khai báo ở core/navigation/AppPages.java
 *  - Hết phiên đăng nhập (refresh token cũng hết hạn) ở bất kỳ API nào -> về trang đăng nhập
 *
 * Không khai báo trang, không chứa header / bottom bar ở đây.
 */
public class MainActivity extends AppCompatActivity {
    private NavController nav;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        applyWindowInsets();

        NavHostFragment navHost = (NavHostFragment) getSupportFragmentManager().findFragmentById(R.id.navHostFragment);
        nav = navHost.getNavController();

        Context app = getApplicationContext();
        AppRouter.install(nav, () -> new TokenManager(app).isLoggedIn());
        requestLocalNetworkPermission();
        // Thông báo tin nhắn CSKH (Android 13+ phải xin quyền)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1002);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        AuthNetwork.get(this).setSessionExpiredListener(() -> AppRouter.toLogin(nav));
    }

    @Override
    protected void onPause() {
        AuthNetwork.get(this).setSessionExpiredListener(null);
        super.onPause();
    }

    /** Android 17+ chặn app gọi tới mạng nội bộ (10.0.2.2, 192.168.x.x...) nếu chưa có quyền này. */
    private void requestLocalNetworkPermission() {
        String perm = "android.permission.ACCESS_LOCAL_NETWORK";
        if (Build.VERSION.SDK_INT >= 37 && checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{perm}, 1001);
        }
    }

    /** targetSdk 35+ bắt buộc edge-to-edge: chừa chỗ cho status bar / navigation bar / bàn phím. */
    private void applyWindowInsets() {
        View root = findViewById(R.id.navHostFragment);
        new WindowInsetsControllerCompat(getWindow(), root).setAppearanceLightStatusBars(true);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
            return WindowInsetsCompat.CONSUMED;
        });
    }

    /** Chạm ra ngoài ô đang nhập (vd. giữa màn hình) thì ẩn bàn phím và bỏ focus. */
    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        if (ev.getAction() == android.view.MotionEvent.ACTION_DOWN) {
            android.view.View focused = getCurrentFocus();
            if (focused instanceof android.widget.EditText) {
                android.graphics.Rect r = new android.graphics.Rect();
                focused.getGlobalVisibleRect(r);
                if (!r.contains((int) ev.getRawX(), (int) ev.getRawY())) {
                    android.view.inputmethod.InputMethodManager imm =
                            (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                    if (imm != null) imm.hideSoftInputFromWindow(focused.getWindowToken(), 0);
                    focused.clearFocus();
                }
            }
        }
        return super.dispatchTouchEvent(ev);
    }
}
