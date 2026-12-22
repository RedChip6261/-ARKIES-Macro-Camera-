package com.arkies.macro.imaging;

import android.graphics.Bitmap;

import java.util.List;

/**
 * Focus stacking for macro brackets.
 *
 * <p>Frames are aligned with a translation search on a quarter-scale luma image. Per-frame
 * exposure is matched to the reference before fusion, because bracketed frames often pick
 * different auto-exposure. A noise-robust modified Laplacian builds a sharpness map, which is
 * smoothed at two tile scales and turned into soft weights. Pixels then come from the frame that
 * actually resolves the surface, so fine structure survives instead of being averaged away.
 */
public final class FocusStacker {
    private static final int TILE = 16;

    private FocusStacker() {}

    public static final class Result {
        public final Bitmap image;
        public final int maxShift;
        public final int frames;

        Result(Bitmap image, int maxShift, int frames) {
            this.image = image;
            this.maxShift = maxShift;
            this.frames = frames;
        }
    }

    public static Result stack(List<Bitmap> frames) {
        if (frames == null || frames.size() < 2) {
            throw new IllegalArgumentException("Need at least two frames");
        }
        int n = frames.size();
        int w = frames.get(0).getWidth();
        int h = frames.get(0).getHeight();
        for (Bitmap frame : frames) {
            if (frame.getWidth() != w || frame.getHeight() != h) {
                throw new IllegalArgumentException("Frame size mismatch");
            }
        }

        int sw = Math.max(8, w / 4);
        int sh = Math.max(8, h / 4);
        float[][] small = new float[n][];
        for (int i = 0; i < n; i++) small[i] = graySmall(frames.get(i), sw, sh);

        int[] dx = new int[n];
        int[] dy = new int[n];
        int maxShift = 0;
        float[] gain = new float[n];
        gain[0] = 1f;
        int scaleX = Math.max(1, Math.round(w / (float) sw));
        int scaleY = Math.max(1, Math.round(h / (float) sh));
        for (int i = 1; i < n; i++) {
            int[] shift = shift(small[0], small[i], sw, sh, 8, scaleX, scaleY);
            dx[i] = shift[0];
            dy[i] = shift[1];
            maxShift = Math.max(maxShift, Math.max(Math.abs(dx[i]), Math.abs(dy[i])));
            gain[i] = exposureGain(small[0], small[i], sw, sh);
        }

        int tx = Math.max(1, (w + TILE - 1) / TILE);
        int ty = Math.max(1, (h + TILE - 1) / TILE);
        int tiles = tx * ty;
        float[][] weights = new float[n][tiles];
        float[] fine = new float[tiles];
        float[] coarse = new float[tiles];
        float[] scratch = new float[tiles];
        float[] scratch2 = new float[tiles];
        for (int f = 0; f < n; f++) {
            fine = energy(frames.get(f), tx, ty, 1);
            coarse = energy(frames.get(f), tx, ty, 2);
            for (int t = 0; t < tiles; t++) weights[f][t] = fine[t] * 0.65f + coarse[t] * 0.35f;
            for (int pass = 0; pass < 2; pass++) {
                Filters.boxBlur(weights[f], scratch, scratch2, tx, ty, 1);
                System.arraycopy(scratch, 0, weights[f], 0, tiles);
            }
        }
        normalise(weights, tiles);

        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        int[][] rows = new int[n][w];
        int[] dst = new int[w];
        float[] tileWeights = new float[n];

        for (int y = 0; y < h; y++) {
            for (int f = 0; f < n; f++) {
                int sy = clamp(y - dy[f], h);
                frames.get(f).getPixels(rows[f], 0, w, 0, sy, w, 1);
            }

            float gy = (y + 0.5f) * ty / h - 0.5f;
            int yFloor = (int) Math.floor(gy);
            float fy = gy - yFloor;
            int ya = clamp(yFloor, ty);
            int yb = clamp(yFloor + 1, ty);

            for (int x = 0; x < w; x++) {
                float gx = (x + 0.5f) * tx / w - 0.5f;
                int xFloor = (int) Math.floor(gx);
                float fx = gx - xFloor;
                int xa = clamp(xFloor, tx);
                int xb = clamp(xFloor + 1, tx);

                float total = 0f;
                for (int f = 0; f < n; f++) {
                    float[] grid = weights[f];
                    float top = grid[ya * tx + xa] * (1f - fx) + grid[ya * tx + xb] * fx;
                    float bottom = grid[yb * tx + xa] * (1f - fx) + grid[yb * tx + xb] * fx;
                    float value = top * (1f - fy) + bottom * fy;
                    tileWeights[f] = value;
                    total += value;
                }
                if (total <= 0.0001f) {
                    tileWeights[0] = 1f;
                    total = 1f;
                    for (int f = 1; f < n; f++) tileWeights[f] = 0f;
                }

                float r = 0f, g = 0f, b = 0f;
                for (int f = 0; f < n; f++) {
                    float weight = tileWeights[f];
                    if (weight <= 0.0005f) continue;
                    int sx = clamp(x - dx[f], w);
                    int p = rows[f][sx];
                    float exposure = gain[f];
                    r += ((p >> 16) & 0xff) * weight * exposure;
                    g += ((p >> 8) & 0xff) * weight * exposure;
                    b += (p & 0xff) * weight * exposure;
                }
                dst[x] = 0xff000000
                        | (Pixel.clamp(Math.round(r / total)) << 16)
                        | (Pixel.clamp(Math.round(g / total)) << 8)
                        | Pixel.clamp(Math.round(b / total));
            }
            out.setPixels(dst, 0, w, 0, y, w, 1);
        }
        return new Result(out, maxShift, n);
    }

