package com.ezax.agent;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

public class JaxRATService extends Service {
    private static final String CHANNEL_ID = "JaxRAT_Channel";
    private CameraManager cameraManager;
    private String cameraId;

    @Override
    public void onCreate() {
        super.onCreate();
        cameraManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        try {
            for (String id : cameraManager.getCameraIdList()) {
                CameraCharacteristics characteristics = cameraManager.getCameraCharacteristics(id);
                Boolean flashAvailable = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer facing = characteristics.get(CameraCharacteristics.LENS_FACING);
                if (flashAvailable != null && flashAvailable && facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    cameraId = id; 
                    break;
                }
            }
            Log.d("JXR_DEBUG", "Camera ID ditemukan: " + cameraId);
        } catch (CameraAccessException e) { 
            Log.e("JXR_ERROR", "Gagal dapet kamera: " + e.getMessage());
        }

        createNotificationChannel();
        startForeground(1, getNotification());
        SocketManager.connect(this);
    }

    public void executeCommand(String cmd) {
        Log.d("JXR_CMD", "Perintah diterima di Service: " + cmd);

        new Handler(Looper.getMainLooper()).post(() -> {
            Toast.makeText(getApplicationContext(), "Cmd: " + cmd, Toast.LENGTH_SHORT).show();
        });

        // BERSIHIN SPASI BIAR GAK ERROR
        String cleanCmd = cmd.trim();

        if (cleanCmd.equals("senter_on")) { 
            setTorch(true); 
        } 
        else if (cleanCmd.equals("senter_off")) { 
            setTorch(false); 
        } 
    }

    private void setTorch(boolean state) {
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Log.e("JXR_ERROR", "Izin kamera ditolak! Gak bisa nyalain senter.");
            return;
        }
        
        try { 
            if (cameraId != null) {
                cameraManager.setTorchMode(cameraId, state); 
                Log.d("JXR_CMD", "Senter berhasil diubah ke: " + state);
            } else {
                Log.e("JXR_ERROR", "Camera ID null, gak dapet kamera belakang.");
            }
        } catch (Exception e) { 
            Log.e("JXR_ERROR", "Gagal nyalain senter: " + e.getMessage());
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel serviceChannel = new NotificationChannel(CHANNEL_ID, "JaxRAT Service", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(serviceChannel);
        }
    }
    
    private Notification getNotification() {
        return new NotificationCompat.Builder(this, CHANNEL_ID).setContentTitle("System Service").setContentText("Menjalankan layanan...").setSmallIcon(android.R.drawable.ic_menu_compass).setOngoing(true).build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) { return START_STICKY; }
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override
    public void onDestroy() {
        SocketManager.disconnect();
        super.onDestroy();
    }
}
