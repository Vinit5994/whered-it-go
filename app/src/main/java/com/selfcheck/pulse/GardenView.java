package com.selfcheck.pulse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/**
 * Today's garden: a small floating patch of grass, seen from above at an angle, with one plant for
 * every check-in so far (bigger for a better block, a stump for a missed one) and empty plots for the
 * blocks still to come.
 */
public class GardenView extends View {
    private int[] kinds = new int[0];
    private int plots = 9;
    private int n = 3;
    private float grow = 1f;
    private android.animation.ValueAnimator anim;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    static final int GRASS = 0xFFA6DB7F, GRASS_2 = 0xFF98D373, EDGE = 0xFF86C463;
    static final int EARTH_L = 0xFFB48760, EARTH_R = 0xFF93694A, EARTH_LINE = 0xFF7E5A3F;

    public GardenView(Context c) {
        super(c);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    /** Plants in the order they grew (oldest first), and how many plots today has in all. */
    public void setPlants(int[] kinds, int plots) {
        this.kinds = kinds;
        this.plots = Math.max(plots, kinds.length);
        // Keep plots big: show the plants so far plus a few empty plots, not the whole long day.
        int need = Math.max(kinds.length + 3, Math.min(this.plots, 9));
        n = Math.max(3, Math.min(7, (int) Math.ceil(Math.sqrt(need))));
        this.plots = Math.min(this.plots, n * n);
        invalidate();
    }

    /** Plants spring up one after another. */
    public void animateIn(long delayMs) {
        if (anim != null) anim.cancel();
        if (!Ui.motion() || kinds.length == 0) { setGrow(1f); return; }
        setGrow(0f);
        anim = android.animation.ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(500 + 140L * Math.min(kinds.length, 16));
        anim.setStartDelay(delayMs);
        anim.setInterpolator(new android.view.animation.LinearInterpolator());
        anim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(android.animation.ValueAnimator a) { setGrow((Float) a.getAnimatedValue()); }
        });
        anim.start();
    }

    public void setGrow(float g) { grow = g; invalidate(); }

    @Override protected void onDetachedFromWindow() {
        if (anim != null) anim.cancel();
        super.onDetachedFromWindow();
    }

    @Override protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.round(width * 0.68f), MeasureSpec.EXACTLY));
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float tw = w * 0.82f / n;           // a plot's width across
        float th = tw * 0.56f;              // and its depth
        float depth = th * 0.55f;           // the earth under the grass
        float cx = w / 2f;
        float top = h - (n * th + depth) - h * 0.04f;

        // Earth sides.
        float lx = cx - n * tw / 2, rx = cx + n * tw / 2, my = top + n * th / 2, by = top + n * th;
        path.reset();
        path.moveTo(lx, my); path.lineTo(cx, by); path.lineTo(cx, by + depth); path.lineTo(lx, my + depth); path.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(EARTH_L);
        c.drawPath(path, p);
        path.reset();
        path.moveTo(rx, my); path.lineTo(cx, by); path.lineTo(cx, by + depth); path.lineTo(rx, my + depth); path.close();
        p.setColor(EARTH_R);
        c.drawPath(path, p);
        // A few pebbles in the earth.
        p.setColor(EARTH_LINE);
        c.drawCircle(lx + (cx - lx) * 0.3f, my + depth * 0.75f + (by - my) * 0.3f, depth * 0.09f, p);
        c.drawCircle(lx + (cx - lx) * 0.72f, my + depth * 0.45f + (by - my) * 0.72f, depth * 0.07f, p);
        c.drawCircle(cx + (rx - cx) * 0.45f, by + depth * 0.6f - (by - my) * 0.45f, depth * 0.08f, p);

        // Grass top, checked softly by plot.
        for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
            float x = cx + (i - j) * tw / 2, y = top + (i + j) * th / 2;
            int idx = order(i, j);
            path.reset();
            path.moveTo(x, y); path.lineTo(x + tw / 2, y + th / 2); path.lineTo(x, y + th); path.lineTo(x - tw / 2, y + th / 2); path.close();
            boolean open = idx < plots;
            p.setColor(open ? ((i + j) % 2 == 0 ? GRASS : GRASS_2) : 0xFFB8E197);
            c.drawPath(path, p);
        }
        // A brighter lip along the front edges.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(2f, th * 0.08f));
        p.setColor(0xFFC4EBA3);
        p.setStrokeJoin(Paint.Join.ROUND);
        path.reset();
        path.moveTo(lx, my); path.lineTo(cx, by); path.lineTo(rx, my);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);

        // Plots and plants, back to front.
        float ph = tw * 0.95f;
        int count = kinds.length;
        for (int d = 0; d <= 2 * (n - 1); d++) {
            for (int j = 0; j < n; j++) {
                int i = d - j;
                if (i < 0 || i >= n) continue;
                int idx = order(i, j);
                float x = cx + (i - j) * tw / 2, gy = top + (i + j) * th / 2 + th / 2;
                if (idx < count) {
                    float g = Math.max(0f, Math.min(1f, grow * (count + 2.5f) - idx));
                    Plant.draw(c, kinds[idx], x, gy + th * 0.12f, ph, g);
                } else if (idx < plots) {
                    // An empty plot: a little dug hole waiting for its plant.
                    p.setColor(0x33000000 | (EARTH_LINE & 0xFFFFFF));
                    c.drawOval(x - tw * 0.16f, gy - th * 0.1f, x + tw * 0.16f, gy + th * 0.14f, p);
                } else if ((i * 7 + j * 3) % 4 == 0) {
                    tuft(c, x, gy, tw);
                }
            }
        }
    }

    /** Plots fill from the back corner forward, row of depth by row of depth. */
    private int order(int i, int j) {
        int d = i + j, before = 0;
        for (int k = 0; k < d; k++) before += Math.min(k, 2 * (n - 1) - k) + 1;
        int lo = Math.max(0, d - (n - 1));
        return before + (j - lo);
    }

    private void tuft(Canvas c, float x, float y, float tw) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(tw * 0.035f);
        p.setColor(EDGE);
        c.drawLine(x - tw * 0.05f, y, x - tw * 0.09f, y - tw * 0.1f, p);
        c.drawLine(x, y, x, y - tw * 0.13f, p);
        c.drawLine(x + tw * 0.05f, y, x + tw * 0.09f, y - tw * 0.09f, p);
        p.setStyle(Paint.Style.FILL);
    }
}
