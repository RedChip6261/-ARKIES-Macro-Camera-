package com.arkies.macro.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;

/** Round icon with a caption and an optional value badge. Used for every toggle in the top bar. */
public final class IconToggle extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect bounds = new Rect();
    private final float density;

    private Drawable icon;
    private String label = "";
    private String badge = "";
    private boolean on;
    private int accent = Ui.ACCENT;

    public IconToggle(Context context) {
        this(context, null);
    }

    public IconToggle(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        textPaint.setTextAlign(Paint.Align.CENTER);
        setClickable(true);
        setFocusable(true);
        setBackground(UiBackground.ripple(context));
    }

    public void setIcon(int res) {
        icon = getContext().getDrawable(res);
        if (icon != null) icon = icon.mutate();
        invalidate();
    }

    public void setLabel(String value) {
        label = value;
        setContentDescription(value);
        invalidate();
    }

    public void setBadge(String value) {
        badge = value == null ? "" : value;
        invalidate();
    }

    public void setAccent(int color) {
        accent = color;
        invalidate();
    }

    public void setOn(boolean value) {
        on = value;
        setSelected(value);
        invalidate();
    }

    public boolean isOn() {
        return on;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = Math.round(56 * density);
        int height = Math.round(58 * density);
        setMeasuredDimension(resolveSize(width, widthMeasureSpec), resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float cy = Math.min(getHeight() * 0.34f, 20 * density);
        float radius = 16 * density;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(on ? accent : 0x14ffffff);
        canvas.drawCircle(cx, cy, radius, paint);

        if (!on) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, density * 0.8f));
            paint.setColor(0x26ffffff);
            canvas.drawCircle(cx, cy, radius, paint);
        }

        if (icon != null) {
            int size = Math.round(18 * density);
            bounds.set(Math.round(cx - size / 2f), Math.round(cy - size / 2f),
                    Math.round(cx + size / 2f), Math.round(cy + size / 2f));
            icon.setBounds(bounds);
            icon.setTint(on ? Ui.ON_ACCENT : Ui.TEXT);
            icon.draw(canvas);
        }

        if (!badge.isEmpty()) {
            textPaint.setTextSize(8.5f * density);
            textPaint.setColor(on ? Ui.ON_ACCENT : accent);
            textPaint.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                    android.graphics.Typeface.BOLD));
            canvas.drawText(badge, cx + radius * 0.72f, cy - radius * 0.62f, textPaint);
        }

        textPaint.setTextSize(8.5f * density);
        textPaint.setColor(on ? accent : Ui.DIM);
        textPaint.setLetterSpacing(0.1f);
        textPaint.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        canvas.drawText(label, cx, getHeight() - 3 * density, textPaint);
    }

    /** Small helper so this view can build its own press feedback. */
    private static final class UiBackground {
        static Drawable ripple(Context context) {
            return new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x33ffffff), null, null);
        }
    }
}
