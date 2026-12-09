package com.selfcheck.pulse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Our own little plants, drawn in code. Each check-in grows one: the better you rate the block, the
 * bigger it gets. A missed block leaves a dry stump. Shapes are soft and two-toned, lit from the top left.
 */
public final class Plant {
    private Plant() {}

    public static final int SEED = 0, SPROUT = 1, SHRUB = 2, ROUND = 3, PINE = 4, BLOOM = 5, WILT = 6;

    static final int LEAF_L = 0xFF8FDB8C, LEAF = 0xFF55BD72, LEAF_D = 0xFF2F9A5C;
    static final int FIR_L = 0xFF5FC58A, FIR = 0xFF2FA06A, FIR_D = 0xFF1D7F55;
    static final int TRUNK = 0xFFA4734E, TRUNK_D = 0xFF7F553A;
    static final int PINK = 0xFFFFB3C4, PINK_D = 0xFFF2819D, SUN = 0xFFFFD66E;
    static final int DRY = 0xFFC9A27A, DRY_D = 0xFF9C7656;
    static final int SOIL = 0xFF9A7253, SOIL_D = 0xFF7C5A40;

    /** The plant for a check-in: its rating picks the kind, a missed one is a dry stump. */
    public static int forEntry(Db.Entry e) {
        if (e.status == Db.PENDING) return SEED;
        if (e.status != Db.DONE) return WILT;
        if (e.rating <= 0) return SPROUT;
        return Math.min(BLOOM, e.rating);
    }

    private static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF R = new RectF();
    private static final Path PATH = new Path();

    /**
     * Draws a plant standing on the ground at (cx, gy), about h tall when grown. grow runs 0 to 1:
     * the plant springs up from the ground with a little overshoot.
     */
    public static void draw(Canvas c, int kind, float cx, float gy, float h, float grow) {
        if (grow <= 0f) return;
        float u = h / 100f;
        // Soft shadow on the ground, which arrives before the plant does.
        P.setStyle(Paint.Style.FILL);
        P.setColor(Math.round(34 * Math.min(1f, grow * 2f)) << 24);
        float sw = (kind == SEED || kind == SPROUT ? 18 : kind == WILT ? 22 : 30) * u;
        R.set(cx - sw, gy - 5 * u, cx + sw, gy + 5 * u);
        c.drawOval(R, P);
        float s = spring(grow);
        c.save();
        c.scale(s, s, cx, gy);
        switch (kind) {
            case SEED: seed(c, cx, gy, u); break;
            case SPROUT: sprout(c, cx, gy, u); break;
            case SHRUB: shrub(c, cx, gy, u); break;
            case ROUND: round(c, cx, gy, u); break;
            case PINE: pine(c, cx, gy, u); break;
            case BLOOM: bloom(c, cx, gy, u); break;
            default: wilt(c, cx, gy, u); break;
        }
        c.restore();
    }

    /** 0 to 1 with a small overshoot, so a plant pops up and settles. */
    static float spring(float t) {
        if (t >= 1f) return 1f;
        float x = t - 1f;
        return 1f + 2.4f * x * x * x + 1.4f * x * x;
    }

    private static void fill(int color) { P.setStyle(Paint.Style.FILL); P.setColor(color); }

    /** A ball of leaves: dark rim at the bottom right, a lighter face, a highlight at the top left. */
    static void ball(Canvas c, float x, float y, float r, int light, int mid, int dark) {
        fill(dark);
        c.drawCircle(x, y, r, P);
        fill(mid);
        c.drawCircle(x - r * 0.1f, y - r * 0.1f, r * 0.86f, P);
        fill(light);
        R.set(x - r * 0.62f, y - r * 0.72f, x - r * 0.08f, y - r * 0.3f);
        c.drawOval(R, P);
    }

