package com.buddyapps.minenotes;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** JSON/ZIP yedeklerinin sınırlı, doğrulanabilir ve geri alınabilir işlenmesini sağlar. */
public final class BackupManager {
    public static final long MAX_JSON_TEXT_BYTES = 8L * 1024L * 1024L;
    public static final long MAX_ZIP_TOTAL_BYTES = 256L * 1024L * 1024L;
    public static final int MAX_ZIP_ENTRIES = 4096;
    public static final long MAX_JSON_ATTACHMENT_BYTES = 2L * 1024L * 1024L;
    public static final long MAX_JSON_ATTACHMENTS_TOTAL_BYTES = 4L * 1024L * 1024L;
    public static final int MAX_JSON_ATTACHMENTS = 64;
    private static final Object IMPORT_LOCK = new Object();

    private BackupManager() {}

    public static final class Result {
        public final int imported;
        public final int skipped;
        public final List<String> warnings;

        Result(int imported, int skipped, List<String> warnings) {
            this.imported = imported;
            this.skipped = skipped;
            this.warnings = warnings;
        }
    }

    private static final class AttachmentSource {
        final String name;
        final File file;
        AttachmentSource(String name, File file) {
            this.name = name;
            this.file = file;
        }
    }

    private static final class AttachmentPlan {
        final String sourceName;
        final File source;
        final byte[] data;
        final File destination;
        final boolean needsWrite;

        AttachmentPlan(String sourceName, File source, byte[] data, File destination, boolean needsWrite) {
            this.sourceName = sourceName;
            this.source = source;
            this.data = data;
            this.destination = destination;
            this.needsWrite = needsWrite;
        }
    }

    private static final class ImportPlan {
        List<Models.Notebook> originalNotebooks = new ArrayList<Models.Notebook>();
        final List<Models.Notebook> notebooksToAdd = new ArrayList<Models.Notebook>();
        final List<Models.NoteDoc> docsToAdd = new ArrayList<Models.NoteDoc>();
        final List<AttachmentPlan> attachmentPlans = new ArrayList<AttachmentPlan>();
        final Map<String, String> attachmentMap = new HashMap<String, String>();
        final Set<String> validNoteIds = new HashSet<String>();
        final List<String> warnings = new ArrayList<String>();
        int skipped;
    }

