package map;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Room doors, ported from the web version: a heavy carved stone block in every room/corridor opening that works like a
 * portcullis. It opens on approach, seals an active combat room, and reopens after victory.
 * Top/bottom walls show the carved front (L1 demon maw, L2 moss golem, L3 sea god, L4 arcane eye, L5 two winged demon
 * statues with crossed greatswords); left/right walls show the slab from above, sliding up into the wall.
 */
final class Gates {
    static final int T = 32, PXS = 2;

    static final class Part {
        String ty, c;
        double x, y, vx, vy, g, t, life = 1, ph, s, r, floor;
        boolean hasFloor, hit, lava, bounce;
    }

    static final class Gate {
        Room r;
        char sd;
        int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y0 = Integer.MAX_VALUE, y1 = Integer.MIN_VALUE;
        double cx, cy, base, o, tg, mv, acc, wf;
        /** level 5: sword pose (0 = blades crossed over the doorway, 1 = raised), its speed, the clash flash, spark timer */
        double swp, swv, flash, scr;
        boolean vb;
        boolean locked;
        boolean wasLocked;
        double transition;
        final List<Part> ps = new ArrayList<>();
    }

    private final Level L;
    private final int li;
    final List<Gate> list = new ArrayList<>();

    Gates(Level L) {
        this.L = L;
        this.li = L.li;
        Map<String, Gate> m = new LinkedHashMap<>();
        for (int k = 0; k < L.tiles.length; k++) {
            int d = L.doorOf[k];
            if (d < 0) {
                continue;
            }
            Room r = L.rooms.get(d);
            int x = k % L.W, y = k / L.W;
            char sd = x < r.x0 ? 'L' : x >= r.x0 + r.w ? 'R' : y < r.y0 ? 'T' : 'B';
            Gate o = m.computeIfAbsent(d + "" + sd, q -> new Gate());
            o.r = r;
            o.sd = sd;
            o.x0 = Math.min(o.x0, x);
            o.x1 = Math.max(o.x1, x);
            o.y0 = Math.min(o.y0, y);
            o.y1 = Math.max(o.y1, y);
        }
        for (Gate o : m.values()) {
            o.cx = (o.x0 + o.x1 + 1) / 2.0 * T;
            o.cy = (o.y0 + o.y1 + 1) / 2.0 * T;
            o.base = (o.sd == 'T' || o.sd == 'B') ? (o.y1 + 1) * T : o.cy;
            list.add(o);
        }
    }

    static boolean side(Gate g) {
        return g.sd == 'L' || g.sd == 'R';
    }

    /**
     * The door whose slab line holds this map point, or null. The slab line is the middle strip of the doorway, right
     * across the passage: bullets stop there whether the stone is up or down.
     */
    Gate at(double x, double y) {
        for (Gate g : list) {
            if (x < g.x0 * T || x >= (g.x1 + 1) * T || y < g.y0 * T || y >= (g.y1 + 1) * T) {
                continue;
            }
            double v = side(g) ? x - g.x0 * T : y - g.y0 * T;
            if (v >= 8 && v <= 24) {
                return g;
            }
        }
        return null;
    }

    /** everything a door can cover while it moves, in map units: {x0, y0, x1, y1} */
    double[] bounds(Gate g) {
        double X0 = g.x0 * T, X1 = (g.x1 + 1) * T;
        if (side(g)) {
            return new double[]{g.cx - 20, g.y0 * T - 6, g.cx + 20, (g.y1 + 1) * T + 4};
        }
        if (li == 4) { // the two statues with their swords raised
            return new double[]{X0 - 72, g.base - 170, X1 + 72, g.base + 8};
        }
        return new double[]{X0 - 10, g.base - (gLift(g.sd) + gateHb(g.sd) + GHEAD[li] + 6) * PXS, X1 + 10, g.base + 6};
    }

    // ------------------------------------------------------------ palettes

    static final String[][] DOORP_FR = {{"#5a564c", "#3e3a34", "#7a7468"}, {"#5e6a5c", "#3a443a", "#7c887a"}, {"#4a6a70", "#2a4a50", "#6a8a90"},
        {"#4a4252", "#2e2838", "#6a6274"}, {"#4e3e3a", "#2e2220", "#6e5a52"}};
    static final String[] DOORP_OUT = {"#140c08", "#0e140c", "#061418", "#0a060e", "#050304"};
    static final String[][] GST = {{"#8a7a4e", "#6a5a3a", "#4a3e26", "#241c10"}, {"#7c887a", "#5e6a5c", "#3a443a", "#222a22"},
        {"#6a9aba", "#4a7a9a", "#2e5470", "#1a3448"}, {"#b080f0", "#7a4ab0", "#4a2a78", "#2a1648"}, {"#4a3e48", "#2e262c", "#1a1418", "#0a0608"}};
    static final int[] GHEAD = {4, 0, 4, 4, 5};

    static int gateHb(char sd) {
        return sd == 'T' ? 26 : 20;
    }

    static int gLift(char sd) {
        return sd == 'T' ? 22 : 16;
    }

    private static void gMir(Spr P, int W, int x, int y, String c) {
        P.p(x, y, c);
        P.p(W - 1 - x, y, c);
    }

    interface In {
        boolean at(int x, int y);
    }

    // ------------------------------------------------------------ front block sprite (top and bottom walls)

