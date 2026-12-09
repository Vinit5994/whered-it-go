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
 * a sprout for Time (leaf green) and a falling leaf for Scroll (autumn amber).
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
            // A sprout: the day you grow.
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(7 * s);
            c.drawLine(50 * s, 80 * s, 50 * s, 46 * s, p);
            p.setStyle(Paint.Style.FILL);
            leaf(c, 50 * s, 50 * s, 30 * s, 13 * s, -38);
            leaf(c, 50 * s, 56 * s, 24 * s, 11 * s, -146);
        } else {
            // A falling leaf: the time that blows away while you scroll.
            p.setStyle(Paint.Style.FILL);
            leaf(c, 30 * s, 62 * s, 44 * s, 19 * s, -40);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(4 * s);
            p.setColor(color(kind));
            c.drawLine(36 * s, 57 * s, 58 * s, 39 * s, p);
            p.setColor(0xFFFFFFFF);
            p.setStrokeWidth(5 * s);
            c.drawLine(24 * s, 74 * s, 31 * s, 66 * s, p);
        }
        c.restore();
    }

    private final android.graphics.Path path = new android.graphics.Path();

    private void leaf(Canvas c, float x, float y, float len, float wid, float deg) {
        c.save();
        c.rotate(deg, x, y);
        path.reset();
        path.moveTo(x, y);
        path.cubicTo(x + len * 0.3f, y - wid, x + len * 0.8f, y - wid, x + len, y);
        path.cubicTo(x + len * 0.8f, y + wid * 0.7f, x + len * 0.3f, y + wid * 0.7f, x, y);
        c.drawPath(path, p);
        c.restore();
    }

    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
