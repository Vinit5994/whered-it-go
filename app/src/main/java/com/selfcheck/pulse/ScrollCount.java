package com.selfcheck.pulse;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.text.TextUtils;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Counts what you scroll each day: Instagram Reels, posts and stories, YouTube Shorts, Snapchat
 * Spotlight and stories, Pinterest pins, and X posts and videos. Everything stays on the phone.
 *
 * Every count is an estimate. It adds one each time a feed moves on to a new item, judged from the
 * names of the scrolling screens. The apps can rename those screens in an update, which would stop a
 * count until the names below are updated. "What it sees" in Settings shows the names it meets.
 */
public final class ScrollCount {
    private ScrollCount() {}

    public static final String INSTAGRAM = "com.instagram.android";
    public static final String YOUTUBE = "com.google.android.youtube";
    public static final String SNAPCHAT = "com.snapchat.android";
    public static final String PINTEREST = "com.pinterest";
    public static final String X = "com.twitter.android";

    public static final int NONE = 0, REEL = 1, SHORT = 2, POST = 3, STORY = 4, SPOTLIGHT = 5, SNAP_STORY = 6, PIN = 7, X_POST = 8, X_VIDEO = 9;
    private static final String KEY = "?rsptlnixv";

    /** One app the counter can watch, with what it counts there. */
    public static final class App {
        public final String pkg, name, letter;
        public final int color, letterColor;
        public final int[] kinds;
        App(String pkg, String name, String letter, int color, int letterColor, int... kinds) {
            this.pkg = pkg; this.name = name; this.letter = letter; this.color = color; this.letterColor = letterColor; this.kinds = kinds;
        }
        /** "Reels, posts and stories". */
        public String what() {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < kinds.length; i++) {
                if (i > 0) sb.append(i == kinds.length - 1 ? " and " : ", ");
                String w = word(kinds[i], 2);
                sb.append(i == 0 ? Character.toUpperCase(w.charAt(0)) + w.substring(1) : w);
            }
            return sb.toString();
        }
    }

    public static final App[] APPS = {
            new App(INSTAGRAM, "Instagram", "I", 0xFFD62976, 0xFFFFFFFF, REEL, POST, STORY),
            new App(YOUTUBE, "YouTube", "Y", 0xFFE62117, 0xFFFFFFFF, SHORT),
            new App(SNAPCHAT, "Snapchat", "S", 0xFFFFE400, 0xFF111111, SPOTLIGHT, SNAP_STORY),
            new App(PINTEREST, "Pinterest", "P", 0xFFBD081C, 0xFFFFFFFF, PIN),
            new App(X, "X", "X", 0xFF14171A, 0xFFFFFFFF, X_POST, X_VIDEO),
    };

    public static App app(String pkg) {
        for (App a : APPS) if (a.pkg.equals(pkg)) return a;
        return null;
    }

    // ---------------- telling the feeds apart ----------------

    /** Instagram calls Reels "clips" inside the app, and stories "reel". */
    static final String[] IG_REEL = {"clips_viewer", "clips_tab", "clips_swipe", "clips_video"};
    static final String[] IG_STORY = {"reel_viewer", "reel_pager", "story_viewer", "stories_viewer"};
    static final String[] IG_POST = {"feed", ":id/list"};
    /** Lists inside the apps that are not something you watch: chats, comments, search, settings. */
    static final String[] NOT_WATCHING = {"direct", "thread", "inbox", "comment", "search", "explore", "profile",
            "setting", "message", "tray", "chat", "conversation", "notification", "newsfeed", "keyboard", "picker", "camera"};
    static final String[] YT_SHORT = {"reel_recycler", "reel_player", "reel_watch", "reel_time_bar", "shorts_"};
    static final String[] SNAP_SPOT = {"spotlight"};
    static final String[] SNAP_STORIES = {"opera", "story_viewer", "story_player", "playback"};
    /** X's full-screen video player, swiped one video at a time. */
    static final String[] X_VIDEOS = {"immersive", "video_player", "media_viewer", "fullscreen"};

    /** Which feed a scroll belongs to, from the view names of the scrolled view and its parents. */
    static int kind(String pkg, List<String> viewIds) {
        if (pkg == null || viewIds == null) return NONE;
        if (INSTAGRAM.equals(pkg)) {
            if (any(viewIds, IG_REEL)) return REEL;
            if (any(viewIds, IG_STORY)) return STORY;
            if (any(viewIds, NOT_WATCHING)) return NONE;
            if (any(viewIds, IG_POST)) return POST;
            return NONE;
        }
        if (YOUTUBE.equals(pkg)) return any(viewIds, YT_SHORT) ? SHORT : NONE;
        if (SNAPCHAT.equals(pkg)) {
            if (any(viewIds, SNAP_SPOT)) return SPOTLIGHT;
            if (any(viewIds, SNAP_STORIES)) return SNAP_STORY;
            return NONE;
        }
        if (PINTEREST.equals(pkg)) {
            if (any(viewIds, NOT_WATCHING)) return NONE;
            for (String id : viewIds) if (id != null) return PIN;
            return NONE;
        }
        if (X.equals(pkg)) {
            if (any(viewIds, X_VIDEOS)) return X_VIDEO;
            if (any(viewIds, NOT_WATCHING)) return NONE;
            for (String id : viewIds) if (id != null) return X_POST;
            return NONE;
        }
        return NONE;
    }

    private static boolean any(List<String> ids, String[] keys) {
        for (String id : ids) {
            if (id == null) continue;
            String s = id.toLowerCase(Locale.US);
            for (String k : keys) if (s.contains(k)) return true;
        }
        return false;
    }

    /** Full-screen feeds that move one item per swipe. The rest are lists that can pass many at once. */
    static boolean onePerSwipe(int kind) { return kind == REEL || kind == SHORT || kind == STORY || kind == SPOTLIGHT || kind == SNAP_STORY || kind == X_VIDEO; }

    /** Long feeds of posts, counted by how far they move: Instagram's home feed and X's timeline. */
    static boolean byDistance(int kind) { return kind == POST || kind == X_POST; }

    /** Turns a stream of scroll events into "moved on to new items" counts. One per app. */
    static final class Tracker {
        static final long BURST_GAP_MS = 650;      // a new swipe starts after this much quiet
        static final long FRESH_AFTER_MS = 10 * 60_000L;
        static final int MAX_PER_EVENT = 12;       // a jump bigger than this is a reload, not scrolling
        /** No scroll distance in the event (older Android, or the app didn't say). */
        static final int NO_DELTA = Integer.MIN_VALUE;
        /** One feed post (photo, buttons and caption) fills about this much of the feed's height. */
        static final float POST_SHARE = 0.8f;
        static final int DEFAULT_VIEWPORT = 1800;

        private int lastKind = NONE;
        private int maxIndex = -1;
        private long lastEventAt = 0;
        // Feed posts: how far down the feed has gone, the furthest point reached, and the part of a post not yet counted.
        private float pos, maxPos, part;

        /** A different screen was opened: start over without counting. */
        void reset() { lastKind = NONE; maxIndex = -1; lastEventAt = 0; pos = 0; maxPos = 0; part = 0; }

        int onScroll(int kind, int index, long now) { return onScroll(kind, index, -1, NO_DELTA, 0, now); }

        /**
         * @param kind what is scrolling
         * @param index position of the first item on screen, or -1 if the app doesn't say
         * @param rows how many list rows are on screen, or -1 if the app doesn't say
         * @param deltaY pixels the list moved down since the last event (negative is up), or NO_DELTA
         * @param viewport the list's height in pixels, or 0 if unknown
         * @return how many new items this scroll reached (0 when none)
         */
        int onScroll(int kind, int index, int rows, int deltaY, int viewport, long now) {
            if (kind == NONE) return 0;
            boolean fresh = kind != lastKind || now - lastEventAt > FRESH_AFTER_MS;
            long gap = now - lastEventAt;
            lastEventAt = now;
            lastKind = kind;
            if (byDistance(kind)) return feedPosts(fresh, gap, index, rows, deltaY, viewport);
            if (index >= 0) {
                if (fresh || maxIndex < 0) { maxIndex = index; return 0; }
                if (index <= maxIndex) return 0; // scrolling back to one already seen
                int n = index - maxIndex;
                maxIndex = index;
                if (onePerSwipe(kind)) return 1;
                return n > MAX_PER_EVENT ? 1 : n;
            }
            // No position given: count the start of each swipe.
            maxIndex = -1;
            return fresh || gap > BURST_GAP_MS ? 1 : 0;
        }

        /**
         * The home feed is one long list where each post is several rows (name, photo, buttons, likes,
         * caption), and a photo carousel scrolls sideways inside it. Counting rows made one flick add
         * 10 to 20. So posts are counted by how far down the feed moved: about one post per 80% of
         * the feed's height, and only past the furthest point already reached.
         */
        private int feedPosts(boolean fresh, long gap, int index, int rows, int deltaY, int viewport) {
            float post = (viewport > 0 ? viewport : DEFAULT_VIEWPORT) * POST_SHARE;
            if (fresh) { pos = 0; maxPos = 0; part = 0; maxIndex = -1; }
            if (deltaY != NO_DELTA) {
                if (Math.abs(deltaY) > post * 40) return 0; // a jump this big is a reload or a jump to the top
                pos += deltaY;
                if (pos <= maxPos) return 0;            // sideways in a carousel, or back over posts already seen
                part += (pos - maxPos) / post;
                maxPos = pos;
            } else if (index >= 0 && rows > 0) {
                if (maxIndex < 0) { maxIndex = index; return 0; }
                if (index <= maxIndex) return 0;
                // A screenful of rows is about 1 / POST_SHARE posts.
                part += Math.min(index - maxIndex, rows * 6) / (float) rows / POST_SHARE;
                maxIndex = index;
            } else {
                // Nothing to measure by: one per flick.
                return fresh || gap > BURST_GAP_MS ? 1 : 0;
            }
            int n = (int) part;
            part -= n;
            return n;
        }
    }

    // ---------------- storage ----------------

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("scroll_counts", Context.MODE_PRIVATE);
    }

    static String dayKey(long ms) { return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date(ms)); }

    public static int count(Context c, int kind, long dayMs) {
        if (kind <= NONE || kind >= KEY.length()) return 0;
        return sp(c).getInt(KEY.charAt(kind) + dayKey(dayMs), 0);
    }

    public static int reels(Context c, long dayMs) { return count(c, REEL, dayMs); }
    public static int shorts(Context c, long dayMs) { return count(c, SHORT, dayMs); }

    /** What the plan counts in that app that day (Free: only Instagram Reels). */
    public static int appTotal(Context c, App a, long dayMs) {
        int n = 0;
        for (int k : a.kinds) if (Pro.countsKind(c, k)) n += count(c, k, dayMs);
        return n;
    }

    /** Everything scrolled that day, across the apps that are switched on. */
    public static int total(Context c, long dayMs) {
        int n = 0;
        for (App a : APPS) if (counted(c, a.pkg)) n += appTotal(c, a, dayMs);
        return n;
    }

    static void add(Context c, int kind, long now) { add(c, kind, 1, now); }

    static void add(Context c, int kind, int n, long now) {
        if (kind <= NONE || kind >= KEY.length() || n <= 0) return;
        String key = KEY.charAt(kind) + dayKey(now);
        SharedPreferences s = sp(c);
        s.edit().putInt(key, s.getInt(key, 0) + n).apply();
        Widget.refresh(c);
    }

    /** The Scroll part as a whole (off means nothing is counted or shown). */
    public static boolean tracking(Context c) { return sp(c).getBoolean("scroll_on", true); }
    public static void setTracking(Context c, boolean v) { sp(c).edit().putBoolean("scroll_on", v).apply(); Widget.refresh(c); }

    /** The person agreed to the screen that says what the counter reads, before Accessibility settings. */
    public static boolean consented(Context c) { return sp(c).getBoolean("a11y_consent", false); }
    public static void setConsented(Context c, boolean v) { sp(c).edit().putBoolean("a11y_consent", v).apply(); }

    /** Their own guess at setup: reels a day and phone hours a day (0 when not answered). */
    public static int guessReels(Context c) { return sp(c).getInt("guess_reels", 0); }
    public static float guessHours(Context c) { return sp(c).getFloat("guess_hours", 0f); }
    public static void setGuess(Context c, int reels, float hours) {
        sp(c).edit().putInt("guess_reels", reels).putFloat("guess_hours", hours).apply();
    }

    public static boolean appOn(Context c, String pkg) { return sp(c).getBoolean("app_" + pkg, true); }
    public static void setAppOn(Context c, String pkg, boolean v) { sp(c).edit().putBoolean("app_" + pkg, v).apply(); Widget.refresh(c); }

    /** Switched on and part of their plan (Free counts Instagram's Reels, Pro all five apps). */
    public static boolean counted(Context c, String pkg) { return appOn(c, pkg) && Pro.counts(c, pkg); }

    /** Names of the apps switched on, e.g. "Instagram, YouTube and Pinterest". */
    public static String appsOnText(Context c) {
        StringBuilder sb = new StringBuilder();
        int on = 0, seen = 0;
        for (App a : APPS) if (counted(c, a.pkg)) on++;
        for (App a : APPS) {
            if (!counted(c, a.pkg)) continue;
            seen++;
            if (seen > 1) sb.append(seen == on ? " and " : ", ");
            sb.append(a.name);
        }
        return on == 0 ? "No apps picked" : sb.toString();
    }

    /** Hard lock: a daily limit on everything scrolled. At the limit the feeds close until midnight. 0 is off. */
    static final int[] LIMITS = {0, 25, 50, 100, 150, 200, 300};
    public static int limit(Context c) { return sp(c).getInt("daily_limit", 0); }
    public static void setLimit(Context c, int v) { sp(c).edit().putInt("daily_limit", Math.max(0, v)).apply(); Widget.refresh(c); }

    /** At or past today's limit, so the feeds are locked. */
    public static boolean locked(Context c, long now) {
        int l = limit(c);
        return l > 0 && Pro.active(c) && total(c, now) >= l;
    }

    /**
     * While locked, the limit can come down but not go up or off until tomorrow. Otherwise the lock
     * would be one tap away from gone.
     */
    public static boolean canSetLimit(Context c, int v, long now) {
        if (!locked(c, now)) return true;
        return v > 0 && v <= limit(c);
    }

    /** "Off" or "50 a day". */
    static String limitText(int v) { return v <= 0 ? "Off" : v + " a day"; }

    /** Show the count when one of the apps opens. */
    public static boolean popupOn(Context c) { return sp(c).getBoolean("popup_on_open", true); }
    public static void setPopupOn(Context c, boolean v) { sp(c).edit().putBoolean("popup_on_open", v).apply(); }

    static long lastSeen(Context c, String pkg) { return sp(c).getLong("last_" + pkg, 0); }
    static void setLastSeen(Context c, String pkg, long v) { sp(c).edit().putLong("last_" + pkg, v).apply(); }

    /** An app counts as "just opened" after this long without any sign of it. */
    static final long OPEN_GAP_MS = 2 * 60_000L;

    static boolean justOpened(long lastSeen, long now) { return lastSeen <= 0 || now - lastSeen > OPEN_GAP_MS; }

    /** The screen names last met in each app, so a count stuck at 0 can be checked. */
    static String lastIds(Context c, String pkg) { return sp(c).getString("ids_" + pkg, ""); }
    static void setLastIds(Context c, String pkg, String v) { sp(c).edit().putString("ids_" + pkg, v).apply(); }

    /** True when the counting service is switched on in Accessibility settings. */
    public static boolean serviceOn(Context c) {
        String list;
        try {
            list = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        } catch (RuntimeException e) { return false; }
        if (TextUtils.isEmpty(list)) return false;
        ComponentName me = new ComponentName(c, ScrollWatch.class);
        for (String s : list.split(":")) {
            ComponentName cn = ComponentName.unflattenFromString(s);
            if (me.equals(cn)) return true;
        }
        return false;
    }

    /** "reel" / "reels", "story" / "stories" and so on. */
    static String word(int kind, int n) {
        boolean one = n == 1;
        switch (kind) {
            case REEL: return one ? "reel" : "reels";
            case SHORT: return one ? "Short" : "Shorts";
            case POST: case X_POST: return one ? "post" : "posts";
            case X_VIDEO: return one ? "video" : "videos";
            case STORY: case SNAP_STORY: return one ? "story" : "stories";
            case SPOTLIGHT: return one ? "Spotlight video" : "Spotlight videos";
            case PIN: return one ? "pin" : "pins";
            default: return "";
        }
    }

    static String text(int kind, int n) { return n + " " + word(kind, n); }

    /** "23 reels" / "1 reel". */
    static String reelsText(int n) { return text(REEL, n); }
    static String shortsText(int n) { return text(SHORT, n); }

    /** "23 reels, 18 posts and 4 stories" for one app, leaving out zeros ("Nothing yet" when all are 0). */
    /** A day's count of one kind if their plan counts it, otherwise 0 (kept, just not shown). */
    static int shown(Context c, int kind, long dayMs) { return Pro.countsKind(c, kind) ? count(c, kind, dayMs) : 0; }

    static String breakdown(Context c, App a, long dayMs) {
        StringBuilder sb = new StringBuilder();
        int parts = 0, nonZero = 0;
        for (int k : a.kinds) if (shown(c, k, dayMs) > 0) nonZero++;
        for (int k : a.kinds) {
            int n = shown(c, k, dayMs);
            if (n == 0) continue;
            parts++;
            if (parts > 1) sb.append(parts == nonZero ? " and " : ", ");
            sb.append(text(k, n));
        }
        return nonZero == 0 ? "Nothing yet" : sb.toString();
    }
}
