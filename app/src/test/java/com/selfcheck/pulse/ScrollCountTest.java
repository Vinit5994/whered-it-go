package com.selfcheck.pulse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentName;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;

/** The Reels and Shorts counter: telling the feeds apart, counting swipes, the Instagram card and the screens. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@SQLiteMode(SQLiteMode.Mode.LEGACY)
public class ScrollCountTest {
    private static final String IG = ScrollCount.INSTAGRAM, YT = ScrollCount.YOUTUBE;
    private static final List<String> REELS = Arrays.asList(null, "com.instagram.android:id/clips_viewer_view_pager");
    private static final List<String> SHORTS = Collections.singletonList("com.google.android.youtube:id/reel_recycler");
    private static final List<String> FEED = Arrays.asList("com.instagram.android:id/list", "android:id/content");
    private static final long T = 1_765_000_000_000L;

    private Application app;

    @Before public void setUp() {
        Db.resetForTests();
        app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("scroll_counts", 0).edit().clear().commit();
    }

    @Test public void tellsReelsShortsAndOtherScreensApart() {
        assertEquals(ScrollCount.REEL, ScrollCount.kind(IG, REELS));
        assertEquals(ScrollCount.SHORT, ScrollCount.kind(YT, SHORTS));
        assertEquals(ScrollCount.NONE, ScrollCount.kind(IG, FEED));
        // Inside Instagram "reel" means a story, so stories are not counted.
        assertEquals(ScrollCount.NONE, ScrollCount.kind(IG, Collections.singletonList("com.instagram.android:id/reel_viewer_root")));
        assertEquals(ScrollCount.NONE, ScrollCount.kind("com.other.app", REELS));
        assertEquals(ScrollCount.NONE, ScrollCount.kind(IG, null));
    }

    @Test public void countsEachNewVideoOnceWhenThePositionIsKnown() {
        ScrollCount.Tracker t = new ScrollCount.Tracker();
        int r = ScrollCount.REEL;
        assertFalse("first event only sets the start", t.onScroll(r, 0, T));
        assertFalse("still mid-swipe", t.onScroll(r, 0, T + 100));
        assertTrue("reached video 2", t.onScroll(r, 1, T + 400));
        assertFalse(t.onScroll(r, 1, T + 450));
        assertTrue("reached video 3", t.onScroll(r, 2, T + 3000));
        assertFalse("going back isn't new", t.onScroll(r, 1, T + 5000));
        assertFalse("seen already", t.onScroll(r, 2, T + 7000));
        assertTrue(t.onScroll(r, 3, T + 9000));
        assertFalse("other screens never count", t.onScroll(ScrollCount.NONE, 9, T + 9500));
    }

    @Test public void countsEachSwipeWhenThePositionIsUnknown() {
        ScrollCount.Tracker t = new ScrollCount.Tracker();
        int s = ScrollCount.SHORT;
        assertTrue("first swipe", t.onScroll(s, -1, T));
        assertFalse("same swipe", t.onScroll(s, -1, T + 120));
        assertFalse("same swipe", t.onScroll(s, -1, T + 300));
        assertTrue("next swipe", t.onScroll(s, -1, T + 2500));
        t.reset();
        assertTrue("after a new screen", t.onScroll(s, -1, T + 2600));
    }

    @Test public void serviceCountsPerDayAndShowsTheCardWhenInstagramOpens() {
        ScrollWatch w = Robolectric.setupService(ScrollWatch.class);
        // A few Shorts in YouTube
        w.handle(YT, AccessibilityEvent.TYPE_VIEW_SCROLLED, SHORTS, 4, T);
        w.handle(YT, AccessibilityEvent.TYPE_VIEW_SCROLLED, SHORTS, 5, T + 1000);
        w.handle(YT, AccessibilityEvent.TYPE_VIEW_SCROLLED, SHORTS, 6, T + 2000);
        assertEquals(2, ScrollCount.shorts(app, T));
        assertNull(w.shownForTests());

        // Opening Instagram shows today's count
        w.handle(IG, AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, null, -1, T + 5000);
        shadowOf(Looper.getMainLooper()).idle();
        View card = w.shownForTests();
        assertNotNull("card shown when Instagram opens", card);
        assertTrue(texts(card).contains("No reels yet today"));
        assertTrue(texts(card).contains("Plus 2 Shorts on YouTube"));

        // Scrolling the feed doesn't count, Reels do
        w.handle(IG, AccessibilityEvent.TYPE_VIEW_SCROLLED, FEED, 3, T + 6000);
        w.handle(IG, AccessibilityEvent.TYPE_VIEW_SCROLLED, FEED, 4, T + 7000);
        w.handle(IG, AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, null, -1, T + 8000);
        for (int i = 0; i <= 5; i++) w.handle(IG, AccessibilityEvent.TYPE_VIEW_SCROLLED, REELS, i, T + 9000 + i * 1500L);
        assertEquals(5, ScrollCount.reels(app, T));
        assertEquals(0, ScrollCount.reels(app, T + 24 * 3600_000L));

        // Moving around inside Instagram doesn't show it again; coming back after a while does
        w.handle(IG, AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, null, -1, T + 30_000);
        shadowOf(Looper.getMainLooper()).idle();
        View same = w.shownForTests();
        w.handle(IG, AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, null, -1, T + 30_000 + 10 * 60_000L);
        shadowOf(Looper.getMainLooper()).idle();
        View again = w.shownForTests();
        assertNotNull(again);
        assertTrue(same != again);
        assertTrue(texts(again).contains("5 reels today"));
    }

    @Test public void cardCanBeSwitchedOff() {
        ScrollCount.setPopupOn(app, false);
        ScrollWatch w = Robolectric.setupService(ScrollWatch.class);
        w.handle(IG, AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, null, -1, T);
        shadowOf(Looper.getMainLooper()).idle();
        assertNull(w.shownForTests());
    }

    @Test public void todayAndSettingsShowTheCount() {
        new Prefs(app).setSetupDone(true);
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertFalse(ScrollCount.serviceOn(app));
        assertTrue("invites to turn it on", texts(root(a)).contains("Count your Reels and Shorts"));

        Settings.Secure.putString(app.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                "com.other/.Thing:" + new ComponentName(app, ScrollWatch.class).flattenToString());
        assertTrue(ScrollCount.serviceOn(app));
        long now = System.currentTimeMillis();
        for (int i = 0; i < 23; i++) ScrollCount.add(app, ScrollCount.REEL, now);
        for (int i = 0; i < 8; i++) ScrollCount.add(app, ScrollCount.SHORT, now);
        a = Robolectric.buildActivity(MainActivity.class).setup().get();
        List<String> t = texts(root(a));
        assertTrue(t.contains("Scrolled today".toUpperCase()) || t.contains("Scrolled today"));
        assertTrue(t.contains("23"));
        assertTrue(t.contains("8"));
        assertTrue(t.contains("Instagram Reels"));
    }

    @Test public void turnOnStepsMentionRestrictedSettings() {
        new Prefs(app).setSetupDone(true);
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ScrollUi.howTo(a);
        shadowOf(Looper.getMainLooper()).idle();
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(d);
        String all = String.join(" | ", texts(d.getWindow().getDecorView()));
        assertTrue(all, all.contains("Allow restricted settings"));
        assertTrue(all.contains("Open settings"));
    }

    private static View root(Activity a) { return a.getWindow().getDecorView(); }

    private static List<String> texts(View v) {
        List<String> out = new ArrayList<>();
        if (v instanceof TextView) out.add(((TextView) v).getText().toString());
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) out.addAll(texts(g.getChildAt(i)));
        }
        return out;
    }
}
