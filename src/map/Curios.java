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

    /** level 5 roar timer, falling dust {x, y, vy, t}, level 4 poison drops */
    private double roarT = 25;
    private final List<double[]> dust = new ArrayList<>(), drops = new ArrayList<>();

    /** level 4 TNT: 16 drops of poison fly out of the new puddle */
    void toxicSpray(double x, double y) {
        for (int i = 0; i < 16; i++) {
            double a = i / 16.0 * 6.28 + rr(-.2, .2), v = rr(60, 170);
            drops.add(new double[]{x, y - 6, Math.cos(a) * v, Math.sin(a) * v * .7, 8, rr(80, 160), 0, 1, i % 3 != 0 ? 1 : 0});
        }
    }

    /** level 3 fountains */
    final Fountain fn;

    Curios(Level L, GameMap gm) {
        this.L = L;
        this.gm = gm;
        li = L.li;
        fn = new Fountain(L, gm);
        if (li == 0) placeGhost();
    }

    // ------------------------------------------------------------ level 1: the friendly ghost in the lobby (web L.ghost)

    /** the ghost picture from the web version (80x80 PNG) */
    private static final String GHOST_PNG = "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";
    private static BufferedImage ghostImg;
    private boolean ghost, follow;
    private double gx, gy, gt, face = 1, pFace = Math.PI / 2, lpx = Double.NaN, lpy;

    private static BufferedImage ghostImg() {
        if (ghostImg == null) {
            try {
                ghostImg = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(java.util.Base64.getDecoder().decode(GHOST_PNG)));
            } catch (Exception e) {
                ghostImg = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
            }
        }
        return ghostImg;
    }

    /** it floats just inside the lobby, 2.2 tiles in from the lobby's door */
    private void placeGhost() {
        Room lb = L.rooms.get(0);
        double sx = 0, sy = 0;
        int n = 0;
        for (int y = 0; y < L.H; y++) for (int x = 0; x < L.W; x++) if (L.doorOf[L.idx(x, y)] == 0) { sx += x; sy += y; n++; }
        if (n == 0) return;
        double dx = (sx / n + .5) * T, dy = (sy / n + .5) * T;
        int ix = (int) Math.signum(Math.round((lb.ccx - dx) / T)), iy = (int) Math.signum(Math.round((lb.ccy - dy) / T));
        if (Math.abs(lb.ccx - dx) > Math.abs(lb.ccy - dy)) iy = 0; else ix = 0;
        gx = dx + ix * 2.2 * T + iy * 2.2 * T;
        gy = dy + iy * 2.2 * T + ix * 2.2 * T;
        ghost = true;
    }

    /** once the player comes close it follows them, floating a little behind (doors never lock, so it never has to wait) */
    private void updateGhost(double dt, double px, double py) {
        if (!Double.isNaN(lpx) && Math.hypot(px - lpx, py - lpy) > .3) pFace = Math.atan2(py - lpy, px - lpx);
        lpx = px;
        lpy = py;
        if (!ghost) return;
        gt += dt;
        if (!follow && Math.hypot(px - gx, py - gy) < 80) {
            follow = true;
            gm.msgMap("Có thứ gì đó bắt đầu đi theo bạn…");
        }
        if (follow) {
            double tx = px - Math.cos(pFace) * 48, ty = py - Math.sin(pFace) * 48 - 14, k = Math.min(1, dt * 2.2);
            gx += (tx - gx) * k;
            gy += (ty - gy) * k;
        }
        if (Math.abs(px - gx) > 4) face = px > gx ? 1 : -1;
    }

    private void drawGhost(MapRenderer M) {
        if (!ghost || !M.inViewW(gx, gy, 40)) return;
        double bob = Math.sin(gt * 3) * 4;
        Cv c = M.lowBegin(gx - 14, gy + 20, 14, 8);
        c.fillStyle("rgba(0,0,0,.18)"); c.beginPath(); c.ellipse(gx, gy + 26, 12, 4, 0, 0, 7); c.fill();
        M.lowEnd(c);
        M.imgW(ghostImg(), gx - 22, gy + bob - 22, 44, 44, .88, face < 0);
    }

    static boolean is(String k) {
        switch (k) {
            case "dracula": case "gclam": case "cannon": case "anchor": case "wreck": case "mermaid": case "treasure": case "helmet": case "fountain":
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
                gm.snd("clam", p.x, p.y);
                return true;
            case "anchor":
            case "wreck":
                p.hit = .12;
                return true;
            case "mermaid":
                p.hit = .1;
                gm.burst(p.x + rr(-8, 8), p.y - rr(10, 50), new String[]{"#4f8f80", "#2c5c54"}, 3, 80, .4);
                for (int i = 0; i < 3; i++) bub.add(new double[]{p.x - 22 + rr(-3, 3), p.y - 62, 0, 1.2, rnd.nextDouble()});
                if (p.sing <= 0) {
                    p.sing = 2.4;
                    gm.snd("song", p.x, p.y);
                }
                return true;
            case "treasure":
                p.hit = .1;
                if (p.cd <= 0) {
                    p.cd = .12;
                    for (int i = 0; i < 3; i++) coins.add(new double[]{p.x + rr(-8, 8), p.y - 6, 4, rr(-70, 70), rr(-20, 30), rr(120, 190), 0, rr(.8, 1.05)});
                    gm.snd("coins", p.x, p.y);
                }
                return true;
            case "helmet":
                p.hit = .12;
                p.hide = 1.6;
                gm.snd("bubbles", p.x, p.y);
                for (int i = 0; i < 4; i++) bub.add(new double[]{p.x + rr(-5, 5), p.y - 10, 0, 1.2, rnd.nextDouble()});
                return true;
            case "dracula":
                p.hit = .1;
                return true;
            case "fountain":
                gm.snd("splash", p.x, p.y);
                fn.poke(p);
                return true;
            default:
                return false;
        }
    }

    private void fire(Prop p) {
        if (p.cd > 0) return;
        p.cd = 1.4;
        p.rec = 1;
        gm.addShake(.3);
        gm.snd("cannon", p.x, p.y);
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
        updateGhost(dt, px, py);
        if (li == 4) { // web: every 40-55 s a roar echoes from the boss room, the camera shakes and dust falls from the ceiling
            roarT -= dt;
            if (roarT <= 0 && L.portal == null) {
                roarT = rr(40, 55);
                gm.addShake(.9);
                gm.msgMap("…tiếng gầm vọng lại từ phía phòng boss");
                for (int i = 0; i < 40; i++) dust.add(new double[]{px + rr(-640, 640), py + rr(-400, 0), rr(40, 90), rr(1, 2)});
            }
        }
        for (Iterator<double[]> it = dust.iterator(); it.hasNext(); ) {
            double[] d = it.next();
            d[1] += d[2] * dt;
            d[3] -= dt;
            if (d[3] <= 0) it.remove();
        }
        for (Iterator<double[]> it = drops.iterator(); it.hasNext(); ) { // {x, y, vx, vy, z, vz, t, life, purple?}
            double[] f = it.next();
            f[6] += dt;
            f[0] += f[2] * dt; f[1] += f[3] * dt; f[5] -= 600 * dt; f[4] += f[5] * dt;
            if (f[4] <= 0) { f[4] = 0; f[2] *= .2; f[3] *= .2; f[5] = 0; }
            if (f[6] >= f[7]) it.remove();
        }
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
                case "fountain":
                    p.ot = Math.max(0, p.ot - dt);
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
                    gm.R().xb.boomSmall(bx, by, gm.timeMap());
                    gm.addShake(.3);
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
                        gm.R().xb.boomSmall(f[0], f[1], gm.timeMap());
                        gm.addShake(.26);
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
        fn.update(dt);
    }

    // ------------------------------------------------------------ lights

    void holes(MapRenderer M, Ambient.HoleFn f) {
        if (li == 2) fn.holes(M, f);
    }

    void glows(MapRenderer M, MapRenderer.GlowFn glow, double time) {
        if (li == 2) fn.glows(M, glow, time);
        for (double[] f : drops) if (f[4] > 0) glow.at(f[0], f[1] - f[4], 14, Util.c("#7ad04a"), .2);
        if (ghost && M.inViewW(gx, gy, 60)) glow.at(gx, gy, 60, Util.c("#d8e0f0"), .18);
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
            case "fountain":
                fn.draw(M, p, x, time);
                break;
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
        fn.drawFx(M);
        for (double[] f : drops) {
            if (!M.inViewW(f[0], f[1], 10)) continue;
            int sz = f[4] > 0 ? 2 : 1;
            M.bR(Math.round(f[0] / 2) * 2, Math.round((f[1] - f[4]) / 2) * 2, sz, sz, f[4] > 0 ? (f[8] > 0 ? "#8a3fc7" : "#7ad04a") : "#5a2a7a");
        }
        for (double[] d : dust) if (M.inViewW(d[0], d[1], 4)) M.hRa(d[0], d[1], 2, 2, "#b4a096", .5);
        drawGhost(M);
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

    // ------------------------------------------------------------ lobby centrepiece (web drawFeature)

    static void drawFeature(MapRenderer M, Prop p, double time) {
        if (!M.inViewW(p.x, p.y, 120)) return;
        int li = M.L.li;
        double x = p.x, y = p.y, f = Math.sin(time * 9) * .5 + Math.sin(time * 13) * .5;
        Cv c = M.lowBegin(x - 50, y - 56, 52, 54);
        c.translate(x, y);
        if (li == 0) { // a giant skull with a fire in its mouth
            c.fillStyle("#cdbf9c"); c.beginPath(); c.arc(0, -6, 30, 0, 7); c.fill(); c.fillRect(-18, 14, 36, 14);
            c.fillStyle("#1a140c"); c.beginPath(); c.ellipse(-11, -8, 7, 8, 0, 0, 7); c.ellipse(11, -8, 7, 8, 0, 0, 7); c.fill();
            c.fillRect(-14, 18, 28, 8);
            c.fillStyle("#ff9a30"); c.beginPath(); c.ellipse(0, 20 + f, 8, 6 + f, 0, 0, 7); c.fill();
            c.fillStyle("#ffe0a0"); c.beginPath(); c.ellipse(0, 21, 3, 3, 0, 0, 7); c.fill();
        } else if (li == 1) { // an old tree stump with roots and leaves
            c.fillStyle("#3b2e20"); c.beginPath(); c.arc(0, 0, 20, 0, 7); c.fill();
            c.strokeStyle("#3b2e20"); c.lineWidth = 6;
            for (int i = 0; i < 5; i++) { double a = i * 1.25; c.beginPath(); c.moveTo(0, 0); c.quadraticCurveTo(Math.cos(a) * 30, Math.sin(a) * 30, Math.cos(a + .3) * 46, Math.sin(a + .3) * 46); c.stroke(); }
            c.fillStyle("rgba(61,107,53,.55)");
            for (double[] q : new double[][]{{-14, -20, 22}, {16, -16, 20}, {0, -30, 18}}) { c.beginPath(); c.arc(q[0], q[1], q[2], 0, 7); c.fill(); }
        } else if (li == 2) { // a scallop shell fountain with a pearl
            c.fillStyle("#2a5a6a"); c.beginPath(); c.ellipse(0, 14, 30, 12, 0, 0, 7); c.fill();
            c.fillStyle("#14507a"); c.beginPath(); c.ellipse(0, 12, 24, 8, 0, 0, 7); c.fill();
            c.fillStyle("#e8d0c0"); c.beginPath(); c.moveTo(0, 6);
            for (int i = 0; i <= 8; i++) { double a = Math.PI + i / 8.0 * Math.PI; c.lineTo(Math.cos(a) * 24, -8 + Math.sin(a) * 26); }
            c.closePath(); c.fill();
            c.strokeStyle("rgba(150,110,100,.6)"); c.lineWidth = 1.5;
            for (int i = 1; i < 8; i++) { double a = Math.PI + i / 8.0 * Math.PI; c.beginPath(); c.moveTo(0, 6); c.lineTo(Math.cos(a) * 23, -8 + Math.sin(a) * 25); c.stroke(); }
            c.fillStyle(Cv.rgba("#e8f4ff", .7 + .3 * Math.sin(time * 2))); c.beginPath(); c.arc(0, -2, 6, 0, 7); c.fill();
            c.fillStyle("#fff"); c.beginPath(); c.arc(-2, -4, 1.8, 0, 7); c.fill();
            c.lineWidth = 1;
            for (int i = 0; i < 6; i++) { double ph = (time * .5 + i / 6.0) % 1; c.strokeStyle("rgba(200,235,255," + (.7 * (1 - ph)) + ")"); c.beginPath(); c.arc(Math.sin(ph * 9 + i) * 5, -10 - ph * 70, 2 + ph * 2.5, 0, 7); c.stroke(); }
        } else if (li == 3) { // a bubbling witch well, and a broken poison tower next to it
            c.fillStyle("#3a3540"); c.beginPath(); c.arc(0, 0, 30, 0, 7); c.fill();
            c.fillStyle("#5a2a80"); c.beginPath(); c.arc(0, 0, 24, 0, 7); c.fill();
            for (int i = 0; i < 5; i++) { double a = time * 1.3 + i * 1.3, rr = (time * 2 + i) % 1; c.fillStyle(Cv.rgba("#B65BD9", 1 - rr)); c.beginPath(); c.arc(Math.cos(a) * 12, Math.sin(a) * 10 - rr * 6, 3 + rr * 4, 0, 7); c.fill(); }
        } else { // a dark heart on a basalt disc (no heartbeat: it does not pulse)
            c.fillStyle("#2a1418"); c.beginPath(); c.arc(0, 6, 34, 0, 7); c.fill();
            c.fillStyle("#8a1020"); c.beginPath(); c.moveTo(0, 16); c.bezierCurveTo(-30, -4, -14, -26, 0, -10); c.bezierCurveTo(14, -26, 30, -4, 0, 16); c.fill();
            c.fillStyle(Cv.rgba("#ff4050", .3)); c.beginPath(); c.arc(-6, -8, 5, 0, 7); c.fill();
        }
        M.lowEnd(c);
        if (li == 3) {
            Cv t = M.lowBegin(x + 56, y - 18, 14, 14);
            t.translate(x + 70, y + 10);
            t.fillStyle("#2e2a36"); t.fillRect(-10, -6, 20, 16);
            t.fillStyle("#453d52"); t.beginPath(); t.arc(-2, -8, 8, Math.PI, 0); t.fill();
            t.strokeStyle("#111"); t.lineWidth = 1; t.beginPath(); t.moveTo(-6, -12); t.lineTo(2, -4); t.stroke();
            M.lowEnd(t);
            M.hint("tháp hỏng", x + 70, y + 34, .9);
        }
    }
}
