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
import android.widget.CompoundButton;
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

/**
 * Home. The app has two parts, each with its own tab, colour and setup:
 * Time (orange): a buzz every few minutes asks what you did, and you rate it.
 * Scroll (indigo): counts the reels, posts, stories, Shorts and pins you scroll.
 */
public class MainActivity extends Activity {
    private static final int TAB_TIME = 0, TAB_SCROLL = 1, TAB_SETTINGS = 2;
    /** Setup pages: SETUP + 0 is the welcome, SETUP + 1..n the steps in {@link #flow}, then the ready page. */
    private static final int SETUP = 10;
    private static final int CHOOSE = 1, TIME_WHEN = 2, TIME_ACCESS = 3, SCROLL_APPS = 4, SCROLL_ACCESS = 5;
    /** What the counter reads and never reads, agreed to right before Accessibility settings. */
    private static final int SCROLL_CONSENT = 9;

    private Prefs p;
    private FrameLayout content;
    private LinearLayout nav;
    /** The coloured pill behind the chosen tab. */
    private View navInd;
    private int page = TAB_TIME;
    private int shownPage = -1;
    private SettingsUi settingsUi;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private RollText countdown;
    private RingView ring;
    /** Sweep the ring in on this draw (the tab was just opened). */
    private boolean ringIn;
    private long shownNext = Long.MIN_VALUE;
    private boolean shownPaused;
    private final List<TextView> navLabels = new ArrayList<>();
    /** History range: 0 = last 7 days, 1 = last 30 days, 2 = everything since the first check-in (Pro). */
    private int historyView;
    private boolean timeHistory;
    private long openDay = -1;
    private Runnable typer;

