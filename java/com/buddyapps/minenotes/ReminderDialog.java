package com.buddyapps.minenotes;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Shared create/edit dialog used by the note editor and the reminder manager. */
public final class ReminderDialog {
    private ReminderDialog() {}

    public static void showForNote(final Activity activity, final Store noteStore,
                                   final String noteId, final Reminder existing, final Runnable onChanged) {
        if (activity == null || noteStore == null || noteId == null) return;
        final Context c = activity;
        final Calendar calendar = Calendar.getInstance();
        if (existing != null) calendar.setTimeInMillis(existing.triggerAt);
        else {
            calendar.add(Calendar.HOUR_OF_DAY, 1);
            calendar.set(Calendar.SECOND, 0);
            calendar.set(Calendar.MILLISECOND, 0);
        }

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(c, 20), dp(c, 12), dp(c, 20), dp(c, 8));
        final EditText title = Ui.editText(c, c.getString(R.string.reminders_title_hint));
        title.setText(existing == null ? "" : existing.title);
        box.addView(title);
        final EditText description = Ui.editText(c, c.getString(R.string.reminders_description_hint));
        description.setText(existing == null ? "" : existing.description);
        box.addView(description);

        final Button[] dateTimeButtons = new Button[2];
        final Button dateButton = Ui.button(c, "", new View.OnClickListener() {
            public void onClick(View v) {
                DatePickerDialog picker = new DatePickerDialog(c,
                        new DatePickerDialog.OnDateSetListener() {
                            public void onDateSet(android.widget.DatePicker view, int year, int month, int day) {
                                calendar.set(Calendar.YEAR, year);
                                calendar.set(Calendar.MONTH, month);
                                calendar.set(Calendar.DAY_OF_MONTH, day);
                                updateButtons(c, calendar, dateTimeButtons[0], dateTimeButtons[1]);
                            }
                        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
                        calendar.get(Calendar.DAY_OF_MONTH));
                picker.show();
            }
        });
        final Button timeButton = Ui.button(c, "", new View.OnClickListener() {
            public void onClick(View v) {
                TimePickerDialog picker = new TimePickerDialog(c,
                        new TimePickerDialog.OnTimeSetListener() {
                            public void onTimeSet(android.widget.TimePicker view, int hour, int minute) {
                                calendar.set(Calendar.HOUR_OF_DAY, hour);
                                calendar.set(Calendar.MINUTE, minute);
                                calendar.set(Calendar.SECOND, 0);
                                calendar.set(Calendar.MILLISECOND, 0);
                                updateButtons(c, calendar, dateTimeButtons[0], dateTimeButtons[1]);
                            }
                        }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true);
                picker.show();
            }
        });
        dateTimeButtons[0] = dateButton;
        dateTimeButtons[1] = timeButton;
        dateButton.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        timeButton.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(dateButton);
        box.addView(timeButton);
        updateButtons(c, calendar, dateButton, timeButton);

        final boolean[] enabled = {existing == null || existing.enabled};
        Button enabledButton = null;
        if (existing != null) {
            enabledButton = Ui.button(c, enabled[0] ? c.getString(R.string.reminders_disable) : c.getString(R.string.reminders_enable),
                    new View.OnClickListener() {
                        public void onClick(View v) {
                            enabled[0] = !enabled[0];
                            ((Button) v).setText(enabled[0] ? c.getString(R.string.reminders_disable) : c.getString(R.string.reminders_enable));
                        }
                    });
            box.addView(enabledButton);
        }

        final AlertDialog dialog = Ui.dialogBuilder(c)
                .setTitle(c.getString(existing == null ? R.string.reminders_add : R.string.reminders_edit))
                .setView(box)
                .setPositiveButton(c.getString(R.string.common_save), null)
                .setNegativeButton(c.getString(R.string.common_cancel), null)
                .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String titleValue = title.getText().toString().trim();
                if (titleValue.length() == 0) {
                    Toast.makeText(activity, R.string.reminders_title_required, Toast.LENGTH_SHORT).show();
                    return;
                }
                if (calendar.getTimeInMillis() <= System.currentTimeMillis()) {
                    Toast.makeText(activity, R.string.reminders_past_error, Toast.LENGTH_LONG).show();
                    return;
                }
                Reminder reminder = existing == null ? new Reminder() : existing;
                long previousTrigger = existing == null ? 0L : existing.triggerAt;
                reminder.noteId = noteId;
                reminder.title = titleValue;
                reminder.description = description.getText().toString().trim();
                reminder.triggerAt = calendar.getTimeInMillis();
                reminder.enabled = enabled[0];
                if (existing == null) {
                    reminder.createdAt = System.currentTimeMillis();
                    reminder.lastNotifiedTriggerAt = 0L;
                } else if (previousTrigger != reminder.triggerAt) {
                    reminder.lastNotifiedTriggerAt = 0L;
                }
                if (!new ReminderStore(activity).save(reminder)) {
                    Toast.makeText(activity, R.string.reminders_save_error, Toast.LENGTH_LONG).show();
                    return;
                }
                ReminderScheduler.rescheduleAll(activity);
                if (!ReminderScheduler.ensureNotificationPermission(activity)) {
                    Toast.makeText(activity, R.string.reminders_permission_message, Toast.LENGTH_LONG).show();
                }
                if (onChanged != null) onChanged.run();
                dialog.dismiss();
            }
        });
    }

    private static void updateButtons(Context c, Calendar calendar, Button dateButton, Button timeButton) {
        Locale locale = I18n.localeFor(I18n.getLanguage(c));
        dateButton.setText(c.getString(R.string.reminders_date) + ": "
                + new SimpleDateFormat("dd MMM yyyy", locale).format(new Date(calendar.getTimeInMillis())));
        timeButton.setText(c.getString(R.string.reminders_time) + ": "
                + new SimpleDateFormat("HH:mm", locale).format(new Date(calendar.getTimeInMillis())));
    }

    public static String formatDateTime(Context context, long milliseconds) {
        return new SimpleDateFormat("dd MMM yyyy HH:mm",
                I18n.localeFor(I18n.getLanguage(context))).format(new Date(milliseconds));
    }

    private static int dp(Context context, int value) {
        return Ui.dp(context, value);
    }
}
