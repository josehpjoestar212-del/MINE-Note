package com.buddyapps.minenotes;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * PDF sayfası üzerindeki açıklamaların ortak veri biçimi ve çizim kodu.
 * Koordinatlar sayfanın genişliği/yüksekliğine göre 0..1 aralığında saklanır;
 * böylece yakınlaştırma ve farklı ekran boyutları açıklamayı kaydırmaz.
 */
final class PdfAnnotations {
    static final String TEXT = "text";
    static final String HIGHLIGHT = "highlight";
    static final String UNDERLINE = "underline";
    static final String DRAW = "draw";

    private PdfAnnotations() {}

    static JSONArray ensureArray(Models.Block block) {
        if (block == null) return new JSONArray();
        if (block.data == null) block.data = new JSONObject();
        JSONArray array = block.data.optJSONArray("annotations");
        if (array == null) {
            array = new JSONArray();
            try { block.data.put("annotations", array); } catch (JSONException ignored) {}
        }
        return array;
    }

    static JSONObject text(int page, float x, float y, String text) {
        JSONObject object = base(page, TEXT);
        try {
            object.put("x", clamp(x));
            object.put("y", clamp(y));
            object.put("text", text == null ? "" : text);
        } catch (JSONException ignored) {}
        return object;
    }

    static JSONObject rectangle(int page, String type, float x1, float y1, float x2, float y2) {
        JSONObject object = base(page, type);
        try {
            object.put("x", clamp(x1));
            object.put("y", clamp(y1));
            object.put("x2", clamp(x2));
            object.put("y2", clamp(y2));
        } catch (JSONException ignored) {}
        return object;
    }

    static JSONObject drawing(int page, JSONArray points) {
        JSONObject object = base(page, DRAW);
        try { object.put("points", points == null ? new JSONArray() : points); }
        catch (JSONException ignored) {}
        return object;
    }

    static JSONObject point(float x, float y) {
        JSONObject point = new JSONObject();
        try {
            point.put("x", clamp(x));
            point.put("y", clamp(y));
        } catch (JSONException ignored) {}
        return point;
    }

    private static JSONObject base(int page, String type) {
        JSONObject object = new JSONObject();
        try {
            object.put("page", page);
            object.put("type", type);
        } catch (JSONException ignored) {}
        return object;
    }

    /** Açıklamaları PDF sayfası veya görüntülenen bitmap dikdörtgenine çizer. */
    static void draw(Canvas canvas, RectF bounds, JSONArray annotations, int page, float density) {
        if (canvas == null || bounds == null || annotations == null
                || bounds.width() <= 0 || bounds.height() <= 0) return;
        float unit = Math.max(0.8f, bounds.width() / 500f) * Math.max(0.75f, density);
        canvas.save();
        canvas.clipRect(bounds);
        for (int i = 0; i < annotations.length(); i++) {
            JSONObject object = annotations.optJSONObject(i);
            if (object == null || object.optInt("page", -1) != page) continue;
            String type = object.optString("type", "");
            try {
                if (HIGHLIGHT.equals(type)) drawHighlight(canvas, bounds, object, unit);
                else if (UNDERLINE.equals(type)) drawUnderline(canvas, bounds, object, unit);
                else if (DRAW.equals(type)) drawPath(canvas, bounds, object, unit);
                else if (TEXT.equals(type)) drawTextNote(canvas, bounds, object, unit);
            } catch (RuntimeException ignored) {
                // Bozuk bir açıklama tüm PDF sayfasının açılmasını engellemesin.
            }
        }
        canvas.restore();
    }

