package com.buddyapps.minenotes;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BlockEditor {

    public interface VoidFn { void run(); }

    public static Models.Block createBlock(String type) {
        Models.Block b = new Models.Block(type);
        try {
            if ("paragraph".equals(type)) { b.data.put("text",""); }
            else if ("heading".equals(type)) { b.data.put("text",""); b.data.put("level",2); }
            else if ("bullets".equals(type)) { b.data.put("items", new JSONArray().put("")); }
            else if ("numbered".equals(type)) { b.data.put("items", new JSONArray().put("")); }
            else if ("todo".equals(type)) { b.data.put("items", new JSONArray().put(new JSONObject().put("text","").put("checked",false))); }
            else if ("quote".equals(type)) { b.data.put("text",""); }
            else if ("table".equals(type)) {
                b.data.put("rows", new JSONArray()
                    .put(new JSONArray().put(I18n.t("Sütun 1")).put(I18n.t("Sütun 2")))
                    .put(new JSONArray().put("").put("")));
            }
            else if ("image".equals(type)) { b.data.put("name",""); b.data.put("caption",""); b.data.put("kind","image"); b.data.put("width", -1); }
            else if ("drawing".equals(type)) { b.data.put("svg",""); b.data.put("width",800); b.data.put("height",500); }
            else if ("chart".equals(type)) { b.data.put("chartType","bar"); b.data.put("title",I18n.t("Grafik")); b.data.put("labels", new JSONArray().put("A").put("B").put("C")); b.data.put("values", new JSONArray().put(3).put(5).put(2)); }
            else if ("comparison".equals(type)) { b.data.put("title",I18n.t("Karşılaştırma")); b.data.put("columns", new JSONArray().put(I18n.t("Özellik")).put("A").put("B")); b.data.put("rows", new JSONArray().put(new JSONArray().put(I18n.t("Fiyat")).put("").put(""))); }
            else if ("link".equals(type)) { b.data.put("title",""); b.data.put("url","https://"); }
            else if ("divider".equals(type)) { }
        } catch (Exception ignored) {}
        return b;
    }

    private static final String[] BLOCK_COLOR_LABELS = {
        I18n.t("Varsayılan"), I18n.t("Beyaz"), I18n.t("Pembe"), I18n.t("Turuncu"), I18n.t("Sarı"), I18n.t("Yeşil"), I18n.t("Camgöbeği"), I18n.t("Mavi"), I18n.t("Mor"), I18n.t("Gri")
    };
    private static final String[] BLOCK_COLOR_HEX = {
        "", "#FFFFFFFF", "#FFFFD8E4", "#FFFFE0B2", "#FFFFF7CC", "#FFD7F0D8",
        "#FFD0F4F5", "#FFD7E9FF", "#FFEADDFF", "#FFECE6F0"
    };

    /** Eski imza korunur; tüm mantık yeni (viewMode destekli) metoda delegate edilir. */
    public static View renderBlock(final Context ctx, final Store store, final Models.Block block, final Runnable onChange, final Runnable onDelete, final Runnable onMoveUp, final Runnable onMoveDown, final boolean advanced) {
        return renderBlock(ctx, store, block, onChange, onDelete, onMoveUp, onMoveDown, advanced, false, null);
    }

    /**
     * viewMode = true → İZLEME MODU:
     *  - hiçbir düzenleme kontrolü (↑ ↓ Renk Sil) görünmez, blok taşınamaz/silinemez,
     *  - blokların kendi renkleri gizlenir, kart ve arka plan şeffaf olur (bütünleşik görünüm),
     *  - içerik salt okunur widget'larla gösterilir.
     */
    public static View renderBlock(final Context ctx, final Store store, final Models.Block block,
                                   final Runnable onChange, final Runnable onDelete,
                                   final Runnable onMoveUp, final Runnable onMoveDown,
                                   final boolean advanced, final boolean viewMode,
                                   final Runnable onRebuild) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        int padH = dp(ctx, viewMode ? 2 : 10);
        int padV = dp(ctx, viewMode ? 6 : 8);
        card.setPadding(padH, padV, padH, padV);
        int bg;
        // İzleme modunda zemin şeffaf (sayfayla bütünleşir). Düzenleme modunda
        // varsayılan zemin siyah; açık bir blok rengi seçilirse yazı siyah kalır.
        if (viewMode) {
            bg = Color.TRANSPARENT;
        } else {
            bg = blockSurface(block);
        }
        card.setBackgroundColor(bg);
        // Dark temada açık blok rengi seçilirse metin kontrastı için okunaklılık: kart
        // rengi aynen uygulanır (kullanıcının seçimi), içerik renkleri aşağıda ayarlanır.

        if (!viewMode) {
            LinearLayout header = new LinearLayout(ctx);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            TextView typeLabel = new TextView(ctx);
            typeLabel.setText("video".equals(block.data.optString("kind", "")) ? I18n.t("Video") : typeName(block.type));
            typeLabel.setTextSize(11);
            typeLabel.setTextColor(0xFF6750A4);
            typeLabel.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            header.addView(typeLabel);
            header.addView(smallBtn(ctx, "↑", onMoveUp));
            header.addView(smallBtn(ctx, "↓", onMoveDown));
            header.addView(smallBtn(ctx, I18n.t("Renk"), new Runnable(){ public void run(){ showBlockColorPicker(ctx, block, onChange, onRebuild); }}));
            header.addView(smallBtn(ctx, I18n.t("Sil"), onDelete));
            card.addView(header);
        }

        View content;
        if (viewMode) {
            content = renderReadOnly(ctx, store, block, Ui.isDark(ctx));
        } else if ("heading".equals(block.type) || "paragraph".equals(block.type) || "quote".equals(block.type)) {
            content = renderTextBlock(ctx, block, onChange);
        } else if ("bullets".equals(block.type) || "numbered".equals(block.type)) {
            content = renderListBlock(ctx, block, onChange, false);
        } else if ("todo".equals(block.type)) {
            content = renderListBlock(ctx, block, onChange, true);
        } else if ("table".equals(block.type)) {
            content = renderTableBlock(ctx, block, onChange, advanced);
        } else if ("image".equals(block.type)) {
            content = "video".equals(block.data.optString("kind", ""))
                    ? renderVideoBlock(ctx, store, block, onChange, false)
                    : renderImageBlock(ctx, store, block, onChange);
        } else if ("drawing".equals(block.type)) {
            content = renderDrawingBlock(ctx, block, onChange, advanced);
        } else if ("chart".equals(block.type)) {
            content = renderChartBlock(ctx, block, onChange);
        } else if ("comparison".equals(block.type)) {
            content = renderComparisonBlock(ctx, block, onChange, advanced);
        } else if ("link".equals(block.type)) {
            content = renderLinkBlock(ctx, block, onChange);
        } else if ("divider".equals(block.type)) {
            View d = new View(ctx);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx,2));
            lp.topMargin = dp(ctx,8); lp.bottomMargin = dp(ctx,8);
            d.setLayoutParams(lp); d.setBackgroundColor(0xFFCAC4D0);
            content = d;
        } else {
            TextView tv = new TextView(ctx); tv.setText(I18n.t("Desteklenmeyen blok: ") + block.type); content = tv;
        }
        card.addView(content);

        LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, viewMode ? 4 : 10);
        wrap.setLayoutParams(lp);
        wrap.setBackgroundColor(viewMode ? Color.TRANSPARENT : 0xFF000000);
        if (!viewMode) wrap.setPadding(dp(ctx,1), dp(ctx,1), dp(ctx,1), dp(ctx,1));
        wrap.addView(card);
        return wrap;
    }

    /** Blok renkleri: uygulama vurgu paletinden tamamen bağımsız, blok başına seçilir. */
    private static void showBlockColorPicker(final Context ctx, final Models.Block block,
                                             final Runnable onChange, final Runnable onRebuild) {
        int current = 0;
        for (int i = 0; i < BLOCK_COLOR_HEX.length; i++) {
            if (BLOCK_COLOR_HEX[i].equalsIgnoreCase(block.color == null ? "" : block.color.trim())) { current = i; break; }
        }
        new AlertDialog.Builder(ctx)
            .setTitle(I18n.t("Blok rengi"))
            .setSingleChoiceItems(new String[]{I18n.t("Varsayılan"), I18n.t("Beyaz"), I18n.t("Pembe"), I18n.t("Turuncu"), I18n.t("Sarı"), I18n.t("Yeşil"), I18n.t("Camgöbeği"), I18n.t("Mavi"), I18n.t("Mor"), I18n.t("Gri")}, current, new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d, int which) {
                    block.color = BLOCK_COLOR_HEX[which];
                    if (onChange != null) onChange.run();
                    if (onRebuild != null) onRebuild.run();
                    d.dismiss();
                }
            })
            .setNegativeButton(I18n.t("İptal"), null)
            .show();
    }

    /** İzleme modu: salt okunur, renksiz, arka planla bütünleşik blok görünümü. */
    private static View renderReadOnly(final Context ctx, final Store store, final Models.Block block, boolean dark) {
        int fg = dark ? 0xFFE6E1E5 : 0xFF1C1B1F;
        int muted = dark ? 0xFFCAC4D0 : 0xFF49454F;
        String type = block.type;
        LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL);

        if ("heading".equals(type) || "paragraph".equals(type) || "quote".equals(type)) {
            TextView tv = new TextView(ctx);
            String text = block.data.optString("text", "");
            float size = 15f;
            if ("heading".equals(type)) {
                int level = block.data.optInt("level", 2);
                size = level == 1 ? 24f : (level == 2 ? 20f : 17f);
                tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
            } else if ("quote".equals(type)) {
                text = "“" + text + "”";
                tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.ITALIC);
                tv.setTextColor(muted);
            }
            tv.setText(text);
            tv.setTextSize(size);
            if (!"quote".equals(type)) tv.setTextColor(fg);
            tv.setPadding(0, dp(ctx,4), 0, dp(ctx,4));
            return tv;
        }
        if ("bullets".equals(type) || "numbered".equals(type) || "todo".equals(type)) {
            JSONArray arr = block.data.optJSONArray("items");
            if (arr == null || arr.length() == 0) return readOnlyText(ctx, I18n.t("(boş liste)"), muted);
            for (int i = 0; i < arr.length(); i++) {
                String text;
                if ("todo".equals(type)) {
                    JSONObject it = arr.optJSONObject(i);
                    boolean checked = it != null && it.optBoolean("checked", false);
                    text = (checked ? I18n.t("☑ ") : I18n.t("☐ ")) + (it == null ? "" : it.optString("text", ""));
                    TextView tv = readOnlyText(ctx, text, fg);
                    if (checked) tv.setTextColor(muted);
                    box.addView(tv);
                } else {
                    text = ("numbered".equals(type) ? (i + 1) + I18n.t(". ") : I18n.t("• ")) + arr.optString(i, "");
                    box.addView(readOnlyText(ctx, text, fg));
                }
            }
            return box;
        }
        if ("table".equals(type)) {
            JSONArray rows = block.data.optJSONArray("rows");
            if (rows == null || rows.length() == 0) return readOnlyText(ctx, I18n.t("(boş tablo)"), muted);
            for (int r = 0; r < rows.length(); r++) {
                JSONArray row = rows.optJSONArray(r);
                if (row == null) continue;
                TextView tv = readOnlyText(ctx, joinCells(row), fg);
                if (r == 0) tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
                box.addView(tv);
            }
            return box;
        }
        if ("comparison".equals(type)) {
            String title = block.data.optString("title", "");
            if (!title.isEmpty()) {
                TextView t = readOnlyText(ctx, title, fg);
                t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
                box.addView(t);
            }
            JSONArray cols = block.data.optJSONArray("columns");
            JSONArray rows = block.data.optJSONArray("rows");
            if (cols != null) box.addView(readOnlyText(ctx, joinCells(cols), muted));
            if (rows != null) for (int r = 0; r < rows.length(); r++) {
                JSONArray row = rows.optJSONArray(r);
                if (row != null) box.addView(readOnlyText(ctx, joinCells(row), fg));
            }
            return box;
        }
        if ("image".equals(type) && "video".equals(block.data.optString("kind", ""))) {
            return renderVideoBlock(ctx, store, block, null, true);
        }
        if ("image".equals(type)) {
            String name = block.data.optString("name", "");
            boolean drawn = false;
            if (!name.isEmpty() && store != null) {
                File f = store.attachmentFile(name);
                if (f.exists()) {
                    ImageView iv = new ImageView(ctx);
                    iv.setAdjustViewBounds(true);
                    iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    loadBitmapAsync(iv, f, 1600);
                    box.addView(iv);
                    drawn = true;
                }
            }
            if (!drawn) box.addView(readOnlyText(ctx, I18n.t("(görsel yok)"), muted));
            String cap = block.data.optString("caption", "");
            if (!cap.isEmpty()) box.addView(readOnlyText(ctx, cap, muted));
            return box;
        }
        if ("drawing".equals(type)) {
            String svg = block.data.optString("svg", "");
            if (!svg.isEmpty()) {
                ReadOnlyDrawingView dv = new ReadOnlyDrawingView(ctx);
                dv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx,220)));
                dv.loadFromSvg(svg);
                box.addView(dv);
            } else {
                box.addView(readOnlyText(ctx, I18n.t("(çizim yok)"), muted));
            }
            return box;
        }
        if ("chart".equals(type)) {
            ChartView cv = ChartView.fromBlock(ctx, block.data);
            cv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx,240)));
            box.addView(cv);
            return box;
        }
        if ("link".equals(type)) {
            TextView tv = new TextView(ctx);
            String title = block.data.optString("title", "");
            String url = block.data.optString("url", "");
            tv.setText(title.isEmpty() ? url : title + "\n" + url);
            tv.setTextSize(15); tv.setTextColor(fg);
            tv.setLinkTextColor(dark ? 0xFFD0BCFF : 0xFF6750A4);
            try { android.text.util.Linkify.addLinks(tv, android.text.util.Linkify.WEB_URLS); } catch (Exception ignored) {}
            return tv;
        }
        if ("divider".equals(type)) {
            View d = new View(ctx);
            d.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx,1)));
            d.setBackgroundColor(muted);
            return d;
        }
        return readOnlyText(ctx, block.data.optString("text", ""), fg);
    }

    private static TextView readOnlyText(Context ctx, String s, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(s == null ? "" : s);
        tv.setTextSize(15);
        tv.setTextColor(color);
        tv.setPadding(0, dp(ctx,3), 0, dp(ctx,3));
        return tv;
    }

    private static String joinCells(JSONArray arr) {
        if (arr == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length(); i++) {
            if (i > 0) sb.append(I18n.t("  |  "));
            sb.append(String.valueOf(arr.opt(i)));
        }
        return sb.toString();
    }

    /** Yazı sütunları varsayılan siyah. Açık özel renkte metin siyah kalır. */
    private static final int INK_BG = 0xFF111111;
    private static final int INK_HEADER = 0xFF1C1C1C;

    private static int luminance(int c) {
        return (int) (0.299 * ((c >> 16) & 0xFF) + 0.587 * ((c >> 8) & 0xFF) + 0.114 * (c & 0xFF));
    }

    private static int contrastText(int bg) {
        if (((bg >>> 24) & 0xFF) < 32) return 0xFFF5F5F5;
        return luminance(bg) > 160 ? 0xFF111111 : 0xFFF5F5F5;
    }

    private static int blockSurface(Models.Block block) {
        if (block != null && block.color != null && !block.color.trim().isEmpty()) {
            try { return Color.parseColor(block.color.trim()); } catch (Exception ignored) {}
        }
        return INK_BG;
    }

    private static int blockTextColor(Context ctx, Models.Block block) {
        return contrastText(blockSurface(block));
    }

    private static int blockHintColor(int textFg) { return (textFg & 0x00FFFFFF) | 0x99000000; }

    private static int blockCellColor(Context ctx, Models.Block block, boolean header) {
        boolean custom = false;
        int base = INK_BG;
        try {
            if (block != null && block.color != null && !block.color.trim().isEmpty()) {
                base = Color.parseColor(block.color.trim());
                custom = true;
            }
        } catch (Exception ignored) { custom = false; base = INK_BG; }
        if (custom) {
            if (header) {
                return luminance(base) > 160
                        ? blendColor(base, 0xFF000000, 0.10f)
                        : blendColor(base, 0xFFFFFFFF, 0.14f);
            }
            return base;
        }
        return header ? INK_HEADER : INK_BG;
    }

    /** Cihazın varsayılan beyaz EditText zeminini düz renk ile değiştirir. */
    private static void paintField(Context ctx, EditText et, int bg, int text) {
        et.setBackground(new android.graphics.drawable.ColorDrawable(bg));
        et.setTextColor(text);
        et.setHintTextColor(blockHintColor(text));
        android.graphics.drawable.GradientDrawable cursor = new android.graphics.drawable.GradientDrawable();
        cursor.setColor(text);
        cursor.setSize(Math.max(dp(ctx, 2), 2), dp(ctx, 22));
        et.setTextCursorDrawable(cursor);
    }
    private static int blendColor(int base, int over, float amount) {
        float a = Math.max(0f, Math.min(1f, amount));
        int r = Math.round(((base >> 16) & 0xFF) * (1f - a) + ((over >> 16) & 0xFF) * a);
        int g = Math.round(((base >> 8) & 0xFF) * (1f - a) + ((over >> 8) & 0xFF) * a);
        int b = Math.round((base & 0xFF) * (1f - a) + (over & 0xFF) * a);
        return (0xFF << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    private static final ExecutorService IMG_EXEC = Executors.newSingleThreadExecutor();
    private static final Handler UI_HANDLER = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> IMG_CACHE = new LruCache<String, Bitmap>(
            (int) Math.min(24L * 1024L * 1024L, Math.max(4L * 1024L * 1024L, Runtime.getRuntime().maxMemory() / 8L))) {
        @Override protected int sizeOf(String key, Bitmap value) {
            return value == null ? 0 : value.getByteCount();
        }
    };

    private static void loadBitmapAsync(final ImageView iv, final File f, final int maxDim) {
        if (iv == null || f == null || !f.exists()) return;
        final String key = f.getAbsolutePath() + "@" + f.lastModified() + ":" + maxDim;
        Bitmap cached = IMG_CACHE.get(key);
        if (cached != null && !cached.isRecycled()) {
            iv.setImageBitmap(cached);
            return;
        }
        iv.setTag(key);
        final WeakReference<ImageView> ref = new WeakReference<ImageView>(iv);
        IMG_EXEC.execute(new Runnable() {
            @Override public void run() {
                final Bitmap bm = decodeSampled(f, maxDim);
                if (bm != null) IMG_CACHE.put(key, bm);
                UI_HANDLER.post(new Runnable() {
                    @Override public void run() {
                        ImageView target = ref.get();
                        if (target != null && key.equals(target.getTag()) && bm != null) {
                            target.setImageBitmap(bm);
                        }
                    }
                });
            }
        });
    }

    private static Bitmap decodeSampled(File f, int maxDim) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            int sample = 1;
            while ((o.outWidth / sample) > maxDim || (o.outHeight / sample) > maxDim) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), o2);
        } catch (Exception e) { return null; }
    }

    /** İzleme modunda çizim görünür ama dokunmayla değiştirilemez. */
    private static final class ReadOnlyDrawingView extends DrawingView {
        ReadOnlyDrawingView(Context ctx) { super(ctx); }
        @Override public boolean onTouchEvent(android.view.MotionEvent e) { return false; }
    }

    private static View renderTextBlock(Context ctx, final Models.Block block, final Runnable onChange) {
        final EditText et = new EditText(ctx);
        et.setText(block.data.optString("text",""));
        et.setHint("heading".equals(block.type) ? I18n.t("Başlık...") : "quote".equals(block.type) ? I18n.t("Alıntı...") : I18n.t("Yazmaya başlayın..."));
        // Daha geniş yazım alanı: metin/paragraf için büyük, rahat dokunma hedefi.
        int minLines = "heading".equals(block.type) ? 2 : ("quote".equals(block.type) ? 3 : 6);
        et.setMinLines(minLines);
        et.setMinimumHeight(dp(ctx, "heading".equals(block.type) ? 72 : ("quote".equals(block.type) ? 100 : 180)));
        et.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        et.setTextSize("heading".equals(block.type) ? (block.data.optInt("level",2)==1?24:20) : 16);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
        et.setSingleLine(false);
        int surface = blockSurface(block);
        int textFg = contrastText(surface);
        paintField(ctx, et, surface, textFg);
        et.setPadding(dp(ctx,8),dp(ctx,12),dp(ctx,8),dp(ctx,12));
        et.addTextChangedListener(simpleWatcher(new VoidFn(){ public void run(){ try { block.data.put("text", et.getText().toString()); } catch(Exception e){} if(onChange!=null) onChange.run(); } }));
        if ("heading".equals(block.type)) {
            LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL);
            LinearLayout row = new LinearLayout(ctx); row.setOrientation(LinearLayout.HORIZONTAL);
            TextView lbl = new TextView(ctx); lbl.setText(I18n.t("Seviye: ")); lbl.setTextSize(12); lbl.setTextColor(textFg); row.addView(lbl);
            final TextView lv = new TextView(ctx); lv.setText(String.valueOf(block.data.optInt("level",2))); lv.setTextColor(textFg); lv.setPadding(dp(ctx,8),0,dp(ctx,8),0); row.addView(lv);
            row.addView(smallBtn(ctx, "H1", new Runnable(){ public void run(){ try{block.data.put("level",1);}catch(Exception e){} et.setTextSize(24); lv.setText("1"); if(onChange!=null) onChange.run(); }}));
            row.addView(smallBtn(ctx, "H2", new Runnable(){ public void run(){ try{block.data.put("level",2);}catch(Exception e){} et.setTextSize(20); lv.setText("2"); if(onChange!=null) onChange.run(); }}));
            row.addView(smallBtn(ctx, "H3", new Runnable(){ public void run(){ try{block.data.put("level",3);}catch(Exception e){} et.setTextSize(17); lv.setText("3"); if(onChange!=null) onChange.run(); }}));
            box.addView(row); box.addView(et); return box;
        }
        return et;
    }

    private static View renderListBlock(final Context ctx, final Models.Block block, final Runnable onChange, final boolean todo) {
        final LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout itemsBox = new LinearLayout(ctx); itemsBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(itemsBox);
        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = new Runnable(){ public void run(){ renderListItems(ctx, block, itemsBox, onChange, todo, rebuild[0]); if(onChange!=null) onChange.run(); }};
        renderListItems(ctx, block, itemsBox, onChange, todo, rebuild[0]);
        Button add = smallBtn(ctx, I18n.t("+ Öğe"), new Runnable(){ public void run(){
            try {
                JSONArray arr = block.data.optJSONArray("items"); if (arr==null){arr=new JSONArray(); block.data.put("items",arr);} 
                if (todo) arr.put(new JSONObject().put("text","").put("checked",false)); else arr.put("");
            } catch(Exception e){}
            rebuild[0].run();
        }});
        box.addView(add);
        return box;
    }

    private static void renderListItems(final Context ctx, final Models.Block block, LinearLayout itemsBox, final Runnable onChange, final boolean todo, final Runnable rebuild) {
        itemsBox.removeAllViews();
        JSONArray arr = block.data.optJSONArray("items");
        if (arr == null) { arr = new JSONArray(); try{ block.data.put("items", arr);}catch(Exception e){} }
        final JSONArray items = arr;
        final int textFg = blockTextColor(ctx, block);
        for (int i=0;i<items.length();i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(ctx); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
            if (todo) {
                final CheckBox cb = new CheckBox(ctx);
                JSONObject it = items.optJSONObject(idx);
                cb.setChecked(it != null && it.optBoolean("checked", false));
                cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener(){ public void onCheckedChanged(CompoundButton b, boolean isChecked){ try{ items.optJSONObject(idx).put("checked", isChecked);}catch(Exception e){} if(onChange!=null) onChange.run(); }});
                row.addView(cb);
            } else {
                TextView bullet = new TextView(ctx); bullet.setText("numbered".equals(block.type) ? ((i+1)+I18n.t(". ")) : I18n.t("• "));
                bullet.setTextColor(textFg);
                row.addView(bullet);
            }
            final EditText et = new EditText(ctx);
            et.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            et.setTextSize(15);
            paintField(ctx, et, blockSurface(block), textFg);
            String val = "";
            if (todo) { JSONObject it = items.optJSONObject(idx); val = it==null?"":it.optString("text",""); }
            else { val = items.optString(idx,""); }
            et.setText(val);
            et.addTextChangedListener(simpleWatcher(new VoidFn(){ public void run(){ try{ if(todo){ JSONObject it=items.optJSONObject(idx); if(it==null){it=new JSONObject(); items.put(idx,it);} it.put("text", et.getText().toString()); } else { items.put(idx, et.getText().toString()); } }catch(Exception e){} if(onChange!=null) onChange.run(); }}));
            row.addView(et);
            row.addView(smallBtn(ctx, "x", new Runnable(){ public void run(){ JSONArray n = new JSONArray(); for(int j=0;j<items.length();j++) if(j!=idx) n.put(items.opt(j)); try{ block.data.put("items", n);}catch(Exception e){} rebuild.run(); }}));
            itemsBox.addView(row);
        }
    }

    private static View renderTableBlock(final Context ctx, final Models.Block block, final Runnable onChange, boolean advanced) {
        final LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout table = new LinearLayout(ctx); table.setOrientation(LinearLayout.VERTICAL);
        box.addView(table);
        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = new Runnable(){ public void run(){ table.removeAllViews(); buildTableRows(ctx, block, table, onChange, rebuild[0]); if(onChange!=null) onChange.run(); }};
        buildTableRows(ctx, block, table, onChange, rebuild[0]);
        LinearLayout actions = new LinearLayout(ctx); actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(smallBtn(ctx, I18n.t("+ Satır"), new Runnable(){ public void run(){ try{ JSONArray rows=block.data.optJSONArray("rows"); if(rows==null) return; int cols = rows.optJSONArray(0)!=null?rows.optJSONArray(0).length():2; JSONArray r=new JSONArray(); for(int i=0;i<cols;i++) r.put(""); rows.put(r); rebuild[0].run(); }catch(Exception e){} }}));
        actions.addView(smallBtn(ctx, I18n.t("+ Sütun"), new Runnable(){ public void run(){ try{ JSONArray rows=block.data.optJSONArray("rows"); if(rows==null) return; for(int i=0;i<rows.length();i++){ JSONArray r=rows.optJSONArray(i); if(r==null){r=new JSONArray(); rows.put(i,r);} r.put(i==0?I18n.t("Sütun"):""); } rebuild[0].run(); }catch(Exception e){} }}));
        actions.addView(smallBtn(ctx, I18n.t("- Satır"), new Runnable(){ public void run(){ try{ JSONArray rows=block.data.optJSONArray("rows"); if(rows!=null && rows.length()>1){ JSONArray n=new JSONArray(); for(int i=0;i<rows.length()-1;i++) n.put(rows.opt(i)); block.data.put("rows",n); rebuild[0].run(); } }catch(Exception e){} }}));
        box.addView(actions);
        return box;
    }

    private static void buildTableRows(Context ctx, final Models.Block block, LinearLayout table, final Runnable onChange, Runnable rebuild) {
        JSONArray rows = block.data.optJSONArray("rows");
        if (rows == null) return;
        for (int r=0;r<rows.length();r++) {
            final JSONArray row = rows.optJSONArray(r); if (row==null) continue;
            LinearLayout rowView = new LinearLayout(ctx); rowView.setOrientation(LinearLayout.HORIZONTAL);
            for (int c=0;c<row.length();c++) {
                final int rr=r, cc=c;
                final EditText cell = new EditText(ctx);
                cell.setText(row.optString(c,""));
                cell.setTextSize(13);
                int cellBg = blockCellColor(ctx, block, r==0);
                paintField(ctx, cell, cellBg, contrastText(cellBg));
                cell.setPadding(dp(ctx,6),dp(ctx,6),dp(ctx,6),dp(ctx,6));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(dp(ctx,1),dp(ctx,1),dp(ctx,1),dp(ctx,1));
                cell.setLayoutParams(lp);
                cell.addTextChangedListener(simpleWatcher(new VoidFn(){ public void run(){ try{ row.put(cc, cell.getText().toString()); }catch(Exception e){} if(onChange!=null) onChange.run(); }}));
                rowView.addView(cell);
            }
            table.addView(rowView);
        }
    }
    private static View renderImageBlock(final Context ctx, final Store store, final Models.Block block, final Runnable onChange) {
        LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL);
        final ImageView iv = new ImageView(ctx);
        iv.setAdjustViewBounds(true);
        iv.setMinimumHeight(dp(ctx,120));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        String name = block.data.optString("name","");
        if (!name.isEmpty()) {
            File f = store.attachmentFile(name);
            if (f.exists()) {
                loadBitmapAsync(iv, f, 1600);
            }
        } else {
            iv.setBackgroundColor(INK_BG);
        }
        box.addView(iv);
        final EditText caption = new EditText(ctx); caption.setHint(I18n.t("Görsel açıklaması"));
        caption.setText(block.data.optString("caption","")); caption.setTextSize(13);
        paintField(ctx, caption, blockSurface(block), blockTextColor(ctx, block));
        caption.addTextChangedListener(simpleWatcher(new VoidFn(){ public void run(){ try{ block.data.put("caption", caption.getText().toString()); }catch(Exception e){} if(onChange!=null) onChange.run(); }}));
        box.addView(caption);
        TextView hint = new TextView(ctx); hint.setText(I18n.t("Fotoğraf/video eklemek için '+ İçerik ekle' → 'Foto/video' seçeneğini kullanın."));
        hint.setTextSize(11); hint.setTextColor(0xFFBDBDBD);
        box.addView(hint);
        return box;
    }

    /**
     * Video blokları da "image" türünde saklanır; data.kind = "video" ayırıcıdır.
     * Oynatıcı düzenleme ve izleme modunda aynıdır; yalnızca açıklama alanı salt okunur olur.
     */
    private static View renderVideoBlock(final Context ctx, final Store store, final Models.Block block,
                                         final Runnable onChange, final boolean viewMode) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int muted = Ui.isDark(ctx) ? 0xFFCAC4D0 : 0xFF49454F;
        String name = block.data.optString("name", "");
        if (name.isEmpty() || store == null) {
            box.addView(readOnlyText(ctx, I18n.t("(video yok)"), muted));
            return box;
        }
        final File f = store.attachmentFile(name);
        if (!f.exists()) {
            box.addView(readOnlyText(ctx, I18n.t("(video dosyası bulunamadı)"), muted));
            return box;
        }
        VideoView vv = new VideoView(ctx);
        vv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 220)));
        try {
            vv.setVideoURI(Uri.fromFile(f));
            final MediaController mc = new MediaController(ctx);
            vv.setMediaController(mc);
            mc.setAnchorView(vv);
            vv.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer mp, int what, int extra) {
                    Toast.makeText(ctx, I18n.t("Video oynatılamadı"), Toast.LENGTH_SHORT).show();
                    return true;
                }
            });
        } catch (Exception e) {
            box.addView(readOnlyText(ctx, I18n.t("Video açılamadı: ") + e.getMessage(), muted));
        }
        box.addView(vv);
        String cap = block.data.optString("caption", "");
        if (viewMode) {
            if (!cap.isEmpty()) box.addView(readOnlyText(ctx, cap, muted));
        } else {
            final EditText caption = new EditText(ctx);
            caption.setHint(I18n.t("Video açıklaması"));
            caption.setText(cap);
            caption.setTextSize(13);
            paintField(ctx, caption, blockSurface(block), blockTextColor(ctx, block));
            caption.addTextChangedListener(simpleWatcher(new VoidFn() {
                public void run() {
                    try { block.data.put("caption", caption.getText().toString()); } catch (Exception ignored) {}
                    if (onChange != null) onChange.run();
                }
            }));
            box.addView(caption);
        }
        return box;
    }

    private static View renderDrawingBlock(final Context ctx, final Models.Block block, final Runnable onChange, boolean advanced) {
        LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL);
        final DrawingView dv = new DrawingView(ctx);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx,260));
        dv.setLayoutParams(dlp);
        dv.loadFromSvg(block.data.optString("svg",""));
        box.addView(dv);

        LinearLayout tools = new LinearLayout(ctx); tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.addView(colorBtn(ctx, I18n.t("Siyah"), 0xFF000000, dv));
        tools.addView(colorBtn(ctx, I18n.t("Kırmızı"), 0xFFD32F2F, dv));
        tools.addView(colorBtn(ctx, I18n.t("Mavi"), 0xFF1976D2, dv));
        tools.addView(colorBtn(ctx, I18n.t("Yeşil"), 0xFF388E3C, dv));
        box.addView(tools);
        LinearLayout tools2 = new LinearLayout(ctx); tools2.setOrientation(LinearLayout.HORIZONTAL);
        tools2.addView(smallBtn(ctx, I18n.t("İnce"), new Runnable(){ public void run(){ dv.setEraser(false); dv.setStrokeWidthPx(dp(ctx,2)); }}));
        tools2.addView(smallBtn(ctx, I18n.t("Orta"), new Runnable(){ public void run(){ dv.setEraser(false); dv.setStrokeWidthPx(dp(ctx,5)); }}));
        tools2.addView(smallBtn(ctx, I18n.t("Kalın"), new Runnable(){ public void run(){ dv.setEraser(false); dv.setStrokeWidthPx(dp(ctx,10)); }}));
        tools2.addView(smallBtn(ctx, I18n.t("Silgi"), new Runnable(){ public void run(){ dv.setEraser(true); dv.setStrokeWidthPx(dp(ctx,14)); }}));
        box.addView(tools2);
        LinearLayout tools3 = new LinearLayout(ctx); tools3.setOrientation(LinearLayout.HORIZONTAL);
        tools3.addView(smallBtn(ctx, I18n.t("Geri al"), new Runnable(){ public void run(){ dv.undo(); saveDrawing(block,dv,onChange); }}));
        tools3.addView(smallBtn(ctx, I18n.t("İleri al"), new Runnable(){ public void run(){ dv.redo(); saveDrawing(block,dv,onChange); }}));
        tools3.addView(smallBtn(ctx, I18n.t("Temizle"), new Runnable(){ public void run(){ dv.clearAll(); saveDrawing(block,dv,onChange); }}));
        tools3.addView(smallBtn(ctx, I18n.t("Kaydet çizim"), new Runnable(){ public void run(){ saveDrawing(block,dv,onChange); Toast.makeText(ctx,I18n.t("Çizim kaydedildi"),Toast.LENGTH_SHORT).show(); }}));
        box.addView(tools3);

        dv.setOnTouchListener(new View.OnTouchListener(){ public boolean onTouch(View v, android.view.MotionEvent e){
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP || e.getActionMasked()==android.view.MotionEvent.ACTION_CANCEL) {
                v.post(new Runnable(){ public void run(){ saveDrawing(block,dv,onChange); }});
            }
            return false; // let DrawingView handle
        }});
        TextView hint = new TextView(ctx); hint.setText(I18n.t("Çizim SVG olarak nota gömülür (taşınabilir).")); hint.setTextSize(11); hint.setTextColor(0xFFBDBDBD); box.addView(hint);
        return box;
    }

    private static void saveDrawing(Models.Block block, DrawingView dv, Runnable onChange) {
        try {
            int w = Math.max(dv.getWidth(), 800);
            int h = Math.max(dv.getHeight(), 500);
            block.data.put("svg", dv.toSvg(w,h));
            block.data.put("width", w); block.data.put("height", h);
        } catch (Exception ignored) {}
        if (onChange != null) onChange.run();
    }

    private static View renderChartBlock(final Context ctx, final Models.Block block, final Runnable onChange) {
        LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL);
        final ChartView cv = ChartView.fromBlock(ctx, block.data);
        cv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx,260)));
        box.addView(cv);
        LinearLayout actions = new LinearLayout(ctx); actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(smallBtn(ctx, I18n.t("Düzenle"), new Runnable(){ public void run(){ showChartEditor(ctx, block, cv, onChange); }}));
        actions.addView(smallBtn(ctx, I18n.t("Tür: ") + block.data.optString("chartType","bar"), new Runnable(){ public void run(){
            String cur = block.data.optString("chartType","bar");
            String next = "bar".equals(cur)?"line":"line".equals(cur)?"pie":"bar";
            try{ block.data.put("chartType", next); }catch(Exception e){}
            cv.setData(next, block.data.optJSONArray("labels"), block.data.optJSONArray("values"));
            if(onChange!=null) onChange.run();
        }}));
        box.addView(actions);
        return box;
    }

    private static void showChartEditor(final Context ctx, final Models.Block block, final ChartView cv, final Runnable onChange) {
        ScrollView sv = new ScrollView(ctx);
        LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(ctx,16),dp(ctx,12),dp(ctx,16),dp(ctx,12));
        final EditText title = new EditText(ctx); title.setHint(I18n.t("Grafik başlığı")); title.setText(block.data.optString("title",""));
        paintField(ctx, title, INK_BG, 0xFFF5F5F5); box.addView(title);
        box.addView(label(ctx, I18n.t("Etiketler (virgülle ayırın):")));
        final EditText labels = new EditText(ctx); labels.setText(joinJsonArray(block.data.optJSONArray("labels")));
        paintField(ctx, labels, INK_BG, 0xFFF5F5F5); box.addView(labels);
        box.addView(label(ctx, I18n.t("Değerler (virgülle ayırın, sayı):")));
        final EditText values = new EditText(ctx); values.setText(joinJsonArray(block.data.optJSONArray("values"))); values.setInputType(InputType.TYPE_CLASS_TEXT);
        paintField(ctx, values, INK_BG, 0xFFF5F5F5); box.addView(values);
        final Spinner type = new Spinner(ctx);
        final String[] types = new String[]{"bar","line","pie"};
        ArrayAdapter<String> ad = new ArrayAdapter<String>(ctx, android.R.layout.simple_spinner_item, types);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        type.setAdapter(ad);
        String cur = block.data.optString("chartType","bar");
        int sel = 0; for(int i=0;i<types.length;i++) if(types[i].equals(cur)) sel=i; type.setSelection(sel);
        box.addView(label(ctx,I18n.t("Tür:"))); box.addView(type);
        sv.addView(box);
        new AlertDialog.Builder(ctx).setTitle(I18n.t("Grafik verisi")).setView(sv).setPositiveButton(I18n.t("Kaydet"), new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d, int w){
            try {
                block.data.put("title", title.getText().toString());
                block.data.put("chartType", types[type.getSelectedItemPosition()]);
                block.data.put("labels", splitToJsonArray(labels.getText().toString(), false));
                block.data.put("values", splitToJsonArray(values.getText().toString(), true));
                cv.setTitle(block.data.optString("title",""));
                cv.setData(block.data.optString("chartType","bar"), block.data.optJSONArray("labels"), block.data.optJSONArray("values"));
            } catch(Exception e){}
            if(onChange!=null) onChange.run();
        }}).setNegativeButton(I18n.t("İptal"), null).show();
    }
    private static View renderComparisonBlock(final Context ctx, final Models.Block block, final Runnable onChange, boolean advanced) {
        final LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL);
        final EditText title = new EditText(ctx); title.setHint(I18n.t("Karşılaştırma başlığı")); title.setText(block.data.optString("title",""));
        paintField(ctx, title, blockSurface(block), blockTextColor(ctx, block));
        title.addTextChangedListener(simpleWatcher(new VoidFn(){ public void run(){ try{ block.data.put("title", title.getText().toString()); }catch(Exception e){} if(onChange!=null) onChange.run(); }}));
        box.addView(title);
        final LinearLayout table = new LinearLayout(ctx); table.setOrientation(LinearLayout.VERTICAL);
        box.addView(table);
        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = new Runnable(){ public void run(){ table.removeAllViews(); buildComparison(ctx, block, table, onChange, rebuild[0]); if(onChange!=null) onChange.run(); }};
        buildComparison(ctx, block, table, onChange, rebuild[0]);
        LinearLayout actions = new LinearLayout(ctx); actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(smallBtn(ctx, I18n.t("+ Satır"), new Runnable(){ public void run(){ try{ JSONArray rows=block.data.optJSONArray("rows"); JSONArray cols=block.data.optJSONArray("columns"); if(rows==null) return; JSONArray r=new JSONArray(); int n=cols==null?2:cols.length(); for(int i=0;i<n;i++) r.put(""); rows.put(r); rebuild[0].run(); }catch(Exception e){} }}));
        actions.addView(smallBtn(ctx, I18n.t("+ Sütun"), new Runnable(){ public void run(){ try{ JSONArray rows=block.data.optJSONArray("rows"); JSONArray cols=block.data.optJSONArray("columns"); if(cols==null||rows==null) return; cols.put(I18n.t("Yeni")); for(int i=0;i<rows.length();i++){ JSONArray r=rows.optJSONArray(i); if(r!=null) r.put(""); } rebuild[0].run(); }catch(Exception e){} }}));
        box.addView(actions);
        return box;
    }

    private static void buildComparison(Context ctx, final Models.Block block, LinearLayout table, final Runnable onChange, Runnable rebuild) {
        JSONArray cols = block.data.optJSONArray("columns");
        JSONArray rows = block.data.optJSONArray("rows");
        if (cols == null || rows == null) return;
        LinearLayout header = new LinearLayout(ctx); header.setOrientation(LinearLayout.HORIZONTAL);
        for (int c=0;c<cols.length();c++) {
            final int cc=c;
            final EditText cell = new EditText(ctx); cell.setText(cols.optString(c,"")); cell.setTextSize(13);
            int headBg = blockCellColor(ctx, block, true);
            paintField(ctx, cell, headBg, contrastText(headBg));
            cell.setPadding(dp(ctx,6),dp(ctx,6),dp(ctx,6),dp(ctx,6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f); lp.setMargins(dp(ctx,1),dp(ctx,1),dp(ctx,1),dp(ctx,1)); cell.setLayoutParams(lp);
            cell.addTextChangedListener(simpleWatcher(new VoidFn(){ public void run(){ try{ cols.put(cc, cell.getText().toString()); }catch(Exception e){} if(onChange!=null) onChange.run(); }}));
            header.addView(cell);
        }
        table.addView(header);
        for (int r=0;r<rows.length();r++) {
            final JSONArray row = rows.optJSONArray(r); if (row==null) continue;
            LinearLayout rowView = new LinearLayout(ctx); rowView.setOrientation(LinearLayout.HORIZONTAL);
            for (int c=0;c<cols.length();c++) {
                final int cc=c;
                final EditText cell = new EditText(ctx);
                cell.setText(row.optString(c,"")); cell.setTextSize(13);
                int cellBg = blockCellColor(ctx, block, false);
                paintField(ctx, cell, cellBg, contrastText(cellBg));
                cell.setPadding(dp(ctx,6),dp(ctx,6),dp(ctx,6),dp(ctx,6));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f); lp.setMargins(dp(ctx,1),dp(ctx,1),dp(ctx,1),dp(ctx,1)); cell.setLayoutParams(lp);
                cell.addTextChangedListener(simpleWatcher(new VoidFn(){ public void run(){ try{ while(row.length()<=cc) row.put(""); row.put(cc, cell.getText().toString()); }catch(Exception e){} if(onChange!=null) onChange.run(); }}));
                rowView.addView(cell);
            }
            table.addView(rowView);
        }
    }

    private static View renderLinkBlock(final Context ctx, final Models.Block block, final Runnable onChange) {
        LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL);
        int surface = blockSurface(block);
        int textFg = contrastText(surface);
        final EditText title = new EditText(ctx); title.setHint(I18n.t("Bağlantı başlığı")); title.setText(block.data.optString("title",""));
        final EditText url = new EditText(ctx); url.setHint("https://..."); url.setText(block.data.optString("url",""));
        paintField(ctx, title, surface, textFg);
        paintField(ctx, url, surface, textFg);
        title.addTextChangedListener(simpleWatcher(new VoidFn(){ public void run(){ try{ block.data.put("title", title.getText().toString()); }catch(Exception e){} if(onChange!=null) onChange.run(); }}));
        url.addTextChangedListener(simpleWatcher(new VoidFn(){ public void run(){ try{ block.data.put("url", url.getText().toString()); }catch(Exception e){} if(onChange!=null) onChange.run(); }}));
        box.addView(title); box.addView(url);
        box.addView(smallBtn(ctx, I18n.t("Aç"), new Runnable(){ public void run(){ try{ String u = url.getText().toString().trim(); if(!u.isEmpty()){ if(!u.startsWith("http://") && !u.startsWith("https://")) u = "https://" + u; Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u)); ctx.startActivity(i);} }catch(Exception e){ Toast.makeText(ctx,I18n.t("Bağlantı açılamadı"),Toast.LENGTH_SHORT).show(); } }}));
        return box;
    }

    // Helpers
    private static Button smallBtn(Context ctx, String text, final Runnable action) {
        Button b = new Button(ctx); b.setText(text); b.setTextSize(11);
        b.setMinHeight(0); b.setMinimumHeight(0); b.setPadding(dp(ctx,8),dp(ctx,4),dp(ctx,8),dp(ctx,4));
        b.setOnClickListener(new View.OnClickListener(){ public void onClick(View v){ if(action!=null) action.run(); }});
        return b;
    }
    private static Button colorBtn(Context ctx, String label, final int color, final DrawingView dv) {
        Button b = smallBtn(ctx, label, new Runnable(){ public void run(){ dv.setEraser(false); dv.setStrokeColor(color); }});
        b.setTextColor(color);
        return b;
    }
    private static TextView label(Context ctx, String s) { TextView t=new TextView(ctx); t.setText(s); t.setTextSize(12); t.setPadding(0,dp(ctx,8),0,0); return t; }
    private static int dp(Context ctx,int v){ return Math.round(v * ctx.getResources().getDisplayMetrics().density); }
    private static String typeName(String t) {
        if ("paragraph".equals(t)) return I18n.t("Paragraf"); if ("heading".equals(t)) return I18n.t("Başlık"); if ("bullets".equals(t)) return I18n.t("Madde listesi");
        if ("numbered".equals(t)) return I18n.t("Numaralı liste"); if ("todo".equals(t)) return I18n.t("Yapılacaklar"); if ("quote".equals(t)) return I18n.t("Alıntı");
        if ("table".equals(t)) return I18n.t("Tablo"); if ("image".equals(t)) return I18n.t("Görsel"); if ("drawing".equals(t)) return I18n.t("Çizim");
        if ("chart".equals(t)) return I18n.t("Grafik"); if ("comparison".equals(t)) return I18n.t("Karşılaştırma"); if ("link".equals(t)) return I18n.t("Bağlantı"); if ("divider".equals(t)) return I18n.t("Ayırıcı");
        return t;
    }
    private static TextWatcher simpleWatcher(final VoidFn fn) {
        return new TextWatcher(){ public void beforeTextChanged(CharSequence s,int a,int b,int c){} public void onTextChanged(CharSequence s,int a,int b,int c){} public void afterTextChanged(Editable s){ fn.run(); } };
    }
    private static String joinJsonArray(JSONArray arr) {
        if (arr == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i=0;i<arr.length();i++) { if(i>0) sb.append(I18n.t(", ")); sb.append(String.valueOf(arr.opt(i))); }
        return sb.toString();
    }
    private static JSONArray splitToJsonArray(String s, boolean numbers) {
        JSONArray a = new JSONArray();
        if (s == null) return a;
        String[] parts = s.split(",");
        for (String p : parts) {
            String t = p.trim(); if (t.isEmpty()) continue;
            if (numbers) { try { if (t.contains(".")) a.put(Double.parseDouble(t)); else a.put(Integer.parseInt(t)); } catch(Exception e){ a.put(0); } }
            else a.put(t);
        }
        return a;
    }
}
