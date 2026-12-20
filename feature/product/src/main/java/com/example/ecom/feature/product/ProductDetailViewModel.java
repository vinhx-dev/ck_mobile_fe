package com.example.ecom.feature.product;
import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.*;
import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.data.ShopProduct;
import com.example.ecom.core.ui.shop.CatalogRepository;
import com.example.ecom.feature.product.data.ProductApi;
public class ProductDetailViewModel extends AndroidViewModel {
    public final MutableLiveData<ShopProduct> product=new MutableLiveData<>();
    public final MutableLiveData<String> error=new MutableLiveData<>();
    private int loadedId=Integer.MIN_VALUE;
    private final SavedStateHandle savedState;
    public ProductDetailViewModel(@NonNull Application app, SavedStateHandle savedState) {
        super(app);
        this.savedState=savedState;
    }
    public int selectedQuantity() { Integer value=savedState.get("optionQuantity"); return value==null?1:value; }
    public String selectedSize() { String value=savedState.get("optionSize"); return value==null?"":value; }
    public void rememberOptions(int quantity,String size) {
        savedState.set("optionQuantity",quantity);
        savedState.set("optionSize",size);
    }
    public void load(int id) {
        if(loadedId==id&&product.getValue()!=null)return;
        loadedId=id;
        new CatalogRepository(getApplication()).detail(id,new ApiCallback<ShopProduct>() {
            public void onSuccess(ShopProduct p) {
                product.setValue(p);
                error.setValue("");
            }
            public void onError(String message,int code) {
                error.setValue(message);
            }
        }
        );
    }
}
