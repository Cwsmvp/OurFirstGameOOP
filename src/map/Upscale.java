package map;

/**
 * Fast 4x bilinear upscaling of a premultiplied ARGB image (the dark layer), two channels at a time in one int.
 * Pixel centres line up exactly as with Java2D's own bilinear scaling, so both paths look the same.
 */
final class Upscale {
    private Upscale() {
    }

    /** weight (0..256) of the right / lower neighbour for the 4 output pixels of each source pixel */
    private static final int[] WB = {96, 32, 32, 96};

    private static int lerp(int p, int q, int a) {
        if (p == q) {
            return p;
        }
        int ia = 256 - a;
        return ((((p & 0xFF00FF) * ia + (q & 0xFF00FF) * a) >>> 8) & 0xFF00FF)
                | ((((p >>> 8) & 0xFF00FF) * ia + ((q >>> 8) & 0xFF00FF) * a) & 0xFF00FF00);
    }

    /** src w x h into dst (4w x 4h); tmp needs h * 4w ints */
    static void x4(int[] src, int w, int h, int[] tmp, int[] dst) {
        int W = w * 4;
        // across: output x = 4i + r samples between source i-1/i (r < 2) or i/i+1 (r >= 2)
        for (int j = 0; j < h; j++) {
            int s = j * w, o = j * W;
            for (int i = 0; i < w; i++) {
                int c = src[s + i], l = src[s + Math.max(0, i - 1)], r = src[s + Math.min(w - 1, i + 1)];
                tmp[o++] = lerp(l, c, 256 - WB[0]);
                tmp[o++] = lerp(l, c, 256 - WB[1]);
                tmp[o++] = lerp(c, r, WB[2]);
                tmp[o++] = lerp(c, r, WB[3]);
            }
        }
        // down
        for (int j = 0; j < h; j++) {
            int up = Math.max(0, j - 1) * W, mid = j * W, dn = Math.min(h - 1, j + 1) * W;
            for (int r = 0; r < 4; r++) {
                int a0 = r < 2 ? up : mid, a1 = r < 2 ? mid : dn, wb = r < 2 ? 256 - WB[r] : WB[r], o = (j * 4 + r) * W;
                if (wb == 256) {
                    System.arraycopy(tmp, a1, dst, o, W);
                    continue;
                }
                for (int x = 0; x < W; x++) {
                    dst[o + x] = lerp(tmp[a0 + x], tmp[a1 + x], wb);
                }
            }
        }
    }
}
