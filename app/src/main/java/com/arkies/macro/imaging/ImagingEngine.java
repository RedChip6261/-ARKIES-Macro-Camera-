package com.arkies.macro.imaging;

import android.graphics.Bitmap;

/**
 * Full-resolution macro pipeline. Work is done in padded strips so a 50 MP capture never needs a
 * second full-frame buffer.
 *
 * <p>Order: white balance and linear tone map, denoise, local contrast, detail recovery, then a
 * clipping guard. Denoise runs before local contrast so the contrast step cannot amplify noise or
 * JPEG block edges into visible squares. The pad is wide enough for the widest blur in the detail
 * stage, so no strip seams appear.
 */
public final class ImagingEngine {
    private static final int STRIP = 192;
    private static final int PAD = 20;

    private ImagingEngine() {}

    public static final class Settings {
        public final float tone;
        public final float colour;
        public final float denoise;
        public final float detail;
        public final float local;

        public Settings(float tone, float colour, float denoise, float detail, float local) {
            this.tone = tone;
            this.colour = colour;
            this.denoise = denoise;
            this.detail = detail;
            this.local = local;
        }

        public static Settings natural() {
            return new Settings(0.5f, 0.5f, 0.45f, 0.6f, 0.4f);
        }

        public static Settings vivid() {
            return new Settings(0.8f, 0.95f, 0.4f, 0.85f, 0.7f);
        }

        public static Settings macroDetail() {
            return new Settings(0.7f, 0.75f, 0.6f, 1f, 0.65f);
        }

        /** Low-contrast, colour-faithful base for later editing. */
        public static Settings studio() {
            return new Settings(0.3f, 0.35f, 0.35f, 0.45f, 0.25f);
        }

        public static Settings off() {
            return new Settings(0f, 0f, 0f, 0f, 0f);
        }
    }

    public static final class Report {
        public boolean accepted = true;
        public float clipBefore;
        public float clipAfter;
        public String note = "";
    }

    public static Report process(Bitmap image, Settings settings) {
        if (image == null || settings == null) throw new IllegalArgumentException("Image and settings required");
        if (!image.isMutable()) throw new IllegalArgumentException("Mutable bitmap required");

        Report report = new Report();
        int w = image.getWidth();
        int h = image.getHeight();
        if (w < 16 || h < 16) {
            report.accepted = false;
            report.note = "Image too small";
            return report;
        }

        SceneAnalysis scene = SceneAnalysis.measure(image);
        report.clipBefore = clipped(image);
        report.clipAfter = report.clipBefore;

        if (settings.tone <= 0.01f && settings.denoise <= 0.01f
                && settings.detail <= 0.01f && settings.local <= 0.01f) {
            report.note = "Enhancement off";
            return report;
        }

        float[] wb = WhiteBalance.estimate(image, scene);
        ToneMapper tone = new ToneMapper(scene, wb, settings.tone, settings.colour);
        LocalContrast local = settings.local > 0.01f ? LocalContrast.build(image, 8, 2.5f) : null;
        float noise = Math.max(0.004f, scene.noise);
        float denoise = Math.min(0.85f, Pixel.clamp01(settings.denoise * (0.25f + noise * 20f)));
        float detail = settings.detail * (1f - 0.2f * denoise);
        float localBlend = 0.4f * settings.local;

        int[] buffer = null;
        for (int y = 0; y < h; y += STRIP) {
            int rows = Math.min(STRIP, h - y);
            int top = Math.max(0, y - PAD);
            int bottom = Math.min(h, y + rows + PAD);
            int n = bottom - top;
            int need = w * n;
            if (buffer == null || buffer.length < need) buffer = new int[need];

            image.getPixels(buffer, 0, w, 0, top, w, n);
            tone.apply(buffer, w * n);
            if (denoise > 0.05f) Denoiser.apply(buffer, w, n, denoise, noise);
            if (local != null) local.apply(buffer, w, n, top, w, h, localBlend);
            if (detail > 0.05f) DetailEnhancer.apply(buffer, w, n, detail);
            image.setPixels(buffer, (y - top) * w, w, 0, y, w, rows);
        }

        report.clipAfter = clipped(image);
        report.accepted = report.clipAfter <= report.clipBefore + 0.02f;
        if (!report.accepted) report.note = "Clipping guard rejected the result";
        return report;
    }

    private static float clipped(Bitmap image) {
        int w = image.getWidth();
        int h = image.getHeight();
        int step = Math.max(1, Math.max(w, h) / 512);
        int[] row = new int[w];
        long count = 0;
        long total = 0;
        for (int y = 0; y < h; y += step) {
            image.getPixels(row, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x += step) {
                int p = row[x];
                int l = (54 * ((p >> 16) & 0xff) + 183 * ((p >> 8) & 0xff) + 19 * (p & 0xff)) >> 8;
                if (l <= 1 || l >= 254) count++;
                total++;
            }
        }
        return total == 0 ? 0f : (float) count / total;
    }
}
