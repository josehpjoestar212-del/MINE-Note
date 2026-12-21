package com.buddyapps.minenotes;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/** Kayıt için canlı amplitude, oynatma için dokunarak seek destekli hafif waveform. */
public final class AudioWaveView extends View {
    public interface OnSeekListener {
        void onSeek(float fraction);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean recording;
    private float amplitude = 0.25f;
    private float progress;
    private OnSeekListener seekListener;

    public AudioWaveView(Context context) {
        super(context);
    }

    public AudioWaveView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public void setRecording(boolean value) {
        recording = value;
        invalidate();
    }

    public void setAmplitude(float value) {
        amplitude = Math.max(0f, Math.min(1f, value));
        invalidate();
    }

    public void setProgress(int positionMs, int durationMs) {
        progress = durationMs <= 0 ? 0f : Math.max(0f, Math.min(1f, positionMs / (float) durationMs));
        invalidate();
    }

    public void setProgressFraction(float value) {
        progress = Math.max(0f, Math.min(1f, value));
        invalidate();
    }

    public void setOnSeekListener(OnSeekListener listener) {
        seekListener = listener;
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int desiredHeight = dp(44);
        int height = MeasureSpec.getMode(heightSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(heightSpec) : desiredHeight;
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), height);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int bars = 32;
        float availableWidth = Math.max(1, getWidth() - getPaddingLeft() - getPaddingRight());
        float gap = dp(2);
        float barWidth = Math.max(1f, (availableWidth - gap * (bars - 1)) / bars);
        float maxHeight = Math.max(dp(4), getHeight() - getPaddingTop() - getPaddingBottom());
        for (int i = 0; i < bars; i++) {
            float wave = 0.35f + 0.25f * (float) Math.sin(i * 1.7f) + 0.15f * (float) Math.cos(i * 0.63f);
            wave = Math.max(0.12f, wave);
            if (recording) wave *= 0.35f + amplitude * 0.65f;
            float height = Math.max(dp(3), maxHeight * wave);
            float left = getPaddingLeft() + i * (barWidth + gap);
            float top = getPaddingTop() + (maxHeight - height) / 2f;
            boolean active = !recording && progress > 0 && i / (float) (bars - 1) <= progress;
            if (recording) paint.setColor(0xFFD32F2F);
            else if (active) paint.setColor(0xFF6750A4);
            else paint.setColor(0xFF8E8E93);
            canvas.drawRect(left, top, left + barWidth, top + height, paint);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (recording || seekListener == null) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP) {
            float width = Math.max(1, getWidth() - getPaddingLeft() - getPaddingRight());
            float fraction = (event.getX() - getPaddingLeft()) / width;
            seekListener.onSeek(Math.max(0f, Math.min(1f, fraction)));
            return true;
        }
        return super.onTouchEvent(event);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
