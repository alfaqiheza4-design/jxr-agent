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
    private final Random rnd = new Random(7);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean running = false;
    private float t = 0f;

    private static class Particle { float x, y, vy, size, alpha; int color; }
    private static class Node { float x, y; }
    private static class Trace { Path path; }

    private final List<Particle> particles = new ArrayList<>();
    private final List<Trace> traces = new ArrayList<>();
    private final List<Node> nodes = new ArrayList<>();

    private int lastW, lastH;
    private Shader bgShader;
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

    public LockV2GreenFxDrawable() {
        for (int i = 0; i < 40; i++) {
            Particle p = new Particle();
            p.x = rnd.nextFloat();
            p.y = rnd.nextFloat();
            p.vy = 0.0006f + rnd.nextFloat() * 0.0018f;
            p.size = 1.5f + rnd.nextFloat() * 3f;
            p.alpha = 0.15f + rnd.nextFloat() * 0.45f;
            p.color = rnd.nextInt(4) == 0 ? 0xFF00E5FF : 0xFF22FF88;
            particles.add(p);
        }
    }

    private void buildTraces(int w, int h) {
        traces.clear();
        nodes.clear();
        int traceCount = 6;
        for (int i = 0; i < traceCount; i++) {
            Path p = new Path();
            float x = rnd.nextFloat() * w;
            float y = rnd.nextFloat() * h;
            p.moveTo(x, y);
            nodes.add(newNode(x, y));
            int segs = 3 + rnd.nextInt(4);
            for (int s = 0; s < segs; s++) {
                boolean horizontal = rnd.nextBoolean();
                float len = h * 0.06f + rnd.nextFloat() * h * 0.12f;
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
            p.x += (rnd.nextFloat() - 0.5f) * 0.0004f;
        }
        long now = System.currentTimeMillis();
        if (nextLightning == 0) nextLightning = now + 6000 + rnd.nextInt(7000);
        if (now > nextLightning && lightningUntil == 0) {
            lightningUntil = now + 80;
            nextLightning = now + 9000 + rnd.nextInt(9000);
        }
        if (lightningUntil > 0 && now > lightningUntil) lightningUntil = 0;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        int w = b.width(), h = b.height();
        if (w == 0 || h == 0) return;

        if (bgShader == null || lastW != w || lastH != h) {
            lastW = w;
            lastH = h;
            bgShader = new RadialGradient(w * 0.5f, h * 0.42f, Math.max(w, h) * 0.75f,
                    0xFF07130E, 0xFF020504, Shader.TileMode.CLAMP);
            buildTraces(w, h);
        }
        paint.setShader(bgShader);
        canvas.drawRect(b, paint);
        paint.setShader(null);

        float pulse = (float) (0.5f + 0.5f * Math.sin(t * 1.6f));
        paint.setColor(0xFF22FF88);
        paint.setAlpha((int) (18 + 22 * pulse));
        canvas.drawCircle(w * 0.5f, h * 0.25f, Math.min(w, h) * 0.35f, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2f, h * 0.0018f));
        paint.setColor(0xFF22FF88);
        paint.setAlpha(70);
        for (Trace tr : traces) canvas.drawPath(tr.path, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF22FF88);
        paint.setAlpha(120);
        for (Node n : nodes) canvas.drawCircle(n.x, n.y, Math.max(2.5f, h * 0.0025f), paint);

        float scanY = (t * 0.12f) % 1f;
        paint.setColor(0xFF00E5FF);
        paint.setAlpha(22);
        canvas.drawRect(0, scanY * h, w, scanY * h + Math.max(2f, h * 0.002f), paint);

        for (Particle p : particles) {
            paint.setColor(p.color);
            paint.setAlpha((int) (p.alpha * 255));
            canvas.drawCircle(p.x * w, p.y * h, p.size, paint);
        }

        if (lightningUntil > 0) {
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(28);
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
