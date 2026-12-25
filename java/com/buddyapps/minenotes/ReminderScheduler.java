package com.buddyapps.minenotes;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Alarm scheduling and local notifications. No network or background worker is used. */
public final class ReminderScheduler {
    public static final int REQUEST_NOTIFICATION_PERMISSION = 7401;
    private static final String ACTION_ALARM = "com.buddyapps.minenotes.REMINDER_ALARM";
    private static final String EXTRA_REMINDER_ID = "reminder_id";
    private static final String CHANNEL_ID = "mine_note_reminders";
    private static final String KEY_ALARM_IDS = "reminder_alarm_ids";
    private static final Object NOTIFICATION_ID_LOCK = new Object();

    private ReminderScheduler() {}

    public static boolean saveAndSchedule(Context context, Reminder reminder) {
        if (reminder == null || !new ReminderStore(context).save(reminder)) return false;
        rescheduleAll(context);
        return true;
    }

    public static boolean setEnabled(Context context, Reminder reminder, boolean enabled) {
        if (reminder == null) return false;
        boolean previous = reminder.enabled;
        reminder.enabled = enabled;
        if (!new ReminderStore(context).save(reminder)) {
            reminder.enabled = previous;
            return false;
        }
        if (!enabled) {
            cancelAlarm(context, reminder.id);
            cancelNotification(context, reminder.id);
        }
        rescheduleAll(context);
        return true;
    }

    public static void delete(Context context, String reminderId) {
        ReminderStore store = new ReminderStore(context);
        Reminder reminder = store.get(reminderId);
        if (reminder != null) {
            cancelAlarm(context, reminder.id);
            cancelNotification(context, reminder.id);
        }
        store.delete(reminderId);
        rescheduleAll(context);
    }

    public static void deleteForNote(Context context, String noteId) {
        ReminderStore store = new ReminderStore(context);
        List<Reminder> reminders = store.listForNote(noteId);
        for (Reminder r : reminders) {
            cancelAlarm(context, r.id);
            cancelNotification(context, r.id);
        }
        store.deleteForNote(noteId);
        rescheduleAll(context);
    }

    /** Cancels stale alarms, schedules future items and delivers missed items once. */
    public static void rescheduleAll(Context context) {
        Context app = context.getApplicationContext();
        AlarmManager alarms = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        SharedPreferences prefs = app.getSharedPreferences(I18n.PREFS_NAME, Context.MODE_PRIVATE);
        ReminderStore reminderStore = new ReminderStore(app);
        List<Reminder> all = reminderStore.list();
        Set<String> toCancel = new HashSet<String>();
        Set<String> old = prefs.getStringSet(KEY_ALARM_IDS, null);
        if (old != null) toCancel.addAll(old);
        for (Reminder reminder : all) toCancel.add(reminder.id);
        for (String id : toCancel) cancelAlarm(app, id);
        prefs.edit().remove(KEY_ALARM_IDS).apply();

        Set<String> scheduled = new HashSet<String>();
        List<Reminder> due = new ArrayList<Reminder>();
        long now = System.currentTimeMillis();
        for (Reminder r : all) {
            if (!r.enabled || r.lastNotifiedTriggerAt == r.triggerAt || isNoteTrashed(app, r.noteId)) continue;
            if (r.triggerAt > now) {
                scheduleOne(app, alarms, r);
                scheduled.add(r.id);
            } else {
                due.add(r);
            }
        }
        prefs.edit().putStringSet(KEY_ALARM_IDS, scheduled).apply();
        for (Reminder reminder : due) deliver(app, reminder);
    }

    /** Called by ReminderReceiver. The persisted marker makes delivery idempotent. */
    public static void fire(Context context, String reminderId) {
        ReminderStore store = new ReminderStore(context);
        Reminder reminder = store.get(reminderId);
        if (reminder == null || !reminder.enabled || isNoteTrashed(context, reminder.noteId)) return;
        if (reminder.triggerAt > System.currentTimeMillis()) {
            rescheduleAll(context);
            return;
        }
        if (reminder.lastNotifiedTriggerAt == reminder.triggerAt) return;
        deliver(context, reminder);
        rescheduleAll(context);
    }

    private static boolean deliver(Context context, Reminder reminder) {
        if (reminder == null || !reminder.enabled || isNoteTrashed(context, reminder.noteId)) return false;
        if (reminder.lastNotifiedTriggerAt == reminder.triggerAt) return true;
        if (!postNotification(context, reminder)) return false;
        reminder.lastNotifiedTriggerAt = reminder.triggerAt;
        if (!new ReminderStore(context).save(reminder)) {
            cancelNotification(context, reminder.id);
            return false;
        }
        return true;
    }

    private static boolean isNoteTrashed(Context context, String noteId) {
        try {
            Models.NoteDoc doc = new Store(context, false).loadNote(noteId);
            return doc == null || doc.meta.deletedAt > 0L;
        } catch (Exception e) {
            return true;
        }
    }

