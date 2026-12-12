package com.example.ecom.feature.product.tryon;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;
import com.example.ecom.feature.product.R;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** Enlarged local preview, reloaded from its granted URI after rotation. */
public final class TryOnPhotoDialog extends DialogFragment {
    public static TryOnPhotoDialog create(String uri) {
        TryOnPhotoDialog dialog = new TryOnPhotoDialog();
        Bundle args = new Bundle(); args.putString("photoUri", uri); dialog.setArguments(args);
        return dialog;
    }
    @NonNull @Override public Dialog onCreateDialog(Bundle state) {
        View content = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_try_on_photo, null);
        ImageView image = content.findViewById(R.id.tryOnLargePhoto);
        TextView status = content.findViewById(R.id.tryOnLargePhotoStatus);
        TryOnImages.person(requireContext(), android.net.Uri.parse(requireArguments().getString("photoUri")), bitmap -> {
            if (!isAdded() || getDialog() == null) return;
            image.setImageBitmap(bitmap);
            status.setText(bitmap == null ? R.string.try_on_photo_unreadable : R.string.try_on_photo_ready);
        });
        return new MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.try_on_your_photo)
                .setView(content).setPositiveButton(R.string.try_on_close, null).create();
    }
}
