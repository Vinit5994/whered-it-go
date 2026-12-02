package com.selfcheck.pulse;

import java.util.Calendar;
import java.util.List;

/** Numbers shown on the Today and History screens. */
public final class Stats {
    private Stats() {}

    public static final class Day {
        /** done = answered with a note; rated = answered and also given stars. */
        public int done, rated, missed, skipped, pending, ratingSum;
        public float avg() { return rated == 0 ? 0 : ratingSum / (float) rated; }
        public int due() { return done + missed + skipped; }
        public int completionPct() {
            int due = done + missed;
            return due == 0 ? 0 : Math.round(100f * done / due);
        }
    }

    public static Day day(List<Db.Entry> entries) {
        Day d = new Day();
        for (Db.Entry e : entries) {
            switch (e.status) {
                case Db.DONE: d.done++; if (e.rating > 0) { d.rated++; d.ratingSum += e.rating; } break;
                case Db.MISSED: d.missed++; break;
                case Db.SKIPPED: d.skipped++; break;
                default: d.pending++;
            }
        }
        return d;
    }

    /** Consecutive days, ending today (or yesterday if today has none yet), with at least one check-in. */
    public static int streak(List<Db.Entry> allNewestFirst, long now) {
        long day = Fmt.startOfDay(now);
        boolean todayHas = false;
        java.util.HashSet<Long> days = new java.util.HashSet<>();
        for (Db.Entry e : allNewestFirst) if (e.status == Db.DONE) days.add(Fmt.startOfDay(e.slot));
        if (days.contains(day)) todayHas = true;
        long cur = todayHas ? day : Fmt.addDays(day, -1);
        int n = 0;
        while (days.contains(cur)) {
            n++;
            cur = Fmt.startOfDay(Fmt.addDays(cur, -1));
        }
        return n;
    }

    /** Hour of day (0-23) with the best average rating, needing at least 2 ratings; -1 if none. */
    public static int bestHour(List<Db.Entry> entries) {
        int[] sum = new int[24], cnt = new int[24];
        Calendar c = Calendar.getInstance();
        for (Db.Entry e : entries) {
            if (e.status != Db.DONE || e.rating <= 0) continue;
            c.setTimeInMillis(e.blockStart);
            int h = c.get(Calendar.HOUR_OF_DAY);
            sum[h] += e.rating;
            cnt[h]++;
        }
        int best = -1;
        float bestAvg = 0;
        for (int h = 0; h < 24; h++) {
            if (cnt[h] < 2) continue;
            float avg = sum[h] / (float) cnt[h];
            if (avg > bestAvg) { bestAvg = avg; best = h; }
        }
        return best;
    }
}
