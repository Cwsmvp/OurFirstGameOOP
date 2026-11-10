package map;

import java.util.ArrayList;
import java.util.List;

/** The art of each mid-room cover style, ported from the web prototype (one method per style). */
final class ClusterArt {
    private ClusterArt() {
    }

    static final int CM = Clusters.CM;

    static int ri(Clusters.R R, int n) { return (int) (R.n() * n); }

    /** Styles not ported yet: no image, the renderer keeps the plain tiles. */
    static void fallback(Clusters C, Clusters.Cl c) {
    }

    // ---- L1: free-standing old tombstones on graveyard soil, grave mounds, an occasional altar
    static void tombs(Clusters C, Clusters.Cl c) {
        Clusters.Buf B = C.new Buf(c);
        Clusters.R R = Clusters.mkRng(c.seed);
        Clusters.nbSpecks(B, c, new String[]{"#3a2e1e", "#2a2216", "#4a4a2a", "#5a5448"}, 16);
        String[] ST = {"#6e6a60", "#4a463e", "#948e80", "#1a1612", "#2e2a24"};
        class O { double x, y, w, h; int v, tilt; boolean m, mound, alt; }
        List<O> objs = new ArrayList<>();
        for (int[] p : Clusters.nbGrid(B, R, 10, 11, 7)) {
            O o = new O();
            o.x = p[0]; o.y = p[1]; o.w = 8 + ri(R, 3); o.h = 14 + ri(R, 10); o.v = ri(R, 5); o.m = R.n() < .45; o.tilt = ri(R, 3) - 1; o.mound = R.n() < .55;
            objs.add(o);
        }
        if (c.tiles.size() >= 4 && R.n() < .6 && objs.size() > 2) {
            List<O> fr = new ArrayList<>();
            for (O o : objs) if (o.y > B.H - 12) fr.add(o);
            if (!fr.isEmpty()) { O o = fr.get(ri(R, fr.size())); o.alt = true; o.w = 16 + ri(R, 4); }
        }
        if (objs.isEmpty()) {
            int[] m = C.centre(c);
            O o = new O(); o.x = m[0]; o.y = Math.min(B.H - 1, m[1] + 6); o.w = 10; o.h = 20; o.m = true; o.mound = true;
            objs.add(o);
        }
        objs.sort((a, b) -> Double.compare(a.y, b.y));
        for (O o : objs) Clusters.nbShadow(B, o.x, o.y, o.w / 2 + 4);
        for (O o : objs) {
            if (o.alt) {
                int x0 = (int) Math.round(o.x - o.w / 2), y = (int) o.y, ow = (int) o.w;
                for (int yy = y - 9; yy <= y; yy++) for (int xx = x0; xx < x0 + ow; xx++) {
                    boolean leg = yy > y - 5;
                    if (leg && !(xx < x0 + 3 || xx >= x0 + ow - 3 || (xx > x0 + ow / 2.0 - 2 && xx < x0 + ow / 2.0 + 1))) continue;
                    B.put(xx, yy, yy == y - 9 ? ST[2] : yy < y - 6 ? ST[0] : ST[1]);
                }
                for (int xx = x0 - 1; xx <= x0 + ow; xx++) B.put(xx, y - 10, ST[3]);
                for (int yy = y - 10; yy <= y; yy++) { B.put(x0 - 1, yy, ST[3]); B.put(x0 + ow, yy, ST[3]); }
                for (int xx = x0 + 2; xx < x0 + ow - 2; xx++) { B.put(xx, y - 8, "#6a1a1a"); B.put(xx, y - 7, xx % 3 != 0 ? "#6a1a1a" : "#c9a55a"); }
                int mid = (int) (x0 + ow / 2.0);
                for (int yy = y - 7; yy <= y - 4; yy++) { B.put(mid, yy, "#6a1a1a"); B.put(mid + 1, yy, "#5a1212"); }
                for (int cx : new int[]{x0 + 2, x0 + ow - 3}) {
                    for (int k = 1; k <= 3; k++) B.put(cx, y - 9 - k, "#e8dcc0");
                    B.put(cx, y - 13, "#ffd060"); B.put(cx, y - 14, "#fff0a0");
                }
                int sx = x0 + (ow >> 1) - 2;
                int[][] sk = {{0, -11}, {1, -11}, {2, -11}, {0, -12}, {1, -12}, {2, -12}};
                for (int i = 0; i < sk.length; i++) B.put(sx + sk[i][0], y + sk[i][1], i == 4 ? "#140a06" : "#d8d0b8");
                continue;
            }
            final double h = Math.min(o.h, o.y + CM - 2), hw = o.w / 2;
            final O oo = o;
            java.util.function.DoubleUnaryOperator shf = t -> Math.round(oo.tilt * t / h * 1.5);
            for (int t = 0; t <= h; t++) {
                double yy = o.y - t, w;
                if (o.v == 0) { double a = h - hw * 1.6; w = t < a ? hw : hw * Math.max(0, 1 - (t - a) / (hw * 1.6)) * 1.05; }
                else if (o.v == 1) { w = t > h - hw * 1.1 ? hw * Math.sqrt(Math.max(0, 1 - Math.pow((t - (h - hw * 1.1)) / (hw * 1.1), 2))) : hw; }
                else if (o.v == 2) { w = (t > h * .55 && t < h * .75) ? hw + 2 : (t >= h * .75 || t > h * .3) ? Math.max(1, hw * .45) : hw; }
                else if (o.v == 3) { w = hw * (1 - t / h * .55); if (t > h - 2) w = 1; }
                else { w = hw; if (t > h * .7 && (Math.abs(t * 1.7 - h)) % 3 < 1.2) w = hw * .6; }
                if (t < 2) w += .8;
                for (int dx = -(int) Math.ceil(w); dx <= Math.ceil(w); dx++) {
                    if (Math.abs(dx) > w + .2) continue;
                    boolean edge = Math.abs(dx) > w - 1 || t == (int) h;
                    B.put(o.x + dx + shf.applyAsDouble(t), yy, edge ? ST[3] : dx < -w * .35 ? ST[2] : dx > w * .4 ? ST[1] : ST[0]);
                }
            }
            if (o.v != 2 && h > 11) {
                double tx = o.x + shf.applyAsDouble(h - 6);
                for (int[] d : new int[][]{{0, 5}, {0, 6}, {-1, 6}, {1, 6}, {0, 7}}) B.put(tx + d[0], o.y - h + d[1], ST[4]);
                for (int xx = -2; xx <= 2; xx += 2) B.put(o.x + xx + shf.applyAsDouble(4), o.y - 4, ST[4]);
            }
            if (R.n() < .3) {
                double x = o.x + shf.applyAsDouble(h * .6) + ri(R, 3) - 1;
                for (double t = Math.round(h * .7); t > h * .35; t--) { B.put(x, o.y - t, ST[3]); if (R.n() < .4) x += R.n() < .5 ? 1 : -1; }
            }
            if (o.m) for (int i = 0; i < 5; i++) B.put(o.x - hw + 1 + R.n() * (o.w - 2), o.y - ri(R, 5), R.n() < .5 ? "#4a5a2a" : "#5a6a3a");
            if (o.mound) {
                double rx = hw + 2;
                for (int dy = -2; dy <= 2; dy++) for (int dx = -(int) Math.ceil(rx); dx <= Math.ceil(rx); dx++) {
                    double d = Math.pow(dx / rx, 2) + Math.pow(dy / 2.4, 2);
                    if (d > 1) continue;
                    B.put(o.x + dx, o.y + 3 + dy, d > .7 ? "#1e140a" : dy < 0 ? "#5a4028" : "#3e2c1a");
                }
                for (int i = 0; i < 3; i++) if (R.n() < .6) B.put(o.x - rx + 2 + R.n() * (2 * rx - 4), o.y + 1 + ri(R, 2), "#5a6a2a");
            }
        }
        bones(B, R, c.tiles.size() * 2, true);
        Clusters.silOutline(B, Clusters.U("#100a06"));
        c.cv = B.image();
    }

    /** bones, a skull and candle stubs scattered between the graves */
    private static void bones(Clusters.Buf B, Clusters.R R, int n, boolean rich) {
        for (int i = 0; i < n; i++) {
            int x = ri(R, B.W), y = ri(R, B.H) + 3;
            if (!B.F(x, Math.min(B.H - 1, y))) continue;
            double k = rich ? R.n() : 0;
            if (k < .35) { B.put(x, y, "#d8d0b8"); B.put(x + 1, y, "#d8d0b8"); B.put(x + 2, y, "#d8d0b8"); if (rich) B.put(x, y - 1, "#c8c0a8"); B.put(x + 2, y + 1, "#c8c0a8"); }
            else if (k < .5) {
                int[][] s = {{0, 0}, {1, 0}, {2, 0}, {0, 1}, {1, 1}, {2, 1}, {1, 2}};
                for (int j = 0; j < s.length; j++) B.put(x + s[j][0], y + s[j][1], j == 4 ? "#140a06" : j == 6 ? "#b8b098" : "#d8d0b8");
            } else if (k < .62) {
                for (int dx : new int[]{0, 2}) { int hh = 2 + ri(R, 2); for (int t = 0; t < hh; t++) B.put(x + dx, y - t, "#e8dcc0"); B.put(x + dx, y - hh, "#ffd060"); }
            }
        }
    }

