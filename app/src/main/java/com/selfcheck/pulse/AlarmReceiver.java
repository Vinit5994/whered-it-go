package com.selfcheck.pulse;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;
import android.provider.Settings;

/** Fires at every check-in time: buzzes, records a pending check-in and shows the rating card. */
public class AlarmReceiver extends BroadcastReceiver {
    static final String ACTION_TEST = "com.selfcheck.pulse.TEST";

    @Override public void onReceive(Context c, Intent intent) {
        Prefs p = new Prefs(c);
        boolean test = ACTION_TEST.equals(intent.getAction());
        long now = System.currentTimeMillis();
        if (!test && (!p.timeOn() || !p.enabled() || !p.setupDone())) return;
        if (!test && p.pausedUntil() > now) { Alarms.reschedule(c); return; }

        long slot = test ? now : intent.getLongExtra(Alarms.EXTRA_SLOT, now);
        long iv = p.interval() * 60000L;
        // A ring that arrives very late (phone was off) still asks about the block that just ended.
        if (!test && now - slot > iv) slot = now;

        PendingResult pr = goAsync();
        try {
            prompt(c, p, slot, test);
        } finally {
            if (!test) Alarms.reschedule(c, Math.max(now, slot) + 1000);
            Alerter.buzz(c, p, pr);
        }
    }

    static void prompt(Context c, Prefs p, long slot, boolean test) {
        Db db = Db.get(c);
        long blockStart = test
                ? Schedule.currentBlockStart(slot, p.startMin(), p.endMin(), p.interval(), p.daysMask(), java.util.TimeZone.getDefault())
                : slot - p.interval() * 60000L;
        if (test && slot - blockStart < 60000L) blockStart = slot - p.interval() * 60000L;
        // One row per block: a second ring or a test for the same block reuses it.
        Db.Entry e = db.openBlock(slot, blockStart);
        long id = e.id;
        if (!test && (e.status == Db.DONE || e.status == Db.SKIPPED)) return;
        Notifier.showPrompt(c, id, blockStart, slot);
        if (p.popup() && canPopUpNow(c)) {
            Overlay.show(c, id);
        }
    }

    /** The card pops over other apps only while the phone is unlocked and in use. */
    static boolean canPopUpNow(Context c) {
        if (!Settings.canDrawOverlays(c)) return false;
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        return pm.isInteractive() && !km.isKeyguardLocked();
    }
}
