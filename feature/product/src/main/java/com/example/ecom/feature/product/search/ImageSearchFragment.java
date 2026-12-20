package com.example.ecom.feature.product.search;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import com.example.ecom.core.api.ApiCallback;
import com.example.ecom.core.navigation.AppRouter;
import com.example.ecom.core.ui.base.BaseFragment;
import com.example.ecom.feature.product.R;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.List;

/**
 * Tìm kiếm bằng ảnh:
 *   khung camera ở giữa; hàng nút dưới: [tải ảnh lên]  (chụp)  [xoay camera]
 * Chụp / chọn ảnh -> gọi thẳng service tìm ảnh (ImageSearchApi, qua gateway /search/) -> mở trang kết quả theo danh sách id.
 */
public class ImageSearchFragment extends BaseFragment {
    private PreviewView preview;
    private ImageView picked;
    private View searching, capture, upload, flip;
    private TextView cameraMessage;
    private ImageCapture imageCapture;
    private int lens = CameraSelector.LENS_FACING_BACK;
    private final ImageSearchApi api = new ImageSearchApi();
    private boolean busy;

    private final ActivityResultLauncher<String> permission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) startCamera();
                else showCameraMessage("Chưa có quyền dùng camera.\nBạn vẫn có thể tải ảnh lên bằng nút bên trái.");
            });

    private final ActivityResultLauncher<String> pickImage =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) searchWith(load(uri));
            });

    public ImageSearchFragment() {
        super(R.layout.fragment_image_search);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        preview = view.findViewById(R.id.cameraPreview);
        picked = view.findViewById(R.id.imagePicked);
        searching = view.findViewById(R.id.layoutSearching);
        cameraMessage = view.findViewById(R.id.textCameraMessage);
        capture = view.findViewById(R.id.btnCapture);
        upload = view.findViewById(R.id.btnUpload);
        flip = view.findViewById(R.id.btnFlip);

        // Header riêng nằm đè lên camera (trang dùng LayoutType.NONE)
        view.findViewById(R.id.btnImageSearchBack).setOnClickListener(v -> AppRouter.back(this));

        capture.setOnClickListener(v -> takePhoto());
        upload.setOnClickListener(v -> { if (!busy) pickImage.launch("image/*"); });
        flip.setOnClickListener(v -> {
            lens = lens == CameraSelector.LENS_FACING_BACK ? CameraSelector.LENS_FACING_FRONT : CameraSelector.LENS_FACING_BACK;
            startCamera();
        });

        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera();
        else permission.launch(Manifest.permission.CAMERA);
    }

    @Override
    public void onResume() {
        super.onResume();
        // Quay lại từ trang kết quả: bỏ ảnh cũ, hiện lại camera
        setBusy(false);
        picked.setVisibility(View.GONE);
    }

    @Override
    public void onDestroyView() {
        api.cancel();
        super.onDestroyView();
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(requireContext());
        future.addListener(() -> {
            if (!isAdded() || getView() == null) return;
            try {
                ProcessCameraProvider provider = future.get();
                CameraSelector selector = new CameraSelector.Builder().requireLensFacing(lens).build();
                if (!provider.hasCamera(selector)) {
                    // Máy không có camera hướng này: quay về hướng còn lại
                    lens = lens == CameraSelector.LENS_FACING_BACK ? CameraSelector.LENS_FACING_FRONT : CameraSelector.LENS_FACING_BACK;
                    selector = new CameraSelector.Builder().requireLensFacing(lens).build();
                    if (!provider.hasCamera(selector)) {
                        // Camera không báo hướng trước/sau (vd. emulator, webcam ngoài): dùng camera đầu tiên có sẵn
                        if (provider.getAvailableCameraInfos().isEmpty()) {
                            showCameraMessage("Không tìm thấy camera.\nHãy tải ảnh lên bằng nút bên trái.");
                            return;
                        }
                        selector = provider.getAvailableCameraInfos().get(0).getCameraSelector();
                    }
                }
                Preview p = new Preview.Builder().build();
                p.setSurfaceProvider(preview.getSurfaceProvider());
                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build();
                provider.unbindAll();
                provider.bindToLifecycle(getViewLifecycleOwner(), selector, p, imageCapture);
                cameraMessage.setVisibility(View.GONE);
            } catch (Exception e) {
                showCameraMessage("Không mở được camera.\nHãy tải ảnh lên bằng nút bên trái.");
            }
        }, ContextCompat.getMainExecutor(requireContext()));
    }

    private void takePhoto() {
        if (busy || imageCapture == null) return;
        setBusy(true);
        imageCapture.takePicture(ContextCompat.getMainExecutor(requireContext()), new ImageCapture.OnImageCapturedCallback() {
            @Override public void onCaptureSuccess(@NonNull ImageProxy image) {
                Bitmap bitmap = image.toBitmap();
                int rotation = image.getImageInfo().getRotationDegrees();
                image.close();
                if (rotation != 0) {
                    Matrix m = new Matrix();
                    m.postRotate(rotation);
                    bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), m, true);
                }
                setBusy(false);
                searchWith(bitmap);
            }

            @Override public void onError(@NonNull ImageCaptureException e) {
                setBusy(false);
                toast("Chụp ảnh thất bại, thử lại");
            }
        });
    }

    private Bitmap load(Uri uri) {
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                return ImageDecoder.decodeBitmap(ImageDecoder.createSource(requireContext().getContentResolver(), uri),
                        (decoder, info, src) -> {
                            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                            int max = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                            if (max > 1600) decoder.setTargetSampleSize(max / 1600 + 1);
                        });
            }
            //noinspection deprecation
            return MediaStore.Images.Media.getBitmap(requireContext().getContentResolver(), uri);
        } catch (Exception e) {
            toast("Không đọc được ảnh");
            return null;
        }
    }

    private void searchWith(@Nullable Bitmap bitmap) {
        if (bitmap == null || busy) return;
        picked.setImageBitmap(bitmap);
        picked.setVisibility(View.VISIBLE);
        setBusy(true);
        api.search(bitmap, new ApiCallback<List<Integer>>() {
            @Override public void onSuccess(List<Integer> ids) {
                if (!isAdded() || getView() == null) return;
                if (ids.isEmpty()) {
                    setBusy(false);
                    picked.setVisibility(View.GONE);
                    toast("Không tìm thấy sản phẩm giống ảnh này");
                    return;
                }
                StringBuilder joined = new StringBuilder();
                for (Integer id : ids) { if (joined.length() > 0) joined.append(','); joined.append(id); }
                AppRouter.toImageResults(ImageSearchFragment.this, joined.toString());
            }

            @Override public void onError(String message, int status) {
                if (!isAdded() || getView() == null) return;
                setBusy(false);
                picked.setVisibility(View.GONE);
                toast(message);
            }
        });
    }

    private void setBusy(boolean value) {
        busy = value;
        searching.setVisibility(value ? View.VISIBLE : View.GONE);
        capture.setEnabled(!value);
        upload.setEnabled(!value);
        flip.setEnabled(!value);
        float alpha = value ? 0.4f : 1f;
        capture.setAlpha(alpha);
        upload.setAlpha(alpha);
        flip.setAlpha(alpha);
    }

    private void showCameraMessage(String message) {
        cameraMessage.setText(message);
        cameraMessage.setVisibility(View.VISIBLE);
    }
}
