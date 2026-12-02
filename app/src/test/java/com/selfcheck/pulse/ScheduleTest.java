package com.selfcheck.pulse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;
import java.util.TimeZone;
import org.junit.Test;

public class ScheduleTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");
    private static final int ALL_DAYS = 0x7F;

    /** 2026-12-02 (a Wednesday) at h:m IST. */
    private static long at(int day, int h, int m) {
        Calendar c = Calendar.getInstance(IST);
        c.clear();
        c.set(2026, Calendar.DECEMBER, day, h, m, 0);
        return c.getTimeInMillis();
    }

    @Test public void firstRingIsOneIntervalAfterStart() {
        assertEquals(at(2, 9, 15), Schedule.nextSlot(at(2, 8, 0), 540, 0, 15, ALL_DAYS, IST));
    }

    @Test public void ringsEveryIntervalInsideWindow() {
        assertEquals(at(2, 10, 30), Schedule.nextSlot(at(2, 10, 15), 540, 0, 15, ALL_DAYS, IST));
        assertEquals(at(2, 10, 30), Schedule.nextSlot(at(2, 10, 16), 540, 0, 15, ALL_DAYS, IST));
    }

    @Test public void midnightEndIncludesLastSlotAtMidnight() {
        // 9 AM - 12 AM window: last ring at 00:00 next day, then 9:15 the day after.
        assertEquals(at(3, 0, 0), Schedule.nextSlot(at(2, 23, 50), 540, 0, 15, ALL_DAYS, IST));
        assertEquals(at(3, 9, 15), Schedule.nextSlot(at(3, 0, 0), 540, 0, 15, ALL_DAYS, IST));
    }

    @Test public void noonEndStopsAtNoon() {
        assertEquals(at(2, 12, 0), Schedule.nextSlot(at(2, 11, 50), 540, 720, 15, ALL_DAYS, IST));
        assertEquals(at(3, 9, 15), Schedule.nextSlot(at(2, 12, 0), 540, 720, 15, ALL_DAYS, IST));
    }

    @Test public void overnightWindow() {
        // 22:00 - 02:00 with 30 min: after 01:40 comes 02:00, then 22:30.
        assertEquals(at(3, 2, 0), Schedule.nextSlot(at(3, 1, 40), 1320, 120, 30, ALL_DAYS, IST));
        assertEquals(at(3, 22, 30), Schedule.nextSlot(at(3, 2, 0), 1320, 120, 30, ALL_DAYS, IST));
    }

    @Test public void skipsInactiveDays() {
        // Dec 2 2026 is Wednesday. Only Friday (DAY_OF_WEEK 6 -> bit 5) active.
        int fridayOnly = 1 << 5;
        assertEquals(at(4, 9, 15), Schedule.nextSlot(at(2, 10, 0), 540, 0, 15, fridayOnly, IST));
    }

    @Test public void noDaysMeansNoAlarm() {
        assertEquals(-1, Schedule.nextSlot(at(2, 10, 0), 540, 0, 15, 0, IST));
    }

    @Test public void uneven_interval_doesNotPassWindowEnd() {
        // 9:00-10:00 every 25 min: 9:25, 9:50, then next day.
        assertEquals(at(2, 9, 50), Schedule.nextSlot(at(2, 9, 25), 540, 600, 25, ALL_DAYS, IST));
        assertEquals(at(3, 9, 25), Schedule.nextSlot(at(2, 9, 50), 540, 600, 25, ALL_DAYS, IST));
    }

    @Test public void windowLength() {
        assertEquals(900, Schedule.windowLength(540, 0));
        assertEquals(180, Schedule.windowLength(540, 720));
        assertEquals(1440, Schedule.windowLength(540, 540));
        assertEquals(240, Schedule.windowLength(1320, 120));
        assertEquals(60, Schedule.slotsPerDay(540, 0, 15));
    }

    @Test public void currentBlockStart() {
        assertEquals(at(2, 10, 15), Schedule.currentBlockStart(at(2, 10, 22), 540, 0, 15, ALL_DAYS, IST));
    }

    @Test public void inWindow() {
        assertTrue(Schedule.inWindow(at(2, 10, 0), 540, 720, ALL_DAYS, IST));
        assertFalse(Schedule.inWindow(at(2, 13, 0), 540, 720, ALL_DAYS, IST));
        assertTrue(Schedule.inWindow(at(3, 1, 0), 1320, 120, ALL_DAYS, IST));
    }
}