    private static void scheduleOne(Context context, AlarmManager alarms, Reminder reminder) {
        PendingIntent intent = alarmIntent(context, reminder.id, false);
        if (intent == null) return;
        alarms.cancel(intent);
        boolean exact = true;
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                exact = (Boolean) AlarmManager.class.getMethod("canScheduleExactAlarms").invoke(alarms);
            } catch (Exception e) {
                exact = false;
            }
        }
        try {
            if (exact) {
                try {
                    alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAt, intent);
                } catch (SecurityException e) {
                    alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAt, intent);
                }
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAt, intent);
            }
        } catch (Exception ignored) {
            // A revoked exact-alarm grant or a restricted ROM must not crash the host app.
        }
    }

    private static void cancelAlarm(Context context, String reminderId) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        PendingIntent intent = alarmIntent(context, reminderId, true);
        if (intent == null) return;
        if (alarms != null) alarms.cancel(intent);
        intent.cancel();
    }

    private static PendingIntent alarmIntent(Context context, String reminderId, boolean noCreate) {
        if (reminderId == null) return null;
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_ALARM);
        intent.setData(Uri.parse("mine-note-reminder://" + reminderId));
        intent.putExtra(EXTRA_REMINDER_ID, reminderId);
        int flags = PendingIntent.FLAG_IMMUTABLE | (noCreate ? PendingIntent.FLAG_NO_CREATE : PendingIntent.FLAG_UPDATE_CURRENT);
        return PendingIntent.getBroadcast(context, reminderId.hashCode(), intent, flags);
    }

    private static boolean postNotification(Context context, Reminder reminder) {
        Context c = I18n.wrap(context.getApplicationContext());
        if (Build.VERSION.SDK_INT >= 33
                && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
        NotificationManager manager = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                        c.getString(R.string.reminders_notification_channel), NotificationManager.IMPORTANCE_HIGH);
                channel.setDescription(c.getString(R.string.reminders_notification_channel_description));
                manager.createNotificationChannel(channel);
            }
        } catch (Exception e) {
            return false;
        }
        String noteTitle = reminder.noteId;
        String description = reminder.description == null ? "" : reminder.description;
        try {
            Store notes = new Store(c, false);
            Models.NoteDoc doc = notes.loadNote(reminder.noteId);
            if (doc != null && doc.meta.title != null && !doc.meta.title.trim().isEmpty()) noteTitle = doc.meta.title;
        } catch (Exception ignored) {}
        String text = noteTitle + (description.length() == 0 ? "" : "\n" + description);
        Intent open = new Intent(c, MainActivity.class);
        open.setAction(Intent.ACTION_VIEW);
        open.setData(Uri.parse("mine-note-note://" + reminder.noteId + "?reminder=" + reminder.id));
        open.putExtra(NotesWidgetProvider.EXTRA_OPEN_NOTE, reminder.noteId);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int notificationId = notificationId(c, reminder.id);
        PendingIntent content = PendingIntent.getActivity(c, notificationId, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            Notification.Builder builder;
            if (Build.VERSION.SDK_INT >= 26) builder = new Notification.Builder(c, CHANNEL_ID);
            else builder = new Notification.Builder(c);
            builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(reminder.title)
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setContentIntent(content)
                    .setAutoCancel(true)
                    .setCategory(Notification.CATEGORY_REMINDER)
                    .setWhen(System.currentTimeMillis())
                    .setShowWhen(true);
            manager.cancel(notificationId);
            manager.notify(notificationId, builder.build());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void cancelNotification(Context context, String reminderId) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) manager.cancel(notificationId(context, reminderId));
    }

    private static int notificationId(Context context, String reminderId) {
        if (reminderId == null) return 0;
        synchronized (NOTIFICATION_ID_LOCK) {
            SharedPreferences prefs = context.getSharedPreferences(I18n.PREFS_NAME, Context.MODE_PRIVATE);
            String key = "reminder_notification_id_" + reminderId;
            int existing = prefs.getInt(key, 0);
            if (existing != 0) return existing;
            Set<Integer> used = new HashSet<Integer>();
            for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
                if (entry.getKey().startsWith("reminder_notification_id_") && entry.getValue() instanceof Integer) {
                    used.add((Integer) entry.getValue());
                }
            }
            int candidate = reminderId.hashCode();
            if (candidate == 0) candidate = 1;
            while (used.contains(candidate)) candidate = candidate == Integer.MAX_VALUE ? 1 : candidate + 1;
            prefs.edit().putInt(key, candidate).apply();
            return candidate;
        }
    }

    /** Returns true when notifications are already allowed; otherwise requests the runtime permission. */
    public static boolean ensureNotificationPermission(Activity activity) {
        if (Build.VERSION.SDK_INT < 33) return true;
        if (activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return true;
        activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATION_PERMISSION);
        return false;
    }

    public static boolean canScheduleExactAlarms(Context context) {
        if (Build.VERSION.SDK_INT < 31) return true;
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return false;
        try {
            return (Boolean) AlarmManager.class.getMethod("canScheduleExactAlarms").invoke(alarms);
        } catch (Exception e) {
            return false;
        }
    }

    public static void openExactAlarmSettings(Activity activity) {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                activity.startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM));
            } catch (Exception ignored) {}
        }
    }
}
