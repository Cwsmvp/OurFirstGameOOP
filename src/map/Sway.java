package map;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.List;

/**
 * The plants of one mid-room cover group (bamboo stalks, kelp fronds, grass tufts) move all the time. They are painted
 * live every frame at twice the art resolution (one pixel per map unit) into one image, so the swaying glides instead of
 * jumping a whole art pixel at a time. Each plant bends more towards its top; kelp ripples (a wave runs up each frond).
 * A slow gust rolls across the group, and a shot makes the plants around the hit column whip back and forth.
 */
final class Sway {
    /** one plant: its pixels (art coordinates in the group image), its foot row and height */
    static final class Plant {
        int[] px = new int[48];
        int n, foot, top = Integer.MAX_VALUE, x;
        double ph, amp, freq, wave, curve = 1.6;

        void add(int x, int y, int c) {
            if (n * 3 + 3 > px.length) {
                px = java.util.Arrays.copyOf(px, px.length * 2);
            }
            px[n * 3] = x;
            px[n * 3 + 1] = y;
            px[n * 3 + 2] = c;
            n++;
            top = Math.min(top, y);
        }

        /** a 1-pixel outline around the plant's own pixels (4-neighbours), drawn behind it */
        void outline(int col) {
            java.util.HashSet<Long> in = new java.util.HashSet<>();
            for (int i = 0; i < n; i++) {
                in.add(key(px[i * 3], px[i * 3 + 1]));
            }
            List<int[]> ol = new ArrayList<>();
            java.util.HashSet<Long> done = new java.util.HashSet<>();
            int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int i = 0; i < n; i++) {
                for (int[] o : d) {
                    int X = px[i * 3] + o[0], Y = px[i * 3 + 1] + o[1];
                    long kk = key(X, Y);
                    if (!in.contains(kk) && done.add(kk)) {
                        ol.add(new int[]{X, Y});
                    }
                }
            }
            int[] old = java.util.Arrays.copyOf(px, n * 3);
            int on = n;
            n = 0;
            for (int[] q : ol) {
                add(q[0], q[1], col);
            }
            for (int i = 0; i < on; i++) {
                add(old[i * 3], old[i * 3 + 1], old[i * 3 + 2]);
            }
        }

        private static long key(int x, int y) {
            return ((long) x << 32) ^ (y & 0xFFFFFFFFL);
        }
    }

    /** a little fish swimming through the kelp, or a crab sidling at its foot */
    static final class Critter {
        boolean fish;
        int y, sp, x;
        double u, ph;
        int col;
    }

    final int w, h, W2, H2;
    private final int[] base2, out;
    final BufferedImage img;
    final List<Plant> plants = new ArrayList<>();
    final List<Critter> critters = new ArrayList<>();
    private double[] off = new double[64];

    /** base: the still part of the group image (ground, rocks, outline), w x h art pixels */
    Sway(int w, int h, int[] base) {
        this.w = w;
        this.h = h;
        W2 = w * 2;
        H2 = h * 2;
        base2 = new int[W2 * H2];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = base[y * w + x], o = y * 2 * W2 + x * 2;
                base2[o] = base2[o + 1] = base2[o + W2] = base2[o + W2 + 1] = c;
            }
        }
        img = new BufferedImage(W2, H2, BufferedImage.TYPE_INT_ARGB);
        out = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
        System.arraycopy(base2, 0, out, 0, out.length);
    }

    private void put2(int X, int Y, int c) {
        if (X < 0 || Y < 0 || X + 1 >= W2 || Y + 1 >= H2) {
            if (X >= 0 && Y >= 0 && X < W2 && Y < H2) {
                out[Y * W2 + X] = c;
            }
            return;
        }
        int o = Y * W2 + X;
        out[o] = out[o + 1] = out[o + W2] = out[o + W2 + 1] = c;
    }

    /**
     * Paint this frame.
     *
     * @param shk how hard the group was just shot (0..1), hx the art column of the hit
     */
    void render(double time, double shk, int hx) {
        System.arraycopy(base2, 0, out, 0, out.length);
        for (Plant p : plants) {
            int rows = p.foot - p.top + 1;
            if (rows <= 0) {
                continue;
            }
            if (off.length < rows) {
                off = new double[rows * 2];
            }
            double gust = .62 + .38 * Math.sin(time * .5 - p.x * .025), a = p.amp * gust;
            double kick = 0;
            if (shk > 0) {
                double dx = Math.abs(p.x - hx);
                if (dx < 34) {
                    kick = Math.sin(time * 26 + p.ph) * shk * 3.4 * (1 - dx / 34);
                }
            }
            for (int r = 0; r < rows; r++) {
                int t = rows - 1 - r; // height above the foot
                double k = Math.pow(t / (double) Math.max(1, rows - 1), p.curve);
                double s = Math.sin(time * p.freq + p.ph - t * p.wave) * .78 + Math.sin(time * p.freq * 1.83 + p.ph * 1.7 - t * p.wave * 1.4) * .22;
                off[r] = (a * s + kick) * k;
            }
            for (int i = 0; i < p.n; i++) {
                int y = p.px[i * 3 + 1], r = y - p.top;
                double o = r >= 0 && r < rows ? off[r] : 0;
                put2(p.px[i * 3] * 2 + (int) Math.round(o * 2), y * 2, p.px[i * 3 + 2]);
            }
        }
        for (Critter c : critters) {
            if (c.fish) {
                double u = (c.u + time / 3.2) % 1, fx = c.sp > 0 ? -3 + u * (w - 2 * Clusters.CM + 6) : (w - 2 * Clusters.CM) + 3 - u * (w - 2 * Clusters.CM + 6);
                double X = (fx + Clusters.CM) * 2, Y = (c.y + Clusters.CM) * 2 + Math.sin(u * 12) * 2;
                int x0 = (int) Math.round(X), y0 = (int) Math.round(Y), s = c.sp;
                put2(x0, y0, c.col);
                put2(x0 - s * 2, y0, c.col);
                put2(x0 - s * 4, y0 - 2, c.col);
                put2(x0 - s * 4, y0 + 2, c.col);
                put2(x0 + s * 2, y0, 0xFF101010);
            } else {
                double X = (c.x + Clusters.CM + Math.sin(time * 2 + c.ph) * 1.5) * 2;
                int x0 = (int) Math.round(X), y0 = (c.y + Clusters.CM) * 2, lg = ((int) Math.floor(time * 6 + c.ph)) & 1, col = c.col, dk = 0xFF8A2A18;
                for (int i = -2; i <= 2; i++) {
                    put2(x0 + i * 2, y0, col);
                }
                for (int i = -1; i <= 1; i++) {
                    put2(x0 + i * 2, y0 - 2, col);
                }
                put2(x0 - 2, y0 - 4, 0xFF101010);
                put2(x0 + 2, y0 - 4, 0xFF101010);
                put2(x0 - 6, y0 - 2 - lg * 2, col);
                put2(x0 + 6, y0 - 2 - (1 - lg) * 2, col);
                put2(x0 - 6, y0 + 2, dk);
                put2(x0 + 6, y0 + 2, dk);
                put2(x0 - 4, y0 + 2, dk);
                put2(x0 + 4, y0 + 2, dk);
            }
        }
    }
}
