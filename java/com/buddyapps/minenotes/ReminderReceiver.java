package com.buddyapps.minenotes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Receives the explicit alarm PendingIntent for one reminder. */
public final class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String id = intent.getStringExtra("reminder_id");
        if (id != null) ReminderScheduler.fire(context, id);
    }
}
