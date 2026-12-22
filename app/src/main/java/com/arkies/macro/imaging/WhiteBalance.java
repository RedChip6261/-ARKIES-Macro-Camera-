package com.arkies.macro.imaging;

import android.graphics.Bitmap;

/**
 * Conservative grey-world / white-patch hybrid. It only nudges colour, so a deliberately
 * warm macro subject does not get neutralised. Gains preserve the green channel.
 */
final class WhiteBalance {
    private WhiteBalance() {}

    static float[] estimate(Bitmap image, SceneAnalysis scene) {
        int w = image.getWidth();
        int h = image.getHeight();
        int step = Math.max(2, Math.max(w, h) / 600);
        int[] row = new int[w];

        double rn = 0, gn = 0, bn = 0;
        long n = 0;
        double ra = 0, ga = 0, ba = 0;
        long na = 0;

        int lo = Math.max(16, Math.min(scene.p50, scene.p95 - 8));
        int hi = Math.max(lo + 8, scene.p95);

        for (int y = 0; y < h; y += step) {
            image.getPixels(row, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x += step) {
                int p = row[x];
                int r = (p >> 16) & 0xff;
                int g = (p >> 8) & 0xff;
                int b = p & 0xff;
                ra += r;
                ga += g;
                ba += b;
                na++;
                int l = (54 * r + 183 * g + 19 * b) >> 8;
                int mx = Math.max(r, Math.max(g, b));
                int mn = Math.min(r, Math.min(g, b));
                if (l >= lo && l <= hi && (mx - mn) < 52) {
                    rn += r;
                    gn += g;
                    bn += b;
                    n++;
                }
            }
        }

        if (n < 128L) {
            rn = ra;
            gn = ga;
            bn = ba;
            n = na;
        }
        if (n == 0L || rn < 1 || gn < 1 || bn < 1 || na == 0) {
            return new float[]{1f, 1f, 1f};
        }

        float[] neutral = gains((float) (rn / n), (float) (gn / n), (float) (bn / n));
        float[] average = gains((float) (ra / na), (float) (ga / na), (float) (ba / na));

        float[] out = new float[3];
        for (int i = 0; i < 3; i++) {
            float v = 0.6f * neutral[i] + 0.4f * average[i];
            out[i] = Pixel.clamp(v, 0.76f, 1.32f);
        }

        float lumaGain = 0.2126f * out[0] + 0.7152f * out[1] + 0.0722f * out[2];
        if (lumaGain > 0.01f) {
            for (int i = 0; i < 3; i++) out[i] = Pixel.clamp(out[i] / lumaGain, 0.76f, 1.32f);
        }
        return out;
    }

    private static float[] gains(float r, float g, float b) {
        float gg = Math.max(1f, g);
        return new float[]{gg / Math.max(1f, r), 1f, gg / Math.max(1f, b)};
    }
}
