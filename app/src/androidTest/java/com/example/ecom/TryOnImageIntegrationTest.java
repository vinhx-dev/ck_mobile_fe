package com.example.ecom;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.View;
import android.widget.TextView;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.api.auth.AuthRepository;
import com.example.ecom.core.data.TokenManager;
import com.example.ecom.core.data.User;
import com.example.ecom.feature.admin.activities.AdminActivity;
import com.example.ecom.feature.admin.data.*;
import com.example.ecom.feature.product.tryon.VirtualTryOnViewModel;
import com.example.ecom.feature.product.tryon.VirtualTryOnFragment;
import com.example.ecom.core.navigation.AppPages;
import java.io.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.*;

/** Real admin form + real backend; caller supplies a disposable local admin account. */
public final class TryOnImageIntegrationTest extends Instrumentation {
    private Bundle args;
    private AdminActivity activity;
    private NavController nav;
    private final List<Uri> documents = new ArrayList<>();
    private final String name = "TryOn Android QA " + UUID.randomUUID();
    private String oldAccess, oldRefresh;
    private User oldUser;
    private final List<String> passes = new ArrayList<>();
    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); args=arguments; start(); }
    @Override public void callActivityOnResume(Activity target) {
        super.callActivityOnResume(target);
        if (target instanceof AdminActivity) {
            activity=(AdminActivity)target;
            nav=((NavHostFragment)activity.getSupportFragmentManager()
                    .findFragmentById(com.example.ecom.feature.admin.R.id.adminNavHost)).getNavController();
        }
    }
    interface Checked { void run() throws Exception; }
    private static void check(boolean ok,String message) { if(!ok)throw new AssertionError(message); }
    private void ui(Checked action) {
        var failure=new AtomicReference<Throwable>();
        runOnMainSync(() -> { try { action.run(); } catch(Throwable e) { failure.set(e); } });
        if(failure.get()!=null)throw new AssertionError(failure.get());
    }
    private void await(BooleanSupplier condition,String message) {
        long end=SystemClock.uptimeMillis()+20000;
        while(SystemClock.uptimeMillis()<end) {
            var ok=new AtomicReference<Boolean>(false); ui(() -> ok.set(condition.getAsBoolean()));
            if(ok.get())return; SystemClock.sleep(80);
        }
        throw new AssertionError(message);
    }
    private <T> T request(Consumer<ApiCallback<T>> call) throws Exception {
        var done=new CountDownLatch(1); var value=new AtomicReference<T>(); var error=new AtomicReference<String>();
        call.accept(new ApiCallback<T>() {
            public void onSuccess(T result) { value.set(result); done.countDown(); }
            public void onError(String message,int code) { error.set(code+": "+message); done.countDown(); }
        });
        check(done.await(30,TimeUnit.SECONDS),"API timeout");
        check(error.get()==null,"API error: "+error.get()); return value.get();
    }
    private TextView text(int id) { return activity.findViewById(id); }
    private boolean status(String expected) {
        TextView info=text(com.example.ecom.feature.admin.R.id.textTryOnImageInfo);
        return info!=null && expected.equals(info.getText().toString()) && info.isShown();
    }
    private void press(int id) { ui(() -> { View v=activity.findViewById(id); check(v!=null&&v.isEnabled(),"Disabled button "+id); v.performClick(); }); }
    private void open(long id) {
        ui(() -> {
            Bundle state=new Bundle(); state.putLong("adminProductId",id);
            nav.navigate(com.example.ecom.feature.admin.R.id.adminProductFormFragment,state);
        });
        await(() -> text(com.example.ecom.feature.admin.R.id.inputName)!=null
                && text(com.example.ecom.feature.admin.R.id.inputName).isShown(),"Form did not load");
    }
    private void save() {
        press(com.example.ecom.feature.admin.R.id.btnSaveProduct);
        await(() -> nav.getCurrentDestination().getId()!=com.example.ecom.feature.admin.R.id.adminProductFormFragment,"Form save failed");
    }
    private Uri document(String label,boolean transparent,boolean empty) throws Exception {
        return document(label,transparent,empty,false);
    }
    private Uri document(String label,boolean transparent,boolean empty,boolean jpeg) throws Exception {
        var values=new ContentValues(); values.put(MediaStore.Images.Media.DISPLAY_NAME,name+label+(jpeg?".jpg":".png"));
        values.put(MediaStore.Images.Media.MIME_TYPE,jpeg?"image/jpeg":"image/png"); values.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/TryOnQA");
        values.put(MediaStore.Images.Media.IS_PENDING,1);
        Uri uri=getTargetContext().getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
        check(uri!=null,"Cannot create PNG document"); documents.add(uri);
        Bitmap image=Bitmap.createBitmap(80,100,Bitmap.Config.ARGB_8888);
        image.eraseColor(transparent?0:0xFFFFFFFF);
        if(!empty)for(int x=20;x<60;x++)for(int y=20;y<80;y++)image.setPixel(x,y,label.equals("second")?0xFF00AA88:0xFFAA2266);
        try(OutputStream output=getTargetContext().getContentResolver().openOutputStream(uri)) { image.compress(jpeg?Bitmap.CompressFormat.JPEG:Bitmap.CompressFormat.PNG,100,output); }
        image.recycle(); values.clear(); values.put(MediaStore.Images.Media.IS_PENDING,0);
        getTargetContext().getContentResolver().update(uri,values,null,null); return uri;
    }
    private void pick(int button,Uri uri) throws Exception {
        IntentFilter filter=new IntentFilter(Intent.ACTION_OPEN_DOCUMENT); filter.addCategory(Intent.CATEGORY_OPENABLE); filter.addDataType("*/*");
        var monitor=addMonitor(filter,new ActivityResult(uri==null?Activity.RESULT_CANCELED:Activity.RESULT_OK,
                uri==null?null:new Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)),true);
        try { press(button); await(() -> monitor.getHits()==1,"Document picker did not launch"); }
        finally { removeMonitor(monitor); }
    }
    private void passed(String message) { passes.add("PASS: "+message); }
    private void showInScroll(View target) {
        android.view.ViewParent parent=target.getParent();
        while(parent!=null && !(parent instanceof androidx.core.widget.NestedScrollView))parent=parent.getParent();
        if(parent instanceof androidx.core.widget.NestedScrollView) {
            var scroll=(androidx.core.widget.NestedScrollView)parent;
            var rect=new android.graphics.Rect();target.getDrawingRect(rect);
            scroll.offsetDescendantRectToMyCoords(target,rect);scroll.scrollTo(0,Math.max(0,rect.top-48));
        }
    }
    private void screenshot() throws Exception {
        waitForIdleSync();SystemClock.sleep(500);
        ui(() -> {
            View info=activity.findViewById(com.example.ecom.feature.admin.R.id.textTryOnImageInfo);
            showInScroll(info);
        });
        waitForIdleSync();SystemClock.sleep(300); Bitmap shot=getUiAutomation().takeScreenshot();
        File dir=new File(getTargetContext().getExternalFilesDir(null),"tryon-image-qa");dir.mkdirs();
        try(var out=new FileOutputStream(new File(dir,"admin-image-status.png"))) { shot.compress(Bitmap.CompressFormat.PNG,100,out); }
        shot.recycle();
    }
    @Override public void onStart() {
        Bundle result=new Bundle(); AdminApi api=new AdminApi(getTargetContext()); TokenManager tokens=new TokenManager(getTargetContext());
        oldAccess=tokens.getAccessToken();oldRefresh=tokens.getRefreshToken();oldUser=tokens.getUser();
        boolean success=false;
        try {
            this.<com.example.ecom.core.api.auth.AuthResponse>request(cb -> new AuthRepository(getTargetContext()).login(args.getString("email"),args.getString("password"),cb));
            check(tokens.getUser().isAdmin(),"Disposable account is not admin");
            Uri first=document("first",true,false), second=document("second",true,false), opaque=document("opaque",false,false), empty=document("empty",true,true);
            Uri jpeg=document("jpeg",false,false,true);
            startActivitySync(new Intent(getTargetContext(),AdminActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            open(0);
            ui(() -> {
                text(com.example.ecom.feature.admin.R.id.inputName).setText(name);
                text(com.example.ecom.feature.admin.R.id.inputPrice).setText("123000");
                text(com.example.ecom.feature.admin.R.id.inputStock).setText("2");
            });
            pick(com.example.ecom.feature.admin.R.id.btnAddImages,opaque);
            await(() -> activity.findViewById(com.example.ecom.feature.admin.R.id.btnSaveProduct).isEnabled(),"Main photo encoding failed");
            pick(com.example.ecom.feature.admin.R.id.btnChooseTryOnImage,first);
            await(() -> status("Đã chọn ảnh thử đồ"),"PNG selection status missing");
            AdminActivity before=activity; ui(() -> activity.recreate());
            await(() -> activity!=before && status("Đã chọn ảnh thử đồ")
                    && activity.findViewById(com.example.ecom.feature.admin.R.id.btnSaveProduct).isEnabled(),"Selected PNG lost on recreation");
            save();
            List<AdminProduct> all=this.<List<AdminProduct>>request(api::products);
            AdminProduct product=all.stream().filter(p -> p.name.equals(name)).findFirst().orElseThrow();
            long id=product.id;
            check(product.hasTryOnImage && product.tryOnImage.isEmpty() && !product.image.isEmpty(),"Image DTO contract failed");
            open(id);await(() -> status("Đã có ảnh thử đồ"),"Stored image status missing");screenshot();
            passed("Create through form, reopen status without garment preview, and preserve selected PNG across recreation");
            pick(com.example.ecom.feature.admin.R.id.btnChooseTryOnImage,null);
            await(() -> status("Đã có ảnh thử đồ"),"Cancel lost stored image");
            ui(() -> text(com.example.ecom.feature.admin.R.id.inputPrice).setText("234000"));save();
            product=this.<AdminProduct>request(cb -> api.product(id,cb));
            check(product.hasTryOnImage && product.price.compareTo(new BigDecimal("234000"))==0,"Price-only update lost image");
            passed("Cancel and price-only edit preserve stored garment");
            open(id);await(() -> status("Đã có ảnh thử đồ"),"Edit did not reload");
            pick(com.example.ecom.feature.admin.R.id.btnChooseTryOnImage,opaque);
            await(() -> status("Đã chọn ảnh thử đồ"),"White-background PNG rejected");save();
            check(this.<AdminProduct>request(cb -> api.product(id,cb)).hasTryOnImage,"White-background PNG not saved");
            open(id);await(() -> status("Đã có ảnh thử đồ"),"White-background PNG did not reload");
            pick(com.example.ecom.feature.admin.R.id.btnChooseTryOnImage,jpeg);
            await(() -> status("Đã chọn ảnh thử đồ"),"JPG rejected");save();
            check(this.<AdminProduct>request(cb -> api.product(id,cb)).hasTryOnImage,"JPG not saved");
            open(id);await(() -> status("Đã có ảnh thử đồ"),"JPG did not reload");
            pick(com.example.ecom.feature.admin.R.id.btnChooseTryOnImage,empty);
            await(() -> text(com.example.ecom.feature.admin.R.id.textTryOnImageInfo).getText().toString().contains("hoàn toàn trong suốt"),"Empty alpha accepted");
            pick(com.example.ecom.feature.admin.R.id.btnChooseTryOnImage,second);
            await(() -> status("Đã chọn ảnh thử đồ"),"Replacement not selected");save();
            check(this.<AdminProduct>request(cb -> api.product(id,cb)).hasTryOnImage,"Replacement not saved");
            passed("Save and reload white-background JPG and PNG; reject empty PNG; replace with transparent PNG");
            var modelRef=new AtomicReference<VirtualTryOnViewModel>();
            ui(() -> {
                var model=new VirtualTryOnViewModel(activity.getApplication(),new SavedStateHandle());
                model.initialize((int)id,"");model.selectPerson(opaque);modelRef.set(model);
            });
            var model=modelRef.get();
            await(model::canGenerate,"Person photo did not enable generate independently of catalogue preview");
            ui(() -> { model.generate();check(model.generating()&&!model.canGenerate(),"Generate not locked");model.generate(); });
            await(() -> !model.generating() && (model.result()!=null || model.resultError()!=null),"AI response not delivered");
            if(model.result()==null)check(model.resultError().contains("dmvton_pf_warp.pt"),"Actual AI readiness error not shown: "+model.resultError());
            else check(model.result().getWidth()==192 && model.result().getHeight()==256,"Unexpected AI result dimensions");
            open(id);await(() -> status("Đã có ảnh thử đồ"),"Replacement status missing");
            press(com.example.ecom.feature.admin.R.id.btnRemoveTryOnImage);save();
            check(!this.<AdminProduct>request(cb -> api.product(id,cb)).hasTryOnImage,"Delete did not clear image");
            ui(model::generate);
            await(() -> !model.generating() && "Sản phẩm này chưa có ảnh dùng để thử đồ".equals(model.resultError()),"Missing-image error not delivered");
            passed("Real multipart request, busy lock, AI result/readiness message, delete, and exact missing-garment error");
            AdminProduct restore=this.<AdminProduct>request(cb -> api.product(id,cb));
            try(InputStream input=getTargetContext().getContentResolver().openInputStream(first);
                var bytes=new ByteArrayOutputStream()) {
                byte[] chunk=new byte[4096];int count;while((count=input.read(chunk))!=-1)bytes.write(chunk,0,count);
                restore.includeTryOnImage=true;
                restore.tryOnImage="data:image/png;base64,"+android.util.Base64.encodeToString(bytes.toByteArray(),android.util.Base64.NO_WRAP);
            }
            this.<AdminProduct>request(cb -> api.saveProduct(restore,cb));
            var screen=new VirtualTryOnFragment();
            var screenModel=new AtomicReference<VirtualTryOnViewModel>();
            ui(() -> {
                var arguments=new Bundle();arguments.putInt(AppPages.ARG_PRODUCT_ID,(int)id);
                arguments.putString(AppPages.ARG_PRODUCT_NAME,name);arguments.putString(AppPages.ARG_PRODUCT_IMAGE,"");
                screen.setArguments(arguments);
                var container=new android.widget.FrameLayout(activity);container.setId(View.generateViewId());
                activity.setContentView(container);
                activity.getSupportFragmentManager().beginTransaction().add(container.getId(),screen).commitNow();
                screenModel.set(new ViewModelProvider(screen).get(VirtualTryOnViewModel.class));
            });
            pick(com.example.ecom.feature.product.R.id.btnChoosePerson,opaque);
            await(() -> screenModel.get().canGenerate(),"Try-on screen did not accept person photo");
            press(com.example.ecom.feature.product.R.id.btnGenerateTryOn);
            ui(() -> check(!activity.findViewById(com.example.ecom.feature.product.R.id.btnGenerateTryOn).isEnabled(),"Generate button allows repeated clicks"));
            await(() -> screenModel.get().result()!=null || screenModel.get().resultError()!=null,"Try-on screen did not render response");
            if(screenModel.get().result()!=null) {
                await(() -> activity.findViewById(com.example.ecom.feature.product.R.id.tryOnResultImage).getHeight()>0,"Result image layout not ready");
                waitForIdleSync();SystemClock.sleep(500);
                ui(() -> {
                    android.widget.ImageView output=activity.findViewById(com.example.ecom.feature.product.R.id.tryOnResultImage);
                    check(output.getVisibility()==View.VISIBLE && output.getDrawable()!=null,"AI bitmap not displayed");
                    showInScroll(output);
                });
                waitForIdleSync();SystemClock.sleep(300);Bitmap shot=getUiAutomation().takeScreenshot();
                File dir=new File(getTargetContext().getExternalFilesDir(null),"tryon-image-qa");dir.mkdirs();
                try(var out=new FileOutputStream(new File(dir,"ai-result-screen.png"))){shot.compress(Bitmap.CompressFormat.PNG,100,out);}shot.recycle();
                passed("Customer fragment displays actual AI PNG, progress state, and disabled generate button during inference");
            } else check(screenModel.get().resultError().contains("dmvton_pf_warp.pt"),"Unexpected AI error on screen");
            success=true; result.putString("stream",String.join("\n",passes)+"\nTRYON_INTEGRATION_PASS\n");
        } catch(Throwable e) {
            result.putString("stream",String.join("\n",passes)+"\nFAIL: "+android.util.Log.getStackTraceString(e));
        } finally {
            try { for(AdminProduct p:this.<List<AdminProduct>>request(api::products))if(p.name.equals(name))this.<Void>request(cb -> api.deleteProduct(p.id,cb)); }
            catch(Exception e) { success=false; result.putString("cleanup",e.toString()); }
            for(Uri uri:documents)try{getTargetContext().getContentResolver().delete(uri,null,null);}catch(Exception ignored){}
            if(activity!=null)ui(() -> activity.finish());
            tokens.save(oldAccess,oldRefresh,oldUser);
        }
        finish(success?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}
