package com.ezax.agent;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class LockScreenActivity extends Activity {
    private static final String TAG = "JXR_LOCK";
    private static final String LOG_FILE = "/sdcard/jxr_debug.log";

    private TextView tvPesan, tvTimer, tvPinDisplay, tvModeLabel, tvPinLabel, tvTitle;
    private View warningIcon, keypad;

    private StringBuilder inputPin = new StringBuilder();
    private String correctPin = "123456";
    private long timerDuration = 0;
    private CountDownTimer countDownTimer;
    private boolean isGetarActive = false;
    private String mode = "permanen";
    private int attemptCount = 0;
    private int maxPinLength = 6;
    private String deviceId = "";

    private MediaPlayer mediaPlayer;
    private Vibrator vibrator;
    private boolean receiverRegistered = false;

    private void writeLog(String msg) {
        try {
            String time = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
            FileWriter fw = new FileWriter(LOG_FILE, true);
            fw.write("[" + time + "] [LOCKSCREEN] " + msg + "\n");
            fw.close();
        } catch (Exception e) { }
    }

    private BroadcastReceiver unlockReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d(TAG, "UNLOCK_SCREEN_ACTION received");
            writeLog("unlockReceiver -> unlockScreen");
            unlockScreen();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        writeLog("========== onCreate START ==========");
        Log.d(TAG, "========== onCreate START ==========");
        Toast.makeText(this, "[LOCK] Activity started!", Toast.LENGTH_LONG).show();

        try {
            setContentView(R.layout.activity_lock);
            writeLog("setContentView OK");
        } catch (Throwable e) {
            String err = e.getClass().getSimpleName() + " | " + e.getMessage();
            writeLog("setContentView FAIL: " + err);
            StringBuilder sb = new StringBuilder();
            for (StackTraceElement el : e.getStackTrace()) {
                sb.append("  at ").append(el.toString()).append("\n");
                if (sb.length() > 800) break;
            }
            writeLog("Stack:\n" + sb.toString());
            Toast.makeText(this, "[LOCK] FAIL: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        try {
            startLockTask();
            writeLog("startLockTask OK");
        } catch (Throwable e) {
            writeLog("startLockTask FAIL (skip): " + e.getMessage());
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(unlockReceiver, new IntentFilter("UNLOCK_SCREEN_ACTION"), Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(unlockReceiver, new IntentFilter("UNLOCK_SCREEN_ACTION"));
            }
            receiverRegistered = true;
            writeLog("registerReceiver OK");
        } catch (Throwable e) {
            writeLog("registerReceiver FAIL: " + e.getMessage());
        }

        try {
            tvPesan = findViewById(R.id.tv_pesan);
            tvTimer = findViewById(R.id.tv_timer);
            tvPinDisplay = findViewById(R.id.tv_pin_display);
            tvModeLabel = findViewById(R.id.tv_mode_label);
            tvPinLabel = findViewById(R.id.tv_pin_label);
            tvTitle = findViewById(R.id.tv_title);
            warningIcon = findViewById(R.id.warning_icon);
            keypad = findViewById(R.id.keypad);
            writeLog("findViewById OK");
        } catch (Throwable e) {
            writeLog("findViewById FAIL: " + e.getMessage());
        }

        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);

        try {
            if (getIntent().hasExtra("PESAN")) {
                String pesan = getIntent().getStringExtra("PESAN");
                if (tvPesan != null) tvPesan.setText(pesan);
            }
            if (getIntent().hasExtra("PIN")) {
                correctPin = getIntent().getStringExtra("PIN").trim();
                if (correctPin.isEmpty()) correctPin = "123456";
            }
            if (getIntent().hasExtra("TIMER")) timerDuration = getIntent().getLongExtra("TIMER", 0);
            if (getIntent().hasExtra("DEVICE_ID")) {
                deviceId = getIntent().getStringExtra("DEVICE_ID");
            } else {
                try {
                    deviceId = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);
                } catch (Exception e) { deviceId = ""; }
            }
            if (getIntent().hasExtra("MODE")) {
                mode = getIntent().getStringExtra("MODE");
            } else {
                mode = timerDuration > 0 ? "timer" : "permanen";
            }
            maxPinLength = correctPin.length();
            writeLog("Intent parsed: mode=" + mode + " timer=" + timerDuration + " pinlen=" + maxPinLength);
        } catch (Throwable e) {
            writeLog("Intent parse FAIL: " + e.getMessage());
        }

        String suara = getIntent().getStringExtra("SUARA");
        String getar = getIntent().getStringExtra("GETAR");
        String volume = getIntent().getStringExtra("VOLUME");

        if ("1".equals(volume)) setVolumeMax();
        if ("1".equals(getar)) { isGetarActive = true; getarSekali(); }
        if (suara != null && suara.equals("horor")) putarSuaraHoror();

        try {
            setupMode();
            writeLog("setupMode OK — mode=" + mode);
        } catch (Throwable e) {
            writeLog("setupMode FAIL: " + e.getClass().getSimpleName() + " | " + e.getMessage());
            StringBuilder sb = new StringBuilder();
            for (StackTraceElement el : e.getStackTrace()) {
                sb.append("  at ").append(el.toString()).append("\n");
                if (sb.length() > 800) break;
            }
            writeLog("Stack:\n" + sb.toString());
        }

        writeLog("========== onCreate END ==========");
    }

    private void setupMode() {
        if (tvTimer != null) tvTimer.setVisibility(View.GONE);
        if (tvPinDisplay != null) tvPinDisplay.setVisibility(View.GONE);
        if (tvPinLabel != null) tvPinLabel.setVisibility(View.GONE);
        if (keypad != null) keypad.setVisibility(View.GONE);
        if (tvModeLabel != null) tvModeLabel.setVisibility(View.GONE);

        if ("permanen".equals(mode)) {
            if (tvModeLabel != null) tvModeLabel.setVisibility(View.VISIBLE);
        } else if ("pin".equals(mode)) {
            if (tvPinLabel != null) tvPinLabel.setVisibility(View.VISIBLE);
            if (tvPinDisplay != null) tvPinDisplay.setVisibility(View.VISIBLE);
            if (keypad != null) keypad.setVisibility(View.VISIBLE);
            updatePinDisplay();
            setupKeypad();
        } else if ("timer".equals(mode)) {
            if (tvTimer != null) tvTimer.setVisibility(View.VISIBLE);
            startTimer();
        }
    }

    private void setVolumeMax() {
        try {
            AudioManager audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (audioManager != null) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0);
            }
        } catch (Exception e) { Log.e(TAG, "setVolumeMax", e); }
    }

    private void putarSuaraHoror() {
        try {
            mediaPlayer = MediaPlayer.create(this, R.raw.suara_horor);
            if (mediaPlayer != null) { mediaPlayer.setLooping(false); mediaPlayer.start(); }
        } catch (Exception e) { Log.e(TAG, "putarSuaraHoror", e); }
    }

    private void getarSekali() {
        try {
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    vibrator.vibrate(500);
                }
            }
        } catch (Exception e) { Log.e(TAG, "getarSekali", e); }
    }

    private void setupKeypad() {
        int[] btnIds = {R.id.btn_0, R.id.btn_1, R.id.btn_2, R.id.btn_3, R.id.btn_4, R.id.btn_5, R.id.btn_6, R.id.btn_7, R.id.btn_8, R.id.btn_9};
        for (int i = 0; i < btnIds.length; i++) {
            final String number = String.valueOf(i);
            View btn = findViewById(btnIds[i]);
            if (btn != null) {
                btn.setOnClickListener(v -> {
                    if (inputPin.length() < maxPinLength) {
                        inputPin.append(number);
                        updatePinDisplay();
                        checkPin();
                    }
                });
            }
        }
        View btnDel = findViewById(R.id.btn_del);
        if (btnDel != null) {
            btnDel.setOnClickListener(v -> {
                if (inputPin.length() > 0) {
                    inputPin.deleteCharAt(inputPin.length() - 1);
                    updatePinDisplay();
                }
            });
        }
    }

    private void updatePinDisplay() {
        if (tvPinDisplay == null) return;
        StringBuilder display = new StringBuilder();
        for (int i = 0; i < maxPinLength; i++) {
            if (i < inputPin.length()) {
                display.append("*");
            } else {
                display.append("_");
            }
            if (i < maxPinLength - 1) display.append(" ");
        }
        tvPinDisplay.setText(display.toString());
    }

    private void checkPin() {
        if (inputPin.length() == maxPinLength) {
            if (inputPin.toString().equals(correctPin)) {
                writeLog("PIN correct — unlock");
                emitLockEvent("kirim_lock_unlocked_ke_web", 0);
                unlockScreen();
            } else {
                attemptCount++;
                writeLog("PIN wrong attempt #" + attemptCount);
                if (isGetarActive) getarSekali();
                emitLockEvent("kirim_lock_wrong_pin_ke_web", attemptCount);
                inputPin.setLength(0);
                updatePinDisplay();
            }
        }
    }

    private void emitLockEvent(String eventName, int attempts) {
        try {
            JSONObject data = new JSONObject();
            data.put("device_id", deviceId);
            data.put("attempts", attempts);
            SocketManager.emitLockEvent(eventName, data);
        } catch (Exception e) { Log.e(TAG, "emitLockEvent", e); }
    }

    private void startTimer() {
        countDownTimer = new CountDownTimer(timerDuration * 1000, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                long totalSeconds = millisUntilFinished / 1000;
                long days = totalSeconds / 86400;
                long hours = (totalSeconds % 86400) / 3600;
                long minutes = (totalSeconds % 3600) / 60;
                long seconds = totalSeconds % 60;
                if (tvTimer != null) {
                    tvTimer.setText(String.format("%02d:%02d:%02d:%02d", days, hours, minutes, seconds));
                }
            }
            @Override
            public void onFinish() {
                if (tvTimer != null) tvTimer.setText("00:00:00:00");
                writeLog("Timer expired — unlock");
                emitLockEvent("kirim_lock_timer_expired_ke_web", 0);
                unlockScreen();
            }
        }.start();
    }

    private void unlockScreen() {
        writeLog("unlockScreen called");
        try {
            if (countDownTimer != null) countDownTimer.cancel();
            if (mediaPlayer != null) {
                mediaPlayer.release();
                mediaPlayer = null;
            }
            try { stopLockTask(); } catch (Exception e) { }
            finishAndRemoveTask();
        } catch (Exception e) {
            writeLog("unlockScreen error: " + e.getMessage());
        }
    }

    @Override
    public void onBackPressed() {
        writeLog("Back button blocked");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        writeLog("onDestroy");
        if (countDownTimer != null) countDownTimer.cancel();
        if (mediaPlayer != null) mediaPlayer.release();
        if (receiverRegistered) {
            try { unregisterReceiver(unlockReceiver); } catch (Exception e) { }
        }
    }
}
