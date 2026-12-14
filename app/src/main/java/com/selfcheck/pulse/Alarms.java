package com.selfcheck.pulse;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.TimeZone;

/**
 * Keeps one alarm set for the next check-in. The app doesn't ask for the exact-alarm permission (Google Play
 * keeps it for alarm-clock and calendar apps), so on Android 12+ the alarm can come a few minutes late in Doze.
 */
public final class Alarms {
    private Alarms() {}

    static final String ACTION_RING = "com.selfcheck.pulse.RING";
    static final String EXTRA_SLOT = "slot";

    public static void reschedule(Context c) { reschedule(c, System.currentTimeMillis()); }

    /** Sets the alarm for the next slot strictly after {@code after}, and shows it on the widget. */
    public static void reschedule(Context c, long after) {
        set(c, after);
        Widget.refresh(c);
    }

    private static void set(Context c, long after) {
        Prefs p = new Prefs(c);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent old = ringIntent(c, 0, PendingIntent.FLAG_NO_CREATE);
        if (old != null) { am.cancel(old); old.cancel(); }
        if (!p.timeOn() || !p.enabled() || !p.setupDone()) { p.setNextAt(-1); return; }

        // A timed pause skips every slot before it ends.
        if (p.pausedUntil() > after) after = p.pausedUntil() - 1;
        long next = Schedule.nextSlot(after, p.startMin(), p.endMin(), p.interval(), p.daysMask(), TimeZone.getDefault());
        p.setNextAt(next);
        if (next < 0) return;

        PendingIntent pi = ringIntent(c, next, PendingIntent.FLAG_UPDATE_CURRENT);
        try {
            if (canExact(c)) {
                // Alarm-clock alarms are the most reliable: they fire on time even in Doze.
                PendingIntent show = PendingIntent.getActivity(c, 7, new Intent(c, MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(next, show), pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
        }
    }

    public static boolean canExact(Context c) {
        if (Build.VERSION.SDK_INT < 31) return true;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        return am.canScheduleExactAlarms();
    }

    private static PendingIntent ringIntent(Context c, long slot, int flags) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION_RING);
        if (slot > 0) i.putExtra(EXTRA_SLOT, slot);
        return PendingIntent.getBroadcast(c, 1, i, flags | PendingIntent.FLAG_IMMUTABLE);
    }
}
