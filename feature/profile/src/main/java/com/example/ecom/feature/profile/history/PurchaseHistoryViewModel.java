package com.example.ecom.feature.profile.history;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.ui.base.BaseViewModel;
import com.example.ecom.core.ui.base.UiState;
import com.example.ecom.feature.profile.data.PurchaseHistoryApi;
import com.example.ecom.feature.profile.data.PurchaseHistoryItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** ≈ usePurchaseHistory(): danh sách + xoá 1 dòng + xoá hết. */
public class PurchaseHistoryViewModel extends BaseViewModel {

    private final PurchaseHistoryApi api;
    private final MutableLiveData<UiState<List<PurchaseHistoryItem>>> items = new MutableLiveData<>();

    public PurchaseHistoryViewModel(@NonNull Application app) {
        super(app);
        api = new PurchaseHistoryApi(app);
    }

    public LiveData<UiState<List<PurchaseHistoryItem>>> getItems() {
        return items;
    }

    public void load() {
        fetch(items, api::getAll);
    }

    public void delete(PurchaseHistoryItem item, ApiCallback<Void> cb) {
        api.delete(item.id, afterSuccess(cb, () -> {
            List<PurchaseHistoryItem> remaining = new ArrayList<>(current());
            remaining.remove(item);
            items.setValue(UiState.success(remaining));
        }));
    }

    public void clear(ApiCallback<Void> cb) {
        api.clear(afterSuccess(cb, () -> items.setValue(UiState.success(Collections.emptyList()))));
    }

    private List<PurchaseHistoryItem> current() {
        UiState<List<PurchaseHistoryItem>> state = items.getValue();
        return state != null && state.data != null ? state.data : Collections.emptyList();
    }

    /** Server xoá xong thì cập nhật danh sách tại chỗ, không cần tải lại. */
    private static ApiCallback<Void> afterSuccess(ApiCallback<Void> cb, Runnable update) {
        return new ApiCallback<Void>() {
            @Override public void onSuccess(Void data) { update.run(); cb.onSuccess(null); }
            @Override public void onError(String message, int status) { cb.onError(message, status); }
        };
    }
}
