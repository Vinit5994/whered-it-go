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

    static List<View> all(View v) {
        List<View> out = new ArrayList<>();
        out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) out.addAll(all(((ViewGroup) v).getChildAt(i)));
        return out;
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
        click(a, "Set it up");
        save(a, "02-how-often");
        click(a, "Next");
        save(a, "03-when");
        click(a, "Next");
        save(a, "04-access");
        click(a, "Turn it on");
        save(a, "05-ready");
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

    @Test public void tabs() throws Exception {
        seed();
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        save(a, "10-today");
        tab(a, "History");
        save(a, "11-history");
        tab(a, "Settings");
        save(a, "12-settings");
        new Prefs(app).setPausedUntil(System.currentTimeMillis() + 3600000L);
        Alarms.reschedule(app);
        tab(a, "Today");
        save(a, "13-today-paused");
    }

    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") public void smallPhone() throws Exception {
        seed();
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        save(a, "20-small-today");
    }
}
