package map;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/** Wall torches (sconces), braziers, corridor candelabras and jellyfish lamps, with the web version's pixel flames. */
final class Lamps {
    private Lamps() {
    }

    private static final Map<String, BufferedImage> SPR = new HashMap<>();
    private static final String[][] FLP = {
        {"#c8400e", "#ff8a2a", "#ffd060", "#fff4c8"}, {"#2f8a2a", "#6ad04a", "#c4f080", "#f0ffe0"}, {"#1a5ad0", "#3aaeff", "#a0e4ff", "#f0fcff"},
        {"#a8248a", "#f05ab8", "#ffb0e0", "#fff0f8"}, {"#b0180a", "#ff5a1e", "#ffb83a", "#fff0b0"}, {"#7a28c0", "#b45aff", "#e0b0ff", "#fbf0ff"}};

    /** sprRows: one character per pixel, '.' is empty */
    static BufferedImage rows(String[] rows, Map<Character, String> pal, String outline) {
        int w = 0;
        for (String r : rows) w = Math.max(w, r.length());
        WallDeco.SP P = new WallDeco.SP(w, rows.length);
        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) {
                char ch = rows[y].charAt(x);
                if (ch != '.' && pal.containsKey(ch)) P.p(x, y, pal.get(ch));
            }
        }
        return P.img(outline);
    }

    private static Map<Character, String> pal(Object... kv) {
        Map<Character, String> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((Character) kv[i], (String) kv[i + 1]);
        return m;
    }

    private static BufferedImage sconce() {
        return SPR.computeIfAbsent("sconce", k -> rows(new String[]{"kgggk", ".kgk.", "..k..", "..k..", ".kkk.", ".khk."}, pal('k', "#2a2420", 'g', "#5a504a", 'h', "#7a6e66"), "#0e0a08"));
    }

    private static BufferedImage brazier() {
        return SPR.computeIfAbsent("braz", k -> rows(new String[]{"kggggggggk", ".kgggggkk.", "..kgggk...", "...kgk....", "..k.k.k...", ".k..k..k.."}, pal('k', "#2a2626", 'g', "#5a5050"), "#0c0a0a"));
    }

    private static BufferedImage candelabra() {
        return SPR.computeIfAbsent("cdlb", k -> rows(new String[]{"k.......k", "kk.....kk", ".kk...kk.", "..kkkkk..", "....k....", "....k....", "....k....", "...kkk...", "..kkkkk.."}, pal('k', "#2a2420"), "#0e0a08"));
    }

    private static BufferedImage candle(int hh, String col) {
        return SPR.computeIfAbsent("cdl" + hh + col, k -> {
            WallDeco.SP P = new WallDeco.SP(3, hh);
            int lo = Util.mix(Util.c(col), Util.c("#ffffff"), .25), dk = Util.mix(Util.c(col), Util.c("#000000"), .3);
            for (int y = 0; y < hh; y++) {
                for (int x = 0; x < 3; x++) {
                    if (y == 0 && x != 1) continue;
                    P.s.p(x, y, x == 0 ? lo : x == 2 ? dk : Util.c(col));
                }
            }
            return P.img("#1a1008");
        });
    }

    private static BufferedImage genFlame(int w, int h, int f, int pi) {
        return SPR.computeIfAbsent("fl" + w + "x" + h + "p" + pi + "f" + f, k -> {
            String[] P = FLP[pi];
            WallDeco.SP s = new WallDeco.SP(w, h);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    double yy = (h - 1 - y) / (double) (h - 1);
                    double half = (w / 2.0) * Math.pow(1 - yy, .75) * (.8 + .2 * Math.sin(f * 2.1 + yy * 4)) + .35;
                    double cx = (w - 1) / 2.0 + Math.sin(yy * 3.2 + f * 2.4) * yy * w * .18;
                    double d = Math.abs(x - cx) / half;
                    if (d > 1) continue;
                    double c = d * .8 + yy * .75;
                    s.p(x, y, c < .42 ? P[3] : c < .75 ? P[2] : c < 1.08 ? P[1] : P[0]);
                }
            }
            return s.img(null);
        });
    }

    /** a pixel flame with its foot at map point (x, y) */
    static void flame(MapRenderer M, double x, double y, int w, int h, int pi, double seed, double speed, double time) {
        int f = (int) (Math.floor(time * speed + seed * 3.7) % 4);
        if (f < 0) f += 4;
        M.dSn(genFlame(w, h, f, pi), x, y);
    }

    static void sconce(MapRenderer M, Level.Light l, int li, double time) {
        M.dSn(sconce(), l.x, l.y + 8);
        flame(M, l.x, l.y - 4, 7, 11, li, l.f, 9, time);
    }

    private static void shadow(MapRenderer M, double x, double y, double rx, double ry) {
        shadow(M, x, y, rx, ry, .35);
    }

    static void shadow(MapRenderer M, double x, double y, double rx, double ry, double a) {
        Cv c = M.lowBegin(x - rx - 2, y - ry - 2, (int) Math.ceil(rx) + 4, (int) Math.ceil(ry) + 4);
        c.fillStyle("rgba(0,0,0," + a + ")");
        c.beginPath();
        c.ellipse(x, y, rx, ry, 0, 0, 7);
        c.fill();
        M.lowEnd(c);
    }

    static void brazier(MapRenderer M, Level.Light l, int li, double time) {
        shadow(M, l.x, l.y + 7, 10, 3);
        M.dSn(brazier(), l.x, l.y + 8);
        flame(M, l.x, l.y - 2, 9, 13, li, l.f, 9, time);
    }

    /** the candle props: a group of three (web drawCandles3), a single white candle, a red candle */
    static void candleProp(MapRenderer M, Prop p, double x, int li, double time) {
        shadow(M, p.x, p.y + p.r * .7, p.r * 1.05, p.r * .38, .3);
        double y = p.y;
        if (p.kind.equals("candle")) { candle(M, x, y + 5, 6, "#e8dcc0", p.wob, li, time); return; }
        if (p.kind.equals("redcandle")) { candle(M, x, y + 5, 7, "#8a1020", p.wob, 4, time); return; }
        boolean pur = li == 3;
        String[] c = pur ? new String[]{"#9a5ac8", "#e8dcc0", "#7a3aa8"} : li == 4 ? new String[]{"#8a1020", "#e8dcc0", "#8a1020"} : new String[]{"#e8dcc0", "#d8c8a0", "#e8dcc0"};
        int[] f = pur ? new int[]{5, 0, 5} : li == 4 ? new int[]{4, 4, 4} : new int[]{0, 0, 0};
        candle(M, x - 6, y + 4, 7, c[0], p.wob, f[0], time);
        candle(M, x + 5, y + 6, 5, c[1], p.wob + 1, f[1], time);
        candle(M, x, y + 9, 4, c[2], p.wob + 2, f[2], time);
    }

    static void candle(MapRenderer M, double x, double y, int hh, String col, double seed, int pi, double time) {
        M.dSn(candle(hh, col), x, y);
        M.bR(x, y - hh * 2 - 4, 1, 1, "#2a1a10");
        flame(M, x, y - hh * 2 - 2, 3, 5, pi, seed, 11, time);
    }

    static void candelabra(MapRenderer M, Level.Light l, double time) {
        shadow(M, l.x, l.y + 4, 8, 3);
        M.dSn(candelabra(), l.x, l.y + 4);
        candle(M, l.x - 8, l.y - 14, 5, "#d9cfb4", l.f, 0, time);
        candle(M, l.x + 8, l.y - 14, 5, "#d9cfb4", l.f + 1, 0, time);
        candle(M, l.x, l.y - 8, 7, "#d9cfb4", l.f + 2, 0, time);
    }

    private static BufferedImage lantern() {
        return SPR.computeIfAbsent("wlan", k -> rows(new String[]{"..k..", ".kkk.", "khgdk", "kh.dk", "kh.dk", "khgdk", ".kkk.", "..k.."},
                pal('k', "#2a2230", 'h', "#b884e8", 'g', "#7a3ab0", 'd', "#4a1a78"), "#0e0814"));
    }

    /** level 4 corridor: a witch-fire lantern hanging from a crooked iron post, swaying a little, with motes drifting up */
    static void wisp(MapRenderer M, Level.Light l, double time) {
        shadow(M, l.x, l.y + 4, 7, 2.5, .32);
        int dir = l.n == 0 ? 1 : -1;
        double fx = Math.round(l.x / 2) * 2, top = l.y - 34;
        M.bR(fx - 4, l.y + 2, 5, 1, "#140e18"); // foot
        M.bR(fx - 2, l.y, 3, 1, "#2a2232");
        M.bR(fx - 2, top, 1, 18, "#140e18"); // post with a lit edge
        M.bR(fx, top, 1, 18, "#4a3e5c");
        M.bR(fx + 2, top, 1, 18, "#140e18");
        M.bR(fx + (dir < 0 ? -6 : 0), top - 2, 4, 1, "#140e18"); // arm
        M.bR(fx + (dir < 0 ? -6 : 0), top, 4, 1, "#4a3e5c");
        M.bR(fx + dir * 6, top + 2, 1, 1, "#5a4e6e");
        double hx = fx + dir * 6 + 1, sw = Math.sin(time * 1.7 + l.f) * 1.6 + Math.sin(time * 3.1 + l.f * 2) * .5;
        double lx = hx + sw, ly = top + 22;
        M.dS(lantern(), lx, ly, .5, 1, 1, false);
        flame(M, lx, ly - 5, 3, 5, 5, l.f, 10, time);
        for (int i = 0; i < 3; i++) { // motes rising from the lantern
            double ph = (time * .45 + i / 3.0 + l.f * .1) % 1, mx = lx + Math.sin(time * 1.3 + i * 2.1 + l.f) * (4 + ph * 6), my = ly - 10 - ph * 26;
            M.hRa(mx, my, 2, 2, i == 1 ? "#f0d0ff" : "#c080ff", (1 - ph) * .85);
        }
    }

    static void jelly(MapRenderer M, Level.Light l, double time) {
        String col = String.format("#%06x", l.c & 0xFFFFFF);
        Cv c = M.lowBegin(l.x - 14, l.y - 34, 15, 22);
        c.translate(l.x, l.y);
        double pl = Math.sin(time * 2.2 + l.f);
        c.fillStyle("rgba(0,0,0,.35)"); c.beginPath(); c.ellipse(0, 4, 7, 2.5, 0, 0, 7); c.fill();
        c.fillStyle("#3a3226"); c.fillRect(-1.5, -9, 3, 13); c.fillRect(-5, 2, 10, 2.5);
        c.fillStyle(Cv.rgba(col, .16)); c.beginPath(); c.arc(0, -18, 8.5, 0, 7); c.fill(); c.strokeStyle("rgba(200,230,250,.5)"); c.lineWidth = 1; c.stroke();
        c.fillStyle("#5a4a30"); c.fillRect(-5, -28, 10, 3); c.fillRect(-4, -10, 8, 2);
        double by = -20 + pl * 1.5;
        c.fillStyle(Cv.rgba(col, .9)); c.beginPath(); c.ellipse(0, by, 4.4 + pl * .5, 3.6 - pl * .4, 0, Math.PI, 0); c.fill();
        c.strokeStyle(Cv.rgba(col, .75)); c.lineWidth = .9;
        for (int i = -2; i <= 2; i++) {
            c.beginPath(); c.moveTo(i * 1.6, by); c.quadraticCurveTo(i * 1.6 + Math.sin(time * 3 + i) * 1.5, by + 3, i * 1.4, by + 6 - pl); c.stroke();
        }
        c.fillStyle("rgba(255,255,255,.55)"); c.beginPath(); c.arc(-2.5, -22, 1.4, 0, 7); c.fill();
        M.lowEnd(c);
    }
}
