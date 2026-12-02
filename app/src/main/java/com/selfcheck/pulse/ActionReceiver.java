package com.selfcheck.pulse;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Notification buttons. */
public class ActionReceiver extends BroadcastReceiver {
    static final String ACTION_SKIP = "com.selfcheck.pulse.SKIP";
    static final String EXTRA_ID = "id";

    @Override public void onReceive(Context c, Intent intent) {
        long id = intent.getLongExtra(EXTRA_ID, -1);
        if (ACTION_SKIP.equals(intent.getAction()) && id > 0) {
            Db.get(c).setStatus(id, Db.SKIPPED);
            Notifier.cancel(c);
            Overlay.dismiss();
        }
    }
}
