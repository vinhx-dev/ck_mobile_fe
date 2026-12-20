package com.example.ecom.feature.admin.fragments;

import android.view.View;
import android.view.ViewGroup;

import com.example.ecom.core.ui.chat.ChatPanel;
import com.example.ecom.feature.admin.R;
import com.example.ecom.feature.admin.navigation.AdminRouter;

/** Admin trả lời 1 khách hàng. */
public class AdminChatFragment extends AdminFragment {

    private ChatPanel panel;

    @Override protected int layout() { return R.layout.fragment_admin_chat; }

    @Override protected void bind(View view) {
        long customerId = requireArguments().getLong(AdminRouter.ARG_CHAT_CUSTOMER_ID);
        String name = requireArguments().getString(AdminRouter.ARG_CHAT_CUSTOMER_NAME, "");
        if (!name.isEmpty()) setTitle(name);
        ChatPanel.Config cfg = new ChatPanel.Config();
        cfg.basePath = "/admin/chats/" + customerId;
        cfg.adminSide = true;
        cfg.customerId = customerId;
        cfg.onProduct = id -> AdminRouter.toAdminProductDetail(this, id);
        cfg.onOrder = id -> AdminRouter.toAdminOrderDetail(this, id);
        panel = new ChatPanel(this, cfg);
        ((ViewGroup) view.findViewById(R.id.chatHost)).addView(panel.view(), new ViewGroup.LayoutParams(-1, -1));
    }

    @Override public void onStart() {
        super.onStart();
        if (panel != null) panel.start();
    }

    @Override public void onStop() {
        if (panel != null) panel.stop();
        super.onStop();
    }
}
