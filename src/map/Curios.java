package map;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Props that do something when you shoot them, ported from the web version:
 * level 1 the little Dracula who turns his head to follow the player (eyes glow red when he spots you);
 * level 3 the giant clam (shoot it to open it), the mermaid statue (sings, bubbles), a heap of sunken gold (decor
 * only, coins fly when shot), an old diving helmet with a tiny octopus inside, ship cannons (shoot one to fire a
 * cannonball across the room: it hurts the player, monsters and props it hits), an anchor and a shipwreck.
 */
final class Curios {
    private static final int T = 32;
    private final Level L;
    private final GameMap gm;
    private final int li;
    private final Random rnd = new Random();
    /** cannonballs {x, y, vx, vy, t, life}, with the cannon that fired each one */
    private final List<double[]> balls = new ArrayList<>();
    private final List<Prop> ballSrc = new ArrayList<>();
    /** gun smoke {x, y, vx, vy, t, life, size}; coins {x, y, z, vx, vy, vz, t, life}; bubbles {x, y, t, life, o} */
    private final List<double[]> smoke = new ArrayList<>(), coins = new ArrayList<>(), bub = new ArrayList<>();
    private static final Map<String, BufferedImage> SPR = new HashMap<>();

    Curios(Level L, GameMap gm) {
        this.L = L;
        this.gm = gm;
        li = L.li;
    }

    static boolean is(String k) {
        switch (k) {
            case "dracula": case "gclam": case "cannon": case "anchor": case "wreck": case "mermaid": case "treasure": case "helmet":
                return true;
            default:
                return false;
        }
    }

    private double rr(double a, double b) { return a + rnd.nextDouble() * (b - a); }

    // ------------------------------------------------------------ reactions (web poke / pokeSea / fireCannon)

    /** an unbreakable prop was shot or hit: returns true when this class handled it */
    boolean poke(Prop p) {
        switch (p.kind) {
            case "cannon":
                fire(p);
                return true;
            case "gclam":
                p.ot = p.ot <= 0 ? 3.2 : 0;
                return true;
            case "anchor":
            case "wreck":
                p.hit = .12;
                return true;
            case "mermaid":
                p.hit = .1;
                gm.burst(p.x + rr(-8, 8), p.y - rr(10, 50), new String[]{"#4f8f80", "#2c5c54"}, 3, 80, .4);
                for (int i = 0; i < 3; i++) bub.add(new double[]{p.x - 22 + rr(-3, 3), p.y - 62, 0, 1.2, rnd.nextDouble()});
                if (p.sing <= 0) p.sing = 2.4;
                return true;
            case "treasure":
                p.hit = .1;
                if (p.cd <= 0) {
                    p.cd = .12;
                    for (int i = 0; i < 3; i++) coins.add(new double[]{p.x + rr(-8, 8), p.y - 6, 4, rr(-70, 70), rr(-20, 30), rr(120, 190), 0, rr(.8, 1.05)});
                }
                return true;
            case "helmet":
                p.hit = .12;
                p.hide = 1.6;
                for (int i = 0; i < 4; i++) bub.add(new double[]{p.x + rr(-5, 5), p.y - 10, 0, 1.2, rnd.nextDouble()});
                return true;
            case "dracula":
                p.hit = .1;
                return true;
            default:
                return false;
        }
    }

    private void fire(Prop p) {
        if (p.cd > 0) return;
        p.cd = 1.4;
        p.rec = 1;
        double a = p.dir, mx = p.x + Math.cos(a) * 20, my = p.y + Math.sin(a) * 20;
        balls.add(new double[]{mx, my, Math.cos(a) * 340, Math.sin(a) * 340, 0, 3});
        ballSrc.add(p);
        for (int i = 0; i < 5; i++) smoke.add(new double[]{mx + rr(-4, 4), my + rr(-4, 4), Math.cos(a) * rr(20, 60) + rr(-15, 15), Math.sin(a) * rr(20, 60) + rr(-15, 15), 0, rr(.6, 1), rr(5, 9)});
    }

    // ------------------------------------------------------------ update

    private boolean wallAt(int tx, int ty) {
        int t = L.tileAt(tx, ty);
        return t == Level.WALL || t == Level.VOID;
    }

