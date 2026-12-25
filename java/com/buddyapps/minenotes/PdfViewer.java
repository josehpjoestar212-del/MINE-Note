package com.buddyapps.minenotes;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.pdf.PdfRenderer;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** PDF blokları için tam ekran sayfa görüntüleyici ve kalıcı açıklama editörü. */
final class PdfViewer {
    interface Callback {
        void onChanged();
        void onExport(Models.Block block);
        void onDismiss();
    }

    private static final int MAX_PAGE_DIMENSION = 1600;
    private static final String MODE_NONE = "none";
    private static final String MODE_TEXT = "text";
    private static final String MODE_HIGHLIGHT = "highlight";
    private static final String MODE_UNDERLINE = "underline";
    private static final String MODE_DRAW = "draw";

    private final Context context;
    private final Store store;
    private final Models.Block block;
    private final boolean editable;
    private final Callback callback;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private AlertDialog dialog;
    private AlertDialog textDialog;
    private PageView pageView;
    private TextView pageLabel;
    private TextView zoomLabel;
    private TextView statusLabel;
    private Button previousButton;
    private Button nextButton;
    private volatile PdfRenderer renderer;
    private volatile ParcelFileDescriptor descriptor;
    private volatile boolean closed;
    private int renderRequest;
    private int pageIndex;
    private int pageCount;
    private float zoom = 1f;
    private String mode = MODE_NONE;

    PdfViewer(Context context, Store store, Models.Block block, boolean editable, Callback callback) {
        this.context = context;
        this.store = store;
        this.block = block;
        this.editable = editable;
        this.callback = callback;
    }

    void show() {
        Ui.Palette palette = Ui.palette(context, Ui.isDark(context));
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(8), dp(8), dp(8), dp(8));
        root.setBackgroundColor(palette.surface);

        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(button(context.getString(R.string.pdf_close), new Runnable() { public void run() { if (dialog != null) dialog.dismiss(); } }));
        String attachmentName = BlockRegistry.attachmentName(block);
        TextView title = text(attachmentName.isEmpty() ? "PDF" : attachmentName, 14, palette.onSurface);
        title.setMaxLines(1);
        title.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        title.setGravity(Gravity.CENTER);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(button(context.getString(R.string.pdf_export), new Runnable() { public void run() { export(); } }));
        root.addView(top);

        LinearLayout navigation = new LinearLayout(context);
        navigation.setOrientation(LinearLayout.HORIZONTAL);
        navigation.setGravity(Gravity.CENTER_VERTICAL);
        previousButton = button("‹", new Runnable() { public void run() { previous(); } });
        nextButton = button("›", new Runnable() { public void run() { next(); } });
        Button zoomOut = button("−", new Runnable() { public void run() { changeZoom(-0.25f); } });
        Button zoomIn = button("+", new Runnable() { public void run() { changeZoom(0.25f); } });
        pageLabel = text(context.getString(R.string.pdf_loading), 13, palette.onSurfaceVariant);
        pageLabel.setGravity(Gravity.CENTER);
        zoomLabel = text("100%", 12, palette.onSurfaceVariant);
        zoomLabel.setGravity(Gravity.CENTER);
        navigation.addView(previousButton, navLp(1f));
        navigation.addView(pageLabel, navLp(1.2f));
        navigation.addView(nextButton, navLp(1f));
        navigation.addView(zoomOut, navLp(1f));
        navigation.addView(zoomLabel, navLp(1f));
        navigation.addView(zoomIn, navLp(1f));
        root.addView(navigation);

        if (editable) {
            HorizontalScrollView modes = new HorizontalScrollView(context);
            LinearLayout modeRow = new LinearLayout(context);
            modeRow.setOrientation(LinearLayout.HORIZONTAL);
            modeRow.setPadding(0, dp(2), 0, dp(2));
            modeRow.addView(button(context.getString(R.string.pdf_text_note), new Runnable() { public void run() { setMode(MODE_TEXT); } }));
            modeRow.addView(button(context.getString(R.string.pdf_highlight), new Runnable() { public void run() { setMode(MODE_HIGHLIGHT); } }));
            modeRow.addView(button(context.getString(R.string.pdf_underline), new Runnable() { public void run() { setMode(MODE_UNDERLINE); } }));
            modeRow.addView(button(context.getString(R.string.pdf_draw), new Runnable() { public void run() { setMode(MODE_DRAW); } }));
            modeRow.addView(button(context.getString(R.string.pdf_done), new Runnable() { public void run() { setMode(MODE_NONE); } }));
            modes.addView(modeRow);
            root.addView(modes);
        }

