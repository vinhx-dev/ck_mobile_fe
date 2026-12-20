package com.example.ecom.feature.profile;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.navigation.AppRouter;
import com.example.ecom.core.ui.base.BaseFragment;
import com.example.ecom.core.ui.base.UiState;
import com.example.ecom.core.ui.format.Formatter;
import com.example.ecom.feature.profile.data.User;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/** Trang cá nhân người dùng (Tôi). ≈ ProfilePage.jsx */
public class ProfileFragment extends BaseFragment {

    public ProfileFragment() {
        super(R.layout.fragment_profile);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        ProfileViewModel vm = viewModel(ProfileViewModel.class);

        // Thiết lập Bottom Navigation Bar
        BottomNavigationView bottomBar = view.findViewById(com.example.ecom.core.ui.R.id.bottomBar);
        if (bottomBar != null) com.example.ecom.core.ui.layout.PageLayout.bindBottomBar(this, bottomBar, com.example.ecom.core.navigation.AppPages.PROFILE);

        // Bấm vào ô thông tin (avatar, tên, email) hoặc nút cài đặt -> trang sửa hồ sơ
        View.OnClickListener editProfile = v -> AppRouter.toProfileEdit(this);
        view.findViewById(R.id.cardUser).setOnClickListener(editProfile);
        view.findViewById(R.id.btnSettings).setOnClickListener(editProfile);
        view.findViewById(R.id.btnMyReviews).setOnClickListener(v -> AppRouter.toMyReviews(this));
        view.findViewById(R.id.btnPurchaseHistory).setOnClickListener(v -> AppRouter.toPurchaseHistory(this));
        view.findViewById(R.id.btnAddressBook).setOnClickListener(v -> AppRouter.toAddresses(this));

        TextView textName = view.findViewById(R.id.textName);
        TextView textPhone = view.findViewById(R.id.textPhone);

        TextView textTotalOrdersCount = view.findViewById(R.id.textTotalOrdersCount);
        TextView textTotalPaidAmount = view.findViewById(R.id.textTotalPaidAmount);
        TextView textActiveOrdersCount = view.findViewById(R.id.textActiveOrdersCount);

        View btnLogoutItem = view.findViewById(R.id.btnLogoutItem);
        if (btnLogoutItem != null) {
            btnLogoutItem.setOnClickListener(v -> {
                btnLogoutItem.setEnabled(false);
                // Server lỗi vẫn xoá token ở máy, nên thành công hay thất bại đều về Login.
                vm.logout(new ApiCallback<Object>() {
                    @Override public void onSuccess(Object data) { goToLogin(); }
                    @Override public void onError(String message, int status) { goToLogin(); }
                });
            });
        }

        // Render thông tin người dùng thật từ API
        observe(vm.getUser(), user -> {
            if (textName != null) textName.setText(user.name);
            if (textPhone != null) textPhone.setText(user.contact());
            com.google.android.material.imageview.ShapeableImageView avatar = view.findViewById(R.id.imgAvatar);
            if (avatar != null && !user.avatar.isEmpty()) {
                avatar.setPadding(0, 0, 0, 0);
                avatar.setImageTintList(null);
                com.example.ecom.core.ui.image.InlineImageLoader.load(avatar, user.avatar, com.example.ecom.core.ui.R.drawable.ic_person);
            }
        });

        // Render thống kê đơn hàng thật từ API
        observe(vm.getStats(), stats -> {
            if (textTotalOrdersCount != null) textTotalOrdersCount.setText(stats.totalOrdersCount + " đơn");
            if (textTotalPaidAmount != null) textTotalPaidAmount.setText(Formatter.money(stats.totalPaidAmount));
            if (textActiveOrdersCount != null) textActiveOrdersCount.setText(stats.activeOrdersCount + " đơn");
        });

        vm.load();
    }

    private void goToLogin() {
        if (!isUiActive()) return;
        toast(getString(R.string.profile_logged_out));
        AppRouter.toLogin(this);
    }
}
