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
        app.getSharedPreferences("story", 0).edit().clear().commit();
        // These tests count every app, as Pro does; the Free rules have their own test.
        app.getSharedPreferences("pro", 0).edit().clear().putBoolean("active", true).commit();
        Pro.testStore = null;
    }

    @Test public void widgetShowsTodayTheLimitAndTheNextCheckIn() {
        long now = System.currentTimeMillis();
        ScrollCount.setTracking(app, true);
        ScrollCount.add(app, ScrollCount.REEL, 30, now - 86_400_000L);
        ScrollCount.add(app, ScrollCount.REEL, 40, now);
        ScrollCount.add(app, ScrollCount.POST, 2, now);
        Widget.State s = Widget.state(app, now);
        assertEquals("42", s.count);
        assertTrue(s.unit, s.unit.startsWith("across "));
        assertEquals("12 more than yesterday", s.note);
        assertEquals("no limit, no bar", -1, s.barPercent);

        ScrollCount.setLimit(app, 60);
        s = Widget.state(app, now);
        assertEquals(70, s.barPercent);
        assertEquals("18 left of your 60 limit", s.note);
        ScrollCount.add(app, ScrollCount.REEL, 30, now);
        s = Widget.state(app, now);
        assertTrue(s.full);
        assertEquals(100, s.barPercent);
        assertEquals("Limit reached. Feeds are locked till midnight.", s.note);

        // Free counts reels only, and the limit is Pro
        Pro.setActive(app, false);
        s = Widget.state(app, now);
        assertEquals("70", s.count);
        assertEquals("reels", s.unit);
        assertEquals(-1, s.barPercent);

        ScrollCount.setTracking(app, false);
        assertEquals("counting is off", Widget.state(app, now).unit);

        Prefs p = new Prefs(app);
        p.setSetupDone(true);
        p.setTimeOn(true);
        p.setEnabled(true);
        p.setNextAt(now + 10 * 60_000L);
        assertTrue(Widget.nextText(app, now), Widget.nextText(app, now).startsWith("Next check-in "));
        p.setPausedUntil(now + 3_600_000L);
        assertEquals("Check-ins paused", Widget.nextText(app, now));
        p.setTimeOn(false);
        assertNull(Widget.nextText(app, now));

        // The views build from the layout, and the tap opens the app
        android.widget.RemoteViews v = Widget.views(app, now);
        View shown = v.apply(app, new android.widget.FrameLayout(app));
        assertTrue(texts(shown).toString(), texts(shown).contains("counting is off"));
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
        int pin = ScrollCount.PIN;
        assertEquals(0, t.onScroll(pin, 0, T));
        assertEquals("passed 3 pins", 3, t.onScroll(pin, 3, T + 500));
        assertEquals(0, t.onScroll(pin, 2, T + 900));
        assertEquals(2, t.onScroll(pin, 5, T + 1500));
        assertEquals("a big jump is a reload, counted once", 1, t.onScroll(pin, 60, T + 2000));
        ScrollCount.Tracker r = new ScrollCount.Tracker();
        assertEquals(0, r.onScroll(ScrollCount.REEL, 4, T));
        assertEquals("a pager moves one video at a time", 1, r.onScroll(ScrollCount.REEL, 6, T + 800));
    }

    /** One flick down the home feed used to add 10 to 20, because each post is several list rows. */
    @Test public void feedPostsCountByDistanceNotRows() {
        int post = ScrollCount.POST, none = ScrollCount.Tracker.NO_DELTA;
        // The feed is 2000 px tall, so a post is about 1600 px.
        ScrollCount.Tracker t = new ScrollCount.Tracker();
        int n = 0;
        // One flick: 10 events, 600 px each, while the rows on screen jump by 18
        for (int i = 0; i < 10; i++) n += t.onScroll(post, i * 2, 6, 600, 2000, T + i * 100L);
        assertEquals("6000 px is about 3 posts, not 18 rows", 3, n);
        assertEquals("a carousel swipe sideways is not a new post", 0, t.onScroll(post, 20, 6, 0, 2000, T + 2000));
        assertEquals("scrolling back up", 0, t.onScroll(post, 10, 6, -3200, 2000, T + 3000));
        assertEquals("down again over the same posts", 0, t.onScroll(post, 20, 6, 3200, 2000, T + 4000));
        assertEquals("one more post past where it got to", 1, t.onScroll(post, 22, 6, 1000, 2000, T + 5000));
        assertEquals("a jump to the top or a reload", 0, t.onScroll(post, 0, 6, -900_000, 2000, T + 6000));

        // No distance in the event: rows on screen stand in for it
        ScrollCount.Tracker r = new ScrollCount.Tracker();
        assertEquals(0, r.onScroll(post, 0, 6, none, 0, T));
        assertEquals("18 rows at 6 a screen is 3 screens, about 3 posts", 3, r.onScroll(post, 18, 6, none, 0, T + 400));

        // Nothing to go by at all: one per flick
        ScrollCount.Tracker f = new ScrollCount.Tracker();
        assertEquals(1, f.onScroll(post, 5, T));
        assertEquals(0, f.onScroll(post, 9, T + 100));
        assertEquals(1, f.onScroll(post, 14, T + 2000));
    }

    @Test public void serviceCountsAFeedFlickAsAFewPosts() {
        ScrollWatch w = Robolectric.setupService(ScrollWatch.class);
        w.handle(IG, AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, null, -1, T);
        for (int i = 0; i < 10; i++)
            w.handle(IG, AccessibilityEvent.TYPE_VIEW_SCROLLED, FEED, i * 2, 6, 600, 2000, T + 1000 + i * 100L);
        assertEquals(3, ScrollCount.count(app, ScrollCount.POST, T));
    }

    @Test public void countsXPostsAndVideos() {
        String x = ScrollCount.X;
        List<String> timeline = Arrays.asList("com.twitter.android:id/list", "com.twitter.android:id/swipe_refresh_layout");
        List<String> videos = Arrays.asList("com.twitter.android:id/immersive_video_pager", "android:id/content");
        List<String> dms = Arrays.asList("com.twitter.android:id/conversation_list", "android:id/content");
        assertEquals(ScrollCount.X_POST, ScrollCount.kind(x, timeline));
        assertEquals(ScrollCount.X_VIDEO, ScrollCount.kind(x, videos));
        assertEquals(ScrollCount.NONE, ScrollCount.kind(x, dms));
        assertEquals("Posts and videos", ScrollCount.app(x).what());

        ScrollWatch w = Robolectric.setupService(ScrollWatch.class);
        w.handle(x, AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, null, -1, T);
        // The timeline is counted by distance, like Instagram's feed: 4800 px of a 2000 px list is 3 posts
        for (int i = 0; i < 8; i++) w.handle(x, AccessibilityEvent.TYPE_VIEW_SCROLLED, timeline, i * 3, 5, 600, 2000, T + 1000 + i * 100L);
        assertEquals(3, ScrollCount.count(app, ScrollCount.X_POST, T));
        w.handle(x, AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, null, -1, T + 5000);
        for (int i = 0; i <= 4; i++) w.handle(x, AccessibilityEvent.TYPE_VIEW_SCROLLED, videos, i, T + 6000 + i * 1500L);
        assertEquals(4, ScrollCount.count(app, ScrollCount.X_VIDEO, T));
        assertEquals("X posts never mix with Instagram posts", 0, ScrollCount.count(app, ScrollCount.POST, T));
        assertEquals("4 videos on X, 3 posts on X", ScrollWatch.topParts(app, T, 3));
        assertEquals("3 posts and 4 videos", ScrollCount.breakdown(app, ScrollCount.app(x), T));
        assertEquals(7, ScrollCount.total(app, T));
    }

    @Test public void hardLockClosesTheFeedsAtTheLimit() {
        ScrollCount.setPopupOn(app, false);
        ScrollCount.setLimit(app, 5);
        ScrollWatch w = Robolectric.setupService(ScrollWatch.class);
        org.robolectric.shadows.ShadowApplication sa = shadowOf(app);
        for (int i = 0; i <= 5; i++) w.handle(IG, AccessibilityEvent.TYPE_VIEW_SCROLLED, REELS, i, T + i * 1500L);
        assertEquals(5, ScrollCount.reels(app, T));
        assertTrue(ScrollCount.locked(app, T));
        assertTrue("sent home", shadowOf(w).getGlobalActionsPerformed().contains(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME));
        android.content.Intent lock = sa.getNextStartedActivity();
        assertNotNull("lock screen shown", lock);
        assertEquals(LockActivity.class.getName(), lock.getComponent().getClassName());
        assertEquals(IG, lock.getStringExtra(LockActivity.EXTRA_APP));

        // More reels aren't counted, and each one sends them home again
        for (int i = 6; i <= 8; i++) w.handle(IG, AccessibilityEvent.TYPE_VIEW_SCROLLED, REELS, i, T + 20_000 + i * 2000L);
        assertEquals(5, ScrollCount.reels(app, T));
        assertNotNull(sa.getNextStartedActivity());
        // Chats still work: no lock for a screen that isn't a feed
        while (sa.getNextStartedActivity() != null) {}
        w.handle(IG, AccessibilityEvent.TYPE_VIEW_SCROLLED, Arrays.asList("com.instagram.android:id/direct_thread_list"), 3, T + 60_000);
        assertNull(sa.getNextStartedActivity());
        // Tomorrow it's open again
        long tomorrow = T + 24 * 3600_000L;
        assertFalse(ScrollCount.locked(app, tomorrow));
    }

    @Test public void lockedLimitCanOnlyComeDownUntilTomorrow() {
        assertTrue(ScrollCount.canSetLimit(app, 0, T));
        ScrollCount.setLimit(app, 50);
        assertTrue("not locked yet, anything goes", ScrollCount.canSetLimit(app, 100, T));
        ScrollCount.add(app, ScrollCount.REEL, 50, T);
        assertTrue(ScrollCount.locked(app, T));
        assertFalse("can't turn it off while locked", ScrollCount.canSetLimit(app, 0, T));
        assertFalse("can't raise it while locked", ScrollCount.canSetLimit(app, 100, T));
        assertTrue("can lower it", ScrollCount.canSetLimit(app, 25, T));
        assertTrue("tomorrow anything goes", ScrollCount.canSetLimit(app, 0, T + 24 * 3600_000L));
        assertEquals("Off", ScrollCount.limitText(0));
        assertEquals("50 a day", ScrollCount.limitText(50));
    }

    @Test public void lockScreenSaysWhyAndForHowLong() {
        long now = System.currentTimeMillis();
        ScrollCount.setLimit(app, 30);
        ScrollCount.add(app, ScrollCount.REEL, 22, now);
        ScrollCount.add(app, ScrollCount.POST, 8, now);
        Activity a = Robolectric.buildActivity(LockActivity.class, LockActivity.intent(app, IG)).setup().get();
        String all = String.join(" | ", texts(root(a)));
        assertTrue(all, all.contains("That's 30 for today."));
        assertTrue(all, all.contains("Instagram's feeds are locked until midnight"));
        assertTrue(all, all.contains("22 reels, 8 posts"));
        assertTrue(all, all.contains("Close"));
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
        assertEquals("Instagram, YouTube, Snapchat and X", ScrollCount.appsOnText(app));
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

    @Test public void freeCountsOnlyInstagramReels() {
        Pro.setActive(app, false);
        assertTrue(Pro.countsKind(app, ScrollCount.REEL));
        assertFalse(Pro.countsKind(app, ScrollCount.POST));
        assertFalse(Pro.countsKind(app, ScrollCount.SHORT));
        ScrollWatch w = Robolectric.setupService(ScrollWatch.class);
        w.handle(YT, AccessibilityEvent.TYPE_VIEW_SCROLLED, SHORTS, 4, T);
        w.handle(YT, AccessibilityEvent.TYPE_VIEW_SCROLLED, SHORTS, 5, T + 1000);
        w.handle(IG, AccessibilityEvent.TYPE_VIEW_SCROLLED, REELS, 1, T + 60_000);
        w.handle(IG, AccessibilityEvent.TYPE_VIEW_SCROLLED, REELS, 2, T + 61_000);
        assertEquals("YouTube isn't counted on Free", 0, ScrollCount.shorts(app, T));
        assertEquals(1, ScrollCount.reels(app, T));
        // Pro counts everything
        Pro.setActive(app, true);
        w.handle(YT, AccessibilityEvent.TYPE_VIEW_SCROLLED, SHORTS, 6, T + 120_000);
        w.handle(YT, AccessibilityEvent.TYPE_VIEW_SCROLLED, SHORTS, 7, T + 121_000);
        assertTrue(ScrollCount.shorts(app, T) > 0);
        assertEquals("Instagram, YouTube, Snapchat, Pinterest and X", ScrollCount.appsOnText(app));
    }

    @Test public void freeHasNoHardLock() {
        Pro.setActive(app, false);
        ScrollCount.setLimit(app, 25);
        for (int i = 0; i < 40; i++) ScrollCount.add(app, ScrollCount.REEL, T);
        assertFalse(ScrollCount.locked(app, T));
        Pro.setActive(app, true);
        assertTrue(ScrollCount.locked(app, T));
    }

    @Test public void freeScrollTabOffersPro() {
        Pro.setActive(app, false);
        new Prefs(app).setSetupDone(true);
        Settings.Secure.putString(app.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                new ComponentName(app, ScrollWatch.class).flattenToString());
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        click(root(a), "Scroll");
        List<String> t = texts(root(a));
        assertTrue(t.toString(), t.contains("Count posts, stories, Shorts and more"));
        assertTrue(t.contains("Free counts Instagram Reels. Pro counts everything in all five apps."));
        click(root(a), "Settings");
        t = texts(root(a));
        assertTrue(t.toString(), t.contains("Counting Instagram Reels, 7 days of history"));
        assertTrue(t.contains("See Pro"));
    }

    @Test public void perDayPriceIsWorkedOutFromThePlan() {
        Store.Plan year = new Store.Plan("yearly", "₹365.00", 365_000_000L, "INR", "P1Y", 7, "t", null);
        Store.Plan month = new Store.Plan("monthly", "₹30.00", 30_000_000L, "INR", "P1M", 0, "t", null);
        assertTrue(year.perDay(), year.perDay().contains("1") && !year.perDay().contains("."));
        assertTrue(month.perDay(), month.perDay().contains("1") && !month.perDay().contains("."));
        Store.Plan odd = new Store.Plan("yearly", "₹499.00", 499_000_000L, "INR", "P1Y", 0, "t", null);
        assertTrue(odd.perDay(), odd.perDay().contains("1.37"));
    }

    @Test public void paywallShowsPlayPricesAndTerms() {
        final List<Store.Plan> bought = new ArrayList<>();
        final Store.Listener[] l = new Store.Listener[1];
        final List<Store.Plan> plans = Arrays.asList(
                new Store.Plan(Pro.YEARLY, "₹365.00", 365_000_000L, "INR", "P1Y", 7, "y", null),
                new Store.Plan(Pro.MONTHLY, "₹30.00", 30_000_000L, "INR", "P1M", 0, "m", null));
        Pro.setActive(app, false);
        Pro.testStore = new Store() {
            @Override public boolean available() { return true; }
            @Override public void start(Listener x) { l[0] = x; x.onPlans(plans); }
            @Override public void buy(Activity a, Plan p) { bought.add(p); }
            @Override public void restore() {}
            @Override public void stop() {}
        };
        try {
            Activity a = Robolectric.buildActivity(PaywallActivity.class,
                    PaywallActivity.intent(app, PaywallActivity.FROM_APP + ScrollCount.SNAPCHAT)).setup().get();
            List<String> t = texts(root(a));
            assertTrue(t.toString(), t.contains("Free counts Instagram Reels. Counting Snapchat is part of Pro."));
            assertTrue(t.contains("₹365.00"));
            // ₹1 a day stays small; the billed price is the headline
            assertTrue(t.toString(), t.contains("Pro is about ₹1 a day."));
            assertTrue(t.contains("Works out to ₹1 a day"));
            assertTrue("yearly is picked first", t.contains("Start my 7-day free trial"));
            String fine = null;
            for (String s : t) if (s.startsWith("Free for 7 days, then ₹365.00 a year. The trial ends ")) fine = s;
            assertNotNull(t.toString(), fine);
            assertTrue(fine.contains("Renews automatically until you cancel"));
            assertTrue(fine.contains("Payments and subscriptions"));
            assertNotNull("a close button", described(root(a), "Close"));
            // The monthly plan has no trial and says what is charged today
            described(root(a), "Monthly, ₹30.00 a month").performClick();
            t = texts(root(a));
            assertTrue(t.toString(), t.contains("Get Pro for ₹30.00 a month"));
            assertTrue(t.contains("₹30.00 a month, charged today. Renews automatically until you cancel. Cancel any time in Google Play, under Payments and subscriptions."));
            find(root(a), "Get Pro for ₹30.00 a month").performClick();
            assertEquals(1, bought.size());
            assertEquals(Pro.MONTHLY, bought.get(0).basePlan);
            // Google Play reports the purchase: Pro turns on
            l[0].onPro(true);
            assertTrue(Pro.active(app));
            assertTrue(texts(root(a)).contains("Everything is counted from now on."));
        } finally {
            Pro.testStore = null;
        }
    }

    @Test public void launchOfferShowsTheRealPriceStruckThroughAndWhenItStarts() {
        final List<Store.Plan> plans = Arrays.asList(
                new Store.Plan(Pro.YEARLY, "₹1,499.00", 1_499_000_000L, "INR", "P1Y", 7, "y", null)
                        .withOffer("₹365.00", 365_000_000L, "P1Y", 1),
                new Store.Plan(Pro.MONTHLY, "₹199.00", 199_000_000L, "INR", "P1M", 0, "m", null)
                        .withOffer("₹30.00", 30_000_000L, "P1M", 3));
        assertEquals("your first year", plans.get(0).offerSpan());
        assertEquals("₹30.00 a month for your first 3 months", plans.get(1).offerTerms());
        // An "offer" that isn't cheaper is no offer
        assertFalse(new Store.Plan(Pro.MONTHLY, "₹199.00", 199_000_000L, "INR", "P1M", 0, "m", null)
                .withOffer("₹199.00", 199_000_000L, "P1M", 3).hasOffer());
        Pro.setActive(app, false);
        Pro.testStore = new Store() {
            @Override public boolean available() { return true; }
            @Override public void start(Listener x) { x.onPlans(plans); }
            @Override public void buy(Activity a, Plan p) {}
            @Override public void restore() {}
            @Override public void stop() {}
        };
        try {
            Activity a = Robolectric.buildActivity(PaywallActivity.class, PaywallActivity.intent(app, PaywallActivity.FROM_STORY)).setup().get();
            List<String> t = texts(root(a));
            assertTrue(t.toString(), t.contains("Launch offer: Pro is about ₹1 a day."));
            assertTrue(t.contains("Launch offer"));
            assertTrue(t.contains("₹1 a day for your first year"));
            assertTrue(t.contains("₹365.00"));
            TextView was = (TextView) find(root(a), "₹1,499.00");
            assertTrue("the full price is struck through", (was.getPaintFlags() & android.graphics.Paint.STRIKE_THRU_TEXT_FLAG) != 0);
            String fine = null;
            for (String s : t) if (s.startsWith("Free for 7 days, then ₹365.00 for your first year, then ₹1,499.00 a year. The trial ends ")) fine = s;
            assertNotNull(t.toString(), fine);
            described(root(a), "Monthly, launch offer, ₹30.00 a month for your first 3 months, then ₹199.00 a month").performClick();
            t = texts(root(a));
            assertTrue(t.toString(), t.contains("Get Pro for ₹30.00 a month"));
            assertTrue(t.contains("₹30.00 a month for your first 3 months, then ₹199.00 a month. The first ₹30.00 is charged today. "
                    + "Renews automatically until you cancel. Cancel any time in Google Play, under Payments and subscriptions."));
        } finally {
            Pro.testStore = null;
        }
    }

    @Test public void paywallWithoutBillingSellsNothing() {
        Pro.setActive(app, false);
        Activity a = Robolectric.buildActivity(PaywallActivity.class, PaywallActivity.intent(app, PaywallActivity.FROM_STORY)).setup().get();
        List<String> t = texts(root(a));
        assertTrue(t.toString(), t.contains("Pro isn't available yet"));
        assertFalse(find(root(a), "Pro isn't available yet").isEnabled());
    }

    @Test public void planMaths() {
        Store.Plan y = new Store.Plan(Pro.YEARLY, "$11.99", 11_990_000L, "USD", "P1Y", 0, "y", null);
        assertEquals("year", y.unit());
        assertTrue(y.perMonth(), y.perMonth().contains("1.00"));
        assertEquals(7, Store.Plan.days("P7D"));
        assertEquals(14, Store.Plan.days("P2W"));
        assertEquals(30, Store.Plan.days("P1M"));
        assertEquals("month", new Store.Plan(Pro.MONTHLY, "$1.99", 1_990_000L, "USD", "P1M", 0, "m", null).unit());
        assertNull(new Store.Plan(Pro.MONTHLY, "$1.99", 1_990_000L, "USD", "P1M", 0, "m", null).perMonth());
    }

    private static View described(View v, String desc) {
        if (desc.contentEquals(String.valueOf(v.getContentDescription()))) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View f = described(((ViewGroup) v).getChildAt(i), desc);
            if (f != null) return f;
        }
        return null;
    }

    private static View find(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText())) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View f = find(((ViewGroup) v).getChildAt(i), text);
            if (f != null) return f;
        }
        return null;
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

    private void freshBackupState() {
        Backup.iterations = 1000;
        BackupActivity.inline = true;
        app.getSharedPreferences("backup", 0).edit().clear().commit();
        app.getSharedPreferences("pulse_prefs", 0).edit().clear().commit();
        Db.get(app).clearAll();
    }

    @Test public void phraseIsTwelveListWordsMadeOnce() {
        freshBackupState();
        String p = Backup.phrase(app);
        assertEquals(12, p.split(" ").length);
        for (String w : p.split(" ")) assertTrue(w, Backup.wordList(app).contains(w));
        assertEquals("kept for the next backup", p, Backup.phrase(app));
        assertEquals("abandon", Backup.wordList(app).get(0));
        assertEquals("zoo", Backup.wordList(app).get(2047));
    }

    @Test public void typedPhraseIsCheckedWordByWord() throws Exception {
        freshBackupState();
        String p = Backup.phrase(app);
        assertEquals(p, Backup.normalize(app, "  " + p.toUpperCase().replace(" ", "\n ") + " "));
        try { Backup.normalize(app, "abandon ability able"); throw new AssertionError("3 words passed"); }
        catch (Backup.BadPhrase e) { assertEquals("That's 3 words. The phrase has 12.", e.getMessage()); }
        try { Backup.normalize(app, p.replaceFirst("^\\S+", "zzzz")); throw new AssertionError("bad word passed"); }
        catch (Backup.BadPhrase e) { assertTrue(e.getMessage(), e.getMessage().startsWith("Word 1, \"zzzz\"")); }
    }

    @Test public void backupComesBackOnlyWithTheRightWords() throws Exception {
        freshBackupState();
        Db db = Db.get(app);
        long id = db.insertPending(T, T - 900_000);
        db.answer(id, 4, "wrote the report");
        db.insertPending(T + 900_000, T);   // still waiting when the backup is made
        new Prefs(app).setInterval(30);
        new Prefs(app).setSetupDone(true);
        ScrollCount.add(app, ScrollCount.REEL, 5, T);
        ScrollCount.setLimit(app, 100);
        ScrollCount.setConsented(app, true);
        String phrase = Backup.phrase(app);
        byte[] file = Backup.make(app, phrase, T);
        String raw = new String(file, "ISO-8859-1");
        assertFalse("the file is locked, not readable", raw.contains("wrote the report"));
        assertTrue(raw.startsWith("WIG1"));

        // A new phone: nothing there, counter consent not given yet
        db.clearAll();
        app.getSharedPreferences("pulse_prefs", 0).edit().clear().commit();
        app.getSharedPreferences("scroll_counts", 0).edit().clear().commit();
        app.getSharedPreferences("backup", 0).edit().clear().commit();
        String other = Backup.phrase(app);
        assertFalse(other.equals(phrase));
        try { Backup.open(file, other); throw new AssertionError("wrong words opened it"); }
        catch (Backup.BadPhrase e) { assertTrue(e.getMessage().contains("don't open this backup")); }
        try { Backup.open("hello".getBytes(), phrase); throw new AssertionError("not a backup"); }
        catch (Backup.BadFile e) { assertTrue(e.getMessage().contains("isn't a")); }

        Backup.Contents c = Backup.open(file, phrase);
        assertEquals(2, c.checkIns);
        assertEquals(T, c.made);
        Backup.apply(app, c, phrase);
        List<Db.Entry> all = db.all();
        assertEquals(2, all.size());
        boolean found = false;
        for (Db.Entry e : all) {
            if ("wrote the report".equals(e.remark)) { found = true; assertEquals(4, e.rating); assertEquals(Db.DONE, e.status); }
            else assertEquals("an old open prompt comes back as missed", Db.MISSED, e.status);
        }
        assertTrue(found);
        assertEquals(30, new Prefs(app).interval());
        assertTrue(new Prefs(app).setupDone());
        assertEquals(5, ScrollCount.reels(app, T));
        assertEquals(100, ScrollCount.limit(app));
        assertFalse("the counter asks again on the new phone", ScrollCount.consented(app));
        assertEquals("the next backup uses the same words", phrase, Backup.phrase(app));
        assertTrue("Pro isn't in the file", Pro.active(app));
    }

    @Test public void backupScreenShowsTheWordsAndRestoreUnlocksTheFile() throws Exception {
        freshBackupState();
        new Prefs(app).setSetupDone(true);
        long id = Db.get(app).insertPending(T, T - 900_000);
        Db.get(app).answer(id, 5, "gym");
        Activity b = Robolectric.buildActivity(BackupActivity.class, BackupActivity.intent(app, BackupActivity.MODE_BACKUP)).setup().get();
        String phrase = Backup.phrase(app);
        List<String> t = texts(root(b));
        for (String w : phrase.split(" ")) assertTrue(w, t.contains(w));
        assertTrue(t.toString(), t.contains("I wrote them down, save the file"));
        assertTrue((b.getWindow().getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0);
        find(root(b), "I wrote them down, save the file").performClick();
        android.content.Intent save = shadowOf(b).getNextStartedActivity();
        assertEquals(android.content.Intent.ACTION_CREATE_DOCUMENT, save.getAction());
        assertTrue(save.getStringExtra(android.content.Intent.EXTRA_TITLE).endsWith(".wig"));

        byte[] file = Backup.make(app, phrase, T);
        Db.get(app).clearAll();
        BackupActivity r = Robolectric.buildActivity(BackupActivity.class, BackupActivity.intent(app, BackupActivity.MODE_RESTORE)).setup().get();
        assertTrue(texts(root(r)).contains("Choose backup file"));
        r.pickedForTest(file);
        android.widget.EditText in = null;
        for (View v : allViews(root(r))) if (v instanceof android.widget.EditText) in = (android.widget.EditText) v;
        assertNotNull(in);
        in.setText("abandon ability able");
        find(root(r), "Unlock backup").performClick();
        assertTrue(texts(root(r)).toString(), texts(root(r)).contains("That's 3 words. The phrase has 12."));
        in.setText(phrase);
        find(root(r), "Unlock backup").performClick();
        t = texts(root(r));
        assertTrue(t.toString(), t.contains("1 check-in, with scroll counts and settings"));
        find(root(r), "Restore this backup").performClick();
        t = texts(root(r));
        assertTrue(t.toString(), t.contains("Every check-in, count and setting is on this phone now."));
        assertEquals(1, Db.get(app).all().size());
        assertEquals("gym", Db.get(app).all().get(0).remark);
    }

    @Test public void settingsAndWelcomeOfferBackup() {
        freshBackupState();
        Activity w = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertTrue(texts(root(w)).toString(), texts(root(w)).contains("New phone? Restore from a backup"));
        assertTrue(texts(root(w)).contains("No account. Everything stays on your phone."));
        new Prefs(app).setSetupDone(true);
        Activity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        click(root(a), "Settings");
        List<String> t = texts(root(a));
        assertTrue(t.toString(), t.contains("Back up to a file"));
        assertTrue(t.contains("Restore from a backup"));
        assertTrue(t.contains("Everything stays on this phone. No account, no servers, no ads. Payments go through Google Play."));
        find(root(a), "Back up to a file").performClick();
        assertEquals(BackupActivity.MODE_BACKUP, shadowOf(a).getNextStartedActivity().getStringExtra(BackupActivity.EXTRA_MODE));
    }

    private static List<View> allViews(View v) {
        List<View> out = new ArrayList<>();
        out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) out.addAll(allViews(((ViewGroup) v).getChildAt(i)));
        return out;
    }

    @Test public void onlyPurchasesSignedByGooglePlayTurnOnPro() throws Exception {
        java.security.KeyPairGenerator g = java.security.KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        java.security.KeyPair play = g.generateKeyPair(), fake = g.generateKeyPair();
        String key = java.util.Base64.getEncoder().encodeToString(play.getPublic().getEncoded());
        String json = "{\"packageName\":\"com.selfcheck.pulse\",\"productIds\":[\"pro\"],\"purchaseState\":0}";
        assertTrue(Verify.purchase(key, json, sign(play, json), "com.selfcheck.pulse"));
        assertFalse("signed by someone else", Verify.purchase(key, json, sign(fake, json), "com.selfcheck.pulse"));
        assertFalse("no signature", Verify.purchase(key, json, "", "com.selfcheck.pulse"));
        String edited = json.replace("pro", "pro\",\"x");
        assertFalse("changed after signing", Verify.purchase(key, edited, sign(play, json), "com.selfcheck.pulse"));
        String other = "{\"packageName\":\"com.other.app\",\"productIds\":[\"pro\"]}";
        assertFalse("another app's purchase", Verify.purchase(key, other, sign(play, other), "com.selfcheck.pulse"));
        String coins = "{\"packageName\":\"com.selfcheck.pulse\",\"productIds\":[\"coins\"]}";
        assertFalse("another product", Verify.purchase(key, coins, sign(play, coins), "com.selfcheck.pulse"));
    }

    private static String sign(java.security.KeyPair k, String json) throws Exception {
        java.security.Signature s = java.security.Signature.getInstance("SHA1withRSA");
        s.initSign(k.getPrivate());
        s.update(json.getBytes("UTF-8"));
        return java.util.Base64.getEncoder().encodeToString(s.sign());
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