    void update(double dt, double px, double py) {
        for (Prop p : L.props) {
            switch (p.kind) {
                case "gclam":
                    p.ot -= dt;
                    p.open += ((p.ot > 0 ? 1 : 0) - p.open) * Math.min(1, dt * 10);
                    break;
                case "cannon":
                    p.cd = Math.max(0, p.cd - dt);
                    p.rec = Math.max(0, p.rec - dt * 4);
                    break;
                case "treasure":
                    p.cd = Math.max(0, p.cd - dt);
                    break;
                case "mermaid":
                    p.sing = Math.max(0, p.sing - dt);
                    break;
                case "helmet":
                    p.hide = Math.max(0, p.hide - dt);
                    break;
                case "dracula": {
                    double d = Math.hypot(px - p.x, py - (p.y - 12));
                    boolean near = d < 260;
                    double tgt = near ? Math.atan2(py - (p.y - 12), px - p.x) : Math.PI / 2;
                    double df = Math.atan2(Math.sin(tgt - p.look), Math.cos(tgt - p.look)), sp = near ? 2.2 : .8;
                    p.look += Math.max(-sp * dt, Math.min(sp * dt, df));
                    p.track = Math.max(0, Math.min(1, p.track + (near ? dt * 2 : -dt * 1.2)));
                    break;
                }
                default:
                    break;
            }
        }
        for (int bi = balls.size() - 1; bi >= 0; bi--) {
            double[] f = balls.get(bi);
            Prop src = ballSrc.get(bi);
            f[4] += dt;
            for (int i = 0; i < 4 && f[4] < f[5]; i++) {
                f[0] += f[2] * dt / 4;
                f[1] += f[3] * dt / 4;
                int tx = (int) Math.floor(f[0] / T), ty = (int) Math.floor(f[1] / T);
                if (wallAt(tx, ty)) {
                    f[4] = f[5];
                    double bx = f[0] - f[2] * .02, by = f[1] - f[3] * .02;
                    gm.burst(bx, by, new String[]{"#5a5960", "#3d3c42", "#22262c"}, 8, 150, 1.5);
                    gm.mapBlast(bx, by, 34, src);
                    if (L.inner(tx, ty)) gm.innerHitMap(tx, ty, f[0], f[1]);
                    break;
                }
                for (Prop p : new ArrayList<>(L.props)) {
                    if (p == src || (f[0] - p.x) * (f[0] - p.x) + (f[1] - p.y) * (f[1] - p.y) >= (p.r + 6) * (p.r + 6)) continue;
                    if (p.breakable()) gm.damagePropMap(p, 4);
                    else {
                        if (!p.kind.equals("cannon")) gm.pokeMap(p);
                        f[4] = f[5];
                        gm.burst(f[0], f[1], new String[]{"#5a5960", "#22262c"}, 6, 120, 1.2);
                        gm.mapBlast(f[0], f[1], 34, src);
                    }
                    break;
                }
                if (f[4] < f[5] && Math.hypot(px - f[0], py - f[1]) < 16) {
                    gm.cannonHitsPlayer();
                    f[4] = f[5];
                }
                gm.R().amb.blast(f[0], f[1], 12);
            }
            if (f[4] >= f[5]) { balls.remove(bi); ballSrc.remove(bi); }
        }
        for (Iterator<double[]> it = smoke.iterator(); it.hasNext(); ) {
            double[] f = it.next();
            f[4] += dt; f[0] += f[2] * dt; f[1] += f[3] * dt; f[2] *= .95; f[3] *= .95;
            if (f[4] >= f[5]) it.remove();
        }
        for (Iterator<double[]> it = coins.iterator(); it.hasNext(); ) {
            double[] f = it.next();
            f[6] += dt; f[0] += f[3] * dt; f[1] += f[4] * dt; f[2] += f[5] * dt; f[5] -= 520 * dt;
            if (f[2] < 0) { f[2] = 0; f[5] = -f[5] * .45; f[3] *= .6; f[4] *= .6; }
            if (f[6] >= f[7]) it.remove();
        }
        for (Iterator<double[]> it = bub.iterator(); it.hasNext(); ) {
            double[] f = it.next();
            f[2] += dt;
            if (f[2] >= f[3]) it.remove();
        }
    }

    // ------------------------------------------------------------ lights

    void glows(MapRenderer M, MapRenderer.GlowFn glow) {
        for (Prop p : L.props) if (p.kind.equals("dracula") && p.track > .3 && M.inViewW(p.x, p.y, 40)) glow.at(p.x + Math.cos(p.look) * 5, p.y - 12 + Math.sin(p.look) * 5, 14, Util.c("#ff3040"), .5 * p.track);
    }

    // ------------------------------------------------------------ drawing

