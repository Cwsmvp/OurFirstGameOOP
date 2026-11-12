package map;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Every map sprite, painted in code in the chunky pixel style and cached. Sizes are in art pixels. */
final class Sprites {
    private static final Map<String, BufferedImage> CACHE = new HashMap<>();

    private Sprites() {
    }

    private static BufferedImage get(String key, Supplier<BufferedImage> f) {
        BufferedImage im = CACHE.get(key);
        if (im == null) {
            im = Pix.managed(f.get());
            CACHE.put(key, im);
        }
        return im;
    }

    private static int C(String s) {
        return Util.c(s);
    }

    private static int dk(int c, double t) {
        return Util.mix(c, 0xFF000000, t);
    }

    private static int lt(int c, double t) {
        return Util.mix(c, 0xFFFFFFFF, t);
    }

    /** Stone colour of statues and columns per level. */
    static final String[][] STONE = {
        {"#7a6a5a", "#5a4c40", "#9a8a76", "#3a3028"},
        {"#6a7668", "#4e5a4c", "#8c9888", "#2e382c"},
        {"#5a7a86", "#3e5a66", "#8aaab4", "#24404a"},
        {"#5e5470", "#443c54", "#827898", "#2a2436"},
        {"#3a2e2c", "#261c1a", "#56443e", "#140c0a"},
    };

    /** TNT barrel colours per level: wood x4, band, hazard plate x3, rivet, outline. */
    static final String[][] XBB = {
        {"#9a5e30", "#6e3e1e", "#4e2a12", "#2e180a", "#2a1608", "#8a5a3a", "#5a3a2a", "#2e1e16", "#b0662e", "#0e0806"},
        {"#6e5a3a", "#54442a", "#3a2e1c", "#221a10", "#1e160c", "#5a6a4a", "#3a4a3a", "#222c22", "#7a8a5a", "#0a0e06"},
        {"#4a8a94", "#2e6a76", "#1e4a58", "#12323e", "#0e2a34", "#c87a3a", "#8a4a22", "#4a2a16", "#e09a5a", "#04121a"},
        {"#6a3e7a", "#4e2c5e", "#36203f", "#22142a", "#1a0e22", "#4a4258", "#2a2232", "#16121c", "#9a6ad0", "#08040c"},
        {"#3a2622", "#2a1a16", "#1c1210", "#100a08", "#080404", "#a8380e", "#4a1a10", "#200c08", "#ff8a3a", "#040202"},
    };

    static BufferedImage prop(Prop p, int li) {
        String k = p.kind;
        switch (k) {
            case "urn":
            case "pot": return jar(li, p.round);
            case "blackurn": return jar(4, p.round);
            case "crate": return crate(li, false);
            case "skullbox5": return crate(4, true);
            case "barrel": return barrel();
            case "pumpkin": return pumpkin(true);
            case "pumpkinS": return pumpkin(false);
            case "candle": return candles(1, "#e8dcc0");
            case "candles": return candles(3, "#e8dcc0");
            case "redcandle": return candles(1, "#8a1020");
            case "bonepile": return bones();
            case "bush": return bush(0);
            case "flowers": return bush(1);
            case "chomper": return chomper();
            case "glowfl": return glowFlower();
            case "mushroom": return shrooms("#7FE0B0");
            case "gshroom": return shrooms("#5af0c0");
            case "rocks": return rocks(22, 14, 5);
            case "mstone": return rocks(16, 12, 2);
            case "mpeb": return pebbles();
            case "bottle": return bottle("#6fa8c8", 6, 10);
            case "vial": return bottle("#B65BD9", 5, 8);
            case "potion": return flask("#B65BD9");
            case "jar": return jar();
            case "book": return book(p.v);
            case "shells": return shells();
            case "snail": return snail();
            case "coil": return coil();
            case "kelp": return kelpProp(p.v);
            case "coral": return coral(p.v);
            case "cage": return cage();
            case "statue": return statue(li);
            case "pillar": return pillar(li, false);
            case "pillar5": return pillar(4, true);
            case "feature": return feature(li);
            case "xbarrel": return xbarrel(li);
            case "tomb": return tomb(p.v);
            case "fence": return fence(p.v, p.end);
            case "thorn": return thorn(p.v);
            case "stump": return stump();
            case "sbush": return hedge(p.v);
            case "apillar": return apillar(p.v);
            case "adrum": return adrum();
            case "kbed": return kbed(p.v);
            case "gcaul": return gcauldron();
            case "cauldron": return cauldron();
            case "obsid": return obsidian(p.v);
            case "dstatue": return demonStatue();
            case "tree": return tree(p.cc);
            case "cypress": return cypress(p.cc);
            case "shelf": return shelf(p.pv);
            case "armor": return armor();
            default: return null;
        }
    }

    /** Group props (several cells drawn as one): coffin, boulder, vines, long table, volcanic rock, lava crack. */
    static BufferedImage group(Prop lead, int n, int li) {
        switch (lead.kind) {
            case "coffin": return coffin();
            case "boulder": return boulder();
            case "vines": return vines(n);
            case "table": return table(n, heavyMask(lead));
            case "vrock": return vrock();
            case "crack": return lavaCrack(n, lead.v % 3);
            default: return null;
        }
    }

