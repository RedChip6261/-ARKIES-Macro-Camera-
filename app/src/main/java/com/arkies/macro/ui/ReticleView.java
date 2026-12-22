package com.arkies.macro.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * Viewfinder overlay: composition grid styles, corner frame, focus reticle, focus peaking and the
 * auto frame guide that follows the subject.
 */
public final class ReticleView extends View {
    public static final int STATE_IDLE = 0;
    public static final int STATE_FOCUSING = 1;
    public static final int STATE_LOCKED = 2;
    public static final int STATE_FAILED = 3;

    public static final int GRID_OFF = 0;
    public static final int GRID_THIRDS = 1;
    public static final int GRID_GOLDEN = 2;
    public static final int GRID_CROSS = 3;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF source = new RectF();
    private final Rect sourceInt = new Rect();
    private final Rect targetInt = new Rect();
    private final float density;

    private int gridMode = GRID_THIRDS;
    private boolean macro = false;
    private float focusX = 0.5f;
    private float focusY = 0.5f;
    private int state = STATE_IDLE;
    private float pulse = 1f;
    private ValueAnimator animator;
    private Bitmap peaks;
    private float peakRotation = 90f;

    private final RectF autoBox = new RectF(0.18f, 0.18f, 0.82f, 0.82f);
    private final RectF autoTarget = new RectF(autoBox);
    private final RectF autoPixel = new RectF();
    private final Path autoPath = new Path();
    private final Paint autoText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final DashPathEffect autoDash = new DashPathEffect(
            new float[]{6 * density(), 6 * density()}, 0f);
    private boolean autoOn;
    private boolean autoHasBox;
    private boolean autoCrop;
    private float autoAspect = 4f / 3f;