    private static BufferedImage mermaidS() {
        return SPR.computeIfAbsent("mermaid", k -> {
            WallDeco.SP P = new WallDeco.SP(24, 36);
            String B = "#4f8f80", D = "#2c5c54", H = "#86c4ae", S = "#c0ecd8", R0 = "#3e4c5a", R1 = "#2a343e", R2 = "#5a6a78";
            P.e(12, 31.5, 11.5, 4, R1); P.e(12, 30.6, 10.6, 3.4, R0); P.e(10, 29.2, 7, 1.5, R2);
            for (int[] q : new int[][]{{4, 31}, {18, 32}, {8, 33}, {15, 33}, {21, 30}}) P.p(q[0], q[1], "#d8d0bc");
            P.ln(2, 34, 1, 27, "#2e7a5a"); P.ln(3, 34, 3, 29, "#3a9a6a"); P.ln(22, 34, 23, 30, "#2e7a5a");
            P.p(18, 30, "#e06a3a"); P.p(17, 31, "#e06a3a"); P.p(19, 31, "#e06a3a"); P.p(18, 32, "#e06a3a"); P.p(18, 31, "#f09a5a");
            double[][] tl = {{10.5, 20, 3.4, 2.6}, {12.6, 23, 3.2, 2.4}, {15, 25, 3, 2.2}, {18, 25.4, 2.4, 1.8}, {20, 24.4, 1.6, 1.4}};
            for (double[] q : tl) P.e(q[0], q[1] + 1, q[2], q[3], D);
            for (double[] q : tl) P.e(q[0], q[1], q[2], q[3], B);
            int bc = Util.c(B);
            for (int y = 18; y < 28; y++) for (int x = 6; x < 22; x++) if (P.s.g(x, y) == bc) { int kk = (x * 2 + y * 3) % 5; if (kk == 0) P.p(x, y, D); else if (kk == 2) P.p(x, y, H); }
            Object[][] fin = {{21, 19, B}, {22, 19, H}, {23, 20, B}, {23, 21, H}, {22, 22, B}};
            for (Object[] q : fin) P.ln(20, 24, (Integer) q[0], (Integer) q[1], (String) q[2]);
            P.p(20, 23, D);
            P.r(8, 11, 5, 7, B); P.r(7, 11, 7, 2, B); P.ln(8, 12, 8, 16, H); P.p(9, 13, S); P.p(11, 13, S); P.p(10, 14, D); P.ln(12, 13, 12, 17, D);
            P.r(9, 10, 3, 1, B); P.e(10, 7.4, 2.6, 3, B); P.p(8, 6, H); P.p(9, 5, H); P.p(9, 8, D); P.p(11, 8, D); P.p(10, 9, D);
            P.e(10.4, 5, 3.1, 1.7, D); P.p(7, 7, D); P.p(7, 8, D);
            for (int y = 6; y < 17; y++) { long x = Math.round(12.6 + Math.sin(y * .8) * .8); P.p(x, y, D); P.p(x + 1, y, y % 3 != 0 ? D : B); }
            P.p(9, 3, S); P.p(10, 2, S); P.p(11, 3, S); P.p(10, 3, H);
            P.ln(7, 11, 5, 7, B); P.ln(6, 11, 4, 7, H); P.ln(5, 7, 5, 4, B); P.ln(4, 7, 4, 4, B);
            P.e(4.6, 1.9, 3.2, 1.6, "#e8d8c0"); P.p(2, 1, "#e890a0"); P.p(2, 2, "#e890a0"); P.p(1, 2, "#c8a890"); P.p(4, 0, "#c8a890"); P.p(6, 0, "#c8a890"); P.p(7, 2, "#c8a890"); P.p(5, 3, "#c8a890");
            P.ln(13, 12, 14, 16, B); P.ln(14, 12, 15, 16, D); P.p(15, 17, H);
            return P.img("#0e0a0c");
        });
    }

