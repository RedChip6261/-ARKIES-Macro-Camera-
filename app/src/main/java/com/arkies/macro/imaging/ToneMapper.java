package com.arkies.macro.imaging;

/**
 * Linear-light tone mapping with a filmic shoulder and vibrance.
 *
 * <p>The curve is baked into a lookup table so full-resolution captures stay fast. Exposure
 * anchors on the median level and protects the 95th percentile, so highlights roll off instead of
 * clipping. Vibrance lifts muted colour more than already-saturated colour, which keeps petals and
 * insect shells from turning into flat paint.
 */
final class ToneMapper {
    private static final int SIZE = 4096;
    private static final float SCALE = 1024f;

    private final int[] curve = new int[SIZE];
    private final float gainR;
    private final float gainG;
    private final float gainB;
    private final float saturation;
    private final float vibrance;
    private final float shadowLift;

    ToneMapper(SceneAnalysis scene, float[] wb, float toneStrength, float colourStrength) {
        gainR = wb[0];
        gainG = wb[1];
        gainB = wb[2];

        float exposure = 0.16f / Math.max(0.0035f, scene.linearMid);
        exposure = Math.min(exposure, 0.9f / Math.max(0.012f, scene.linearHigh));
        exposure = Pixel.clamp(exposure, 0.4f, 8f);

        float lift = Pixel.clamp01((118f - scene.p50) / 780f);
        float contrast = 0.8f + 0.4f * Pixel.clamp01(toneStrength);
        this.saturation = 0.94f + 0.22f * Pixel.clamp01(colourStrength);
        this.vibrance = 0.42f * Pixel.clamp01(colourStrength);
        this.shadowLift = lift;

        for (int i = 0; i < SIZE; i++) {
            float x = (i / SCALE) * exposure;
            float value = aces(x) * 1.16f;
            value = Pixel.clamp01(value);
            float display = value <= 0.0031308f
                    ? value * 12.92f
                    : (float) (1.055 * Math.pow(value, 1.0 / 2.4) - 0.055);
            display = Pixel.clamp01(display);
            display = Pixel.clamp01(0.5f + (display - 0.5f) * contrast);
            // Shoulder-safe shadow lift: only affects the lower half of the curve.
            float shade = 1f - display;
            display = Pixel.clamp01(display + lift * display * shade * shade * 1.35f);
            curve[i] = Math.round(display * 255f);
        }
    }

    private static float aces(float x) {
        if (x <= 0f) return 0f;
        float num = x * (2.51f * x + 0.03f);
        float den = x * (2.43f * x + 0.59f) + 0.14f;
        return Pixel.clamp01(num / den);
    }

    private static int index(float linear) {
        int i = Math.round(linear * SCALE);
        return i < 0 ? 0 : i > SIZE - 1 ? SIZE - 1 : i;
    }

    void apply(int[] pixels, int count) {
        for (int i = 0; i < count; i++) {
            int p = pixels[i];
            int r = curve[index(Pixel.TO_LINEAR[(p >> 16) & 0xff] * gainR)];
            int g = curve[index(Pixel.TO_LINEAR[(p >> 8) & 0xff] * gainG)];
            int b = curve[index(Pixel.TO_LINEAR[p & 0xff] * gainB)];

            int y = (54 * r + 183 * g + 19 * b) >> 8;
            int max = Math.max(r, Math.max(g, b));
            int min = Math.min(r, Math.min(g, b));
            float chroma = (max - min) / 255f;
            float boost = saturation + vibrance * (1f - chroma);
            if (boost != 1f) {
                r = Pixel.clamp(y + Math.round((r - y) * boost));
                g = Pixel.clamp(y + Math.round((g - y) * boost));
                b = Pixel.clamp(y + Math.round((b - y) * boost));
            }
            if (shadowLift > 0.02f && y < 70) {
                float shade = 1f - y / 70f;
                r = Pixel.clamp(r + Math.round(6f * shadowLift * shade));
                g = Pixel.clamp(g + Math.round(6f * shadowLift * shade));
                b = Pixel.clamp(b + Math.round(6f * shadowLift * shade));
            }
            pixels[i] = (p & 0xff000000) | (r << 16) | (g << 8) | b;
        }
    }
}
