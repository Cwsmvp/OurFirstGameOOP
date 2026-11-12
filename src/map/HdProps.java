package map;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * The detailed props of the web version, painted at twice the art resolution (1 sprite pixel = 1 map unit) so their
 * details read clearly: level 1 open coffin with a ghost rising and a pumpkin pot of sweets, level 2 vine-covered
 * knight statue and a boulder gripped by roots, level 3 glowing anemones and a starfish rock, level 4 a broom in a
 * corner and a crystal ball, level 5 an anvil with a red-hot sword, ruby ore and obsidian shards.
 */
final class HdProps {
    private HdProps() {
    }

    private static final Map<String, BufferedImage> SPR = new HashMap<>();

    /** web sprHD painter: p rounds to the pixel grid, ln steps every half pixel */
    static final class HP {
        final int w, h;
        final String[] m;
        HP(int w, int h) { this.w = w; this.h = h; m = new String[w * h]; }
        void p(double x, double y, String c) {
            long xi = Math.round(x), yi = Math.round(y);
            if (xi >= 0 && yi >= 0 && xi < w && yi < h) m[(int) (yi * w + xi)] = c;
        }
        void r(double x, double y, int ww, int hh, String c) { for (int j = 0; j < hh; j++) for (int i = 0; i < ww; i++) p(x + i, y + j, c); }
        void e(double cx, double cy, double rx, double ry, String c) {
            for (int y = (int) Math.floor(cy - ry - 1); y <= cy + ry + 1; y++) for (int x = (int) Math.floor(cx - rx - 1); x <= cx + rx + 1; x++) {
                double dx = (x + .5 - cx) / rx, dy = (y + .5 - cy) / ry;
                if (dx * dx + dy * dy <= 1) p(x, y, c);
            }
        }
        void ln(double x0, double y0, double x1, double y1, String c) {
            double n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)) * 2;
            if (n == 0) n = 1;
            for (int i = 0; i <= n; i++) p(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n, c);
        }
        String g(double x, double y) {
            long xi = Math.round(x), yi = Math.round(y);
            return (xi >= 0 && yi >= 0 && xi < w && yi < h) ? m[(int) (yi * w + xi)] : null;
        }
        private boolean in(int x, int y) { return x >= 0 && y >= 0 && x < w && y < h && m[y * w + x] != null; }

        /** the finished sprite, with a 2 pixel outline so it weighs the same as the low-res sprites' 1 art pixel outline */
        BufferedImage img(String outline) {
            BufferedImage im = new BufferedImage(w + 4, h + 4, BufferedImage.TYPE_INT_ARGB);
            if (outline != null) {
                int oc = Util.c(outline);
                for (int y = -2; y < h + 2; y++) for (int x = -2; x < w + 2; x++) {
                    if (in(x, y)) continue;
                    boolean n = false;
                    for (int dy = -2; dy <= 2 && !n; dy++) for (int dx = -2; dx <= 2; dx++) if (Math.abs(dx) + Math.abs(dy) <= 2 && in(x + dx, y + dy)) { n = true; break; }
                    if (n) im.setRGB(x + 2, y + 2, oc);
                }
            }
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (m[y * w + x] != null) im.setRGB(x + 2, y + 2, Util.c(m[y * w + x]));
            return Pix.managed(im);
        }
    }

    interface Paint { void at(HP P); }

    private static BufferedImage hd(String key, int w, int h, String outline, Paint f) {
        return SPR.computeIfAbsent(key, k -> { HP P = new HP(w, h); f.at(P); return P.img(outline); });
    }

    static String hex(int c) { return String.format("#%06x", c & 0xFFFFFF); }

    static String mixHex(String a, String b, double t) { return hex(Util.mix(a, b, t)); }

    private static long H2(double a, double b) { return Clusters.H2((int) a, (int) b); }

    static final String[] MSM = {"#1c3410", "#2e5a1a", "#468024", "#66a232", "#92c84a"};

    // ------------------------------------------------------------ shared HD painters

    static void hdRock(HP P, double cx, double cy, double rx, double ry, String[] pal, double sd, double moss, String[] mp) {
        for (int y = (int) Math.floor(cy - ry - 2); y <= cy + ry + 2; y++) for (int x = (int) Math.floor(cx - rx - 2); x <= cx + rx + 2; x++) {
            double dx = x + .5 - cx, dy = y + .5 - cy, a = Math.atan2(dy, dx), rr = 1 + .08 * Math.sin(a * 3 + sd) + .05 * Math.sin(a * 7 + sd * 2) + .025 * Math.sin(a * 13 + sd), d = Math.hypot(dx / rx, dy / ry) / rr;
            if (d > 1) continue;
            double fac = ((H2(Math.floor((x + sd * 7) / 6), Math.floor((y + sd) / 5)) % 5) - 2) * .07, lit = -(dx / rx) * .5 - (dy / ry) * .85 + fac;
            String col = lit > .62 ? pal[4] : lit > .22 ? pal[3] : lit > -.25 ? pal[2] : pal[1];
            if (moss > 0) {
                double me = moss * (.22 * Math.sin(dx * .55 + sd) + .12 * Math.sin(dx * 1.7 + sd * 3)) - .18 + (H2(x, sd) % 4 == 0 ? .1 : 0);
                if (dy / ry < me) {
                    String[] M = mp != null ? mp : MSM;
                    col = lit > .5 ? M[4] : lit > .12 ? M[3] : lit > -.3 ? M[2] : M[1];
                    if (dy / ry > me - .08 && H2(x, y) % 2 == 1) col = M[0];
                }
            } else if (H2(x * 3 + sd, y * 5) % 23 == 0) col = pal[lit > 0 ? 2 : 1];
            if (d > .94) col = pal[0];
            P.p(x, y, col);
        }
    }

    /** thick tapering polyline with shading across its width (roots, vines, handles) */
    static void hdTube(HP P, double[][] pts, double w0, double w1, String[] pal, boolean grain) {
        double[] tot = new double[pts.length];
        for (int i = 1; i < pts.length; i++) tot[i] = tot[i - 1] + Math.hypot(pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1]);
        double L0 = tot[pts.length - 1];
        if (L0 == 0) L0 = 1;
        for (int i = 0; i < pts.length - 1; i++) {
            double a = pts[i][0], b = pts[i][1], c = pts[i + 1][0], d = pts[i + 1][1], len = Math.hypot(c - a, d - b);
            if (len == 0) len = 1;
            double nx = -(d - b) / len, ny = (c - a) / len;
            for (double s = 0; s <= len; s += .5) {
                double u = (tot[i] + s) / L0, w = w0 + (w1 - w0) * u, x = a + (c - a) * s / len, y = b + (d - b) * s / len;
                for (double q = -w; q <= w; q += .5) {
                    double k = (q + w) / (2 * w == 0 ? 1 : 2 * w);
                    String col = k < .12 || k > .9 ? pal[0] : k < .38 ? pal[3] : k < .7 ? pal[2] : pal[1];
                    if (grain && !col.equals(pal[0]) && H2(Math.round((tot[i] + s) / 2.5), Math.round(q * 2) + 9) % 7 == 0) col = pal[1];
                    P.p(x + nx * q, y + ny * q, col);
                }
            }
        }
    }

    static void hdLeaf(HP P, double x, double y, double a, double l, String[] pal) {
        for (int t = 0; t <= l; t++) {
            double wv = Math.sin(t / l * Math.PI) * 1.3, px = x + Math.cos(a) * t, py = y + Math.sin(a) * t;
            P.p(px, py, pal[2]);
            P.p(px - Math.sin(a) * wv, py + Math.cos(a) * wv, pal[3]);
            P.p(px + Math.sin(a) * wv, py - Math.cos(a) * wv, pal[1]);
        }
    }

    // ------------------------------------------------------------ sprites

    /** L5: forge anvil on a chopping block with a red-hot sword lying on it */
    static BufferedImage anvil() {
        return hd("anvil", 64, 46, "#070507", P -> {
            String[] BK = {"#1a0f08", "#3a2414", "#56361e", "#74492a", "#92603a"};
            for (int y = 33; y < 46; y++) {
                double fl = y > 41 ? (y - 41) * 1.6 : 0;
                for (long x = Math.round(18 - fl); x <= Math.round(46 + fl); x++) {
                    double u = (x - 18 + fl) / (28 + 2 * fl);
                    String col = u < .2 ? BK[3] : u < .6 ? BK[2] : u < .85 ? BK[1] : BK[0];
                    if ((x * 7 + ((y * 3) >> 2)) % 6 == 0) col = BK[1];
                    if (y == 45) col = BK[0];
                    P.p(x, y, col);
                }
            }
            P.e(32, 33, 14, 3.4, BK[4]); P.e(32, 33, 11, 2.4, "#a87648"); P.e(32, 33, 7, 1.5, "#92603a"); P.e(32, 33, 3, .8, "#a87648");
            String o = "#111116", dd = "#24242c", m = "#383842", l = "#545462", h = "#7a7a88", w = "#a8a8b6";
            for (int y = 29; y <= 33; y++) for (int x = 22; x <= 42; x++) P.p(x, y, y == 29 ? l : x < 25 ? m : x > 39 ? dd : m);
            for (int y = 23; y <= 29; y++) {
                double hw = y < 26 ? 16 - (y - 23) * 3.4 : 6.5;
                for (long x = Math.round(32 - hw); x <= Math.round(32 + hw); x++) P.p(x, y, x < 32 - hw + 2 ? l : x > 32 + hw - 2 ? o : y < 25 ? dd : m);
            }
            for (int y = 9; y <= 22; y++) for (int x = 10; x <= 54; x++) {
                if (y >= 20 && (x < 11 + (y - 19) || x > 53 - (y - 19))) continue;
                String col = y <= 13 ? (y == 13 ? w : y == 9 ? m : h) : y <= 15 ? l : y <= 19 ? m : dd;
                if (y > 13 && x < 12) col = l;
                if (y > 13 && x > 52) col = o;
                P.p(x, y, col);
            }
            for (int x = 13; x < 44; x += 2) P.p(x, 16, l);
            P.r(47, 10, 3, 2, o);
            for (int x = 0; x < 10; x++) {
                double t = 12 + (10 - x) * .25, b = 20 - (10 - x) * .58;
                for (long y = Math.round(t); y <= Math.round(b); y++) P.p(x, y, y <= Math.round(t) + 1 ? h : y >= Math.round(b) - 1 ? dd : m);
            }
            for (int y = 9; y <= 15; y++) for (int x = 55; x <= 59; x++) {
                if (y > 13 && x > 57) continue;
                P.p(x, y, y <= 11 ? h : x == 59 ? o : m);
            }
            String[] HOT = {"#fffbe6", "#fff0a8", "#ffd860", "#ffb03a", "#ff8424", "#f05a1a", "#c83614", "#902210", "#5e2a24", "#4a4048"};
            for (int x = 3; x <= 42; x++) {
                double t = (x - 3) / 39.0;
                int k = Math.min(HOT.length - 1, (int) Math.floor(t * HOT.length));
                String c = HOT[k];
                if (x < 6) {
                    if (x >= 4) P.p(x, 11, c);
                    if (x >= 5) { P.p(x, 10, c); P.p(x, 12, mixHex(c, "#000000", .2)); }
                    if (x == 3) P.p(3, 11, c);
                    continue;
                }
                P.p(x, 10, mixHex(c, "#ffffff", .3)); P.p(x, 11, c); P.p(x, 12, mixHex(c, "#3a0800", .22));
                if (x > 8 && x < 38) P.p(x, 11, mixHex(c, "#000000", .08));
                if (t < .75) { P.p(x, 9, mixHex(h, "#ff6a20", .55 * (1 - t / .75))); P.p(x, 13, mixHex(w, "#ffa040", .5 * (1 - t / .75))); }
            }
            P.r(43, 6, 3, 11, "#7a5a24"); P.ln(43, 6, 43, 16, "#c9a55a"); P.p(44, 6, "#e8c878"); P.p(45, 16, "#4a3414");
            for (int x = 46; x <= 53; x++) { P.p(x, 10, "#7a4a24"); P.p(x, 11, (x % 2 == 1) ? "#4a2a12" : "#6a3c1c"); P.p(x, 12, "#3a1e0c"); }
            P.r(54, 9, 3, 5, "#9a7a36"); P.p(54, 9, "#e8c878"); P.p(56, 13, "#5a4018");
            for (int[] q : new int[][]{{16, 13}, {22, 9}, {30, 13}, {12, 9}}) P.p(q[0], q[1], "#ffb040");
        });
    }

    private static final String[] RBR = {"#0e0808", "#241616", "#382422", "#4e3430", "#6a4a44"};

    /** L5: a dark rock split open by glowing ruby crystals */
    static BufferedImage ruby() {
        return hd("ruby", 46, 34, "#060404", P -> {
            hdRock(P, 23, 24, 21, 9.5, RBR, 2, 0, null); hdRock(P, 7, 28, 6, 4, RBR, 5, 0, null); hdRock(P, 39, 28, 6.5, 4.5, RBR, 8, 0, null);
            for (int[] q : new int[][]{{8, 22, 15, 27}, {30, 21, 36, 26}, {20, 30, 26, 32}}) P.ln(q[0], q[1], q[2], q[3], "#5a1418");
            double[][] cs = {{20, 24, 20, 3, -.12}, {12, 25, 13, 2.5, -.32}, {28, 24, 15, 2.5, .24}, {35, 26, 9, 2, .42}, {16, 28, 7, 2, -.45}, {25, 29, 6, 2, .05}, {7, 27, 5, 1.5, -.5}};
            for (double[] c : cs) {
                double x = c[0], y = c[1], hh = c[2], w = c[3], lean = c[4];
                for (int t = 0; t < hh; t++) {
                    double ww = t > hh - w ? Math.max(1, hh - t) : w, cx = x + lean * t;
                    for (int dx = 0; dx < ww * 2; dx++) {
                        double u = dx / (ww * 2 - 1 == 0 ? 1 : ww * 2 - 1);
                        String col = u < .3 ? "#ff8a9c" : u < .68 ? "#e01e3a" : "#8a0a20";
                        if (dx == ww * 2 - 1) col = "#52040f";
                        if (t == hh - 1) col = "#ffd8e0";
                        P.p(cx - ww + dx, y - t, col);
                    }
                }
                P.ln(x - w + 1, y - 1, x - w + 1 + lean * (hh - w), y - hh + w, "#ffb8c4");
            }
            P.p(18, 7, "#ffffff"); P.p(17, 8, "#ffe8ee"); P.p(26, 13, "#ffffff");
            for (int[] q : new int[][]{{4, 32}, {10, 33}, {33, 33}, {40, 32}}) { P.p(q[0], q[1], "#e01e3a"); P.p(q[0] + 1, q[1], "#8a0a20"); }
        });
    }

    private static double halfW(int t) { return t < 14 ? 8 + t * .45 : 14.3 - (t - 14) * .17; }

    /** L1: an upright coffin, its lid leant aside (a little ghost rises out of it) */
    static BufferedImage gcoffin() {
        return hd("gcoffin", 44, 58, "#060404", P -> {
            String[] WD = {"#120a06", "#2e1c10", "#4a2e18", "#684224", "#8a5a32"};
            for (int t = 0; t < 52; t++) {
                double hw = halfW(t) * .82, cx = 33 + (52 - t) * .1;
                int y = 4 + t;
                for (long x = Math.round(cx - hw); x <= Math.round(cx + hw); x++) {
                    double u = (x - (cx - hw)) / (2 * hw);
                    P.p(x, y, u < .12 || u > .92 || t == 0 || t == 51 ? WD[0] : u < .35 ? WD[3] : u < .75 ? WD[2] : WD[1]);
                }
            }
            int lc = 34;
            for (int y = 12; y < 36; y++) P.p(lc, y, "#c8a050");
            for (int x = lc - 5; x <= lc + 5; x++) P.p(x, 19, "#c8a050");
            for (int y = 13; y < 36; y++) P.p(lc + 1, y, "#7a5a24");
            for (int x = lc - 4; x <= lc + 5; x++) P.p(x, 20, "#7a5a24");
            for (int t = 0; t < 54; t++) {
                double hw = halfW(t);
                int cx = 15, y = 3 + t;
                for (long x = Math.round(cx - hw); x <= Math.round(cx + hw); x++) {
                    double ix = Math.abs(x + .5 - cx);
                    boolean inner = ix < hw - 3 && t > 2 && t < 51;
                    String col;
                    if (!inner) {
                        double u = (x - (cx - hw)) / (2 * hw);
                        col = t == 0 || t == 53 || ix > hw - .8 ? WD[0] : u < .3 ? WD[4] : u < .7 ? WD[3] : WD[2];
                    } else {
                        boolean dep = t < 9;
                        boolean q = ((x + t) % 6 == 0 || (x - t + 60) % 6 == 0);
                        col = q ? "#7a1c22" : t < 7 ? "#2a0408" : "#5a0c14";
                        if (x < cx - hw + 5) col = "#300608";
                        if (dep && !q) col = "#3a060c";
                        if (q && ((x + t) % 6 == 0) && ((x - t + 60) % 6 == 0)) col = "#c84a4a";
                    }
                    P.p(x, y, col);
                }
            }
            P.e(15, 13, 5, 2.4, "#8a2a32"); P.e(14, 12.4, 3, 1.2, "#b04a50");
            for (int y : new int[]{10, 30, 48}) { P.r(3, y, 3, 2, "#3a3a44"); P.p(3, y, "#8a8a96"); }
            Object[][] dirt = {{6, 56, "#2a1a10"}, {24, 56, "#2a1a10"}, {28, 55, "#d8cca8"}, {29, 55, "#d8cca8"}, {30, 55, "#b8ac88"}, {3, 55, "#d8cca8"}, {4, 56, "#b8ac88"}};
            for (Object[] q : dirt) P.p((Integer) q[0], (Integer) q[1], (String) q[2]);
        });
    }

    /** a small ghost: round head, arms raised, wavy tail (2 frames) */
    static BufferedImage ghost(int f) {
        return hd("ghost" + f, 24, 28, "#2a3458", P -> {
            String[] C = {"#5a6a9a", "#8a9ac8", "#b8c6e8", "#e4ecff", "#ffffff"};
            for (int y = 0; y < 28; y++) for (int x = 0; x < 24; x++) {
                double dx = x + .5 - 12, dy = y + .5 - 9;
                boolean inb;
                if (y < 11) inb = dx * dx / (8.6 * 8.6) + dy * dy / 81 <= 1;
                else { double hw = 8.6 + (y - 11) * .12, wav = Math.sin((x + f * 3) * .9) * 1.6; inb = Math.abs(dx) <= hw && y <= 24 + wav - Math.abs(dx) * .08; }
                if (!inb) continue;
                double lit = -dx / 9 * .6 - dy / 10 * .5;
                String col = lit > .5 ? C[4] : lit > .15 ? C[3] : lit > -.25 ? C[2] : C[1];
                if (y > 21) col = y > 23 ? C[0] : C[1];
                P.p(x, y, col);
            }
            for (int s = -1; s <= 1; s += 2) for (int k = 0; k < 6; k++) { double x = 12 + s * (8 + k * .7), y = 14 - k * .9; P.p(x, y, C[2]); P.p(x, y + 1, C[1]); P.p(x + s, y, C[2]); }
            P.e(8.5, 8.5, 1.8, 2.5, "#141a30"); P.e(15.5, 8.5, 1.8, 2.5, "#141a30"); P.p(8, 7, "#3a4870"); P.p(15, 7, "#3a4870"); P.e(12, 14, 1.4, 1.8, "#1e2440"); P.p(5, 11, "#c8a8d8"); P.p(19, 11, "#c8a8d8");
        });
    }

    /** L1: a carved pumpkin pot overflowing with sweets */
    static BufferedImage pcaul() {
        return hd("pcaul", 40, 38, "#0a0402", P -> {
            String[] PK = {"#4a1a04", "#7a3008", "#b04a10", "#d8641a", "#f08a2a", "#ffb050"};
            for (int y = 10; y < 38; y++) for (int x = 0; x < 40; x++) {
                double dx = x + .5 - 20, dy = y + .5 - 24.5;
                if (dx * dx / (18.5 * 18.5) + dy * dy / 169 > 1) continue;
                double u = dx / 18.5, rib = Math.abs(Math.sin((u * 1.25 + 1) * Math.PI * 2.5)), lit = -u * .45 - dy / 13 * .5 + rib * .35 - .15;
                String col = lit > .55 ? PK[5] : lit > .25 ? PK[4] : lit > -.05 ? PK[3] : lit > -.4 ? PK[2] : PK[1];
                if (rib < .12) col = PK[1];
                if (dy > 10.5) col = PK[0];
                P.p(x, y, col);
            }
            P.e(20, 13, 12.5, 3.4, PK[3]); P.e(20, 13, 11, 2.5, "#2a1004");
            String[][] CA = {{"#ff5a9a", "#ffb0d0"}, {"#b050f0", "#e0a8ff"}, {"#5ac83a", "#b8f090"}, {"#ffd040", "#fff0a0"}, {"#3ab0ff", "#b0e4ff"}, {"#ff7a2a", "#ffc890"}};
            int n = 0;
            for (int[] q : new int[][]{{11, 11}, {16, 10}, {21, 9}, {26, 10}, {29, 12}, {14, 7}, {19, 6}, {24, 7}, {17, 3}, {22, 4}, {12, 12}, {27, 13}, {9, 13}, {31, 13}}) {
                int x = q[0], y = q[1];
                String a = CA[n % CA.length][0], b = CA[n % CA.length][1];
                n++;
                if (n % 3 == 0) { P.r(x - 1, y - 1, 3, 3, a); P.p(x - 1, y - 1, b); P.p(x - 2, y - 1, a); P.p(x - 2, y + 1, a); P.p(x + 2, y - 1, a); P.p(x + 2, y + 1, a); P.p(x - 3, y, b); P.p(x + 3, y, b); }
                else { P.e(x, y, 2.4, 2.2, a); P.p(x - 1, y - 1, b); P.p(x, y - 1, b); P.p(x + 1, y + 1, mixHex(a, "#000000", .3)); }
            }
            P.ln(30, 9, 32, 1, "#efe6d8"); P.e(32, 1.5, 3, 2.6, "#ff5a9a"); P.ln(30, 1, 34, 2, "#ffffff"); P.p(32, 0, "#ffd0e4");
            for (int s = -1; s <= 1; s += 2) {
                for (int k = 0; k < 5; k++) for (int i = -k; i <= k; i++) P.p(20 + s * 8 + i * .7, 17 + k, "#ffe070");
                P.p(20 + s * 8, 19, "#fff8c8");
            }
            for (int k = 0; k < 3; k++) for (int i = -k; i <= k; i++) P.p(20 + i, 24 + k, "#ffd060");
            for (int x = 9; x <= 31; x++) {
                long top = 29 - Math.round(Math.sin((x - 9) / 22.0 * Math.PI) * 1.5), bot = top + 3 + ((x % 4 < 2) ? 1 : 0);
                for (long y = top; y <= bot; y++) P.p(x, y, (y == top && x % 4 == 0) ? PK[4] : y == bot ? "#ff9a30" : "#ffd060");
            }
            for (int x : new int[]{13, 19, 25}) P.r(x, 29, 2, 1, PK[3]);
            P.r(37, 17, 1, 1, "#3a6a1a"); P.ln(35, 15, 38, 19, "#4a8a24"); P.e(37, 21, 2.2, 1.4, "#5a9a2a");
        });
    }

    private static final String[] KS = {"#141712", "#2e332b", "#454c40", "#5e6656", "#7a8270", "#9aa28c"};

    private static void st(HP P, String[] S, double x, double y, double lit) { P.p(x, y, lit > .5 ? S[5] : lit > .15 ? S[4] : lit > -.2 ? S[3] : lit > -.55 ? S[2] : S[1]); }

    /** L2: a stone knight statue swallowed by climbing vines */
    static BufferedImage vknight() {
        return hd("vknight", 38, 68, "#070806", P -> {
            String[] S = KS;
            for (int y = 52; y < 68; y++) {
                int ch = (y > 64 ? 1 : 0) + (int) (H2(y, 3) % 2);
                for (int x = 4 + ch; x <= 33 - ch; x++) { double u = (x - 4) / 29.0; st(P, S, x, y, y < 54 ? .6 : (u < .2 ? .25 : u < .7 ? -.05 : -.45) + ((H2(x, y) % 5 == 0) ? -.3 : 0)); }
            }
            for (int x = 2; x <= 35; x++) { if ((x == 2 || x == 35) && H2(x, 9) % 2 == 1) continue; st(P, S, x, 50, .8); st(P, S, x, 51, .3); }
            for (int[] q : new int[][]{{9, 55, 12, 61}, {12, 61, 11, 66}, {26, 54, 24, 60}, {29, 58, 31, 63}}) P.ln(q[0], q[1], q[2], q[3], S[0]);
            for (int lx : new int[]{11, 21}) for (int y = 37; y < 50; y++) { int w = y > 46 ? 7 : 6; for (int x = lx; x < lx + w; x++) st(P, S, x, y, (x - lx) < 2 ? .55 : (x - lx) > 4 ? -.5 : .05); }
            P.r(11, 42, 6, 1, S[1]); P.r(21, 42, 6, 1, S[1]); P.r(11, 41, 6, 1, S[4]); P.r(21, 41, 6, 1, S[4]);
            for (int y = 29; y < 39; y++) { double hw = 8 + (y - 29) * .35; for (long x = Math.round(19 - hw); x <= Math.round(19 + hw); x++) { double u = (x - 19) / hw; st(P, S, x, y, -u * .6 + ((x % 4 == 0) ? -.3 : 0)); } }
            for (int y = 15; y < 30; y++) { double hw = y < 18 ? 7 + (y - 15) * .6 : 9 - (y - 18) * .12; for (long x = Math.round(19 - hw); x <= Math.round(19 + hw); x++) { double u = (x - 19) / hw; st(P, S, x, y, -u * .7 - (y - 15) * .02 + (Math.abs(x - 19) < 1 ? .4 : 0)); } }
            P.r(10, 29, 19, 2, S[1]); P.r(18, 29, 3, 2, S[4]);
            for (int s = -1; s <= 1; s += 2) { P.e(19 + s * 10, 17, 4.6, 3.6, S[3]); P.e(19 + s * 10 - 1, 16, 3, 2, S[4]); P.ln(19 + s * 10 - 3, 19, 19 + s * 10 + 3, 19, S[1]); }
            for (int s = -1; s <= 1; s += 2) for (int y = 19; y < 29; y++) { double x = 19 + s * (10 - (y - 19) * .55); P.p(x, y, S[s < 0 ? 4 : 2]); P.p(x + s, y, S[s < 0 ? 3 : 1]); P.p(x - s, y, S[3]); }
            P.e(19, 28, 3.4, 2.4, S[4]); P.p(18, 27, S[5]);
            P.r(18, 24, 3, 4, S[2]); P.r(13, 30, 13, 2, S[4]); P.r(13, 31, 13, 1, S[1]);
            for (int y = 32; y < 50; y++) { P.p(18, y, S[5]); P.p(19, y, S[4]); P.p(20, y, S[2]); }
            P.p(19, 50, S[3]);
            for (int y = 3; y < 16; y++) { double hw = y < 6 ? 3.5 + (y - 3) * 1.2 : 6.4; for (long x = Math.round(19 - hw); x <= Math.round(19 + hw); x++) { double u = (x - 19) / hw; st(P, S, x, y, -u * .6 - (y - 3) * .04 + .1); } }
            P.r(14, 9, 11, 1, S[0]); P.r(14, 10, 11, 1, S[1]); P.p(19, 9, S[2]);
            for (int y : new int[]{12, 14}) for (int x : new int[]{16, 18, 20, 22}) P.p(x, y, S[1]);
            for (int y = 0; y < 4; y++) for (int x = 17; x <= 21; x++) st(P, S, x, y, (x < 19 ? .6 : -.2));
            for (int[] q : new int[][]{{14, 20, 16, 24}, {24, 33, 26, 37}, {22, 5, 24, 8}}) P.ln(q[0], q[1], q[2], q[3], S[0]);
            String[] MO = {"#1c3410", "#2e5a1a", "#468024", "#66a232", "#92c84a"};
            for (double[] q : new double[][]{{17, 3, 3, 1.2}, {9, 15, 3, 1.2}, {29, 15, 2.6, 1}, {24, 50, 5, 1}, {8, 50, 4, 1}, {19, 28, 2, .8}}) P.e(q[0], q[1], q[2], q[3], MO[2 + (int) ((q[0] + q[1]) % 2)]);
            P.ln(13, 16, 25, 16, S[1]); P.ln(11, 29, 11, 37, S[1]); P.ln(27, 29, 27, 37, S[1]);
            for (int s = -1; s <= 1; s += 2) P.ln(19 + s * 6, 20, 19 + s * 7, 28, S[1]);
            String[] VN = {"#0c1a06", "#1a3410", "#285016", "#36661e"}, LV = {"#132c0a", "#24541a", "#3a7a22", "#62a234"};
            vine(P, new double[][]{{8, 66}, {9, 60}, {11, 55}, {12, 49}, {13, 43}, {15, 38}, {18, 35}, {22, 32}, {25, 27}, {27, 22}, {29, 18}, {28, 14}}, 1, VN, LV);
            vine(P, new double[][]{{31, 66}, {30, 60}, {28, 55}, {26, 49}, {25, 44}}, 1, VN, LV);
            vine(P, new double[][]{{4, 52}, {6, 47}, {8, 42}, {9, 37}}, 2, VN, LV);
            for (int[] q : new int[][]{{13, 47}, {27, 23}}) { P.p(q[0], q[1], "#e8d870"); P.p(q[0] + 1, q[1], "#f8f0a0"); }
        });
    }

    private static void vine(HP P, double[][] pts, int lf, String[] VN, String[] LV) {
        hdTube(P, pts, .9, .5, VN, false);
        for (int i = 0; i < pts.length - 1; i += lf) {
            double a = pts[i][0], b = pts[i][1], c = pts[i + 1][0], d = pts[i + 1][1], x = (a + c) / 2, y = (b + d) / 2, ang = Math.atan2(d - b, c - a) + (i % 2 == 1 ? -1.4 : 1.4);
            hdLeaf(P, x, y, ang, 2 + (i % 3 == 0 ? 1 : 0), LV);
        }
    }

    /** L2: a boulder pierced and gripped by giant ancient roots */
    static BufferedImage rootrock() {
        return hd("rootrock", 70, 52, "#0a0806", P -> {
            String[] BK = {"#140c06", "#2e1c0e", "#4a3018", "#6a4826"}, ST = {"#121410", "#2e322a", "#464a40", "#62665a", "#84887a"};
            hdTube(P, new double[][]{{20, 0}, {18, 7}, {13, 14}, {7, 22}, {2, 32}, {0, 38}}, 4, 1.4, BK, true);
            hdTube(P, new double[][]{{50, 0}, {53, 8}, {59, 15}, {65, 24}, {69, 34}}, 4.4, 1.6, BK, true);
            hdRock(P, 35, 31, 24, 16, ST, 3, 1.2, null); hdRock(P, 10, 45, 6, 4.5, ST, 6, 1, null); hdRock(P, 61, 46, 5, 3.5, ST, 9, 0, null);
            hdTube(P, new double[][]{{30, 0}, {29, 6}, {25, 12}, {20, 19}, {17, 27}, {16, 35}, {12, 43}, {5, 50}}, 5.2, 1.3, BK, true);
            hdTube(P, new double[][]{{41, 0}, {43, 6}, {47, 12}, {51, 20}, {52, 29}, {49, 37}, {50, 44}, {57, 50}}, 4.8, 1.3, BK, true);
            hdTube(P, new double[][]{{20, 19}, {25, 24}, {27, 31}, {25, 38}, {27, 44}}, 1.8, .7, BK, false);
            hdTube(P, new double[][]{{51, 20}, {45, 25}, {42, 31}}, 1.6, .6, BK, false);
            hdTube(P, new double[][]{{16, 35}, {9, 36}, {4, 40}}, 1.4, .6, BK, false);
            for (int[] q : new int[][]{{27, 10}, {48, 15}, {17, 30}, {51, 33}}) { P.e(q[0], q[1], 1.6, 1.2, BK[0]); P.p(q[0] - 1, q[1] - 1, BK[3]); }
            for (int[] q : new int[][]{{30, 2}, {42, 3}, {24, 13}, {47, 11}}) { P.e(q[0], q[1], 2.4, 1, MSM[3]); P.p(q[0], q[1] - 1, MSM[4]); }
            for (int[] q : new int[][]{{8, 51}, {28, 51}, {63, 51}, {36, 50}}) for (int k = -2; k <= 2; k++) for (int s = 0; s < 3 + Math.floorMod(q[0] + k, 2); s++) P.p(q[0] + k + Math.round(k * s * .35), q[1] - s, s > 1 ? "#92c84a" : "#4e8a2a");
        });
    }

    private static final String[][] ANC = {{"#4a1240", "#7a2468", "#a63e8e", "#e05ab8", "#ff8ad8", "#ffe0f6"}, {"#0a3a46", "#145a68", "#20808c", "#30c8c0", "#78f0e0", "#e0fffa"}};

    /** L3: a glowing sea anemone (4 sway frames, pink or cyan) */
    static BufferedImage anem(int f, int v) {
        return hd("anem" + f + v, 34, 30, "#060a10", P -> {
            String[] C = ANC[v];
            hdRock(P, 17, 26, 13, 4, new String[]{"#0e161a", "#1e2c32", "#2c3e46", "#3e545c", "#56707a"}, v * 3 + 1, 0, null);
            for (int y = 17; y < 26; y++) {
                double hw = 5.2 + Math.max(0, y - 22) * .8;
                for (long x = Math.round(17 - hw); x <= Math.round(17 + hw); x++) { double u = (x - 17) / hw; P.p(x, y, (Math.round(x + u * 2) % 3 == 0) ? C[2] : u < -.45 ? C[2] : u < .35 ? C[1] : C[0]); }
            }
            int N = 14;
            double[] ths = new double[N];
            for (int i = 0; i < N; i++) ths[i] = i / (double) N * Math.PI * 2 + .1;
            for (double th : ths) if (Math.sin(th) < 0) tent(P, C, th, f);
            P.e(17, 16.5, 7.2, 2.4, C[2]); P.e(17, 16.5, 4.4, 1.3, C[0]); P.p(17, 16, C[5]);
            for (double th : ths) if (Math.sin(th) >= 0) tent(P, C, th, f);
        });
    }

    private static void tent(HP P, String[] C, double th, int f) {
        double bx = 17 + Math.cos(th) * 6.5, by = 16.5 + Math.sin(th) * 2.2, ou = Math.cos(th), sw = Math.sin(f * Math.PI / 2 + th * 2) * 1.6;
        long len = 9 + (Math.round(th * 7) % 3);
        for (int s = 0; s < len; s++) {
            double k = s / (double) len, x = bx + ou * s * .62 + sw * k * k, y = by - s * .9 + k * k * 3.2;
            boolean tip = s >= len - 2;
            P.p(x, y, tip ? C[5] : k > .55 ? C[4] : C[3]);
            if (k < .6) { P.p(x + 1, y, k < .25 ? C[2] : C[3]); P.p(x, y + 1, C[2]); }
        }
    }

    /** L3: a starfish lying on a rock */
    static BufferedImage starrock() {
        return hd("starrock", 38, 26, "#05090c", P -> {
            hdRock(P, 19, 17, 17, 8.5, new String[]{"#0e1418", "#22303a", "#34464f", "#4a5e68", "#6a828c"}, 4, 0, null);
            for (int[] q : new int[][]{{8, 18}, {29, 20}, {25, 14}, {11, 13}}) { P.p(q[0], q[1], "#c8c0a8"); P.p(q[0] + 1, q[1], "#8a8678"); }
            String[] SF = {"#7a2408", "#b83a14", "#e8642a", "#ffa060", "#ffd8b0"};
            double cx = 18, cy = 10.5;
            for (int k = 0; k < 5; k++) {
                double a = -Math.PI / 2 + k * Math.PI * 2 / 5 + .15;
                for (int l = 0; l <= 9; l++) {
                    double w = 2.8 * (1 - l / 10.0) + .4, x = cx + Math.cos(a) * l, y = cy + Math.sin(a) * l * .72;
                    for (double q = -w; q <= w; q += .5) { double nx = -Math.sin(a), ny = Math.cos(a) * .72, k2 = (q + w) / (2 * w); P.p(x + nx * q, y + ny * q, k2 < .3 ? SF[3] : k2 < .75 ? SF[2] : SF[1]); }
                    if (l % 2 == 0 && l > 1) P.p(x, y, SF[4]);
                }
            }
            P.e(cx, cy, 2.6, 2, SF[2]); P.p(cx, cy, SF[4]); P.p(cx - 1, cy - 1, SF[3]);
            P.e(31, 13, 2.6, 2, "#e8d0b0"); P.ln(29, 13, 33, 13, "#a88a6a"); P.p(31, 12, "#ffffff");
        });
    }

    /** L4: a broom leaning in a room corner */
    static BufferedImage broomc() {
        return hd("broomc", 24, 58, "#0a0806", P -> {
            hdTube(P, new double[][]{{20, 0}, {16, 14}, {11, 30}, {9, 38}}, 1.6, 1.6, new String[]{"#2a1a0c", "#4a2e16", "#6a4424", "#8e6034"}, true);
            P.e(15, 17, 1.4, 1.1, "#2a1a0c");
            String[] ST = {"#6a4a1a", "#8a6a2a", "#a8843a", "#c8a050", "#e4c470"};
            for (int y = 40; y < 58; y++) {
                double t = (y - 40) / 17.0, hw = 3.2 + t * 7.5, cx = 9 - t * .6;
                for (long x = Math.round(cx - hw); x <= Math.round(cx + hw); x++) {
                    double u = (x - cx) / hw;
                    if (y > 55 && H2(x, y) % 3 == 0) continue;
                    long strand = Math.floorMod(x * 3 + Math.round(u * 4), 4);
                    P.p(x, y, u < -.5 ? ST[3] : strand == 0 ? ST[1] : strand == 1 ? ST[4] : u > .5 ? ST[1] : ST[2]);
                }
            }
            for (int y = 37; y <= 42; y++) {
                if (y == 39) continue;
                double hw = 3.4 + (y - 37) * .1;
                for (long x = Math.round(9 - hw); x <= Math.round(9 + hw); x++) P.p(x, y, y == 37 || y == 40 ? "#b070e0" : "#6a2a9a");
            }
            P.p(13, 43, "#b070e0"); P.p(14, 45, "#6a2a9a");
        });
    }

    /** L4: a crystal ball on a carved stone pedestal */
    static BufferedImage orb() {
        return hd("orb", 34, 54, "#07050a", P -> {
            String[] S = {"#14111a", "#2a2634", "#3e3a4a", "#565266", "#726e84", "#908ca2"};
            for (int y = 46; y < 54; y++) { int hw = y < 49 ? 12 : 14; for (int x = 17 - hw; x <= 17 + hw; x++) { double u = (x - 17) / (double) hw; st(P, S, x, y, y == 46 || y == 49 ? .6 : -u * .6 - .1); } }
            for (int y = 27; y < 46; y++) { double hw = y < 30 || y > 43 ? 7 : 5.5; for (long x = Math.round(17 - hw); x <= Math.round(17 + hw); x++) { double u = (x - 17) / hw; st(P, S, x, y, -u * .7 + (((x + y) % 5 == 0) ? -.45 : 0)); } }
            for (int y = 21; y < 28; y++) { double hw = 11 - (y - 21) * .9; for (long x = Math.round(17 - hw); x <= Math.round(17 + hw); x++) { double u = (x - 17) / hw; st(P, S, x, y, -u * .6 + (y == 21 ? .5 : -.1)); } }
            for (int s = -1; s <= 1; s++) { int cx = 17 + s * 9; for (int y = 15; y < 23; y++) { double x = cx - s * (y - 15) * .2; P.p(x, y, S[4]); P.p(x + 1, y, S[2]); } P.p(cx, 14, S[5]); }
            for (int y = 0; y < 24; y++) for (int x = 4; x < 31; x++) {
                double dx = x + .5 - 17, dy = y + .5 - 11.5, d = Math.hypot(dx, dy) / 11.5;
                if (d > 1) continue;
                double lit = -dx / 11.5 * .5 - dy / 11.5 * .6;
                P.p(x, y, d > .9 ? "#2a1050" : lit > .55 ? "#c8a0ff" : lit > .25 ? "#9a64e8" : lit > -.15 ? "#7440c4" : lit > -.5 ? "#5a2a9a" : "#3e1a72");
            }
            P.e(12, 6, 3.4, 2, "#e0ccff"); P.r(11, 5, 2, 2, "#ffffff"); P.p(22, 17, "#b890ff"); P.p(23, 16, "#9a6ae0");
        });
    }

    // ------------------------------------------------------------ L5 obsidian shards (art resolution)

    private static void osShard(WallDeco.SP P, double bx, double by, double h, double w, double lean) {
        for (int t = 0; t <= h; t++) {
            double ww = w * (1 - t / (h + 1)), cx = bx + lean * t;
            for (int dx = -(int) Math.ceil(ww); dx <= Math.ceil(ww); dx++) {
                if (Math.abs(dx) > ww + .3) continue;
                double u = (dx + ww) / (2 * ww + .001);
                String col = u < .25 ? "#5a5064" : u < .55 ? "#2a2432" : "#16121c";
                if (u > .8 && t < h * .6) col = t < h * .3 ? "#ff6a2a" : "#c8301a";
                if (t >= h - 1) col = "#7a7088";
                P.p(cx + dx, by - t, col);
            }
        }
    }

    static BufferedImage oshard(int v) {
        return SPR.computeIfAbsent("oshard" + v, k -> {
            if (v == 1) {
                WallDeco.SP P = new WallDeco.SP(18, 14);
                P.e(9, 8.5, 8.5, 5.5, "#16121c"); P.e(8, 7, 7, 4.5, "#2a2432");
                for (int[] q : new int[][]{{2, 6, 8, 2}, {8, 2, 15, 6}, {8, 2, 7, 9}}) P.ln(q[0], q[1], q[2], q[3], "#4a4256");
                P.e(5, 5.5, 3, 1.8, "#5a5064"); P.p(4, 5, "#7a7088");
                P.ln(9, 9, 13, 12, "#c8301a"); P.ln(10, 9, 13, 11, "#ff6a2a"); P.ln(5, 10, 8, 12, "#c8301a"); P.p(12, 10, "#ffd060"); P.r(1, 13, 16, 1, "#0e0a10");
                return P.img("#060408");
            }
            WallDeco.SP P = new WallDeco.SP(18, 19);
            P.e(9, 17, 8, 2, "#1a1416");
            for (double[] s : new double[][]{{3, 18, 6, 2.4, -.35}, {15, 18, 6, 2.4, .4}, {6, 18, 12, 3.2, -.18}, {12, 18, 10, 3, .28}, {9, 18, 16, 3.8, .04}}) osShard(P, s[0], s[1], s[2], s[3], s[4]);
            return P.img("#060408");
        });
    }

    // ------------------------------------------------------------ drawing

    static boolean is(String k) {
        switch (k) {
            case "anvil": case "ruby": case "gcoffin": case "pcaul": case "vknight": case "rootrock": case "anem": case "starrock": case "broomc": case "orb": case "oshard":
                return true;
            default:
                return false;
        }
    }

    /** light colour and height of the props that glow (web d.light / d.ly), or null */
    private static final Map<String, Object[]> LIGHTS = new HashMap<>();
    private static final Object[] ANEM_C = {"#40e0d0", 10.0};
    static {
        Object[][] t = {{"anvil", "#ff6a20", 22.0}, {"ruby", "#ff3050", 12.0}, {"pcaul", "#ff9a30", 14.0}, {"anem", "#ff7ad8", 10.0}, {"orb", "#b070ff", 30.0}, {"gshroom", "#5af0c0", 8.0},
            {"glowfl", "#5ab8ff", 8.0}, {"gcaul", "#B65BD9", 8.0}, {"redcandle", "#ff5030", 8.0}, {"dstatue", "#ff5a20", 8.0}};
        for (Object[] q : t) LIGHTS.put((String) q[0], new Object[]{q[1], q[2]});
    }

    /** light colour and height of the props that glow (web d.light / d.ly), or null */
    static Object[] light(Prop p) {
        if ((p.v & 1) == 1 && p.kind.equals("anem")) return ANEM_C;
        return LIGHTS.get(p.kind);
    }

    static void draw(MapRenderer M, GameMap gm, Prop p, double x, double time) {
        double y = p.y;
        boolean fl = (p.v & 1) == 1;
        switch (p.kind) {
            case "anvil":
                M.dSH(anvil(), x, y + 14, 1, false);
                Lamps.flame(M, x - 21, y - 22, 5, 8, 4, p.wob, 9, time);
                Lamps.flame(M, x - 11, y - 23, 4, 7, 4, p.wob + 1, 9, time);
                Lamps.flame(M, x - 3, y - 22, 3, 5, 4, p.wob + 2, 9, time);
                if (Math.random() < .05) gm.burst(x + Math.random() * 26 - 26, y - 26, new String[]{"#ffd060", "#ff8a20", "#fff0a0"}, 1, 70, .45);
                break;
            case "ruby": {
                M.dSH(ruby(), x, y + 10, 1, fl);
                double u = (time * 1.1 + p.wob) % 2.4;
                if (u < .3) {
                    int k = (int) (Math.floor(p.wob * 3) % 3);
                    double sx = x + new int[]{-3, 5, -10}[k] * (fl ? -1 : 1), sy = y + new int[]{-24, -16, -15}[k];
                    int r = u < .15 ? 2 : 1;
                    M.hR(sx - r, sy, 2 * r + 1, 1, "#ffffff");
                    M.hR(sx, sy - r, 1, 2 * r + 1, "#ffffff");
                }
                break;
            }
            case "gcoffin": {
                M.dSH(gcoffin(), x, y + 14, 1, fl);
                double u = (time * .22 + p.wob) % 1, f = fl ? -1 : 1, gx = x - 7 * f, rise = u < .35 ? u / .35 : u < .8 ? 1 : 1 - (u - .8) / .2, gy = y - 2 - rise * 28 + Math.sin(time * 2.2 + p.wob) * 2.5;
                if (rise > .02) M.dSH(ghost((int) (Math.floor(time * 3 + p.wob) % 2)), gx, gy, .9 * Math.min(1, rise * 1.6), Math.sin(time * .7 + p.wob) < 0);
                break;
            }
            case "pcaul":
                M.dSH(pcaul(), x, y + 12, 1, fl);
                if ((time * 7 + p.wob) % 3 < .5) for (int dx : new int[]{-8, 8}) M.hR(x + dx, y - 13, 1, 2, "#fff8c8");
                break;
            case "vknight": M.dSH(vknight(), x, y + 14, 1, fl); break;
            case "rootrock": M.dSH(rootrock(), x, y + 18, 1, fl); break;
            case "anem": M.swayImg(anem(0, p.v & 1), x, y + 8, 1, 2.4 + (p.shk > 0 ? p.shk * 5 : 0), p.wob * 2.3, p.shk > 0 ? 16 : 2.3, .1, false, time); break;
            case "starrock": M.dSH(starrock(), x, y + 8, 1, fl); break;
            case "broomc": M.dSH(broomc(), x, y + 12, 1, p.cc == 1); break;
            case "orb": {
                M.dSH(orb(), x, y + 14, 1, false);
                double cx = x, cy = y - 30;
                for (int i = 0; i < 7; i++) {
                    double a = time * 1.6 + i * .9 + p.wob, rr = 3 + ((i * 3) % 5);
                    M.hR(cx + Math.cos(a) * rr, cy + Math.sin(a * 1.3) * rr * .7, 1, 1, i % 2 == 1 ? "#e8d0ff" : "#b88af0");
                }
                if ((time * .8 + p.wob) % 2 < .2) M.hR(cx - 6, cy - 7, 1, 1, "#ffffff");
                break;
            }
            case "oshard": M.dSnF(oshard(p.v & 1), x, y + ((p.v & 1) == 1 ? 8 : 9), p.v > 1); break;
            default: break;
        }
    }

    // ------------------------------------------------------------ L5 demon statue in a lava ring (web sprDStatue / sprDStatueG / sprDRing)

    private static final String[] DKS0 = {"#100d12", "#221c25", "#342c37", "#4a414e", "#6a6070"}, DKD = {"#07050a", "#120e14", "#1c171f", "#2c2430", "#4a3e4e"};
    private static final String DK_CR = "#5a1a10", DK_EY = "#7a1a0c";
    private static final String[] LAVAF = {"#fff0a0", "#ffc040", "#ff8a20", "#e85c1a", "#cc421a", "#b8341a", "#c03a1a", "#d4481a"};

    /** the crouching winged demon (web dmBody, no pedestal); glow pixels go to G as {x, y, kind} */
    private static void dmBody(WallDeco.SP P, String[] D, java.util.List<int[]> G) {
        java.util.function.IntUnaryOperator I = v -> v;
        class B {
            void p(double x, double y, String c) { P.p(x, y, c); }
            void r(int x, int y, int w, int h, String c) { for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) P.p(x + i, y + j, c); }
            void ln(double a, double b, double c, double d, String col) {
                double n = Math.max(Math.abs(c - a), Math.abs(d - b));
                if (n == 0) n = 1;
                for (int i = 0; i <= n; i++) P.p(Math.round(a + (c - a) * i / n), Math.round(b + (d - b) * i / n), col);
            }
            void gl(int x, int y, String c, boolean e) { P.p(x, y, c); if (G != null) G.add(new int[]{x, y, e ? 2 : 1}); }
        }
        B b = new B();
        int[] top = {5, 3, 2, 3, 4, 5, 6, 7, 9}, bot = {13, 16, 14, 18, 16, 19, 18, 17, 16};
        for (int m = 0; m < 2; m++) {
            final int mm = m;
            java.util.function.IntUnaryOperator X = x -> mm == 1 ? 23 - x : x;
            for (int x = 0; x < 9; x++) for (int y = top[x]; y <= bot[x]; y++) b.p(X.applyAsInt(x), y, (y == bot[x] || (x == 0 && y > top[x])) ? D[0] : D[1]);
            b.ln(X.applyAsInt(8), 9, X.applyAsInt(2), 2, D[3]); b.ln(X.applyAsInt(8), 10, X.applyAsInt(3), 4, D[2]); b.p(X.applyAsInt(2), 1, D[4]); b.p(X.applyAsInt(1), 0, D[4]); b.p(X.applyAsInt(3), 1, D[3]);
            for (int[] e : new int[][]{{0, 12}, {3, 17}, {5, 18}}) b.ln(X.applyAsInt(2), 3, X.applyAsInt(e[0]), e[1], D[2]);
            b.p(X.applyAsInt(2), 2, D[4]);
        }
        b.ln(12, 19, 17, 25, D[2]); b.ln(17, 25, 20, 24, D[2]); b.p(21, 23, D[3]); b.p(20, 23, D[3]);
        for (int m = 0; m < 2; m++) {
            final int mm = m;
            java.util.function.IntUnaryOperator X = x -> mm == 1 ? 23 - x : x;
            b.r(X.applyAsInt(m == 1 ? 10 : 7), 19, 4, 3, D[2]); b.ln(X.applyAsInt(7), 19, X.applyAsInt(6), 21, D[3]); b.r(X.applyAsInt(m == 1 ? 8 : 7), 22, 2, 3, D[2]); b.p(X.applyAsInt(7), 22, D[3]);
            b.r(X.applyAsInt(m == 1 ? 10 : 6), 25, 5, 3, D[2]); b.p(X.applyAsInt(6), 27, D[0]); b.p(X.applyAsInt(8), 27, D[0]); b.p(X.applyAsInt(10), 27, D[0]); b.p(X.applyAsInt(6), 25, D[3]); b.p(X.applyAsInt(7), 25, D[3]);
            b.p(X.applyAsInt(5), 27, D[3]); b.p(X.applyAsInt(7), 27, D[3]); b.p(X.applyAsInt(9), 27, D[3]);
        }
        b.r(7, 11, 10, 6, D[2]); b.r(8, 17, 8, 2, D[2]); b.r(9, 19, 6, 1, D[1]);
        b.ln(7, 11, 7, 16, D[3]); b.ln(16, 11, 16, 16, D[1]); b.r(8, 11, 8, 1, D[3]); b.p(7, 11, D[4]); b.p(16, 11, D[3]);
        b.ln(12, 13, 12, 18, D[1]);
        for (int y : new int[]{15, 17}) b.ln(9, y, 14, y, D[1]);
        b.p(9, 13, D[3]); b.p(10, 12, D[3]); b.p(13, 12, D[3]);
        b.r(9, 4, 6, 7, D[2]); b.r(10, 3, 4, 1, D[2]); b.r(10, 10, 4, 1, D[1]); b.r(10, 11, 4, 1, D[2]);
        for (int m = 0; m < 2; m++) {
            final int mm = m;
            java.util.function.IntUnaryOperator X = x -> mm == 1 ? 23 - x : x;
            b.p(X.applyAsInt(8), 4, D[3]); b.p(X.applyAsInt(7), 3, D[3]); b.p(X.applyAsInt(6), 2, D[3]); b.p(X.applyAsInt(6), 1, D[4]); b.p(X.applyAsInt(5), 0, D[4]); b.p(X.applyAsInt(8), 6, D[2]); b.p(X.applyAsInt(7), 5, D[3]);
        }
        b.r(9, 6, 6, 1, D[3]); b.p(9, 5, D[3]); b.p(10, 3, D[4]); b.p(11, 3, D[3]); b.ln(9, 4, 9, 9, D[3]);
        b.gl(10, 7, DK_EY, true); b.gl(13, 7, DK_EY, true); b.p(11, 7, D[1]); b.p(12, 7, D[1]);
        b.r(11, 8, 2, 1, D[1]); b.r(10, 9, 4, 1, D[0]); b.p(10, 10, D[4]); b.p(13, 10, D[4]);
        for (int[] q : new int[][]{{11, 12}, {12, 13}, {12, 14}, {11, 15}, {15, 20}, {14, 21}, {13, 4}}) b.gl(q[0], q[1], DK_CR, false);
    }

    static BufferedImage dstatue() {
        return SPR.computeIfAbsent("dstatue", k -> {
            String[] S = DKD;
            WallDeco.SP P = new WallDeco.SP(24, 34);
            P.ln(8, 12, 6, 19, S[1]); P.ln(15, 12, 17, 19, S[1]);
            P.e(12, 30.5, 10.5, 3.2, "#2a2022"); P.e(12, 29.5, 10, 2.6, "#3e3234"); P.e(12, 29.2, 8, 1.6, "#4a3c3e"); P.r(2, 30, 21, 3, "#241c1e"); P.e(12, 32.6, 10.5, 1.6, "#1a1214");
            dmBody(P, S, null);
            for (int m = 0; m < 2; m++) {
                final int mm = m;
                java.util.function.IntUnaryOperator X = x -> mm == 1 ? 23 - x : x;
                P.ln(X.applyAsInt(7), 12, X.applyAsInt(5), 18, S[3]); P.ln(X.applyAsInt(8), 13, X.applyAsInt(6), 19, S[2]); P.p(X.applyAsInt(5), 19, S[3]); P.p(X.applyAsInt(4), 20, S[4]); P.p(X.applyAsInt(6), 20, S[4]);
            }
            for (int x : new int[]{5, 9, 15, 19}) P.p(x, 31, "#5a140c");
            java.util.Set<Integer> dk = new java.util.HashSet<>();
            for (String c : DKD) dk.add(Util.c(c) & 0xFFFFFF);
            for (int y = 8; y < 28; y++) for (int x = 0; x < 24; x++) {
                int c = P.s.g(x, y);
                if (c != 0 && dk.contains(c & 0xFFFFFF) && !P.g(x, y + 1)) P.p(x, y, y > 20 ? "#7a2412" : "#4a160c");
            }
            return P.img("#050304");
        });
    }

    static BufferedImage dstatueG() {
        return SPR.computeIfAbsent("dstatueG", k -> {
            java.util.List<int[]> G = new java.util.ArrayList<>();
            dmBody(new WallDeco.SP(24, 34), DKS0, G);
            BufferedImage im = new BufferedImage(26, 36, BufferedImage.TYPE_INT_ARGB);
            for (int[] q : G) im.setRGB(q[0] + 1, q[1] + 1, Util.c((q[0] == 10 || q[0] == 13) && q[1] == 7 ? "#ff3a1a" : "#ff6a20"));
            for (int x : new int[]{5, 9, 15, 19}) im.setRGB(x + 1, 32, Util.c("#ff5a20"));
            return Pix.managed(im);
        });
    }

    /** the lava ring on the floor: 6 frames, the molten band slowly turns and bubbles */
    static BufferedImage dring(int f) {
        return SPR.computeIfAbsent("dring" + f, k -> {
            double RX = 17, RY = 7.2, IN = .68, cx = 18.5, cy = 8.5;
            WallDeco.SP P = new WallDeco.SP(38, 18);
            for (int y = 0; y < 18; y++) for (int x = 0; x < 38; x++) {
                double u = (x + .5 - cx) / RX, v = (y + .5 - cy) / RY, d = Math.hypot(u, v);
                if (d > 1.08) continue;
                if (d > 1 || d < IN - .1) { if (d > 1 || d > IN - .22) P.p(x, y, d > 1 ? "#1a0c08" : "#2a140e"); continue; }
                double ang = Math.atan2(v, u), band = (d - IN) / (1 - IN);
                int kk = (int) ((((long) Math.floor(ang * 4 + f * 1.05 + Math.sin(ang * 3 + f) * .6) % 8) + 8) % 8);
                String col = LAVAF[(kk + (band < .25 || band > .8 ? 3 : 0)) % 8];
                if (band < .12 || band > .9) col = "#8a2410";
                P.p(x, y, col);
            }
            Clusters.R R = Clusters.mkRng(77 + f * 13);
            for (int i = 0; i < 4; i++) {
                double a = R.n() * 6.283, rr = (IN + 1) / 2, x = cx + Math.cos(a) * RX * rr, y = cy + Math.sin(a) * RY * rr;
                if ((i + f) % 3 == 0) { P.p(x, y, "#fff0a0"); P.p(x + 1, y, "#ffc040"); }
                else if ((i + f) % 3 == 1) { P.p(x - 1, y, "#ffd060"); P.p(x + 1, y, "#ffd060"); P.p(x, y - 1, "#fff0a0"); }
            }
            for (int i = 0; i < 8; i++) {
                double a = i / 8.0 * 6.283 + .2;
                P.p(cx + Math.cos(a) * RX * (IN - .16), cy + Math.sin(a) * RY * (IN - .16), "#5a1a10");
            }
            return P.img(null);
        });
    }

    /** web drawDRing: under the props */
    static void drawRing(MapRenderer M, GameMap gm, Prop p, double time) {
        M.dSn(dring((int) (Math.floor(time * 6 + p.wob * 3) % 6)), p.x, p.y + 23);
        if (Math.random() < .025) gm.burst(p.x + Math.random() * 52 - 26, p.y + Math.random() * 10, new String[]{"#ff8a20", "#ffd060"}, 1, 40, .5);
    }

    /** web drawDStatue: the statue, and its glowing eyes and cracks pulsing */
    static void drawStatue(MapRenderer M, Prop p, double x, double time) {
        M.dSn(dstatue(), x, p.y + 8);
        double a = .55 + .3 * Math.sin(time * 2.4 + p.wob) + .15 * Math.sin(time * 7.1);
        M.bA(Math.max(.2, a));
        M.dSn(dstatueG(), x, p.y + 8);
        M.bA(1);
    }
}