    private static BufferedImage treasureS() {
        return SPR.computeIfAbsent("treasure", k -> {
            WallDeco.SP P = new WallDeco.SP(28, 22);
            String W0 = "#6a3e1e", W1 = "#4a2810", W2 = "#8a5a2e", G0 = "#f0c040", G1 = "#c8901e", G2 = "#fff0a0", G3 = "#8a5a10";
            P.e(14, 18.6, 13, 3.4, G1); P.e(14, 17.8, 12, 2.8, G0);
            for (int[] q : new int[][]{{3, 18}, {6, 19}, {9, 17}, {12, 19}, {16, 18}, {19, 19}, {22, 17}, {25, 18}, {8, 20}, {20, 20}}) { P.p(q[0], q[1], G2); P.p(q[0] + 1, q[1] + 1, G3); }
            P.r(6, 3, 16, 5, W1); P.r(6, 3, 16, 1, W2); P.r(7, 4, 14, 3, "#2e1608"); P.r(9, 3, 1, 5, G1); P.r(18, 3, 1, 5, G1);
            P.r(6, 9, 16, 8, W0); P.r(6, 9, 16, 1, W2); P.r(6, 12, 16, 1, W1); P.r(6, 15, 16, 1, W1); P.r(6, 16, 16, 1, W1);
            P.r(8, 9, 2, 8, G1); P.r(18, 9, 2, 8, G1); P.ln(8, 9, 8, 16, G0); P.ln(18, 9, 18, 16, G0);
            P.r(13, 11, 3, 3, G0); P.p(14, 12, "#2a1608"); P.p(14, 13, "#2a1608");
            P.e(14, 8.6, 7.5, 2.4, G0); P.e(14, 7.6, 5.5, 1.6, G1); P.e(14, 7, 4, 1.2, G0);
            for (int[] q : new int[][]{{9, 8}, {12, 7}, {16, 7}, {19, 8}, {14, 6}, {11, 9}, {17, 9}}) P.p(q[0], q[1], G2);
            P.p(15, 8, "#e04050"); P.p(11, 8, "#40c080"); P.p(17, 6, "#5ab0ff"); P.p(22, 17, "#5ab0ff"); P.p(5, 17, "#e04050");
            for (int i = 0; i < 7; i++) { long y = Math.round(10 + Math.sin(i * .55) * 2.6); if (i % 2 == 0) P.p(7 + i, y, "#f0ece0"); }
            P.r(1, 12, 4, 2, G0); P.p(1, 12, G2); P.p(3, 14, G1); P.p(3, 15, G1); P.r(2, 16, 3, 1, G1);
            P.r(23, 15, 4, 2, G0); P.p(23, 14, G0); P.p(25, 14, G0); P.p(26, 14, G0); P.p(24, 15, "#e04050"); P.p(26, 16, G1);
            return P.img("#120a06");
        });
    }

    private static BufferedImage helmetS() {
        return SPR.computeIfAbsent("helmet", k -> {
            WallDeco.SP P = new WallDeco.SP(18, 16);
            String B0 = "#c89a3c", B1 = "#8a6420", B2 = "#f0d070", B3 = "#5a4010";
            P.e(9, 8, 7, 6.5, B1); P.e(8.6, 7.6, 6.4, 6, B0); P.e(6.4, 4.8, 2, 1.4, B2);
            P.r(2, 13, 14, 3, B1); P.r(2, 13, 14, 1, B0);
            for (int x : new int[]{4, 8, 12}) P.p(x, 14, B2);
            P.e(9, 8.5, 3.4, 3.2, B3); P.e(9, 8.5, 2.6, 2.4, "#16324e"); P.ln(9, 6, 9, 11, B3); P.ln(6.5, 8.5, 11.5, 8.5, B3); P.p(7, 7, "#7fd0ff");
            P.e(14.6, 7.4, 1.4, 1.6, B3); P.p(14.6, 7.4, "#16324e"); P.r(8, 0, 3, 1, B0); P.p(9, 1, B1);
            P.p(4, 10, "#2e7a5a"); P.p(3, 11, "#3a9a6a"); P.p(13, 11, "#d8d0bc"); P.p(12, 3, "#d8d0bc");
            return P.img("#120a06");
        });
    }

    /** map position of pixel (sx, sy) of a sprite (w x h before its outline) drawn bottom-centre at (x, yb) by dSn */
    private static double[] at(int w, int h, double x, double yb, int sx, int sy) {
        long ax = Math.round(x / 2 - (w + 2) / 2.0), ay = Math.round(yb / 2 - (h + 2));
        return new double[]{(ax + sx + 1) * 2, (ay + sy + 1) * 2};
    }

    private static final int[][] TRS = {{9, 8}, {14, 6}, {19, 8}, {3, 18}, {12, 19}, {22, 17}, {25, 15}, {16, 18}, {1, 12}};