    // ---- L1: iron-bound coffins standing on the crypt soil, a few lying down, chains, candles, bones
    static void coffins(Clusters C, Clusters.Cl c) {
        Clusters.Buf B = C.new Buf(c);
        Clusters.R R = Clusters.mkRng(c.seed);
        Clusters.nbSpecks(B, c, new String[]{"#2a2018", "#221a12", "#3a3026", "#6a6458"}, 15);
        String W8 = "#140c08";
        String[] WD = {"#6e4a2c", "#54361e", "#3e2614", "#2c1a0e"}, IR = {"#3a3a44", "#6a6a74", "#9a9aa4"};
        class O { boolean lie, open, cross; double x, y, l, w, h; int lean; }
        List<O> objs = new ArrayList<>();
        for (int[] p : Clusters.nbGrid(B, R, 11, 12, 8)) {
            O o = new O();
            if (R.n() < .16 && p[1] > B.H - 10) { o.lie = true; o.x = p[0] - 9; o.y = p[1]; o.l = 17 + ri(R, 4); }
            else { o.x = p[0]; o.y = p[1]; o.w = 10 + ri(R, 3); o.h = 20 + ri(R, 7); o.open = R.n() < .25; o.cross = R.n() < .55; o.lean = ri(R, 3) - 1; }
            objs.add(o);
        }
        boolean any = false;
        for (O o : objs) if (!o.lie) any = true;
        if (!any) { int[] m = C.centre(c); O o = new O(); o.x = m[0]; o.y = Math.min(B.H - 1, m[1] + 6); o.w = 11; o.h = 24; o.cross = true; objs.add(o); }
        objs.sort((a, b) -> Double.compare(a.y, b.y));
        for (O o : objs) Clusters.nbShadow(B, o.lie ? o.x + o.l / 2 : o.x, o.y, o.lie ? o.l / 2 + 3 : o.w / 2 + 4);
        for (O o : objs) {
            if (o.lie) {
                double y0 = o.y - 6;
                for (int t = 0; t < o.l; t++) {
                    double u = t / o.l, w = u < .28 ? 2.2 + u / .28 * 1.8 : 4 - (u - .28) / .72 * 1.4;
                    for (int dy = -(int) Math.ceil(w); dy <= Math.ceil(w); dy++) {
                        if (Math.abs(dy) > w) continue;
                        boolean ed = Math.abs(dy) > w - 1 || t == 0 || t == (int) o.l - 1;
                        B.put(o.x + t, y0 + dy, ed ? W8 : dy < -w * .3 ? WD[0] : dy > w * .4 ? WD[2] : WD[1]);
                    }
                    int fw = (int) Math.ceil(w);
                    for (int k = 1; k <= 3; k++) B.put(o.x + t, y0 + fw + k, k == 3 || t == 0 || t == (int) o.l - 1 ? W8 : WD[3]);
                }
                for (double u : new double[]{.15, .5, .82}) { int t = (int) (o.l * u); for (int dy = -3; dy <= 3; dy++) B.put(o.x + t, y0 + dy, IR[0]); B.put(o.x + t, y0 - 3, IR[2]); }
                double hx = o.x + ((int) o.l >> 1);
                for (int[] d : new int[][]{{0, 0}, {-1, 0}, {1, 0}, {0, -1}, {0, 1}}) B.put(hx + d[0], y0 + d[1], "#c9a55a");
                continue;
            }
            final double h = Math.min(o.h, o.y + CM - 2), hw = o.w / 2, sh = h * .72;
            java.util.function.DoubleUnaryOperator wAt = t -> t < sh ? hw * (.62 + .38 * t / sh) : hw * (1 - .32 * (t - sh) / (h - sh));
            for (int t = 0; t <= h; t++) {
                double w = wAt.applyAsDouble(t), cx = o.x + Math.round(o.lean * t / h * 1.5), yy = o.y - t;
                for (int dx = -(int) Math.ceil(w); dx <= Math.ceil(w); dx++) {
                    if (Math.abs(dx) > w + .2) continue;
                    boolean ed = Math.abs(dx) > w - 1 || t == (int) h || t == 0;
                    String col = ed ? W8 : dx < -w * .4 ? WD[0] : dx > w * .45 ? WD[2] : (Math.floorMod(dx + (int) o.x, 3) == 0 ? WD[2] : WD[1]);
                    if (o.open && !ed && Math.abs(dx) < w - 1.6 && t > 2 && t < h - 2) col = dx > w * .2 ? "#080404" : "#140a08";
                    B.put(cx + dx, yy, col);
                }
            }
            if (o.open) {
                double cx = o.x + o.lean;
                for (double t = Math.round(h * .35); t < h * .5; t++) B.put(cx - 1, o.y - t, "#d8d0b8");
                B.put(cx - 2, o.y - Math.round(h * .5), "#d8d0b8"); B.put(cx, o.y - Math.round(h * .5), "#d8d0b8");
                for (int t = 0; t <= h - 2; t++) {
                    double w = wAt.applyAsDouble(t) * .9, xx = o.x + Math.round(w) + 2 + Math.round(t / h * 2);
                    B.put(xx, o.y - t, t % 4 == 0 ? WD[3] : WD[1]); B.put(xx + 1, o.y - t, W8);
                }
            } else {
                for (double u : new double[]{.18, .55, .86}) {
                    double t = Math.round(h * u), w = wAt.applyAsDouble(t), cx = o.x + Math.round(o.lean * t / h * 1.5);
                    for (double dx = -Math.floor(w) + 1; dx < w - .5; dx++) { B.put(cx + dx, o.y - t, IR[0]); B.put(cx + dx, o.y - t - 1, dx < 0 ? IR[1] : IR[0]); }
                    B.put(cx - Math.floor(w) + 1, o.y - t, IR[2]); B.put(cx + Math.ceil(w) - 2, o.y - t, IR[2]);
                }
                if (o.cross) {
                    double cx = o.x + Math.round(o.lean * .6);
                    String col = R.n() < .5 ? "#c9a55a" : "#8a8a94";
                    for (double t = Math.round(h * .3); t <= Math.round(h * .78); t++) B.put(cx, o.y - t, col);
                    for (int dx = -2; dx <= 2; dx++) B.put(cx + dx, o.y - Math.round(h * .66), col);
                }
            }
            if (R.n() < .3) {
                double cx = o.x + (R.n() < .5 ? -1 : 1) * Math.round(hw);
                long t0 = Math.round(h * .6);
                for (int k = 0; k < t0 - 2; k++) B.put(cx + (k % 2), o.y - t0 + k, k % 2 == 1 ? IR[0] : IR[1]);
            }
            if (R.n() < .35) {
                double cx = o.x + (R.n() < .5 ? -hw - 2 : hw + 2);
                for (int t = 0; t < 3; t++) B.put(cx, o.y + 1 - t, "#e8dcc0");
                B.put(cx, o.y - 2, "#ffd060"); B.put(cx, o.y - 3, "#fff0a0");
            }
        }
        bones(B, R, c.tiles.size(), false);
        Clusters.silOutline(B, Clusters.U("#0c080a"));
        c.cv = B.image();
    }
    static int sd(Clusters.Cl c, int m) { return (int) (c.seed % m); }

    // ---- L5: a dense thicket of sharp black obsidian crystals on scorched gravel, glowing fissures
    static void obsidian(Clusters C, Clusters.Cl c) {
        Clusters.Buf B = C.new Buf(c);
        Clusters.R R = Clusters.mkRng(c.seed);
        for (int y = -4; y < B.H + 3; y++) for (int x = -4; x < B.W + 4; x++) {
            if (B.F(x, y)) { long n = Clusters.H2(x + sd(c, 37), y * 3) % 9; B.set(x, y, Clusters.U(n < 3 ? "#140a0a" : n < 6 ? "#1c1010" : n == 8 ? "#2e1a14" : "#180c0c")); continue; }
            int d = 9;
            for (int r = 1; r <= 3 && d == 9; r++) if (B.near(x, y, r)) d = r;
            if (d == 9) continue;
            if (Clusters.H2(x * 7 + sd(c, 13), y * 5) % 4 < d) continue;
            long n = Clusters.H2(x, y + sd(c, 29)) % 7;
            B.set(x, y, Clusters.U(n < 2 ? "#120808" : n < 5 ? "#1a0e0c" : "#26140e"));
        }
        Clusters.footShadow(B);
        int[] m = C.centre(c);
        double mx = m[0], my = m[1];
        List<double[]> veins = new ArrayList<>();
        class O { double x, y, a, L, w; boolean hot, seam; }
        List<O> cr = new ArrayList<>();
        java.util.function.BiConsumer<int[], Boolean> add = (p, big) -> {
            double x = p[0], y = p[1];
            double d = Math.min(1, Math.hypot(x - mx, y - my) / Math.max(18, Math.max(B.W, B.H) * .5));
            double Ln = big ? (20 + R.n() * 12) * (1.2 - .45 * d) : (8 + R.n() * 7);
            double a = Math.max(-.8, Math.min(.8, (x - mx) / Math.max(24, B.W * .5) * .7 + (R.n() - .5) * .45));
            Ln = Math.min(Ln, (y + CM - 2) / Math.max(.35, Math.cos(a)));
            if (y > B.H - 6) Ln *= .75;
            O o = new O(); o.x = x; o.y = y; o.a = a; o.L = Math.max(6, Ln);
            o.w = big ? 7 + R.n() * 3 + (1 - d) * 3 : 4 + R.n() * 2;
            o.hot = R.n() < (big ? .35 : .12); o.seam = big && R.n() < .3;
            cr.add(o);
        };
        for (int y = 4; y < B.H; y += 10) for (int x = 4 + ((y / 10) % 2) * 5; x < B.W; x += 10) { int X = x + ri(R, 5) - 2, Y = y + ri(R, 5) - 2; if (B.F(X, Y)) add.accept(new int[]{X, Y}, true); }
        for (int y = 2; y < B.H; y += 6) for (int x = 2 + ((y / 6) % 2) * 3; x < B.W; x += 7) { int X = x + ri(R, 3) - 1, Y = y + ri(R, 3) - 1; if (B.F(X, Y) && R.n() < .55) add.accept(new int[]{X, Y}, false); }
        cr.sort((p, q) -> Double.compare(p.y, q.y));
        for (O o : cr) {
            double dx = Math.sin(o.a), dy = -Math.cos(o.a), px = Math.cos(o.a), py = Math.sin(o.a), hw0 = o.w / 2, b1 = o.L * .28;
            for (double t = 0; t <= o.L; t += .5) {
                double hw = t < b1 ? hw0 * (.8 + .2 * t / b1) : hw0 * (o.L - t) / (o.L - b1);
                for (double s = -hw; s <= hw + .01; s += .5) {
                    int X = (int) Math.round(o.x + dx * t + px * s), Y = (int) Math.round(o.y + dy * t + py * s);
                    boolean edge = hw - Math.abs(s) < .75;
                    double up = t / o.L;
                    String col;
                    if (edge) col = s < 0 ? (up > .55 ? "#7a6c7e" : "#3a2e3c") : (o.hot && up < .5 ? (up < .2 ? "#ff7a2a" : "#c8301a") : "#0a0406");
                    else if (Math.abs(s) < .5 && up > .15) col = up > .7 ? "#5a4c5e" : "#30263a";
                    else if (s < 0) col = up > .55 ? "#2a2230" : "#1e1824";
                    else col = t < 2.5 && o.hot ? "#4a120c" : up > .6 ? "#1a1016" : "#110a0e";
                    B.put(X, Y, col);
                }
                if (o.seam && t > 1.5 && t < o.L * .45) veins.add(new double[]{Math.round(o.x + dx * t + px * .6), Math.round(o.y + dy * t + py * .6), t * 1.4});
            }
        }
        Clusters.silOutline(B, Clusters.U("#050203"));
        fissures(B, R, c, veins);
        glowsFrom(c, veins, mx, my, 16);
        c.anim = Clusters.lavaAnim(B, veins);
        c.cv = B.image();
    }

    private static void fissures(Clusters.Buf B, Clusters.R R, Clusters.Cl c, List<double[]> veins) {
        for (int i = 0; i < Math.max(2, c.tiles.size() / 2.0); i++) {
            int x = ri(R, B.W), y = B.H - 1 - ri(R, 8);
            for (int s = 0; s < 8 + R.n() * 8; s++) {
                int k = (y + CM) * B.w + x + CM;
                if (k >= 0 && k < B.mask.length && B.mask[k] == 0) veins.add(new double[]{x, y, s});
                x += R.n() < .6 ? (R.n() < .5 ? 1 : -1) : 0;
                y += R.n() < .5 ? 1 : 0;
                if (y > B.H + 2) break;
            }
        }
    }

    private static void glowsFrom(Clusters.Cl c, List<double[]> pts, double mx, double my, int every) {
        int n = 0;
        for (double[] v : pts) if (n++ % every == 0) c.glows.add(new double[]{c.x0 * 32 + v[0] * 2, c.y0 * 32 + v[1] * 2});
        if (c.glows.isEmpty()) c.glows.add(new double[]{c.x0 * 32 + mx * 2, c.y0 * 32 + my * 2});
    }

