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
    public interface PdfOpener { void open(Models.Block block); }

    /** Ekrandaki tüm video oynatıcıları; blok yenileme/arka plana geçişte durdurulur. */
    private static final Set<VideoView> ACTIVE_VIDEOS = new HashSet<VideoView>();

    public static void releaseVideoPlayback() {
        releaseVideoPlayback(false);
    }

    public static void clearVideoPlayback() {
        releaseVideoPlayback(true);
    }

    private static void releaseVideoPlayback(boolean force) {
        if (ACTIVE_VIDEOS.isEmpty()) return;
        VideoView[] videos = ACTIVE_VIDEOS.toArray(new VideoView[ACTIVE_VIDEOS.size()]);
        for (VideoView video : videos) {
            if (video == null) {
                ACTIVE_VIDEOS.remove(video);
                continue;
            }
            try {
                video.stopPlayback();
                ACTIVE_VIDEOS.remove(video);
            } catch (Exception ignored) {
                if (force) {
                    ACTIVE_VIDEOS.remove(video);
                } else {
                    try { video.pause(); } catch (Exception ignoredAgain) { }
                }
            }
        }
    }

    /** Eski API korunur; varsayılan veri artık BlockRegistry'den alınır. */
    public static Models.Block createBlock(String type) {
        return BlockRegistry.create(type);
    }

    private static final String[] BLOCK_COLOR_LABELS = {
        "Varsayılan", "Beyaz", "Pembe", "Turuncu", "Sarı", "Yeşil", "Camgöbeği", "Mavi", "Mor", "Gri"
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
        return renderBlock(ctx, store, block, onChange, onDelete, onMoveUp, onMoveDown,
                advanced, viewMode, onRebuild, null);
    }

    public static View renderBlock(final Context ctx, final Store store, final Models.Block block,
                                   final Runnable onChange, final Runnable onDelete,
                                   final Runnable onMoveUp, final Runnable onMoveDown,
                                   final boolean advanced, final boolean viewMode,
                                   final Runnable onRebuild, final NoteAudioController audioController) {
        return renderBlock(ctx, store, block, onChange, onDelete, onMoveUp, onMoveDown,
                advanced, viewMode, onRebuild, audioController, null);
    }

    public static View renderBlock(final Context ctx, final Store store, final Models.Block block,
                                   final Runnable onChange, final Runnable onDelete,
                                   final Runnable onMoveUp, final Runnable onMoveDown,
                                   final boolean advanced, final boolean viewMode,
                                   final Runnable onRebuild, final NoteAudioController audioController,
                                   final PdfOpener pdfOpener) {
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
            bg = blockSurface(ctx, block);
        }
        card.setBackgroundColor(bg);
        // Dark temada açık blok rengi seçilirse metin kontrastı için okunaklılık: kart
        // rengi aynen uygulanır (kullanıcının seçimi), içerik renkleri aşağıda ayarlanır.

        boolean advancedBlock = BlockRegistry.find(block.type) != null && !BlockRegistry.isSimpleType(block.type);
        if (!viewMode && (advanced || !advancedBlock)) {
            LinearLayout header = new LinearLayout(ctx);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            TextView typeLabel = new TextView(ctx);
            typeLabel.setText(BlockRegistry.label(ctx, block));
            typeLabel.setTextSize(11);
            typeLabel.setTextColor(contrastText(bg));
            typeLabel.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            header.addView(typeLabel);
            int headerFg = contrastText(bg);
            header.addView(smallBtn(ctx, "↑", onMoveUp, headerFg));
            header.addView(smallBtn(ctx, "↓", onMoveDown, headerFg));
            header.addView(smallBtn(ctx, "Renk", new Runnable(){ public void run(){ showBlockColorPicker(ctx, block, onChange, onRebuild); }}, headerFg));
            header.addView(smallBtn(ctx, ctx.getString(R.string.common_delete), onDelete, headerFg));
            card.addView(header);
        }

        View content;
        if (viewMode || (!advanced && advancedBlock)) {
            content = renderReadOnly(ctx, store, block, Ui.isDark(ctx), audioController, onRebuild, pdfOpener);
        } else if ("heading".equals(block.type) || "paragraph".equals(block.type) || "quote".equals(block.type)) {
            content = renderTextBlock(ctx, block, onChange, audioController, advanced);
        } else if ("bullets".equals(block.type) || "numbered".equals(block.type)) {
            content = renderListBlock(ctx, block, onChange, false);
        } else if ("todo".equals(block.type)) {
            content = renderListBlock(ctx, block, onChange, true);
        } else if ("table".equals(block.type)) {
            content = renderTableBlock(ctx, block, onChange, advanced);
        } else if (BlockRegistry.IMAGE.equals(block.type)) {
            content = BlockRegistry.isVideo(block)
                    ? renderVideoBlock(ctx, store, block, onChange, false)
                    : renderImageBlock(ctx, store, block, onChange);
        } else if (BlockRegistry.AUDIO.equals(block.type)) {
            content = renderAudioBlock(ctx, store, block, audioController, onChange, onRebuild, false);
        } else if (BlockRegistry.PDF.equals(block.type)) {
            content = renderPdfBlock(ctx, store, block, pdfOpener, onChange, false);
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
            TextView tv = new TextView(ctx); tv.setText("Desteklenmeyen blok: " + block.type); content = tv;
        }
        card.addView(content);

        LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, viewMode ? 4 : 10);
        wrap.setLayoutParams(lp);
        wrap.setBackgroundColor(viewMode ? Color.TRANSPARENT : Ui.palette(ctx).outlineVariant);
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
        Ui.dialogBuilder(ctx)
            .setTitle(ctx.getString(R.string.editor_block_color))
            .setSingleChoiceItems(BLOCK_COLOR_LABELS, current, new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d, int which) {
                    block.color = BLOCK_COLOR_HEX[which];
                    if (onChange != null) onChange.run();
                    if (onRebuild != null) onRebuild.run();
                    d.dismiss();
                }
            })
            .setNegativeButton(ctx.getString(R.string.common_cancel), null)
            .show();
    }

    /** İzleme modu: salt okunur, renksiz, arka planla bütünleşik blok görünümü. */
    private static View renderReadOnly(final Context ctx, final Store store, final Models.Block block, boolean dark,
                                       final NoteAudioController audioController, final Runnable onRebuild,
                                       final PdfOpener pdfOpener) {
        Ui.Palette palette = Ui.palette(ctx);
        int fg = palette.onSurface;
        int muted = palette.onSurfaceVariant;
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
            if (arr == null || arr.length() == 0) return readOnlyText(ctx, ctx.getString(R.string.empty_list), muted);
            for (int i = 0; i < arr.length(); i++) {
                String text;
                if ("todo".equals(type)) {
                    JSONObject it = arr.optJSONObject(i);
                    boolean checked = it != null && it.optBoolean("checked", false);
                    text = (checked ? "☑ " : "☐ ") + (it == null ? arr.optString(i, "") : it.optString("text", ""));
                    TextView tv = readOnlyText(ctx, text, fg);
                    if (checked) tv.setTextColor(muted);
                    box.addView(tv);
                } else {
                    text = ("numbered".equals(type) ? (i + 1) + ". " : "• ") + arr.optString(i, "");
                    box.addView(readOnlyText(ctx, text, fg));
                }
            }
            return box;
        }
        if ("table".equals(type)) {
            JSONArray rows = block.data.optJSONArray("rows");
            if (rows == null || rows.length() == 0) return readOnlyText(ctx, ctx.getString(R.string.empty_table), muted);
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
        if (BlockRegistry.PDF.equals(type)) {
            return renderPdfBlock(ctx, store, block, pdfOpener, null, true);
        }
        if (BlockRegistry.AUDIO.equals(type)) {
            return renderAudioBlock(ctx, store, block, audioController, null, onRebuild, true);
        }
        if (BlockRegistry.isVideo(block)) {
            return renderVideoBlock(ctx, store, block, null, true);
        }
        if ("image".equals(type)) {
            String name = BlockRegistry.attachmentName(block);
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
            if (!drawn) box.addView(readOnlyText(ctx, ctx.getString(R.string.no_image), muted));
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
                box.addView(readOnlyText(ctx, ctx.getString(R.string.no_drawing), muted));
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
            if (i > 0) sb.append("  |  ");
            sb.append(String.valueOf(arr.opt(i)));
        }
        return sb.toString();
    }

    private static int luminance(int c) {
        return (int) (0.299 * ((c >> 16) & 0xFF) + 0.587 * ((c >> 8) & 0xFF) + 0.114 * (c & 0xFF));
    }

    private static int contrastText(int bg) {
        if (((bg >>> 24) & 0xFF) < 32) return 0xFFF5F5F5;
        return luminance(bg) > 160 ? 0xFF111111 : 0xFFF5F5F5;
    }

    private static int blockSurface(Context ctx, Models.Block block) {
        if (block != null && block.color != null && !block.color.trim().isEmpty()) {
            try { return Color.parseColor(block.color.trim()); } catch (Exception ignored) {}
        }
        return Ui.palette(ctx).card;
    }

    private static int blockTextColor(Context ctx, Models.Block block) {
        return contrastText(blockSurface(ctx, block));
    }

    private static int blockHintColor(int textFg) { return (textFg & 0x00FFFFFF) | 0x99000000; }

    private static int blockCellColor(Context ctx, Models.Block block, boolean header) {
        boolean custom = false;
        int base = Ui.palette(ctx).card;
        try {
            if (block != null && block.color != null && !block.color.trim().isEmpty()) {
                base = Color.parseColor(block.color.trim());
                custom = true;
            }
        } catch (Exception ignored) { custom = false; base = Ui.palette(ctx).card; }
        if (custom) {
            if (header) {
                return luminance(base) > 160
                        ? blendColor(base, 0xFF000000, 0.10f)
                        : blendColor(base, 0xFFFFFFFF, 0.14f);
            }
            return base;
        }
        return header ? Ui.palette(ctx).surfaceContainerHigh : Ui.palette(ctx).card;
    }

    /** Giriş alanlarını tema yüzeyine ve yuvarlak Material formuna uygular. */
    private static void paintField(Context ctx, EditText et, int bg, int text) {
        et.setBackground(Ui.roundedDrawable(ctx, bg, 14, Ui.palette(ctx).outlineVariant, 1));
        et.setTextColor(text);
        et.setHintTextColor(blockHintColor(text));
        android.graphics.drawable.GradientDrawable cursor = new android.graphics.drawable.GradientDrawable();
        cursor.setColor(text);
        cursor.setSize(Math.max(dp(ctx, 2), 2), dp(ctx, 22));
        if (android.os.Build.VERSION.SDK_INT >= 29) et.setTextCursorDrawable(cursor);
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

    private static View renderTextBlock(Context ctx, final Models.Block block, final Runnable onChange, final NoteAudioController audioController, boolean advanced) {
        final EditText et = new EditText(ctx);
        et.setText(block.data.optString("text",""));
        et.setHint("heading".equals(block.type) ? ctx.getString(R.string.editor_title_hint) : "quote".equals(block.type) ? ctx.getString(R.string.editor_quote_hint) : ctx.getString(R.string.editor_start_hint));
        // Daha geniş yazım alanı: metin/paragraf için büyük, rahat dokunma hedefi.
        int minLines = "heading".equals(block.type) ? 2 : ("quote".equals(block.type) ? 3 : 6);
        et.setMinLines(minLines);
        et.setMinimumHeight(dp(ctx, "heading".equals(block.type) ? 72 : ("quote".equals(block.type) ? 100 : 180)));
        et.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        et.setTextSize("heading".equals(block.type) ? (block.data.optInt("level",2)==1?24:20) : 16);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
        et.setSingleLine(false);
        int surface = blockSurface(ctx, block);
        int textFg = contrastText(surface);
        paintField(ctx, et, surface, textFg);
        et.setPadding(dp(ctx,8),dp(ctx,12),dp(ctx,8),dp(ctx,12));
        et.addTextChangedListener(simpleWatcher(new VoidFn(){ public void run(){ try { block.data.put("text", et.getText().toString()); } catch(Exception e){} if(onChange!=null) onChange.run(); } }));
        if ("heading".equals(block.type)) {
            LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL);
            LinearLayout row = new LinearLayout(ctx); row.setOrientation(LinearLayout.HORIZONTAL);
            TextView lbl = new TextView(ctx); lbl.setText("Seviye: "); lbl.setTextSize(12); lbl.setTextColor(textFg); row.addView(lbl);
            final TextView lv = new TextView(ctx); lv.setText(String.valueOf(block.data.optInt("level",2))); lv.setTextColor(textFg); lv.setPadding(dp(ctx,8),0,dp(ctx,8),0); row.addView(lv);
            row.addView(smallBtn(ctx, "H1", new Runnable(){ public void run(){ try{block.data.put("level",1);}catch(Exception e){} et.setTextSize(24); lv.setText("1"); if(onChange!=null) onChange.run(); }}));
            row.addView(smallBtn(ctx, "H2", new Runnable(){ public void run(){ try{block.data.put("level",2);}catch(Exception e){} et.setTextSize(20); lv.setText("2"); if(onChange!=null) onChange.run(); }}));
            row.addView(smallBtn(ctx, "H3", new Runnable(){ public void run(){ try{block.data.put("level",3);}catch(Exception e){} et.setTextSize(17); lv.setText("3"); if(onChange!=null) onChange.run(); }}));
            box.addView(row); box.addView(et);
            if (advanced) addSpeechButton(ctx, et, audioController, box);
            return box;
        }
        LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL);
        box.addView(et);
        if (advanced) addSpeechButton(ctx, et, audioController, box);
        return box;
    }

    private static void addSpeechButton(Context ctx, final EditText target,
                                        final NoteAudioController controller, LinearLayout parent) {
        if (controller == null) return;
        parent.addView(smallBtn(ctx, "Sesli yaz / Durdur", new Runnable() {
            @Override public void run() {
                if (controller.isSpeechListening()) {
                    controller.stopSpeech();
                } else {
                    controller.startSpeechToText(target, new NoteAudioController.SpeechCallback() {
                        @Override public void onError(String message) {
                            Toast.makeText(ctx, message, Toast.LENGTH_LONG).show();
                        }
                        @Override public void onInfo(String message) {
                            Toast.makeText(ctx, message, Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }));
    }

    private static View renderListBlock(final Context ctx, final Models.Block block, final Runnable onChange, final boolean todo) {
        final LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout itemsBox = new LinearLayout(ctx); itemsBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(itemsBox);
        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = new Runnable(){ public void run(){ renderListItems(ctx, block, itemsBox, onChange, todo, rebuild[0]); if(onChange!=null) onChange.run(); }};
        renderListItems(ctx, block, itemsBox, onChange, todo, rebuild[0]);
        Button add = smallBtn(ctx, ctx.getString(R.string.add_item), new Runnable(){ public void run(){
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
                cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener(){ public void onCheckedChanged(CompoundButton b, boolean isChecked){ try{ JSONObject item=items.optJSONObject(idx); if(item==null){ item=new JSONObject(); item.put("text", items.optString(idx, "")); items.put(idx, item); } item.put("checked", isChecked); }catch(Exception e){} if(onChange!=null) onChange.run(); }});
                row.addView(cb);
            } else {
                TextView bullet = new TextView(ctx); bullet.setText("numbered".equals(block.type) ? ((i+1)+". ") : "• ");
                bullet.setTextColor(textFg);
                row.addView(bullet);
            }
            final EditText et = new EditText(ctx);
            et.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            et.setTextSize(15);
            paintField(ctx, et, blockSurface(ctx, block), textFg);
            String val = "";
            if (todo) { JSONObject it = items.optJSONObject(idx); val = it==null?items.optString(idx,""):it.optString("text",""); }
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
        actions.addView(smallBtn(ctx, ctx.getString(R.string.add_row), new Runnable(){ public void run(){ try{ JSONArray rows=block.data.optJSONArray("rows"); if(rows==null) return; int cols = rows.optJSONArray(0)!=null?rows.optJSONArray(0).length():2; JSONArray r=new JSONArray(); for(int i=0;i<cols;i++) r.put(""); rows.put(r); rebuild[0].run(); }catch(Exception e){} }}));
        actions.addView(smallBtn(ctx, ctx.getString(R.string.add_column), new Runnable(){ public void run(){ try{ JSONArray rows=block.data.optJSONArray("rows"); if(rows==null) return; for(int i=0;i<rows.length();i++){ JSONArray r=rows.optJSONArray(i); if(r==null){r=new JSONArray(); rows.put(i,r);} r.put(i==0?ctx.getString(R.string.column):""); } rebuild[0].run(); }catch(Exception e){} }}));
        actions.addView(smallBtn(ctx, ctx.getString(R.string.remove_row), new Runnable(){ public void run(){ try{ JSONArray rows=block.data.optJSONArray("rows"); if(rows!=null && rows.length()>1){ JSONArray n=new JSONArray(); for(int i=0;i<rows.length()-1;i++) n.put(rows.opt(i)); block.data.put("rows",n); rebuild[0].run(); } }catch(Exception e){} }}));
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
    private static View renderPdfBlock(final Context ctx, final Store store, final Models.Block block,
                                       final PdfOpener opener, final Runnable onChange, boolean viewMode) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int muted = Ui.palette(ctx).onSurfaceVariant;
        String name = BlockRegistry.attachmentName(block);
        if (name.isEmpty() || store == null) {
            box.addView(readOnlyText(ctx, ctx.getString(R.string.no_pdf), muted));
            return box;
        }
        File file = store.attachmentFile(name);
        if (!file.exists()) {
            box.addView(readOnlyText(ctx, ctx.getString(R.string.pdf_not_found), muted));
            return box;
        }
        TextView title = readOnlyText(ctx, name, muted);
        title.setMaxLines(1);
        title.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        box.addView(title);
        JSONArray annotations = block.data.optJSONArray("annotations");
        int annotationCount = annotations == null ? 0 : annotations.length();
        box.addView(readOnlyText(ctx, block.data.optInt("pageCount", 0) + " sayfa • "
                + ctx.getString(R.string.pdf_annotations_count, annotationCount), muted));
        if (opener != null) {
            box.addView(smallBtn(ctx, ctx.getString(R.string.open_pdf), new Runnable() {
                public void run() { opener.open(block); }
            }));
        }
        String caption = block.data.optString("caption", "");
        if (viewMode) {
            if (!caption.isEmpty()) box.addView(readOnlyText(ctx, caption, muted));
        } else {
            final EditText captionInput = new EditText(ctx);
            captionInput.setHint(ctx.getString(R.string.editor_pdf_caption));
            captionInput.setText(caption);
            captionInput.setTextSize(13);
            paintField(ctx, captionInput, blockSurface(ctx, block), blockTextColor(ctx, block));
            captionInput.addTextChangedListener(simpleWatcher(new VoidFn() {
                public void run() {
                    try { block.data.put("caption", captionInput.getText().toString()); }
                    catch (Exception ignored) {}
                    if (onChange != null) onChange.run();
                }
            }));
            box.addView(captionInput);
        }
        return box;
    }

    private static View renderAudioBlock(final Context ctx, final Store store, final Models.Block block,
                                         final NoteAudioController controller, final Runnable onChange,
                                         final Runnable onRebuild, boolean viewMode) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int muted = Ui.palette(ctx).onSurfaceVariant;
        String name = BlockRegistry.attachmentName(block);

        if (controller != null && controller.isRecording(block)) {
            TextView status = readOnlyText(ctx, ctx.getString(R.string.recording), 0xFFD32F2F);
            status.setTypeface(status.getTypeface(), android.graphics.Typeface.BOLD);
            box.addView(status);
            final TextView timer = readOnlyText(ctx, formatDuration(controller.recordingElapsedMs()), 0xFFD32F2F);
            box.addView(timer);
            final AudioWaveView wave = new AudioWaveView(ctx);
            wave.setRecording(true);
            wave.setAmplitude(controller.recordingAmplitude());
            wave.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 48)));
            box.addView(wave);
            LinearLayout controls = new LinearLayout(ctx);
            controls.setOrientation(LinearLayout.HORIZONTAL);
            Button stop = smallBtn(ctx, "Durdur", new Runnable() {
                @Override public void run() { controller.stopRecording(); }
            });
            stop.setTextColor(0xFFFFFFFF);
            stop.setBackgroundColor(0xFFD32F2F);
            stop.setMinHeight(dp(ctx, 48));
            controls.addView(stop);
            controls.addView(smallBtn(ctx, ctx.getString(R.string.common_cancel), new Runnable() {
                @Override public void run() { controller.cancelRecording(); }
            }));
            box.addView(controls);
            controller.setRecordingCallback(recordingCallback(ctx, block, onChange, onRebuild, timer, wave));
            return box;
        }

        if (name.isEmpty()) {
            if (!viewMode && controller != null && store != null) {
                box.addView(readOnlyText(ctx, ctx.getString(R.string.no_recording), muted));
                box.addView(smallBtn(ctx, ctx.getString(R.string.start_recording), new Runnable() {
                    @Override public void run() {
                        controller.startRecording(block, recordingCallback(ctx, block, onChange, onRebuild, null, null));
                    }
                }));
            } else {
                box.addView(readOnlyText(ctx, ctx.getString(R.string.no_audio), muted));
            }
            return box;
        }
        if (store == null) {
            box.addView(readOnlyText(ctx, ctx.getString(R.string.no_audio), muted));
            return box;
        }
        File file = store.attachmentFile(name);
        if (!file.exists()) {
            box.addView(readOnlyText(ctx, ctx.getString(R.string.audio_not_found), muted));
            return box;
        }
        if (controller == null) {
            box.addView(readOnlyText(ctx, ctx.getString(R.string.playback_unavailable), muted));
            return box;
        }

        String container = block.data.optString("container", "");
        String codecs = block.data.optString("codecSummary", "");
        if (container.length() > 0 || codecs.length() > 0) {
            String meta = container + (codecs.length() > 0 ? " • " + codecs : "");
            box.addView(readOnlyText(ctx, meta, muted));
        }
        final AudioWaveView wave = new AudioWaveView(ctx);
        wave.setRecording(false);
        final TextView time = readOnlyText(ctx, "00:00 / 00:00", muted);
        time.setTextSize(11);
        final Button playButton = smallBtn(ctx, playbackLabel(ctx, controller.playbackState(block)), new Runnable() {
            @Override public void run() {}
        });
        final NoteAudioController.PlaybackCallback callback = new NoteAudioController.PlaybackCallback() {
            @Override public void onPlaybackState(Models.Block changedBlock, String state, String error) {
                playButton.setText(playbackLabel(ctx, state));
                if (error != null) Toast.makeText(ctx, error, Toast.LENGTH_LONG).show();
            }
            @Override public void onPlaybackProgress(Models.Block changedBlock, int positionMs, int durationMs) {
                wave.setProgress(positionMs, durationMs);
                time.setText(formatDuration(positionMs) + " / " + formatDuration(durationMs));
            }
        };
        if (controller.playbackState(block) != NoteAudioController.STATE_IDLE) {
            controller.setPlaybackCallback(callback);
        }
        final Runnable togglePlayback = new Runnable() {
            @Override public void run() {
                controller.setPlaybackCallback(callback);
                controller.togglePlayback(block, store, callback);
            }
        };
        playButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { togglePlayback.run(); }
        });
        wave.setOnSeekListener(new AudioWaveView.OnSeekListener() {
            @Override public void onSeek(float fraction) {
                controller.setPlaybackCallback(callback);
                controller.seekPlayback(block, fraction, callback);
            }
        });

        long initialDuration = block.data.optLong("duration", 0L);
        int initialPosition = controller.playbackPosition(block);
        int playerDuration = controller.playbackDuration(block);
        if (playerDuration > 0) initialDuration = playerDuration;
        wave.setProgress(initialPosition, (int) initialDuration);
        time.setText(formatDuration(initialPosition) + " / " + formatDuration(initialDuration));

        LinearLayout playerRow = new LinearLayout(ctx);
        playerRow.setOrientation(LinearLayout.HORIZONTAL);
        playerRow.setGravity(Gravity.CENTER_VERTICAL);
        playerRow.addView(playButton);
        playerRow.addView(wave, new LinearLayout.LayoutParams(0, dp(ctx, 44), 1f));
        playerRow.addView(time);
        box.addView(playerRow);
        LinearLayout metaRow = new LinearLayout(ctx);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView fileName = readOnlyText(ctx, name, muted);
        fileName.setTextSize(12);
        fileName.setMaxLines(1);
        fileName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        fileName.setClickable(true);
        fileName.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { togglePlayback.run(); }
        });
        metaRow.addView(fileName, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        metaRow.addView(smallBtn(ctx, "Durdur", new Runnable() {
            @Override public void run() {
                controller.setPlaybackCallback(callback);
                controller.stopPlayback();
            }
        }));
        box.addView(metaRow);
        String caption = block.data.optString("caption", "");
        if (!caption.isEmpty()) box.addView(readOnlyText(ctx, caption, muted));
        return box;
    }

    private static NoteAudioController.RecordingCallback recordingCallback(
            final Context ctx, final Models.Block block, final Runnable onChange,
            final Runnable onRebuild, final TextView timer, final AudioWaveView wave) {
        return new NoteAudioController.RecordingCallback() {
            @Override public void onRecordingStarted(Models.Block changedBlock) {
                if (onRebuild != null) onRebuild.run();
            }
            @Override public void onRecordingFinished(Models.Block changedBlock, java.io.File file, long durationMs) {
                if (onChange != null) onChange.run();
                if (onRebuild != null) onRebuild.run();
                Toast.makeText(ctx, ctx.getString(R.string.editor_audio_saved), Toast.LENGTH_SHORT).show();
            }
            @Override public void onRecordingError(Models.Block changedBlock, String message, boolean cancelled) {
                if (onChange != null) onChange.run();
                if (onRebuild != null) onRebuild.run();
                Toast.makeText(ctx, message == null ? ctx.getString(R.string.editor_recording_failed) : message, Toast.LENGTH_LONG).show();
            }
            @Override public void onRecordingProgress(long elapsedMs, float amplitude) {
                if (timer != null) timer.setText(formatDuration(elapsedMs));
                if (wave != null) wave.setAmplitude(amplitude);
            }
        };
    }

    private static String playbackLabel(Context ctx, String state) {
        if (NoteAudioController.STATE_PLAYING.equals(state)) return ctx.getString(R.string.play_pause);
        if (NoteAudioController.STATE_PAUSED.equals(state)) return ctx.getString(R.string.play_resume);
        if (NoteAudioController.STATE_PREPARING.equals(state)) return ctx.getString(R.string.loading);
        return ctx.getString(R.string.play);
    }

    private static String formatDuration(long durationMs) {
        long seconds = durationMs / 1000L;
        return String.format(Locale.US, "%02d:%02d", seconds / 60L, seconds % 60L);
    }

    private static View renderImageBlock(final Context ctx, final Store store, final Models.Block block, final Runnable onChange) {
        LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL);
        final ImageView iv = new ImageView(ctx);
        iv.setAdjustViewBounds(true);
        iv.setMinimumHeight(dp(ctx,120));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        String name = BlockRegistry.attachmentName(block);
        if (!name.isEmpty()) {
            File f = store.attachmentFile(name);
            if (f.exists()) {
                loadBitmapAsync(iv, f, 1600);
            }
        } else {
            iv.setBackgroundColor(Ui.palette(ctx).surfaceContainer);
        }
        box.addView(iv);
        final EditText caption = new EditText(ctx); caption.setHint(ctx.getString(R.string.editor_image_caption));
        caption.setText(block.data.optString("caption","")); caption.setTextSize(13);
        paintField(ctx, caption, blockSurface(ctx, block), blockTextColor(ctx, block));
        caption.addTextChangedListener(simpleWatcher(new VoidFn(){ public void run(){ try{ block.data.put("caption", caption.getText().toString()); }catch(Exception e){} if(onChange!=null) onChange.run(); }}));
        box.addView(caption);
        TextView hint = new TextView(ctx); hint.setText(ctx.getString(R.string.media_hint));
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
        int muted = Ui.palette(ctx).onSurfaceVariant;
        String name = BlockRegistry.attachmentName(block);
        if (name.isEmpty() || store == null) {
            box.addView(readOnlyText(ctx, "(video yok)", muted));
            return box;
        }
        final File f = store.attachmentFile(name);
        if (!f.exists()) {
            box.addView(readOnlyText(ctx, ctx.getString(R.string.video_not_found), muted));
            return box;
        }
        final TextView error = readOnlyText(ctx, "", 0xFFD32F2F);
        error.setVisibility(View.GONE);
        box.addView(error);
        final VideoView vv = new VideoView(ctx);
        ACTIVE_VIDEOS.add(vv);
        vv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 220)));
        vv.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override public void onPrepared(MediaPlayer mp) {
                error.setVisibility(View.GONE);
                vv.setVisibility(View.VISIBLE);
            }
        });
        vv.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override public boolean onError(MediaPlayer mp, int what, int extra) {
                String message = MediaInspector.playbackError(what, extra);
                String codecs = block.data.optString("codecSummary", "");
                if (codecs.length() > 0) message += "; codec: " + codecs;
                error.setText(message);
                error.setVisibility(View.VISIBLE);
                vv.setVisibility(View.GONE);
                return true;
            }
        });
        try {
            vv.setVideoPath(f.getAbsolutePath());
            final MediaController mc = new MediaController(ctx);
            vv.setMediaController(mc);
            mc.setAnchorView(vv);
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            error.setText(ctx.getString(R.string.video_open_failed, message));
            error.setVisibility(View.VISIBLE);
            vv.setVisibility(View.GONE);
        }
        box.addView(vv);
        String container = block.data.optString("container", "");
        String codecs = block.data.optString("codecSummary", "");
        if (container.length() > 0 || codecs.length() > 0) {
            String meta = container + (codecs.length() > 0 ? " • " + codecs : "");
            box.addView(readOnlyText(ctx, meta, muted));
        }
        String cap = block.data.optString("caption", "");
        if (viewMode) {
            if (!cap.isEmpty()) box.addView(readOnlyText(ctx, cap, muted));
        } else {
            final EditText caption = new EditText(ctx);
            caption.setHint(ctx.getString(R.string.editor_video_caption));
            caption.setText(cap);
            caption.setTextSize(13);
            paintField(ctx, caption, blockSurface(ctx, block), blockTextColor(ctx, block));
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
        tools.addView(colorBtn(ctx, "Siyah", 0xFF000000, dv));
        tools.addView(colorBtn(ctx, ctx.getString(R.string.color_red), 0xFFD32F2F, dv));
        tools.addView(colorBtn(ctx, "Mavi", 0xFF1976D2, dv));
        tools.addView(colorBtn(ctx, ctx.getString(R.string.color_green), 0xFF388E3C, dv));
        box.addView(tools);
        LinearLayout tools2 = new LinearLayout(ctx); tools2.setOrientation(LinearLayout.HORIZONTAL);
        tools2.addView(smallBtn(ctx, ctx.getString(R.string.thin), new Runnable(){ public void run(){ dv.setEraser(false); dv.setStrokeWidthPx(dp(ctx,2)); }}));
        tools2.addView(smallBtn(ctx, "Orta", new Runnable(){ public void run(){ dv.setEraser(false); dv.setStrokeWidthPx(dp(ctx,5)); }}));
        tools2.addView(smallBtn(ctx, ctx.getString(R.string.thick), new Runnable(){ public void run(){ dv.setEraser(false); dv.setStrokeWidthPx(dp(ctx,10)); }}));
        tools2.addView(smallBtn(ctx, "Silgi", new Runnable(){ public void run(){ dv.setEraser(true); dv.setStrokeWidthPx(dp(ctx,14)); }}));
        box.addView(tools2);
        LinearLayout tools3 = new LinearLayout(ctx); tools3.setOrientation(LinearLayout.HORIZONTAL);
        tools3.addView(smallBtn(ctx, "Geri al", new Runnable(){ public void run(){ dv.undo(); saveDrawing(block,dv,onChange); }}));
        tools3.addView(smallBtn(ctx, ctx.getString(R.string.redo), new Runnable(){ public void run(){ dv.redo(); saveDrawing(block,dv,onChange); }}));
        tools3.addView(smallBtn(ctx, "Temizle", new Runnable(){ public void run(){ dv.clearAll(); saveDrawing(block,dv,onChange); }}));
        tools3.addView(smallBtn(ctx, ctx.getString(R.string.save_drawing), new Runnable(){ public void run(){ saveDrawing(block,dv,onChange); Toast.makeText(ctx,ctx.getString(R.string.drawing_saved),Toast.LENGTH_SHORT).show(); }}));
        box.addView(tools3);

        dv.setOnTouchListener(new View.OnTouchListener(){ public boolean onTouch(View v, android.view.MotionEvent e){
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP || e.getActionMasked()==android.view.MotionEvent.ACTION_CANCEL) {
                v.post(new Runnable(){ public void run(){ saveDrawing(block,dv,onChange); }});
            }
            return false; // let DrawingView handle
        }});
        TextView hint = new TextView(ctx); hint.setText(ctx.getString(R.string.drawing_hint)); hint.setTextSize(11); hint.setTextColor(0xFFBDBDBD); box.addView(hint);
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
        actions.addView(smallBtn(ctx, ctx.getString(R.string.edit_chart), new Runnable(){ public void run(){ showChartEditor(ctx, block, cv, onChange); }}));
        actions.addView(smallBtn(ctx, "Tür: " + block.data.optString("chartType","bar"), new Runnable(){ public void run(){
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
        final EditText title = new EditText(ctx); title.setHint(ctx.getString(R.string.chart_title_hint)); title.setText(block.data.optString("title",""));
        paintField(ctx, title, Ui.palette(ctx).surfaceContainer, Ui.palette(ctx).onSurface); box.addView(title);
        box.addView(label(ctx, ctx.getString(R.string.chart_labels_hint)));
        final EditText labels = new EditText(ctx); labels.setText(joinJsonArray(block.data.optJSONArray("labels")));
        paintField(ctx, labels, Ui.palette(ctx).surfaceContainer, Ui.palette(ctx).onSurface); box.addView(labels);
        box.addView(label(ctx, ctx.getString(R.string.chart_values_hint)));
        final EditText values = new EditText(ctx); values.setText(joinJsonArray(block.data.optJSONArray("values"))); values.setInputType(InputType.TYPE_CLASS_TEXT);
        paintField(ctx, values, Ui.palette(ctx).surfaceContainer, Ui.palette(ctx).onSurface); box.addView(values);
        final Spinner type = new Spinner(ctx);
        final String[] types = new String[]{"bar","line","pie"};
        ArrayAdapter<String> ad = new ArrayAdapter<String>(ctx, android.R.layout.simple_spinner_item, types);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        type.setAdapter(ad);
        type.setBackground(Ui.roundedDrawable(ctx, Ui.palette(ctx).surfaceContainer, 18, Ui.palette(ctx).outlineVariant, 1));
        type.setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8));
        String cur = block.data.optString("chartType","bar");
        int sel = 0; for(int i=0;i<types.length;i++) if(types[i].equals(cur)) sel=i; type.setSelection(sel);
        box.addView(label(ctx,ctx.getString(R.string.type))); box.addView(type);
        sv.addView(box);
        Ui.dialogBuilder(ctx).setTitle("Grafik verisi").setView(sv).setPositiveButton(ctx.getString(R.string.common_save), new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d, int w){
            try {
                block.data.put("title", title.getText().toString());
                block.data.put("chartType", types[type.getSelectedItemPosition()]);
                block.data.put("labels", splitToJsonArray(labels.getText().toString(), false));
                block.data.put("values", splitToJsonArray(values.getText().toString(), true));
                cv.setTitle(block.data.optString("title",""));
                cv.setData(block.data.optString("chartType","bar"), block.data.optJSONArray("labels"), block.data.optJSONArray("values"));
            } catch(Exception e){}
            if(onChange!=null) onChange.run();
        }}).setNegativeButton(ctx.getString(R.string.common_cancel), null).show();
    }
    private static View renderComparisonBlock(final Context ctx, final Models.Block block, final Runnable onChange, boolean advanced) {
        final LinearLayout box = new LinearLayout(ctx); box.setOrientation(LinearLayout.VERTICAL);
        final EditText title = new EditText(ctx); title.setHint(ctx.getString(R.string.comparison_title_hint)); title.setText(block.data.optString("title",""));
        paintField(ctx, title, blockSurface(ctx, block), blockTextColor(ctx, block));
        title.addTextChangedListener(simpleWatcher(new VoidFn(){ public void run(){ try{ block.data.put("title", title.getText().toString()); }catch(Exception e){} if(onChange!=null) onChange.run(); }}));
        box.addView(title);
        final LinearLayout table = new LinearLayout(ctx); table.setOrientation(LinearLayout.VERTICAL);
        box.addView(table);
        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = new Runnable(){ public void run(){ table.removeAllViews(); buildComparison(ctx, block, table, onChange, rebuild[0]); if(onChange!=null) onChange.run(); }};
        buildComparison(ctx, block, table, onChange, rebuild[0]);
        LinearLayout actions = new LinearLayout(ctx); actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(smallBtn(ctx, ctx.getString(R.string.add_row), new Runnable(){ public void run(){ try{ JSONArray rows=block.data.optJSONArray("rows"); JSONArray cols=block.data.optJSONArray("columns"); if(rows==null) return; JSONArray r=new JSONArray(); int n=cols==null?2:cols.length(); for(int i=0;i<n;i++) r.put(""); rows.put(r); rebuild[0].run(); }catch(Exception e){} }}));
        actions.addView(smallBtn(ctx, ctx.getString(R.string.add_column), new Runnable(){ public void run(){ try{ JSONArray rows=block.data.optJSONArray("rows"); JSONArray cols=block.data.optJSONArray("columns"); if(cols==null||rows==null) return; cols.put(ctx.getString(R.string.new_item)); for(int i=0;i<rows.length();i++){ JSONArray r=rows.optJSONArray(i); if(r!=null) r.put(""); } rebuild[0].run(); }catch(Exception e){} }}));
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
        int surface = blockSurface(ctx, block);
        int textFg = contrastText(surface);
        final EditText title = new EditText(ctx); title.setHint(ctx.getString(R.string.link_title_hint)); title.setText(block.data.optString("title",""));
        final EditText url = new EditText(ctx); url.setHint("https://..."); url.setText(block.data.optString("url",""));
        paintField(ctx, title, surface, textFg);
        paintField(ctx, url, surface, textFg);
        title.addTextChangedListener(simpleWatcher(new VoidFn(){ public void run(){ try{ block.data.put("title", title.getText().toString()); }catch(Exception e){} if(onChange!=null) onChange.run(); }}));
        url.addTextChangedListener(simpleWatcher(new VoidFn(){ public void run(){ try{ block.data.put("url", url.getText().toString()); }catch(Exception e){} if(onChange!=null) onChange.run(); }}));
        box.addView(title); box.addView(url);
        box.addView(smallBtn(ctx, ctx.getString(R.string.open_link), new Runnable(){ public void run(){ try{ String u = url.getText().toString().trim(); if(!u.isEmpty()){ if(!u.startsWith("http://") && !u.startsWith("https://")) u = "https://" + u; Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u)); ctx.startActivity(i);} }catch(Exception e){ Toast.makeText(ctx,ctx.getString(R.string.link_open_failed),Toast.LENGTH_SHORT).show(); } }}));
        return box;
    }

    // Helpers
    private static Button smallBtn(Context ctx, String text, final Runnable action) {
        Ui.Palette p = Ui.palette(ctx);
        Button b = new Button(ctx);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextSize(11);
        b.setTextColor(p.primary);
        b.setMinHeight(dp(ctx, 36));
        b.setMinimumHeight(dp(ctx, 36));
        b.setPadding(dp(ctx, 10), dp(ctx, 5), dp(ctx, 10), dp(ctx, 5));
        b.setBackground(Ui.rippleDrawable(ctx, Color.TRANSPARENT, p.ripple, 18, Color.TRANSPARENT, 0));
        b.setStateListAnimator(null);
        b.setOnClickListener(new View.OnClickListener(){ public void onClick(View v){ if(action!=null) action.run(); }});
        return b;
    }
    private static Button smallBtn(Context ctx, String text, final Runnable action, int textColor) {
        Button button = smallBtn(ctx, text, action);
        button.setTextColor(textColor);
        return button;
    }

    private static Button colorBtn(Context ctx, String label, final int color, final DrawingView dv) {
        Button b = smallBtn(ctx, label, new Runnable(){ public void run(){ dv.setEraser(false); dv.setStrokeColor(color); }});
        b.setTextColor(color);
        return b;
    }
    private static TextView label(Context ctx, String s) { TextView t=new TextView(ctx); t.setText(s); t.setTextSize(12); t.setTextColor(Ui.palette(ctx).onSurfaceVariant); t.setPadding(0,dp(ctx,8),0,0); return t; }
    private static int dp(Context ctx,int v){ return Math.round(v * ctx.getResources().getDisplayMetrics().density); }
    private static TextWatcher simpleWatcher(final VoidFn fn) {
        return new TextWatcher(){ public void beforeTextChanged(CharSequence s,int a,int b,int c){} public void onTextChanged(CharSequence s,int a,int b,int c){} public void afterTextChanged(Editable s){ fn.run(); } };
    }
    private static String joinJsonArray(JSONArray arr) {
        if (arr == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i=0;i<arr.length();i++) { if(i>0) sb.append(", "); sb.append(String.valueOf(arr.opt(i))); }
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
