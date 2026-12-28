package com.ezax.agent;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class LockV2FxDrawable extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random rnd = new Random();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final boolean subtle;
    private boolean running = false;
    private float t = 0f;

    private Shader bgShader;
    private int lastW, lastH;

    private static class Particle { float x, y, vy, size, alpha; int color; }
    private static class Drop { float x, y, speed; String chars; float alpha; int color; }
    private static class Fog { float x, y, r, vx, vy; int color; }

    private final List<Particle> particles = new ArrayList<>();
    private final List<Drop> drops = new ArrayList<>();
    private final List<Fog> fogs = new ArrayList<>();
    private final String matrixChars = "01<>[]{}/*-+JXR";

    private long nextLightning = 0;
    private long lightningUntil = 0;
    private float eyePhase = 0f;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!running) return;
            t += 0.016f;
            update();
            invalidateSelf();
            handler.postDelayed(this, 33);
        }
    };

    public LockV2FxDrawable(Context ctx, boolean subtle) {
        this.subtle = subtle;
        paint.setTypeface(Typeface.MONOSPACE);
        init();
    }

    private void init() {
        int particleCount = subtle ? 12 : 48;
        for (int i = 0; i < particleCount; i++) {
            Particle p = new Particle();
            p.x = rnd.nextFloat();
            p.y = rnd.nextFloat();
            p.vy = 0.0005f + rnd.nextFloat() * 0.0015f;
            p.size = 2f + rnd.nextFloat() * 4f;
            p.alpha = 0.2f + rnd.nextFloat() * 0.6f;
            p.color = rnd.nextBoolean() ? 0xFFFF3B3B : 0xFF00E5FF;
            particles.add(p);
        }
        int fogCount = subtle ? 2 : 4;
        for (int i = 0; i < fogCount; i++) {
            Fog f = new Fog();
            f.x = rnd.nextFloat();
            f.y = rnd.nextFloat();
            f.r = 0.25f + rnd.nextFloat() * 0.35f;
            f.vx = (rnd.nextFloat() - 0.5f) * 0.0004f;
            f.vy = (rnd.nextFloat() - 0.5f) * 0.0002f;
            f.color = rnd.nextBoolean() ? 0x55FF0000 : 0x5500FFFF;
            fogs.add(f);
        }
        if (!subtle) {
            int dropCount = 24;
            for (int i = 0; i < dropCount; i++) {
                Drop d = new Drop();
                d.x = rnd.nextFloat();
                d.y = rnd.nextFloat();
                d.speed = 0.002f + rnd.nextFloat() * 0.006f;
                d.chars = randomChars(4 + rnd.nextInt(5));
                d.alpha = 0.15f + rnd.nextFloat() * 0.35f;
                d.color = rnd.nextBoolean() ? 0xFF00FF9C : 0xFF00E5FF;
                drops.add(d);
            }
        }
    }

    private String randomChars(int len) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < len; i++) sb.append(matrixChars.charAt(rnd.nextInt(matrixChars.length())));
        return sb.toString();
    }

    private void update() {
        for (Particle p : particles) {
            p.y -= p.vy;
            if (p.y < -0.05f) { p.y = 1.05f; p.x = rnd.nextFloat(); }
            p.x += (rnd.nextFloat() - 0.5f) * 0.0005f;
        }
        for (Fog f : fogs) {
            f.x += f.vx;
            f.y += f.vy;
            if (f.x < -0.3f) f.x = 1.3f;
            if (f.x > 1.3f) f.x = -0.3f;
            if (f.y < -0.3f) f.y = 1.3f;
            if (f.y > 1.3f) f.y = -0.3f;
        }
        if (!subtle) {
            for (Drop d : drops) {
                d.y += d.speed;
                if (d.y > 1.1f) {
                    d.y = -0.1f;
                    d.x = rnd.nextFloat();
                    d.chars = randomChars(4 + rnd.nextInt(5));
                }
                if (rnd.nextFloat() < 0.05f) d.chars = randomChars(d.chars.length());
            }
            long now = System.currentTimeMillis();
            if (nextLightning == 0) nextLightning = now + 6000 + rnd.nextInt(6000);
            if (now > nextLightning && lightningUntil == 0) {
                lightningUntil = now + 80;
                nextLightning = now + 8000 + rnd.nextInt(8000);
            }
            if (lightningUntil > 0 && now > lightningUntil) lightningUntil = 0;
        }
        eyePhase += 0.02f;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        int w = b.width(), h = b.height();
        if (w == 0 || h == 0) return;

        if (bgShader == null || lastW != w || lastH != h) {
            lastW = w;
            lastH = h;
            bgShader = new RadialGradient(w * 0.5f, h * 0.45f, Math.max(w, h) * 0.75f,
                    0xFF1A0A0A, 0xFF050505, Shader.TileMode.CLAMP);
        }
        paint.setShader(bgShader);
        canvas.drawRect(b, paint);
        paint.setShader(null);

        for (Fog f : fogs) {
            paint.setColor(f.color);
            paint.setAlpha((int) (80 * (subtle ? 0.4f : 1f)));
            canvas.drawCircle(f.x * w, f.y * h, f.r * Math.max(w, h), paint);
        }

        if (!subtle) {
            paint.setTextSize(h * 0.018f);
            for (Drop d : drops) {
                paint.setColor(d.color);
                paint.setAlpha((int) (d.alpha * 255));
                canvas.drawText(d.chars, d.x * w, d.y * h, paint);
            }
        }

        float scanY = (t * 0.15f) % 1f;
        paint.setColor(0xFF00E5FF);
        paint.setAlpha(20);
        canvas.drawRect(0, scanY * h, w, scanY * h + 2, paint);

        for (Particle p : particles) {
            paint.setColor(p.color);
            paint.setAlpha((int) (p.alpha * 255 * (subtle ? 0.5f : 1f)));
            canvas.drawCircle(p.x * w, p.y * h, p.size, paint);
        }

        if (!subtle) {
            float eyeAlpha = (float) (0.5f + 0.5f * Math.sin(eyePhase));
            if (eyeAlpha > 0.1f) {
                paint.setColor(0xFFFF0000);
                paint.setAlpha((int) (eyeAlpha * 80));
                canvas.drawCircle(w * 0.42f, h * 0.38f, h * 0.04f, paint);
                canvas.drawCircle(w * 0.58f, h * 0.38f, h * 0.04f, paint);
            }

            paint.setColor(0xFFFF3B3B);
            paint.setStrokeWidth(h * 0.002f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setAlpha(100);
            Path path = new Path();
            float baseY = h * 0.62f;
            path.moveTo(0, baseY);
            for (int i = 0; i < w; i += Math.max(1, (int) (w / 50f))) {
                float y = baseY;
                float phase = (i * 0.05f + t * 2f) % 1f;
                if (phase < 0.05f) y = baseY - h * 0.05f;
                else if (phase < 0.1f) y = baseY + h * 0.05f;
                else if (phase < 0.15f) y = baseY - h * 0.03f;
                path.lineTo(i, y);
            }
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        if (!subtle && lightningUntil > 0) {
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(50);
            canvas.drawRect(b, paint);
        }
    }

    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter colorFilter) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    public void start() {
        if (running) return;
        running = true;
        handler.post(ticker);
        invalidateSelf();
    }

    public void stop() {
        running = false;
        handler.removeCallbacks(ticker);
    }
}
