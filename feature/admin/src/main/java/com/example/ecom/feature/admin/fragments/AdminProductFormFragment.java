package com.example.ecom.feature.admin.fragments;

import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import com.example.ecom.feature.admin.R;
import com.example.ecom.feature.admin.AdminViewModel;
import com.example.ecom.feature.admin.utils.*;
import com.example.ecom.feature.admin.data.*;
import com.example.ecom.feature.admin.navigation.AdminRouter;
import com.google.gson.*;
import java.math.BigDecimal;
import java.util.*;

public class AdminProductFormFragment extends AdminFragment {
    private long id, categoryId;
    private boolean initialized, leaving;
    private String original = "";
    private Bundle draft;
    private AdminProduct source;
    private Uri selectedImageUri, pendingImageUri;
    private String imageData="", imageError;
    private boolean imageRemoved, encoding;
    private int imageRequest;
    private Uri tryOnUri, pendingTryOnUri;
    private String tryOnData = "", tryOnError;
    private boolean tryOnRemoved, encodingTryOn;
    private int tryOnRequest;
    private final ActivityResultLauncher<String[]> pickTryOnImage=registerForActivityResult(
        new ActivityResultContracts.OpenDocument(),uri -> {
            if(uri==null) return;
            try { requireContext().getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch(SecurityException ignored) {}
            if(root==null || !initialized) { pendingTryOnUri=uri; return; }
            encodeTryOnImage(uri);
        });
    private final ActivityResultLauncher<String[]> pickImage=registerForActivityResult(
        new ActivityResultContracts.OpenDocument(),uri -> {
            if(uri==null) return;
            try { requireContext().getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch(SecurityException ignored) { /* The current grant can still be used; restore reports any access failure. */ }
            if(root==null || !initialized) { pendingImageUri=uri; return; }
            selectedImageUri=uri; imageRemoved=false; encodeImage();
        });
    private List<AdminCategory> categories = new ArrayList<>();
    private long[] categoryOptionIds = new long[0];
    private static final int[] INPUTS = {R.id.inputNameLayout,R.id.inputPriceLayout,R.id.inputStockLayout,
        R.id.inputDescriptionLayout,R.id.inputSizesLayout,R.id.inputSoldCountLayout,
        R.id.inputGenderLayout,R.id.inputStyleLayout,R.id.inputMaterialLayout,R.id.inputTagsLayout};
    private ProductAiInfo ai = new ProductAiInfo();

    @Override public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        if(state!=null) {
            draft=state.getBundle("draft"); original=state.getString("original","");
            String pending=state.getString("pendingImageUri");
            pendingImageUri=pending==null?null:Uri.parse(pending);
            String pendingTryOn=state.getString("pendingTryOnUri");
            pendingTryOnUri=pendingTryOn==null?null:Uri.parse(pendingTryOn);
        }
    }
    @Override protected int layout() { return R.layout.fragment_admin_product_form; }
    @Override protected void bind(View view) {
        id=requireArguments().getLong(AdminRouter.ARG_ADMIN_PRODUCT_ID,0);
        setTitle(getString(id==0?R.string.admin_title_product_add:R.string.admin_title_product_edit));
        AdminUi.text(view,R.id.textFormHeading,getString(id==0?R.string.admin_title_product_add:R.string.admin_title_product_edit));
        view.findViewById(R.id.btnProductAdvanced).setOnClickListener(v -> {
            View advanced=root.findViewById(R.id.productAdvancedFields);
            advanced.setVisibility(advanced.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);
        });
        AutoCompleteTextView category=view.findViewById(R.id.inputCategory);
        category.setOnItemClickListener((a,b,index,row) -> {
            categoryId=index>=0 && index<categoryOptionIds.length?categoryOptionIds[index]:0;
            ((TextInputLayout)view.findViewById(R.id.inputCategoryLayout)).setError(
                categoryId>0?null:getString(R.string.admin_error_category_unavailable));
        });
        for(int inputId:INPUTS) {
            TextInputLayout input=view.findViewById(inputId);
            AdminUi.watch(input.getEditText(),() -> input.setError(null));
        }
        view.findViewById(R.id.btnAddImages).setOnClickListener(v -> pickImage.launch(new String[]{"image/*"}));
        view.findViewById(R.id.btnRemoveImage).setOnClickListener(v -> {
            imageRequest++; selectedImageUri=null; imageRemoved=true; encoding=false; imageError=null; imageData="";
            preview(); imageControls();
        });
        view.findViewById(R.id.btnSaveProduct).setOnClickListener(v -> save());
        view.findViewById(R.id.btnChooseTryOnImage).setOnClickListener(v -> {
            try { pickTryOnImage.launch(new String[]{"image/png","image/jpeg"}); }
            catch(android.content.ActivityNotFoundException e) { toast("Không mở được bộ chọn ảnh PNG/JPG."); }
        });
        view.findViewById(R.id.btnRemoveTryOnImage).setOnClickListener(v -> {
            tryOnRequest++; tryOnUri=null; pendingTryOnUri=null; tryOnRemoved=true;
            encodingTryOn=false; tryOnError=null; tryOnData=""; imageControls();
        });
        view.findViewById(R.id.btnCancelProduct).setOnClickListener(v -> requestLeave());
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(),new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { requestLeave(); }
        });
        // Do not accept edits until the current DTO and category IDs are available.
        root.setVisibility(View.GONE);
    }
    @Override protected void refresh() {
        setTitle(getString(id==0?R.string.admin_title_product_add:R.string.admin_title_product_edit));
        if(initialized) {
            this.<List<AdminCategory>>load(adminViewModel::categories,data -> { categories=data; dropdown(); });
            return;
        }
        this.<AdminViewModel.Catalog>load(cb -> adminViewModel.form(id,cb),data -> {
            source=data.product; categories=data.categories; categoryId=source.categoryId;
            edit(R.id.inputNameLayout).setText(source.name);
            edit(R.id.inputPriceLayout).setText(id==0?"":source.price.toPlainString());
            edit(R.id.inputStockLayout).setText(String.valueOf(source.stock));
            edit(R.id.inputDescriptionLayout).setText(source.description);
            imageData=source.image; selectedImageUri=null; imageRemoved=false; imageError=null;
            tryOnUri=null; tryOnRemoved=false; tryOnData=""; tryOnError=null;
            edit(R.id.inputSizesLayout).setText(android.text.TextUtils.join(", ",source.sizes));
            edit(R.id.inputSoldCountLayout).setText(String.valueOf(source.soldCount));
            ai=ProductAiInfo.from(source.forAI);
            edit(R.id.inputGenderLayout).setText(ai.gender);
            edit(R.id.inputStyleLayout).setText(ai.style);
            edit(R.id.inputMaterialLayout).setText(ai.material);
            edit(R.id.inputTagsLayout).setText(android.text.TextUtils.join(", ",ai.tags));
            ((TextView)root.findViewById(R.id.textAiAuto)).setText(
                !ai.autoError.isEmpty()?getString(R.string.admin_ai_auto_error,ai.autoError):
                ai.hasAuto()?getString(R.string.admin_ai_auto_value,ai.autoCategory,ai.autoSubCategory,ai.autoColor):
                getString(R.string.admin_ai_auto_pending));
            if(draft!=null) {
                categoryId=draft.getLong("categoryId",categoryId);
                for(int inputId:INPUTS) edit(inputId).setText(draft.getString(String.valueOf(inputId),""));
                String selected=draft.getString("imageUri");
                selectedImageUri=selected==null?null:Uri.parse(selected);
                imageRemoved=draft.getBoolean("imageRemoved");
                if(imageRemoved) imageData="";
                String tryOnSelected=draft.getString("tryOnUri");
                tryOnUri=tryOnSelected==null?null:Uri.parse(tryOnSelected);
                tryOnRemoved=draft.getBoolean("tryOnRemoved");
            }
            dropdown(); initialized=true; preview();
            if(draft==null) original=snapshot();
            if(pendingImageUri!=null) {
                selectedImageUri=pendingImageUri; pendingImageUri=null; imageRemoved=false;
            }
            if(selectedImageUri!=null) encodeImage(); else imageControls();
            if(pendingTryOnUri!=null) encodeTryOnImage(pendingTryOnUri);
            else if(tryOnUri!=null) encodeTryOnImage(tryOnUri);
        });
    }
    private void dropdown() {
        // Danh mục lấy từ server (GET /categories), không cố định trong app.
        List<String> labels=new ArrayList<>();
        List<Long> ids=new ArrayList<>();
        int selected=-1;
        for(AdminCategory category:categories) {
            if(category.id<=0 || category.name==null || category.name.trim().isEmpty()) continue;
            if(category.id==categoryId) selected=labels.size();
            labels.add(category.name.trim()); ids.add(category.id);
        }
        categoryOptionIds=new long[ids.size()];
        for(int i=0;i<ids.size();i++) categoryOptionIds[i]=ids.get(i);
        if(selected<0) categoryId=0;
        AutoCompleteTextView input=root.findViewById(R.id.inputCategory);
        AdminUi.dropdown(input,labels);
        input.setText(selected<0?"":labels.get(selected),false);
        ((TextInputLayout)root.findViewById(R.id.inputCategoryLayout)).setHelperText(
            labels.isEmpty()?getString(R.string.admin_error_no_categories):null);
    }
    private EditText edit(int id) { return ((TextInputLayout)root.findViewById(id)).getEditText(); }
    private String value(int id) { return edit(id).getText().toString().trim(); }
    private void error(int id,int message) {
        if(id==R.id.inputSoldCountLayout)
            root.findViewById(R.id.productAdvancedFields).setVisibility(View.VISIBLE);
        TextInputLayout input=root.findViewById(id); input.setError(getString(message)); input.requestFocus();
    }
    private void preview() {
        ImageView image=root.findViewById(R.id.productImagePreview);
        AdminImageLoader.load(image,imageData,R.drawable.admin_image_placeholder);
    }
    private void encodeImage() {
        int request=++imageRequest;
        encoding=true; imageError=null; imageControls();
        AdminImageEncoder.encode(requireContext(),selectedImageUri,(encoded,error) -> {
            if(root==null || request!=imageRequest) return;
            encoding=false; imageError=error;
            if(error==null) imageData=encoded;
            preview(); imageControls();
        });
    }
    private void imageControls() {
        if(root==null) return;
        boolean busy=adminViewModel.busy("product:"+id);
        root.findViewById(R.id.btnSaveProduct).setEnabled(!busy && !encoding && !encodingTryOn && imageError==null && tryOnError==null);
        root.findViewById(R.id.btnAddImages).setEnabled(!busy && !encoding);
        root.findViewById(R.id.btnRemoveImage).setEnabled(!busy && !encoding
            && (selectedImageUri!=null || !imageData.isEmpty()));
        TextView info=root.findViewById(R.id.textImageInfo);
        info.setText(imageError!=null?imageError:getString(encoding?R.string.admin_image_encoding:
            imageData.isEmpty()?R.string.admin_image_empty:R.string.admin_image_ready));
        boolean hasTryOn=!tryOnRemoved && (tryOnUri!=null || source!=null && source.hasTryOnImage);
        TextView tryOnInfo=root.findViewById(R.id.textTryOnImageInfo);
        tryOnInfo.setText(tryOnError!=null?tryOnError:getString(encodingTryOn?R.string.admin_try_on_image_encoding:
            tryOnRemoved?R.string.admin_try_on_image_removed:tryOnUri!=null?R.string.admin_try_on_image_selected:
            hasTryOn?R.string.admin_try_on_image_exists:R.string.admin_try_on_image_empty));
        com.google.android.material.button.MaterialButton choose=root.findViewById(R.id.btnChooseTryOnImage);
        choose.setText(hasTryOn?R.string.admin_change_try_on_image:R.string.admin_choose_try_on_image);
        choose.setEnabled(!busy && !encodingTryOn);
        View remove=root.findViewById(R.id.btnRemoveTryOnImage);
        remove.setVisibility(hasTryOn || tryOnError!=null?View.VISIBLE:View.GONE); remove.setEnabled(!busy && !encodingTryOn);
    }
    private void encodeTryOnImage(Uri uri) {
        int request=++tryOnRequest;
        pendingTryOnUri=uri; encodingTryOn=true; tryOnError=null; imageControls();
        AdminTryOnImageEncoder.encode(requireContext(),uri,(encoded,error) -> {
            if(root==null || request!=tryOnRequest) return;
            encodingTryOn=false; pendingTryOnUri=null; tryOnError=error;
            if(error==null) { tryOnUri=uri; tryOnData=encoded; tryOnRemoved=false; }
            else if(Objects.equals(tryOnUri,uri) && tryOnData.isEmpty()) tryOnUri=null;
            imageControls();
        });
    }
    private void save() {
        if(!initialized || encoding || encodingTryOn || imageError!=null || tryOnError!=null || adminViewModel.busy("product:"+id)) return;
        for(int box:INPUTS) ((TextInputLayout)root.findViewById(box)).setError(null);
        ((TextInputLayout)root.findViewById(R.id.inputCategoryLayout)).setError(null);
        String name=value(R.id.inputNameLayout);
        if(name.isEmpty()||name.length()>255) { error(R.id.inputNameLayout,R.string.admin_error_required); return; }
        if(categoryId<=0) { error(R.id.inputCategoryLayout,R.string.admin_error_category); return; }
        AdminProduct p=new AdminProduct(); p.id=id; p.name=name; p.categoryId=categoryId;
        p.description=value(R.id.inputDescriptionLayout); p.image=imageData;
        p.includeImage=id==0 || !Objects.equals(imageData,source.image);
        p.includeTryOnImage=tryOnRemoved || tryOnUri!=null && !tryOnData.isEmpty();
        p.tryOnImage=tryOnRemoved?"":tryOnData;
        try {
            p.price=new BigDecimal(value(R.id.inputPriceLayout));
            if(p.price.signum()<0 || p.price.scale()>2 || p.price.compareTo(new BigDecimal("9999999999999.99"))>0)
                throw new NumberFormatException();
        } catch(NumberFormatException e) { error(R.id.inputPriceLayout,R.string.admin_error_price_decimal); return; }
        try { p.stock=Integer.parseInt(value(R.id.inputStockLayout)); if(p.stock<0) throw new NumberFormatException(); }
        catch(NumberFormatException e) { error(R.id.inputStockLayout,R.string.admin_error_stock); return; }
        try { p.soldCount=Integer.parseInt(value(R.id.inputSoldCountLayout)); if(p.soldCount<0) throw new NumberFormatException(); }
        catch(NumberFormatException e) { error(R.id.inputSoldCountLayout,R.string.admin_error_nonnegative); return; }
        String sizes=value(R.id.inputSizesLayout);
        if(sizes.equals(android.text.TextUtils.join(", ",source.sizes))) p.sizes.addAll(source.sizes);
        else if(!sizes.isEmpty()) for(String size:sizes.split(",",-1)) {
            String trimmed=size.trim();
            if(trimmed.isEmpty()||trimmed.length()>50) { error(R.id.inputSizesLayout,R.string.admin_error_size); return; }
            p.sizes.add(trimmed);
        }
        // Chỉ cập nhật phần admin nhập (item.manual); phần AI tự điền (item.auto) giữ nguyên.
        ai.gender=value(R.id.inputGenderLayout);
        ai.style=value(R.id.inputStyleLayout);
        ai.material=value(R.id.inputMaterialLayout);
        ai.setTags(value(R.id.inputTagsLayout));
        p.forAI=ai.toForAI();
        this.<AdminProduct>action("product:"+id,cb -> adminViewModel.saveProduct(p,cb),saved -> {
            leaving=true; toast(getString(R.string.admin_saved)); AdminRouter.back(this);
        },R.id.btnSaveProduct,R.id.btnCancelProduct,R.id.btnAddImages,R.id.btnRemoveImage,
            R.id.btnChooseTryOnImage,R.id.btnRemoveTryOnImage);
    }
    private String snapshot() {
        StringBuilder result=new StringBuilder().append(categoryId);
        for(int input:INPUTS) result.append('|').append(value(input));
        result.append('|').append(imageRemoved?"removed":selectedImageUri==null?"original":selectedImageUri.toString());
        result.append('|').append(tryOnRemoved?"removed":tryOnUri==null?"original":tryOnUri.toString());
        return result.toString();
    }
    private Bundle draft() {
        Bundle state=new Bundle(); state.putLong("categoryId",categoryId);
        for(int input:INPUTS) state.putString(String.valueOf(input),value(input));
        if(selectedImageUri!=null) state.putString("imageUri",selectedImageUri.toString());
        state.putBoolean("imageRemoved",imageRemoved);
        if(tryOnUri!=null) state.putString("tryOnUri",tryOnUri.toString());
        state.putBoolean("tryOnRemoved",tryOnRemoved);
        return state;
    }
    private void requestLeave() {
        if(adminViewModel.busy("product:"+id)) { toast(getString(R.string.admin_busy)); return; }
        if(!initialized||leaving||snapshot().equals(original)) { AdminRouter.back(this); return; }
        new MaterialAlertDialogBuilder(themedContext()).setTitle(R.string.admin_unsaved_title)
            .setMessage(R.string.admin_unsaved_message).setNegativeButton(R.string.admin_close,null)
            .setPositiveButton(R.string.admin_discard,(d,which) -> { leaving=true; AdminRouter.back(this); }).show();
    }
    @Override public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state); state.putString("original",original);
        if(pendingImageUri!=null) state.putString("pendingImageUri",pendingImageUri.toString());
        if(pendingTryOnUri!=null) state.putString("pendingTryOnUri",pendingTryOnUri.toString());
        state.putBundle("draft",initialized && root!=null?draft():draft);
    }
    @Override public void onDestroyView() {
        if(initialized && root!=null) draft=draft();
        imageRequest++; encoding=false; imageData="";
        tryOnRequest++; encodingTryOn=false; tryOnData="";
        initialized=false; super.onDestroyView();
    }
}
