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
    // Ảnh sản phẩm: ảnh đã có trên server (link) + ảnh mới chọn (Uri, mã hoá thành data URL khi gửi).
    // Thứ tự hiển thị = thứ tự lưu: ảnh đầu là ảnh đại diện.
    private static final int MAX_IMAGES=6;
    private final List<String> keptUrls=new ArrayList<>();
    private final List<Uri> pickedUris=new ArrayList<>(), pendingUris=new ArrayList<>();
    private final Map<Uri,String> encodedImages=new HashMap<>();
    private final Set<Uri> encodingUris=new HashSet<>();
    // Ảnh gắn cờ "dùng cho AI" (tìm kiếm bằng ảnh + thử đồ): link (String) hoặc ảnh mới (Uri); null = ảnh đại diện.
    private Object aiMark;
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
    private final ActivityResultLauncher<String[]> pickImages=registerForActivityResult(
        new ActivityResultContracts.OpenMultipleDocuments(),uris -> {
            if(uris==null || uris.isEmpty()) return;
            for(Uri uri:uris) {
                try { requireContext().getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION); }
                catch(SecurityException ignored) { /* Quyền tạm thời vẫn dùng được; lỗi đọc sẽ báo khi mã hoá. */ }
            }
            if(root==null || !initialized) { pendingUris.addAll(uris); return; }
            addImages(uris);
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
            ArrayList<String> pending=state.getStringArrayList("pendingImageUris");
            if(pending!=null) for(String u:pending) pendingUris.add(Uri.parse(u));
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
        view.findViewById(R.id.btnAddImages).setOnClickListener(v -> {
            if(imageCount()>=MAX_IMAGES) { toast(getString(R.string.admin_max_images)); return; }
            pickImages.launch(new String[]{"image/*"});
        });
        view.findViewById(R.id.btnRemoveImage).setOnClickListener(v -> {
            imageRequest++; keptUrls.clear(); pickedUris.clear(); encodedImages.clear(); encodingUris.clear(); aiMark=null;
            renderImages(); imageControls();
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
            keptUrls.clear(); keptUrls.addAll(serverImages()); pickedUris.clear(); encodedImages.clear(); encodingUris.clear();
            aiMark=keptUrls.contains(source.aiImage)?source.aiImage:null;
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
                ArrayList<String> kept=draft.getStringArrayList("keptUrls");
                if(kept!=null) { keptUrls.clear(); keptUrls.addAll(kept); }
                ArrayList<String> picked=draft.getStringArrayList("imageUris");
                if(picked!=null) for(String u:picked) pickedUris.add(Uri.parse(u));
                aiMark=decodeMark(draft.getString("aiMark"));
                String tryOnSelected=draft.getString("tryOnUri");
                tryOnUri=tryOnSelected==null?null:Uri.parse(tryOnSelected);
                tryOnRemoved=draft.getBoolean("tryOnRemoved");
            }
            dropdown(); initialized=true;
            if(draft==null) original=snapshot();
            List<Uri> pending=new ArrayList<>(pendingUris); pendingUris.clear();
            addImages(pending);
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
    private List<String> serverImages() {
        if(!source.images.isEmpty()) return source.images;
        return source.image.isEmpty()?Collections.emptyList():Collections.singletonList(source.image);
    }
    /** Nút tròn nhỏ ở góc ảnh (✓ chọn ảnh AI, ✕ xoá). */
    private TextView cornerButton(String symbol,int color,String description) {
        TextView b=new TextView(themedContext());
        b.setText(symbol); b.setTextColor(0xFFFFFFFF); b.setTextSize(13);
        b.setTypeface(null,android.graphics.Typeface.BOLD); b.setGravity(android.view.Gravity.CENTER);
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL); bg.setColor(color);
        bg.setStroke(AdminUi.dp(requireContext(),1),0xFFFFFFFF);
        b.setBackground(bg); b.setContentDescription(description);
        return b;
    }
    private static String encodeMark(Object mark) {
        return mark==null?null:(mark instanceof Uri?"uri:":"url:")+mark;
    }
    private static Object decodeMark(String value) {
        if(value==null) return null;
        return value.startsWith("uri:")?Uri.parse(value.substring(4)):value.substring(4);
    }
    private int imageCount() { return keptUrls.size()+pickedUris.size(); }
    /** Thêm ảnh mới vào cuối danh sách (tối đa MAX_IMAGES), rồi mã hoá các ảnh chưa mã hoá. */
    private void addImages(List<Uri> uris) {
        boolean overflow=false;
        for(Uri uri:uris) {
            if(pickedUris.contains(uri)) continue;
            if(imageCount()>=MAX_IMAGES) { overflow=true; break; }
            pickedUris.add(uri);
        }
        if(overflow) toast(getString(R.string.admin_max_images));
        for(Uri uri:new ArrayList<>(pickedUris)) {
            if(encodedImages.containsKey(uri) || encodingUris.contains(uri)) continue;
            int request=imageRequest; encodingUris.add(uri);
            AdminImageEncoder.encode(requireContext(),uri,(encoded,error) -> {
                if(root==null || request!=imageRequest) return;
                encodingUris.remove(uri);
                if(error==null) encodedImages.put(uri,encoded);
                else { pickedUris.remove(uri); if(uri.equals(aiMark)) aiMark=null; toast(error); } // ảnh lỗi: bỏ khỏi danh sách, không chặn lưu
                renderImages(); imageControls();
            });
        }
        renderImages(); imageControls();
    }
    /** Hàng ảnh nhỏ cuộn ngang; chạm một ảnh để bỏ nó. */
    private void renderImages() {
        if(root==null) return;
        LinearLayout strip=root.findViewById(R.id.productImageStrip); strip.removeAllViews();
        int size=AdminUi.dp(requireContext(),104), gap=AdminUi.dp(requireContext(),8);
        List<Object> all=new ArrayList<>(keptUrls); all.addAll(pickedUris);
        if(all.isEmpty()) {
            ImageView empty=new ImageView(themedContext());
            empty.setBackgroundResource(R.drawable.admin_image_background);
            empty.setImageResource(R.drawable.admin_image_placeholder);
            empty.setPadding(gap*3,gap*3,gap*3,gap*3);
            strip.addView(empty,new LinearLayout.LayoutParams(size,size));
            return;
        }
        for(int i=0;i<all.size();i++) {
            Object item=all.get(i);
            boolean isAi=item.equals(aiMark) || aiMark==null && i==0;
            FrameLayout cell=new FrameLayout(themedContext());
            ImageView image=new ImageView(themedContext());
            image.setBackgroundResource(R.drawable.admin_image_background);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setContentDescription(getString(R.string.admin_image_preview,i+1)+(isAi?", ảnh AI":""));
            String src=item instanceof Uri?encodedImages.get(item):(String)item;
            AdminImageLoader.load(image,src==null?"":src,R.drawable.admin_image_placeholder);
            cell.addView(image,new FrameLayout.LayoutParams(-1,-1));
            // Góc trái: nút ✓ chọn ảnh này cho AI (cam = đang là ảnh AI). Góc phải: nút ✕ xoá ảnh.
            int btn=AdminUi.dp(requireContext(),26), m=AdminUi.dp(requireContext(),4);
            TextView tick=cornerButton("✓",isAi?0xFFFF6500:0x99000000,
                isAi?"Ảnh dùng cho AI":"Chọn ảnh này cho AI (tìm kiếm bằng ảnh, thử đồ)");
            tick.setOnClickListener(v -> {
                if(adminViewModel.busy("product:"+id)) return;
                aiMark=item; renderImages(); imageControls();
            });
            FrameLayout.LayoutParams tlp=new FrameLayout.LayoutParams(btn,btn,android.view.Gravity.TOP|android.view.Gravity.START);
            tlp.setMargins(m,m,m,m); cell.addView(tick,tlp);
            TextView remove=cornerButton("✕",0x99000000,"Xoá ảnh");
            remove.setOnClickListener(v -> {
                if(adminViewModel.busy("product:"+id)) return;
                if(item instanceof Uri) { pickedUris.remove(item); encodedImages.remove(item); encodingUris.remove(item); }
                else keptUrls.remove(item);
                if(item.equals(aiMark)) aiMark=null;
                renderImages(); imageControls();
            });
            FrameLayout.LayoutParams rlp=new FrameLayout.LayoutParams(btn,btn,android.view.Gravity.TOP|android.view.Gravity.END);
            rlp.setMargins(m,m,m,m); cell.addView(remove,rlp);
            if(isAi) {
                // Nhãn dưới ảnh cho rõ ảnh nào đang dùng cho AI
                TextView badge=new TextView(themedContext());
                badge.setText(aiMark==null?"AI (mặc định)":"Ảnh AI");
                badge.setTextSize(10); badge.setTextColor(0xFFFFFFFF); badge.setGravity(android.view.Gravity.CENTER);
                badge.setTypeface(null,android.graphics.Typeface.BOLD);
                badge.setBackgroundColor(0xE6FF6500);
                badge.setPadding(0,gap/4,0,gap/4);
                cell.addView(badge,new FrameLayout.LayoutParams(-1,-2,android.view.Gravity.BOTTOM));
            }
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(size,size);
            lp.setMarginEnd(gap);
            strip.addView(cell,lp);
        }
    }
    private void imageControls() {
        if(root==null) return;
        boolean busy=adminViewModel.busy("product:"+id);
        boolean encoding=!encodingUris.isEmpty();
        root.findViewById(R.id.btnSaveProduct).setEnabled(!busy && !encoding && !encodingTryOn && tryOnError==null);
        root.findViewById(R.id.btnAddImages).setEnabled(!busy && imageCount()<MAX_IMAGES);
        root.findViewById(R.id.btnRemoveImage).setEnabled(!busy && imageCount()>0);
        TextView info=root.findViewById(R.id.textImageInfo);
        info.setText(encoding?getString(R.string.admin_image_encoding):imageCount()==0?getString(R.string.admin_image_empty):
            imageCount()+"/"+MAX_IMAGES+" ảnh · "+getString(R.string.admin_images_hint));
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
        if(!initialized || !encodingUris.isEmpty() || encodingTryOn || tryOnError!=null || adminViewModel.busy("product:"+id)) return;
        for(int box:INPUTS) ((TextInputLayout)root.findViewById(box)).setError(null);
        ((TextInputLayout)root.findViewById(R.id.inputCategoryLayout)).setError(null);
        String name=value(R.id.inputNameLayout);
        if(name.isEmpty()||name.length()>255) { error(R.id.inputNameLayout,R.string.admin_error_required); return; }
        if(categoryId<=0) { error(R.id.inputCategoryLayout,R.string.admin_error_category); return; }
        AdminProduct p=new AdminProduct(); p.id=id; p.name=name; p.categoryId=categoryId;
        p.description=value(R.id.inputDescriptionLayout);
        p.images.addAll(keptUrls); p.image=keptUrls.isEmpty()?"":keptUrls.get(0);
        for(Uri uri:pickedUris) p.newImages.add(encodedImages.get(uri));
        List<Object> finalOrder=new ArrayList<>(keptUrls); finalOrder.addAll(pickedUris);
        p.aiImageIndex=aiMark==null?-1:finalOrder.indexOf(aiMark);
        boolean aiChanged=!Objects.equals(aiMark==null?null:aiMark,keptUrls.contains(source.aiImage)?source.aiImage:null);
        p.includeImage=id==0 || !keptUrls.equals(serverImages()) || !p.newImages.isEmpty() || aiChanged;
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
        result.append('|').append(keptUrls).append('|').append(pickedUris).append('|').append(encodeMark(aiMark));
        result.append('|').append(tryOnRemoved?"removed":tryOnUri==null?"original":tryOnUri.toString());
        return result.toString();
    }
    private Bundle draft() {
        Bundle state=new Bundle(); state.putLong("categoryId",categoryId);
        for(int input:INPUTS) state.putString(String.valueOf(input),value(input));
        state.putStringArrayList("keptUrls",new ArrayList<>(keptUrls));
        ArrayList<String> picked=new ArrayList<>();
        for(Uri uri:pickedUris) picked.add(uri.toString());
        state.putStringArrayList("imageUris",picked);
        state.putString("aiMark",encodeMark(aiMark));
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
        if(!pendingUris.isEmpty()) {
            ArrayList<String> pending=new ArrayList<>();
            for(Uri uri:pendingUris) pending.add(uri.toString());
            state.putStringArrayList("pendingImageUris",pending);
        }
        if(pendingTryOnUri!=null) state.putString("pendingTryOnUri",pendingTryOnUri.toString());
        state.putBundle("draft",initialized && root!=null?draft():draft);
    }
    @Override public void onDestroyView() {
        if(initialized && root!=null) draft=draft();
        imageRequest++; encodedImages.clear(); encodingUris.clear();
        tryOnRequest++; encodingTryOn=false; tryOnData="";
        initialized=false; super.onDestroyView();
    }
}
