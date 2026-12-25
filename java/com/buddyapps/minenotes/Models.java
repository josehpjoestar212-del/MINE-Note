package com.buddyapps.minenotes;

import org.json.*;
import java.util.*;

public class Models {
    public static class Notebook {
        public String id = uid();
        public String name = I18n.t("Defter");
        public long createdAt = System.currentTimeMillis();
        public long updatedAt = createdAt;
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id); o.put("name", name);
            o.put("createdAt", createdAt); o.put("updatedAt", updatedAt);
            return o;
        }
        public static Notebook fromJson(JSONObject o) {
            Notebook n = new Notebook();
            n.id = o.optString("id", uid());
            n.name = o.optString("name", I18n.t("Defter"));
            n.createdAt = o.optLong("createdAt", System.currentTimeMillis());
            n.updatedAt = o.optLong("updatedAt", n.createdAt);
            return n;
        }
    }

    public static class NoteMeta {
        public String id = uid();
        public String notebookId = "";
        public String title = I18n.t("Adsız not");
        public long createdAt = System.currentTimeMillis();
        public long updatedAt = createdAt;
        public long deletedAt = 0L;
        public boolean favorite = false;
        public List<String> tags = new ArrayList<String>();
        public String preview = "";
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id); o.put("notebookId", notebookId); o.put("title", title);
            o.put("createdAt", createdAt); o.put("updatedAt", updatedAt);
            o.put("deletedAt", deletedAt);
            o.put("favorite", favorite); o.put("preview", preview);
            JSONArray ta = new JSONArray(); for (String t: tags) ta.put(t); o.put("tags", ta);
            return o;
        }
        public static NoteMeta fromJson(JSONObject o) {
            NoteMeta n = new NoteMeta();
            n.id = o.optString("id", uid());
            n.notebookId = o.optString("notebookId", "");
            n.title = o.optString("title", I18n.t("Adsız not"));
            n.createdAt = o.optLong("createdAt", System.currentTimeMillis());
            n.updatedAt = o.optLong("updatedAt", n.createdAt);
            n.deletedAt = o.optLong("deletedAt", 0L);
            n.favorite = o.optBoolean("favorite", false);
            n.preview = o.optString("preview", "");
            JSONArray ta = o.optJSONArray("tags");
            if (ta != null) for (int i=0;i<ta.length();i++) n.tags.add(ta.optString(i));
            return n;
        }
    }

    public static class Block {
        public String id = uid();
        public String type = "paragraph"; // paragraph, heading, bullets, numbered, todo, quote, table, image, drawing, chart, comparison, link, divider
        public JSONObject data = new JSONObject();
        /** Blok arka plan rengi (hex, örn "#FFE1BEE7"). Boş = tema varsayılanı. Uygulama vurgu renginden bağımsızdır. */
        public String color = "";
        public Block() {}
        public Block(String type) { this.type = type; }
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id); o.put("type", type); o.put("data", data);
            o.put("color", color == null ? "" : color);
            return o;
        }
        public static Block fromJson(JSONObject o) {
            Block b = new Block();
            b.id = o.optString("id", uid());
            b.type = o.optString("type", "paragraph");
            b.data = o.optJSONObject("data");
            if (b.data == null) b.data = new JSONObject();
            b.color = o.optString("color", "");
            return b;
        }
        public static Block paragraph(String text) {
            Block b = new Block("paragraph");
            try { b.data.put("text", text); } catch (Exception e) {}
            return b;
        }
        public static Block heading(String text, int level) {
            Block b = new Block("heading");
            try { b.data.put("text", text); b.data.put("level", level); } catch (Exception e) {}
            return b;
        }
    }

    public static class NoteDoc {
        public NoteMeta meta = new NoteMeta();
        public List<Block> blocks = new ArrayList<Block>();
        public JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("meta", meta.toJson());
            JSONArray ba = new JSONArray();
            for (Block b: blocks) ba.put(b.toJson());
            o.put("blocks", ba);
            o.put("format", "notecraft-note-v1");
            return o;
        }
        public String toJsonSafe() {
            try { return toJson().toString(); } catch (Exception e) { return "{\"format\":\"notecraft-note-v1\",\"blocks\":[]}"; }
        }
        public static NoteDoc fromJson(JSONObject o) {
            NoteDoc d = new NoteDoc();
            JSONObject m = o.optJSONObject("meta");
            if (m != null) d.meta = NoteMeta.fromJson(m);
            JSONArray ba = o.optJSONArray("blocks");
            if (ba != null) for (int i=0;i<ba.length();i++) {
                JSONObject bo = ba.optJSONObject(i);
                if (bo != null) d.blocks.add(Block.fromJson(bo));
            }
            if (d.blocks.isEmpty()) d.blocks.add(Block.paragraph(""));
            return d;
        }
    }

    public static String uid() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }
}