    // ---- L5: a rugged pile of black basalt boulders split by glowing lava cracks
    static void lava(Clusters C, Clusters.Cl c) {
        Clusters.Buf B = C.new Buf(c);
        Clusters.R R = Clusters.mkRng(c.seed);
        byte[] rk = new byte[B.w * B.h];
        Clusters.nbSpecks(B, c, new String[]{"#140a0a", "#1c1010", "#2e1a14", "#5a1606"}, 17);
        String tint = new String[]{"#2a2226", "#262024", "#2c2422", "#221e24"}[ri(R, 4)];
        String[] S3 = {Clusters.sh(tint, -.25), tint, Clusters.sh(tint, .12), Clusters.sh(tint, .24)};
        String[] PAL = {"#0e0a0c", S3[0], S3[1], S3[2], S3[3]};
        class O { double x, y, rx, ry; int sd; boolean sp; }
        List<O> bs = new ArrayList<>();
        for (int[] p : Clusters.nbGrid(B, R, 10, 10, 6)) { O o = new O(); o.x = p[0] + ri(R, 3) - 1; o.y = p[1]; o.rx = 5 + R.n() * 3.5; o.ry = 5 + R.n() * 4; o.sd = ri(R, 9); o.sp = R.n() < .45; bs.add(o); }
        if (bs.isEmpty()) { int[] m = C.centre(c); O o = new O(); o.x = m[0]; o.y = Math.min(B.H - 1, m[1] + 6); o.rx = 8; o.ry = 8; o.sd = 1; o.sp = true; bs.add(o); }
        bs.sort((a, b) -> Double.compare(a.y, b.y));
        for (O o : bs) Clusters.nbShadow(B, o.x, o.y, o.rx + 3);
        for (O o : bs) {
            Clusters.Put pr = (x, y, col) -> {
                B.put(x, y, col);
                int k = (int) ((Math.round(y) + CM) * B.w + Math.round(x) + CM);
                if (k >= 0 && k < rk.length) rk[k] = (byte) (col.equals(PAL[0]) ? 0 : 1);
            };
            Clusters.nbRock(pr, o.x, o.y, o.rx, o.ry, PAL, o.sd);
            if (o.sp) {
                double top = o.y - 2 * o.ry + 1;
                int nk = 2 + ri(R, 2);
                for (int k = 0; k < nk; k++) {
                    double sx = o.x + ri(R, (int) o.rx) - (int) (o.rx / 2);
                    int hg = 3 + ri(R, 4);
                    for (int t = 1; t <= hg; t++) {
                        int hw = (int) Math.max(0, Math.round((hg - t) / 2.5));
                        for (int dx = -hw; dx <= hw; dx++) B.put(sx + dx, top + 1 - t, t == hg ? S3[3] : dx < 0 ? S3[2] : dx > 0 ? S3[0] : S3[1]);
                    }
                    B.put(sx, top - hg, PAL[0]);
                }
            }
        }
        // crack network inside the boulders, animated like flowing lava
        java.util.function.BiPredicate<Integer, Integer> inside = (x, y) -> {
            int k = (y + CM) * B.w + x + CM;
            return k > B.w && k < rk.length - B.w && rk[k] != 0 && rk[k - 1] != 0 && rk[k + 1] != 0 && rk[k - B.w] != 0 && rk[k + B.w] != 0;
        };
        java.util.LinkedHashMap<Integer, double[]> pts = new java.util.LinkedHashMap<>();
        double cap = Math.max(30, c.tiles.size() * 256 * .2);
        class Walk {
            void add(int x, int y, double d, double w) {
                if (!inside.test(x, y) || pts.size() > cap) return;
                int k = y * 4096 + x;
                double[] o = pts.get(k);
                if (o == null || o[0] > d) pts.put(k, new double[]{d, Math.max(w, o != null ? o[1] : 0), x, y});
            }
            void walk(int x, int y, double a, int len, double d, double w, double bp, int dep) {
                for (int i = 0; i < len; i++) {
                    a += (R.n() - .5) * .8;
                    int nx = (int) Math.round(x + Math.cos(a)), ny = (int) Math.round(y + Math.sin(a));
                    if (nx == x && ny == y) { double sg = Math.signum(Math.cos(a)); nx += sg != 0 ? (int) sg : 1; }
                    if (!inside.test(nx, ny)) { a += (R.n() < .5 ? 1 : -1) * 1.3; continue; }
                    x = nx; y = ny; d++;
                    add(x, y, d, w);
                    if (dep < 2 && R.n() < bp) walk(x, y, a + (R.n() < .5 ? 1 : -1) * (.6 + R.n() * .9), Math.max(3, (int) ((len - i) * .45)), d, 1, bp * .5, dep + 1);
                }
            }
        }
        Walk wk = new Walk();
        for (O o : bs) {
            int cx = (int) Math.round(o.x), cy = (int) Math.round(o.y - o.ry);
            if (!inside.test(cx, cy)) continue;
            wk.add(cx, cy, 0, 2);
            int n = 1 + ri(R, 3);
            for (int i = 0; i < n; i++) wk.walk(cx, cy, R.n() * 6.28, (int) (o.rx * 1.6 + R.n() * 6), 0, i == 0 ? 2 : 1, .15, 0);
        }
        for (double[] p : pts.values()) {
            int x = (int) p[2], y = (int) p[3];
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int kk = (y + d[1] + CM) * B.w + x + d[0] + CM;
                if (!pts.containsKey((y + d[1]) * 4096 + x + d[0]) && kk >= 0 && kk < rk.length && rk[kk] != 0) B.set(x + d[0], y + d[1], Clusters.U("#1a0806"));
            }
            B.set(x, y, Clusters.U("#5a1606"));
        }
        List<int[]> pools = new ArrayList<>();
        for (O o : bs) if (pools.size() < 2 && o.y > B.H - 8 && R.n() < .5) pools.add(new int[]{(int) Math.round(o.x + (R.n() < .5 ? -o.rx : o.rx) * .7), (int) o.y + 2, ri(R, 8)});
        Clusters.silOutline(B, Clusters.U("#0a0606"));
        c.anim = new java.awt.image.BufferedImage[8];
        for (int f = 0; f < 8; f++) {
            int[] b = new int[B.w * B.h];
            final int ff = f;
            java.util.function.BiConsumer<int[], Integer> p2 = (xy, col) -> { int X = xy[0] + CM, Y = xy[1] + CM; if (X >= 0 && Y >= 0 && X < B.w && Y < B.h) b[Y * B.w + X] = col; };
            for (double[] p : pts.values()) {
                int ph = Math.floorMod((int) Math.floor(p[0] * .5) - ff, 8);
                p2.accept(new int[]{(int) p[2], (int) p[3]}, Clusters.U(Clusters.LAVAF[Math.max(0, ph - (p[1] > 1 ? 1 : 0))]));
            }
            for (int[] q : pools) {
                int ph = Math.floorMod(q[2] + 2 - ff, 8);
                for (int dx = -2; dx <= 2; dx++) p2.accept(new int[]{q[0] + dx, q[1]}, Clusters.U(Math.abs(dx) == 2 ? "#a02a0a" : Clusters.LAVAF[(ph + Math.abs(dx) + 2) % 8]));
                for (int dx = -1; dx <= 1; dx++) p2.accept(new int[]{q[0] + dx, q[1] + 1}, Clusters.U("#c0401a"));
            }
            c.anim[f] = B.image(b);
        }
        int n = 0;
        for (double[] p : pts.values()) if (n++ % 22 == 0) c.glows.add(new double[]{c.x0 * 32 + p[2] * 2, c.y0 * 32 + p[3] * 2});
        for (int[] q : pools) c.glows.add(new double[]{c.x0 * 32 + q[0] * 2, c.y0 * 32 + q[1] * 2});
        c.cv = B.image();
    }
    // ---- L4: amethyst crystals bursting out of a heap of dark rocks
    static void crystal(Clusters C, Clusters.Cl c) {
        Clusters.Buf B = C.new Buf(c);
        Clusters.R R = Clusters.mkRng(c.seed);
        Clusters.nbSpecks(B, c, new String[]{"#2a2032", "#221a2a", "#3a2e46", "#6a3a9a"}, 17);
        String[] P = {"#120818", "#3a1a5a", "#6a3a9a", "#9a6ad0", "#d0a8ff", "#ffffff"}, RK = {"#0c0810", "#221a2a", "#2e2438", "#3e3248", "#54465e"};
        int[] m = C.centre(c);
        double mx = m[0], my = m[1], D = Math.max(16, Math.max(B.W, B.H) * .5);
        class Sh { double dx, w, h, lean; }
        class Q { double x, y, d; boolean rk; List<Sh> sh = new ArrayList<>(); }
        List<Q> cells = new ArrayList<>();
        for (int[] p : Clusters.nbGrid(B, R, 10, 10, 6)) {
            Q q = new Q();
            q.x = p[0]; q.y = p[1];
            q.d = Math.min(1, Math.hypot(p[0] - mx, p[1] - my) / D);
            q.rk = R.n() < .8;
            int n = 1 + ri(R, 3);
            for (int i = 0; i < n; i++) {
                Sh o = new Sh();
                o.dx = ri(R, 7) - 3; o.w = 4 + R.n() * 3 + (1 - q.d) * 3; o.h = (14 + R.n() * 12) * (1.35 - q.d * .55);
                o.lean = (R.n() - .5) * .5 + (p[0] - mx) / Math.max(30, B.W) * .6;
                q.sh.add(o);
            }
            cells.add(q);
        }
        if (cells.isEmpty()) { Q q = new Q(); q.x = m[0]; q.y = Math.min(B.H - 1, m[1] + 6); q.rk = true; Sh o = new Sh(); o.w = 7; o.h = 24; q.sh.add(o); cells.add(q); }
        cells.sort((a, b) -> Double.compare(a.y, b.y));
        for (Q q : cells) Clusters.nbShadow(B, q.x, q.y, 9);
        for (Q q : cells) {
            for (Sh o : q.sh) {
                double ox = q.x + o.dx, oy = q.y - 2, h = Math.min(o.h, oy + CM - 2), hw = o.w / 2, tipL = hw * 1.9;
                for (int t = 0; t <= h; t++) {
                    double cx = ox + o.lean * t, w = t < h - tipL ? hw : hw * (h - t) / tipL, yy = oy - t;
                    for (int dx = -(int) Math.ceil(w) - 1; dx <= Math.ceil(w) + 1; dx++) {
                        if (Math.abs(dx) > w + .5) continue;
                        double u = (dx + w) / (2 * w + .001);
                        B.put(cx + dx, yy, Math.abs(dx) > w - .6 ? P[0] : u < .18 ? P[4] : u < .42 ? P[3] : u < .62 ? P[2] : P[1]);
                    }
                }
                double tx = Math.round(ox + o.lean * (h - tipL * .5)), ty = Math.round(oy - h + tipL * .5);
                B.put(tx - 1, ty, P[5]);
                if (R.n() < .5) B.put(tx - 1, ty + 1, P[4]);
                if (R.n() < .3) c.glows.add(new double[]{c.x0 * 32 + ox * 2, c.y0 * 32 + (oy - h * .6) * 2});
            }
            if (q.rk) {
                Clusters.nbRock(B::put, q.x + ri(R, 3) - 1, q.y, 5 + R.n() * 3, 3.5 + R.n() * 1.5, RK, ri(R, 9));
                if (R.n() < .5) Clusters.nbRock(B::put, q.x + (R.n() < .5 ? -6 : 6), q.y + 1, 2.5 + R.n() * 1.5, 2 + R.n(), RK, ri(R, 9));
            }
        }
        for (int i = 0; i < c.tiles.size(); i++) {
            int x = ri(R, B.W), y = B.H - 1;
            while (y > 0 && !B.F(x, y)) y--;
            if (!B.F(x, y)) continue;
            int sx = x + ri(R, 3) - 1, sy = y + 3;
            for (int t = 0; t < 3; t++) { B.put(sx, sy - t, t == 2 ? P[4] : P[2]); B.put(sx + 1, sy - t, P[1]); }
        }
        Clusters.silOutline(B, Clusters.U("#08040c"));
        if (c.glows.isEmpty()) c.glows.add(new double[]{c.x0 * 32 + mx * 2, c.y0 * 32 + (my - 8) * 2});
        c.cv = B.image();
    }

    // ---- L4: dark-oak bookshelves joined with a big iron cauldron of bubbling purple brew, one block-all mass
    static void shelfCauldron(Clusters C, Clusters.Cl c) {
        Clusters.Buf B = C.new Buf(c);
        Clusters.R R = Clusters.mkRng(c.seed);
        int tw = B.tw, th = B.th;
        Clusters.groundPatch(B, c, new String[]{"#1a1420", "#1e1826", "#221a2a", "#18121c"}, 2);
        Clusters.footShadow(B);
        java.util.function.BiPredicate<Integer, Integer> has = (tx, ty) -> tx >= 0 && ty >= 0 && tx < tw && ty < th && C.id[(c.y0 + ty) * C.L.W + c.x0 + tx] == c.i;
        class Band { int a0, a1, b0, b1; }
        List<Band> bands = new ArrayList<>();
        java.util.Set<String> used = new java.util.HashSet<>();
        for (int a = 0; a < th; a++) {
            int b = 0;
            while (b < tw) {
                if (!has.test(b, a) || used.contains(a + "," + b)) { b++; continue; }
                int e = b;
                while (e + 1 < tw && has.test(e + 1, a) && !used.contains(a + "," + (e + 1))) e++;
                int a2 = a;
                if (a + 1 < th) {
                    boolean ok = true;
                    for (int q = b; q <= e; q++) if (!has.test(q, a + 1) || used.contains((a + 1) + "," + q)) ok = false;
                    if (ok) a2 = a + 1;
                }
                for (int aa = a; aa <= a2; aa++) for (int q = b; q <= e; q++) used.add(aa + "," + q);
                Band bd = new Band(); bd.a0 = a; bd.a1 = a2; bd.b0 = b; bd.b1 = e;
                bands.add(bd);
                b = e + 1;
            }
        }
        bands.sort((p, q) -> p.a1 - q.a1);
        String[] BOOK = {"#8a2a2a", "#2a4a7a", "#3a6a3a", "#7a5a2a", "#5a2a6a", "#a8843a", "#6a2a4a", "#2a5a5a", "#9a4a2a"};
        List<double[]> pots = new ArrayList<>();
        for (Band bd : bands) {
            int x0 = bd.b0 * 16, x1 = (bd.b1 + 1) * 16 - 1, yb = (bd.a1 + 1) * 16 - 1, H = Math.min((bd.a1 - bd.a0 + 1) * 16 + 12, yb + CM - 1), yt = yb - H + 1;
            for (int y = yt; y <= yb; y++) for (int x = x0; x <= x1; x++) B.put(x, y, "#140a10");
            for (int x = x0 - 1; x <= x1 + 1; x++) { B.put(x, yt, "#7a5030"); B.put(x, yt + 1, "#5a3820"); B.put(x, yt + 2, "#2e1a0e"); }
            for (int x = x0; x <= x1; x++) { B.put(x, yb, "#24140a"); B.put(x, yb - 1, "#3a2214"); }
            List<Integer> posts = new ArrayList<>();
            posts.add(x0); posts.add(x1 - 1);
            for (int x = x0 + 22 + ri(R, 4); x < x1 - 14; x += 20 + ri(R, 6)) posts.add(x);
            for (int px : posts) for (int y = yt + 3; y < yb - 1; y++) { B.put(px, y, "#6a4428"); B.put(px + 1, y, "#3a2214"); }
            for (int sy = yt + 3; sy < yb - 3; sy += 10) {
                int by = Math.min(yb - 3, sy + 9);
                for (int x = x0 + 1; x < x1; x++) { if (posts.contains(x) || posts.contains(x - 1)) continue; B.put(x, by, "#7a5030"); B.put(x, by + 1, "#4a2c18"); }
                int x = x0 + 2;
                while (x < x1 - 2) {
                    if (posts.contains(x) || posts.contains(x - 1)) { x++; continue; }
                    double r = R.n();
                    if (r < .08) { x += 2 + ri(R, 2); continue; }
                    if (r < .13) { B.put(x, by - 1, "#c8c0b0"); B.put(x, by - 2, "#c8c0b0"); B.put(x + 1, by - 1, "#e8e0d0"); B.put(x, by - 3, "#8a8a8a"); x += 3; continue; }
                    if (r < .18) { B.put(x, by - 1, "#7a3ab0"); B.put(x, by - 2, "#b060f0"); B.put(x, by - 3, "#e0a0ff"); B.put(x, by - 4, "#a8a0a0"); x += 2; continue; }
                    int w = R.n() < .3 ? 2 : 1, h = 4 + ri(R, 4);
                    String col = BOOK[ri(R, BOOK.length)];
                    boolean lean = R.n() < .1;
                    for (int i = 0; i < w; i++) for (int k = 1; k <= h; k++)
                        B.put(x + i + (lean && k > h / 2.0 ? 1 : 0), by - k, k == h ? "#e8dcc0" : (k == 2 && R.n() < .5 ? "#c8a050" : (i == 0 ? col : Clusters.mixHex(col, "#000000", .3))));
                    x += w;
                }
            }
            int wide = bd.b1 - bd.b0 + 1;
            if (wide >= 3 ? R.n() < .8 : R.n() < .5) {
                int rw = Math.min(14, Math.max(7, wide * 8 - 3));
                boolean left = R.n() < .5;
                double cx = wide >= 3 ? (left ? x0 + rw + 2 : x1 - rw - 2) : (x0 + x1) / 2.0, cy = yb - 9;
                for (int lx : new int[]{-rw + 3, 0, rw - 3}) for (int k = 0; k < 3; k++) B.put(cx + lx, yb - k + 1, "#121216");
                for (int y = -10; y <= 10; y++) for (int x = -rw; x <= rw; x++) {
                    double d = Math.pow((double) x / rw, 2) + Math.pow(y / 10.0, 2);
                    if (d > 1) continue;
                    B.put(cx + x, cy + y, d > .82 ? "#0e0e12" : (x < -rw * .35 && y < 0) ? "#4a4a56" : (x > rw * .3 || y > 4) ? "#18181e" : "#2a2a32");
                }
                for (int x = -rw - 1; x <= rw + 1; x++) for (int y = -3; y <= 3; y++) {
                    double d = Math.pow(x / (rw + 1.0), 2) + Math.pow(y / 3.0, 2);
                    if (d > 1) continue;
                    B.put(cx + x, cy - 9 + y, d > .55 ? (y < 0 ? "#6a6a76" : "#3a3a44") : (d > .3 ? "#5a2a8a" : (Clusters.H2(x + sd(c, 9), y) % 3 != 0 ? "#8a3ad0" : "#b860f0")));
                }
                for (int dx : new int[]{-rw + 2, rw - 4}) { int n = 3 + ri(R, 4); for (int k = 0; k < n; k++) B.put(cx + dx, cy - 5 + k, k % 2 == 1 ? "#6a2aa0" : "#8a3ad0"); }
                pots.add(new double[]{cx, cy - 9, rw});
                c.glows.add(new double[]{c.x0 * 32 + cx * 2, c.y0 * 32 + (cy - 9) * 2});
            }
            int nf = 1 + ri(R, 3);
            for (int i = 0; i < nf; i++) {
                int fx = x0 + 3 + ri(R, x1 - x0 - 8), fy = yb + 2 + ri(R, 3);
                String col = BOOK[ri(R, BOOK.length)];
                if (R.n() < .35) {
                    for (int k = 0; k < 5; k++) { B.put(fx + k, fy, "#e8dcc0"); B.put(fx + k, fy + 1, k == 2 ? "#8a7a60" : "#d8ccb0"); }
                    B.put(fx - 1, fy + 1, col); B.put(fx + 5, fy + 1, col);
                } else {
                    for (int k = 0; k < 5; k++) { B.put(fx + k, fy, col); B.put(fx + k, fy + 1, Clusters.mixHex(col, "#000000", .35)); }
                    B.put(fx + 4, fy, "#e8dcc0");
                }
            }
        }
        Clusters.silOutline(B, Clusters.U("#08040a"));
        c.anim = new java.awt.image.BufferedImage[8];
        for (int f = 0; f < 8; f++) {
            int[] b = new int[B.w * B.h];
            Clusters.Put p = (x, y, col) -> { int X = (int) Math.round(x) + CM, Y = (int) Math.round(y) + CM; if (X >= 0 && Y >= 0 && X < B.w && Y < B.h) b[Y * B.w + X] = Clusters.U(col); };
            for (double[] q : pots) {
                Clusters.R Rr = Clusters.mkRng(c.seed + f * 7L);
                for (int i = 0; i < 3; i++) {
                    double bx = q[0] + ((Rr.n() * 2 - 1) * (q[2] - 3));
                    int ph = (f + i * 3) % 8;
                    if (ph < 4) { p.p(bx, q[1] - ph * .4, "#e0a0ff"); if (ph > 1) { p.p(bx - 1, q[1] - ph * .4, "#c070f0"); p.p(bx + 1, q[1] - ph * .4, "#c070f0"); } }
                    else if (ph == 4) { p.p(bx - 1, q[1] - 2, "#f0d0ff"); p.p(bx + 1, q[1] - 2, "#f0d0ff"); }
                }
                for (int i = 0; i < 4; i++) {
                    double u = ((f / 8.0) + i / 4.0) % 1, vx = q[0] + Math.sin(u * 6 + i * 2) * 3 + (i - 1.5) * 3, vy = q[1] - 2 - u * 16;
                    if (u < .85) p.p(vx, vy, u < .4 ? "#c890f0" : "#8a60b0");
                }
            }
            c.anim[f] = B.image(b);
        }
        c.cv = B.image();
    }
    // ---- L2 / L3 rubble: piles of rounded stones of every size (L2 mossy with roots, L3 reef with corals)
    static final String[][][] RUB_ST = {null,
            {{"#14201a", "#3a5248", "#527064", "#6e8c7e", "#94b0a2"}, {"#161e14", "#40503a", "#5a6c50", "#76886a", "#9cae8c"}, {"#121a1e", "#3a4a50", "#52646a", "#6e8286", "#94a8aa"}, {"#141c16", "#344a40", "#4a6658", "#648270", "#88a694"}},
            {{"#08161c", "#2a4c58", "#3c6674", "#56848e", "#7aa8b0"}, {"#0c1618", "#34484a", "#4a6264", "#66807c", "#8ea8a0"}, {"#0a1418", "#2e4256", "#405a70", "#5a7890", "#7e9ab0"}}};
    static final String[][] RUB_MOSS = {null, {"#2a5020", "#3e6e28", "#5a9234", "#86b84a"}, {"#164a3e", "#1f6a50", "#2e8a5e", "#52aa72"}};
    static final String[][] RUB_CREV = {null, {"#0d160f", "#111d13", "#0a120b"}, {"#05101a", "#07141e", "#040c14"}};
    static final String[] RUB_GRASS = {"#2a5e26", "#468430", "#6aac42", "#94c85a"};
    static final double[][] RUB_MOSSAMT = {null, {5, 40}, {0, 25}};

    static final class Stone {
        double cx, cy, rx, ry, a1, a2, p1, p2, moss, a, len;
        int mo;
        String[] pal, mp;
        boolean crack, flat, plank;
    }

    static void stoneAt(Clusters.Buf B, Stone s, Clusters.R R) {
        String[] P = s.pal;
        int x0 = (int) Math.floor(s.cx - s.rx - 2), x1 = (int) Math.ceil(s.cx + s.rx + 2), y0 = (int) Math.floor(s.cy - s.ry - 2), y1 = (int) Math.ceil(s.cy + s.ry + 2);
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
            double dx = (x + .5 - s.cx) / s.rx, dy = (y + .5 - s.cy) / s.ry, a = Math.atan2(dy, dx);
            double rad = 1 + s.a1 * Math.sin(3 * a + s.p1) + s.a2 * Math.sin(5 * a + s.p2) + (s.flat && dy > 0 ? -.12 * dy : 0);
            double d = Math.hypot(dx, dy) / rad;
            if (d > 1) continue;
            if (d > 1 - 1.25 / Math.min(s.rx, s.ry)) { B.set(x, y, Clusters.U(P[0])); continue; }
            double nz = Math.sqrt(Math.max(0, 1 - d * d));
            double v = nz * .55 + (-dx * .38 - dy * .7) * .62 + ((Clusters.H2(x * 7 + (int) (s.p1 * 100), y * 13) % 7) - 3) * .03;
            if (dy > .5 && d > .62) v -= .35;
            String col = v < .02 ? P[1] : v < .34 ? P[2] : v < .62 ? P[3] : P[4];
            if (s.moss > 0 && dy < .15) {
                long n = Clusters.H2((x + s.mo) >> 1, (y + s.mo * 3) >> 1) % 100;
                if (n < s.moss * (1 - Math.max(0, dy + .2) * 1.6)) { String[] M = s.mp; col = v < .15 ? M[0] : v < .4 ? M[1] : v < .65 ? M[2] : M[3]; }
            }
            B.set(x, y, Clusters.U(col));
        }
        if (s.crack) {
            int x = (int) Math.round(s.cx + (R.n() - .5) * s.rx * .6), y = (int) Math.round(s.cy - s.ry * .4);
            for (int i = 0; i < 3 + R.n() * 4; i++) { B.set(x, y, Clusters.U(P[0])); y++; if (R.n() < .5) x += R.n() < .5 ? 1 : -1; }
        }
    }

    /** L2: twisted ancient roots wrapped round the mossy boulders */
    static void rootsOn(Clusters.Buf B, Clusters.Cl c, Clusters.R R) {
        String[] BK = {"#24160c", "#4a2e18", "#6a4428", "#8a5e36"};
        int n = 2 + Math.min(4, c.tiles.size() / 3);
        for (int i = 0; i < n; i++) {
            double x, y, a;
            int side = ri(R, 4);
            if (side == 0) { x = R.n() * B.W; y = B.H + 1; a = -1.57; }
            else if (side == 1) { x = -2; y = R.n() * B.H; a = 0; }
            else if (side == 2) { x = B.W + 1; y = R.n() * B.H; a = 3.14; }
            else { x = R.n() * B.W; y = -2; a = 1.57; }
            double w = 2.6 + R.n() * 1.2, len = 20 + R.n() * Math.max(B.W, B.H) * 1.2;
            for (int s = 0; s < len; s++) {
                a += (R.n() - .5) * .55;
                x += Math.cos(a); y += Math.sin(a);
                if (!B.near((int) Math.round(x), (int) Math.round(y), 2)) { a += 2.2; continue; }
                double nx = -Math.sin(a), ny = Math.cos(a);
                for (double q = -w; q <= w; q += .5) {
                    int X = (int) Math.round(x + nx * q), Y = (int) Math.round(y + ny * q);
                    String col = Math.abs(q) > w - .7 ? BK[0] : q < -w * .3 ? BK[3] : q < w * .2 ? BK[2] : BK[1];
                    B.set(X, Y, Clusters.U(col));
                }
                if (((s + i * 7) % 9) == 0 && w > 1.6) { B.set((int) Math.round(x), (int) Math.round(y), Clusters.U(BK[0])); B.set((int) Math.round(x + 1), (int) Math.round(y), Clusters.U(BK[1])); }
                if (R.n() < .05) {
                    double bx = x, by = y, ba = a + (R.n() < .5 ? 1.2 : -1.2);
                    for (int k = 0; k < 6 + R.n() * 6; k++) {
                        ba += (R.n() - .5) * .6; bx += Math.cos(ba); by += Math.sin(ba);
                        B.set((int) Math.round(bx), (int) Math.round(by), Clusters.U(BK[1]));
                        B.set((int) Math.round(bx), (int) Math.round(by) + 1, Clusters.U(BK[0]));
                    }
                }
                w = Math.max(1, w - .018);
            }
        }
        int mid = Clusters.U(BK[2]);
        for (int i = 0; i < c.tiles.size() * 2; i++) {
            int x = ri(R, B.W), y = ri(R, B.H);
            if (B.F(x, y) && B.get(x, y) == mid) B.set(x, y, Clusters.U(R.n() < .5 ? "#4e8232" : "#6aa23e"));
        }
    }

    static void rubble(Clusters C, Clusters.Cl c) {
        int li = C.li;
        Clusters.Buf B = C.new Buf(c);
        Clusters.R R = Clusters.mkRng(c.seed);
        String[][] stones = RUB_ST[li];
        String[] crev = RUB_CREV[li];
        for (int y = 0; y < B.H; y++) for (int x = 0; x < B.W; x++) if (B.F(x, y)) B.set(x, y, Clusters.U(crev[(int) (Clusters.H2(x + c.x0 * 16, y * 3 + c.y0) % crev.length)]));
        for (int y = 0; y < B.H + 3; y++) for (int x = -2; x < B.W + 2; x++) if (!B.F(x, y) && (B.F(x, y - 1) || B.F(x, y - 2)) && B.get(x, y) == 0) B.set(x, y, 0x66000000);
        byte[] cover = new byte[B.W * B.H];
        int need = 0, cov = 0;
        for (int y = 0; y < B.H; y++) for (int x = 0; x < B.W; x++) if (B.F(x, y)) need++;
        double rmax = Math.min(12, 7.5 + Math.min(B.tw, B.th) * 1.5);
        List<Stone> st = new ArrayList<>();
        for (int t = 0; t < c.tiles.size() * 90 && cov < need * .93; t++) {
            int px = 0, py = 0;
            boolean ok = false;
            for (int u = 0; u < 30; u++) { px = ri(R, B.W); py = ri(R, B.H); if (B.F(px, py) && cover[py * B.W + px] == 0) { ok = true; break; } }
            if (!ok) break;
            double q = R.n();
            double r = q < .6 ? rmax * (.7 + R.n() * .3) : q < .9 ? rmax * (.45 + R.n() * .25) : 2.5 + R.n() * 1.5;
            for (int tr = 0; tr < 4; tr++) {
                double rx = r * (1 + R.n() * .35), ry = r * (.72 + R.n() * .22);
                int bad = 0;
                for (int i = 0; i < 16; i++) { double a = i / 16.0 * 6.283; if (!B.near((int) Math.round(px + Math.cos(a) * rx), (int) Math.round(py + Math.sin(a) * ry), 3)) bad++; }
                if (bad == 0) {
                    Stone s = new Stone();
                    s.pal = stones[ri(R, stones.length)];
                    boolean big = r > 6;
                    s.cx = px + .5; s.cy = py + .5; s.rx = rx; s.ry = ry; s.a1 = .04 + R.n() * .08; s.a2 = R.n() * .06; s.p1 = R.n() * 6.28; s.p2 = R.n() * 6.28;
                    s.moss = RUB_MOSSAMT[li][0] + R.n() * (RUB_MOSSAMT[li][1] - RUB_MOSSAMT[li][0]); s.mo = ri(R, 50); s.mp = RUB_MOSS[li];
                    s.crack = big && R.n() < .4; s.flat = R.n() < .4;
                    st.add(s);
                    for (int y = (int) Math.floor(py - ry); y <= py + ry; y++) for (int x = (int) Math.floor(px - rx); x <= px + rx; x++)
                        if (B.F(x, y) && Math.pow((x - px) / rx, 2) + Math.pow((y - py) / ry, 2) <= 1 && cover[y * B.W + x] == 0) { cover[y * B.W + x] = 1; cov++; }
                    break;
                }
                r *= .85;
                if (r < 2.2) break;
            }
        }
        for (int i = 0; i < 2 + c.tiles.size(); i++) {
            int x = ri(R, B.W), y = B.H - 1;
            while (y > 0 && !B.F(x, y)) y--;
            if (!B.F(x, y)) continue;
            double r = 1.4 + R.n() * 1.2;
            Stone s = new Stone();
            s.cx = x + .5 + (R.n() - .5) * 3; s.cy = y + 2.5 + R.n() * 2; s.rx = r * 1.2; s.ry = r; s.a1 = .05;
            s.pal = stones[ri(R, stones.length)]; s.mp = RUB_MOSS[li];
            st.add(s);
        }
        if (li == 1 && c.tiles.size() >= 2 && R.n() < .45) {
            Stone s = new Stone();
            s.plank = true;
            s.a = (R.n() - .5) * .9 + (R.n() < .5 ? 0 : Math.PI);
            s.len = 12 + R.n() * Math.min(18, B.W * .6);
            s.cx = B.W * (.3 + R.n() * .4);
            s.cy = B.H * (.3 + R.n() * .4) + .1;
            st.add(s);
        }
        st.sort((a, b) -> Double.compare(a.cy + a.ry, b.cy + b.ry));
        for (Stone s : st) {
            if (s.plank) {
                double ca = Math.cos(s.a), sa = Math.sin(s.a);
                String[] wd = {"#24160a", "#5a3a1e", "#7a5028", "#9a6a3a"};
                for (double t = -s.len / 2; t <= s.len / 2; t += .5) for (double w = -1.5; w <= 1.5; w += .5) {
                    int x = (int) Math.round(s.cx + ca * t - sa * w), y = (int) Math.round(s.cy + sa * t + ca * w);
                    if (!B.near(x, y, 1)) continue;
                    boolean end = Math.abs(t) > s.len / 2 - 1.2 - (Clusters.H2((int) Math.round(w * 2) + 9, 7) % 3);
                    if (end && t > 0) continue;
                    B.set(x, y, Clusters.U(Math.abs(w) > 1.1 ? wd[0] : w < -.4 ? wd[3] : (Math.round(t) % 5 == 0 ? wd[1] : wd[2])));
                }
                continue;
            }
            stoneAt(B, s, R);
        }
        if (li == 1) rootsOn(B, c, R);
        if (li == 1) {
            for (int i = 0; i < 1 + c.tiles.size(); i++) {
                int x = ri(R, B.W), y = ri(R, B.H);
                if (!B.F(x, y)) continue;
                int nb = 3 + ri(R, 3);
                for (int j = 0; j < nb; j++) {
                    int hh = 2 + ri(R, 3);
                    double lean = (R.n() - .5) * 1.2;
                    int bx = x + j - nb / 2;
                    for (int k = 0; k < hh; k++) B.set((int) Math.round(bx + lean * k / hh * 2), y - k, Clusters.U(RUB_GRASS[k == hh - 1 ? 3 : Math.min(2, k * 3 / hh)]));
                }
            }
        } else {
            reefLife(B, c, R);
        }
        c.cv = B.image();
    }

    /** L3: corals, sponges and anemones growing on the reef rubble, and barnacles. */
    static void reefLife(Clusters.Buf B, Clusters.Cl c, Clusters.R R) {
        List<double[]> CO = new ArrayList<>();
        for (int i = 0; i < 2 + c.tiles.size() * 2; i++) {
            int x = ri(R, B.W), y = ri(R, B.H);
            if (B.F(x, y)) CO.add(new double[]{x, y, R.n() < .4 ? 1 : ri(R, 5), R.n()});
        }
        CO.sort((a, b) -> Double.compare(a[1], b[1]));
        int OUT = Clusters.U("#0a0c14");
        for (double[] e : CO) {
            int x = (int) e[0], y = (int) e[1], kind = (int) e[2];
            double q = e[3];
            if (kind == 0) {
                String[] cc = new String[][]{{"#ff8a9a", "#d0506a"}, {"#ffb05a", "#d0702a"}, {"#ff9ad8", "#c05a9a"}}[(int) (q * 3)];
                int hh = 5 + ((int) (q * 7)) % 5;
                class Br {
                    void go(double bx, double by, double a, int l) {
                        for (int k = 0; k < l; k++) {
                            bx += Math.cos(a); by += Math.sin(a); a += (R.n() - .5) * .5;
                            int X = (int) Math.round(bx), Y = (int) Math.round(by);
                            B.set(X, Y, Clusters.U(cc[1])); B.set(X - 1, Y, Clusters.U(k == l - 1 ? cc[0] : cc[1])); B.set(X + 1, Y, OUT);
                        }
                        B.set((int) Math.round(bx), (int) Math.round(by) - 1, Clusters.U(cc[0]));
                    }
                }
                Br br = new Br();
                br.go(x, y, -1.57, hh); br.go(x, y - 2, -1.57 - .8, (int) (hh * .6)); br.go(x, y - 3, -1.57 + .8, (int) (hh * .6));
            } else if (kind == 1) {
                int r = 4 + ((int) (q * 10)) % 3;
                for (int dy = -r; dy <= r; dy++) for (int dx = -r - 1; dx <= r + 1; dx++) {
                    double d = Math.pow(dx / (r + 1.0), 2) + Math.pow((double) dy / r, 2);
                    if (d > 1) continue;
                    int X = x + dx, Y = y - r + dy;
                    if (d > .75) { B.set(X, Y, OUT); continue; }
                    B.set(X, Y, Clusters.U(Math.floorMod(dx + dy * 2 + ((dy & 1) != 0 ? 1 : 0), 3) == 0 ? "#9a8030" : dy < -r / 2.0 ? "#f0dc78" : "#d8c050"));
                }
            } else if (kind == 2) {
                int r = 4 + ((int) (q * 10)) % 3;
                for (int dy = 0; dy <= r; dy++) for (int dx = -r; dx <= r; dx++) {
                    double d = Math.hypot(dx, dy * 1.15);
                    if (d > r) continue;
                    int X = x + dx, Y = y - dy;
                    if (d > r - 1) { B.set(X, Y, Clusters.U("#7a3aa0")); continue; }
                    if (Math.floorMod(dx + dy, 2) == 0 || dx == 0) B.set(X, Y, Clusters.U(dy > r * .6 ? "#d090f0" : "#a85ad0"));
                }
            } else if (kind == 3) {
                for (int t = 0; t < 2 + ((int) (q * 10)) % 2; t++) {
                    int tx = x + t * 3 - 2, hh = 3 + ((int) (q * 17 + t * 5)) % 4;
                    for (int k = 0; k < hh; k++) { B.set(tx, y - k, Clusters.U("#e07a30")); B.set(tx + 1, y - k, Clusters.U("#f0a050")); B.set(tx + 2, y - k, OUT); }
                    B.set(tx, y - hh, Clusters.U("#4a1a0a")); B.set(tx + 1, y - hh, Clusters.U("#4a1a0a"));
                }
            } else {
                for (int k = 0; k < 5; k++) {
                    double a = -1.57 + (k - 2) * .45;
                    for (int l = 1; l < 4; l++) B.set((int) Math.round(x + Math.cos(a) * l), (int) Math.round(y - 1 + Math.sin(a) * l), Clusters.U(l == 3 ? "#ffd0e8" : "#ff7ab8"));
                }
                B.set(x, y, Clusters.U("#c04a80")); B.set(x + 1, y, Clusters.U("#c04a80"));
            }
        }
        for (int i = 0; i < 4 + c.tiles.size() * 3; i++) {
            int x = ri(R, B.W), y = ri(R, B.H);
            if (B.F(x, y)) B.set(x, y, Clusters.U(R.n() < .5 ? "#c8d0c8" : "#98a8a4"));
        }
    }
    // ---- L2: free-standing old stumps straight on the floor, roots spreading between them
    static void stumps(Clusters C, Clusters.Cl c) {
        Clusters.Buf B = C.new Buf(c);
        Clusters.R R = Clusters.mkRng(c.seed);
        for (int y = -2; y < B.H + 2; y++) for (int x = -2; x < B.W + 2; x++) {
            if (!B.near(x, y, 1)) continue;
            long n = Clusters.H2(x + sd(c, 31), y * 5) % 17;
            if (n < 2) B.set(x, y, Clusters.U("#2a2216")); else if (n == 2) B.set(x, y, Clusters.U("#3a5a24")); else if (n == 3) B.set(x, y, Clusters.U("#26381c"));
        }
        String[] BK = {"#1a0e06", "#2e1c10", "#4a3020", "#6a4a2c", "#86603a"}, RG = {"#4a3020", "#6a4a2c", "#8a6a44", "#a8844e"};
        class O { int x, y, hg; double rw; boolean moss, shroom; }
        List<O> objs = new ArrayList<>();
        for (int y = 6; y < B.H + 3; y += 13) for (int x = 7 + ((y / 13) % 2) * 6; x < B.W - 2; x += 14) {
            int X = x + ri(R, 5) - 2, Y = Math.min(B.H - 1, y + ri(R, 4));
            if (!B.F(X, Math.min(B.H - 1, Y))) continue;
            O o = new O(); o.x = X; o.y = Y; o.rw = 5.5 + R.n() * 3; o.hg = 8 + ri(R, 6); o.moss = R.n() < .45; o.shroom = R.n() < .35;
            objs.add(o);
        }
        if (objs.isEmpty()) { int[] m = C.centre(c); O o = new O(); o.x = m[0]; o.y = Math.min(B.H - 1, m[1] + 6); o.rw = 7; o.hg = 11; o.moss = true; o.shroom = true; objs.add(o); }
        objs.sort((a, b) -> a.y - b.y);
        for (O o : objs) Clusters.nbShadow(B, o.x, o.y, o.rw + 5);
        for (O o : objs) {
            int hg = Math.min(o.hg, o.y + CM - 6);
            double rw = o.rw;
            int nr = 4 + ri(R, 2);
            for (int k = 0; k < nr; k++) {
                int side = k % 2 == 1 ? 1 : -1;
                double fr = (k >> 1) / 2.0, x = o.x + side * rw * (.5 + fr * .3), y = o.y - 1, a = side > 0 ? .15 + R.n() * .7 : Math.PI - .15 - R.n() * .7, w = 1.8;
                for (int s = 0; s < 6 + R.n() * 5; s++) {
                    a += (R.n() - .5) * .45; x += Math.cos(a) * 1.1; y += Math.sin(a) * .6 + .3;
                    for (double q = -w; q <= w; q += .5) B.put(x, y + q, Math.abs(q) > w - .6 ? BK[0] : q < 0 ? BK[3] : BK[2]);
                    w = Math.max(.6, w - .2);
                }
                B.put(x + Math.cos(a), y + 1, BK[2]);
            }
            for (int t = 0; t <= hg; t++) {
                double fl = t < 3 ? (3 - t) * .8 : 0, w = rw + fl;
                int yy = o.y - t;
                for (int dx = -(int) Math.ceil(w); dx <= Math.ceil(w); dx++) {
                    if (Math.abs(dx) > w + .2) continue;
                    boolean ed = Math.abs(dx) > w - 1 || t == 0;
                    boolean gr = Math.floorMod(Math.round(dx + o.x * 3), 3) == 0;
                    B.put(o.x + dx, yy, ed ? BK[0] : gr ? BK[1] : dx < -w * .4 ? BK[4] : dx < 0 ? BK[3] : dx < w * .5 ? BK[2] : BK[1]);
                }
            }
            int ty = o.y - hg;
            double ry = Math.max(2.5, rw * .48);
            for (int dy = -(int) Math.ceil(ry) - 1; dy <= Math.ceil(ry) + 1; dy++) for (int dx = -(int) Math.ceil(rw) - 1; dx <= Math.ceil(rw) + 1; dx++) {
                double d = Math.hypot(dx / rw, dy / ry);
                if (d > 1.02) continue;
                int ring = (int) Math.floor(d * 4.2 + (Clusters.H2(dx + 7, dy + 3) % 3 == 0 ? .4 : 0));
                String col = d > .86 ? BK[3] : ring % 2 == 1 ? RG[2] : RG[3];
                if (d < .16) col = RG[0];
                if (d > .94) col = BK[0];
                if (Math.abs(dx + dy * .3) < .6 && d > .2 && d < .86 && o.x % 2 == 1) col = RG[0];
                B.put(o.x + dx, ty + dy, col);
            }
            if (o.moss) for (int k = 0; k < rw * 1.6; k++) {
                double a = Math.PI * .15 + R.n() * Math.PI * .7, xx = o.x + Math.cos(a) * rw * (R.n() < .5 ? 1 : -1), yy = o.y - ri(R, (int) (hg * .5));
                B.put(xx, yy, R.n() < .5 ? "#4e8232" : "#6aa23e");
            }
            if (o.shroom) {
                int sx = (int) Math.round(o.x + rw * .8), sy = o.y - (int) (hg * .4);
                boolean red = R.n() < .5;
                String cc = red ? "#c84a2a" : "#d8b878";
                B.put(sx, sy, "#e8dcc0"); B.put(sx, sy - 1, "#e8dcc0");
                for (int dx = -2; dx <= 2; dx++) B.put(sx + dx, sy - 2, cc);
                for (int dx = -1; dx <= 1; dx++) B.put(sx + dx, sy - 3, cc);
                B.put(sx - 1, sy - 2, "#f0e8d8");
                if (red) B.put(sx + 1, sy - 3, "#f0e8d8");
            }
            if (R.n() < .6) {
                double gx = o.x + (R.n() < .5 ? -rw - 1 : rw + 1);
                for (int k = -1; k <= 1; k++) { int l = 2 + ri(R, 2); for (int s = 0; s < l; s++) B.put(gx + k + Math.round(k * s * .4), o.y - s, s == l - 1 ? "#86b84a" : "#4e8232"); }
            }
        }
        Clusters.silOutline(B, Clusters.U("#0a0604"));
        c.cv = B.image();
    }

    // ---- L3: sunken Atlantis ruins: broken fluted columns straight on the sea floor, fallen drums, corals
    static void atlantis(Clusters C, Clusters.Cl c) {
        Clusters.Buf B = C.new Buf(c);
        Clusters.R R = Clusters.mkRng(c.seed);
        String[] ST = {"#102624", "#3e6a66", "#5a8a86", "#86b8b0", "#b0dcd2"}, MO = {"#1e5a3a", "#2e7a4a", "#4a9a5a"};
        for (int y = -2; y < B.H + 2; y++) for (int x = -2; x < B.W + 2; x++) {
            if (!B.near(x, y, 1)) continue;
            long n = Clusters.H2(x + sd(c, 31), y * 5) % 19;
            if (n < 2) B.set(x, y, Clusters.U("#3a5052")); else if (n == 2) B.set(x, y, Clusters.U("#5a6e6a")); else if (n == 3) B.set(x, y, Clusters.U("#c8bca0"));
        }
        class O { boolean drum, fl, cap, alg; int x, y, len, h; double hw, sl; }
        List<O> objs = new ArrayList<>();
        int n = Math.max(1, (int) Math.round(B.W / 11.0));
        double sp = B.W / (double) n;
        for (int y = 5, row = 0; y < B.H + 3; y += 12, row++) for (int i = 0; i < n; i++) {
            int X = (int) Math.max(4, Math.min(B.W - 5, Math.round(sp * (i + .5) + (n > 1 ? (row % 2 == 1 ? 1 : -1) * sp * .22 : 0) + ri(R, 3) - 1)));
            int Y = Math.min(B.H - 1, y + ri(R, 4));
            if (!B.F(X, Y)) continue;
            O o = new O(); o.x = X; o.y = Y;
            if (R.n() < .14) { o.drum = true; o.len = 9 + ri(R, 4); o.fl = R.n() < .5; }
            else { o.hw = 3.5 + R.n() * 1.2; o.h = R.n() < .45 ? 22 + ri(R, 9) : 14 + ri(R, 8); o.cap = R.n() < .55; o.sl = (R.n() - .5) * 1.2; o.alg = R.n() < .5; }
            objs.add(o);
        }
        boolean anyCol = false;
        for (O o : objs) if (!o.drum) anyCol = true;
        if (!anyCol) { int[] m = C.centre(c); O o = new O(); o.x = m[0]; o.y = Math.min(B.H - 1, m[1] + 6); o.hw = 4; o.h = 22; o.cap = true; o.alg = true; objs.add(o); }
        objs.sort((a, b) -> a.y - b.y);
        for (O o : objs) Clusters.nbShadow(B, o.x, o.y, o.drum ? o.len * .7 + 2 : o.hw + 5);
        Clusters.Put stone3 = null;
        for (O o : objs) {
            if (o.drum) {
                int x = (int) Math.round(o.x - o.len / 2.0), y = o.y - 3;
                for (int dx = 0; dx < o.len; dx++) for (int dy = -3; dy <= 3; dy++) B.put(x + dx, y + dy, Math.abs(dy) == 3 ? ST[0] : dy < -1 ? ST[3] : dy < 1 ? ST[2] : ST[1]);
                for (int dx = 1; dx < o.len; dx += 2) B.put(x + dx, y - 2, ST[1]);
                int ex = o.fl ? x + o.len : x - 1;
                for (int dy = -3; dy <= 3; dy++) for (int dx = -1; dx <= 1; dx++) {
                    if (Math.abs(dy) == 3 && dx != 0) continue;
                    B.put(ex + dx, y + dy, Math.abs(dy) == 3 || Math.abs(dx) == 1 && Math.abs(dy) > 1 ? ST[0] : ((dx + dy) & 1) != 0 ? ST[3] : ST[4]);
                }
                if (R.n() < .6) { B.put(x + 2, y - 3, MO[1]); B.put(x + 3, y - 3, MO[2]); B.put(x + 3, y - 4, MO[1]); }
                pebble(B, ST, x - 2, o.y, 1);
                if (R.n() < .5) pebble(B, ST, x + o.len + 2, o.y, 1);
                continue;
            }
            double hw = o.hw;
            int h = Math.min(o.h, o.y + CM - 3), W = (int) Math.ceil(hw);
            boolean broken = !(o.cap && h > 16);
            for (int t = 0; t <= 2; t++) {
                double bw = hw + (t < 2 ? 2.2 : 1.2);
                for (int dx = -(int) Math.ceil(bw); dx <= Math.ceil(bw); dx++) {
                    if (Math.abs(dx) > bw) continue;
                    boolean end = Math.abs(dx) > bw - 1;
                    if (end && t == 0) continue;
                    B.put(o.x + dx, o.y - t, t == 0 ? ST[0] : end ? ST[1] : t == 2 ? ST[3] : dx < 0 ? ST[3] : ST[2]);
                }
            }
            final O oo = o;
            java.util.function.IntUnaryOperator topAt = dx -> broken ? (int) (h - Math.max(0, Math.round((dx + W) * oo.sl + (oo.sl < 0 ? (2 * W) * -oo.sl : 0))) - (Clusters.H2(dx + oo.x, oo.y) % 2)) : h;
            for (int dx = -W; dx <= W; dx++) {
                if (Math.abs(dx) > hw + .2) continue;
                int tp = Math.max(4, topAt.applyAsInt(dx));
                for (int t = 3; t <= tp; t++) {
                    boolean ed = Math.abs(dx) > hw - 1, fl = Math.floorMod(dx + W, 2) == 1;
                    B.put(o.x + dx, o.y - t, ed ? ST[0] : t == tp ? (broken ? ST[4] : ST[3]) : fl ? (dx < 0 ? ST[2] : ST[1]) : (dx < -hw * .3 ? ST[4] : dx < hw * .4 ? ST[3] : ST[2]));
                }
                if (broken && !(Math.abs(dx) > hw - 1)) B.put(o.x + dx, o.y - tp + 1, ST[3]);
            }
            if (!broken) {
                int cy = o.y - h;
                for (int dx = -W - 1; dx <= W + 1; dx++) B.put(o.x + dx, cy - 1, ST[2]);
                for (int dx = -W - 2; dx <= W + 2; dx++) { B.put(o.x + dx, cy - 2, ST[4]); B.put(o.x + dx, cy - 3, ST[3]); B.put(o.x + dx, cy - 4, ST[0]); }
                for (int s : new int[]{-1, 1}) { int vx = o.x + s * (W + 2); B.put(vx, cy - 1, ST[3]); B.put(vx + s, cy - 2, ST[2]); B.put(vx, cy - 2, ST[1]); }
            }
            if (o.alg) {
                int tp = broken ? topAt.applyAsInt(0) : h + 3;
                int nk = 2 + ri(R, 2);
                for (int k = 0; k < nk; k++) {
                    int ax = o.x + ri(R, 2 * W) - W, l = 2 + ri(R, 5);
                    for (int s = 0; s < l; s++) B.put(ax + (s > 2 && k % 2 == 1 ? 1 : 0), o.y - tp + s + (broken ? 0 : 1), s == l - 1 ? MO[2] : MO[s % 2]);
                }
            }
            for (int i = 0; i < 3; i++) if (R.n() < .6) {
                int yy = o.y - 4 - ri(R, Math.max(1, h - 6));
                long xx = o.x + Math.round((R.n() - .5) * (2 * hw - 2));
                B.put(xx, yy, "#c8c0a8"); B.put(xx + 1, yy, "#8a8678");
            }
            if (broken && R.n() < .7) pebble(B, ST, o.x + (o.sl > 0 ? -W - 3 : W + 3), o.y + 1, 1 + ri(R, 2));
        }
        for (O o : objs) {
            if (o.drum) continue;
            double r = R.n();
            int x = (int) (o.x + (R.n() < .5 ? -o.hw - 3 : o.hw + 3)), y = o.y;
            if (r < .3) {
                String cc = R.n() < .5 ? "#e86a9a" : "#e8803a";
                for (int k = 0; k < 4; k++) { B.put(x, y - k, cc); if (k > 1) { B.put(x - 1 - ((k >> 1) & 1), y - k - 1, cc); B.put(x + 1 + ((k >> 1) & 1), y - k - 1, cc); } }
            } else if (r < .45) {
                B.put(x, y, "#e86a3a"); B.put(x - 1, y, "#e86a3a"); B.put(x + 1, y, "#e86a3a"); B.put(x, y - 1, "#e86a3a"); B.put(x - 1, y + 1, "#c8502a"); B.put(x + 1, y + 1, "#c8502a");
            } else if (r < .75) {
                for (int k = -1; k <= 1; k++) { int l = 3 + ri(R, 4); for (int s = 0; s < l; s++) B.put(x + k * 2 + ((s >> 1) & 1) * (k != 0 ? k : 1), y - s, s > l - 2 ? "#5ac08a" : "#2e8a5e"); }
            }
        }
        Clusters.silOutline(B, Clusters.U("#071816"));
        c.cv = B.image();
    }

    private static void pebble(Clusters.Buf B, String[] ST, int x, int y, int s) {
        for (int dy = -s; dy <= 0; dy++) for (int dx = -s; dx <= s; dx++) {
            if (dx * dx + Math.pow(dy * 1.6, 2) > s * s + 1) continue;
            B.put(x + dx, y + dy, dy == 0 ? ST[0] : dx < 0 && dy < -s / 2.0 ? ST[3] : ST[2]);
        }
    }
    // ---- L2: dense bamboo grove: clumps of thick lime stalks of mixed heights, leafy crowns, shoots and grass
    static void bamboo(Clusters C, Clusters.Cl c) {
        Clusters.Buf B = C.new Buf(c);
        Clusters.R R = Clusters.mkRng(c.seed);
        Clusters.groundPatch(B, c, new String[]{"#1c2e12", "#223614", "#28401a", "#1a2a10", "#2e4418"}, 3);
        Clusters.footShadow(B);
        for (int i = 0; i < c.tiles.size() * 5; i++) {
            int x = ri(R, B.W), y = ri(R, B.H);
            if (!B.F(x, y)) continue;
            String col = R.n() < .25 ? "#b8a848" : R.n() < .5 ? "#4a7a24" : "#3a6a1e";
            B.set(x, y, Clusters.U(col));
            if (R.n() < .4) B.set(x + 1, y, Clusters.U(col));
        }
        // palette order: outline, node, dark, mid, light, highlight
        String[] GRN = {"#12240a", "#2e5414", "#4e8022", "#78b032", "#a2d24a", "#d0f084"}, OLD = {"#1e1e08", "#56561a", "#7e7a28", "#a8a23a", "#ccc456", "#ece496"};
        String[] LF = {"#2e6a18", "#4a8a22", "#6aaa30", "#92cc44"};
        class Leaf {
            void at(double x, double y, double a, int len, int i) {
                String c0 = LF[Math.min(3, i + 1)], c1 = LF[i];
                for (int t = 0; t <= len; t++) {
                    double px = x + Math.cos(a) * t, py = y + Math.sin(a) * t * .8 + t * t * .045;
                    B.put(px, py, t > len - 1 ? c1 : c0);
                    if (t > 0 && t < len - 1) B.put(px, py + 1, c1);
                }
            }
        }
        Leaf leaf = new Leaf();
        java.util.Map<String, Integer> cats = new java.util.HashMap<>();
        java.util.function.BiFunction<Integer, Integer, Integer> catOf = (col, band) -> {
            String k = col + "," + band;
            if (!cats.containsKey(k)) {
                Integer prev = cats.get((col - 1) + "," + band);
                double v = R.n();
                int ct = v < .5 ? 2 : v < .8 ? 1 : 0;
                if (prev != null && prev == ct && R.n() < .6) ct = (ct + 1 + ri(R, 2)) % 3;
                cats.put(k, ct);
            }
            return cats.get(k);
        };
        List<int[]> cl = new ArrayList<>();
        for (int y = 3, row = 0; y < B.H + 2; y += 7, row++) for (int x = 3 + (row % 2) * 4; x < B.W - 1; x += 8) {
            int X = x + ri(R, 3) - 1, Y = Math.min(B.H - 1, y + ri(R, 3));
            if (!B.F(X, Y)) continue;
            int band = Math.floorDiv(Y, 32), bt = band * 32, bb = Math.min(B.H, bt + 32) - 1, ct = catOf.apply(Math.floorDiv(X, 12), band), Hb = bb - bt + 1;
            int top = ct == 2 ? Math.max(-CM + 3, bt - 17 + ri(R, 6)) : ct == 1 ? (int) Math.round(bb - (Hb + 17) * (.5 + R.n() * .12)) : bb - 11 - ri(R, 5);
            cl.add(new int[]{X, Y, top});
        }
        if (cl.isEmpty()) { int[] m = C.centre(c); cl.add(new int[]{m[0], Math.min(B.H - 1, m[1] + 4), -CM + 4}); }
        class S { int x, y, h, w, seg, ph; String[] P; double lean; }
        List<S> st = new ArrayList<>();
        for (int[] q : cl) {
            int n = 2 + ri(R, 2);
            for (int i = 0; i < n; i++) {
                int x = q[0] + ri(R, 7) - 3, y = Math.min(B.H - 1, q[1] + ri(R, 3)), mx = y + CM - 3;
                int h = Math.max(6, Math.min(mx, y - q[2] + ri(R, 5) - 2 - (i == n - 1 && R.n() < .4 ? 6 + ri(R, 6) : 0)));
                S s = new S(); s.x = x; s.y = y; s.h = h; s.w = R.n() < .45 ? 4 : 3; s.P = R.n() < .12 ? OLD : GRN; s.lean = (R.n() - .5) * .08; s.seg = 5 + ri(R, 3); s.ph = ri(R, 7);
                st.add(s);
            }
        }
        st.sort((a, b) -> a.y - b.y);
        for (S s : st) {
            boolean back = s.y < B.H * .4;
            String[] P = s.P;
            if (back) { P = new String[6]; for (int i = 0; i < 6; i++) P[i] = Clusters.mixHex(s.P[i], "#0a1606", .28); }
            int h = s.h;
            for (int t = 0; t <= h; t++) {
                int y = s.y - t, x = (int) Math.round(s.x + s.lean * t);
                boolean node = t > 1 && (t + s.ph) % s.seg == 0, tip = t > h - 2;
                if (node) { for (int i = -1; i <= s.w; i++) B.put(x + i, y, i < 0 || i == s.w ? P[0] : i == 0 ? P[2] : P[1]); continue; }
                B.put(x - 1, y, P[0]); B.put(x + s.w, y, P[0]);
                for (int i = 0; i < s.w; i++) {
                    String col = i == 0 ? P[4] : i == s.w - 1 ? P[2] : P[3];
                    if (s.w == 4 && i == 1) col = P[4];
                    if ((t + s.ph) % s.seg == 1 && i <= 1) col = P[5];
                    if (tip && (i == 0 || i == s.w - 1)) col = P[0];
                    B.put(x + i, y, col);
                }
                if ((t + s.ph) % s.seg == 1 && t > 10 && t < h - 4 && R.n() < .4) {
                    int dir = R.n() < .5 ? -1 : 1, bx = dir < 0 ? x - 1 : x + s.w;
                    for (int k = 1; k <= 3; k++) B.put(bx + dir * k, y - k, P[1]);
                    int lx = bx + dir * 3, ly = y - 3, nl = 2 + ri(R, 2);
                    for (int k = 0; k < nl; k++) leaf.at(lx, ly, dir > 0 ? -.5 + R.n() * 1.1 : Math.PI + .5 - R.n() * 1.1, 3 + ri(R, 3), back ? 0 : ri(R, 2));
                }
            }
            double tx = Math.round(s.x + s.lean * h) + s.w / 2.0;
            int ty = s.y - h, nl = s.h > 20 ? 5 + ri(R, 3) : 3 + ri(R, 2);
            for (int k = 0; k < nl; k++) {
                double a = -Math.PI / 2 + (k / (double) (nl - 1 == 0 ? 1 : nl - 1) - .5) * 3.2 + (R.n() - .5) * .4;
                leaf.at(tx, ty + 1, a, 4 + ri(R, 4), back ? 0 : ri(R, 3));
            }
            B.put(tx, ty - 1, LF[3]);
        }
        for (int x = 1; x < B.W - 1; x += 3 + ri(R, 3)) {
            int y = B.H - 1;
            while (y > 0 && !B.F(x, y)) y--;
            if (!B.F(x, y)) continue;
            y = y + 1 + ri(R, 2);
            double r = R.n();
            if (r < .22) {
                int sh = 4 + ri(R, 3);
                for (int t = 0; t < sh; t++) {
                    int hw = (int) Math.max(0, Math.round((sh - t) / 2.4));
                    for (int i = -hw; i <= hw; i++) B.put(x + i, y - t, t == sh - 1 ? "#c8d870" : i == -hw ? "#a89a48" : (t % 2 == 1 ? "#6a7a2a" : "#8a8a34"));
                }
                B.put(x, y - sh, "#a8c858");
            } else if (r < .7) {
                for (int k = -1; k <= 1; k++) { int l = 2 + ri(R, 3); for (int s2 = 0; s2 < l; s2++) B.put(x + k + Math.round(k * s2 * .4), y - s2, s2 == l - 1 ? "#a8d860" : "#4e8a2a"); }
            }
        }
        Clusters.silOutline(B, Clusters.U("#0a1606"));
        c.bam = true;
        c.cv = B.image();
    }
    // ---- L2: huge fallen ancient logs (hollow or broken ends, thick bark, moss, mushrooms)
    static void logs(Clusters C, Clusters.Cl c) {
        Clusters.Buf B = C.new Buf(c);
        Clusters.R R = Clusters.mkRng(c.seed);
        int tw = B.tw, th = B.th;
        Clusters.groundPatch(B, c, new String[]{"#1a2210", "#202812", "#2a2a14", "#3a3016", "#24301a"}, 2);
        Clusters.footShadow(B);
        java.util.function.BiPredicate<Integer, Integer> has = (tx, ty) -> tx >= 0 && ty >= 0 && tx < tw && ty < th && C.id[(c.y0 + ty) * C.L.W + c.x0 + tx] == c.i;
        boolean vert = th > tw;
        int A = vert ? tw : th, Bn = vert ? th : tw;
        java.util.function.BiPredicate<Integer, Integer> at = (a, b) -> vert ? has.test(a, b) : has.test(b, a);
        class Band { int a0, a1, b0, b1; }
        List<Band> bands = new ArrayList<>();
        java.util.Set<String> used = new java.util.HashSet<>();
        for (int a = 0; a < A; a++) {
            int b = 0;
            while (b < Bn) {
                if (!at.test(a, b) || used.contains(a + "," + b)) { b++; continue; }
                int e = b;
                while (e + 1 < Bn && at.test(a, e + 1) && !used.contains(a + "," + (e + 1))) e++;
                int a2 = a;
                if (a + 1 < A) {
                    boolean ok = true;
                    for (int q = b; q <= e; q++) if (!at.test(a + 1, q) || used.contains((a + 1) + "," + q)) ok = false;
                    if (ok) a2 = a + 1;
                }
                for (int aa = a; aa <= a2; aa++) for (int q = b; q <= e; q++) used.add(aa + "," + q);
                Band bd = new Band(); bd.a0 = a; bd.a1 = a2; bd.b0 = b; bd.b1 = e;
                bands.add(bd);
                b = e + 1;
            }
        }
        bands.sort((p, q) -> p.a1 - q.a1);
        String[] BK = {"#8a6a44", "#6e5234", "#5a4028", "#46301c", "#2e1e12"};
        String FUR = "#24160c";
        class Sh {
            void at(double x, double y, boolean red) {
                String cap = red ? "#c8342a" : "#a8743a", hi = red ? "#f05a40" : "#c8945a", dk = red ? "#7a1a14" : "#6a4420";
                for (int k = 1; k <= 3; k++) B.put(x, y + k, k == 3 ? "#a89a80" : "#e8dcc0");
                B.put(x + 1, y + 1, "#c8bca0");
                for (int i = -3; i <= 3; i++) B.put(x + i, y, i == 3 || i == -3 ? dk : cap);
                for (int i = -2; i <= 2; i++) B.put(x + i, y - 1, i <= -1 ? hi : cap);
                for (int i = -1; i <= 1; i++) B.put(x + i, y - 2, i == -1 ? hi : cap);
                if (red) { B.put(x - 2, y, "#f0e8e0"); B.put(x + 1, y - 1, "#f0e8e0"); B.put(x + 2, y, "#f0e8e0"); }
            }
        }
        Sh shroom = new Sh();
        for (Band bd : bands) {
            boolean hollowL = R.n() < .5;
            if (!vert) {
                int x0 = bd.b0 * 16 - 2, x1 = (bd.b1 + 1) * 16 + 2, yb = (bd.a1 + 1) * 16 - 1, D = Math.min(30, (bd.a1 - bd.a0 + 1) * 16 + 4), ytop = yb - D + 1, sdd = ri(R, 99);
                for (int x = x0; x < x1; x++) {
                    int end = x < x0 + 3 ? x - x0 : x > x1 - 4 ? x1 - 1 - x : 9, ins = end < 3 ? 3 - end : 0;
                    for (int y = ytop + ins; y <= yb - ins; y++) {
                        double v = (y - ytop) / (double) D;
                        String col = v < .1 ? BK[0] : v < .4 ? BK[1] : v < .72 ? BK[2] : v < .9 ? BK[3] : BK[4];
                        if (Math.floorMod(y + Math.round(1.6 * Math.sin(x * .27 + sdd) + Math.sin(x * .71 + sdd * 3)), 4) == 0 && v > .08 && v < .95 && Clusters.H2(x >> 2, y + sdd) % 5 != 0) col = FUR;
                        if (Clusters.H2(x + sdd, y) % 23 == 0) col = BK[0];
                        B.put(x, y, col);
                    }
                }
                double ex = hollowL ? x0 + 2 : x1 - 3, yc = ytop + D / 2.0, rx = 4, ry = D / 2.0 - 1;
                for (double y = -ry; y <= ry; y++) for (double x = -rx; x <= rx; x++) {
                    double d = Math.pow(x / rx, 2) + Math.pow(y / ry, 2);
                    if (d > 1) continue;
                    B.put(ex + x, yc + y, d > .6 ? (d > .85 ? "#a8845a" : "#8a6a40") : d > .35 ? "#3a2412" : "#140a04");
                }
                int bx = hollowL ? x1 - 1 : x0;
                for (int y = ytop + 2; y < yb - 1; y += 2) { int l = 1 + ri(R, 4); for (int k = 0; k < l; k++) B.put(bx + (hollowL ? k : -k), y + (k % 2), k == l - 1 ? "#c8a070" : "#8a6a44"); }
                for (int x = x0 + 4; x < x1 - 4; x++) {
                    double m = (Clusters.vn(x + c.x0 * 16, sdd, 6, 4) + 1) / 2;
                    if (m < .45) continue;
                    int hgt = 2 + (int) Math.round((m - .45) * 10);
                    B.put(x, ytop - 1, "#7ab040");
                    for (int k = 0; k < hgt; k++) B.put(x, ytop + k, k == 0 ? "#8ac050" : k < 3 ? "#5a9030" : "#3e6a24");
                    if (m > .62 && Clusters.H2(x, sdd) % 3 == 0) for (int k = 0; k < 3 + Clusters.H2(x, sdd + 1) % 5; k++) B.put(x, ytop + hgt + k, k % 2 == 1 ? "#2e5a1c" : "#3e6a24");
                }
                int brx = x0 + 8 + ri(R, Math.max(1, x1 - x0 - 20));
                for (int k = 0; k < 7; k++) { B.put(brx + k * .6, ytop - k, BK[2]); B.put(brx + 1 + k * .6, ytop - k, BK[3]); }
                B.put(brx + 4, ytop - 7, "#c8a070");
                int ns = 2 + ri(R, 3);
                for (int i = 0; i < ns; i++) { int mx = x0 + 5 + ri(R, x1 - x0 - 10); long my = ytop + Math.round(D * (.45 + R.n() * .35)); shroom.at(mx, my, R.n() < .55); }
            } else {
                int y0 = bd.b0 * 16 - 4, y1 = (bd.b1 + 1) * 16, x0 = bd.a0 * 16 + 1, x1 = (bd.a1 + 1) * 16 - 1, Wd = x1 - x0, sdd = ri(R, 99);
                for (int x = x0; x < x1; x++) {
                    double u = (x - x0) / (double) Wd;
                    String col = u < .12 ? BK[0] : u < .4 ? BK[1] : u < .7 ? BK[2] : u < .88 ? BK[3] : BK[4];
                    for (int y = y0 + (x == x0 || x == x1 - 1 ? 2 : 0); y < y1 - Wd * .22; y++) {
                        String cc = col;
                        if (Math.floorMod(x + Math.round(1.6 * Math.sin(y * .27 + sdd)), 4) == 0 && u > .1 && u < .92) cc = FUR;
                        B.put(x, y, cc);
                    }
                }
                double yc = y1 - Wd * .22, rx = Wd / 2.0, ry = Wd * .22;
                for (double y = -ry; y <= ry; y++) for (double x = -rx; x <= rx; x++) {
                    double d = Math.pow(x / rx, 2) + Math.pow(y / ry, 2);
                    if (d > 1) continue;
                    double rr = Math.sqrt(d);
                    B.put(x0 + rx + x, yc + y, hollowL ? (rr > .75 ? "#a8845a" : rr > .55 ? "#3a2412" : "#140a04") : (rr > .85 ? "#6a4a2a" : (Math.round(rr * 6) % 2 == 1 ? "#c8a070" : "#a8845a")));
                }
                for (int y = y0 + 3; y < yc - 2; y++) {
                    double m = (Clusters.vn(sdd, y + c.y0 * 16, 6, 4) + 1) / 2;
                    if (m < .5) continue;
                    for (int k = 0; k < 2 + Math.round((m - .5) * 6); k++) B.put(x0 + k, y, k == 0 ? "#7ab040" : "#5a9030");
                }
                int ns = 2 + ri(R, 2);
                for (int i = 0; i < ns; i++) shroom.at(x1 - 2 - ri(R, 4), y0 + 6 + ri(R, (int) Math.max(1, yc - y0 - 12)), R.n() < .5);
            }
        }
        Clusters.silOutline(B, Clusters.U("#100a04"));
        c.cv = B.image();
    }

    // ---- L3: a wall of giant kelp (blue and green fronds swaying), crabs and little fish at the roots
    static void kelp(Clusters C, Clusters.Cl c) {
        Clusters.Buf B = C.new Buf(c);
        Clusters.R R = Clusters.mkRng(c.seed);
        int NF = 12;
        Clusters.groundPatch(B, c, new String[]{"#24363e", "#2a3e46", "#30444a", "#1e2e36", "#3a4a4a"}, 3);
        Clusters.footShadow(B);
        for (int i = 0; i < c.tiles.size() * 3; i++) {
            int x = ri(R, B.W), y = ri(R, B.H);
            if (!B.F(x, y)) continue;
            String col = R.n() < .2 ? "#d8c8b0" : R.n() < .5 ? "#5a6a70" : "#4a5a62";
            B.set(x, y, Clusters.U(col));
            if (R.n() < .5) B.set(x + 1, y, Clusters.U(col));
        }
        int mx = C.centre(c)[0];
        String[][] GK = {{"#14402a", "#2a6a3a", "#3e8a48", "#68b060"}, {"#103a4a", "#1e5a6a", "#2e7a8a", "#58a8b0"}};
        class Fr { int x, y, h, w, blade; String[] P; double ph, amp; }
        List<Fr> fr = new ArrayList<>();
        for (int by = 2; by < B.H + 1; by += 5) for (int x = 1 + ((by / 5) % 2) * 2; x < B.W; x += 4) {
            int X = x + ri(R, 2), Y = Math.min(B.H - 1, by + ri(R, 3));
            if (!B.F(X, Y)) continue;
            Fr o = new Fr(); o.x = X; o.y = Y;
            o.h = (int) Math.max(10, Math.round(Y + CM - 2 - R.n() * 14 - Math.abs(X - mx) / Math.max(16, B.W * .5) * 12));
            o.P = GK[R.n() < .45 ? 1 : 0]; o.w = R.n() < .4 ? 3 : 2; o.ph = R.n() * 6.28; o.amp = 2 + R.n() * 2.5; o.blade = ri(R, 4);
            fr.add(o);
        }
        fr.sort((a, b) -> a.y - b.y);
        List<Object[]> crabs = new ArrayList<>();
        for (int i = 0; i < Math.max(1, c.tiles.size() / 5); i++) for (int t = 0; t < 20; t++) {
            int x = ri(R, B.W), y = B.H - 1 - ri(R, 5);
            if (B.F(x, y) && !B.F(x, y + 3)) { crabs.add(new Object[]{x, y, R.n() * 6, R.n() < .5 ? "#d0502a" : "#e07030"}); break; }
        }
        List<Object[]> fish = new ArrayList<>();
        for (int i = 0; i < Math.max(1, c.tiles.size() / 6); i++) fish.add(new Object[]{B.H - 4 - ri(R, (int) (B.H * .6)), R.n(), new String[]{"#f0c040", "#7fd0ff", "#ff9a5a"}[ri(R, 3)], R.n() < .5 ? 1 : -1});
        c.anim = new java.awt.image.BufferedImage[NF];
        for (int f = 0; f < NF; f++) {
            int[] b = new int[B.w * B.h];
            Clusters.Put put = (x, y, col) -> { int X = (int) Math.round(x) + CM, Y = (int) Math.round(y) + CM; if (X >= 0 && Y >= 0 && X < B.w && Y < B.h) b[Y * B.w + X] = Clusters.U(col); };
            double ph = f / (double) NF * 6.283;
            for (Fr o : fr) {
                for (int t = 0; t <= o.h; t++) {
                    double k = t / (double) o.h, sx = o.x + Math.sin(ph + o.ph + t * .13) * o.amp * Math.pow(k, 1.3);
                    int y = o.y - t;
                    for (int i = 0; i < o.w; i++) put.p(sx + i, y, i == 0 ? o.P[3] : i == o.w - 1 ? o.P[1] : o.P[2]);
                    put.p(sx - 1, y, o.P[0]); put.p(sx + o.w, y, o.P[0]);
                    if ((t + o.blade) % 5 == 0 && t > 3) {
                        int s = ((t + o.blade) / 5) % 2 == 1 ? 1 : -1;
                        double bx = s > 0 ? sx + o.w : sx - 1;
                        put.p(bx, y, o.P[2]); put.p(bx + s, y - 1, o.P[2]); put.p(bx + s * 2, y - 2, o.P[3]); put.p(bx + s, y, o.P[0]);
                        if ((t / 5) % 3 == 0) put.p(bx, y + 1, "#8ac060");
                    }
                }
                put.p(o.x, o.y - o.h - 1, o.P[3]);
            }
            for (Object[] fs : fish) {
                int fy = (int) fs[0], sp = (int) fs[3];
                double u = (((double) fs[1]) + f / (double) NF) % 1, x = sp > 0 ? -3 + u * (B.W + 6) : B.W + 3 - u * (B.W + 6);
                long y = fy + Math.round(Math.sin(u * 12));
                String col = (String) fs[2];
                put.p(x, y, col); put.p(x - sp, y, col); put.p(x - sp * 2, y - 1, col); put.p(x - sp * 2, y + 1, col); put.p(x + sp, y, "#101010");
            }
            for (Object[] cb : crabs) {
                long st = Math.round(Math.sin(ph + (double) cb[2]) * 1.5);
                double x = (int) cb[0] + st;
                int y = (int) cb[1], lg = f % 2;
                String col = (String) cb[3];
                for (int i = -2; i <= 2; i++) put.p(x + i, y, col);
                for (int i = -1; i <= 1; i++) put.p(x + i, y - 1, col);
                put.p(x - 1, y - 2, "#101010"); put.p(x + 1, y - 2, "#101010"); put.p(x - 3, y - 1 - lg, col); put.p(x + 3, y - 1 - (1 - lg), col);
                put.p(x - 3, y + 1, "#8a2a18"); put.p(x + 3, y + 1, "#8a2a18"); put.p(x - 2, y + 1, "#8a2a18"); put.p(x + 2, y + 1, "#8a2a18");
            }
            c.anim[f] = B.image(b);
        }
        c.animRate = 4;
        c.cv = B.image();
    }
}
