package com.selfcheck.pulse;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

/** The short buzz / ring (default 2 seconds). */
public final class Alerter {
    private Alerter() {}

    public static void buzz(Context c, Prefs p, final BroadcastReceiver.PendingResult pr) {
        final int ms = p.buzzMs();
        int mode = p.alertMode();
        if (mode == Prefs.ALERT_VIBRATE || mode == Prefs.ALERT_SOUND_VIBRATE) vibrate(c, ms);
        Ringtone rt = null;
        if (mode == Prefs.ALERT_SOUND || mode == Prefs.ALERT_SOUND_VIBRATE) rt = ring(c);
        final Ringtone toStop = rt;
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() {
                if (toStop != null) {
                    try { toStop.stop(); } catch (RuntimeException ignored) {}
                }
                if (pr != null) pr.finish();
            }
        }, rt != null ? ms : 200);
    }

    static void vibrate(Context c, int ms) {
        try {
            Vibrator v;
            if (Build.VERSION.SDK_INT >= 31) {
                VibratorManager vm = (VibratorManager) c.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                v = vm.getDefaultVibrator();
            } else {
                v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            }
            if (v == null || !v.hasVibrator()) return;
            VibrationEffect effect = VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE);
            if (Build.VERSION.SDK_INT >= 33) {
                v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM));
            } else {
                v.vibrate(effect, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
            }
        } catch (RuntimeException ignored) {}
    }

    static Ringtone ring(Context c) {
        try {
            Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            Ringtone r = RingtoneManager.getRingtone(c, u);
            if (r == null) return null;
            r.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            r.play();
            return r;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
