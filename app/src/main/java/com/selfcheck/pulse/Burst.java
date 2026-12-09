package com.selfcheck.pulse;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** A one-off burst of small confetti dots and dashes from the centre, for a saved check-in. */
public class Burst extends View {
    private static final int N = 26;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] ang = new float[N], speed = new float[N], spin = new float[N];
    private final int[] col = new int[N];
    private final boolean[] dash = new boolean[N];
    private float t = 0f;

    public Burst(Context c) {
        super(c);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        int[] palette = {Ui.ACCENT, Ui.ACCENT_2, Ui.SCROLL, Ui.SCROLL_2, 0xFFFFC24B, Ui.GREEN};
        java.util.Random r = new java.util.Random(7);
        for (int i = 0; i < N; i++) {
            ang[i] = (float) (2 * Math.PI * i / N + r.nextFloat() * 0.4f);
            speed[i] = 0.55f + r.nextFloat() * 0.45f;
            spin[i] = (r.nextFloat() - 0.5f) * 720f;
            col[i] = palette[i % palette.length];
            dash[i] = i % 3 == 0;
        }
    }

    /** Plays the burst once. */
    public void play() {
        if (!Ui.motion()) return;
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(1100);
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator v) { setTime((Float) v.getAnimatedValue()); }
        });
        a.start();
    }

    /** Where the burst is, 0 (start) to 1 (gone). For pictures of the motion too. */
    public void setTime(float at) {
        t = at;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        if (t <= 0f || t >= 1f) return;
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float reach = Math.max(getWidth(), getHeight()) * 0.38f;
        // Fast out, then slow, with a little fall at the end.
        float out = 1f - (1f - t) * (1f - t) * (1f - t);
        float fall = t * t * Ui.dp(getContext(), 60);
        float d = Ui.dp(getContext(), 1);
        for (int i = 0; i < N; i++) {
            float dist = reach * speed[i] * out;
            float x = cx + (float) Math.cos(ang[i]) * dist, y = cy + (float) Math.sin(ang[i]) * dist + fall;
            p.setColor(col[i]);
            p.setAlpha(Math.round(255 * Math.min(1f, (1f - t) * 1.6f)));
            c.save();
            c.translate(x, y);
            c.rotate(spin[i] * t + (float) Math.toDegrees(ang[i]));
            if (dash[i]) c.drawRoundRect(-8 * d, -2.5f * d, 8 * d, 2.5f * d, 2.5f * d, 2.5f * d, p);
            else c.drawCircle(0, 0, 4.5f * d, p);
            c.restore();
        }
    }
}