        statusLabel = text(editable ? context.getString(R.string.pdf_annotation_hint) : context.getString(R.string.pdf_read_only), 12, palette.onSurfaceVariant);
        statusLabel.setPadding(0, dp(2), 0, dp(4));
        root.addView(statusLabel);

        pageView = new PageView(context);
        pageView.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        pageView.setMinimumHeight(dp(260));
        root.addView(pageView);

        dialog = Ui.dialogBuilder(context).setView(root).setCancelable(true).create();
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface ignored) { release(); }
        });
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        updateNavigation();
        openDocument();
    }

    private void openDocument() {
        executor.execute(new Runnable() {
            public void run() {
                ParcelFileDescriptor localDescriptor = null;
                PdfRenderer localRenderer = null;
                try {
                    File file = store.attachmentFile(BlockRegistry.attachmentName(block));
                    if (!file.exists()) throw new IOException(context.getString(R.string.pdf_file_not_found));
                    localDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                    localRenderer = new PdfRenderer(localDescriptor);
                    if (closed) {
                        closeQuietly(localRenderer, localDescriptor);
                        return;
                    }
                    descriptor = localDescriptor;
                    renderer = localRenderer;
                    final int count = localRenderer.getPageCount();
                    handler.post(new Runnable() {
                        public void run() {
                            if (closed) return;
                            pageCount = count;
                            try { block.data.put("pageCount", count); } catch (JSONException ignored) {}
                            if (count <= 0) {
                                fail(context.getString(R.string.pdf_page_not_found));
                            } else {
                                loadPage(0);
                            }
                        }
                    });
                } catch (final Exception e) {
                    closeQuietly(localRenderer, localDescriptor);
                    handler.post(new Runnable() {
                        public void run() { fail(context.getString(R.string.pdf_open_failed, message(e))); }
                    });
                }
            }
        });
    }

    private void loadPage(final int index) {
        if (closed || renderer == null || index < 0 || index >= pageCount) return;
        final int request = ++renderRequest;
        pageLabel.setText(context.getString(R.string.pdf_loading));
        executor.execute(new Runnable() {
            public void run() {
                PdfRenderer.Page page = null;
                Bitmap bitmap = null;
                try {
                    if (closed || renderer == null) return;
                    page = renderer.openPage(index);
                    int width = page.getWidth();
                    int height = page.getHeight();
                    if (width <= 0 || height <= 0) throw new IOException(context.getString(R.string.pdf_page_size_error));
                    float density = context.getResources().getDisplayMetrics().density;
                    float scale = Math.max(1f, density);
                    float maximumScale = MAX_PAGE_DIMENSION / (float) Math.max(width, height);
                    if (scale > maximumScale) scale = maximumScale;
                    int bitmapWidth = Math.max(1, Math.round(width * scale));
                    int bitmapHeight = Math.max(1, Math.round(height * scale));
                    bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888);
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    final Bitmap result = bitmap;
                    bitmap = null;
                    handler.post(new Runnable() {
                        public void run() {
                            if (closed || request != renderRequest) {
                                if (!result.isRecycled()) result.recycle();
                                return;
                            }
                            pageIndex = index;
                            pageView.setPage(result, index, PdfAnnotations.ensureArray(block));
                            pageView.setZoom(zoom);
                            updateNavigation();
                        }
                    });
                } catch (final Exception e) {
                    if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
                    handler.post(new Runnable() {
                        public void run() {
                            if (!closed) Toast.makeText(context, context.getString(R.string.pdf_page_open_failed, message(e)), Toast.LENGTH_LONG).show();
                        }
                    });
                } finally {
                    if (page != null) {
                        try { page.close(); } catch (Exception ignored) {}
                    }
                }
            }
        });
    }

    private void previous() {
        if (pageIndex > 0) loadPage(pageIndex - 1);
    }

    private void next() {
        if (pageIndex + 1 < pageCount) loadPage(pageIndex + 1);
    }

    private void changeZoom(float delta) {
        zoom = Math.max(0.5f, Math.min(4f, zoom + delta));
        if (pageView != null) pageView.setZoom(zoom);
        updateNavigation();
    }

    private void updateNavigation() {
        if (pageLabel != null) {
            pageLabel.setText(pageCount <= 0 ? context.getString(R.string.pdf_loading) : (pageIndex + 1) + " / " + pageCount);
        }
        if (zoomLabel != null) zoomLabel.setText(Math.round(zoom * 100f) + "%");
        if (previousButton != null) previousButton.setEnabled(pageIndex > 0);
        if (nextButton != null) nextButton.setEnabled(pageIndex + 1 < pageCount);
    }

    private void setMode(String newMode) {
        mode = newMode;
        if (pageView != null) pageView.setMode(mode);
        if (statusLabel != null) {
            if (MODE_TEXT.equals(mode)) statusLabel.setText(context.getString(R.string.pdf_note_mode_hint));
            else if (MODE_HIGHLIGHT.equals(mode)) statusLabel.setText(context.getString(R.string.pdf_highlight_hint));
            else if (MODE_UNDERLINE.equals(mode)) statusLabel.setText(context.getString(R.string.pdf_underline_hint));
            else if (MODE_DRAW.equals(mode)) statusLabel.setText(context.getString(R.string.pdf_draw_hint));
            else statusLabel.setText(context.getString(R.string.pdf_scroll_hint));
        }
    }

    private void requestText(final float x, final float y) {
        if (closed) return;
        final EditText input = new EditText(context);
        input.setHint(context.getString(R.string.pdf_note_hint));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(2);
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
        if (textDialog != null) textDialog.dismiss();
        final AlertDialog noteDialog = Ui.dialogBuilder(context)
                .setTitle("Metin notu")
                .setView(input)
                .setPositiveButton("Ekle", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        String value = input.getText().toString().trim();
                        if (!value.isEmpty()) addAnnotation(PdfAnnotations.text(pageIndex, x, y, value));
                    }
                })
                .setNegativeButton(context.getString(R.string.pdf_cancel), null)
                .create();
        textDialog = noteDialog;
        noteDialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface dialog) {
                if (textDialog == noteDialog) textDialog = null;
            }
        });
        noteDialog.show();
    }

    private void addAnnotation(JSONObject annotation) {
        if (annotation == null || closed) return;
        JSONArray annotations = PdfAnnotations.ensureArray(block);
        annotations.put(annotation);
        try { block.data.put("annotations", annotations); } catch (JSONException ignored) {}
        if (pageView != null) pageView.setAnnotations(annotations);
        if (callback != null) callback.onChanged();
        setMode(MODE_NONE);
    }

    private void export() {
        if (callback != null) callback.onExport(block);
    }

    private void fail(String message) {
        if (closed) return;
        Toast.makeText(context, message, Toast.LENGTH_LONG).show();
        if (dialog != null) dialog.dismiss();
    }

    void dismiss() {
        if (dialog != null) dialog.dismiss();
        else release();
    }

    private void release() {
        if (closed) return;
        closed = true;
        renderRequest++;
        if (textDialog != null) {
            textDialog.dismiss();
            textDialog = null;
        }
        if (callback != null) callback.onDismiss();
        if (pageView != null) pageView.recycle();
        executor.execute(new Runnable() {
            public void run() {
                PdfRenderer currentRenderer = renderer;
                ParcelFileDescriptor currentDescriptor = descriptor;
                renderer = null;
                descriptor = null;
                closeQuietly(currentRenderer, currentDescriptor);
            }
        });
        executor.shutdown();
    }

    private static void closeQuietly(PdfRenderer renderer, ParcelFileDescriptor descriptor) {
        if (renderer != null) {
            try { renderer.close(); } catch (Exception ignored) {}
        }
        if (descriptor != null) {
            try { descriptor.close(); } catch (Exception ignored) {}
        }
    }

    private static String message(Exception e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams navLp(float weight) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
    }

    private Button button(String label, final Runnable action) {
        Ui.Palette palette = Ui.palette(context, Ui.isDark(context));
        Button button = new Button(context);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(12);
        button.setTextColor(palette.onSurface);
        button.setBackgroundColor(palette.surfaceContainerHigh);
        button.setMinHeight(0);
        button.setMinWidth(0);
        button.setMinimumHeight(dp(36));
        button.setPadding(dp(8), dp(4), dp(8), dp(4));
        button.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { action.run(); }
        });
        return button;
    }

    private TextView text(String value, float size, int color) {
        TextView text = new TextView(context);
        text.setText(value == null ? "" : value);
        text.setTextSize(size);
        text.setTextColor(color);
        return text;
    }

    /** Sayfa bitmap'i, zoom/kaydırma ve açıklama dokunuşlarını yöneten özel görünüm. */
    private final class PageView extends View {
        private Bitmap bitmap;
        private int bitmapPage = -1;
        private JSONArray annotations = new JSONArray();
        private final RectF pageRect = new RectF();
        private float viewZoom = 1f;
        private String viewMode = MODE_NONE;
        private float panX;
        private float panY;
        private float downX;
        private float downY;
        private float lastX;
        private float lastY;
        private boolean dragging;
        private JSONObject draft;
        private JSONArray draftPoints;
        private float draftLastX;
        private float draftLastY;

        PageView(Context context) {
            super(context);
            setClickable(true);
            setFocusable(true);
        }

        void setPage(Bitmap newBitmap, int page, JSONArray newAnnotations) {
            if (bitmap != null && bitmap != newBitmap && !bitmap.isRecycled()) bitmap.recycle();
            bitmap = newBitmap;
            bitmapPage = page;
            annotations = newAnnotations == null ? new JSONArray() : newAnnotations;
            panX = 0f;
            panY = 0f;
            draft = null;
            invalidate();
        }

        void setAnnotations(JSONArray newAnnotations) {
            annotations = newAnnotations == null ? new JSONArray() : newAnnotations;
            invalidate();
        }

        void setZoom(float value) {
            viewZoom = Math.max(0.5f, Math.min(4f, value));
            panX = 0f;
            panY = 0f;
            invalidate();
        }

        void setMode(String value) {
            viewMode = value;
            draft = null;
            draftPoints = null;
            invalidate();
        }

        void recycle() {
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
            bitmap = null;
        }

        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            clampPan();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.drawColor(Color.WHITE);
            if (bitmap == null || bitmap.isRecycled() || getWidth() <= 0 || getHeight() <= 0) return;
            float fit = Math.min(getWidth() / (float) bitmap.getWidth(), getHeight() / (float) bitmap.getHeight());
            float scale = fit * viewZoom;
            float width = bitmap.getWidth() * scale;
            float height = bitmap.getHeight() * scale;
            float left = (getWidth() - width) / 2f + panX;
            float top = (getHeight() - height) / 2f + panY;
            pageRect.set(left, top, left + width, top + height);
            canvas.drawBitmap(bitmap, null, pageRect, null);
            PdfAnnotations.draw(canvas, pageRect, annotations, bitmapPage, 1f);
            if (draft != null) {
                JSONArray draftArray = new JSONArray();
                draftArray.put(draft);
                PdfAnnotations.draw(canvas, pageRect, draftArray, bitmapPage, 1f);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (bitmap == null || bitmap.isRecycled()) return false;
            if (event.getPointerCount() > 1) {
                dragging = false;
                draft = null;
                draftPoints = null;
                invalidate();
                return true;
            }
            float x = event.getX();
            float y = event.getY();
            if (MODE_NONE.equals(viewMode)) {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    lastX = x; lastY = y;
                    dragging = true;
                    return true;
                }
                if (event.getActionMasked() == MotionEvent.ACTION_MOVE && dragging) {
                    panX += x - lastX;
                    panY += y - lastY;
                    lastX = x; lastY = y;
                    clampPan();
                    invalidate();
                    return true;
                }
                if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    dragging = false;
                    return true;
                }
                return true;
            }

            if (MODE_TEXT.equals(viewMode)) {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    downX = x; downY = y;
                    dragging = true;
                    return true;
                }
                if (event.getActionMasked() == MotionEvent.ACTION_UP && dragging) {
                    dragging = false;
                    if (Math.abs(x - downX) < dp(10) && Math.abs(y - downY) < dp(10)) {
                        requestText(normalizedX(x), normalizedY(y));
                    }
                    return true;
                }
                return true;
            }

            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                dragging = true;
                float nx = normalizedX(x);
                float ny = normalizedY(y);
                draftLastX = nx; draftLastY = ny;
                if (MODE_DRAW.equals(viewMode)) {
                    draftPoints = new JSONArray();
                    draftPoints.put(PdfAnnotations.point(nx, ny));
                    draft = PdfAnnotations.drawing(bitmapPage, draftPoints);
                } else {
                    draft = PdfAnnotations.rectangle(bitmapPage, viewMode, nx, ny, nx, ny);
                }
                invalidate();
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE && dragging && draft != null) {
                updateDraft(normalizedX(x), normalizedY(y));
                return true;
            }
            if ((event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) && dragging) {
                dragging = false;
                if (event.getActionMasked() == MotionEvent.ACTION_UP && draft != null) {
                    updateDraft(normalizedX(x), normalizedY(y));
                    boolean valid = true;
                    if (!MODE_DRAW.equals(viewMode)) {
                        float x1 = (float) draft.optDouble("x", 0d);
                        float y1 = (float) draft.optDouble("y", 0d);
                        float x2 = (float) draft.optDouble("x2", 0d);
                        float y2 = (float) draft.optDouble("y2", 0d);
                        valid = Math.abs(x2 - x1) > 0.005f || Math.abs(y2 - y1) > 0.005f;
                    }
                    if (valid) addAnnotation(draft);
                    else Toast.makeText(context, context.getString(R.string.pdf_select_drag), Toast.LENGTH_SHORT).show();
                }
                draft = null;
                draftPoints = null;
                invalidate();
                return true;
            }
            return true;
        }

        private void updateDraft(float x, float y) {
            if (draft == null) return;
            try {
                if (MODE_DRAW.equals(viewMode)) {
                    if (Math.abs(x - draftLastX) + Math.abs(y - draftLastY) < 0.004f) return;
                    if (draftPoints == null) draftPoints = new JSONArray();
                    draftPoints.put(PdfAnnotations.point(x, y));
                    draft.put("points", draftPoints);
                    draftLastX = x; draftLastY = y;
                } else {
                    draft.put("x2", x);
                    draft.put("y2", y);
                }
            } catch (JSONException ignored) {}
            invalidate();
        }

        private float normalizedX(float x) {
            if (pageRect.width() <= 0) return 0f;
            return Math.max(0f, Math.min(1f, (x - pageRect.left) / pageRect.width()));
        }

        private float normalizedY(float y) {
            if (pageRect.height() <= 0) return 0f;
            return Math.max(0f, Math.min(1f, (y - pageRect.top) / pageRect.height()));
        }

        private void clampPan() {
            if (bitmap == null || getWidth() <= 0 || getHeight() <= 0) return;
            float fit = Math.min(getWidth() / (float) bitmap.getWidth(), getHeight() / (float) bitmap.getHeight());
            float width = bitmap.getWidth() * fit * viewZoom;
            float height = bitmap.getHeight() * fit * viewZoom;
            float maxX = Math.max(0f, (width - getWidth()) / 2f);
            float maxY = Math.max(0f, (height - getHeight()) / 2f);
            panX = Math.max(-maxX, Math.min(maxX, panX));
            panY = Math.max(-maxY, Math.min(maxY, panY));
        }
    }
}
