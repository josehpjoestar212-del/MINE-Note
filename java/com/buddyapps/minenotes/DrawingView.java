package com.buddyapps.minenotes;

import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import java.util.*;
import java.util.regex.*;

public class DrawingView extends View {
    public static class Stroke {
        Path path = new Path();
        Paint paint;
        List<float[]> points = new ArrayList<float[]>(); // x,y pairs as segments (move/quad)
        int color;
        float width;
        boolean eraser;
        Stroke(int color, float width, boolean eraser, int bgColor) {
            this.color = color; this.width = width; this.eraser = eraser;
            paint = new Paint();
            paint.setAntiAlias(true);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(width);
            if (eraser) {
                paint.setColor(bgColor);
            } else {
                paint.setColor(color);
            }
        }
    }

    private final List<Stroke> strokes = new ArrayList<Stroke>();
    private final List<Stroke> redo = new ArrayList<Stroke>();
    private Stroke current;
    private float lastX, lastY;
    private int currentColor = Color.BLACK;
    private float currentWidth = 6f;
    private boolean eraserMode = false;
    private int canvasBg = Color.WHITE;
    private Bitmap cachedBitmap;

    public DrawingView(Context c) { super(c); init(); }
    public DrawingView(Context c, AttributeSet a) { super(c,a); init(); }
    private void init() {
        setBackgroundColor(canvasBg);
        setLayerType(LAYER_TYPE_SOFTWARE, null); // for CLEAR eraser if needed
    }

    public void setCanvasBackground(int color) { canvasBg = color; setBackgroundColor(color); invalidate(); }
    public void setStrokeColor(int color) { currentColor = color; eraserMode = false; }
    public void setStrokeWidthPx(float w) { currentWidth = w; }
    public void setEraser(boolean on) { eraserMode = on; }
    public boolean isEraser() { return eraserMode; }
    public int getStrokeColor() { return currentColor; }
    public float getStrokeWidthPx() { return currentWidth; }

