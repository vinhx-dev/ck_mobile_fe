package com.example.ecom.feature.product.tryon;

import android.app.Application;
import android.graphics.Bitmap;
import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.feature.product.R;

/** Retains decoded previews during rotation; saved state contains URI strings, never bitmaps. */
public final class VirtualTryOnViewModel extends AndroidViewModel {
    public final MutableLiveData<Integer> changes = new MutableLiveData<>(0);
    private final SavedStateHandle savedState;
    private Bitmap garment, person, result;
    private final TryOnApi api;
    private int productId;
    private boolean generating;
    private String source = "", personError = "", garmentError = "", resultError;
    private Uri personUri;
    private boolean initialized, loadingGarment, loadingPerson, cleared;
    private int personRequest, garmentRequest;

    public VirtualTryOnViewModel(@NonNull Application application, SavedStateHandle savedState) {
        this(application, savedState, new TryOnApi(application));
    }

    VirtualTryOnViewModel(Application application, SavedStateHandle savedState, TryOnApi api) {
        super(application);
        this.savedState = savedState;
        this.api = api;
        String uri = savedState.get("personUri");
        if (uri != null) personUri = Uri.parse(uri);
        resultError = savedState.get("resultError");
    }

    public void initialize(int productId, String garmentSource) {
        if (initialized) return;
        initialized = true;
        this.productId = productId;
        source = garmentSource;
        loadGarment();
        if (personUri != null) selectPerson(personUri);
    }

    public void loadGarment() {
        if (loadingGarment || generating) return;
        int request = ++garmentRequest;
        loadingGarment = true;
        garmentError = "";
        changed();
        TryOnImages.garment(getApplication(), source, bitmap -> {
            if (cleared || request != garmentRequest) return;
            loadingGarment = false;
            garment = bitmap;
            garmentError = bitmap == null ? getApplication().getString(R.string.try_on_garment_unavailable) : "";
            changed();
        });
    }

    public void selectPerson(Uri uri) {
        if (uri == null || generating) return; // Cancellation preserves the last successful photo.
        int request = ++personRequest;
        loadingPerson = true;
        personError = "";
        changed();
        TryOnImages.readPerson(getApplication(), uri, (bitmap, errorResource) -> {
            if (cleared || request != personRequest) return;
            loadingPerson = false;
            if (bitmap == null) {
                personError = getApplication().getString(errorResource);
            } else {
                person = bitmap;
                personUri = uri;
                savedState.set("personUri", uri.toString());
                resultError = null;
                result = null;
                savedState.set("resultError", null);
            }
            changed();
        });
    }

    public boolean canGenerate() {
        return productId > 0 && person != null && garment != null && personError.isEmpty()
                && garmentError.isEmpty() && !loadingPerson && !loadingGarment && !generating;
    }
    public boolean generating() { return generating; }
    public Bitmap result() { return result; }
    public Bitmap garment() { return garment; }
    public Bitmap person() { return person; }
    public Uri personUri() { return personUri; }
    public boolean loadingGarment() { return loadingGarment; }
    public boolean loadingPerson() { return loadingPerson; }
    public String garmentError() { return garmentError; }
    public String personError() { return personError; }
    public String resultError() { return resultError; }

    public void generate() {
        if (!canGenerate()) return;
        generating = true;
        resultError = null;
        result = null;
        savedState.set("resultError", null);
        changed();
        api.generate(productId, person, garment, new ApiCallback<Bitmap>() {
            @Override public void onSuccess(Bitmap bitmap) {
                if (cleared) return;
                generating = false;
                result = bitmap;
                changed();
            }
            @Override public void onError(String message, int code) {
                if (cleared) return;
                generating = false;
                resultError = message;
                savedState.set("resultError", message);
                changed();
            }
        });
    }

    private void changed() { changes.setValue(changes.getValue() + 1); }
    @Override protected void onCleared() { cleared = true; api.cancel(); personRequest++; garmentRequest++; }
}