    /** The steps of the setup now running, and what was picked on the first one. */
    private int[] flow = {CHOOSE};
    private boolean wantTime = true, wantScroll = true;
    private int returnTab = TAB_TIME;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (page == TAB_TIME && !timeHistory && p.timeOn()) {
                long next = p.nextAt();
                if (next != shownNext || p.paused() != shownPaused) render();
                else if (countdown != null && next > 0) {
                    long now = System.currentTimeMillis();
                    String d = Fmt.duration(next - now);
                    countdown.roll(d);
                    updateRing(next, now);
                }
            }
            handler.postDelayed(this, 1000);
        }
    };

    private final Runnable rerender = new Runnable() {
        @Override public void run() { render(); }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        p = new Prefs(this);
        Notifier.ensureChannel(this);
        Db.get(this).dedupe();
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        nav = buildNav();
        root.addView(nav, Ui.lp(-1, -2));
        Ui.fitBars(root);
        setContentView(root);
        listenForBack();
        page = p.setupDone() ? firstTab() : SETUP;
        render();
    }

    @Override protected void onResume() {
        super.onResume();
        if (p.setupDone()) Alarms.reschedule(this);
        render();
        // Ask Google Play whether Pro is still active (a lapsed or refunded plan turns it off).
        Pro.refresh(this, new Runnable() { @Override public void run() { if (!isFinishing()) render(); } });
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
        if (!goBack()) super.onBackPressed();
    }

    /**
     * Android 16 no longer calls onBackPressed for apps that target it; Back comes through this callback
     * instead. When there is nowhere left to go inside the app, it leaves like the system would.
     */
    private void listenForBack() {
        if (android.os.Build.VERSION.SDK_INT < 33) return;
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, new android.window.OnBackInvokedCallback() {
                    @Override public void onBackInvoked() {
                        if (!goBack()) moveTaskToBack(true);
                    }
                });
    }

    /** Steps back one screen inside the app; false when already on the first screen. */
    boolean goBack() {
        if (isSetup(page)) {
            int i = page - SETUP;
            if (i > flow.length) { go(firstTab()); return true; }
            if (i > 1) { go(page - 1); return true; }
            if (i == 1) { go(p.setupDone() ? returnTab : SETUP); return true; }
            return false;
        }
        if (page == TAB_TIME && timeHistory) { timeHistory = false; render(); return true; }
        if (page != firstTab()) { go(firstTab()); return true; }
        return false;
    }

    /** The tab that opens first: Time, unless only Scroll is in use. */
    private int firstTab() { return !p.timeOn() && ScrollCount.tracking(this) ? TAB_SCROLL : TAB_TIME; }

    private void go(int newPage) {
        page = newPage;
        render();
    }

    private boolean isSetup(int pg) { return pg >= SETUP; }

    /** Draws the current page again, after something outside it changed (like the free app). */
    void refresh() { render(); }

    private void render() {
        if (typer != null) { handler.removeCallbacks(typer); typer = null; }
        countdown = null;
        ring = null;
        shownNext = p.nextAt();
        shownPaused = p.paused();
        boolean changed = page != shownPage;
        int dir = !changed || shownPage < 0 ? 0 : isSetup(page) && isSetup(shownPage) ? (page > shownPage ? 1 : -1) : 0;
        content.removeAllViews();
        nav.setVisibility(isSetup(page) ? View.GONE : View.VISIBLE);
        View v;
        if (isSetup(page)) v = setup(page - SETUP, changed);
        else if (page == TAB_SCROLL) v = scrollTab(changed);
        else if (page == TAB_SETTINGS) v = settings();
        else v = timeTab(changed);
        content.addView(v, new FrameLayout.LayoutParams(-1, -1));
        if (changed && shownPage >= 0) Ui.pageIn(v, dir);
        for (int i = 0; i < navLabels.size(); i++) {
            boolean sel = i == page;
            TextView t = navLabels.get(i);
            View item = (View) t.getParent();
            int r = Ui.dp(this, 999);
            item.setBackground(sel ? null : Ui.ripple(Ui.round(0x00000000, r), r));
            t.setTextColor(sel ? 0xFFFFFFFF : Ui.MUTED);
            t.setTypeface(sel ? Ui.BOLD : Ui.MEDIUM);
            item.setSelected(sel);
        }
        if (!isSetup(page)) moveIndicator(page, changed && shownPage >= 0 && !isSetup(shownPage));
        shownPage = page;
    }

    /** The coloured pill behind the chosen tab glides to the new tab and stretches a little on the way. */
    private void moveIndicator(final int sel, final boolean glide) {
        int r = Ui.dp(this, 999);
        navInd.setBackground(sel == TAB_TIME ? Ui.gradient(Ui.ACCENT, Ui.ACCENT_2, r)
                : sel == TAB_SCROLL ? Ui.gradient(Ui.SCROLL, Ui.SCROLL_2, r) : Ui.round(Ui.INK, r));
        final View item = (View) navLabels.get(sel).getParent();
        Runnable place = new Runnable() {
            @Override public void run() {
                if (item.getWidth() == 0) { item.post(this); return; }
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) navInd.getLayoutParams();
                if (lp.width != item.getWidth() || lp.height != item.getHeight()) {
                    lp.width = item.getWidth();
                    lp.height = item.getHeight();
                    lp.topMargin = item.getTop();
                    navInd.setLayoutParams(lp);
                }
                navInd.setVisibility(View.VISIBLE);
                float x = item.getLeft();
                if (!glide || !Ui.motion()) {
                    navInd.animate().cancel();
                    navInd.setTranslationX(x);
                    navInd.setScaleX(1f);
                    return;
                }
                navInd.animate().translationX(x).setDuration(420).setInterpolator(new android.view.animation.OvershootInterpolator(1.1f)).start();
                navInd.setPivotX(item.getWidth() / 2f);
                navInd.setScaleX(1.18f);
                navInd.animate().scaleX(1f);
            }
        };
        place.run();
    }

    /** How far through the current block we are, for the ring. */
    private void updateRing(long next, long now) {
        if (ring == null) return;
        long len = p.interval() * 60_000L;
        long left = next - now;
        ring.setFraction(left >= len ? 0f : 1f - (float) left / len);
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

    /** Page title with the date (or a status) under it, and the Pause / Resume pill on the right when Time is on. */
    private View header(String title, String subtitle, boolean pausePill) {
        LinearLayout top = Ui.hbox(this);
        LinearLayout texts = Ui.vbox(this);
        if (subtitle != null) {
            TextView s = Ui.label(this, subtitle, Ui.MUTED);
            s.setMaxLines(2);
            texts.addView(s);
            texts.addView(Ui.space(this, 4));
        }
        TextView t = Ui.title(this, title, 46, Ui.INK);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        texts.addView(t);
        top.addView(texts, Ui.weight(1));
        if (pausePill && p.timeOn()) {
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-2, -2);
            pl.leftMargin = Ui.dp(this, 12);
            top.addView(PauseUi.pill(this, rerender), pl);
        }
        return top;
    }

    private String today() { return new SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(new Date()); }

    /** Small coloured mark and name of a part, e.g. the orange clock and "Time". */
    private View partTag(int kind) {
        LinearLayout row = Ui.hbox(this);
        View icon = PartIcon.view(this, kind, 20);
        row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));
        TextView t = Ui.label(this, kind == PartIcon.TIME ? "Time" : "Scroll", PartIcon.color(kind));
        t.setPadding(Ui.dp(this, 10), 0, 0, 0);
        row.addView(t);
        return row;
    }

    /** Section heading in Settings with the part's colour dot. */
    private View sectionLabel(String s, int color) {
        LinearLayout row = Ui.hbox(this);
        View dot = new View(this);
        dot.setBackground(Ui.round(color, Ui.dp(this, 4)));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.dp(this, 8), Ui.dp(this, 8));
        dl.rightMargin = Ui.dp(this, 8);
        row.addView(dot, dl);
        row.addView(label(s));
        return row;
    }

    // ---------------- Setup ----------------

    private static boolean has(int[] flow, int step) {
        for (int s : flow) if (s == step) return true;
        return false;
    }

    /** Sets up one part later, from its tab: just that part's two steps. */
    private void startFlow(int part) {
        if (part == PartIcon.TIME) flow = new int[]{TIME_WHEN, TIME_ACCESS};
        else if (ScrollCount.consented(this)) flow = new int[]{SCROLL_APPS, SCROLL_ACCESS};
        else flow = new int[]{SCROLL_APPS, SCROLL_CONSENT, SCROLL_ACCESS};
        returnTab = page;
        go(SETUP + 1);
    }

    private int partOf(int step) {
        if (step == TIME_WHEN || step == TIME_ACCESS) return PartIcon.TIME;
        if (step == SCROLL_APPS || step == SCROLL_CONSENT || step == SCROLL_ACCESS) return PartIcon.SCROLL;
        return -1;
    }

    private static boolean isStory(int step) { return Story.isStory(step); }

    /** How many story pages open the flow; they sit outside the "Step n of m" count. */
    private int storyCount() {
        int n = 0;
        for (int s : flow) if (isStory(s)) n++;
        return n;
    }

    /** Last step done: switch on what was set up and show the ready page. */
    private void finishFlow() {
        boolean firstRun = !p.setupDone();
        if (has(flow, TIME_WHEN)) { p.setTimeOn(true); p.setEnabled(true); }
        else if (firstRun) p.setTimeOn(false);
        if (has(flow, SCROLL_APPS)) ScrollCount.setTracking(this, true);
        else if (firstRun) ScrollCount.setTracking(this, false);
        p.setSetupDone(true);
        Alarms.reschedule(this);
        go(SETUP + flow.length + 1);
    }

    private View setup(int step, boolean animate) {
        if (step == 0) return welcome(animate);
        if (step > flow.length) return ready(animate);
        final int id = flow[step - 1];
        final boolean last = step == flow.length;
        ScrollView[] h = new ScrollView[1];
        LinearLayout col = column(h);

        // Back and progress: one segment per step, in the colour of its part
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
        final int story = storyCount();
        final boolean storyPage = isStory(id);
        top.addView(Ui.text(this, storyPage ? Story.section(id) : "Step " + (step - story) + " of " + (flow.length - story), 13, Ui.MUTED, Ui.MEDIUM));
        col.addView(top, Ui.lp(-1, -2));
        gap(col, 8);
        LinearLayout bar = Ui.hbox(this);
        int from = storyPage ? 1 : story + 1, to = storyPage ? story : flow.length;
        for (int i = from; i <= to; i++) {
            FrameLayout seg = new FrameLayout(this);
            seg.setBackground(Ui.round(Ui.LINE, Ui.dp(this, 2)));
            View fill = new View(this);
            int part = partOf(flow[i - 1]);
            fill.setBackground(part < 0 ? Ui.round(Ui.INK, Ui.dp(this, 2))
                    : Ui.gradient(PartIcon.color(part), part == PartIcon.TIME ? Ui.ACCENT_2 : Ui.SCROLL_2, Ui.dp(this, 2)));
            seg.addView(fill, new FrameLayout.LayoutParams(-1, -1));
            fill.setVisibility(i <= step ? View.VISIBLE : View.INVISIBLE);
            if (i == step && animate && Ui.motion()) {
                fill.setPivotX(0);
                fill.setScaleX(0f);
                fill.animate().scaleX(1f).setDuration(500).setStartDelay(120).setInterpolator(Ui.EASE).start();
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 3), 1);
            if (i > from) lp.leftMargin = Ui.dp(this, 6);
            bar.addView(seg, lp);
        }
        col.addView(bar, Ui.lp(-1, -2));
        gap(col, 28);

        List<View> parts = new ArrayList<>();
        TextView primary;
        TextView foot;
        View extra = null;
        int part = partOf(id);
        if (part >= 0) parts.add(partTag(part));
        Runnable storyPrimary = null;
        if (isStory(id)) {
            StoryUi.Page pg = StoryUi.build(this, id, new Runnable() {
                @Override public void run() { advance(); }
            });
            parts.addAll(pg.parts);
            primary = pg.primary;
            foot = pg.foot;
            extra = pg.extra;
            storyPrimary = pg.onPrimary;
        } else if (id == SCROLL_CONSENT) {
            parts.add(Ui.title(this, "Before you *turn it on*", 42, Ui.INK));
            parts.add(lead(ScrollUi.DISCLOSURE_LEAD));
            parts.add(ScrollUi.disclosure(this));
            foot = Ui.text(this, "Tap Agree to go on. Not now skips the counter for now.", 13, Ui.MUTED, Ui.REGULAR);
            primary = Ui.colorButton(this, "Agree and continue", Ui.SCROLL);
            TextView notNow = Ui.linkButton(this, "Not now", Ui.SUB);
            notNow.setGravity(Gravity.CENTER);
            notNow.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    // Skip the Accessibility step too: without consent it must not be offered.
                    int next = page + 1;
                    if (next - SETUP <= flow.length && flow[next - SETUP - 1] == SCROLL_ACCESS) page = next;
                    advance();
                }
            });
            extra = notNow;
        } else if (id == CHOOSE) {
            parts.add(Ui.title(this, "What do you want to *track?*", 42, Ui.INK));
            parts.add(lead("Pick one or both. Each has its own tab, and you can change this any time."));
            final View[] cards = new View[2];
            // A tap changes the steps that follow, so the page is drawn again with the new count.
            cards[0] = option(PartIcon.TIME, "Time", "Every 15 minutes your phone buzzes for 2 seconds and asks what you just did. You write one line and rate it.",
                    new Runnable() { @Override public void run() { wantTime = !wantTime; buildFlow(); render(); } });
            cards[1] = option(PartIcon.SCROLL, "Scroll", "Counts the reels, posts, stories, Shorts and pins you scroll on Instagram, YouTube, Snapchat, Pinterest and X.",
                    new Runnable() { @Override public void run() { wantScroll = !wantScroll; buildFlow(); render(); } });
            styleOption(cards[0], PartIcon.TIME, wantTime);
            styleOption(cards[1], PartIcon.SCROLL, wantScroll);
            LinearLayout both = Ui.vbox(this);
            both.addView(cards[0], Ui.lp(-1, -2));
            both.addView(Ui.space(this, 12));
            both.addView(cards[1], Ui.lp(-1, -2));
            parts.add(both);
            foot = Ui.text(this, "Takes about a minute. Nothing leaves your phone.", 13, Ui.MUTED, Ui.REGULAR);
            primary = Ui.primaryButton(this, "Continue");
            boolean any = wantTime || wantScroll;
            primary.setEnabled(any);
            primary.setAlpha(any ? 1f : 0.35f);
        } else if (id == TIME_WHEN) {
            final TextView[] summary = new TextView[1];
            settingsUi = new SettingsUi(this, new Runnable() {
                @Override public void run() { if (summary[0] != null) summary[0].setText(settingsUi.summary()); }
            });
            parts.add(Ui.title(this, "How often, and *when?*", 42, Ui.INK));
            parts.add(lead("Each time, your phone buzzes for 2 seconds and asks what you did. 15 minutes works for most people."));
            parts.add(settingsUi.intervalPicker());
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
        } else if (id == TIME_ACCESS) {
            settingsUi = new SettingsUi(this, null);
            parts.add(Ui.title(this, "Let it *reach* you", 42, Ui.INK));
            parts.add(lead("Allow these so the buzz comes on time, even with the screen off. Each one opens your phone's settings."));
            parts.add(settingsUi.permissionsList());
            foot = Ui.text(this, "You can change any of this later in Settings.", 13, Ui.MUTED, Ui.REGULAR);
            primary = Ui.primaryButton(this, last ? "Finish" : "Next");
        } else if (id == SCROLL_APPS) {
            settingsUi = new SettingsUi(this, null);
            parts.add(Ui.title(this, "Which apps should I *count?*", 42, Ui.INK));
            parts.add(lead("Each new reel, post, story, Short, pin or video you scroll past adds one."));
            parts.add(ScrollUi.appsGroup(this, settingsUi, null));
            LinearLayout pop = Ui.group(this);
            pop.addView(ScrollUi.popupRow(this, settingsUi));
            parts.add(pop);
            foot = Ui.text(this, "Only these apps. It never reads what's on screen.", 13, Ui.MUTED, Ui.REGULAR);
            primary = Ui.colorButton(this, "Next", Ui.SCROLL);
        } else {
            boolean on = ScrollCount.serviceOn(this);
            parts.add(Ui.title(this, on ? "The counter is *on*" : "Turn on the *counter*", 42, Ui.INK));
            parts.add(lead(on ? "It's counting from now. Open Instagram, YouTube, Snapchat, Pinterest or X and it adds up as you scroll."
                    : "Android only lets an app notice scrolling through Accessibility. You switch it on once, in your phone's settings."));
            parts.add(ScrollUi.statusRow(this));
            if (!on) {
                parts.add(ScrollUi.accessSteps(this));
                TextView info = Ui.softButton(this, "App info");
                info.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { ScrollUi.openAppInfo(MainActivity.this); }
                });
                parts.add(info);
            }
            foot = Ui.text(this, "Counts are close, not exact, and stay on this phone.", 13, Ui.MUTED, Ui.REGULAR);
            if (on) {
                primary = Ui.colorButton(this, last ? "Finish" : "Next", Ui.SCROLL);
            } else {
                primary = Ui.colorButton(this, "Open settings", Ui.SCROLL);
                TextView later = Ui.linkButton(this, "Do it later", Ui.SUB);
                later.setGravity(Gravity.CENTER);
                later.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { advance(); }
                });
                extra = later;
            }
        }
        for (int i = 0; i < parts.size(); i++) {
            View v = parts.get(i);
            col.addView(v, Ui.lp(-1, -2));
            if (i < parts.size() - 1) gap(col, i == 0 && part >= 0 ? 12 : i <= (part >= 0 ? 1 : 0) ? 10 : 24);
            if (animate) {
                if (v instanceof TextView && ((TextView) v).getTypeface() == Ui.SERIF) Ui.reveal((TextView) v, 60 + 70L * i);
                else Ui.enter(v, 80 + 70L * i, 16);
            }
        }
        col.addView(Ui.grow(this));
        gap(col, 28);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, 0, 0, Ui.dp(this, 12));
        col.addView(foot, Ui.lp(-1, -2));
        final boolean openSettings = id == SCROLL_ACCESS && !ScrollCount.serviceOn(this);
        final Runnable onStoryPrimary = storyPrimary;
        primary.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (id == CHOOSE) {
                    int at = page;
                    buildFlow();
                    go(at + 1);
                } else if (id == SCROLL_CONSENT) {
                    ScrollCount.setConsented(MainActivity.this, true);
                    advance();
                } else if (onStoryPrimary != null) {
                    onStoryPrimary.run();
                } else if (openSettings) {
                    ScrollUi.openAccessibility(MainActivity.this);
                } else {
                    advance();
                }
            }
        });
        col.addView(primary, Ui.lp(-1, -2));
        if (extra != null) col.addView(extra, Ui.lpm(this, -1, -2, 0, 4, 0, 0));
        return h[0];
    }

    /** First-run steps for what is picked on the first step. */
    private void buildFlow() {
        List<Integer> f = new ArrayList<>();
        for (int st : Story.STEPS) f.add(st);
        f.add(CHOOSE);
        if (wantTime) { f.add(TIME_WHEN); f.add(TIME_ACCESS); }
        if (wantScroll) {
            f.add(SCROLL_APPS);
            if (!ScrollCount.consented(this)) f.add(SCROLL_CONSENT);
            f.add(SCROLL_ACCESS);
        }
        flow = new int[f.size()];
        for (int i = 0; i < flow.length; i++) flow[i] = f.get(i);
    }

    /** Next step, or finish after the last one. */
    private void advance() {
        int step = page - SETUP;
        // The Pro offer comes once, right after the pledge, on top of the next step.
        if (step >= 1 && step <= flow.length && flow[step - 1] == Story.PLEDGE && !Pro.offerSeen(this) && !Pro.active(this)) {
            Pro.setOfferSeen(this);
            PaywallActivity.open(this, PaywallActivity.FROM_STORY);
        }
        if (step >= flow.length) finishFlow();
        else go(page + 1);
    }

    /** A big selectable card for one part on the "What do you want to track?" step. */
    private View option(int kind, String name, String desc, final Runnable toggle) {
        LinearLayout card = Ui.hbox(this);
        card.setGravity(Gravity.TOP);
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 20));
        View icon = PartIcon.view(this, kind, 44);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44));
        il.rightMargin = Ui.dp(this, 14);
        card.addView(icon, il);
        LinearLayout texts = Ui.vbox(this);
        texts.addView(Ui.title(this, name, 28, Ui.INK));
        TextView d = Ui.text(this, desc, 14, Ui.SUB, Ui.REGULAR);
        d.setLineSpacing(0, 1.1f);
        d.setPadding(0, Ui.dp(this, 4), 0, 0);
        texts.addView(d);
        card.addView(texts, Ui.weight(1));
        TextView check = Ui.text(this, "", 14, 0xFFFFFFFF, Ui.BOLD);
        check.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26));
        cl.leftMargin = Ui.dp(this, 10);
        card.addView(check, cl);
        card.setTag(check);
        card.setClickable(true);
        card.setFocusable(true);
        Ui.pressable(card);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggle.run(); }
        });
        return card;
    }

    private void styleOption(View card, int kind, boolean on) {
        int color = PartIcon.color(kind);
        int tint = kind == PartIcon.TIME ? Ui.ACCENT_SOFT : Ui.SCROLL_SOFT;
        card.setBackground(Ui.ripple(Ui.roundStroke(on ? tint : Ui.SURFACE, Ui.dp(this, 24), Ui.dp(this, on ? 2 : 1), on ? color : Ui.LINE), Ui.dp(this, 24)));
        TextView check = (TextView) card.getTag();
        check.setText(on ? "✓" : "");
        if (on && !card.isSelected() && card.isAttachedToWindow()) Ui.pop(check, 0);
        check.setBackground(on ? Ui.gradient(color, kind == PartIcon.TIME ? Ui.ACCENT_2 : Ui.SCROLL_2, Ui.dp(this, 13))
                : Ui.roundStroke(0x00000000, Ui.dp(this, 13), Ui.dp(this, 2), Ui.STROKE));
        card.setSelected(on);
        String name = kind == PartIcon.TIME ? "Time" : "Scroll";
        card.setContentDescription(name + (on ? ", picked" : ", not picked"));
    }

    private TextView lead(String s) {
        TextView t = Ui.text(this, s, 16, Ui.SUB, Ui.REGULAR);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    /** Puts soft glowing orbs of colour behind a page. */
    private View glow(View page, float[]... orbs) {
        FrameLayout f = new FrameLayout(this);
        f.addView(new GlowView(this, orbs), new FrameLayout.LayoutParams(-1, -1));
        f.addView(page, new FrameLayout.LayoutParams(-1, -1));
        return f;
    }

    /** First screen: the name, one line on what it does, and a live example of each part. */
    private View welcome(boolean animate) {
        ScrollView[] h = new ScrollView[1];
        LinearLayout col = column(h);
        LinearLayout brand = Ui.hbox(this);
        LogoView logo = new LogoView(this, 40);
        brand.addView(logo);
        TextView name = Ui.text(this, Ui.APP_NAME, 15, Ui.INK, Ui.BOLD);
        name.setPadding(Ui.dp(this, 12), 0, 0, 0);
        brand.addView(name);
        col.addView(brand);
        gap(col, 36);
        boolean small = Ui.screenWidthDp(this) < 360;
        TextView title = Ui.title(this, "See where your day *goes.*", small ? 50 : 62, Ui.INK);
        title.setLineSpacing(0, 0.86f);
        col.addView(title);
        gap(col, 14);
        TextView body = lead("Two quiet tools. One asks what you did with the last 15 minutes. The other counts what you scrolled.");
        col.addView(body);
        gap(col, 28);
        View time = previewCard();
        col.addView(time, Ui.lp(-1, -2));
        gap(col, 10);
        View scroll = scrollPreview();
        col.addView(scroll, Ui.lp(-1, -2));
        col.addView(Ui.grow(this));
        gap(col, 28);
        TextView start = Ui.primaryButton(this, "Get started");
        start.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                buildFlow();
                go(SETUP + 1);
            }
        });
        col.addView(start, Ui.lp(-1, -2));
        TextView smallPrint = Ui.text(this, "No account. Everything stays on your phone.", 13, Ui.MUTED, Ui.REGULAR);
        smallPrint.setGravity(Gravity.CENTER);
        smallPrint.setPadding(0, Ui.dp(this, 12), 0, 0);
        col.addView(smallPrint, Ui.lp(-1, -2));
        TextView restore = Ui.linkButton(this, "New phone? Restore from a backup", Ui.SUB);
        restore.setTextSize(14);
        restore.setGravity(Gravity.CENTER);
        restore.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(BackupActivity.intent(MainActivity.this, BackupActivity.MODE_RESTORE)); }
        });
        col.addView(restore, Ui.lp(-1, -2));
        if (animate) {
            logo.animateIn(0);
            Ui.reveal(title, 200);
            Ui.enter(body, 200, 18);
            Ui.enter(time, 280, 24);
            Ui.enter(scroll, 360, 24);
            Ui.enter(start, 460, 12);
        }
        return glow(h[0], GlowView.orb(0.92f, 0.08f, 0.85f, Ui.ACCENT, 0.42f), GlowView.orb(0.05f, 0.62f, 0.8f, Ui.SCROLL, 0.30f));
    }

    /** The Scroll example on the welcome screen. */
    private View scrollPreview() {
        LinearLayout card = Ui.vbox(this);
        card.setBackground(Ui.card(this, 24));
        int pd = Ui.dp(this, 20);
        card.setPadding(pd, Ui.dp(this, 18), pd, pd);
        card.addView(partTag(PartIcon.SCROLL));
        LinearLayout row = Ui.hbox(this);
        row.setGravity(Gravity.BOTTOM);
        TextView n = Ui.figure(this, "72", 56, Ui.INK);
        row.addView(n);
        TextView w = Ui.text(this, "scrolled today", 15, Ui.SUB, Ui.REGULAR);
        w.setPadding(Ui.dp(this, 10), 0, 0, Ui.dp(this, 8));
        row.addView(w, Ui.weight(1));
        card.addView(row, Ui.lpm(this, -1, -2, 0, 10, 0, 14));
        int[] counts = {41, 12, 6, 5, 8};
        int[] colors = new int[ScrollCount.APPS.length];
        for (int i = 0; i < colors.length; i++) colors[i] = ScrollCount.APPS[i].color;
        StackBar bar = new StackBar(this);
        bar.setData(counts, colors);
        bar.animateIn(1100);
        card.addView(bar, Ui.lp(-1, -2));
        LinearLayout apps = Ui.hbox(this);
        for (int i = 0; i < ScrollCount.APPS.length; i++) {
            LinearLayout one = Ui.hbox(this);
            one.setGravity(Gravity.CENTER_VERTICAL);
            View dot = new View(this);
            dot.setBackground(AppLogo.of(this, ScrollCount.APPS[i]));
            one.addView(dot, new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18)));
            TextView c = Ui.text(this, String.valueOf(counts[i]), 12, Ui.SUB, Ui.MEDIUM);
            c.setPadding(Ui.dp(this, 6), 0, 0, 0);
            one.addView(c);
            apps.addView(one, Ui.weight(1));
        }
        card.addView(apps, Ui.lpm(this, -1, -2, 0, 12, 0, 0));
        card.setContentDescription("Example: 72 scrolled today. Instagram 41, YouTube 12, Snapchat 6, Pinterest 5, X 8");
        return card;
    }

    private View previewCard() {
        LinearLayout card = Ui.vbox(this);
        card.setBackground(Ui.card(this, 24));
        int pd = Ui.dp(this, 20);
        card.setPadding(pd, Ui.dp(this, 18), pd, pd);
        LinearLayout head = Ui.hbox(this);
        head.addView(partTag(PartIcon.TIME), Ui.weight(1));
        head.addView(Ui.text(this, "4:15 to 4:30 PM", 12, Ui.MUTED, Ui.MEDIUM));
        card.addView(head, Ui.lp(-1, -2));
        TextView q = Ui.title(this, "What did you do in the last *15 minutes?*", 26, Ui.INK);
        q.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 14));
        card.addView(q);
        final TextView answer = Ui.text(this, "", 15, Ui.INK, Ui.REGULAR);
        answer.setBackground(Ui.roundStroke(Ui.SURFACE_2, Ui.dp(this, 14), Ui.dp(this, 1), Ui.LINE));
        answer.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        answer.setMinLines(2);
        card.addView(answer, Ui.lp(-1, -2));
        final TextView stars = Ui.text(this, "★★☆☆☆", 18, Ui.ACCENT, Ui.MEDIUM);
        stars.setLetterSpacing(0.15f);
        stars.setPadding(0, Ui.dp(this, 12), 0, 0);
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

    /** Last screen: what was switched on, and where to go next. */
    private View ready(boolean animate) {
        ScrollView[] h = new ScrollView[1];
        LinearLayout col = column(h);
        col.addView(Ui.grow(this));
        LogoView logo = new LogoView(this, 72);
        // The mark draws itself, then a burst of confetti goes off behind it.
        FrameLayout stage = new FrameLayout(this);
        final Burst burst = new Burst(this);
        stage.addView(burst, new FrameLayout.LayoutParams(-1, -1));
        stage.addView(logo, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        col.addView(stage, Ui.lp(-1, Ui.dp(this, 200)));
        gap(col, 24);
        TextView title = Ui.title(this, "You're *set.*", 56, Ui.INK);
        title.setGravity(Gravity.CENTER);
        col.addView(title, Ui.lp(-1, -2));
        gap(col, 24);
        LinearLayout card = Ui.group(this);
        final boolean time = has(flow, TIME_WHEN), scroll = has(flow, SCROLL_APPS);
        if (time) {
            long next = p.nextAt();
            String first;
            if (next <= 0) first = "No active days are picked yet. Choose some in Settings.";
            else {
                long now = System.currentTimeMillis();
                String day = Fmt.sameDayMs(next, now) ? "" : Fmt.sameDayMs(next, Fmt.addDays(Fmt.startOfDay(now), 1)) ? "tomorrow " : Fmt.day(next) + " ";
                first = "First buzz " + day + "at " + Fmt.time(this, next) + ", then every " + SettingsUi.intervalText(p.interval()) + ".";
            }
            card.addView(readyRow(PartIcon.TIME, first));
        }
        if (scroll) {
            if (time) card.addView(Ui.divider(this, Ui.LINE_SOFT));
            card.addView(readyRow(PartIcon.SCROLL, ScrollCount.serviceOn(this)
                    ? "Counting " + ScrollCount.appsOnText(this) + "."
                    : "Turn on the counter from the Scroll tab when you're ready."));
        }
        col.addView(card, Ui.lp(-1, -2));
        col.addView(Ui.grow(this));
        gap(col, 28);
        TextView go = Ui.primaryButton(this, "Start");
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { go(time ? TAB_TIME : TAB_SCROLL); }
        });
        col.addView(go, Ui.lp(-1, -2));
        TextView test = null;
        if (time) {
            gap(col, 10);
            test = Ui.softButton(this, "Try a check-in now");
            test.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    sendBroadcast(new Intent(MainActivity.this, AlarmReceiver.class).setAction(AlarmReceiver.ACTION_TEST));
                    go(TAB_TIME);
                }
            });
            col.addView(test, Ui.lp(-1, -2));
        }
        if (animate) {
            logo.animateIn(80);
            stage.postDelayed(new Runnable() { @Override public void run() { burst.play(); } }, 1050);
            Ui.reveal(title, 300);
            Ui.enter(card, 320, 16);
            Ui.enter(go, 440, 10);
            if (test != null) Ui.enter(test, 500, 10);
        }
        return glow(h[0], GlowView.orb(0.5f, 0.22f, 0.75f, time ? Ui.ACCENT : Ui.SCROLL, 0.38f),
                GlowView.orb(0.85f, 0.45f, 0.5f, scroll ? Ui.SCROLL : Ui.ACCENT_2, 0.22f));
    }

    private View readyRow(int kind, String text) {
        LinearLayout row = Ui.hbox(this);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 16));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36));
        il.rightMargin = Ui.dp(this, 14);
        row.addView(PartIcon.view(this, kind, 36), il);
        LinearLayout texts = Ui.vbox(this);
        texts.addView(Ui.heading(this, kind == PartIcon.TIME ? "Time" : "Scroll", 16, Ui.INK));
        TextView t = Ui.text(this, text, 15, Ui.SUB, Ui.REGULAR);
        t.setPadding(0, Ui.dp(this, 2), 0, 0);
        texts.addView(t);
        row.addView(texts, Ui.weight(1));
        return row;
    }

    // ---------------- Time tab ----------------

    private View timeTab(boolean animate) {
        ScrollView[] h = new ScrollView[1];
        LinearLayout col = column(h);
        List<View> anim = new ArrayList<>();
        col.addView(header("Time", today(), true), Ui.lp(-1, -2));
        gap(col, 20);
        if (!p.timeOn()) {
            View card = offCard(PartIcon.TIME, "Not set up", "Check in every *15 minutes*",
                    "Your phone buzzes for 2 seconds and asks what you just did. One honest line each time shows where the day went.",
                    "Set up Time", new Runnable() { @Override public void run() { startFlow(PartIcon.TIME); } });
            col.addView(card, Ui.lp(-1, -2));
            if (animate) Ui.enter(card, 60, 12);
            return glow(h[0], GlowView.orb(0.85f, 0.2f, 0.8f, Ui.ACCENT, 0.28f));
        }
        LinearLayout seg = Ui.hbox(this);
        seg.setBackground(Ui.roundStroke(Ui.SURFACE, Ui.dp(this, 999), Math.max(1, Ui.dp(this, 1)), Ui.LINE));
        seg.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        seg.addView(segButton("Today", !timeHistory, new Runnable() { @Override public void run() { timeHistory = false; render(); } }), new LinearLayout.LayoutParams(0, -2, 1));
        seg.addView(segButton("History", timeHistory, new Runnable() { @Override public void run() { timeHistory = true; render(); } }), new LinearLayout.LayoutParams(0, -2, 1));
        col.addView(seg, Ui.lp(-1, -2));
        gap(col, 24);
        ringIn = animate;
        if (timeHistory) history(col);
        else todayBody(col, anim);
        if (animate) for (int i = 0; i < anim.size(); i++) Ui.enter(anim.get(i), 40L * i, 12);
        return timeHistory ? h[0] : glow(h[0], GlowView.orb(0.5f, 0.3f, 0.75f, Ui.ACCENT, p.paused() ? 0.10f : 0.26f));
    }

    /** A part that isn't set up yet: its mark, what it does, and one button. */
    private View offCard(int kind, String tag, String title, String body, String button, final Runnable action) {
        LinearLayout card = Ui.vbox(this);
        card.setBackground(Ui.card(this, 28));
        int pd = Ui.dp(this, 24);
        card.setPadding(pd, pd, pd, pd);
        card.addView(PartIcon.view(this, kind, 52));
        card.addView(Ui.space(this, 22));
        card.addView(Ui.label(this, tag, PartIcon.color(kind)));
        card.addView(Ui.space(this, 8));
        card.addView(Ui.title(this, title, 36, Ui.INK));
        TextView sub = Ui.text(this, body, 15, Ui.SUB, Ui.REGULAR);
        sub.setLineSpacing(0, 1.1f);
        sub.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 22));
        card.addView(sub);
        TextView b = kind == PartIcon.TIME ? Ui.primaryButton(this, button) : Ui.colorButton(this, button, Ui.SCROLL);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        card.addView(b, Ui.lp(-1, -2));
        return card;
    }

    private void todayBody(LinearLayout col, List<View> anim) {
        long now = System.currentTimeMillis();
        Db db = Db.get(this);
        final Db.Entry pending = db.latestPending();
        long sod = Fmt.startOfDay(now);
        List<Db.Entry> todays = db.range(sod, Fmt.addDays(sod, 1));
        Stats.Day d = Stats.day(todays);
        boolean paused = p.paused();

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
            // The ring fills as the current block passes; the countdown sits in the middle.
            boolean small = Ui.screenWidthDp(this) < 360;
            ring = new RingView(this, small ? 260 : 300, Ui.ACCENT, Ui.ACCENT_2);
            LinearLayout mid = Ui.vbox(this);
            mid.setGravity(Gravity.CENTER);
            mid.addView(Ui.label(this, "Next check-in", Ui.MUTED));
            RollText big = new RollText(this);
            Ui.styleFigure(big, small ? 60 : 72, Ui.INK);
            big.setGravity(Gravity.CENTER);
            big.setTag(small ? 60f : 72f);
            TextView sub = Ui.text(this, "", 14, Ui.SUB, Ui.REGULAR);
            sub.setGravity(Gravity.CENTER);
            String rhythm;
            if (next > 0) {
                big.setText(Fmt.duration(next - now));
                countdown = big;
                updateRing(next, now);
                sub.setText(Fmt.sameDayMs(next, now) ? "at " + Fmt.time(this, next)
                        : (Fmt.sameDayMs(next, Fmt.addDays(sod, 1)) ? "tomorrow at " : Fmt.day(next) + " at ") + Fmt.time(this, next));
                rhythm = "Every " + SettingsUi.intervalText(p.interval()) + ", " + Fmt.time(this, Fmt.atMinute(now, p.startMin())) + " to " + Fmt.time(this, Fmt.atMinute(now, p.endMin()));
            } else {
                big.setText("--:--");
                sub.setText("no active days");
                rhythm = "No active days picked. Choose some in Settings.";
            }
            mid.addView(big, Ui.lpm(this, -2, -2, 0, 8, 0, 6));
            mid.addView(sub);
            FrameLayout.LayoutParams ml = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
            ring.addView(mid, ml);
            if (ringIn) ring.animateIn();
            ring.setContentDescription("Next check-in " + sub.getText());
            LinearLayout hero = Ui.vbox(this);
            hero.setGravity(Gravity.CENTER_HORIZONTAL);
            hero.addView(ring);
            TextView rh = Ui.text(this, rhythm, 13, Ui.MUTED, Ui.MEDIUM);
            rh.setGravity(Gravity.CENTER);
            hero.addView(rh, Ui.lpm(this, -1, -2, 0, 4, 0, 0));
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

        gap(col, 8);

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
    }

    private LinearLayout.LayoutParams tileLp(boolean gapLeft) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        if (gapLeft) lp.leftMargin = Ui.dp(this, 8);
        return lp;
    }

    private View tile(String value, String what, int color) {
        LinearLayout t = Ui.vbox(this);
        t.setBackground(Ui.card(this, 20));
        t.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14));
        TextView v = Ui.figure(this, value, 36, color);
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
        card.setBackground(Ui.card(this, 28));
        int pd = Ui.dp(this, 22);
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
        card.addView(Ui.title(this, PauseUi.headline(this, p), 40, Ui.INK));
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
        card.setBackground(Ui.ripple(Ui.gradient(Ui.ACCENT, Ui.ACCENT_2, Ui.dp(this, 22)), Ui.dp(this, 22), 0x33FFFFFF));
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        card.setMinimumHeight(Ui.dp(this, 72));
        View dot = new View(this);
        dot.setBackground(Ui.round(0xFFFFFFFF, Ui.dp(this, 5)));
        card.addView(dot, new LinearLayout.LayoutParams(Ui.dp(this, 10), Ui.dp(this, 10)));
        Ui.breathe(dot);
        LinearLayout texts = Ui.vbox(this);
        texts.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 8), 0);
        texts.addView(Ui.text(this, "Waiting for you", 16, 0xFFFFFFFF, Ui.MEDIUM));
        TextView r = Ui.text(this, Fmt.range(this, e.blockStart, e.slot), 14, 0xE6FFFFFF, Ui.REGULAR);
        r.setMaxLines(1);
        r.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(r);
        card.addView(texts, Ui.weight(1));
        TextView go = Ui.text(this, "Write it", 15, Ui.ON_INK, Ui.BOLD);
        go.setGravity(Gravity.CENTER);
        go.setMinHeight(Ui.dp(this, 40));
        go.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 18), 0);
        go.setBackground(Ui.round(Ui.INK, Ui.dp(this, 999)));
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
        TextView time = Ui.text(this, Fmt.time(this, e.blockStart), 13, Ui.MUTED, Ui.MEDIUM);
        time.setMaxLines(1);
        row.addView(time, new LinearLayout.LayoutParams(Ui.dp(this, narrow ? 64 : 76), -2));
        LinearLayout dots = Ui.hbox(this);
        for (int k = 0; k < 5; k++) {
            View dt = new View(this);
            boolean on = e.status == Db.DONE && k < e.rating;
            dt.setBackground(Ui.round(on ? Ui.ACCENT : Ui.MID, Ui.dp(this, 3)));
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

    // ---------------- History (inside the Time tab) ----------------

    private void history(LinearLayout col) {
        long now = System.currentTimeMillis();
        long sod = Fmt.startOfDay(now);
        Db db = Db.get(this);
        final boolean allTime = historyView == 2;
        final int days = historyDays(db, sod);

        LinearLayout range0 = Ui.hbox(this);
        range0.addView(label(allTime ? "All time" : historyView == 1 ? "Last 30 days" : "Last 7 days"), Ui.weight(1));
        TextView toggle = Ui.linkButton(this, historyView == 0 ? "Show 30 days" : historyView == 1 ? "Show all time" : "Show 7 days", Ui.INK);
        toggle.setTextSize(14);
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (historyView == 0 && !Pro.active(MainActivity.this)) { PaywallActivity.open(MainActivity.this, PaywallActivity.FROM_HISTORY); return; }
                historyView = (historyView + 1) % 3;
                render();
            }
        });
        range0.addView(toggle);
        col.addView(range0, Ui.lp(-1, -2));
        gap(col, 8);
        long from = Fmt.startOfDay(Fmt.addDays(sod, -(days - 1)));
        List<Db.Entry> range = db.range(from, Fmt.addDays(sod, 1));
        Stats.Day all = Stats.day(range);
        LinearLayout nums = Ui.hbox(this);
        nums.setGravity(Gravity.BOTTOM);
        LinearLayout left = Ui.vbox(this);
        TextView avg = Ui.figure(this, all.rated == 0 ? "–" : String.format(Locale.US, "%.1f", all.avg()), Ui.screenWidthDp(this) < 360 ? 72 : 88, Ui.INK);
        left.addView(avg);
        left.addView(Ui.text(this, allTime ? "average, all " + days + (days == 1 ? " day" : " days")
                : historyView == 1 ? "average, last 30 days" : "average this week", 15, Ui.SUB, Ui.REGULAR));
        nums.addView(left, Ui.weight(1));
        LinearLayout right = Ui.vbox(this);
        right.setGravity(Gravity.END);
        TextView answered = Ui.figure(this, all.done + " / " + all.due(), 32, Ui.INK);
        answered.setGravity(Gravity.END);
        right.addView(answered);
        TextView al = Ui.text(this, "written", 15, Ui.SUB, Ui.REGULAR);
        al.setGravity(Gravity.END);
        right.addView(al);
        nums.addView(right);
        col.addView(nums, Ui.lp(-1, -2));
        gap(col, 24);

        // One query for the whole range, sorted into days here.
        java.util.HashMap<Long, List<Db.Entry>> byDay = new java.util.HashMap<>();
        for (Db.Entry e : range) {
            Long k = Fmt.startOfDay(e.slot);
            List<Db.Entry> l = byDay.get(k);
            if (l == null) { l = new ArrayList<>(); byDay.put(k, l); }
            l.add(e);
        }
        List<Long> dayStarts = new ArrayList<>();
        List<Stats.Day> dayStats = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            long ds = Fmt.startOfDay(Fmt.addDays(sod, i - (days - 1)));
            List<Db.Entry> l = byDay.get(ds);
            dayStarts.add(ds);
            dayStats.add(Stats.day(l == null ? new ArrayList<Db.Entry>() : l));
        }
        // The chart shows at most the last 30 days, so the bars stay readable; the list below goes back to the start.
        int bars = Math.min(days, 30);
        float[] values = new float[bars];
        String[] labels = new String[bars];
        SimpleDateFormat letter = new SimpleDateFormat("EEE", Locale.getDefault());
        SimpleDateFormat dayNum = new SimpleDateFormat("d", Locale.getDefault());
        for (int b = 0; b < bars; b++) {
            int i = days - bars + b;
            long ds = dayStarts.get(i);
            Stats.Day dd = dayStats.get(i);
            values[b] = dd.rated == 0 ? (dd.done > 0 ? 0.4f : -1) : dd.avg();
            labels[b] = bars > 7 ? ((bars - 1 - b) % 7 == 0 ? dayNum.format(new Date(ds)) : "") : letter.format(new Date(ds));
        }
        BarChartView chart = new BarChartView(this);
        chart.setContentDescription("Average rating per day");
        chart.setData(values, labels, bars - 1);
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
    }

    /** How many days the history shows: 7, 30, or every day since the first check-in. Nothing is ever deleted. */
    private int historyDays(Db db, long sod) {
        if (historyView == 1) return 30;
        if (historyView != 2) return 7;
        long first = db.firstSlot();
        if (first <= 0 || first >= sod) return 1;
        long start = Fmt.startOfDay(first);
        int n = 1;
        while (n < 3660 && Fmt.startOfDay(Fmt.addDays(sod, -(n - 1))) > start) n++;
        return n;
    }

    private TextView segButton(String label, boolean sel, final Runnable pick) {
        TextView t = Ui.text(this, label, 14, sel ? Ui.ON_INK : Ui.SUB, sel ? Ui.BOLD : Ui.MEDIUM);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(Ui.dp(this, 38));
        t.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        t.setBackground(sel ? Ui.round(Ui.INK, Ui.dp(this, 999)) : null);
        t.setClickable(true);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { if (!v.isSelected()) pick.run(); }
        });
        t.setSelected(sel);
        return t;
    }

    private View dayRow(final long day, Stats.Day dd, Db db) {
        LinearLayout wrap = Ui.vbox(this);
        LinearLayout row = Ui.hbox(this);
        row.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 16));
        LinearLayout t = Ui.vbox(this);
        t.addView(Ui.heading(this, Fmt.day(day), 16, Ui.INK));
        String count = dd.done + " of " + dd.due() + " written";
        if (dd.missed > 0) count += ", " + dd.missed + " missed";
        t.addView(Ui.text(this, count, 14, Ui.SUB, Ui.REGULAR));
        row.addView(t, Ui.weight(1));
        row.addView(Ui.figure(this, dd.rated == 0 ? "–" : String.format(Locale.US, "%.1f", dd.avg()), 26, Ui.INK));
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

    /** Settings: Pro status, with the way to get it, restore it or manage it in Google Play. */
    private View proGroup() {
        LinearLayout g = Ui.group(this);
        final boolean pro = Pro.active(this);
        LinearLayout row = Ui.hbox(this);
        row.setMinimumHeight(Ui.dp(this, 64));
        row.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        LinearLayout texts = Ui.vbox(this);
        texts.addView(Ui.text(this, pro ? "Pro is on" : "Free", 16, Ui.INK, Ui.REGULAR));
        texts.addView(Ui.text(this, pro ? "Everything in all five apps, all your history, hard lock, export"
                : "Counting Instagram Reels, 7 days of history", 13, Ui.MUTED, Ui.REGULAR));
        row.addView(texts, Ui.weight(1));
        g.addView(row);
        g.addView(Ui.divider(this, Ui.LINE_SOFT));
        TextView act = Ui.linkButton(this, pro ? "Manage subscription" : "See Pro", pro ? Ui.INK : Ui.SCROLL);
        act.setMinHeight(Ui.dp(this, 56));
        act.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (pro) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Pro.MANAGE_URL))); } catch (RuntimeException ignored) {}
                } else {
                    PaywallActivity.open(MainActivity.this, PaywallActivity.FROM_SETTINGS);
                }
            }
        });
        g.addView(act);
        return g;
    }

    private void shareCsv() {
        if (!Pro.active(this)) { PaywallActivity.open(this, PaywallActivity.FROM_EXPORT); return; }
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

    // ---------------- Scroll tab ----------------

    private View scrollTab(boolean animate) {
        ScrollView[] h = new ScrollView[1];
        LinearLayout col = column(h);
        List<View> anim = new ArrayList<>();
        col.addView(header("Scroll", today(), false), Ui.lp(-1, -2));
        gap(col, 24);
        ScrollUi.animate = animate;
        ScrollUi.body(this, col, anim, new Runnable() {
            @Override public void run() {
                if (ScrollCount.tracking(MainActivity.this)) ScrollUi.howTo(MainActivity.this);
                else startFlow(PartIcon.SCROLL);
            }
        }, new Runnable() {
            @Override public void run() { go(TAB_SETTINGS); }
        });
        if (animate) for (int i = 0; i < anim.size(); i++) Ui.enter(anim.get(i), 50L * i, 12);
        return glow(h[0], GlowView.orb(0.15f, 0.16f, 0.8f, Ui.SCROLL, ScrollCount.serviceOn(this) ? 0.30f : 0.18f));
    }

    // ---------------- Settings ----------------

    private View settings() {
        ScrollView[] h = new ScrollView[1];
        LinearLayout col = column(h);
        settingsUi = new SettingsUi(this, null);
        col.addView(header("Settings", p.timeOn() ? PauseUi.shortStatus(this, p) : "Time check-ins are off", true), Ui.lp(-1, -2));
        gap(col, 24);

        // Time
        col.addView(sectionLabel("Time check-ins", Ui.ACCENT));
        gap(col, 8);
        LinearLayout tg = Ui.group(this);
        tg.addView(settingsUi.switchRow("Check-ins", p.timeOn() ? "A buzz asks what you did" : "Off. No buzzes.", p.timeOn(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(CompoundButton b, boolean v) {
                        p.setTimeOn(v);
                        if (v) p.setEnabled(true);
                        Alarms.reschedule(MainActivity.this);
                        render();
                    }
                }));
        col.addView(tg, Ui.lp(-1, -2));
        if (p.timeOn()) {
            gap(col, 12);
            col.addView(settingsUi.scheduleGroup(), Ui.lp(-1, -2));
            gap(col, 12);
            col.addView(settingsUi.alertGroup(), Ui.lp(-1, -2));
        }
        gap(col, 28);

        // Scroll
        col.addView(sectionLabel("Scroll tracking", Ui.SCROLL));
        gap(col, 8);
        col.addView(ScrollUi.settingsGroup(this, settingsUi, rerender), Ui.lp(-1, -2));
        gap(col, 28);

        col.addView(sectionLabel("Phone access", Ui.INK));
        gap(col, 8);
        col.addView(settingsUi.accessGroup(), Ui.lp(-1, -2));
        gap(col, 28);
        col.addView(sectionLabel("Pro", Ui.SCROLL));
        gap(col, 8);
        col.addView(proGroup(), Ui.lp(-1, -2));
        gap(col, 28);
        col.addView(sectionLabel("Your data", Ui.INK));
        gap(col, 8);
        LinearLayout data = Ui.group(this);
        if (p.timeOn()) {
            TextView test = Ui.linkButton(this, "Send a test check-in now", Ui.INK);
            test.setMinHeight(Ui.dp(this, 56));
            test.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    sendBroadcast(new Intent(MainActivity.this, AlarmReceiver.class).setAction(AlarmReceiver.ACTION_TEST));
                }
            });
            data.addView(test);
            data.addView(Ui.divider(this, Ui.LINE_SOFT));
        }
        TextView backup = Ui.linkButton(this, "Back up to a file", Ui.INK);
        backup.setMinHeight(Ui.dp(this, 56));
        backup.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(BackupActivity.intent(MainActivity.this, BackupActivity.MODE_BACKUP)); }
        });
        data.addView(backup);
        long saved = Backup.lastSaved(this);
        TextView savedLine = Ui.text(this, saved > 0 ? "Last saved " + BackupActivity.when(saved) + ". Locked with your 12 words."
                : "Locked with 12 words only you have. Move to a new phone with it.", 13, Ui.MUTED, Ui.REGULAR);
        savedLine.setPadding(0, 0, 0, Ui.dp(this, 12));
        data.addView(savedLine);
        data.addView(Ui.divider(this, Ui.LINE_SOFT));
        TextView restoreRow = Ui.linkButton(this, "Restore from a backup", Ui.INK);
        restoreRow.setMinHeight(Ui.dp(this, 56));
        restoreRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(BackupActivity.intent(MainActivity.this, BackupActivity.MODE_RESTORE)); }
        });
        data.addView(restoreRow);
        data.addView(Ui.divider(this, Ui.LINE_SOFT));
        TextView export = Ui.linkButton(this, "Export check-ins as CSV", Ui.INK);
        export.setMinHeight(Ui.dp(this, 56));
        export.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { shareCsv(); }
        });
        data.addView(export);
        data.addView(Ui.divider(this, Ui.LINE_SOFT));
        TextView clear = Ui.linkButton(this, "Delete all check-ins", Ui.RED);
        clear.setMinHeight(Ui.dp(this, 56));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                        .setTitle("Delete all check-ins?")
                        .setMessage("Every check-in and note is removed from this phone. This can't be undone.")
                        .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) { Db.get(MainActivity.this).clearAll(); render(); }
                        })
                        .setNegativeButton("Cancel", null).show();
            }
        });
        data.addView(clear);
        data.addView(Ui.divider(this, Ui.LINE_SOFT));
        TextView privacy = Ui.linkButton(this, "Privacy policy", Ui.INK);
        privacy.setMinHeight(Ui.dp(this, 56));
        privacy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Ui.PRIVACY_URL)));
                } catch (RuntimeException ignored) {}
            }
        });
        data.addView(privacy);
        col.addView(data, Ui.lp(-1, -2));
        col.addView(Ui.grow(this));
        TextView foot = Ui.text(this, "Everything stays on this phone. No account, no servers, no ads. Payments go through Google Play.", 13, Ui.MUTED, Ui.REGULAR);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(Ui.dp(this, 10), Ui.dp(this, 28), Ui.dp(this, 10), 0);
        col.addView(foot, Ui.lp(-1, -2));
        return h[0];
    }

    // ---------------- Bottom navigation ----------------

    /** A floating capsule: the open tab is filled with its part's colour. */
    private LinearLayout buildNav() {
        LinearLayout bar = Ui.vbox(this);
        bar.setBackgroundColor(Ui.BG);
        int side = Ui.dp(this, side() - 4);
        bar.setPadding(side, Ui.dp(this, 6), side, Ui.dp(this, 14));
        FrameLayout track = new FrameLayout(this);
        track.setBackground(Ui.roundStroke(Ui.SURFACE, Ui.dp(this, 999), Math.max(1, Ui.dp(this, 1)), Ui.LINE));
        navInd = new View(this);
        navInd.setVisibility(View.INVISIBLE);
        navInd.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        track.addView(navInd, new FrameLayout.LayoutParams(0, 0));
        LinearLayout row = Ui.hbox(this);
        int pd = Ui.dp(this, 6);
        row.setPadding(pd, pd, pd, pd);
        String[] labels = {"Time", "Scroll", "Settings"};
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            LinearLayout item = Ui.vbox(this);
            item.setGravity(Gravity.CENTER);
            item.setMinimumHeight(Ui.dp(this, 48));
            TextView t = Ui.text(this, labels[i], 14, Ui.MUTED, Ui.MEDIUM);
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(1);
            item.addView(t, new LinearLayout.LayoutParams(-2, -2));
            item.setClickable(true);
            item.setContentDescription(labels[i]);
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { if (page != idx) go(idx); }
            });
            row.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
            navLabels.add(t);
        }
        track.addView(row, new FrameLayout.LayoutParams(-1, -2));
        bar.addView(track, Ui.lp(-1, -2));
        return bar;
    }
}
