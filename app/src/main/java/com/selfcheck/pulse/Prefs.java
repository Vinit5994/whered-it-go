package com.selfcheck.pulse;

import android.content.Context;
import android.content.SharedPreferences;

/** All user settings, stored on the phone. */
public final class Prefs {
    public static final int ALERT_VIBRATE = 0;
    public static final int ALERT_SOUND_VIBRATE = 1;
    public static final int ALERT_SOUND = 2;

    private final SharedPreferences sp;

    public Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE);
    }

    public boolean setupDone() { return sp.getBoolean("setup_done", false); }
    public void setSetupDone(boolean v) { sp.edit().putBoolean("setup_done", v).apply(); }

    /** The Time part (check-ins). Off means no buzzes and no check-ins at all, unlike a pause. */
    public boolean timeOn() { return sp.getBoolean("time_on", true); }
    public void setTimeOn(boolean v) { sp.edit().putBoolean("time_on", v).apply(); }

    public boolean enabled() { return sp.getBoolean("enabled", true); }
    public void setEnabled(boolean v) { sp.edit().putBoolean("enabled", v).putLong("paused_until", 0).apply(); }

    /** While set and in the future, reminders sleep until this time, then come back by themselves. */
    public long pausedUntil() { return sp.getLong("paused_until", 0); }
    public void setPausedUntil(long v) { sp.edit().putLong("paused_until", v).putBoolean("enabled", true).apply(); }

    /** True when no reminders will ring right now: turned off, or paused for a while. */
    public boolean paused() { return !enabled() || pausedUntil() > System.currentTimeMillis(); }

    /** Minutes between check-ins. */
    public int interval() { return sp.getInt("interval", 15); }
    public void setInterval(int v) { sp.edit().putInt("interval", Math.max(1, Math.min(240, v))).apply(); }

    /** Start of the active window, minutes after midnight (default 9:00 AM). */
    public int startMin() { return sp.getInt("start_min", 9 * 60); }
    public void setStartMin(int v) { sp.edit().putInt("start_min", v).apply(); }

    /** End of the active window, minutes after midnight. 0 means midnight (default 12:00 AM). */
    public int endMin() { return sp.getInt("end_min", 0); }
    public void setEndMin(int v) { sp.edit().putInt("end_min", v).apply(); }

    /** Bit (dayOfWeek - 1) set when that day is active. Sunday = bit 0. */
    public int daysMask() { return sp.getInt("days", 0x7F); }
    public void setDaysMask(int v) { sp.edit().putInt("days", v & 0x7F).apply(); }

    public int alertMode() { return sp.getInt("alert_mode", ALERT_VIBRATE); }
    public void setAlertMode(int v) { sp.edit().putInt("alert_mode", v).apply(); }

    /** Buzz length in milliseconds. */
    public int buzzMs() { return sp.getInt("buzz_ms", 2000); }
    public void setBuzzMs(int v) { sp.edit().putInt("buzz_ms", Math.max(500, Math.min(10000, v))).apply(); }

    /** Pop the rating card over other apps when the phone is in use. */
    public boolean popup() { return sp.getBoolean("popup", true); }
    public void setPopup(boolean v) { sp.edit().putBoolean("popup", v).apply(); }

    /** When the next check-in alarm is due (for display only). */
    public long nextAt() { return sp.getLong("next_at", -1); }
    public void setNextAt(long v) { sp.edit().putLong("next_at", v).apply(); }

    public int windowLen() { return Schedule.windowLength(startMin(), endMin()); }
}
