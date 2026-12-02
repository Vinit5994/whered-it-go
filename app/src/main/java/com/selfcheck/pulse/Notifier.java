package com.selfcheck.pulse;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;

/** The check-in notification. Sound and vibration are played by Alerter so their length is exact. */
public final class Notifier {
    private Notifier() {}

    static final String CHANNEL = "checkins_v1";
    static final int ID = 4201;

    static void ensureChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Check-in reminders", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Asks what you did with the last block of time");
        ch.setSound(null, null);
        ch.enableVibration(false);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        ch.setShowBadge(true);
        nm.createNotificationChannel(ch);
    }

    static void showPrompt(Context c, long id, long blockStart, long slot) {
        ensureChannel(c);
        PendingIntent open = PendingIntent.getActivity(c, (int) (id % 100000), CheckInActivity.intent(c, id),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent skipI = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.ACTION_SKIP)
                .putExtra(ActionReceiver.EXTRA_ID, id);
        PendingIntent skip = PendingIntent.getBroadcast(c, (int) (id % 100000), skipI,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Icon icon = Icon.createWithResource(c, R.drawable.ic_stat);
        int mins = Math.max(1, Math.round((slot - blockStart) / 60000f));
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setColor(Ui.ACCENT)
                .setContentTitle("Where'd the last " + mins + " min go?")
                .setContentText("Write what you did, " + Fmt.range(c, blockStart, slot) + ".")
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(open)
                .setFullScreenIntent(open, true)
                .setAutoCancel(true)
                .setShowWhen(true)
                .setWhen(slot)
                .addAction(new Notification.Action.Builder(icon, "Write it", open).build())
                .addAction(new Notification.Action.Builder(icon, "Skip", skip).build())
                .build();
        try {
            c.getSystemService(NotificationManager.class).notify(ID, n);
        } catch (SecurityException ignored) {
            // Notification permission not granted.
        }
    }

    static void cancel(Context c) {
        c.getSystemService(NotificationManager.class).cancel(ID);
    }

    static boolean canPost(Context c) {
        return c.getSystemService(NotificationManager.class).areNotificationsEnabled();
    }

    static boolean canFullScreen(Context c) {
        if (Build.VERSION.SDK_INT < 34) return true;
        return c.getSystemService(NotificationManager.class).canUseFullScreenIntent();
    }
}
