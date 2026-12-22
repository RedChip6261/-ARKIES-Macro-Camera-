package com.arkies.macro.imaging;

/**
 * Separable blur helpers with edge clamping. Works on planar float data.
 *
 * <p>{@link #gaussianBlur} uses a real Gaussian kernel, so no square or stair-step marks appear in
 * the result. That matters because the detail stage amplifies exactly those marks.
 */
final class Filters {
    private Filters() {}

    static void boxBlur(float[] src, float[] dst, float[] tmp, int w, int h, int r) {
        if (w < 1 || h < 1) return;
        int radius = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        int win = 2 * radius + 1;
        float inv = 1f / win;

        for (int y = 0; y < h; y++) {
            int base = y * w;
            float sum = 0f;
            for (int k = -radius; k <= radius; k++) sum += src[base + clampIndex(k, w)];
            for (int x = 0; x < w; x++) {
                tmp[base + x] = sum * inv;
                sum += src[base + clampIndex(x + radius + 1, w)] - src[base + clampIndex(x - radius, w)];
            }
        }

        for (int x = 0; x < w; x++) {
            float sum = 0f;
            for (int k = -radius; k <= radius; k++) sum += tmp[clampIndex(k, h) * w + x];
            for (int y = 0; y < h; y++) {
                dst[y * w + x] = sum * inv;
                sum += tmp[clampIndex(y + radius + 1, h) * w + x] - tmp[clampIndex(y - radius, h) * w + x];
            }
        }
    }

    /** Normalised Gaussian blur. Sigma is in pixels; radius follows the usual 3 sigma rule. */
    static void gaussianBlur(float[] src, float[] dst, float[] tmp, int w, int h, float sigma) {
        if (w < 1 || h < 1) return;
        float s = Math.max(0.45f, sigma);
        int radius = Math.max(1, Math.min((int) Math.ceil(3f * s), Math.min(w, h) / 2));
        float[] kernel = new float[2 * radius + 1];
        float sum = 0f;
        float twoSigma2 = 2f * s * s;
        for (int k = -radius; k <= radius; k++) {
            float v = (float) Math.exp(-(k * k) / twoSigma2);
            kernel[k + radius] = v;
            sum += v;
        }
        for (int k = 0; k < kernel.length; k++) kernel[k] /= sum;

        for (int y = 0; y < h; y++) {
            int base = y * w;
            for (int x = 0; x < w; x++) {
                float acc = 0f;
                for (int k = -radius; k <= radius; k++) {
                    acc += kernel[k + radius] * src[base + clampIndex(x + k, w)];
                }
                tmp[base + x] = acc;
            }
        }

        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                float acc = 0f;
                for (int k = -radius; k <= radius; k++) {
                    acc += kernel[k + radius] * tmp[clampIndex(y + k, h) * w + x];
                }
                dst[y * w + x] = acc;
            }
        }
    }

    private static int clampIndex(int v, int size) {
        return v < 0 ? 0 : v >= size ? size - 1 : v;
    }
}