    private void paintGate(Spr P, int W, int Hs, int v, List<int[]> G) {
        String[] S = GST[li];
        int y0 = GHEAD[li], cx = W / 2, Hb = Hs - y0;
        Clusters.R R = Clusters.mkRng(li * 71 + W + Hs * 3);
        java.util.function.Consumer<In> fill = inside -> {
            for (int y = y0; y < Hs; y++) {
                for (int x = 0; x < W; x++) {
                    if (!inside.at(x, y)) {
                        continue;
                    }
                    int e = !inside.at(x - 1, y) ? 0 : !inside.at(x + 1, y) ? 2 : (y == y0 || !inside.at(x, y - 1)) ? 0 : y == Hs - 1 ? 3 : 1;
                    boolean inner = inside.at(x - 2, y) && inside.at(x + 2, y) && inside.at(x, y - 2) && inside.at(x, y + 2);
                    String bev = e == 1 && !inner ? ((!inside.at(x - 2, y) || !inside.at(x, y - 2)) ? S[0] : S[2]) : null;
                    String col;
                    if (e != 1) {
                        col = S[e];
                    } else if (bev != null) {
                        col = bev;
                    } else {
                        col = R.n() < .05 ? S[0] : R.n() < .06 ? S[2] : S[1];
                    }
                    P.p(x, y, col);
                }
            }
        };
        Glow glow = (x, y, c) -> {
            P.p(x, y, c);
            G.add(new int[]{x, y, 0});
        };
        if (li == 0) { // Demon's Maw: horns, angry brows, ember eyes, nostrils, upper teeth hanging over an open mouth
            int mt = Hs - 5;
            fill.accept((x, y) -> x >= 1 && x <= W - 2 && !(y == y0 && (x < 3 || x > W - 4)) && !(y >= mt && x >= 4 && x <= W - 5));
            Object[][] horns = {{6, 3, "#d8c8a0"}, {7, 3, "#a8946a"}, {5, 2, "#d8c8a0"}, {6, 2, "#a8946a"}, {4, 1, "#d8c8a0"}, {5, 1, "#a8946a"}, {3, 0, "#d8c8a0"}};
            for (Object[] h : horns) {
                gMir(P, W, (Integer) h[0], (Integer) h[1], (String) h[2]);
            }
            for (int i = 0; i < 10; i++) {
                int x = 8 + i, y = y0 + 3 + (int) Math.floor(i * .4);
                gMir(P, W, x, y - 1, S[0]);
                gMir(P, W, x, y, S[3]);
                gMir(P, W, x, y + 1, S[3]);
            }
            P.e(15.5, y0 + 9.5, 3.4, 1.7, "#140c06");
            P.e(W - 15.5, y0 + 9.5, 3.4, 1.7, "#140c06");
            for (int x : new int[]{14, 15, 16}) {
                for (int xx : new int[]{x, W - 1 - x}) {
                    glow.at(xx, y0 + 9, x == 15 ? "#fff0a0" : "#ff9a20");
                }
            }
            for (int y = y0 + 8; y < y0 + 13; y++) {
                P.p(cx - 1, y, S[0]);
                P.p(cx, y, S[2]);
            }
            for (int x : new int[]{cx - 3, cx - 2, cx + 1, cx + 2}) {
                P.p(x, y0 + 13, S[3]);
            }
            P.ln(8, y0 + 11, 11, y0 + 15, S[3]);
            P.ln(W - 9, y0 + 11, W - 12, y0 + 15, S[3]);
            for (int x = 4; x <= W - 5; x++) {
                P.p(x, mt - 1, S[3]);
                P.p(x, mt - 2, S[2]);
            }
            for (int tx = 5; tx + 2 <= W - 6; tx += 4) {
                boolean fang = (tx >= 10 && tx <= 12) || (tx >= W - 15 && tx <= W - 13);
                int n = fang ? 5 : 4;
                for (int r = 0; r < n; r++) {
                    int[] ks = r < 2 ? new int[]{0, 1, 2} : fang && r < 4 ? new int[]{1, 2} : new int[]{1};
                    for (int k : ks) {
                        P.p(tx + k, mt + r, k == 0 ? "#f0e6c0" : k == 1 ? "#e0d4a8" : "#b0a070");
                    }
                }
            }
        }
        if (li == 1) { // Moss Golem: cracked stone, heavy moss, closed or glowing eyes, vines over the face
            fill.accept((x, y) -> !((y < y0 + 2 && (x < 2 || x > W - 3)) || (y == y0 + 2 && (x == 0 || x == W - 1))));
            for (int k = 0; k < 5; k++) {
                int x = 2 + (int) Math.floor(R.n() * (W - 4)), y = y0 + 2 + (int) Math.floor(R.n() * (Hb - 4));
                for (int i = 0; i < 8; i++) {
                    if (P.g(x, y) != 0) {
                        P.p(x, y, S[3]);
                    }
                    x += R.n() < .5 ? -1 : 1;
                    y += R.n() < .5 ? 1 : 0;
                    if (x < 1 || x > W - 2 || y > Hs - 2) {
                        break;
                    }
                }
            }
            String[] M = {"#3e6a2a", "#5a8a34", "#78a844", "#2a4a1e"};
            double[] mp = {.9, .8, .6, .35, .15};
            for (int y = y0; y < y0 + 5; y++) {
                for (int x = 0; x < W; x++) {
                    if (P.g(x, y) != 0 && R.n() < mp[y - y0]) {
                        P.p(x, y, M[(int) (Clusters.H2(x, y) % 3)]);
                    }
                }
            }
            for (int i = 0; i < 7; i++) {
                int x = 1 + (int) Math.floor(R.n() * (W - 2)), n = 2 + (int) Math.floor(R.n() * 5);
                for (int y = y0 + 3; y < y0 + 3 + n; y++) {
                    if (P.g(x, y) != 0) {
                        P.p(x, y, M[(y + x) % 2 != 0 ? 0 : 3]);
                    }
                }
            }
            for (int y = y0 + 4; y < Hs - 3; y++) {
                for (int x : new int[]{0, 1, W - 2, W - 1}) {
                    if (P.g(x, y) != 0 && R.n() < .45) {
                        P.p(x, y, M[(x + y) % 3]);
                    }
                }
            }
            int b = y0 + (int) Math.round(Hb * .25);
            for (int x = cx - 12; x < cx + 12; x++) {
                P.p(x, b, S[0]);
                P.p(x, b + 1, S[3]);
            }
            for (int ex : new int[]{cx - 9, cx + 4}) {
                if (v != 0) {
                    for (int x = ex; x < ex + 5; x++) {
                        for (int y = b + 2; y <= b + 4; y++) {
                            P.p(x, y, "#141a14");
                        }
                    }
                    for (int x = ex + 1; x < ex + 4; x++) {
                        glow.at(x, b + 3, x == ex + 2 ? "#e0ffb0" : "#9aff5a");
                    }
                } else {
                    for (int x = ex; x < ex + 5; x++) {
                        P.p(x, b + 3, S[3]);
                    }
                }
            }
            for (int y = b + 2; y < b + 8; y++) {
                P.p(cx - 2, y, S[0]);
                P.p(cx - 1, y, S[1]);
                P.p(cx, y, S[1]);
                P.p(cx + 1, y, S[2]);
            }
            for (int x = cx - 2; x < cx + 2; x++) {
                P.p(x, b + 8, S[3]);
            }
            int my = Math.min(Hs - 3, b + 11);
            for (int x = cx - 7; x < cx + 7; x++) {
                P.p(x, my, S[3]);
            }
            P.p(cx - 8, my + 1, S[3]);
            P.p(cx + 7, my + 1, S[3]);
            int[][] vines = {{4, 1}, {W - 5, -1}, {cx + 9, -1}};
            for (int[] vv : vines) {
                int x = vv[0], dir = vv[1];
                for (int y = y0 + 3; y < Hs - 1; y++) {
                    x += (y % 3 == 0 ? dir : 0);
                    if (x < 0 || x >= W) {
                        break;
                    }
                    P.p(x, y, "#2e5a24");
                    if (y % 4 == 1) {
                        P.p(x + 1, y, "#6ab048");
                        P.p(x - 1, y + 1, "#4a8a3a");
                    }
                }
            }
        }
        if (li == 2) { // Sea Deity: shell crown, serene closed eyes, curling wave beard, barnacles and weed
            fill.accept((x, y) -> !((y < y0 + 2 && (x < 2 || x > W - 3)) || (y == y0 + 2 && (x == 0 || x == W - 1))));
            int[][] crown = {{cx - 11, 2}, {cx - 6, 3}, {cx - 1, 4}, {cx + 4, 3}, {cx + 9, 2}};
            for (int[] c : crown) {
                for (int k = 0; k < c[1]; k++) {
                    P.p(c[0], y0 - 1 - k, k == c[1] - 1 ? "#e8f4ff" : "#8ab8d8");
                    P.p(c[0] + 1, y0 - 1 - k, "#4a7a9a");
                }
            }
            for (int x = cx - 13; x < cx + 13; x++) {
                P.p(x, y0, (x & 1) != 0 ? "#8ab8d8" : "#e0c890");
            }
            for (int s : new int[]{-1, 1}) {
                int bx = s < 0 ? cx - 11 : cx + 4;
                for (int i = 0; i < 7; i++) {
                    P.p(bx + i, y0 + 4 + ((i == 0 || i == 6) ? 1 : 0), S[0]);
                }
                int ex = s < 0 ? cx - 10 : cx + 4;
                for (int[] d : new int[][]{{0, 6}, {1, 7}, {2, 7}, {3, 7}, {4, 7}, {5, 6}}) {
                    P.p(ex + d[0], y0 + d[1], S[3]);
                }
                for (int dx = 1; dx < 5; dx++) {
                    P.p(ex + dx, y0 + 6, S[0]);
                }
                P.p(ex + 1, y0 + 8, S[2]);
                P.p(ex + 4, y0 + 8, S[2]);
            }
            for (int y = y0 + 6; y < y0 + 12; y++) {
                P.p(cx - 1, y, S[0]);
                P.p(cx, y, S[2]);
                P.p(cx + 1, y, S[3]);
            }
            P.p(cx - 2, y0 + 12, S[3]);
            P.p(cx + 2, y0 + 12, S[3]);
            for (int x = cx - 1; x < cx + 2; x++) {
                P.p(x, y0 + 12, S[2]);
            }
            for (int i = 0; i < 7; i++) {
                gMir(P, W, cx - 3 - i, y0 + 13 + (i > 4 ? 1 : 0), S[3]);
                gMir(P, W, cx - 3 - i, y0 + 12 + (i > 4 ? 1 : 0), S[0]);
            }
            for (int x = cx - 2; x < cx + 2; x++) {
                P.p(x, y0 + 14, S[3]);
            }
            int bt = y0 + 15;
            for (int y = bt; y < Hs; y++) {
                double hw = 14 - (y - bt) * .7;
                for (int x = (int) Math.ceil(cx - hw); x < cx + hw; x++) {
                    int r = (y - bt) % 3, q = (x + ((y - bt) / 3) * 2 + 40) % 4;
                    P.p(x, y, r == 0 ? (q < 2 ? S[0] : "#5a8ab0") : r == 1 ? S[1] : (q == 3 ? S[3] : "#3e6a8a"));
                }
            }
            int[][] barn = {{2, y0 + 3}, {3, y0 + 5}, {W - 4, Hs - 4}, {W - 3, Hs - 6}, {3, Hs - 4}, {W - 6, y0 + 3}};
            for (int[] q : barn) {
                int x = q[0], y = q[1];
                P.p(x, y, "#4a4038");
                P.p(x - 1, y, "#e8e0d0");
                P.p(x + 1, y, "#e8e0d0");
                P.p(x, y - 1, "#e8e0d0");
                P.p(x, y + 1, "#b8ac98");
            }
            for (int x : new int[]{1, W - 2}) {
                for (int y = y0 + 6; y < y0 + 13; y++) {
                    P.p(x + ((y >> 1) & 1) * (x < 5 ? 1 : -1), y, (y & 1) != 0 ? "#3a9a5a" : "#2a6a44");
                }
            }
        }
        if (li == 3) { // Arcane Eye: amethyst block with crystal points, one giant carved eye and runes around it
            fill.accept((x, y) -> true);
            for (int px : new int[]{cx - 13, cx - 1, cx + 11}) {
                int h = px == cx - 1 ? 4 : 3;
                for (int r = 0; r < h; r++) {
                    int hw = h - 1 - r;
                    for (int x = px - hw; x <= px + hw + 1; x++) {
                        P.p(x, y0 - 1 - r, x <= px ? "#e0c0ff" : S[1]);
                    }
                }
            }
            for (int y = y0; y < Hs; y++) {
                for (int x = 1; x < W - 1; x++) {
                    int k = (x + y * 2) % 13;
                    if (k == 0) {
                        P.p(x, y, S[0]);
                    } else if (k < 4 && x < cx) {
                        P.p(x, y, "#9a6ad8");
                    } else if (k > 9 && x > cx) {
                        P.p(x, y, S[2]);
                    }
                }
            }
            int ey = y0 + (int) Math.round(Hb * .42);
            for (int d = -11; d <= 10; d++) {
                int x = (int) Math.round(cx + d);
                int h = (int) Math.round(4.6 * (1 - Math.pow((d + .5) / 11.2, 2)));
                if (h < 0) {
                    continue;
                }
                for (int y = ey - h - 1; y <= ey + h + 1; y++) {
                    P.p(x, y, (y == ey - h - 1 || y == ey + h + 1) ? S[3] : v != 0 ? ((Math.abs(d + .5) > 8 || y == ey - h || y == ey + h) ? "#c8b0e8" : "#f0e8ff") : S[2]);
                }
                if (v == 0) {
                    int ly = ey + (int) Math.round((1 - Math.pow((d + .5) / 10.5, 2)) * 1.2);
                    P.p(x, ly, S[3]);
                    if (d % 3 == 0 && Math.abs(d) < 9) {
                        P.p(x, ly + 1, S[3]);
                    }
                }
            }
            if (v != 0) {
                P.e(cx, ey + .5, 3.8, 3.8, "#7a2ab0");
                P.e(cx, ey + .5, 2.8, 2.8, "#c060ff");
                for (int y = ey - 2; y <= ey + 2; y++) {
                    glow.at(cx - 1, y, "#1a0a2a");
                    glow.at(cx, y, "#1a0a2a");
                }
                for (int[] q : new int[][]{{cx - 2, ey - 1}, {cx + 1, ey + 1}, {cx - 2, ey + 1}, {cx + 1, ey - 1}}) {
                    glow.at(q[0], q[1], "#e080ff");
                }
                P.p(cx + 2, ey - 2, "#ffffff");
            }
            int[][] RU = {{1, 0, 1, 0, 1, 0, 1, 1, 1}, {1, 1, 0, 0, 1, 0, 0, 1, 1}, {0, 1, 0, 1, 1, 1, 0, 1, 0}, {1, 0, 0, 1, 1, 0, 1, 0, 1}, {1, 1, 1, 0, 0, 1, 0, 1, 0}, {0, 1, 1, 1, 0, 0, 0, 1, 1}};
            int[][] at = {{cx - 20, ey - 4}, {cx - 20, ey + 2}, {cx + 17, ey - 4}, {cx + 17, ey + 2}, {cx - 9, Hs - 4}, {cx + 6, Hs - 4}};
            for (int i = 0; i < at.length; i++) {
                for (int k = 0; k < 9; k++) {
                    if (RU[i][k] != 0) {
                        int x = at[i][0] + k % 3, y = at[i][1] + k / 3;
                        P.p(x, y, "#5a2a8a");
                        G.add(new int[]{x, y, 1});
                    }
                }
            }
        }
    }

