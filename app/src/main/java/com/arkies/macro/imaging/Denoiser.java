package com.arkies.macro.imaging;

/**
 * Edge-aware denoise on Gaussian means.
 *
 * <p>Luma runs through a self-guided filter: flat areas get strong smoothing, structure keeps
 * almost all of its contrast. Chroma is smoothed separately in YCoCg, which removes colour noise
 * without softening macro texture. The smoothing is capped so fine fibre and shell detail stays.
 */
final class Denoiser {
    private static final float GAIN_CAP = 0.8f;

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

        float sigma = Math.max(0.85f, noise * 255f * 1.2f);
        float eps = sigma * sigma * 0.9f;
        float blend = Math.min(GAIN_CAP, strength);

        Filters.gaussianBlur(y, mean, tmp, w, h, 1.7f);
        for (int i = 0; i < n; i++) square[i] = y[i] * y[i];
        Filters.gaussianBlur(square, variance, tmp, w, h, 1.7f);
        for (int i = 0; i < n; i++) {
            float m = mean[i];
            float v = Math.max(0f, variance[i] - m * m);
            float a = v / (v + eps);
            guided[i] = m + a * (y[i] - m);
        }
        Filters.gaussianBlur(guided, smooth, tmp, w, h, 1.7f);
        for (int i = 0; i < n; i++) y[i] += (smooth[i] - y[i]) * blend;

        // Colour noise lives in a lower band than detail, so chroma can be smoothed harder.
        float chroma = Math.min(0.85f, 0.3f + 0.7f * strength);
        Filters.gaussianBlur(co, smooth, tmp, w, h, 1.9f);
        for (int i = 0; i < n; i++) co[i] += (smooth[i] - co[i]) * chroma;
        Filters.gaussianBlur(cg, smooth, tmp, w, h, 1.9f);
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
