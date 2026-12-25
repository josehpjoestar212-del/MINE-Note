package com.buddyapps.minenotes;

import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.View;
import org.json.*;
import java.util.*;

public class ChartView extends View {
    private String chartType = "bar"; // bar, line, pie
    private String title = "";
    private List<String> labels = new ArrayList<String>();
    private List<Float> values = new ArrayList<Float>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] colors = new int[]{0xFF6750A4,0xFF4CAF50,0xFF2196F3,0xFFFF9800,0xFFE91E63,0xFF009688,0xFF9C27B0,0xFF795548,0xFF607D8B,0xFFF44336};

    public ChartView(Context c) { super(c); init(); }
    public ChartView(Context c, AttributeSet a) { super(c,a); init(); }
    private void init() {
        textPaint.setColor(0xFFF5F5F5);
        textPaint.setTextSize(dp(12));
        linePaint.setColor(0xFF444444);
        setBackgroundColor(0xFF111111);
        linePaint.setStrokeWidth(dp(1));
        linePaint.setStyle(Paint.Style.STROKE);
        setMinimumHeight((int)dp(220));
    }
    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    public void setData(String type, JSONArray labelsArr, JSONArray valuesArr) {
        chartType = type == null ? "bar" : type;
        labels.clear(); values.clear();
        if (labelsArr != null) for (int i=0;i<labelsArr.length();i++) labels.add(labelsArr.optString(i,""));
        if (valuesArr != null) for (int i=0;i<valuesArr.length();i++) values.add((float) valuesArr.optDouble(i,0));
        invalidate();
    }
    public void setTitle(String t) { title = t == null ? "" : t; invalidate(); }
    public String getChartType() { return chartType; }
    public String getTitle() { return title; }
    public List<String> getLabels() { return labels; }
    public List<Float> getValues() { return values; }

    public JSONObject getData() {
        JSONObject o = new JSONObject();
        try {
            o.put("chartType", chartType);
            o.put("title", title);
            JSONArray la = new JSONArray(); for (String s: labels) la.put(s);
            JSONArray va = new JSONArray(); for (Float f: values) va.put((double)f);
            o.put("labels", la); o.put("values", va);
        } catch (Exception ignored) {}
        return o;
    }

    public static ChartView fromBlock(Context ctx, JSONObject data) {
        ChartView cv = new ChartView(ctx);
        if (data == null) data = new JSONObject();
        cv.setTitle(data.optString("title",""));
        cv.setData(data.optString("chartType","bar"), data.optJSONArray("labels"), data.optJSONArray("values"));
        return cv;
    }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int h = (int) dp(260);
        if (MeasureSpec.getMode(hSpec) == MeasureSpec.EXACTLY) h = MeasureSpec.getSize(hSpec);
        else if (MeasureSpec.getMode(hSpec) == MeasureSpec.AT_MOST) h = Math.min(h, MeasureSpec.getSize(hSpec));
        setMeasuredDimension(w, Math.max((int)dp(180), h));
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        c.drawColor(0xFF111111);
        float pad = dp(12);
        float y = pad + dp(14);
        if (title != null && !title.isEmpty()) {
            Paint tp = new Paint(textPaint); tp.setFakeBoldText(true); tp.setTextSize(dp(14));
            c.drawText(title, pad, y, tp);
            y += dp(10);
        }
        if (values.isEmpty()) {
            c.drawText(I18n.t("Grafik verisi yok"), pad, y + dp(20), textPaint);
            return;
        }
        if ("pie".equals(chartType)) drawPie(c, pad, y + dp(8), getWidth()-pad*2, getHeight()-y-dp(16));
        else if ("line".equals(chartType)) drawLine(c, pad, y + dp(10), getWidth()-pad*2, getHeight()-y-dp(28));
        else drawBar(c, pad, y + dp(10), getWidth()-pad*2, getHeight()-y-dp(28));
    }

    private float maxValue() {
        float m = 0; for (float v: values) if (v > m) m = v; return m <= 0 ? 1 : m;
    }

    private void drawBar(Canvas c, float left, float top, float width, float height) {
        float max = maxValue();
        float labelH = dp(18);
        float chartH = height - labelH;
        float baseY = top + chartH;
        c.drawLine(left, baseY, left + width, baseY, linePaint);
        int n = values.size();
        float gap = dp(8);
        float barW = Math.max(dp(12), (width - gap*(n+1)) / Math.max(1,n));
        for (int i=0;i<n;i++) {
            float v = values.get(i);
            float bh = (v/max) * (chartH - dp(10));
            float x = left + gap + i*(barW+gap);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(colors[i % colors.length]);
            c.drawRect(x, baseY - bh, x + barW, baseY, paint);
            drawCentered(c, formatVal(v), x + barW/2, baseY - bh - dp(4), dp(10));
            drawCentered(c, label(i), x + barW/2, baseY + dp(12), dp(10));
        }
    }

    private void drawLine(Canvas c, float left, float top, float width, float height) {
        float max = maxValue();
        float labelH = dp(18);
        float chartH = height - labelH;
        float baseY = top + chartH;
        c.drawLine(left, baseY, left + width, baseY, linePaint);
        c.drawLine(left, top, left, baseY, linePaint);
        int n = values.size();
        if (n == 1) {
            float x = left + width/2; float y = baseY - (values.get(0)/max)*(chartH-dp(10));
            paint.setStyle(Paint.Style.FILL); paint.setColor(colors[0]);
            c.drawCircle(x,y,dp(4),paint);
            drawCentered(c,label(0),x,baseY+dp(12),dp(10));
            return;
        }
        float step = width / (n-1);
        Path path = new Path();
        for (int i=0;i<n;i++) {
            float x = left + i*step;
            float y = baseY - (values.get(i)/max)*(chartH-dp(10));
            if (i==0) path.moveTo(x,y); else path.lineTo(x,y);
        }
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(2)); paint.setColor(colors[0]);
        c.drawPath(path, paint);
        for (int i=0;i<n;i++) {
            float x = left + i*step;
            float y = baseY - (values.get(i)/max)*(chartH-dp(10));
            paint.setStyle(Paint.Style.FILL); paint.setColor(colors[i % colors.length]);
            c.drawCircle(x,y,dp(3.5f),paint);
            drawCentered(c, formatVal(values.get(i)), x, y - dp(6), dp(9));
            drawCentered(c, label(i), x, baseY + dp(12), dp(9));
        }
    }

    private void drawPie(Canvas c, float left, float top, float width, float height) {
        float total = 0; for (float v: values) total += Math.max(0,v);
        if (total <= 0) total = 1;
        float size = Math.min(width, height) - dp(10);
        float cx = left + size/2 + dp(5);
        float cy = top + height/2;
        RectF oval = new RectF(cx-size/2, cy-size/2, cx+size/2, cy+size/2);
        float start = -90;
        float legendX = left + size + dp(18);
        float legendY = top + dp(14);
        for (int i=0;i<values.size();i++) {
            float sweep = (Math.max(0,values.get(i))/total) * 360f;
            paint.setStyle(Paint.Style.FILL); paint.setColor(colors[i % colors.length]);
            c.drawArc(oval, start, sweep, true, paint);
            start += sweep;
            if (legendY < top + height) {
                c.drawRect(legendX, legendY-dp(8), legendX+dp(10), legendY+dp(2), paint);
                Paint lp = new Paint(textPaint); lp.setTextSize(dp(10));
                String txt = label(i) + I18n.t(" (") + formatVal(values.get(i)) + ")";
                c.drawText(txt, legendX + dp(14), legendY, lp);
                legendY += dp(16);
            }
        }
    }

    private void drawCentered(Canvas c, String s, float x, float y, float textSize) {
        Paint p = new Paint(textPaint); p.setTextSize(textSize); p.setTextAlign(Paint.Align.CENTER);
        c.drawText(s == null?"":s, x, y, p);
    }
    private String label(int i) { if (i < 0 || i >= labels.size()) return ""; String s = labels.get(i); return s.length()>8 ? s.substring(0,8)+"…" : s; }
    private String formatVal(float v) { if (Math.abs(v - Math.round(v)) < 0.01) return String.valueOf(Math.round(v)); return String.format(Locale.US,"%.1f", v); }
}
