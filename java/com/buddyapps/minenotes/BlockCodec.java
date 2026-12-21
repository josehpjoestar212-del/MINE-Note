package com.buddyapps.minenotes;

import org.json.JSONArray;

/**
 * Blokların Markdown ve HTML karşılıklarını tek yerden üretir.
 * Dışa aktarma ekranındaki tür dallarını buraya taşıyarak yeni blok
 * formatları için ayrı bir dönüşüm noktası sağlanır.
 */
public final class BlockCodec {
    private BlockCodec() {}

    public static String toMarkdown(Models.Block block) {
        if (block == null || block.data == null) return "";
        StringBuilder sb = new StringBuilder();
        if (BlockRegistry.HEADING.equals(block.type)) {
            int level = block.data.optInt("level", 2);
            for (int i = 0; i < level; i++) sb.append('#');
            sb.append(' ').append(block.data.optString("text", "")).append("\n\n");
        } else if (BlockRegistry.PARAGRAPH.equals(block.type)) {
            sb.append(block.data.optString("text", "")).append("\n\n");
        } else if (BlockRegistry.QUOTE.equals(block.type)) {
            sb.append("> ").append(block.data.optString("text", "").replace("\n", "\n> ")).append("\n\n");
        } else if (BlockRegistry.BULLETS.equals(block.type)) {
            JSONArray items = block.data.optJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) sb.append("- ").append(items.optString(i, "")).append("\n");
            }
            sb.append("\n");
        } else if (BlockRegistry.NUMBERED.equals(block.type)) {
            JSONArray items = block.data.optJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) sb.append(i + 1).append(". ").append(items.optString(i, "")).append("\n");
            }
            sb.append("\n");
        } else if (BlockRegistry.TODO.equals(block.type)) {
            JSONArray items = block.data.optJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) {
                    TodoItem item = new TodoItem(items, i);
                    sb.append("- [").append(item.checked ? "x" : " ").append("] ").append(item.text).append("\n");
                }
            }
            sb.append("\n");
        } else if (BlockRegistry.TABLE.equals(block.type) || BlockRegistry.COMPARISON.equals(block.type)) {
            JSONArray rows = block.data.optJSONArray("rows");
            JSONArray columns = block.data.optJSONArray("columns");
            if (BlockRegistry.COMPARISON.equals(block.type) && columns != null) {
                rows = prependRow(columns, rows);
            }
            if (rows != null && rows.length() > 0) {
                JSONArray header = rows.optJSONArray(0);
                if (header != null) {
                    sb.append("| ");
                    for (int c = 0; c < header.length(); c++) sb.append(header.optString(c, "")).append(" | ");
                    sb.append("\n| ");
                    for (int c = 0; c < header.length(); c++) sb.append("--- | ");
                    sb.append("\n");
                }
                for (int r = 1; r < rows.length(); r++) {
                    JSONArray row = rows.optJSONArray(r);
                    if (row == null) continue;
                    sb.append("| ");
                    for (int c = 0; c < row.length(); c++) sb.append(row.optString(c, "")).append(" | ");
                    sb.append("\n");
                }
                sb.append("\n");
            }
        } else if (BlockRegistry.IMAGE.equals(block.type)) {
            String name = block.data.optString("name", "");
            String caption = block.data.optString("caption", "");
            if (BlockRegistry.isVideo(block)) {
                sb.append("[").append(caption.isEmpty() ? "Video" : caption).append("](attachments/").append(name).append(")\n\n");
            } else {
                sb.append("![").append(caption).append("](attachments/").append(name).append(")\n\n");
            }
        } else if (BlockRegistry.AUDIO.equals(block.type)) {
            String name = block.data.optString("name", "");
            if (name.isEmpty()) {
                sb.append("[Ses dosyası yok]\n\n");
            } else {
                sb.append("[Ses: ").append(name).append("](attachments/")
                        .append(Store.safeAttachmentName(name)).append(")\n\n");
            }
        } else if (BlockRegistry.PDF.equals(block.type)) {
            String name = block.data.optString("name", "");
            if (name.isEmpty()) {
                sb.append("[PDF dosyası yok]\n\n");
            } else {
                sb.append("[PDF: ").append(block.data.optString("caption", name)).append("](attachments/")
                        .append(Store.safeAttachmentName(name)).append(")\n\n");
            }
        } else if (BlockRegistry.DRAWING.equals(block.type)) {
            sb.append("[Çizim SVG gömülü - JSON/ZIP dışa aktarmada tam veri korunur]\n\n```svg\n")
                    .append(block.data.optString("svg", "")).append("\n```\n\n");
        } else if (BlockRegistry.CHART.equals(block.type)) {
            sb.append("### ").append(block.data.optString("title", "Grafik")).append(" (")
                    .append(block.data.optString("chartType", "bar")).append(")\n\n");
            sb.append("- Etiketler: ").append(joinJsonArray(block.data.optJSONArray("labels")));
            sb.append("\n- Değerler: ").append(joinJsonArray(block.data.optJSONArray("values"))).append("\n\n");
        } else if (BlockRegistry.LINK.equals(block.type)) {
            sb.append("[").append(block.data.optString("title", block.data.optString("url", "link")))
                    .append("](").append(block.data.optString("url", "")).append(")\n\n");
        } else if (BlockRegistry.DIVIDER.equals(block.type)) {
            sb.append("---\n\n");
        }
        return sb.toString();
    }

    public static String toHtml(Models.Block block) {
        if (block == null || block.data == null) return "";
        StringBuilder sb = new StringBuilder();
        if (BlockRegistry.HEADING.equals(block.type)) {
            int level = Math.max(1, Math.min(3, block.data.optInt("level", 2)));
            sb.append("<h").append(level).append(">").append(esc(block.data.optString("text", "")))
                    .append("</h").append(level).append(">");
        } else if (BlockRegistry.PARAGRAPH.equals(block.type)) {
            sb.append("<p>").append(esc(block.data.optString("text", "")).replace("\n", "<br>")).append("</p>");
        } else if (BlockRegistry.QUOTE.equals(block.type)) {
            sb.append("<blockquote>").append(esc(block.data.optString("text", ""))).append("</blockquote>");
        } else if (BlockRegistry.BULLETS.equals(block.type)) {
            sb.append("<ul>");
            JSONArray items = block.data.optJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) sb.append("<li>").append(esc(items.optString(i, ""))).append("</li>");
            }
            sb.append("</ul>");
        } else if (BlockRegistry.NUMBERED.equals(block.type)) {
            sb.append("<ol>");
            JSONArray items = block.data.optJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) sb.append("<li>").append(esc(items.optString(i, ""))).append("</li>");
            }
            sb.append("</ol>");
        } else if (BlockRegistry.TODO.equals(block.type)) {
            sb.append("<ul>");
            JSONArray items = block.data.optJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) {
                    TodoItem item = new TodoItem(items, i);
                    sb.append("<li>").append(item.checked ? "☑ " : "☐ ").append(esc(item.text)).append("</li>");
                }
            }
            sb.append("</ul>");
        } else if (BlockRegistry.TABLE.equals(block.type) || BlockRegistry.COMPARISON.equals(block.type)) {
            JSONArray rows = block.data.optJSONArray("rows");
            JSONArray columns = block.data.optJSONArray("columns");
            if (BlockRegistry.COMPARISON.equals(block.type) && columns != null) rows = prependRow(columns, rows);
            sb.append("<table>");
            if (rows != null) {
                for (int r = 0; r < rows.length(); r++) {
                    JSONArray row = rows.optJSONArray(r);
                    if (row == null) continue;
                    sb.append("<tr>");
                    for (int c = 0; c < row.length(); c++) {
                        sb.append(r == 0 ? "<th>" : "<td>").append(esc(row.optString(c, "")))
                                .append(r == 0 ? "</th>" : "</td>");
                    }
                    sb.append("</tr>");
                }
            }
            sb.append("</table>");
        } else if (BlockRegistry.IMAGE.equals(block.type)) {
            String name = block.data.optString("name", "");
            String caption = block.data.optString("caption", "");
            if (BlockRegistry.isVideo(block)) {
                sb.append("<figure><video controls preload='metadata' src='attachments/")
                        .append(esc(Store.safeAttachmentName(name))).append("'></video><figcaption>")
                        .append(esc(caption.isEmpty() ? name : caption)).append("</figcaption></figure>");
            } else {
                sb.append("<figure><div>Görsel: ").append(esc(name))
                        .append("</div><figcaption>").append(esc(caption)).append("</figcaption></figure>");
            }
        } else if (BlockRegistry.AUDIO.equals(block.type)) {
            String name = block.data.optString("name", "");
            if (name.isEmpty()) {
                sb.append("<p>Ses dosyası yok</p>");
            } else {
                String safeName = Store.safeAttachmentName(name);
                String caption = block.data.optString("caption", "");
                sb.append("<figure><audio controls preload='metadata' src='attachments/")
                        .append(esc(safeName)).append("'></audio><figcaption>")
                        .append(esc(caption.isEmpty() ? name : caption)).append("</figcaption></figure>");
            }
        } else if (BlockRegistry.PDF.equals(block.type)) {
            String name = block.data.optString("name", "");
            if (name.isEmpty()) {
                sb.append("<p>PDF dosyası yok</p>");
            } else {
                String safeName = Store.safeAttachmentName(name);
                sb.append("<figure><a href='attachments/").append(esc(safeName))
                        .append("' type='application/pdf'>PDF: ")
                        .append(esc(block.data.optString("caption", name))).append("</a>")
                        .append("<figcaption>Açıklamalar JSON/ZIP yedeklerinde korunur.</figcaption></figure>");
            }
        } else if (BlockRegistry.DRAWING.equals(block.type)) {
            sb.append(block.data.optString("svg", "<div>[Çizim]</div>"));
        } else if (BlockRegistry.CHART.equals(block.type)) {
            sb.append("<h3>").append(esc(block.data.optString("title", "Grafik"))).append("</h3><p>Tür: ")
                    .append(esc(block.data.optString("chartType", "bar"))).append("</p><p>Etiketler: ")
                    .append(esc(joinJsonArray(block.data.optJSONArray("labels")))).append("</p><p>Değerler: ")
                    .append(esc(joinJsonArray(block.data.optJSONArray("values")))).append("</p>");
        } else if (BlockRegistry.LINK.equals(block.type)) {
            String url = block.data.optString("url", "");
            sb.append("<p><a href='").append(esc(url)).append("'>")
                    .append(esc(block.data.optString("title", url))).append("</a></p>");
        } else if (BlockRegistry.DIVIDER.equals(block.type)) {
            sb.append("<hr/>");
        }
        return sb.toString();
    }

    /** TODO öğesinin string veya JSONObject biçiminde olabilmesini tek noktada yönetir. */
    private static final class TodoItem {
        final boolean checked;
        final String text;

        TodoItem(JSONArray items, int index) {
            Object value = items.opt(index);
            if (value instanceof org.json.JSONObject) {
                org.json.JSONObject object = (org.json.JSONObject) value;
                checked = object.optBoolean("checked", false);
                text = object.optString("text", "");
            } else {
                checked = false;
                text = value == null ? "" : String.valueOf(value);
            }
        }
    }

    private static JSONArray prependRow(JSONArray columns, JSONArray rows) {
        JSONArray out = new JSONArray();
        out.put(columns);
        if (rows != null) {
            for (int i = 0; i < rows.length(); i++) out.put(rows.opt(i));
        }
        return out;
    }

    private static String joinJsonArray(JSONArray array) {
        if (array == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < array.length(); i++) {
            if (i > 0) out.append(", ");
            out.append(String.valueOf(array.opt(i)));
        }
        return out.toString();
    }

    private static String esc(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