    private static String heavyMask(Prop lead) {
        StringBuilder sb = new StringBuilder();
        if (lead.grp != null) {
            for (Prop q : lead.grp.props) {
                sb.append(q.heavy == null ? '.' : q.heavy.charAt(0));
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ common decor

    /** web JARP: clay jar colours per level {body, light, shade, dark, band, outline} */
    private static final String[][] JARP = {
        {"#9a5a32", "#c4804a", "#6e3c1e", "#4a2410", "#d8a060", "#200e06"},
        {"#6e7a52", "#94a070", "#4a5636", "#2e3820", "#a8b880", "#121808"},
        {"#4a7a96", "#72a6c0", "#2e5470", "#1a3448", "#d8c890", "#08141e"},
        {"#6a4a82", "#9070aa", "#4a3060", "#2e1a40", "#c8a0e0", "#120818"},
        {"#3a2626", "#5a3a36", "#241414", "#140808", "#c83a1a", "#080202"}};

    /** web genJar: a clay jar in the level's colours (v = the round, squat one) */
    static BufferedImage jar(int lv, boolean v) {
        return get("jar" + lv + v, () -> {
            String[] P = JARP[lv];
            String b = P[0], h = P[1], s = P[2], d = P[3], band = P[4];
            int[] prof = v ? new int[]{2, 3, 2, 2, 3, 4, 5, 5, 5, 5, 5, 4, 3, 3} : new int[]{3, 4, 3, 2, 2, 4, 5, 6, 6, 6, 6, 6, 5, 4, 3, 3};
            int w = 13, c = 6, n = prof.length;
            Spr sp = new Spr(w, n);
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < w; x++) {
                    int hw = prof[y], dd = x - c;
                    if (Math.abs(dd) > hw) {
                        continue;
                    }
                    String col;
                    if (y == 0) col = h;
                    else if (y == 1) col = dd < 0 ? h : b;
                    else if (prof[y] <= 2 && y < 5) col = d;
                    else if (y == (v ? 7 : 8)) col = (Math.abs(dd) + y) % 2 != 0 ? band : s;
                    else if (y >= n - 2) col = dd < -1 ? b : s;
                    else {
                        double t = (double) dd / hw;
                        col = t < -.55 ? h : t > .45 ? s : (t > .1 && y > n - 5) ? s : b;
                    }
                    sp.p(x, y, col);
                }
            }
            return sp.img(P[5]);
        });
    }

    static BufferedImage urn(int c, boolean round) {
        return get("urn" + c + round, () -> {
            Spr s = new Spr(12, 14);
            int d = dk(c, .35), h = lt(c, .25);
            if (round) {
                s.e(6, 9.2, 5.6, 4.6, c);
            } else {
                s.e(6, 8.6, 4.6, 5.2, c);
                s.r(3, 12, 6, 2, c);
            }
            s.r(4, 2, 4, 3, d);
            s.r(3, 1, 6, 1, h);
            s.r(3, 2, 6, 1, c);
            s.e(3.8, 8.4, 1.1, 2.2, h);
            s.r(8, 9, 2, 3, d);
            s.r(2, 10, 8, 1, d);
            s.p(6, 6, h);
            return s.img("#120a06");
        });
    }

    static BufferedImage crate(int li, boolean skull) {
        return get("crate" + li + skull, () -> {
            String[] cols = {"#6a4a2a", "#5a4a30", "#5a3e22", "#4a3a50", "#3a1a1e"};
            int c = C(skull ? "#3a1a1e" : cols[li]), d = dk(c, .4), h = lt(c, .2);
            Spr s = new Spr(14, 13);
            s.r(0, 0, 14, 13, c);
            s.r(0, 4, 14, 1, d);
            s.r(0, 8, 14, 1, d);
            s.ln(1, 1, 12, 11, d);
            s.r(0, 0, 14, 1, h);
            s.r(0, 0, 1, 13, h);
            s.r(0, 12, 14, 1, d);
            s.r(13, 0, 1, 13, d);
            for (int[] q : new int[][]{{1, 1}, {12, 1}, {1, 11}, {12, 11}}) {
                s.p(q[0], q[1], C("#8a8a90"));
            }
            if (skull) {
                s.e(7, 6, 2.6, 2.3, C("#d8cba8"));
                s.r(6, 8, 3, 1, C("#b8ab88"));
                s.p(6, 6, C("#120808"));
                s.p(8, 6, C("#120808"));
            }
            return s.img("#0e0806");
        });
    }

    static BufferedImage barrel() {
        return get("barrel", () -> {
            Spr s = new Spr(12, 14);
            int c = C("#6b4a2a"), d = dk(c, .35), h = lt(c, .2), band = C("#3a3a40");
            s.e(6, 7, 5.6, 7, c);
            for (int x = 2; x < 11; x += 3) {
                s.r(x, 1, 1, 12, d);
            }
            s.r(1, 3, 10, 1, band);
            s.r(1, 10, 10, 1, band);
            s.e(6, 1.5, 4.5, 1.2, h);
            s.r(2, 4, 1, 5, h);
            return s.img("#0e0806");
        });
    }

    static BufferedImage pumpkin(boolean big) {
        return get("pumpkin" + big, () -> {
            int w = big ? 16 : 11, h = big ? 12 : 8;
            Spr s = new Spr(w, h);
            int o = C("#D9661F"), d = C("#a8481a"), hi = C("#f2a04a");
            s.e(w / 2.0, h / 2.0 + 1, w / 2.0, h / 2.0 - .5, o);
            for (int x = 2; x < w - 1; x += big ? 3 : 2) {
                s.ln(x, 2, x, h - 2, d);
            }
            s.e(w / 2.0 - 2, h / 2.0, 1, h / 4.0, hi);
            s.r(w / 2.0 - 1, 0, 2, 2, C("#3f6a2a"));
            s.p(w / 2.0 + 1, 0, C("#5a8a3a"));
            if (big) { // carved face, lit from inside
                int y = C("#ffd060");
                s.r(4, 5, 2, 2, y);
                s.r(10, 5, 2, 2, y);
                s.p(8, 6, y);
                s.r(5, 8, 6, 1, y);
                s.p(5, 7, y);
                s.p(10, 7, y);
                s.p(7, 9, y);
            }
            return s.img("#1a0c04");
        });
    }

    static BufferedImage candles(int n, String col) {
        return get("candles" + n + col, () -> {
            Spr s = new Spr(n == 1 ? 4 : 10, 9);
            int c = C(col), d = dk(c, .3);
            int[][] cs = n == 1 ? new int[][]{{1, 3}} : new int[][]{{1, 3}, {4, 1}, {7, 4}};
            for (int[] q : cs) {
                s.r(q[0], q[1], 2, 9 - q[1] - 1, c);
                s.r(q[0] + 1, q[1] + 1, 1, 9 - q[1] - 2, d);
                s.p(q[0], q[1] - 1, C("#2a2020"));
            }
            s.r(0, 7, n == 1 ? 4 : 10, 2, lt(c, .1));
            return s.img("#140c08");
        });
    }

    /** Flame tips of candle props (art px from the sprite's top-left). */
    static int[][] candleTips(String kind) {
        if (kind.equals("candles")) {
            return new int[][]{{2, 1}, {5, -1}, {8, 2}};
        }
        return new int[][]{{2, 1}};
    }

    static BufferedImage bones() {
        return get("bones", () -> {
            // what is left of a skeleton, lying where it fell: the skull, the rib cage, long bones aslant, chips
            Spr s = new Spr(23, 14);
            String[][] B = Loose.BONES;
            java.util.Map<Character, String> pal = XBarrel.pal("b", "#efe6cc", "d", "#b8ab88", "k", "#1a1008");
            int[][] at = {{1, 6, 1, 0}, {2, 4, 2, 11}, {6, 8, 6, 0}, {1, 16, 6, 1}, {0, 12, 0, 0}, {4, 11, 9, 0}, {4, 20, 2, 0}, {3, 16, 1, 0}, {4, 0, 12, 0}};
            for (int[] a : at) { // {piece, x, y, mirrored}
                String[] r = B[a[0]];
                for (int y = 0; y < r.length; y++) {
                    for (int x = 0; x < r[y].length(); x++) {
                        char ch = r[y].charAt(a[3] != 0 ? r[y].length() - 1 - x : x);
                        if (ch != '.') {
                            s.p(a[1] + x, a[2] + y, pal.get(ch));
                        }
                    }
                }
            }
            return s.img("#1a1208");
        });
    }

    static BufferedImage bush(int v) {
        return get("bush" + v, () -> {
            Spr s = new Spr(18, 13);
            int g1 = C("#2a4a24"), g2 = C("#3D6B35"), g3 = C("#5c8f45");
            s.e(9, 8, 8.5, 5, g1);
            s.e(6, 6, 5, 4, g2);
            s.e(12, 6.5, 5, 4, g2);
            s.e(9, 4.5, 4.5, 3.5, g2);
            for (int[] q : new int[][]{{5, 4}, {9, 2}, {13, 5}, {7, 7}, {11, 8}}) {
                s.r(q[0], q[1], 2, 1, g3);
            }
            if (v == 1) {
                for (int[] q : new int[][]{{4, 5}, {10, 3}, {14, 7}, {7, 9}}) {
                    s.r(q[0], q[1], 2, 2, C("#5aa9e6"));
                    s.p(q[0], q[1], C("#cfe8ff"));
                }
            }
            return s.img("#0e1a0a");
        });
    }

    static BufferedImage chomper() {
        return get("chomper", () -> {
            Spr s = new Spr(12, 13);
            s.ln(6, 12, 6, 6, C("#2e6b3a"));
            s.e(3, 10, 2.5, 1.2, C("#3D6B35"));
            s.e(9, 10.5, 2.5, 1.2, C("#3D6B35"));
            s.e(6, 4, 5, 4, C("#a8242c"));
            s.r(2, 4, 8, 1, C("#3a0a0c"));
            for (int x = 2; x < 10; x += 2) {
                s.p(x, 3, C("#f4f0e0"));
                s.p(x + 1, 5, C("#f4f0e0"));
            }
            s.p(4, 1, C("#e86a6a"));
            return s.img("#1a0808");
        });
    }

    static BufferedImage glowFlower() {
        return get("glowfl", () -> {
            Spr s = new Spr(9, 11);
            s.ln(4, 10, 4, 4, C("#2e6b3a"));
            s.e(2, 8, 2, 1, C("#3D6B35"));
            s.e(4.5, 3, 3.5, 2.6, C("#5ab8ff"));
            s.e(4.5, 3, 1.5, 1.2, C("#cfe8ff"));
            return s.img("#081420");
        });
    }

    static BufferedImage shrooms(String col) {
        return get("shroom" + col, () -> {
            Spr s = new Spr(11, 9);
            int c = C(col), d = dk(c, .35), h = lt(c, .5);
            for (double[] q : new double[][]{{3, 4, 3}, {8, 3, 2.6}, {6, 6, 2}}) {
                s.r(q[0] - .5, q[1], 1, (int) (9 - q[1]), C("#e8e0c8"));
                s.e(q[0], q[1], q[2], q[2] * .7, c);
                s.r(q[0] - q[2] + 1, q[1] + q[2] * .5, (int) (q[2] * 2 - 1), 1, d);
                s.p(q[0] - 1, q[1] - 1, h);
            }
            return s.img("#0a1a14");
        });
    }

    static BufferedImage rocks(int w, int h, int n) {
        return get("rocks" + w + "x" + h, () -> {
            Spr s = new Spr(w, h);
            int[] g = {C("#6a6e60"), C("#5a5e52"), C("#7a7e70")};
            int hi = C("#9a9e90"), d = C("#3a3e34"), m1 = C("#468024"), m2 = C("#6aa23e");
            for (int i = 0; i < n; i++) {
                double cx = w * (i + .5) / n + (i % 2 == 0 ? -1 : 1), cy = h - 4 - (i % 2) * 2, rx = w / (double) n * .7 + 1.5, ry = h * .38;
                s.e(cx, cy, rx, ry, g[i % 3]);
                s.e(cx - rx * .35, cy - ry * .4, rx * .35, ry * .3, hi);
                s.r(cx - rx + 1, cy + ry - 1, (int) (rx * 2 - 2), 1, d);
            }
            for (int x = 1; x < w - 1; x += 2) {
                if ((x * 7 + w) % 5 < 2) {
                    s.p(x, h * .3 + (x % 3), m1);
                    s.p(x + 1, h * .3 + (x % 3) - 1, m2);
                }
            }
            return s.img("#14160f");
        });
    }

    static BufferedImage pebbles() {
        return get("mpeb", () -> {
            Spr s = new Spr(10, 6);
            s.e(3, 3.5, 2.6, 2, C("#6a6e60"));
            s.e(7.5, 4, 2, 1.6, C("#5a5e52"));
            s.p(2, 2, C("#9a9e90"));
            s.p(3, 1, C("#468024"));
            return s.img("#14160f");
        });
    }

    static BufferedImage bottle(String col, int w, int h) {
        return get("bottle" + col + w, () -> {
            Spr s = new Spr(w, h);
            int c = C(col);
            s.r(w / 2 - 1, 0, 2, 3, C("#8a6a4a"));
            s.e(w / 2.0, h - 3.2, w / 2.0, 3.2, Util.mix(c, 0xFFFFFFFF, .3));
            s.r(w / 2 - 1, 2, 2, 3, Util.mix(c, 0xFFFFFFFF, .3));
            s.e(w / 2.0, h - 2.6, w / 2.0 - .6, 2.2, c);
            s.p(1, h - 4, C("#ffffff"));
            return s.img("#0a0e14");
        });
    }

    static BufferedImage flask(String col) {
        return get("flask" + col, () -> {
            Spr s = new Spr(8, 9);
            int c = C(col);
            s.r(3, 0, 2, 3, C("#c8c0b0"));
            s.e(4, 5.6, 3.6, 3.4, C("#b8c8d0"));
            s.e(4, 6.2, 3, 2.6, c);
            s.p(2, 4, C("#ffffff"));
            return s.img("#0e0a14");
        });
    }

    static BufferedImage jar() {
        return get("jar", () -> {
            Spr s = new Spr(12, 12);
            s.r(3, 0, 6, 2, C("#5a4a3a"));
            s.r(1, 2, 10, 10, C("#b0a0c8"));
            s.r(2, 4, 8, 7, C("#7b5aa0"));
            s.r(2, 4, 8, 1, C("#a080d0"));
            s.r(2, 3, 1, 7, C("#e0d8f0"));
            s.e(6, 8, 1.6, 1.6, C("#d8f8ff"));
            return s.img("#0c0812");
        });
    }

    static BufferedImage book(int v) {
        return get("book" + (v % 3), () -> {
            String[] cols = {"#8a2a2a", "#2a4a8a", "#3a6a32"};
            Spr s = new Spr(9, 5);
            s.r(0, 0, 9, 5, C(cols[v % 3]));
            s.r(0, 4, 9, 1, C("#efe4c8"));
            s.r(8, 0, 1, 5, C("#efe4c8"));
            s.r(3, 2, 3, 1, C("#e0c070"));
            return s.img("#100808");
        });
    }

    static BufferedImage shells() {
        return get("shells", () -> {
            Spr s = new Spr(13, 7);
            s.e(3.5, 4, 3, 2.4, C("#e6d6c0"));
            s.ln(2, 4, 3.5, 1.8, C("#c8a890"));
            s.ln(5, 4, 3.5, 1.8, C("#c8a890"));
            s.e(9.5, 4.5, 2.6, 2, C("#d9b8a0"));
            s.p(9, 3, C("#f4ece0"));
            s.e(11.5, 2.5, 1.2, 1.2, C("#f4ece0"));
            return s.img("#14100c");
        });
    }

    static BufferedImage snail() {
        return get("snail", () -> {
            Spr s = new Spr(10, 7);
            s.r(0, 5, 10, 2, C("#b8c0a8"));
            s.e(4, 3.4, 3.2, 3, C("#c88a4a"));
            s.e(4, 3.4, 1.6, 1.4, C("#f0c080"));
            s.p(4, 3, C("#8a5a2a"));
            s.r(8, 2, 1, 3, C("#b8c0a8"));
            return s.img("#14100a");
        });
    }

    static BufferedImage coil() {
        return get("coil", () -> {
            Spr s = new Spr(13, 7);
            s.e(6.5, 3.5, 6, 3, C("#b89a68"));
            s.e(6.5, 3.5, 4, 2, C("#8a7048"));
            s.e(6.5, 3.5, 2.5, 1.2, C("#b89a68"));
            s.e(6.5, 3.5, 1, .6, C("#5a4a30"));
            return s.img("#14100a");
        });
    }

    /** level 3 seaweed: a tuft of four waving ribbons with pointed leaflets, green, blue and teal mixed */
    static BufferedImage kelpProp(int v) {
        return get("kelpP" + (v % 3), () -> {
            Spr s = new Spr(17, 23);
            String[][] pal = {{"#0f3a2a", "#1e6a44", "#2e9a5a", "#74d890"}, {"#0e2a5a", "#1c4a92", "#2e6ec0", "#74b0f4"}, {"#0c3a44", "#1a6a72", "#2a9a9a", "#6ad8d0"}};
            int[][] mix = {{0, 2, 0, 1}, {1, 2, 1, 0}, {2, 0, 1, 2}};
            int[] bx = {3, 7, 10, 13}, top = {9, 1, 5, 11};
            s.e(8, 22, 6, 1, C("#8a8a70"));
            for (int k = 0; k < 4; k++) {
                String[] p = pal[mix[v % 3][k]];
                for (int y = 22; y >= top[k]; y--) {
                    int t = 22 - y;
                    double x = bx[k] + Math.sin(t * .5 + k * 1.9) * (1.1 + t * .05);
                    boolean tip = y <= top[k] + 1;
                    s.p(x, y, t % 4 == 1 ? p[3] : p[2]);
                    if (!tip) {
                        s.p(x + 1, y, p[1]);
                    }
                    if (!tip && t > 2 && t % 4 == 2) { // a leaflet, left and right in turn
                        boolean lf = (t / 4 + k) % 2 == 0;
                        s.p(x + (lf ? -1 : 2), y, p[2]);
                        s.p(x + (lf ? -2 : 3), y - 1, p[3]);
                    }
                }
            }
            return s.img("#06141a");
        });
    }

    static BufferedImage coral(int v) {
        return get("coral" + (v % 2), () -> {
            Spr s = new Spr(12, 12);
            String c = v % 2 == 0 ? "#e06a8a" : "#f09a4a", h = v % 2 == 0 ? "#f4a0b8" : "#f8c080";
            s.ln(6, 11, 6, 3, C(c));
            s.ln(6, 7, 2, 2, C(c));
            s.ln(6, 6, 10, 1, C(c));
            s.ln(3, 4, 3, 1, C(c));
            s.ln(9, 4, 10, 6, C(c));
            for (int[] q : new int[][]{{2, 2}, {10, 1}, {6, 3}, {3, 1}, {10, 6}}) {
                s.p(q[0], q[1], C(h));
            }
            s.e(6, 11, 3, 1, C("#c8b890"));
            return s.img("#1a0a10");
        });
    }

    static BufferedImage cage() {
        return get("cage", () -> {
            Spr s = new Spr(12, 16);
            int m = C("#4a3434"), h = C("#6a5050");
            s.r(5, 0, 2, 2, m);
            s.e(6, 3, 5, 1.6, h);
            for (int x = 1; x <= 11; x += 2) {
                s.r(x, 3, 1, 12, m);
            }
            s.r(0, 14, 12, 2, h);
            s.r(0, 8, 12, 1, h);
            s.e(6, 11, 2.2, 2, C("#d8cba8"));
            s.p(5, 11, C("#120808"));
            s.p(7, 11, C("#120808"));
            return s.img("#0e0606");
        });
    }

    // ------------------------------------------------------------------ statues, columns, centrepiece

    static BufferedImage statue(int li) {
        return get("statue" + li, () -> {
            String[] st = STONE[li];
            int c = C(st[0]), d = C(st[1]), h = C(st[2]), o = C(st[3]);
            Spr s = new Spr(14, 28);
            s.r(1, 22, 12, 6, d);
            s.r(1, 22, 12, 1, h);
            s.r(2, 24, 10, 1, o);
            s.e(7, 4, 2.8, 3, c);
            s.r(5, 2, 4, 1, h);
            s.r(4, 7, 6, 9, c);
            s.r(4, 7, 1, 9, h);
            s.r(9, 7, 1, 9, d);
            s.r(3, 8, 1, 6, c);
            s.r(10, 8, 1, 6, d);
            s.r(5, 16, 2, 6, c);
            s.r(7, 16, 2, 6, d);
            s.r(11, 1, 1, 21, C("#5a4a3a"));
            s.r(10, 0, 3, 2, h);
            s.r(3, 10, 3, 5, d);
            s.p(6, 4, o);
            s.p(8, 4, o);
            return s.img("#0a0808");
        });
    }

    static BufferedImage pillar(int li, boolean cracked) {
        return get("pillar" + li + cracked, () -> {
            String[] st = STONE[li];
            int c = C(st[0]), d = C(st[1]), h = C(st[2]);
            Spr s = new Spr(16, 32);
            s.r(0, 27, 16, 5, d);
            s.r(0, 27, 16, 1, h);
            s.r(1, 0, 14, 4, d);
            s.r(1, 0, 14, 1, h);
            s.r(3, 4, 10, 23, c);
            s.r(4, 4, 1, 23, h);
            s.r(11, 4, 1, 23, d);
            s.r(7, 4, 1, 23, d);
            if (cracked) {
                int lv = C("#ff6a2a");
                s.ln(5, 8, 8, 14, lv);
                s.ln(8, 14, 6, 20, lv);
                s.ln(9, 19, 11, 24, C("#ffb040"));
            }
            return s.img("#080606");
        });
    }

    static BufferedImage feature(int li) {
        return get("feature" + li, () -> {
            String[] st = STONE[li];
            int c = C(st[0]), d = C(st[1]), h = C(st[2]);
            String[] liq = {"#c86a1e", "#2e6a3a", "#1a6aa0", "#7a2aa8", "#d8481a"};
            String[] liq2 = {"#ffb040", "#5aa05a", "#5ac0f0", "#c070ff", "#ffb030"};
            Spr s = new Spr(40, 30);
            s.e(20, 22, 19, 7.5, d);
            s.e(20, 21, 18, 6.5, c);
            s.e(20, 21, 15, 5, C(liq[li]));
            s.e(16, 20, 5, 1.5, C(liq2[li]));
            s.r(17, 6, 6, 14, c);
            s.r(17, 6, 1, 14, h);
            s.r(22, 6, 1, 14, d);
            s.e(20, 6, 6, 2.2, h);
            s.e(20, 5, 4, 1.4, C(liq[li]));
            s.e(20, 2.5, 2.5, 2.5, C(liq2[li]));
            s.r(2, 22, 36, 1, h);
            return s.img("#080606");
        });
    }

    static BufferedImage xbarrel(int li) {
        return get("xbarrel" + li, () -> {
            String[] X = XBB[li];
            Spr s = new Spr(16, 18);
            for (int y = 0; y < 18; y++) {
                int hw = y < 3 ? 6 : (y < 5 || y > 15) ? 6 : 7;
                for (int x = 8 - hw; x < 8 + hw; x++) {
                    int st = (x - (8 - hw)) * 4 / (hw * 2);
                    s.p(x, y, C(X[Math.min(3, st)]));
                }
            }
            s.e(8, 1.5, 6, 1.5, C(X[0]));
            for (int y : new int[]{4, 13}) {
                s.r(1, y, 14, 2, C(X[4]));
                s.p(3, y, C(X[8]));
                s.p(12, y, C(X[8]));
            }
            s.r(4, 7, 8, 5, C(X[6]));
            s.r(5, 8, 6, 3, C(X[5]));
            s.r(6, 9, 4, 1, C(X[7]));
            s.p(7, 8, C(X[7]));
            s.p(8, 10, C(X[7]));
            return s.img(X[9]);
        });
    }

    // ------------------------------------------------------------------ level 1 cover

    static BufferedImage tomb(int v) {
        return get("tomb" + (v % 4), () -> {
            Spr s = new Spr(14, 17);
            int c = C("#7a7266"), d = C("#504a42"), h = C("#9a9286"), m = C("#3a3630");
            if (v % 4 == 0) {
                s.e(7, 5, 6, 5, c);
                s.r(1, 5, 12, 10, c);
            } else if (v % 4 == 1) {
                s.r(5, 0, 4, 15, c);
                s.r(1, 4, 12, 4, c);
            } else if (v % 4 == 2) {
                s.r(2, 2, 10, 13, c);
                s.r(3, 1, 8, 1, c);
            } else {
                s.e(7, 6, 5.5, 6, c);
                s.r(1.5, 6, 11, 9, c);
                s.ln(2, 4, 11, 13, d);
            }
            s.r(0, 14, 14, 3, C("#4a3a2a"));
            s.r(2, 15, 10, 1, C("#5a4a36"));
            s.r(4, 7, 6, 1, d);
            s.r(4, 9, 5, 1, d);
            s.r(2, 3, 1, 9, h);
            s.r(11, 5, 1, 9, m);
            s.p(9, 11, C("#4a7a3a"));
            s.p(3, 12, C("#4a7a3a"));
            return s.img("#0e0a08");
        });
    }

    static BufferedImage coffin() {
        return get("coffin", () -> {
            Spr s = new Spr(30, 14);
            int w1 = C("#6e4a2c"), w2 = C("#54361e"), w3 = C("#3e2614"), g = C("#c9a55a");
            for (int x = 0; x < 30; x++) {
                double t = x / 29.0, hw = t < .3 ? 4 + t / .3 * 2.5 : 6.5 - (t - .3) / .7 * 2.5;
                for (int y = (int) Math.round(7 - hw); y <= Math.round(7 + hw); y++) {
                    s.p(x, y, y < 7 - hw + 1.5 ? lt(w1, .1) : y > 7 + hw - 2 ? w3 : (x + y) % 9 == 0 ? w2 : w1);
                }
            }
            s.r(7, 6, 12, 1, g);
            s.r(12, 3, 1, 8, g);
            s.r(2, 4, 1, 6, w3);
            return s.img("#140a04");
        });
    }

    static BufferedImage fence(int v, boolean end) {
        return get("fence" + (v % 3) + end, () -> {
            Spr s = new Spr(16, 15);
            int m = C("#3a3a42"), h = C("#6a6a74");
            s.r(0, 5, 16, 1, m);
            s.r(0, 11, 16, 1, m);
            for (int x = 1; x < 16; x += 3) {
                s.r(x, 2, 1, 12, m);
                s.p(x, 1, h);
                s.p(x, 0, h);
            }
            if (end || v % 3 == 0) {
                s.r(13, 0, 3, 15, m);
                s.r(13, 0, 3, 1, h);
            }
            s.r(0, 13, 16, 2, C("#2a2a30"));
            return s.img("#08080a");
        });
    }

    static BufferedImage thorn(int v) {
        return get("thorn" + (v % 2), () -> {
            Spr s = new Spr(16, 13);
            int b = C("#3a2a1e"), d = C("#24180e"), t = C("#c8b890"), l = C("#3a4a24");
            for (int k = 0; k < 7; k++) {
                double a = -2.8 + k * .45 + (v % 2) * .2;
                s.ln(8, 12, 8 + Math.cos(a) * 8, 12 + Math.sin(a) * 11, k % 2 == 0 ? b : d);
                s.p(8 + Math.cos(a) * 6, 12 + Math.sin(a) * 8, t);
                s.p(8 + Math.cos(a) * 3.6 + 1, 12 + Math.sin(a) * 5, l);
            }
            return s.img("#0a0604");
        });
    }

    // ------------------------------------------------------------------ level 2 cover

    static BufferedImage boulder() {
        return get("boulder", () -> {
            Spr s = new Spr(32, 28);
            int c = C("#6a6e60"), d = C("#4a4e42"), h = C("#8a8e80"), m1 = C("#468024"), m2 = C("#6aa23e"), m3 = C("#3a6a26");
            s.e(16, 16, 15, 11.5, d);
            s.e(15, 14.5, 13.5, 10, c);
            s.e(11, 10, 6, 4, h);
            s.ln(18, 6, 22, 16, d);
            s.ln(22, 16, 19, 22, d);
            for (int x = 3; x < 29; x++) {
                double top = 16 - Math.sqrt(Math.max(0, 1 - Math.pow((x - 15) / 13.5, 2))) * 10;
                int l = 1 + (int) (Util.hash(x, 7) % 3);
                for (int y = 0; y < l; y++) {
                    s.p(x, top + y + 1, y == l - 1 ? m3 : (x + y) % 2 == 0 ? m1 : m2);
                }
            }
            s.r(4, 25, 24, 2, C("#2a2e24"));
            return s.img("#0c0e08");
        });
    }

    static BufferedImage stump() {
        return get("stump", () -> {
            Spr s = new Spr(32, 24);
            int b = C("#4a2e18"), d = C("#2e1c0e"), h = C("#6a4428"), r1 = C("#c8a070"), r2 = C("#a07a4a");
            for (double[] rt : new double[][]{{2, 22}, {30, 21}, {8, 24}, {25, 24}}) {
                s.ln(16, 16, rt[0], rt[1], d);
                s.ln(16, 15, rt[0], rt[1] - 1, b);
            }
            s.r(7, 6, 18, 14, b);
            s.r(7, 6, 2, 14, h);
            s.r(22, 6, 3, 14, d);
            for (int x = 10; x < 22; x += 4) {
                s.r(x, 8, 1, 11, d);
            }
            s.e(16, 6, 9, 3.2, r1);
            s.e(16, 6, 6, 2, r2);
            s.e(16, 6, 3, 1, r1);
            s.p(16, 6, d);
            s.p(11, 13, C("#4e8232"));
            s.p(12, 12, C("#6aa23e"));
            s.p(20, 17, C("#c8402a"));
            return s.img("#0e0804");
        });
    }

    static BufferedImage hedge(int v) {
        return get("hedge" + (v % 2), () -> {
            Spr s = new Spr(16, 14);
            int g1 = C("#24401e"), g2 = C("#2f5a28"), g3 = C("#4a7a36");
            s.e(8, 8, 8, 6, g1);
            s.e(5, 6, 4.5, 4, g2);
            s.e(11, 6, 4.5, 4, g2);
            for (int[] q : new int[][]{{4, 4}, {8, 3}, {12, 5}, {6, 8}, {10, 9}}) {
                s.p(q[0] + v % 2, q[1], g3);
            }
            s.p(7, 6, C("#c84a4a"));
            s.p(12, 8, C("#c84a4a"));
            return s.img("#081006");
        });
    }

    static BufferedImage vines(int n) {
        return get("vines" + n, () -> {
            int w = n * 16;
            Spr s = new Spr(w, 16);
            int[] g = {C("#2e6a24"), C("#3a7a2a"), C("#4e8a32")};
            int b = C("#3a2a18");
            for (int x = 0; x < w; x += 3) {
                double y0 = 13 + Math.sin(x * .4) * 1.5;
                s.ln(x, y0, x + 3, 13 + Math.sin((x + 3) * .4) * 1.5, b);
                int hh = 6 + (int) (Util.hash(x, n) % 6);
                for (int y = 0; y < hh; y++) {
                    s.p(x + Math.sin(y * .7 + x) * 1.2, y0 - y, g[(x + y) % 3]);
                }
                if (x % 6 == 0) {
                    s.r(x - 1, y0 - hh, 3, 2, g[2]);
                }
            }
            return s.img("#081006");
        });
    }

    static BufferedImage tree(int cc) {
        return get("tree" + cc, () -> {
            Spr s = new Spr(28, 34);
            int t = C("#4a3020"), td = C("#2e1c10"), c = cc == 0 ? C("#3D6B35") : cc, cd = dk(c, .35), ch = lt(c, .25);
            s.r(12, 18, 5, 16, t);
            s.r(15, 18, 2, 16, td);
            s.ln(12, 33, 8, 34, t);
            s.ln(16, 33, 21, 34, t);
            s.e(14, 12, 13, 10, cd);
            s.e(13, 11, 11.5, 9, c);
            s.e(9, 8, 5, 4, ch);
            s.e(19, 13, 4, 3, cd);
            for (int[] q : new int[][]{{6, 12}, {15, 5}, {20, 9}, {11, 15}}) {
                s.r(q[0], q[1], 2, 1, ch);
            }
            return s.img("#081006");
        });
    }

    static BufferedImage cypress(int cc) {
        return get("cypress" + cc, () -> {
            Spr s = new Spr(12, 38);
            int c = cc == 0 ? C("#2f4f2a") : cc, cd = dk(c, .35), ch = lt(c, .22);
            s.r(5, 30, 3, 8, C("#4a3020"));
            s.e(6, 16, 5.5, 15, cd);
            s.e(5.5, 15, 4.5, 13.5, c);
            for (int y = 4; y < 28; y += 4) {
                s.r(3 + (y / 4) % 2, y, 2, 1, ch);
            }
            return s.img("#081006");
        });
    }

    // ------------------------------------------------------------------ level 3 cover

    static BufferedImage apillar(int v) {
        return get("apillar" + (v % 2), () -> {
            Spr s = new Spr(14, 28);
            int c = C("#8aaab4"), d = C("#5a7a86"), h = C("#b8d0d8"), m = C("#2e7a5a");
            int top = v % 2 == 0 ? 4 : 10;
            s.e(7, 26, 7, 2, d);
            s.r(1, 23, 12, 3, c);
            s.r(1, 23, 12, 1, h);
            s.r(3, top, 8, 23 - top, c);
            for (int x = 4; x < 11; x += 2) {
                s.r(x, top, 1, 23 - top, d);
            }
            s.r(3, top, 1, 23 - top, h);
            for (int x = 3; x < 11; x++) {
                s.p(x, top - (x % 3 == 0 ? 1 : 0), x % 2 == 0 ? h : c);
            }
            s.p(5, top + 6, m);
            s.p(6, top + 7, m);
            s.p(9, 20, m);
            return s.img("#061016");
        });
    }

    static BufferedImage adrum() {
        return get("adrum", () -> {
            Spr s = new Spr(16, 11);
            int c = C("#8aaab4"), d = C("#5a7a86"), h = C("#b8d0d8");
            s.r(3, 1, 11, 9, c);
            for (int y = 2; y < 10; y += 2) {
                s.r(3, y, 11, 1, d);
            }
            s.e(3, 5.5, 3, 4.6, h);
            s.e(3, 5.5, 1.6, 2.6, d);
            return s.img("#061016");
        });
    }

    static BufferedImage kbed(int v) {
        return get("kbed" + (v % 2), () -> {
            Spr s = new Spr(16, 24);
            String[][] KC = {{"#2a8a52", "#4ab86a"}, {"#2a6ab0", "#4a96e0"}, {"#3a9a5a", "#62c47a"}};
            s.e(8, 21, 8, 3, C("#173a3e"));
            for (int k = 0; k < 4; k++) {
                String[] c = KC[(k + v) % 3];
                int bx = 2 + k * 4, hh = 14 + (int) (Util.hash(k, v) % 8);
                for (int y = 0; y < hh; y++) {
                    double sw = Math.sin(y * .35 + k) * 1.4 * y / hh;
                    s.p(bx + sw, 22 - y, C(c[y % 5 == 0 ? 1 : 0]));
                    s.p(bx + sw + 1, 22 - y, C(c[0]));
                    if (y % 4 == 2) {
                        s.p(bx + sw + ((y / 4) % 2 == 0 ? 2 : -1), 22 - y, C(c[1]));
                    }
                }
            }
            s.p(3, 22, C("#c8452a"));
            s.p(12, 21, C("#f0c040"));
            return s.img("#04100e");
        });
    }

    // ------------------------------------------------------------------ level 4 cover

    /** level 4: the big black cauldron: thick rim, ring handles, three legs, the brew bright violet to the brim */
    static BufferedImage gcauldron() {
        return get("gcaul", () -> {
            Spr s = new Spr(34, 28);
            int b = C("#15151b"), b2 = C("#24242c"), h = C("#4a4a58"), rim = C("#34343e"), rimL = C("#5e5e6c");
            for (int x : new int[]{6, 16, 26}) { // three short legs
                s.r(x, 24, 3, 4, b);
                s.r(x, 24, 1, 3, b2);
            }
            for (int x : new int[]{0, 31}) { // ring handles
                s.r(x, 11, 3, 5, rim);
                s.r(x + 1, 12, 1, 3, b);
            }
            s.e(17, 16.5, 15, 10, b);
            s.e(12.5, 14.5, 8.5, 6.5, b2);
            s.e(9, 12, 2.6, 2.2, h);
            s.p(8, 11, C("#7a7a8a"));
            s.e(17, 23, 11, 2.2, C("#0c0c10"));
            s.e(17, 6.5, 16, 4.4, rim);
            s.e(17, 5.8, 15.5, 3.4, rimL);
            s.e(17, 6.6, 13.2, 3, C("#5a14a0"));
            s.e(17, 6.9, 12.6, 2.5, C("#8a28dc"));
            s.e(14.5, 6.4, 8, 1.5, C("#aa50f4"));
            s.e(12, 6, 3, .8, C("#d49cff"));
            s.p(21, 6, C("#f4e0ff"));
            s.p(25, 7, C("#d49cff"));
            s.p(8, 7, C("#d49cff"));
            return s.img("#06060a");
        });
    }

    static BufferedImage cauldron() {
        return get("cauldron", () -> {
            Spr s = new Spr(18, 15);
            int b = C("#15151b"), b2 = C("#24242c"), rim = C("#34343e"), rimL = C("#5e5e6c");
            s.r(4, 12, 2, 3, b);
            s.r(12, 12, 2, 3, b);
            s.r(0, 6, 2, 3, rim);
            s.r(16, 6, 2, 3, rim);
            s.e(9, 9, 7.6, 5.2, b);
            s.e(7, 8, 4, 3, b2);
            s.p(5, 7, C("#4a4a58"));
            s.e(9, 3.8, 8.2, 2.6, rim);
            s.e(9, 3.4, 7.8, 2, rimL);
            s.e(9, 3.9, 6.4, 1.7, C("#8a28dc"));
            s.e(8, 3.6, 3.6, .9, C("#aa50f4"));
            s.p(6, 3, C("#e4c0ff"));
            s.p(11, 4, C("#d49cff"));
            return s.img("#06060a");
        });
    }

    static BufferedImage table(int n, String heavy) {
        return get("table" + n + heavy, () -> {
            int w = n * 16;
            Spr s = new Spr(w, 18);
            int top = C("#7a5030"), top2 = C("#9a6a3a"), leg = C("#4a2e18"), d = C("#3a2212");
            s.r(0, 6, w, 5, top);
            s.r(0, 6, w, 1, top2);
            s.r(0, 10, w, 1, d);
            for (int x : new int[]{1, w - 3}) {
                s.r(x, 11, 2, 7, leg);
            }
            if (n >= 3) {
                s.r(w / 2 - 1, 11, 2, 7, leg);
            }
            for (int i = 0; i < n; i++) {
                int x0 = i * 16;
                char hv = i < heavy.length() ? heavy.charAt(i) : '.';
                if (hv == 'm') { // stone mortar and pestle (stops bullets)
                    s.e(x0 + 8, 4, 5, 3, C("#6a6a72"));
                    s.e(x0 + 8, 3, 3.6, 1.2, C("#2a2a30"));
                    s.ln(x0 + 9, 3, x0 + 13, -1, C("#8a8a92"));
                } else if (hv == 'g') { // iron-bound grimoires (stop bullets)
                    s.r(x0 + 3, 1, 10, 5, C("#3a1a4a"));
                    s.r(x0 + 3, 1, 10, 1, C("#6a3a7a"));
                    s.r(x0 + 3, 3, 10, 1, C("#8a8a92"));
                    s.r(x0 + 4, -2 + 4, 8, 1, C("#5a2a2a"));
                } else { // fragile things: vials, papers, a candle
                    long hh = Util.hash(i, n * 31);
                    if (hh % 3 == 0) {
                        s.r(x0 + 3, 4, 2, 3, C("#B65BD9"));
                        s.r(x0 + 3, 2, 2, 2, C("#d9a0f0"));
                        s.r(x0 + 8, 5, 3, 2, C("#8BE04A"));
                    } else if (hh % 3 == 1) {
                        s.r(x0 + 2, 5, 7, 1, C("#efe4c8"));
                        s.r(x0 + 4, 4, 6, 1, C("#d8ccb0"));
                        s.r(x0 + 11, 2, 2, 4, C("#e8dcc0"));
                    } else {
                        s.e(x0 + 6, 4, 2.4, 2, C("#5a9ad0"));
                        s.r(x0 + 10, 3, 3, 3, C("#c050ff"));
                    }
                }
            }
            return s.img("#0e0804");
        });
    }

    /** the wall bookshelf of a level 4 library. kind (Prop.pv): 0 iron-bound, 1 old and rickety (breaks), 2 overstuffed (throws books out) */
    static BufferedImage shelf(int kind) {
        return get("shelf" + kind, () -> {
            int up = kind == 2 ? 6 : 0;
            Spr s = new Spr(30, 30 + up);
            boolean old = kind == 1;
            int fr = C(old ? "#3c3026" : "#3a2212"), bk = C("#1e120a"), bd = C(old ? "#68563f" : "#7a5030"), top = C(old ? "#544434" : "#4a2e18");
            String[] BC = {"#8a2a2a", "#2a4a8a", "#c9a55a", "#3a6a32", "#6a3a8a", "#a8602a", "#2a6a6a"};
            s.r(0, up, 30, 30, fr);
            s.r(0, up, 30, 3, top);
            s.r(2, up + 3, 26, 26, bk);
            for (int row = 0; row < 3; row++) {
                int y0 = up + 4 + row * 9;
                s.r(2, y0 + 8, 26, 1, bd);
                int c = 3, i = 0;
                while (c < 27) {
                    long hb = Util.hash(row * 13 + i, 77);
                    int bw = 2 + (int) (hb & 1), bh = 5 + (int) ((hb >>> 2) % 3);
                    if (c + bw > 27) {
                        bw = 27 - c;
                    }
                    boolean gone = old && Util.hash(i * 7 + row, 5) % 4 == 0, magic = kind == 2 && Util.hash(i + row * 31, 9) % 9 == 0;
                    if (!gone) {
                        s.r(c, y0 + 8 - bh, bw, bh, C(magic ? "#c070ff" : BC[(int) ((hb >>> 4) % 7)]));
                        if (magic) {
                            s.p(c, y0 + 8 - bh, "#ffffff");
                        }
                    }
                    c += bw;
                    i++;
                }
            }
            if (kind == 0) { // an iron rail, an iron foot and straps down the sides
                s.r(0, 0, 30, 1, C("#8e8e9c"));
                s.r(0, 1, 30, 1, C("#62626e"));
                s.r(0, 2, 30, 1, C("#34343e"));
                s.r(0, 28, 30, 2, C("#4e4e5a"));
                for (int x = 3; x < 30; x += 6) {
                    s.p(x, 1, "#c8c8d4");
                }
                for (int y = 12; y < 30; y += 9) {
                    s.r(0, y, 2, 1, C("#6a6a76"));
                    s.r(28, y, 2, 1, C("#6a6a76"));
                }
            } else if (kind == 1) { // cracks, a cobweb and a plank nailed across
                int x = 9;
                for (int y = 0; y < 12; y++) {
                    x += (int) (Util.hash(y, 3) % 3) - 1;
                    s.p(x, y, "#0e0808");
                }
                x = 22;
                for (int y = 18; y < 30; y++) {
                    x += (int) (Util.hash(y, 8) % 3) - 1;
                    s.p(x, y, "#0e0808");
                }
                for (int i = 0; i < 6; i++) {
                    s.p(27 - i, 3 + i, "#8a8494");
                }
                s.p(25, 3, "#6a6474");
                s.p(27, 6, "#6a6474");
                for (int k = 0; k <= 13; k++) {
                    s.p(3 + k, 24 - k * 9 / 13, "#8f7a5e");
                    s.p(3 + k, 25 - k * 9 / 13, "#5c4a38");
                }
                s.p(4, 24, "#d8d8e0");
                s.p(15, 16, "#d8d8e0");
            } else { // piles of books on top
                int[][] st = {{3, 3}, {13, 2}, {21, 3}};
                for (int[] q : st) {
                    for (int k = 0; k < q[1]; k++) {
                        int col = C(BC[(q[0] + k * 3) % 7]), w = 6 + (k + q[0]) % 2, y = up - 2 - k * 2, ox = k % 2;
                        s.r(q[0] + ox, y, w, 1, col);
                        s.r(q[0] + ox, y + 1, w, 1, Util.mix(col, 0xFF000000, .35));
                        s.r(q[0] + ox + w - 1, y, 1, 2, C("#e8dcc0"));
                    }
                }
            }
            return s.img("#0e0804");
        });
    }

    static BufferedImage armor() {
        return get("armor", () -> {
            Spr s = new Spr(12, 24);
            int m = C("#8a8e96"), d = C("#5a5e66"), h = C("#c8ccd4");
            s.r(1, 21, 10, 3, C("#4a3a2a"));
            s.e(6, 3.5, 3, 3.2, m);
            s.r(4, 3, 4, 1, C("#1a1a20"));
            s.r(3, 7, 6, 8, m);
            s.r(3, 7, 1, 8, h);
            s.r(8, 7, 1, 8, d);
            s.r(1, 8, 2, 6, d);
            s.r(9, 8, 2, 6, d);
            s.r(4, 15, 2, 6, m);
            s.r(6, 15, 2, 6, d);
            s.r(6, 0, 1, 1, C("#c83a3a"));
            return s.img("#08080a");
        });
    }

    // ------------------------------------------------------------------ level 5 cover

    static BufferedImage obsidian(int v) {
        return get("obsid" + (v % 3), () -> {
            Spr s = new Spr(18, 22);
            int b = C("#140c14"), b2 = C("#241a26"), h = C("#4a3a50"), red = C("#e0401a"), red2 = C("#ff8a3a");
            double[][] sp = v % 3 == 0 ? new double[][]{{9, 0, 3}, {3, 7, 2.4}, {15, 6, 2.2}} : v % 3 == 1 ? new double[][]{{6, 1, 3}, {13, 4, 2.6}, {2, 10, 2}} : new double[][]{{11, 0, 3}, {4, 5, 2.6}, {16, 10, 1.8}};
            for (double[] q : sp) {
                double tx = q[0], ty = q[1], wd = q[2];
                for (int y = (int) ty; y < 21; y++) {
                    double t = (y - ty) / (21 - ty), hw = wd * t + .4, cx = tx + (9 - tx) * t * .35;
                    for (int x = (int) Math.floor(cx - hw); x <= Math.ceil(cx + hw); x++) {
                        s.p(x, y, x < cx - hw * .3 ? h : x > cx + hw * .5 ? b : b2);
                    }
                    s.p(cx + hw, y, y % 3 == 0 ? red2 : red);
                }
            }
            s.e(9, 20.5, 8, 1.6, C("#2a1410"));
            return s.img("#060204");
        });
    }

    static BufferedImage vrock() {
        return get("vrock", () -> {
            Spr s = new Spr(32, 22);
            int c = C("#3a2e2c"), d = C("#261c1a"), h = C("#56443e"), lv = C("#ff6a2a"), lv2 = C("#ffb040");
            s.e(16, 13, 15.5, 8.5, d);
            s.e(14, 11.5, 13, 7.5, c);
            s.e(10, 8, 5, 3, h);
            s.e(23, 12, 5, 4, d);
            s.ln(6, 12, 12, 14, lv);
            s.ln(12, 14, 17, 11, lv);
            s.ln(17, 11, 24, 15, lv);
            s.p(12, 14, lv2);
            s.p(17, 11, lv2);
            return s.img("#060202");
        });
    }

    /**
     * level 5: a crack in the floor with lava glowing in it. It starts and ends as a hairline, zig-zags, and gapes open
     * in the middle where the lava shows white-hot; thin dry cracks branch off it.
     */
    static BufferedImage lavaCrack(int n, int v) {
        return get("crack" + n + "_" + v, () -> {
            int w = n * 16, H = 18;
            Spr s = new Spr(w, H);
            Clusters.R R = Clusters.mkRng(n * 131 + v * 977 + 5);
            double[] cy = new double[w], hw = new double[w];
            double y = 9, slope = 0;
            int seg = 0;
            for (int x = 0; x < w; x++) {
                if (seg-- <= 0) {
                    seg = 2 + (int) (R.n() * 4);
                    slope = (R.n() - .5) * 2.4;
                    if (y < 6) {
                        slope = Math.abs(slope);
                    }
                    if (y > 12) {
                        slope = -Math.abs(slope);
                    }
                }
                y = Util.clamp(y + slope, 4, 14);
                cy[x] = y;
                double env = Math.sin(x / (double) (w - 1) * Math.PI);
                hw[x] = Math.max(0, env * (2.7 + 1.3 * Math.sin(x * .6 + v * 2)) - .6 + (R.n() - .5) * .9);
            }
            for (int b = 0; b < n + 2; b++) { // dry side cracks first, so the lava is painted over where they begin
                double bx = 2 + R.n() * (w - 4), by = cy[(int) bx], dir = R.n() < .5 ? -1 : 1;
                int len = 3 + (int) (R.n() * 6);
                for (int k = 0; k < len; k++) {
                    by += dir * (.6 + R.n() * .8);
                    bx += (R.n() - .5) * 2.2;
                    s.p(bx, by, k < 2 ? "#7a1e0e" : "#160806");
                }
            }
            for (int x = 0; x < w; x++) {
                if (hw[x] < .7) { // the hairline ends
                    s.p(x, cy[x], x % 3 == 0 ? "#a02a12" : "#160806");
                    continue;
                }
                for (int yy = 0; yy < H; yy++) {
                    double d = Math.abs(yy + .5 - cy[x]);
                    if (d > hw[x] + 1) {
                        continue;
                    }
                    double u = d / hw[x];
                    s.p(x, yy, u > 1 ? "#1a0a06" : u > .72 ? "#c8361a" : u > .36 ? "#ff7a1e" : (x + yy) % 4 == 0 ? "#fff0a0" : "#ffd040");
                }
            }
            return s.img("#120604");
        });
    }

    static BufferedImage demonStatue() {
        return get("dstatue", () -> {
            Spr s = new Spr(42, 42);
            int ring = C("#c63a12"), ring2 = C("#ff8a2a"), rim = C("#2a1612"), b = C("#141012"), b2 = C("#241e22"), h = C("#3e3438"), red = C("#ff4a1a");
            s.e(21, 34, 20, 7.5, rim);
            s.e(21, 34, 18, 6.2, ring);
            s.e(21, 34, 14, 4.2, ring2);
            s.e(21, 34, 11, 3.2, C("#3a2a26"));
            s.r(14, 30, 14, 5, b2);
            // wings
            for (int k = 0; k < 2; k++) {
                int sg = k == 0 ? -1 : 1;
                for (int i = 0; i < 12; i++) {
                    s.ln(21 + sg * 4, 12, 21 + sg * (6 + i), 3 + i * .9, i % 3 == 0 ? h : b);
                }
            }
            s.r(16, 10, 10, 20, b2);
            s.r(16, 10, 2, 20, h);
            s.e(21, 7, 4, 4, b2);
            s.ln(17, 4, 15, 0, h);
            s.ln(25, 4, 27, 0, h);
            s.p(19, 7, red);
            s.p(23, 7, red);
            s.ln(19, 14, 22, 20, red);
            s.ln(22, 20, 20, 26, red);
            return s.img("#040202");
        });
    }

    // ------------------------------------------------------------------ towers, lamps

    static BufferedImage tower(String st) {
        return get("tower" + st, () -> {
            Spr s = new Spr(16, 30);
            int c = C("#453d52"), d = C("#2e2838"), h = C("#6a6078");
            int cry = st.equals("cloud") ? C("#d090ff") : st.equals("warn") ? C("#B65BD9") : C("#6a3a8a");
            s.r(1, 25, 14, 5, d);
            s.r(1, 25, 14, 1, h);
            s.r(3, 10, 10, 15, c);
            s.r(3, 10, 1, 15, h);
            s.r(11, 10, 2, 15, d);
            for (int y = 13; y < 25; y += 4) {
                s.r(3, y, 10, 1, d);
            }
            s.r(2, 8, 12, 3, d);
            s.e(8, 4.5, 3.2, 4.5, cry);
            s.p(7, 2, C("#f0d8ff"));
            return s.img("#08060c");
        });
    }

    static BufferedImage brazier() {
        return get("braz", () -> {
            Spr s = new Spr(10, 12);
            int m = C("#3a3236"), h = C("#6a5e60");
            s.r(4, 5, 2, 6, m);
            s.r(2, 10, 6, 2, m);
            s.e(5, 4, 4.6, 2.2, m);
            s.r(1, 2, 8, 1, h);
            s.r(2, 3, 6, 1, C("#ff8a2a"));
            return s.img("#080606");
        });
    }

    static BufferedImage sconce() {
        return get("sconce", () -> {
            Spr s = new Spr(6, 9);
            int m = C("#3a3236"), h = C("#7a6e70");
            s.r(2, 3, 2, 6, m);
            s.r(0, 2, 6, 2, h);
            s.r(1, 1, 4, 1, C("#5a3a20"));
            return s.img("#080606");
        });
    }

    static BufferedImage jelly(int col) {
        return get("jelly" + col, () -> {
            Spr s = new Spr(9, 10);
            s.e(4.5, 3.5, 4, 3.4, Util.mix(col, 0xFFFFFFFF, .25));
            s.e(4.5, 3.2, 2.6, 2, Util.mix(col, 0xFFFFFFFF, .65));
            for (int x = 1; x < 9; x += 2) {
                s.ln(x, 6, x + (x % 4 == 1 ? 1 : -1), 9, col);
            }
            return s.img(null);
        });
    }
}
