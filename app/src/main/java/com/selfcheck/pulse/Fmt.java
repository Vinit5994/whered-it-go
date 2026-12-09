package com.selfcheck.pulse;

import android.content.Context;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Time and date formatting that follows the phone's 12/24-hour setting. */
public final class Fmt {
    private Fmt() {}

    static boolean is24(Context c) { return android.text.format.DateFormat.is24HourFormat(c); }

    public static String time(Context c, long ms) {
        return new SimpleDateFormat(is24(c) ? "HH:mm" : "h:mm a", Locale.getDefault()).format(new Date(ms));
    }

    public static String minutes(Context c, int min) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, (min / 60) % 24);
        cal.set(Calendar.MINUTE, min % 60);
        return time(c, cal.getTimeInMillis());
    }

    public static String range(Context c, long from, long to) {
        return time(c, from) + " to " + time(c, to);
    }

    public static String day(long ms) {
        Calendar today = Calendar.getInstance();
        Calendar d = Calendar.getInstance();
        d.setTimeInMillis(ms);
        if (sameDay(today, d)) return "Today";
        today.add(Calendar.DAY_OF_YEAR, -1);
        if (sameDay(today, d)) return "Yesterday";
        return new SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(new Date(ms));
    }

    public static String shortDay(long ms) {
        return new SimpleDateFormat("EEE", Locale.getDefault()).format(new Date(ms));
    }

    static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    public static boolean sameDayMs(long a, long b) {
        Calendar x = Calendar.getInstance(), y = Calendar.getInstance();
        x.setTimeInMillis(a);
        y.setTimeInMillis(b);
        return sameDay(x, y);
    }

    public static long startOfDay(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    public static long addDays(long ms, int days) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.add(Calendar.DAY_OF_YEAR, days);
        return c.getTimeInMillis();
    }

    /** That day at a minute of the day (0 to 1440, where 1440 is the next midnight). */
    public static long atMinute(long dayMs, int minuteOfDay) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(startOfDay(dayMs));
        c.add(Calendar.MINUTE, minuteOfDay);
        return c.getTimeInMillis();
    }

    public static String duration(long ms) {
        if (ms < 0) ms = 0;
        long s = ms / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.US, "%02d:%02d", m, sec);
    }
}
