package com.selfcheck.pulse;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.widget.TextView;

/**
 * A big number whose changed digits roll like an odometer: the old digit slides down and fades,
 * the new one drops in from above. Digits that stay the same don't move.
 */
public class RollText extends TextView {
    private String from = "", to = "";
    private float t = 1f;
    private ValueAnimator anim;

    public RollText(Context c) { super(c); }

    /** Sets the text, rolling the digits that changed. */
    public void roll(String s) {
        String old = getText().toString();
        if (old.equals(s)) return;
        setText(s);
        if (!Ui.motion() || old.length() != s.length()) { t = 1f; return; }
        from = old;
        to = s;
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(520);
        anim.setInterpolator(Ui.EASE);
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) { setRoll((Float) a.getAnimatedValue()); }
        });
        anim.start();
    }

    /** Draws the roll at a point between the old and new text (0 = old, 1 = new). For pictures of the motion too. */
    public void setRoll(String old, String now, float at) {
        setText(now);
        from = old;
        to = now;
        setRoll(at);
    }

    private void setRoll(float at) {
        t = at;
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        if (anim != null) anim.cancel();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas c) {
        Layout l = getLayout();
        if (t >= 1f || l == null || from.length() != to.length() || !to.contentEquals(getText())) {
            super.onDraw(c);
            return;
        }
        Paint p = getPaint();
        p.setColor(getCurrentTextColor());
        int base = p.getAlpha();
        float x0 = getCompoundPaddingLeft() + l.getLineLeft(0);
        float y = getExtendedPaddingTop() + l.getLineBaseline(0);
        float drop = getTextSize() * 0.62f;
        c.save();
        c.clipRect(0, 0, getWidth(), getHeight());
        for (int i = 0; i < to.length(); i++) {
            float x = x0 + p.measureText(to, 0, i);
            char a = from.charAt(i), b = to.charAt(i);
            if (a == b) {
                p.setAlpha(base);
                c.drawText(to, i, i + 1, x, y, p);
                continue;
            }
            // Each changed digit starts a little after the one to its left, like a real counter.
            float local = Math.max(0f, Math.min(1f, (t - 0.08f * (to.length() - 1 - i)) / 0.85f));
            p.setAlpha(Math.round(base * (1f - local)));
            c.drawText(from, i, i + 1, x, y + local * drop, p);
            p.setAlpha(Math.round(base * local));
            c.drawText(to, i, i + 1, x, y - (1f - local) * drop, p);
        }
        p.setAlpha(base);
        c.restore();
    }
}
