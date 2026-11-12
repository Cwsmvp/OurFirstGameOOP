package map;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * What a TNT barrel does when it goes off, in the theme of its level. A barrel's kind is fixed when the level is built
 * (see {@link #variant}) and shows on its lid, so the player can tell before shooting.
 * <ul>
 * <li>BLAST: the plain explosion with a shock wave. Only this one (and the eruption) pushes the player back. On level 1
 * the bats fly out and then the Count himself rises where the barrel stood: his red eyes sweep a beam about 4 tiles
 * long once round him. Level 2 has plain green ones too; on level 4 the shock wave is toxic.</li>
 * <li>level 1 PUMPKIN: five grinning pumpkins hop out, land, blink and go off one after the other.</li>
 * <li>level 2 FLOWER: a red man-eating flower rears up, bites the ground around it, then lunges at the player. Its bite slows.</li>
 * <li>level 2 VINES: thorny creepers shoot out over the floor and slow whoever walks through them.</li>
 * <li>level 3 KRAKEN: an octopus comes up and slams its arms down twice; the strips it will hit glow red first. Whoever is
 * under an arm is stunned for half a second.</li>
 * <li>level 3 TRIDENT: the sea god's trident drops from above and throws lightning along the red lines. Whoever is in
 * the lightning has it jump round the body, then is stunned for 0.6 s.</li>
 * <li>level 4 POTIONS: three green bottles fly out; each one bursts into a puddle and three smaller drops of another colour.</li>
 * <li>level 5 ERUPT: the blast throws lava onto 10 random tiles up to 3 tiles away.</li>
 * </ul>
 * Everything a hazard touches goes through {@link GameMap#strike}: other barrels inside go off too (chain reaction),
 * and the player and monsters are only reached through {@link MapHooks}.
 */
final class BarrelFx {
    static final int BLAST = 0, PUMPKIN = 1, FLOWER = 2, VINES = 3, KRAKEN = 4, TRIDENT = 5, POTIONS = 6, ERUPT = 7;
    private static final double T = Level.T, TAU = Math.PI * 2;
    private static final int WARN = 0xFFFF2A2A;

    /** the kind of blast this barrel holds (from the random number the level gave it) */
    static int variant(int li, Prop p) {
        int v = p.pv;
        switch (li) {
            case 0: return v % 2 == 0 ? BLAST : PUMPKIN;
            case 1: return v % 3 == 0 ? FLOWER : v % 3 == 1 ? VINES : BLAST;
            case 2: return v < 2 ? KRAKEN : v < 4 ? TRIDENT : BLAST;
            case 3: return v < 3 ? POTIONS : BLAST;
            default: return ERUPT;
        }
    }

    /** a blast with a shock wave: it pushes the player away from the barrel */
    static boolean shock(int v) {
        return v == BLAST || v == ERUPT;
    }

    private abstract class Ev {
        double x, y, t;
        boolean done;

        abstract void update(double dt);

        /** on the floor, under the props: warning zones, puddles, creepers */
        void under(MapRenderer M, double time) {
        }

        /** above the props */
        void over(MapRenderer M, double time) {
        }

        void glows(List<double[]> out) {
        }

        void lights(List<double[]> out) {
        }
    }

    private final Level L;
    private final GameMap gm;
    private final Random rnd = new Random();
    private final List<Ev> evs = new ArrayList<>();

    BarrelFx(Level L, GameMap gm) {
        this.L = L;
        this.gm = gm;
    }

    /** level 1: the Count rises where a bat barrel went off (not if he is already rising a step away) */
    void dracula(double x, double y) {
        for (Ev e : evs) {
            if (e instanceof Dracula && Math.hypot(e.x - x, e.y - y) < 90 && e.t < Dracula.RISE0 + Dracula.RISE + Dracula.WARNT) {
                return;
            }
        }
        evs.add(new Dracula(x, y));
    }

    /** the barrel at (x, y) went off */
    void start(int v, double x, double y) {
        Ev e = v == PUMPKIN ? new Pumpkins(x, y) : v == FLOWER ? new Flower(x, y) : v == VINES ? new Vines(x, y) : v == KRAKEN ? new Kraken(x, y)
                : v == TRIDENT ? new Trident(x, y) : v == POTIONS ? new Potions(x, y) : v == ERUPT ? new Erupt(x, y) : null;
        if (e != null) {
            evs.add(e);
        }
    }

    void update(double dt) {
        if (evs.isEmpty()) {
            return;
        }
        for (Ev e : new ArrayList<>(evs)) {
            e.t += dt;
            e.update(dt);
        }
        evs.removeIf(e -> e.done);
    }

    void drawUnder(MapRenderer M, double time) {
        for (Ev e : evs) {
            e.under(M, time);
        }
        M.bA(1);
    }

    void drawOver(MapRenderer M, double time) {
        for (Ev e : evs) {
            e.over(M, time);
        }
        M.bA(1);
    }

    void glows(List<double[]> out) {
        for (Ev e : evs) {
            e.glows(out);
        }
    }

    void lights(List<double[]> out) {
        for (Ev e : evs) {
            e.lights(out);
        }
    }

    // ------------------------------------------------------------------ helpers

    private double rr(double a, double b) {
        return a + rnd.nextDouble() * (b - a);
    }

    private boolean floor(double x, double y) {
        return L.tileAt((int) Math.floor(x / T), (int) Math.floor(y / T)) == Level.FLOOR;
    }

    /** how far a thing can go from (x, y) at this angle before it meets a wall (at most d) */
    private double reach(double x, double y, double a, double d) {
        double c = Math.cos(a), s = Math.sin(a), ok = 0;
        for (double q = 6; q <= d; q += 6) {
            if (!floor(x + c * q, y + s * q) || !floor(x + c * (q + 6), y + s * (q + 6))) {
                break;
            }
            ok = q;
        }
        return ok;
    }

    /** a free landing spot near (x, y) at this angle and distance: pulled in until nothing solid is there */
    private double[] land(double x, double y, double a, double d) {
        double c = Math.cos(a), s = Math.sin(a);
        d = Math.min(d, reach(x, y, a, d));
        for (; d > 10; d -= 8) {
            if (!gm.solidMap(x + c * d, y + s * d, 7)) {
                break;
            }
        }
        return new double[]{x + c * d, y + s * d};
    }

    private static double ez(double u) {
        u = Math.max(0, Math.min(1, u));
        return 1 - (1 - u) * (1 - u);
    }

    private static double blink(double t, double rate) {
        return .5 + .5 * Math.sin(t * rate);
    }

    /** a red warning disc on the floor */
    private static void warnDisc(MapRenderer M, double x, double y, double r, double t, double rate) {
        double b = blink(t, rate);
        M.bA(1);
        M.disc(x, y, r, Util.a(WARN, .13 + .15 * b));
        M.ring(x, y, r, .45 + .4 * b, WARN);
    }

    /** a red warning strip from (x0, y0) to (x1, y1), hw wide on each side */
    private static void warnStrip(MapRenderer M, double x0, double y0, double x1, double y1, double hw, double t, double rate) {
        double dx = x1 - x0, dy = y1 - y0, d = Math.hypot(dx, dy);
        if (d < 2) {
            return;
        }
        double nx = -dy / d * hw, ny = dx / d * hw, b = blink(t, rate);
        M.bA(1);
        M.poly(new double[]{x0 + nx, x1 + nx, x1 - nx, x0 - nx}, new double[]{y0 + ny, y1 + ny, y1 - ny, y0 - ny}, Util.a(WARN, .16 + .2 * b));
        M.disc(x1, y1, hw, Util.a(WARN, .16 + .2 * b));
    }

    private static final Map<String, BufferedImage> SPR = new HashMap<>();

    private static BufferedImage rot90(BufferedImage s) {
        BufferedImage o = new BufferedImage(s.getHeight(), s.getWidth(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < s.getHeight(); y++) {
            for (int x = 0; x < s.getWidth(); x++) {
                o.setRGB(s.getHeight() - 1 - y, x, s.getRGB(x, y));
            }
        }
        return o;
    }

    // ================================================================== level 1: the Count

    private static final String[] COUNT = {
        "........hhhhhh........",
        ".......hhhhhhhh.......",
        "......hhhhhhhhhh......",
        "...k..hhshhhhshh..k...",
        "...kk.hssshhsssh.kk...",
        "..krk.sseesseess.krk..",
        "..krk.ssssssssss.krk..",
        "..krrk.sswsswsS.krrk..",
        "..krrk..ssssSS..krrk..",
        "..krRrk.wwwwww.krRrk..",
        "..kkrRkkwwggwwkkRrkk..",
        ".kkkkkkkkwwwwkkkkkkkk.",
        ".kKkkkkkkkwwkkkkkkkKk.",
        ".kKkkkkkkkkkkkkkkkkKk.",
        "kkKkkkkkrkkkkrkkkkkKkk",
        "kKkkkkkkrkkkkrkkkkkkKk",
        "kKkkkkkrrkkkkrrkkkkkKk",
        "kKkkkkkrRkkkkRrkkkkkKk",
        "kKkkkkrrRkkkkRrrkkkkKk",
        "kKkkkkrRRkkkkRRrkkkkKk",
        "kkKkkrrRkkkkkkRrrkkKkk",
        "kkKkkrRRkkkkkkRRrkkKkk",
        ".kKkrrRkkkkkkkkRrrkKk.",
        ".kkkrRRkkkkkkkkRRrkkk.",
        "..kkrRkkkkkkkkkkRrkk..",
        "..kkkkkkkkkkkkkkkkkk..",
        "...kk.kkk.kk.kkk.kk..."};

    /** the Count: black cloak lined with red, high collar, pale face. glow: eyes lit */
    static BufferedImage count(boolean glow) {
        return SPR.computeIfAbsent("count" + glow, k -> XBarrel.rows(COUNT, XBarrel.pal("h", "#0c0810", "k", "#1a1222", "K", "#342a44", "r", "#8a1424", "R", "#d8303c", "s", "#dcd4c4", "S", "#a8a090",
                "e", glow ? "#ff2a1a" : "#7a1010", "w", "#f4f0e4", "g", "#e0b040"), "#050308"));
    }

    private final class Dracula extends Ev {
        static final double RISE0 = .55, RISE = .4, WARNT = .65, SWEEP = 1.7, GONE = .55, LEN = 128, HW = 8;
        /** the rings along the beam where it strikes monsters and props: each ring is struck again only when the beam has moved on by one disc */
        final double[] ringD = {22, 48, 76, 104, 124}, ringA = new double[5];
        final double a0, dir;
        double swept, hurtCd, emb;
        boolean laughed, humming;

        Dracula(double x, double y) {
            this.x = x;
            this.y = y;
            // the beam starts well away from where the player stands and comes round
            a0 = Math.atan2(gm.playerY() - y, gm.playerX() - x) + (rnd.nextBoolean() ? 2.3 : -2.3);
            dir = rnd.nextBoolean() ? 1 : -1;
        }

        private double t0() {
            return RISE0 + RISE + WARNT;
        }

        private double ang() {
            return a0 + dir * swept;
        }

        @Override
        void update(double dt) {
            if (t >= RISE0 && !laughed) {
                laughed = true;
                gm.snd("dracula", x, y);
                gm.burst(x, y - 10, new String[]{"#2a2034", "#4a3e58", "#8a1424"}, 10, 120, .5);
            }
            if (t >= t0() && swept < TAU) {
                if (!humming) {
                    humming = true;
                    gm.snd("laser", x, y);
                }
                double step = TAU / SWEEP * dt;
                for (double q = 0; q < step; q += .04) { // in small steps, so nothing between two frames is skipped
                    swept = Math.min(TAU, swept + Math.min(.04, step - q));
                    double a = ang(), c = Math.cos(a), s = Math.sin(a), len = beam(a);
                    if (hurtCd <= 0 && gm.beamOnPlayer(x + c * 10, y + s * 10, x + c * len, y + s * len, HW, 1, "laser")) {
                        hurtCd = .7;
                    }
                    for (int j = 0; j < ringD.length; j++) {
                        if (swept - ringA[j] >= 26 / ringD[j] && ringD[j] <= len + 6) {
                            ringA[j] = swept;
                            gm.strike(x + c * ringD[j], y + s * ringD[j], 13, 0, 1, "laser");
                        }
                    }
                }
                hurtCd -= dt;
                emb -= dt;
                if (emb <= 0) { // the floor smoulders where the beam ends
                    emb = .03;
                    double a = ang(), len = beam(a);
                    gm.burst(x + Math.cos(a) * len, y + Math.sin(a) * len, new String[]{"#ff5a2a", "#ffb040", "#ff2a1a"}, 1, 70, .4);
                }
            }
            done = t > t0() + SWEEP + GONE;
        }

        /** how far the beam gets at this angle before a wall stops it */
        private double beam(double a) {
            return Math.max(12, reach(x, y, a, LEN));
        }

        private double shown() {
            double end = t0() + SWEEP;
            return t < RISE0 ? 0 : t < RISE0 + RISE ? ez((t - RISE0) / RISE) : t < end + .1 ? 1 : Math.max(0, 1 - (t - end - .1) / (GONE - .15));
        }

        @Override
        void under(MapRenderer M, double time) {
            if (t >= RISE0 + RISE * .5 && t < t0()) { // the ring he is about to sweep blinks red
                double rate = t > t0() - .3 ? 36 : 16, b = blink(t, rate);
                M.bA(1);
                for (int i = 0; i < 40; i++) {
                    double a = i / 40.0 * TAU, len = beam(a);
                    if (i % 2 == 0) {
                        M.hLine(x + Math.cos(a) * 14, y + Math.sin(a) * 14, x + Math.cos(a) * len, y + Math.sin(a) * len, 3, "#ff2a2a", .07 + .1 * b);
                    }
                    M.bR(x + Math.cos(a) * len - 2, y + Math.sin(a) * len - 2, 2, 2, Util.a(WARN, .45 + .4 * b));
                }
            }
            if (t >= t0() && swept < TAU) { // the strip of floor under the beam: this is where it burns
                double a = ang(), len = beam(a), c = Math.cos(a), s = Math.sin(a);
                M.hLine(x + c * 8, y + s * 8, x + c * len, y + s * len, HW * 2, "#ff2010", .2);
                M.hLine(x + c * 8, y + s * 8, x + c * len, y + s * len, 4, "#ff6a30", .4);
                for (int i = 1; i < 9; i++) { // and its afterglow just behind
                    double b = a - dir * i * .05, lb = beam(b);
                    M.hLine(x + Math.cos(b) * 10, y + Math.sin(b) * 10, x + Math.cos(b) * lb, y + Math.sin(b) * lb, 3, "#ff2010", .16 * (1 - i / 9.0));
                }
            }
            double sh = shown();
            if (sh > 0) {
                M.bA(.35 * sh);
                M.bSp(x - 16, x + 16, y + 12, 0xFF000000);
                M.bSp(x - 12, x + 12, y + 14, 0xFF000000);
                M.bA(1);
            }
        }

        @Override
        void over(MapRenderer M, double time) {
            double sh = shown();
            if (sh <= 0) {
                return;
            }
            boolean firing = t >= t0() && swept < TAU, warn = t >= RISE0 + RISE && t < t0();
            boolean glow = firing || (warn && blink(t, 22) > .4);
            double bob = Math.sin(time * 3) * 1.2, by = y + 14 + (1 - sh) * 10 + bob;
            if (t < RISE0 + RISE) { // he comes up out of a twist of smoke
                for (int i = 0; i < 6; i++) {
                    double u = ((t - RISE0) / RISE + i / 6.0) % 1, a = i * 1.7 + t * 6;
                    M.bA(.5 * (1 - u));
                    M.xDisc(x + Math.cos(a) * 10 * (1 - u), y - u * 44, 7 - u * 3, 1, Util.c(i % 2 == 0 ? "#2a2034" : "#4a3e58"), i);
                }
                M.bA(1);
            }
            M.dS(count(glow), x, by, .5, 1, sh, false);
            // his eyes are in row 5 of the picture (27 rows, drawn 2 map units a pixel, outline included)
            double ey = by - (COUNT.length + 1 - 5) * 2 + 1, exL = x - 5, exR = x + 3;
            if (firing) {
                double a = ang(), len = beam(a), tx = x + Math.cos(a) * len, ty = y + Math.sin(a) * len - 22;
                int fl = (int) Math.floor(t * 30) & 1;
                for (double ex : new double[]{exL, exR}) {
                    M.hLine(ex + 2, ey, tx, ty, 6, "#ff1a10", .3);
                    M.hLine(ex + 2, ey, tx, ty, 2.6 + fl, "#ff3a20", .95);
                    M.hLine(ex + 2, ey, tx, ty, 1.2, "#ffe0d0", 1);
                }
                M.bR(tx - 3, ty - 3, 3, 3, fl == 0 ? "#fff0e0" : "#ffb040"); // where it ends: a hot spot and sparks
                for (int i = 0; i < 4; i++) {
                    long q = Util.hash((int) (t * 40) + i, i * 7 + 1);
                    M.bR(tx + (q % 13) - 6, ty + ((q >> 5) % 13) - 6, 1, 1, i % 2 == 0 ? "#ffd060" : "#ff5a2a");
                }
            } else if (warn) { // his eyes flare up before he fires
                double b = blink(t, 22);
                M.bA(.5 * b);
                M.bR(exL - 2, ey - 2, 4, 3, "#ff2a1a");
                M.bR(exR - 2, ey - 2, 4, 3, "#ff2a1a");
                M.bA(1);
            }
            if (t > t0() + SWEEP + .1) { // he goes as he came: bats and smoke
                double u = (t - t0() - SWEEP - .1) / (GONE - .1);
                for (int i = 0; i < 5; i++) {
                    double a = i * 1.257 + .4, d = u * 54;
                    M.dS(XBarrel.sprXBatFly(((int) (t * 14) + i) & 1), x + Math.cos(a) * d, y - 24 + Math.sin(a) * d * .6 - u * 20, .5, .5, 1 - u * .6, false);
                }
            }
        }

        @Override
        void glows(List<double[]> out) {
            double sh = shown();
            if (sh <= 0) {
                return;
            }
            out.add(new double[]{x, y - 36, 26, 0xFF2A1A, .35 * sh});
            if (t >= t0() && swept < TAU) {
                double a = ang(), len = beam(a);
                for (double d = 24; d <= len; d += 26) {
                    out.add(new double[]{x + Math.cos(a) * d, y + Math.sin(a) * d - 10, 30, 0xFF3A20, .4});
                }
            }
        }

        @Override
        void lights(List<double[]> out) {
            if (t >= t0() && swept < TAU) {
                double a = ang(), len = beam(a);
                out.add(new double[]{x + Math.cos(a) * len * .6, y + Math.sin(a) * len * .6, 60, .6});
            }
        }
    }

    // ================================================================== level 1: pumpkins

    /** f: 0 the face, 1 the face lit up, 2 turned away */
    static BufferedImage pumpkin(int f) {
        return SPR.computeIfAbsent("pk" + f, k -> {
            Spr s = new Spr(13, 12);
            s.e(6.5, 7.5, 6.2, 4.4, "#e8781e");
            s.e(6.5, 7.5, 3.2, 4.4, "#f48e2c");
            for (int y = 3; y < 12; y++) {
                for (int x : new int[]{3, 9}) {
                    if (s.g(x, y) != 0) {
                        s.p(x, y, "#b8520e");
                    }
                }
            }
            s.p(4, 4, "#ffb858");
            s.p(5, 4, "#ffb858");
            s.r(6, 1, 2, 3, "#4a7a2a");
            s.p(5, 1, "#6aa03a");
            if (f < 2) {
                String c = f == 1 ? "#fffbd0" : "#ffd040";
                for (int[] q : new int[][]{{3, 7}, {4, 7}, {4, 6}, {8, 6}, {8, 7}, {9, 7}, {6, 8}, {3, 9}, {4, 10}, {5, 9}, {6, 10}, {7, 9}, {8, 10}, {9, 9}}) {
                    s.p(q[0], q[1], c);
                }
            }
            return s.img("#2a1206");
        });
    }

    private final class Pumpkins extends Ev {
        final int n = 5;
        final double[] tx = new double[n], ty = new double[n], fl = new double[n], fuse = new double[n], ph = new double[n];
        final int[] st = new int[n];

        Pumpkins(double x, double y) {
            this.x = x;
            this.y = y;
            double a0 = rr(0, TAU);
            for (int i = 0; i < n; i++) {
                double a = a0 + i * TAU / n + rr(-.3, .3);
                double[] p = land(x, y, a, rr(46, 86));
                tx[i] = p[0];
                ty[i] = p[1];
                fl[i] = .42 + Math.hypot(p[0] - x, p[1] - y) / 230;
                fuse[i] = .6 + ((i * 3) % n) * .14;
                ph[i] = rr(0, 6);
            }
        }

        @Override
        void update(double dt) {
            boolean all = true;
            for (int i = 0; i < n; i++) {
                if (st[i] == 0 && t >= fl[i]) {
                    st[i] = 1;
                    gm.burst(tx[i], ty[i], new String[]{"#6a5a4a", "#8a7a66"}, 3, 60, .3);
                }
                if (st[i] == 1 && t >= fl[i] + fuse[i]) {
                    st[i] = 2;
                    gm.R().xb.boomMini(tx[i], ty[i], gm.timeMap(), 0, .55, false);
                    gm.snd("pop", tx[i], ty[i]);
                    gm.burst(tx[i], ty[i] - 4, new String[]{"#e8781e", "#f48e2c", "#b8520e", "#ffd040"}, 9, 190, .7);
                    gm.strike(tx[i], ty[i], 30, 1, 1, "pumpkin");
                    gm.addShake(.2);
                }
                all &= st[i] == 2;
            }
            done = all;
        }

        @Override
        void under(MapRenderer M, double time) {
            for (int i = 0; i < n; i++) {
                if (st[i] == 2) {
                    continue;
                }
                double left = fl[i] + fuse[i] - t;
                warnDisc(M, tx[i], ty[i], 30, t, left < .35 ? 34 : 16);
            }
        }

        @Override
        void over(MapRenderer M, double time) {
            for (int i = 0; i < n; i++) {
                if (st[i] == 2) {
                    continue;
                }
                if (st[i] == 0) {
                    double u = t / fl[i], px = x + (tx[i] - x) * u, py = y + (ty[i] - y) * u, z = Math.sin(u * Math.PI) * 40 + 10 * (1 - u);
                    M.hRa(px - 6, py - 2, 12, 4, "#000000", .28);
                    int f = (int) Math.floor(t * 9 + ph[i]) % 3;
                    M.dS(pumpkin(f == 1 ? 2 : 0), px, py - z + 6, .5, 1, 1, f == 2);
                } else {
                    double left = fl[i] + fuse[i] - t, hop = Math.abs(Math.sin((t - fl[i]) * 13)) * (left < .3 ? 5 : 2.5);
                    boolean lit = Math.sin(t * (left < .3 ? 40 : 18)) > 0;
                    M.hRa(tx[i] - 6, ty[i] + 3, 12, 4, "#000000", .3);
                    M.dS(pumpkin(lit ? 1 : 0), tx[i], ty[i] + 6 - hop, .5, 1, 1, false);
                }
            }
        }

        @Override
        void glows(List<double[]> out) {
            for (int i = 0; i < n; i++) {
                if (st[i] == 1) {
                    out.add(new double[]{tx[i], ty[i] - 4, 26, 0xFF9A30, .3 + .2 * blink(t, 20)});
                }
            }
        }
    }

    // ================================================================== level 2: the man-eating flower

    /** the flower's head, jaws open 0..3 */
    static BufferedImage maw(int o) {
        return SPR.computeIfAbsent("maw" + o, k -> {
            Spr s = new Spr(28, 28);
            int gap = o * 3;
            double uy = 12 - gap / 2.0, ly = 14 + gap / 2.0;
            if (o > 0) { // the throat between the jaws
                s.e(14, 13, 9, gap / 2.0 + 2.5, "#3a0612");
                s.e(14, 14 + gap / 4.0, 4, 1.6 + o * .5, "#ff6a8a");
            }
            for (int y = 0; y < 28; y++) {
                for (int x = 0; x < 28; x++) {
                    double dx = (x + .5 - 14) / 11.5, du = (y + .5 - uy) / 9.5, dl = (y + .5 - ly) / 7.5, dxl = (x + .5 - 14) / 10.5;
                    if (y + .5 <= uy && dx * dx + du * du <= 1) { // upper jaw: a red dome with pale spots
                        boolean rim = y + 1.5 > uy;
                        long h = Util.hash(x / 3 + 5, y / 3);
                        s.p(x, y, rim ? "#f2525c" : h % 5 == 0 ? "#f0b0b4" : du < -.6 ? "#e03a44" : "#c8202c");
                    } else if (y + .5 >= ly && dxl * dxl + dl * dl <= 1) { // lower jaw
                        boolean rim = y - .5 < ly;
                        s.p(x, y, rim ? "#e04650" : dl > .6 ? "#7a0e18" : "#a81824");
                    }
                }
            }
            if (o > 0) { // teeth
                for (int x = 5; x <= 22; x += 3) {
                    int yu = (int) Math.floor(uy), yl = (int) Math.ceil(ly) - 1;
                    s.p(x, yu, "#fffbe8");
                    s.p(x, yu + 1, "#fffbe8");
                    if (o > 1) {
                        s.p(x, yu + 2, "#e8dcc0");
                    }
                    if (x + 1 <= 21) {
                        s.p(x + 1, yl, "#fffbe8");
                        s.p(x + 1, yl - 1, "#fffbe8");
                    }
                }
            }
            for (int x = 8; x <= 19; x++) { // sepals under the head
                if (x % 4 < 2) {
                    s.p(x, (int) Math.ceil(ly) + 7, "#3a7a2a");
                }
            }
            return s.img("#2a060a");
        });
    }

    private final class Flower extends Ev {
        double txx, tyy, hx, hy, hz, open, wilt;
        int bites;
        boolean aimed;
        final double sd = rr(0, 9);

        Flower(double x, double y) {
            this.x = x;
            this.y = y;
            hx = x;
            hy = y;
            txx = x;
            tyy = y;
        }

        private void bite(double bx, double by, double r) {
            gm.snd("chomp", bx, by);
            gm.strike(bx, by, r, 1, 2, "maneater");
            gm.slowTouch(bx, by, r, 2.2, "maneater");
            gm.addShake(.22);
            gm.burst(bx, by - 4, new String[]{"#c8202c", "#f0b0b4", "#3a7a2a", "#5ab03a"}, 10, 170, .6);
        }

        @Override
        void update(double dt) {
            if (t < .35) { // the bud shoots up
                hz = 44 * ez(t / .35);
                open = 0;
            } else if (t < 1) { // it rears back with its jaws wide over the spot it will bite
                hz = 44 + Math.sin(t * 9) * 2;
                open = ez((t - .35) / .35);
            } else if (t < 1.1) { // snap
                hz = 44 - 34 * ((t - 1) / .1);
                open = 1 - (t - 1) / .1;
                if (bites == 0) {
                    bites = 1;
                    bite(x, y, 50);
                }
            } else if (t < 1.3) {
                hz = 10 + 30 * ez((t - 1.1) / .2);
                open = 0;
            } else if (t < 1.9) { // it turns to the player and opens again
                if (!aimed) {
                    aimed = true;
                    double dx = gm.playerX() - x, dy = gm.playerY() - y, d = Math.hypot(dx, dy), a = d < 120 && d > 1 ? Math.atan2(dy, dx) : rr(0, TAU);
                    double r = Math.min(Math.min(d < 120 ? d : 60, 66), reach(x, y, a, 66));
                    txx = x + Math.cos(a) * r;
                    tyy = y + Math.sin(a) * r;
                }
                double u = (t - 1.3) / .6;
                hx = x - (txx - x) * .18 * ez(u * 2);
                hy = y - (tyy - y) * .18 * ez(u * 2);
                hz = 40 + 8 * ez(u * 2) + Math.sin(t * 11) * 1.5;
                open = ez(u * 1.6);
            } else if (t < 2) { // the lunge
                double u = (t - 1.9) / .1;
                hx = x + (txx - x) * u;
                hy = y + (tyy - y) * u;
                hz = 48 - 38 * u;
                open = 1 - u;
                if (bites == 1 && u > .8) {
                    bites = 2;
                    bite(txx, tyy, 32);
                }
            } else if (t < 2.35) {
                hx = txx;
                hy = tyy;
                hz = 10 + Math.sin((t - 2) * 30) * 1.5;
                open = 0;
            } else { // it wilts back into the floor
                wilt = Math.min(1, (t - 2.35) / .6);
                hx = txx + (x - txx) * wilt;
                hy = tyy + (y - tyy) * wilt;
                hz = 10 * (1 - wilt);
                open = 0;
                done = wilt >= 1;
            }
        }

        @Override
        void under(MapRenderer M, double time) {
            if (t > .3 && t < 1) {
                warnDisc(M, x, y, 50, t, t > .7 ? 34 : 16);
            } else if (t >= 1.3 && t < 1.9) {
                warnDisc(M, txx, tyy, 32, t, t > 1.65 ? 34 : 16);
            }
            // torn roots and leaves around the foot
            M.bA(1 - wilt);
            for (int i = 0; i < 7; i++) {
                double a = i * .9 + sd, r = 6 + (i % 3) * 4;
                M.bR(x + Math.cos(a) * r - 2, y + Math.sin(a) * r * .6 + 2, 2, 1, i % 2 == 0 ? "#3a7a2a" : "#5ab03a");
            }
        }

        @Override
        void over(MapRenderer M, double time) {
            double al = 1 - wilt * .9;
            M.bA(al);
            // the stem: a thick curve from the foot to the head
            double cx = (x + hx) / 2, cy = (y + hy) / 2 - hz * .9 - 10 * (1 - wilt);
            int n = 16;
            for (int pass = 0; pass < 2; pass++) { // the dark edge first, then the green body with a pale stripe
                for (int i = 0; i <= n; i++) {
                    double u = i / (double) n, a = (1 - u) * (1 - u), b = 2 * u * (1 - u), c = u * u;
                    double sx = a * x + b * cx + c * hx, sy = a * (y + 4) + b * cy + c * (hy - hz);
                    double r = 5.6 - u * 1.8;
                    if (pass == 0) {
                        M.xDisc(sx, sy, r + 2, 1, Util.c("#0c200e"), i);
                        continue;
                    }
                    M.xDisc(sx, sy, r, 1, Util.c(i % 3 == 0 ? "#2f7a26" : "#4aa234"), i + 7);
                    M.bR(sx - r * .5, sy - r * .4, 1, 1, "#a8e060");
                    if (i % 4 == 2) { // a thorn
                        M.bR(sx + (i % 8 == 2 ? r + 1 : -r - 3), sy - 1, 1, 1, "#f0f4c0");
                    }
                }
            }
            // two leaves at the foot
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                for (int q = 0; q < 6; q++) {
                    M.bR(x + sgn * (3 + q * 2) - 1, y + 2 - Math.min(q, 5 - q) * 2, 2, 2 + Math.min(q, 5 - q), q % 2 == 0 ? "#3a7a2a" : "#5ab03a");
                }
            }
            int o = (int) Math.round(Math.max(0, Math.min(1, open)) * 3);
            M.dS(maw(o), hx, hy - hz + 12, .5, 1, al, txx < x - 2);
            if (open > .6 && t < 2) { // drool
                M.bR(hx - 4, hy - hz + 2 + ((t * 30) % 8), 1, 2, "#e8f8c0");
            }
            M.bA(1);
        }

        @Override
        void glows(List<double[]> out) {
            out.add(new double[]{hx, hy - hz, 36, 0xFF4050, .22 * (1 - wilt)});
        }
    }

    // ================================================================== level 2: thorny creepers

    private final class Vines extends Ev {
        final List<double[][]> vs = new ArrayList<>();
        final int[] shown;
        static final double GROW = .45, STAY = 4.4, FADE = .6;

        Vines(double x, double y) {
            this.x = x;
            this.y = y;
            int n = 6;
            double a0 = rr(0, TAU);
            for (int i = 0; i < n; i++) {
                double a = a0 + i * TAU / n + rr(-.25, .25), px = x, py = y, len = rr(78, 104);
                List<double[]> pts = new ArrayList<>();
                pts.add(new double[]{px, py});
                for (double d = 0; d < len; d += 8) {
                    a += rr(-.32, .32);
                    double nx = px + Math.cos(a) * 8, ny = py + Math.sin(a) * 8;
                    if (!floor(nx, ny) || !floor(nx + Math.cos(a) * 5, ny + Math.sin(a) * 5)) {
                        break;
                    }
                    px = nx;
                    py = ny;
                    pts.add(new double[]{px, py});
                }
                vs.add(pts.toArray(new double[0][]));
            }
            shown = new int[n];
        }

        @Override
        void update(double dt) {
            double g = Math.min(1, t / GROW);
            for (int i = 0; i < vs.size(); i++) {
                double[][] p = vs.get(i);
                int upto = (int) Math.floor(g * (p.length - 1));
                for (; shown[i] < upto; shown[i]++) { // the tip whips past: barrels in its way go off, small things break
                    double[] q = p[shown[i] + 1];
                    gm.strike(q[0], q[1], 9, 0, 0, "thorn");
                }
                if (t < STAY) {
                    for (int k = 1; k <= shown[i]; k += 2) {
                        if (gm.slowTouch(p[k][0], p[k][1], 10, 1.2, "thorn")) {
                            break;
                        }
                    }
                }
            }
            done = t > STAY + FADE;
        }

        @Override
        void under(MapRenderer M, double time) {
            double al = t < STAY ? 1 : Math.max(0, 1 - (t - STAY) / FADE);
            M.bA(al);
            boolean dry = t > STAY;
            int dk = Util.c(dry ? "#3a3220" : "#1c3a1a"), md = Util.c(dry ? "#6a5a34" : "#3a7a2a"), lt = Util.c(dry ? "#8a7a4a" : "#62b03c");
            for (int i = 0; i < vs.size(); i++) {
                double[][] p = vs.get(i);
                for (int k = 0; k < shown[i] && k + 1 < p.length; k++) {
                    double[] a = p[k], b = p[k + 1];
                    boolean thin = k > p.length - 4;
                    M.bLine(a[0], a[1] + 2, b[0], b[1] + 2, dk);
                    if (!thin) {
                        M.bLine(a[0] + 2, a[1] + 2, b[0] + 2, b[1] + 2, dk);
                        M.bLine(a[0], a[1] - 2, b[0], b[1] - 2, dk);
                    }
                    M.bLine(a[0], a[1], b[0], b[1], md);
                    if (k % 2 == 0) {
                        M.bR(a[0], a[1], 1, 1, lt);
                    }
                    // thorns sticking out to both sides, pale at the tip
                    double dx = b[0] - a[0], dy = b[1] - a[1], d = Math.hypot(dx, dy), nx = -dy / d, ny = dx / d, sgn = k % 2 == 0 ? 1 : -1;
                    M.bR(b[0] + nx * 4 * sgn, b[1] + ny * 4 * sgn, 1, 1, "#8a9a5a");
                    M.bR(b[0] + nx * 6 * sgn, b[1] + ny * 6 * sgn, 1, 1, dry ? "#c8c0a0" : "#e8f0c0");
                    if (k % 3 == 1) { // a small leaf, or a red bud now and then
                        boolean bud = (k + i) % 6 == 1;
                        M.bR(b[0] - nx * 5 * sgn - 1, b[1] - ny * 5 * sgn - 1, 2, 2, bud && !dry ? "#d8303c" : dry ? "#6a5a34" : "#4a9632");
                    }
                }
                if (shown[i] > 0 && shown[i] < p.length - 1) { // the growing tip
                    double[] q = p[shown[i]];
                    M.bR(q[0] - 1, q[1] - 1, 2, 2, "#a8e060");
                }
            }
            M.bA(1);
        }
    }

    // ================================================================== level 3: the octopus

    static BufferedImage octoHead(int f) {
        return SPR.computeIfAbsent("oct" + f, k -> {
            Spr s = new Spr(26, 19);
            s.e(13, 9.5, 11.5, 8.5, "#7a2f8e");
            s.e(12, 6.5, 8, 4.5, "#a04cb4");
            s.e(9.5, 4.5, 3, 1.6, "#c880d8");
            for (int i = 0; i < 6; i++) { // a ragged skirt
                s.r(2 + i * 4, 15, 3, 2 + (i % 2), "#5e2070");
            }
            for (int[] q : new int[][]{{17, 4}, {20, 8}, {5, 11}, {15, 2}}) {
                s.p(q[0], q[1], "#d8a0e8");
            }
            for (int ex : new int[]{7, 16}) { // angry yellow eyes
                s.r(ex, 9, 4, 4, "#ffe060");
                s.r(ex + (f == 1 ? 2 : 1), 10, 2, 3, "#201020");
                s.p(ex, 9, "#fffbd0");
            }
            s.ln(6, 7, 10, 8.5, "#3a0e4a");
            s.ln(20, 7, 16, 8.5, "#3a0e4a");
            return s.img("#1a0822");
        });
    }

    private final class Kraken extends Ev {
        final int n = 5;
        final double[] ang = new double[n], len = new double[n];
        int round = -1;
        boolean slammed;
        final double a0 = rr(0, TAU);
        static final double RISE = .3, WARNT = .75, ROUND = 1.45, HW = 12;

        Kraken(double x, double y) {
            this.x = x;
            this.y = y;
            aim(0);
        }

        private void aim(int r) {
            for (int i = 0; i < n; i++) {
                ang[i] = a0 + (i + r * .5) * TAU / n + rr(-.12, .12);
                len[i] = Math.max(34, reach(x, y, ang[i], 92));
            }
        }

        /** time inside the current round, or -1 before the first and after the last */
        private double tau() {
            double q = t - RISE;
            return q < 0 || q >= ROUND * 2 ? -1 : q % ROUND;
        }

        @Override
        void update(double dt) {
            double q = t - RISE;
            if (q >= 0 && q < ROUND * 2) {
                int r = (int) Math.floor(q / ROUND);
                if (r != round) {
                    round = r;
                    slammed = false;
                    aim(r);
                }
                if (!slammed && q % ROUND >= WARNT) {
                    slammed = true;
                    boolean hit = gm.strike(x, y, 16, 1, 2, "kraken"); // the body, then each arm from where it leaves the body
                    for (int i = 0; i < n; i++) {
                        double c = Math.cos(ang[i]), sn = Math.sin(ang[i]), ex = x + c * len[i], ey = y + sn * len[i];
                        hit |= gm.strikeLine(x + c * 26, y + sn * 26, ex, ey, HW, hit ? 0 : 1, 2, "kraken");
                        gm.stunMonstersLine(x + c * 26, y + sn * 26, ex, ey, HW, .5, "kraken");
                        for (double d = 14; d < len[i]; d += 12) {
                            gm.burst(x + Math.cos(ang[i]) * d, y + Math.sin(ang[i]) * d, new String[]{"#a0f0ff", "#3ac8e0", "#e8faff"}, 2, 110, .45);
                        }
                    }
                    gm.stunMonstersMap(x, y, 16, .5, "kraken");
                    if (hit) { // whoever is under an arm sees stars for half a second
                        gm.stunPlayerMap(.5, "kraken");
                    }
                    gm.snd("kraken_slam", x, y);
                    gm.addShake(.34);
                }
            }
            done = t > RISE + ROUND * 2 + .5;
        }

        @Override
        void under(MapRenderer M, double time) {
            double sink = t > RISE + ROUND * 2 ? Math.min(1, (t - RISE - ROUND * 2) / .5) : 0, up = ez(t / RISE) * (1 - sink);
            M.bA(.8 * up);
            M.xDisc(x, y + 4, 22 * up, .55, Util.c("#0e3a5a"), 3);
            M.xDisc(x, y + 4, 15 * up, .55, Util.c("#1a6a94"), 5);
            M.bA(1);
            double q = tau();
            if (q >= 0 && q < WARNT) {
                for (int i = 0; i < n; i++) {
                    warnStrip(M, x, y, x + Math.cos(ang[i]) * len[i], y + Math.sin(ang[i]) * len[i], HW, t, q > WARNT - .3 ? 36 : 16);
                }
            }
        }

        @Override
        void over(MapRenderer M, double time) {
            double sink = t > RISE + ROUND * 2 ? Math.min(1, (t - RISE - ROUND * 2) / .5) : 0, up = ez(t / RISE) * (1 - sink);
            double q = tau();
            // how far each arm is stretched out (0 coiled .. 1 flat on the floor) and how high it is held
            double ext, lift;
            if (q < 0) {
                ext = .2;
                lift = .25 * up;
            } else if (q < WARNT) {
                double u = ez(q / .3);
                ext = .2 + .2 * u;
                lift = .25 + .75 * u;
            } else if (q < WARNT + .09) {
                double u = (q - WARNT) / .09;
                ext = .4 + .6 * u;
                lift = (1 - u) * (1 - u);
            } else if (q < WARNT + .45) {
                ext = 1;
                lift = 0;
            } else {
                double u = ez((q - WARNT - .45) / (ROUND - WARNT - .45));
                ext = 1 - .8 * u;
                lift = .25 * u;
            }
            ext *= up;
            for (int pass = 0; pass < 2; pass++) { // arms pointing away from the viewer first
                for (int i = 0; i < n; i++) {
                    double sa = Math.sin(ang[i]);
                    if ((sa < 0) != (pass == 0)) {
                        continue;
                    }
                    arm(M, i, ext, lift, time);
                }
                if (pass == 0) {
                    double bob = Math.sin(time * 5) * 1.5;
                    M.bA(up);
                    M.dS(octoHead(Math.sin(time * 1.3) > .6 ? 1 : 0), x, y + 8 + (1 - up) * 16 - bob, .5, 1, up, false);
                    M.bA(1);
                }
            }
        }

        private void arm(MapRenderer M, int i, double ext, double lift, double time) {
            double c = Math.cos(ang[i]), s = Math.sin(ang[i]), L2 = len[i];
            int seg = 15;
            for (int k = 0; k <= seg; k++) {
                double u = k / (double) seg, d = 8 + (L2 - 8) * ext * u, sway = Math.sin(time * 6 + i * 1.7 + u * 3) * 5 * u * lift;
                double gx = x + c * d - s * sway, gy = y + s * d + c * sway, z = lift * L2 * .7 * Math.pow(u, .8) + (lift > 0 ? 0 : Math.sin(time * 14 + u * 9 + i) * .8);
                double r = 8.5 - 6 * u;
                if (lift > .05 && k % 3 == 0) {
                    M.hRa(gx - r, gy - 1, (int) (r * 2), 3, "#000000", .16);
                }
                M.xDisc(gx, gy - z, r + 2, 1, Util.c("#1a0822"), k);
                M.xDisc(gx, gy - z, r, 1, Util.c(k % 2 == 0 ? "#7a2f8e" : "#8c3aa2"), k + 5);
                if (r > 2.4) {
                    M.bR(gx - 2, gy - z - r * .5, 1, 1, "#c880d8");
                }
                if (k % 2 == 1 && r > 2) { // suckers on the underside
                    M.bR(gx - 1, gy - z + r * .35, 1, 1, "#f4c4e4");
                }
            }
        }

        @Override
        void glows(List<double[]> out) {
            out.add(new double[]{x, y - 6, 60, 0x3AC8FF, .2});
        }
    }

    // ================================================================== level 3: the sea god's trident

    /** the sea god's trident, prongs down; cut: this many rows of the tips are in the floor */
    static BufferedImage trident(int cut) {
        return SPR.computeIfAbsent("tri" + cut, k -> {
            int h = 96 - cut;
            Spr s = new Spr(25, h);
            // shaft: gold with a pale edge, bound in sea-blue rings, a gem on the end
            s.r(11, 4, 3, 62, "#d8b040");
            s.r(11, 4, 1, 62, "#fff0a0");
            s.r(13, 4, 1, 62, "#8a6a1c");
            for (int y = 14; y < 62; y += 12) {
                s.r(10, y, 5, 2, "#3ac8e0");
                s.r(10, y, 5, 1, "#a0f0ff");
            }
            s.r(10, 0, 5, 5, "#3ac8e0");
            s.r(11, 1, 2, 2, "#e8fdff");
            s.r(9, 5, 7, 1, "#b8902c");
            // the cross-piece
            s.r(1, 62, 23, 4, "#d8b040");
            s.r(1, 62, 23, 1, "#fff0a0");
            s.r(1, 65, 23, 1, "#8a6a1c");
            s.r(9, 59, 7, 3, "#b8902c");
            s.r(10, 60, 5, 1, "#fff0a0");
            // three prongs of pale sea-steel, the middle one longest, each with a barbed head
            for (int q = 0; q < 3; q++) {
                int cx = 3 + q * 9, len = q == 1 ? 30 : 23, y0 = 66;
                s.r(cx - 1, y0, 3, len - 4, "#8ae0e8");
                s.r(cx - 1, y0, 1, len - 4, "#e8fdff");
                s.r(cx + 1, y0, 1, len - 4, "#5ab8c8");
                int ty = y0 + len - 9; // the head: widens, then comes to a point
                s.r(cx - 2, ty, 5, 3, "#8ae0e8");
                s.r(cx - 3, ty, 1, 2, "#5ab8c8");
                s.r(cx + 3, ty, 1, 2, "#5ab8c8");
                s.r(cx - 2, ty, 1, 3, "#e8fdff");
                s.r(cx - 1, ty + 3, 3, 3, "#8ae0e8");
                s.r(cx - 1, ty + 3, 1, 3, "#e8fdff");
                s.r(cx, ty + 6, 1, 3, "#e8fdff");
            }
            return s.img("#06141c");
        });
    }

    private final class Trident extends Ev {
        final int n = 6;
        final double[] ang = new double[n], len = new double[n];
        boolean hit;
        static final double WARNT = .8, FALL = .26, BOLT = .5, STAY = 2.3, FADE = .5, HW = 9;

        Trident(double x, double y) {
            this.x = x;
            this.y = y;
            double a0 = rr(0, TAU);
            for (int i = 0; i < n; i++) {
                ang[i] = a0 + i * TAU / n + rr(-.2, .2);
                len[i] = Math.max(30, reach(x, y, ang[i], 100));
            }
        }

        @Override
        void update(double dt) {
            if (!hit && t >= WARNT) {
                hit = true;
                boolean in = gm.strike(x, y, 34, 1, 2, "trident");
                for (int i = 0; i < n; i++) {
                    double c = Math.cos(ang[i]), sn = Math.sin(ang[i]), r0 = Math.min(len[i], 34 + HW);
                    in |= gm.strikeLine(x + c * r0, y + sn * r0, x + c * len[i], y + sn * len[i], HW, in ? 0 : 1, 2, "lightning");
                    gm.stunMonstersLine(x + c * r0, y + sn * r0, x + c * len[i], y + sn * len[i], HW, .6, "lightning");
                }
                gm.stunMonstersMap(x, y, 34, .6, "lightning");
                if (in) { // the lightning jumps round the body, then the stun
                    gm.shockPlayerMap(.6, "lightning");
                }
                gm.snd("thunder", x, y);
                gm.addShake(.5);
                gm.burst(x, y, new String[]{"#e8faff", "#a0f0ff", "#ffe89a", "#3ac8e0"}, 18, 260, .5);
                gm.R().xb.boomMini(x, y, gm.timeMap(), 2, .5, true);
            }
            done = t > STAY + FADE;
        }

        /** the corners of bolt i right now (it jumps about 18 times a second) */
        private double[][] bolt(int i, int frame) {
            int m = Math.max(3, (int) (len[i] / 11));
            double[][] p = new double[m + 1][];
            double c = Math.cos(ang[i]), s = Math.sin(ang[i]);
            for (int k = 0; k <= m; k++) {
                double d = len[i] * k / m, off = k == 0 || k == m ? 0 : ((Util.hash(i * 31 + k, frame * 7 + 3) % 1000) / 1000.0 - .5) * 16;
                p[k] = new double[]{x + c * d - s * off, y + s * d + c * off};
            }
            return p;
        }

        @Override
        void under(MapRenderer M, double time) {
            if (t < WARNT) {
                double rate = t > WARNT - .3 ? 36 : 16;
                warnDisc(M, x, y, 34, t, rate);
                for (int i = 0; i < n; i++) {
                    warnStrip(M, x + Math.cos(ang[i]) * 30, y + Math.sin(ang[i]) * 30, x + Math.cos(ang[i]) * len[i], y + Math.sin(ang[i]) * len[i], HW - 2, t, rate);
                }
            } else { // the floor is cracked and scorched where the prongs went in
                double al = t < STAY ? 1 : Math.max(0, 1 - (t - STAY) / FADE);
                M.bA(al);
                for (int i = 0; i < 7; i++) {
                    double a = i * .9 + .3, r = 9 + (i % 3) * 5;
                    M.bLine(x + Math.cos(a) * 4, y + Math.sin(a) * 3, x + Math.cos(a) * r, y + Math.sin(a) * r * .7, Util.c("#06141c"));
                }
                M.bA(1);
            }
        }

        @Override
        void over(MapRenderer M, double time) {
            if (t >= WARNT && t < WARNT + BOLT) { // lightning along the floor
                int frame = (int) Math.floor(t * 18);
                double al = 1 - (t - WARNT) / BOLT * .5;
                for (int i = 0; i < n; i++) {
                    double[][] p = bolt(i, frame);
                    for (int k = 0; k + 1 < p.length; k++) {
                        M.hLine(p[k][0], p[k][1], p[k + 1][0], p[k + 1][1], 6, "#3ac8ff", .4 * al);
                        M.hLine(p[k][0], p[k][1], p[k + 1][0], p[k + 1][1], 2.6, "#f4feff", al);
                        if (k % 3 == 1) { // a short fork
                            double fa = ang[i] + ((Util.hash(k, frame + i) & 1) == 0 ? .9 : -.9), fl = 10 + Util.hash(i, k + frame) % 9;
                            M.hLine(p[k][0], p[k][1], p[k][0] + Math.cos(fa) * fl, p[k][1] + Math.sin(fa) * fl, 1.6, "#bff4ff", al * .9);
                        }
                    }
                }
            }
            if (t < WARNT - FALL) {
                return;
            }
            double z = t < WARNT ? 300 * (1 - Math.pow((t - (WARNT - FALL)) / FALL, 2)) : 0;
            double al = t < STAY ? 1 : Math.max(0, 1 - (t - STAY) / FADE), jit = t >= WARNT && t < WARNT + .35 ? Math.round(Math.sin(t * 90)) * 1.0 : 0;
            double bx = x + jit, by = y - z;
            // its shadow races in over the floor while it falls
            if (t < WARNT) {
                M.hRa(bx - 14, y - 3, 28, 6, "#000000", .3 * (1 - z / 300));
            }
            M.dS(trident(t >= WARNT ? 5 : 0), bx, by + 4, .5, 1, al, false);
            if (t >= WARNT && t < STAY) { // sparks still crawl over it
                int frame = (int) Math.floor(t * 14);
                for (int k = 0; k < 3; k++) {
                    double sy = by - 20 - (Util.hash(k, frame) % 150), sx = bx + (Util.hash(frame, k + 9) % 2 == 0 ? -6 : 6);
                    M.hLine(sx, sy, sx + (Util.hash(k + 2, frame) % 17) - 8, sy - 10, 2, "#f4feff", .9);
                }
            }
        }

        @Override
        void glows(List<double[]> out) {
            if (t >= WARNT - .1 && t < STAY) {
                double k = t < WARNT + BOLT ? 1 : .35;
                out.add(new double[]{x, y - 20, 90 * k + 30, 0x7AE8FF, .55 * k + .1});
                if (t < WARNT + BOLT) {
                    for (int i = 0; i < n; i++) {
                        out.add(new double[]{x + Math.cos(ang[i]) * len[i] * .6, y + Math.sin(ang[i]) * len[i] * .6, 40, 0x7AE8FF, .4});
                    }
                }
            }
        }

        @Override
        void lights(List<double[]> out) {
            if (t >= WARNT && t < WARNT + BOLT + .2) {
                out.add(new double[]{x, y, 190, 1 - (t - WARNT) / (BOLT + .2)});
            }
        }
    }

    // ================================================================== level 4: the witch's potions

    private static final String[][] BREW = { // liquid, light, dark, glow
        {"#3ad84a", "#c0ffb0", "#1e7a2a", "#5AFF6A"}, {"#e050d0", "#ffc0f4", "#8a2a82", "#FF6AE8"}, {"#40d8e8", "#c8fbff", "#1a7a8a", "#5AE8FF"}, {"#ff9a30", "#ffe0a0", "#a8521a", "#FFB040"}};

    static BufferedImage flask(int c, int rot) {
        String key = "fl" + c + "_" + rot;
        BufferedImage im = SPR.get(key);
        if (im == null) {
            if (rot > 0) {
                im = rot90(flask(c, rot - 1));
            } else {
                Spr s = new Spr(9, 12);
                s.e(4.5, 7.5, 4.2, 4, "#9ad8e8");
                s.e(4.5, 8.2, 3.3, 3, BREW[c][0]);
                s.r(2, 9, 5, 2, BREW[c][2]);
                s.r(3, 2, 3, 3, "#9ad8e8");
                s.r(3, 0, 3, 2, "#c89a5a");
                s.p(5, 1, "#8a5a2e");
                s.p(2, 6, "#ffffff");
                s.p(3, 7, BREW[c][1]);
                im = s.img("#0c1a14");
            }
            SPR.put(key, im);
        }
        return im;
    }

    private final class Potions extends Ev {
        /** something in the air: {x0, y0, x1, y1, start, flight, colour, big, landed} */
        final List<double[]> air = new ArrayList<>();
        /** puddles: {x, y, r, start, life, colour, seed} */
        final List<double[]> pud = new ArrayList<>();
        /** splash rings: {x, y, r, start, colour} */
        final List<double[]> spl = new ArrayList<>();

        Potions(double x, double y) {
            this.x = x;
            this.y = y;
            double a0 = rr(0, TAU);
            for (int i = 0; i < 3; i++) {
                double a = a0 + i * TAU / 3 + rr(-.3, .3);
                double[] p = land(x, y, a, rr(56, 82));
                air.add(new double[]{x, y - 8, p[0], p[1], 0, .5 + Math.hypot(p[0] - x, p[1] - y) / 260, 0, 1, 0, i + 1});
            }
        }

        @Override
        void update(double dt) {
            for (double[] b : new ArrayList<>(air)) {
                if (b[8] != 0 || t < b[4] + b[5]) {
                    continue;
                }
                b[8] = 1;
                int c = (int) b[6];
                boolean big = b[7] != 0;
                double bx = b[2], by = b[3];
                gm.strike(bx, by, big ? 20 : 12, 0, 1, "potion");
                gm.snd("potion_burst", bx, by);
                gm.burst(bx, by - 3, big ? new String[]{"#d8f8ff", "#9ad8e8", BREW[c][0], BREW[c][1]} : new String[]{BREW[c][0], BREW[c][1]}, big ? 9 : 4, big ? 150 : 90, .45);
                pud.add(new double[]{bx, by, big ? 21 : 11, t, big ? 2.8 : 1.9, c, rnd.nextInt(9000)});
                spl.add(new double[]{bx, by, big ? 26 : 14, t, c});
                if (big) { // three smaller drops of another colour fly on from where the bottle broke
                    gm.addShake(.1);
                    double out = Math.atan2(by - y, bx - x);
                    for (int k = -1; k <= 1; k++) {
                        double a = out + k * 1.05 + rr(-.2, .2);
                        double[] p = land(bx, by, a, rr(32, 46));
                        air.add(new double[]{bx, by - 4, p[0], p[1], t, .34 + rr(0, .1), b[9], 0, 0, 0});
                    }
                }
            }
            for (double[] p : pud) {
                if (t - p[3] > .15 && t - p[3] < p[4] - .3) {
                    gm.poisonTouch(p[0], p[1], p[2] * .85, "potion");
                }
            }
            air.removeIf(b -> b[8] != 0);
            pud.removeIf(p -> t - p[3] >= p[4]);
            spl.removeIf(s -> t - s[3] >= .35);
            done = air.isEmpty() && pud.isEmpty();
        }

        @Override
        void under(MapRenderer M, double time) {
            for (double[] b : air) { // where each one will land
                double u = (t - b[4]) / b[5];
                M.bA(1);
                M.ring(b[2], b[3], b[7] != 0 ? 20 : 11, .3 + .5 * u, Util.c(BREW[(int) b[6]][0]));
            }
            for (double[] p : pud) {
                double q = t - p[3], life = p[4], grow = ez(q / .18), end = Math.min(1, (life - q) / .5), r = p[2] * grow * (.55 + .45 * end);
                String[] C = BREW[(int) p[5]];
                int sd = (int) p[6];
                M.bA(.9 * Math.min(1, end * 1.5));
                M.xDisc(p[0], p[1], r + 2, .68, Util.c(C[2]), sd);
                M.xDisc(p[0], p[1], r, .68, Util.c(C[0]), sd + 2);
                M.xDisc(p[0] - r * .25, p[1] - r * .18, r * .45, .68, Util.c(C[1]), sd + 4);
                for (int k = 0; k < (p[2] > 15 ? 3 : 1); k++) { // bubbles that swell and pop
                    double ph = (time * 1.8 + k * .37 + sd * .01) % 1, bx = p[0] + Math.cos(k * 2.4 + sd) * r * .5, by = p[1] + Math.sin(k * 2.4 + sd) * r * .3;
                    if (ph < .7) {
                        M.bR(bx - 1, by - 1 - ph * 3, ph < .4 ? 1 : 2, ph < .4 ? 1 : 2, "#ffffff");
                    }
                }
            }
            M.bA(1);
        }

        @Override
        void over(MapRenderer M, double time) {
            for (double[] s : spl) {
                double u = (t - s[3]) / .35;
                M.bA(1);
                M.ring(s[0], s[1], s[2] * (.4 + .6 * ez(u)), 1 - u, Util.c(BREW[(int) s[4]][1]));
            }
            for (double[] b : air) {
                double u = Math.max(0, Math.min(1, (t - b[4]) / b[5])), px = b[0] + (b[2] - b[0]) * u, py = b[1] + (b[3] - b[1]) * u;
                boolean big = b[7] != 0;
                double z = Math.sin(u * Math.PI) * (big ? 46 : 22);
                int c = (int) b[6];
                M.bA(1);
                M.hRa(px - (big ? 5 : 3), py - 1, big ? 10 : 6, 3, "#000000", .26);
                if (big) {
                    M.dS(flask(c, (int) Math.floor(t * 12) & 3), px, py - z + 8, .5, 1, 1, false);
                } else {
                    M.xDisc(px, py - z, 4, 1, Util.c(BREW[c][2]), 1);
                    M.xDisc(px, py - z, 3, 1, Util.c(BREW[c][0]), 2);
                    M.bR(px - 2, py - z - 2, 1, 1, "#ffffff");
                    M.bA(.6);
                    M.bR(px - (b[2] - b[0]) * .08, py - z + 2 - (b[3] - b[1]) * .08, 1, 1, BREW[c][1]);
                }
            }
            M.bA(1);
        }

        @Override
        void glows(List<double[]> out) {
            for (double[] b : air) {
                double u = Math.max(0, Math.min(1, (t - b[4]) / b[5]));
                out.add(new double[]{b[0] + (b[2] - b[0]) * u, b[1] + (b[3] - b[1]) * u - Math.sin(u * Math.PI) * 30, b[7] != 0 ? 22 : 12, Util.c(BREW[(int) b[6]][3]) & 0xFFFFFF, .4});
            }
            for (double[] p : pud) {
                out.add(new double[]{p[0], p[1], p[2] * 2.2, Util.c(BREW[(int) p[5]][3]) & 0xFFFFFF, .22 * Math.min(1, (p[4] - (t - p[3])) / .5)});
            }
        }
    }

    // ================================================================== level 5: the eruption

    private final class Erupt extends Ev {
        /** lava bombs: {x1, y1, flight, height, landed, tileX, tileY} */
        final List<double[]> bombs = new ArrayList<>();

        Erupt(double x, double y) {
            this.x = x;
            this.y = y;
            int bx = (int) Math.floor(x / T), by = (int) Math.floor(y / T);
            List<int[]> cand = new ArrayList<>();
            for (int dy = -3; dy <= 3; dy++) {
                for (int dx = -3; dx <= 3; dx++) {
                    if (dx * dx + dy * dy > 10 || L.tileAt(bx + dx, by + dy) != Level.FLOOR) { // 10: a disc of radius 3 tiles with soft corners
                        continue;
                    }
                    cand.add(new int[]{bx + dx, by + dy});
                }
            }
            java.util.Collections.shuffle(cand, rnd);
            for (int i = 0; i < Math.min(10, cand.size()); i++) {
                int[] c = cand.get(i);
                double cx = c[0] * T + 16, cy = c[1] * T + 16, d = Math.hypot(cx - x, cy - y), fl = .5 + d / 240 + rr(0, .25);
                bombs.add(new double[]{cx, cy, fl, 46 + d * .5 + rr(0, 20), 0, c[0], c[1]});
                gm.hotTile(c[0], c[1], fl); // the tile flickers red while the lava is on its way, then burns
            }
        }

        @Override
        void update(double dt) {
            boolean all = true;
            for (double[] b : bombs) {
                if (b[4] == 0 && t >= b[2]) {
                    b[4] = 1;
                    gm.strike(b[0], b[1], 14, 1, 1, "lava");
                    gm.snd("lava", b[0], b[1]);
                    gm.burst(b[0], b[1], new String[]{"#ffd27a", "#ff7a2e", "#c8180e", "#2a1414"}, 8, 150, .5);
                }
                all &= b[4] != 0;
            }
            done = all && t > 1.6;
        }

        @Override
        void over(MapRenderer M, double time) {
            if (t < .5) { // the crater spits a column of fire
                double u = t / .5;
                for (int k = 0; k < 7; k++) {
                    double h = (30 + k * 16) * ez(u * 1.6) * (1 - u * .4), w = (7 - k) * 1.6 * (1 - u);
                    if (w < 1) {
                        continue;
                    }
                    M.bA(1 - u * .6);
                    M.xDisc(x + Math.sin(time * 30 + k) * 2, y - 8 - h, w + 2, 1, Util.c(k < 2 ? "#fff0b0" : k < 4 ? "#ffb83a" : "#ff5a1e"), k + (int) (time * 20));
                }
            }
            M.bA(1);
            for (double[] b : bombs) {
                if (b[4] != 0) {
                    continue;
                }
                double u = t / b[2], px = x + (b[0] - x) * u, py = y + (b[1] - y) * u, z = Math.sin(u * Math.PI) * b[3] + 8 * (1 - u);
                M.hRa(px - 5, py - 2, 10, 4, "#000000", .22 + .2 * u);
                for (int k = 1; k <= 4; k++) { // a tail of sparks
                    double v = Math.max(0, u - k * .035), tx = x + (b[0] - x) * v, tz = Math.sin(v * Math.PI) * b[3] + 8 * (1 - v), tyy = y + (b[1] - y) * v;
                    M.bA(.8 - k * .17);
                    M.bR(tx - 2, tyy - tz - 2, k < 3 ? 3 : 2, k < 3 ? 3 : 2, k < 2 ? "#ffd27a" : "#ff5a1e");
                }
                M.bA(1);
                M.xDisc(px, py - z, 9, 1, Util.c("#3a0e0a"), 3);
                M.xDisc(px, py - z, 7, 1, Util.c("#ff5a1e"), 5);
                M.xDisc(px - 1, py - z - 1, 4.5, 1, Util.c("#ffd27a"), 7);
                M.bR(px - 3, py - z - 3, 1, 1, "#fffbe0");
            }
        }

        @Override
        void glows(List<double[]> out) {
            for (double[] b : bombs) {
                if (b[4] == 0) {
                    double u = t / b[2];
                    out.add(new double[]{x + (b[0] - x) * u, y + (b[1] - y) * u - Math.sin(u * Math.PI) * b[3], 30, 0xFF7A2E, .5});
                }
            }
        }
    }
}
