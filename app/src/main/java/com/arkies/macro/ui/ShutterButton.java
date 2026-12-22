package com.arkies.macro.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** Shutter with an accent ring, hold progress and a soft press animation. */
public final class ShutterButton extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcBounds = new RectF();
    private int accent = Ui.MACRO;
    private float progress = 0f;
    private boolean busy = false;
    private float press = 1f;

    public ShutterButton(Context context) {
        this(context, null);
    }

    public ShutterButton(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        setFocusable(true);
    }

    public void setAccent(int color) {
        accent = color;
        invalidate();
    }

    public void setProgress(float value) {
        progress = Math.max(0f, Math.min(1f, value));
        invalidate();
    }

    public void setBusy(boolean value) {
        busy = value;
        invalidate();
    }

    public void flash() {
        animate().scaleX(0.9f).scaleY(0.9f).setDuration(70).withEndAction(() ->
                animate().scaleX(1f).scaleY(1f).setDuration(140).start()).start();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int size = Math.round(88 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float radius = Math.min(cx, cy) - dp(2f);
        float unit = getResources().getDisplayMetrics().density;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x1affffff);
        canvas.drawCircle(cx, cy, radius, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(unit * 1.6f);
        paint.setColor(busy ? accent : 0x99ffffff);
        canvas.drawCircle(cx, cy, radius - unit * 1.6f, paint);

        if (busy) {
            paint.setStrokeWidth(unit * 3.6f);
            paint.setColor(accent);
            arcBounds.set(cx - radius + unit * 4f, cy - radius + unit * 4f,
                    cx + radius - unit * 4f, cy + radius - unit * 4f);
            canvas.drawArc(arcBounds, -90f, 360f * Math.max(0.02f, progress), false, paint);
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xffffffff);
        canvas.drawCircle(cx, cy, radius * 0.74f * press, paint);

        if (busy) {
            paint.setColor(accent);
            canvas.drawCircle(cx, cy, radius * 0.74f * press * 0.26f, paint);
        }
    }

    @Override
    public boolean performClick() {
        flash();
        press = 0.94f;
        invalidate();
        postDelayed(() -> {
            press = 1f;
            invalidate();
        }, 110);
        return super.performClick();
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
