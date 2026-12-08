package com.selfcheck.pulse;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.PixelFormat;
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
import java.util.List;

/**
 * Watches only Instagram and YouTube (set in res/xml/scroll_watch.xml). It reads which screen is
 * scrolling, never what is on it, counts each new Reel or Short, and shows today's count for a few
 * seconds when Instagram opens. Nothing leaves the phone.
 */
public class ScrollWatch extends AccessibilityService {
    private final ScrollCount.Tracker ig = new ScrollCount.Tracker();
    private final ScrollCount.Tracker yt = new ScrollCount.Tracker();
    private final Handler main = new Handler(Looper.getMainLooper());
    private long lastInstagramAt;
    private View shown;

    @Override protected void onServiceConnected() {
        lastInstagramAt = ScrollCount.lastInstagramAt(this);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getPackageName() == null) return;
        int type = e.getEventType();
        handle(e.getPackageName().toString(), type,
                type == AccessibilityEvent.TYPE_VIEW_SCROLLED ? viewIds(e) : null, e.getFromIndex(), System.currentTimeMillis());
    }

    /** Everything the service does with one event (kept apart from AccessibilityEvent so it can be tested). */
    void handle(String pkg, int type, List<String> ids, int index, long now) {
        boolean isIg = ScrollCount.INSTAGRAM.equals(pkg);
        if (isIg) {
            if (ScrollCount.justOpened(lastInstagramAt, now) && ScrollCount.popupOn(this)) showCount(now);
            if (now - lastInstagramAt > 30_000L) ScrollCount.setLastInstagramAt(this, now);
            lastInstagramAt = now;
        }
        ScrollCount.Tracker t = isIg ? ig : ScrollCount.YOUTUBE.equals(pkg) ? yt : null;
        if (t == null) return;
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            t.reset();
        } else if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            int kind = ScrollCount.kind(pkg, ids);
            if (t.onScroll(kind, index, now)) ScrollCount.add(this, kind, now);
        }
    }

    /** The card on screen right now, if any (for tests). */
    View shownForTests() { return shown; }

    /** View names of the scrolled view and a few of its parents, e.g. "com.instagram.android:id/clips_viewer_view_pager". */
    private static List<String> viewIds(AccessibilityEvent e) {
        List<String> ids = new ArrayList<>();
        AccessibilityNodeInfo n = e.getSource();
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
                final View card = card(ScrollWatch.this, ScrollCount.reels(ScrollWatch.this, now), ScrollCount.shorts(ScrollWatch.this, now));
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

    /** The small card shown at the top of Instagram. */
    static View card(Context c, int reels, int shorts) {
        LinearLayout outer = Ui.vbox(c);
        int m = Ui.dp(c, 16);
        outer.setPadding(m, 0, m, 0);
        LinearLayout card = Ui.hbox(c);
        // A thin light edge so it stands out on the black Reels screen.
        card.setBackground(Ui.roundStroke(Ui.INK, Ui.dp(c, 22), Ui.dp(c, 1), Ui.DARK_LINE));
        card.setPadding(Ui.dp(c, 18), Ui.dp(c, 14), Ui.dp(c, 18), Ui.dp(c, 14));
        card.setElevation(Ui.dp(c, 8));
        View dot = new View(c);
        dot.setBackground(Ui.round(Ui.ACCENT, Ui.dp(c, 5)));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.dp(c, 10), Ui.dp(c, 10));
        dl.rightMargin = Ui.dp(c, 14);
        card.addView(dot, dl);
        LinearLayout texts = Ui.vbox(c);
        TextView head = Ui.text(c, Ui.APP_NAME, 12, Ui.DARK_SUB, Ui.MEDIUM);
        texts.addView(head);
        String big = reels == 0 ? "No reels yet today" : ScrollCount.reelsText(reels) + " today";
        texts.addView(Ui.title(c, big, 22, 0xFFFFFFFF));
        if (shorts > 0) texts.addView(Ui.text(c, "Plus " + ScrollCount.shortsText(shorts) + " on YouTube", 14, Ui.DARK_SOFT, Ui.REGULAR));
        card.addView(texts, Ui.weight(1));
        card.setContentDescription(big + (shorts > 0 ? ", plus " + ScrollCount.shortsText(shorts) + " on YouTube" : ""));
        outer.addView(card, Ui.lp(-1, -2));
        return outer;
    }
}
