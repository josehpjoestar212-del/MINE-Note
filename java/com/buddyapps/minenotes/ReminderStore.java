package com.buddyapps.minenotes;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Small local JSON repository for reminders. It never rewrites note documents. */
public final class ReminderStore {
    private static final Object LOCK = new Object();
    private final File file;
    private boolean readFailed;
    private boolean recoveredFromBackup;

    public ReminderStore(Context context) {
        file = new File(new File(context.getFilesDir(), "notecraft"), "reminders.json");
    }

    public List<Reminder> list() {
        synchronized (LOCK) {
            List<Reminder> out = readUnsafe();
            Collections.sort(out, new Comparator<Reminder>() {
                public int compare(Reminder a, Reminder b) {
                    int byTime = Long.compare(a.triggerAt, b.triggerAt);
                    return byTime != 0 ? byTime : a.id.compareTo(b.id);
                }
            });
            return out;
        }
    }

    public List<Reminder> listForNote(String noteId) {
        List<Reminder> out = new ArrayList<Reminder>();
        for (Reminder r : list()) if (r.noteId.equals(noteId)) out.add(r);
        return out;
    }

    public Reminder get(String id) {
        if (id == null) return null;
        for (Reminder r : list()) if (id.equals(r.id)) return r;
        return null;
    }

    public boolean save(Reminder reminder) {
        if (reminder == null || !Store.isValidId(reminder.id)
                || !Store.isValidId(reminder.noteId) || reminder.triggerAt <= 0L) return false;
        synchronized (LOCK) {
            List<Reminder> all = readUnsafe();
            if (readFailed) return false;
            boolean replaced = false;
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).id.equals(reminder.id)) {
                    all.set(i, reminder);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) all.add(reminder);
            reminder.updatedAt = System.currentTimeMillis();
            return writeUnsafe(all);
        }
    }

    public boolean delete(String id) {
        if (id == null) return false;
        synchronized (LOCK) {
            List<Reminder> all = readUnsafe();
            if (readFailed) return false;
            List<Reminder> kept = new ArrayList<Reminder>();
            boolean removed = false;
            for (Reminder r : all) {
                if (r.id.equals(id)) removed = true;
                else kept.add(r);
            }
            return removed && writeUnsafe(kept);
        }
    }

    public int deleteForNote(String noteId) {
        if (noteId == null) return 0;
        synchronized (LOCK) {
            List<Reminder> all = readUnsafe();
            if (readFailed) return 0;
            List<Reminder> kept = new ArrayList<Reminder>();
            int removed = 0;
            for (Reminder r : all) {
                if (r.noteId.equals(noteId)) removed++;
                else kept.add(r);
            }
            if (removed > 0 && !writeUnsafe(kept)) return 0;
            return removed;
        }
    }

    public JSONArray toJsonArray() {
        JSONArray array = new JSONArray();
        for (Reminder reminder : list()) {
            try { array.put(reminder.toJson()); } catch (Exception ignored) {}
        }
        return array;
    }

    /** Merges new reminders without replacing existing IDs; returns -1 on invalid/corrupt data. */
    public int importJson(JSONArray array, Set<String> allowedNoteIds) {
        if (array == null) return 0;
        synchronized (LOCK) {
            List<Reminder> all = readUnsafe();
            if (readFailed) return -1;
            Set<String> ids = new HashSet<String>();
            for (Reminder r : all) ids.add(r.id);
            List<Reminder> additions = new ArrayList<Reminder>();
            for (int i = 0; i < array.length(); i++) {
                Reminder reminder = Reminder.fromJson(array.optJSONObject(i));
                if (reminder == null) return -1;
                if (allowedNoteIds != null && !allowedNoteIds.contains(reminder.noteId)) continue;
                if (ids.contains(reminder.id)) continue;
                ids.add(reminder.id);
                additions.add(reminder);
            }
            if (additions.isEmpty()) return 0;
            all.addAll(additions);
            return writeUnsafe(all) ? additions.size() : -1;
        }
    }

    private List<Reminder> readUnsafe() {
        readFailed = false;
        recoveredFromBackup = false;
        File bak = new File(file.getAbsolutePath() + ".bak");
        if (!file.exists()) {
            if (bak.exists()) {
                List<Reminder> backup = readFile(bak);
                if (backup != null) {
                    recoveredFromBackup = true;
                    return backup;
                }
            }
            return new ArrayList<Reminder>();
        }
        List<Reminder> out = readFile(file);
        if (out != null) return out;
        if (bak.exists()) {
            out = readFile(bak);
            if (out != null) {
                recoveredFromBackup = true;
                return out;
            }
        }
        readFailed = true;
        return new ArrayList<Reminder>();
    }

    private List<Reminder> readFile(File source) {
        try {
            JSONObject root = new JSONObject(readText(source));
            JSONArray array = root.optJSONArray("reminders");
            if (array == null) return new ArrayList<Reminder>();
            List<Reminder> out = new ArrayList<Reminder>();
            for (int i = 0; i < array.length(); i++) {
                Reminder r = Reminder.fromJson(array.optJSONObject(i));
                if (r == null) return null;
                out.add(r);
            }
            return out;
        } catch (Exception ignored) {
            return null;
        }
    }

    private boolean writeUnsafe(List<Reminder> reminders) {
        File tmp = new File(file.getAbsolutePath() + ".tmp");
        File bak = new File(file.getAbsolutePath() + ".bak");
        try {
            JSONArray array = new JSONArray();
            for (Reminder r : reminders) array.put(r.toJson());
            JSONObject root = new JSONObject();
            root.put("format", "notecraft-reminders-v1");
            root.put("reminders", array);
            FileOutputStream fos = new FileOutputStream(tmp);
            try {
                fos.write(root.toString().getBytes("UTF-8"));
                fos.flush();
                fos.getFD().sync();
            } finally {
                fos.close();
            }
            if (recoveredFromBackup) {
                // Keep the known-good backup; only remove the unreadable main file.
                if (file.exists() && !file.delete()) throw new IOException("Corrupt reminder file could not be replaced");
            } else if (file.exists()) {
                if (bak.exists()) bak.delete();
                copy(file, bak);
            }
            if (!tmp.renameTo(file)) throw new IOException("Reminder file rename failed");
            recoveredFromBackup = false;
            return true;
        } catch (Exception e) {
            tmp.delete();
            return false;
        }
    }

    private static String readText(File f) throws IOException {
        FileInputStream in = new FileInputStream(f);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
        } finally {
            in.close();
        }
        return new String(out.toByteArray(), "UTF-8");
    }

    private static void copy(File from, File to) throws IOException {
        FileInputStream in = new FileInputStream(from);
        FileOutputStream out = new FileOutputStream(to);
        try {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            out.flush();
            out.getFD().sync();
        } finally {
            try { in.close(); } catch (Exception ignored) {}
            out.close();
        }
    }
}