    void draw(MapRenderer M, Prop p, double x, double time, double px, double py) {
        double y = p.y;
        switch (p.kind) {
            case "mermaid": {
                double yb = y + 10;
                M.dSn(mermaidS(), x, yb);
                double[] m = at(24, 36, x, yb, 1, 1);
                Cv c = M.lowBegin(m[0] - 12, m[1] - 56, 14, 32);
                c.lineWidth = 1;
                for (int i = 0; i < 3; i++) {
                    double ph = (time * .5 + i / 3.0 + p.wob) % 1, bx = m[0] + Math.sin(ph * 6 + i) * 3 - ph * 4, by = m[1] - ph * 46;
                    c.strokeStyle("rgba(200,235,255," + (.7 * (1 - ph)) + ")"); c.beginPath(); c.arc(bx, by, 1.2 + ph * 2.2, 0, 7); c.stroke();
                }
                M.lowEnd(c);
                if (p.sing > 0) {
                    double k = p.sing / 2.4;
                    for (int i = 0; i < 3; i++) {
                        double a = time * 2 + i * 2.1, nx = x - 10 + Math.cos(a) * 14, ny = y - 64 - (1 - k) * 26 - i * 6;
                        M.hRa(Math.round(nx), Math.round(ny), 3, 3, "#dcfaf0", k);
                        M.hRa(Math.round(nx) + 2, Math.round(ny) - 6, 1, 6, "#dcfaf0", k);
                    }
                }
                break;
            }
            case "treasure": {
                double yb = y + 8;
                M.dSn(treasureS(), x, yb);
                for (int i = 0; i < 2; i++) {
                    double u = time * .7 + p.wob * .31 + i * .5, ph = u % 1;
                    int k = (int) (Math.floor(u) % TRS.length);
                    if (ph > .45) continue;
                    int[] s = TRS[(k * 5 + i * 3) % TRS.length];
                    double a = Math.sin(ph / .45 * Math.PI);
                    double[] w = at(28, 22, x, yb, s[0], s[1]);
                    M.hRa(w[0], w[1] - 2, 2, 6, "#fffadc", a);
                    M.hRa(w[0] - 2, w[1], 6, 2, "#fffadc", a);
                }
                break;
            }
            case "helmet": {
                double yb = y + 7;
                M.dSn(helmetS(), x, yb);
                double bl = (time * .6 + p.wob) % 3.2;
                if (!(p.hide > 0) && bl < 2.7 && !(bl > 1.2 && bl < 1.32)) {
                    double[] e = at(18, 16, x, yb, 7, 9);
                    M.hR(e[0], e[1], 2, 2, "#ffd060");
                    M.hR(e[0] + 6, e[1], 2, 2, "#ffd060");
                }
                double[] v = at(18, 16, x, yb, 9, 0);
                double ph = (time * .4 + p.wob) % 1;
                Cv c = M.lowBegin(v[0] - 8, v[1] - 46, 9, 26);
                c.strokeStyle("rgba(200,235,255," + (.6 * (1 - ph)) + ")"); c.lineWidth = 1; c.beginPath(); c.arc(v[0] + Math.sin(ph * 7) * 2, v[1] - ph * 40, 1.2 + ph * 2, 0, 7); c.stroke();
                M.lowEnd(c);
                break;
            }
            default:
                drawVector(M, p, x, time, px, py);
        }
    }

