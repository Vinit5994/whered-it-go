package com.selfcheck.pulse;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.Locale;

/** Rounded bars: one value (0-5) per day, today in the accent colour. A value <= 0 shows a short grey stub. */
public class BarChartView extends View {
    private float[] values = new float[0];
    private String[] labels = new String[0];
    private int highlight = -1;
    private float anim = 0;
    private float max = 5f;
    private boolean whole = false;
    private int accent = Ui.ACCENT;
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ghost = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint val = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    public BarChartView(Context c) {
        super(c);
        ghost.setColor(Ui.LINE);
        label.setColor(Ui.MUTED);
        label.setTypeface(Ui.MEDIUM);
        label.setTextAlign(Paint.Align.CENTER);
        label.setTextSize(Ui.dp(c, 13));
        val.setColor(Ui.SUB);
        val.setTypeface(Ui.MEDIUM);
        val.setTextAlign(Paint.Align.CENTER);
        val.setTextSize(Ui.dp(c, 11));
        grid.setColor(0x00000000);
        grid.setStrokeWidth(Ui.dp(c, 1));
    }

    /** Counts instead of ratings: bars scale to {@code max} and labels are whole numbers. */
    public void setScale(float max, boolean whole, int accent) {
        this.max = max <= 0 ? 1 : max;
        this.whole = whole;
        this.accent = accent;
    }

    public void setData(float[] values, String[] labels, int highlight) {
        this.values = values;
        this.labels = labels;
        this.highlight = highlight;
        ValueAnimator va = ValueAnimator.ofFloat(0, 1);
        va.setDuration(800);
        va.setInterpolator(new DecelerateInterpolator(1.6f));
        va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                anim = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        va.start();
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(resolveSize(Ui.dp(getContext(), 300), w), Ui.dp(getContext(), 180));
    }

    @Override protected void onDraw(Canvas c) {
        int n = values.length;
        if (n == 0) return;
        float top = Ui.dp(getContext(), 18);
        float bottom = getHeight() - Ui.dp(getContext(), 22);
        float h = bottom - top;
        float cell = getWidth() / (float) n;
        float bw = Math.min(cell * 0.78f, Ui.dp(getContext(), 40));
        float rad = Ui.dp(getContext(), 8);
        for (int i = 0; i < n; i++) {
            float cx = cell * i + cell / 2f;
            float v = values[i];
            if (v <= 0) {
                float stub = Ui.dp(getContext(), 6);
                r.set(cx - bw / 2, bottom - stub, cx + bw / 2, bottom);
                c.drawRoundRect(r, stub / 2, stub / 2, ghost);
            } else {
                float bh = Math.max(Ui.dp(getContext(), 10), h * Math.min(1f, v / max) * anim);
                r.set(cx - bw / 2, bottom - bh, cx + bw / 2, bottom);
                if (i == highlight) {
                    int to = accent == Ui.SCROLL ? Ui.SCROLL_2 : accent == Ui.ACCENT ? Ui.ACCENT_2 : accent;
                    bar.setShader(new android.graphics.LinearGradient(0, r.top, 0, r.bottom, accent, to, android.graphics.Shader.TileMode.CLAMP));
                } else {
                    bar.setShader(null);
                    bar.setColor(0xFF2C2C32);
                }
                c.drawRoundRect(r, rad, rad, bar);
                val.setColor(i == highlight ? Ui.INK : Ui.MUTED);
                if (anim > 0.95f) c.drawText(whole ? String.valueOf(Math.round(v)) : String.format(Locale.US, "%.1f", v), cx, bottom - bh - Ui.dp(getContext(), 5), val);
            }
            label.setColor(i == highlight ? Ui.INK : Ui.MUTED);
            label.setTypeface(i == highlight ? Ui.BOLD : Ui.MEDIUM);
            if (i < labels.length) c.drawText(labels[i], cx, getHeight() - Ui.dp(getContext(), 4), label);
        }
    }
}
