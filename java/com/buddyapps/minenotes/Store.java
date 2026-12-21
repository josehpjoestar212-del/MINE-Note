package com.buddyapps.minenotes;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.util.*;

public class Store {
    public static final long TRASH_RETENTION_MS = 5L * 24L * 60L * 60L * 1000L;
    private static final long STALE_TEMP_ATTACHMENT_MS = 24L * 60L * 60L * 1000L;
    private static final Locale TR_LOCALE = new Locale("tr", "TR");
    private final File root;
    private final File notebooksFile;
    private final File notesDir;
    private final File attachDir;

    public Store(Context ctx) {
        root = new File(ctx.getFilesDir(), "notecraft");
        notebooksFile = new File(root, "notebooks.json");
        notesDir = new File(root, "notes");
        attachDir = new File(root, "attachments");
        if (!notesDir.exists()) notesDir.mkdirs();
        if (!attachDir.exists()) attachDir.mkdirs();
        seedIfNeeded();
        cleanupOrphanAttachments();
    }

    private void seedIfNeeded() {
        List<Models.Notebook> nbs = listNotebooks();
        if (nbs.isEmpty()) {
            Models.Notebook nb = new Models.Notebook();
            nb.name = "Kişisel";
            saveNotebooks(Collections.singletonList(nb));
            Models.NoteDoc doc = new Models.NoteDoc();
            doc.meta.notebookId = nb.id;
            doc.meta.title = "MINE Note.a hoş geldin";
            doc.blocks.clear();
            doc.blocks.add(Models.Block.heading("MINE Note", 1));
            doc.blocks.add(Models.Block.paragraph("Bu not uygulaması metin, liste, tablo, çizim, grafik ve karşılaştırma bloklarını aynı notta tutabilir."));
            Models.Block todo = BlockRegistry.create(BlockRegistry.TODO);
            try {
                todo.data.put("items", new JSONArray().put(new JSONObject().put("text","Bir not oluştur").put("checked",true)).put(new JSONObject().put("text","Bir çizim ekle").put("checked",false)));
            } catch (Exception e) {}
            doc.blocks.add(todo);
            saveNote(doc);
        }
    }

