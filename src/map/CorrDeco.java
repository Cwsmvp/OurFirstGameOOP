package map;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What makes the corridors of a level its own, all painted here in code:
 * <ul>
 * <li>level 2: a path lost in the forest. Ivy climbs the walls and spills over the floor, trees stand along the way,
 * roots, ferns, mushrooms and fallen leaves lie about, creepers hang and sway, a leaf drifts down now and then.</li>
 * <li>level 4: the witches' gallery. Portraits whose eyes glow and blink (hung on the wall, or floating beside the
 * path), spell circles turning on the floor and a wandering spark of magic.</li>
 * <li>level 5: the way into hell. Executioner's tools on the walls and on chains from iron arms (they sway), and
 * cracks in the floor with lava flowing inside.</li>
 * </ul>
 * Nothing here blocks the way or hurts anyone: it is decoration only.
 */
final class CorrDeco {
    private static final int T = 32;

    /** one piece: k kind, (x, y) map point, (tx, ty) the corridor tile it is seen with */
    private static final class It {
        String k;
        double x, y, ph;
        int tx, ty, v, n;
        boolean flip;
        BufferedImage im;
        BufferedImage[] fr;
        int[] px;
    }

    private final Level L;
    private final int li;
    private final List<It> floor = new ArrayList<>(), wall = new ArrayList<>();
    private static final Map<String, BufferedImage> SPR = new HashMap<>();

    CorrDeco(Level L) {
        this.L = L;
        li = L.li;
        if (li != 1 && li != 3 && li != 4) {
            return;
        }
        for (int ci = 0; ci < L.corridors.size(); ci++) {
            Level.Corridor c = L.corridors.get(ci);
            int r0 = Integer.MAX_VALUE, r1 = Integer.MIN_VALUE;
            for (int[] t : c.tiles) {
                r0 = Math.min(r0, t[3]);
                r1 = Math.max(r1, t[3]);
            }
            if (r1 - r0 < 3) {
                continue;
            }
            Clusters.R G = Clusters.mkRng(Clusters.H2(ci * 977 + li * 31 + 7, c.mid * 131 + r0));
            if (li == 1) {
                forest(c, r0, r1, G, ci);
            } else if (li == 3) {
                gallery(c, r0, r1, G);
            } else {
                hell(c, r0, r1, G);
            }
        }
    }

    private It add(List<It> to, String k, double x, double y, int tx, int ty) {
        It o = new It();
        o.k = k;
        o.x = x;
        o.y = y;
        o.tx = tx;
        o.ty = ty;
        to.add(o);
        return o;
    }

    /** a tile of the corridor at run position r (lane -1, 0 or 1) */
    private static int[] tile(Level.Corridor c, int r, int lane) {
        return c.horiz ? new int[]{r, c.mid + lane} : new int[]{c.mid + lane, r};
    }

    // ================================================================== level 2: the forest path

    private static final String[] LEAF = {"#1e4a1e", "#2f6a2a", "#3f8a34", "#56a43e", "#86c860"};

    private interface Cov {
        double at(int x, int y);
    }

    /** leaf shapes: L light, M middle, D dark */
    private static final String[][] STAMP = {{".L.", "LMM", ".MD"}, {"LMM", ".MD"}, {"L.", "MM", ".D"}, {"LM", "MD"}, {".LM", "LMD"}};
    private static final String[][] TONE = {{"#235a24", "#1b4a1e", "#143416"}, {"#4c9c3a", "#377e30", "#2a6428"}, {"#8ed064", "#62b446", "#42903a"}};