    interface Glow {
        void at(int x, int y, String c);
    }

    private static final Map<String, BufferedImage[]> GSP = new HashMap<>();

    /** {block, glow frame 0, glow frame 1} */
    private BufferedImage[] gateSpr(int W, int Hs, int v) {
        String key = li + "_" + W + "_" + Hs + "_" + v;
        BufferedImage[] c = GSP.get(key);
        if (c != null) {
            return c;
        }
        List<int[]> G = new ArrayList<>();
        Spr P = new Spr(W, Hs);
        paintGate(P, W, Hs, v, G);
        BufferedImage b = Pix.managed(P.img(DOORP_OUT[li]));
        BufferedImage[] out = {b, null, null};
        if (!G.isEmpty()) {
            for (int f = 0; f < 2; f++) {
                Spr Q = new Spr(W, Hs);
                for (int i = 0; i < G.size(); i++) {
                    int[] q = G.get(i);
                    String col = li == 4 ? ((i + f) % 3 == 0 ? "#ffd060" : "#ff6a1e") : li == 3 ? (q[2] != 0 ? "#f0b0ff" : "#ff80ff") : li == 1 ? (i % 3 == 1 ? "#e0ffb0" : "#9aff5a") : (i % 3 == 1 ? "#fff0a0" : "#ff9a20");
                    Q.p(q[0], q[1], col);
                }
                out[1 + f] = Pix.managed(Q.img(null));
            }
        }
        GSP.put(key, out);
        return out;
    }

    /** L1 lower jaw: a flat threshold with upward teeth (drawn on the floor layer so the player walks over it). */
    private static BufferedImage sprJaw(int W) {
        String key = "jaw" + W;
        BufferedImage[] c = GSP.get(key);
        if (c != null) {
            return c[0];
        }
        String[] S = GST[0];
        Spr P = new Spr(W, 7);
        for (int y = 0; y < 7; y++) {
            for (int x = 0; x < W; x++) {
                if (x < 4 || x > W - 5) {
                    P.p(x, y, y == 0 ? S[0] : S[1]);
                    continue;
                }
                if (y >= 3) {
                    P.p(x, y, y < 5 ? (y == 3 ? "#8a2a18" : "#5a1a10") : y == 5 ? S[2] : S[3]);
                }
            }
        }
        for (int tx = 7; tx + 2 <= W - 6; tx += 4) {
            for (int r = 0; r < 3; r++) {
                int[] ks = r == 0 ? new int[]{1} : new int[]{0, 1, 2};
                for (int k : ks) {
                    P.p(tx + k, r, k == 0 ? "#f0e6c0" : k == 1 ? "#e0d4a8" : "#b0a070");
                }
            }
        }
        BufferedImage im = Pix.managed(P.img(DOORP_OUT[0]));
        GSP.put(key, new BufferedImage[]{im});
        return im;
    }

