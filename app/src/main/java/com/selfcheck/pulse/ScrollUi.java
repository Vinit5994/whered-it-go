package com.selfcheck.pulse;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Everything the Scroll part shows: its tab, its settings, its setup steps and the turn-on sheet. */
public final class ScrollUi {
    private ScrollUi() {}

    // ---------------- Scroll tab ----------------

    /** Count the big number up and grow the bar on this draw (the tab was just opened). */
    static boolean animate;

    /** Fills the Scroll tab below its title: today's total, each app, and the last 7 days. */
    static void body(final Activity a, LinearLayout col, List<View> anim, final Runnable setUp, final Runnable openSettings) {
        long now = System.currentTimeMillis();
        if (!ScrollCount.tracking(a) || !ScrollCount.serviceOn(a)) {
            View card = offCard(a, ScrollCount.tracking(a), setUp);
            col.addView(card, Ui.lp(-1, -2));
            anim.add(card);
            return;
        }

        // Today's total, against yesterday
        int today = ScrollCount.total(a, now);
        int yesterday = ScrollCount.total(a, Fmt.addDays(Fmt.startOfDay(now), -1));
        LinearLayout hero = Ui.vbox(a);
        LinearLayout figRow = Ui.hbox(a);
        figRow.setGravity(Gravity.BOTTOM);
        TextView big = Ui.figure(a, String.valueOf(today), Ui.screenWidthDp(a) < 360 ? 120 : 150, Ui.INK);
        figRow.addView(big);
        if (animate) Ui.countUp(big, today, 150);
        TextView unit = Ui.text(a, "scrolled\ntoday", 26, Ui.SUB, Ui.SERIF_ITALIC);
        unit.setLineSpacing(0, 0.85f);
        unit.setPadding(Ui.dp(a, 12), 0, 0, Ui.dp(a, 22));
        figRow.addView(unit);
        hero.addView(figRow, Ui.lpm(a, -1, -2, 0, 6, 0, 10));
        String vs;
        int trend = 0;
        if (yesterday == 0 && today == 0) vs = "Nothing yet. Open an app and it starts counting.";
        else if (yesterday == 0) vs = "Reels, posts, stories, Shorts and pins together";
        else if (today < yesterday) { vs = (yesterday - today) + " fewer than yesterday so far"; trend = -1; }
        else if (today > yesterday) { vs = (today - yesterday) + " more than all of yesterday"; trend = 1; }
        else vs = "Same as all of yesterday";
        TextView vsv = Ui.text(a, (trend < 0 ? "↓  " : trend > 0 ? "↑  " : "") + vs, 13, trend < 0 ? Ui.GREEN : trend > 0 ? Ui.RED : Ui.SUB, Ui.MEDIUM);
        if (trend != 0) {
            vsv.setBackground(Ui.round(trend < 0 ? 0xFFE4F6EE : 0xFFFDE9E7, Ui.dp(a, 999)));
            vsv.setPadding(Ui.dp(a, 12), Ui.dp(a, 6), Ui.dp(a, 12), Ui.dp(a, 6));
        }
        hero.addView(vsv, new LinearLayout.LayoutParams(-2, -2));
        hero.setContentDescription("Scrolled today: " + today + ". " + vs);
        final Runnable redraw = new Runnable() {
            @Override public void run() { a.recreate(); }
        };
        hero.addView(limitLine(a, today, a instanceof MainActivity ? new Runnable() {
            @Override public void run() { ((MainActivity) a).refresh(); }
        } : redraw), new LinearLayout.LayoutParams(-2, -2));
        col.addView(hero, Ui.lp(-1, -2));
        anim.add(hero);
        col.addView(Ui.space(a, 24));

        // Their guess from setup against a real, full day
        View guess = guessCard(a, ScrollCount.guessReels(a), yesterday);
        if (guess != null) {
            col.addView(guess, Ui.lp(-1, -2));
            anim.add(guess);
            col.addView(Ui.space(a, 24));
        }

        // Each app's share of today, as one bar
        int on = 0;
        for (ScrollCount.App app : ScrollCount.APPS) if (ScrollCount.counted(a, app.pkg)) on++;
        int[] vals = new int[on], cols = new int[on];
        int k = 0;
        for (ScrollCount.App app : ScrollCount.APPS) {
            if (!ScrollCount.counted(a, app.pkg)) continue;
            vals[k] = ScrollCount.appTotal(a, app, now);
            cols[k++] = app.color;
        }
        StackBar share = new StackBar(a);
        share.setData(vals, cols);
        if (animate) share.animateIn(250);
        share.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        col.addView(share, Ui.lp(-1, -2));
        anim.add(share);
        col.addView(Ui.space(a, 14));

        // One row per app
        LinearLayout apps = Ui.group(a);
        boolean first = true;
        for (ScrollCount.App app : ScrollCount.APPS) {
            if (!ScrollCount.counted(a, app.pkg)) continue;
            if (!first) apps.addView(Ui.divider(a, Ui.LINE_SOFT));
            first = false;
            apps.addView(appRow(a, app, now));
        }
        if (first) apps.addView(Ui.text(a, "No apps picked. Choose some in Settings.", 15, Ui.MUTED, Ui.REGULAR));
        View locked = lockedRow(a);
        if (locked != null) {
            apps.addView(Ui.divider(a, Ui.LINE_SOFT));
            apps.addView(locked);
        }
        col.addView(apps, Ui.lp(-1, -2));
        anim.add(apps);
        col.addView(Ui.space(a, 28));

        // Last 7 days
        LinearLayout week = Ui.vbox(a);
        LinearLayout wh = Ui.hbox(a);
        wh.addView(Ui.label(a, "Last 7 days", Ui.MUTED), Ui.weight(1));
        float[] values = new float[7];
        String[] labels = new String[7];
        SimpleDateFormat letter = new SimpleDateFormat("EEE", Locale.getDefault());
        long sod = Fmt.startOfDay(now);
        int sum = 0, days = 0;
        float max = 1;
        for (int i = 0; i < 7; i++) {
            long ds = Fmt.startOfDay(Fmt.addDays(sod, i - 6));
            int n = ScrollCount.total(a, ds);
            values[i] = n == 0 ? -1 : n;
            labels[i] = letter.format(new Date(ds));
            max = Math.max(max, n);
            if (n > 0) { sum += n; days++; }
        }
        if (days > 0) wh.addView(Ui.text(a, "About " + Math.round(sum / (float) days) + " a day", 13, Ui.MUTED, Ui.MEDIUM));
        week.addView(wh, Ui.lp(-1, -2));
        week.addView(Ui.space(a, 8));
        BarChartView chart = new BarChartView(a);
        chart.setScale(max * 1.18f, true, Ui.SCROLL);
        chart.setData(values, labels, 6);
        chart.setContentDescription("Scrolled per day, last 7 days");
        week.addView(chart, Ui.lp(-1, -2));
        col.addView(week, Ui.lp(-1, -2));
        anim.add(week);

        col.addView(Ui.grow(a));
        col.addView(Ui.space(a, 16));
        TextView more = Ui.linkButton(a, "Apps and the pop-up count", Ui.INK);
        more.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openSettings.run(); }
        });
        col.addView(more);
        TextView note = Ui.text(a, "Counts are close, not exact, and stay on this phone.", 13, Ui.MUTED, Ui.REGULAR);
        col.addView(note);
    }

    private static View appRow(Activity a, ScrollCount.App app, long now) {
        LinearLayout row = Ui.hbox(a);
        row.setMinimumHeight(Ui.dp(a, 72));
        row.setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 14));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40));
        bl.rightMargin = Ui.dp(a, 14);
        row.addView(badge(a, app, 40), bl);
        LinearLayout texts = Ui.vbox(a);
        texts.addView(Ui.heading(a, app.name, 16, Ui.INK));
        TextView d = Ui.text(a, ScrollCount.breakdown(a, app, now), 13, Ui.MUTED, Ui.REGULAR);
        d.setMaxLines(2);
        d.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(d);
        row.addView(texts, Ui.weight(1));
        int n = ScrollCount.appTotal(a, app, now);
        TextView num = Ui.figure(a, String.valueOf(n), 34, n > 0 ? Ui.INK : Ui.MID);
        num.setPadding(Ui.dp(a, 10), 0, 0, 0);
        row.addView(num);
        row.setContentDescription(app.name + ": " + n + ". " + ScrollCount.breakdown(a, app, now));
        return row;
    }

    /** The app's own icon from the phone (a letter tile if it isn't installed). */
    static View badge(Context c, ScrollCount.App app, int sizeDp) {
        View t = new View(c);
        t.setBackground(AppLogo.of(c, app));
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return t;
    }

    /** The app badges in a row. */
    static View badges(Context c, int sizeDp) {
        LinearLayout row = Ui.hbox(c);
        for (int i = 0; i < ScrollCount.APPS.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(c, sizeDp), Ui.dp(c, sizeDp));
            if (i > 0) lp.leftMargin = Ui.dp(c, 8);
            row.addView(badge(c, ScrollCount.APPS[i], sizeDp), lp);
        }
        return row;
    }

    /** Shown on the Scroll tab before it counts: either not chosen yet, or one step left. */
    static View offCard(final Activity a, boolean chosen, final Runnable setUp) {
        LinearLayout card = Ui.vbox(a);
        card.setBackground(Ui.card(a, 28));
        int pd = Ui.dp(a, 24);
        card.setPadding(pd, pd, pd, pd);
        card.addView(PartIcon.view(a, PartIcon.SCROLL, 52));
        card.addView(Ui.space(a, 22));
        card.addView(Ui.label(a, chosen ? "One step left" : "Not set up", Ui.SCROLL));
        card.addView(Ui.space(a, 8));
        card.addView(Ui.title(a, chosen ? "Turn on the *counter*" : "Count what you *scroll*", 36, Ui.INK));
        TextView sub = Ui.text(a, chosen
                ? "Android only lets an app notice scrolling through Accessibility. You switch it on once, in your phone's settings."
                : "See how many reels, posts, stories, Shorts and pins you go through each day, with a quick count when you open one of these apps.",
                15, Ui.SUB, Ui.REGULAR);
        sub.setLineSpacing(0, 1.1f);
        sub.setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 18));
        card.addView(sub);
        card.addView(badges(a, 32));
        card.addView(Ui.space(a, 22));
        TextView on = Ui.colorButton(a, chosen ? "Turn it on" : "Set up Scroll", Ui.SCROLL);
        on.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setUp.run(); }
        });
        card.addView(on, Ui.lp(-1, -2));
        return card;
    }

    // ---------------- Setup steps ----------------

    /** One switch per app, in the Scroll colour. On Free only one app counts; switching on another offers a swap or Pro. */
    static View appsGroup(final Activity a, final SettingsUi s, final Runnable onChange) {
        final LinearLayout g = Ui.group(a);
        fillApps(a, s, g, onChange);
        return g;
    }

    private static void fillApps(final Activity a, final SettingsUi s, final LinearLayout g, final Runnable onChange) {
        g.removeAllViews();
        final boolean pro = Pro.active(a);
        for (int i = 0; i < ScrollCount.APPS.length; i++) {
            final ScrollCount.App app = ScrollCount.APPS[i];
            if (i > 0) g.addView(Ui.divider(a, Ui.LINE_SOFT));
            LinearLayout row = Ui.hbox(a);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(Ui.dp(a, 32), Ui.dp(a, 32));
            bl.rightMargin = Ui.dp(a, 14);
            row.addView(badge(a, app, 32), bl);
            final boolean free = pro || app.pkg.equals(Pro.freeApp(a));
            String desc = free ? app.what() : "Pro · " + app.what();
            row.addView(s.switchRow(app.name, desc, ScrollCount.counted(a, app.pkg), new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(final CompoundButton b, boolean v) {
                    if (v && !free) {
                        b.setOnCheckedChangeListener(null);
                        b.setChecked(false);
                        b.setOnCheckedChangeListener(this);
                        swap(a, app, new Runnable() {
                            @Override public void run() { fillApps(a, s, g, onChange); if (onChange != null) onChange.run(); }
                        });
                        return;
                    }
                    ScrollCount.setAppOn(a, app.pkg, v);
                    if (onChange != null) onChange.run();
                }
            }, Ui.SCROLL), Ui.weight(1));
            g.addView(row, Ui.lp(-1, -2));
        }
    }

    /** "Free counts one app": count this one instead, or see Pro. */
    static void swap(final Activity a, final ScrollCount.App app, final Runnable done) {
        String now = Story.appName(Pro.freeApp(a));
        new android.app.AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                .setTitle("Free counts one app")
                .setMessage("You're counting " + now + ". Count " + app.name + " instead, or get Pro to count all five.")
                .setPositiveButton("See Pro", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        PaywallActivity.open(a, PaywallActivity.FROM_APP + app.pkg);
                    }
                })
                .setNegativeButton("Count " + app.name, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        Pro.setFreeApp(a, app.pkg);
                        ScrollCount.setAppOn(a, app.pkg, true);
                        done.run();
                    }
                })
                .show();
    }

    /** On Free, a row under today's apps for the ones not counted. Null on Pro. */
    static View lockedRow(final Activity a) {
        if (Pro.active(a)) return null;
        java.util.List<String> names = new java.util.ArrayList<>();
        for (ScrollCount.App app : ScrollCount.APPS) if (!Pro.counts(a, app.pkg)) names.add(app.name);
        if (names.isEmpty()) return null;
        LinearLayout row = Ui.hbox(a);
        row.setMinimumHeight(Ui.dp(a, 56));
        row.setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8));
        LinearLayout texts = Ui.vbox(a);
        texts.addView(Ui.text(a, "Count " + Story.join(names) + " too", 15, Ui.INK, Ui.MEDIUM));
        texts.addView(Ui.text(a, "Free counts one app. Pro counts all five.", 13, Ui.MUTED, Ui.REGULAR));
        row.addView(texts, Ui.weight(1));
        TextView tag = Ui.text(a, "Pro", 13, 0xFFFFFFFF, Ui.MEDIUM);
        tag.setPadding(Ui.dp(a, 12), Ui.dp(a, 5), Ui.dp(a, 12), Ui.dp(a, 6));
        tag.setBackground(Ui.gradient(Ui.SCROLL, Ui.SCROLL_2, Ui.dp(a, 999)));
        row.addView(tag);
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { PaywallActivity.open(a, PaywallActivity.FROM_SETTINGS); }
        });
        return row;
    }

    /** "You guessed 150 a day. Yesterday: 312." Only once there's a full day counted and a guess to hold it to. */
    static View guessCard(Context c, int guess, int yesterday) {
        if (guess <= 0 || yesterday <= 0) return null;
        boolean over = yesterday > guess;
        LinearLayout card = Ui.vbox(c);
        card.setBackground(Ui.round(over ? 0xFFFDE9E7 : 0xFFE4F6EE, Ui.dp(c, 20)));
        card.setPadding(Ui.dp(c, 18), Ui.dp(c, 16), Ui.dp(c, 18), Ui.dp(c, 16));
        card.addView(Ui.label(c, "Your guess vs real", over ? Ui.RED : Ui.GREEN));
        TextView head = Ui.text(c, "You guessed " + Story.num(guess) + " a day. Yesterday it was " + Story.num(yesterday) + ".", 17, Ui.INK, Ui.MEDIUM);
        head.setPadding(0, Ui.dp(c, 6), 0, Ui.dp(c, 2));
        card.addView(head);
        String line;
        if (over) {
            int pct = Math.round((yesterday - guess) * 100f / guess);
            line = Story.num(yesterday - guess) + " more than you thought" + (pct >= 10 ? ", " + pct + "% over your own guess." : ".");
        } else if (yesterday == guess) {
            line = "Spot on. Now try to beat it.";
        } else {
            line = Story.num(guess - yesterday) + " under your guess. Keep it that way.";
        }
        card.addView(Ui.text(c, line, 14, Ui.SUB, Ui.REGULAR));
        card.setContentDescription("You guessed " + guess + " a day. Yesterday it was " + yesterday + ". " + line);
        return card;
    }

    static View popupRow(final Activity a, SettingsUi s) {
        return s.switchRow("Show the count when I open one", "A small card with today's total, for a few seconds",
                ScrollCount.popupOn(a), new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean v) { ScrollCount.setPopupOn(a, v); }
                }, Ui.SCROLL);
    }

    /** Settings row for the hard lock: "Daily limit · Off" or "50 a day". */
    static View limitRow(final Activity a, final Runnable after) {
        long now = System.currentTimeMillis();
        int limit = ScrollCount.limit(a);
        LinearLayout row = Ui.hbox(a);
        row.setMinimumHeight(Ui.dp(a, 64));
        row.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 10));
        LinearLayout texts = Ui.vbox(a);
        texts.addView(Ui.text(a, "Daily limit", 16, Ui.INK, Ui.REGULAR));
        String desc = limit <= 0 ? "Hard lock: feeds close when you hit it"
                : ScrollCount.locked(a, now) ? "Reached. Feeds are locked until midnight"
                : "Feeds close at " + limit + " until midnight";
        TextView d = Ui.text(a, desc, 13, Ui.MUTED, Ui.REGULAR);
        d.setPadding(0, Ui.dp(a, 2), Ui.dp(a, 10), 0);
        texts.addView(d);
        row.addView(texts, Ui.weight(1));
        row.addView(Ui.text(a, ScrollCount.limitText(limit), 15, limit > 0 ? Ui.SCROLL : Ui.SUB, Ui.MEDIUM));
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription("Daily limit, " + ScrollCount.limitText(limit) + ". " + desc);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { limitSheet(a, after); }
        });
        return row;
    }

    /** "18 left before the lock" or "Locked until midnight" under today's total, or a quiet offer to set a limit. */
    static TextView limitLine(final Activity a, int today, final Runnable after) {
        int limit = ScrollCount.limit(a);
        String text;
        int color;
        if (limit <= 0) { text = "Set a daily limit"; color = Ui.SCROLL; }
        else if (today >= limit) { text = "Locked until midnight · limit " + limit; color = Ui.RED; }
        else { text = (limit - today) + " left before the lock at " + limit; color = Ui.SUB; }
        TextView t = Ui.linkButton(a, text, color);
        t.setTextSize(13);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { limitSheet(a, after); }
        });
        return t;
    }

    /** Pick the daily limit. While locked, only a lower limit can be picked until tomorrow. */
    static void limitSheet(final Activity a, final Runnable after) {
        final long now = System.currentTimeMillis();
        final boolean locked = ScrollCount.locked(a, now);
        final Dialog d = new Dialog(a);
        LinearLayout sheet = sheet(a, d);
        sheet.addView(Ui.title(a, "Daily *limit*", 34, Ui.INK));
        TextView sub = Ui.text(a, locked
                ? "You've hit today's limit, so it can only go down until midnight. Tomorrow you can raise it or turn it off."
                : "When today's count reaches it, reels, posts and stories close until midnight. Messages still work.", 15, Ui.SUB, Ui.REGULAR);
        sub.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 16));
        sheet.addView(sub);
        FlowLayout chips = new FlowLayout(a, Ui.dp(a, 8));
        int current = ScrollCount.limit(a);
        for (final int v : ScrollCount.LIMITS) {
            boolean allowed = ScrollCount.canSetLimit(a, v, now);
            TextView ch = Ui.chip(a, v == 0 ? "Off" : String.valueOf(v), v == current);
            ch.setContentDescription(v == 0 ? "No limit" : v + " a day" + (allowed ? "" : ", not until tomorrow"));
            ch.setEnabled(allowed);
            ch.setAlpha(allowed ? 1f : 0.35f);
            ch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View view) {
                    if (!ScrollCount.canSetLimit(a, v, System.currentTimeMillis())) return;
                    ScrollCount.setLimit(a, v);
                    d.dismiss();
                    if (after != null) after.run();
                }
            });
            chips.addView(ch);
        }
        sheet.addView(chips, Ui.lp(-1, -2));
        TextView note = Ui.text(a, "Counts are close, not exact. Turning the counter off in Accessibility also turns the lock off.", 13, Ui.MUTED, Ui.REGULAR);
        note.setPadding(0, Ui.dp(a, 14), 0, 0);
        sheet.addView(note);
        TextView close = Ui.softButton(a, "Close");
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        sheet.addView(close, Ui.lpm(a, -1, -2, 0, 16, 0, 0));
        show(d, sheet);
    }

    /** The two numbered steps to switch the counter on. */
    static View accessSteps(Activity a) {
        LinearLayout steps = Ui.group(a);
        steps.setPadding(Ui.dp(a, 16), Ui.dp(a, 6), Ui.dp(a, 16), Ui.dp(a, 6));
        steps.addView(step(a, "1", "Tap Open settings, find " + Ui.APP_NAME + " (often under Downloaded apps) and turn it on."));
        steps.addView(Ui.divider(a, Ui.LINE_SOFT));
        steps.addView(step(a, "2", "If it says Restricted setting: tap App info, then the ⋮ menu at the top right, then Allow restricted settings. Then do step 1 again."));
        return steps;
    }

    /** "The counter is on" in green, or "The counter is off". */
    static View statusRow(Activity a) {
        boolean on = ScrollCount.serviceOn(a);
        LinearLayout row = Ui.hbox(a);
        row.setBackground(Ui.round(on ? 0xFFE4F6EE : Ui.SCROLL_SOFT, Ui.dp(a, 16)));
        row.setPadding(Ui.dp(a, 16), 0, Ui.dp(a, 16), 0);
        row.setMinimumHeight(Ui.dp(a, 52));
        View dot = new View(a);
        dot.setBackground(Ui.round(on ? Ui.GREEN : Ui.SCROLL, Ui.dp(a, 4)));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.dp(a, 8), Ui.dp(a, 8));
        dl.rightMargin = Ui.dp(a, 12);
        row.addView(dot, dl);
        row.addView(Ui.text(a, on ? "The counter is on" : "The counter is off", 15, Ui.INK, Ui.MEDIUM), Ui.weight(1));
        if (on) Ui.pop(dot, 100);
        return row;
    }

    /**
     * Opens Accessibility settings, but only after the person has agreed to the disclosure.
     * Play asks for that screen right before the settings, so without consent the disclosure comes first.
     */
    static void openAccessibility(final Activity a) {
        if (ScrollCount.consented(a)) { go(a, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); return; }
        final Dialog d = new Dialog(a);
        LinearLayout sheet = sheet(a, d);
        sheet.addView(Ui.title(a, "Before you *turn it on*", 34, Ui.INK));
        TextView sub = Ui.text(a, DISCLOSURE_LEAD, 15, Ui.SUB, Ui.REGULAR);
        sub.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 16));
        sheet.addView(sub);
        sheet.addView(disclosure(a), Ui.lp(-1, -2));
        TextView agree = Ui.colorButton(a, "Agree and continue", Ui.SCROLL);
        agree.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ScrollCount.setConsented(a, true);
                d.dismiss();
                go(a, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });
        sheet.addView(agree, Ui.lpm(a, -1, -2, 0, 16, 0, 0));
        TextView no = Ui.softButton(a, "Not now");
        no.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        sheet.addView(no, Ui.lpm(a, -1, -2, 0, 10, 0, 0));
        // On a short phone the points and both buttons may not fit, so the whole sheet scrolls.
        ScrollView scroll = new ScrollView(a);
        scroll.setFillViewport(true);
        scroll.addView(sheet, Ui.lp(-1, -2));
        show(d, scroll);
    }

    static final String DISCLOSURE_LEAD = "The counter uses Android's Accessibility service. Here is exactly what that lets it do.";

    /** What the counter reads and never reads: the prominent disclosure shown before Accessibility settings. */
    static View disclosure(Context c) {
        LinearLayout g = Ui.group(c);
        g.setPadding(Ui.dp(c, 16), Ui.dp(c, 4), Ui.dp(c, 16), Ui.dp(c, 4));
        String[][] points = {
                {"What it reads", "Only inside Instagram, YouTube, Snapchat, Pinterest and X: the names of the screens that scroll, like the reels feed. That's how it adds one for each new reel, post, story, Short, pin or video. If you set a daily limit, it sends you to the home screen when a feed moves after you reach it."},
                {"What it never reads", "Your messages, photos, passwords or anything you type. It gets nothing at all from other apps, so bank and payment apps stay out of its sight."},
                {"Where it goes", "Nowhere. Counts are kept on this phone. Nothing is sent, shared or sold, and there are no ads."},
                {"You're in charge", "Turn it off any time in Accessibility settings or in this app's Settings. Some bank apps ask you to turn Accessibility apps off while you pay."},
        };
        for (int i = 0; i < points.length; i++) {
            if (i > 0) g.addView(Ui.divider(c, Ui.LINE_SOFT));
            LinearLayout row = Ui.vbox(c);
            row.setPadding(0, Ui.dp(c, 12), 0, Ui.dp(c, 12));
            row.addView(Ui.text(c, points[i][0], 15, Ui.INK, Ui.MEDIUM));
            TextView t = Ui.text(c, points[i][1], 14, Ui.SUB, Ui.REGULAR);
            t.setPadding(0, Ui.dp(c, 3), 0, 0);
            row.addView(t);
            g.addView(row);
        }
        return g;
    }

    static void openAppInfo(Activity a) {
        go(a, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName())));
    }

    // ---------------- Settings ----------------

    /** Settings: the counter's state, the apps, the pop-up, and help. */
    static View settingsGroup(final Activity a, final SettingsUi s, final Runnable rerender) {
        LinearLayout box = Ui.vbox(a);
        LinearLayout g = Ui.group(a);
        final boolean tracking = ScrollCount.tracking(a);
        g.addView(s.switchRow("Scroll counter", tracking ? ScrollCount.appsOnText(a) : "Off. Nothing is counted.", tracking,
                new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean v) {
                        ScrollCount.setTracking(a, v);
                        rerender.run();
                    }
                }, Ui.SCROLL));
        if (tracking) {
            g.addView(Ui.divider(a, Ui.LINE_SOFT));
            final boolean on = ScrollCount.serviceOn(a);
            LinearLayout status = Ui.hbox(a);
            status.setMinimumHeight(Ui.dp(a, 60));
            LinearLayout texts = Ui.vbox(a);
            texts.addView(Ui.text(a, "Accessibility", 16, Ui.INK, Ui.REGULAR));
            TextView d = Ui.text(a, on ? "Allowed, so it can count" : "Needed to count anything", 13, Ui.MUTED, Ui.REGULAR);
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
                b.setBackground(Ui.ripple(Ui.round(Ui.SCROLL, Ui.dp(a, 999)), Ui.dp(a, 999), 0x33FFFFFF));
                b.setClickable(true);
                b.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { howTo(a); }
                });
                status.addView(b);
            }
            g.addView(status);
            g.addView(Ui.divider(a, Ui.LINE_SOFT));
            g.addView(popupRow(a, s));
            g.addView(Ui.divider(a, Ui.LINE_SOFT));
            g.addView(limitRow(a, rerender));
        }
        box.addView(g, Ui.lp(-1, -2));
        if (!tracking) return box;

        box.addView(Ui.space(a, 12));
        box.addView(appsGroup(a, s, null), Ui.lp(-1, -2));
        box.addView(Ui.space(a, 12));
        LinearLayout help = Ui.group(a);
        TextView how = Ui.linkButton(a, "How it counts", Ui.INK);
        how.setMinHeight(Ui.dp(a, 56));
        how.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { howTo(a); }
        });
        help.addView(how);
        help.addView(Ui.divider(a, Ui.LINE_SOFT));
        TextView sees = Ui.linkButton(a, "What it sees (if a count stays at 0)", Ui.INK);
        sees.setMinHeight(Ui.dp(a, 56));
        sees.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { whatItSees(a); }
        });
        help.addView(sees);
        box.addView(help, Ui.lp(-1, -2));
        return box;
    }

    // ---------------- Sheets ----------------

    /** Bottom sheet with the two steps to switch the counter on, and what it does. */
    static void howTo(final Activity a) {
        final Dialog d = new Dialog(a);
        LinearLayout sheet = sheet(a, d);
        sheet.addView(Ui.title(a, "Turn on the *counter*", 34, Ui.INK));
        TextView sub = Ui.text(a, "Android lets an app notice scrolling only through Accessibility, so it's switched on there.", 15, Ui.SUB, Ui.REGULAR);
        sub.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 16));
        sheet.addView(sub);
        sheet.addView(accessSteps(a), Ui.lp(-1, -2));
        TextView note = Ui.text(a, "It only watches Instagram, YouTube, Snapchat, Pinterest and X, notices when a feed moves to the next item, and never reads what's on screen. Counts are close, not exact, and stay on this phone.", 13, Ui.MUTED, Ui.REGULAR);
        note.setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 16));
        sheet.addView(note);
        TextView open = Ui.colorButton(a, "Open settings", Ui.SCROLL);
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); openAccessibility(a); }
        });
        sheet.addView(open, Ui.lp(-1, -2));
        TextView info = Ui.softButton(a, "App info");
        info.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); openAppInfo(a); }
        });
        sheet.addView(info, Ui.lpm(a, -1, -2, 0, 10, 0, 0));
        show(d, sheet);
    }

    /** The screen names last met in each app, to check why a count stays at 0. */
    static void whatItSees(final Activity a) {
        final Dialog d = new Dialog(a);
        LinearLayout sheet = sheet(a, d);
        sheet.addView(Ui.title(a, "What it *sees*", 34, Ui.INK));
        TextView sub = Ui.text(a, "The names of the last screens that scrolled in each app. Scroll a bit in an app, then come back. If a feed you watched shows \"not counted\", this list shows what to fix.", 15, Ui.SUB, Ui.REGULAR);
        sub.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 16));
        sheet.addView(sub);
        LinearLayout g = Ui.group(a);
        for (int i = 0; i < ScrollCount.APPS.length; i++) {
            ScrollCount.App app = ScrollCount.APPS[i];
            if (i > 0) g.addView(Ui.divider(a, Ui.LINE_SOFT));
            LinearLayout row = Ui.vbox(a);
            row.setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 12));
            row.addView(Ui.text(a, app.name, 15, Ui.INK, Ui.MEDIUM));
            String ids = ScrollCount.lastIds(a, app.pkg);
            TextView t = Ui.text(a, ids.isEmpty() ? "Nothing seen yet" : ids, 13, Ui.MUTED, Ui.REGULAR);
            t.setTextIsSelectable(true);
            row.addView(t);
            g.addView(row, Ui.lp(-1, -2));
        }
        sheet.addView(g, Ui.lp(-1, -2));
        TextView close = Ui.softButton(a, "Close");
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        sheet.addView(close, Ui.lpm(a, -1, -2, 0, 16, 0, 0));
        show(d, sheet);
    }

    private static LinearLayout sheet(Activity a, Dialog d) {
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
        return sheet;
    }

    private static void show(Dialog d, View sheet) {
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

    private static View step(Activity a, String n, String text) {
        LinearLayout row = Ui.hbox(a);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 12));
        TextView num = Ui.text(a, n, 14, 0xFFFFFFFF, Ui.MEDIUM);
        num.setGravity(Gravity.CENTER);
        num.setBackground(Ui.round(Ui.SCROLL, Ui.dp(a, 12)));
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
