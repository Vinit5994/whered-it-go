package com.selfcheck.pulse;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Pure scheduling maths, no Android dependencies, so it can be unit tested.
 *
 * A day's window starts at startMin and lasts windowLength minutes (it may run past midnight).
 * Check-ins ring at the END of each block: start+interval, start+2*interval, ... up to the window end.
 * So with 9:00 start and 15 minutes, the first ring is 9:15 and asks about 9:00-9:15.
 */
public final class Schedule {
    private Schedule() {}

    public static int windowLength(int startMin, int endMin) {
        int len = ((endMin - startMin) % 1440 + 1440) % 1440;
        return len == 0 ? 1440 : len;
    }

    /** Start of the window for the day that contains {@code dayMillis}. */
    static long windowStart(long dayMillis, int startMin, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(dayMillis);
        c.set(Calendar.HOUR_OF_DAY, startMin / 60);
        c.set(Calendar.MINUTE, startMin % 60);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    static boolean dayActive(long dayMillis, int daysMask, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(dayMillis);
        int dow = c.get(Calendar.DAY_OF_WEEK); // 1 = Sunday
        return (daysMask & (1 << (dow - 1))) != 0;
    }

    /** Next ring time strictly after {@code now}, or -1 when no day is active. */
    public static long nextSlot(long now, int startMin, int endMin, int intervalMin, int daysMask, TimeZone tz) {
        if (daysMask == 0 || intervalMin <= 0) return -1;
        int len = windowLength(startMin, endMin);
        long iv = intervalMin * 60000L;
        Calendar day = Calendar.getInstance(tz);
        day.setTimeInMillis(now);
        day.add(Calendar.DAY_OF_YEAR, -1);
        for (int i = 0; i < 10; i++) {
            long dm = day.getTimeInMillis();
            if (dayActive(dm, daysMask, tz)) {
                long ws = windowStart(dm, startMin, tz);
                long we = ws + len * 60000L;
                long k = now < ws ? 1 : (now - ws) / iv + 1;
                long t = ws + k * iv;
                if (t <= we && t > now) return t;
            }
            day.add(Calendar.DAY_OF_YEAR, 1);
        }
        return -1;
    }

    /**
     * The block that is running at {@code now}: [start, now]. Used for a manual check-in.
     * Returns the latest boundary at or before now inside an active window, or now - interval.
     */
    public static long currentBlockStart(long now, int startMin, int endMin, int intervalMin, int daysMask, TimeZone tz) {
        int len = windowLength(startMin, endMin);
        long iv = intervalMin * 60000L;
        Calendar day = Calendar.getInstance(tz);
        day.setTimeInMillis(now);
        day.add(Calendar.DAY_OF_YEAR, -1);
        for (int i = 0; i < 2; i++) {
            long dm = day.getTimeInMillis();
            if (dayActive(dm, daysMask, tz)) {
                long ws = windowStart(dm, startMin, tz);
                long we = ws + len * 60000L;
                if (now >= ws && now <= we) {
                    return ws + ((now - ws) / iv) * iv;
                }
            }
            day.add(Calendar.DAY_OF_YEAR, 1);
        }
        return now - iv;
    }

    /** Whether {@code now} falls inside an active window. */
    public static boolean inWindow(long now, int startMin, int endMin, int daysMask, TimeZone tz) {
        int len = windowLength(startMin, endMin);
        Calendar day = Calendar.getInstance(tz);
        day.setTimeInMillis(now);
        day.add(Calendar.DAY_OF_YEAR, -1);
        for (int i = 0; i < 2; i++) {
            long dm = day.getTimeInMillis();
            if (dayActive(dm, daysMask, tz)) {
                long ws = windowStart(dm, startMin, tz);
                if (now >= ws && now <= ws + len * 60000L) return true;
            }
            day.add(Calendar.DAY_OF_YEAR, 1);
        }
        return false;
    }

    /** Number of rings in one full window. */
    public static int slotsPerDay(int startMin, int endMin, int intervalMin) {
        if (intervalMin <= 0) return 0;
        return windowLength(startMin, endMin) / intervalMin;
    }
}
