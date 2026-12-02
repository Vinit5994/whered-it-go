package com.selfcheck.pulse;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Home: first-time setup, then Today / History / Settings. */
public class MainActivity extends Activity {
    private static final int TAB_TODAY = 0, TAB_HISTORY = 1, TAB_SETTINGS = 2, SETUP_1 = 10, SETUP_2 = 11;

    private Prefs p;
    private FrameLayout content;
    private LinearLayout nav;
    private int page = TAB_TODAY;
    private SettingsUi settingsUi;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView countdown;
    private long shownNext = Long.MIN_VALUE;
    private final List<TextView> navLabels = new ArrayList<>();
    private final List<View> navDots = new ArrayList<>();
    private boolean monthView;
    private long openDay = -1;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (page == TAB_TODAY) {
                long next = p.nextAt();
                if (next != shownNext) render();
                else if (countdown != null && next > 0) countdown.setText(Fmt.duration(next - System.currentTimeMillis()));
            }
            handler.postDelayed(this, 1000);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = new Prefs(this);
        Notifier.ensureChannel(this);
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        nav = buildNav();
        root.addView(nav, Ui.lp(-1, -2));
        setContentView(root);
        page = p.setupDone() ? TAB_TODAY : SETUP_1;
        render();
    }

    @Override protected void onResume() {
        super.onResume();
        if (p.setupDone()) Alarms.reschedule(this);
        render();
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (settingsUi != null) settingsUi.refreshPermissions();
    }

    @Override public void onBackPressed() {
        if (page == SETUP_2) { go(SETUP_1); return; }
        if (page == TAB_HISTORY || page == TAB_SETTINGS) { go(TAB_TODAY); return; }
        super.onBackPressed();
    }

    private void go(int newPage) {
        page = newPage;
        render();
    }

    private void render() {
        countdown = null;
        shownNext = p.nextAt();
        content.removeAllViews();
        boolean setup = page == SETUP_1 || page == SETUP_2;
        nav.setVisibility(setup ? View.GONE : View.VISIBLE);
        View v;
        switch (page) {
            case SETUP_1: v = setupStep1(); break;
            case SETUP_2: v = setupStep2(); break;
            case TAB_HISTORY: v = history(); break;
            case TAB_SETTINGS: v = settings(); break;
            default: v = today();
        }
        content.addView(v, new FrameLayout.LayoutParams(-1, -1));
        for (int i = 0; i < navLabels.size(); i++) {
            boolean sel = i == page;
            navLabels.get(i).setTextColor(sel ? Ui.INK : Ui.MUTED);
            navLabels.get(i).setTypeface(sel ? Ui.BOLD : Ui.MEDIUM);
            navDots.get(i).setVisibility(sel ? View.VISIBLE : View.INVISIBLE);
        }
    }

    /** A scrolling column with the standard page padding. */
    private LinearLayout column(ScrollView[] holder) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.vbox(this);
        int pd = Ui.dp(this, 24);
        col.setPadding(pd, Ui.dp(this, 32), pd, Ui.dp(this, 24));
        sv.addView(col, new FrameLayout.LayoutParams(-1, -2));
        holder[0] = sv;
        return col;
    }

    private void gap(LinearLayout col, int dp) { col.addView(Ui.space(this, dp)); }

    private TextView label(String s) { return Ui.label(this, s, Ui.MUTED); }

    // ---------------- Setup ----------------

    private View setupStep1() {
        ScrollView[] h = new ScrollView[1];
        LinearLayout col = column(h);
        final TextView[] summary = new TextView[1];
        settingsUi = new SettingsUi(this, new Runnable() {
            @Override public void run() { if (summary[0] != null) summary[0].setText(settingsUi.summary()); }
        });

        LinearLayout top = Ui.hbox(this);
        top.addView(new LogoView(this, 32));
        top.addView(new View(this), Ui.weight(1));
        top.addView(Ui.text(this, "Takes 20 seconds", 13, Ui.MUTED, Ui.MEDIUM));
        col.addView(top, Ui.lp(-1, -2));
        gap(col, 32);
        col.addView(Ui.title(this, "How often should I check in?", 34, Ui.INK));
        gap(col, 24);
        col.addView(settingsUi.intervalPicker(), Ui.lp(-1, -2));
        gap(col, 24);
        col.addView(label("Active hours"));
        gap(col, 12);
        col.addView(settingsUi.hoursPicker(), Ui.lp(-1, -2));
        gap(col, 28);
        col.addView(label("Days"));
        gap(col, 12);
        col.addView(settingsUi.daysPicker(), Ui.lp(-1, -2));
        col.addView(Ui.grow(this));
        gap(col, 28);
        summary[0] = Ui.text(this, settingsUi.summary(), 14, Ui.SUB, Ui.REGULAR);
        summary[0].setGravity(Gravity.CENTER);
        col.addView(summary[0], Ui.lp(-1, -2));
        gap(col, 12);
        TextView next = Ui.primaryButton(this, "Next");
        next.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { go(SETUP_2); }
        });
        col.addView(next, Ui.lp(-1, -2));
        return h[0];
    }

    private View setupStep2() {
        ScrollView[] h = new ScrollView[1];
        LinearLayout col = column(h);
        settingsUi = new SettingsUi(this, null);
        TextView back = Ui.linkButton(this, "Back", Ui.SUB);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { go(SETUP_1); }
        });
        col.addView(back);
        gap(col, 16);
        col.addView(Ui.title(this, "Let it reach you", 34, Ui.INK));
        gap(col, 10);
        col.addView(Ui.text(this, "Allow these so the buzz comes on time, even with the screen off.", 16, Ui.SUB, Ui.REGULAR));
        gap(col, 24);
        col.addView(settingsUi.permissionsList(), Ui.lp(-1, -2));
        col.addView(Ui.grow(this));
        gap(col, 28);
        TextView start = Ui.primaryButton(this, "Start");
        start.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                p.setSetupDone(true);
                p.setEnabled(true);
                Alarms.reschedule(MainActivity.this);
                go(TAB_TODAY);
            }
        });
        col.addView(start, Ui.lp(-1, -2));
        TextView later = Ui.text(this, "You can change any of this later in Settings.", 13, Ui.MUTED, Ui.REGULAR);
        later.setGravity(Gravity.CENTER);
        later.setPadding(0, Ui.dp(this, 12), 0, 0);
        col.addView(later, Ui.lp(-1, -2));
        return h[0];
    }

    // ---------------- Today ----------------

    private View today() {
        ScrollView[] h = new ScrollView[1];
        LinearLayout col = column(h);
        long now = System.currentTimeMillis();
        Db db = Db.get(this);
        final Db.Entry pending = db.latestPending();
        long sod = Fmt.startOfDay(now);
        List<Db.Entry> todays = db.range(sod, Fmt.addDays(sod, 1));
        Stats.Day d = Stats.day(todays);

        // Date and on / paused
        LinearLayout top = Ui.hbox(this);
        String date = new SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(new Date(now));
        top.addView(Ui.text(this, date, 15, Ui.SUB, Ui.MEDIUM), Ui.weight(1));
        LinearLayout onOff = Ui.hbox(this);
        View dot = new View(this);
        dot.setBackground(Ui.round(p.enabled() ? Ui.ACCENT : Ui.MID, Ui.dp(this, 4)));
        onOff.addView(dot, new LinearLayout.LayoutParams(Ui.dp(this, 8), Ui.dp(this, 8)));
        TextView onText = Ui.text(this, p.enabled() ? "On" : "Paused", 13, Ui.SUB, Ui.MEDIUM);
        onText.setPadding(Ui.dp(this, 8), 0, 0, 0);
        onOff.addView(onText);
        onOff.setMinimumHeight(Ui.dp(this, 44));
        onOff.setPadding(Ui.dp(this, 12), 0, 0, 0);
        onOff.setClickable(true);
        onOff.setContentDescription(p.enabled() ? "Check-ins on, tap to pause" : "Paused, tap to turn on");
        onOff.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleEnabled(); }
        });
        top.addView(onOff);
        col.addView(top, Ui.lp(-1, -2));
        gap(col, 20);

        if (pending != null) {
            col.addView(pendingCard(pending), Ui.lp(-1, -2));
            gap(col, 24);
        }

        // Countdown
        col.addView(label("Next check-in"));
        gap(col, 4);
        long next = p.nextAt();
        TextView big = Ui.title(this, "", 96, Ui.INK);
        big.setLetterSpacing(-0.06f);
        big.setIncludeFontPadding(false);
        TextView sub = Ui.text(this, "", 16, Ui.SUB, Ui.REGULAR);
        if (!p.enabled()) {
            big.setText("Paused");
            big.setTextSize(64);
            sub.setText("Tap On / Paused at the top to start again.");
        } else if (next > 0) {
            big.setText(Fmt.duration(next - now));
            countdown = big;
            String when = Fmt.sameDayMs(next, now) ? "at " + Fmt.time(this, next) : Fmt.day(next) + " at " + Fmt.time(this, next);
            sub.setText(when + ", every " + SettingsUi.intervalText(p.interval()));
        } else {
            big.setText("--:--");
            sub.setText("No active days picked. Choose some in Settings.");
        }
        col.addView(big);
        gap(col, 8);
        col.addView(sub);
        gap(col, 28);

        // Today's progress
        int slots = Schedule.dayActive(now, p.daysMask(), TimeZone.getDefault()) ? Schedule.slotsPerDay(p.startMin(), p.endMin(), p.interval()) : 0;
        int total = Math.max(slots, todays.size());
        LinearLayout prog = Ui.hbox(this);
        String doneText = total > 0 ? d.done + " of " + total + " done" : d.done + " done";
        if (d.missed > 0) doneText += ", " + d.missed + " missed";
        prog.addView(Ui.text(this, doneText, 14, Ui.INK, Ui.MEDIUM), Ui.weight(1));
        prog.addView(Ui.text(this, d.rated == 0 ? "" : String.format(Locale.US, "Avg %.1f", d.avg()), 14, Ui.SUB, Ui.REGULAR));
        col.addView(prog, Ui.lp(-1, -2));
        gap(col, 10);
        col.addView(segments(todays, Math.min(total, 48)), Ui.lp(-1, Ui.dp(this, 6)));
        gap(col, 24);

        TextView log = Ui.outlineButton(this, "Log what I just did");
        log.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(CheckInActivity.intent(MainActivity.this, pending != null ? pending.id : -1)); }
        });
        col.addView(log, Ui.lp(-1, -2));
        gap(col, 12);

        if (todays.isEmpty()) {
            TextView empty = Ui.text(this, next > 0 && p.enabled()
                    ? "Nothing yet today. The first buzz comes at " + Fmt.time(this, next) + "."
                    : "Nothing yet today.", 15, Ui.MUTED, Ui.REGULAR);
            empty.setPadding(0, Ui.dp(this, 16), 0, 0);
            col.addView(empty);
        } else {
            for (Db.Entry e : todays) col.addView(entryRow(e), Ui.lp(-1, -2));
        }
        return h[0];
    }

    private void toggleEnabled() {
        p.setEnabled(!p.enabled());
        Alarms.reschedule(this);
        render();
    }

    private View pendingCard(final Db.Entry e) {
        LinearLayout card = Ui.hbox(this);
        card.setBackground(Ui.ripple(Ui.round(Ui.INK, Ui.dp(this, 20)), Ui.dp(this, 20), 0x33FFFFFF));
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16));
        View dot = new View(this);
        dot.setBackground(Ui.round(Ui.ACCENT, Ui.dp(this, 5)));
        card.addView(dot, new LinearLayout.LayoutParams(Ui.dp(this, 10), Ui.dp(this, 10)));
        LinearLayout texts = Ui.vbox(this);
        texts.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 8), 0);
        texts.addView(Ui.text(this, "Waiting for you", 16, 0xFFFFFFFF, Ui.MEDIUM));
        texts.addView(Ui.text(this, Fmt.range(this, e.blockStart, e.slot), 14, Ui.DARK_SUB, Ui.REGULAR));
        card.addView(texts, Ui.weight(1));
        card.addView(Ui.text(this, "Write it", 15, Ui.ACCENT, Ui.MEDIUM));
        card.setClickable(true);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(CheckInActivity.intent(MainActivity.this, e.id)); }
        });
        return card;
    }

    /** One short bar per check-in slot today: black done, grey missed, orange waiting, light still to come. */
    private View segments(List<Db.Entry> newestFirst, int count) {
        LinearLayout row = Ui.hbox(this);
        List<Db.Entry> oldestFirst = new ArrayList<>(newestFirst);
        Collections.reverse(oldestFirst);
        if (count <= 0) count = Math.max(1, oldestFirst.size());
        int gap = Ui.dp(this, count > 24 ? 2 : 4);
        for (int i = 0; i < count; i++) {
            int color = Ui.LINE;
            if (i < oldestFirst.size()) {
                int st = oldestFirst.get(i).status;
                color = st == Db.DONE ? Ui.INK : st == Db.PENDING ? Ui.ACCENT : Ui.MID;
            }
            View seg = new View(this);
            seg.setBackground(Ui.round(color, Ui.dp(this, 3)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            if (i > 0) lp.leftMargin = gap;
            row.addView(seg, lp);
        }
        return row;
    }

    /** Time, five small dots for the rating, then the note. */
    private View entryRow(final Db.Entry e) {
        LinearLayout row = Ui.hbox(this);
        row.setMinimumHeight(Ui.dp(this, 52));
        row.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        TextView time = Ui.text(this, Fmt.time(this, e.blockStart), 14, Ui.INK, Ui.MEDIUM);
        row.addView(time, new LinearLayout.LayoutParams(Ui.dp(this, 72), -2));
        LinearLayout dots = Ui.hbox(this);
        for (int k = 0; k < 5; k++) {
            View dt = new View(this);
            boolean on = e.status == Db.DONE && k < e.rating;
            dt.setBackground(Ui.round(on ? Ui.ACCENT : Ui.LINE, Ui.dp(this, 4)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 8), Ui.dp(this, 8));
            if (k > 0) lp.leftMargin = Ui.dp(this, 4);
            dots.addView(dt, lp);
        }
        row.addView(dots, new LinearLayout.LayoutParams(Ui.dp(this, 64), -2));
        String note;
        boolean real = false;
        switch (e.status) {
            case Db.DONE:
                real = !TextUtils.isEmpty(e.remark);
                note = real ? e.remark : "Saved";
                break;
            case Db.MISSED: note = "Missed, tap to write it late"; break;
            case Db.SKIPPED: note = "Skipped"; break;
            default: note = "Waiting for you";
        }
        TextView n = Ui.text(this, note, 15, real ? Ui.INK : Ui.MUTED, real ? Ui.MEDIUM : Ui.REGULAR);
        n.setSingleLine(true);
        n.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(n, Ui.weight(1));
        String desc = Fmt.range(this, e.blockStart, e.slot) + ". " + note
                + (e.status == Db.DONE && e.rating > 0 ? ". " + e.rating + " of 5" : "");
        row.setContentDescription(desc);
        row.setBackground(Ui.ripple(Ui.round(0x00000000, Ui.dp(this, 8)), Ui.dp(this, 8)));
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(CheckInActivity.intent(MainActivity.this, e.id)); }
        });
        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                new AlertDialog.Builder(MainActivity.this, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                        .setTitle("Delete this check-in?")
                        .setMessage(Fmt.range(MainActivity.this, e.blockStart, e.slot))
                        .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) { Db.get(MainActivity.this).delete(e.id); render(); }
                        })
                        .setNegativeButton("Cancel", null).show();
                return true;
            }
        });
        LinearLayout wrap = Ui.vbox(this);
        wrap.addView(row, Ui.lp(-1, -2));
        wrap.addView(Ui.divider(this, Ui.LINE));
        return wrap;
    }

    // ---------------- History ----------------

    private View history() {
        ScrollView[] h = new ScrollView[1];
        LinearLayout col = column(h);
        long now = System.currentTimeMillis();
        long sod = Fmt.startOfDay(now);
        Db db = Db.get(this);
        final int days = monthView ? 30 : 7;

        LinearLayout top = Ui.hbox(this);
        top.addView(Ui.title(this, "History", 32, Ui.INK), Ui.weight(1));
        LinearLayout seg = Ui.hbox(this);
        seg.setBackground(Ui.round(Ui.TRACK, Ui.dp(this, 999)));
        seg.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        seg.addView(segButton("Week", !monthView));
        seg.addView(segButton("Month", monthView));
        top.addView(seg);
        col.addView(top, Ui.lp(-1, -2));
        gap(col, 28);

        List<Db.Entry> range = db.range(Fmt.addDays(sod, -(days - 1)), Fmt.addDays(sod, 1));
        Stats.Day all = Stats.day(range);
        LinearLayout nums = Ui.hbox(this);
        nums.setGravity(Gravity.BOTTOM);
        LinearLayout left = Ui.vbox(this);
        TextView avg = Ui.title(this, all.rated == 0 ? "–" : String.format(Locale.US, "%.1f", all.avg()), 72, Ui.INK);
        avg.setLetterSpacing(-0.05f);
        avg.setIncludeFontPadding(false);
        left.addView(avg);
        left.addView(Ui.text(this, monthView ? "average, last 30 days" : "average this week", 15, Ui.SUB, Ui.REGULAR));
        nums.addView(left, Ui.weight(1));
        LinearLayout right = Ui.vbox(this);
        right.setGravity(Gravity.END);
        TextView answered = Ui.title(this, all.done + " / " + all.due(), 22, Ui.INK);
        answered.setGravity(Gravity.END);
        right.addView(answered);
        TextView al = Ui.text(this, "written", 15, Ui.SUB, Ui.REGULAR);
        al.setGravity(Gravity.END);
        right.addView(al);
        nums.addView(right);
        col.addView(nums, Ui.lp(-1, -2));
        gap(col, 24);

        float[] values = new float[days];
        String[] labels = new String[days];
        SimpleDateFormat letter = new SimpleDateFormat("EEEEE", Locale.getDefault());
        SimpleDateFormat dayNum = new SimpleDateFormat("d", Locale.getDefault());
        List<Long> dayStarts = new ArrayList<>();
        List<Stats.Day> dayStats = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            long ds = Fmt.startOfDay(Fmt.addDays(sod, i - (days - 1)));
            Stats.Day dd = Stats.day(db.range(ds, Fmt.addDays(ds, 1)));
            values[i] = dd.rated == 0 ? (dd.done > 0 ? 0.4f : -1) : dd.avg();
            labels[i] = monthView ? ((days - 1 - i) % 7 == 0 ? dayNum.format(new Date(ds)) : "") : letter.format(new Date(ds));
            dayStarts.add(ds);
            dayStats.add(dd);
        }
        BarChartView chart = new BarChartView(this);
        chart.setContentDescription("Average rating per day");
        chart.setData(values, labels, days - 1);
        col.addView(chart, Ui.lp(-1, -2));
        gap(col, 12);

        boolean any = false;
        for (int i = days - 1; i >= 0; i--) {
            Stats.Day dd = dayStats.get(i);
            if (dd.due() + dd.pending == 0) continue;
            any = true;
            col.addView(dayRow(dayStarts.get(i), dd, db), Ui.lp(-1, -2));
        }
        if (!any) {
            TextView empty = Ui.text(this, "Nothing here yet. Your notes show up after the first check-in.", 15, Ui.MUTED, Ui.REGULAR);
            empty.setPadding(0, Ui.dp(this, 16), 0, 0);
            col.addView(empty);
        }
        gap(col, 12);
        TextView export = Ui.linkButton(this, "Export as CSV", Ui.INK);
        export.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { shareCsv(); }
        });
        col.addView(export);
        return h[0];
    }

    private TextView segButton(String label, boolean sel) {
        TextView t = Ui.text(this, label, 14, sel ? Ui.INK : Ui.SUB, sel ? Ui.BOLD : Ui.MEDIUM);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(Ui.dp(this, 36));
        t.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        t.setBackground(sel ? Ui.round(Ui.SURFACE, Ui.dp(this, 999)) : null);
        final boolean month = label.equals("Month");
        t.setClickable(true);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { monthView = month; render(); }
        });
        return t;
    }

    private View dayRow(final long day, Stats.Day dd, Db db) {
        LinearLayout wrap = Ui.vbox(this);
        LinearLayout row = Ui.hbox(this);
        row.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 16));
        LinearLayout t = Ui.vbox(this);
        t.addView(Ui.text(this, Fmt.day(day), 16, Ui.INK, Ui.BOLD));
        String count = dd.done + " of " + dd.due() + " written";
        if (dd.missed > 0) count += ", " + dd.missed + " missed";
        t.addView(Ui.text(this, count, 14, Ui.SUB, Ui.REGULAR));
        row.addView(t, Ui.weight(1));
        row.addView(Ui.title(this, dd.rated == 0 ? "–" : String.format(Locale.US, "%.1f", dd.avg()), 20, Ui.INK));
        final boolean open = openDay == day;
        TextView chev = Ui.text(this, open ? "⌄" : "›", 22, Ui.MUTED, Ui.REGULAR);
        chev.setPadding(Ui.dp(this, 12), 0, 0, Ui.dp(this, open ? 8 : 2));
        row.addView(chev);
        row.setClickable(true);
        row.setBackground(Ui.ripple(Ui.round(0x00000000, Ui.dp(this, 8)), Ui.dp(this, 8)));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openDay = open ? -1 : day; render(); }
        });
        wrap.addView(row, Ui.lp(-1, -2));
        wrap.addView(Ui.divider(this, Ui.LINE));
        if (open) {
            for (Db.Entry e : db.range(day, Fmt.addDays(day, 1))) wrap.addView(entryRow(e), Ui.lp(-1, -2));
        }
        return wrap;
    }

    private void shareCsv() {
        StringBuilder sb = new StringBuilder("date,from,to,status,rating,note\n");
        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat tf = new SimpleDateFormat("HH:mm", Locale.US);
        String[] st = {"pending", "done", "missed", "skipped"};
        for (Db.Entry e : Db.get(this).all()) {
            sb.append(df.format(new Date(e.slot))).append(',')
                    .append(tf.format(new Date(e.blockStart))).append(',')
                    .append(tf.format(new Date(e.slot))).append(',')
                    .append(e.status >= 0 && e.status < st.length ? st[e.status] : "").append(',')
                    .append(e.status == Db.DONE && e.rating > 0 ? String.valueOf(e.rating) : "").append(',')
                    .append('"').append(e.remark == null ? "" : e.remark.replace("\"", "\"\"")).append('"').append('\n');
        }
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, Ui.APP_NAME + " history")
                .putExtra(Intent.EXTRA_TEXT, sb.toString());
        startActivity(Intent.createChooser(i, "Export history"));
    }

    // ---------------- Settings ----------------

    private View settings() {
        ScrollView[] h = new ScrollView[1];
        LinearLayout col = column(h);
        settingsUi = new SettingsUi(this, null);
        col.addView(Ui.title(this, "Settings", 32, Ui.INK));
        gap(col, 24);
        col.addView(label("Schedule"));
        gap(col, 8);
        col.addView(settingsUi.scheduleGroup(), Ui.lp(-1, -2));
        gap(col, 24);
        col.addView(label("Alert"));
        gap(col, 8);
        col.addView(settingsUi.alertGroup(), Ui.lp(-1, -2));
        gap(col, 24);
        col.addView(label("Phone access"));
        gap(col, 8);
        col.addView(settingsUi.accessGroup(), Ui.lp(-1, -2));
        gap(col, 24);
        col.addView(label("Your data"));
        gap(col, 8);
        LinearLayout data = Ui.group(this);
        TextView test = Ui.linkButton(this, "Send a test check-in now", Ui.INK);
        test.setMinHeight(Ui.dp(this, 56));
        test.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sendBroadcast(new Intent(MainActivity.this, AlarmReceiver.class).setAction(AlarmReceiver.ACTION_TEST));
            }
        });
        data.addView(test);
        data.addView(Ui.divider(this, Ui.LINE_SOFT));
        TextView export = Ui.linkButton(this, "Export as CSV", Ui.INK);
        export.setMinHeight(Ui.dp(this, 56));
        export.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { shareCsv(); }
        });
        data.addView(export);
        data.addView(Ui.divider(this, Ui.LINE_SOFT));
        TextView clear = Ui.linkButton(this, "Delete all history", Ui.RED);
        clear.setMinHeight(Ui.dp(this, 56));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                        .setTitle("Delete all history?")
                        .setMessage("Every check-in and note is removed from this phone. This can't be undone.")
                        .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) { Db.get(MainActivity.this).clearAll(); render(); }
                        })
                        .setNegativeButton("Cancel", null).show();
            }
        });
        data.addView(clear);
        col.addView(data, Ui.lp(-1, -2));
        gap(col, 28);
        TextView pause = Ui.softButton(this, p.enabled() ? "Pause reminders" : "Turn reminders back on");
        pause.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleEnabled(); }
        });
        col.addView(pause, Ui.lp(-1, -2));
        TextView foot = Ui.text(this, "Everything stays on this phone. " + Ui.APP_NAME + " has no account and no internet access.", 13, Ui.MUTED, Ui.REGULAR);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(Ui.dp(this, 10), Ui.dp(this, 20), Ui.dp(this, 10), 0);
        col.addView(foot, Ui.lp(-1, -2));
        return h[0];
    }

    // ---------------- Bottom navigation ----------------

    private LinearLayout buildNav() {
        LinearLayout bar = Ui.vbox(this);
        bar.addView(Ui.divider(this, Ui.LINE));
        LinearLayout row = Ui.hbox(this);
        row.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 12));
        String[] labels = {"Today", "History", "Settings"};
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            LinearLayout item = Ui.vbox(this);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 6));
            TextView t = Ui.text(this, labels[i], 14, Ui.MUTED, Ui.MEDIUM);
            item.addView(t);
            View dot = new View(this);
            dot.setBackground(Ui.round(Ui.INK, Ui.dp(this, 3)));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(this, 5), Ui.dp(this, 5));
            dlp.topMargin = Ui.dp(this, 6);
            item.addView(dot, dlp);
            item.setClickable(true);
            item.setBackground(Ui.ripple(Ui.round(0x00000000, Ui.dp(this, 12)), Ui.dp(this, 12)));
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { go(idx); }
            });
            row.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
            navLabels.add(t);
            navDots.add(dot);
        }
        bar.addView(row, Ui.lp(-1, -2));
        bar.setBackgroundColor(Ui.BG);
        return bar;
    }
}
