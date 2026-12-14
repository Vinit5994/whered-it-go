package com.selfcheck.pulse;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Home screen widget: how much was scrolled today, the daily limit as a bar (Pro), and the next check-in.
 * Everything comes from what the app already keeps on the phone. Tapping it opens the app.
 */
public class Widget extends AppWidgetProvider {

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        m.updateAppWidget(ids, views(c, System.currentTimeMillis()));
    }

    /** Redraws every placed widget. Cheap when none is placed. */
    static void refresh(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            if (m == null) return;
            int[] ids = m.getAppWidgetIds(new ComponentName(c, Widget.class));
            if (ids == null || ids.length == 0) return;
            m.updateAppWidget(ids, views(c, System.currentTimeMillis()));
        } catch (RuntimeException e) {
            // A widget that can't be redrawn now is redrawn at its next update.
        }
    }

    /** What the widget shows, worked out apart from the views so it can be tested. */
    static final class State {
        String count, unit, note, next;
        int barPercent = -1;       // -1 hides the bar
        boolean full;              // at or past the limit: the bar turns red
    }

    static State state(Context c, long now) {
        State s = new State();
        if (!ScrollCount.tracking(c)) {
            s.count = "–";
            s.unit = "counting is off";
        } else {
            int n = ScrollCount.total(c, now);
            s.count = String.valueOf(n);
            s.unit = Pro.active(c) ? "across " + appsCounted(c) + (appsCounted(c) == 1 ? " app" : " apps")
                    : ScrollCount.word(ScrollCount.REEL, n);
            int limit = ScrollCount.limit(c);
            if (limit > 0 && Pro.active(c)) {
                s.barPercent = (int) Math.min(100, n * 100L / limit);
                s.full = n >= limit;
                s.note = s.full ? "Limit reached. Feeds are locked till midnight." : (limit - n) + " left of your " + limit + " limit";
            } else {
                int y = ScrollCount.total(c, now - 86_400_000L);
                if (y > 0) s.note = n == y ? "Same as yesterday" : n > y ? (n - y) + " more than yesterday" : (y - n) + " fewer than yesterday";
            }
        }
        s.next = nextText(c, now);
        return s;
    }

    private static int appsCounted(Context c) {
        int n = 0;
        for (ScrollCount.App a : ScrollCount.APPS) if (ScrollCount.counted(c, a.pkg)) n++;
        return n;
    }

    /** "Next check-in at 7:45 PM", "Next check-in Tue 9:00 AM", "Check-ins paused", or null when they're off. */
    static String nextText(Context c, long now) {
        Prefs p = new Prefs(c);
        if (!p.timeOn() || !p.setupDone()) return null;
        if (p.paused()) return "Check-ins paused";
        long at = p.nextAt();
        if (at <= now) return null;
        String time = DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(new Date(at));
        if (sameDay(at, now)) return "Next check-in at " + time;
        if (sameDay(at, now + 86_400_000L)) return "Next check-in tomorrow, " + time;
        return "Next check-in " + new SimpleDateFormat("EEE", Locale.getDefault()).format(new Date(at)) + ", " + time;
    }

    private static boolean sameDay(long a, long b) {
        Calendar x = Calendar.getInstance(), y = Calendar.getInstance();
        x.setTimeInMillis(a);
        y.setTimeInMillis(b);
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR);
    }

    static RemoteViews views(Context c, long now) {
        State s = state(c, now);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.widget_count, s.count);
        v.setTextViewText(R.id.widget_unit, s.unit);
        v.setViewVisibility(R.id.widget_bar, s.barPercent >= 0 && !s.full ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.widget_bar_full, s.barPercent >= 0 && s.full ? View.VISIBLE : View.GONE);
        if (s.barPercent >= 0) v.setProgressBar(R.id.widget_bar, 100, s.barPercent, false);
        v.setViewVisibility(R.id.widget_limit, s.note != null ? View.VISIBLE : View.GONE);
        if (s.note != null) v.setTextViewText(R.id.widget_limit, s.note);
        v.setViewVisibility(R.id.widget_next_row, s.next != null ? View.VISIBLE : View.GONE);
        if (s.next != null) v.setTextViewText(R.id.widget_next, s.next);
        v.setContentDescription(R.id.widget_root, "Scrolled today: " + s.count + " " + s.unit
                + (s.note != null ? ". " + s.note : "") + (s.next != null ? ". " + s.next : ""));
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(c, 11, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        return v;
    }
}
