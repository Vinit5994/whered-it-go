package com.selfcheck.pulse;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Alarms are wiped on reboot, app update and clock changes, so set them again. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        try {
            Alarms.reschedule(c);
        } catch (RuntimeException ignored) {
            // Direct-boot (before first unlock) storage may be unavailable; BOOT_COMPLETED follows.
        }
    }
}
