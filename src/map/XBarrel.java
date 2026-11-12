package map;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Themed TNT barrels, ported from the web version: the barrel body per level (bat on the lid, Venus flytrap, iridescent
 * clam, bubbling vial, ember spirit), their glows, the explosion in each level's own style and the floor scar it leaves.
 */
final class XBarrel {
    static final int PXS = 2, XB_W = 16, XB_H = 18;

    static final class C {
        final String[] w, hp;
        final String ln, riv, rim, face, fl, out;

        C(String[] w, String ln, String[] hp, String riv, String rim, String face, String fl, String out) {
            this.w = w;
            this.ln = ln;
            this.hp = hp;
            this.riv = riv;
            this.rim = rim;
            this.face = face;
            this.fl = fl;
            this.out = out;
        }
    }

    static final C[] XBB = {
        new C(new String[]{"#9a5e30", "#6e3e1e", "#4e2a12", "#2e180a"}, "#2a1608", new String[]{"#8a5a3a", "#5a3a2a", "#2e1e16"}, "#b0662e", "#3a3236", "#1e1a1c", "#2e282a", "#0e0806"),
        new C(new String[]{"#6e5a3a", "#54442a", "#3a2e1c", "#221a10"}, "#1e160c", new String[]{"#5a6a4a", "#3a4a3a", "#222c22"}, "#7a8a5a", "#3a3020", "#2a2016", "#3a2c1c", "#0a0e06"),
        new C(new String[]{"#4a8a94", "#2e6a76", "#1e4a58", "#12323e"}, "#0e2a34", new String[]{"#c87a3a", "#8a4a22", "#4a2a16"}, "#e09a5a", "#7a4a2a", "#a8602e", "#5a3420", "#04121a"),
        new C(new String[]{"#6a3e7a", "#4e2c5e", "#36203f", "#22142a"}, "#1a0e22", new String[]{"#4a4258", "#2a2232", "#16121c"}, "#9a6ad0", "#2a2232", "#161218", "#262028", "#08040c"),
        new C(new String[]{"#3a2622", "#2a1a16", "#1c1210", "#100a08"}, "#080404", new String[]{"#a8380e", "#4a1a10", "#200c08"}, "#ff8a3a", "#e0601e", "#2a1a14", "#3a2418", "#040202")};

    private final int li;
    private static final Map<String, BufferedImage> SPR = new HashMap<>();

    XBarrel(int li) {
        this.li = li;
    }

    private static int xbHW(int y) {
        return y < 3 ? 0 : (y < 5 || y > 15) ? 6 : 7;
    }

    private interface Mk {
        BufferedImage mk();
    }

    private static BufferedImage spr(String k, Mk f) {
        BufferedImage im = SPR.get(k);
        if (im == null) {
            im = Pix.managed(f.mk());
            SPR.put(k, im);
        }
        return im;
    }

