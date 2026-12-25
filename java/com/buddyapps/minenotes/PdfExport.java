package com.buddyapps.minenotes;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import org.json.JSONArray;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;

/** Framework PDF APIsini kullanarak PDF doğrulama ve açıklamalı dışa aktarma. */
final class PdfExport {
    private static final int MAX_EXPORT_DIMENSION = 2400;
    private static final float EXPORT_SCALE = 2f;
    private static final float MIN_EXPORT_SCALE = 0.2f;

    private PdfExport() {}

    static int getPageCount(File file) throws IOException {
        if (file == null || !file.exists()) throw new IOException("PDF dosyası bulunamadı");
        ParcelFileDescriptor descriptor = null;
        PdfRenderer renderer = null;
        try {
            descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(descriptor);
            return renderer.getPageCount();
        } finally {
            if (renderer != null) {
                try { renderer.close(); } catch (Exception ignored) {}
            }
            if (descriptor != null) {
                try { descriptor.close(); } catch (Exception ignored) {}
            }
        }
    }

    /**
     * Açıklamaları yeni bir PDF'e işler. Framework, mevcut PDF sayfalarını doğrudan
     * kopyalayamadığı için her sayfa bellekte tek bir bitmap olarak render edilir;
     * çıktı metin yerine rasterize edilmiş sayfalar içerir.
     */
    static void exportAnnotated(File source, JSONArray annotations, OutputStream output) throws IOException {
        if (output == null) throw new IOException("Çıktı dosyası açılamadı");
        ParcelFileDescriptor descriptor = null;
        PdfRenderer renderer = null;
        PdfDocument document = new PdfDocument();
        try {
            descriptor = ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(descriptor);
            int count = renderer.getPageCount();
            float documentScale = calculateDocumentScale(renderer, count);
            for (int index = 0; index < count; index++) {
                PdfRenderer.Page sourcePage = renderer.openPage(index);
                Bitmap bitmap = null;
                try {
                    int width = sourcePage.getWidth();
                    int height = sourcePage.getHeight();
                    if (width <= 0 || height <= 0) throw new IOException("PDF sayfa boyutu okunamadı");
                    int outputWidth = Math.max(1, Math.round(width * documentScale));
                    int outputHeight = Math.max(1, Math.round(height * documentScale));
                    PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(outputWidth, outputHeight, index + 1).create();
                    PdfDocument.Page targetPage = document.startPage(info);
                    Canvas canvas = targetPage.getCanvas();
                    float renderScale = documentScale < 1f ? documentScale : EXPORT_SCALE;
                    bitmap = renderScaled(sourcePage, width, height, renderScale, MAX_EXPORT_DIMENSION);
                    RectF pageBounds = new RectF(0, 0, outputWidth, outputHeight);
                    canvas.drawBitmap(bitmap, null, pageBounds, null);
                    PdfAnnotations.draw(canvas, pageBounds, annotations, index, 1f);
                    document.finishPage(targetPage);
                } finally {
                    if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
                    try { sourcePage.close(); } catch (Exception ignored) {}
                }
            }
            document.writeTo(output);
            output.flush();
        } finally {
            try { document.close(); } catch (Exception ignored) {}
            if (renderer != null) {
                try { renderer.close(); } catch (Exception ignored) {}
            }
            if (descriptor != null) {
                try { descriptor.close(); } catch (Exception ignored) {}
            }
        }
    }

    /** PdfDocument tüm sayfaları tuttuğu için büyük belgelerde çıktı sayfasını da küçültür. */
    private static float calculateDocumentScale(PdfRenderer renderer, int count) throws IOException {
        // PdfDocument sayfaları da bellekte tuttuğu için daha muhafazakâr bütçe kullan.
        long budget = Math.max(16L * 1024L * 1024L, Runtime.getRuntime().maxMemory() / 4L);
        double estimatedBytes = 0d;
        for (int index = 0; index < count; index++) {
            PdfRenderer.Page page = renderer.openPage(index);
            try {
                double width = page.getWidth();
                double height = page.getHeight();
                double renderScale = Math.min(EXPORT_SCALE, MAX_EXPORT_DIMENSION / Math.max(width, height));
                estimatedBytes += width * height * 4d * renderScale * renderScale;
            } finally {
                try { page.close(); } catch (Exception ignored) {}
            }
        }
        if (estimatedBytes <= budget) return 1f;
        double scale = Math.sqrt(budget / estimatedBytes);
        if (scale < MIN_EXPORT_SCALE) {
            throw new IOException("PDF çok büyük; açıklamalı dışa aktarma için yeterli bellek yok");
        }
        return (float) scale;
    }

    private static Bitmap renderScaled(PdfRenderer.Page page, int width, int height,
                                       float requestedScale, int maxDimension) throws IOException {
        float scale = Math.max(0.05f, requestedScale);
        float maximumScale = maxDimension / (float) Math.max(width, height);
        if (scale > maximumScale) scale = maximumScale;
        int bitmapWidth = Math.max(1, Math.round(width * scale));
        int bitmapHeight = Math.max(1, Math.round(height * scale));
        Bitmap bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888);
        try {
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
            return bitmap;
        } catch (RuntimeException e) {
            if (!bitmap.isRecycled()) bitmap.recycle();
            throw new IOException("PDF sayfası render edilemedi: " + e.getMessage());
        }
    }
}
