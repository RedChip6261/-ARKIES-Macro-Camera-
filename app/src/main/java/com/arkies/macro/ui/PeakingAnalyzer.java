package com.arkies.macro.ui;

import android.graphics.Bitmap;
import android.media.Image;

import java.nio.ByteBuffer;

/**
 * Focus peaking, a live focus score, a luma histogram and the auto frame subject box.
 *
 * <p>The score is the mean absolute Laplacian of the preview luma. It rises as the subject comes
 * into focus, so it works with manual macro focus where phase detection has nothing to lock on.
 *
 * <p>The same detail energy gives the auto frame: the blocks with the most texture are the subject,
 * and their outer edge becomes a suggested frame.
 */
public final class PeakingAnalyzer {
    public static final int BINS = 64;
    /** Coarse grid used to find the subject for the auto frame. */
    public static final int BLOCK_COLS = 16;
    public static final int BLOCK_ROWS = 12;

    private final int[] marks;
    private final int[] luma;
    private final int[] histogram = new int[BINS];
    private final int[] blocks = new int[BLOCK_COLS * BLOCK_ROWS];
    private final int width;
    private final int height;

    public PeakingAnalyzer(int width, int height) {
        this.width = width;
        this.height = height;
        this.marks = new int[width * height];
        this.luma = new int[width * height];
    }

    public static final class Result {
        public final Bitmap peaks;
        public final int[] histogram;
        public final float focus;
        /** Suggested subject frame as {left, top, right, bottom} in 0..1, or null. */
        public final float[] subject;

        Result(Bitmap peaks, int[] histogram, float focus, float[] subject) {
            this.peaks = peaks;
            this.histogram = histogram;
            this.focus = focus;
            this.subject = subject;
        }
    }

    public Result analyse(Image image) {
        return analyse(image, true);
    }

    /**
     * @param wantPeaks false when only the histogram and focus score are needed, so no bitmap is
     *                  allocated for the overlay.
     */
    public Result analyse(Image image, boolean wantPeaks) {
        if (image == null) return null;
        int w = Math.min(width, image.getWidth());
        int h = Math.min(height, image.getHeight());
        if (w < 3 || h < 3) return null;

        Image.Plane plane = image.getPlanes()[0];
        ByteBuffer buffer = plane.getBuffer();
        int rowStride = plane.getRowStride();
        int pixelStride = plane.getPixelStride();

        byte[] row = new byte[rowStride];
        java.util.Arrays.fill(histogram, 0);
        for (int y = 0; y < h; y++) {
            int position = y * rowStride;
            if (position >= buffer.limit()) break;
            buffer.position(position);
            int length = Math.min(rowStride, buffer.remaining());
            buffer.get(row, 0, length);
            int base = y * w;
            for (int x = 0; x < w; x++) {
                int offset = x * pixelStride;
                int value = offset < length ? (row[offset] & 0xff) : 0;
                luma[base + x] = value;
                histogram[Math.min(BINS - 1, value * BINS / 256)]++;
            }
        }

        long sum = 0L;
        int count = 0;
        java.util.Arrays.fill(blocks, 0);
        for (int y = 1; y < h - 1; y++) {
            int base = y * w;
            int blockRow = Math.min(BLOCK_ROWS - 1, y * BLOCK_ROWS / h) * BLOCK_COLS;
            for (int x = 1; x < w - 1; x++) {
                int lap = Math.abs(laplacian(luma, base + x, w));
                sum += lap;
                blocks[blockRow + Math.min(BLOCK_COLS - 1, x * BLOCK_COLS / w)] += lap;
                count++;
            }
        }
        float mean = count == 0 ? 0f : (float) sum / count;
        float threshold = Math.max(8f, mean * 2.4f);
        float[] subject = detectSubject();

        if (!wantPeaks) {
            return new Result(null, histogram.clone(), Math.max(0f, Math.min(1f, mean / 26f)), subject);
        }

        java.util.Arrays.fill(marks, 0);
        for (int y = 1; y < h - 1; y++) {
            int base = y * w;
            for (int x = 1; x < w - 1; x++) {
                int lap = Math.abs(laplacian(luma, base + x, w));
                if (lap <= threshold) continue;
                float strength = Math.min(1f, (lap - threshold) / (threshold * 2.4f + 1f));
                int value = 70 + Math.round(strength * 185f);
                int colour = strength > 0.65f ? 0x00ffe9a8 : 0x006fe3b4;
                marks[base + x] = (value << 24) | colour;
            }
        }

        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(marks, 0, w, 0, 0, w, h);
        float focus = Math.max(0f, Math.min(1f, mean / 26f));
        return new Result(bitmap, histogram.clone(), focus, subject);
    }

    /**
     * Finds the textured part of the preview, which is the subject most of the time.
     *
     * @return {left, top, right, bottom} in 0..1, or null when nothing stands out.
     */
    private float[] detectSubject() {
        int peak = 0;
        for (int value : blocks) if (value > peak) peak = value;
        if (peak <= 0) return null;

        int threshold = Math.max(1, Math.round(peak * 0.30f));
        int leftCol = BLOCK_COLS;
        int topRow = BLOCK_ROWS;
        int rightCol = -1;
        int bottomRow = -1;
        for (int row = 0; row < BLOCK_ROWS; row++) {
            for (int col = 0; col < BLOCK_COLS; col++) {
                if (blocks[row * BLOCK_COLS + col] < threshold) continue;
                if (col < leftCol) leftCol = col;
                if (col > rightCol) rightCol = col;
                if (row < topRow) topRow = row;
                if (row > bottomRow) bottomRow = row;
            }
        }
        if (rightCol < leftCol || bottomRow < topRow) return null;

        float left = leftCol / (float) BLOCK_COLS;
        float top = topRow / (float) BLOCK_ROWS;
        float right = (rightCol + 1) / (float) BLOCK_COLS;
        float bottom = (bottomRow + 1) / (float) BLOCK_ROWS;
        // A box over almost the whole frame says nothing useful, so skip it.
        if (right - left > 0.90f && bottom - top > 0.90f) return null;
        return new float[]{left, top, right, bottom};
    }

    private static int laplacian(int[] values, int index, int width) {
        return 4 * values[index] - values[index - 1] - values[index + 1]
                - values[index - width] - values[index + width];
    }
}
