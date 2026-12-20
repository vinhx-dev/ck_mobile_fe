package com.example.ecom.feature.profile.chat;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.ecom.core.navigation.AppPages;
import com.example.ecom.core.navigation.AppRouter;
import com.example.ecom.core.ui.base.BaseFragment;
import com.example.ecom.core.ui.chat.ChatPanel;
import com.example.ecom.core.ui.chat.ChatSocket;
import com.example.ecom.feature.profile.R;

/** Chat CSKH của khách hàng với shop. */
public class ChatFragment extends BaseFragment {

    private ChatPanel panel;

    public ChatFragment() {
        super(R.layout.fragment_chat);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        ChatPanel.Config cfg = new ChatPanel.Config();
        cfg.basePath = "/chat";
        cfg.adminSide = false;
        cfg.customerId = ChatSocket.get(requireContext()).myId();
        Bundle args = getArguments();
        // Chỉ đính kèm lần đầu mở trang, quay lại trang không đính kèm lại
        if (args != null && savedInstanceState == null && !args.getBoolean("attachedOnce")) {
            cfg.productId = parse(args.getString(AppPages.ARG_PRODUCT_ID));
            cfg.orderId = parse(args.getString(AppPages.ARG_ORDER_ID));
            args.putBoolean("attachedOnce", true);
        }
        cfg.onProduct = id -> AppRouter.toProductDetail(this, (int) id);
        cfg.onOrder = id -> AppRouter.toOrderDetail(this, (int) id);
        panel = new ChatPanel(this, cfg);
        ((ViewGroup) view.findViewById(R.id.chatHost)).addView(panel.view(), new ViewGroup.LayoutParams(-1, -1));
    }

    @Override
    public void onStart() {
        super.onStart();
        if (panel != null) panel.start();
    }

    @Override
    public void onStop() {
        if (panel != null) panel.stop();
        super.onStop();
    }

    private static long parse(String s) {
        try { return s == null || s.isEmpty() ? 0 : Long.parseLong(s); } catch (NumberFormatException e) { return 0; }
    }
}
