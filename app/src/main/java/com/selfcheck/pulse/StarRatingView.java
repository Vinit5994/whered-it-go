package com.selfcheck.pulse;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.CornerPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;

/** Five tappable/draggable stars with a little bounce. Tap the chosen star again to clear it. */
public class StarRatingView extends View {
    public interface Listener { void onRating(int rating); }

    private int rating;
    private Listener listener;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint empty = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path star = new Path();
    private final float[] scale = {1, 1, 1, 1, 1};
    private final int starSizeDp;

    public StarRatingView(Context c, int starSizeDp) {
        super(c);
        this.starSizeDp = starSizeDp;
        CornerPathEffect round = new CornerPathEffect(Ui.dp(c, 3));
        fill.setPathEffect(round);
        empty.setPathEffect(round);
        fill.setColor(Ui.ACCENT);
        empty.setColor(0x00000000);
        outline.setPathEffect(round);
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(Ui.dp(c, 1.6f));
        outline.setColor(Ui.MUTED);
        setClickable(true);
        setContentDescription("Rating, 0 of 5 stars");
    }

    public void setListener(Listener l) { listener = l; }
    /** Hears every change, by touch or by code (the plant preview uses it). */
    private Listener watcher;
    public void setWatcher(Listener l) { watcher = l; }
    public int getRating() { return rating; }

    public void setRating(int r) {
        int was = rating;
        rating = Math.max(0, Math.min(5, r));
        if (rating != was && watcher != null) watcher.onRating(rating);
        setContentDescription("Rating, " + rating + " of 5 stars");
        invalidate();
    }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        int size = Ui.dp(getContext(), starSizeDp);
        int gap = Ui.dp(getContext(), 8);
        int w = resolveSize(size * 5 + gap * 4, wSpec);
        setMeasuredDimension(w, resolveSize(size + Ui.dp(getContext(), 12), hSpec));
    }

    private float cell() { return getWidth() / 5f; }

    @Override protected void onDraw(Canvas canvas) {
        float cell = cell();
        float r = Math.min(cell * 0.46f, getHeight() * 0.46f);
        float cy = getHeight() / 2f;
        for (int i = 0; i < 5; i++) {
            float cx = cell * i + cell / 2f;
            buildStar(cx, cy + r * 0.06f, r * scale[i]);
            if (i < rating) {
                canvas.drawPath(star, fill);
            } else {
                canvas.drawPath(star, empty);
                canvas.drawPath(star, outline);
            }
        }
    }

    private void buildStar(float cx, float cy, float r) {
        star.reset();
        float inner = r * 0.48f;
        for (int k = 0; k < 10; k++) {
            double a = -Math.PI / 2 + k * Math.PI / 5;
            float rr = (k % 2 == 0) ? r : inner;
            float x = cx + (float) (Math.cos(a) * rr);
            float y = cy + (float) (Math.sin(a) * rr);
            if (k == 0) star.moveTo(x, y); else star.lineTo(x, y);
        }
        star.close();
    }

    private boolean clearOnUp;
    private boolean moved;

    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE || a == MotionEvent.ACTION_UP) {
            int r = (int) Math.max(1, Math.min(5, Math.floor(e.getX() / cell()) + 1));
            if (a == MotionEvent.ACTION_DOWN) {
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                clearOnUp = r == rating;
                moved = false;
            } else if (r != rating) {
                moved = true;
            }
            if (a == MotionEvent.ACTION_UP && clearOnUp && !moved && r == rating) {
                rating = 0;
                setContentDescription("Rating, 0 of 5 stars");
                if (listener != null) listener.onRating(0);
                invalidate();
                performClick();
                return true;
            }
            if (r != rating) {
                rating = r;
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                bounce(r - 1);
                setContentDescription("Rating, " + rating + " of 5 stars");
                if (listener != null) listener.onRating(rating);
                invalidate();
            }
            if (a == MotionEvent.ACTION_UP) performClick();
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override public boolean performClick() { return super.performClick(); }

    private void bounce(final int idx) {
        ValueAnimator va = ValueAnimator.ofFloat(0.6f, 1f);
        va.setDuration(380);
        va.setInterpolator(new OvershootInterpolator(3f));
        va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator anim) {
                scale[idx] = (Float) anim.getAnimatedValue();
                invalidate();
            }
        });
        va.start();
    }
}