    public synchronized List<Models.Notebook> listNotebooks() {
        List<Models.Notebook> out = new ArrayList<Models.Notebook>();
        JSONArray a = readArray(notebooksFile);
        for (int i=0;i<a.length();i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) out.add(Models.Notebook.fromJson(o));
        }
        if (out.isEmpty()) return out;
        Collections.sort(out, new Comparator<Models.Notebook>() {
            public int compare(Models.Notebook a, Models.Notebook b) { return a.name.compareToIgnoreCase(b.name); }
        });
        return out;
    }

    public synchronized boolean saveNotebooks(List<Models.Notebook> nbs) {
        JSONArray a = new JSONArray();
        for (Models.Notebook n: nbs) try { a.put(n.toJson()); } catch (Exception e) {}
        try { atomicWrite(notebooksFile, a.toString()); return true; } catch (Exception e) { e.printStackTrace(); return false; }
    }

    public synchronized Models.Notebook addNotebook(String name) {
        List<Models.Notebook> nbs = listNotebooks();
        Models.Notebook nb = new Models.Notebook();
        nb.name = (name == null || name.trim().isEmpty()) ? "Yeni defter" : name.trim();
        nbs.add(nb);
        saveNotebooks(nbs);
        return nb;
    }

    public synchronized void renameNotebook(String id, String name) {
        List<Models.Notebook> nbs = listNotebooks();
        for (Models.Notebook n: nbs) if (n.id.equals(id)) { n.name = name; n.updatedAt = System.currentTimeMillis(); }
        saveNotebooks(nbs);
    }

    public synchronized void deleteNotebook(String id) {
        List<Models.Notebook> nbs = listNotebooks();
        List<Models.Notebook> keep = new ArrayList<Models.Notebook>();
        for (Models.Notebook n: nbs) if (!n.id.equals(id)) keep.add(n);
        saveNotebooks(keep);
        for (Models.NoteMeta m: listNotes()) if (id.equals(m.notebookId)) moveToTrash(m.id);
    }

    public synchronized List<Models.NoteMeta> listAllNotesIncludingTrash() {
        List<Models.NoteMeta> out = new ArrayList<Models.NoteMeta>();
        File[] fs = notesDir.listFiles();
        if (fs == null) return out;
        for (File f: fs) {
            if (!f.getName().endsWith(".json")) continue;
            try {
                JSONObject o = new JSONObject(readText(f));
                JSONObject m = o.optJSONObject("meta");
                if (m != null) out.add(Models.NoteMeta.fromJson(m));
            } catch (Exception e) {
                File bak = new File(f.getAbsolutePath() + ".bak");
                if (bak.exists()) {
                    try {
                        JSONObject o = new JSONObject(readText(bak));
                        JSONObject m = o.optJSONObject("meta");
                        if (m != null) out.add(Models.NoteMeta.fromJson(m));
                    } catch (Exception ignored) {}
                }
            }
        }
        return out;
    }

    public synchronized List<Models.NoteMeta> listNotes() {
        List<Models.NoteMeta> out = new ArrayList<Models.NoteMeta>();
        for (Models.NoteMeta m : listAllNotesIncludingTrash()) {
            if (m.deletedAt <= 0L) out.add(m);
        }
        Collections.sort(out, new Comparator<Models.NoteMeta>() {
            public int compare(Models.NoteMeta a, Models.NoteMeta b) {
                if (a.favorite != b.favorite) return a.favorite ? -1 : 1;
                return Long.compare(b.updatedAt, a.updatedAt);
            }
        });
        return out;
    }

    public synchronized List<Models.NoteMeta> listTrashedNotes() {
        List<Models.NoteMeta> out = new ArrayList<Models.NoteMeta>();
        for (Models.NoteMeta m : listAllNotesIncludingTrash()) {
            if (m.deletedAt > 0L) out.add(m);
        }
        Collections.sort(out, new Comparator<Models.NoteMeta>() {
            public int compare(Models.NoteMeta a, Models.NoteMeta b) {
                return Long.compare(b.deletedAt, a.deletedAt);
            }
        });
        return out;
    }

    public synchronized List<Models.NoteMeta> listNotes(String notebookId) {
        List<Models.NoteMeta> all = listNotes();
        List<Models.NoteMeta> out = new ArrayList<Models.NoteMeta>();
        for (Models.NoteMeta m: all) if (notebookId == null || notebookId.equals(m.notebookId)) out.add(m);
        return out;
    }

    public synchronized Models.NoteDoc loadNote(String id) {
        File f = noteFile(id);
        try {
            if (!f.exists()) return null;
            return Models.NoteDoc.fromJson(new JSONObject(readText(f)));
        } catch (Exception e) {
            File bak = new File(f.getAbsolutePath()+".bak");
            if (bak.exists()) try { return Models.NoteDoc.fromJson(new JSONObject(readText(bak))); } catch (Exception e2) {}
            return null;
        }
    }

    public synchronized boolean saveNote(Models.NoteDoc doc) {
        doc.meta.updatedAt = System.currentTimeMillis();
        doc.meta.preview = makePreview(doc);
        File f = noteFile(doc.meta.id);
        try {
            atomicWrite(f, doc.toJson().toString(2));
            return true;
        } catch (Exception e) {
            try {
                atomicWrite(f, doc.toJsonSafe());
                return true;
            } catch (Exception e2) {
                e2.printStackTrace();
                return false;
            }
        }
    }

    private String makePreview(Models.NoteDoc doc) {
        StringBuilder sb = new StringBuilder();
        for (Models.Block b: doc.blocks) {
            sb.append(BlockRegistry.preview(b));
            if (sb.length() > 90) break;
        }
        String s = sb.toString().trim().replace("\n"," ");
        return s.length() > 90 ? s.substring(0,90) + "…" : s;
    }

    public synchronized void deleteNote(String id) {
        moveToTrash(id);
    }

    public synchronized boolean moveToTrash(String id) {
        Models.NoteDoc doc = loadNote(id);
        if (doc == null) return false;
        doc.meta.deletedAt = System.currentTimeMillis();
        return saveNote(doc);
    }

    public synchronized boolean restoreFromTrash(String id) {
        Models.NoteDoc doc = loadNote(id);
        if (doc == null) return false;
        doc.meta.deletedAt = 0L;
        List<Models.Notebook> nbs = listNotebooks();
        boolean found = false;
        if (doc.meta.notebookId != null && !doc.meta.notebookId.isEmpty()) {
            for (Models.Notebook nb : nbs) {
                if (doc.meta.notebookId.equals(nb.id)) { found = true; break; }
            }
        }
        if (!found) {
            if (nbs.isEmpty()) {
                Models.Notebook def = addNotebook("Kişisel");
                doc.meta.notebookId = def.id;
            } else {
                doc.meta.notebookId = nbs.get(0).id;
            }
        }
        return saveNote(doc);
    }

    public synchronized void deleteNotePermanently(String id) {
        File f = noteFile(id);
        File bak = new File(f.getAbsolutePath()+".bak");
        if (f.exists()) f.delete();
        if (bak.exists()) bak.delete();
        cleanupOrphanAttachments();
    }

    public synchronized int purgeExpiredTrash() {
        long now = System.currentTimeMillis();
        int purged = 0;
        File[] fs = notesDir.listFiles();
        if (fs == null) return 0;
        for (File f : fs) {
            if (!f.getName().endsWith(".json")) continue;
            try {
                JSONObject o = new JSONObject(readText(f));
                JSONObject m = o.optJSONObject("meta");
                if (m == null) continue;
                Models.NoteMeta meta = Models.NoteMeta.fromJson(m);
                if (meta.deletedAt > 0L && (now - meta.deletedAt) >= TRASH_RETENTION_MS) {
                    File bak = new File(f.getAbsolutePath() + ".bak");
                    if (f.delete()) {
                        if (bak.exists()) bak.delete();
                        purged++;
                    }
                }
            } catch (Exception ignored) {
                // Bozuk JSON'a dokunma; yanlışlıkla veri silinmesin.
            }
        }
        if (purged > 0) cleanupOrphanAttachments();
        return purged;
    }

    public synchronized int emptyTrash() {
        int removed = 0;
        for (Models.NoteMeta m : listTrashedNotes()) {
            File f = noteFile(m.id);
            File bak = new File(f.getAbsolutePath() + ".bak");
            if (f.exists() && f.delete()) removed++;
            if (bak.exists()) bak.delete();
        }
        if (removed > 0) cleanupOrphanAttachments();
        return removed;
    }

    public synchronized void cleanupOrphanAttachments() {
        Set<String> used = new HashSet<String>();
        File[] fs = notesDir.listFiles();
        if (fs != null) {
            for (File f: fs) {
                if (!f.getName().endsWith(".json")) continue;
                Models.NoteDoc d = null;
                try {
                    d = Models.NoteDoc.fromJson(new JSONObject(readText(f)));
                } catch (Exception e) {
                    File bak = new File(f.getAbsolutePath() + ".bak");
                    if (bak.exists()) {
                        try { d = Models.NoteDoc.fromJson(new JSONObject(readText(bak))); } catch (Exception ignored) {}
                    }
                }
                if (d == null) {
                    // Herhangi bir not JSON'u bozuksa yetim temizliğini iptal et; diğer notların ekleri silinmesin.
                    return;
                }
                for (Models.Block b: d.blocks) {
                    String name = BlockRegistry.attachmentName(b);
                    if (name != null && !name.isEmpty()) used.add(safeAttachmentName(name));
                }
            }
        }
        File[] as = attachDir.listFiles();
        if (as == null) return;
        long now = System.currentTimeMillis();
        for (File a: as) {
            if (!a.isFile()) continue;
            if (a.getName().endsWith(".tmp")) {
                if (now - a.lastModified() >= STALE_TEMP_ATTACHMENT_MS) a.delete();
            } else if (!used.contains(a.getName())) {
                a.delete();
            }
        }
    }

    public synchronized Models.NoteDoc createNote(String notebookId, String title) {
        Models.NoteDoc doc = new Models.NoteDoc();
        doc.meta.notebookId = notebookId;
        doc.meta.title = (title == null || title.trim().isEmpty()) ? "Adsız not" : title.trim();
        doc.blocks.clear();
        doc.blocks.add(Models.Block.paragraph(""));
        saveNote(doc);
        return doc;
    }

    public synchronized void moveNote(String noteId, String notebookId) {
        Models.NoteDoc doc = loadNote(noteId);
        if (doc == null) return;
        doc.meta.notebookId = notebookId;
        saveNote(doc);
    }

    public File attachmentsDir() { return attachDir; }

    /** Ek adlarını yol traversal ve özel karakter kaynaklı hatalardan korur. */
    public static String safeAttachmentName(String name) {
        if (name == null || name.trim().isEmpty()) return "attachment";
        String base = new File(name).getName();
        base = base.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (base.length() == 0 || ".".equals(base) || "..".equals(base)) base = "attachment";
        return base;
    }

    private static String safeExtension(String ext) {
        if (ext == null) return "bin";
        String value = ext.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return value.length() == 0 ? "bin" : value;
    }

    public synchronized File createAttachmentTempFile(String ext) throws IOException {
        File tmp = new File(attachDir, "att_" + Models.uid() + "." + safeExtension(ext) + ".tmp");
        if (!tmp.createNewFile()) throw new IOException("Geçici ek dosyası oluşturulamadı");
        return tmp;
    }

    public synchronized File commitAttachment(File tmp) throws IOException {
        if (tmp == null || !tmp.exists()) throw new IOException("Geçici ek dosyası bulunamadı");
        String name = tmp.getName();
        if (name.endsWith(".tmp")) name = name.substring(0, name.length() - 4);
        File out = new File(attachDir, safeAttachmentName(name));
        if (out.exists() && !out.delete()) throw new IOException("Mevcut ek dosyası değiştirilemedi");
        if (!tmp.renameTo(out)) {
            try {
                copyFile(tmp, out);
            } catch (IOException e) {
                out.delete();
                throw e;
            }
            tmp.delete();
        }
        return out;
    }

    public synchronized void discardAttachment(File file) {
        if (file == null || !file.exists()) return;
        try {
            File parent = file.getCanonicalFile().getParentFile();
            if (parent != null && parent.equals(attachDir.getCanonicalFile())) file.delete();
        } catch (Exception ignored) {}
    }

    /** Doğrulama tamamlanana kadar .tmp olarak tutar; backup/orphan temizlikten muaf tutulur. */
    public synchronized File writeAttachmentTemp(InputStream in, String ext) throws IOException {
        if (in == null) throw new IOException("Dosya açılamadı");
        File tmp = createAttachmentTempFile(ext);
        try {
            FileOutputStream fos = new FileOutputStream(tmp);
            try {
                byte[] buf = new byte[8192]; int r;
                while ((r = in.read(buf)) != -1) fos.write(buf, 0, r);
                fos.flush(); fos.getFD().sync();
            } finally {
                try { fos.close(); } catch (Exception ignored) {}
            }
            return tmp;
        } catch (IOException e) {
            discardAttachment(tmp);
            throw e;
        } catch (RuntimeException e) {
            discardAttachment(tmp);
            throw e;
        }
    }

    public synchronized File importAttachment(InputStream in, String ext) throws IOException {
        File tmp = writeAttachmentTemp(in, ext);
        try {
            return commitAttachment(tmp);
        } catch (IOException e) {
            discardAttachment(tmp);
            throw e;
        } catch (RuntimeException e) {
            discardAttachment(tmp);
            throw e;
        }
    }

    public File attachmentFile(String name) { return new File(attachDir, safeAttachmentName(name)); }

    private static String normTr(String s) {
        if (s == null) return "";
        return s.toLowerCase(TR_LOCALE).replace("\u0307", "");
    }

    public synchronized List<Models.NoteMeta> search(String query, String notebookId) {
        String q = normTr(query).trim();
        List<Models.NoteMeta> base = listNotes(notebookId);
        if (q.isEmpty()) return base;
        List<Models.NoteMeta> out = new ArrayList<Models.NoteMeta>();
        for (Models.NoteMeta m: base) {
            if (contains(m.title, q) || contains(m.preview, q) || containsTags(m.tags, q)) { out.add(m); continue; }
            Models.NoteDoc doc = loadNote(m.id);
            if (doc != null && noteContains(doc, q)) out.add(m);
        }
        return out;
    }

    private boolean contains(String s, String q) { return s != null && normTr(s).contains(q); }
    private boolean containsTags(List<String> tags, String q) { for (String t: tags) if (contains(t,q)) return true; return false; }
    private boolean noteContains(Models.NoteDoc doc, String q) {
        for (Models.Block b: doc.blocks) {
            for (String value : BlockRegistry.searchValues(b)) {
                if (contains(value, q)) return true;
            }
        }
        return false;
    }

    private File noteFile(String id) { return new File(notesDir, id + ".json"); }

    private static JSONArray readArray(File f) {
        try { if (!f.exists()) return new JSONArray(); return new JSONArray(readText(f)); }
        catch (Exception e) { return new JSONArray(); }
    }
    private static String readText(File f) throws IOException {
        FileInputStream fis = new FileInputStream(f);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int r;
        while ((r=fis.read(buf))!=-1) bos.write(buf,0,r);
        fis.close();
        return new String(bos.toByteArray(), "UTF-8");
    }
    private static void atomicWrite(File f, String s) throws IOException {
        File tmp = new File(f.getAbsolutePath()+".tmp");
        File bak = new File(f.getAbsolutePath()+".bak");
        FileOutputStream fos = new FileOutputStream(tmp);
        try {
            fos.write(s.getBytes("UTF-8"));
            fos.flush(); fos.getFD().sync();
        } finally {
            try { fos.close(); } catch (Exception ignored) {}
        }
        if (f.exists()) {
            if (bak.exists()) bak.delete();
            copyFile(f, bak);
        }
        if (!tmp.renameTo(f)) { copyFile(tmp, f); tmp.delete(); }
    }
    private static void copyFile(File a, File b) throws IOException {
        FileInputStream fis = new FileInputStream(a);
        FileOutputStream fos = new FileOutputStream(b);
        byte[] buf = new byte[8192]; int r;
        while((r=fis.read(buf))!=-1) fos.write(buf,0,r);
        fis.close(); fos.flush(); fos.close();
    }
}
