package com.example.ecom.feature.profile.history;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ecom.core.navigation.AppRouter;
import com.example.ecom.core.ui.base.BaseFragment;
import com.example.ecom.feature.profile.R;
import com.example.ecom.feature.profile.data.PurchaseHistoryItem;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** Trang "Lịch sử mua hàng": xem sản phẩm đã mua, bấm để mở lại sản phẩm, xoá 1 dòng hoặc xoá hết. */
public class PurchaseHistoryFragment extends BaseFragment {

    private PurchaseHistoryViewModel vm;

    public PurchaseHistoryFragment() {
        super(R.layout.fragment_purchase_history);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        vm = viewModel(PurchaseHistoryViewModel.class);

        PurchaseHistoryAdapter adapter = new PurchaseHistoryAdapter(
                item -> AppRouter.toProductDetail(this, (int) item.productId),
                this::confirmDelete);
        RecyclerView list = view.findViewById(R.id.recyclerHistory);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);

        View empty = view.findViewById(R.id.textEmpty);
        View clear = view.findViewById(R.id.btnClearHistory);
        view.findViewById(R.id.headerBack).setOnClickListener(v -> AppRouter.back(this));
        clear.setOnClickListener(v -> confirmClear());

        observe(vm.getItems(), items -> {
            adapter.submit(items);
            empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            clear.setVisibility(items.isEmpty() ? View.INVISIBLE : View.VISIBLE);
        });

        if (savedInstanceState == null || vm.getItems().getValue() == null) vm.load();
    }

    private void confirmDelete(PurchaseHistoryItem item) {
        confirm(getString(R.string.purchase_history_delete_confirm, item.name), () ->
                vm.delete(item, apiCallback(done -> toast(getString(R.string.purchase_history_deleted)))));
    }

    private void confirmClear() {
        confirm(getString(R.string.purchase_history_clear_confirm), () ->
                vm.clear(apiCallback(done -> toast(getString(R.string.purchase_history_cleared)))));
    }

    private void confirm(String message, Runnable onConfirm) {
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(message)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_delete, (d, w) -> onConfirm.run())
                .show();
    }
}
