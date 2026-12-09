package com.selfcheck.pulse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** The app mark: a warm white ring on a dark rounded square, with an ember dot at the top. */
public class LogoView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int sizeDp;

    public LogoView(Context c, int sizeDp) {
        super(c);
        this.sizeDp = sizeDp;
        setContentDescription(Ui.APP_NAME);
    }

    @Override protected void onMeasure(int w, int h) {
        int s = Ui.dp(getContext(), sizeDp);
        setMeasuredDimension(s, s);
    }

    @Override protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()) / 200f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF17171A);
        c.drawRoundRect(0, 0, 200 * s, 200 * s, 48 * s, 48 * s, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2 * s);
        p.setColor(Ui.STROKE);
        c.drawRoundRect(1 * s, 1 * s, 199 * s, 199 * s, 47 * s, 47 * s, p);
        p.setStrokeWidth(12 * s);
        p.setColor(Ui.INK);
        c.drawCircle(100 * s, 104 * s, 50 * s, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Ui.ACCENT);
        c.drawCircle(100 * s, 54 * s, 17 * s, p);
    }
}
