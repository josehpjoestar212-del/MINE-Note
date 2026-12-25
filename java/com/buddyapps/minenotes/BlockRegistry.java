package com.buddyapps.minenotes;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Blok türlerinin tek kaydıdır.
 *
 * Yeni bir blok eklerken tür kimliği, etiketi, varsayılan JSON verisi ve
 * standart önizleme/ek davranışları bu sınıfta tanımlanır. Eski notların
 * JSON biçimi değiştirilmez; bilinmeyen türler de olduğu gibi okunur.
 */
public final class BlockRegistry {
    public static final String PARAGRAPH = "paragraph";
    public static final String HEADING = "heading";
    public static final String BULLETS = "bullets";
    public static final String NUMBERED = "numbered";
    public static final String TODO = "todo";
    public static final String QUOTE = "quote";
    public static final String TABLE = "table";
    public static final String IMAGE = "image";
    public static final String AUDIO = "audio";
    public static final String PDF = "pdf";
    public static final String DRAWING = "drawing";
    public static final String CHART = "chart";
    public static final String COMPARISON = "comparison";
    public static final String LINK = "link";
    public static final String DIVIDER = "divider";

    public enum PreviewKind {
        TEXT,
        LIST,
        PLACEHOLDER,
        NONE
    }

    /** Bir blok türünün ortak metadata ve varsayılan veri tanımdır. */
    public static final class Definition {
        public final String id;
        public final String label;
        public final boolean showInMoreChooser;
        public final String defaultDataJson;
        public final PreviewKind previewKind;
        public final String placeholder;
        public final boolean attachment;
        public final boolean drawing;

        private Definition(String id, String label, boolean showInMoreChooser,
                           String defaultDataJson, PreviewKind previewKind,
                           String placeholder, boolean attachment, boolean drawing) {
            this.id = id;
            this.label = label;
            this.showInMoreChooser = showInMoreChooser;
            this.defaultDataJson = defaultDataJson;
            this.previewKind = previewKind;
            this.placeholder = placeholder;
            this.attachment = attachment;
            this.drawing = drawing;
        }

        public JSONObject createData() throws JSONException {
            return defaultDataJson == null ? new JSONObject() : new JSONObject(defaultDataJson);
        }
    }

    /* Liste sırası, mevcut "Diğer içerik türleri" penceresindeki sırayı korur. */
    private static final List<Definition> DEFINITIONS = new ArrayList<Definition>();

    static {
        add(PARAGRAPH, "Paragraf", false, "{\"text\":\"\"}",
                PreviewKind.TEXT, "", false, false);
        add(TABLE, "Tablo", false,
                "{\"rows\":[[\"Sütun 1\",\"Sütun 2\"],[\"\",\"\"]]}",
                PreviewKind.PLACEHOLDER, "[Tablo] ", false, false);
        add(IMAGE, "Görsel", false,
                "{\"name\":\"\",\"caption\":\"\",\"kind\":\"image\",\"width\":-1}",
                PreviewKind.PLACEHOLDER, "[Görsel] ", true, false);
        add(HEADING, "Başlık", true, "{\"text\":\"\",\"level\":2}",
                PreviewKind.TEXT, "", false, false);
        add(BULLETS, "Madde listesi", true, "{\"items\":[\"\"]}",
                PreviewKind.LIST, "", false, false);
        add(NUMBERED, "Numaralı liste", true, "{\"items\":[\"\"]}",
                PreviewKind.LIST, "", false, false);
        add(TODO, "Yapılacaklar", true,
                "{\"items\":[{\"text\":\"\",\"checked\":false}]}",
                PreviewKind.LIST, "", false, false);
        add(DRAWING, "Çizim", true, "{\"svg\":\"\",\"width\":800,\"height\":500}",
                PreviewKind.PLACEHOLDER, "[Çizim] ", false, true);
        add(CHART, "Grafik", true,
                "{\"chartType\":\"bar\",\"title\":\"Grafik\",\"labels\":[\"A\",\"B\",\"C\"],\"values\":[3,5,2]}",
                PreviewKind.PLACEHOLDER, "[Grafik] ", false, false);
        add(COMPARISON, "Karşılaştırma", true,
                "{\"title\":\"Karşılaştırma\",\"columns\":[\"Özellik\",\"A\",\"B\"],\"rows\":[[\"Fiyat\",\"\",\"\"]]}",
                PreviewKind.PLACEHOLDER, "[Karşılaştırma] ", false, false);
        add(LINK, "Bağlantı", true, "{\"title\":\"\",\"url\":\"https://\"}",
                PreviewKind.NONE, "", false, false);
        add(QUOTE, "Alıntı", true, "{\"text\":\"\"}",
                PreviewKind.TEXT, "", false, false);
        add(DIVIDER, "Ayırıcı", true, "{}",
                PreviewKind.NONE, "", false, false);
        add(AUDIO, "Ses", true, "{\"name\":\"\",\"caption\":\"\",\"duration\":0,\"source\":\"\"}",
                PreviewKind.PLACEHOLDER, "[Ses] ", true, false);
        add(PDF, "PDF", true,
                "{\"name\":\"\",\"caption\":\"\",\"pageCount\":0,\"annotations\":[]}",
                PreviewKind.PLACEHOLDER, "[PDF] ", true, false);
    }

