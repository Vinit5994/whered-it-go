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
 * Counts Instagram Reels and YouTube Shorts scrolled each day. Everything stays on the phone.
 *
 * The count is an estimate: it adds one each time the full-screen Reels or Shorts player moves on to
 * a new video. Instagram and YouTube can rename their screens in an update, which would stop the count
 * until the names below are updated.
 */
public final class ScrollCount {
    private ScrollCount() {}

    public static final String INSTAGRAM = "com.instagram.android";
    public static final String YOUTUBE = "com.google.android.youtube";

    public static final int NONE = 0, REEL = 1, SHORT = 2;

    /**
     * Instagram calls Reels "clips" inside the app ("reel" there means a story, so it is left out).
     * YouTube calls Shorts "reel" or "shorts".
     */
    static final String[] IG_KEYS = {"clips_viewer", "clips_tab", "clips_swipe", "clips_video"};
    static final String[] YT_KEYS = {"reel_recycler", "reel_player", "reel_watch", "reel_time_bar", "shorts_"};

    /** Which feed a scroll belongs to, from the view names of the scrolled view and its parents. */
    static int kind(String pkg, List<String> viewIds) {
        String[] keys = INSTAGRAM.equals(pkg) ? IG_KEYS : YOUTUBE.equals(pkg) ? YT_KEYS : null;
        if (keys == null || viewIds == null) return NONE;
        for (String id : viewIds) {
            if (id == null) continue;
            String s = id.toLowerCase(Locale.US);
            for (String k : keys) if (s.contains(k)) return INSTAGRAM.equals(pkg) ? REEL : SHORT;
        }
        return NONE;
    }

    /** Turns a stream of scroll events into "moved on to a new video" counts. One per app. */
    static final class Tracker {
        static final long BURST_GAP_MS = 650;      // a new swipe starts after this much quiet
        static final long FRESH_AFTER_MS = 10 * 60_000L;

        private int lastKind = NONE;
        private int maxIndex = -1;
        private long lastEventAt = 0;

        /** A different screen was opened: start over without counting. */
        void reset() { lastKind = NONE; maxIndex = -1; lastEventAt = 0; }

        /**
         * @param kind REEL or SHORT
         * @param index position of the video on screen, or -1 if the app doesn't say
         * @return true when this scroll reached a video not counted before
         */
        boolean onScroll(int kind, int index, long now) {
            if (kind == NONE) return false;
            boolean fresh = kind != lastKind || now - lastEventAt > FRESH_AFTER_MS;
            long gap = now - lastEventAt;
            lastEventAt = now;
            lastKind = kind;
            if (index >= 0) {
                if (fresh || maxIndex < 0) { maxIndex = index; return false; }
                if (index > maxIndex) { maxIndex = index; return true; }
                return false; // scrolling back to one already seen
            }
            // No position given: count the start of each swipe.
            maxIndex = -1;
            return fresh || gap > BURST_GAP_MS;
        }
    }

    // ---------------- storage ----------------

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("scroll_counts", Context.MODE_PRIVATE);
    }

    static String dayKey(long ms) { return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date(ms)); }

    public static int reels(Context c, long dayMs) { return sp(c).getInt("r" + dayKey(dayMs), 0); }
    public static int shorts(Context c, long dayMs) { return sp(c).getInt("s" + dayKey(dayMs), 0); }

    static void add(Context c, int kind, long now) {
        if (kind == NONE) return;
        String key = (kind == REEL ? "r" : "s") + dayKey(now);
        SharedPreferences s = sp(c);
        s.edit().putInt(key, s.getInt(key, 0) + 1).apply();
    }

    /** Show the count when Instagram opens. */
    public static boolean popupOn(Context c) { return sp(c).getBoolean("popup_on_open", true); }
    public static void setPopupOn(Context c, boolean v) { sp(c).edit().putBoolean("popup_on_open", v).apply(); }

    static long lastInstagramAt(Context c) { return sp(c).getLong("ig_last", 0); }
    static void setLastInstagramAt(Context c, long v) { sp(c).edit().putLong("ig_last", v).apply(); }

    /** Instagram counts as "just opened" after this long without any sign of it. */
    static final long OPEN_GAP_MS = 2 * 60_000L;

    static boolean justOpened(long lastSeen, long now) { return lastSeen <= 0 || now - lastSeen > OPEN_GAP_MS; }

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

    /** "23 reels" / "1 reel". */
    static String reelsText(int n) { return n + (n == 1 ? " reel" : " reels"); }
    static String shortsText(int n) { return n + (n == 1 ? " Short" : " Shorts"); }
}
