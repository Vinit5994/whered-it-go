package com.selfcheck.pulse;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The Reels and Shorts count on Today and in Settings, and the steps to switch the counter on. */
public final class ScrollUi {
    private ScrollUi() {}

    /** Today: today's counts, or an invitation to switch the counter on. */
    static View todayCard(final Activity a) {
        long now = System.currentTimeMillis();
        LinearLayout card = Ui.vbox(a);
        card.setBackground(Ui.round(Ui.SURFACE, Ui.dp(a, 20)));
        int pd = Ui.dp(a, 18);
        card.setPadding(pd, Ui.dp(a, 16), pd, Ui.dp(a, 16));
        if (ScrollCount.serviceOn(a)) {
            card.addView(Ui.label(a, "Scrolled today", Ui.MUTED));
            card.addView(Ui.space(a, 8));
            LinearLayout row = Ui.hbox(a);
            row.addView(count(a, ScrollCount.reels(a, now), "Instagram Reels"), Ui.weight(1));
            row.addView(count(a, ScrollCount.shorts(a, now), "YouTube Shorts"), Ui.weight(1));
            card.addView(row, Ui.lp(-1, -2));
            card.setContentDescription("Scrolled today: " + ScrollCount.reelsText(ScrollCount.reels(a, now))
                    + ", " + ScrollCount.shortsText(ScrollCount.shorts(a, now)));
        } else {
            card.addView(Ui.text(a, "Count your Reels and Shorts", 17, Ui.INK, Ui.MEDIUM));
            TextView sub = Ui.text(a, "See how many you scroll each day, with a quick count when you open Instagram.", 14, Ui.SUB, Ui.REGULAR);
            sub.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 14));
            card.addView(sub);
            TextView on = Ui.softButton(a, "Turn it on");
            on.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { howTo(a); }
            });
            card.addView(on, Ui.lp(-1, -2));
        }
        return card;
    }

    private static View count(Activity a, int n, String what) {
        LinearLayout c = Ui.vbox(a);
        TextView v = Ui.title(a, String.valueOf(n), 34, Ui.INK);
        v.setMaxLines(1);
        c.addView(v);
        c.addView(Ui.text(a, what, 13, Ui.SUB, Ui.REGULAR));
        return c;
    }

    /** Settings: status, the Instagram popup switch, and how the count works. */
    static View settingsGroup(final Activity a, final SettingsUi s) {
        LinearLayout g = Ui.group(a);
        final boolean on = ScrollCount.serviceOn(a);
        LinearLayout status = Ui.hbox(a);
        status.setMinimumHeight(Ui.dp(a, 64));
        LinearLayout texts = Ui.vbox(a);
        texts.addView(Ui.text(a, "Reel counter", 16, Ui.INK, Ui.REGULAR));
        long now = System.currentTimeMillis();
        TextView d = Ui.text(a, on ? "Today: " + ScrollCount.reelsText(ScrollCount.reels(a, now)) + ", "
                + ScrollCount.shortsText(ScrollCount.shorts(a, now)) : "Counts Instagram Reels and YouTube Shorts", 13, Ui.MUTED, Ui.REGULAR);
        d.setPadding(0, Ui.dp(a, 2), Ui.dp(a, 10), 0);
        texts.addView(d);
        status.addView(texts, Ui.weight(1));
        if (on) {
            status.addView(Ui.text(a, "On", 15, Ui.GREEN, Ui.MEDIUM));
        } else {
            TextView b = Ui.text(a, "Turn on", 15, 0xFFFFFFFF, Ui.MEDIUM);
            b.setGravity(Gravity.CENTER);
            b.setMinHeight(Ui.dp(a, 40));
            b.setPadding(Ui.dp(a, 16), 0, Ui.dp(a, 16), 0);
            b.setBackground(Ui.ripple(Ui.round(Ui.INK, Ui.dp(a, 999)), Ui.dp(a, 999), 0x33FFFFFF));
            b.setClickable(true);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { howTo(a); }
            });
            status.addView(b);
        }
        g.addView(status);
        g.addView(Ui.divider(a, Ui.LINE_SOFT));
        g.addView(s.switchRow("Show it when Instagram opens", "A small card with today's count, for a few seconds",
                ScrollCount.popupOn(a), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean v) { ScrollCount.setPopupOn(a, v); }
                }));
        g.addView(Ui.divider(a, Ui.LINE_SOFT));
        TextView how = Ui.linkButton(a, on ? "How it counts" : "How to turn it on", Ui.INK);
        how.setMinHeight(Ui.dp(a, 56));
        how.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { howTo(a); }
        });
        g.addView(how);
        return g;
    }

    /** Bottom sheet with the two steps to switch the counter on (Accessibility, then restricted settings if asked). */
    static void howTo(final Activity a) {
        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet = Ui.vbox(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Ui.BG);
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
        sheet.addView(Ui.title(a, "Turn on the reel counter", 26, Ui.INK));
        TextView sub = Ui.text(a, "Android lets an app see scrolling only through Accessibility, so it's switched on there.", 15, Ui.SUB, Ui.REGULAR);
        sub.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 16));
        sheet.addView(sub);

        LinearLayout steps = Ui.group(a);
        steps.setPadding(Ui.dp(a, 16), Ui.dp(a, 6), Ui.dp(a, 16), Ui.dp(a, 6));
        steps.addView(step(a, "1", "Tap Open settings, find " + Ui.APP_NAME + " (often under Downloaded apps) and turn it on."));
        steps.addView(Ui.divider(a, Ui.LINE_SOFT));
        steps.addView(step(a, "2", "If it says Restricted setting: tap App info, then the ⋮ menu at the top right, then Allow restricted settings. Then do step 1 again."));
        sheet.addView(steps, Ui.lp(-1, -2));

        TextView note = Ui.text(a, "It only watches Instagram and YouTube, notices when Reels or Shorts move to the next video, and never reads what's on screen. The count is close, not exact, and stays on this phone.", 13, Ui.MUTED, Ui.REGULAR);
        note.setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 16));
        sheet.addView(note);

        TextView open = Ui.primaryButton(a, "Open settings");
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                go(a, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });
        sheet.addView(open, Ui.lp(-1, -2));
        TextView info = Ui.softButton(a, "App info");
        info.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                d.dismiss();
                go(a, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName())));
            }
        });
        sheet.addView(info, Ui.lpm(a, -1, -2, 0, 10, 0, 0));

        d.setContentView(sheet);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.setWindowAnimations(android.R.style.Animation_InputMethod);
            w.setDimAmount(0.35f);
        }
        d.show();
    }

    private static View step(Activity a, String n, String text) {
        LinearLayout row = Ui.hbox(a);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 12));
        TextView num = Ui.text(a, n, 14, 0xFFFFFFFF, Ui.MEDIUM);
        num.setGravity(Gravity.CENTER);
        num.setBackground(Ui.round(Ui.INK, Ui.dp(a, 12)));
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(Ui.dp(a, 24), Ui.dp(a, 24));
        nl.rightMargin = Ui.dp(a, 12);
        row.addView(num, nl);
        row.addView(Ui.text(a, text, 15, Ui.INK, Ui.REGULAR), Ui.weight(1));
        return row;
    }

    private static void go(Activity a, Intent i) {
        try {
            a.startActivity(i);
        } catch (RuntimeException e) {
            try {
                a.startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (RuntimeException ignored) {}
        }
    }
}