    private BlockRegistry() {}

    private static void add(String id, String label, boolean showInMoreChooser,
                            String defaultDataJson, PreviewKind previewKind,
                            String placeholder, boolean attachment, boolean drawing) {
        DEFINITIONS.add(new Definition(id, label, showInMoreChooser, defaultDataJson,
                previewKind, placeholder, attachment, drawing));
    }

    public static List<Definition> all() {
        return Collections.unmodifiableList(DEFINITIONS);
    }

    /** Mevcut "Diğer" penceresinde gösterilen türleri sırasıyla verir. */
    public static List<Definition> more() {
        List<Definition> out = new ArrayList<Definition>();
        for (Definition definition : DEFINITIONS) {
            if (definition.showInMoreChooser) out.add(definition);
        }
        return Collections.unmodifiableList(out);
    }

    public static Definition find(String id) {
        if (id == null) return null;
        for (Definition definition : DEFINITIONS) {
            if (id.equals(definition.id)) return definition;
        }
        return null;
    }

    /** Mevcut createBlock API'sinin altına merkezi varsayılan veri sağlar. */
    public static Models.Block create(String id) {
        Models.Block block = new Models.Block(id);
        Definition definition = find(id);
        if (definition != null) {
            try {
                block.data = definition.createData();
            } catch (JSONException ignored) {
                block.data = new JSONObject();
            }
        }
        return block;
    }

    public static String label(String id) {
        Definition definition = find(id);
        return definition == null ? id : definition.label;
    }

    public static String label(Models.Block block) {
        if (block == null) return "";
        if (isVideo(block)) return "Video";
        return label(block.type);
    }

    /** Localized label for menus and block headers; stored block IDs remain unchanged. */
    public static String label(Context context, Models.Block block) {
        if (block == null) return "";
        if (isVideo(block)) return context.getString(R.string.block_video);
        return label(context, block.type);
    }

    public static String label(Context context, String id) {
        if (PARAGRAPH.equals(id)) return context.getString(R.string.block_paragraph);
        if (TABLE.equals(id)) return context.getString(R.string.block_table);
        if (IMAGE.equals(id)) return context.getString(R.string.block_image);
        if (HEADING.equals(id)) return context.getString(R.string.block_heading);
        if (BULLETS.equals(id)) return context.getString(R.string.block_bullets);
        if (NUMBERED.equals(id)) return context.getString(R.string.block_numbered);
        if (TODO.equals(id)) return context.getString(R.string.block_todo);
        if (DRAWING.equals(id)) return context.getString(R.string.block_drawing);
        if (CHART.equals(id)) return context.getString(R.string.block_chart);
        if (COMPARISON.equals(id)) return context.getString(R.string.block_comparison);
        if (LINK.equals(id)) return context.getString(R.string.block_link);
        if (QUOTE.equals(id)) return context.getString(R.string.block_quote);
        if (DIVIDER.equals(id)) return context.getString(R.string.block_divider);
        if (AUDIO.equals(id)) return context.getString(R.string.block_audio);
        if (PDF.equals(id)) return context.getString(R.string.block_pdf);
        return id;
    }

