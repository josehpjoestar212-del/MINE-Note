package com.buddyapps.minenotes;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Local reminder management screen. It uses the same palette and controls as MINE Note. */
public final class ReminderActivity extends Activity {
    private Store noteStore;
    private ReminderStore reminderStore;
    private boolean dark;
    private LinearLayout list;

    @Override protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(I18n.wrap(newBase));
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        dark = Ui.isDark(this);
        setTheme(dark ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
        noteStore = new Store(this, false);
        reminderStore = new ReminderStore(this);
        buildUi();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Ui.applyTheme(this, root, dark);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(12), dp(10), dp(12), dp(10));
        Button back = Ui.button(this, "‹", new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        toolbar.addView(back);
        TextView title = Ui.headline(this, getString(R.string.reminders_title), dark);
        title.setTextColor(Ui.palette(this, dark).onSurface);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        toolbar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button add = Ui.button(this, "+", new View.OnClickListener() {
            public void onClick(View v) { showNotePicker(); }
        });
        add.setContentDescription(getString(R.string.reminders_add));
        toolbar.addView(add);
        root.addView(toolbar);

        if (!ReminderScheduler.canScheduleExactAlarms(this)) {
            TextView warning = Ui.label(this, getString(R.string.reminders_exact_alarm_unavailable), dark);
            warning.setTextColor(Ui.palette(this, dark).onSurfaceVariant);
            warning.setPadding(dp(16), dp(4), dp(16), dp(4));
            root.addView(warning);
            Button exact = Ui.button(this, getString(R.string.reminders_exact_alarm_settings), new View.OnClickListener() {
                public void onClick(View v) { ReminderScheduler.openExactAlarmSettings(ReminderActivity.this); }
            });
            root.addView(exact);
        }

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(4), dp(12), dp(24));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        refresh();
    }

    @Override protected void onResume() {
        super.onResume();
        ReminderScheduler.rescheduleAll(this);
        if (list != null) refresh();
    }

    private void refresh() {
        if (list == null) return;
        list.removeAllViews();
        List<Reminder> all = reminderStore.list();
        if (all.isEmpty()) {
            list.addView(info(getString(R.string.reminders_none)));
            return;
        }
        long now = System.currentTimeMillis();
        Calendar today = Calendar.getInstance();
        today.set(Calendar.HOUR_OF_DAY, 0);
        today.set(Calendar.MINUTE, 0);
        today.set(Calendar.SECOND, 0);
        today.set(Calendar.MILLISECOND, 0);
        long dayStart = today.getTimeInMillis();
        Calendar tomorrow = Calendar.getInstance();
        tomorrow.setTimeInMillis(dayStart);
        tomorrow.add(Calendar.DAY_OF_YEAR, 1);
        long dayEnd = tomorrow.getTimeInMillis();
        List<Reminder> disabled = new ArrayList<Reminder>();
        List<Reminder> todayItems = new ArrayList<Reminder>();
        List<Reminder> upcoming = new ArrayList<Reminder>();
        List<Reminder> past = new ArrayList<Reminder>();
        for (Reminder r : all) {
            if (!r.enabled) disabled.add(r);
            else if (r.triggerAt >= dayStart && r.triggerAt < dayEnd) todayItems.add(r);
            else if (r.triggerAt >= dayEnd) upcoming.add(r);
            else past.add(r);
        }
        addSection(getString(R.string.reminders_today), todayItems, now);
        addSection(getString(R.string.reminders_upcoming), upcoming, now);
        addSection(getString(R.string.reminders_past), past, now);
        addSection(getString(R.string.reminders_disabled), disabled, now);
    }

    private void addSection(String title, List<Reminder> reminders, long now) {
        if (reminders.isEmpty()) return;
        list.addView(Ui.sectionHeader(this, title, dark));
        for (Reminder reminder : reminders) list.addView(card(reminder, now));
    }

    private View card(final Reminder reminder, long now) {
        LinearLayout card = Ui.makeCard(this, dark);
        TextView title = Ui.title(this, reminder.title, dark);
        title.setTextColor(Ui.palette(this, dark).onSurface);
        card.addView(title);
        String noteTitle = reminder.noteId;
        try {
            Models.NoteDoc doc = noteStore.loadNote(reminder.noteId);
            if (doc != null && doc.meta.title != null && !doc.meta.title.trim().isEmpty()) noteTitle = doc.meta.title;
        } catch (Exception ignored) {}
        TextView meta = Ui.label(this,
                ReminderDialog.formatDateTime(this, reminder.triggerAt) + " • " + noteTitle, dark);
        meta.setTextColor(Ui.palette(this, dark).onSurfaceVariant);
        card.addView(meta);
        if (reminder.description != null && reminder.description.length() > 0) {
            TextView description = Ui.bodyLarge(this, reminder.description, dark);
            description.setTextColor(Ui.palette(this, dark).onSurfaceVariant);
            card.addView(description);
        }
        TextView status = Ui.label(this, statusText(reminder, now), dark);
        status.setTextColor(Ui.palette(this, dark).primary);
        card.addView(status);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.addView(actionButton(getString(R.string.reminders_edit), new View.OnClickListener() {
            public void onClick(View v) {
                ReminderDialog.showForNote(ReminderActivity.this, noteStore, reminder.noteId, reminder,
                        new Runnable() { public void run() { refresh(); } });
            }
        }));
        actions.addView(actionButton(getString(reminder.enabled ? R.string.reminders_disable : R.string.reminders_enable),
                new View.OnClickListener() {
                    public void onClick(View v) {
                        if (!reminder.enabled && reminder.triggerAt <= System.currentTimeMillis()) {
                            Toast.makeText(ReminderActivity.this, R.string.reminders_past_error, Toast.LENGTH_LONG).show();
                            return;
                        }
                        ReminderScheduler.setEnabled(ReminderActivity.this, reminder, !reminder.enabled);
                        refresh();
                    }
                }));
        actions.addView(actionButton(getString(R.string.common_delete), new View.OnClickListener() {
            public void onClick(View v) { confirmDelete(reminder); }
        }));
        card.addView(actions);
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openNote(reminder.noteId); }
        });
        return card;
    }

    private Button actionButton(String label, View.OnClickListener listener) {
        Button button = Ui.button(this, label, false, dark, listener);
        button.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return button;
    }

    private String statusText(Reminder reminder, long now) {
        if (!reminder.enabled) return getString(R.string.reminders_status_disabled);
        if (reminder.triggerAt < now) return getString(R.string.reminders_status_past);
        return getString(R.string.reminders_status_enabled);
    }

    private TextView info(String text) {
        TextView view = Ui.bodyLarge(this, text, dark);
        view.setTextColor(Ui.palette(this, dark).onSurfaceVariant);
        view.setPadding(dp(8), dp(16), dp(8), dp(16));
        return view;
    }

    private void confirmDelete(final Reminder reminder) {
        Ui.dialogBuilder(this)
                .setTitle(getString(R.string.reminders_delete))
                .setMessage(getString(R.string.reminders_delete_message, reminder.title))
                .setPositiveButton(getString(R.string.common_delete), new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        ReminderScheduler.delete(ReminderActivity.this, reminder.id);
                        refresh();
                    }
                })
                .setNegativeButton(getString(R.string.common_cancel), null)
                .show();
    }

    private void showNotePicker() {
        final List<Models.NoteMeta> notes = noteStore.listNotes();
        if (notes.isEmpty()) {
            Toast.makeText(this, R.string.reminders_no_notes, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[notes.size()];
        for (int i = 0; i < notes.size(); i++) labels[i] = notes.get(i).title;
        Ui.dialogBuilder(this).setTitle(getString(R.string.reminders_select_note)).setItems(labels,
                new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        final String noteId = notes.get(which).id;
                        ReminderDialog.showForNote(ReminderActivity.this, noteStore, noteId, null,
                                new Runnable() { public void run() { refresh(); } });
                    }
                }).show();
    }

    private void openNote(String noteId) {
        Intent intent = new Intent(this, MainActivity.class);
        intent.putExtra(NotesWidgetProvider.EXTRA_OPEN_NOTE, noteId);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == ReminderScheduler.REQUEST_NOTIFICATION_PERMISSION) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            Toast.makeText(this, granted ? R.string.reminders_permission_granted : R.string.reminders_permission_denied,
                    Toast.LENGTH_LONG).show();
        }
    }

    private int dp(int value) { return Ui.dp(this, value); }
}
