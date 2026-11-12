package map;

import java.util.HashMap;
import java.util.Map;

/** Small shared helpers: colours, hashing, value noise and a seeded random generator. */
final class Util {
    private static final Map<String, Integer> COLORS = new HashMap<>();

    private Util() {
    }

    /** "#rrggbb" to an opaque ARGB int (cached). */
    static int c(String hex) {
        Integer v = COLORS.get(hex);
        if (v == null) {
            v = 0xFF000000 | Integer.parseInt(hex.substring(1), 16);
            COLORS.put(hex, v);
        }
        return v;
    }

    /** Colour with alpha 0..1. */
    static int a(int rgb, double alpha) {
        int al = (int) Math.round(Math.max(0, Math.min(1, alpha)) * 255);
        return (al << 24) | (rgb & 0xFFFFFF);
    }

    static int a(String hex, double alpha) {
        return a(c(hex), alpha);
    }

    static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    static int mix(String a, String b, double t) {
        return mix(c(a), c(b), t);
    }

    /** Positional hash used for every "random but fixed" art detail. Always 0..2^32-1. */
    static long hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return (h ^ (h >>> 16)) & 0xFFFFFFFFL;
    }

    /** Smooth value noise in -1..1. */
    static double vn(int x, int y, double sc, int sd) {
        double fx = x / sc, fy = y / sc;
        int ix = (int) Math.floor(fx), iy = (int) Math.floor(fy);
        double u = fx - ix, v = fy - iy;
        return (hn(ix, iy, sd) * (1 - u) + hn(ix + 1, iy, sd) * u) * (1 - v)
                + (hn(ix, iy + 1, sd) * (1 - u) + hn(ix + 1, iy + 1, sd) * u) * v;
    }

    private static double hn(int a, int b, int sd) {
        return (hash(a + sd, b + sd * 7) & 1023) / 511.5 - 1;
    }

    static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /**
     * Critically damped spring towards target (no overshoot, no jerk): returns {new value, new velocity}.
     * smoothTime is roughly the time to get there.
     */
    static double[] smoothDamp(double cur, double target, double vel, double smoothTime, double dt) {
        double om = 2 / Math.max(1e-4, smoothTime), x = om * dt, e = 1 / (1 + x + .48 * x * x + .235 * x * x * x);
        double ch = cur - target, tmp = (vel + om * ch) * dt;
        vel = (vel - om * tmp) * e;
        double out = target + (ch + tmp) * e;
        if ((target - cur > 0) == (out > target)) {
            out = target;
            vel = 0;
        }
        return new double[]{out, vel};
    }

    /** Seeded generator (mulberry32), so the same seed always builds the same map. */
    static final class Rng {
        private int s;

        Rng(long seed) {
            s = (int) seed;
        }

        double next() {
            s += 0x6D2B79F5;
            int t = (s ^ (s >>> 15)) * (1 | s);
            t = (t + ((t ^ (t >>> 7)) * (61 | t))) ^ t;
            return ((t ^ (t >>> 14)) & 0xFFFFFFFFL) / 4294967296.0;
        }
    }
}
