package com.arkies.macro.imaging;

/** Colour maths shared by the imaging pipeline. No Android dependencies on purpose. */
final class Pixel {
    private Pixel() {}

    static final float[] TO_LINEAR = new float[256];

    static {
        for (int i = 0; i < 256; i++) {
            float c = i / 255f;
            TO_LINEAR[i] = c <= 0.04045f ? c / 12.92f : (float) Math.pow((c + 0.055f) / 1.055f, 2.4f);
        }
    }

    static int luma(int p) {
        return (54 * ((p >> 16) & 0xff) + 183 * ((p >> 8) & 0xff) + 19 * (p & 0xff)) >> 8;
    }

    static float linearLuma(int p) {
        return 0.2126f * TO_LINEAR[(p >> 16) & 0xff]
                + 0.7152f * TO_LINEAR[(p >> 8) & 0xff]
                + 0.0722f * TO_LINEAR[p & 0xff];
    }

    static int clamp(int v) {
        return v < 0 ? 0 : v > 255 ? 255 : v;
    }

    static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }

    static float clamp01(float v) {
        return v < 0f ? 0f : v > 1f ? 1f : v;
    }

    static int argb(int a, int r, int g, int b) {
        return (a << 24) | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
    }
}
