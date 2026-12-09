package com.selfcheck.pulse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.LinearLayout;

/**
 * The marks for the two parts of the app, drawn in white on a rounded square of the part's colour:
 * a clock for Time (orange) and a phone with a feed for Scroll (indigo).
 */
public final class PartIcon extends Drawable {
    public static final int TIME = 0, SCROLL = 1;

    private final int kind;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    public PartIcon(int kind) { this.kind = kind; }

    public static int color(int kind) { return kind == TIME ? Ui.ACCENT : Ui.SCROLL; }

    /** A square view of the icon, sizeDp wide. */
    public static View view(Context c, int kind, int sizeDp) {
        View v = new View(c);
        v.setBackground(new PartIcon(kind));
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, sizeDp), Ui.dp(c, sizeDp)));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    @Override public void draw(Canvas c) {
        float w = getBounds().width(), h = getBounds().height();
        float s = Math.min(w, h) / 100f;
        c.save();
        c.translate(getBounds().left, getBounds().top);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color(kind));
        r.set(0, 0, 100 * s, 100 * s);
        c.drawRoundRect(r, 28 * s, 28 * s, p);
        p.setColor(0xFFFFFFFF);
        p.setStrokeCap(Paint.Cap.ROUND);
        if (kind == TIME) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(8 * s);
            c.drawCircle(50 * s, 52 * s, 26 * s, p);
            c.drawLine(50 * s, 52 * s, 50 * s, 36 * s, p);
            c.drawLine(50 * s, 52 * s, 61 * s, 59 * s, p);
        } else {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(7 * s);
            r.set(32 * s, 20 * s, 68 * s, 80 * s);
            c.drawRoundRect(r, 9 * s, 9 * s, p);
            p.setStyle(Paint.Style.FILL);
            r.set(41 * s, 33 * s, 59 * s, 49 * s);
            c.drawRoundRect(r, 3 * s, 3 * s, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(6 * s);
            c.drawLine(42 * s, 59 * s, 58 * s, 59 * s, p);
            c.drawLine(42 * s, 68 * s, 52 * s, 68 * s, p);
        }
        c.restore();
    }

    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
