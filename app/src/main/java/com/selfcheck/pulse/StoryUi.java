package com.selfcheck.pulse;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/**
 * The pages of the first-run story: seven one-tap questions, three reality checks built from the
 * answers, the answers played back, a goal and a pledge. Numbers always come from their answers.
 */
final class StoryUi {
    private StoryUi() {}

    /** One page's parts, laid out by the setup screen. */
    static final class Page {
        final List<View> parts = new ArrayList<>();
        TextView primary;
        TextView foot;
        View extra;
        /** Runs on the primary button instead of just moving on (it saves, then moves on). */
        Runnable onPrimary;
    }

    static Page build(final Activity a, int id, final Runnable next) {
        Page p = new Page();
        switch (id) {
            case Story.Q_AGE: {
                title(p, a, "First, how *old* are you?", "So the maths fits your life. Nobody sees this but you.");
                LinearLayout list = Ui.vbox(a);
                for (int i = 0; i < Story.AGES.length; i++) {
                    final int v = i;
                    add(list, a, choice(a, Story.AGES[i], null, Story.age(a) == i, new Runnable() {
                        @Override public void run() { Story.setAge(a, v); next.run(); }
                    }));
                }
                p.parts.add(list);
                skip(p, a);
                break;
            }
            case Story.Q_HOURS: {
                title(p, a, "How long are you on your *phone* each day?", "Drag to your best guess. Your phone's Screen time has the real number.");
                float now = ScrollCount.guessHours(a) > 0 ? ScrollCount.guessHours(a) : 3f;
                final float[] hours = {now};
                final TextView big = Ui.figure(a, Story.hours(now), 56, Ui.INK);
                final TextView sub = Ui.text(a, hoursLine(now), 15, Ui.SUB, Ui.REGULAR);
                // 30 min steps from 30 min to 12 hours
                SeekBar bar = slider(a, 23, Math.round(now * 2) - 1, new Slide() {
                    @Override public void to(int step) {
                        hours[0] = (step + 1) / 2f;
                        big.setText(Story.hours(hours[0]));
                        sub.setText(hoursLine(hours[0]));
                    }
                });
                bar.setContentDescription("Hours on your phone a day");
                p.parts.add(dial(a, big, sub, bar));
                p.foot = muted(a, "Stays on this phone.");
                p.primary = Ui.primaryButton(a, "Next");
                p.onPrimary = new Runnable() {
                    @Override public void run() {
                        ScrollCount.setGuess(a, ScrollCount.guessReels(a), hours[0]);
                        next.run();
                    }
                };
                p.extra = skipLink(a, next);
                break;
            }
            case Story.Q_TOP_APP: {
                title(p, a, "Which app takes most of your *time?*", "The one you open without thinking.");
                LinearLayout list = Ui.vbox(a);
                String top = Story.topApp(a);
                for (final ScrollCount.App app : ScrollCount.APPS) {
                    add(list, a, choice(a, app.name, AppLogo.of(a, app), top.equals(app.pkg), new Runnable() {
                        @Override public void run() { Story.setTopApp(a, app.pkg); next.run(); }
                    }));
                }
                add(list, a, choice(a, "Something else", null, "other".equals(top), new Runnable() {
                    @Override public void run() { Story.setTopApp(a, "other"); next.run(); }
                }));
                p.parts.add(list);
                skip(p, a);
                break;
            }
            case Story.Q_REELS: {
                title(p, a, "How many reels and posts do you *scroll* a day?", "Your best guess across Instagram, YouTube, Snapchat, Pinterest and X. Most people guess low.");
                int now = ScrollCount.guessReels(a) > 0 ? ScrollCount.guessReels(a) : 100;
                final int[] reels = {now};
                final TextView big = Ui.figure(a, reelsText(now), 56, Ui.INK);
                final TextView sub = Ui.text(a, reelsLine(now), 15, Ui.SUB, Ui.REGULAR);
                // Steps of 10, up to 600
                SeekBar bar = slider(a, 60, Math.min(60, now / 10), new Slide() {
                    @Override public void to(int step) {
                        reels[0] = step * 10;
                        big.setText(reelsText(reels[0]));
                        sub.setText(reelsLine(reels[0]));
                    }
                });
                bar.setContentDescription("Reels and posts a day");
                p.parts.add(dial(a, big, sub, bar));
                p.foot = muted(a, "Once it's on, the app counts the real number.");
                p.primary = Ui.primaryButton(a, "Next");
                p.onPrimary = new Runnable() {
                    @Override public void run() {
                        ScrollCount.setGuess(a, reels[0], ScrollCount.guessHours(a));
                        next.run();
                    }
                };
                p.extra = skipLink(a, next);
                break;
            }
            case Story.Q_MORNING: {
                title(p, a, "What about the first thing in the *morning?*", "Be honest. Your phone already knows.");
                LinearLayout list = Ui.vbox(a);
                for (int i = 0; i < Story.MORNING.length; i++) {
                    final int v = i;
                    add(list, a, choice(a, Story.MORNING[i], null, Story.morning(a) == i, new Runnable() {
                        @Override public void run() { Story.setMorning(a, v); next.run(); }
                    }));
                }
                p.parts.add(list);
                skip(p, a);
                break;
            }
            case Story.Q_FEEL: {
                title(p, a, "How do you feel after a long *scroll?*", "Think of the last time you looked up and an hour was gone.");
                LinearLayout list = Ui.vbox(a);
                for (int i = 0; i < Story.FEEL.length; i++) {
                    final int v = i;
                    add(list, a, choice(a, Story.FEEL[i], null, Story.feel(a) == i, new Runnable() {
                        @Override public void run() { Story.setFeel(a, v); next.run(); }
                    }));
                }
                p.parts.add(list);
                skip(p, a);
                break;
            }
            case Story.Q_FREE: {
                title(p, a, "Two free hours a day. What would you *do?*", "Pick up to " + Story.MAX_FREE + ".");
                final List<Integer> picked = Story.free(a);
                final TextView hint = muted(a, "Up to " + Story.MAX_FREE + ". You can change it later.");
                FlowLayout chips = new FlowLayout(a, Ui.dp(a, 10));
                for (int i = 0; i < Story.FREE.length; i++) {
                    final int v = i;
                    final TextView chip = choice(a, Story.FREE[i], null, picked.contains(i), null);
                    chip.setMinHeight(Ui.dp(a, 52));
                    chip.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View view) {
                            if (picked.contains(v)) picked.remove(Integer.valueOf(v));
                            else if (picked.size() < Story.MAX_FREE) picked.add(v);
                            else { hint.setText("That's " + Story.MAX_FREE + ". Tap one to swap it out."); return; }
                            styleChoice(a, chip, picked.contains(v));
                            Story.setFree(a, picked);
                        }
                    });
                    chips.addView(chip, new LinearLayout.LayoutParams(-2, -2));
                }
                p.parts.add(chips);
                p.foot = hint;
                p.primary = Ui.primaryButton(a, "Next");
                break;
            }
            case Story.R_DAYS: {
                float h = ScrollCount.guessHours(a);
                eyebrow(p, a, "Reality check 1 of 3");
                if (h <= 0) {
                    title(p, a, "Let's find out where it *goes*", "You skipped the hours. Once it's set up, the app shows you the real numbers.");
                } else {
                    int days = Story.daysPerYear(h);
                    title(p, a, "Every year, your phone *takes*", null);
                    p.parts.add(counter(a, days, " days"));
                    p.parts.add(line(a, "Full days, gone. That's 1 in every " + Story.wakingShare(h) + " waking hours, every single day."));
                    p.parts.add(source(a, "From your guess: " + Story.hours(h) + " a day."));
                }
                p.foot = muted(a, "No stock numbers. Only yours.");
                p.primary = Ui.primaryButton(a, "Keep going");
                break;
            }
            case Story.R_YEARS: {
                float h = ScrollCount.guessHours(a);
                eyebrow(p, a, "Reality check 2 of 3");
                if (h <= 0) {
                    title(p, a, "Small days add up to *years*", "A few hours a day doesn't feel like much. Over a lifetime it's years.");
                } else {
                    int from = Story.fromAge(Story.age(a));
                    float y = Story.yearsTo75(h, Story.age(a));
                    title(p, a, "Between now and 75, that's", null);
                    p.parts.add(figureView(a, Story.years(y) + (y == 1f ? " year" : " years")));
                    p.parts.add(line(a, "of your life looking at a screen, if nothing changes. Not sleeping. Not living. Scrolling."));
                    p.parts.add(source(a, "From " + Story.hours(h) + " a day, age " + from + " to 75" + (Story.age(a) < 0 ? " (you skipped your age)." : ".")));
                }
                p.foot = muted(a, "It isn't too late to change the ending.");
                p.primary = Ui.primaryButton(a, "Keep going");
                break;
            }
            case Story.R_REELS: {
                int r = ScrollCount.guessReels(a);
                eyebrow(p, a, "Reality check 3 of 3");
                if (r < 10) {
                    String top = Story.appName(Story.topApp(a));
                    title(p, a, "Hardly any reels? *We'll see.*", "Most people guess low. Once the counter is on, " + (top != null ? top : "each app") + " gets counted for real, so you'll know.");
                } else {
                    title(p, a, "And you'll scroll past", null);
                    p.parts.add(counter(a, Story.reelsPerYear(r), " reels"));
                    p.parts.add(line(a, "this year. Each one was made to keep you watching. The apps earn from your attention. You earn nothing."));
                    p.parts.add(source(a, "From your guess: " + Story.num(r) + " a day."));
                }
                p.foot = muted(a, "Now, about the good part.");
                p.primary = Ui.primaryButton(a, "Show me");
                break;
            }
            case Story.MIRROR: {
                title(p, a, "Here's what *you told me*", null);
                List<String> lines = new ArrayList<>();
                float h = ScrollCount.guessHours(a);
                if (h > 0) lines.add("You're on your phone about " + Story.hours(h) + " a day.");
                String top = Story.appName(Story.topApp(a));
                if (top != null) lines.add(top + " takes the most of it.");
                if (Story.morning(a) >= 0) lines.add(Story.MORNING_BACK[Story.morning(a)]);
                if (Story.feel(a) >= 0) lines.add("After a long scroll, you feel " + Story.FEEL_BACK[Story.feel(a)] + ".");
                String free = Story.freeText(a);
                if (!free.isEmpty()) lines.add("And you'd rather " + free + ".");
                if (lines.isEmpty()) lines.add("You skipped the questions, and that's fine. The app will find the answers for you.");
                LinearLayout g = Ui.group(a);
                g.setPadding(Ui.dp(a, 18), Ui.dp(a, 4), Ui.dp(a, 18), Ui.dp(a, 4));
                for (int i = 0; i < lines.size(); i++) {
                    if (i > 0) g.addView(Ui.divider(a, Ui.LINE_SOFT));
                    TextView t = Ui.text(a, lines.get(i), 16, Ui.INK, Ui.REGULAR);
                    t.setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 14));
                    g.addView(t);
                }
                p.parts.add(g);
                p.parts.add(line(a, free.isEmpty() ? "Let's win some of that time back." : "Let's make room for that."));
                p.foot = muted(a, "Next, pick a goal.");
                p.primary = Ui.primaryButton(a, "Let's do it");
                break;
            }
            case Story.PLAN: {
                final float h = ScrollCount.guessHours(a) > 0 ? ScrollCount.guessHours(a) : 3f;
                title(p, a, "Pick your *goal*", "How much of your phone time do you want back?");
                final int[] goal = {Story.goal(a)};
                final TextView big = Ui.figure(a, Story.duration(Story.backMinutes(h, goal[0])), 48, Ui.INK);
                final TextView sub = Ui.text(a, planLine(h, goal[0]), 15, Ui.SUB, Ui.REGULAR);
                LinearLayout row = Ui.hbox(a);
                final TextView[] opts = new TextView[Story.GOALS.length];
                for (int i = 0; i < Story.GOALS.length; i++) {
                    final int g = Story.GOALS[i];
                    opts[i] = choice(a, "Cut " + g + "%", null, goal[0] == g, null);
                    opts[i].setGravity(Gravity.CENTER);
                    opts[i].setPadding(0, 0, 0, 0);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
                    if (i > 0) lp.leftMargin = Ui.dp(a, 10);
                    row.addView(opts[i], lp);
                }
                for (int i = 0; i < opts.length; i++) {
                    final int g = Story.GOALS[i];
                    opts[i].setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            goal[0] = g;
                            for (int k = 0; k < opts.length; k++) styleChoice(a, opts[k], Story.GOALS[k] == g);
                            big.setText(Story.duration(Story.backMinutes(h, g)));
                            sub.setText(planLine(h, g));
                        }
                    });
                }
                p.parts.add(row);
                LinearLayout card = Ui.vbox(a);
                card.setBackground(Ui.round(Ui.SURFACE, Ui.dp(a, 24)));
                card.setPadding(Ui.dp(a, 20), Ui.dp(a, 18), Ui.dp(a, 20), Ui.dp(a, 18));
                card.addView(Ui.label(a, "You win back", Ui.MUTED));
                card.addView(big);
                sub.setPadding(0, Ui.dp(a, 2), 0, 0);
                card.addView(sub);
                p.parts.add(card);
                p.foot = muted(a, "Start small if you like. You can change it any time.");
                p.primary = Ui.primaryButton(a, "Set my goal");
                p.onPrimary = new Runnable() {
                    @Override public void run() { Story.setGoal(a, goal[0]); next.run(); }
                };
                break;
            }
            default: { // PLEDGE
                float h = ScrollCount.guessHours(a) > 0 ? ScrollCount.guessHours(a) : 3f;
                String back = Story.duration(Story.backMinutes(h, Story.goal(a)));
                String free = Story.freeText(a);
                title(p, a, "Make it *official*", null);
                TextView vow = Ui.text(a, "“I'll find out where my time goes, and win back " + back + " a day"
                        + (free.isEmpty() ? "." : " to " + free + ".") + "”", 22, Ui.INK, Ui.SERIF);
                vow.setLineSpacing(0, 1.1f);
                p.parts.add(vow);
                p.parts.add(hold(a, next));
                p.foot = muted(a, "Hold the button for 3 seconds.");
                TextView skip = Ui.linkButton(a, "Skip", Ui.SUB);
                skip.setGravity(Gravity.CENTER);
                p.primary = skip;
                break;
            }
        }
        if (p.foot == null) p.foot = muted(a, "Stays on this phone.");
        return p;
    }

    // ---------------- Pieces ----------------

    private static void title(Page p, Activity a, String title, String lead) {
        p.parts.add(Ui.title(a, title, 40, Ui.INK));
        if (lead != null) {
            TextView t = Ui.text(a, lead, 16, Ui.SUB, Ui.REGULAR);
            t.setLineSpacing(0, 1.15f);
            p.parts.add(t);
        }
    }

    private static void eyebrow(Page p, Activity a, String s) { p.parts.add(Ui.label(a, s, Ui.ACCENT)); }

    private static void skip(Page p, Activity a) {
        p.foot = muted(a, "Stays on this phone.");
        TextView s = Ui.linkButton(a, "Skip", Ui.SUB);
        s.setGravity(Gravity.CENTER);
        p.primary = s;
    }

    private static TextView skipLink(Activity a, final Runnable next) {
        TextView s = Ui.linkButton(a, "Skip", Ui.SUB);
        s.setGravity(Gravity.CENTER);
        s.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { next.run(); }
        });
        return s;
    }

    private static TextView muted(Activity a, String s) { return Ui.text(a, s, 13, Ui.MUTED, Ui.REGULAR); }

    private static TextView line(Activity a, String s) {
        TextView t = Ui.text(a, s, 18, Ui.INK, Ui.REGULAR);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private static TextView source(Activity a, String s) { return Ui.text(a, s, 13, Ui.MUTED, Ui.REGULAR); }

    private static TextView figureView(Activity a, String s) {
        TextView t = Ui.figure(a, s, Ui.screenWidthDp(a) < 360 ? 64 : 80, Ui.ACCENT);
        return t;
    }

    /** A big number that counts up from 0 to its value, with a word after it. */
    private static TextView counter(Activity a, final long to, final String unit) {
        final TextView t = figureView(a, Story.num(to) + unit);
        if (Ui.motion() && to > 0) {
            t.setText("0" + unit);
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(1600);
            va.setStartDelay(350);
            va.setInterpolator(new DecelerateInterpolator(2f));
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override public void onAnimationUpdate(ValueAnimator v) {
                    float f = (Float) v.getAnimatedValue();
                    t.setText(Story.num(f >= 1f ? to : (long) (to * f)) + unit);
                }
            });
            va.start();
        }
        return t;
    }

    private static void add(LinearLayout list, Activity a, View v) {
        if (list.getChildCount() > 0) list.addView(Ui.space(a, 10));
        list.addView(v, Ui.lp(-1, -2));
    }

    /** One answer: a full-width row, with an app icon in front when given. Tapping it runs pick. */
    static TextView choice(Activity a, String label, Drawable icon, boolean selected, final Runnable pick) {
        TextView t = Ui.text(a, label, 17, Ui.INK, Ui.MEDIUM);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(Ui.dp(a, 60));
        t.setPadding(Ui.dp(a, 20), 0, Ui.dp(a, 20), 0);
        if (icon != null) {
            int s = Ui.dp(a, 30);
            icon.setBounds(0, 0, s, s);
            t.setCompoundDrawables(icon, null, null, null);
            t.setCompoundDrawablePadding(Ui.dp(a, 14));
            t.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 20), 0);
        }
        styleChoice(a, t, selected);
        t.setClickable(true);
        t.setFocusable(true);
        Ui.pressable(t);
        if (pick != null) {
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { pick.run(); }
            });
        }
        return t;
    }

    static void styleChoice(Activity a, TextView t, boolean on) {
        t.setBackground(Ui.ripple(Ui.roundStroke(on ? Ui.ACCENT_SOFT : Ui.SURFACE, Ui.dp(a, 20), Ui.dp(a, on ? 2 : 1), on ? Ui.ACCENT : Ui.LINE), Ui.dp(a, 20)));
        t.setSelected(on);
        if (on && t.isAttachedToWindow()) Ui.pop(t, 0);
    }

    private interface Slide { void to(int step); }

    private static SeekBar slider(Activity a, int max, int at, final Slide s) {
        SeekBar bar = new SeekBar(a);
        bar.setMax(max);
        bar.setProgress(Math.max(0, Math.min(max, at)));
        android.content.res.ColorStateList accent = android.content.res.ColorStateList.valueOf(Ui.ACCENT);
        bar.setProgressTintList(accent);
        bar.setThumbTintList(accent);
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Ui.MID));
        bar.setMinimumHeight(Ui.dp(a, 48));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int step, boolean fromUser) { s.to(step); }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        });
        return bar;
    }

    private static View dial(Activity a, TextView big, TextView sub, SeekBar bar) {
        LinearLayout card = Ui.vbox(a);
        card.setBackground(Ui.round(Ui.SURFACE, Ui.dp(a, 24)));
        card.setPadding(Ui.dp(a, 20), Ui.dp(a, 20), Ui.dp(a, 20), Ui.dp(a, 12));
        card.addView(big);
        sub.setPadding(0, Ui.dp(a, 2), 0, Ui.dp(a, 10));
        card.addView(sub);
        card.addView(bar, Ui.lp(-1, -2));
        return card;
    }

    private static String hoursLine(float h) {
        return "That's " + Story.daysPerYear(h) + " full days a year.";
    }

    private static String reelsText(int r) { return r >= 600 ? "600+" : Story.num(r); }

    private static String reelsLine(int r) {
        return r == 0 ? "None at all? The counter will check." : "That's " + Story.num(Story.reelsPerYear(r)) + " a year.";
    }

    private static String planLine(float h, int goal) {
        int minutes = Story.backMinutes(h, goal);
        int days = Math.round(minutes * 365f / (60 * 24));
        return "a day. About " + days + " full days a year, back to you.";
    }

    /** A wide button that fills while held; after 3 seconds it counts as the pledge. */
    private static View hold(final Activity a, final Runnable next) {
        final FrameLayout box = new FrameLayout(a);
        final int r = Ui.dp(a, 999);
        box.setBackground(Ui.round(Ui.SURFACE_2, r));
        box.setMinimumHeight(Ui.dp(a, 64));
        final View fill = new View(a);
        fill.setBackground(Ui.gradient(Ui.ACCENT, Ui.ACCENT_2, r));
        fill.setPivotX(0);
        fill.setScaleX(0f);
        // Fixed height: a match_parent child would let the box swallow the rest of the page.
        box.addView(fill, new FrameLayout.LayoutParams(-1, Ui.dp(a, 64)));
        final TextView label = Ui.text(a, "Hold to commit", 17, Ui.INK, Ui.MEDIUM);
        label.setGravity(Gravity.CENTER);
        box.addView(label, new FrameLayout.LayoutParams(-1, Ui.dp(a, 64)));
        box.setContentDescription("Hold for 3 seconds to commit");
        final Handler h = new Handler(Looper.getMainLooper());
        final boolean[] done = {false};
        final Runnable complete = new Runnable() {
            @Override public void run() {
                if (done[0]) return;
                done[0] = true;
                fill.animate().cancel();
                fill.setScaleX(1f);
                label.setText("Committed");
                label.setTextColor(Ui.ON_INK);
                box.setContentDescription("Committed");
                box.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                Story.setPledged(a, true);
                Ui.pop(label, 0);
                h.postDelayed(next, 700);
            }
        };
        box.setClickable(true);
        box.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (done[0]) return true;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        // With animations off the label still says to keep holding.
                        if (Ui.motion()) fill.animate().scaleX(1f).setDuration(3000).setInterpolator(null).start();
                        h.postDelayed(complete, 3000);
                        label.setText("Keep holding…");
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        h.removeCallbacks(complete);
                        if (Ui.motion()) fill.animate().scaleX(0f).setDuration(250).start();
                        else fill.setScaleX(0f);
                        label.setText("Hold to commit");
                        return true;
                    default:
                        return true;
                }
            }
        });
        // With a screen reader a hold can't be done, so a double tap counts.
        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AccessibilityManager am = (AccessibilityManager) a.getSystemService(Activity.ACCESSIBILITY_SERVICE);
                if (am != null && am.isTouchExplorationEnabled()) complete.run();
            }
        });
        return box;
    }
}
