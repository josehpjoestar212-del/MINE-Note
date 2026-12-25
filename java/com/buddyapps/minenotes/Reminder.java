package com.buddyapps.minenotes;

import org.json.JSONException;
import org.json.JSONObject;

/** A reminder belongs to a note by its stable note id; note content is never duplicated here. */
public final class Reminder {
    public String id = Models.uid();
    public String noteId = "";
    public String title = "";
    public String description = "";
    public long triggerAt = 0L;
    public boolean enabled = true;
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = createdAt;
    /** Prevents the same trigger time from posting twice after reboot or rescheduling. */
    public long lastNotifiedTriggerAt = 0L;

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("noteId", noteId);
        o.put("title", title);
        o.put("description", description);
        o.put("triggerAt", triggerAt);
        o.put("enabled", enabled);
        o.put("createdAt", createdAt);
        o.put("updatedAt", updatedAt);
        o.put("lastNotifiedTriggerAt", lastNotifiedTriggerAt);
        return o;
    }

    public static Reminder fromJson(JSONObject o) {
        if (o == null) return null;
        Reminder r = new Reminder();
        r.id = o.optString("id", "");
        r.noteId = o.optString("noteId", "");
        if (!Store.isValidId(r.id) || !Store.isValidId(r.noteId)) return null;
        r.title = o.optString("title", "");
        r.description = o.optString("description", "");
        r.triggerAt = o.optLong("triggerAt", 0L);
        r.enabled = o.optBoolean("enabled", true);
        r.createdAt = o.optLong("createdAt", System.currentTimeMillis());
        r.updatedAt = o.optLong("updatedAt", r.createdAt);
        r.lastNotifiedTriggerAt = o.optLong("lastNotifiedTriggerAt", 0L);
        return r;
    }
}
