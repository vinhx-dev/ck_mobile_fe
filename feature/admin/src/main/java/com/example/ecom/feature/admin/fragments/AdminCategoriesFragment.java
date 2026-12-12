package com.example.ecom.feature.admin.fragments;

import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ecom.feature.admin.R;
import com.example.ecom.feature.admin.adapters.AdminCategoryAdapter;
import com.example.ecom.feature.admin.data.AdminCategory;
import com.example.ecom.feature.admin.utils.AdminImageEncoder;
import com.example.ecom.feature.admin.utils.AdminImageLoader;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;

/** Quản lý danh mục: xem danh sách, thêm, sửa tên / ảnh, xoá. */
public class AdminCategoriesFragment extends AdminFragment {

    private AdminCategoryAdapter adapter;
    private CategoryEditor editor; // hộp thoại đang mở (null nếu không mở)

    private final ActivityResultLauncher<String[]> pickImage = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null && editor != null) editor.encodeImage(uri);
            });

    @Override protected int layout() { return R.layout.fragment_admin_categories; }

    @Override protected void bind(View view) {
        adapter = new AdminCategoryAdapter(this::openEditor);
        RecyclerView list = view.findViewById(R.id.adminList);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        view.findViewById(R.id.btnAddCategory).setOnClickListener(v -> openEditor(new AdminCategory()));
    }

    @Override protected void refresh() {
        this.<List<AdminCategory>>load(adminViewModel::categories, categories -> {
            adapter.submit(categories);
            root.findViewById(R.id.emptyState).setVisibility(categories.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    @Override public void onDestroyView() {
        if (editor != null) editor.dialog.dismiss();
        editor = null;
        super.onDestroyView();
    }

    private void openEditor(AdminCategory category) {
        if (editor == null) editor = new CategoryEditor(category);
    }

    /** Hộp thoại thêm / sửa 1 danh mục. Ảnh mới được nén thành data URL trước khi gửi. */
    private final class CategoryEditor {
        final AdminCategory category;
        final AlertDialog dialog;
        final TextInputLayout name;
        final ImageView preview;
        final View removeImage;
        String newImage;         // ảnh vừa chọn (data URL), null = chưa đổi
        boolean imageRemoved;    // bấm "Xoá ảnh"
        boolean encoding;

        CategoryEditor(AdminCategory category) {
            this.category = category;
            View form = LayoutInflater.from(themedContext()).inflate(R.layout.dialog_admin_category, null);
            name = form.findViewById(R.id.inputCategoryNameLayout);
            preview = form.findViewById(R.id.categoryImagePreview);
            removeImage = form.findViewById(R.id.btnRemoveCategoryImage);
            name.getEditText().setText(category.name);
            form.findViewById(R.id.btnChooseCategoryImage).setOnClickListener(v -> pickImage.launch(new String[]{"image/*"}));
            removeImage.setOnClickListener(v -> { newImage = null; imageRemoved = true; showImage(); });
            showImage();

            boolean isNew = category.id == 0;
            MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(themedContext())
                    .setTitle(isNew ? R.string.admin_category_add : R.string.admin_category_edit)
                    .setView(form)
                    .setNegativeButton(R.string.admin_cancel, null)
                    .setPositiveButton(R.string.admin_category_save, null) // gắn sau để không tự đóng khi dữ liệu sai
                    .setOnDismissListener(d -> editor = null);
            if (!isNew) builder.setNeutralButton(R.string.admin_category_delete, null);
            dialog = builder.show();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> save());
            if (!isNew) dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> confirmDelete());
        }

        void encodeImage(Uri uri) {
            encoding = true;
            AdminImageEncoder.encode(requireContext(), uri, (image, error) -> {
                encoding = false;
                if (editor != this) return; // hộp thoại đã đóng
                if (error != null) { toast(error); return; }
                newImage = image;
                imageRemoved = false;
                showImage();
            });
        }

        void showImage() {
            String image = newImage != null ? newImage : imageRemoved ? "" : category.image;
            AdminImageLoader.load(preview, image, R.drawable.admin_ic_photo);
            removeImage.setVisibility(image.isEmpty() ? View.GONE : View.VISIBLE);
        }

        void save() {
            String value = name.getEditText().getText().toString().trim();
            name.setError(value.isEmpty() ? getString(R.string.admin_error_required)
                    : value.length() > 100 ? getString(R.string.admin_category_name_too_long) : null);
            if (name.getError() != null || encoding) return;
            boolean remove = imageRemoved && !category.image.isEmpty();
            AdminCategoriesFragment.this.<AdminCategory>action("category-" + category.id,
                    cb -> adminViewModel.saveCategory(category.id, value, newImage, remove, cb),
                    saved -> done(R.string.admin_category_saved));
        }

        void confirmDelete() {
            new MaterialAlertDialogBuilder(themedContext())
                    .setMessage(getString(R.string.admin_category_delete_confirm, category.name))
                    .setNegativeButton(R.string.admin_cancel, null)
                    .setPositiveButton(R.string.admin_category_delete, (d, w) ->
                            AdminCategoriesFragment.this.<Void>action("category-" + category.id,
                                    cb -> adminViewModel.deleteCategory(category.id, cb),
                                    deleted -> done(R.string.admin_category_deleted)))
                    .show();
        }

        void done(int message) {
            dialog.dismiss();
            toast(getString(message));
            refresh();
        }
    }
}