    /** Sınırlı metin okur; dosyanın tamamını limitsiz belleğe almaz. */
    public static String readText(InputStream in, long maxBytes) throws IOException {
        if (in == null) throw new IOException("Dosya açılamadı");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long total = 0L;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) throw new IOException("Dosya çok büyük; içe aktarma iptal edildi");
            out.write(buffer, 0, read);
        }
        return out.toString("UTF-8");
    }

    public static String readTextFile(File file, long maxBytes) throws IOException {
        FileInputStream in = new FileInputStream(file);
        try {
            return readText(in, maxBytes);
        } finally {
            try { in.close(); } catch (Exception ignored) {}
        }
    }

    private static byte[] readBytes(File file, long maxBytes) throws IOException {
        if (file.length() > maxBytes) throw new IOException("Medya dosyası JSON için çok büyük; ZIP kullanın");
        FileInputStream in = new FileInputStream(file);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.min(maxBytes, 1024L * 1024L));
            byte[] buffer = new byte[8192];
            long total = 0L;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) throw new IOException("Medya dosyası JSON için çok büyük; ZIP kullanın");
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } finally {
            try { in.close(); } catch (Exception ignored) {}
        }
    }

    /** ZIP slip, duplicate entry, entry sayısı ve toplam çıkarılan boyut koruması. */
    public static void extractZip(InputStream in, File tmpDir) throws IOException {
        if (!tmpDir.exists() && !tmpDir.mkdirs()) throw new IOException("Geçici klasör oluşturulamadı");
        ZipInputStream zis = new ZipInputStream(new BufferedInputStream(in));
        Set<String> entries = new HashSet<String>();
        long total = 0L;
        int count = 0;
        try {
            byte[] buffer = new byte[8192];
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                count++;
                if (count > MAX_ZIP_ENTRIES) throw new IOException("ZIP çok fazla dosya içeriyor");
                String name = entry.getName();
                if (!isSafeEntryName(name)) throw new IOException("ZIP içinde güvensiz dosya yolu: " + name);
                if (!entries.add(name)) throw new IOException("ZIP içinde aynı dosya adı tekrar ediyor: " + name);
                if (entry.isDirectory()) {
                    zis.closeEntry();
                    continue;
                }
                File out = new File(tmpDir, name);
                if (!isInside(tmpDir, out)) throw new IOException("ZIP içinde güvensiz dosya yolu");
                File parent = out.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("ZIP dosyası oluşturulamadı");
                FileOutputStream fos = new FileOutputStream(out);
                try {
                    int read;
                    while ((read = zis.read(buffer)) != -1) {
                        total += read;
                        if (total > MAX_ZIP_TOTAL_BYTES) throw new IOException("ZIP çok büyük; içe aktarma iptal edildi");
                        fos.write(buffer, 0, read);
                    }
                    fos.flush();
                } finally {
                    try { fos.close(); } catch (Exception ignored) {}
                }
                zis.closeEntry();
            }
        } finally {
            try { zis.close(); } catch (Exception ignored) {}
        }
    }

    private static boolean isSafeEntryName(String name) {
        if (name == null || name.length() == 0 || name.startsWith("/") || name.indexOf('\\') >= 0
                || name.indexOf(':') >= 0 || new File(name).isAbsolute()) return false;
        String[] parts = name.split("/");
        for (String part : parts) if ("..".equals(part) || ".".equals(part)) return false;
        return true;
    }

    private static boolean isInside(File parent, File child) throws IOException {
        String p = parent.getCanonicalPath();
        String c = child.getCanonicalPath();
        return c.startsWith(p + File.separator);
    }

    /** Tek not JSON nesnesine medya eklerini ekler. */
    public static void addJsonAttachments(JSONObject root, List<Models.NoteDoc> docs, Store store) throws IOException {
        try {
            List<AttachmentSource> sources = collectAttachments(docs, store);
            JSONArray array = new JSONArray();
            for (AttachmentSource source : sources) {
                byte[] data = readBytes(source.file, MAX_JSON_ATTACHMENT_BYTES);
                JSONObject item = new JSONObject();
                item.put("name", source.name);
                item.put("size", data.length);
                item.put("data", Base64.encodeToString(data, Base64.NO_WRAP));
                array.put(item);
            }
            root.put("attachments", array);
        } catch (JSONException e) {
            throw new IOException("JSON medya ekleri yazılamadı: " + e.getMessage());
        }
    }

    /** Tüm yedek JSON'unu stream'lerken medya eklerini de yazar. */
    public static void writeJsonAttachments(Writer out, List<Models.NoteDoc> docs, Store store) throws IOException {
        List<AttachmentSource> sources = collectAttachments(docs, store);
        out.write("[");
        boolean first = true;
        try {
            for (AttachmentSource source : sources) {
                byte[] data = readBytes(source.file, MAX_JSON_ATTACHMENT_BYTES);
                JSONObject item = new JSONObject();
                item.put("name", source.name);
                item.put("size", data.length);
                item.put("data", Base64.encodeToString(data, Base64.NO_WRAP));
                if (!first) out.write(",");
                out.write(item.toString());
                first = false;
            }
        } catch (JSONException e) {
            throw new IOException("JSON medya ekleri yazılamadı: " + e.getMessage());
        }
        out.write("]");
    }

    private static List<AttachmentSource> collectAttachments(List<Models.NoteDoc> docs, Store store) throws IOException {
        List<AttachmentSource> out = new ArrayList<AttachmentSource>();
        Set<String> seen = new HashSet<String>();
        long total = 0L;
        for (Models.NoteDoc doc : docs) {
            if (doc == null) continue;
            for (Models.Block block : doc.blocks) {
                String name = BlockRegistry.attachmentName(block);
                if (name == null || name.isEmpty()) continue;
                String safeName = Store.safeAttachmentName(name);
                if (!seen.add(safeName)) continue;
                File file = store.attachmentFile(safeName);
                if (!file.exists()) throw new IOException("Ek dosyası bulunamadı: " + safeName);
                if (out.size() >= MAX_JSON_ATTACHMENTS) throw new IOException("JSON için çok fazla medya eki; ZIP kullanın");
                if (file.length() > MAX_JSON_ATTACHMENT_BYTES) throw new IOException("Medya dosyası JSON için çok büyük; ZIP kullanın: " + safeName);
                total += file.length();
                if (total > MAX_JSON_ATTACHMENTS_TOTAL_BYTES) throw new IOException("JSON medya toplam boyutu çok büyük; ZIP kullanın");
                out.add(new AttachmentSource(safeName, file));
            }
        }
        return out;
    }

    /** JSON export öncesi medya varlığını ve JSON boyut bütçesini önceden doğrular. */
    public static void validateJsonAttachments(List<Models.NoteDoc> docs, Store store) throws IOException {
        collectAttachments(docs, store);
    }

    /** Export öncesi eksik ekleri sessizce atlamadan hataya çevirir. */
    public static void validateExportAttachments(Models.NoteDoc doc, Store store) throws IOException {
        if (doc == null) return;
        for (Models.Block block : doc.blocks) {
            String name = BlockRegistry.attachmentName(block);
            if (name == null || name.isEmpty()) continue;
            if (!store.attachmentFile(Store.safeAttachmentName(name)).exists()) {
                throw new IOException("Ek dosyası bulunamadı: " + Store.safeAttachmentName(name));
            }
        }
    }

    /** JSON/ZIP importunu validate -> copy -> save -> rollback akışıyla uygular. */
    public static Result importDocument(Store store, JSONObject root, File zipDir) throws IOException {
        synchronized (IMPORT_LOCK) {
            return importDocumentLocked(store, root, zipDir);
        }
    }

    private static Result importDocumentLocked(Store store, JSONObject root, File zipDir) throws IOException {
        ImportPlan plan = createPlan(store, root, zipDir);
        List<String> savedIds = new ArrayList<String>();
        List<File> createdFiles = new ArrayList<File>();
        try {
            for (AttachmentPlan attachment : plan.attachmentPlans) {
                if (!attachment.needsWrite) continue;
                if (attachment.destination.exists()) throw new IOException("Hedef ek dosyası zaten var");
                createdFiles.add(attachment.destination);
                if (attachment.data != null) writeBytes(attachment.destination, attachment.data);
                else copyFile(attachment.source, attachment.destination);
            }
            if (!plan.notebooksToAdd.isEmpty()) {
                List<Models.Notebook> notebooks = new ArrayList<Models.Notebook>(plan.originalNotebooks);
                notebooks.addAll(plan.notebooksToAdd);
                if (!store.saveNotebooks(notebooks)) throw new IOException("Defterler kaydedilemedi");
            }
            for (Models.NoteDoc doc : plan.docsToAdd) {
                remapAttachments(doc, plan.attachmentMap);
                if (!store.saveNote(doc)) throw new IOException("Not kaydedilemedi: " + doc.meta.title);
                savedIds.add(doc.meta.id);
            }
            if ("notecraft-backup-v1".equals(root.optString("format", ""))) {
                JSONArray reminders = root.optJSONArray("reminders");
                if (reminders != null) {
                    int importedReminders = store.reminders().importJson(reminders, plan.validNoteIds);
                    if (importedReminders < 0) throw new IOException("Hatırlatıcılar içe aktarılamadı");
                    store.rescheduleReminders();
                }
            }
            return new Result(plan.docsToAdd.size(), plan.skipped, plan.warnings);
        } catch (Exception error) {
            try { rollback(store, plan.originalNotebooks, savedIds, createdFiles); } catch (Exception ignored) {}
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("İçe aktarma başarısız: " + errorMessage(error));
        } catch (OutOfMemoryError error) {
            try { rollback(store, plan.originalNotebooks, savedIds, createdFiles); } catch (Exception ignored) {}
            throw error;
        }
    }

    private static ImportPlan createPlan(Store store, JSONObject root, File zipDir) throws IOException {
        if (root == null) throw new IOException("Yedek verisi okunamadı");
        String format = root.optString("format", "");
        boolean backup = "notecraft-backup-v1".equals(format);
        boolean single = "notecraft-note-v1".equals(format) || root.has("meta");
        if (!backup && !single) throw new IOException("Tanınmayan yedek formatı");

        ImportPlan plan = new ImportPlan();
        plan.originalNotebooks = store.listNotebooks();
        Set<String> existingNotebookIds = new HashSet<String>();
        for (Models.Notebook notebook : plan.originalNotebooks) existingNotebookIds.add(notebook.id);
        Set<String> existingNoteIds = new HashSet<String>();
        for (Models.NoteMeta meta : store.listAllNotesIncludingTrash()) existingNoteIds.add(meta.id);
        plan.validNoteIds.addAll(existingNoteIds);

        if (backup) {
            JSONArray notebooks = root.optJSONArray("notebooks");
            if (notebooks != null) {
                for (int i = 0; i < notebooks.length(); i++) {
                    JSONObject object = notebooks.optJSONObject(i);
                    if (object == null) throw new IOException("Bozuk defter kaydı: " + i);
                    Models.Notebook notebook = Models.Notebook.fromJson(object);
                    if (!Store.isValidId(notebook.id)) throw new IOException("Geçersiz defter kimliği");
                    if (!existingNotebookIds.contains(notebook.id)) {
                        plan.notebooksToAdd.add(notebook);
                        existingNotebookIds.add(notebook.id);
                    }
                }
            }
            JSONArray notes = root.optJSONArray("notes");
            if (notes != null) {
                for (int i = 0; i < notes.length(); i++) {
                    JSONObject object = notes.optJSONObject(i);
                    if (object == null) throw new IOException("Bozuk not kaydı: " + i);
                    Models.NoteDoc doc = parseNote(object);
                    if (existingNoteIds.contains(doc.meta.id)) {
                        plan.skipped++;
                        continue;
                    }
                    validateDoc(doc);
                    plan.docsToAdd.add(doc);
                    existingNoteIds.add(doc.meta.id);
                    plan.validNoteIds.add(doc.meta.id);
                }
            }
        } else {
            Models.NoteDoc doc = parseNote(root);
            if (Store.isValidId(doc.meta.id) && existingNoteIds.contains(doc.meta.id)) {
                plan.skipped++;
                return plan;
            }
            if (!Store.isValidId(doc.meta.id)) doc.meta.id = Models.uid();
            validateDoc(doc);
            plan.docsToAdd.add(doc);
            plan.validNoteIds.add(doc.meta.id);
        }

        if (!plan.docsToAdd.isEmpty()) prepareAttachments(store, root, zipDir, plan);
        return plan;
    }

    private static Models.NoteDoc parseNote(JSONObject object) throws IOException {
        if (object == null || object.optJSONObject("meta") == null) throw new IOException("Not meta verisi eksik");
        JSONArray blocks = object.optJSONArray("blocks");
        if (blocks != null) {
            for (int i = 0; i < blocks.length(); i++) {
                if (!(blocks.opt(i) instanceof JSONObject)) throw new IOException("Bozuk blok kaydı: " + i);
            }
        }
        return Models.NoteDoc.fromJson(object);
    }

    private static void validateDoc(Models.NoteDoc doc) throws IOException {
        if (doc == null || doc.meta == null || !Store.isValidId(doc.meta.id)) throw new IOException("Geçersiz not kimliği");
        if (doc.meta.notebookId != null && doc.meta.notebookId.length() > 0 && !Store.isValidId(doc.meta.notebookId)) {
            throw new IOException("Geçersiz defter bağlantısı");
        }
        if (doc.blocks == null) throw new IOException("Not blok listesi okunamadı");
    }

    private static void prepareAttachments(Store store, JSONObject root, File zipDir, ImportPlan plan) throws IOException {
        if (zipDir != null) {
            File attachmentDir = new File(zipDir, "attachments");
            validateZipReferences(plan.docsToAdd, attachmentDir);
            Set<String> required = requiredAttachmentNames(plan.docsToAdd);
            File[] files = attachmentDir.listFiles();
            if (files != null) {
                for (File file : files) {
                    if (file.isFile() && !file.getName().endsWith(".tmp")
                            && (required.contains(file.getName()) || required.contains(Store.safeAttachmentName(file.getName())))) {
                        planAttachment(store, plan, file.getName(), file, null);
                    }
                }
            }
            return;
        }

        boolean strict = root.has("attachments");
        JSONArray array = root.optJSONArray("attachments");
        if (strict && array == null) throw new IOException("JSON attachments alanı bozuk");
        Map<String, byte[]> jsonAttachments = new HashMap<String, byte[]>();
        long total = 0L;
        if (array != null) {
            if (array.length() > MAX_JSON_ATTACHMENTS) throw new IOException("JSON için çok fazla medya eki");
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object == null) throw new IOException("Bozuk JSON medya kaydı");
                String name = Store.safeAttachmentName(object.optString("name", ""));
                String encoded = object.optString("data", "");
                if (encoded.length() == 0 || encoded.length() > (MAX_JSON_ATTACHMENT_BYTES * 4L / 3L) + 16L) {
                    throw new IOException("JSON medya verisi bozuk veya çok büyük");
                }
                final byte[] data;
                try {
                    data = Base64.decode(encoded, Base64.DEFAULT);
                } catch (Exception e) {
                    throw new IOException("JSON medya verisi Base64 çözülemedi");
                }
                if (data.length == 0 || data.length > MAX_JSON_ATTACHMENT_BYTES) throw new IOException("JSON medya dosyası bozuk");
                total += data.length;
                if (total > MAX_JSON_ATTACHMENTS_TOTAL_BYTES) throw new IOException("JSON medya toplam boyutu çok büyük");
                if (jsonAttachments.containsKey(name)) throw new IOException("JSON içinde aynı medya adı tekrar ediyor");
                jsonAttachments.put(name, data);
            }
        }
        boolean warned = false;
        for (Models.NoteDoc doc : plan.docsToAdd) {
            for (Models.Block block : doc.blocks) {
                String name = BlockRegistry.attachmentName(block);
                if (name == null || name.isEmpty()) continue;
                String safeName = Store.safeAttachmentName(name);
                if (!jsonAttachments.containsKey(safeName)) {
                    if (strict) throw new IOException("JSON içinde '" + safeName + "' ek dosyası bulunamadı");
                    if (!warned) {
                        plan.warnings.add("Eski JSON'da medya ekleri bulunmuyor; tam yedek için ZIP kullanın");
                        warned = true;
                    }
                }
            }
        }
        Set<String> required = requiredAttachmentNames(plan.docsToAdd);
        for (Map.Entry<String, byte[]> entry : jsonAttachments.entrySet()) {
            if (required.contains(entry.getKey())) planAttachment(store, plan, entry.getKey(), null, entry.getValue());
        }
    }

    private static Set<String> requiredAttachmentNames(List<Models.NoteDoc> docs) {
        Set<String> required = new HashSet<String>();
        for (Models.NoteDoc doc : docs) {
            for (Models.Block block : doc.blocks) {
                String name = BlockRegistry.attachmentName(block);
                if (name == null || name.isEmpty()) continue;
                required.add(name);
                required.add(Store.safeAttachmentName(name));
            }
        }
        return required;
    }

    private static void validateZipReferences(List<Models.NoteDoc> docs, File attachmentDir) throws IOException {
        for (Models.NoteDoc doc : docs) {
            for (Models.Block block : doc.blocks) {
                String name = BlockRegistry.attachmentName(block);
                if (name == null || name.isEmpty()) continue;
                File safe = new File(attachmentDir, Store.safeAttachmentName(name));
                File original = new File(attachmentDir, name);
                boolean originalInside = isInside(attachmentDir, original) && original.exists();
                if (!safe.exists() && !originalInside) throw new IOException("ZIP içinde '" + name + "' ek dosyası bulunamadı");
            }
        }
    }

    private static void planAttachment(Store store, ImportPlan plan, String sourceName,
                                       File source, byte[] data) throws IOException {
        String safeName = Store.safeAttachmentName(sourceName);
        File destination = store.attachmentFile(safeName);
        boolean needsWrite = true;
        if (destination.exists()) {
            if (sameContent(source, data, destination)) {
                needsWrite = false;
            } else {
                destination = uniqueDestination(store, safeName);
            }
        }
        for (AttachmentPlan existing : plan.attachmentPlans) {
            if (existing.destination.equals(destination) && existing.needsWrite) {
                destination = uniqueDestination(store, safeName);
                needsWrite = true;
                break;
            }
        }
        if (needsWrite && destination.exists()) throw new IOException("Hedef ek dosyası zaten var");
        plan.attachmentPlans.add(new AttachmentPlan(sourceName, source, data, destination, needsWrite));
        plan.attachmentMap.put(sourceName, destination.getName());
        plan.attachmentMap.put(safeName, destination.getName());
    }

    private static File uniqueDestination(Store store, String safeName) {
        String extension = "";
        int dot = safeName.lastIndexOf('.');
        if (dot >= 0 && dot + 1 < safeName.length()) extension = safeName.substring(dot + 1);
        File destination;
        do {
            destination = store.attachmentFile("att_" + Models.uid() + (extension.isEmpty() ? "" : "." + extension));
        } while (destination.exists());
        return destination;
    }

    private static boolean sameContent(File source, byte[] data, File destination) throws IOException {
        if (data != null) {
            if (destination.length() != data.length) return false;
            FileInputStream in = new FileInputStream(destination);
            try {
                byte[] buffer = new byte[8192];
                int offset = 0;
                while (offset < data.length) {
                    int read = in.read(buffer, 0, Math.min(buffer.length, data.length - offset));
                    if (read < 0) return false;
                    for (int i = 0; i < read; i++) if (data[offset + i] != buffer[i]) return false;
                    offset += read;
                }
                return in.read() == -1;
            } finally {
                try { in.close(); } catch (Exception ignored) {}
            }
        }
        if (source == null || source.length() != destination.length()) return false;
        FileInputStream a = new FileInputStream(source);
        FileInputStream b = new FileInputStream(destination);
        try {
            byte[] left = new byte[8192];
            byte[] right = new byte[8192];
            int readA;
            while ((readA = a.read(left)) != -1) {
                int offset = 0;
                while (offset < readA) {
                    int readB = b.read(right, offset, readA - offset);
                    if (readB < 0) return false;
                    for (int i = 0; i < readB; i++) if (left[offset + i] != right[offset + i]) return false;
                    offset += readB;
                }
            }
            return b.read() == -1;
        } finally {
            try { a.close(); } catch (Exception ignored) {}
            try { b.close(); } catch (Exception ignored) {}
        }
    }

    private static void remapAttachments(Models.NoteDoc doc, Map<String, String> map) {
        if (doc == null || map == null || map.isEmpty()) return;
        for (Models.Block block : doc.blocks) {
            String name = BlockRegistry.attachmentName(block);
            if (name == null || name.isEmpty()) continue;
            String replacement = map.get(name);
            if (replacement == null) replacement = map.get(Store.safeAttachmentName(name));
            if (replacement != null) {
                try {
                    block.data.put("name", replacement);
                    if (block.data.has("file")) block.data.put("file", replacement);
                } catch (Exception ignored) {}
            }
        }
    }

    private static void writeBytes(File file, byte[] data) throws IOException {
        File temp = File.createTempFile("backup_", ".tmp", file.getParentFile());
        try {
            FileOutputStream out = new FileOutputStream(temp);
            try {
                out.write(data);
                out.flush();
            } finally {
                try { out.close(); } catch (Exception ignored) {}
            }
            if (!temp.renameTo(file)) throw new IOException("Ek dosyası atomik yazılamadı");
        } finally {
            temp.delete();
        }
    }

    private static void copyFile(File source, File destination) throws IOException {
        File temp = File.createTempFile("backup_", ".tmp", destination.getParentFile());
        try {
            FileInputStream in = new FileInputStream(source);
            FileOutputStream out = new FileOutputStream(temp);
            try {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                out.flush();
            } finally {
                try { in.close(); } catch (Exception ignored) {}
                try { out.close(); } catch (Exception ignored) {}
            }
            if (!temp.renameTo(destination)) throw new IOException("Ek dosyası atomik yazılamadı");
        } finally {
            temp.delete();
        }
    }

    private static void rollback(Store store, List<Models.Notebook> notebooks,
                                 List<String> savedIds, List<File> createdFiles) {
        for (String id : savedIds) store.deleteNotePermanently(id);
        store.saveNotebooks(notebooks);
        for (File file : createdFiles) store.discardAttachment(file);
        store.cleanupOrphanAttachments();
    }

    private static String errorMessage(Throwable error) {
        if (error == null) return "bilinmeyen hata";
        String message = error.getMessage();
        return message == null || message.trim().isEmpty() ? error.getClass().getSimpleName() : message;
    }
}
