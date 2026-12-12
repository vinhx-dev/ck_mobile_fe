package com.example.ecom.feature.product.tryon;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.example.ecom.core.navigation.AppPages;
import com.example.ecom.core.navigation.AppRouter;
import com.example.ecom.core.ui.base.BaseFragment;
import com.example.ecom.feature.product.R;

public final class VirtualTryOnFragment extends BaseFragment {
    private VirtualTryOnViewModel model;
    private final ActivityResultLauncher<String[]> pickPhoto = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null) return;
                try {
                    requireContext().getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (SecurityException ignored) { /* Some providers only offer a temporary grant. */ }
                viewModel(VirtualTryOnViewModel.class).selectPerson(uri);
            });

    public VirtualTryOnFragment() { super(R.layout.fragment_virtual_try_on); }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        model = viewModel(VirtualTryOnViewModel.class);
        String name = requireArguments().getString(AppPages.ARG_PRODUCT_NAME, "");
        ((TextView) view.findViewById(R.id.tryOnProductName)).setText(name);
        view.findViewById(R.id.tryOnBack).setOnClickListener(v -> AppRouter.back(this));
        view.findViewById(R.id.btnChoosePerson).setOnClickListener(v -> choosePhoto());
        view.findViewById(R.id.btnChangePerson).setOnClickListener(v -> choosePhoto());
        view.findViewById(R.id.btnGenerateTryOn).setOnClickListener(v -> model.generate());
        view.findViewById(R.id.btnRetryTryOn).setOnClickListener(v -> model.generate());
        view.findViewById(R.id.btnReloadGarment).setOnClickListener(v -> model.loadGarment());
        view.findViewById(R.id.tryOnPersonPreview).setOnClickListener(v -> {
            Uri selected = model.personUri();
            if (selected != null && model.person() != null
                    && getChildFragmentManager().findFragmentByTag("try_on_preview") == null) {
                TryOnPhotoDialog.create(selected.toString()).show(getChildFragmentManager(), "try_on_preview");
            }
        });
        ((ImageView) view.findViewById(R.id.tryOnGarmentPreview)).setContentDescription(getString(R.string.try_on_garment_description, name));
        model.changes.observe(getViewLifecycleOwner(), ignored -> render(view));
        model.initialize(requireArguments().getInt(AppPages.ARG_PRODUCT_ID),
                requireArguments().getString(AppPages.ARG_PRODUCT_IMAGE, ""));
    }

    private void choosePhoto() {
        if (model.loadingPerson() || model.generating()) return;
        try {
            pickPhoto.launch(new String[]{"image/jpeg", "image/png"});
        } catch (ActivityNotFoundException error) {
            toast(getString(R.string.try_on_picker_unavailable));
        }
    }

    private void render(View view) {
        ImageView garment = view.findViewById(R.id.tryOnGarmentPreview);
        if (model.garment() != null) garment.setImageBitmap(model.garment());
        else garment.setImageResource(com.example.ecom.core.ui.R.drawable.ic_placeholder_clothing);
        view.findViewById(R.id.tryOnGarmentLoading).setVisibility(model.loadingGarment() ? View.VISIBLE : View.GONE);
        TextView garmentInfo = view.findViewById(R.id.tryOnGarmentInfo);
        garmentInfo.setText(model.loadingGarment() ? getString(R.string.try_on_loading_garment)
                : model.garmentError().isEmpty() ? getString(R.string.try_on_garment_ready) : model.garmentError());
        view.findViewById(R.id.btnReloadGarment).setVisibility(model.garmentError().isEmpty() ? View.GONE : View.VISIBLE);

        boolean hasPerson = model.person() != null;
        ImageView person = view.findViewById(R.id.tryOnPersonPreview);
        person.setVisibility(hasPerson ? View.VISIBLE : View.GONE);
        person.setImageBitmap(model.person());
        view.findViewById(R.id.tryOnPersonPlaceholder).setVisibility(hasPerson ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.btnChoosePerson).setVisibility(hasPerson ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.btnChangePerson).setVisibility(hasPerson ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.btnChoosePerson).setEnabled(!model.loadingPerson() && !model.generating());
        view.findViewById(R.id.btnChangePerson).setEnabled(!model.loadingPerson() && !model.generating());
        view.findViewById(R.id.tryOnPhotoLoading).setVisibility(model.loadingPerson() ? View.VISIBLE : View.GONE);
        TextView photoInfo = view.findViewById(R.id.tryOnPhotoInfo);
        photoInfo.setText(model.loadingPerson() ? getString(R.string.try_on_loading_photo)
                : model.personError().isEmpty() ? getString(hasPerson ? R.string.try_on_photo_ready : R.string.try_on_photo_hint) : model.personError());
        photoInfo.setTextColor(model.personError().isEmpty() ? 0xFF757575 : 0xFFB3261E);
        view.findViewById(R.id.btnGenerateTryOn).setEnabled(model.canGenerate());
        ((TextView)view.findViewById(R.id.btnGenerateTryOn)).setText(model.generating()
                ? R.string.try_on_generating : R.string.try_on_generate);
        view.findViewById(R.id.tryOnGenerating).setVisibility(model.generating() ? View.VISIBLE : View.GONE);
        ImageView output = view.findViewById(R.id.tryOnResultImage);
        output.setImageBitmap(model.result());
        output.setVisibility(model.result() == null ? View.GONE : View.VISIBLE);
        TextView result = view.findViewById(R.id.tryOnResultMessage);
        result.setText(model.generating() ? getString(R.string.try_on_generating)
                : model.resultError() != null ? model.resultError()
                : getString(model.result() == null ? R.string.try_on_result_empty : R.string.try_on_result_ready));
        result.setTextColor(model.resultError() == null ? 0xFF757575 : 0xFFB3261E);
        view.findViewById(R.id.btnRetryTryOn).setVisibility(model.resultError() == null ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.btnRetryTryOn).setEnabled(model.canGenerate());
    }
}
