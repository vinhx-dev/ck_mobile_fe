package com.example.ecom.feature.profile.history;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ecom.core.ui.format.Formatter;
import com.example.ecom.core.ui.image.InlineImageLoader;
import com.example.ecom.feature.profile.R;
import com.example.ecom.feature.profile.data.PurchaseHistoryItem;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

class PurchaseHistoryAdapter extends RecyclerView.Adapter<PurchaseHistoryAdapter.Holder> {

    private final List<PurchaseHistoryItem> items = new ArrayList<>();
    private final Consumer<PurchaseHistoryItem> onOpen;
    private final Consumer<PurchaseHistoryItem> onDelete;

    PurchaseHistoryAdapter(Consumer<PurchaseHistoryItem> onOpen, Consumer<PurchaseHistoryItem> onDelete) {
        this.onOpen = onOpen;
        this.onDelete = onDelete;
    }

    void submit(List<PurchaseHistoryItem> data) {
        items.clear();
        items.addAll(data);
        notifyDataSetChanged();
    }

    @NonNull @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_purchase_history, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        PurchaseHistoryItem item = items.get(position);
        h.name.setText(item.name);
        String size = item.size.isEmpty() ? "-" : item.size;
        h.detail.setText(h.itemView.getContext().getString(R.string.purchase_history_detail, size, item.quantity, item.orderId));
        h.price.setText(Formatter.money(item.totalPrice));
        h.date.setText(item.purchasedAt > 0 ? Formatter.dateTime(item.purchasedAt) : "");
        InlineImageLoader.load(h.image, item.image, android.R.color.transparent);
        h.itemView.setOnClickListener(v -> onOpen.accept(item));
        h.delete.setOnClickListener(v -> onDelete.accept(item));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final ImageView image;
        final TextView name, detail, price, date;
        final View delete;

        Holder(View v) {
            super(v);
            image = v.findViewById(R.id.imageProduct);
            name = v.findViewById(R.id.textName);
            detail = v.findViewById(R.id.textDetail);
            price = v.findViewById(R.id.textPrice);
            date = v.findViewById(R.id.textDate);
            delete = v.findViewById(R.id.btnDelete);
        }
    }
}