    /** web drawProp's vector shapes, drawn into the art-resolution buffer (so they come out as chunky pixels) */
    private void drawVector(MapRenderer M, Prop p, double x, double time, double px, double py) {
        double y = p.y, ext = p.kind.equals("wreck") ? 52 : 34;
        Cv c = M.lowBegin(x - ext, y - (p.kind.equals("wreck") ? 60 : 36), (int) ext + 2, p.kind.equals("wreck") ? 46 : 30);
        c.translate(x, y);
        c.fillStyle("rgba(0,0,0,.35)"); c.beginPath(); c.ellipse(0, p.r * .7, p.r * 1.05, p.r * .4, 0, 0, 7); c.fill();
        switch (p.kind) {
            case "cannon": {
                double a = p.dir, rc = p.rec * 5;
                c.save(); c.rotate(a); c.translate(-rc, 0);
                c.fillStyle("#4a3220"); c.fillRect(-12, -9, 18, 18); c.fillStyle("#2c2420"); c.fillRect(-12, -9, 18, 2); c.fillRect(-12, 7, 18, 2);
                c.fillStyle("#22262c"); c.fillRect(-8, -5, 24, 10); c.beginPath(); c.arc(-8, 0, 6, 0, 7); c.fill(); c.fillStyle("#3a4048"); c.fillRect(-6, -5, 20, 2.5); c.fillStyle("#14161a"); c.fillRect(14, -5.5, 4, 11);
                c.fillStyle("#000"); c.beginPath(); c.arc(17, 0, 3, 0, 7); c.fill();
                c.fillStyle("#5a3e22"); c.beginPath(); c.arc(-4, -10, 4, 0, 7); c.arc(-4, 10, 4, 0, 7); c.fill();
                c.fillStyle("#2c2420"); c.beginPath(); c.arc(-4, -10, 1.5, 0, 7); c.arc(-4, 10, 1.5, 0, 7); c.fill();
                if (!(p.cd > 0)) { c.fillStyle(Cv.rgba("#ffb040", .6 + .4 * Math.sin(time * 12))); c.beginPath(); c.arc(-14, 0, 1.8, 0, 7); c.fill(); }
                c.restore();
                break;
            }
            case "gclam": {
                double o = p.open;
                c.fillStyle("#7a6a8a"); c.beginPath(); c.ellipse(0, 2, 15, 8, 0, 0, Math.PI); c.fill();
                c.fillStyle("#9a88aa"); c.beginPath(); c.ellipse(0, 2, 15, 4, 0, 0, 7); c.fill();
                if (o > .05) {
                    c.fillStyle("#e8b8c8"); c.beginPath(); c.ellipse(0, 1, 12, 3 + o * 4, 0, 0, 7); c.fill();
                    c.fillStyle("#f4f0ff"); c.beginPath(); c.arc(0, 0, 3.6 * o, 0, 7); c.fill();
                    c.fillStyle("#fff"); c.beginPath(); c.arc(-1.2, -1.2, 1.1 * o, 0, 7); c.fill();
                }
                c.save(); c.translate(0, 2 - o * 9); c.scale(1, 1 - o * .35);
                c.fillStyle("#8a78a0"); c.beginPath(); c.ellipse(0, 0, 15, 11, 0, Math.PI, 0); c.closePath(); c.fill();
                c.strokeStyle("rgba(40,30,50,.45)"); c.lineWidth = 1.2;
                for (int i = -3; i <= 3; i++) { double ex = i * 4.4; c.beginPath(); c.moveTo(i * 1.2, 0); c.lineTo(ex, -Math.sqrt(Math.max(0, 1 - (ex / 15) * (ex / 15))) * 11 + 1); c.stroke(); }
                c.fillStyle("rgba(255,255,255,.18)"); c.beginPath(); c.ellipse(-5, -6, 4, 2, -.4, 0, 7); c.fill();
                c.restore();
                break;
            }
            case "anchor":
                c.strokeStyle("#4a5058"); c.lineWidth = 3.5; c.lineCap = "round";
                c.beginPath(); c.moveTo(0, -14); c.lineTo(0, 10); c.moveTo(-7, -8); c.lineTo(7, -8); c.moveTo(-12, 2); c.quadraticCurveTo(-10, 12, 0, 12); c.quadraticCurveTo(10, 12, 12, 2); c.stroke();
                c.fillStyle("#4a5058"); c.beginPath(); c.moveTo(-14, 4); c.lineTo(-10, -1); c.lineTo(-9, 5); c.fill(); c.beginPath(); c.moveTo(14, 4); c.lineTo(10, -1); c.lineTo(9, 5); c.fill();
                c.lineWidth = 2; c.beginPath(); c.arc(0, -17, 3, 0, 7); c.stroke(); c.lineCap = "butt";
                c.strokeStyle("#6a6e74"); c.setLineDash(new float[]{3, 2}); c.beginPath(); c.moveTo(0, -20); c.quadraticCurveTo(10, -26, 18, -14); c.stroke(); c.setLineDash(null);
                c.fillStyle("#c8d4cc");
                for (int[] b : new int[][]{{-9, 6}, {8, 7}, {0, 4}}) { c.beginPath(); c.arc(b[0], b[1], 1.4, 0, 7); c.fill(); }
                break;
            case "wreck":
                c.scale(p.fl ? -1 : 1, 1);
                c.fillStyle("#3a2616"); c.beginPath(); c.moveTo(-40, 12); c.lineTo(16, 14); c.quadraticCurveTo(38, 8, 46, -6); c.lineTo(40, -10); c.lineTo(14, -12); c.lineTo(-36, -10); c.lineTo(-33, -3); c.lineTo(-40, 0); c.lineTo(-35, 6); c.closePath(); c.fill();
                c.fillStyle("#5a3e24"); c.beginPath(); c.moveTo(-36, -10); c.lineTo(14, -12); c.lineTo(40, -10); c.quadraticCurveTo(30, -3, 14, -3); c.lineTo(-34, -3); c.closePath(); c.fill();
                c.strokeStyle("rgba(0,0,0,.35)"); c.lineWidth = 1;
                for (int i = 0; i < 4; i++) { c.beginPath(); c.moveTo(-38, i * 4 - 1); c.lineTo(20, i * 4 + 1); c.stroke(); }
                c.fillStyle("#120c08"); c.beginPath(); c.ellipse(-6, 6, 6, 3.5, .1, 0, 7); c.ellipse(-24, 4, 4, 2.6, 0, 0, 7); c.fill();
                c.fillStyle("#e6dcc8");
                for (int[] b : new int[][]{{8, 10}, {12, 8}, {-14, 10}, {26, 4}, {30, 6}}) { c.beginPath(); c.arc(b[0], b[1], 1.5, 0, 7); c.fill(); }
                c.strokeStyle("#2e5a4a"); c.lineWidth = 1.6;
                for (int bx : new int[]{-30, -2, 22}) { c.beginPath(); c.moveTo(bx, 12); c.quadraticCurveTo(bx + 3 + Math.sin(time * 2 + bx) * 2, 18, bx, 24); c.stroke(); }
                c.strokeStyle("#4a3220"); c.lineWidth = 4; c.lineCap = "round"; c.beginPath(); c.moveTo(4, -7); c.lineTo(-10, -52); c.stroke();
                c.lineWidth = 2.5; c.beginPath(); c.moveTo(-6, -40); c.lineTo(10, -44); c.stroke(); c.lineCap = "butt";
                c.fillStyle("rgba(214,204,176,.78)"); c.beginPath(); c.moveTo(-6, -40); c.lineTo(10, -44); c.lineTo(13, -30); c.lineTo(7, -24); c.lineTo(9, -17); c.lineTo(1, -19); c.lineTo(-2, -26); c.closePath(); c.fill();
                c.fillStyle("#111"); c.beginPath(); c.moveTo(-10, -52); c.lineTo(2 + Math.sin(time * 3) * 1.5, -50); c.lineTo(-9, -46); c.closePath(); c.fill();
                c.fillStyle("#ddd"); c.beginPath(); c.arc(-5, -49, 1.3, 0, 7); c.fill();
                c.strokeStyle("rgba(200,190,160,.5)"); c.lineWidth = .8; c.beginPath(); c.moveTo(-10, -52); c.lineTo(40, -10); c.moveTo(-10, -52); c.lineTo(-36, -10); c.stroke();
                break;
            case "dracula": {
                double a = p.look, ca = Math.cos(a), sa = Math.sin(a);
                c.save(); c.translate(15, -7);
                c.fillStyle("#5a2e22"); c.beginPath(); c.moveTo(-6, -16); c.lineTo(6, -16); c.lineTo(9, -6); c.lineTo(6, 14); c.lineTo(-6, 14); c.lineTo(-9, -6); c.closePath(); c.fill();
                c.strokeStyle("#8a4a36"); c.lineWidth = 1.5; c.stroke();
                c.strokeStyle("#3a1a12"); c.beginPath(); c.moveTo(0, -12); c.lineTo(0, 10); c.moveTo(-4, -5); c.lineTo(4, -5); c.stroke();
                c.restore();
                c.fillStyle("#111"); c.fillRect(-5, 9, 3, 4); c.fillRect(2, 9, 3, 4);
                c.fillStyle("#1a1418"); c.beginPath(); c.moveTo(-7, -5); c.lineTo(7, -5); c.lineTo(10, 10); c.lineTo(-10, 10); c.closePath(); c.fill();
                c.fillStyle("#e8e4e0"); c.beginPath(); c.moveTo(-2.5, -5); c.lineTo(2.5, -5); c.lineTo(0, 3); c.closePath(); c.fill();
                c.fillStyle("#9a1424"); c.beginPath(); c.moveTo(-10, -7); c.lineTo(-4, -4); c.lineTo(-7, 6); c.closePath(); c.moveTo(10, -7); c.lineTo(4, -4); c.lineTo(7, 6); c.closePath(); c.fill();
                double hx = ca * 2, hy = -13 + sa;
                boolean back = sa < -.65;
                c.fillStyle("#dcd8dc"); c.beginPath(); c.arc(hx, hy, 8, 0, 7); c.fill();
                c.fillStyle("#141016");
                if (back) { c.beginPath(); c.arc(hx, hy, 8.6, 0, 7); c.fill(); }
                else {
                    c.beginPath(); c.arc(hx, hy - 1.5, 8.6, Math.PI * 1.03, Math.PI * 1.97); c.fill();
                    c.beginPath(); c.moveTo(hx - 4.5, hy - 5.5); c.lineTo(hx, hy - 1.5); c.lineTo(hx + 4.5, hy - 5.5); c.closePath(); c.fill();
                }
                c.beginPath(); c.moveTo(hx - 8, hy - 3); c.lineTo(hx - 11, hy - 9); c.lineTo(hx - 5, hy - 8); c.lineTo(hx - 3, hy - 14); c.lineTo(hx + 1, hy - 9); c.lineTo(hx + 5, hy - 13); c.lineTo(hx + 6, hy - 8); c.lineTo(hx + 11, hy - 9); c.lineTo(hx + 8, hy - 3); c.closePath(); c.fill();
                if (!back) {
                    double ex = hx + ca * 2.5, ey = hy + 1.5 + sa * 1.5;
                    c.fillStyle(p.track > .3 ? "#ff2030" : "#4a1a22"); c.fillRect(ex - 3.8, ey - 1, 2.2, 2.6); c.fillRect(ex + 1.6, ey - 1, 2.2, 2.6);
                    c.fillStyle("#fff"); c.fillRect(ex - 1.6, ey + 3.2, 1, 1.6); c.fillRect(ex + .8, ey + 3.2, 1, 1.6);
                }
                break;
            }
            default:
                break;
        }
        M.lowEnd(c);
        if (p.kind.equals("cannon") && !(p.cd > 0) && Math.hypot(px - p.x, py - p.y) < 110) M.hint("bắn vào để khai hỏa", p.x, p.y - 18, .85);
        if (p.kind.equals("gclam") && p.open < .05 && Math.hypot(px - p.x, py - p.y) < 90) M.hint("bắn để mở", p.x, p.y - 16, .8);
    }

