package com.arkies.macro.imaging;

/** Separable box blur with edge clamping. Works on planar float data. */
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

    private static int clampIndex(int v, int size) {
        return v < 0 ? 0 : v >= size ? size - 1 : v;
    }
}