    /** Matches the mean luma of a moving frame to the reference, within a safe range. */
    private static float exposureGain(float[] reference, float[] moving, int sw, int sh) {
        double sumRef = 0.0;
        double sumMov = 0.0;
        int count = 0;
        for (int y = 4; y < sh - 4; y += 2) {
            int base = y * sw;
            for (int x = 4; x < sw - 4; x += 2) {
                float value = moving[base + x];
                if (value < 6f || value > 248f) continue;
                sumRef += reference[base + x];
                sumMov += value;
                count++;
            }
        }
        if (count < 32 || sumRef <= 0.5 || sumMov <= 0.5) return 1f;
        float ratio = (float) (sumRef / sumMov);
        return Pixel.clamp(ratio, 0.72f, 1.38f);
    }

    private static void normalise(float[][] weights, int tiles) {
        for (int t = 0; t < tiles; t++) {
            float max = 0f;
            for (float[] frame : weights) max = Math.max(max, frame[t]);
            float temperature = Math.max(1e-3f, max * 0.32f);
            float sum = 0f;
            for (float[] frame : weights) {
                float weight = (float) Math.exp((frame[t] - max) / temperature);
                frame[t] = weight;
                sum += weight;
            }
            if (sum <= 0f) sum = 1f;
            for (float[] frame : weights) frame[t] /= sum;
        }
    }

    /**
     * Noise-robust modified Laplacian, summed per tile. {@code step} 2 uses a wider kernel so
     * coarse structure still wins in low-texture areas.
     */
    private static float[] energy(Bitmap frame, int tx, int ty, int step) {
        int w = frame.getWidth();
        int h = frame.getHeight();
        float[] map = new float[tx * ty];
        int[] upper = new int[w];
        int[] middle = new int[w];
        int[] lower = new int[w];
        int coarse = Math.max(1, step);
        for (int y = coarse + 1; y < h - coarse - 1; y += 2) {
            frame.getPixels(upper, 0, w, 0, y - coarse, w, 1);
            frame.getPixels(middle, 0, w, 0, y, w, 1);
            frame.getPixels(lower, 0, w, 0, y + coarse, w, 1);
            int row = Math.min(ty - 1, y * ty / h);
            for (int x = coarse + 1; x < w - coarse - 1; x += 2) {
                int centre = luma(middle[x]);
                float laplacian = Math.abs(4f * centre
                        - (luma(middle[x - coarse]) + luma(middle[x + coarse])
                        + luma(upper[x]) + luma(lower[x])));
                laplacian = Math.max(0f, laplacian - 2.5f);
                int col = Math.min(tx - 1, x * tx / w);
                map[row * tx + col] += laplacian * laplacian;
            }
        }
        return map;
    }

    private static float[] graySmall(Bitmap frame, int sw, int sh) {
        int w = frame.getWidth();
        int h = frame.getHeight();
        int[] row = new int[w];
        float[] out = new float[sw * sh];
        for (int y = 0; y < sh; y++) {
            int sy = Math.min(h - 1, y * h / sh);
            frame.getPixels(row, 0, w, 0, sy, w, 1);
            for (int x = 0; x < sw; x++) {
                int sx = Math.min(w - 1, x * w / sw);
                out[y * sw + x] = luma(row[sx]);
            }
        }
        return out;
    }

    private static int[] shift(float[] reference, float[] moving, int sw, int sh, int radius,
                               int scaleX, int scaleY) {
        int bestX = 0;
        int bestY = 0;
        double best = Double.MAX_VALUE;
        for (int dy = -radius; dy <= radius; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                double sum = 0.0;
                int count = 0;
                for (int y = radius + 2; y < sh - radius - 2; y += 2) {
                    int refRow = y * sw;
                    int movRow = (y + dy) * sw;
                    for (int x = radius + 2; x < sw - radius - 2; x += 2) {
                        sum += Math.abs(reference[refRow + x] - moving[movRow + x + dx]);
                        count++;
                    }
                }
                if (count == 0) continue;
                double sad = sum / count;
                if (sad < best) {
                    best = sad;
                    bestX = dx;
                    bestY = dy;
                }
            }
        }
        return new int[]{bestX * scaleX, bestY * scaleY};
    }

    private static int luma(int p) {
        return (54 * ((p >> 16) & 0xff) + 183 * ((p >> 8) & 0xff) + 19 * (p & 0xff)) >> 8;
    }

    private static int clamp(int v, int size) {
        return v < 0 ? 0 : v >= size ? size - 1 : v;
    }
}
