package com.arkies.macro.imaging;

import android.graphics.Bitmap;

/**
 * Contrast-limited adaptive histogram equalisation on the luma channel only.
 * Colour ratios are kept, so local texture opens up without colour fringing or halos.
 */
final class LocalContrast {
    private static final int LEVELS = 256;

    private final int tilesX;
    private final int tilesY;
    private final float[][] maps;

    private LocalContrast(int tilesX, int tilesY, float[][] maps) {
        this.tilesX = tilesX;
        this.tilesY = tilesY;
        this.maps = maps;
    }

    static LocalContrast build(Bitmap image, int targetTiles, float clipLimit) {
        int w = image.getWidth();
        int h = image.getHeight();
        int tiles = Math.max(4, Math.min(10, targetTiles));
        int tilesX = tiles;
        int tilesY = Math.max(3, Math.min(10, Math.round(tiles * h / (float) Math.max(1, w))));
        int count = tilesX * tilesY;

        int[][] hist = new int[count][LEVELS];
        int[] row = new int[w];
        int step = Math.max(1, Math.max(w, h) / 900);

        for (int y = 0; y < h; y += step) {
            image.getPixels(row, 0, w, 0, y, w, 1);
            int ty = Math.min(tilesY - 1, y * tilesY / h);
            for (int x = 0; x < w; x += step) {
                int tx = Math.min(tilesX - 1, x * tilesX / w);
                hist[ty * tilesX + tx][Pixel.luma(row[x])]++;
            }
        }

        float[][] maps = new float[count][LEVELS];
        for (int t = 0; t < count; t++) {
            int[] tile = hist[t];
            int total = 0;
            for (int v : tile) total += v;
            if (total == 0) {
                for (int i = 0; i < LEVELS; i++) maps[t][i] = i;
                continue;
            }
            int limit = Math.max(1, (int) (clipLimit * total / (float) LEVELS));
            int clipped = 0;
            for (int i = 0; i < LEVELS; i++) {
                if (tile[i] > limit) {
                    clipped += tile[i] - limit;
                    tile[i] = limit;
                }
            }
            int share = clipped / LEVELS;
            int rest = clipped % LEVELS;
            int cumulative = 0;
            for (int i = 0; i < LEVELS; i++) {
                tile[i] += share + (i < rest ? 1 : 0);
                cumulative += tile[i];
                maps[t][i] = cumulative * 255f / total;
            }
        }
        return new LocalContrast(tilesX, tilesY, maps);
    }

    /** Applies the transfer to a strip whose first row sits at {@code y0} in the full frame. */
    void apply(int[] pixels, int w, int rows, int y0, int fullW, int fullH, float blend) {
        if (blend <= 0.001f) return;
        for (int row = 0; row < rows; row++) {
            int y = y0 + row;
            float gy = (y + 0.5f) * tilesY / Math.max(1, fullH) - 0.5f;
            int yFloor = (int) Math.floor(gy);
            float fy = gy - yFloor;
            int ya = clamp(yFloor, tilesY);
            int yb = clamp(yFloor + 1, tilesY);

            int base = row * w;
            for (int x = 0; x < w; x++) {
                int p = pixels[base + x];
                int r = (p >> 16) & 0xff;
                int g = (p >> 8) & 0xff;
                int b = p & 0xff;
                int l = (54 * r + 183 * g + 19 * b) >> 8;

                float gx = (x + 0.5f) * tilesX / Math.max(1, fullW) - 0.5f;
                int xFloor = (int) Math.floor(gx);
                float fx = gx - xFloor;
                int xa = clamp(xFloor, tilesX);
                int xb = clamp(xFloor + 1, tilesX);

                float top = maps[ya * tilesX + xa][l] * (1f - fx) + maps[ya * tilesX + xb][l] * fx;
                float bottom = maps[yb * tilesX + xa][l] * (1f - fx) + maps[yb * tilesX + xb][l] * fx;
                float mapped = top * (1f - fy) + bottom * fy;

                float target = l + (mapped - l) * blend;
                if (l < 2) {
                    int v = Pixel.clamp(Math.round(target));
                    pixels[base + x] = (p & 0xff000000) | (v << 16) | (v << 8) | v;
                    continue;
                }
                float k = target / l;
                pixels[base + x] = (p & 0xff000000)
                        | (Pixel.clamp(Math.round(r * k)) << 16)
                        | (Pixel.clamp(Math.round(g * k)) << 8)
                        | Pixel.clamp(Math.round(b * k));
            }
        }
    }

    private static int clamp(int v, int size) {
        return v < 0 ? 0 : v >= size ? size - 1 : v;
    }
}
