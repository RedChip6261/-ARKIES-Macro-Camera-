package com.arkies.macro.imaging;

/**
 * Three-band detail recovery with Gaussian bands and halo control.
 *
 * <p>Fine, mid and coarse detail are measured against Gaussian blurs (sigma 0.9, 2.5 and 6), so no
 * square or stair-step marks are added to the picture. Each band has its own gain, gated by local
 * variance: flat noisy areas are left alone, textured areas keep their full gain. A limit based on
 * the mid band stops hard edges from growing bright halos.
 */
final class DetailEnhancer {
    private DetailEnhancer() {}

    static void apply(int[] pixels, int w, int h, float strength) {
        int n = w * h;
        if (n < 25 || w < 9 || h < 9) return;

        float[] y = new float[n];
        float[] fine = new float[n];
        float[] mid = new float[n];
        float[] coarse = new float[n];
        float[] square = new float[n];
        float[] variance = new float[n];
        float[] tmp = new float[n];

        for (int i = 0; i < n; i++) {
            int p = pixels[i];
            y[i] = 0.2126f * ((p >> 16) & 0xff) + 0.7152f * ((p >> 8) & 0xff) + 0.0722f * (p & 0xff);
            square[i] = y[i] * y[i];
        }

        Filters.gaussianBlur(y, fine, tmp, w, h, 0.9f);
        Filters.gaussianBlur(fine, mid, tmp, w, h, 2.5f);
        Filters.gaussianBlur(mid, coarse, tmp, w, h, 6f);
        Filters.gaussianBlur(square, variance, tmp, w, h, 2f);

        for (int i = 0; i < n; i++) {
            float l = y[i];
            if (l < 4f || l > 251f) continue;

            float varianceValue = Math.max(0f, variance[i] - mid[i] * mid[i]);
            float gate = varianceValue / (varianceValue + 9f);

            float fineDetail = l - fine[i];
            if (Math.abs(fineDetail) < 0.8f) fineDetail = 0f;
            float midDetail = fine[i] - mid[i];
            float coarseDetail = mid[i] - coarse[i];

            float boost = (fineDetail * 1.25f + midDetail * 0.42f + coarseDetail * 0.18f)
                    * strength * (0.45f + 0.55f * gate);
            float limit = Math.abs(midDetail) * 0.5f + 6f;
            boost = Math.max(-limit, Math.min(limit, boost));
            if (Math.abs(boost) < 0.3f) continue;

            float target = Pixel.clamp(l + boost, 2f, 253f);
            float k = target / l;
            int p = pixels[i];
            pixels[i] = (p & 0xff000000)
                    | (Pixel.clamp(Math.round(((p >> 16) & 0xff) * k)) << 16)
                    | (Pixel.clamp(Math.round(((p >> 8) & 0xff) * k)) << 8)
                    | Pixel.clamp(Math.round((p & 0xff) * k));
        }
    }
}
