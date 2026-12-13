package com.selfcheck.pulse;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * The icon for each app the Scroll part counts. It is the app's own icon, read from the phone, so it is
 * always the real, current one and nothing of theirs is copied into this app. If the app isn't installed,
 * a plain tile with its first letter stands in.
 */
public final class AppLogo extends Drawable {
    private final String letter;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    private AppLogo(String letter) { this.letter = letter; }

    /** The installed app's own icon, or a letter tile when it isn't on the phone. */
    public static Drawable of(Context c, ScrollCount.App app) {
        try {
            return c.getPackageManager().getApplicationIcon(app.pkg);
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return new AppLogo(app.letter);
        }
    }

    public static Drawable of(Context c, String pkg) {
        ScrollCount.App app = ScrollCount.app(pkg);
        return app != null ? of(c, app) : new AppLogo("?");
    }

    @Override public void draw(Canvas c) {
        float w = getBounds().width(), h = getBounds().height(), s = Math.min(w, h);
        float left = getBounds().left + (w - s) / 2, top = getBounds().top + (h - s) / 2;
        r.set(left, top, left + s, top + s);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Ui.LINE);
        c.drawRoundRect(r, s * 0.24f, s * 0.24f, p);
        p.setColor(Ui.INK);
        p.setTypeface(Ui.BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(s * 0.5f);
        Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText(letter, r.centerX(), r.centerY() - (fm.ascent + fm.descent) / 2, p);
    }

    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
