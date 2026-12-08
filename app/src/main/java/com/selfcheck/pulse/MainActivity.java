package com.selfcheck.pulse;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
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

/** Home: a short first-run setup, then Today / History / Settings. */
public class MainActivity extends Activity {
    private static final int TAB_TODAY = 0, TAB_HISTORY = 1, TAB_SETTINGS = 2;
    /** Setup pages are SETUP + 0 (welcome) to SETUP + 4 (ready). */
    private static final int SETUP = 10, SETUP_STEPS = 3;

    private Prefs p;
    private FrameLayout content;
    private LinearLayout nav;
    private int page = TAB_TODAY;
    private int shownPage = -1;
    private SettingsUi settingsUi;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView countdown;
    private long shownNext = Long.MIN_VALUE;
    private boolean shownPaused;
    private final List<TextView> navLabels = new ArrayList<>();
    private final List<View> navDots = new ArrayList<>();
    private boolean monthView;
    private long openDay = -1;
    private Runnable typer;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (page == TAB_TODAY) {
                long next = p.nextAt();
                if (next != shownNext || p.paused() != shownPaused) render();
                else if (countdown != null && next > 0) setBig(countdown, Fmt.duration(next - System.currentTimeMillis()));
            }
            handler.postDelayed(this, 1000);
        }
    };

    private final Runnable rerender = new Runnable() {
        @Override public void run() { render(); }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = new Prefs(this);
        Notifier.ensureChannel(this);
        Db.get(this).dedupe();
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        nav = buildNav();
        root.addView(nav, Ui.lp(-1, -2));
        setContentView(root);
        page = p.setupDone() ? TAB_TODAY : SETUP;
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
        if (page > SETUP && page <= SETUP + SETUP_STEPS) { go(page - 1); return; }
        if (page == SETUP + SETUP_STEPS + 1) { go(TAB_TODAY); return; }
        if (page == TAB_HISTORY || page == TAB_SETTINGS) { go(TAB_TODAY); return; }
        super.onBackPressed();
    }

    private void go(int newPage) {
        page = newPage;
        render();
    }

    private boolean isSetup(int pg) { return pg >= SETUP; }

    private void render() {
        if (typer != null) { handler.removeCallbacks(typer); typer = null; }
        countdown = null;
        shownNext = p.nextAt();
        shownPaused = p.paused();
        boolean changed = page != shownPage;
        int dir = !changed || shownPage < 0 ? 0 : isSetup(page) && isSetup(shownPage) ? (page > shownPage ? 1 : -1) : 0;
        content.removeAllViews();
        nav.setVisibility(isSetup(page) ? View.GONE : View.VISIBLE);
        View v;
        if (isSetup(page)) v = setup(page - SETUP, changed);
        else if (page == TAB_HISTORY) v = history();
        else if (page == TAB_SETTINGS) v = settings();
        else v = today(changed);
        content.addView(v, new FrameLayout.LayoutParams(-1, -1));
        if (changed && shownPage >= 0) Ui.pageIn(v, dir);
        for (int i = 0; i < navLabels.size(); i++) {
            boolean sel = i == page;
            navLabels.get(i).setTextColor(sel ? Ui.INK : Ui.MUTED);
            navLabels.get(i).setTypeface(sel ? Ui.BOLD : Ui.MEDIUM);
            View dot = navDots.get(i);
            boolean wasVisible = dot.getVisibility() == View.VISIBLE;
            dot.setVisibility(sel ? View.VISIBLE : View.INVISIBLE);
            if (sel && !wasVisible) Ui.pop(dot, 0);
        }
        shownPage = page;
    }

    private int side() { return Ui.screenWidthDp(this) < 360 ? 18 : 24; }

    /** A scrolling column with the standard page padding that fills the screen when content is short. */
    private LinearLayout column(ScrollView[] holder) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.vbox(this);
        int side = Ui.dp(this, side());
        col.setPadding(side, Ui.dp(this, 24), side, Ui.dp(this, 24));
        sv.addView(col, new FrameLayout.LayoutParams(-1, -1));
        holder[0] = sv;
        return col;
    }

    private void gap(LinearLayout col, int dp) { col.addView(Ui.space(this, dp)); }

    private TextView label(String s) { return Ui.label(this, s, Ui.MUTED); }

    /** Page title with a small line under it, and the Pause / Resume pill on the right. */
    private View header(String title, String subtitle) {
        LinearLayout top = Ui.hbox(this);
        LinearLayout texts = Ui.vbox(this);
        TextView t = Ui.title(this, title, 32, Ui.INK);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(t);
        if (subtitle != null) {
            TextView s = Ui.text(this, subtitle, 14, Ui.SUB, Ui.MEDIUM);
            s.setMaxLines(2);
            texts.addView(s);
        }
        top.addView(texts, Ui.weight(1));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-2, -2);
        pl.leftMargin = Ui.dp(this, 12);
        top.addView(PauseUi.pill(this, rerender), pl);
        return top;
    }

    /** Sets a big number, shrinking it so it always fits the width of the phone. */
    private void setBig(TextView t, String s) {
        if (!s.contentEquals(t.getText())) t.setText(s);
        Object maxTag = t.getTag();
        float maxDp = maxTag instanceof Float ? (Float) maxTag : 96f;
        float avail = Ui.screenWidthDp(this) - 2 * side() - 4;
        Paint paint = new Paint();
        paint.setTypeface(t.getTypeface());
        paint.setTextSize(100);
        paint.setLetterSpacing(t.getLetterSpacing());
        float at100 = paint.measureText(s);
        float size = at100 <= 0 ? maxDp : Math.min(maxDp, avail * 100f / at100);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, Math.max(28, size));
    }

    // ---------------- First run ----------------

    private View setup(int step, boolean animate) {
        if (step == 0) return welcome(animate);
        if (step > SETUP_STEPS) return ready(animate);
        ScrollView[] h = new ScrollView[1];
        LinearLayout col = column(h);

        // Back and progress
        LinearLayout top = Ui.hbox(this);
        TextView back = Ui.text(this, "‹  Back", 15, Ui.SUB, Ui.MEDIUM);
        back.setMinHeight(Ui.dp(this, 44));
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setPadding(0, 0, Ui.dp(this, 12), 0);
        back.setClickable(true);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onBackPressed(); }
        });
        top.addView(back);
        // A bare spacer must have a fixed height: with wrap_content it grows to the whole screen and
        // pushes the step below the fold (the blank Step 1 seen on a real phone).
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        top.addView(Ui.text(this, "Step " + step + " of " + SETUP_STEPS, 13, Ui.MUTED, Ui.MEDIUM));
        col.addView(top, Ui.lp(-1, -2));
        gap(col, 8);
        LinearLayout bar = Ui.hbox(this);
        for (int i = 1; i <= SETUP_STEPS; i++) {
            FrameLayout seg = new FrameLayout(this);
            seg.setBackground(Ui.round(Ui.LINE, Ui.dp(this, 2)));
            View fill = new View(this);
            fill.setBackground(Ui.round(Ui.INK, Ui.dp(this, 2)));
            seg.addView(fill, new FrameLayout.LayoutParams(-1, -1));
            fill.setVisibility(i <= step ? View.VISIBLE : View.INVISIBLE);
            if (i == step && animate && Ui.motion()) {
                fill.setPivotX(0);
                fill.setScaleX(0f);
                fill.animate().scaleX(1f).setDuration(500).setStartDelay(120).setInterpolator(Ui.EASE).start();
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 4), 1);
            if (i > 1) lp.leftMargin = Ui.dp(this, 6);
            bar.addView(seg, lp);
        }
        col.addView(bar, Ui.lp(-1, -2));
        gap(col, 32);

        List<View> parts = new ArrayList<>();
        TextView primary;
        TextView foot;
        if (step == 1) {
            final TextView[] summary = new TextView[1];
            settingsUi = new SettingsUi(this, new Runnable() {
                @Override public void run() { if (summary[0] != null) summary[0].setText(settingsUi.summary()); }
            });
            parts.add(Ui.title(this, "How often should I check in?", 34, Ui.INK));
            parts.add(lead("Each time this passes, your phone buzzes and asks what you did. 15 minutes works for most people."));
            parts.add(settingsUi.intervalPicker());
            summary[0] = Ui.text(this, settingsUi.summary(), 14, Ui.SUB, Ui.REGULAR);
            foot = summary[0];
            primary = Ui.primaryButton(this, "Next");
        } else if (step == 2) {
            final TextView[] summary = new TextView[1];
            settingsUi = new SettingsUi(this, new Runnable() {
                @Override public void run() { if (summary[0] != null) summary[0].setText(settingsUi.summary()); }
            });
            parts.add(Ui.title(this, "When should I ask?", 34, Ui.INK));
            parts.add(lead("Only inside these hours, on these days. Outside them your phone stays quiet."));
            LinearLayout hours = Ui.vbox(this);
            hours.addView(label("Active hours"));
            hours.addView(Ui.space(this, 12));
            hours.addView(settingsUi.hoursPicker(), Ui.lp(-1, -2));
            parts.add(hours);
            LinearLayout days = Ui.vbox(this);
            days.addView(label("Days"));
            days.addView(Ui.space(this, 12));
            days.addView(settingsUi.daysPicker(), Ui.lp(-1, -2));
            parts.add(days);
            summary[0] = Ui.text(this, settingsUi.summary(), 14, Ui.SUB, Ui.REGULAR);
            foot = summary[0];
            primary = Ui.primaryButton(this, "Next");
        } else {
            settingsUi = new SettingsUi(this, null);
            parts.add(Ui.title(this, "Let it reach you", 34, Ui.INK));
            parts.add(lead("Allow these so the buzz comes on time, even with the screen off. Each one opens your phone's settings."));
            parts.add(settingsUi.permissionsList());
            foot = Ui.text(this, "You can change any of this later in Settings.", 13, Ui.MUTED, Ui.REGULAR);
            primary = Ui.primaryButton(this, "Turn it on");
        }
        for (int i = 0; i < parts.size(); i++) {
            View v = parts.get(i);
            col.addView(v, Ui.lp(-1, -2));
            if (i < parts.size() - 1) gap(col, i == 0 ? 10 : 28);
            if (animate) Ui.enter(v, 80 + 70L * i, 16);
        }
        col.addView(Ui.grow(this));
        gap(col, 28);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, 0, 0, Ui.dp(this, 12));
        col.addView(foot, Ui.lp(-1, -2));
        final int next = step + 1;
        primary.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (next > SETUP_STEPS) {
                    p.setSetupDone(true);
                    p.setEnabled(true);
                    Alarms.reschedule(MainActivity.this);
                }
                go(SETUP + next);
            }
        });
        col.addView(primary, Ui.lp(-1, -2));
        return h[0];
    }

    private TextView lead(String s) {
        TextView t = Ui.text(this, s, 16, Ui.SUB, Ui.REGULAR);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    /** First screen: what the app does, with a small live example of a check-in. */
    private View welcome(boolean animate) {
        ScrollView[] h = new ScrollView[1];
        LinearLayout col = column(h);
        LogoView logo = new LogoView(this, 56);
        col.addView(logo);
        gap(col, 28);
        TextView title = Ui.title(this, "Where did your last 15 minutes go?", Ui.screenWidthDp(this) < 360 ? 32 : 38, Ui.INK);
        col.addView(title);
        gap(col, 12);
        TextView body = lead("Every 15 minutes your phone buzzes for 2 seconds and asks one question. Write one honest line. By evening you can see exactly where the day went.");
        col.addView(body);
        gap(col, 28);
        View preview = previewCard();
        col.addView(preview, Ui.lp(-1, -2));
        col.addView(Ui.grow(this));
        gap(col, 28);
        TextView start = Ui.primaryButton(this, "Set it up");
        start.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { go(SETUP + 1); }
        });
        col.addView(start, Ui.lp(-1, -2));
        TextView small = Ui.text(this, "Takes 30 seconds. Nothing leaves your phone.", 13, Ui.MUTED, Ui.REGULAR);
        small.setGravity(Gravity.CENTER);
        small.setPadding(0, Ui.dp(this, 12), 0, 0);
        col.addView(small, Ui.lp(-1, -2));
        if (animate) {
            Ui.pop(logo, 0);
            Ui.enter(title, 120, 18);
            Ui.enter(body, 200, 18);
            Ui.enter(preview, 300, 24);
            Ui.enter(start, 420, 12);
        }
        return h[0];
    }

    private View previewCard() {
        LinearLayout card = Ui.vbox(this);
        card.setBackground(Ui.round(Ui.DARK, Ui.dp(this, 24)));
        int pd = Ui.dp(this, 20);
        card.setPadding(pd, pd, pd, pd);
        LinearLayout head = Ui.hbox(this);
        View dot = new View(this);
        dot.setBackground(Ui.round(Ui.ACCENT, Ui.dp(this, 4)));
        head.addView(dot, new LinearLayout.LayoutParams(Ui.dp(this, 8), Ui.dp(this, 8)));
        TextView when = Ui.text(this, "4:15 to 4:30 PM", 13, Ui.DARK_SUB, Ui.MEDIUM);
        when.setPadding(Ui.dp(this, 8), 0, 0, 0);
        head.addView(when, Ui.weight(1));
        head.addView(Ui.text(this, "Example", 12, Ui.DARK_SUB, Ui.REGULAR));
        card.addView(head, Ui.lp(-1, -2));
        TextView q = Ui.title(this, "What did you do in the last 15 minutes?", 20, 0xFFFFFFFF);
        q.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        card.addView(q);
        final TextView answer = Ui.text(this, "", 15, 0xFFFFFFFF, Ui.REGULAR);
        answer.setBackground(Ui.roundStroke(Ui.DARK_FIELD, Ui.dp(this, 12), Ui.dp(this, 1), Ui.DARK_LINE));
        answer.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        answer.setMinLines(2);
        card.addView(answer, Ui.lp(-1, -2));
        final TextView stars = Ui.text(this, "★★☆☆☆", 18, Ui.ACCENT, Ui.MEDIUM);
        stars.setPadding(0, Ui.dp(this, 10), 0, 0);
        card.addView(stars);
        final String full = "Answered two emails, then 10 minutes of reels";
        if (!Ui.motion()) {
            answer.setText(full);
            return card;
        }
        stars.setAlpha(0f);
        typer = new Runnable() {
            int n = 0;
            @Override public void run() {
                n++;
                answer.setText(full.substring(0, Math.min(n, full.length())) + (n < full.length() ? "|" : ""));
                if (n < full.length()) handler.postDelayed(this, 38);
                else stars.animate().alpha(1f).setDuration(300).start();
            }
        };
        handler.postDelayed(typer, 900);
        return card;
    }

    /** Last screen: when the first buzz comes, with a way to try one right away. */
    private View ready(boolean animate) {
        ScrollView[] h = new ScrollView[1];
        LinearLayout col = column(h);
        col.addView(Ui.grow(this));
        LogoView logo = new LogoView(this, 88);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
        ll.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(logo, ll);
        gap(col, 28);
        TextView title = Ui.title(this, "You're set", 38, Ui.INK);
        title.setGravity(Gravity.CENTER);
        col.addView(title, Ui.lp(-1, -2));
        gap(col, 10);
        long next = p.nextAt();
        String first;
        if (next <= 0) first = "No active days are picked yet. Choose some in Settings.";
        else {
            long now = System.currentTimeMillis();
            String day = Fmt.sameDayMs(next, now) ? "" : Fmt.sameDayMs(next, Fmt.addDays(Fmt.startOfDay(now), 1)) ? "tomorrow " : Fmt.day(next) + " ";
            first = "First buzz " + day + "at " + Fmt.time(this, next) + ". When it comes, write one line about the last "
                    + SettingsUi.intervalText(p.interval()) + ".";
        }
        TextView body = lead(first);
        body.setGravity(Gravity.CENTER);
        col.addView(body, Ui.lp(-1, -2));
        col.addView(Ui.grow(this));
        gap(col, 28);
        TextView today = Ui.primaryButton(this, "Go to Today");
        today.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { go(TAB_TODAY); }
        });
        col.addView(today, Ui.lp(-1, -2));
        gap(col, 10);
        TextView test = Ui.softButton(this, "Try one now");
        test.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                sendBroadcast(new Intent(MainActivity.this, AlarmReceiver.class).setAction(AlarmReceiver.ACTION_TEST));
                go(TAB_TODAY);
            }
        });
        col.addView(test, Ui.lp(-1, -2));
        if (animate) {
            Ui.pop(logo, 60);
            Ui.enter(title, 260, 16);
            Ui.enter(body, 340, 16);
            Ui.enter(today, 460, 10);
            Ui.enter(test, 520, 10);
        }
        return h[0];
    }

    // ---------------- Today ----------------

    private View today(boolean animate) {
        ScrollView[] h = new ScrollView[1];
        LinearLayout col = column(h);
        long now = System.currentTimeMillis();
        Db db = Db.get(this);
        final Db.Entry pending = db.latestPending();
        long sod = Fmt.startOfDay(now);
        List<Db.Entry> todays = db.range(sod, Fmt.addDays(sod, 1));
        Stats.Day d = Stats.day(todays);
        boolean paused = p.paused();
        List<View> anim = new ArrayList<>();

        String date = new SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(new Date(now));
        col.addView(header("Today", date), Ui.lp(-1, -2));
        gap(col, 24);

        if (pending != null) {
            View card = pendingCard(pending);
            col.addView(card, Ui.lp(-1, -2));
            anim.add(card);
            gap(col, 16);
        }

        long next = p.nextAt();
        if (paused) {
            View card = pausedCard();
            col.addView(card, Ui.lp(-1, -2));
            anim.add(card);
        } else {
            LinearLayout hero = Ui.vbox(this);
            hero.addView(label("Next check-in in"));
            hero.addView(Ui.space(this, 4));
            TextView big = Ui.title(this, "", 96, Ui.INK);
            big.setLetterSpacing(-0.05f);
            big.setIncludeFontPadding(false);
            big.setMaxLines(1);
            big.setTag(96f);
            TextView sub = Ui.text(this, "", 16, Ui.SUB, Ui.REGULAR);
            if (next > 0) {
                setBig(big, Fmt.duration(next - now));
                countdown = big;
                String when = Fmt.sameDayMs(next, now) ? "At " + Fmt.time(this, next)
                        : (Fmt.sameDayMs(next, Fmt.addDays(sod, 1)) ? "Tomorrow" : Fmt.day(next)) + " at " + Fmt.time(this, next);
                sub.setText(when + ", then every " + SettingsUi.intervalText(p.interval()));
            } else {
                setBig(big, "--:--");
                sub.setText("No active days picked. Choose some in Settings.");
            }
            hero.addView(big, Ui.lp(-1, -2));
            hero.addView(Ui.space(this, 6));
            hero.addView(sub);
            col.addView(hero, Ui.lp(-1, -2));
            anim.add(hero);
        }
        gap(col, 28);

        // Today's progress: segments and three small tiles
        int slots = Schedule.dayActive(now, p.daysMask(), TimeZone.getDefault()) ? Schedule.slotsPerDay(p.startMin(), p.endMin(), p.interval()) : 0;
        int total = Math.max(slots, todays.size());
        LinearLayout progress = Ui.vbox(this);
        LinearLayout prog = Ui.hbox(this);
        prog.addView(label("Today so far"), Ui.weight(1));
        if (total > 0) prog.addView(Ui.text(this, d.done + " of " + total + " done", 13, Ui.MUTED, Ui.MEDIUM));
        progress.addView(prog, Ui.lp(-1, -2));
        progress.addView(Ui.space(this, 10));
        progress.addView(segments(todays, Math.min(total, 48)), Ui.lp(-1, Ui.dp(this, 6)));
        progress.addView(Ui.space(this, 12));
        LinearLayout tiles = Ui.hbox(this);
        tiles.addView(tile(String.valueOf(d.done), "written", Ui.INK), tileLp(false));
        tiles.addView(tile(String.valueOf(d.missed), "missed", d.missed > 0 ? Ui.RED : Ui.INK), tileLp(true));
        tiles.addView(tile(d.rated == 0 ? "–" : String.format(Locale.US, "%.1f", d.avg()), "avg rating", Ui.INK), tileLp(true));
        progress.addView(tiles, Ui.lp(-1, -2));
        col.addView(progress, Ui.lp(-1, -2));
        anim.add(progress);
        gap(col, 20);

        TextView log = Ui.outlineButton(this, "Log what I just did");
        log.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(CheckInActivity.intent(MainActivity.this, pending != null ? pending.id : -1)); }
        });
        col.addView(log, Ui.lp(-1, -2));
        anim.add(log);
        gap(col, 16);

        View scroll = ScrollUi.todayCard(this);
        col.addView(scroll, Ui.lp(-1, -2));
        anim.add(scroll);
        gap(col, 24);

        List<Db.Entry> rows = new ArrayList<>();
        for (Db.Entry e : todays) if (pending == null || e.id != pending.id) rows.add(e);
        if (rows.isEmpty()) {
            String msg;
            if (paused) msg = "Nothing written today yet.";
            else if (next > 0 && Fmt.sameDayMs(next, now)) msg = "Nothing yet today. The first buzz comes at " + Fmt.time(this, next) + ".";
            else msg = "Nothing yet today.";
            TextView empty = Ui.text(this, msg, 15, Ui.MUTED, Ui.REGULAR);
            col.addView(empty);
            anim.add(empty);
        } else {
            col.addView(label("Earlier today"));
            gap(col, 4);
            for (Db.Entry e : rows) {
                View r = entryRow(e);
                col.addView(r, Ui.lp(-1, -2));
                if (anim.size() < 14) anim.add(r);
            }
        }
        col.addView(Ui.grow(this));
        if (!rows.isEmpty()) {
            TextView hint = Ui.text(this, "Tap a row to edit it. Hold to delete.", 13, Ui.MUTED, Ui.REGULAR);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(0, Ui.dp(this, 20), 0, 0);
            col.addView(hint, Ui.lp(-1, -2));
        }
        if (animate) for (int i = 0; i < anim.size(); i++) Ui.enter(anim.get(i), 40L * i, 12);
        return h[0];
    }

    private LinearLayout.LayoutParams tileLp(boolean gapLeft) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        if (gapLeft) lp.leftMargin = Ui.dp(this, 8);
        return lp;
    }

    private View tile(String value, String what, int color) {
        LinearLayout t = Ui.vbox(this);
        t.setBackground(Ui.round(Ui.SURFACE, Ui.dp(this, 16)));
        t.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12));
        TextView v = Ui.title(this, value, 26, color);
        v.setMaxLines(1);
        t.addView(v);
        TextView w = Ui.text(this, what, 13, Ui.SUB, Ui.REGULAR);
        w.setMaxLines(1);
        w.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(w);
        t.setContentDescription(value + " " + what);
        return t;
    }

    /** Shown in place of the countdown while reminders are paused. */
    private View pausedCard() {
        LinearLayout card = Ui.vbox(this);
        card.setBackground(Ui.round(Ui.SURFACE, Ui.dp(this, 24)));
        int pd = Ui.dp(this, 20);
        card.setPadding(pd, pd, pd, pd);
        LinearLayout tag = Ui.hbox(this);
        View iv = new View(this);
        iv.setBackground(new PauseUi.Icon(this, false, Ui.MUTED));
        tag.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 12), Ui.dp(this, 12)));
        TextView tl = Ui.label(this, "Paused", Ui.MUTED);
        tl.setPadding(Ui.dp(this, 8), 0, 0, 0);
        tag.addView(tl);
        card.addView(tag);
        card.addView(Ui.space(this, 10));
        card.addView(Ui.title(this, PauseUi.headline(this, p), 30, Ui.INK));
        card.addView(Ui.space(this, 6));
        card.addView(Ui.text(this, PauseUi.detail(this, p), 15, Ui.SUB, Ui.REGULAR));
        card.addView(Ui.space(this, 18));
        TextView resume = Ui.primaryButton(this, "Resume now");
        resume.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { PauseUi.resume(MainActivity.this); render(); }
        });
        card.addView(resume, Ui.lp(-1, -2));
        return card;
    }

    private View pendingCard(final Db.Entry e) {
        LinearLayout card = Ui.hbox(this);
        card.setBackground(Ui.ripple(Ui.round(Ui.INK, Ui.dp(this, 20)), Ui.dp(this, 20), 0x33FFFFFF));
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        card.setMinimumHeight(Ui.dp(this, 72));
        View dot = new View(this);
        dot.setBackground(Ui.round(Ui.ACCENT, Ui.dp(this, 5)));
        card.addView(dot, new LinearLayout.LayoutParams(Ui.dp(this, 10), Ui.dp(this, 10)));
        Ui.breathe(dot);
        LinearLayout texts = Ui.vbox(this);
        texts.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 8), 0);
        texts.addView(Ui.text(this, "Waiting for you", 16, 0xFFFFFFFF, Ui.MEDIUM));
        TextView r = Ui.text(this, Fmt.range(this, e.blockStart, e.slot), 14, Ui.DARK_SUB, Ui.REGULAR);
        r.setMaxLines(1);
        r.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(r);
        card.addView(texts, Ui.weight(1));
        TextView go = Ui.text(this, "Write it", 15, Ui.INK, Ui.MEDIUM);
        go.setGravity(Gravity.CENTER);
        go.setMinHeight(Ui.dp(this, 40));
        go.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        go.setBackground(Ui.round(Ui.ACCENT, Ui.dp(this, 999)));
        card.addView(go);
        card.setClickable(true);
        card.setContentDescription("Waiting for you, " + Fmt.range(this, e.blockStart, e.slot) + ". Write it");
        Ui.pressable(card);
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
        boolean narrow = Ui.screenWidthDp(this) < 360;
        TextView time = Ui.text(this, Fmt.time(this, e.blockStart), 14, Ui.INK, Ui.MEDIUM);
        time.setMaxLines(1);
        row.addView(time, new LinearLayout.LayoutParams(Ui.dp(this, narrow ? 64 : 76), -2));
        LinearLayout dots = Ui.hbox(this);
        for (int k = 0; k < 5; k++) {
            View dt = new View(this);
            boolean on = e.status == Db.DONE && k < e.rating;
            dt.setBackground(Ui.round(on ? Ui.ACCENT : Ui.LINE, Ui.dp(this, 3)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 6), Ui.dp(this, 6));
            if (k > 0) lp.leftMargin = Ui.dp(this, 3);
            dots.addView(dt, lp);
        }
        row.addView(dots, new LinearLayout.LayoutParams(Ui.dp(this, 52), -2));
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
        n.setMaxLines(2);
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

        col.addView(header("History", monthView ? "Last 30 days" : "Last 7 days"), Ui.lp(-1, -2));
        gap(col, 20);
        LinearLayout seg = Ui.hbox(this);
        seg.setBackground(Ui.round(Ui.TRACK, Ui.dp(this, 999)));
        seg.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        seg.addView(segButton("Week", !monthView), new LinearLayout.LayoutParams(0, -2, 1));
        seg.addView(segButton("Month", monthView), new LinearLayout.LayoutParams(0, -2, 1));
        col.addView(seg, Ui.lp(-1, -2));
        gap(col, 24);

        List<Db.Entry> range = db.range(Fmt.addDays(sod, -(days - 1)), Fmt.addDays(sod, 1));
        Stats.Day all = Stats.day(range);
        LinearLayout nums = Ui.hbox(this);
        nums.setGravity(Gravity.BOTTOM);
        LinearLayout left = Ui.vbox(this);
        TextView avg = Ui.title(this, all.rated == 0 ? "–" : String.format(Locale.US, "%.1f", all.avg()), Ui.screenWidthDp(this) < 360 ? 56 : 72, Ui.INK);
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
        SimpleDateFormat letter = new SimpleDateFormat("EEE", Locale.getDefault());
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
        col.addView(Ui.grow(this));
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
        col.addView(header("Settings", PauseUi.shortStatus(this, p)), Ui.lp(-1, -2));
        gap(col, 24);
        col.addView(label("Schedule"));
        gap(col, 8);
        col.addView(settingsUi.scheduleGroup(), Ui.lp(-1, -2));
        gap(col, 24);
        col.addView(label("Alert"));
        gap(col, 8);
        col.addView(settingsUi.alertGroup(), Ui.lp(-1, -2));
        gap(col, 24);
        col.addView(label("Reels and Shorts"));
        gap(col, 8);
        col.addView(ScrollUi.settingsGroup(this, settingsUi), Ui.lp(-1, -2));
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
        col.addView(Ui.grow(this));
        TextView foot = Ui.text(this, "Everything stays on this phone. " + Ui.APP_NAME + " has no account and no internet access.", 13, Ui.MUTED, Ui.REGULAR);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(Ui.dp(this, 10), Ui.dp(this, 28), Ui.dp(this, 10), 0);
        col.addView(foot, Ui.lp(-1, -2));
        return h[0];
    }

    // ---------------- Bottom navigation ----------------

    private LinearLayout buildNav() {
        LinearLayout bar = Ui.vbox(this);
        bar.addView(Ui.divider(this, Ui.LINE));
        LinearLayout row = Ui.hbox(this);
        int side = Ui.dp(this, 12);
        row.setPadding(side, Ui.dp(this, 6), side, Ui.dp(this, 10));
        String[] labels = {"Today", "History", "Settings"};
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            LinearLayout item = Ui.vbox(this);
            item.setGravity(Gravity.CENTER);
            item.setMinimumHeight(Ui.dp(this, 56));
            item.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 6));
            TextView t = Ui.text(this, labels[i], 14, Ui.MUTED, Ui.MEDIUM);
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(1);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
            tl.gravity = Gravity.CENTER_HORIZONTAL;
            item.addView(t, tl);
            View dot = new View(this);
            dot.setBackground(Ui.round(Ui.ACCENT, Ui.dp(this, 3)));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(this, 6), Ui.dp(this, 6));
            dlp.topMargin = Ui.dp(this, 6);
            dlp.gravity = Gravity.CENTER_HORIZONTAL;
            dot.setVisibility(View.INVISIBLE);
            item.addView(dot, dlp);
            item.setClickable(true);
            item.setContentDescription(labels[i]);
            item.setBackground(Ui.ripple(Ui.round(0x00000000, Ui.dp(this, 16)), Ui.dp(this, 16)));
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { if (page != idx) go(idx); }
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