    /** Basit modda yeni eklenebilen temel not blokları. */
    public static boolean isSimpleType(String id) {
        return PARAGRAPH.equals(id) || HEADING.equals(id)
                || BULLETS.equals(id) || NUMBERED.equals(id)
                || TODO.equals(id) || QUOTE.equals(id);
    }

    /** Video, image türünün alt biçimidir; diğer blokların kind alanı bunu etkilemez. */
    public static boolean isVideo(Models.Block block) {
        return block != null && IMAGE.equals(block.type) && block.data != null
                && "video".equals(block.data.optString("kind", ""));
    }

    /** Mevcut not önizlemesi kurallarını tür tanımından üretir. */
    public static String preview(Models.Block block) {
        if (block == null || block.data == null) return "";
        Definition definition = find(block.type);
        if (definition == null) return "";
        switch (definition.previewKind) {
            case TEXT:
                return block.data.optString("text", "") + " ";
            case LIST:
                return firstItemText(block.data.optJSONArray("items"));
            case PLACEHOLDER:
                if (isVideo(block)) return "[Video] ";
                return definition.placeholder == null ? "" : definition.placeholder;
            case NONE:
            default:
                return "";
        }
    }

    private static String firstItemText(JSONArray items) {
        if (items == null || items.length() == 0) return "";
        Object item = items.opt(0);
        if (item instanceof JSONObject) {
            return ((JSONObject) item).optString("text", "");
        }
        return String.valueOf(item);
    }

    /**
     * Mevcut arama alanlarını türden bağımsız olarak verir.
     * Yeni bloklar text/title/items/rows alanlarını kullanıyorsa ek kural gerektirmez.
     */
    public static List<String> searchValues(Models.Block block) {
        List<String> values = new ArrayList<String>();
        if (block == null || block.data == null) return values;
        values.add(block.data.optString("text", ""));
        values.add(block.data.optString("title", ""));
        JSONArray items = block.data.optJSONArray("items");
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                Object item = items.opt(i);
                if (item instanceof JSONObject) {
                    values.add(((JSONObject) item).optString("text", ""));
                } else {
                    values.add(String.valueOf(item));
                }
            }
        }
        JSONArray rows = block.data.optJSONArray("rows");
        if (rows != null) values.add(rows.toString());
        String attachment = attachmentName(block);
        if (attachment != null && !attachment.isEmpty()) values.add(attachment);
        return values;
    }

    /** Yazım denetimi için mevcut text/items metinlerini verir. */
    public static String plainText(Models.Block block) {
        if (block == null || block.data == null) return "";
        StringBuilder out = new StringBuilder();
        String text = block.data.optString("text", "");
        if (text != null && !text.isEmpty()) out.append(text).append('\n');
        JSONArray items = block.data.optJSONArray("items");
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                Object item = items.opt(i);
                if (item instanceof JSONObject) {
                    out.append(((JSONObject) item).optString("text", "")).append('\n');
                } else {
                    out.append(String.valueOf(item)).append('\n');
                }
            }
        }
        return out.toString();
    }

    public static boolean hasText(Models.Block block) {
        return block != null && block.data != null && block.data.has("text");
    }

    /** Ek dosyası kullanan bloklar için dosya adını verir. */
    public static String attachmentName(Models.Block block) {
        if (block == null || block.data == null) return "";
        Definition definition = find(block.type);
        if (definition == null) {
            // Legacy/bilinmeyen bloklar da name/file ek referansını korur.
            String name = block.data.optString("name", "");
            return name.isEmpty() ? block.data.optString("file", "") : name;
        }
        if (!definition.attachment) return "";
        String name = block.data.optString("name", "");
        return name.isEmpty() ? block.data.optString("file", "") : name;
    }

    public static boolean isDrawing(Models.Block block) {
        if (block == null) return false;
        Definition definition = find(block.type);
        return definition != null && definition.drawing;
    }
}
