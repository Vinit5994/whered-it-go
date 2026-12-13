package com.selfcheck.pulse;

import android.app.Activity;
import android.app.Application;
import android.view.View;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.SQLiteMode;

/** Draws the animations frame by frame (build/motion/*.png) so they can be turned into short clips. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w393dp-h852dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SQLiteMode(SQLiteMode.Mode.LEGACY)
public class Motion {
    private Application app;

    @Before public void setUp() {
        Db.resetForTests();
        app = RuntimeEnvironment.getApplication();
        Shots.dir = "build/motion";
    }

    @SuppressWarnings("unchecked")
    static <T> T find(Activity a, Class<T> cls) {
        for (View v : Shots.all(a.getWindow().getDecorView())) if (cls.isInstance(v) && v.isShown()) return (T) v;
        return null;
    }

    static float ease(float t) { t = Math.max(0f, Math.min(1f, t)); return 1f - (1f - t) * (1f - t) * (1f - t); }
    static float clamp(float t) { return Math.max(0f, Math.min(1f, t)); }
    static String n(int i) { return i < 10 ? "0" + i : "" + i; }

    static TextView serifTitle(Activity a, float minPx) {
        for (View v : Shots.all(a.getWindow().getDecorView())) {
            if (v instanceof TextView && v.isShown() && ((TextView) v).getTypeface() == Ui.SERIF && ((TextView) v).getTextSize() >= minPx) return (TextView) v;
        }
        return null;
    }

    static int words(TextView t) { return t.getText().toString().trim().split("\\s+").length; }

    @Test public void welcome() throws Exception {
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        LogoView logo = find(a, LogoView.class);
        GlowView glow = find(a, GlowView.class);
        TextView title = serifTitle(a, Ui.dp(a, 48));
        StackBar bar = find(a, StackBar.class);
        int w = words(title);
        int frames = 34;
        for (int i = 0; i <= frames; i++) {
            float t = i / (float) frames;
            logo.setDrawn(clamp(t / 0.55f));
            Ui.setReveal(title, clamp((t - 0.12f) / 0.6f) * (1f + 0.14f * w));
            bar.setGrow(clamp((t - 0.55f) / 0.4f));
            glow.setPhase(t * 1.2f);
            Shots.save(a, "welcome-" + n(i));
        }
    }

    @Test public void timeAndTabs() throws Exception {
        seed();
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        RingView ring = find(a, RingView.class);
        RollText roll = find(a, RollText.class);
        String now = roll.getText().toString();
        int frame = 0;
        for (int i = 0; i <= 16; i++) {
            ring.setMotion(ease(i / 16f), -1f);
            Shots.save(a, "time-" + n(frame++));
        }
        String[] seq = {now, "05:00", "04:59", "04:58"};
        roll.setRoll(now, "05:00", 1f);
        for (int s = 1; s < seq.length - 1; s++) {
            for (int i = 0; i <= 9; i++) {
                roll.setRoll(seq[s], seq[s + 1], ease(i / 9f));
                ring.setMotion(1f, (s - 1) * 0.5f + i / 18f);
                Shots.save(a, "time-" + n(frame++));
            }
        }
        // The tab pill glides from Time to Scroll.
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("navInd");
        f.setAccessible(true);
        View ind = (View) f.get(a);
        float x0 = ind.getTranslationX();
        Shots.tab(a, "Scroll");
        float x1 = ind.getTranslationX();
        for (int i = 0; i <= 10; i++) {
            float t = i / 10f;
            float o = (float) (1 - Math.cos(t * Math.PI) * Math.exp(-3 * t)) ; // glide with a small settle
            ind.setTranslationX(x0 + (x1 - x0) * Math.min(1.04f, o));
            ind.setPivotX(ind.getWidth() / 2f);
            ind.setScaleX(1f + 0.18f * (1f - t));
            Shots.save(a, "time-" + n(frame++));
        }
    }

    @Test public void scrollCount() throws Exception {
        Prefs p = new Prefs(app);
        p.setSetupDone(true);
        p.setTimeOn(false);
        android.provider.Settings.Secure.putString(app.getContentResolver(), android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                new android.content.ComponentName(app, ScrollWatch.class).flattenToString());
        long now = System.currentTimeMillis();
        ScrollCount.add(app, ScrollCount.REEL, 37, now);
        ScrollCount.add(app, ScrollCount.POST, 16, now);
        ScrollCount.add(app, ScrollCount.STORY, 7, now);
        ScrollCount.add(app, ScrollCount.SHORT, 12, now);
        ScrollCount.add(app, ScrollCount.SPOTLIGHT, 5, now);
        ScrollCount.add(app, ScrollCount.PIN, 6, now);
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        StackBar bar = find(a, StackBar.class);
        TextView big = serifTitle(a, Ui.dp(a, 100));
        int total = Integer.parseInt(big.getText().toString());
        for (int i = 0; i <= 22; i++) {
            float t = i / 22f;
            float c = 1f - (float) Math.pow(1f - clamp(t / 0.8f), 2.2);
            big.setText(String.valueOf(Math.round(total * c)));
            bar.setGrow(clamp((t - 0.1f) / 0.85f));
            Shots.save(a, "scroll-" + n(i));
        }
    }

    @Test public void ready() throws Exception {
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        Shots.click(a, "Get started");
        for (int i = 0; i < 6; i++) Shots.click(a, "Skip");
        Shots.click(a, "Next");
        Shots.click(a, "Keep going");
        Shots.click(a, "Keep going");
        Shots.click(a, "Show me");
        Shots.click(a, "Let's do it");
        Shots.click(a, "Set my goal");
        Shots.click(a, "Skip");
        Shots.click(a, "Continue");
        Shots.click(a, "Next");
        Shots.click(a, "Next");
        Shots.click(a, "Next");
        Shots.click(a, "Agree and continue");
        Shots.click(a, "Do it later");
        LogoView logo = find(a, LogoView.class);
        Burst burst = find(a, Burst.class);
        TextView title = serifTitle(a, Ui.dp(a, 48));
        int w = words(title);
        int frames = 30;
        for (int i = 0; i <= frames; i++) {
            float t = i / (float) frames;
            logo.setDrawn(clamp(t / 0.5f));
            burst.setTime(clamp((t - 0.42f) / 0.58f));
            Ui.setReveal(title, clamp((t - 0.25f) / 0.5f) * (1f + 0.14f * w));
            Shots.save(a, "ready-" + n(i));
        }
    }

    private void seed() {
        Prefs p = new Prefs(app);
        p.setSetupDone(true);
        p.setEnabled(true);
        Db db = Db.get(app);
        long now = System.currentTimeMillis();
        String[] notes = {"Planned the sprint", "Code review for the API", "Lunch", "Wrote the release notes"};
        for (int i = 0; i < notes.length; i++) {
            long s = now - (5 - i) * 15 * 60000L;
            long id = db.insertPending(s, s - 15 * 60000L);
            db.answer(id, 4, notes[i]);
        }
        Alarms.reschedule(app);
    }
}
