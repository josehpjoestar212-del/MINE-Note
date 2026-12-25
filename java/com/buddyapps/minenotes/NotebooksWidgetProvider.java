package com.buddyapps.minenotes;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import java.util.List;

/** Widget B: mevcut defterleri ve not sayılarını gösterir. */
public class NotebooksWidgetProvider extends AppWidgetProvider {
    public static final String EXTRA_OPEN_NOTEBOOK = "open_notebook_id";
    private static final int MAX_ROWS = 5;

    public static void refresh(Context ctx) {
        if (ctx == null) return;
        int[] ids = AppWidgetManager.getInstance(ctx)
                .getAppWidgetIds(new ComponentName(ctx, NotebooksWidgetProvider.class));
        if (ids == null || ids.length == 0) return;
        Intent i = new Intent(ctx, NotebooksWidgetProvider.class);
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
        RemoteViews views = new RemoteViews(ctx.getPackageName(), R.layout.widget_notebooks);
        Store store = null;
        try { store = new Store(ctx, false); } catch (Exception ignored) {}
        int shown = 0;
        if (store != null) {
            List<Models.Notebook> notebooks = store.listNotebooks();
            List<Models.NoteMeta> allNotes = store.listNotes();
            for (int i = 0; i < notebooks.size() && shown < MAX_ROWS; i++) {
                Models.Notebook nb = notebooks.get(i);
                if (nb == null) continue;
                int count = 0;
                for (Models.NoteMeta m : allNotes) {
                    if (nb.id != null && nb.id.equals(m.notebookId)) count++;
                }
                RemoteViews row = new RemoteViews(ctx.getPackageName(), R.layout.widget_row);
                row.setTextViewText(R.id.row_title, nb.name == null ? ctx.getString(R.string.untitled_note) : nb.name);
                row.setTextViewText(R.id.row_sub, I18n.noteCount(ctx, count));
                Intent open = new Intent(ctx, MainActivity.class);
                open.putExtra(EXTRA_OPEN_NOTEBOOK, nb.id);
                open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent pi = PendingIntent.getActivity(ctx, shown + 1, open,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                row.setOnClickPendingIntent(R.id.widget_row, pi);
                views.addView(R.id.widget_nb_root, row);
                shown++;
            }
        }
        if (shown == 0) {
            RemoteViews row = new RemoteViews(ctx.getPackageName(), R.layout.widget_row);
            row.setTextViewText(R.id.row_title, ctx.getString(R.string.widget_no_notebooks));
            row.setTextViewText(R.id.row_sub, ctx.getString(R.string.widget_no_notebooks_hint));
            views.addView(R.id.widget_nb_root, row);
        }
        mgr.updateAppWidget(widgetId, views);
    }
}
