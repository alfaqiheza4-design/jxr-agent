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
    private static class Trace { Path path; }

    private final List<Particle> particles = new ArrayList<>();
    private final List<Trace> traces = new ArrayList<>();
    private final List<Node> nodes = new ArrayList<>();

    private int lastW, lastH;
    private Shader hazeShader;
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
        if (!splashMode) {
            for (int i = 0; i < 14; i++) {
                Particle p = new Particle();
                p.x = rnd.nextFloat();
                p.y = rnd.nextFloat();
                p.vy = 0.0005f + rnd.nextFloat() * 0.0012f;
                p.size = 1.2f + rnd.nextFloat() * 2f;
                p.alpha = 0.10f + rnd.nextFloat() * 0.25f;
                particles.add(p);
            }
        }
    }

    private void buildTraces(int w, int h) {
        traces.clear();
        nodes.clear();
        int traceCount = 9;
        for (int i = 0; i < traceCount; i++) {
            Path p = new Path();
            float x = rnd.nextFloat() * w;
            float y = rnd.nextFloat() * h;
            p.moveTo(x, y);
            nodes.add(newNode(x, y));
            int segs = 3 + rnd.nextInt(4);
            for (int s = 0; s < segs; s++) {
                boolean horizontal = rnd.nextBoolean();
                float len = h * 0.07f + rnd.nextFloat() * h * 0.14f;
                if (horizontal) x += (rnd.nextBoolean() ? 1 : -1) * len;
                else y += (rnd.nextBoolean() ? 1 : -1) * len;
                x = Math.max(0, Math.min(w, x));
                y = Math.max(0, Math.min(h, y));
                p.lineTo(x, y);
                nodes.add(newNode(x, y));
            }
            Trace tr = new Trace();
            tr.path = p;
            traces.add(tr);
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
            if (nextLightning == 0) nextLightning = now + 8000 + rnd.nextInt(8000);
            if (now > nextLightning && lightningUntil == 0) {
                lightningUntil = now + 70;
                nextLightning = now + 11000 + rnd.nextInt(9000);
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

        if (splashMode) {
            float pulse = (float) (0.5f + 0.5f * Math.sin(t * 1.4f));
            if (hazeShader == null || lastW != w || lastH != h) {
                lastW = w;
                lastH = h;
                hazeShader = new RadialGradient(
                        w * 0.5f, h * 0.34f, Math.max(w, h) * 0.45f,
                        new int[]{0x8822FF88, 0x3322FF88, 0x00000000},
                        new float[]{0f, 0.45f, 1f},
                        Shader.TileMode.CLAMP);
            }
            paint.setShader(hazeShader);
            paint.setAlpha((int) (110 + 90 * pulse));
            canvas.drawCircle(w * 0.5f, h * 0.34f, Math.max(w, h) * 0.45f, paint);
            paint.setAlpha(255);
            paint.setShader(null);
            return;
        }

        if (lastW != w || lastH != h) {
            lastW = w;
            lastH = h;
            buildTraces(w, h);
            hazeShader = new RadialGradient(
                    w * 0.5f, h * 0.20f, Math.max(w, h) * 0.35f,
                    new int[]{0x4422FF88, 0x00000000},
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP);
        }

        float pulse = (float) (0.5f + 0.5f * Math.sin(t * 1.4f));
        paint.setShader(hazeShader);
        paint.setAlpha((int) (60 + 40 * pulse));
        canvas.drawCircle(w * 0.5f, h * 0.20f, Math.max(w, h) * 0.35f, paint);
        paint.setAlpha(255);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2f, h * 0.0018f));
        paint.setColor(0xFF22FF88);
        paint.setAlpha(58);
        for (Trace tr : traces) canvas.drawPath(tr.path, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF22FF88);
        paint.setAlpha(120);
        for (Node n : nodes) canvas.drawCircle(n.x, n.y, Math.max(2.2f, h * 0.0022f), paint);

        float scanY = (t * 0.10f) % 1f;
        paint.setColor(0xFF00E5FF);
        paint.setAlpha(16);
        canvas.drawRect(0, scanY * h, w, scanY * h + Math.max(2f, h * 0.0018f), paint);

        for (Particle p : particles) {
            paint.setColor(0xFF22FF88);
            paint.setAlpha((int) (p.alpha * 255));
            canvas.drawCircle(p.x * w, p.y * h, p.size, paint);
        }

        if (lightningUntil > 0) {
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(18);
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
