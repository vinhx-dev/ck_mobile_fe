package com.example.ecom.feature.profile.address;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.location.LocationManagerCompat;

import com.example.ecom.core.navigation.AppPages;
import com.example.ecom.core.navigation.AppRouter;
import com.example.ecom.core.ui.base.BaseFragment;
import com.example.ecom.feature.profile.R;
import com.example.ecom.feature.profile.data.Address;
import com.example.ecom.feature.profile.data.AddressApi;
import com.google.android.material.textfield.TextInputEditText;

import org.json.JSONException;
import org.osmdroid.config.Configuration;
import org.osmdroid.events.MapListener;
import org.osmdroid.events.ScrollEvent;
import org.osmdroid.events.ZoomEvent;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Thêm / sửa 1 địa chỉ. Bản đồ OpenStreetMap: kéo bản đồ để đặt ghim, hoặc bấm nút vị trí để lấy GPS.
 * Mỗi lần ghim dừng lại, app tự tra địa chỉ (Geocoder của Android) và điền vào ô địa chỉ.
 */
public class AddressEditFragment extends BaseFragment {

    /** Mặc định: trung tâm TP.HCM. */
    private static final GeoPoint DEFAULT_CENTER = new GeoPoint(10.7769, 106.7009);

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService geocodeExecutor = Executors.newSingleThreadExecutor();
    private AddressApi api;
    private MapView map;
    private TextInputEditText nameInput, phoneInput, addressInput, labelInput;
    private CheckBox defaultCheck;
    private TextView hint;
    private long addressId;
    /** Chỉ tra địa chỉ khi người dùng tự kéo bản đồ / bấm GPS, không ghi đè lúc mở địa chỉ cũ. */
    private boolean userMoved;
    private boolean hasPin;
    private final Runnable geocodeCenter = this::reverseGeocode;
    private CancellationSignal locationCancel;

