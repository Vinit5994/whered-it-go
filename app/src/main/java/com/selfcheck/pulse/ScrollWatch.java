package com.selfcheck.pulse;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Watches only Instagram, YouTube, Snapchat, Pinterest and X (set in res/xml/scroll_watch.xml). It reads
 * which screen is scrolling, never what is on it, counts each new reel, post, story, Short, pin or video, and
 * shows today's count for a few seconds when one of those apps opens. Nothing leaves the phone.
 */
public class ScrollWatch extends AccessibilityService {
    private final Map<String, ScrollCount.Tracker> trackers = new HashMap<>();
    private final Map<String, Long> lastSeen = new HashMap<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private View shown;

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getPackageName() == null) return;
        int type = e.getEventType();
        long now = System.currentTimeMillis();
        if (type != AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            handle(e.getPackageName().toString(), type, null, -1, now);
            return;
        }
        int[] height = new int[1];
        List<String> ids = viewIds(e, height);
        int from = e.getFromIndex(), to = e.getToIndex();
        int rows = from >= 0 && to >= from ? to - from + 1 : -1;
        int deltaY = ScrollCount.Tracker.NO_DELTA;
        if (Build.VERSION.SDK_INT >= 28) {
            int d = e.getScrollDeltaY();
            if (d != -1) deltaY = d; // -1 is Android's "not set"
        }
        handle(e.getPackageName().toString(), type, ids, from, rows, deltaY, height[0], now);
    }

    void handle(String pkg, int type, List<String> ids, int index, long now) {
        handle(pkg, type, ids, index, -1, ScrollCount.Tracker.NO_DELTA, 0, now);
    }

    /** Everything the service does with one event (kept apart from AccessibilityEvent so it can be tested). */
    void handle(String pkg, int type, List<String> ids, int index, int rows, int deltaY, int viewport, long now) {
        ScrollCount.App app = ScrollCount.app(pkg);
        if (app == null || !ScrollCount.tracking(this) || !ScrollCount.counted(this, pkg)) return;
        Long seen = lastSeen.get(pkg);
        long last = seen != null ? seen : ScrollCount.lastSeen(this, pkg);
        if (ScrollCount.justOpened(last, now) && ScrollCount.popupOn(this)) showCount(now);
        if (now - last > 30_000L) ScrollCount.setLastSeen(this, pkg, now);
        lastSeen.put(pkg, now);

        ScrollCount.Tracker t = trackers.get(pkg);
        if (t == null) { t = new ScrollCount.Tracker(); trackers.put(pkg, t); }
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            t.reset();
        } else if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            int kind = ScrollCount.kind(pkg, ids);
            if (!Pro.countsKind(this, kind)) kind = ScrollCount.NONE; // Free counts Reels only
            if (kind != ScrollCount.NONE && ScrollCount.locked(this, now)) {
                lockOut(pkg, now);
                return;
            }
            int n = t.onScroll(kind, index, rows, deltaY, viewport, now);
            ScrollCount.add(this, kind, n, now);
            remember(pkg, ids, kind);
            if (n > 0 && ScrollCount.locked(this, now)) lockOut(pkg, now);
        }
    }

    private long lockedAt;

    /**
     * Hard lock: today's limit is reached and a feed moved, so go to the home screen and say why.
     * Only feeds trigger it, so messages and search still work.
     */
    void lockOut(String pkg, long now) {
        if (now - lockedAt < 1500) return; // one feed sends a burst of scroll events
        lockedAt = now;
        t(pkg).reset();
        performGlobalAction(GLOBAL_ACTION_HOME);
        try {
            startActivity(LockActivity.intent(this, pkg));
        } catch (RuntimeException ignored) {}
    }

    private ScrollCount.Tracker t(String pkg) {
        ScrollCount.Tracker t = trackers.get(pkg);
        if (t == null) { t = new ScrollCount.Tracker(); trackers.put(pkg, t); }
        return t;
    }

    private final Map<String, String> lastIds = new HashMap<>();

    /** Keeps the newest screen names seen in each app, for "What it sees" in Settings. */
    private void remember(String pkg, List<String> ids, int kind) {
        if (ids == null) return;
        StringBuilder sb = new StringBuilder();
        for (String id : ids) {
            if (id == null) continue;
            String s = id.substring(id.indexOf('/') + 1);
            if (sb.indexOf(s) >= 0) continue;
            if (sb.length() > 0) sb.append(" < ");
            sb.append(s);
            if (sb.length() > 120) break;
        }
        String line = (kind == ScrollCount.NONE ? "not counted: " : "counted as " + ScrollCount.word(kind, 2) + ": ")
                + (sb.length() == 0 ? "no screen names" : sb.toString());
        if (line.equals(lastIds.get(pkg))) return;
        lastIds.put(pkg, line);
        ScrollCount.setLastIds(this, pkg, line);
    }

    /** The card on screen right now, if any (for tests). */
    View shownForTests() { return shown; }

    /** View names of the scrolled view and a few of its parents, e.g. "com.instagram.android:id/clips_viewer_view_pager". */
    private static List<String> viewIds(AccessibilityEvent e, int[] height) {
        List<String> ids = new ArrayList<>();
        AccessibilityNodeInfo n = e.getSource();
        if (n != null) {
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            height[0] = Math.max(0, r.height());
        }
        for (int i = 0; n != null && i < 8; i++) {
            ids.add(n.getViewIdResourceName());
            AccessibilityNodeInfo parent = n.getParent();
            try { n.recycle(); } catch (RuntimeException ignored) {}
            n = parent;
        }
        if (n != null) try { n.recycle(); } catch (RuntimeException ignored) {}
        return ids;
    }

    @Override public void onInterrupt() {}

    @Override public void onDestroy() {
        hide();
        super.onDestroy();
    }

    private void showCount(final long now) {
        main.post(new Runnable() {
            @Override public void run() {
                hide();
                final View card = card(ScrollWatch.this, now);
                WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
                WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT);
                lp.gravity = Gravity.TOP;
                lp.y = Ui.dp(ScrollWatch.this, 44);
                try {
                    wm.addView(card, lp);
                } catch (RuntimeException ex) {
                    return;
                }
                shown = card;
                card.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { hide(); }
                });
                if (Ui.motion()) {
                    card.setAlpha(0f);
                    card.setTranslationY(-Ui.dp(ScrollWatch.this, 24));
                    card.animate().alpha(1f).translationY(0).setDuration(320).setInterpolator(Ui.EASE).start();
                }
                main.postDelayed(new Runnable() {
                    @Override public void run() { if (shown == card) hide(); }
                }, 4500);
            }
        });
    }

    private void hide() {
        if (shown == null) return;
        try {
            ((WindowManager) getSystemService(Context.WINDOW_SERVICE)).removeView(shown);
        } catch (RuntimeException ignored) {}
        shown = null;
    }

    /** The small card shown at the top of an app when it opens: today's total and the biggest parts of it. */
    static View card(Context c, long now) {
        Ui.init(c);
        LinearLayout outer = Ui.vbox(c);
        int m = Ui.dp(c, 16);
        outer.setPadding(m, 0, m, 0);
        LinearLayout card = Ui.hbox(c);
        // A thin light edge so it stands out on a black video screen.
        card.setBackground(Ui.roundStroke(Ui.SURFACE, Ui.dp(c, 22), Ui.dp(c, 1), Ui.STROKE));
        card.setPadding(Ui.dp(c, 18), Ui.dp(c, 14), Ui.dp(c, 18), Ui.dp(c, 14));
        card.setElevation(Ui.dp(c, 8));
        View dot = new View(c);
        dot.setBackground(Ui.gradient(Ui.SCROLL, Ui.SCROLL_2, Ui.dp(c, 5)));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.dp(c, 10), Ui.dp(c, 10));
        dl.rightMargin = Ui.dp(c, 14);
        card.addView(dot, dl);
        LinearLayout texts = Ui.vbox(c);
        texts.addView(Ui.text(c, Ui.APP_NAME, 12, Ui.DARK_SUB, Ui.MEDIUM));
        int total = ScrollCount.total(c, now);
        String big = total == 0 ? "Nothing scrolled yet today" : total + " scrolled today";
        texts.addView(Ui.title(c, big, 24, Ui.INK));
        String parts = topParts(c, now, 3);
        if (parts.length() > 0) texts.addView(Ui.text(c, parts, 14, Ui.DARK_SOFT, Ui.REGULAR));
        card.addView(texts, Ui.weight(1));
        card.setContentDescription(big + (parts.length() > 0 ? ". " + parts : ""));
        outer.addView(card, Ui.lp(-1, -2));
        return outer;
    }

    /** "23 reels, 12 Shorts, 6 pins": the biggest counts today, largest first. */
    static String topParts(Context c, long now, int max) {
        List<int[]> all = new ArrayList<>();
        for (ScrollCount.App a : ScrollCount.APPS) {
            if (!ScrollCount.counted(c, a.pkg)) continue;
            for (int k : a.kinds) {
                int n = ScrollCount.shown(c, k, now);
                if (n > 0) all.add(new int[]{k, n});
            }
        }
        java.util.Collections.sort(all, new java.util.Comparator<int[]>() {
            @Override public int compare(int[] x, int[] y) { return y[1] - x[1]; }
        });
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < all.size() && i < max; i++) {
            if (i > 0) sb.append(", ");
            int k = all.get(i)[0];
            String w = ScrollCount.text(k, all.get(i)[1]);
            if (k == ScrollCount.SNAP_STORY) w += " on Snapchat";
            if (k == ScrollCount.X_POST || k == ScrollCount.X_VIDEO) w += " on X";
            sb.append(w);
        }
        return sb.toString();
    }
}