    private static void trunk(Canvas c, float cx, float gy, float u, float top, float w) {
        fill(TRUNK);
        R.set(cx - w / 2, gy - top * u, cx + w / 2, gy + 1 * u);
        c.drawRoundRect(R, w / 2, w / 2, P);
        fill(TRUNK_D);
        R.set(cx + w * 0.1f, gy - top * u, cx + w / 2, gy + 1 * u);
        c.drawRoundRect(R, w / 2, w / 2, P);
    }

    private static void leaf(Canvas c, float x, float y, float len, float wid, float deg, int color) {
        c.save();
        c.rotate(deg, x, y);
        fill(color);
        PATH.reset();
        PATH.moveTo(x, y);
        PATH.cubicTo(x + len * 0.3f, y - wid, x + len * 0.8f, y - wid, x + len, y);
        PATH.cubicTo(x + len * 0.8f, y + wid * 0.7f, x + len * 0.3f, y + wid * 0.7f, x, y);
        c.drawPath(PATH, P);
        c.restore();
    }

    private static void seed(Canvas c, float cx, float gy, float u) {
        fill(SOIL_D);
        R.set(cx - 20 * u, gy - 8 * u, cx + 20 * u, gy + 4 * u);
        c.drawOval(R, P);
        fill(SOIL);
        R.set(cx - 18 * u, gy - 9 * u, cx + 16 * u, gy + 1 * u);
        c.drawOval(R, P);
        fill(LEAF);
        leaf(c, cx, gy - 7 * u, 12 * u, 6 * u, -60, LEAF);
    }

    private static void sprout(Canvas c, float cx, float gy, float u) {
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeCap(Paint.Cap.ROUND);
        P.setStrokeWidth(4.5f * u);
        P.setColor(LEAF_D);
        PATH.reset();
        PATH.moveTo(cx, gy);
        PATH.quadTo(cx - 3 * u, gy - 18 * u, cx, gy - 34 * u);
        c.drawPath(PATH, P);
        leaf(c, cx, gy - 30 * u, 24 * u, 11 * u, -150, LEAF);
        leaf(c, cx, gy - 34 * u, 26 * u, 12 * u, -35, LEAF_L);
    }

    private static void shrub(Canvas c, float cx, float gy, float u) {
        ball(c, cx - 15 * u, gy - 16 * u, 17 * u, LEAF_L, LEAF, LEAF_D);
        ball(c, cx + 16 * u, gy - 15 * u, 16 * u, LEAF_L, LEAF, LEAF_D);
        ball(c, cx, gy - 30 * u, 21 * u, LEAF_L, LEAF, LEAF_D);
    }

    private static void round(Canvas c, float cx, float gy, float u) {
        trunk(c, cx, gy, u, 40, 9 * u);
        ball(c, cx, gy - 56 * u, 30 * u, LEAF_L, LEAF, LEAF_D);
    }

    private static void pine(Canvas c, float cx, float gy, float u) {
        trunk(c, cx, gy, u, 22, 8 * u);
        tier(c, cx, gy - 16 * u, 30 * u, 30 * u);
        tier(c, cx, gy - 38 * u, 24 * u, 28 * u);
        tier(c, cx, gy - 60 * u, 17 * u, 28 * u);
    }

    /** One rounded layer of a pine: a wide base y, half-width w, height t. */
    private static void tier(Canvas c, float cx, float y, float w, float t) {
        P.setStrokeJoin(Paint.Join.ROUND);
        PATH.reset();
        PATH.moveTo(cx, y - t);
        PATH.lineTo(cx + w, y);
        PATH.quadTo(cx, y + t * 0.22f, cx - w, y);
        PATH.close();
        fill(FIR_D);
        c.drawPath(PATH, P);
        PATH.reset();
        PATH.moveTo(cx, y - t);
        PATH.lineTo(cx + w * 0.15f, y + t * 0.12f);
        PATH.quadTo(cx - w * 0.5f, y + t * 0.12f, cx - w, y);
        PATH.close();
        fill(FIR);
        c.drawPath(PATH, P);
        fill(FIR_L);
        PATH.reset();
        PATH.moveTo(cx - w * 0.05f, y - t * 0.82f);
        PATH.lineTo(cx - w * 0.5f, y - t * 0.2f);
        PATH.lineTo(cx - w * 0.28f, y - t * 0.22f);
        PATH.close();
        c.drawPath(PATH, P);
    }

