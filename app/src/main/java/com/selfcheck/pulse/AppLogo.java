package com.selfcheck.pulse;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Simple marks for the four apps the Scroll part counts, drawn in code so each is easy to spot:
 * a camera on a warm gradient (Instagram), a play button (YouTube), a bold S on yellow (Snapchat)
 * and a P on red (Pinterest). Drawn on a 100 x 100 grid and scaled to the bounds.
 */
public final class AppLogo extends Drawable {
    private final String pkg;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();

    public AppLogo(String pkg) { this.pkg = pkg; }

    @Override public void draw(Canvas c) {
        float w = getBounds().width(), h = getBounds().height();
        float s = Math.min(w, h) / 100f;
        c.save();
        c.translate(getBounds().left + (w - 100 * s) / 2, getBounds().top + (h - 100 * s) / 2);
        c.scale(s, s);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        r.set(0, 0, 100, 100);
        if (ScrollCount.INSTAGRAM.equals(pkg)) instagram(c);
        else if (ScrollCount.YOUTUBE.equals(pkg)) youtube(c);
        else if (ScrollCount.SNAPCHAT.equals(pkg)) snapchat(c);
        else pinterest(c);
        c.restore();
    }

    private void instagram(Canvas c) {
        p.setShader(new LinearGradient(0, 100, 100, 0,
                new int[]{0xFFFFC54D, 0xFFF77737, 0xFFE1306C, 0xFFC13584, 0xFF7A3CD8},
                null, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, 28, 28, p);
        p.setShader(null);
        p.setColor(0xFFFFFFFF);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(7.5f);
        r.set(22, 22, 78, 78);
        c.drawRoundRect(r, 17, 17, p);
        c.drawCircle(50, 50, 13, p);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(66.5f, 33.5f, 4.5f, p);
    }

    private void youtube(Canvas c) {
        p.setColor(0xFFFF1F1F);
        c.drawRoundRect(r, 28, 28, p);
        p.setColor(0xFFFFFFFF);
        r.set(17, 28, 83, 72);
        c.drawRoundRect(r, 14, 14, p);
        p.setColor(0xFFFF1F1F);
        path.reset();
        path.moveTo(43, 38);
        path.lineTo(62, 50);
        path.lineTo(43, 62);
        path.close();
        c.drawPath(path, p);
    }

    private void snapchat(Canvas c) {
        // Snapchat's yellow with a bold S of our own, so the colour does the work.
        p.setColor(0xFFFFFC00);
        c.drawRoundRect(r, 28, 28, p);
        p.setColor(0xFF111111);
        p.setTypeface(Ui.BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(62);
        Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText("S", 50, 50 - (fm.ascent + fm.descent) / 2, p);
    }

    private void pinterest(Canvas c) {
        p.setColor(0xFFE60023);
        c.drawRoundRect(r, 28, 28, p);
        p.setColor(0xFFFFFFFF);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(9);
        // The stem leans down to a point, like a pin.
        c.drawLine(46, 42, 38, 82, p);
        // The bowl of the P.
        path.reset();
        path.moveTo(37, 40);
        path.cubicTo(40, 22, 72, 20, 71, 42);
        path.cubicTo(70, 58, 55, 63, 46, 57);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }

    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