    /**
     * Foliage wherever cov says so, in three layers from the dark leaves at the back to a few bright ones in front, each
     * leaf a small shape of its own set down a little off the grid: it reads as leaves, not as a net.
     */
    private static void leaves(Spr s, int w, int h, Cov cov, int seed) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (cov.at(x, y) > .5 && Util.hash(x + seed, y * 3 + 1) % 4 != 0) {
                    s.p(x, y, Util.a("#0c1e0e", .7));
                }
            }
        }
        int[] step = {2, 3, 4};
        double[] dens = {1.05, .8, .42};
        for (int layer = 0; layer < 3; layer++) {
            int st = step[layer];
            for (int gy = -1; gy * st < h; gy++) {
                for (int gx = -1; gx * st < w; gx++) {
                    long hh = Util.hash(gx * 11 + seed + layer * 97, gy * 17 + 3 + layer * 31);
                    int x = gx * st + (int) (hh % st), y = gy * st + (int) ((hh >>> 4) % st);
                    double d = cov.at(Math.max(0, Math.min(w - 1, x + 1)), Math.max(0, Math.min(h - 1, y + 1)));
                    if (d <= 0 || (hh >>> 8) % 1000 >= d * dens[layer] * 1000) {
                        continue;
                    }
                    String[] sh = STAMP[(int) ((hh >>> 20) % STAMP.length)], tn = TONE[layer];
                    boolean mir = ((hh >>> 26) & 1) != 0;
                    for (int r = 0; r < sh.length; r++) {
                        for (int q = 0; q < sh[r].length(); q++) {
                            char ch = sh[r].charAt(mir ? sh[r].length() - 1 - q : q);
                            if (ch != '.') {
                                s.p(x + q, y + r, tn[ch == 'L' ? 0 : ch == 'M' ? 1 : 2]);
                            }
                        }
                    }
                    if (layer == 2 && (hh >>> 28) % 9 == 0) { // a small flower
                        s.p(x + 1, y + 1, (hh >>> 13) % 2 == 0 ? "#f0e070" : "#f08aa8");
                    }
                }
            }
        }
    }

    /** ivy on the top wall of a corridor running left to right: len tiles wide, 31 art pixels tall (cap, face, a little over the floor) */
    private static BufferedImage ivyTop(int len, int seed) {
        int w = len * 16, h = 31;
        Spr s = new Spr(w, h);
        // stems climbing from the floor, wandering
        for (int x0 = 3 + (int) (Util.hash(seed, 1) % 9); x0 < w - 3; x0 += 5 + (int) (Util.hash(seed + x0, 2) % 12)) {
            if (Util.vn(x0, 0, 22, seed) < -.25) {
                continue;
            }
            double x = x0;
            int top = 2 + (int) (Util.hash(x0, seed + 3) % 14);
            for (int y = h - 3; y >= top; y--) {
                s.p(x, y, y % 3 == 0 ? "#4a5a2a" : "#33421e");
                long q = Util.hash(x0 * 5 + y, seed + 9) % 5;
                x += q == 0 ? -1 : q == 1 ? 1 : 0;
                x = Math.max(1, Math.min(w - 2, x));
            }
        }
        leaves(s, w, h, (x, y) -> {
            double c = Util.clamp((Util.vn(x, 0, 22, seed) + .2) * 1.7, 0, 1);
            double hgt = 9 + 20 * Util.clamp(.5 + .7 * Util.vn(x, 7, 9, seed + 3), 0, 1), up = (h - 3) - y;
            double climb = up < 0 ? (up > -3 ? .35 : 0) : up > hgt ? 0 : up > hgt - 3 ? .4 : .82;
            double hang = Util.vn(x, 3, 30, seed + 9) > .25 ? (y < 7 + 12 * Util.clamp(.5 + .6 * Util.vn(x, 9, 6, seed + 5), 0, 1) ? .7 : 0) : 0;
            return Math.max(c * climb, hang);
        }, seed);
        return s.img(null);
    }

    /**
     * ivy along a wall seen from above: len tiles long, 14 art pixels deep; rows 8..13 lie on the wall, rows 0..7 spill
     * over the floor. side 0 = as painted (wall below), 1 = wall on the left, 2 = wall on the right.
     */
    private static BufferedImage ivyBand(int len, int seed, int side) {
        int w = len * 16, h = 14;
        Spr s = new Spr(w, h);
        leaves(s, w, h, (x, y) -> {
            double base = Util.clamp(.72 + .55 * Util.vn(x, 5, 40, seed + 1), .15, 1);
            if (y >= 8) {
                return .78 * base + .1;
            }
            double reach = 1 + 7 * Util.clamp(.45 + .7 * Util.vn(x, 0, 14, seed), 0, 1);
            return 8 - y <= reach ? .62 * base : 0;
        }, seed);
        BufferedImage a = s.img(null);
        if (side == 0) {
            return a;
        }
        BufferedImage o = new BufferedImage(a.getHeight(), a.getWidth(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                o.setRGB(side == 1 ? a.getHeight() - 1 - y : y, x, a.getRGB(x, y));
            }
        }
        return o;
    }

    /** v: 0 a round tree, 1 a slim one (for the sides of a path running up and down), 2 a dead trunk wrapped in ivy */
    private static BufferedImage tree(int v, int tint) {
        return SPR.computeIfAbsent("tree" + v + "_" + tint, k -> {
            String[][] GR = {{"#16361a", "#235a24", "#34802e", "#4ea03c", "#7cc258"}, {"#1c3a14", "#34601c", "#4e8426", "#6ea232", "#9cc650"}, {"#123a2a", "#1c5e3e", "#2a8450", "#42a664", "#74c88a"}};
            String[] C = GR[tint % 3];
            int w = v == 0 ? 26 : v == 1 ? 15 : 12, h = v == 2 ? 24 : 34;
            Spr s = new Spr(w, h);
            int cx = w / 2, tw = v == 0 ? 4 : 3, ty = v == 2 ? 3 : v == 0 ? 17 : 16;
            for (int y = ty; y < h; y++) { // the trunk, wider at the foot
                int ex = y > h - 3 ? 1 : 0;
                for (int x = cx - tw / 2 - ex; x <= cx + (tw - 1) / 2 + ex; x++) {
                    boolean l = x <= cx - tw / 2, r = x >= cx + (tw - 1) / 2;
                    s.p(x, y, l ? "#7a5636" : r ? "#33200f" : (y + x) % 4 == 0 ? "#3e2814" : "#573a20");
                }
            }
            if (v == 2) { // broken off at the top, a stub of a branch, ivy winding round it
                s.p(cx - 1, 2, "#7a5636");
                s.p(cx + 1, 1, "#573a20");
                s.p(cx + 1, 2, "#573a20");
                s.r(cx + 2, 9, 3, 1, "#573a20");
                s.p(cx + 4, 8, "#573a20");
                for (int y = 5; y < h - 2; y += 2) {
                    int x = cx - 2 + (int) Math.round(Math.sin(y * .8) * 2.2 + 1);
                    s.p(x, y, C[3]);
                    s.p(x + 1, y, C[2]);
                    s.p(x, y + 1, C[1]);
                    if (y % 6 == 1) {
                        s.p(x - 1, y, C[4]);
                    }
                }
                return s.img("#0a140c");
            }
            double rx = v == 0 ? 12.5 : 7, ry = v == 0 ? 10.5 : 10, cy = v == 0 ? 11 : 10.5;
            for (int y = 0; y < 23; y++) { // the crown: lumpy, lit from the upper left
                for (int x = 0; x < w; x++) {
                    double dx = (x + .5 - cx) / rx, dy = (y + .5 - cy) / ry, a = Math.atan2(dy, dx);
                    double lump = 1 + .13 * Math.sin(a * 5 + tint) + .08 * Math.sin(a * 9 + v * 2);
                    double d = Math.sqrt(dx * dx + dy * dy) / lump;
                    if (d > 1) {
                        continue;
                    }
                    double lit = -dx * .45 - dy * .7 + ((Util.hash(x / 2 + tint * 9, y / 2 + v) % 100) / 100.0 - .5) * .7;
                    s.p(x, y, lit > .5 ? C[4] : lit > .2 ? C[3] : lit > -.15 ? C[2] : lit > -.5 ? C[1] : C[0]);
                    if (d < .8 && Util.hash(x / 2, y / 2 + tint * 3) % 13 == 0) {
                        s.p(x, y, C[0]);
                    }
                }
            }
            return s.img("#0a140c");
        });
    }

    private static final Map<Character, String> FP = XBarrel.pal("g", "#3f8a34", "G", "#86c860", "d", "#235a24", "r", "#c8402e", "R", "#e86a4a", "w", "#f4ead8", "s", "#d8ccb0",
            "y", "#b8963a", "o", "#a8562a", "l", "#8a9a3a", "b", "#573a20", "B", "#7a5636", "k", "#33200f");

    private static BufferedImage litter(int v) {
        return SPR.computeIfAbsent("lit" + v, k -> {
            switch (v) {
                case 0: return XBarrel.rows(new String[]{".G..g..", "g.gG.g.", ".gGdGg.", "..dgd.."}, FP, "#0e2210"); // grass
                case 1: return XBarrel.rows(new String[]{"..g.g.g..", ".g.G.G.g.", "g.gGgGg.g", "..gdGdg..", "....d...."}, FP, "#0e2210"); // fern
                case 2: return XBarrel.rows(new String[]{".rRr....", "rwrRr.r.", ".ss..rRr", ".ss...s."}, FP, "#2a1208"); // mushrooms
                case 3: return XBarrel.rows(new String[]{"y....l.", ".o.....", "....y..", ".l....o", "...o..."}, FP, null); // fallen leaves
                case 4: return XBarrel.rows(new String[]{"..l...", "y...o.", "..y..."}, FP, null);
                case 5: return XBarrel.rows(new String[]{"..w.w..", ".wsws..", "..s.sw.", "..d.ds."}, FP, "#16261a"); // pale mushrooms
                default: return XBarrel.rows(new String[]{"g..G.", ".gGg.", ".dgd."}, FP, "#0e2210");
            }
        });
    }

    /** a root creeping n art pixels out of the wall (painted pointing right) */
    private static BufferedImage root(int n, int seed) {
        Spr s = new Spr(n + 2, 9);
        double y = 4;
        for (int x = 0; x < n; x++) {
            int th = x < n / 3 ? 2 : 1;
            for (int q = 0; q < th; q++) {
                s.p(x, y + q, q == 0 ? (x % 3 == 0 ? "#7a5636" : "#573a20") : "#33200f");
            }
            long hh = Util.hash(x + seed, 7) % 6;
            y += hh == 0 ? -1 : hh == 1 ? 1 : 0;
            y = Math.max(1, Math.min(6, y));
            if (x == n / 2 && n > 8) { // a side root
                for (int q = 1; q < 5; q++) {
                    s.p(x + q, y + (seed % 2 == 0 ? q : -q) * .7, "#573a20");
                }
            }
        }
        return s.img("#1a1008");
    }

    private void forest(Level.Corridor c, int r0, int r1, Clusters.R G, int ci) {
        int len = r1 - r0 + 1, seed = ci * 57 + 11, m = c.mid;
        int[] vis = tile(c, (r0 + r1) / 2, 0);
        if (c.horiz) {
            It a = add(wall, "img", r0 * T, (m - 3) * T + 10, vis[0], vis[1]);
            a.im = ivyTop(len, seed);
            It b = add(wall, "img", r0 * T, (m + 2) * T - 16, vis[0], vis[1]);
            b.im = ivyBand(len, seed + 5, 0);
            for (int r = r0 + 2 + (int) (G.n() * 3); r <= r1 - 2; r += 3 + (int) (G.n() * 4)) { // trees against the top wall
                It t = add(wall, "tree", r * T + 16 + (G.n() - .5) * 12, (m - 1) * T + 5, r, m - 1);
                t.im = tree(G.n() < .22 ? 2 : 0, (int) (G.n() * 3));
                t.flip = G.n() < .5;
            }
            for (int r = r0 + 1; r <= r1 - 1; r++) { // creepers hanging down the wall, swaying
                if (G.n() < .5) {
                    It h = add(wall, "hang", r * T + G.n() * T, (m - 3) * T + 16 + G.n() * 10, r, m - 1);
                    h.n = 7 + (int) (G.n() * 10);
                    h.ph = G.n() * 6.28;
                }
            }
        } else {
            It a = add(wall, "img", (m - 2) * T + 20, r0 * T, vis[0], vis[1]);
            a.im = ivyBand(len, seed, 1);
            It b = add(wall, "img", (m + 2) * T - 16, r0 * T, vis[0], vis[1]);
            b.im = ivyBand(len, seed + 5, 2);
            for (int sd = 0; sd < 2; sd++) { // slim trees along both sides, their crowns leaning over the wall
                for (int r = r0 + 2 + (int) (G.n() * 3); r <= r1 - 1; r += 2 + (int) (G.n() * 4)) {
                    if (r % 4 == (sd == 0 ? 1 : 3)) { // the glowing flower stands here
                        continue;
                    }
                    It t = add(wall, "tree", sd == 0 ? (m - 1) * T + 6 : (m + 2) * T - 6, r * T + 24 + G.n() * 8, m + (sd == 0 ? -1 : 1), r);
                    t.im = tree(G.n() < .25 ? 2 : 1, (int) (G.n() * 3));
                    t.flip = G.n() < .5;
                }
            }
        }
        // on the floor: roots out of the walls, undergrowth along the edges, leaves everywhere
        for (int r = r0 + 1; r <= r1 - 1; r++) {
            for (int lane = -1; lane <= 1; lane++) {
                int[] t = tile(c, r, lane);
                double v = G.n();
                if (lane != 0 && v < .2) {
                    It o = add(floor, "root", 0, 0, t[0], t[1]);
                    o.n = 9 + (int) (G.n() * 12);
                    o.v = (int) (G.n() * 1000);
                    o.im = root(o.n, o.v);
                    double off = G.n() * T;
                    // side: which wall it comes out of
                    o.ph = c.horiz ? (lane < 0 ? 1 : 3) : (lane < 0 ? 0 : 2);
                    o.x = c.horiz ? t[0] * T + off : (lane < 0 ? t[0] * T : t[0] * T + T);
                    o.y = c.horiz ? (lane < 0 ? t[1] * T : t[1] * T + T) : t[1] * T + off;
                } else if (lane != 0 && v < .78) {
                    double e = 3 + G.n() * 9; // close to the wall
                    double x = c.horiz ? t[0] * T + G.n() * T : (lane < 0 ? t[0] * T + e : t[0] * T + T - e);
                    double y = c.horiz ? (lane < 0 ? t[1] * T + e + 4 : t[1] * T + T - e) : t[1] * T + G.n() * T;
                    double q = G.n();
                    It o = add(floor, "lit", x, y, t[0], t[1]);
                    o.im = litter(q < .34 ? 0 : q < .56 ? 1 : q < .68 ? 2 : q < .76 ? 5 : q < .9 ? 6 : 3);
                    o.flip = G.n() < .5;
                } else if (v > .8) {
                    It o = add(floor, "lit", t[0] * T + 4 + G.n() * 24, t[1] * T + 4 + G.n() * 24, t[0], t[1]);
                    o.im = litter(G.n() < .5 ? 3 : 4);
                    o.flip = G.n() < .5;
                }
            }
            if (r % 3 == 0) { // a leaf drifting down
                int[] t = tile(c, r, 0);
                It o = add(wall, "fall", t[0] * T + 16, t[1] * T + 16, t[0], t[1]);
                o.ph = G.n() * 9;
                o.v = (int) (G.n() * 4);
            }
        }
    }

    // ================================================================== level 4: the witches' gallery

    private static final String[][] ART = {
        {"....kk....", "...kkkk...", "...kkkk...", "..kppppk..", ".kkkkkkkk.", "..hGGGGh..", "..GeGGeG..", "..GGGGGG..", "..hGGnGh..", "..hGmmGh..", ".vvvGGvvv.", "vvvvvvvvvv", "vvvvsvvvvv"},
        {"..........", ".k......k.", ".kk....kk.", ".kkkkkkkk.", ".kekkkkek.", ".kkkkkkkk.", ".kkknnkkk.", "..kwkkwk..", "...kkkk...", "..kkkkkk..", ".kkkkkkkkt", ".kkkkkkkkt", ".kkkkkkktt"},
        {"..........", "...wwww...", "..wwwwww..", ".wwwwwwww.", ".wKKwwKKw.", ".wKEwwEKw.", ".wwwKKwww.", "..wwwwww..", "..wKwKwK..", "...wwww...", "..b....b..", ".bbb..bbb.", "..b....b.."},
        {"..........", "....cc....", "....cc....", "....gg....", "...g..g...", "..gLLLLg..", ".gLLlLLLg.", ".gLLLLLLg.", ".gLLLLlLg.", "..gLLLLg..", "...gggg...", "tttttttttt", "tttttttttt"},
        {"..........", ".....ooo..", "....ooooo.", "k...ooMoo.", ".k..ooooo.", ".....ooo..", "..k.......", "...k....k.", "f........f", "ff..ff..ff", "fff.fff.ff", "ffffffffff", "ffffffffff"},
        {"..........", "...kkk....", "..kkEkk...", "..kkkkyy..", "..kkkk....", ".kkkkkk...", ".kkkkkkk..", "kkkkkkkk..", "kkkkkkk...", ".kkkkk....", "..u.u.....", "tttttttttt", ".........."}};
    private static final Map<Character, String> AP = XBarrel.pal("k", "#16121c", "p", "#b060ff", "G", "#8ac86a", "h", "#e8e0d0", "e", "#fff06a", "n", "#5a9a48", "m", "#3a1a30", "v", "#4a2a6a",
            "s", "#ffd040", "w", "#e8e0c8", "K", "#1a1018", "E", "#ff4040", "b", "#c8c0a8", "c", "#c89a5a", "g", "#9ad8e8", "L", "#7ad04a", "l", "#d8ffb0", "t", "#5a3a24", "M", "#c8c088",
            "f", "#16241c", "y", "#e8b040", "u", "#8a7a5a", "o", "#f0e8b0");
    private static final String[] ART_BG = {"#2a3a52", "#4a3a78", "#2a1a30", "#1e2a3a", "#3a4682", "#6a5a8a"};
    /** the eyes (or bubbles) of each picture, in picture pixels, and the colour they flare up in */
    private static final int[][][] EYES = {{{3, 6}, {6, 6}}, {{2, 4}, {7, 4}}, {{3, 5}, {6, 5}}, {{4, 6}, {6, 8}}, {}, {{4, 2}}};
    private static final int[] EYE_C = {0xFFF06A, 0xFFE040, 0xFF4040, 0xD8FFB0, 0, 0xFF4040};

    /** a framed picture: v = which one, gold (0) or ebony (1) frame, hung a little crooked or not */
    private static BufferedImage picture(int v, int frame, int tilt) {
        return SPR.computeIfAbsent("pic" + v + "_" + frame + "_" + tilt, k -> {
            Spr s = new Spr(14, 18);
            String[] F = frame == 0 ? new String[]{"#c9a55a", "#f0d890", "#8a6a30"} : new String[]{"#3a2440", "#6e4c70", "#1e1224"};
            for (int x = 0; x < 14; x++) {
                int o = tilt == 0 ? 0 : (tilt > 0 ? x : 13 - x) / 7;
                for (int y = 0; y < 17; y++) {
                    boolean edge = x == 0 || x == 13 || y == 0 || y == 16, in = x == 1 || x == 12 || y == 1 || y == 15;
                    String col;
                    if (edge) {
                        col = (x == 0 || y == 0) ? F[1] : F[2];
                    } else if (in) {
                        col = F[0];
                    } else {
                        char ch = ART[v][y - 2].charAt(x - 2);
                        col = ch == '.' ? ART_BG[v] : AP.get(ch);
                    }
                    s.p(x, y + o, col);
                }
            }
            if (frame == 1) { // gold studs at the corners
                for (int[] q : new int[][]{{0, 0}, {13, 0}, {0, 16}, {13, 16}}) {
                    s.p(q[0], q[1] + (tilt == 0 ? 0 : (tilt > 0 ? q[0] : 13 - q[0]) / 7), "#f0d890");
                }
            }
            return s.img("#0c0812");
        });
    }

    /** a spell circle drawn on the floor, turned by f of 6 steps; green or violet */
    private static BufferedImage circle(int f, int col) {
        return SPR.computeIfAbsent("circ" + f + "_" + col, k -> {
            Spr s = new Spr(25, 25);
            String a = col == 0 ? "#b060ff" : "#7ad04a", b = col == 0 ? "#e8b8ff" : "#d8ffb0";
            double a0 = f * Math.PI / 18;
            for (int i = 0; i < 120; i++) { // two rings: the outer one whole, the inner one dotted
                double an = i * Math.PI / 60;
                s.p(12 + Math.cos(an) * 11.4, 12 + Math.sin(an) * 11.4, a);
                if ((i + f * 2) % 4 < 2) {
                    s.p(12 + Math.cos(an) * 7.6, 12 + Math.sin(an) * 7.6, a);
                }
            }
            for (int i = 0; i < 3; i++) { // a triangle inside, and its twin upside down: a six-pointed star
                for (int tw = 0; tw < 2; tw++) {
                    double p = a0 * (tw == 0 ? 1 : -1) + i * 2.0944 + tw * 1.0472, q = p + 2.0944;
                    s.ln(12 + Math.cos(p) * 7.2, 12 + Math.sin(p) * 7.2, 12 + Math.cos(q) * 7.2, 12 + Math.sin(q) * 7.2, tw == 0 ? a : b);
                }
            }
            for (int i = 0; i < 6; i++) { // rune marks between the rings
                double an = -a0 + i * 1.0472 + .5;
                int rx = (int) Math.round(12 + Math.cos(an) * 9.5), ry = (int) Math.round(12 + Math.sin(an) * 9.5);
                s.p(rx, ry, b);
                s.p(rx + (i % 2 == 0 ? 1 : 0), ry + (i % 2 == 0 ? 0 : 1), b);
                if (i % 3 == 0) {
                    s.p(rx - 1, ry - 1, b);
                }
            }
            s.p(12, 12, b);
            return s.img(null);
        });
    }

    private void gallery(Level.Corridor c, int r0, int r1, Clusters.R G) {
        int m = c.mid;
        int last = -9, pv = (int) (G.n() * 6);
        for (int r = r0 + 2; r <= r1 - 2; r++) {
            if (c.horiz) { // pictures on the top wall, not above a lantern
                int q = r % 4;
                if (q == 1 || r - last < 2 || (q != 3 && G.n() < .45)) {
                    continue;
                }
                last = r;
                It p = add(wall, "pic", r * T + 16, (m - 3) * T + 36 + (int) (G.n() * 3) * 2, r, m - 1);
                pv = (pv + 1 + (int) (G.n() * 4)) % 6;
                p.v = pv;
                p.n = (int) (G.n() * 2) * 10 + (G.n() < .3 ? (G.n() < .5 ? 1 : 2) : 0);
                p.ph = G.n() * 9;
            } else { // pictures floating beside the path, one opposite each lantern
                int q = r % 4;
                if (q != 1 && q != 3) {
                    continue;
                }
                boolean left = q == 3;
                It p = add(wall, "picF", left ? (m - 1) * T + 6 : (m + 2) * T - 6, r * T + 20, m + (left ? -1 : 1), r);
                pv = (pv + 1 + (int) (G.n() * 4)) % 6;
                p.v = pv;
                p.n = (int) (G.n() * 2) * 10;
                p.ph = G.n() * 9;
            }
        }
        for (int r = r0 + 3 + (int) (G.n() * 2); r <= r1 - 3; r += 5 + (int) (G.n() * 3)) { // spell circles down the middle
            int[] t = tile(c, r, 0);
            It o = add(floor, "circ", t[0] * T + 16, t[1] * T + 16, t[0], t[1]);
            o.v = (int) (G.n() * 2);
            o.ph = G.n() * 9;
        }
        int[] t = tile(c, (r0 + r1) / 2, 0); // one spark of magic wandering up and down the corridor
        It w = add(wall, "wisp", 0, 0, t[0], t[1]);
        w.px = new int[]{c.horiz ? 1 : 0, m, r0 + 1, r1 - 1};
        w.v = (int) (G.n() * 2);
        w.ph = G.n() * 20;
    }

    // ================================================================== level 5: the way into hell

    private static final String ST = "#aab0b8", SL = "#e8ecf0", SD = "#5a5e66", IR = "#3a3a42", IL = "#6a6a72", WD = "#5a3a24", WL = "#7a5234", WK = "#3a2416", BL = "#8a1a14";

    /** an executioner's tool. 0 axe, 1 scythe, 2 guillotine blade, 3 cleaver, 4 crossed halberds; 5 hook, 6 spiked ball, 7 cage with a skull, 8 axe head (these four hang on chains) */
    private static BufferedImage tool(int v) {
        return SPR.computeIfAbsent("tool" + v, k -> {
            Spr s;
            switch (v) {
                case 0: { // long axe, blade up
                    s = new Spr(13, 25);
                    s.r(7, 1, 2, 23, WD);
                    s.r(7, 1, 1, 23, WL);
                    s.r(7, 23, 2, 2, IR);
                    for (int y = 2; y <= 12; y++) {
                        int w = (int) Math.round(6.5 * Math.sin(Math.PI * (y - 1.5) / 11.5));
                        for (int x = 7 - w; x < 7; x++) {
                            s.p(x, y, x == 7 - w ? SL : x >= 5 ? SD : ST);
                        }
                    }
                    s.r(9, 5, 2, 4, SD);
                    s.p(11, 6, ST);
                    s.p(11, 7, ST);
                    for (int[] q : new int[][]{{1, 9}, {1, 10}, {2, 11}, {2, 12}, {3, 12}, {2, 13}}) {
                        s.p(q[0], q[1], BL);
                    }
                    s.p(7, 15, IR);
                    s.p(8, 15, IL);
                    break;
                }
                case 1: { // scythe
                    s = new Spr(19, 25);
                    s.ln(4, 24, 13, 3, WD);
                    s.ln(5, 24, 14, 3, WK);
                    for (int i = 0; i <= 13; i++) {
                        double x = 14 - i, y = 2 + i * i * .034;
                        int th = i < 4 ? 3 : i < 9 ? 2 : 1;
                        for (int q = 0; q < th; q++) {
                            s.p(x, y + q, q == th - 1 ? SL : q == 0 ? SD : ST);
                        }
                    }
                    s.p(1, 8, BL);
                    s.p(2, 9, BL);
                    s.p(1, 10, BL);
                    s.r(13, 2, 2, 2, IR);
                    break;
                }
                case 2: { // the blade of a guillotine on two chains
                    s = new Spr(16, 21);
                    for (int y = 0; y < 6; y++) {
                        s.p(3, y, y % 2 == 0 ? IL : IR);
                        s.p(12, y, y % 2 == 0 ? IL : IR);
                    }
                    s.r(0, 6, 16, 3, WD);
                    s.r(0, 6, 16, 1, WL);
                    s.r(0, 8, 16, 1, WK);
                    s.p(1, 7, IL);
                    s.p(14, 7, IL);
                    for (int x = 1; x <= 14; x++) {
                        int by = 13 + (x * 6) / 14;
                        for (int y = 9; y <= by; y++) {
                            s.p(x, y, y == by ? SL : y == 9 ? SD : (x + y) % 7 == 0 ? SD : ST);
                        }
                    }
                    for (int[] q : new int[][]{{12, 18}, {13, 18}, {14, 19}, {13, 19}, {14, 20}, {11, 17}}) {
                        s.p(q[0], q[1], BL);
                    }
                    break;
                }
                case 3: { // a great cleaver, handle up
                    s = new Spr(10, 21);
                    s.r(6, 0, 2, 7, WD);
                    s.r(6, 0, 1, 7, WL);
                    s.p(6, 3, IR);
                    s.p(7, 3, IR);
                    for (int y = 7; y <= 19; y++) {
                        for (int x = 1; x <= 8; x++) {
                            if (y == 19 && (x < 2 || x > 7)) {
                                continue;
                            }
                            s.p(x, y, x == 1 ? SL : x == 8 || y == 7 ? SD : ST);
                        }
                    }
                    s.p(6, 9, "#1a1418");
                    s.p(1, 15, BL);
                    s.p(1, 16, BL);
                    s.p(2, 17, BL);
                    s.p(1, 18, BL);
                    s.p(2, 19, BL);
                    break;
                }
                case 4: { // two halberds crossed
                    s = new Spr(23, 25);
                    for (int sd = 0; sd < 2; sd++) {
                        int x0 = sd == 0 ? 2 : 20, x1 = sd == 0 ? 20 : 2, dir = sd == 0 ? 1 : -1;
                        s.ln(x0, 24, x1, 2, sd == 0 ? WD : WK);
                        s.ln(x0 + dir, 24, x1 + dir, 2, sd == 0 ? WL : WD);
                        // head at the top end: a spike and a small axe blade
                        s.ln(x1, 2, x1 + dir, 0, SL);
                        for (int q = 0; q < 4; q++) {
                            s.r(x1 - dir * (q + 1) - (dir > 0 ? 0 : 0), 3 + q, 2, 1, q == 3 ? SL : ST);
                        }
                        s.p(x1 + dir * 2, 4, SD);
                    }
                    s.r(10, 12, 3, 3, IR);
                    s.p(11, 13, IL);
                    break;
                }
                case 5: // meat hook
                    return XBarrel.rows(new String[]{"..i..", "..i..", "..s..", "..s.s", "s.s.S", "s...S", ".SSS."}, XBarrel.pal("i", IR, "s", ST, "S", SL), "#120c0c");
                case 6: { // spiked ball
                    s = new Spr(9, 9);
                    s.e(4.5, 4.5, 3, 3, "#4a4e56");
                    s.p(3, 3, "#9aa0a8");
                    s.p(4, 3, "#6a6e76");
                    for (int[] q : new int[][]{{4, 0}, {4, 8}, {0, 4}, {8, 4}, {1, 1}, {7, 1}, {1, 7}, {7, 7}}) {
                        s.p(q[0], q[1], SL);
                    }
                    break;
                }
                case 7: // a hanging cage with a skull in it
                    return XBarrel.rows(new String[]{"...ii...", "..iIIi..", ".iI..Ii.", "iI.ww.Ii", "i.wwww.i", "i.wkwk.i", "i.wwww.i", "i..ww..i", "iIi..iIi", ".iiIIii."},
                            XBarrel.pal("i", IR, "I", IL, "w", "#e8e0c8", "k", "#1a1018"), "#120c0c");
                default: { // a broad axe head on its chain
                    s = new Spr(11, 9);
                    for (int x = 0; x < 11; x++) {
                        int h2 = (int) Math.round(2 + 5 * Math.abs(x - 5) / 5.0);
                        for (int y = 0; y < h2; y++) {
                            s.p(x, 1 + y, y == h2 - 1 ? SL : x == 5 ? SD : ST);
                        }
                    }
                    s.r(4, 0, 3, 2, IR);
                    s.p(0, 7, BL);
                    s.p(1, 6, BL);
                    break;
                }
            }
            return s.img("#120c0c");
        });
    }

    /** a crack in the floor with lava in it: a wandering line with side branches, painted in 3 frames so the glow flows along it */
    private static It fissure(int seed, boolean across, int n) {
        List<int[]> pts = new ArrayList<>();
        double x = 0, y = 0;
        for (int i = 0; i < n; i++) {
            pts.add(new int[]{(int) Math.round(x), (int) Math.round(y), i});
            long q = Util.hash(seed + i * 3, 17) % 7;
            double side = q < 2 ? -1 : q < 4 ? 1 : 0;
            if (across) {
                y += 1;
                x += side;
            } else {
                x += 1;
                y += side * .8;
            }
            if (Util.hash(seed, i * 5 + 1) % 9 == 0 && i > 3 && i < n - 6) { // a branch
                double bx = x, by = y, dx = across ? (seed + i) % 2 == 0 ? 1 : -1 : .6, dy = across ? .6 : (seed + i) % 2 == 0 ? 1 : -1;
                int bn = 4 + (int) (Util.hash(seed + i, 3) % 6);
                for (int b = 0; b < bn; b++) {
                    bx += dx;
                    by += dy;
                    pts.add(new int[]{(int) Math.round(bx), (int) Math.round(by), i + b + 1});
                }
            }
            if (Util.hash(seed + i, 23) % 4 == 0) { // wider here
                pts.add(new int[]{(int) Math.round(x) + (across ? 1 : 0), (int) Math.round(y) + (across ? 0 : 1), i});
            }
        }
        int x0 = 999, y0 = 999, x1 = -999, y1 = -999;
        for (int[] p : pts) {
            x0 = Math.min(x0, p[0]);
            y0 = Math.min(y0, p[1]);
            x1 = Math.max(x1, p[0]);
            y1 = Math.max(y1, p[1]);
        }
        int w = x1 - x0 + 3, h = y1 - y0 + 3;
        It o = new It();
        o.fr = new BufferedImage[3];
        String[] LV = {"#ff5a1e", "#ff8a2a", "#ffd27a"};
        for (int f = 0; f < 3; f++) {
            Spr s = new Spr(w, h);
            for (int[] p : pts) { // the dark broken edge first
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    s.p(p[0] - x0 + 1 + d[0], p[1] - y0 + 1 + d[1], Util.hash(p[0] + d[0], p[1] + d[1]) % 4 == 0 ? "#3a1410" : "#160806");
                }
            }
            for (int[] p : pts) {
                int ph = ((p[2] - f * 2) % 6 + 6) % 6;
                s.p(p[0] - x0 + 1, p[1] - y0 + 1, LV[ph == 0 ? 2 : ph < 3 ? 1 : 0]);
            }
            o.fr[f] = s.img(null);
        }
        o.px = new int[pts.size() * 2];
        for (int i = 0; i < pts.size(); i++) {
            o.px[i * 2] = pts.get(i)[0] - x0 + 1;
            o.px[i * 2 + 1] = pts.get(i)[1] - y0 + 1;
        }
        o.v = x0;
        o.n = y0;
        return o;
    }

    private void hell(Level.Corridor c, int r0, int r1, Clusters.R G) {
        int m = c.mid;
        int last = -9, tv = (int) (G.n() * 5);
        for (int r = r0 + 2; r <= r1 - 2; r++) {
            int q = r % 5;
            if (c.horiz) { // tools on the top wall, some on chains; not above a brazier
                if (q == 1 || (q != 3 && G.n() < .22)) {
                    continue;
                }
                last = r;
                double v = G.n();
                if (v < .34) {
                    It o = add(wall, "chain", r * T + 16, (m - 3) * T + 18, r, m - 1);
                    o.v = 5 + (int) (G.n() * 4);
                    o.n = 5 + (int) (G.n() * 6);
                    o.ph = G.n() * 6.28;
                    if (o.v == 5 && G.n() < .7) { // hooks come in threes
                        for (int e = -1; e <= 1; e += 2) {
                            It o2 = add(wall, "chain", r * T + 16 + e * 9, (m - 3) * T + 18, r, m - 1);
                            o2.v = 5;
                            o2.n = 3 + (int) (G.n() * 7);
                            o2.ph = G.n() * 6.28;
                        }
                    }
                } else {
                    It o = add(wall, "tool", r * T + 16, (m - 3) * T + 18, r, m - 1);
                    tv = (tv + 1 + (int) (G.n() * 3)) % 5;
                    o.v = tv;
                    o.flip = G.n() < .5;
                }
            } else { // iron arms out of the side walls, a tool swinging from each
                boolean left = q == 3 || q == 0, right = q == 1 || q == 2;
                It o = add(wall, "arm", left ? (m - 1) * T - 6 : (m + 2) * T + 6, r * T + 4, m + (left ? -1 : 1), r);
                o.flip = !left;
                double v = G.n(); // a hook, a spiked ball, a cage, an axe head, or one of the long tools
                o.v = v < .16 ? 5 : v < .3 ? 6 : v < .46 ? 7 : v < .6 ? 8 : v < .76 ? 3 : v < .9 ? 0 : 1;
                o.n = o.v < 5 ? 2 + (int) (G.n() * 2) : 3 + (int) (G.n() * 5);
                o.ph = G.n() * 6.28;
            }
        }
        // cracks with lava: some run across the way, some along it
        for (int r = r0 + 2 + (int) (G.n() * 2); r <= r1 - 2; r += 2 + (int) (G.n() * 3)) {
            boolean across = G.n() < .6;
            int seed = (int) (G.n() * 100000);
            int n = across ? 20 + (int) (G.n() * 24) : 22 + (int) (G.n() * 30);
            It o = fissure(seed, across == c.horiz, n);
            // where its first point lies: at one edge for a crack across, on a lane for one that runs along
            boolean far = G.n() < .5;
            int[] t = tile(c, r, across ? (far ? 1 : -1) : (int) (G.n() * 3) - 1);
            double sx, sy;
            if (across) {
                // start at the wall and run inwards (the painted line runs down or right; flip the start for the far side)
                if (c.horiz) {
                    sx = r * T + G.n() * T;
                    sy = far ? (m + 2) * T - 4 - n * 2 : (m - 1) * T + 4;
                } else {
                    sy = r * T + G.n() * T;
                    sx = far ? (m + 2) * T - 4 - n * 2 : (m - 1) * T + 4;
                }
            } else {
                double lane = t[c.horiz ? 1 : 0] * T + 6 + G.n() * 20;
                double runStart = Math.min(r * T + G.n() * 16, (r1 - 1) * T - n * 2.0);
                sx = c.horiz ? runStart : lane;
                sy = c.horiz ? lane : runStart;
                if (runStart < (r0 + 1) * T) {
                    continue;
                }
            }
            o.k = "fis";
            o.x = sx + o.v * 2 - 2; // the top-left of its picture in map units
            o.y = sy + o.n * 2 - 2;
            int[] vt = tile(c, r, 0);
            o.tx = vt[0];
            o.ty = vt[1];
            o.ph = G.n() * 9;
            floor.add(o);
        }
    }

    // ================================================================== drawing

    private boolean seen(MapRenderer M, It o, double pad) {
        return M.inViewW(o.x, o.y, pad) && M.tileVisible(o.tx, o.ty);
    }

    /** on the floor, under everything that stands on it */
    void drawFloor(MapRenderer M, double time) {
        for (It o : floor) {
            switch (o.k) {
                case "lit":
                    if (seen(M, o, 30)) {
                        M.dS(o.im, o.x, o.y, .5, 1, 1, o.flip);
                    }
                    break;
                case "root": {
                    if (!seen(M, o, 60)) {
                        break;
                    }
                    int side = (int) o.ph; // 0 out of the left wall, 2 out of the right one, 1 from the top, 3 from the bottom
                    if (side == 0) {
                        M.dS(o.im, o.x - 2, o.y, 0, .5, 1, false);
                    } else if (side == 2) {
                        M.dS(o.im, o.x + 2, o.y, 1, .5, 1, true);
                    } else {
                        M.dS(turned(o, side == 1), o.x, side == 1 ? o.y - 2 : o.y + 2, .5, side == 1 ? 0 : 1, 1, false);
                    }
                    break;
                }
                case "circ":
                    if (seen(M, o, 50)) {
                        M.dS(circle((int) Math.floor(time * 5 + o.ph) % 6, o.v), o.x, o.y, .5, .5, .5 + .3 * Math.sin(time * 1.7 + o.ph), false);
                    }
                    break;
                case "fis": {
                    if (!M.inViewW(o.x + o.fr[0].getWidth(), o.y + o.fr[0].getHeight(), 140) || !M.tileVisible(o.tx, o.ty)) {
                        break;
                    }
                    M.dS(o.fr[(int) Math.floor(time * 5 + o.ph) % 3], o.x, o.y, 0, 0, 1, false);
                    // an ember jumps out now and then
                    int np = o.px.length / 2;
                    for (int e = 0; e < 2; e++) {
                        double cyc = time * .7 + o.ph + e * .5, u = cyc % 1;
                        int j = (int) (Util.hash((int) Math.floor(cyc) + e * 31, (int) (o.ph * 100)) % np);
                        if (u < .6) {
                            double ex = o.x + o.px[j * 2] * 2, ey = o.y + o.px[j * 2 + 1] * 2 - u * 26;
                            M.bA(1 - u / .6);
                            M.bR(ex, ey, 1, 1, u < .3 ? "#ffe8a0" : "#ff8a2a");
                            M.bA(1);
                        }
                    }
                    break;
                }
                default:
                    break;
            }
        }
    }

    private static final Map<BufferedImage, BufferedImage[]> TURN = new HashMap<>();

    /** a root painted pointing right, turned to point down (out of the top wall) or up */
    private static BufferedImage turned(It o, boolean down) {
        BufferedImage[] t = TURN.computeIfAbsent(o.im, a -> {
            BufferedImage d = new BufferedImage(a.getHeight(), a.getWidth(), BufferedImage.TYPE_INT_ARGB), u = new BufferedImage(a.getHeight(), a.getWidth(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < a.getHeight(); y++) {
                for (int x = 0; x < a.getWidth(); x++) {
                    d.setRGB(y, x, a.getRGB(x, y));
                    u.setRGB(y, a.getWidth() - 1 - x, a.getRGB(x, y));
                }
            }
            return new BufferedImage[]{d, u};
        });
        return t[down ? 0 : 1];
    }

    private static void chain(MapRenderer M, double x, double y, int n, double sway) {
        for (int i = 0; i < n; i++) {
            M.bR(x + Math.round(sway * i / n) * 2 - 1, y + i * 2, 1, 1, i % 2 == 0 ? IL : IR);
        }
    }

    /** on and along the walls */
    void drawWall(MapRenderer M, double time) {
        for (It o : wall) {
            switch (o.k) {
                case "img":
                    if (M.tileVisible(o.tx, o.ty) && M.inViewW(o.x + o.im.getWidth(), o.y + o.im.getHeight(), Math.max(o.im.getWidth(), o.im.getHeight()) * 2 + 40)) {
                        M.dS(o.im, o.x, o.y, 0, 0, 1, false);
                    }
                    break;
                case "tree":
                    if (seen(M, o, 90)) {
                        M.dS(o.im, o.x, o.y, .5, 1, 1, o.flip);
                    }
                    break;
                case "hang": {
                    if (!seen(M, o, 60)) {
                        break;
                    }
                    for (int i = 0; i < o.n; i++) { // a creeper hanging down the wall: the lower, the more it swings
                        double sx = o.x + Math.round(Math.sin(time * 1.5 + o.ph + i * .35) * i * .16) * 2;
                        M.bR(sx, o.y + i * 2, 1, 1, i % 3 == 0 ? "#56a43e" : "#2f6a2a");
                        if (i % 4 == 2) {
                            M.bR(sx + (i % 8 == 2 ? 2 : -2), o.y + i * 2, 1, 1, "#86c860");
                        }
                    }
                    break;
                }
                case "fall": {
                    if (!M.tileVisible(o.tx, o.ty)) {
                        break;
                    }
                    double cyc = time * .16 + o.ph, u = cyc % 1;
                    long h = Util.hash((int) Math.floor(cyc), (int) (o.ph * 100));
                    double x = o.x - 40 + (h % 80) + Math.sin(u * 9 + o.ph) * 9, y = o.y - 44 + u * 80;
                    if (u < .9 && M.inViewW(x, y, 10)) {
                        M.bA(u < .1 ? u * 10 : u > .75 ? (.9 - u) / .15 : 1);
                        String col = new String[]{"#8a9a3a", "#b8963a", "#6aa83e", "#a8562a"}[o.v];
                        boolean tw = Math.sin(u * 30 + o.ph) > 0; // it turns as it falls
                        M.bR(x, y, tw ? 2 : 1, tw ? 1 : 2, col);
                        M.bA(1);
                    }
                    break;
                }
                case "pic":
                case "picF": {
                    if (!seen(M, o, 50)) {
                        break;
                    }
                    boolean fl = o.k.equals("picF");
                    double bob = fl ? Math.round(Math.sin(time * 1.5 + o.ph) * 1.6) * 2 : 0, x = o.x, y = o.y + bob;
                    int frame = o.n / 10, tilt = o.n % 10;
                    if (fl) { // it floats: a shadow under it, and a few motes of the spell that holds it up
                        M.bA(.3);
                        M.bSp(x - 10, x + 10, o.y + 24, 0xFF000000);
                        M.bSp(x - 6, x + 6, o.y + 26, 0xFF000000);
                        M.bA(1);
                        for (int i = 0; i < 3; i++) {
                            double u = (time * .6 + o.ph + i * .33) % 1;
                            M.bA(1 - u);
                            M.bR(x - 10 + i * 9 + Math.sin(u * 6 + i) * 2, y + 20 - u * 14, 1, 1, i == 1 ? "#d8ffb0" : "#e8b8ff");
                        }
                        M.bA(1);
                    } else { // the nail and the cord it hangs by
                        M.bR(x, y - 22, 1, 1, "#c9a55a");
                        M.bR(x - 2, y - 20, 1, 1, "#5a4a3a");
                        M.bR(x + 2, y - 20, 1, 1, "#5a4a3a");
                    }
                    BufferedImage im = picture(o.v, frame, tilt == 2 ? -1 : tilt);
                    M.dS(im, x, y, .5, .5, 1, false);
                    // the eyes flare up and blink
                    double tt = (time + o.ph) % 5.3;
                    boolean blink = tt < .14, flare = Math.sin(time * 2.1 + o.ph) > .35;
                    for (int[] e : EYES[o.v]) {
                        int off = tilt == 0 ? 0 : (tilt == 1 ? e[0] + 2 : 11 - e[0]) / 7;
                        double ex = x - 14 + (e[0] + 2) * 2, ey = y - 18 + (e[1] + 2 + off) * 2;
                        if (blink) {
                            M.bR(ex, ey, 1, 1, "#16121c");
                        } else if (flare) {
                            M.bR(ex, ey, 1, 1, "#ffffff");
                        }
                    }
                    break;
                }
                case "wisp": {
                    if (!M.tileVisible(o.tx, o.ty)) {
                        break;
                    }
                    for (int i = 9; i >= 0; i--) {
                        double[] p = wisp(o, time - i * .045);
                        if (!M.inViewW(p[0], p[1], 10)) {
                            continue;
                        }
                        M.bA(1 - i / 10.0);
                        M.bR(p[0] - (i < 3 ? 2 : 0), p[1] - (i < 3 ? 2 : 0), i < 3 ? 2 : 1, i < 3 ? 2 : 1, i == 0 ? "#ffffff" : o.v == 0 ? (i < 5 ? "#e8b8ff" : "#b060ff") : (i < 5 ? "#d8ffb0" : "#7ad04a"));
                    }
                    M.bA(1);
                    break;
                }
                case "tool":
                    if (seen(M, o, 60)) {
                        BufferedImage im = tool(o.v);
                        M.bR(o.x - 2, o.y - 4, 2, 1, IR); // the peg it hangs on
                        M.dS(im, o.x, o.y - 2, .5, 0, 1, o.flip);
                    }
                    break;
                case "chain": {
                    if (!seen(M, o, 60)) {
                        break;
                    }
                    double sw = Math.sin(time * 1.3 + o.ph) * 1.6;
                    M.bR(o.x - 2, o.y - 2, 2, 1, IR);
                    chain(M, o.x, o.y, o.n, sw);
                    M.dS(tool(o.v), o.x + Math.round(sw) * 2, o.y + o.n * 2 - 2, .5, 0, 1, false);
                    break;
                }
                case "arm": {
                    if (!seen(M, o, 70)) {
                        break;
                    }
                    int d = o.flip ? -1 : 1; // the arm reaches into the corridor
                    double ax = o.x, ay = o.y, ex = ax + d * 26, lo = Math.min(ax, ex), hi = Math.max(ax, ex) + 2;
                    M.bSp(lo, hi, ay + 2, 0xFF1a1618);
                    M.bSp(lo, hi, ay, Util.c(IR));
                    M.bSp(lo, hi, ay - 2, 0xFF8a8a92);
                    for (int i = 1; i < 7; i++) { // the brace under it
                        M.bR(ax + d * i * 2 - 1, ay + 14 - i * 2, 1, 1, i % 2 == 0 ? IL : IR);
                    }
                    M.bR(ax - (d > 0 ? 3 : 1), ay - 6, 2, 12, "#2a2428"); // the plate on the wall, two rivets
                    M.bR(ax - (d > 0 ? 3 : 1), ay - 4, 1, 1, "#8a8a92");
                    M.bR(ax - (d > 0 ? 3 : 1), ay + 12, 1, 1, "#8a8a92");
                    M.bR(ex - 1, ay - 4, 2, 4, "#2a2428"); // the ring at its end
                    double sw = Math.sin(time * 1.1 + o.ph) * 1.8;
                    // its shadow on the floor
                    M.bA(.28);
                    double th = tool(o.v).getHeight() * 2;
                    M.bSp(ex - 8 + Math.round(sw) * 2, ex + 10 + Math.round(sw) * 2, ay + o.n * 2 + th + 6, 0xFF000000);
                    M.bSp(ex - 5 + Math.round(sw) * 2, ex + 7 + Math.round(sw) * 2, ay + o.n * 2 + th + 8, 0xFF000000);
                    M.bA(1);
                    chain(M, ex, ay + 2, o.n, sw);
                    M.dS(tool(o.v), ex + Math.round(sw) * 2, ay + o.n * 2, .5, 0, 1, o.flip);
                    break;
                }
                default:
                    break;
            }
        }
        M.bA(1);
    }

    /** where the wandering spark is at this time */
    private static double[] wisp(It o, double time) {
        double a = o.px[2] * T + 8, b = o.px[3] * T + 24, len = Math.max(1, b - a), u = ((time + o.ph) * 52 / len) % 2;
        double run = a + (u < 1 ? u : 2 - u) * len, side = o.px[1] * T + 16 + Math.sin(time * 2.3 + o.ph) * 22;
        return o.px[0] == 1 ? new double[]{run, side - 10 + Math.sin(time * 5.1) * 3} : new double[]{side, run + Math.sin(time * 5.1) * 3};
    }

    void glows(MapRenderer M, MapRenderer.GlowFn glow, double time) {
        for (It o : floor) {
            if (!M.tileVisible(o.tx, o.ty)) {
                continue;
            }
            if (o.k.equals("circ") && M.inViewW(o.x, o.y, 60)) {
                glow.at(o.x, o.y, 34, o.v == 0 ? 0xB060FF : 0x7AD04A, .2 + .1 * Math.sin(time * 1.7 + o.ph));
            } else if (o.k.equals("fis")) {
                int np = o.px.length / 2;
                for (int j = 0; j < np; j += 9) {
                    double x = o.x + o.px[j * 2] * 2, y = o.y + o.px[j * 2 + 1] * 2;
                    if (M.inViewW(x, y, 30)) {
                        glow.at(x, y, 22, 0xFF6A2A, .2 + .08 * Math.sin(time * 3 + j + o.ph));
                    }
                }
            }
        }
        for (It o : wall) {
            if (!M.tileVisible(o.tx, o.ty)) {
                continue;
            }
            if ((o.k.equals("pic") || o.k.equals("picF")) && EYE_C[o.v] != 0 && M.inViewW(o.x, o.y, 40) && Math.sin(time * 2.1 + o.ph) > .35) {
                glow.at(o.x, o.y - 6, 12, EYE_C[o.v], .3);
            } else if (o.k.equals("wisp")) {
                double[] p = wisp(o, time);
                if (M.inViewW(p[0], p[1], 40)) {
                    glow.at(p[0], p[1], 26, o.v == 0 ? 0xB060FF : 0x7AD04A, .45);
                }
            }
        }
    }
}
