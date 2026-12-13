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
    private static final List<String> STORIES = Collections.singletonList("com.instagram.android:id/reel_viewer_root");
    private static final List<String> PINS = Arrays.asList("com.pinterest:id/home_feed_recycler", "android:id/content");
    private static final long T = 1_765_000_000_000L;

    private Application app;

    @Before public void setUp() {
        Db.resetForTests();
        app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("scroll_counts", 0).edit().clear().commit();
    }

    @Test public void tellsTheFeedsApart() {
        assertEquals(ScrollCount.REEL, ScrollCount.kind(IG, REELS));
        assertEquals(ScrollCount.SHORT, ScrollCount.kind(YT, SHORTS));
        assertEquals(ScrollCount.POST, ScrollCount.kind(IG, FEED));
        // Inside Instagram "reel" means a story
        assertEquals(ScrollCount.STORY, ScrollCount.kind(IG, STORIES));
        // The row of story circles, chats and comments are not watching
        assertEquals(ScrollCount.NONE, ScrollCount.kind(IG, Arrays.asList("com.instagram.android:id/reels_tray_container", "android:id/list")));
        assertEquals(ScrollCount.NONE, ScrollCount.kind(IG, Arrays.asList("com.instagram.android:id/direct_thread_list", "android:id/list")));
        assertEquals(ScrollCount.NONE, ScrollCount.kind(IG, Collections.singletonList("com.instagram.android:id/comment_list")));
        assertEquals(ScrollCount.SPOTLIGHT, ScrollCount.kind(ScrollCount.SNAPCHAT, Collections.singletonList("com.snapchat.android:id/spotlight_feed_pager")));
        assertEquals(ScrollCount.SNAP_STORY, ScrollCount.kind(ScrollCount.SNAPCHAT, Collections.singletonList("com.snapchat.android:id/opera_viewer")));
        assertEquals(ScrollCount.NONE, ScrollCount.kind(ScrollCount.SNAPCHAT, Collections.singletonList("com.snapchat.android:id/chat_list")));
        assertEquals(ScrollCount.PIN, ScrollCount.kind(ScrollCount.PINTEREST, PINS));
        assertEquals(ScrollCount.NONE, ScrollCount.kind(ScrollCount.PINTEREST, Collections.singletonList("com.pinterest:id/search_results")));
        assertEquals(ScrollCount.NONE, ScrollCount.kind(YT, FEED));
        assertEquals(ScrollCount.NONE, ScrollCount.kind("com.other.app", REELS));
        assertEquals(ScrollCount.NONE, ScrollCount.kind(IG, null));
    }

    @Test public void listsCountEveryItemPassedPagersOnePerSwipe() {
        ScrollCount.Tracker t = new ScrollCount.Tracker();
        int post = ScrollCount.POST;
        assertEquals(0, t.onScroll(post, 0, T));
        assertEquals("passed 3 posts", 3, t.onScroll(post, 3, T + 500));
        assertEquals(0, t.onScroll(post, 2, T + 900));
        assertEquals(2, t.onScroll(post, 5, T + 1500));
        assertEquals("a big jump is a reload, counted once", 1, t.onScroll(post, 60, T + 2000));
        ScrollCount.Tracker r = new ScrollCount.Tracker();
        assertEquals(0, r.onScroll(ScrollCount.REEL, 4, T));
        assertEquals("a pager moves one video at a time", 1, r.onScroll(ScrollCount.REEL, 6, T + 800));
    }

    @Test public void countsEachNewVideoOnceWhenThePositionIsKnown() {
        ScrollCount.Tracker t = new ScrollCount.Tracker();
        int r = ScrollCount.REEL;
        assertEquals("first event only sets the start", 0, t.onScroll(r, 0, T));
        assertEquals("still mid-swipe", 0, t.onScroll(r, 0, T + 100));
        assertEquals("reached video 2", 1, t.onScroll(r, 1, T + 400));
        assertEquals(0, t.onScroll(r, 1, T + 450));
        assertEquals("reached video 3", 1, t.onScroll(r, 2, T + 3000));
        assertEquals("going back isn't new", 0, t.onScroll(r, 1, T + 5000));
        assertEquals("seen already", 0, t.onScroll(r, 2, T + 7000));
        assertEquals(1, t.onScroll(r, 3, T + 9000));
        assertEquals("other screens never count", 0, t.onScroll(ScrollCount.NONE, 9, T + 9500));
    }

    @Test public void countsEachSwipeWhenThePositionIsUnknown() {
        ScrollCount.Tracker t = new ScrollCount.Tracker();
        int s = ScrollCount.SHORT;
        assertEquals("first swipe", 1, t.onScroll(s, -1, T));
        assertEquals("same swipe", 0, t.onScroll(s, -1, T + 120));
        assertEquals("same swipe", 0, t.onScroll(s, -1, T + 300));
        assertEquals("next swipe", 1, t.onScroll(s, -1, T + 2500));
        t.reset();
        assertEquals("after a new screen", 1, t.onScroll(s, -1, T + 2600));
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
        assertTrue(texts(card).toString(), texts(card).contains("2 scrolled today"));
        assertTrue(texts(card).contains("2 Shorts"));

        // Posts in the feed count one per post passed
        w.handle(IG, AccessibilityEvent.TYPE_VIEW_SCROLLED, FEED, 3, T + 6000);
        w.handle(IG, AccessibilityEvent.TYPE_VIEW_SCROLLED, FEED, 5, T + 7000);
        assertEquals(2, ScrollCount.count(app, ScrollCount.POST, T));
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
        assertTrue(texts(again).contains("9 scrolled today"));
        assertTrue(texts(again).toString(), texts(again).contains("5 reels, 2 posts, 2 Shorts"));
        // What it saw is kept, to check a count stuck at 0
        assertTrue(ScrollCount.lastIds(app, IG), ScrollCount.lastIds(app, IG).startsWith("counted as reels: clips_viewer_view_pager"));
    }

    @Test public void snapchatAndPinterestCountAndAppsCanBeSwitchedOff() {
        ScrollWatch w = Robolectric.setupService(ScrollWatch.class);
        List<String> spot = Collections.singletonList("com.snapchat.android:id/spotlight_feed_pager");
        for (int i = 0; i <= 3; i++) w.handle(ScrollCount.SNAPCHAT, AccessibilityEvent.TYPE_VIEW_SCROLLED, spot, i, T + i * 2000L);
        assertEquals(3, ScrollCount.count(app, ScrollCount.SPOTLIGHT, T));
        w.handle(ScrollCount.PINTEREST, AccessibilityEvent.TYPE_VIEW_SCROLLED, PINS, 0, T + 10_000);
        w.handle(ScrollCount.PINTEREST, AccessibilityEvent.TYPE_VIEW_SCROLLED, PINS, 8, T + 11_000);
        assertEquals(8, ScrollCount.count(app, ScrollCount.PIN, T));
        assertEquals(11, ScrollCount.total(app, T));
        // Switching an app off stops its count and leaves it out of the total
        ScrollCount.setAppOn(app, ScrollCount.PINTEREST, false);
        w.handle(ScrollCount.PINTEREST, AccessibilityEvent.TYPE_VIEW_SCROLLED, PINS, 12, T + 12_000);
        assertEquals(8, ScrollCount.count(app, ScrollCount.PIN, T));
        assertEquals(3, ScrollCount.total(app, T));
        // Switching the whole Scroll part off stops everything
        ScrollCount.setTracking(app, false);
        w.handle(ScrollCount.SNAPCHAT, AccessibilityEvent.TYPE_VIEW_SCROLLED, spot, 9, T + 13_000);
        assertEquals(3, ScrollCount.count(app, ScrollCount.SPOTLIGHT, T));
        assertEquals("Instagram, YouTube and Snapchat", ScrollCount.appsOnText(app));
    }

    @Test public void cardCanBeSwitchedOff() {
        ScrollCount.setPopupOn(app, false);
        ScrollWatch w = Robolectric.setupService(ScrollWatch.class);
        w.handle(IG, AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, null, -1, T);
        shadowOf(Looper.getMainLooper()).idle();
        assertNull(w.shownForTests());
    }

    @Test public void scrollTabShowsEachApp() {
        new Prefs(app).setSetupDone(true);
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertFalse(ScrollCount.serviceOn(app));
        click(root(a), "Scroll");
        assertTrue("asks to turn it on", texts(root(a)).contains("Turn on the counter"));

        Settings.Secure.putString(app.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                "com.other/.Thing:" + new ComponentName(app, ScrollWatch.class).flattenToString());
        assertTrue(ScrollCount.serviceOn(app));
        long now = System.currentTimeMillis();
        ScrollCount.add(app, ScrollCount.REEL, 23, now);
        ScrollCount.add(app, ScrollCount.POST, 14, now);
        ScrollCount.add(app, ScrollCount.SHORT, 8, now);
        ScrollCount.add(app, ScrollCount.PIN, 5, now);
        a = Robolectric.buildActivity(MainActivity.class).setup().get();
        click(root(a), "Scroll");
        List<String> t = texts(root(a));
        assertTrue(t.toString(), t.contains("50"));
        assertTrue(t.contains("37"));
        assertTrue(t.contains("23 reels and 14 posts"));
        assertTrue(t.contains("8 Shorts"));
        assertTrue(t.contains("Snapchat"));
        assertTrue(t.contains("Nothing yet"));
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

    /** Taps the bottom tab with this name. */
    private static void click(View v, String desc) {
        if (v.isClickable() && desc.contentEquals(String.valueOf(v.getContentDescription()))) { v.performClick(); return; }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) click(g.getChildAt(i), desc);
        }
    }

    private static List<String> texts(View v) {
        List<String> out = new ArrayList<>();
        if (v instanceof TextView) out.add(((TextView) v).getText().toString());
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) out.addAll(texts(g.getChildAt(i)));
        }
        return out;
    }

    @Test public void storyMathsComeFromTheAnswers() {
        assertEquals(46, Story.daysPerYear(3f));
        assertEquals(5, Story.wakingShare(3f));
        assertEquals(2, Story.wakingShare(10f));
        assertEquals(0, Story.wakingShare(0f));
        assertEquals(5.6f, Story.yearsTo75(3f, 1), 0.001f);
        assertEquals("counted from 30 when age is skipped", 5.6f, Story.yearsTo75(3f, -1), 0.001f);
        assertEquals(54750L, Story.reelsPerYear(150));
        assertEquals(90, Story.backMinutes(3f, 50));
        assertEquals("30 min", Story.duration(30));
        assertEquals("1 hour", Story.duration(60));
        assertEquals("1 hour 30 min", Story.duration(90));
        assertEquals("3 hours", Story.duration(180));
        assertEquals("read", Story.join(java.util.Arrays.asList("read")));
        assertEquals("read and work out", Story.join(java.util.Arrays.asList("read", "work out")));
        assertEquals("a, b and c", Story.join(java.util.Arrays.asList("a", "b", "c")));
    }

    @Test public void guessCardOnlyWithAGuessAndAFullDay() {
        Application app = RuntimeEnvironment.getApplication();
        assertNull(ScrollUi.guessCard(app, 0, 300));
        assertNull(ScrollUi.guessCard(app, 150, 0));
        View over = ScrollUi.guessCard(app, 150, 312);
        assertNotNull(over);
        assertTrue(String.valueOf(over.getContentDescription()).contains("162 more than you thought, 108% over your own guess."));
        View under = ScrollUi.guessCard(app, 150, 100);
        assertTrue(String.valueOf(under.getContentDescription()).contains("50 under your guess."));
    }
}