    private static void drawHighlight(Canvas canvas, RectF bounds, JSONObject object, float unit) {
        RectF rect = normalizedRect(bounds, object);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x55FFD54F);
        canvas.drawRect(rect, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, unit));
        paint.setColor(0x66C49A00);
        canvas.drawRect(rect, paint);
    }

    private static void drawUnderline(Canvas canvas, RectF bounds, JSONObject object, float unit) {
        float x1 = bounds.left + norm(object, "x") * bounds.width();
        float y1 = bounds.top + norm(object, "y") * bounds.height();
        float x2 = bounds.left + norm(object, "x2") * bounds.width();
        float y2 = bounds.top + norm(object, "y2") * bounds.height();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.max(2f, 3f * unit));
        paint.setColor(0xFFD32F2F);
        canvas.drawLine(x1, y1, x2, y2, paint);
    }

    private static void drawPath(Canvas canvas, RectF bounds, JSONObject object, float unit) {
        JSONArray points = object.optJSONArray("points");
        if (points == null || points.length() == 0) return;
        Path path = new Path();
        boolean started = false;
        float firstX = 0, firstY = 0;
        for (int i = 0; i < points.length(); i++) {
            JSONObject point = points.optJSONObject(i);
            if (point == null) continue;
            float x = bounds.left + norm(point, "x") * bounds.width();
            float y = bounds.top + norm(point, "y") * bounds.height();
            if (!started) {
                path.moveTo(x, y);
                firstX = x; firstY = y;
                started = true;
            } else {
                path.lineTo(x, y);
            }
        }
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(Math.max(2f, 3f * unit));
        paint.setColor(0xFF6750A4);
        if (started) {
            canvas.drawPath(path, paint);
            if (points.length() == 1) canvas.drawCircle(firstX, firstY, paint.getStrokeWidth() / 2f, paint);
        }
    }

    private static void drawTextNote(Canvas canvas, RectF bounds, JSONObject object, float unit) {
        String text = object.optString("text", "");
        if (text.trim().isEmpty()) return;
        float x = bounds.left + norm(object, "x") * bounds.width();
        float y = bounds.top + norm(object, "y") * bounds.height();
        Paint notePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        notePaint.setColor(0xFF6750A4);
        canvas.drawCircle(x, y, Math.max(3f, 4f * unit), notePaint);

        float textSize = Math.max(11f, 14f * unit);
        TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setTextSize(textSize);
        textPaint.setColor(0xFF1C1B1F);
        float maxTextWidth = Math.max(1f, Math.min(260f * unit, bounds.width() * 0.55f));
        StaticLayout layout = new StaticLayout(text, textPaint, (int) Math.ceil(maxTextWidth),
                Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
        float lineMax = 1f;
        for (int i = 0; i < layout.getLineCount(); i++) lineMax = Math.max(lineMax, layout.getLineMax(i));
        float boxWidth = Math.min(maxTextWidth, lineMax) + 12f * unit;
        float boxHeight = layout.getHeight() + 8f * unit;
        float left = x + 9f * unit;
        if (left + boxWidth > bounds.right) left = x - boxWidth - 9f * unit;
        left = Math.max(bounds.left + 2f, Math.min(left, bounds.right - boxWidth - 2f));
        float top = y - boxHeight / 2f;
        top = Math.max(bounds.top + 2f, Math.min(top, bounds.bottom - boxHeight - 2f));
        RectF box = new RectF(left, top, left + boxWidth, top + boxHeight);
        Paint background = new Paint(Paint.ANTI_ALIAS_FLAG);
        background.setColor(0xE6FFFFFF);
        canvas.drawRoundRect(box, 5f * unit, 5f * unit, background);
        canvas.save();
        canvas.translate(left + 6f * unit, top + 4f * unit);
        layout.draw(canvas);
        canvas.restore();
    }

    private static RectF normalizedRect(RectF bounds, JSONObject object) {
        float x1 = bounds.left + norm(object, "x") * bounds.width();
        float y1 = bounds.top + norm(object, "y") * bounds.height();
        float x2 = bounds.left + norm(object, "x2") * bounds.width();
        float y2 = bounds.top + norm(object, "y2") * bounds.height();
        return new RectF(Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2), Math.max(y1, y2));
    }

    private static float norm(JSONObject object, String key) {
        return clamp((float) object.optDouble(key, 0d));
    }

    private static float clamp(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) return 0f;
        return Math.max(0f, Math.min(1f, value));
    }
}
