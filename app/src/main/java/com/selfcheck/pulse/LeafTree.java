package com.selfcheck.pulse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/**
 * The Scroll hero: a tree that drops a leaf for every few things you scroll. It starts each day in
 * full leaf; the more you scroll, the more its leaves turn amber and fall to the grass. Our own drawing.
 */
public class LeafTree extends View {
    static final int LEAVES = 72;
    /** Scrolls it takes to bare the tree. */
    static final int BARE_AT = 150;

    private final float[] lx = new float[LEAVES], ly = new float[LEAVES], la = new float[LEAVES];
    private final float[] gx = new float[LEAVES], ga = new float[LEAVES];
    private int count;
    private float shown = 1f;           // 0..1: how far the fall has played
    private android.animation.ValueAnimator anim;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public LeafTree(Context c) {
        super(c);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        // Fixed spots, so the tree looks the same each time. Leaves fill the crown in a rough dome.
        java.util.Random r = new java.util.Random(7);
        for (int i = 0; i < LEAVES; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble());
            lx[i] = (float) (Math.cos(a) * d * 0.95);
            ly[i] = (float) (Math.sin(a) * d * 0.78);
            la[i] = r.nextFloat() * 360f;
            gx[i] = (r.nextFloat() * 2f - 1f);
            ga[i] = r.nextFloat() * 360f;
        }
    }

    public void setCount(int scrolled) { count = Math.max(0, scrolled); invalidate(); }

    /** Lets the day's leaves fall one after another. */
    public void animateIn(long delayMs) {
        if (anim != null) anim.cancel();
        if (!Ui.motion() || fallen() == 0) { setShown(1f); return; }
        setShown(0f);
        anim = android.animation.ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(Math.min(2200, 600 + 40L * fallen()));
        anim.setStartDelay(delayMs);
        anim.setInterpolator(new android.view.animation.LinearInterpolator());
        anim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(android.animation.ValueAnimator a) { setShown((Float) a.getAnimatedValue()); }
        });
        anim.start();
    }

    public void setShown(float s) { shown = s; invalidate(); }

    @Override protected void onDetachedFromWindow() {
        if (anim != null) anim.cancel();
        super.onDetachedFromWindow();
    }

    int fallen() { return Math.round(LEAVES * Math.min(1f, count / (float) BARE_AT)); }

    @Override protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.round(width * 0.78f), MeasureSpec.EXACTLY));
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float u = Math.min(w, h * 1.25f) / 100f;
        float cx = w / 2f, gy = h * 0.9f;
        float crownX = cx, crownY = gy - 56 * u, crownR = 32 * u;
        float autumn = Math.min(1f, count / (float) BARE_AT);

        // Grass hill.
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFA6DB7F);
        c.drawOval(cx - 46 * u, gy - 7 * u, cx + 46 * u, gy + 9 * u, p);
        p.setColor(0xFFB8E492);
        c.drawOval(cx - 42 * u, gy - 7.5f * u, cx + 36 * u, gy + 5 * u, p);

        // Trunk and branches, which show as the crown thins.
        p.setColor(Plant.TRUNK);
        path.reset();
        path.moveTo(cx - 6 * u, gy);
        path.quadTo(cx - 3 * u, gy - 25 * u, cx - 3 * u, gy - 44 * u);
        path.lineTo(cx + 3 * u, gy - 44 * u);
        path.quadTo(cx + 3 * u, gy - 25 * u, cx + 7 * u, gy);
        path.close();
        c.drawPath(path, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(Plant.TRUNK_D);
        p.setStrokeWidth(3.2f * u);
        c.drawLine(cx, gy - 34 * u, cx - 17 * u, gy - 56 * u, p);
        c.drawLine(cx, gy - 38 * u, cx + 18 * u, gy - 60 * u, p);
        c.drawLine(cx, gy - 42 * u, cx + 1 * u, gy - 70 * u, p);
        p.setStrokeWidth(2.2f * u);
        c.drawLine(cx - 10 * u, gy - 47 * u, cx - 22 * u, gy - 46 * u, p);
        c.drawLine(cx + 11 * u, gy - 51 * u, cx + 25 * u, gy - 50 * u, p);
        c.drawLine(cx + 1 * u, gy - 60 * u, cx - 9 * u, gy - 70 * u, p);
        p.setStyle(Paint.Style.FILL);

        int fall = fallen();
        float played = shown * (fall + 3);
        for (int i = 0; i < LEAVES; i++) {
            float x = crownX + lx[i] * crownR, y = crownY + ly[i] * crownR;
            // Leaves fall from the outside in; leaf i falls if it's among the first `fall`.
            boolean falls = i < fall;
            float t = falls ? Math.max(0f, Math.min(1f, played - i)) : 0f;
            int color = falls ? blend(0xFFF0A040, 0xFFE0673A, (i % 3) / 2f) : blend(i % 2 == 0 ? Plant.LEAF : Plant.LEAF_L, 0xFFF2B44C, autumn * 0.7f);
            if (t <= 0f) {
                leaf(c, x, y, 10 * u, la[i], falls ? blend(i % 2 == 0 ? Plant.LEAF : Plant.LEAF_L, 0xFFF2B44C, autumn * 0.7f) : color);
            } else {
                float ex = cx + gx[i] * 40 * u, ey = gy - 1.5f * u + (i % 4) * 0.8f * u;
                float sway = (float) Math.sin(t * Math.PI * 3 + i) * 6 * u * (1f - t);
                float fx = x + (ex - x) * t + sway, fy = y + (ey - y) * (t * t);
                leaf(c, fx, fy, 10 * u, la[i] + (ga[i] - la[i]) * t, color);
            }
        }
    }

    private void leaf(Canvas c, float x, float y, float len, float deg, int color) {
        c.save();
        c.rotate(deg, x, y);
        p.setColor(color);
        path.reset();
        path.moveTo(x - len / 2, y);
        path.quadTo(x, y - len * 0.55f, x + len / 2, y);
        path.quadTo(x, y + len * 0.55f, x - len / 2, y);
        c.drawPath(path, p);
        c.restore();
    }

    static int blend(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
