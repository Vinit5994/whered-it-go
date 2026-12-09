package com.selfcheck.pulse;

import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.view.View;

/**
 * The Time hero: a ring that fills as the current block passes, in an ember gradient with a soft glow,
 * and a bright dot where it has got to. Its children (the countdown) sit in the middle.
 */
public class RingView extends android.widget.FrameLayout {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF(), r2 = new RectF();
    private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float fraction;
    private final int from, to;
    private final int sizeDp;

    public RingView(Context c, int sizeDp, int from, int to) {
        super(c);
        this.sizeDp = sizeDp;
        this.from = from;
        this.to = to;
        setWillNotDraw(false);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        float sw = Ui.dp(c, 16);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(sw);
        track.setColor(Ui.SURFACE_2);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(sw);
        arc.setStrokeCap(Paint.Cap.ROUND);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeWidth(sw * 2.2f);
        glow.setStrokeCap(Paint.Cap.ROUND);
        glow.setMaskFilter(new BlurMaskFilter(Ui.dp(c, 18), BlurMaskFilter.Blur.NORMAL));
        dot.setColor(0xFFFFFFFF);
        inner.setStyle(Paint.Style.STROKE);
        inner.setStrokeCap(Paint.Cap.ROUND);
        inner.setColor(0x66FFFFFF);
    }

    /** How much of the arc is drawn while it sweeps in (0 to 1), and the ping around the dot (0 to 1). */
    private float shown = 1f, ping = -1f;
    private android.animation.ValueAnimator sweepAnim, pingAnim;
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Sweeps the arc in from the top, then keeps a soft ping going around the moving dot. */
    public void animateIn() {
        if (!Ui.motion()) return;
        shown = 0f;
        sweepAnim = android.animation.ValueAnimator.ofFloat(0f, 1f);
        sweepAnim.setDuration(1200);
        sweepAnim.setInterpolator(Ui.EASE);
        sweepAnim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(android.animation.ValueAnimator a) { setMotion((Float) a.getAnimatedValue(), ping); }
        });
        sweepAnim.start();
        pingAnim = android.animation.ValueAnimator.ofFloat(0f, 1f);
        pingAnim.setDuration(1800);
        pingAnim.setStartDelay(1200);
        pingAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        pingAnim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(android.animation.ValueAnimator a) { setMotion(shown, (Float) a.getAnimatedValue()); }
        });
        pingAnim.start();
    }

    /** Sets the sweep-in and ping by hand. For pictures of the motion too. */
    public void setMotion(float sweepShown, float pingAt) {
        shown = sweepShown;
        ping = pingAt;
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        if (sweepAnim != null) sweepAnim.cancel();
        if (pingAnim != null) pingAnim.cancel();
        super.onDetachedFromWindow();
    }

    /** How much of the block has passed, 0 to 1. */
    public void setFraction(float f) {
        fraction = Math.max(0f, Math.min(1f, f));
        invalidate();
    }

    @Override protected void onMeasure(int w, int h) {
        int avail = MeasureSpec.getSize(w);
        int s = Math.min(Ui.dp(getContext(), sizeDp), avail > 0 ? avail : Integer.MAX_VALUE);
        super.onMeasure(MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY));
    }

    @Override protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight());
        float pad = Ui.dp(getContext(), 34);
        r.set(pad, pad, s - pad, s - pad);
        c.drawOval(r, track);
        // Clock ticks around the outside, one every 5 minutes of the face; the passed ones light up.
        float tr = r.width() / 2 + Ui.dp(getContext(), 17);
        for (int i = 0; i < 12; i++) {
            double ta = Math.toRadians(-90 + i * 30);
            boolean lit = i / 12f <= fraction * shown;
            tick.setColor(lit ? from : Ui.MID);
            c.drawCircle((float) (s / 2 + Math.cos(ta) * tr), (float) (s / 2 + Math.sin(ta) * tr), Ui.dp(getContext(), i % 3 == 0 ? 3 : 2), tick);
        }
        // A soft inner highlight on the track, so it reads as a puffy tube.
        inner.setStrokeWidth(Ui.dp(getContext(), 3));
        r2.set(r.left + Ui.dp(getContext(), 3), r.top + Ui.dp(getContext(), 3), r.right - Ui.dp(getContext(), 3), r.bottom - Ui.dp(getContext(), 3));
        c.drawArc(r2, 150, 140, false, inner);
        float sweep = Math.max(2f, 360f * fraction * shown);
        SweepGradient g = new SweepGradient(s / 2, s / 2, new int[]{from, to, from}, new float[]{0f, Math.max(0.05f, fraction), 1f});
        Matrix m = new Matrix();
        m.setRotate(-90, s / 2, s / 2);
        g.setLocalMatrix(m);
        arc.setShader(g);
        glow.setShader(g);
        glow.setAlpha(110);
        c.drawArc(r, -90, sweep, false, glow);
        c.drawArc(r, -90, sweep, false, arc);
        double ang = Math.toRadians(-90 + sweep);
        float cx = (float) (s / 2 + Math.cos(ang) * r.width() / 2), cy = (float) (s / 2 + Math.sin(ang) * r.height() / 2);
        if (ping > 0f && ping < 1f) {
            halo.setStyle(Paint.Style.STROKE);
            halo.setStrokeWidth(Ui.dp(getContext(), 2));
            halo.setColor(to);
            halo.setAlpha(Math.round(150 * (1f - ping)));
            c.drawCircle(cx, cy, Ui.dp(getContext(), 6) + ping * Ui.dp(getContext(), 16), halo);
        }
        // The bead: white with a ring of the part's colour.
        dot.setColor(to);
        c.drawCircle(cx, cy, Ui.dp(getContext(), 11), dot);
        dot.setColor(0xFFFFFFFF);
        c.drawCircle(cx, cy, Ui.dp(getContext(), 7), dot);
    }
}
