package com.selfcheck.pulse;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.List;

/**
 * Free with Pro. Free counts Instagram Reels and shows the last 7 days. Pro counts everything in all
 * five apps (posts, stories, Shorts, Snapchat, Pinterest, X), adds the hard lock, every day of history
 * and export. Time check-ins are free. Nothing is ever deleted: Free keeps all of it, it just shows less.
 */
final class Pro {
    private Pro() {}

    static final String PRODUCT = "pro";
    static final String YEARLY = "yearly", MONTHLY = "monthly";
    static final String MANAGE_URL = "https://play.google.com/store/account/subscriptions?sku=" + PRODUCT + "&package=com.selfcheck.pulse";

    /** Set by tests and screenshots to stand in for Google Play. */
    static Store testStore;
    private static Store store;

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("pro", Context.MODE_PRIVATE); }

    /** Last known answer from Google Play; checked again each time the app opens. */
    static boolean active(Context c) { return sp(c).getBoolean("active", false); }
    static void setActive(Context c, boolean v) { sp(c).edit().putBoolean("active", v).apply(); Widget.refresh(c); }

    /** The one app Free counts in, and only its Reels. */
    static final String FREE_APP = ScrollCount.INSTAGRAM;
    static final int FREE_KIND = ScrollCount.REEL;

    /** Whether anything in this app is counted on their plan. */
    static boolean counts(Context c, String pkg) { return active(c) || FREE_APP.equals(pkg); }

    /** Whether this kind of item (reels, posts, Shorts...) is counted on their plan. */
    static boolean countsKind(Context c, int kind) { return active(c) || kind == FREE_KIND; }

    /** The offer shows once, at the end of the story; after that only when they tap something locked. */
    static boolean offerSeen(Context c) { return sp(c).getBoolean("offer_seen", false); }
    static void setOfferSeen(Context c) { sp(c).edit().putBoolean("offer_seen", true).apply(); }

    static synchronized Store store(Context c) {
        if (testStore != null) return testStore;
        if (store == null) {
            try {
                // Present only in the Play Store build (Gradle, with Google Play Billing).
                Class<?> k = Class.forName("com.selfcheck.pulse.PlayStore");
                store = (Store) k.getConstructor(Context.class).newInstance(c.getApplicationContext());
            } catch (Throwable t) {
                store = new Store.None();
            }
        }
        return store;
    }

    /** Checks Google Play for an active subscription and remembers the answer. */
    static void refresh(final Context c, final Runnable changed) {
        final Store s = store(c);
        if (!s.available()) return;
        s.start(new Store.Listener() {
            @Override public void onPlans(List<Store.Plan> plans) {}
            @Override public void onPro(boolean pro) {
                if (pro != active(c)) {
                    setActive(c, pro);
                    if (changed != null) changed.run();
                }
            }
            @Override public void onMessage(String text) {}
        });
    }
}
