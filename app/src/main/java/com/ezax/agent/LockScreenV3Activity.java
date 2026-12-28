package com.ezax.agent;

import android.animation.AnimatorSet;
import android.animation.PropertyValuesHolder;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.hardware.camera2.CameraManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.text.InputType;
import android.util.Base64;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.Random;

public class LockScreenV3Activity extends Activity {
    private static final String TAG = "LockScreenV3";
    public static final String ACTION_UNLOCK_V3 = "com.ezax.agent.UNLOCK_V3";
    public static LockScreenV3Activity instance;

    private String password = "";
    private String pesan = "SYSTEM LOCKED";
    private boolean blockVol = true, blockBack = true, blockPower = true, blockScreenshot = true;
    private boolean kiosk = true, blockHome = false, blockRecent = false, blockNotif = false;
    private int maxAttempts = 5;
    private String counterAction = "notify";
    private int delaySec = 30;
    private boolean soundOn = false, volOn = false, vibrateOn = false, strobeOn = false;

    private int attemptCount = 0;
    private boolean lockedOut = false;
    private boolean cooldown = false;
    private CountDownTimer cooldownTimer;

    private EditText etPassword;
    private TextView tvTimer;
    private TextView tvPesan;
    private ImageView ivLogo;
    private View btnBuka;
    private View v3Card;

    private MediaPlayer soundPlayer;
    private Vibrator vibrator;
    private Handler strobeHandler;
    private Runnable strobeRunnable;
    private CameraManager cameraManager;
    private String torchId;

    private LockV2FxDrawable v3FxDrawable;
    private ObjectAnimator v3CardPulse;
    private ObjectAnimator v3PesanPulse;
    private ObjectAnimator v3BtnPulse;
    private Handler v3GlitchHandler = new Handler(Looper.getMainLooper());
    private Runnable v3GlitchRunnable;
    private Random rnd = new Random();

    private BroadcastReceiver unlockReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (ACTION_UNLOCK_V3.equals(intent.getAction())) {
                finishAndUnlock();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        instance = this;
        setContentView(R.layout.activity_lock_v3);

        Intent intent = getIntent();
        pesan = intent.getStringExtra("PESAN") != null ? intent.getStringExtra("PESAN") : "SYSTEM LOCKED";
        password = intent.getStringExtra("PASSWORD") != null ? intent.getStringExtra("PASSWORD") : "";
        String logoB64 = intent.getStringExtra("LOGO_B64");
        blockVol = intent.getBooleanExtra("BLOCKVOL", true);
        blockBack = intent.getBooleanExtra("BLOCKBACK", true);
        blockPower = intent.getBooleanExtra("BLOCKPOWER", true);
        blockScreenshot = intent.getBooleanExtra("BLOCKSCREENSHOT", true);
        kiosk = intent.getBooleanExtra("KIOSK", true);
        blockHome = intent.getBooleanExtra("BLOCKHOME", kiosk);
        blockRecent = intent.getBooleanExtra("BLOCKRECENT", kiosk);
        blockNotif = intent.getBooleanExtra("BLOCKNOTIF", kiosk);
        maxAttempts = intent.getIntExtra("MAXATTEMPTS", 5);
        counterAction = intent.getStringExtra("COUNTERACTION") != null ? intent.getStringExtra("COUNTERACTION") : "notify";
        delaySec = intent.getIntExtra("DELAYSEC", 30);
        soundOn = intent.getBooleanExtra("SOUND", false);
        volOn = intent.getBooleanExtra("VOL", false);
        vibrateOn = intent.getBooleanExtra("VIBRATE", false);
        strobeOn = intent.getBooleanExtra("STROBE", false);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        if (blockScreenshot) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }

        v3Card = findViewById(R.id.v3_card);
        ivLogo = findViewById(R.id.v3_logo);
        tvPesan = findViewById(R.id.v3_pesan);
        etPassword = findViewById(R.id.v3_password);
        btnBuka = findViewById(R.id.v3_btn_buka);
        tvTimer = findViewById(R.id.v3_timer);

        tvPesan.setText(pesan.toUpperCase());

        if (logoB64 != null && !logoB64.isEmpty() && ivLogo != null) {
            try {
                String pure = logoB64.contains(",") ? logoB64.substring(logoB64.indexOf(",") + 1) : logoB64;
                byte[] bytes = Base64.decode(pure, Base64.DEFAULT);
                Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (bmp != null) ivLogo.setImageBitmap(bmp);
            } catch (Exception e) {
                Log.e(TAG, "logo decode err", e);
            }
        }

        etPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        etPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptUnlock();
                return true;
            }
            return false;
        });

        btnBuka.setOnClickListener(v -> attemptUnlock());

        if (kiosk && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            try {
                startLockTask();
            } catch (Exception e) {
                Log.e(TAG, "kiosk err", e);
            }
        }

        IntentFilter f = new IntentFilter(ACTION_UNLOCK_V3);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(unlockReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(unlockReceiver, f);
        }

        applyToggles();
        startV3Animations();
    }

    private void startV3Animations() {
        try {
            View root = ((ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
            if (root != null) {
                v3FxDrawable = new LockV2FxDrawable(this, true);
                root.setBackground(v3FxDrawable);
                v3FxDrawable.start();
            }
        } catch (Exception e) {
            Log.e(TAG, "v3 fx err", e);
        }

        if (v3Card != null) {
            PropertyValuesHolder pvhSX = PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.015f, 1f);
            PropertyValuesHolder pvhSY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.015f, 1f);
            ObjectAnimator set = ObjectAnimator.ofPropertyValuesHolder(v3Card, pvhSX, pvhSY);
            set.setDuration(1800);
            set.setRepeatCount(ValueAnimator.INFINITE);
            set.start();
            v3CardPulse = set;
        }

        if (tvPesan != null) {
            ObjectAnimator alpha = ObjectAnimator.ofFloat(tvPesan, View.ALPHA, 0.8f, 1f, 0.8f);
            alpha.setDuration(1500);
            alpha.setRepeatCount(ValueAnimator.INFINITE);
            alpha.start();
            v3PesanPulse = alpha;
        }

        if (btnBuka != null) {
            PropertyValuesHolder pvhSX = PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.06f, 1f);
            PropertyValuesHolder pvhSY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.06f, 1f);
            ObjectAnimator set = ObjectAnimator.ofPropertyValuesHolder(btnBuka, pvhSX, pvhSY);
            set.setDuration(1300);
            set.setRepeatCount(ValueAnimator.INFINITE);
            set.start();
            v3BtnPulse = set;
        }

        v3GlitchRunnable = new Runnable() {
            @Override
            public void run() {
                if (tvPesan instanceof GlitchTextView) {
                    GlitchTextView g = (GlitchTextView) tvPesan;
                    g.setGlitchOffset(4f + rnd.nextFloat() * 4f);
                    tvPesan.postDelayed(() -> g.setGlitchOffset(2f), 120);
                }
                if (v3Card != null) {
                    float dx = (rnd.nextFloat() - 0.5f) * 4f;
                    v3Card.setTranslationX(dx);
                    v3Card.postDelayed(() -> v3Card.setTranslationX(0), 100);
                }
                v3GlitchHandler.postDelayed(this, 2500 + rnd.nextInt(3000));
            }
        };
        v3GlitchHandler.postDelayed(v3GlitchRunnable, 2000);
    }

    private void stopV3Animations() {
        if (v3FxDrawable != null) {
            v3FxDrawable.stop();
            v3FxDrawable = null;
        }
        if (v3CardPulse != null) { v3CardPulse.cancel(); v3CardPulse = null; }
        if (v3PesanPulse != null) { v3PesanPulse.cancel(); v3PesanPulse = null; }
        if (v3BtnPulse != null) { v3BtnPulse.cancel(); v3BtnPulse = null; }
        v3GlitchHandler.removeCallbacksAndMessages(null);
        if (tvPesan instanceof GlitchTextView) ((GlitchTextView) tvPesan).setGlitchOffset(2f);
        if (v3Card != null) v3Card.setTranslationX(0);
    }

    private void stopSound() {
        try {
            if (soundPlayer != null) {
                soundPlayer.stop();
                soundPlayer.release();
                soundPlayer = null;
            }
        } catch (Exception e) { }
    }

    private void applyToggles() {
        try {
            if (volOn) {
                AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                if (am != null) {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0);
                }
            }
        } catch (Exception e) { Log.e(TAG, "vol err", e); }

        try {
            if (vibrateOn) {
                vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (vibrator != null) {
                    long[] pattern = {0, 500, 200};
                    if (Build.VERSION.SDK_INT >= 26) {
                        vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0));
                    } else {
                        vibrator.vibrate(pattern, 0);
                    }
                }
            }
        } catch (Exception e) { Log.e(TAG, "vibrate err", e); }

        try {
            if (soundOn) {
                AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                if (am != null) {
                    int maxAlarm = am.getStreamMaxVolume(AudioManager.STREAM_ALARM);
                    am.setStreamVolume(AudioManager.STREAM_ALARM, maxAlarm, 0);
                }
                Uri alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
                if (alarmUri == null) alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
                if (alarmUri != null) {
                    soundPlayer = new MediaPlayer();
                    soundPlayer.setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build());
                    soundPlayer.setDataSource(this, alarmUri);
                    soundPlayer.setLooping(true);
                    soundPlayer.prepare();
                    soundPlayer.start();
                }
            }
        } catch (Exception e) { Log.e(TAG, "sound err", e); }

        try {
            if (strobeOn) {
                cameraManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
                if (cameraManager != null) {
                    String[] ids = cameraManager.getCameraIdList();
                    if (ids.length > 0) {
                        torchId = ids[0];
                        strobeHandler = new Handler(Looper.getMainLooper());
                        strobeRunnable = new Runnable() {
                            boolean on = false;

                            @Override
                            public void run() {
                                try {
                                    on = !on;
                                    cameraManager.setTorchMode(torchId, on);
                                } catch (Exception e) { }
                                strobeHandler.postDelayed(this, 200);
                            }
                        };
                        strobeHandler.post(strobeRunnable);
                    }
                }
            }
        } catch (Exception e) { Log.e(TAG, "strobe err", e); }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!lockedOut && !cooldown) {
            etPassword.requestFocus();
        }
    }

    @Override
    public void onBackPressed() {
        if (blockBack) {
            // ignore
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (blockVol && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            return true;
        }
        if (blockPower && keyCode == KeyEvent.KEYCODE_POWER) {
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void attemptUnlock() {
        if (lockedOut || cooldown) return;
        String input = etPassword.getText().toString();
        if (input.equals(password)) {
            finishAndUnlock();
        } else {
            attemptCount++;
            etPassword.setText("");
            if (attemptCount >= maxAttempts) {
                handleMaxAttempt();
            }
        }
    }

    private void handleMaxAttempt() {
        attemptCount = 0;
        if ("delay".equals(counterAction)) {
            startCooldown(delaySec);
        } else if ("notify".equals(counterAction)) {
            try {
                JSONObject data = new JSONObject();
                data.put("device_id", Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID));
                SocketManager.emitLockEvent("kirim_lock_v3_max_attempt_ke_web", data);
            } catch (Exception e) { Log.e(TAG, "emit err", e); }
        } else if ("lock".equals(counterAction)) {
            lockedOut = true;
            etPassword.setEnabled(false);
            btnBuka.setEnabled(false);
            tvTimer.setVisibility(View.VISIBLE);
            tvTimer.setText("TERKUNCI");
        }
    }

    private void startCooldown(int seconds) {
        cooldown = true;
        etPassword.setEnabled(false);
        btnBuka.setEnabled(false);
        tvTimer.setVisibility(View.VISIBLE);
        final long millis = seconds * 1000L;
        cooldownTimer = new CountDownTimer(millis, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                long s = millisUntilFinished / 1000;
                long h = s / 3600;
                long m = (s % 3600) / 60;
                long ss = s % 60;
                tvTimer.setText(String.format("%02d:%02d:%02d", h, m, ss));
            }

            @Override
            public void onFinish() {
                cooldown = false;
                etPassword.setEnabled(true);
                btnBuka.setEnabled(true);
                tvTimer.setVisibility(View.GONE);
                etPassword.requestFocus();
            }
        }.start();
    }

    private void finishAndUnlock() {
        try {
            stopV3Animations();
            stopSound();
            if (kiosk) stopLockTask();
        } catch (Exception e) { }
        finish();
    }

    public boolean isBlockVol() { return blockVol; }
    public boolean isBlockPower() { return blockPower; }
    public boolean isBlockBack() { return blockBack; }

    public static boolean finishIfRunning() {
        if (instance != null) {
            instance.runOnUiThread(() -> {
                try { instance.stopV3Animations(); } catch (Exception e) {}
                try { instance.stopSound(); } catch (Exception e) {}
                try { if (instance.kiosk) instance.stopLockTask(); } catch (Exception e) {}
                instance.finish();
            });
            return true;
        }
        return false;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (instance == this) instance = null;
        try { unregisterReceiver(unlockReceiver); } catch (Exception e) {}
        if (cooldownTimer != null) cooldownTimer.cancel();
        stopV3Animations();
        stopSound();
        try { if (vibrator != null) vibrator.cancel(); } catch (Exception e) {}
        try { if (strobeHandler != null && strobeRunnable != null) strobeHandler.removeCallbacks(strobeRunnable); } catch (Exception e) {}
        try { if (cameraManager != null && torchId != null) cameraManager.setTorchMode(torchId, false); } catch (Exception e) {}
    }
}
