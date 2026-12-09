package com.selfcheck.pulse;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** The app mark: a white ring on a leaf-green rounded square, with a sunny dot at the top. */
public class LogoView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF();
    private final int sizeDp;
    /** 0 to 1: the ring draws itself, then the dot drops into place. */
    private float drawn = 1f;

    public LogoView(Context c, int sizeDp) {
        super(c);
        this.sizeDp = sizeDp;
        setContentDescription(Ui.APP_NAME);
    }

    /** Draws the ring around, then drops the dot in with a small bounce. */
    public void animateIn(long delayMs) {
        if (!Ui.motion()) return;
        drawn = 0f;
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(1300);
        a.setStartDelay(delayMs);
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator v) { setDrawn((Float) v.getAnimatedValue()); }
        });
        a.start();
    }

    /** How far the mark has drawn itself, 0 to 1. For pictures of the motion too. */
    public void setDrawn(float d) {
        drawn = d;
        invalidate();
    }

    @Override protected void onMeasure(int w, int h) {
        int s = Ui.dp(getContext(), sizeDp);
        setMeasuredDimension(s, s);
    }

    @Override protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()) / 200f;
        p.setStyle(Paint.Style.FILL);
        p.setShader(new android.graphics.LinearGradient(0, 0, 0, 200 * s, Ui.ACCENT, Ui.ACCENT_2, android.graphics.Shader.TileMode.CLAMP));
        c.drawRoundRect(0, 0, 200 * s, 200 * s, 48 * s, 48 * s, p);
        p.setShader(null);
        // Ring: the first 65% of the time, with an ease out.
        float ring = Math.min(1f, drawn / 0.65f);
        ring = 1f - (1f - ring) * (1f - ring);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(12 * s);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0xFFFFFFFF);
        arc.set(50 * s, 54 * s, 150 * s, 154 * s);
        if (ring >= 1f) c.drawCircle(100 * s, 104 * s, 50 * s, p);
        else if (ring > 0f) c.drawArc(arc, -90, 360 * ring, false, p);
        // Dot: drops from above in the last part, overshooting a little.
        float d = Math.max(0f, Math.min(1f, (drawn - 0.55f) / 0.45f));
        if (d > 0f) {
            float bounce = d < 1f ? (float) (1 - Math.cos(d * Math.PI * 2.5) * Math.exp(-4.5 * d)) : 1f;
            float cy = 54 * s - (1f - bounce) * 46 * s;
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFD66E);
            c.drawCircle(100 * s, cy, 17 * s, p);
        }
    }
}