    /** web sprRows: one character per pixel, '.' = empty */
    static BufferedImage rows(String[] rows, Map<Character, String> pal, String outline) {
        int w = 0;
        for (String r : rows) {
            w = Math.max(w, r.length());
        }
        Spr P = new Spr(w, rows.length);
        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) {
                char ch = rows[y].charAt(x);
                String c = ch == '.' ? null : pal.get(ch);
                if (c != null) {
                    P.p(x, y, c);
                }
            }
        }
        return P.img(outline);
    }

    static Map<Character, String> pal(String... kv) {
        Map<Character, String> m = new HashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(kv[i].charAt(0), kv[i + 1]);
        }
        return m;
    }

    private static final List<int[]> XB_RUNE = new ArrayList<>();
    private static List<int[]> XBV0;

    static {
        String[][] G = {{".x.", "xxx", ".x.", "x.x"}, {"xx.", "x.x", "xx.", "x.."}, {"x..", "xx.", "x.x", "x.."}};
        for (int i = 0; i < G.length; i++) {
            for (int y = 0; y < G[i].length; y++) {
                for (int x = 0; x < G[i][y].length(); x++) {
                    if (G[i][y].charAt(x) == 'x') {
                        XB_RUNE.add(new int[]{2 + i * 4 + x, 9 + y});
                    }
                }
            }
        }
    }

    /** lava veins (L5): short random cracks that skip the iron bands */
    private static List<int[]> xbVein() {
        if (XBV0 != null) {
            return XBV0;
        }
        Clusters.R r = Clusters.mkRng(4242);
        List<int[]> out = new ArrayList<>();
        for (int k = 0; k < 4; k++) {
            int x = 3 + (int) Math.floor(r.n() * 10), y = 8 + (int) Math.floor(r.n() * 6);
            for (int i = 0; i < 6; i++) {
                if (y != 6 && y != 7 && y != 14 && y != 15 && Math.abs(x + .5 - 8) <= xbHW(y)) {
                    out.add(new int[]{x, y});
                }
                x += r.n() < .5 ? -1 : 1;
                y += r.n() < .6 ? 1 : -1;
                y = Math.max(5, Math.min(17, y));
                x = Math.max(2, Math.min(13, x));
            }
        }
        XBV0 = out;
        return out;
    }

    private static void xbPaintBody(Spr P, C c) {
        for (int y = 3; y < XB_H; y++) {
            int hw = xbHW(y), pid = -9;
            for (int x = 0; x < XB_W; x++) {
                double d = x + .5 - 8;
                if (Math.abs(d) > hw) {
                    continue;
                }
                double u = d / hw;
                int id = (int) Math.floor((u + 1) * 2.6);
                String col = u < -.62 ? c.w[0] : u > .8 ? c.w[3] : u > .45 ? c.w[2] : c.w[1];
                if (pid != -9 && id != pid) {
                    col = c.ln;
                }
                pid = id;
                if (y == XB_H - 1) {
                    col = c.w[3];
                }
                P.p(x, y, col);
            }
        }
        for (int by : new int[]{6, 14}) {
            for (int x = 1; x < 15; x++) {
                double u = (x + .5 - 8) / 7;
                P.p(x, by, u < -.6 ? c.hp[0] : u > .6 ? c.hp[2] : c.hp[1]);
                P.p(x, by + 1, u > .5 ? c.hp[2] : c.hp[1]);
            }
            P.p(4, by, c.riv);
            P.p(11, by, c.riv);
        }
        P.e(8, 3, 6.3, 2.4, c.rim);
        P.e(8, 3, 4.9, 1.5, c.face);
        for (int x = 5; x < 11; x++) {
            P.p(x, 3, c.fl);
        }
    }

    private static long H2(int a, int b) {
        return Clusters.H2(a, b);
    }

    BufferedImage sprXB() {
        return spr("xb" + li, () -> {
            C c = XBB[li];
            Clusters.R R = Clusters.mkRng(li * 313 + 7);
            Spr P = new Spr(XB_W, XB_H);
            xbPaintBody(P, c);
            int LN = Util.c(c.ln);
            if (li == 0) { // orange-brown stain streaks, rusted bands, cobweb, straw
                for (int x = 2; x < 14; x++) {
                    if (H2(x, 11) % 4 == 0) {
                        long y0 = 8 + H2(x, 12) % 3, y1 = y0 + 2 + H2(x, 13) % 3;
                        for (long y = y0; y <= y1 && y < 14; y++) {
                            if (P.g(x, (int) y) != 0 && P.g(x, (int) y) != LN) {
                                P.p(x, y, "#a8582a");
                            }
                        }
                    }
                }
                for (int by : new int[]{6, 14}) {
                    for (int x = 2; x < 14; x++) {
                        if (H2(x, by) % 3 == 0) {
                            P.p(x, by + (H2(x, by + 1) & 1), (H2(x, 9) & 1) != 0 ? "#a8582a" : "#c87a3a");
                        }
                    }
                }
                String W1 = "#d8d8e2", W2 = "#8a8a98";
                P.ln(1, 5, 1, 11, W2);
                P.ln(1, 5, 6, 5, W2);
                P.ln(1, 5, 5, 9, W1);
                P.ln(3, 5, 1, 7, W1);
                P.ln(5, 6, 1, 9, W1);
                P.ln(5, 8, 2, 11, W2);
                String S1 = "#e0bc58", S2 = "#b08a30";
                P.ln(13, 15, 15, 12, S1);
                P.ln(12, 16, 15, 15, S2);
                P.ln(2, 16, 0, 13, S1);
                P.ln(3, 17, 0, 16, S2);
                for (int x : new int[]{4, 5, 7, 10, 11}) {
                    P.p(x, 17, (x & 1) != 0 ? S1 : S2);
                }
                P.p(6, 16, S1);
                P.p(9, 16, S2);
            }
            if (li == 1) { // moss over the lid and top band, dripping; ivy climbing the front
                String[] M = {"#3e6a2a", "#5a8a34", "#2a4a1e", "#78a844"};
                for (int y = 1; y < 12; y++) {
                    for (int x = 0; x < 16; x++) {
                        if (P.g(x, y) == 0 || (y >= 2 && y <= 3 && x >= 5 && x <= 10)) {
                            continue;
                        }
                        if (R.n() < (y < 5 ? .42 : y < 8 ? .14 : .03)) {
                            P.p(x, y, M[(int) (H2(x, y) % 3)]);
                        }
                    }
                }
                for (int x : new int[]{4, 11}) {
                    int n = 3 + ((x * 7) % 4);
                    for (int y = 8; y < 8 + n; y++) {
                        P.p(x, y, M[y & 1]);
                    }
                }
                for (int x = 1; x < 15; x++) {
                    if (R.n() < .6) {
                        P.p(x, 17, M[x % 3]);
                    }
                    if (x > 1 && x < 14 && R.n() < .35) {
                        P.p(x, 16, M[(x + 1) % 3]);
                    }
                }
                for (int i = 0; i < 13; i++) {
                    long x = 2 + Math.round(i * .75 + Math.sin(i * .8) * 1.2);
                    int y = 17 - i;
                    P.p(x, y, "#2e5a24");
                    if (i % 2 == 0) {
                        int s = ((i >> 1) % 2) != 0 ? 1 : -1;
                        P.p(x + s, y, "#6ab048");
                        P.p(x + s, y - 1, "#4a8a3a");
                        P.p(x + 2 * s, y, "#4a8a3a");
                    }
                }
            }
            if (li == 2) { // seaweed, barnacles, sea snails, rust on the iron lid, wet glints
                String G1 = "#3a9a5a", G2 = "#2a6a44";
                for (int[] q : new int[][]{{2, 6}, {6, 4}, {12, 5}}) {
                    int x = q[0];
                    for (int i = 0; i < q[1]; i++) {
                        P.p(x + (((i >> 1) & 1) != 0 ? (x > 8 ? -1 : 1) : 0), 8 + i, (i & 1) != 0 ? G1 : G2);
                    }
                }
                for (int[] q : new int[][]{{3, 15}, {10, 16}, {12, 12}, {6, 16}}) {
                    P.p(q[0], q[1], "#e8e0d0");
                    P.p(q[0] - 1, q[1] + 1, "#b8ac98");
                    P.p(q[0] + 1, q[1] + 1, "#b8ac98");
                    P.p(q[0], q[1] + 1, "#4a4038");
                }
                for (int[] q : new int[][]{{5, 10}, {11, 8}}) {
                    int x = q[0], y = q[1];
                    P.p(x, y, "#d8945a");
                    P.p(x + 1, y, "#a8663a");
                    P.p(x, y + 1, "#a8663a");
                    P.p(x + 1, y + 1, "#6a3a2a");
                    P.p(x - 1, y + 1, "#e8d0a8");
                }
                for (int[] q : new int[][]{{4, 2}, {9, 3}, {11, 2}, {6, 1}, {3, 3}}) {
                    P.p(q[0], q[1], "#c87a3a");
                }
                for (int[] q : new int[][]{{7, 2}, {10, 1}, {5, 4}, {12, 3}}) {
                    P.p(q[0], q[1], "#5a3420");
                }
                for (int[] q : new int[][]{{2, 9}, {3, 12}}) {
                    P.p(q[0], q[1], "#9ae0ea");
                }
            }
            if (li == 3) { // etched runes (dim; a glow sprite pulses on top), crimson wax seal, purple dust
                for (int[] q : XB_RUNE) {
                    P.p(q[0], q[1], "#6a2e8a");
                }
                P.e(11.5, 3.6, 1.6, 1.3, "#a01a3a");
                P.p(11, 3, "#d04a6a");
                for (int[] q : new int[][]{{10, 5}, {10, 6}, {12, 5}, {12, 6}, {12, 7}}) {
                    P.p(q[0], q[1], q[1] == 7 ? "#a01a3a" : "#8a1430");
                }
                for (int x = 1; x < 15; x++) {
                    if (H2(x, 77) % 3 == 0) {
                        P.p(x, 16 + (x & 1), "#9a6ad0");
                    }
                }
            }
            if (li == 4) { // charred, scorched red, dark crack beds (the glowing lava sits in an overlay), molten drips from the hot rim
                for (int y = 8; y < 18; y++) {
                    for (int x = 0; x < 16; x++) {
                        int cc = P.g(x, y);
                        if (cc == 0 || y == 14 || y == 15) {
                            continue;
                        }
                        if (R.n() < (y > 13 ? .3 : .1)) {
                            P.p(x, y, R.n() < .5 ? "#4a160e" : "#6a2412");
                        }
                    }
                }
                for (int[] q : xbVein()) {
                    P.p(q[0], q[1], "#3a0a04");
                }
                Object[][] dr = {{4, 8, "#ff8a3a"}, {4, 9, "#e0601e"}, {10, 8, "#ff8a3a"}, {11, 16, "#ff8a3a"}, {3, 16, "#e0601e"}};
                for (Object[] q : dr) {
                    P.p((Integer) q[0], (Integer) q[1], (String) q[2]);
                }
                for (int x = 4; x < 12; x++) {
                    P.p(x, 1, "#ffb060");
                }
            }
            return P.img(c.out);
        });
    }

    static BufferedImage sprXBRune() {
        return spr("xbrune", () -> {
            Spr P = new Spr(XB_W, XB_H);
            for (int[] q : XB_RUNE) {
                P.p(q[0], q[1], (q[0] + q[1]) % 3 != 0 ? "#e8a0ff" : "#ffffff");
            }
            return P.img(null);
        });
    }

    static BufferedImage sprXBVein(int f) {
        return spr("xbvein" + f, () -> {
            Spr P = new Spr(XB_W, XB_H);
            List<int[]> v = xbVein();
            for (int i = 0; i < v.size(); i++) {
                P.p(v.get(i)[0], v.get(i)[1], (i + f) % 3 == 0 ? "#ffd060" : "#ff6a1e");
            }
            return P.img(null);
        });
    }

    // --- small animated pieces on the lids
    private static final Map<Character, String> XBATP = pal("k", "#2e2434", "w", "#5a4668", "b", "#8a76a0", "R", "#ff3030");

    static BufferedImage sprXBat(int f) {
        return spr("xbat" + f, () -> rows(f == 1
                ? new String[]{"......k...k......", "......kk.kk......", "w.....kRkRk.....w", "ww...wkkkkkw...ww", ".wwwwbwkkkwbwwww.", "..wwbwwwkwwwbww..", "...ww.w...w.ww..."}
                : new String[]{"....k...k....", "....kk.kk....", f == 2 ? "....kkkkk...." : "....kRkRk....", "...wkkkkkw...", "..wwbkkkbww..", ".wwbwwkwwbww.", ".w.w.w.w.w.w."},
                XBATP, "#08060a"));
    }

    static BufferedImage sprXBatFly(int f) {
        return spr("xbatf" + f, () -> rows(f != 0 ? new String[]{"..kRk..", "kkkkkkk", "k.....k"} : new String[]{"kk...kk", ".kkRkk.", "...k..."},
                pal("k", "#1e1622", "R", "#ff3030"), "#5a4660"));
    }

    private static final Map<Character, String> TRAPP = pal("G", "#5aa03a", "h", "#8ad050", "r", "#d8485a", "d", "#3a6a2a", "w", "#f0f0d0", "t", "#2e5a24", "m", "#4a0a18",
            "g", "#3e7a2a", "l", "#6ab048", "M", "#5a8a34", "q", "#8a8a7c", "s", "#8a8a7c", "S", "#6a6a5e", "D", "#46463c");

    static BufferedImage sprXTrap(int o) {
        return spr("xtrap" + o, () -> {
            List<String> r = new ArrayList<>(java.util.Arrays.asList("..GGGG..", ".GhGGGG.", ".GrrrrG."));
            if (o == 0) {
                r.add(".wtwtwt.");
            } else if (o == 1) {
                r.add(".wmwmwm.");
                r.add(".mwmwmw.");
            } else {
                r.add(".wmwmwm.");
                r.add("..mmmm..");
                r.add(".mwmwmw.");
            }
            r.addAll(java.util.Arrays.asList(".GrrrrG.", "..GdGd..", "...gl...", ".lgg....", "MqMqMqM.", ".sSSSD..", "..SDD..."));
            return rows(r.toArray(new String[0]), TRAPP, "#0a1406");
        });
    }

    private static final Map<Character, String> CLAMP = pal("a", "#5a3a9a", "b", "#7a5ac8", "c", "#5a7ad8", "d", "#3a9ac8", "e", "#2e2e7a", "h", "#d0c0ff", "t", "#8ae8f0",
            "l", "#1e1a4a", "m", "#e0a0c8", "p", "#f8f0ff", "w", "#ffffff");

    static BufferedImage sprXClam(int o) {
        return spr("xclam" + o, () -> rows(o != 0
                ? new String[]{"..bbcc..", ".bhbctc.", "abhbctcd", "llllllll", "lmpwmmml", ".eeeeee."}
                : new String[]{"..bbcc..", ".bhbctc.", "abhbctcd", "aebecede", "llllllll", ".eeeeee."}, CLAMP, "#0a0820"));
    }

    private static final Map<Character, String> VIALP = pal("g", "#9ad8e8", "h", "#ffffff", "L", "#3ad84a", "l", "#c0ffb0", "C", "#c89a5a", "c", "#8a5a2e");

    static BufferedImage sprXVial(int f) {
        return spr("xvial" + f, () -> rows(new String[]{".CCC.", ".CcC.", "..g..", f == 2 ? ".glg." : ".gLg.", "gLLLg", f == 0 ? "hLlLg" : "hLLLg", f == 1 ? "gLlLg" : "gLLLg",
            f == 0 ? "gLLLg" : "glLLg", ".ggg."}, VIALP, "#0a1a10"));
    }

    static BufferedImage sprXSpirit(int f) {
        return spr("xsp" + f, () -> {
            Spr P = new Spr(11, 13);
            int cx = 5;
            double[] hwA = {0, .6, 1, 1.4, 2, 2.6, 3.2, 3.6, 3.8, 3.6, 3, 2.2, 1.2};
            for (int y = 0; y < 13; y++) {
                double hw = hwA[y];
                long ox = y < 8 ? Math.round(Math.sin(f * 1.5708 + y * .7) * 1.4 * (1 - y / 8.0)) : 0;
                for (int x = 0; x < 11; x++) {
                    double d = Math.abs(x - cx - ox);
                    if (d > hw) {
                        continue;
                    }
                    double q = hw > 0 ? d / hw : 0;
                    P.p(x, y, y < 3 ? "#ffd27a" : q < .4 && y > 4 ? "#fff0b0" : q < .75 ? "#ffb83a" : "#ff5a1e");
                }
            }
            P.p(cx - 1, 7, "#3a0a04");
            P.p(cx + 1, 7, "#3a0a04");
            P.p(cx, 9, "#c8300e");
            int ay = f % 2 != 0 ? 7 : 9;
            P.p(cx - 4, ay, "#ff8a2a");
            P.p(cx - 5, ay - 1, "#ffd27a");
            P.p(cx + 4, 16 - ay, "#ff8a2a");
            P.p(cx + 5, 15 - ay, "#ffd27a");
            return P.img("#5a0a04");
        });
    }

    // --- the lid tells what is inside (see BarrelFx.variant)
    static BufferedImage sprXPump(int f) {
        return spr("xpump" + f, () -> rows(new String[]{"....g....", "...gg....", ".oOOOOOo.", "oOYOOOYOo", "oOOOYOOOo", "oYOYOYOYo", "oOYOYOYOo", ".oOOOOOo."},
                pal("o", "#b8520e", "O", "#e8781e", "Y", f == 1 ? "#fffbd0" : "#ffc030", "g", "#4a7a2a"), "#2a1206"));
    }

    static BufferedImage sprXCoil() {
        return spr("xcoil", () -> rows(new String[]{"..t......t..", ".tGgGG.GGgGt", "..GddGGGddG.", "tgG.dGGd.Ggt", "..GGgGGgGG..", ".t.dGGGGd.t.", "....r..r...."},
                pal("G", "#3e7a2a", "g", "#6ab048", "d", "#2e5a24", "t", "#e8f0c0", "r", "#d8303c"), "#0a1406"));
    }

    static BufferedImage sprXPod(int f) {
        return spr("xpod" + f, () -> rows(f == 1 ? new String[]{"...yy...", "..gLLg..", ".gLwLLg.", "gGLLLLGg", "gGLLLLGg", ".gGLLGg.", "..gGGg..", "...dd..."}
                : new String[]{"........", "...yy...", "..gLLg..", ".gLwLGg.", ".gGLLGg.", ".gGLLGg.", "..gGGg..", "...dd..."},
                pal("g", "#2e7a22", "G", "#4aa832", "L", "#9aee4a", "w", "#f0ffc0", "y", "#e8ff6a", "d", "#1e4a1a"), "#0a1406"));
    }

    static BufferedImage sprXTent() {
        return spr("xtent", () -> rows(new String[]{"...pp...", "..pPPp..", "..sPPp..", ".pPPp...", ".sPp....", ".pPPp...", "..sPPp..", "..pPPPp.", "..sPPPp."},
                pal("p", "#7a2f8e", "P", "#a04cb4", "s", "#f4c4e4"), "#1a0822"));
    }

    static BufferedImage sprXFork(int f) {
        return spr("xfork" + f, () -> rows(new String[]{f == 1 ? "w..w..w" : "t..t..t", "t..t..t", "t..t..t", "ttttttt", ".gGGGg.", "...G...", "...g...", "...G...", "...g..."},
                pal("t", "#8ae0e8", "w", "#ffffff", "g", "#b8902c", "G", "#f0c850"), "#06141c"));
    }

    static BufferedImage sprXCrys() {
        return spr("xcrys", () -> rows(new String[]{"...h...", "..hPp..", "..hPp.h", "h.hPpdP", "PhPPpdp", "pPPPpd.", ".pPpd.."},
                pal("h", "#f0d0ff", "P", "#b060ff", "p", "#8a3fc7", "d", "#4a1a78"), "#12081e"));
    }

    private static final int SHADOW = Util.a("#000000", .32);

    void drawXBarrel(MapRenderer M, Prop p, double x, double y, double t) {
        double w = p.wob;
        for (int[] q : new int[][]{{10, 12}, {12, 15}, {14, 12}}) {
            M.bSp(x - q[1], x + q[1], y + q[0], SHADOW);
        }
        M.dS(sprXB(), x, y + 12, .5, 1, 1, false);
        if (li == 3) {
            M.dS(sprXBRune(), x, y + 12, .5, 1, .25 + .75 * (.5 + .5 * Math.sin(t * 2.4 + w)), false);
        }
        if (li == 4) {
            M.dS(sprXBVein((int) Math.floor(t * 3 + w) % 3), x, y + 12, .5, 1, .55 + .45 * (.5 + .5 * Math.sin(t * 3.1 + w)), false);
        }
        int kind = BarrelFx.variant(li, p);
        if (li == 0) { // bat on the lid: mostly still, a wing twitch now and then, blinks; faint embers rising from the seams
            double tt = (t + w * 2.3) % 4.2;
            int f = (tt < .3 || (tt > .5 && tt < .7)) ? 1 : ((t * .7 + w) % 3 < .12 ? 2 : 0);
            if (kind == BarrelFx.PUMPKIN) { // a little jack-o'-lantern instead: its face flickers
                M.dS(sprXPump(Math.sin(t * 7 + w) + Math.sin(t * 17 + w * 2) > 1.1 ? 1 : 0), x, y - 17, .5, 1, 1, false);
            } else {
                M.dS(sprXBat(f), x, y - 19, .5, 1, 1, false);
            }
            for (int i = 0; i < 2; i++) {
                double per = 1.7, u = ((t + w * 1.3 + i * .85) / per) % 1;
                long cyc = (long) Math.floor((t + w * 1.3 + i * .85) / per);
                if ((cyc + i) % 2 != 0) {
                    continue;
                }
                double sx = x + ((H2(i, (int) (w * 100)) % 18) - 9), sy = y + (i != 0 ? 2 : -14);
                M.bA(u < .7 ? 1 : .5);
                M.bR(sx + Math.sin(u * 6 + i) * 2, sy - u * 20, 1, 1, u < .3 ? "#ffd060" : u < .7 ? "#ff8a2a" : "#a8401a");
            }
            M.bA(1);
            return;
        }
        if (li == 1) { // Venus flytrap in a mossy pot: jaw slightly open, snaps now and then; spores and fireflies
            double tt = (t + w * 3) % 3.6;
            int o = tt < .25 ? 2 : tt < .45 ? 0 : 1;
            if (kind == BarrelFx.VINES) { // a coil of thorny creeper, twitching now and then
                M.dS(sprXCoil(), x + (tt < .2 ? PXS : 0), y - 17, .5, 1, 1, false);
            } else if (kind == BarrelFx.BLAST) { // the plain one: a swollen green spore pod, throbbing, about to burst
                M.dS(sprXPod(Math.sin(t * 5 + w) > .35 ? 1 : 0), x, y - 17 - (Math.sin(t * 5 + w) > .35 ? PXS : 0), .5, 1, 1, false);
            } else {
                M.dS(sprXTrap(o), x - 1, y - 18, .5, 1, 1, false);
            }
            for (int i = 0; i < 2; i++) {
                double u = ((t * .45 + w + i * .5)) % 1;
                M.bA(u < .75 ? 1 : .45);
                M.bR(x - 2 + Math.sin(u * 9 + i * 2) * 3, y - 34 - u * 16, 1, 1, i != 0 ? "#f0ff8a" : "#c8ff6a");
            }
            for (int i = 0; i < 2; i++) {
                double a = t * (.8 + i * .3) + w * 5 + i * 3, fx = x + Math.cos(a) * (15 + i * 3), fy = y - 14 + Math.sin(a * 1.3) * 9 - i * 6;
                if (Math.sin(t * 3 + i * 2 + w) > -.2) {
                    M.bA(1);
                    M.bR(fx, fy, 1, 1, "#f0ff8a");
                    M.bA(.4);
                    M.bR(fx - PXS, fy, 1, 1, "#8ac83a");
                    M.bR(fx + PXS, fy, 1, 1, "#8ac83a");
                }
            }
            M.bA(1);
            return;
        }
        if (li == 2) { // iridescent clam on the rusty lid: opens a crack now and then; droplets glisten; bubbles rise
            double tt = (t + w * 2) % 5.2;
            int o = tt < .7 ? 1 : 0;
            if (kind == BarrelFx.KRAKEN) { // the tip of an arm feels its way out from under the lid
                M.dS(sprXTent(), x + 1, y - 16 + (tt < .7 ? PXS : 0), .5, 1, 1, Math.sin(t * 2.2 + w) > 0);
            } else if (kind == BarrelFx.TRIDENT) { // a small trident stuck in the lid, glinting
                M.dS(sprXFork(tt < .25 ? 1 : 0), x, y - 15, .5, 1, 1, false);
            } else {
                M.dS(sprXClam(o), x, y - 17, .5, 1, 1, false);
            }
            int gi = (int) Math.floor(t * 1.6 + w) % 5;
            if (gi < 3 && kind == BarrelFx.BLAST) {
                int[][] gs = {{-5, -26}, {3, -25}, {-1, -28}};
                M.bR(x + gs[gi][0], y + gs[gi][1], 1, 1, "#ffffff");
            }
            int[] bxs = {-9, 6, 1};
            for (int i = 0; i < 3; i++) {
                double u = ((t * .5 + w * .7 + i * .37)) % 1, bx = x + bxs[i] + Math.sin(u * 8 + i) * 2, by = y - 12 - u * 30;
                M.bA(u < .8 ? 1 : .5);
                if (i == 2) {
                    M.bR(bx, by, 1, 1, "#e8faff");
                } else {
                    M.bR(bx - PXS, by, 1, 1, "#a0e8ff");
                    M.bR(bx + PXS, by, 1, 1, "#a0e8ff");
                    M.bR(bx, by - PXS, 1, 1, "#e8faff");
                    M.bR(bx, by + PXS, 1, 1, "#a0e8ff");
                }
            }
            M.bA(1);
            return;
        }
        if (li == 3) { // bubbling vial on the wax-sealed lid; purple and green vapor wisps
            if (kind == BarrelFx.POTIONS) { // three bottles side by side
                for (int i = 0; i < 3; i++) {
                    M.dS(sprXVial((int) Math.floor(t * 5 + w + i * 1.3) % 3), x - 10 + i * 9, y - 17 - (i == 1 ? PXS : 0), .5, 1, 1, false);
                }
            } else { // a shard of amethyst
                M.dS(sprXCrys(), x - 1, y - 17, .5, 1, 1, false);
                if ((int) Math.floor(t * 3 + w) % 4 == 0) {
                    M.bR(x - 4, y - 30, 1, 1, "#ffffff");
                }
            }
            for (int i = 0; i < 4; i++) {
                double u = ((t * .4 + w + i * .25)) % 1;
                double vx = (i < 2 ? x - 4 : x + ((i & 1) != 0 ? -9 : 8)) + Math.sin(u * 7 + i) * 3, vy = (i < 2 ? y - 36 : y - 12) - u * 18;
                M.bA(u < .5 ? .9 : u < .8 ? .55 : .25);
                M.bR(vx, vy, 1, 1, i % 2 != 0 ? "#7ad04a" : "#b060ff");
                if (u < .5) {
                    M.bR(vx + PXS, vy + PXS, 1, 1, i % 2 != 0 ? "#4a8a2a" : "#6a3a9a");
                }
            }
            if ((int) Math.floor(t * 2 + w * 3) % 4 == 0) {
                M.bA(1);
                M.bR(x + ((H2((int) (t * 2), (int) (w * 99)) % 20) - 10), y + 8, 1, 1, "#d0a8ff");
            }
            M.bA(1);
            return;
        }
        if (li == 4) { // tiny ember spirit dancing on the glowing lid; ash and heat shimmer rising
            int f = (int) Math.floor(t * 6 + w) % 4;
            double bob = (f % 2) * PXS;
            M.dS(sprXSpirit(f), x + (f == 1 ? PXS : f == 3 ? -PXS : 0), y - 17 - bob, .5, 1, 1, false);
            for (int i = 0; i < 3; i++) {
                double u = ((t * .35 + w + i * .33)) % 1;
                M.bA(u < .6 ? .9 : .4);
                M.bR(x + (i - 1) * 7 + Math.sin(u * 6 + i) * 4, y - 40 - u * 22, 1, 1, i == 1 ? "#8a8080" : "#5a5050");
            }
            M.bA(.22);
            for (int i = 0; i < 2; i++) {
                for (int k = 0; k < 4; k++) {
                    double yy = y - 44 - k * 5;
                    M.bR(x + (i != 0 ? 7 : -7) + Math.round(Math.sin(t * 5 + k + i * 2)) * PXS, yy, 1, 2, "#ffb07a");
                }
            }
            M.bA(1);
        }
    }

    /** light from barrels (eyes, spores, runes, vial, lava) */
    void xbGlow(Prop p, MapRenderer.GlowFn glow, double t) {
        double w = p.wob;
        int kind = BarrelFx.variant(li, p);
        if (li == 0) {
            if (kind == BarrelFx.PUMPKIN) {
                glow.at(p.x, p.y - 26, 15, 0xFF9A30, .3 + .1 * Math.sin(t * 7 + w));
            } else {
                glow.at(p.x, p.y - 30, 9, 0xFF3030, .35);
            }
        }
        if (li == 1) {
            glow.at(p.x - 1, p.y - 32, 18, 0xC8FF6A, .14 + .06 * Math.sin(t * 2 + w));
        }
        if (li == 2) {
            glow.at(p.x, p.y - 22, 16, 0xA0E8FF, .1);
        }
        if (li == 3) {
            glow.at(p.x, p.y - 6, 26, 0xB060FF, .08 + .14 * (.5 + .5 * Math.sin(t * 2.4 + w)));
            if (kind == BarrelFx.POTIONS) {
                glow.at(p.x - 1, p.y - 26, 18, 0x5AFF6A, .28);
            } else {
                glow.at(p.x - 1, p.y - 26, 13, 0xD08AFF, .3);
            }
        }
        if (li == 4) {
            glow.at(p.x, p.y - 4, 30, 0xFF7A2E, .18 + .12 * Math.sin(t * 4 + w));
            glow.at(p.x, p.y - 28, 18, 0xFFB83A, .3);
        }
    }

    // ------------------------------------------------------------ explosions

    static final String[][] XBP = { // core, hot, mid, out, dk, smk0, smk1, smk2, ring, glow
        {"#fffbe0", "#ffe070", "#ff9a30", "#c8501a", "#5a2a12", "#4a3e38", "#2a2422", "#1a1614", "#ffd27a", "#ff9a30"},
        {"#f8ffd0", "#d8ff5a", "#9ae03a", "#4aa02a", "#1e5a1e", "#3aa06a", "#1e6a44", "#145034", "#c8ff6a", "#9aff3a"},
        {"#f0ffff", "#a0f0ff", "#3ac8e0", "#1a7ac8", "#0e3a6a", "#e0f8ff", "#a8e4f8", "#6ab8e0", "#e8faff", "#3ac8ff"},
        {"#f4ecff", "#d8a8ff", "#b060ff", "#9a2ab8", "#3a1458", "#8a4aaa", "#5a2a7a", "#3a1a50", "#f0b0ff", "#b060ff"},
        {"#fff8d0", "#ffd27a", "#ff5a1e", "#c8180e", "#5a0a08", "#5a5252", "#3a3434", "#2a2424", "#ff8a3a", "#ff5a1e"}};
    static final int[][] XRUNES = {{0, 1, 0, 1, 1, 1, 0, 1, 0}, {1, 1, 0, 1, 0, 1, 1, 1, 0}, {1, 0, 1, 0, 1, 0, 1, 0, 1}, {1, 1, 1, 0, 1, 0, 0, 1, 0}, {0, 1, 1, 1, 1, 0, 0, 1, 0}};

    static final class Q {
        String ty, c;
        double x, y = -8, z, vx, vy, vz, t, life = 1, ph = Math.random() * 6.28, g, s, a0, w, dr, rise, r;
        int sd, gl;
        boolean bn;
    }

    static final class Puff {
        double x, y, vx, vy, r0, r1, t0, life;
        String c;
        int sd;
    }

    static final class Boom {
        /** sc: size (1 = a TNT barrel, smaller for a cannonball) */
        double x, y, t, life = 3.4, sc = 1;
        int st, sd;
        final List<Q> ps = new ArrayList<>();
        final List<Puff> pf = new ArrayList<>();
        final List<double[]> lb = new ArrayList<>();
    }

    static final class Scar {
        double x, y, t0;
        int st, v;
    }

    final List<Boom> booms = new ArrayList<>();
    final List<Scar> scars = new ArrayList<>();

    private static double rnd(double a, double b) {
        return a + Math.random() * (b - a);
    }

    private interface QF {
        void set(Q q, int i);
    }

    private void rad(Boom f, int n, double v0, double v1, QF fn) {
        for (int i = 0; i < n; i++) {
            double a = i / (double) n * 6.283 + rnd(-.35, .35), v = rnd(v0, v1);
            Q q = new Q();
            q.vx = Math.cos(a) * v;
            q.vy = Math.sin(a) * v * .75;
            fn.set(q, i);
            f.ps.add(q);
        }
    }

    void boom(double x, double y, double time) {
        int st = li;
        Boom f = new Boom();
        f.x = x;
        f.y = y;
        f.st = st;
        String[] C = XBP[st];
        puffs(f, st == 3 ? 14 : 12, 1);
        if (st == 0) {
            rad(f, 10, 80, 160, (q, i) -> {
                q.ty = "bat";
                q.life = rnd(1.4, 2.2);
            });
            rad(f, 16, 140, 280, (q, i) -> {
                q.ty = "spark";
                q.life = rnd(.3, .55);
                q.c = Math.random() < .5 ? "#fff0b0" : "#ffd060";
            });
            for (int i = 0; i < 14; i++) {
                Q q = new Q();
                q.ty = "ash";
                q.x = rnd(-14, 14);
                q.y = rnd(-18, 4);
                q.vx = rnd(-14, 14);
                q.vy = rnd(-40, -15);
                q.life = rnd(1, 2);
                q.t = -rnd(.1, .4);
                q.c = Math.random() < .6 ? "#ff8a2a" : "#8a6a5a";
                f.ps.add(q);
            }
        }
        if (st == 1) {
            String[] lc = {"#4a8a3a", "#6ab048", "#8ac850", "#2e5a24"};
            rad(f, 16, 60, 170, (q, i) -> {
                q.ty = "leaf";
                q.g = 260;
                q.z = 6;
                q.vz = rnd(80, 160);
                q.life = rnd(1.3, 1.9);
                q.c = lc[i % 4];
            });
            rad(f, 6, 80, 180, (q, i) -> {
                q.ty = "vine";
                q.g = 300;
                q.z = 6;
                q.vz = rnd(60, 120);
                q.life = 1.2;
            });
            rad(f, 5, 70, 160, (q, i) -> {
                q.ty = "bramble";
                q.g = 320;
                q.z = 6;
                q.vz = rnd(70, 130);
                q.life = 1.3;
            });
            for (int i = 0; i < 18; i++) {
                double a = Math.random() * 6.28, v = rnd(20, 60);
                Q q = new Q();
                q.ty = "spore";
                q.vx = Math.cos(a) * v;
                q.vy = Math.sin(a) * v * .7;
                q.t = -rnd(0, .25);
                q.life = rnd(1.6, 2.6);
                q.c = Math.random() < .5 ? "#c8ff6a" : "#f0ff8a";
                f.ps.add(q);
            }
        }
        if (st == 2) {
            String[] dc = {"#3ac8e0", "#a0f0ff", "#1a7ac8"};
            rad(f, 22, 80, 240, (q, i) -> {
                q.ty = "drop";
                q.g = 380;
                q.z = 6;
                q.vz = rnd(90, 200);
                q.life = 1.3;
                q.c = dc[i % 3];
            });
            rad(f, 10, 20, 70, (q, i) -> {
                q.ty = "bub";
                q.life = rnd(.9, 1.6);
                q.s = Math.random() < .4 ? 2 : 1;
            });
            rad(f, 14, 40, 140, (q, i) -> {
                q.ty = "foam";
                q.g = 300;
                q.z = 4;
                q.vz = rnd(40, 100);
                q.life = rnd(.6, .9);
                q.c = Math.random() < .5 ? "#ffffff" : "#e8faff";
            });
            rad(f, 10, 30, 90, (q, i) -> {
                q.ty = "twk";
                q.life = rnd(.8, 1.4);
                q.c = "#7affd8";
            });
            rad(f, 5, 70, 150, (q, i) -> {
                q.ty = "weed";
                q.g = 280;
                q.z = 6;
                q.vz = rnd(60, 120);
                q.life = 1.3;
            });
        }
        if (st == 3) {
            String[] gc = {"#7ad04a", "#a8ff6a", "#4a8a2a"};
            for (int i = 0; i < 10; i++) {
                Q q = new Q();
                q.ty = "gas";
                q.a0 = i / 10.0 * 6.283;
                q.w = rnd(2.4, 3.6);
                q.dr = rnd(28, 44);
                q.rise = rnd(8, 18);
                q.r = rnd(5, 9);
                q.life = rnd(1.4, 2);
                q.c = gc[i % 3];
                q.sd = (int) (Math.random() * 1e4);
                f.ps.add(q);
            }
            rad(f, 10, 40, 110, (q, i) -> {
                q.ty = "rune";
                q.life = rnd(1, 1.6);
                q.gl = i % 5;
            });
            rad(f, 10, 90, 220, (q, i) -> {
                q.ty = "glass";
                q.g = 340;
                q.z = 6;
                q.vz = rnd(80, 170);
                q.life = 1.1;
            });
            rad(f, 10, 30, 90, (q, i) -> {
                q.ty = "twk";
                q.life = rnd(.8, 1.3);
                q.c = "#f0b0ff";
            });
        }
        if (st == 4) {
            rad(f, 10, 80, 200, (q, i) -> {
                q.ty = "rock";
                q.g = 380;
                q.z = 6;
                q.vz = rnd(100, 220);
                q.life = 1.4;
            });
            rad(f, 18, 60, 220, (q, i) -> {
                q.ty = "ember";
                q.g = 260;
                q.z = 6;
                q.vz = rnd(60, 200);
                q.life = rnd(.8, 1.4);
            });
            rad(f, 10, 220, 360, (q, i) -> {
                q.ty = "streak";
                q.life = rnd(.25, .4);
            });
            String[] ac = {"#5a5050", "#8a8080", "#3a3434"};
            for (int i = 0; i < 16; i++) {
                Q q = new Q();
                q.ty = "ash";
                q.x = rnd(-12, 12);
                q.y = rnd(-20, 0);
                q.vx = rnd(-12, 12);
                q.vy = rnd(-60, -30);
                q.life = rnd(1.2, 2.2);
                q.t = -rnd(.1, .5);
                q.c = ac[i % 3];
                f.ps.add(q);
            }
        }
        generic(f, 1);
        f.sd = (int) (Math.random() * 1e6);
        booms.add(f);
        Scar s = new Scar();
        s.x = x;
        s.y = y;
        s.st = st;
        s.v = f.sd % 3;
        s.t0 = time;
        scars.add(s);
        if (scars.size() > 40) {
            scars.remove(0);
        }
    }

    /** the smoke that rolls out and rises after the blast, and the lumps of the fireball */
    private void puffs(Boom f, int nP, double k) {
        String[] C = XBP[f.st];
        int st = f.st;
        for (int i = 0; i < nP; i++) {
            double a = i / (double) nP * 6.283 + rnd(-.4, .4), d = rnd(4, 18) * k;
            Puff q = new Puff();
            q.x = Math.cos(a) * d;
            q.y = Math.sin(a) * d * .7 - 8 * k;
            q.vx = Math.cos(a) * rnd(16, 38) * k;
            q.vy = Math.sin(a) * rnd(8, 20) * k - rnd(14, 34) * (st == 4 ? 2 : st == 3 ? 1.4 : st == 2 ? .6 : 1.1);
            q.r0 = rnd(6, 10) * k;
            q.r1 = rnd(18, 30) * k * (st == 4 ? 1.15 : 1);
            q.t0 = rnd(.06, .26);
            q.life = rnd(1, 1.7) * (st == 3 || st == 4 ? 1.3 : 1);
            q.c = C[5 + 1 + (i % 2)];
            q.sd = (int) (Math.random() * 1e4);
            f.pf.add(q);
        }
        for (int i = 0; i < 9; i++) {
            f.lb.add(new double[]{i / 9.0 * 6.283 + rnd(-.35, .35), rnd(.35, .62), rnd(.45, .72)});
        }
    }

    /**
     * What every blast gets on top of its level's own bits: smaller fireballs flung out of the main one, lumps of debris
     * that fly high, trail and bounce, white-hot sparks with streaks, embers that hang in the air afterwards and a ring of
     * dust that rolls over the floor.
     */
    private void generic(Boom f, double k) {
        String[] C = XBP[f.st];
        int np = (int) Math.round(7 * k + 1);
        for (int i = 0; i < np; i++) {
            double a = i / (double) np * 6.283 + rnd(-.3, .3), v = rnd(210, 340) * k;
            Q q = new Q();
            q.ty = "petal";
            q.vx = Math.cos(a) * v;
            q.vy = Math.sin(a) * v * .7 - 20 * k;
            q.y = -8 * k;
            q.life = rnd(.3, .5);
            q.r = rnd(9, 15) * (.45 + .55 * k);
            q.sd = (int) (Math.random() * 1e4);
            f.ps.add(q);
        }
        String[] dc = {C[4], "#2a1e14", "#3a2c20", C[3]};
        int nc = (int) Math.round(14 * k + 2);
        for (int i = 0; i < nc; i++) {
            double a = Math.random() * 6.283, v = rnd(60, 230) * k;
            Q q = new Q();
            q.ty = "chunk";
            q.vx = Math.cos(a) * v;
            q.vy = Math.sin(a) * v * .75;
            q.g = 560;
            q.z = 8 * k;
            q.vz = rnd(130, 320) * Math.sqrt(k);
            q.life = rnd(1.4, 2.2);
            q.c = dc[i % dc.length];
            q.s = Math.random() < .35 ? 2 : 1;
            f.ps.add(q);
        }
        int ns = (int) Math.round(28 * k + 4);
        for (int i = 0; i < ns; i++) {
            double a = Math.random() * 6.283, v = rnd(180, 480) * k;
            Q q = new Q();
            q.ty = "hspark";
            q.vx = Math.cos(a) * v;
            q.vy = Math.sin(a) * v * .72;
            q.g = 420;
            q.z = rnd(4, 16) * k;
            q.vz = rnd(40, 240) * Math.sqrt(k);
            q.life = rnd(.35, .85);
            f.ps.add(q);
        }
        int ne = (int) Math.round(12 * k + 2);
        for (int i = 0; i < ne; i++) {
            Q q = new Q();
            q.ty = "emb2";
            q.x = rnd(-18, 18) * k;
            q.y = rnd(-28, 0) * k;
            q.vx = rnd(-26, 26);
            q.vy = rnd(-60, -18);
            q.life = rnd(1.8, 3);
            q.t = -rnd(.05, .4);
            f.ps.add(q);
        }
        Q d = new Q();
        d.ty = "dring";
        d.y = 0;
        d.life = .7;
        d.s = k;
        f.ps.add(d);
    }

    /**
     * A small pop in the colours of level st (0..4), sc of a barrel blast in size: a special barrel bursting open,
     * a pumpkin going off, the trident hitting the floor.
     */
    void boomMini(double x, double y, double time, int st, double sc, boolean scar) {
        Boom f = new Boom();
        f.x = x;
        f.y = y;
        f.st = st;
        f.sc = sc;
        f.life = 2.6;
        puffs(f, 6, sc + .1);
        generic(f, sc);
        f.sd = (int) (Math.random() * 1e6);
        booms.add(f);
        if (!scar) {
            return;
        }
        Scar s = new Scar();
        s.x = x;
        s.y = y;
        s.st = st;
        s.v = f.sd % 3;
        s.t0 = time;
        scars.add(s);
        if (scars.size() > 40) {
            scars.remove(0);
        }
    }

    /** a cannonball going off: a smaller fire-and-smoke blast with debris, sparks and a scorch mark */
    void boomSmall(double x, double y, double time) {
        Boom f = new Boom();
        f.x = x;
        f.y = y;
        f.st = 0;
        f.sc = .6;
        f.life = 2.8;
        puffs(f, 8, .7);
        generic(f, .6);
        f.sd = (int) (Math.random() * 1e6);
        booms.add(f);
        Scar s = new Scar();
        s.x = x;
        s.y = y;
        s.st = 0;
        s.v = f.sd % 3;
        s.t0 = time;
        scars.add(s);
        if (scars.size() > 40) {
            scars.remove(0);
        }
    }

    void update(double dt) {
        for (Boom f : booms) {
            f.t += dt;
            List<Q> add = null;
            for (Q q : f.ps) {
                q.t += dt;
                if (q.t < 0 || "gas".equals(q.ty)) {
                    continue;
                }
                q.x += q.vx * dt;
                q.y += q.vy * dt;
                if (q.g != 0) {
                    q.vz -= q.g * dt;
                    q.z += q.vz * dt;
                    if (q.z <= 0) {
                        q.z = 0;
                        if (q.vz < -60 && !q.bn) {
                            if ("chunk".equals(q.ty) && q.vz < -150) { // a puff of dust where a lump lands
                                Q u = new Q();
                                u.ty = "cdust";
                                u.x = q.x;
                                u.y = q.y;
                                u.life = .45;
                                u.sd = (int) (Math.random() * 1e4);
                                if (add == null) {
                                    add = new ArrayList<>();
                                }
                                add.add(u);
                            }
                            q.vz = -q.vz * .35;
                            q.bn = true;
                        } else {
                            q.vz = 0;
                        }
                        q.vx *= .6;
                        q.vy *= .6;
                    }
                }
                String ty = q.ty;
                double dr = (ty.equals("spark") || ty.equals("streak")) ? .9 : ty.equals("petal") ? .88 : ty.equals("hspark") ? .975
                        : (ty.equals("spore") || ty.equals("bub") || ty.equals("ash") || ty.equals("twk") || ty.equals("rune") || ty.equals("emb2")) ? .95 : .985;
                double k = Math.pow(dr, dt * 60);
                q.vx *= k;
                q.vy *= k;
                if (ty.equals("bat")) {
                    q.vy -= 30 * dt;
                }
                if (ty.equals("spore")) {
                    q.vy -= 8 * dt;
                }
                if (ty.equals("bub")) {
                    q.vy -= 50 * dt;
                }
                if (ty.equals("ash")) {
                    q.vy -= 6 * dt;
                }
                if (ty.equals("rune")) {
                    q.vy -= 18 * dt;
                }
                if (ty.equals("emb2")) {
                    q.vy -= 14 * dt;
                    q.vx += Math.sin(q.t * 3 + q.ph) * 30 * dt;
                }
            }
            if (add != null) {
                f.ps.addAll(add);
            }
        }
        booms.removeIf(f -> f.t > f.life);
    }

    private static double ez(double u) {
        return 1 - (1 - u) * (1 - u);
    }

    private static void xRing(MapRenderer M, double cx, double cy, double r, double q, String c, int sd, int gap) {
        int n = Math.max(10, (int) Math.round(6.283 * r / PXS / 1.3));
        for (int i = 0; i < n; i++) {
            if (gap != 0 && Clusters.H2(i, sd) % gap == 0) {
                continue;
            }
            double a = i / (double) n * 6.283;
            M.bR(cx + Math.cos(a) * r, cy + Math.sin(a) * r * q, 1, 1, c);
        }
    }

    void drawBooms(MapRenderer M, double time) {
        for (Boom f : booms) {
            if (M.inViewW(f.x, f.y, 160)) {
                drawXB(M, f, time);
            }
        }
        M.bA(1);
    }

    private void drawXB(MapRenderer M, Boom f, double time) {
        String[] C = XBP[f.st];
        double t = f.t, X = f.x, Y = f.y;
        int st = f.st;
        // ground: magic circle (L4)
        if (st == 3 && t < 1.3) {
            M.bA(t < .9 ? 1 : .5);
            xRing(M, X, Y + 2, 30 + t * 6, .62, "#d070ff", f.sd, 4);
            for (int i = 0; i < 6; i++) {
                double a = i / 6.0 * 6.283 + t * 1.5;
                M.bR(X + Math.cos(a) * 24, Y + 2 + Math.sin(a) * 24 * .62, 1, 1, "#ffffff");
            }
        }
        // smoke / mist / spores puffs behind the blast
        for (Puff q : f.pf) {
            double tt = t - q.t0;
            if (tt < 0 || tt > q.life) {
                continue;
            }
            double u = tt / q.life, e = ez(u), px = X + q.x + q.vx * tt * (1 - u * .5), py = Y + q.y + q.vy * tt * (1 - u * .3), r = q.r0 + (q.r1 - q.r0) * e;
            M.bA(u < .55 ? 1 : u < .75 ? .66 : u < .9 ? .4 : .2);
            M.xDisc(px, py, r, .8, Util.c(q.c), q.sd);
            M.xDisc(px - r * .25, py - r * .3, r * .5, .8, Util.c(C[5]), q.sd + 1);
        }
        // the blast itself: a lumpy ball that cools from the inside out
        double SC = f.sc;
        if (t < .55) {
            double g = Math.min(1, t / .12), Rm = (st == 4 ? 36 : st == 2 ? 30 : 32) * 1.32 * SC, r = t < .12 ? Rm * ez(g) : Rm * (1 - (t - .12) / .43 * .5), cy = Y - 8 * SC - t * 22 * SC, sp = 1 + t * 1.6;
            Object[][] LY = {{C[4], 1.12, .52}, {C[3], 1.0, .5}, {C[2], .74, .42}, {C[1], .5, .3}, {C[0], .3, .17}};
            for (int l2 = 0; l2 < LY.length; l2++) {
                String c = (String) LY[l2][0];
                double sc = (Double) LY[l2][1], end = (Double) LY[l2][2];
                if (t >= end) {
                    continue;
                }
                M.bA(l2 < 2 && t > .36 ? (t > .46 ? .4 : .7) : 1);
                double rr = r * sc * (1 - t / end * .35);
                M.xDisc(X, cy, rr * .8, .82, Util.c(c), f.sd + l2 * 7);
                for (double[] l : f.lb) {
                    M.xDisc(X + Math.cos(l[0]) * l[1] * r * sp, cy + Math.sin(l[0]) * l[1] * r * .75 * sp, rr * l[2], .82, Util.c(c), f.sd + l2 * 7 + (int) (l[0] * 10));
                }
            }
            if (t < .06) {
                M.bA(1);
                M.xDisc(X, Y - 8 * SC, Rm * (.45 + t / .06 * .65), .82, Util.c(C[0]), f.sd + 99);
            }
        }
        // shock rings: a fast bright one and a slower, fainter one behind it
        if (t < .32) {
            M.bA(t < .16 ? 1 : .6);
            xRing(M, X, Y, (16 + 104 * ez(t / .32)) * SC, .75, C[8], f.sd, 3);
        }
        if (t > .05 && t < .5) {
            M.bA(t < .3 ? .55 : .3);
            xRing(M, X, Y, (10 + 80 * ez((t - .05) / .45)) * SC, .75, C[1], f.sd + 11, 2);
        }
        if (st == 2 && t > .08 && t < .42) {
            M.bA(.85);
            xRing(M, X, Y, 10 + 56 * ez((t - .08) / .34), .75, "#ffffff", f.sd + 5, 2);
        }
        // water crown (L3)
        if (st == 2 && t < .75) {
            int n = 14;
            double u = Math.min(1, t / .65), h = Math.sin(u * Math.PI) * 18, rr = 20 + t * 34;
            M.bA(t < .55 ? 1 : .6);
            for (int i = 0; i < n; i++) {
                double a = i / (double) n * 6.283 + f.sd % 7, cx = X + Math.cos(a) * rr, cy = Y + Math.sin(a) * rr * .6;
                if (h > 2) {
                    M.bR(cx, cy - h, 1, Math.max(1, Math.round(h / PXS * .6)), C[2]);
                    M.bR(cx, cy - h - PXS, 1, 1, C[0]);
                }
            }
        }
        // particles
        for (Q q : f.ps) {
            if (q.t < 0 || q.t > q.life) {
                continue;
            }
            double u = q.t / q.life, px = X + q.x, py = Y + q.y - q.z;
            M.bA(u < .7 ? 1 : u < .85 ? .6 : .3);
            switch (q.ty) {
                case "spark":
                    M.bR(px, py, 1, 1, q.c);
                    M.bR(px - q.vx * .02, py - q.vy * .02, 1, 1, C[2]);
                    break;
                case "streak":
                    for (int i = 0; i < 4; i++) {
                        M.bR(px - q.vx * .008 * i, py - q.vy * .008 * i, 1, 1, i != 0 ? (i > 2 ? C[3] : C[2]) : C[1]);
                    }
                    break;
                case "ember":
                    M.bR(px, py, 1, 1, u < .5 ? "#ffd060" : "#ff6a1e");
                    if (q.z > 0) {
                        M.bR(px - q.vx * .015, py + q.vz * .015, 1, 1, "#c8300e");
                    }
                    break;
                case "ash":
                    M.bR(px + Math.sin(q.t * 3 + q.ph) * 3, py, 1, 1, q.c);
                    break;
                case "bat":
                    M.bImg(sprXBatFly((int) Math.floor(q.t * 14 + q.ph) % 2), px, py);
                    break;
                case "leaf": {
                    int fr = q.z > 0 ? (int) Math.floor(q.t * 10 + q.ph) % 3 : 0;
                    if (fr == 0) {
                        M.bR(px, py, 2, 1, q.c);
                        M.bR(px + PXS, py + PXS, 1, 1, "#2e5a24");
                    } else if (fr == 1) {
                        M.bR(px, py, 1, 1, q.c);
                    } else {
                        M.bR(px, py, 1, 2, q.c);
                        M.bR(px + PXS, py, 1, 1, "#2e5a24");
                    }
                    break;
                }
                case "vine": {
                    double a = q.t * 8 + q.ph;
                    for (int i = 0; i < 4; i++) {
                        double b = a + i * .5;
                        M.bR(px + Math.cos(b) * i * PXS, py + Math.sin(b) * i * PXS, 1, 1, i == 3 ? "#4a8a3a" : "#2e5a24");
                    }
                    break;
                }
                case "bramble": {
                    double d = ((int) Math.floor(q.t * 8 + q.ph) % 2) != 0 ? PXS : 0;
                    M.bR(px, py, 1, 1, "#5a4a2a");
                    M.bR(px - PXS, py - d, 1, 1, "#8a7a4a");
                    M.bR(px + PXS, py + d, 1, 1, "#8a7a4a");
                    M.bR(px + d, py - PXS, 1, 1, "#3e6a2a");
                    M.bR(px - d, py + PXS, 1, 1, "#3e6a2a");
                    break;
                }
                case "spore": {
                    double sx = px + Math.sin(q.t * 2 + q.ph) * 4;
                    M.bR(sx, py, 1, 1, q.c);
                    if (Math.sin(q.t * 7 + q.ph) > 0) {
                        M.bA(.4);
                        M.bR(sx - PXS, py, 1, 1, "#6a9a2a");
                        M.bR(sx + PXS, py, 1, 1, "#6a9a2a");
                        M.bR(sx, py - PXS, 1, 1, "#6a9a2a");
                        M.bR(sx, py + PXS, 1, 1, "#6a9a2a");
                    }
                    break;
                }
                case "drop":
                    M.bR(px, py, 1, q.z > 2 ? 2 : 1, q.c);
                    break;
                case "foam":
                    M.bR(px, py, 1, 1, q.c);
                    break;
                case "bub": {
                    double s = q.s * PXS, bx = px + Math.sin(q.t * 6 + q.ph) * 2;
                    if (u > .9) {
                        for (int[] d : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
                            M.bR(bx + d[0] * (s + PXS), py + d[1] * (s + PXS), 1, 1, "#e8faff");
                        }
                    } else {
                        M.bR(bx - s, py, 1, 1, "#a0e8ff");
                        M.bR(bx + s, py, 1, 1, "#a0e8ff");
                        M.bR(bx, py - s, 1, 1, "#e8faff");
                        M.bR(bx, py + s, 1, 1, "#6ab8e0");
                        if (q.s > 1) {
                            M.bR(bx - s + PXS, py - s + PXS, 1, 1, "#ffffff");
                        }
                    }
                    break;
                }
                case "twk":
                    if ((int) Math.floor(q.t * 12 + q.ph) % 2 != 0) {
                        M.bR(px, py, 1, 1, "#ffffff");
                        M.bR(px - PXS, py, 1, 1, q.c);
                        M.bR(px + PXS, py, 1, 1, q.c);
                        M.bR(px, py - PXS, 1, 1, q.c);
                        M.bR(px, py + PXS, 1, 1, q.c);
                    } else {
                        M.bR(px, py, 1, 1, q.c);
                    }
                    break;
                case "weed": {
                    double s = Math.round(Math.sin(q.t * 9 + q.ph)) * PXS;
                    M.bR(px, py, 1, 1, "#3a9a5a");
                    M.bR(px + s, py - PXS, 1, 1, "#2a6a44");
                    M.bR(px, py - PXS * 2, 1, 1, "#3a9a5a");
                    break;
                }
                case "gas": {
                    double tt = q.t, a = q.a0 + q.w * tt, d = 6 + q.dr * Math.min(1, tt / 1.2), gx = X + Math.cos(a) * d, gy = Y - 6 + Math.sin(a) * d * .7 - q.rise * tt, r = q.r * (.6 + .6 * u);
                    M.bA(u < .6 ? 1 : u < .8 ? .6 : .3);
                    M.xDisc(gx, gy, r, .8, Util.c(q.c), q.sd);
                    M.xDisc(gx - r * .3, gy - r * .3, r * .45, .8, Util.c("#c8ff8a"), q.sd + 3);
                    break;
                }
                case "rune": {
                    int[] g = XRUNES[(q.gl + (int) Math.floor(q.t * 5)) % XRUNES.length];
                    boolean tw = (int) Math.floor(q.t * 10 + q.ph) % 3 == 0;
                    for (int k = 0; k < 9; k++) {
                        if (g[k] != 0) {
                            M.bR(px + ((k % 3) - 1) * PXS, py + ((k / 3) - 1) * PXS, 1, 1, tw && k == 4 ? "#ffffff" : "#f0b0ff");
                        }
                    }
                    break;
                }
                case "glass": {
                    int fr = (int) Math.floor(q.t * 14 + q.ph) % 2;
                    M.bR(px, py, fr != 0 ? 2 : 1, fr != 0 ? 1 : 2, "#d8f8ff");
                    if (fr != 0) {
                        M.bR(px + PXS, py, 1, 1, "#8ad0e0");
                    }
                    break;
                }
                case "rock":
                    M.bR(px, py, 2, 2, "#120c10");
                    M.bR(px + PXS, py, 1, 1, q.z > 0 || u < .5 ? "#ff4a1e" : "#5a1a10");
                    break;
                case "petal": { // a smaller fireball flung out of the main one
                    double e = ez(Math.min(1, u * 1.7)), rr = q.r * (.4 + .6 * e) * (1 - u * .4);
                    M.bA(u < .6 ? 1 : u < .8 ? .7 : .4);
                    M.xDisc(px, py, rr, .82, Util.c(u < .3 ? C[2] : u < .65 ? C[3] : C[4]), q.sd);
                    if (u < .55) {
                        M.xDisc(px - rr * .15, py - rr * .2, rr * .55, .82, Util.c(u < .22 ? C[0] : C[1]), q.sd + 3);
                    }
                    break;
                }
                case "chunk": { // debris: flies high with a streak, bounces, then lies still and fades
                    double svx = q.vx, svy = q.vy - q.vz;
                    if (q.z > 1) {
                        M.hRa(X + q.x - 1, Y + q.y, 2, 1, "#000000", .3);
                        M.hLine(px - svx * .03, py - svy * .03, px, py, 1.2, C[u < .2 ? 1 : 3], .55);
                    }
                    M.bR(px, py, q.s, q.s, q.c);
                    if (q.s > 1) {
                        M.bR(px, py, 1, 1, C[2]);
                    }
                    break;
                }
                case "hspark": { // a white-hot spark with a streak that cools as it flies
                    double svx = q.vx, svy = q.vy - q.vz, fd = u < .7 ? 1 : (1 - u) / .3;
                    M.bA(1);
                    M.hLine(px - svx * .035, py - svy * .035, px, py, 1.2, u < .3 ? C[1] : C[2], .8 * fd);
                    M.hRa(px - 1, py - 1, 2, 2, u < .25 ? "#ffffff" : C[0], fd);
                    break;
                }
                case "emb2": { // an ember that hangs in the air and flickers out
                    double fl = .55 + .45 * Math.sin(q.t * 17 + q.ph * 5);
                    M.bA(Math.max(0, Math.min(1, fl * (u < .7 ? 1 : (1 - u) / .3))));
                    M.hRa(px - 1, py - 1, 2, 2, u < .4 ? C[1] : C[2], 1);
                    break;
                }
                case "dring": { // a ring of dust rolling over the floor
                    double r = (20 + 120 * ez(u)) * q.s, al = (1 - u) * .5;
                    M.bA(1);
                    int n = 64;
                    for (int i = 0; i < n; i++) {
                        double an = i / (double) n * 6.283 + f.sd;
                        if (Clusters.H2(i, f.sd) % 4 == 0) {
                            continue;
                        }
                        M.hRa(X + Math.cos(an) * r - 1, Y + Math.sin(an) * r * .72 - 1, 3, 2, i % 3 == 0 ? C[5] : "#9a8a78", al);
                    }
                    break;
                }
                case "cdust": {
                    M.bA(u < .5 ? .7 : .35);
                    M.xDisc(px, py - 2, 2 + 5 * ez(u), .7, Util.c("#6a5e52"), q.sd);
                    break;
                }
                default:
                    break;
            }
        }
        M.bA(1);
    }

    void boomGlows(MapRenderer.GlowFn glow) {
        for (Boom f : booms) {
            int gc = Util.c(XBP[f.st][9]) & 0xFFFFFF;
            if (f.t < 1) {
                glow.at(f.x, f.y - 10, 180 * f.sc, gc, .8 * (1 - f.t));
            }
            for (Q q : f.ps) {
                if (q.t < 0 || q.t > q.life) {
                    continue;
                }
                double u = q.t / q.life;
                if ("petal".equals(q.ty)) {
                    glow.at(f.x + q.x, f.y + q.y, 34 * f.sc + 10, gc, .4 * (1 - u));
                } else if ("emb2".equals(q.ty)) {
                    glow.at(f.x + q.x, f.y + q.y, 10, gc, .22 * (1 - u));
                }
            }
        }
    }

    /** a blast lights up everything around it for a moment */
    void boomHoles(Ambient.HoleFn h) {
        for (Boom f : booms) {
            if (f.t < 1.1) {
                double u = f.t / 1.1, fl = 1 + .08 * Math.sin(f.t * 60);
                h.at(f.x, f.y - 10, (170 + 90 * (1 - u)) * f.sc * fl, f.t < .35 ? 1 : 1 - (f.t - .35) / .75);
            }
        }
    }

    // ------------------------------------------------------------ floor scars left behind

    private static final String[][] SCARC = {{"#140e0a", "#22180f", "#3a2a1a"}, {"#2a2014", "#3a3a1e", "#3e6a2a"}, {"#0e2a34", "#16404c", "#2a5a66"},
        {"#1a0e22", "#2e1a3e", "#4a2a5e"}, {"#0a0606", "#1a0e0a", "#2a1a14"}};
    private static final Map<String, BufferedImage[]> XSC = new HashMap<>();

    private static BufferedImage[] scarSpr(int st, int v) {
        String k = st + "_" + v;
        BufferedImage[] o = XSC.get(k);
        if (o != null) {
            return o;
        }
        String[] S = SCARC[st];
        Clusters.R R = Clusters.mkRng(st * 977 + v * 131 + 5);
        List<int[]> hot = new ArrayList<>();
        Spr P = new Spr(26, 14);
        for (int y = 0; y < 14; y++) {
            for (int x = 0; x < 26; x++) {
                double dx = (x + .5 - 13) / 13, dy = (y + .5 - 7) / 7, d = Math.sqrt(dx * dx + dy * dy) + R.n() * .3;
                if (d > 1.05) {
                    continue;
                }
                if (d > .8 && R.n() < .5) {
                    continue;
                }
                P.p(x, y, d < .45 ? S[0] : d < .75 ? S[1] : S[2]);
            }
        }
        for (int i = 0; i < 7; i++) {
            double a = i / 7.0 * 6.283 + R.n();
            int n = 4 + (int) Math.floor(R.n() * 4);
            for (int j = 2; j < n + 2; j++) {
                P.p(13 + Math.cos(a) * j * 1.6, 7 + Math.sin(a) * j * .8, S[1]);
            }
        }
        if (st == 1) {
            for (int i = 0; i < 10; i++) {
                double x = 2 + R.n() * 22, y = 1 + R.n() * 12;
                P.p(x, y, R.n() < .5 ? "#5a8a34" : "#6ab048");
            }
        }
        if (st == 2) {
            for (int i = 0; i < 12; i++) {
                double x = 2 + R.n() * 22, y = 1 + R.n() * 12;
                P.p(x, y, "#e8faff");
            }
        }
        if (st == 3) {
            for (int i = 0; i < 16; i++) {
                double a = i / 16.0 * 6.283;
                hot.add(new int[]{(int) Math.round(13 + Math.cos(a) * 10), (int) Math.round(7 + Math.sin(a) * 5)});
            }
        }
        if (st == 0) {
            for (int i = 0; i < 8; i++) {
                int x = (int) Math.round(7 + R.n() * 12), y = (int) Math.round(3 + R.n() * 8);
                hot.add(new int[]{x, y});
            }
        }
        if (st == 4) {
            for (int kk = 0; kk < 3; kk++) {
                double x = 13, y = 7, a = R.n() * 6.283;
                for (int j = 0; j < 7; j++) {
                    x += Math.cos(a) + R.n() - .5;
                    y += (Math.sin(a) + R.n() - .5) * .6;
                    P.p(x, y, "#3a0a04");
                    hot.add(new int[]{(int) Math.round(x), (int) Math.round(y)});
                }
            }
        }
        BufferedImage b = Pix.managed(P.img(null)), h = null;
        if (!hot.isEmpty()) {
            Spr Q = new Spr(26, 14);
            for (int i = 0; i < hot.size(); i++) {
                Q.p(hot.get(i)[0], hot.get(i)[1], st == 3 ? "#d070ff" : i % 3 != 0 ? "#ff6a1e" : "#ffd060");
            }
            h = Pix.managed(Q.img(null));
        }
        o = new BufferedImage[]{b, h};
        XSC.put(k, o);
        return o;
    }

    void drawScars(MapRenderer M, double time) {
        scars.removeIf(s -> s.st == 2 && time - s.t0 >= 14);
        for (Scar s : scars) {
            if (!M.inViewW(s.x, s.y, 40)) {
                continue;
            }
            BufferedImage[] o = scarSpr(s.st, s.v);
            double age = time - s.t0;
            M.dS(o[0], s.x, s.y + 4, .5, .5, s.st == 2 ? Math.max(0, Math.min(1, (14 - age) / 6)) : 1, false);
            if (o[1] != null) {
                double dur = s.st == 4 ? 7 : s.st == 3 ? 5 : 4;
                if (age < dur) {
                    M.dS(o[1], s.x, s.y + 4, .5, .5, (1 - age / dur) * (.7 + .3 * Math.sin(time * 9 + s.v)), false);
                }
            }
        }
    }
}
