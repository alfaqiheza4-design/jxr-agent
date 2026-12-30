package com.ezax.agent;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.hardware.camera2.CameraManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.nio.charset.StandardCharsets;

public class HtmlLockActivity extends Activity {
    private static final String TAG = "JXR_HTML_LOCK";
    public static HtmlLockActivity instance;

    private WebView webView;
    private boolean unlocked = false;
    private boolean receiverRegistered = false;

    private boolean kiosk = false, overlay = false, relaunch = false, blockNotif = false;
    private boolean blockEscape = false, blockBack = false, blockHome = false;
    private boolean showStatusbar = true, disableScreenshot = false, forceOrientation = false;

    private String soundMode = "off";
    private String soundUrl = "";
    private String volumeMode = "off";
    private int volumeValue = 100;
    private String vibMode = "off";
    private String vibPattern = "once";
    private String strobeMode = "off";
    private int strobeSpeed = 200;

    private MediaPlayer soundPlayer;
    private Vibrator vibrator;
    private CameraManager cameraManager;
    private String torchId;
    private Handler strobeHandler = new Handler(Looper.getMainLooper());
    private Runnable strobeRunnable;
    private Handler relaunchHandler = new Handler(Looper.getMainLooper());
    private Runnable relaunchRunnable;

    private BroadcastReceiver unlockReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d(TAG, "UNLOCK_SCREEN_ACTION received");
            finishAndUnlock();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        instance = this;

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);

        Intent intent = getIntent();
        String html = intent.getStringExtra("HTML");
        if (html == null) html = "";

        kiosk = intent.getBooleanExtra("KIOSK", false);
        overlay = intent.getBooleanExtra("OVERLAY", false);
        relaunch = intent.getBooleanExtra("RELAUNCH", false);
        blockNotif = intent.getBooleanExtra("BLOCKNOTIF", false);

        blockEscape = intent.getBooleanExtra("BLOCK_ESCAPE", false);
        blockBack = intent.getBooleanExtra("BLOCK_BACK", false);
        blockHome = intent.getBooleanExtra("BLOCK_HOME", false);
        showStatusbar = intent.getBooleanExtra("SHOW_STATUSBAR", true);
        disableScreenshot = intent.getBooleanExtra("DISABLE_SCREENSHOT", false);
        forceOrientation = intent.getBooleanExtra("FORCE_ORIENTATION", false);

        soundMode = intent.getStringExtra("SOUND_MODE") != null ? intent.getStringExtra("SOUND_MODE") : "off";
        soundUrl = intent.getStringExtra("SOUND_URL") != null ? intent.getStringExtra("SOUND_URL") : "";
        volumeMode = intent.getStringExtra("VOLUME_MODE") != null ? intent.getStringExtra("VOLUME_MODE") : "off";
        volumeValue = intent.getIntExtra("VOLUME_VALUE", 100);
        vibMode = intent.getStringExtra("VIB_MODE") != null ? intent.getStringExtra("VIB_MODE") : "off";
        vibPattern = intent.getStringExtra("VIB_PATTERN") != null ? intent.getStringExtra("VIB_PATTERN") : "once";
        strobeMode = intent.getStringExtra("STROBE_MODE") != null ? intent.getStringExtra("STROBE_MODE") : "off";
        strobeSpeed = intent.getIntExtra("STROBE_SPEED", 200);

        if (disableScreenshot) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
        if (overlay) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        }
        if (forceOrientation && Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) {
            try {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);
            } catch (Exception e) {}
        }

        setContentView(R.layout.activity_html_lock);
        webView = findViewById(R.id.html_lock_webview);
        configureWebView(html);

        if (kiosk || blockHome) {
            try { startLockTask(); } catch (Exception e) { Log.w(TAG, "lockTask fail", e); }
        }

        applySystemUi();
        applyVolume();
        startSound();
        startVibration();
        startStrobe();

        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(unlockReceiver, new IntentFilter("UNLOCK_SCREEN_ACTION"), Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(unlockReceiver, new IntentFilter("UNLOCK_SCREEN_ACTION"));
            }
            receiverRegistered = true;
        } catch (Exception e) {
            Log.e(TAG, "registerReceiver fail", e);
        }

        startRelaunchWatchdog();
    }

    private void configureWebView(String html) {
        try {
            WebSettings ws = webView.getSettings();
            ws.setJavaScriptEnabled(true);
            ws.setDomStorageEnabled(true);
            ws.setAllowFileAccess(true);
            ws.setAllowContentAccess(true);
            ws.setMediaPlaybackRequiresUserGesture(false);
            ws.setSupportZoom(false);
            ws.setBuiltInZoomControls(false);
            webView.setWebViewClient(new WebViewClient());
            webView.setBackgroundColor(0xFF000000);
            webView.setLongClickable(false);
            webView.setOnLongClickListener(v -> true);
            webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
        } catch (Exception e) {
            Log.e(TAG, "webview config err", e);
        }
    }

    private void applySystemUi() {
        try {
            View decor = getWindow().getDecorView();
            if (!showStatusbar || blockNotif) {
                decor.setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            } else {
                decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            }
        } catch (Exception e) {}
    }

    private void applyVolume() {
        if ("off".equals(volumeMode)) return;
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int target;
            if ("default".equals(volumeMode)) {
                target = max;
            } else {
                target = Math.max(0, Math.min(max, Math.round(max * (volumeValue / 100f))));
            }
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
        } catch (Exception e) {
            Log.e(TAG, "volume err", e);
        }
    }

    private void startSound() {
        if ("off".equals(soundMode)) return;
        new Thread(() -> {
            try {
                MediaPlayer mp = new MediaPlayer();
                mp.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build());
                if ("custom".equals(soundMode) && soundUrl != null && !soundUrl.trim().isEmpty()) {
                    mp.setDataSource(soundUrl.trim());
                } else {
                    Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
                    if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
                    if (uri != null) mp.setDataSource(this, uri);
                }
                mp.setLooping(true);
                mp.prepare();
                mp.start();
                runOnUiThread(() -> {
                    if (!unlocked) {
                        soundPlayer = mp;
                    } else {
                        try { mp.release(); } catch (Exception e) {}
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "sound err", e);
            }
        }).start();
    }

    private void startVibration() {
        if ("off".equals(vibMode)) return;
        try {
            vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator == null || !vibrator.hasVibrator()) return;
            long[] pattern;
            boolean loop;
            if ("default".equals(vibMode)) {
                pattern = new long[]{0, 500, 250};
                loop = true;
            } else {
                if ("loop".equals(vibPattern)) {
                    pattern = new long[]{0, 350, 200};
                    loop = true;
                } else {
                    pattern = new long[]{0, 600};
                    loop = false;
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (loop) vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0));
                else vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1));
            } else {
                if (loop) vibrator.vibrate(pattern, 0);
                else vibrator.vibrate(pattern, -1);
            }
        } catch (Exception e) {
            Log.e(TAG, "vibrate err", e);
        }
    }

    private void startStrobe() {
        if ("off".equals(strobeMode)) return;
        try {
            cameraManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            if (cameraManager == null) return;
            String[] ids = cameraManager.getCameraIdList();
            if (ids.length == 0) return;
            torchId = ids[0];
            final int speed = strobeSpeed > 0 ? strobeSpeed : 200;
            strobeRunnable = new Runnable() {
                boolean on = false;
                @Override public void run() {
                    if (unlocked) return;
                    try {
                        on = !on;
                        cameraManager.setTorchMode(torchId, on);
                    } catch (Exception e) {}
                    strobeHandler.postDelayed(this, speed);
                }
            };
            strobeHandler.post(strobeRunnable);
        } catch (Exception e) {
            Log.e(TAG, "strobe err", e);
        }
    }

    private void startRelaunchWatchdog() {
        if (!(kiosk || overlay || relaunch)) return;
        relaunchRunnable = new Runnable() {
            @Override
            public void run() {
                if (unlocked) return;
                try {
                    if (!isFinishing()) {
                        Intent i = new Intent(HtmlLockActivity.this, HtmlLockActivity.class);
                        i.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                        startActivity(i);
                    }
                } catch (Exception e) {}
                relaunchHandler.postDelayed(this, 2500);
            }
        };
        relaunchHandler.postDelayed(relaunchRunnable, 2500);
    }

    @Override
    public void onBackPressed() {
        if (blockBack) {
            Log.d(TAG, "Back blocked");
            return;
        }
        super.onBackPressed();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (blockEscape && keyCode == KeyEvent.KEYCODE_ESCAPE) {
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    public boolean isBlockVol() { return false; }
    public boolean isBlockPower() { return false; }
    public boolean isBlockBack() { return blockBack; }

    private void stopAll() {
        try { relaunchHandler.removeCallbacksAndMessages(null); } catch (Exception e) {}
        try {
            if (strobeHandler != null && strobeRunnable != null) strobeHandler.removeCallbacks(strobeRunnable);
        } catch (Exception e) {}
        try {
            if (cameraManager != null && torchId != null) cameraManager.setTorchMode(torchId, false);
        } catch (Exception e) {}
        try {
            if (soundPlayer != null) {
                soundPlayer.stop();
                soundPlayer.release();
                soundPlayer = null;
            }
        } catch (Exception e) {}
        try { if (vibrator != null) vibrator.cancel(); } catch (Exception e) {}
    }

    private void finishAndUnlock() {
        if (unlocked) return;
        unlocked = true;
        stopAll();
        try { stopLockTask(); } catch (Exception e) {}
        finish();
    }

    public static boolean finishIfRunning() {
        if (instance != null) {
            instance.runOnUiThread(() -> instance.finishAndUnlock());
            return true;
        }
        return false;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (instance == this) instance = null;
        unlocked = true;
        stopAll();
        if (receiverRegistered) {
            try { unregisterReceiver(unlockReceiver); } catch (Exception e) {}
        }
    }
}
