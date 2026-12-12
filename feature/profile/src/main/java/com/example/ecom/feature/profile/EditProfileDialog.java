package com.example.ecom.feature.profile;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;

import androidx.appcompat.app.AlertDialog;

import com.example.ecom.feature.profile.data.User;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.util.regex.Pattern;

/** Hộp thoại sửa họ tên / số điện thoại / địa chỉ. Kiểm tra dữ liệu giống backend trước khi gửi. */
final class EditProfileDialog {

    interface OnSave {
        void save(String fullName, String phone, String address);
    }

    private static final Pattern PHONE = Pattern.compile("^$|^0\\d{9}$");

    private EditProfileDialog() {}

    static void show(Context context, User current, OnSave onSave) {
        View form = LayoutInflater.from(context).inflate(R.layout.dialog_edit_profile, null);
        TextInputLayout name = form.findViewById(R.id.inputNameLayout);
        TextInputLayout phone = form.findViewById(R.id.inputPhoneLayout);
        TextInputLayout address = form.findViewById(R.id.inputAddressLayout);
        name.getEditText().setText(current.name);
        phone.getEditText().setText(current.phone);
        address.getEditText().setText(current.address);

        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.profile_edit_title)
                .setView(form)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, null) // gắn listener sau để không tự đóng khi dữ liệu sai
                .show();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = text(name), p = text(phone), a = text(address);
            name.setError(n.isEmpty() || n.length() > 100 ? context.getString(R.string.profile_error_name) : null);
            phone.setError(PHONE.matcher(p).matches() ? null : context.getString(R.string.profile_error_phone));
            if (name.getError() != null || phone.getError() != null) return;
            onSave.save(n, p, a);
            dialog.dismiss();
        });
    }

    private static String text(TextInputLayout input) {
        return input.getEditText().getText().toString().trim();
    }
}