    private static void bloom(Canvas c, float cx, float gy, float u) {
        trunk(c, cx, gy, u, 40, 10 * u);
        ball(c, cx - 20 * u, gy - 48 * u, 22 * u, PINK, PINK_D, 0xFFE06787);
        ball(c, cx + 21 * u, gy - 50 * u, 21 * u, PINK, PINK_D, 0xFFE06787);
        ball(c, cx, gy - 66 * u, 27 * u, PINK, PINK_D, 0xFFE06787);
        // A few little flowers with sunny middles.
        float[][] f = {{-18, -62}, {12, -74}, {22, -50}, {-6, -44}, {-26, -46}};
        for (float[] p : f) {
            fill(0xFFFFFFFF);
            c.drawCircle(cx + p[0] * u, gy + p[1] * u, 4.2f * u, P);
            fill(SUN);
            c.drawCircle(cx + p[0] * u, gy + p[1] * u, 1.8f * u, P);
        }
    }

    private static void wilt(Canvas c, float cx, float gy, float u) {
        fill(DRY_D);
        R.set(cx - 9 * u, gy - 20 * u, cx + 9 * u, gy + 1 * u);
        c.drawRoundRect(R, 4 * u, 4 * u, P);
        fill(DRY);
        R.set(cx - 9 * u, gy - 20 * u, cx + 3 * u, gy + 1 * u);
        c.drawRoundRect(R, 4 * u, 4 * u, P);
        fill(0xFFE3C9A8);
        R.set(cx - 9 * u, gy - 24 * u, cx + 9 * u, gy - 17 * u);
        c.drawOval(R, P);
        // A drooping twig with one curled brown leaf.
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeCap(Paint.Cap.ROUND);
        P.setStrokeWidth(3 * u);
        P.setColor(DRY_D);
        PATH.reset();
        PATH.moveTo(cx + 3 * u, gy - 20 * u);
        PATH.quadTo(cx + 10 * u, gy - 34 * u, cx + 18 * u, gy - 26 * u);
        c.drawPath(PATH, P);
        leaf(c, cx + 18 * u, gy - 26 * u, 10 * u, 5 * u, 70, DRY);
    }

    /** A plant on its own, that can spring up. */
    public static final class PlantView extends View {
        private int kind;
        private float grow = 1f;
        private final boolean mound;
        private android.animation.ValueAnimator anim;

        public PlantView(Context c, int kind, boolean mound) {
            super(c);
            this.kind = kind;
            this.mound = mound;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        public int kind() { return kind; }

        /** Swaps the plant; if it changed, the new one springs up. */
        public void setKind(int k, boolean animate) {
            if (k == kind && grow >= 1f) return;
            kind = k;
            if (animate) grow(0); else setGrow(1f);
        }

        public void grow(long delayMs) {
            if (anim != null) anim.cancel();
            if (!Ui.motion()) { setGrow(1f); return; }
            setGrow(0f);
            anim = android.animation.ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(700);
            anim.setStartDelay(delayMs);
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

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float gy = h * (mound ? 0.8f : 0.92f);
            if (mound) {
                fill(0xFF9ED67E);
                R.set(w * 0.16f, gy - h * 0.07f, w * 0.84f, gy + h * 0.1f);
                c.drawOval(R, P);
                fill(0xFFB6E392);
                R.set(w * 0.2f, gy - h * 0.075f, w * 0.78f, gy + h * 0.06f);
                c.drawOval(R, P);
            }
            Plant.draw(c, kind, w / 2, gy, Math.min(w, h) * (mound ? 0.72f : 0.85f), grow);
        }
    }
}
