package com.ezax.agent;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class LockV2GreenFxDrawable extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random rnd = new Random(11);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final boolean splashMode;
    private boolean running = false;
    private float t = 0f;

    private static class Particle { float x, y, vy, size, alpha; }
    private static class Node { float x, y; }

    private final List<Particle> particles = new ArrayList<>();
    private final List<Path> hexPaths = new ArrayList<>();
    private final List<Node> hexNodes = new ArrayList<>();

    private int lastW, lastH;
    private Shader washShader;
    private Shader topGlowShader;
    private Shader splashHazeShader;
    private long nextLightning = 0, lightningUntil = 0;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!running) return;
            t += 0.016f;
            update();
            invalidateSelf();
            handler.postDelayed(this, 33);
        }
    };

    public LockV2GreenFxDrawable(boolean splashMode) {
        this.splashMode = splashMode;
        int count = splashMode ? 6 : 5;
        for (int i = 0; i < count; i++) {
            Particle p = new Particle();
            p.x = rnd.nextFloat();
            p.y = rnd.nextFloat();
            p.vy = 0.0004f + rnd.nextFloat() * 0.0010f;
            p.size = 1.2f + rnd.nextFloat() * 1.8f;
            p.alpha = 0.10f + rnd.nextFloat() * 0.22f;
            particles.add(p);
        }
    }

    private void buildHexGrid(int w, int h) {
        hexPaths.clear();
        hexNodes.clear();
        float R = Math.min(w, h) * 0.24f;
        float dx = R * 1.5f;
        float dy = (float) (Math.sqrt(3) * R);
        int cols = (int) (w / dx) + 4;
        int rows = (int) (h / dy) + 4;
        for (int row = -2; row <= rows; row++) {
            for (int col = -2; col <= cols; col++) {
                float cx = col * dx;
                float cy = row * dy + ((col % 2 == 0) ? 0f : dy / 2f);
                Path p = new Path();
                for (int i = 0; i < 6; i++) {
                    double angle = Math.toRadians(60 * i);
                    float x = cx + R * (float) Math.cos(angle);
                    float y = cy + R * (float) Math.sin(angle);
                    if (i == 0) p.moveTo(x, y);
                    else p.lineTo(x, y);
                    hexNodes.add(newNode(x, y));
                }
                p.close();
                hexPaths.add(p);
            }
        }
    }

    private Node newNode(float x, float y) {
        Node n = new Node();
        n.x = x;
        n.y = y;
        return n;
    }

    private void update() {
        for (Particle p : particles) {
            p.y -= p.vy;
            if (p.y < -0.05f) {
                p.y = 1.05f;
                p.x = rnd.nextFloat();
            }
        }
        if (!splashMode) {
            long now = System.currentTimeMillis();
            if (nextLightning == 0) nextLightning = now + 9000 + rnd.nextInt(9000);
            if (now > nextLightning && lightningUntil == 0) {
                lightningUntil = now + 70;
                nextLightning = now + 12000 + rnd.nextInt(9000);
            }
            if (lightningUntil > 0 && now > lightningUntil) lightningUntil = 0;
        }
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        int w = b.width(), h = b.height();
        if (w == 0 || h == 0) return;

        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF030504);
        canvas.drawRect(b, paint);

        float pulse = (float) (0.5f + 0.5f * Math.sin(t * 1.4f));

        if (splashMode) {
            if (splashHazeShader == null || lastW != w || lastH != h) {
                lastW = w;
                lastH = h;
                splashHazeShader = new RadialGradient(
                        w * 0.5f, h * 0.34f, Math.max(w, h) * 0.45f,
                        new int[]{0x8822FF88, 0x3322FF88, 0x00000000},
                        new float[]{0f, 0.45f, 1f},
                        Shader.TileMode.CLAMP);
            }
            paint.setShader(splashHazeShader);
            paint.setAlpha((int) (110 + 90 * pulse));
            canvas.drawCircle(w * 0.5f, h * 0.34f, Math.max(w, h) * 0.45f, paint);
            paint.setAlpha(255);
            paint.setShader(null);
            for (Particle p : particles) {
                paint.setColor(0xFF22FF88);
                paint.setAlpha((int) (p.alpha * 200));
                canvas.drawCircle(p.x * w, p.y * h, p.size, paint);
            }
            return;
        }

        if (washShader == null || lastW != w || lastH != h) {
            lastW = w;
            lastH = h;
            buildHexGrid(w, h);
            washShader = new RadialGradient(
                    w * 0.5f, h * 0.28f, Math.max(w, h) * 0.95f,
                    new int[]{0xFF0E3B26, 0xFF082418, 0xFF020604},
                    new float[]{0f, 0.45f, 1f},
                    Shader.TileMode.CLAMP);
            topGlowShader = new RadialGradient(
                    w * 0.5f, h * 0.16f, Math.max(w, h) * 0.35f,
                    new int[]{0xAA22FF88, 0x00000000},
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP);
        }
        paint.setShader(washShader);
        canvas.drawRect(b, paint);
        paint.setShader(null);

        paint.setShader(topGlowShader);
        paint.setAlpha((int) (110 + 90 * pulse));
        canvas.drawCircle(w * 0.5f, h * 0.16f, Math.max(w, h) * 0.35f, paint);
        paint.setAlpha(255);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.5f, h * 0.0014f));
        paint.setColor(0xFF22FF88);
        paint.setAlpha(48);
        for (Path p : hexPaths) canvas.drawPath(p, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF22FF88);
        paint.setAlpha(100);
        for (Node n : hexNodes) canvas.drawCircle(n.x, n.y, Math.max(2.4f, h * 0.0021f), paint);

        float scanY = (t * 0.10f) % 1f;
        paint.setColor(0xFF00E5FF);
        paint.setAlpha(14);
        canvas.drawRect(0, scanY * h, w, scanY * h + Math.max(2f, h * 0.0016f), paint);

        for (Particle p : particles) {
            paint.setColor(0xFF22FF88);
            paint.setAlpha((int) (p.alpha * 200));
            canvas.drawCircle(p.x * w, p.y * h, p.size, paint);
        }

        if (lightningUntil > 0) {
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(16);
            canvas.drawRect(b, paint);
        }
    }

    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter cf) {}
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