    public ReticleView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        setClickable(false);
        setFocusable(false);
    }

    public void setGridStyle(int style) {
        gridMode = style;
        invalidate();
    }

    public void setGridVisible(boolean visible) {
        gridMode = visible ? GRID_THIRDS : GRID_OFF;
        invalidate();
    }

    public void setMacroMode(boolean value) {
        macro = value;
        invalidate();
    }

    public void setFocusPoint(float x, float y) {
        focusX = Math.max(0.04f, Math.min(0.96f, x));
        focusY = Math.max(0.04f, Math.min(0.96f, y));
        state = STATE_FOCUSING;
        pulse = 1.5f;
        invalidate();
    }

    public void setFocusState(int value) {
        state = value;
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(1.3f, 1f);
        animator.setDuration(260);
        animator.setInterpolator(new DecelerateInterpolator(1.8f));
        animator.addUpdateListener(animation -> {
            pulse = (float) animation.getAnimatedValue();
            invalidate();
        });
        animator.start();
        invalidate();
    }

    private float density() {
        return getResources().getDisplayMetrics().density;
    }

    /** @param crop true when the frame is also used to crop the saved photo. */
    public void setAutoFrame(boolean on, boolean crop) {
        autoOn = on;
        autoCrop = crop;
        if (!on) autoHasBox = false;
        invalidate();
    }

    /**
     * Moves the guide toward the new subject box. Coordinates are 0..1 of the upright preview.
     *
     * @param aspect width / height of the upright preview, used to keep the box shape true.
     */
    public void setAutoFrameBox(float[] box, float aspect) {
        if (box == null || box.length < 4 || !autoOn) return;
        if (aspect > 0.1f) autoAspect = aspect;
        autoTarget.set(box[0], box[1], box[2], box[3]);
        if (!autoHasBox) {
            autoBox.set(autoTarget);
            autoHasBox = true;
        } else {
            autoBox.left += (autoTarget.left - autoBox.left) * 0.35f;
            autoBox.top += (autoTarget.top - autoBox.top) * 0.35f;
            autoBox.right += (autoTarget.right - autoBox.right) * 0.35f;
            autoBox.bottom += (autoTarget.bottom - autoBox.bottom) * 0.35f;
        }
        invalidate();
    }

    public void clearAutoFrameBox() {
        autoHasBox = false;
        invalidate();
    }

    public void setPeaks(Bitmap bitmap, float rotation) {
        if (peaks != null && peaks != bitmap && !peaks.isRecycled()) peaks.recycle();
        peaks = bitmap;
        peakRotation = rotation;
        invalidate();
    }

    public void clearPeaks() {
        if (peaks != null && !peaks.isRecycled()) peaks.recycle();
        peaks = null;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        drawFrame(canvas, w, h);
        drawGrid(canvas, w, h);
        drawPeaks(canvas, w, h);
        drawAutoFrame(canvas, w, h);
        drawReticle(canvas, w, h);
    }

    private void drawAutoFrame(Canvas canvas, int w, int h) {
        if (!autoOn || !autoHasBox) return;

        float imgW = 1000f;
        float imgH = imgW / Math.max(0.25f, autoAspect);
        float scale = Math.max(w / imgW, h / imgH);
        float boxW = imgW * scale;
        float boxH = imgH * scale;
        float originX = (w - boxW) / 2f;
        float originY = (h - boxH) / 2f;
        float left = Math.max(0f, originX + autoBox.left * boxW);
        float top = Math.max(0f, originY + autoBox.top * boxH);
        float right = Math.min(w, originX + autoBox.right * boxW);
        float bottom = Math.min(h, originY + autoBox.bottom * boxH);
        if (right - left < 8 * density || bottom - top < 8 * density) return;
        autoPixel.set(left, top, right, bottom);

        int accent = autoCrop ? Ui.MACRO : Ui.ACCENT;
        float radius = 14 * density;

        autoPath.reset();
        autoPath.setFillType(Path.FillType.EVEN_ODD);
        autoPath.addRect(0f, 0f, w, h, Path.Direction.CW);
        autoPath.addRoundRect(autoPixel, radius, radius, Path.Direction.CW);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x40000000);
        canvas.drawPath(autoPath, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, density * 1.2f));
        paint.setColor((accent & 0x00ffffff) | 0x66000000);
        paint.setPathEffect(autoDash);
        canvas.drawRoundRect(autoPixel, radius, radius, paint);
        paint.setPathEffect(null);

        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Math.max(1.6f, density * 2.2f));
        paint.setColor(accent);
        float arm = Math.min(26 * density, Math.min(right - left, bottom - top) * 0.28f);
        // Eight corner marks, so the suggested frame reads like a crop box.
        canvas.drawLine(left, top, left + arm, top, paint);
        canvas.drawLine(left, top, left, top + arm, paint);
        canvas.drawLine(right, top, right - arm, top, paint);
        canvas.drawLine(right, top, right, top + arm, paint);
        canvas.drawLine(left, bottom, left + arm, bottom, paint);
        canvas.drawLine(left, bottom, left, bottom - arm, paint);
        canvas.drawLine(right, bottom, right - arm, bottom, paint);
        canvas.drawLine(right, bottom, right, bottom - arm, paint);
        paint.setStrokeCap(Paint.Cap.BUTT);

        autoText.setTextSize(8.5f * density);
        autoText.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.BOLD));
        autoText.setLetterSpacing(0.12f);
        String label = autoCrop ? "AUTO FRAME · CROP" : "AUTO FRAME";
        float textWidth = autoText.measureText(label);
        float labelY = top - 7 * density;
        if (labelY < 12 * density) labelY = top + 16 * density;
        float pillLeft = Math.max(2 * density, Math.min(w - textWidth - 14 * density, left));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x8c000000);
        canvas.drawRoundRect(pillLeft, labelY - 11 * density, pillLeft + textWidth + 12 * density,
                labelY + 4 * density, 6 * density, 6 * density, paint);
        autoText.setColor(accent);
        canvas.drawText(label, pillLeft + 6 * density, labelY, autoText);
    }

    private void drawFrame(Canvas canvas, int w, int h) {
        float margin = 16 * density;
        float length = 22 * density;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, density * 1.1f));
        paint.setColor(0x33ffffff);
        float left = margin;
        float top = margin;
        float right = w - margin;
        float bottom = h - margin;
        canvas.drawLine(left, top, left + length, top, paint);
        canvas.drawLine(left, top, left, top + length, paint);
        canvas.drawLine(right, top, right - length, top, paint);
        canvas.drawLine(right, top, right, top + length, paint);
        canvas.drawLine(left, bottom, left + length, bottom, paint);
        canvas.drawLine(left, bottom, left, bottom - length, paint);
        canvas.drawLine(right, bottom, right - length, bottom, paint);
        canvas.drawLine(right, bottom, right, bottom - length, paint);
    }

    private void drawGrid(Canvas canvas, int w, int h) {
        if (gridMode == GRID_OFF) return;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, density * 0.8f));
        paint.setColor(0x24ffffff);
        if (gridMode == GRID_CROSS) {
            float arm = 26 * density;
            canvas.drawLine(w / 2f - arm, h / 2f, w / 2f + arm, h / 2f, paint);
            canvas.drawLine(w / 2f, h / 2f - arm, w / 2f, h / 2f + arm, paint);
            return;
        }
        float[] fractions = gridMode == GRID_GOLDEN
                ? new float[]{0.382f, 0.618f}
                : new float[]{1f / 3f, 2f / 3f};
        for (float fraction : fractions) {
            float x = w * fraction;
            float y = h * fraction;
            canvas.drawLine(x, h * 0.06f, x, h * 0.94f, paint);
            canvas.drawLine(w * 0.04f, y, w * 0.96f, y, paint);
        }
    }

    private void drawPeaks(Canvas canvas, int w, int h) {
        if (peaks == null || peaks.isRecycled() || peaks.getWidth() == 0) return;
        float bw = peaks.getWidth();
        float bh = peaks.getHeight();
        boolean quarter = ((int) peakRotation / 90) % 2 != 0;
        float boxW = quarter ? h : w;
        float boxH = quarter ? w : h;
        float scale = Math.max(boxW / bw, boxH / bh);
        float cropW = Math.min(bw, boxW / scale);
        float cropH = Math.min(bh, boxH / scale);

        paint.setStyle(Paint.Style.FILL);
        paint.setFilterBitmap(false);
        paint.setAlpha(240);
        canvas.save();
        canvas.translate(w / 2f, h / 2f);
        canvas.rotate(peakRotation);
        sourceInt.set(Math.round((bw - cropW) / 2f), Math.round((bh - cropH) / 2f),
                Math.round((bw + cropW) / 2f), Math.round((bh + cropH) / 2f));
        targetInt.set(Math.round(-cropW * scale / 2f), Math.round(-cropH * scale / 2f),
                Math.round(cropW * scale / 2f), Math.round(cropH * scale / 2f));
        canvas.drawBitmap(peaks, sourceInt, targetInt, paint);
        canvas.restore();
        paint.setAlpha(255);
    }

    private void drawReticle(Canvas canvas, int w, int h) {
        float cx = focusX * w;
        float cy = focusY * h;
        float size = 54 * density * Math.max(0.7f, pulse);
        float half = size / 2f;
        float arm = size * 0.32f;

        int color;
        if (state == STATE_LOCKED) {
            color = macro ? Ui.MACRO : Ui.ACCENT;
        } else if (state == STATE_FAILED) {
            color = Ui.WARN;
        } else {
            color = 0xd9ffffff;
        }

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.6f, density * 1.9f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(color);

        float left = cx - half;
        float top = cy - half;
        float right = cx + half;
        float bottom = cy + half;
        canvas.drawLine(left, top, left + arm, top, paint);
        canvas.drawLine(left, top, left, top + arm, paint);
        canvas.drawLine(right, top, right - arm, top, paint);
        canvas.drawLine(right, top, right, top + arm, paint);
        canvas.drawLine(left, bottom, left + arm, bottom, paint);
        canvas.drawLine(left, bottom, left, bottom - arm, paint);
        canvas.drawLine(right, bottom, right - arm, bottom, paint);
        canvas.drawLine(right, bottom, right, bottom - arm, paint);

        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx, cy, density * (state == STATE_LOCKED ? 2.2f : 1.4f), paint);

        if (macro && state == STATE_LOCKED) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, density * 1.2f));
            paint.setColor(0x66ffc46b);
            canvas.drawCircle(cx, cy, half * 1.28f, paint);
        }
    }
}
