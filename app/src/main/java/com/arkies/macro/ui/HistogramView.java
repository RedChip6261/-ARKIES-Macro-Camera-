package com.arkies.macro.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import java.util.Locale;

/**
 * Live luma histogram with a focus score bar. Both come from the same YUV analysis that drives
 * focus peaking, so the HUD costs no extra frames.
 */
public final class HistogramView extends View {
    private static final int BINS = 64;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Path path = new Path();
    private final float[] levels = new float[BINS];
    private final float density;
    private float focus;

    public HistogramView(Context context) {
        this(context, null);
    }

    public HistogramView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        textPaint.setTextSize(8.5f * density);
        textPaint.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        textPaint.setLetterSpacing(0.1f);
    }

    public void setData(int[] bins, float focusScore) {
        if (bins != null) {
            float max = 1f;
            for (int i = 0; i < Math.min(BINS, bins.length); i++) max = Math.max(max, bins[i]);
            for (int i = 0; i < BINS; i++) {
                int value = i < bins.length ? bins[i] : 0;
                levels[i] = (float) Math.pow(value / max, 0.62);
            }
        }
        focus = Math.max(0f, Math.min(1f, focusScore));
        invalidate();
    }

    public void clear() {
        focus = 0f;
        java.util.Arrays.fill(levels, 0f);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w < 4 || h < 4) return;

        box.set(0, 0, w, h);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x9907080b);
        canvas.drawRoundRect(box, 12 * density, 12 * density, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, density * 0.8f));
        paint.setColor(0x1fffffff);
        canvas.drawRoundRect(box, 12 * density, 12 * density, paint);

        float left = 9 * density;
        float right = w - 9 * density;
        float top = 17 * density;
        float bottom = h - 15 * density;

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, density * 0.7f));
        paint.setColor(0x18ffffff);
        for (int i = 1; i < 4; i++) {
            float x = left + (right - left) * i / 4f;
            canvas.drawLine(x, top, x, bottom, paint);
        }

        path.reset();
        path.moveTo(left, bottom);
        float step = (right - left) / (BINS - 1);
        for (int i = 0; i < BINS; i++) {
            float x = left + step * i;
            float y = bottom - (bottom - top) * Math.min(1f, levels[i]);
            path.lineTo(x, y);
        }
        path.lineTo(right, bottom);
        path.close();

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, top, 0, bottom, 0xcc6fe3b4, 0x226fe3b4,
                Shader.TileMode.CLAMP));
        canvas.drawPath(path, paint);
        paint.setShader(null);

        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(0x99ffffff);
        canvas.drawText("LUMA", left, 12 * density, textPaint);

        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setColor(focus > 0.55f ? Ui.ACCENT : focus > 0.28f ? Ui.MACRO : Ui.DIM);
        canvas.drawText(String.format(Locale.US, "FOCUS %d", Math.round(focus * 100)),
                right, 12 * density, textPaint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x1fffffff);
        canvas.drawRoundRect(new RectF(left, h - 10 * density, right, h - 6 * density),
                2 * density, 2 * density, paint);
        paint.setColor(focus > 0.28f ? Ui.ACCENT : Ui.MACRO);
        canvas.drawRoundRect(new RectF(left, h - 10 * density,
                left + (right - left) * focus, h - 6 * density), 2 * density, 2 * density, paint);
    }
}
