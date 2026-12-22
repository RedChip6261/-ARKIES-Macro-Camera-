package com.arkies.macro.imaging;

import android.graphics.Bitmap;

/**
 * Whole-frame statistics that drive the pipeline: tone anchors, noise estimate and colour load.
 * Sampling keeps this cheap even on 50 MP captures.
 */
public final class SceneAnalysis {
    public final int p5;
    public final int p50;
    public final int p95;
    /** Perceptual-linear anchors (0..1). */
    public final float linearMid;
    public final float linearHigh;
    /** Estimated luma noise sigma, normalised to 0..1. */
    public final float noise;
    /** Mean chroma load, 0..1. */
    public final float saturation;
    /** Share of near-clipped highlights, 0..1. */
    public final float highlightShare;

    private SceneAnalysis(int p5, int p50, int p95, float linearMid, float linearHigh,
                          float noise, float saturation, float highlightShare) {
        this.p5 = p5;
        this.p50 = p50;
        this.p95 = p95;
        this.linearMid = linearMid;
        this.linearHigh = linearHigh;
        this.noise = noise;
        this.saturation = saturation;
        this.highlightShare = highlightShare;
    }

    public static SceneAnalysis measure(Bitmap image) {
        int w = image.getWidth();
        int h = image.getHeight();
        int step = Math.max(1, Math.max(w, h) / 720);
        int[] hist = new int[256];
        int[] row = new int[w];
        long absDiff = 0L;
        long diffCount = 0L;
        double chromaSum = 0.0;
        long chromaCount = 0L;
        long highlights = 0L;

        for (int y = 0; y < h; y += step) {
            image.getPixels(row, 0, w, 0, y, w, 1);
            int previous = -1;
            for (int x = 0; x < w; x += step) {
                int p = row[x];
                int r = (p >> 16) & 0xff;
                int g = (p >> 8) & 0xff;
                int b = p & 0xff;
                int l = (54 * r + 183 * g + 19 * b) >> 8;
                hist[l]++;
                if (l >= 250) highlights++;
                if (previous >= 0) {
                    absDiff += Math.abs(l - previous);
                    diffCount++;
                }
                previous = l;
                int mx = Math.max(r, Math.max(g, b));
                int mn = Math.min(r, Math.min(g, b));
                chromaSum += (mx - mn) / 255.0;
                chromaCount++;
            }
        }

        int total = 0;
        for (int value : hist) total += value;
        if (total == 0) total = 1;

        int p5 = percentile(hist, total, 0.05f);
        int p50 = percentile(hist, total, 0.50f);
        int p95 = percentile(hist, total, 0.95f);

        float noise = diffCount == 0 ? 0.01f : (float) (absDiff / (double) diffCount) / 255f * 0.55f;
        float saturation = chromaCount == 0 ? 0f : (float) (chromaSum / chromaCount);
        float highlightShare = (float) highlights / total;

        return new SceneAnalysis(p5, p50, p95,
                Pixel.TO_LINEAR[p50], Pixel.TO_LINEAR[p95], noise, saturation, highlightShare);
    }

    private static int percentile(int[] hist, int total, float fraction) {
        int target = Math.max(1, Math.round(total * fraction));
        int sum = 0;
        for (int i = 0; i < hist.length; i++) {
            sum += hist[i];
            if (sum >= target) return i;
        }
        return 255;
    }
}