    /** side slab (left/right walls) seen from above, with a short front face at its south end: {slab, glow or null} */
    private BufferedImage[] slabSpr(int Lh) {
        String key = "slab" + li + "_" + Lh;
        BufferedImage[] c = GSP.get(key);
        if (c != null) {
            return c;
        }
        String[] S = GST[li];
        int W = 14, H = Lh + 6;
        Clusters.R R = Clusters.mkRng(li * 53 + Lh);
        List<int[]> G = new ArrayList<>();
        Spr P = new Spr(W, H);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                boolean face = y >= Lh;
                int e = x == 0 ? 0 : x == W - 1 ? 2 : y == 0 ? 0 : face ? (y == Lh ? 3 : 2) : 1;
                String col;
                if (e != 1) {
                    col = S[e];
                } else if (x == 1 || y == 1) {
                    col = S[0];
                } else if (x == W - 2) {
                    col = S[2];
                } else {
                    col = R.n() < .04 ? S[0] : R.n() < .05 ? S[2] : S[1];
                }
                P.p(x, y, col);
            }
        }
        if (li == 0) {
            for (int y = 2; y < Lh - 2; y += 3) {
                P.p(1, y, "#e0d4a8");
                P.p(2, y + 1, "#b0a070");
                P.p(W - 2, y + 1, "#e0d4a8");
                P.p(W - 3, y + 2, "#b0a070");
            }
            for (int y = 1; y < Lh - 1; y++) {
                P.p(6, y, S[3]);
            }
            for (int x : new int[]{4, 9}) {
                P.p(x, Lh + 2, "#ff9a20");
                G.add(new int[]{x, Lh + 2});
            }
        }
        if (li == 1) {
            String[] M = {"#3e6a2a", "#5a8a34", "#78a844"};
            for (int y = 0; y < H; y++) {
                for (int x = 0; x < W; x++) {
                    if (R.n() < (y < Lh ? .35 : .15)) {
                        P.p(x, y, M[(x + y) % 3]);
                    }
                }
            }
            int x = 3;
            for (int y = 0; y < Lh; y++) {
                x += y % 5 == 0 ? (x < 7 ? 1 : -1) : 0;
                P.p(x, y, "#2e5a24");
                if (y % 4 == 2) {
                    P.p(x + 1, y, "#6ab048");
                }
            }
        }
        if (li == 2) {
            for (int y = 3; y < Lh; y += 5) {
                for (int x = 1; x < W - 1; x++) {
                    P.p(x, y + Math.round(Math.sin(x * .9)), S[0]);
                }
            }
            for (int[] q : new int[][]{{3, 6}, {10, 20}, {4, 33}, {9, Lh - 3}}) {
                P.p(q[0], q[1], "#4a4038");
                P.p(q[0] - 1, q[1], "#e8e0d0");
                P.p(q[0] + 1, q[1], "#e8e0d0");
            }
        }
        if (li == 3) {
            for (int y = 0; y < Lh; y++) {
                for (int x = 1; x < W - 1; x++) {
                    int kk = (x + y * 2) % 11;
                    if (kk == 0) {
                        P.p(x, y, S[0]);
                    } else if (kk > 8) {
                        P.p(x, y, S[2]);
                    }
                }
            }
            int m = Lh / 2;
            for (int y = m - 7; y <= m + 7; y++) {
                int hw = (int) Math.round(3 * (1 - Math.pow((y - m) / 7.5, 2)));
                for (int x = 7 - hw; x <= 6 + hw; x++) {
                    P.p(x, y, S[2]);
                }
            }
            for (int y = m - 6; y <= m + 6; y++) {
                P.p(6, y, S[3]);
            }
            for (int y : new int[]{m - 14, m + 12}) {
                P.p(6, y, "#5a2a8a");
                P.p(7, y + 1, "#5a2a8a");
                G.add(new int[]{6, y});
                G.add(new int[]{7, y + 1});
            }
        }
        if (li == 4) {
            for (int k = 0; k < 4; k++) {
                int x = 2 + (int) Math.floor(R.n() * 10), y = 2 + (int) Math.floor(R.n() * (Lh - 4));
                for (int i = 0; i < 7; i++) {
                    P.p(x, y, "#3a0a04");
                    G.add(new int[]{x, y});
                    x += R.n() < .5 ? -1 : 1;
                    y += R.n() < .6 ? 1 : -1;
                    if (x < 1 || x > W - 2 || y < 1 || y > H - 2) {
                        break;
                    }
                }
            }
        }
        BufferedImage b = Pix.managed(P.img(DOORP_OUT[li]));
        BufferedImage gl = null;
        if (!G.isEmpty()) {
            Spr Q = new Spr(W, H);
            for (int i = 0; i < G.size(); i++) {
                int[] q = G.get(i);
                Q.p(q[0], q[1], li == 4 ? (i % 3 != 0 ? "#ff6a1e" : "#ffd060") : li == 3 ? "#f0b0ff" : "#ff9a20");
            }
            gl = Pix.managed(Q.img(null));
        }
        BufferedImage[] out = {b, gl};
        GSP.put(key, out);
        return out;
    }

    // ------------------------------------------------------------ motion and particles

    private static double rnd(double a, double b) {
        return a + Math.random() * (b - a);
    }

    private Part gPart(Gate g) {
        return gPart(g, 60);
    }

    private Part gPart(Gate g, int cap) {
        Part q = new Part();
        if (g.ps.size() < cap) {
            g.ps.add(q);
        }
        return q;
    }

    /** where the moving edge of the block is (map coords): {x0, x1, y, top} */
    double[] gateEdge(Gate g) {
        if (!side(g)) {
            int off = (int) Math.round(g.o * gLift(g.sd));
            return new double[]{g.x0 * T + PXS, (g.x1 + 1) * T - PXS, g.base - ((li == 0 ? 3 : 0) + off) * PXS, g.base - ((li == 0 ? 3 : 0) + off + gateHb(g.sd)) * PXS};
        }
        int Lh = (g.y1 - g.y0 + 1) * T / PXS - 6, off = (int) Math.round(g.o * (Lh + 6));
        return new double[]{g.cx - 6 * PXS, g.cx + 6 * PXS, g.y0 * T + (Lh + 6 - off) * PXS, g.y0 * T};
    }

    /** a door near the player just slammed shut this frame (the camera may shake a little), and how hard */
    boolean slam;
    double slamK;

    void update(double dt, double px, double py) {
        slam = false;
        slamK = 0;
        for (Gate g : list) {
            boolean near;
            if (!side(g)) {
                near = Math.abs(px - g.cx) < 2 * T && Math.abs(py - (g.base - T / 2.0)) < 2.8 * T;
            } else {
                near = Math.abs(py - g.cy) < 2 * T && Math.abs(px - g.cx) < 2.8 * T;
            }
            double was = g.o;
            boolean close = Math.hypot(px - g.cx, py - g.cy) < 360;
            g.wasLocked = g.locked;
            g.locked = g.r.isLocked() || (g.r.isBoss() && L.cleared < L.normalCount);
            if (g.wasLocked && !g.locked) g.transition = .35;
            g.transition = Math.max(0, g.transition - dt);
            g.tg = !g.locked && near ? 1 : 0;
            g.o = g.tg > g.o ? Math.min(1, g.o + dt * 2.6) : g.tg < g.o ? Math.max(0, g.o - dt * 6.5) : g.o;
            g.mv = (g.o - was) / Math.max(dt, 1e-3);
            if (was > 0 && g.o == 0 && Math.hypot(px - g.cx, py - g.cy) < 200 && !(li == 4 && !side(g))) {
                slam = true;
                slamK = Math.max(slamK, .12);
            }
            if (li == 4 && !side(g)) {
                dmSwing(g, dt, px, py, close);
            }
            if (!close) {
                g.ps.clear();
                continue;
            }
            if (was > 0 && g.o == 0) {
                if (!(li == 4 && !side(g))) {
                    double[] e = gateEdge(g);
                    for (int i = 0; i < 14; i++) {
                        Part q = gPart(g);
                        q.ty = "dust";
                        q.x = rnd(e[0], e[1]);
                        q.y = e[2] - rnd(0, 4);
                        q.vx = rnd(-40, 40);
                        q.vy = rnd(-30, -5);
                        q.g = 60;
                        q.life = rnd(.5, .9);
                        q.c = i % 2 != 0 ? "#8a7a5a" : "#5a4a32";
                    }
                }
                g.vb = false;
            }
            // themed effects
            g.acc += dt;
            boolean mov = (li == 4 && !side(g)) ? Math.abs(g.swv) > .3 : Math.abs(g.mv) > .05, open = g.o > .98;
            double[] e = gateEdge(g);
            double rate = mov ? (li == 2 ? 24 : li == 3 ? 30 : li == 4 ? 16 : 18) : open ? (li == 1 ? 4 : li == 2 ? 4 : li == 3 ? 3 : li == 4 ? 6 : 2.5) : (li == 4 ? 1.2 : 0);
            while (rate > 0 && g.acc > 1 / rate) {
                g.acc -= 1 / rate;
                if (li == 0) {
                    Part q = gPart(g);
                    q.ty = "dust";
                    q.x = rnd(e[0], e[1]);
                    q.y = mov && Math.random() < .5 ? e[3] : e[2];
                    q.vx = rnd(-10, 10);
                    q.vy = rnd(10, 40);
                    q.g = 120;
                    q.life = rnd(.5, 1);
                    q.c = Math.random() < .5 ? "#a89870" : "#6a5a3a";
                }
                if (li == 1) {
                    Part q = gPart(g);
                    if (open) {
                        q.ty = "leaf";
                        q.x = rnd(e[0], e[1]);
                        q.y = e[2];
                        q.vx = rnd(-12, 12);
                        q.vy = rnd(15, 30);
                        q.life = rnd(1.4, 2);
                        q.c = new String[]{"#4a8a3a", "#6ab048", "#8ac850"}[(int) (Math.random() * 3)];
                        q.ph = Math.random() * 6;
                    } else {
                        q.ty = "dust";
                        q.x = rnd(e[0], e[1]);
                        q.y = e[2];
                        q.vx = rnd(-8, 8);
                        q.vy = rnd(20, 40);
                        q.g = 140;
                        q.life = rnd(.4, .8);
                        q.c = Math.random() < .5 ? "#5a8a34" : "#7c887a";
                    }
                }
                if (li == 2) {
                    Part q = gPart(g);
                    if (mov) {
                        q.ty = "bub";
                        q.x = rnd(e[0], e[1]);
                        q.y = e[2];
                        q.vx = rnd(-6, 6);
                        q.vy = rnd(-40, -20);
                        q.life = rnd(.6, 1.1);
                        q.s = Math.random() < .3 ? 2 : 1;
                        q.ph = Math.random() * 6;
                    } else {
                        q.ty = "drip";
                        q.x = rnd(e[0], e[1]);
                        q.y = e[2];
                        q.vy = 20;
                        q.g = 500;
                        q.life = 2;
                        q.hasFloor = true;
                        q.floor = side(g) ? e[2] + 6 : g.base - 2;
                    }
                }
                if (li == 3) {
                    Part q = gPart(g);
                    q.ty = "spk";
                    q.x = mov ? rnd(e[0], e[1]) : g.cx + rnd(-14, 14);
                    q.y = mov ? e[2] + rnd(-2, 8) : e[3] + rnd(4, 30);
                    q.vx = rnd(-8, 8);
                    q.vy = mov ? rnd(-6, 6) : rnd(-14, -4);
                    q.life = rnd(.6, 1.1);
                    q.ph = Math.random() * 6;
                }
                boolean sd5 = side(g);
                if (li == 4 && !sd5) {
                    dmParticles(g, mov, open);
                }
                if (li == 4 && sd5) {
                    if (mov && Math.random() < .45) {
                        Part q = gPart(g);
                        q.ty = "smoke";
                        q.x = rnd(e[0], e[1]);
                        q.y = e[3] + 4;
                        q.vx = rnd(-6, 6);
                        q.vy = rnd(-30, -16);
                        q.life = rnd(.8, 1.2);
                        q.r = rnd(2, 4);
                    } else if (mov || (!open && Math.random() < .5)) {
                        Part q = gPart(g);
                        q.ty = "drip";
                        q.x = rnd(e[0], e[1]);
                        q.y = e[2];
                        q.vy = 10;
                        q.g = 420;
                        q.life = 2;
                        q.lava = true;
                        q.hasFloor = true;
                        q.floor = e[2] + 6;
                    } else if (open) {
                        Part q = gPart(g);
                        q.ty = "ember";
                        q.x = rnd(e[0], e[1]);
                        q.y = e[2];
                        q.vx = rnd(-50, 50);
                        q.vy = rnd(-120, -60);
                        q.g = 180;
                        q.life = rnd(.6, 1.1);
                    }
                }
            }
            for (Part q : g.ps) {
                q.t += dt;
                q.vy += q.g * dt;
                q.x += q.vx * dt;
                q.y += q.vy * dt;
                if (q.bounce && q.hasFloor && q.y >= q.floor && q.vy > 0) { // sparks skip along the floor
                    q.y = q.floor;
                    q.vy = -q.vy * .32;
                    q.vx *= .55;
                    if (q.vy > -35) {
                        q.vy = 0;
                        q.g = 0;
                        q.vx *= .5;
                        q.bounce = false;
                        q.hit = true;
                        q.t = Math.max(q.t, q.life - .18);
                    }
                    continue;
                }
                if (q.hasFloor && q.y >= q.floor && !q.hit) {
                    q.hit = true;
                    q.y = q.floor;
                    q.vy = 0;
                    q.g = 0;
                    q.vx = 0;
                    q.t = Math.max(q.t, q.life - .25);
                }
            }
            g.ps.removeIf(q -> q.t >= q.life || q.ty == null);
        }
    }

    // ------------------------------------------------------------ drawing

    private static int U(String s) {
        return Util.c(s);
    }

    void drawGatePs(MapRenderer M, Gate g, double time) {
        if (g.flash > .5 && li == 4 && !side(g)) { // the white star of the clash, for a few frames
            double[] c = dmCross(g);
            double f = (g.flash - .5) / .5, L = 12 + 36 * f, cx = Math.round(c[0]), cy = Math.round(c[1]);
            M.hRa(cx - L, cy, (int) (2 * L) + 1, 1, "#ffe9a8", .95);
            M.hRa(cx, cy - L * .8, 1, (int) (1.6 * L) + 1, "#ffe9a8", .95);
            M.hRa(cx - L * .55, cy - 1, (int) (L * 1.1) + 1, 3, "#ffffff", .9);
            M.hRa(cx - 1, cy - L * .45, 3, (int) (L * .9) + 1, "#ffffff", .9);
            for (int i = 1; i <= (int) (L * .3); i++) { // short diagonal rays
                double al = .8 * (1 - i / (L * .3 + 1));
                M.hRa(cx + i, cy + i, 1, 1, "#fff6d8", al);
                M.hRa(cx - i, cy + i, 1, 1, "#fff6d8", al);
                M.hRa(cx + i, cy - i, 1, 1, "#fff6d8", al);
                M.hRa(cx - i, cy - i, 1, 1, "#fff6d8", al);
            }
            M.hRa(cx - 3, cy - 3, 7, 7, "#ffffff", 1);
        }
        if (g.ps.isEmpty()) {
            return;
        }
        M.free(true); // the sparks, dust and leaves glide instead of hopping on the art grid
        for (Part q : g.ps) {
            double u = q.t / q.life;
            M.bA(u < .7 ? 1 : u < .85 ? .6 : .3);
            switch (q.ty) {
                case "dust":
                    M.bR(q.x, q.y, 1, 1, q.c);
                    break;
                case "leaf": {
                    double sx = q.x + Math.sin(q.t * 5 + q.ph) * 4;
                    int f = (int) Math.floor(q.t * 8 + q.ph) % 3;
                    if (f == 0) {
                        M.bR(sx, q.y, 2, 1, q.c);
                        M.bR(sx + PXS, q.y + PXS, 1, 1, "#2e5a24");
                    } else if (f == 1) {
                        M.bR(sx, q.y, 1, 1, q.c);
                    } else {
                        M.bR(sx, q.y, 1, 2, q.c);
                    }
                    break;
                }
                case "bub": {
                    double s = q.s * PXS, bx = q.x + Math.sin(q.t * 7 + q.ph) * 2;
                    M.bR(bx - s, q.y, 1, 1, "#a0e8ff");
                    M.bR(bx + s, q.y, 1, 1, "#a0e8ff");
                    M.bR(bx, q.y - s, 1, 1, "#e8faff");
                    M.bR(bx, q.y + s, 1, 1, "#6ab8e0");
                    break;
                }
                case "drip":
                    if (q.hit) {
                        M.bR(q.x - PXS, q.y, 1, 1, q.lava ? "#ff6a1e" : "#a0e8ff");
                        M.bR(q.x + PXS, q.y, 1, 1, q.lava ? "#ff6a1e" : "#a0e8ff");
                        M.bR(q.x, q.y - PXS, 1, 1, q.lava ? "#ffd060" : "#e8faff");
                    } else {
                        M.bR(q.x, q.y, 1, 2, q.lava ? "#ff6a1e" : "#8ad8f0");
                        M.bR(q.x, q.y, 1, 1, q.lava ? "#ffd060" : "#e8faff");
                    }
                    break;
                case "spk":
                    if ((int) Math.floor(q.t * 12 + q.ph) % 2 != 0) {
                        M.bR(q.x, q.y, 1, 1, "#ffffff");
                        M.bR(q.x - PXS, q.y, 1, 1, "#d070ff");
                        M.bR(q.x + PXS, q.y, 1, 1, "#d070ff");
                        M.bR(q.x, q.y - PXS, 1, 1, "#d070ff");
                        M.bR(q.x, q.y + PXS, 1, 1, "#d070ff");
                    } else {
                        M.bR(q.x, q.y, 1, 1, "#f0b0ff");
                    }
                    break;
                case "smoke":
                    M.xDisc(q.x, q.y, q.r * PXS * (1 + u), .8, U(u < .4 ? "#4a4040" : "#3a3434"), (int) (q.x * 7));
                    break;
                case "ember":
                    M.bR(q.x, q.y, 1, 1, u < .5 ? "#ffd060" : "#ff6a1e");
                    M.bR(q.x - q.vx * .015, q.y - q.vy * .015, 1, 1, "#c8300e");
                    break;
                case "wave": { // the shock ring of the clash
                    M.bA(1);
                    double r = 6 + 62 * Math.sqrt(u) * (.6 + .4 * q.s), al = (1 - u) * .85;
                    int n = 48;
                    for (int i = 0; i < n; i++) {
                        double an = i * Math.PI * 2 / n;
                        M.hRa(q.x + Math.cos(an) * r - 1, q.y + Math.sin(an) * r * .62 - 1, 3, 2, i % 2 == 0 ? "#ffe8b0" : "#ffb860", al);
                    }
                    break;
                }
                case "spark": { // a white-hot streak that cools to orange as it flies
                    M.bA(1);
                    String head = u < .18 ? "#ffffff" : u < .42 ? "#fff2a8" : u < .7 ? "#ffc04a" : "#ff7a24";
                    String tail = u < .3 ? "#ffd870" : u < .6 ? "#ff9a30" : "#d8481a";
                    double fade = u < .75 ? 1 : (1 - u) / .25;
                    double tl = .03, tx = q.x - q.vx * tl, ty = q.y - q.vy * tl;
                    M.hLine(tx, ty, q.x, q.y, 1.2, tail, .85 * fade);
                    M.hRa(q.x - 1, q.y - 1, 2, 2, head, fade);
                    break;
                }
                default:
                    break;
            }
        }
        M.bA(1);
        M.free(false);
    }

    /** front block (top and bottom walls); px/py = player, for the see-through when walking behind a bottom door */
    void drawGateF(MapRenderer M, Gate g, double time, double px, double py) {
        if (li == 4) {
            drawDemonF(M, g, time, px, py);
            return;
        }
        String[] C = DOORP_FR[li];
        int X0 = g.x0 * T, X1 = (g.x1 + 1) * T, W = (X1 - X0) / PXS, Hb = gateHb(g.sd), Hs = Hb + GHEAD[li];
        double base = g.base;
        // stone frame: posts and lintel
        double fx0 = X0 - 3 * PXS, fy = base - (Hb + 4) * PXS;
        M.pR(fx0, fy, W + 6, 4, U(C[0]));
        M.pR(fx0, fy, W + 6, 1, U(C[2]));
        M.pR(fx0, fy + 3 * PXS, W + 6, 1, U(C[1]));
        for (double p : new double[]{fx0, X1}) {
            M.pR(p, fy, 3, Hb + 4, U(C[0]));
            M.pR(p, fy, 1, Hb + 4, U(C[2]));
            M.pR(p + 2 * PXS, fy, 1, Hb + 4, U(C[1]));
        }
        int off = (int) Math.round(g.o * gLift(g.sd));
        double by = base - ((li == 0 ? 3 : 0) + off) * PXS;
        int v = (li == 1 || li == 3) ? (g.o > .12 ? 1 : 0) : 0;
        BufferedImage[] S = gateSpr(W, Hs, v);
        // the vines of the golem stretch, then snap as the block rises
        if (li == 1) {
            double[] vx = {X0 + 6 * PXS, X0 + 15 * PXS, X0 + 31 * PXS, X0 + 40 * PXS};
            if (off > 13 && !g.vb) {
                g.vb = true;
                for (double x : vx) {
                    for (int i = 0; i < 3; i++) {
                        Part q = gPart(g);
                        q.ty = "leaf";
                        q.x = x;
                        q.y = base - off * PXS / 2.0;
                        q.vx = rnd(-15, 15);
                        q.vy = rnd(5, 25);
                        q.life = 1.4;
                        q.c = i != 0 ? "#6ab048" : "#4a8a3a";
                        q.ph = Math.random() * 6;
                    }
                }
            }
            if (off < 2) {
                g.vb = false;
            }
            for (int i = 0; i < vx.length; i++) {
                double x = vx[i];
                int len = (int) Math.round((base - by) / PXS);
                if (off <= 13) {
                    boolean thin = off > 7;
                    for (int k = 0; k < len; k++) {
                        if (thin && k % 3 == 1) {
                            continue;
                        }
                        long sw = thin ? 0 : Math.round(Math.sin(k * .9 + i));
                        M.bR(x + sw * PXS, by + k * PXS, thin ? 1 : 2, 1, k % 4 == 2 ? "#8ac850" : "#4a8a3a");
                        if (!thin && k % 4 == 0) {
                            M.bR(x + sw * PXS + 2 * PXS, by + k * PXS, 1, 1, "#6ab048");
                        }
                    }
                } else {
                    for (int k = 0; k < 4; k++) {
                        M.bR(x + (k % 2) * PXS, by + k * PXS, 1, 1, k == 3 ? "#8ac850" : "#4a8a3a");
                    }
                    for (int k = 0; k < 3; k++) {
                        M.bR(x, base - (k + 1) * PXS, 1, 1, k == 2 ? "#8ac850" : "#4a8a3a");
                    }
                }
            }
        }
        // L3: a small waterfall pours from the block while it moves
        if (li == 2 && (Math.abs(g.mv) > .05 || g.wf > 0)) {
            g.wf = Math.abs(g.mv) > .05 ? .5 : Math.max(0, g.wf - 1 / 60.0);
            M.bA(g.wf < .25 && Math.abs(g.mv) <= .05 ? .6 : 1);
            double[] fxs = {X0 + 10 * PXS, g.cx - PXS, X1 - 12 * PXS};
            for (double fx : fxs) {
                for (double y = by; y < base; y += PXS) {
                    int k = ((int) (y / PXS) + (int) Math.floor(time * 24)) % 4;
                    M.bR(fx, y, 2, 1, k == 0 ? "#e8faff" : k == 1 ? "#8ad8f0" : "#3a8ab8");
                }
            }
            for (double fx : fxs) {
                M.bR(fx - PXS, base - PXS, 4, 1, "#e8faff");
            }
            M.bA(1);
        }
        boolean behind = g.sd == 'B' && py < base && py > by - Hs * PXS && Math.abs(px - g.cx) < (X1 - X0) / 2.0 + 10;
        M.dS(S[0], g.cx, by + PXS, .5, 1, behind ? .55 : 1, false);
        if (S[1] != null) {
            int fr = ((int) Math.floor(time * 4) % 2 + 2) % 2;
            double a = 0;
            if (li == 0) {
                a = Math.min(1, .25 + g.o * 1.2);
            }
            if (li == 1) {
                a = v != 0 ? (.7 + .3 * Math.sin(time * 5)) : 0;
            }
            if (li == 3) {
                a = v != 0 ? (g.o > .98 ? .75 + .25 * Math.sin(time * 4) : .6) : 0;
            }
            if (a > 0) {
                M.dS(S[1 + fr], g.cx, by + PXS, .5, 1, behind ? a * .55 : a, false);
            }
        }
        drawGatePs(M, g, time);
    }

    void drawGateJaw(MapRenderer M, Gate g) {
        if (li != 0 || side(g)) {
            return;
        }
        int W = (g.x1 - g.x0 + 1) * T / PXS;
        M.dS(sprJaw(W), g.cx, g.base + PXS, .5, 1, 1, false);
    }

    /** side slab (left and right walls): slides up into the wall above the opening */
    void drawGateS(MapRenderer M, Gate g, double time) {
        String[] C = DOORP_FR[li];
        int Lh = (g.y1 - g.y0 + 1) * T / PXS - 6, H = Lh + 6, off = (int) Math.round(g.o * H);
        BufferedImage[] s = slabSpr(Lh);
        double top = g.y0 * T, x = Math.round(g.cx / PXS) * PXS - 8 * PXS;
        M.pR(x - PXS, top - 2 * PXS, 18, 2, U(C[0]));
        M.pR(x - PXS, top - 2 * PXS, 18, 1, U(C[2]));
        M.pR(x, top, 16, 1, U(DOORP_OUT[li]));
        int vis = H + 2 - off - 1;
        if (vis > 0) {
            M.sub(s[0], 0, off + 1, 16, vis, x, top, 16 * PXS, vis * PXS, 1);
            if (s[1] != null) {
                double a = li == 4 ? (Math.abs(g.mv) > .05 ? 1 : .35 + .12 * Math.sin(time * 1.6)) : li == 3 ? (g.o > .5 ? .8 : .3) : .4;
                M.sub(s[1], 0, off + 1, 16, vis, x, top, 16 * PXS, vis * PXS, a);
            }
        }
        if (li == 3 && g.o > .98) {
            M.bA(.6 + .4 * Math.sin(time * 4));
            for (int i = 0; i < 5; i++) {
                M.bR(x + (2 + i * 3) * PXS, top + PXS, 1, 1, "#f0b0ff");
            }
            M.bA(1);
        }
        if (li == 2 && Math.abs(g.mv) > .05) {
            double ey = top + (H - off) * PXS;
            for (int i = 0; i < 4; i++) {
                int k = (i + (int) Math.floor(time * 24)) % 4;
                M.bR(x + 4 * PXS, ey + i * PXS, 8, 1, k == 0 ? "#e8faff" : "#8ad8f0");
            }
        }
        drawGatePs(M, g, time);
    }

    /** light from the doors: demon eyes, golem eyes, the arcane eye, lava veins */
    void gateGlow(Gate g, MapRenderer.GlowFn glow, double time) {
        if (li == 4 && !side(g)) {
            dmGlowL(g, glow);
            return;
        }
        double[] e = gateEdge(g);
        double a = Math.min(1, g.o * 1.5);
        if (side(g)) {
            if (li == 4) {
                glow.at(g.cx, (e[3] + e[2]) / 2, 40, 0xFF6A2A, .12 + .12 * a);
            }
            if (li == 3 && g.o > .98) {
                glow.at(g.cx, g.y0 * T, 26, 0xD070FF, .25);
            }
            return;
        }
        double fy = e[3] + (GHEAD[li] + 9) * PXS;
        if (li == 0 && a > .05) {
            glow.at(g.cx, fy, 40, 0xFF9A20, .22 * a);
        }
        if (li == 1 && a > .05) {
            glow.at(g.cx, fy, 34, 0x9AFF5A, .2 * a);
        }
        if (li == 3 && a > .05) {
            glow.at(g.cx, fy, 46, 0xC060FF, .3 * a);
        }
    }

    // ------------------------------------------------------------ L5: two winged demon statues guard each doorway with giant swords

    static final String[] DKS = {"#100d12", "#221c25", "#342c37", "#4a414e", "#6a6070"};
    static final String DK_CR = "#5a1a10", DK_EY = "#7a1a0c";

    static final class DM {
        final double S;
        final double[] h0, hc, h1;
        final double a0, a1;
        final int len, W, H, ox, oy;
        final boolean ped;

        DM(double S, double[] h0, double[] hc, double[] h1, double a0, double a1, int len, boolean ped, int W, int H, int ox, int oy) {
            this.S = S;
            this.h0 = h0;
            this.hc = hc;
            this.h1 = h1;
            this.a0 = a0;
            this.a1 = a1;
            this.len = len;
            this.ped = ped;
            this.W = W;
            this.H = H;
            this.ox = ox;
            this.oy = oy;
        }
    }

    /** big statue (1.5x) towering over the wall, so the sword reads as a normal greatsword */
    static final DM DMF = new DM(1.5, new double[]{29.25, 30.75}, new double[]{34.5, 15.75}, new double[]{26.25, .75}, 28, -32, 46, true, 84, 84, 2, 27);
    static final int DM_N = 48;

    static double dmEase(double o) {
        return o <= 0 ? 0 : o >= 1 ? 1 : o * o * (3 - 2 * o);
    }

    /** {hx, hy, angle} */
    static double[] dmPose(int k) {
        DM D = DMF;
        double s = k / (double) DM_N, u = 1 - s;
        double hx = u * u * D.h0[0] + 2 * u * s * D.hc[0] + s * s * D.h1[0], hy = u * u * D.h0[1] + 2 * u * s * D.hc[1] + s * s * D.h1[1];
        return new double[]{hx, hy, (D.a0 + (D.a1 - D.a0) * s) * Math.PI / 180};
    }

    /** the statue body (no arms), origin = top-left of its 24x36 design box, each design pixel scaled by S */
    static void dmBody(Spr P, int ox, int oy, boolean ped, List<int[]> G, double S) {
        class B {
            int sx(double v) {
                return (int) Math.round(v * S);
            }

            void rr(double x, double y, double w, double h, String c, int k) {
                int X0 = sx(x), Y0 = sx(y), X1 = Math.max(X0 + 1, sx(x + w)), Y1 = Math.max(Y0 + 1, sx(y + h));
                for (int j = Y0; j < Y1; j++) {
                    for (int i = X0; i < X1; i++) {
                        P.p(ox + i, oy + j, c);
                        if (k != 0 && G != null) {
                            G.add(new int[]{ox + i, oy + j, k});
                        }
                    }
                }
            }

            void p(double x, double y, String c) {
                rr(x, y, 1, 1, c, 0);
            }

            void r(double x, double y, double w, double h, String c) {
                rr(x, y, w, h, c, 0);
            }

            void ln(double a, double b, double c, double d, String col) {
                int n = (int) Math.max(Math.abs(c - a), Math.abs(d - b));
                if (n == 0) {
                    n = 1;
                }
                for (int i = 0; i <= n; i++) {
                    p(Math.round(a + (c - a) * i / n), Math.round(b + (d - b) * i / n), col);
                }
            }

            void gl(double x, double y, String c, boolean e) {
                rr(x, y, 1, 1, c, e ? 2 : 1);
            }
        }
        B b = new B();
        // wings (behind): scalloped membrane, bone arm, finger bones, claw
        int[] top = {5, 3, 2, 3, 4, 5, 6, 7, 9}, bot = {13, 16, 14, 18, 16, 19, 18, 17, 16};
        for (int m = 0; m < 2; m++) {
            final int mm = m;
            java.util.function.IntUnaryOperator X = x -> mm != 0 ? 23 - x : x;
            for (int x = 0; x < 9; x++) {
                for (int y = top[x]; y <= bot[x]; y++) {
                    b.p(X.applyAsInt(x), y, (y == bot[x] || (x == 0 && y > top[x])) ? DKS[0] : DKS[1]);
                }
            }
            b.ln(X.applyAsInt(8), 9, X.applyAsInt(2), 2, DKS[3]);
            b.ln(X.applyAsInt(8), 10, X.applyAsInt(3), 4, DKS[2]);
            b.p(X.applyAsInt(2), 1, DKS[4]);
            b.p(X.applyAsInt(1), 0, DKS[4]);
            b.p(X.applyAsInt(3), 1, DKS[3]);
            for (int[] q : new int[][]{{0, 12}, {3, 17}, {5, 18}}) {
                b.ln(X.applyAsInt(2), 3, X.applyAsInt(q[0]), q[1], DKS[2]);
            }
            b.p(X.applyAsInt(2), 2, DKS[4]);
        }
        // tail curling out from behind the legs
        b.ln(12, 19, 17, 25, DKS[2]);
        b.ln(17, 25, 20, 24, DKS[2]);
        b.p(21, 23, DKS[3]);
        b.p(20, 23, DKS[3]);
        // legs (crouched, clawed feet)
        for (int m = 0; m < 2; m++) {
            final int mm = m;
            java.util.function.IntUnaryOperator X = x -> mm != 0 ? 23 - x : x;
            b.r(X.applyAsInt(m != 0 ? 10 : 7), 19, 4, 3, DKS[2]);
            b.ln(X.applyAsInt(7), 19, X.applyAsInt(6), 21, DKS[3]);
            b.r(X.applyAsInt(m != 0 ? 8 : 7), 22, 2, 3, DKS[2]);
            b.p(X.applyAsInt(7), 22, DKS[3]);
            b.r(X.applyAsInt(m != 0 ? 10 : 6), 25, 5, 3, DKS[2]);
            b.p(X.applyAsInt(6), 27, DKS[0]);
            b.p(X.applyAsInt(8), 27, DKS[0]);
            b.p(X.applyAsInt(10), 27, DKS[0]);
            b.p(X.applyAsInt(6), 25, DKS[3]);
            b.p(X.applyAsInt(7), 25, DKS[3]);
            b.p(X.applyAsInt(5), 27, DKS[3]);
            b.p(X.applyAsInt(7), 27, DKS[3]);
            b.p(X.applyAsInt(9), 27, DKS[3]);
        }
        // torso: broad chest, ribbed abs
        b.r(7, 11, 10, 6, DKS[2]);
        b.r(8, 17, 8, 2, DKS[2]);
        b.r(9, 19, 6, 1, DKS[1]);
        b.ln(7, 11, 7, 16, DKS[3]);
        b.ln(16, 11, 16, 16, DKS[1]);
        b.r(8, 11, 8, 1, DKS[3]);
        b.p(7, 11, DKS[4]);
        b.p(16, 11, DKS[3]);
        b.ln(12, 13, 12, 18, DKS[1]);
        for (int y : new int[]{15, 17}) {
            b.ln(9, y, 14, y, DKS[1]);
        }
        b.p(9, 13, DKS[3]);
        b.p(10, 12, DKS[3]);
        b.p(13, 12, DKS[3]);
        // head: horns, pointed ears, heavy brow, fangs
        b.r(9, 4, 6, 7, DKS[2]);
        b.r(10, 3, 4, 1, DKS[2]);
        b.r(10, 10, 4, 1, DKS[1]);
        b.r(10, 11, 4, 1, DKS[2]);
        for (int m = 0; m < 2; m++) {
            final int mm = m;
            java.util.function.IntUnaryOperator X = x -> mm != 0 ? 23 - x : x;
            b.p(X.applyAsInt(8), 4, DKS[3]);
            b.p(X.applyAsInt(7), 3, DKS[3]);
            b.p(X.applyAsInt(6), 2, DKS[3]);
            b.p(X.applyAsInt(6), 1, DKS[4]);
            b.p(X.applyAsInt(5), 0, DKS[4]);
            b.p(X.applyAsInt(8), 6, DKS[2]);
            b.p(X.applyAsInt(7), 5, DKS[3]);
        }
        b.r(9, 6, 6, 1, DKS[3]);
        b.p(9, 5, DKS[3]);
        b.p(10, 3, DKS[4]);
        b.p(11, 3, DKS[3]);
        b.ln(9, 4, 9, 9, DKS[3]);
        b.gl(10, 7, DK_EY, true);
        b.gl(13, 7, DK_EY, true);
        b.p(11, 7, DKS[1]);
        b.p(12, 7, DKS[1]);
        b.r(11, 8, 2, 1, DKS[1]);
        b.r(10, 9, 4, 1, DKS[0]);
        b.p(10, 10, DKS[4]);
        b.p(13, 10, DKS[4]);
        // glowing cracks
        for (int[] q : new int[][]{{11, 12}, {12, 13}, {12, 14}, {11, 15}, {15, 20}, {14, 21}, {13, 4}}) {
            b.gl(q[0], q[1], DK_CR, false);
        }
        if (!ped) {
            return;
        }
        // pedestal: basalt block with a carved panel
        b.r(3, 28, 18, 1, "#4a3a3a");
        b.r(3, 29, 18, 1, "#2e2426");
        b.r(4, 30, 16, 5, "#241c1e");
        b.r(3, 35, 18, 1, "#161012");
        b.r(6, 30, 12, 4, "#1a1416");
        b.r(7, 31, 10, 2, "#221a1c");
        b.p(4, 30, "#3a2e30");
        b.ln(4, 31, 4, 34, "#30262a");
        for (int[] q : new int[][]{{9, 31}, {10, 32}, {11, 31}, {12, 32}, {13, 31}, {14, 32}}) {
            b.gl(q[0], q[1], DK_CR, false);
        }
    }

    /** a two-handed greatsword, pivot at the hand, angle a (rad) */
    static void dmSword(Spr P, double hx, double hy, double a, int len) {
        double c = Math.cos(a), s = Math.sin(a), nx = -s, ny = c;
        class At {
            void at(double t, double n, String col) {
                P.p(hx + c * t + nx * n, hy + s * t + ny * n, col);
            }
        }
        At A = new At();
        for (double t = -5; t <= 1; t += .5) {
            A.at(t, 0, t < -4 ? "#2a2226" : (Math.round(t * 2) % 3 == 0 ? "#5a3420" : "#3a2014"));
        }
        A.at(-5, 0, "#c8301a");
        A.at(-5.5, 0, "#2a2226");
        for (double n = -3; n <= 3; n += .5) {
            A.at(2, n, Math.abs(n) > 2.6 ? "#5a4a50" : "#2a2226");
        }
        A.at(2, 0, "#e02a1a");
        A.at(1.5, -3, "#5a4a50");
        A.at(1.5, 3, "#5a4a50");
        for (double t = 3; t <= len; t += .5) {
            int w = t > len - 4 ? 0 : 1;
            for (double n = -w; n <= w; n += .5) {
                String col = n < -.4 ? "#e8ecf4" : n > .4 ? "#5e6270" : (t < len * .6 ? "#8a909a" : "#b4bac4");
                A.at(t, n, col);
            }
        }
        A.at(len, 0, "#e8ecf4");
    }

    private static final Map<String, BufferedImage> DMS = new HashMap<>();

    static BufferedImage demonSpr(int k) {
        String key = "F" + k;
        BufferedImage c = DMS.get(key);
        if (c != null) {
            return c;
        }
        DM D = DMF;
        double[] q = dmPose(k);
        double S = D.S;
        int th = (int) Math.round(2 * S);
        Spr P = new Spr(D.W, D.H);
        int ox = D.ox, oy = D.oy;
        double hx = ox + q[0], hy = oy + q[1];
        for (int d = 0; d < th; d++) { // far arm (behind the body)
            P.ln(ox + Math.round(8 * S), oy + Math.round(12 * S) + d, hx, hy + d * .5, DKS[1]);
        }
        dmBody(P, ox, oy, D.ped, null, S);
        for (int d = 0; d < th; d++) { // near arm
            P.ln(ox + Math.round(15 * S), oy + Math.round(12 * S) + d, hx, hy + d * .5, d != 0 ? DKS[2] : DKS[3]);
            P.ln(ox + Math.round(16 * S), oy + Math.round(13 * S) + d, hx + 1, hy + 1 + d * .5, DKS[2]);
        }
        dmSword(P, hx, hy, q[2], D.len);
        P.r(Math.round(hx) - 1, Math.round(hy) - 1, th, th, DKS[3]);
        P.p(Math.round(hx) - 1, Math.round(hy) - 1, DKS[4]);
        c = Pix.managed(P.img("#050304"));
        DMS.put(key, c);
        return c;
    }

    static BufferedImage demonGlow() {
        BufferedImage c = DMS.get("gF");
        if (c != null) {
            return c;
        }
        DM D = DMF;
        List<int[]> G = new ArrayList<>();
        dmBody(new Spr(D.W, D.H), D.ox, D.oy, D.ped, G, D.S);
        c = new BufferedImage(D.W + 2, D.H + 2, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = c.createGraphics();
        for (int[] q : G) {
            boolean e = q[2] == 2;
            g.setColor(Cv.col(e ? "#ff3a1a" : "#ff6a20"));
            g.fillRect(q[0] + 1, q[1] + 1, 1, 1);
            if (e) {
                g.setColor(Cv.col("rgba(255,60,26,.55)"));
                g.fillRect(q[0], q[1] + 1, 1, 1);
                g.fillRect(q[0] + 2, q[1] + 1, 1, 1);
            }
        }
        g.dispose();
        DMS.put("gF", c);
        return c;
    }

    static int dmBH() {
        return (int) Math.round(36 * DMF.S);
    }

    /** {ax, ay} */
    static double[] dmAnchor(boolean flip) {
        DM D = DMF;
        int Wp = D.W + 2, Hp = D.H + 2, cxp = D.ox + (int) Math.round(12 * D.S) + 1, fyp = D.oy + dmBH() + 1;
        return new double[]{(flip ? Wp - cxp : cxp) / (double) Wp, fyp / (double) Hp};
    }

    static int dmK(Gate g) {
        return (int) Math.round(Math.max(0, Math.min(1, g.swp)) * DM_N);
    }

    /**
     * Level 5: the statues heave their greatswords up when the player comes near and bring them crashing down when the
     * player leaves. The blades clash with a burst of sparks, a flash and a jolt; while they slide over each other a
     * stream of sparks shoots out of the contact point, and they bounce once or twice before they settle.
     */
    private void dmSwing(Gate g, double dt, double px, double py, boolean close) {
        double p0 = g.swp;
        if (g.tg > .5) {
            double[] r = Util.smoothDamp(g.swp, 1, g.swv, .3, dt);
            g.swp = r[0];
            g.swv = r[1];
        } else {
            g.swv -= dt * 34;
            g.swp += g.swv * dt;
            if (g.swp <= 0) {
                double hit = -g.swv;
                g.swp = 0;
                g.swv = hit > 2.4 ? hit * .26 : 0;
                if (hit > 1.6 && close) {
                    clang(g, Math.min(1, hit / 7.5), px, py);
                }
            }
        }
        g.flash = Math.max(0, g.flash - dt * 4.5);
        double sp = Math.abs(g.swp - p0) / Math.max(dt, 1e-4);
        if (close && g.swp < .42 && sp > .35) {
            g.scr += dt * Math.min(150, 70 * sp);
            while (g.scr >= 1) {
                g.scr -= 1;
                spark(g, false, Math.min(1, sp / 4));
            }
        }
    }

    private void spark(Gate g, boolean burst, double k) {
        double[] c = dmCross(g);
        Part q = gPart(g, 170);
        q.ty = "spark";
        double a, v;
        if (burst) {
            a = Math.random() < .8 ? -Math.PI / 2 + rnd(-1.45, 1.45) : rnd(.2, Math.PI - .2);
            v = rnd(150, 430) * (.55 + .45 * k);
        } else { // shot out sideways along the blades as they grind
            a = Math.random() < .5 ? Math.PI + rnd(-.55, .3) : rnd(-.3, .55);
            v = rnd(110, 280) * (.6 + .4 * k);
        }
        q.x = c[0] + rnd(-3, 3);
        q.y = c[1] + rnd(-3, 3);
        q.vx = Math.cos(a) * v;
        q.vy = Math.sin(a) * v - (burst ? 30 : 70);
        q.g = 640;
        q.life = rnd(.35, burst ? .95 : .6);
        q.hasFloor = true;
        q.bounce = true;
        q.floor = c[1] + rnd(14, 48);
        q.ph = Math.random();
    }

    private void clang(Gate g, double k, double px, double py) {
        g.flash = Math.max(g.flash, .45 + .55 * k);
        int n = (int) (20 + 46 * k);
        for (int i = 0; i < n; i++) {
            spark(g, true, k);
        }
        double[] c = dmCross(g);
        for (int i = 0; i < 4 + 8 * k; i++) { // hot chips and embers drifting off
            Part q = gPart(g, 170);
            q.ty = "ember";
            q.x = c[0] + rnd(-6, 6);
            q.y = c[1] + rnd(-6, 6);
            q.vx = rnd(-70, 70);
            q.vy = rnd(-150, -40);
            q.g = 220;
            q.life = rnd(.5, 1);
        }
        for (int i = 0; i < 3 + 4 * k; i++) {
            Part q = gPart(g, 170);
            q.ty = "smoke";
            q.x = c[0] + rnd(-8, 8);
            q.y = c[1] + rnd(-4, 4);
            q.vx = rnd(-18, 18);
            q.vy = rnd(-26, -10);
            q.life = rnd(.6, 1);
            q.r = rnd(1.5, 3);
        }
        Part w = gPart(g, 170); // a ring of hot air bursts out of the clash
        w.ty = "wave";
        w.x = c[0];
        w.y = c[1];
        w.life = .3;
        w.s = k;
        if (Math.hypot(px - g.cx, py - g.cy) < 340) {
            slam = true;
            slamK = Math.max(slamK, .14 + .2 * k);
        }
    }

    /** level 5 doors light the floor when the blades clash, and every bright spark gives a little light */
    void gateHoles(Gate g, Ambient.HoleFn f) {
        if (li != 4 || side(g)) {
            return;
        }
        if (g.flash > 0) {
            double[] c = dmCross(g);
            f.at(c[0], c[1] + 10, 60 + 110 * g.flash, Math.min(1, g.flash * 1.1));
        }
        for (Part q : g.ps) {
            if ("spark".equals(q.ty) && q.t / q.life < .55) {
                f.at(q.x, q.y, 16, .55);
            }
        }
    }

    /** {x, y, flip} of the two statues beside a top/bottom doorway */
    static double[][] dmStatues(Gate g) {
        double a = PXS, X0 = g.x0 * T, X1 = (g.x1 + 1) * T;
        return new double[][]{{X0 - 14 * a, g.base - a, 0}, {X1 + 14 * a, g.base - a, 1}};
    }

    /** {x, y, angle} of a statue's hand */
    static double[] dmHand(double[] st, int k) {
        double[] q = dmPose(k);
        boolean f = st[2] != 0;
        double s = f ? -1 : 1;
        return new double[]{st[0] + s * (q[0] - Math.round(12 * DMF.S)) * PXS, st[1] - (dmBH() - q[1]) * PXS, f ? Math.PI - q[2] : q[2]};
    }

    void drawDemonOne(MapRenderer M, Gate g, double[] st, double alpha, double time) {
        int k = dmK(g);
        boolean f = st[2] != 0;
        double[] an = dmAnchor(f);
        M.dS(demonSpr(k), st[0], st[1], an[0], an[1], alpha, f);
        double ga = g.swp > .98 ? .8 + .2 * Math.sin(time * 5) : .45 + .25 * g.swp + .1 * Math.sin(time * 2.2);
        M.dS(demonGlow(), st[0], st[1], an[0], an[1], alpha * Math.min(1, ga + g.flash), f);
        if (g.flash > .25) {
            M.dS(demonGlow(), st[0], st[1], an[0], an[1], alpha * (g.flash - .25), f);
        }
        // a glint of light runs along each raised blade now and then
        double gp = (time * .32 + (f ? .5 : 0) + g.cx * .001) % 1;
        if (g.swp > .96 && gp < .22) {
            double[] h = dmHand(st, k);
            double t = 3 + (DMF.len - 3) * (gp / .22), bx = h[0] + Math.cos(h[2]) * t * PXS, by = h[1] + Math.sin(h[2]) * t * PXS;
            double a2 = alpha * Math.sin(gp / .22 * Math.PI);
            M.hRa(bx - 1, by - 1, 2, 2, "#ffffff", a2);
            M.hRa(bx - 4, by, 8, 1, "#ffffff", a2 * .55);
            M.hRa(bx, by - 4, 1, 8, "#ffffff", a2 * .55);
        }
    }

    void drawDemonF(MapRenderer M, Gate g, double time, double px, double py) {
        double[][] sts = dmStatues(g);
        double X0 = g.x0 * T, X1 = (g.x1 + 1) * T;
        boolean behind = g.sd == 'B' && py < g.base && py > g.base - 118 && px > X0 - 76 && px < X1 + 76;
        // floor shadow under the crossed blades (closed)
        if (g.o < .3) {
            M.bA(.28 * (1 - g.o / .3));
            M.bSp(X0 + 6 * PXS, X1 - 6 * PXS, g.base - 3 * PXS, 0xFF000000);
            M.bSp(X0 + 10 * PXS, X1 - 10 * PXS, g.base - 2 * PXS, 0xFF000000);
            M.bA(1);
        }
        for (double[] st : sts) {
            drawDemonOne(M, g, st, behind ? .55 : 1, time);
        }
        drawGatePs(M, g, time);
    }

    /** the crossing point of the two blades (map coords) */
    double[] dmCross(Gate g) {
        int k = dmK(g);
        double[][] sts = dmStatues(g);
        double[] h = dmHand(sts[0], k), h2 = dmHand(sts[1], k);
        double d1x = Math.cos(h[2]), d1y = Math.sin(h[2]), d2x = Math.cos(h2[2]), d2y = Math.sin(h2[2]), den = d1x * d2y - d1y * d2x;
        if (Math.abs(den) < 1e-3) {
            return new double[]{(h[0] + h2[0]) / 2, (h[1] + h2[1]) / 2};
        }
        double t = ((h2[0] - h[0]) * d2y - (h2[1] - h[1]) * d2x) / den;
        return new double[]{h[0] + d1x * t, h[1] + d1y * t};
    }

    private void dmParticles(Gate g, boolean mov, boolean open) {
        double[] c = dmCross(g);
        double[][] sts = dmStatues(g);
        double r = Math.random();
        if (mov) {
            if (r < .55) {
                Part q = gPart(g);
                q.ty = "ember";
                q.x = c[0] + rnd(-4, 4);
                q.y = c[1] + rnd(-4, 4);
                q.vx = rnd(-90, 90);
                q.vy = rnd(-110, -20);
                q.g = 260;
                q.life = rnd(.25, .5);
            } else {
                double[] st = sts[(int) (Math.random() * 2)];
                double hx, hy;
                if (Math.random() < .5) {
                    double[] h = dmHand(st, dmK(g));
                    hx = h[0];
                    hy = h[1];
                } else {
                    hx = st[0] + rnd(-14, 14);
                    hy = st[1] - rnd(0, 8);
                }
                Part q = gPart(g);
                q.ty = "dust";
                q.x = hx + rnd(-6, 6);
                q.y = hy + rnd(-4, 4);
                q.vx = rnd(-20, 20);
                q.vy = rnd(-10, 20);
                q.g = 80;
                q.life = rnd(.5, .9);
                q.c = Math.random() < .5 ? "#5a4a44" : "#3a302c";
            }
        } else if (open) {
            if (r < .6) {
                Part q = gPart(g);
                q.ty = "ember";
                q.x = c[0] + rnd(-10, 10);
                q.y = c[1] + rnd(-6, 6);
                q.vx = rnd(-20, 20);
                q.vy = rnd(-40, -15);
                q.g = -10;
                q.life = rnd(.6, 1);
            }
        } else {
            Part q = gPart(g);
            q.ty = "smoke";
            q.x = sts[(int) (Math.random() * 2)][0] + rnd(-9, 9);
            q.y = sts[0][1] - rnd(40, 58) * DMF.S;
            q.vx = rnd(-4, 4);
            q.vy = rnd(-16, -8);
            q.life = rnd(.9, 1.3);
            q.r = rnd(1.5, 2.5);
        }
    }

    private void dmGlowL(Gate g, MapRenderer.GlowFn glow) {
        double[][] sts = dmStatues(g);
        double a = .45 + .5 * g.o;
        for (double[] st : sts) {
            double ey = st[1] - (dmBH() - 7 * DMF.S) * PXS;
            glow.at(st[0], ey, 22 * DMF.S, 0xFF2A1A, .28 * a);
        }
        if (Math.abs(g.swv) > .3 || g.flash > 0) {
            double[] c = dmCross(g);
            glow.at(c[0], c[1], 30 + 70 * g.flash, 0xFFC060, .3 + .5 * g.flash);
            if (g.flash > .2) {
                glow.at(c[0], c[1], 10, 0xFFFFF0, .55 * g.flash);
            }
        }
        for (Part q : g.ps) {
            if ("spark".equals(q.ty)) {
                double u = q.t / q.life;
                if (u < .7) {
                    glow.at(q.x, q.y, 10, 0xFFB040, .32 * (1 - u));
                }
            }
        }
    }
}