    private final ActivityResultLauncher<String[]> permission = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), (Map<String, Boolean> result) -> {
                if (Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION))
                        || Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION))) {
                    locate();
                } else {
                    toast(getString(R.string.address_location_denied));
                }
            });

    public AddressEditFragment() {
        super(R.layout.fragment_address_edit);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // osmdroid bắt buộc đặt User-Agent riêng của app khi tải bản đồ OpenStreetMap.
        Context c = requireContext().getApplicationContext();
        Configuration.getInstance().load(c, c.getSharedPreferences("osmdroid", Context.MODE_PRIVATE));
        // OSM chặn user-agent chung chung (vd. com.example...): dùng tên riêng của app
        Configuration.getInstance().setUserAgentValue("ShobiShop/1.0 (Android; student project)");
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        api = new AddressApi(requireContext());
        nameInput = view.findViewById(R.id.inputReceiverName);
        phoneInput = view.findViewById(R.id.inputReceiverPhone);
        addressInput = view.findViewById(R.id.inputAddress);
        labelInput = view.findViewById(R.id.inputLabel);
        defaultCheck = view.findViewById(R.id.checkDefault);
        hint = view.findViewById(R.id.textMapHint);

        map = view.findViewById(R.id.mapView);
        // Tile của openstreetmap.org chặn app (403): dùng bản đồ đường phố Esri (không cần key)
        map.setTileSource(new org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase("EsriStreet", 1, 19, 256, "",
                new String[]{"https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/"},
                "© Esri") {
            @Override public String getTileURLString(long index) {
                return getBaseUrl() + org.osmdroid.util.MapTileIndex.getZoom(index) + "/"
                        + org.osmdroid.util.MapTileIndex.getY(index) + "/" + org.osmdroid.util.MapTileIndex.getX(index);
            }
        });
        map.setMultiTouchControls(true);
        map.getController().setZoom(16.0);
        map.getController().setCenter(DEFAULT_CENTER);
        // Kéo bản đồ trong ScrollView: chặn ScrollView cướp thao tác vuốt.
        map.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
                userMoved = true;
            }
            return false;
        });
        map.addMapListener(new MapListener() {
            @Override public boolean onScroll(ScrollEvent event) { onMapMoved(); return false; }
            @Override public boolean onZoom(ZoomEvent event) { return false; }
        });

        view.findViewById(R.id.btnMyLocation).setOnClickListener(v -> requestLocation());
        view.findViewById(R.id.btnSaveAddress).setOnClickListener(v -> save());

        String idArg = requireArguments().getString(AppPages.ARG_ADDRESS_ID, "");
        addressId = idArg.isEmpty() ? 0 : Long.parseLong(idArg);
        if (addressId > 0) {
            loadExisting();
        } else {
            requestLocation(); // Thêm mới: thử lấy luôn vị trí hiện tại
        }
    }

    private void loadExisting() {
        showLoading(true);
        api.list(apiCallback(list -> {
            showLoading(false);
            for (Address a : list) {
                if (a.id != addressId) continue;
                nameInput.setText(a.receiverName);
                phoneInput.setText(a.receiverPhone);
                addressInput.setText(a.address);
                labelInput.setText(a.label);
                defaultCheck.setChecked(a.isDefault);
                if (a.latitude != null && a.longitude != null) {
                    hasPin = true;
                    map.getController().setCenter(new GeoPoint(a.latitude, a.longitude));
                }
                return;
            }
            toast(getString(R.string.address_not_found));
            AppRouter.back(this);
        }));
    }

    // ---------- Bản đồ ----------

    private void onMapMoved() {
        if (!userMoved) return;
        hasPin = true;
        main.removeCallbacks(geocodeCenter);
        main.postDelayed(geocodeCenter, 700); // chờ người dùng dừng kéo
    }

    /** Tra địa chỉ của điểm giữa bản đồ (chạy nền vì Geocoder gọi mạng). */
    private void reverseGeocode() {
        if (map == null) return;
        GeoPoint p = (GeoPoint) map.getMapCenter();
        Context c = requireContext().getApplicationContext();
        hint.setText(R.string.address_looking_up);
        geocodeExecutor.execute(() -> {
            String text = null;
            try {
                if (Geocoder.isPresent()) {
                    @SuppressWarnings("deprecation")
                    List<android.location.Address> found = new Geocoder(c, new Locale("vi", "VN"))
                            .getFromLocation(p.getLatitude(), p.getLongitude(), 1);
                    if (found != null && !found.isEmpty()) text = found.get(0).getAddressLine(0);
                }
            } catch (Exception ignored) {
                // Không có mạng / máy không hỗ trợ Geocoder: để người dùng tự nhập.
            }
            String result = text;
            main.post(() -> {
                if (!isUiActive()) return;
                if (result != null) {
                    addressInput.setText(result);
                    hint.setText(R.string.address_map_hint);
                } else {
                    hint.setText(R.string.address_lookup_failed);
                }
            });
        });
    }

    // ---------- GPS ----------

    private void requestLocation() {
        Context c = requireContext();
        boolean granted = ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (granted) {
            locate();
        } else {
            permission.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION});
        }
    }

    @SuppressLint("MissingPermission")
    private void locate() {
        LocationManager lm = (LocationManager) requireContext().getSystemService(Context.LOCATION_SERVICE);
        if (lm == null || !LocationManagerCompat.isLocationEnabled(lm)) {
            toast(getString(R.string.address_location_off));
            return;
        }
        String provider = lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER
                : LocationManager.NETWORK_PROVIDER;
        hint.setText(R.string.address_locating);
        // Có vị trí gần đây thì dùng ngay cho nhanh, sau đó vẫn lấy vị trí mới.
        Location last = lm.getLastKnownLocation(provider);
        if (last != null) moveTo(last);
        if (locationCancel != null) locationCancel.cancel();
        locationCancel = new CancellationSignal();
        LocationManagerCompat.getCurrentLocation(lm, provider, locationCancel,
                ContextCompat.getMainExecutor(requireContext()), location -> {
                    if (!isUiActive()) return;
                    if (location != null) moveTo(location);
                    else if (last == null) {
                        hint.setText(R.string.address_map_hint);
                        toast(getString(R.string.address_location_failed));
                    }
                });
    }

    private void moveTo(Location location) {
        userMoved = true;
        hasPin = true;
        map.getController().animateTo(new GeoPoint(location.getLatitude(), location.getLongitude()));
        main.removeCallbacks(geocodeCenter);
        main.postDelayed(geocodeCenter, 900); // chờ hiệu ứng di chuyển xong
    }

    // ---------- Lưu ----------

    private void save() {
        Address a = new Address();
        a.receiverName = text(nameInput);
        a.receiverPhone = text(phoneInput);
        a.address = text(addressInput);
        a.label = text(labelInput);
        if (a.receiverName.isEmpty()) { nameInput.setError(getString(R.string.address_required)); return; }
        if (!a.receiverPhone.matches("0[0-9]{9}")) { phoneInput.setError(getString(R.string.address_phone_invalid)); return; }
        if (a.address.isEmpty()) { addressInput.setError(getString(R.string.address_required)); return; }
        if (hasPin) {
            GeoPoint p = (GeoPoint) map.getMapCenter();
            a.latitude = p.getLatitude();
            a.longitude = p.getLongitude();
        }
        try {
            showLoading(true);
            api.save(addressId, a.toJson(defaultCheck.isChecked()), apiCallback(saved -> {
                showLoading(false);
                toast(getString(R.string.address_saved));
                AppRouter.back(this);
            }));
        } catch (JSONException ignored) {
            showLoading(false);
        }
    }

    private static String text(TextInputEditText e) {
        return e.getText() == null ? "" : e.getText().toString().trim();
    }

    // ---------- Vòng đời MapView ----------

    @Override public void onResume() { super.onResume(); if (map != null) map.onResume(); }

    @Override public void onPause() { if (map != null) map.onPause(); super.onPause(); }

    @Override
    public void onDestroyView() {
        main.removeCallbacksAndMessages(null);
        if (locationCancel != null) locationCancel.cancel();
        if (map != null) map.onDetach();
        map = null;
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        geocodeExecutor.shutdownNow();
        super.onDestroy();
    }
}
