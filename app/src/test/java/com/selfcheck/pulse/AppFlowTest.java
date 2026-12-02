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
        Overlay.dismiss();
        app = RuntimeEnvironment.getApplication();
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

    private static boolean has(View root, String startsWith) { return text(root, startsWith) != null; }

    private static <T> T find(View root, Class<T> cls) {
        for (View v : all(root)) if (cls.isInstance(v)) return cls.cast(v);
        return null;
    }

    /** Bottom tabs: the tap target is the item that holds the label and its dot. */
    private static void tab(View root, String label) { ((View) text(root, label).getParent()).performClick(); }

    private static void idle() { shadowOf(Looper.getMainLooper()).idle(); }

    private void finishSetup() {
        Prefs p = new Prefs(app);
        p.setSetupDone(true);
        p.setEnabled(true);
    }

    @Test public void setupFlowThenTodayScreen() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        View root = c.get().getWindow().getDecorView();
        assertTrue(has(root, "How often should I check in?"));
        assertTrue(has(root, "15"));
        assertTrue("default window starts 9 AM", has(root, "9:00"));
        assertTrue(has(root, "Every 15 min you'll write what you did"));
        // + raises the interval by 5 and the summary follows
        View plus = null;
        for (View v : all(root)) if ("More time".contentEquals(String.valueOf(v.getContentDescription()))) plus = v;
        assertNotNull(plus);
        plus.performClick();
        assertEquals(20, new Prefs(app).interval());
        assertTrue(has(root, "Every 20 min"));
        text(root, "15").performClick();
        assertEquals(15, new Prefs(app).interval());

        text(root, "Next").performClick();
        idle();
        assertTrue(has(root, "Let it reach you"));
        assertTrue(has(root, "Notifications"));
        assertTrue(has(root, "Display over other apps"));
        text(root, "Start").performClick();
        idle();
        Prefs p = new Prefs(app);
        assertTrue(p.setupDone());
        assertTrue(has(root, "Next check-in"));
        assertTrue(has(root, "Log what I just did"));
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        ShadowAlarmManager.ScheduledAlarm alarm = shadowOf(am).peekNextScheduledAlarm();
        assertNotNull("an alarm is set", alarm);
        assertEquals(p.nextAt(), alarm.getTriggerAtMs());
        assertTrue(alarm.getTriggerAtMs() > System.currentTimeMillis());

        // Other tabs render
        tab(root, "History");
        idle();
        assertTrue(has(root, "average this week"));
        text(root, "Month").performClick();
        idle();
        assertTrue(has(root, "average, last 30 days"));
        tab(root, "Settings");
        idle();
        assertTrue(has(root, "Every"));
        assertTrue(has(root, "15 min"));
        assertTrue(has(root, "Vibrate, 2 s"));
        assertTrue(has(root, "Send a test check-in now"));
        assertTrue(has(root, "Pause reminders"));
        text(root, "Pause reminders").performClick();
        idle();
        assertFalse(new Prefs(app).enabled());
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
        assertNotNull(shadowOf(nm).getAllNotifications().get(0).fullScreenIntent);
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        ShadowAlarmManager.ScheduledAlarm next = shadowOf(am).peekNextScheduledAlarm();
        assertNotNull(next);
        assertTrue(next.getTriggerAtMs() > slot);

        // Second ring marks the unanswered one as missed
        app.sendBroadcast(new Intent(app, AlarmReceiver.class).setAction(Alarms.ACTION_RING).putExtra(Alarms.EXTRA_SLOT, slot + 15 * 60000L));
        idle();
        assertEquals(Db.MISSED, Db.get(app).find(e.id).status);
    }

    @Test public void popupAppearsOverOtherAppsAndSubmits() {
        finishSetup();
        ShadowSettings.setCanDrawOverlays(true);
        shadowOf((PowerManager) app.getSystemService(Context.POWER_SERVICE)).turnScreenOn(true);
        app.sendBroadcast(new Intent(app, AlarmReceiver.class).setAction(AlarmReceiver.ACTION_TEST));
        idle();
        assertTrue("overlay is showing", Overlay.isShowing());
        Db.Entry e = Db.get(app).latestPending();
        assertNotNull(e);
        Overlay.dismiss();
        assertFalse(Overlay.isShowing());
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
        assertTrue(has(mr, "Avg 4.0"));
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
        assertTrue(has(m.get().getWindow().getDecorView(), "Paused"));
    }
}
