package com.example.ecom.feature.profile.edit;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.ecom.core.api.FilePart;
import com.example.ecom.core.navigation.AppRouter;
import com.example.ecom.core.ui.base.BaseFragment;
import com.example.ecom.core.ui.image.InlineImageLoader;
import com.example.ecom.feature.profile.R;
import com.example.ecom.feature.profile.data.ProfileApi;
import com.example.ecom.feature.profile.data.User;
import com.google.android.material.imageview.ShapeableImageView;

import java.util.concurrent.Executors;

/** Sửa hồ sơ: ảnh đại diện + họ tên. Email chỉ hiển thị, không sửa được. */
public class ProfileEditFragment extends BaseFragment {

    private ProfileApi api;
    private ShapeableImageView avatar;
    private ActivityResultLauncher<PickVisualMediaRequest> picker;

    public ProfileEditFragment() {
        super(R.layout.fragment_profile_edit);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        picker = registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), this::uploadAvatar);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        api = new ProfileApi(requireContext());
        avatar = view.findViewById(R.id.imgEditAvatar);
        EditText name = view.findViewById(R.id.inputEditName);
        EditText email = view.findViewById(R.id.inputEditEmail);
        View save = view.findViewById(R.id.btnSaveProfile);

        view.findViewById(R.id.btnChangeAvatar).setOnClickListener(v -> picker.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()));

        api.getMe(apiCallback(u -> {
            if (savedInstanceState == null || name.length() == 0) name.setText(u.name);
            email.setText(u.email);
            showAvatar(u);
        }));

        save.setOnClickListener(v -> {
            String fullName = name.getText().toString().trim();
            if (fullName.isEmpty()) { name.setError("Họ tên không được để trống"); return; }
            save.setEnabled(false);
            showLoading(true);
            // Chỉ gửi họ tên: phone/address = null -> server giữ nguyên
            api.updateProfile(fullName, null, null, new com.example.ecom.core.api.ApiCallback<User>() {
                @Override public void onSuccess(User u) {
                    showLoading(false);
                    if (!isUiActive()) return;
                    toast("Đã lưu thông tin");
                    AppRouter.back(ProfileEditFragment.this);
                }

                @Override public void onError(String message, int status) {
                    showLoading(false);
                    if (!isUiActive()) return;
                    save.setEnabled(true);
                    toast(message);
                }
            });
        });
    }

    private void showAvatar(User u) {
        if (avatar == null || u.avatar.isEmpty()) return;
        avatar.setContentPadding(0, 0, 0, 0);
        avatar.setImageTintList(null);
        InlineImageLoader.load(avatar, u.avatar, com.example.ecom.core.ui.R.drawable.ic_person);
    }

    private void uploadAvatar(Uri uri) {
        if (uri == null || !isUiActive()) return;
        android.content.Context app = requireContext().getApplicationContext();
        // Tạo callback trên main thread (tự bật/tắt loading), đọc file ở luồng nền
        com.example.ecom.core.api.ApiCallback<User> cb = apiCallback(u -> { toast("Đã cập nhật ảnh đại diện"); showAvatar(u); });
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                api.uploadAvatar(FilePart.fromUri(app, "avatar", uri), cb);
            } catch (Exception e) {
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> cb.onError("Không đọc được ảnh", -1));
            }
        });
    }
}
