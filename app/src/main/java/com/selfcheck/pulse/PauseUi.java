package com.selfcheck.pulse;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.TimeZone;

/**
 * One way to pause and resume, used on every screen: a pill that says what it will do
 * ("Pause" or "Resume"), a sheet with how long to pause, and the words for the paused state.
 */
public final class PauseUi {
    private PauseUi() {}

    /** "Back at 5:30 PM", "Back tomorrow at 9:00 AM" or "Off until you turn it back on". */
    static String headline(Context c, Prefs p) {
        long until = p.pausedUntil();
        if (!p.enabled() || until <= 0) return "Reminders are off";
        return "Back " + when(c, until);
    }

    static String detail(Context c, Prefs p) {
        if (!p.enabled() || p.pausedUntil() <= 0) return "No buzz until you resume. Your history is kept.";
        return "No buzz until then. It starts again by itself.";
    }

    /** Short line for a settings row or a footer. */
    static String shortStatus(Context c, Prefs p) {
        if (!p.paused()) return "On, every " + SettingsUi.intervalText(p.interval());
        if (!p.enabled() || p.pausedUntil() <= 0) return "Paused until you resume";
        return "Paused, back " + when(c, p.pausedUntil());
    }

    private static String when(Context c, long ms) {
        long now = System.currentTimeMillis();
        if (Fmt.sameDayMs(ms, now)) return "at " + Fmt.time(c, ms);
        if (Fmt.sameDayMs(ms, Fmt.addDays(Fmt.startOfDay(now), 1))) return "tomorrow at " + Fmt.time(c, ms);
        return Fmt.day(ms) + " at " + Fmt.time(c, ms);
    }

    static void resume(Context c) {
        Prefs p = new Prefs(c);
        p.setEnabled(true);
        Alarms.reschedule(c);
    }

    /** Pill in a screen's top right corner. It names the action, never the state. */
    static TextView pill(final Activity a, final Runnable after) {
        final Prefs p = new Prefs(a);
        final boolean paused = p.paused();
        TextView t = Ui.text(a, paused ? "Resume" : "Pause", 15, paused ? Ui.ON_INK : Ui.INK, Ui.MEDIUM);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(Ui.dp(a, 44));
        t.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 18), 0);
        GradientDrawable bg = paused ? Ui.round(Ui.INK, Ui.dp(a, 999))
                : Ui.roundStroke(Ui.SURFACE, Ui.dp(a, 999), Ui.dp(a, 1), Ui.STROKE);
        t.setBackground(Ui.ripple(bg, Ui.dp(a, 999), paused ? 0x33FFFFFF : 0x14000000));
        Icon icon = new Icon(a, paused, paused ? Ui.ON_INK : Ui.INK);
        icon.setBounds(0, 0, Ui.dp(a, 14), Ui.dp(a, 14));
        t.setCompoundDrawables(icon, null, null, null);
        t.setCompoundDrawablePadding(Ui.dp(a, 8));
        t.setClickable(true);
        t.setFocusable(true);
        t.setContentDescription(paused ? "Resume reminders" : "Pause reminders");
        Ui.pressable(t);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (paused) { resume(a); after.run(); }
                else ask(a, after);
            }
        });
        return t;
    }

    /** Bottom sheet: how long to pause. */
    static void ask(final Activity a, final Runnable after) {
        final Prefs p = new Prefs(a);
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet = Ui.vbox(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Ui.SHEET);
        float r = Ui.dp(a, 28);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(bg);
        int pd = Ui.dp(a, 24);
        sheet.setPadding(pd, Ui.dp(a, 12), pd, Ui.dp(a, 20));

        View handle = new View(a);
        handle.setBackground(Ui.round(Ui.LINE, Ui.dp(a, 3)));
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 5));
        hl.gravity = Gravity.CENTER_HORIZONTAL;
        sheet.addView(handle, hl);
        sheet.addView(Ui.space(a, 20));
        sheet.addView(Ui.title(a, "Pause *reminders*", 34, Ui.INK));
        TextView sub = Ui.text(a, "No buzz and no pop-up while paused.", 15, Ui.SUB, Ui.REGULAR);
        sub.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 16));
        sheet.addView(sub);

        long now = System.currentTimeMillis();
        long tomorrow = Schedule.windowStart(Fmt.addDays(Fmt.startOfDay(now), 1), p.startMin(), TimeZone.getDefault());
        String[] labels = {"For 30 minutes", "For 1 hour", "For 2 hours", "Until tomorrow", "Until I resume"};
        final long[] untils = {now + 30 * 60000L, now + 60 * 60000L, now + 120 * 60000L, tomorrow, -1};
        String[] hints = {"Back at " + Fmt.time(a, untils[0]), "Back at " + Fmt.time(a, untils[1]),
                "Back at " + Fmt.time(a, untils[2]), "Back at " + Fmt.time(a, tomorrow), "Stays off"};
        LinearLayout group = Ui.group(a);
        for (int i = 0; i < labels.length; i++) {
            final long until = untils[i];
            if (i > 0) group.addView(Ui.divider(a, Ui.LINE_SOFT));
            LinearLayout row = Ui.hbox(a);
            row.setMinimumHeight(Ui.dp(a, 56));
            row.addView(Ui.text(a, labels[i], 16, Ui.INK, Ui.MEDIUM), Ui.weight(1));
            row.addView(Ui.text(a, hints[i], 14, Ui.MUTED, Ui.REGULAR));
            row.setClickable(true);
            row.setBackground(Ui.ripple(Ui.round(0x00000000, Ui.dp(a, 8)), Ui.dp(a, 8)));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (until < 0) p.setEnabled(false);
                    else p.setPausedUntil(until);
                    Alarms.reschedule(a);
                    d.dismiss();
                    after.run();
                }
            });
            group.addView(row, Ui.lp(-1, -2));
        }
        sheet.addView(group, Ui.lp(-1, -2));
        TextView cancel = Ui.text(a, "Cancel", 16, Ui.SUB, Ui.MEDIUM);
        cancel.setGravity(Gravity.CENTER);
        cancel.setMinHeight(Ui.dp(a, 52));
        cancel.setClickable(true);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.cancel(); }
        });
        sheet.addView(cancel, Ui.lpm(a, -1, -2, 0, 8, 0, 0));
        d.setOnCancelListener(new DialogInterface.OnCancelListener() {
            @Override public void onCancel(DialogInterface di) { after.run(); }
        });

        d.setContentView(sheet);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.setWindowAnimations(android.R.style.Animation_InputMethod);
            w.setDimAmount(0.6f);
        }
        d.show();
    }

    /** Two bars (pause) or a triangle (play). */
    static final class Icon extends android.graphics.drawable.Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean play;

        Icon(Context c, boolean play, int color) {
            this.play = play;
            paint.setColor(color);
        }

        @Override public void draw(Canvas c) {
            float w = getBounds().width(), h = getBounds().height();
            if (play) {
                Path tri = new Path();
                tri.moveTo(w * 0.18f, h * 0.08f);
                tri.lineTo(w * 0.92f, h * 0.5f);
                tri.lineTo(w * 0.18f, h * 0.92f);
                tri.close();
                c.drawPath(tri, paint);
            } else {
                float bw = w * 0.28f, rr = bw / 2f;
                c.drawRoundRect(w * 0.14f, h * 0.08f, w * 0.14f + bw, h * 0.92f, rr, rr, paint);
                c.drawRoundRect(w * 0.86f - bw, h * 0.08f, w * 0.86f, h * 0.92f, rr, rr, paint);
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }
}
