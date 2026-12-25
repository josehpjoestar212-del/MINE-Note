package com.buddyapps.minenotes;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

import java.util.ArrayList;
import java.util.List;

/**
 * Widget A: gösterilecek notları kullanıcı seçer; başlık + önizleme doğrudan widget'ta görünür.
 * Seçim "notecraft" SharedPreferences / "widget_note_ids" anahtarında virgülle saklanır.
 */
public class NotesWidgetProvider extends AppWidgetProvider {
    private static final String PREFS = "notecraft";
    private static final String KEY_SELECTED = "widget_note_ids";
    public static final String EXTRA_OPEN_NOTE = "open_note_id";
    private static final int MAX_ROWS = 5;

    public static List<String> selectedIds(Context ctx) {
        List<String> ids = new ArrayList<String>();
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = p.getString(KEY_SELECTED, "");
        if (raw == null || raw.trim().isEmpty()) return ids;
        String[] parts = raw.split(",");
        for (String s : parts) {
            s = s == null ? "" : s.trim();
            if (!s.isEmpty()) ids.add(s);
        }
        return ids;
    }

    public static void setSelectedIds(Context ctx, List<String> ids) {
        StringBuilder sb = new StringBuilder();
        if (ids != null) {
            for (String id : ids) {
                if (id == null || id.trim().isEmpty()) continue;
                if (sb.length() > 0) sb.append(",");
                sb.append(id.trim());
            }
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_SELECTED, sb.toString()).apply();
        refresh(ctx);
    }

    public static boolean toggle(Context ctx, String noteId) {
        List<String> ids = selectedIds(ctx);
        boolean added = !ids.contains(noteId);
        if (added) ids.add(noteId);
        else ids.remove(noteId);
        setSelectedIds(ctx, ids);
        return added;
    }

    public static void refresh(Context ctx) {
        if (ctx == null) return;
        int[] ids = AppWidgetManager.getInstance(ctx)
                .getAppWidgetIds(new ComponentName(ctx, NotesWidgetProvider.class));
        if (ids == null || ids.length == 0) return;
        Intent i = new Intent(ctx, NotesWidgetProvider.class);
        i.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
        ctx.sendBroadcast(i);
    }

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] appWidgetIds) {
        ctx = I18n.wrap(ctx);
        if (appWidgetIds == null) return;
        for (int id : appWidgetIds) updateOne(ctx, mgr, id);
    }

    private static void updateOne(Context ctx, AppWidgetManager mgr, int widgetId) {
        RemoteViews views = new RemoteViews(ctx.getPackageName(), R.layout.widget_notes);
        Store store = null;
        try { store = new Store(ctx, false); } catch (Exception ignored) {}
        List<String> chosen = selectedIds(ctx);
        int shown = 0;
        if (store != null) {
            for (String noteId : chosen) {
                if (shown >= MAX_ROWS) break;
                Models.NoteDoc doc = store.loadNote(noteId);
                if (doc == null || doc.meta.deletedAt > 0L) continue;
                String title = doc.meta.title == null || doc.meta.title.trim().isEmpty()
                        ? ctx.getString(R.string.untitled_note) : doc.meta.title;
                String sub = doc.meta.preview == null || doc.meta.preview.trim().isEmpty()
                        ? ctx.getString(R.string.empty_note) : doc.meta.preview;
                RemoteViews row = new RemoteViews(ctx.getPackageName(), R.layout.widget_row);
                row.setTextViewText(R.id.row_title, title);
                row.setTextViewText(R.id.row_sub, sub);
                Intent open = new Intent(ctx, MainActivity.class);
                open.putExtra(EXTRA_OPEN_NOTE, noteId);
                open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent pi = PendingIntent.getActivity(ctx, shown + 1, open,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                row.setOnClickPendingIntent(R.id.widget_row, pi);
                views.addView(R.id.widget_root, row);
                shown++;
            }
        }
        if (shown == 0) {
            RemoteViews row = new RemoteViews(ctx.getPackageName(), R.layout.widget_row);
            row.setTextViewText(R.id.row_title, ctx.getString(R.string.widget_no_selected));
            row.setTextViewText(R.id.row_sub, ctx.getString(R.string.widget_no_selected_hint));
            views.addView(R.id.widget_root, row);
        }
        mgr.updateAppWidget(widgetId, views);
    }
}
