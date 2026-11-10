package map;

import java.awt.image.BufferedImage;

/**
 * Paints one small sprite pixel by pixel, then adds a 1 pixel dark outline around it.
 * Every prop and door in the map is drawn with this, in code (no image files).
 */
final class Spr {
    final int w, h;
    final int[] m;

    Spr(int w, int h) {
        this.w = w;
        this.h = h;
        m = new int[w * h];
    }

    void p(double x, double y, int c) {
        int xi = (int) Math.round(x), yi = (int) Math.round(y);
        if (xi >= 0 && yi >= 0 && xi < w && yi < h) {
            m[yi * w + xi] = c;
        }
    }

    void p(double x, double y, String c) {
        p(x, y, Util.c(c));
    }

    void r(double x, double y, int ww, int hh, int c) {
        for (int j = 0; j < hh; j++) {
            for (int i = 0; i < ww; i++) {
                p(x + i, y + j, c);
            }
        }
    }

    void r(double x, double y, int ww, int hh, String c) {
        r(x, y, ww, hh, Util.c(c));
    }

    /** Filled ellipse. */
    void e(double cx, double cy, double rx, double ry, int c) {
        for (int y = (int) Math.floor(cy - ry - 1); y <= cy + ry + 1; y++) {
            for (int x = (int) Math.floor(cx - rx - 1); x <= cx + rx + 1; x++) {
                double dx = (x + .5 - cx) / rx, dy = (y + .5 - cy) / ry;
                if (dx * dx + dy * dy <= 1) {
                    p(x, y, c);
                }
            }
        }
    }

    void e(double cx, double cy, double rx, double ry, String c) {
        e(cx, cy, rx, ry, Util.c(c));
    }

    void ln(double x0, double y0, double x1, double y1, int c) {
        int n = (int) Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        if (n == 0) {
            n = 1;
        }
        for (int i = 0; i <= n; i++) {
            p(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n, c);
        }
    }

    void ln(double x0, double y0, double x1, double y1, String c) {
        ln(x0, y0, x1, y1, Util.c(c));
    }

    int g(int x, int y) {
        return (x >= 0 && y >= 0 && x < w && y < h) ? m[y * w + x] : 0;
    }

    /** The finished image, 1 pixel bigger on every side for the outline. */
    BufferedImage img(String outline) {
        BufferedImage im = new BufferedImage(w + 2, h + 2, BufferedImage.TYPE_INT_ARGB);
        int oc = outline == null ? 0 : Util.c(outline);
        for (int y = -1; y <= h; y++) {
            for (int x = -1; x <= w; x++) {
                int v = g(x, y);
                if (v != 0) {
                    im.setRGB(x + 1, y + 1, v);
                } else if (oc != 0 && (g(x - 1, y) != 0 || g(x + 1, y) != 0 || g(x, y - 1) != 0 || g(x, y + 1) != 0)) {
                    im.setRGB(x + 1, y + 1, oc);
                }
            }
        }
        return im;
    }
}
