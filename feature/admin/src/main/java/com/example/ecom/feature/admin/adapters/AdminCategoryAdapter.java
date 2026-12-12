package com.example.ecom.feature.admin.adapters;

import android.view.View;
import android.widget.ImageView;

import com.example.ecom.feature.admin.R;
import com.example.ecom.feature.admin.data.AdminCategory;
import com.example.ecom.feature.admin.utils.AdminImageLoader;
import com.example.ecom.feature.admin.utils.AdminUi;

import java.util.function.Consumer;

public class AdminCategoryAdapter extends AdminListAdapter<AdminCategory> {
    public AdminCategoryAdapter(Consumer<AdminCategory> click) {
        super(R.layout.item_admin_category, click);
    }

    @Override protected void bind(View v, AdminCategory c) {
        AdminUi.text(v, R.id.itemName, c.name);
        AdminImageLoader.load((ImageView) v.findViewById(R.id.itemImage), c.image, R.drawable.admin_ic_grid);
    }
}
