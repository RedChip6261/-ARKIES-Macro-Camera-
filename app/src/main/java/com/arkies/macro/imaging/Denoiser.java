package com.arkies.macro.imaging;

/**
 * Edge-aware denoise. Luma runs through a self-guided filter (strong smoothing on flat areas,
 * almost none on edges) and chroma is smoothed separately in YCoCg, which kills colour noise
 * without softening macro detail.
 */
final class Denoiser {
    private Denoiser() {}

    static void apply(int[] pixels, int w, int h, float strength, float noise) {
        int n = w * h;
        if (n < 25 || w < 5 || h < 5) return;

        float[] y = new float[n];
        float[] co = new float[n];
        float[] cg = new float[n];
        float[] tmp = new float[n];
        float[] mean = new float[n];
        float[] variance = new float[n];
        float[] guided = new float[n];
        float[] smooth = new float[n];
        float[] square = new float[n];

        for (int i = 0; i < n; i++) {
            int p = pixels[i];
            float r = (p >> 16) & 0xff;
            float g = (p >> 8) & 0xff;
            float b = p & 0xff;
            y[i] = 0.25f * r + 0.5f * g + 0.25f * b;
            co[i] = 0.5f * r - 0.5f * b;
            cg[i] = -0.25f * r + 0.5f * g - 0.25f * b;
        }

        float sigma = Math.max(0.9f, noise * 255f * 1.3f);
        float eps = sigma * sigma;

        Filters.boxBlur(y, mean, tmp, w, h, 2);
        for (int i = 0; i < n; i++) square[i] = y[i] * y[i];
        Filters.boxBlur(square, variance, tmp, w, h, 2);
        for (int i = 0; i < n; i++) {
            float m = mean[i];
            float v = Math.max(0f, variance[i] - m * m);
            float a = v / (v + eps);
            guided[i] = a * y[i] + (1f - a) * m;
        }
        Filters.boxBlur(guided, smooth, tmp, w, h, 2);
        for (int i = 0; i < n; i++) y[i] += (smooth[i] - y[i]) * strength;

        float chroma = 0.35f + 0.65f * strength;
        Filters.boxBlur(co, smooth, tmp, w, h, 2);
        for (int i = 0; i < n; i++) co[i] += (smooth[i] - co[i]) * chroma;
        Filters.boxBlur(cg, smooth, tmp, w, h, 2);
        for (int i = 0; i < n; i++) cg[i] += (smooth[i] - cg[i]) * chroma;

        for (int i = 0; i < n; i++) {
            float l = y[i];
            int r = Pixel.clamp(Math.round(l + co[i] - cg[i]));
            int g = Pixel.clamp(Math.round(l + cg[i]));
            int b = Pixel.clamp(Math.round(l - co[i] - cg[i]));
            pixels[i] = (pixels[i] & 0xff000000) | (r << 16) | (g << 8) | b;
        }
    }
}
