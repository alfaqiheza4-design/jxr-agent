package com.ezax.agent;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.widget.TextView;

public class GlitchTextView extends TextView {
    private float glitchOffset = 2f;
    private boolean glitchEnabled = true;
    private int cyanColor = 0xFF00FFFF;
    private int redColor = 0xFFFF0000;

    public GlitchTextView(Context context) { super(context); }
    public GlitchTextView(Context context, AttributeSet attrs) { super(context, attrs); }
    public GlitchTextView(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); }

    public void setGlitchOffset(float off) {
        glitchOffset = off;
        invalidate();
    }

    public void setGlitchEnabled(boolean en) {
        glitchEnabled = en;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (glitchEnabled && glitchOffset > 0.1f) {
            int orig = getCurrentTextColor();

            getPaint().setColor(cyanColor);
            canvas.save();
            canvas.translate(-glitchOffset, 0);
            super.onDraw(canvas);
            canvas.restore();

            getPaint().setColor(redColor);
            canvas.save();
            canvas.translate(glitchOffset, 0);
            super.onDraw(canvas);
            canvas.restore();

            getPaint().setColor(orig);
        }
        super.onDraw(canvas);
    }
}
