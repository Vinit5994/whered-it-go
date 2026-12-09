package com.selfcheck.pulse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** One rounded bar split into each app's share, in the app's own colour. */
public class StackBar extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path clip = new Path();
    private int[] values = new int[0];
    private int[] colors = new int[0];

    /** How far the bar has grown in, 0 to 1. */
    private float grow = 1f;

    public StackBar(Context c) { super(c); }

    /** Grows each app's segment in from the left, one after another. */
    public void animateIn(long delayMs) {
        if (!Ui.motion()) return;
        grow = 0f;
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(1000);
        a.setStartDelay(delayMs);
        a.setInterpolator(Ui.EASE);
        a.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(android.animation.ValueAnimator v) { setGrow((Float) v.getAnimatedValue()); }
        });
        a.start();
    }

    /** Sets how far the bar has grown, 0 to 1. For pictures of the motion too. */
    public void setGrow(float g) {
        grow = g;
        invalidate();
    }

    public void setData(int[] values, int[] colors) {
        this.values = values;
        this.colors = colors;
        invalidate();
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(getContext(), 12));
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), rad = h / 2;
        clip.reset();
        r.set(0, 0, w, h);
        clip.addRoundRect(r, rad, rad, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        p.setColor(Ui.SURFACE_2);
        c.drawRect(r, p);
        int total = 0;
        for (int v : values) total += v;
        if (total > 0) {
            float gap = Ui.dp(getContext(), 3), x = 0;
            int shown = 0;
            for (int v : values) if (v > 0) shown++;
            float usable = w - gap * Math.max(0, shown - 1);
            int k = 0;
            for (int i = 0; i < values.length; i++) {
                if (values[i] <= 0) continue;
                float seg = usable * values[i] / total;
                // Each segment grows a little after the one before it.
                float g = Math.max(0f, Math.min(1f, grow * (1f + 0.25f * shown) - 0.25f * k));
                p.setColor(colors[i]);
                c.drawRect(x, 0, x + seg * g, h, p);
                x += seg + gap;
                k++;
            }
        }
        c.restore();
    }
}
