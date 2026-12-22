package com.arkies.macro.imaging;

/**
 * Three-band detail recovery with halo control.
 *
 * <p>Fine, mid and coarse detail get separate gains. Each gain is gated by local variance, so a
 * flat noisy area is not sharpened into grain, and limited by the local structure amplitude, so a
 * hard edge does not grow a bright halo.
 */
final class DetailEnhancer {
    private DetailEnhancer() {}

    static void apply(int[] pixels, int w, int h, float strength) {
        int n = w * h;
        if (n < 25 || w < 7 || h < 7) return;

        float[] y = new float[n];
        float[] fine = new float[n];
        float[] mid = new float[n];
        float[] coarse = new float[n];
        float[] variance = new float[n];
        float[] square = new float[n];
        float[] tmp = new float[n];

        for (int i = 0; i < n; i++) {
            int p = pixels[i];
            y[i] = 0.2126f * ((p >> 16) & 0xff) + 0.7152f * ((p >> 8) & 0xff) + 0.0722f * (p & 0xff);
            square[i] = y[i] * y[i];
        }
        Filters.boxBlur(y, fine, tmp, w, h, 1);
        Filters.boxBlur(y, mid, tmp, w, h, 3);
        Filters.boxBlur(y, coarse, tmp, w, h, 7);
        Filters.boxBlur(square, variance, tmp, w, h, 2);
        Filters.boxBlur(y, tmp, new float[n], w, h, 2);

        for (int i = 0; i < n; i++) {
            float l = y[i];
            if (l < 5f || l > 250f) continue;

            float varianceValue = Math.max(0f, variance[i] - tmp[i] * tmp[i]);
            float gate = varianceValue / (varianceValue + 26f);

            float fineDetail = l - fine[i];
            if (Math.abs(fineDetail) < 1.2f) fineDetail = 0f;
            float midDetail = fine[i] - mid[i];
            float coarseDetail = mid[i] - coarse[i];

            float boost = (fineDetail * 1.05f + midDetail * 0.36f + coarseDetail * 0.16f)
                    * strength * (0.35f + 0.65f * gate);
            float limit = Math.abs(midDetail) * 0.55f + 7f;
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
