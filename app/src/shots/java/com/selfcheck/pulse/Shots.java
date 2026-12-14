package com.selfcheck.pulse;

import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.SQLiteMode;

/** Draws each screen to a PNG so the layout can be looked at (not part of the normal test run). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w393dp-h852dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SQLiteMode(SQLiteMode.Mode.LEGACY)
public class Shots {
    static String dir = System.getProperty("shots.dir", "build/shots");
    private Application app;

    @Before public void setUp() {
        Db.resetForTests();
        app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("pro", 0).edit().clear().commit();
        Pro.testStore = null;
    }

    static void save(Activity a, String name) throws Exception {
        shadowOf(Looper.getMainLooper()).idle();
        View root = a.getWindow().getDecorView();
        int w = root.getResources().getDisplayMetrics().widthPixels;
        int h = root.getResources().getDisplayMetrics().heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        new java.io.File(dir).mkdirs();
        FileOutputStream out = new FileOutputStream(dir + "/" + name + ".png");
        b.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
    }

    /** Draws a view (a dialog's window, or a whole scrolling page) at its full height. */
    static void saveView(View v, int w, String name) throws Exception {
        shadowOf(Looper.getMainLooper()).idle();
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int h = Math.max(1, v.getMeasuredHeight());
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFFF6F3EE);
        v.draw(new Canvas(b));
        new java.io.File(dir).mkdirs();
        FileOutputStream out = new FileOutputStream(dir + "/" + name + ".png");
        b.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
    }

    /** The scrolling page's content, full length. */
    static void saveScroll(Activity a, String name) throws Exception {
        for (View v : all(a.getWindow().getDecorView())) {
            if (v instanceof android.widget.ScrollView && v.isShown()) {
                View child = ((android.widget.ScrollView) v).getChildAt(0);
                saveView(child, v.getWidth(), name);
                return;
            }
        }
    }

    static List<View> all(View v) {
        List<View> out = new ArrayList<>();
        out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) out.addAll(all(((ViewGroup) v).getChildAt(i)));
        return out;
    }

    static View find(Activity a, Class<?> cls) {
        for (View v : all(a.getWindow().getDecorView())) if (cls.isInstance(v) && v.isShown()) return v;
        return null;
    }

    static void click(Activity a, String s) {
        for (View v : all(a.getWindow().getDecorView())) {
            if (v instanceof TextView && ((TextView) v).getText().toString().equals(s) && v.isShown()) { v.performClick(); break; }
        }
        shadowOf(Looper.getMainLooper()).idle();
    }

    static void tab(Activity a, String s) {
        for (View v : all(a.getWindow().getDecorView())) {
            if (v.isClickable() && s.contentEquals(String.valueOf(v.getContentDescription()))) { v.performClick(); break; }
        }
        shadowOf(Looper.getMainLooper()).idle();
    }

    @Test public void onboarding() throws Exception {
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        save(a, "01-welcome");
        saveScroll(a, "01b-welcome-full");
        click(a, "Get started");
        save(a, "02a-q-age");
        click(a, "25 to 34");
        save(a, "02b-q-hours");
        click(a, "Next");
        save(a, "02c-q-top-app");
        click(a, "Instagram");
        ((android.widget.SeekBar) find(a, android.widget.SeekBar.class)).setProgress(15);
        save(a, "02d-q-reels");
        click(a, "Next");
        save(a, "02e-q-morning");
        click(a, "I check it in bed");
        save(a, "02f-q-feel");
        click(a, "Guilty");
        click(a, "Read");
        click(a, "Work out");
        save(a, "02g-q-free");
        click(a, "Next");
        save(a, "02h-r-days");
        click(a, "Keep going");
        save(a, "02i-r-years");
        click(a, "Keep going");
        save(a, "02j-r-reels");
        click(a, "Show me");
        save(a, "02k-mirror");
        click(a, "Let's do it");
        save(a, "02l-plan");
        click(a, "Set my goal");
        save(a, "02m-pledge");
        Story.setPledged(a, true);
        click(a, "Skip");
        save(a, "02-choose");
        click(a, "Continue");
        save(a, "03-time-when");
        click(a, "Next");
        save(a, "04-time-access");
        click(a, "Next");
        save(a, "05-scroll-apps");
        click(a, "Next");
        save(a, "05b-scroll-consent");
        saveScroll(a, "05c-scroll-consent-full");
        click(a, "Agree and continue");
        save(a, "06-scroll-access");
        click(a, "Do it later");
        save(a, "07-ready");
        click(a, "Start");
        save(a, "08-time-first");
    }

    @Test public void scrollOnlySetup() throws Exception {
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        click(a, "Get started");
        for (int i = 0; i < 6; i++) click(a, "Skip");
        click(a, "Next");
        save(a, "09a-story-skipped");
        click(a, "Keep going");
        click(a, "Keep going");
        click(a, "Show me");
        save(a, "09b-mirror-skipped");
        click(a, "Let's do it");
        click(a, "Set my goal");
        click(a, "Skip");
        tab(a, "Time, picked");
        save(a, "09-choose-scroll-only");
    }

    @Test public void checkInAndPause() throws Exception {
        seed();
        Db.Entry e = Db.get(app).latestPending();
        Activity ci = Robolectric.buildActivity(CheckInActivity.class, CheckInActivity.intent(app, e.id)).setup().get();
        save(ci, "30-checkin");
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        click(a, "Pause");
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        saveView(d.getWindow().getDecorView(), a.getWindow().getDecorView().getWidth(), "31-pause-sheet");
        d.dismiss();
    }

    private void seed() {
        Prefs p = new Prefs(app);
        p.setSetupDone(true);
        p.setEnabled(true);
        Db db = Db.get(app);
        long now = System.currentTimeMillis();
        String[] notes = {"Planned the sprint", "Code review for the API", "Lunch", "Scrolled reels", "Wrote the release notes"};
        int[] r = {4, 5, 3, 1, 4};
        for (int i = 0; i < notes.length; i++) {
            long s = now - (6 - i) * 15 * 60000L;
            long id = db.insertPending(s, s - 15 * 60000L);
            db.answer(id, r[i], notes[i]);
        }
        long m = now - 15 * 60000L;
        long id = db.insertPending(m, m - 15 * 60000L);
        db.setStatus(id, Db.MISSED);
        db.insertPending(now, now - 15 * 60000L);
        Alarms.reschedule(app);
    }

    private void seedScroll() {
        android.provider.Settings.Secure.putString(app.getContentResolver(), android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                new android.content.ComponentName(app, ScrollWatch.class).flattenToString());
        long now = System.currentTimeMillis();
        int[][] days = { // reels, posts, stories, shorts, spotlight, pins, for 6 days ago .. today
                {30, 12, 6, 10, 8, 4}, {48, 20, 9, 15, 0, 7}, {22, 9, 4, 6, 12, 0}, {55, 25, 12, 20, 9, 10},
                {35, 14, 5, 12, 4, 6}, {41, 18, 8, 9, 6, 3}, {37, 16, 7, 12, 5, 6}};
        int[] kinds = {ScrollCount.REEL, ScrollCount.POST, ScrollCount.STORY, ScrollCount.SHORT, ScrollCount.SPOTLIGHT, ScrollCount.PIN};
        for (int d = 0; d < days.length; d++) {
            long t = now - (6 - d) * 86_400_000L;
            for (int k = 0; k < kinds.length; k++) if (days[d][k] > 0) ScrollCount.add(app, kinds[k], days[d][k], t);
        }
    }

    @Test public void timeTab() throws Exception {
        seed();
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        save(a, "10-time-today");
        saveScroll(a, "10b-time-today-full");
        click(a, "History");
        save(a, "11-time-history");
        new Prefs(app).setPausedUntil(System.currentTimeMillis() + 3600000L);
        Alarms.reschedule(app);
        click(a, "Today");
        save(a, "13-time-paused");
    }

    @Test public void timeOff() throws Exception {
        Prefs p = new Prefs(app);
        p.setSetupDone(true);
        p.setTimeOn(false);
        seedScroll();
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        save(a, "14-scroll-first-when-time-off");
        tab(a, "Time");
        save(a, "15-time-off");
        tab(a, "Settings");
        saveScroll(a, "16-settings-time-off");
    }

    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") public void smallPhone() throws Exception {
        seed();
        seedScroll();
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        save(a, "20-small-time");
        tab(a, "Scroll");
        save(a, "21-small-scroll");
    }

    @Test public void scrollTab() throws Exception {
        seed();
        app.getSharedPreferences("scroll_counts", 0).edit().clear().commit();
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        tab(a, "Scroll");
        save(a, "40-scroll-off");
        ScrollUi.howTo(a);
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        saveView(d.getWindow().getDecorView(), a.getResources().getDisplayMetrics().widthPixels, "41-turn-on-sheet");
        d.dismiss();

        seedScroll();
        a = Robolectric.buildActivity(MainActivity.class).setup().get();
        tab(a, "Scroll");
        save(a, "42-scroll-on-free");
        saveScroll(a, "42b-scroll-on-free-full");
        tab(a, "Settings");
        saveScroll(a, "43-settings-free-full");
        Pro.setActive(app, true);
        a = Robolectric.buildActivity(MainActivity.class).setup().get();
        tab(a, "Scroll");
        save(a, "42c-scroll-on-pro");
        tab(a, "Settings");
        saveScroll(a, "43b-settings-pro-full");
        ScrollCount.setLastIds(app, ScrollCount.INSTAGRAM, "counted as reels: clips_viewer_view_pager, root");
        ScrollUi.whatItSees(a);
        d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        saveView(d.getWindow().getDecorView(), a.getResources().getDisplayMetrics().widthPixels, "44-what-it-sees");
        d.dismiss();

        // The card shown at the top of an app when it opens, drawn on a grey stand-in for the app behind it
        android.widget.FrameLayout bg = new android.widget.FrameLayout(a);
        bg.setBackgroundColor(0xFF2B2B2B);
        bg.setPadding(0, Ui.dp(a, 44), 0, Ui.dp(a, 24));
        bg.addView(ScrollWatch.card(a, System.currentTimeMillis()));
        saveView(bg, a.getResources().getDisplayMetrics().widthPixels, "45-popup-card");
    }

    @Test public void hardLock() throws Exception {
        seed();
        seedScroll();
        Pro.setActive(app, true);
        long now = System.currentTimeMillis();
        int w = app.getResources().getDisplayMetrics().widthPixels;
        int total = ScrollCount.total(app, now);
        ScrollCount.setLimit(app, 300);
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        tab(a, "Scroll");
        save(a, "46-scroll-limit-left");
        tab(a, "Settings");
        saveScroll(a, "47-settings-limit-full");
        ScrollUi.limitSheet(a, null);
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        saveView(d.getWindow().getDecorView(), w, "48-limit-sheet");
        d.dismiss();

        ScrollCount.setLimit(app, Math.max(1, total));
        a = Robolectric.buildActivity(MainActivity.class).setup().get();
        tab(a, "Scroll");
        save(a, "46b-scroll-locked");
        ScrollUi.limitSheet(a, null);
        d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        saveView(d.getWindow().getDecorView(), w, "48b-limit-sheet-locked");
        d.dismiss();
        Activity lock = Robolectric.buildActivity(LockActivity.class, LockActivity.intent(app, ScrollCount.INSTAGRAM)).setup().get();
        save(lock, "49-lock-screen");
    }

    @Test public void backup() throws Exception {
        seed();
        Backup.iterations = 1000;
        BackupActivity.inline = true;
        BackupActivity b = Robolectric.buildActivity(BackupActivity.class, BackupActivity.intent(app, BackupActivity.MODE_BACKUP)).setup().get();
        save(b, "55-backup-phrase");
        b.backupDone();
        save(b, "55b-backup-saved");
        String phrase = Backup.phrase(app);
        byte[] file = Backup.make(app, phrase, System.currentTimeMillis());
        BackupActivity r = Robolectric.buildActivity(BackupActivity.class, BackupActivity.intent(app, BackupActivity.MODE_RESTORE)).setup().get();
        save(r, "56-restore-start");
        r.pickedForTest(file);
        r.phraseStep("Word 4, \"tabel\", isn't one of the phrase words. Check the spelling.");
        save(r, "57-restore-words");
        r.unlock(phrase, new android.widget.TextView(r));
        save(r, "58-restore-confirm");
    }

    @Test public void widget() throws Exception {
        long now = System.currentTimeMillis();
        app.getSharedPreferences("scroll_counts", 0).edit().clear().commit();
        ScrollCount.setTracking(app, true);
        ScrollCount.add(app, ScrollCount.REEL, 160, now - 86_400_000L);
        ScrollCount.add(app, ScrollCount.REEL, 118, now);
        ScrollCount.add(app, ScrollCount.POST, 24, now);
        Prefs p = new Prefs(app);
        p.setSetupDone(true);
        p.setTimeOn(true);
        p.setEnabled(true);
        java.util.Calendar at = java.util.Calendar.getInstance();
        at.set(java.util.Calendar.HOUR_OF_DAY, 19);
        at.set(java.util.Calendar.MINUTE, 45);
        p.setNextAt(at.getTimeInMillis());
        long when = at.getTimeInMillis() - 30 * 60_000L;
        android.widget.LinearLayout home = new android.widget.LinearLayout(app);
        home.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = Ui.dp(app, 24);
        home.setPadding(pad, pad, pad, pad);
        home.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF2B2F4A, 0xFF6E5BFF}));
        String[] names = {"Pro, no limit", "Pro, limit 200", "Pro, limit reached", "Free"};
        for (int i = 0; i < 4; i++) {
            Pro.setActive(app, i < 3);
            ScrollCount.setLimit(app, i == 1 ? 200 : i == 2 ? 120 : 0);
            TextView label = new TextView(app);
            label.setText(names[i]);
            label.setTextColor(0xCCFFFFFF);
            label.setPadding(0, i == 0 ? 0 : pad, 0, Ui.dp(app, 8));
            home.addView(label);
            android.widget.FrameLayout cell = new android.widget.FrameLayout(app);
            cell.addView(Widget.views(app, when).apply(app, cell));
            home.addView(cell, new android.widget.LinearLayout.LayoutParams(Ui.dp(app, 300), Ui.dp(app, 140)));
        }
        int w = app.getResources().getDisplayMetrics().widthPixels;
        home.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        home.layout(0, 0, w, home.getMeasuredHeight());
        Bitmap b = Bitmap.createBitmap(w, home.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
        home.draw(new Canvas(b));
        new java.io.File(dir).mkdirs();
        FileOutputStream out = new FileOutputStream(dir + "/59-widget.png");
        b.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
        Pro.setActive(app, false);
        ScrollCount.setLimit(app, 0);
    }

    @Test public void paywall() throws Exception {
        final java.util.List<Store.Plan> plans = java.util.Arrays.asList(
                new Store.Plan(Pro.YEARLY, "₹1,499.00", 1_499_000_000L, "INR", "P1Y", 7, "y", null)
                        .withOffer("₹365.00", 365_000_000L, "P1Y", 1),
                new Store.Plan(Pro.MONTHLY, "₹199.00", 199_000_000L, "INR", "P1M", 0, "m", null)
                        .withOffer("₹30.00", 30_000_000L, "P1M", 3));
        final Store.Listener[] l = new Store.Listener[1];
        Pro.testStore = new Store() {
            @Override public boolean available() { return true; }
            @Override public void start(Listener x) { l[0] = x; x.onPlans(plans); }
            @Override public void buy(Activity a, Plan p) {}
            @Override public void restore() {}
            @Override public void stop() {}
        };
        try {
            ScrollCount.setGuess(app, 150, 3f);
            Activity a = Robolectric.buildActivity(PaywallActivity.class, PaywallActivity.intent(app, PaywallActivity.FROM_STORY)).setup().get();
            save(a, "50-paywall");
            saveScroll(a, "50b-paywall-full");
            Activity m = Robolectric.buildActivity(PaywallActivity.class, PaywallActivity.intent(app, PaywallActivity.FROM_APP + ScrollCount.YOUTUBE)).setup().get();
            View monthly = find(m, "Monthly, launch offer, ₹30.00 a month for your first 3 months, then ₹199.00 a month");
            monthly.performClick();
            save(m, "51-paywall-monthly-from-app");
            l[0].onPro(true);
            save(m, "52-pro-on");
            Activity o = Robolectric.buildActivity(PaywallActivity.class, PaywallActivity.intent(app, PaywallActivity.FROM_SETTINGS)).setup().get();
            save(o, "53-pro-owned");
            Pro.setActive(app, false);
            Pro.testStore = null;
            Activity n = Robolectric.buildActivity(PaywallActivity.class, PaywallActivity.intent(app, PaywallActivity.FROM_HISTORY)).setup().get();
            save(n, "54-paywall-no-billing");
        } finally {
            Pro.testStore = null;
        }
    }

    private static View find(Activity a, String desc) {
        java.util.ArrayDeque<View> q = new java.util.ArrayDeque<>();
        q.add(a.getWindow().getDecorView());
        while (!q.isEmpty()) {
            View v = q.poll();
            if (desc.contentEquals(String.valueOf(v.getContentDescription()))) return v;
            if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) q.add(((android.view.ViewGroup) v).getChildAt(i));
        }
        throw new AssertionError("no " + desc);
    }
}