    /** cannonballs, gun smoke, coins and bubbles, over the props */
    void drawFx(MapRenderer M) {
        for (double[] f : smoke) {
            if (!M.inViewW(f[0], f[1], 30)) continue;
            double k = f[4] / f[5], r = f[6] * (1 + k * 1.5);
            Cv c = M.lowBegin(f[0] - r - 1, f[1] - r - 1, (int) Math.ceil(r) + 2, (int) Math.ceil(r) + 2);
            c.fillStyle("rgba(190,190,200," + (.45 * (1 - k)) + ")"); c.beginPath(); c.arc(f[0], f[1], r, 0, 7); c.fill();
            M.lowEnd(c);
        }
        for (double[] f : balls) {
            if (!M.inViewW(f[0], f[1], 20)) continue;
            Cv c = M.lowBegin(f[0] - 7, f[1] - 7, 8, 10);
            c.fillStyle("rgba(0,0,0,.3)"); c.beginPath(); c.ellipse(f[0], f[1] + 7, 5, 2, 0, 0, 7); c.fill();
            c.fillStyle("#1a1c20"); c.beginPath(); c.arc(f[0], f[1], 5, 0, 7); c.fill();
            c.fillStyle("rgba(255,255,255,.35)"); c.beginPath(); c.arc(f[0] - 1.6, f[1] - 1.6, 1.6, 0, 7); c.fill();
            M.lowEnd(c);
        }
        for (double[] f : coins) {
            if (!M.inViewW(f[0], f[1], 20)) continue;
            double a = f[6] > f[7] - .3 ? (f[7] - f[6]) / .3 : 1, w = Math.abs(Math.cos(f[6] * 14)) * 4 + 1;
            M.hRa(Math.round(f[0] - w / 2), Math.round(f[1] - f[2] - 2), (int) Math.ceil(w), 4, "#c8901e", a);
            M.hRa(Math.round(f[0] - w / 2), Math.round(f[1] - f[2] - 2), 1, 2, "#fff0a0", a);
        }
        for (double[] e : bub) {
            if (!M.inViewW(e[0], e[1], 60)) continue;
            Cv c = M.lowBegin(e[0] - 10, e[1] - 80, 10, 44);
            c.lineWidth = 1;
            for (int i = 0; i < 3; i++) {
                double ph = (e[2] * .45 + i / 3.0 + e[4]) % 1, x = e[0] + Math.sin(ph * 7 + e[4] * 6) * 3, y = e[1] - ph * 70;
                c.strokeStyle("rgba(200,235,255," + (.6 * (1 - ph)) + ")"); c.beginPath(); c.arc(x, y, 1.5 + ph * 2, 0, 7); c.stroke();
            }
            M.lowEnd(c);
        }
    }
}
