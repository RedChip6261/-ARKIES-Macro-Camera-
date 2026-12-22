package com.arkies.macro.ui;

import android.graphics.Bitmap;
import android.media.Image;

import java.nio.ByteBuffer;

/**
 * Focus peaking plus a live focus score and luma histogram.
 *
 * <p>The score is the mean absolute Laplacian of the preview luma. It rises as the subject comes
 * into focus, so it works with manual macro focus where phase detection has nothing to lock on.
 */
public final class PeakingAnalyzer {
    public static final int BINS = 64;

    private final int[] marks;
    private final int[] luma;
    private final int[] histogram = new int[BINS];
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

        Result(Bitmap peaks, int[] histogram, float focus) {
            this.peaks = peaks;
            this.histogram = histogram;
            this.focus = focus;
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
        for (int y = 1; y < h - 1; y++) {
            int base = y * w;
            for (int x = 1; x < w - 1; x++) {
                sum += Math.abs(laplacian(luma, base + x, w));
                count++;
            }
        }
        float mean = count == 0 ? 0f : (float) sum / count;
        float threshold = Math.max(8f, mean * 2.4f);

        if (!wantPeaks) return new Result(null, histogram.clone(), Math.max(0f, Math.min(1f, mean / 26f)));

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
        return new Result(bitmap, histogram.clone(), focus);
    }

    private static int laplacian(int[] values, int index, int width) {
        return 4 * values[index] - values[index - 1] - values[index + 1]
                - values[index - width] - values[index + width];
    }
}
