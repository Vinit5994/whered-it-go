package com.selfcheck.pulse;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;

/**
 * The first-run story: the answers to the questions, kept on the phone, and the maths for the
 * reality checks. Every number shown comes from the person's own answers.
 */
final class Story {
    private Story() {}

    // Steps of the story, before the setup proper (ids only; they never clash with setup page numbers)
    static final int Q_AGE = 20, Q_HOURS = 21, Q_TOP_APP = 22, Q_REELS = 23, Q_MORNING = 24, Q_FEEL = 25, Q_FREE = 26;
    static final int R_DAYS = 27, R_YEARS = 28, R_REELS = 29;
    static final int MIRROR = 30, PLAN = 31, PLEDGE = 32;

    static final int[] STEPS = {Q_AGE, Q_HOURS, Q_TOP_APP, Q_REELS, Q_MORNING, Q_FEEL, Q_FREE, R_DAYS, R_YEARS, R_REELS, MIRROR, PLAN, PLEDGE};

    static boolean isStory(int step) { return step >= Q_AGE && step <= PLEDGE; }

    /** The small label at the top of a story page. */
    static String section(int step) {
        if (step <= Q_FREE) return "About you";
        if (step <= R_REELS) return "Reality check";
        return "Your plan";
    }

    static final String[] AGES = {"18 to 24", "25 to 34", "35 to 44", "45 or older"};
    static final int[] AGE_MID = {21, 30, 40, 50};
    static final String[] MORNING = {"I check it in bed", "I check it once I'm up", "I don't check it first thing"};
    static final String[] MORNING_BACK = {
            "You reach for your phone before you're out of bed.",
            "You check your phone soon after you get up.",
            "You don't start the day on your phone. That's rare."};
    static final String[] FEEL = {"Fine", "Tired", "Guilty", "Anxious", "Like I wasted time"};
    static final String[] FEEL_BACK = {"fine", "tired", "guilty", "anxious", "like you wasted time"};
    static final String[] FREE = {"Read", "Work out", "Build something", "Family and friends", "Sleep more", "Learn a skill"};
    static final String[] FREE_BACK = {"read", "work out", "build something", "be with family and friends", "sleep more", "learn a skill"};
    static final int MAX_FREE = 3;
    static final int[] GOALS = {25, 50, 75};

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("story", Context.MODE_PRIVATE); }

    static int age(Context c) { return sp(c).getInt("age", -1); }
    static void setAge(Context c, int v) { sp(c).edit().putInt("age", v).apply(); }
    /** Package of the app that takes most of their time, "other", or "" when not answered. */
    static String topApp(Context c) { return sp(c).getString("top_app", ""); }
    static void setTopApp(Context c, String v) { sp(c).edit().putString("top_app", v).apply(); }
    static int morning(Context c) { return sp(c).getInt("morning", -1); }
    static void setMorning(Context c, int v) { sp(c).edit().putInt("morning", v).apply(); }
    static int feel(Context c) { return sp(c).getInt("feel", -1); }
    static void setFeel(Context c, int v) { sp(c).edit().putInt("feel", v).apply(); }

    /** The things they'd do with two free hours, as indexes into {@link #FREE}. */
    static List<Integer> free(Context c) {
        List<Integer> out = new ArrayList<>();
        String s = sp(c).getString("free", "");
        if (s.isEmpty()) return out;
        for (String p : s.split(",")) {
            try { out.add(Integer.parseInt(p)); } catch (NumberFormatException ignored) {}
        }
        return out;
    }
    static void setFree(Context c, List<Integer> v) {
        StringBuilder sb = new StringBuilder();
        for (int i : v) { if (sb.length() > 0) sb.append(','); sb.append(i); }
        sp(c).edit().putString("free", sb.toString()).apply();
    }

    /** How much they want to cut, in percent. */
    static int goal(Context c) { return sp(c).getInt("goal", 50); }
    static void setGoal(Context c, int v) { sp(c).edit().putInt("goal", v).apply(); }
    static boolean pledged(Context c) { return sp(c).getBoolean("pledged", false); }
    static void setPledged(Context c, boolean v) { sp(c).edit().putBoolean("pledged", v).apply(); }

    // ---------------- Maths ----------------

    /** Full days a year spent on the phone, at so many hours a day. */
    static int daysPerYear(float hoursPerDay) { return Math.round(hoursPerDay * 365 / 24); }

    /** "1 in every N waking hours", with 16 waking hours a day. */
    static int wakingShare(float hoursPerDay) { return hoursPerDay <= 0 ? 0 : Math.max(2, Math.round(16 / hoursPerDay)); }

    /** The age the years are counted from: the middle of their range, or 30 when not answered. */
    static int fromAge(int ageIndex) { return ageIndex < 0 || ageIndex >= AGE_MID.length ? 30 : AGE_MID[ageIndex]; }

    /** Years of full days on the phone between their age and 75, rounded to one decimal. */
    static float yearsTo75(float hoursPerDay, int ageIndex) {
        float y = hoursPerDay * 365f * (75 - fromAge(ageIndex)) / (24f * 365f);
        return Math.round(y * 10) / 10f;
    }

    static long reelsPerYear(int perDay) { return perDay * 365L; }

    /** Hours won back a day at the goal, in minutes. */
    static int backMinutes(float hoursPerDay, int goalPct) { return Math.round(hoursPerDay * 60 * goalPct / 100f); }

    // ---------------- Words ----------------

    static String num(long n) { return NumberFormat.getIntegerInstance().format(n); }

    static String years(float y) {
        if (y == Math.round(y)) return num(Math.round(y));
        return String.format(java.util.Locale.getDefault(), "%.1f", y);
    }

    /** 30 → "30 min", 60 → "1 hour", 90 → "1 hour 30 min", 180 → "3 hours". */
    static String duration(int minutes) {
        int h = minutes / 60, m = minutes % 60;
        if (h == 0) return m + " min";
        String hs = h + (h == 1 ? " hour" : " hours");
        return m == 0 ? hs : hs + " " + m + " min";
    }

    static String hours(float hoursPerDay) { return duration(Math.round(hoursPerDay * 60)); }

    /** "a", "a and b", "a, b and c". */
    static String join(List<String> parts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append(i == parts.size() - 1 ? " and " : ", ");
            sb.append(parts.get(i));
        }
        return sb.toString();
    }

    static String freeText(Context c) {
        List<String> words = new ArrayList<>();
        for (int i : free(c)) if (i >= 0 && i < FREE_BACK.length) words.add(FREE_BACK[i]);
        return join(words);
    }

    static String appName(String pkg) {
        for (ScrollCount.App a : ScrollCount.APPS) if (a.pkg.equals(pkg)) return a.name;
        return null;
    }
}
