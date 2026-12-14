package com.selfcheck.pulse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlarmManager;
import android.app.Application;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;
import org.robolectric.shadows.ShadowAlarmManager;
import org.robolectric.shadows.ShadowSettings;

/** Runs the real screens and receivers on a simulated Android 14 device. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@SQLiteMode(SQLiteMode.Mode.LEGACY)
public class AppFlowTest {
    private Application app;

    @Before public void setUp() {
        Db.resetForTests();
        app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("pro", 0).edit().clear().commit();
        Pro.testStore = null;
    }

    private static List<View> all(View v) {
        List<View> out = new ArrayList<>();
        out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) out.addAll(all(g.getChildAt(i)));
        }
        return out;
    }

    private static TextView text(View root, String startsWith) {
        for (View v : all(root)) {
            if (v instanceof TextView && ((TextView) v).getText().toString().startsWith(startsWith) && v.isShown()) return (TextView) v;
        }
        return null;
    }

    private static View described(View root, String desc) {
        for (View v : all(root)) if (desc.contentEquals(String.valueOf(v.getContentDescription())) && v.isShown()) return v;
        return null;
    }

    private static boolean has(View root, String startsWith) { return text(root, startsWith) != null; }

    private static boolean contains(View root, String part) {
        for (View v : all(root)) {
            if (v instanceof TextView && ((TextView) v).getText().toString().contains(part) && v.isShown()) return true;
        }
        return false;
    }

    private static <T> T find(View root, Class<T> cls) {
        for (View v : all(root)) if (cls.isInstance(v)) return cls.cast(v);
        return null;
    }

    /** Bottom tabs: the tap target is the item that holds the label and its dot. */
    private static void tab(View root, String label) {
        for (View v : all(root)) {
            if (v.isClickable() && label.contentEquals(String.valueOf(v.getContentDescription()))) { v.performClick(); return; }
        }
        throw new AssertionError("no tab " + label);
    }

    /** Lays the window out at the phone's real size and says where a view's top and bottom land. */
    private static int[] place(View root, View v) {
        int w = root.getResources().getDisplayMetrics().widthPixels, h = root.getResources().getDisplayMetrics().heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        int[] xy = new int[2];
        v.getLocationInWindow(xy);
        return new int[]{xy[1], xy[1] + v.getHeight(), h};
    }

    private static void idle() { shadowOf(Looper.getMainLooper()).idle(); }

    private void finishSetup() {
        Prefs p = new Prefs(app);
        p.setSetupDone(true);
        p.setEnabled(true);
    }

    @Test @Config(qualifiers = "w393dp-h852dp-xxhdpi") public void setupFlowThenTodayScreen() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        View root = c.get().getWindow().getDecorView();
        // Welcome shows both parts
        assertTrue(has(root, "See where your day goes"));
        assertTrue(has(root, "Answered two emails"));
        assertTrue(has(root, "scrolled today"));
        text(root, "Get started").performClick();
        idle();
        // Story, about you: one tap each, or a slider and Next
        assertTrue(has(root, "About you"));
        assertTrue(has(root, "First, how old are you?"));
        text(root, "25 to 34").performClick();
        idle();
        assertEquals(1, Story.age(app));
        assertTrue(has(root, "How long are you on your phone each day?"));
        android.widget.SeekBar hours = find(root, android.widget.SeekBar.class);
        hours.setProgress(5);
        assertTrue("slider shows the hours live", has(root, "3 hours"));
        assertTrue(has(root, "That's 46 full days a year."));
        text(root, "Next").performClick();
        idle();
        assertEquals(3f, ScrollCount.guessHours(app), 0.01f);
        assertTrue(has(root, "Which app takes most of your time?"));
        text(root, "Instagram").performClick();
        idle();
        assertEquals(ScrollCount.INSTAGRAM, Story.topApp(app));
        assertTrue(has(root, "How many reels and posts do you scroll a day?"));
        find(root, android.widget.SeekBar.class).setProgress(15);
        assertTrue(has(root, "That's 54,750 a year."));
        text(root, "Next").performClick();
        idle();
        assertEquals(150, ScrollCount.guessReels(app));
        text(root, "I check it in bed").performClick();
        idle();
        text(root, "Guilty").performClick();
        idle();
        assertTrue(has(root, "Two free hours a day. What would you do?"));
        text(root, "Read").performClick();
        text(root, "Work out").performClick();
        text(root, "Sleep more").performClick();
        text(root, "Learn a skill").performClick();
        assertTrue("a fourth pick is refused", has(root, "That's 3."));
        text(root, "Sleep more").performClick();
        assertEquals(java.util.Arrays.asList(0, 1), Story.free(app));
        text(root, "Next").performClick();
        idle();
        // Reality checks, only from the answers above
        assertTrue(has(root, "Reality check 1 of 3"));
        assertTrue("3 h a day is 46 days a year", has(root, "46 days"));
        assertTrue(contains(root, "1 in every 5 waking hours"));
        assertTrue(has(root, "From your guess: 3 hours a day."));
        text(root, "Keep going").performClick();
        idle();
        assertTrue(has(root, "Reality check 2 of 3"));
        assertTrue("3 h a day from 30 to 75", has(root, "5.6 years"));
        text(root, "Keep going").performClick();
        idle();
        assertTrue(has(root, "54,750 reels"));
        text(root, "Show me").performClick();
        idle();
        // Their answers played back
        assertTrue(has(root, "Here's what you told me"));
        assertTrue(has(root, "You're on your phone about 3 hours a day."));
        assertTrue(has(root, "Instagram takes the most of it."));
        assertTrue(has(root, "You reach for your phone before you're out of bed."));
        assertTrue(has(root, "After a long scroll, you feel guilty."));
        assertTrue(has(root, "And you'd rather read and work out."));
        text(root, "Let's do it").performClick();
        idle();
        // Goal: 50% picked at first, a tap changes what you win back
        assertTrue(has(root, "1 hour 30 min"));
        text(root, "Cut 25%").performClick();
        assertTrue(has(root, "45 min"));
        text(root, "Set my goal").performClick();
        idle();
        assertEquals(25, Story.goal(app));
        // Pledge: a tap does nothing, a 3 second hold commits
        assertTrue(contains(root, "win back 45 min a day to read and work out."));
        View hold = described(root, "Hold for 3 seconds to commit");
        hold.performClick();
        idle();
        assertFalse(Story.pledged(app));
        long t = SystemClock.uptimeMillis();
        hold.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, 10, 10, 0));
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1500));
        assertFalse("not yet", Story.pledged(app));
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1600));
        assertTrue(Story.pledged(app));
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1));
        // The Pro offer opens once, right after the pledge
        Intent offer = shadowOf(c.get()).getNextStartedActivity();
        assertNotNull(offer);
        assertEquals(PaywallActivity.class.getName(), offer.getComponent().getClassName());
        assertEquals(PaywallActivity.FROM_STORY, offer.getStringExtra(PaywallActivity.EXTRA_FROM));
        assertTrue(Pro.offerSeen(app));
        // Step 1: pick the parts (both are picked at first; a tap toggles)
        assertTrue(has(root, "What do you want to track?"));
        assertTrue(has(root, "Step 1 of 6"));
        View scrollCard = described(root, "Scroll, picked");
        scrollCard.performClick();
        assertNotNull(described(root, "Scroll, not picked"));
        described(root, "Scroll, not picked").performClick();
        assertNotNull(described(root, "Scroll, picked"));
        text(root, "Continue").performClick();
        idle();
        // Step 2: Time, how often and when
        assertTrue(has(root, "How often, and when?"));
        assertTrue(has(root, "Step 2 of 6"));
        // The step is laid out on screen: title near the top, Next button reachable (a real phone once showed it blank)
        int[] title = place(root, text(root, "How often, and when?"));
        assertTrue("title near the top, was at " + title[0], title[0] < title[2] / 3);
        assertTrue(has(root, "15"));
        assertTrue(has(root, "Every 15 min you'll write what you did"));
        View plus = null;
        for (View v : all(root)) if ("More time".contentEquals(String.valueOf(v.getContentDescription()))) plus = v;
        assertNotNull(plus);
        plus.performClick();
        assertEquals(20, new Prefs(app).interval());
        assertTrue(has(root, "Every 20 min"));
        text(root, "15").performClick();
        assertEquals(15, new Prefs(app).interval());
        assertTrue("default window starts 9 AM", has(root, "9:00"));
        text(root, "Next").performClick();
        idle();
        // Step 3: Time permissions
        assertTrue(has(root, "Let it reach you"));
        assertTrue(has(root, "Notifications"));
        assertTrue(has(root, "No battery limits"));
        assertFalse("no draw-over-apps permission", has(root, "Display over other apps"));
        assertFalse("no exact-alarm permission", has(root, "Alarms and reminders"));
        // Back goes one step back, Next comes forward again
        text(root, "‹  Back").performClick();
        idle();
        assertTrue(has(root, "How often, and when?"));
        text(root, "Next").performClick();
        idle();
        text(root, "Next").performClick();
        idle();
        // Step 4: Scroll, which apps
        assertTrue(has(root, "Which apps should I count?"));
        assertTrue(has(root, "Snapchat"));
        assertTrue(contains(root, "Spotlight videos and stories"));
        // Free counts Instagram Reels; the other apps are Pro
        assertTrue(contains(root, "Reels free"));
        assertTrue(contains(root, "Pro · "));
        described(root, "Pinterest").performClick();
        idle();
        Intent toPro = shadowOf(c.get()).getNextStartedActivity();
        assertNotNull("switching on Pinterest on Free opens Pro", toPro);
        assertEquals(PaywallActivity.FROM_APP + ScrollCount.PINTEREST, toPro.getStringExtra(PaywallActivity.EXTRA_FROM));
        assertFalse(ScrollCount.counted(app, ScrollCount.PINTEREST));
        assertTrue(ScrollCount.counted(app, ScrollCount.INSTAGRAM));
        int[] next = place(root, text(root, "Next"));
        assertTrue("Next on screen: " + next[0] + "-" + next[1] + " of " + next[2], next[1] <= next[2]);
        text(root, "Next").performClick();
        idle();
        // Step 5: what the counter reads and never reads, agreed to before Accessibility
        assertTrue(has(root, "Step 5 of 6"));
        assertTrue(has(root, "Before you turn it on"));
        assertTrue(has(root, "What it never reads"));
        assertTrue(has(root, "Not now"));
        assertFalse(ScrollCount.consented(app));
        text(root, "Agree and continue").performClick();
        idle();
        assertTrue(ScrollCount.consented(app));
        // Step 6: switch the counter on, or leave it for later
        assertTrue(has(root, "Step 6 of 6"));
        assertTrue(has(root, "Turn on the counter"));
        assertTrue(has(root, "The counter is off"));
        assertTrue(has(root, "Open settings"));
        assertFalse(new Prefs(app).setupDone());
        text(root, "Do it later").performClick();
        idle();
        Prefs p = new Prefs(app);
        assertTrue(p.setupDone());
        assertTrue(p.timeOn());
        assertTrue(ScrollCount.tracking(app));
        assertTrue(has(root, "You're set"));
        assertTrue(has(root, "First buzz"));
        assertTrue(has(root, "Turn on the counter from the Scroll tab"));
        text(root, "Start").performClick();
        idle();
        assertTrue(has(root, "Next check-in"));
        assertTrue(has(root, "Log what I just did"));
        assertTrue(has(root, "Pause"));
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        ShadowAlarmManager.ScheduledAlarm alarm = shadowOf(am).peekNextScheduledAlarm();
        assertNotNull("an alarm is set", alarm);
        assertEquals(p.nextAt(), alarm.getTriggerAtMs());
        assertTrue(alarm.getTriggerAtMs() > System.currentTimeMillis());

        // Nav labels sit in the middle of their tab, not against the screen edge
        View timeTab = null;
        for (View v : all(root)) if ("Time".contentEquals(String.valueOf(v.getContentDescription()))) timeTab = v;
        assertNotNull(timeTab);
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, ((ViewGroup) timeTab).getChildAt(0).getLayoutParams().width);

        // History sits inside the Time tab
        text(root, "History").performClick();
        idle();
        assertTrue(has(root, "average this week"));
        assertTrue(has(root, "Pause"));
        // 30 days is part of Pro
        text(root, "Show 30 days").performClick();
        idle();
        Intent locked = shadowOf(c.get()).getNextStartedActivity();
        assertEquals(PaywallActivity.FROM_HISTORY, locked.getStringExtra(PaywallActivity.EXTRA_FROM));
        assertFalse(has(root, "average, last 30 days"));
        Pro.setActive(app, true);
        text(root, "Show 30 days").performClick();
        idle();
        assertTrue(has(root, "average, last 30 days"));
        // Pro also shows every day since the first check-in
        text(root, "Show all time").performClick();
        idle();
        assertTrue(has(root, "All time"));
        assertTrue(contains(root, "average, all "));
        text(root, "Show 7 days").performClick();
        idle();
        assertTrue(has(root, "average this week"));
        // The Scroll tab asks to turn the counter on
        tab(root, "Scroll");
        idle();
        assertTrue(has(root, "Turn on the counter"));
        tab(root, "Settings");
        idle();
        assertTrue(has(root, "Every"));
        assertTrue(has(root, "15 min"));
        assertTrue(has(root, "Vibrate, 2 s"));
        assertTrue(has(root, "Send a test check-in now"));
        assertTrue(has(root, "On, every 15 min"));
        // Pause from Settings, until resumed
        text(root, "Pause").performClick();
        idle();
        android.app.Dialog sheet = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(sheet);
        ((View) text(sheet.getWindow().getDecorView(), "Until I resume").getParent()).performClick();
        idle();
        assertFalse(new Prefs(app).enabled());
        assertTrue(has(root, "Paused until you resume"));
        assertTrue(has(root, "Resume"));
        // Time shows the paused card with a clear way back
        tab(root, "Time");
        idle();
        text(root, "Today").performClick();
        idle();
        assertTrue(has(root, "Reminders are off"));
        text(root, "Resume now").performClick();
        idle();
        assertTrue(new Prefs(app).enabled());
        assertTrue(has(root, "Next check-in"));
    }

    @Test public void pauseForAnHourSkipsRingsThenComesBack() {
        finishSetup();
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        View root = c.get().getWindow().getDecorView();
        text(root, "Pause").performClick();
        idle();
        android.app.Dialog sheet = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        ((View) text(sheet.getWindow().getDecorView(), "For 1 hour").getParent()).performClick();
        idle();
        Prefs p = new Prefs(app);
        assertTrue(p.enabled());
        assertTrue(p.paused());
        long until = p.pausedUntil();
        assertTrue(until > System.currentTimeMillis() + 59 * 60000L);
        assertTrue(has(root, "Back "));
        assertTrue(has(root, "Resume now"));
        // The next alarm is after the pause ends (or none if the day's window is over)
        assertTrue(p.nextAt() < 0 || p.nextAt() >= until);
        // A ring that still arrives during the pause asks nothing
        app.sendBroadcast(new Intent(app, AlarmReceiver.class).setAction(Alarms.ACTION_RING).putExtra(Alarms.EXTRA_SLOT, System.currentTimeMillis()));
        idle();
        assertEquals(null, Db.get(app).latestPending());
        // Resume from the pill
        text(root, "Resume").performClick();
        idle();
        assertFalse(new Prefs(app).paused());
        assertEquals(0, new Prefs(app).pausedUntil());
    }

    @Test public void oneRowPerBlock() {
        finishSetup();
        long slot = System.currentTimeMillis();
        app.sendBroadcast(new Intent(app, AlarmReceiver.class).setAction(Alarms.ACTION_RING).putExtra(Alarms.EXTRA_SLOT, slot));
        idle();
        // The same block rings again (or a test lands on it): still one row, still waiting
        app.sendBroadcast(new Intent(app, AlarmReceiver.class).setAction(Alarms.ACTION_RING).putExtra(Alarms.EXTRA_SLOT, slot));
        idle();
        List<Db.Entry> list = Db.get(app).all();
        assertEquals(1, list.size());
        assertEquals(Db.PENDING, list.get(0).status);

        // Old duplicates from the earlier version are cleaned up when the app opens
        Db db = Db.get(app);
        long b = slot - 3 * 3600000L;
        long a1 = db.insertPending(b + 15 * 60000L, b);
        db.setStatus(a1, Db.MISSED);
        db.insertPending(b + 16 * 60000L, b);
        assertEquals(3, db.all().size());
        ActivityController<MainActivity> m = Robolectric.buildActivity(MainActivity.class).setup();
        assertEquals(2, db.all().size());
        assertNotNull(m.get());
    }

    @Test public void ringCreatesPendingCheckInNotificationAndNextAlarm() {
        finishSetup();
        long slot = System.currentTimeMillis();
        app.sendBroadcast(new Intent(app, AlarmReceiver.class).setAction(Alarms.ACTION_RING).putExtra(Alarms.EXTRA_SLOT, slot));
        idle();
        Db.Entry e = Db.get(app).latestPending();
        assertNotNull(e);
        assertEquals(slot, e.slot);
        assertEquals(15 * 60000L, e.slot - e.blockStart);
        NotificationManager nm = app.getSystemService(NotificationManager.class);
        assertEquals(1, shadowOf(nm).getAllNotifications().size());
        // No full-screen alert: Play limits that permission to calls and alarm clocks
        assertEquals(null, shadowOf(nm).getAllNotifications().get(0).fullScreenIntent);
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        ShadowAlarmManager.ScheduledAlarm next = shadowOf(am).peekNextScheduledAlarm();
        assertNotNull(next);
        assertTrue(next.getTriggerAtMs() > slot);

        // Second ring marks the unanswered one as missed
        app.sendBroadcast(new Intent(app, AlarmReceiver.class).setAction(Alarms.ACTION_RING).putExtra(Alarms.EXTRA_SLOT, slot + 15 * 60000L));
        idle();
        assertEquals(Db.MISSED, Db.get(app).find(e.id).status);
    }

    @Test public void ringShowsTheCheckInAsANotification() {
        finishSetup();
        shadowOf((PowerManager) app.getSystemService(Context.POWER_SERVICE)).turnScreenOn(true);
        app.sendBroadcast(new Intent(app, AlarmReceiver.class).setAction(AlarmReceiver.ACTION_TEST));
        idle();
        Db.Entry e = Db.get(app).latestPending();
        assertNotNull(e);
        NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
        assertFalse("the check-in is in the notification shade", shadowOf(nm).getAllNotifications().isEmpty());
    }

    @Test public void writeWhatYouDidOnCheckInScreen() {
        finishSetup();
        long now = System.currentTimeMillis();
        long id = Db.get(app).insertPending(now, now - 15 * 60000L);
        ActivityController<CheckInActivity> c = Robolectric.buildActivity(CheckInActivity.class, CheckInActivity.intent(app, id)).setup();
        View root = c.get().getWindow().getDecorView();
        assertTrue(has(root, "What did you do in the last 15 minutes?"));
        TextView save = text(root, "Save");
        assertFalse("save disabled before a note", save.isEnabled());

        android.widget.EditText note = find(root, android.widget.EditText.class);
        note.setText("Finished the API tests");
        assertTrue("save works without stars", save.isEnabled());

        StarRatingView stars = find(root, StarRatingView.class);
        assertNotNull(stars);
        assertTrue(stars.getWidth() > 0);
        float x = stars.getWidth() * 0.7f; // 4th star
        float y = stars.getHeight() / 2f;
        long t = SystemClock.uptimeMillis();
        stars.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0));
        stars.dispatchTouchEvent(MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0));
        assertEquals(4, stars.getRating());

        save.performClick();
        idle();
        Db.Entry e = Db.get(app).find(id);
        assertEquals(Db.DONE, e.status);
        assertEquals(4, e.rating);
        assertEquals("Finished the API tests", e.remark);

        // Shows up on Today with the average
        ActivityController<MainActivity> m = Robolectric.buildActivity(MainActivity.class).setup();
        View mr = m.get().getWindow().getDecorView();
        assertTrue(has(mr, "Finished the API tests"));
        assertTrue(has(mr, "4.0"));
        assertTrue(has(mr, "avg rating"));
        assertTrue(has(mr, "1 of "));
    }

    @Test public void quickAnswersAndUnratedSave() {
        finishSetup();
        long now = System.currentTimeMillis();
        Db db = Db.get(app);
        long first = db.insertPending(now - 15 * 60000L, now - 30 * 60000L);
        db.answer(first, 0, "Planned the day");
        long id = db.insertPending(now, now - 15 * 60000L);
        ActivityController<CheckInActivity> c = Robolectric.buildActivity(CheckInActivity.class, CheckInActivity.intent(app, id)).setup();
        View root = c.get().getWindow().getDecorView();
        android.widget.EditText note = find(root, android.widget.EditText.class);
        StarRatingView stars = find(root, StarRatingView.class);

        text(root, "Wasted it").performClick();
        assertEquals("Wasted it", note.getText().toString());
        assertEquals("Wasted it sets one star", 1, stars.getRating());
        text(root, "Same as before").performClick();
        assertEquals("Planned the day", note.getText().toString());

        // Tapping the chosen star again clears the rating
        float x = stars.getWidth() * 0.1f;
        long t = SystemClock.uptimeMillis();
        stars.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, 10, 0));
        stars.dispatchTouchEvent(MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, 10, 0));
        assertEquals(0, stars.getRating());

        text(root, "Save").performClick();
        idle();
        Db.Entry e = db.find(id);
        assertEquals(Db.DONE, e.status);
        assertEquals(0, e.rating);
        assertEquals("Planned the day", e.remark);
        Stats.Day d = Stats.day(db.range(Fmt.startOfDay(now), Fmt.addDays(Fmt.startOfDay(now), 1)));
        assertEquals(2, d.done);
        assertEquals("unrated notes stay out of the average", 0, d.rated);
    }

    @Test public void manualCheckInWithoutPending() {
        finishSetup();
        ActivityController<CheckInActivity> c = Robolectric.buildActivity(CheckInActivity.class, CheckInActivity.intent(app, -1)).setup();
        View root = c.get().getWindow().getDecorView();
        find(root, android.widget.EditText.class).setText("Called the bank");
        text(root, "Save").performClick();
        idle();
        List<Db.Entry> list = Db.get(app).all();
        assertEquals(1, list.size());
        assertEquals("Called the bank", list.get(0).remark);
        assertEquals(Db.DONE, list.get(0).status);
    }

    @Test public void skipOnCheckInScreen() {
        finishSetup();
        long now = System.currentTimeMillis();
        long id = Db.get(app).insertPending(now, now - 15 * 60000L);
        ActivityController<CheckInActivity> c = Robolectric.buildActivity(CheckInActivity.class, CheckInActivity.intent(app, id)).setup();
        text(c.get().getWindow().getDecorView(), "Skip this one").performClick();
        idle();
        assertEquals(Db.SKIPPED, Db.get(app).find(id).status);
    }

    @Test public void skipFromNotificationAndReboot() {
        finishSetup();
        long now = System.currentTimeMillis();
        long id = Db.get(app).insertPending(now, now - 60000);
        app.sendBroadcast(new Intent(app, ActionReceiver.class).setAction(ActionReceiver.ACTION_SKIP).putExtra(ActionReceiver.EXTRA_ID, id));
        idle();
        assertEquals(Db.SKIPPED, Db.get(app).find(id).status);

        app.sendBroadcast(new Intent(Intent.ACTION_BOOT_COMPLETED).setClass(app, BootReceiver.class));
        idle();
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        assertNotNull(shadowOf(am).peekNextScheduledAlarm());
    }

    @Test public void pausedMeansNoAlarm() {
        finishSetup();
        new Prefs(app).setEnabled(false);
        Alarms.reschedule(app);
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        assertEquals(null, shadowOf(am).peekNextScheduledAlarm());
        ActivityController<MainActivity> m = Robolectric.buildActivity(MainActivity.class).setup();
        View root = m.get().getWindow().getDecorView();
        assertTrue(has(root, "Paused"));
        assertTrue(has(root, "Reminders are off"));
        assertTrue(has(root, "Resume now"));
    }

    @Test public void scrollOnlySetupThenAddTimeLater() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        View root = c.get().getWindow().getDecorView();
        text(root, "Get started").performClick();
        idle();
        // The whole story can be skipped; with no answers it says nothing made up
        for (int i = 0; i < 7; i++) {
            if (has(root, "Skip")) text(root, "Skip").performClick(); else text(root, "Next").performClick();
            idle();
        }
        assertEquals(0, ScrollCount.guessReels(app));
        assertEquals(0f, ScrollCount.guessHours(app), 0f);
        assertTrue(has(root, "Let's find out where it goes"));
        text(root, "Keep going").performClick();
        idle();
        assertTrue(has(root, "Small days add up to years"));
        text(root, "Keep going").performClick();
        idle();
        text(root, "Show me").performClick();
        idle();
        assertTrue(has(root, "You skipped the questions"));
        text(root, "Let's do it").performClick();
        idle();
        text(root, "Set my goal").performClick();
        idle();
        text(root, "Skip").performClick();
        idle();
        assertFalse(Story.pledged(app));
        described(root, "Time, picked").performClick();
        assertTrue(has(root, "Step 1 of 4"));
        text(root, "Continue").performClick();
        idle();
        assertTrue(has(root, "Step 2 of 4"));
        assertTrue(has(root, "Which apps should I count?"));
        text(root, "Next").performClick();
        idle();
        // Not now on the disclosure skips the Accessibility step too, and finishes setup
        assertTrue(has(root, "Before you turn it on"));
        text(root, "Not now").performClick();
        idle();
        assertFalse(ScrollCount.consented(app));
        Prefs p = new Prefs(app);
        assertTrue(p.setupDone());
        assertFalse("Time was not picked", p.timeOn());
        assertFalse(has(root, "Try a check-in now"));
        text(root, "Start").performClick();
        idle();
        assertTrue(has(root, "Turn on the counter"));
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        assertEquals("no buzzes without Time", null, shadowOf(am).peekNextScheduledAlarm());
        // Time can be set up later from its own tab
        tab(root, "Time");
        idle();
        assertTrue(has(root, "Check in every 15 minutes"));
        text(root, "Set up Time").performClick();
        idle();
        assertTrue(has(root, "How often, and when?"));
        assertTrue(has(root, "Step 1 of 2"));
        text(root, "Next").performClick();
        idle();
        text(root, "Finish").performClick();
        idle();
        assertTrue(new Prefs(app).timeOn());
        assertTrue(has(root, "You're set"));
        assertNotNull(shadowOf(am).peekNextScheduledAlarm());
        text(root, "Start").performClick();
        idle();
        assertTrue(has(root, "Next check-in"));
    }

    @Test public void accessibilitySettingsOnlyAfterAgreeing() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        assertFalse(ScrollCount.consented(app));
        ScrollUi.openAccessibility(a);
        idle();
        // The disclosure comes first; nothing has been opened yet
        assertEquals(null, shadowOf(a).getNextStartedActivity());
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(d);
        View sheet = d.getWindow().getDecorView();
        assertTrue(has(sheet, "Before you turn it on"));
        assertTrue(has(sheet, "Where it goes"));
        text(sheet, "Not now").performClick();
        idle();
        assertFalse(ScrollCount.consented(app));
        assertEquals(null, shadowOf(a).getNextStartedActivity());
        // Agreeing stores the choice and opens Accessibility settings
        ScrollUi.openAccessibility(a);
        idle();
        View again = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        text(again, "Agree and continue").performClick();
        idle();
        assertTrue(ScrollCount.consented(app));
        Intent opened = shadowOf(a).getNextStartedActivity();
        assertNotNull(opened);
        assertEquals(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS, opened.getAction());
        // Once agreed, it goes straight to settings
        ScrollUi.openAccessibility(a);
        assertEquals(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS, shadowOf(a).getNextStartedActivity().getAction());
    }
}
