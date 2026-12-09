package com.selfcheck.pulse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Soft glowing orbs of colour behind a page's hero, drawn as radial gradients that fade to nothing. */
public class GlowView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Each orb: x and y as a fraction of the view, radius as a fraction of the width, then the colour. */
    private final float[][] orbs;

    public GlowView(Context c, float[]... orbs) {
        super(c);
        this.orbs = orbs;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** One orb at (x, y) with radius r (fractions) in colour, at the given strength (0..1). */
    public static float[] orb(float x, float y, float r, int color, float strength) {
        return new float[]{x, y, r, color, strength};
    }

    /** Slow drift of the orbs, in radians; the page breathes while it's open. */
    private float phase = 0f;
    private android.animation.ValueAnimator drift;

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!Ui.motion()) return;
        drift = android.animation.ValueAnimator.ofFloat(0f, (float) (2 * Math.PI));
        drift.setDuration(16000);
        drift.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        drift.setInterpolator(new android.view.animation.LinearInterpolator());
        drift.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(android.animation.ValueAnimator a) { setPhase((Float) a.getAnimatedValue()); }
        });
        drift.start();
    }

    @Override protected void onDetachedFromWindow() {
        if (drift != null) drift.cancel();
        super.onDetachedFromWindow();
    }

    /** Where the drift is, in radians. For pictures of the motion too. */
    public void setPhase(float ph) {
        phase = ph;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        for (int i = 0; i < orbs.length; i++) {
            float[] o = orbs[i];
            float dx = (float) Math.sin(phase + i * 1.7f) * 0.07f * w, dy = (float) Math.cos(phase * 1f + i * 2.3f) * 0.04f * h;
            float cx = o[0] * w + dx, cy = o[1] * h + dy;
            float r = Math.max(1, o[2] * w * (1f + 0.08f * (float) Math.sin(phase + i)));
            int color = (int) o[3];
            int a = Math.round(255 * o[4]);
            int in = (a << 24) | (color & 0xFFFFFF);
            int mid = ((a / 3) << 24) | (color & 0xFFFFFF);
            p.setShader(new RadialGradient(cx, cy, r, new int[]{in, mid, color & 0xFFFFFF}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, p);
        }
    }
}