    public void undo() { if (!strokes.isEmpty()) { redo.add(strokes.remove(strokes.size()-1)); invalidate(); } }
    public void redo() { if (!redo.isEmpty()) { strokes.add(redo.remove(redo.size()-1)); invalidate(); } }
    public void clearAll() { strokes.clear(); redo.clear(); invalidate(); }
    public boolean isEmpty() { return strokes.isEmpty(); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(canvasBg);
        for (Stroke s : strokes) canvas.drawPath(s.path, s.paint);
        if (current != null) canvas.drawPath(current.path, current.paint);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                current = new Stroke(currentColor, currentWidth, eraserMode, canvasBg);
                current.path.moveTo(x, y);
                current.points.add(new float[]{0, x, y}); // 0=move
                lastX = x; lastY = y;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (current == null) return false;
                float mx = (lastX + x) / 2f;
                float my = (lastY + y) / 2f;
                current.path.quadTo(lastX, lastY, mx, my);
                current.points.add(new float[]{1, lastX, lastY, mx, my}); // 1=quad
                lastX = x; lastY = y;
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (current != null) {
                    current.path.lineTo(x, y);
                    current.points.add(new float[]{2, x, y}); // 2=line
                    strokes.add(current);
                    redo.clear();
                    current = null;
                    invalidate();
                }
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                return true;
        }
        return super.onTouchEvent(e);
    }

    public Bitmap toBitmap(int w, int h) {
        if (w <= 0) w = Math.max(getWidth(), 800);
        if (h <= 0) h = Math.max(getHeight(), 600);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        draw(c);
        return b;
    }

    public String toSvg(int w, int h) {
        if (w <= 0) w = Math.max(getWidth(), 800);
        if (h <= 0) h = Math.max(getHeight(), 600);
        StringBuilder sb = new StringBuilder();
        sb.append(I18n.t("<svg xmlns='http://www.w3.org/2000/svg' width='")).append(w).append(I18n.t("' height='")).append(h).append(I18n.t("' viewBox='0 0 ")).append(w).append(I18n.t(" ")).append(h).append("'>");
        sb.append(I18n.t("<rect width='100%' height='100%' fill='")).append(colorHex(canvasBg)).append("'/>");
        for (Stroke s : strokes) {
            String color = s.eraser ? colorHex(canvasBg) : colorHex(s.color);
            sb.append(I18n.t("<path d='")).append(pathToD(s)).append(I18n.t("' fill='none' stroke='")).append(color)
              .append(I18n.t("' stroke-width='")).append(s.width).append(I18n.t("' stroke-linecap='round' stroke-linejoin='round'/>"));
        }
        sb.append("</svg>");
        return sb.toString();
    }

    private String pathToD(Stroke s) {
        StringBuilder d = new StringBuilder();
        for (float[] p : s.points) {
            if (p[0] == 0) d.append("M").append(r(p[1])).append(I18n.t(" ")).append(r(p[2])).append(I18n.t(" "));
            else if (p[0] == 1) d.append("Q").append(r(p[1])).append(I18n.t(" ")).append(r(p[2])).append(I18n.t(" ")).append(r(p[3])).append(I18n.t(" ")).append(r(p[4])).append(I18n.t(" "));
            else if (p[0] == 2) d.append("L").append(r(p[1])).append(I18n.t(" ")).append(r(p[2])).append(I18n.t(" "));
        }
        return d.toString().trim();
    }

    public void loadFromSvg(String svg) {
        strokes.clear(); redo.clear();
        if (svg == null || svg.trim().isEmpty()) { invalidate(); return; }
        try {
            // background
            Matcher bg = Pattern.compile("rect[^>]*fill='(#[0-9A-Fa-f]{6})'").matcher(svg);
            if (bg.find()) { canvasBg = Color.parseColor(bg.group(1)); setBackgroundColor(canvasBg); }
            Pattern p = Pattern.compile("<path[^>]*d='([^']*)'[^>]*stroke='(#[0-9A-Fa-f]{6})'[^>]*stroke-width='([0-9.]+)'[^>]*/?>");
            Matcher m = p.matcher(svg);
            while (m.find()) {
                String d = m.group(1);
                int color = Color.parseColor(m.group(2));
                float width = Float.parseFloat(m.group(3));
                boolean eraser = (color == canvasBg);
                Stroke s = new Stroke(color, width, eraser, canvasBg);
                parsePathD(d, s);
                if (!s.points.isEmpty()) strokes.add(s);
            }
        } catch (Exception ignored) {}
        invalidate();
    }

    private void parsePathD(String d, Stroke s) {
        if (d == null) return;
        // tokens: command or number
        Matcher t = Pattern.compile("([MLQ])|(-?[0-9]*\\.?[0-9]+)").matcher(d);
        List<String> tokens = new ArrayList<String>();
        while (t.find()) tokens.add(t.group());
        int i = 0; char cmd = 'M';
        while (i < tokens.size()) {
            String tok = tokens.get(i);
            if (tok.length() == 1 && Character.isLetter(tok.charAt(0))) { cmd = tok.charAt(0); i++; continue; }
            try {
                if (cmd == 'M' && i + 1 < tokens.size()) {
                    float x = Float.parseFloat(tokens.get(i)); float y = Float.parseFloat(tokens.get(i+1));
                    s.path.moveTo(x,y); s.points.add(new float[]{0,x,y}); i+=2; cmd='L';
                } else if (cmd == 'L' && i + 1 < tokens.size()) {
                    float x = Float.parseFloat(tokens.get(i)); float y = Float.parseFloat(tokens.get(i+1));
                    s.path.lineTo(x,y); s.points.add(new float[]{2,x,y}); i+=2;
                } else if (cmd == 'Q' && i + 3 < tokens.size()) {
                    float x1=Float.parseFloat(tokens.get(i)); float y1=Float.parseFloat(tokens.get(i+1));
                    float x2=Float.parseFloat(tokens.get(i+2)); float y2=Float.parseFloat(tokens.get(i+3));
                    s.path.quadTo(x1,y1,x2,y2); s.points.add(new float[]{1,x1,y1,x2,y2}); i+=4;
                } else { i++; }
            } catch (Exception e) { i++; }
        }
    }

    private static String colorHex(int c) { return String.format("#%06X", (0xFFFFFF & c)); }
    private static String r(float v) { if (Math.abs(v - Math.round(v)) < 0.01f) return String.valueOf(Math.round(v)); return String.format(Locale.US, "%.1f", v); }
}
