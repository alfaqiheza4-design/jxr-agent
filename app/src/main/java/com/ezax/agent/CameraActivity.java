package com.ezax.agent;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.media.Image;
import android.media.ImageReader;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.Settings;
import android.util.Base64;
import android.util.Log;
import android.view.Surface;
import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import org.json.JSONObject;
import java.nio.ByteBuffer;
import java.util.Arrays;

public class CameraActivity extends Activity {
    private static final String TAG = "JXR_CAM";
    private static final int PERMISSION_REQUEST_CODE = 200;

    private CameraManager manager;
    private String cameraId;
    private CameraDevice cameraDevice;
    private CameraCaptureSession captureSession;
    private ImageReader imageReader;
    private Handler backgroundHandler;
    private HandlerThread backgroundThread;
    private boolean isFront = false;
    private String purpose = "normal";
    private int attempts = 0;
    private String deviceId = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        isFront = getIntent().getBooleanExtra("FRONT", false);
        purpose = getIntent().getStringExtra("PURPOSE");
        if (purpose == null) purpose = "normal";
        attempts = getIntent().getIntExtra("ATTEMPTS", 0);
        deviceId = getIntent().getStringExtra("DEVICE_ID");
        if (deviceId == null || deviceId.isEmpty()) {
            try {
                deviceId = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);
            } catch (Exception e) { deviceId = ""; }
        }

        backgroundThread = new HandlerThread("CameraBackground");
        backgroundThread.start();
        backgroundHandler = new Handler(backgroundThread.getLooper());

        manager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, PERMISSION_REQUEST_CODE);
        } else {
            setupCamera();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                setupCamera();
            } else {
                Log.e(TAG, "Izin kamera ditolak user");
                finish();
            }
        }
    }

    private void setupCamera() {
        try {
            for (String id : manager.getCameraIdList()) {
                CameraCharacteristics chars = manager.getCameraCharacteristics(id);
                Integer facing = chars.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && ((isFront && facing == CameraCharacteristics.LENS_FACING_FRONT) ||
                    (!isFront && facing == CameraCharacteristics.LENS_FACING_BACK))) {
                    cameraId = id; break;
                }
            }
            if (cameraId != null) {
                takePicture();
            } else {
                Log.e(TAG, "Kamera tidak ditemukan");
                finish();
            }
        } catch (Exception e) {
            Log.e(TAG, "Gagal setup kamera", e);
            finish();
        }
    }

    private void takePicture() {
        try {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                finish(); return;
            }

            imageReader = ImageReader.newInstance(640, 480, ImageFormat.JPEG, 1);

            imageReader.setOnImageAvailableListener(reader -> {
                Image image = reader.acquireLatestImage();
                if (image != null) {
                    ByteBuffer buffer = image.getPlanes()[0].getBuffer();
                    byte[] bytes = new byte[buffer.remaining()];
                    buffer.get(bytes);
                    image.close();

                    String encoded = Base64.encodeToString(bytes, Base64.NO_WRAP);
                    try {
                        JSONObject data = new JSONObject();
                        data.put("base64", encoded);
                        data.put("posisi", isFront ? "depan" : "belakang");
                        data.put("device_id", deviceId);
                        data.put("attempts", attempts);
                        data.put("ts", System.currentTimeMillis());

                        if ("wrong_pin".equals(purpose)) {
                            SocketManager.emitLockEvent("kirim_lock_wrong_pin_ke_web", data);
                        } else if ("pre_capture".equals(purpose)) {
                            SocketManager.emitLockEvent("kirim_lock_pre_capture_ke_web", data);
                        } else {
                            SocketManager.emitFoto(data);
                        }
                    } catch (Exception e) { Log.e(TAG, "Gagal emit foto", e); }

                    closeCamera();
                    finish();
                }
            }, backgroundHandler);

            manager.openCamera(cameraId, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(@NonNull CameraDevice camera) {
                    cameraDevice = camera;
                    try {
                        Surface surface = imageReader.getSurface();
                        CaptureRequest.Builder builder = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                        builder.addTarget(surface);
                        builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);

                        cameraDevice.createCaptureSession(Arrays.asList(surface), new CameraCaptureSession.StateCallback() {
                            @Override
                            public void onConfigured(@NonNull CameraCaptureSession session) {
                                captureSession = session;
                                try {
                                    captureSession.capture(builder.build(), null, backgroundHandler);
                                } catch (Exception e) {
                                    Log.e(TAG, "Gagal capture", e);
                                    closeCamera(); finish();
                                }
                            }
                            @Override
                            public void onConfigureFailed(@NonNull CameraCaptureSession session) {
                                Log.e(TAG, "Config session gagal");
                                closeCamera(); finish();
                            }
                        }, backgroundHandler);
                    } catch (Exception e) {
                        Log.e(TAG, "Gagal buat session", e);
                        closeCamera(); finish();
                    }
                }
                @Override
                public void onDisconnected(@NonNull CameraDevice camera) { camera.close(); }
                @Override
                public void onError(@NonNull CameraDevice camera, int error) {
                    Log.e(TAG, "Camera error: " + error);
                    camera.close(); finish();
                }
            }, backgroundHandler);
        } catch (Exception e) {
            Log.e(TAG, "Gagal ambil foto", e);
            closeCamera(); finish();
        }
    }

    private void closeCamera() {
        if (captureSession != null) { captureSession.close(); captureSession = null; }
        if (cameraDevice != null) { cameraDevice.close(); cameraDevice = null; }
        if (imageReader != null) { imageReader.close(); imageReader = null; }
    }

    @Override
    protected void onDestroy() {
        closeCamera();
        if (backgroundThread != null) backgroundThread.quitSafely();
        super.onDestroy();
    }
}
