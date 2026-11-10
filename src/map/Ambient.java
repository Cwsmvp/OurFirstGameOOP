package map;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The little life of each level, ported from the web version. It is only decoration (never hurts, never blocks):
 * level 1 ghosts drifting through rooms, floating candles and bat swarms; level 2 fireflies, crocodiles in the swamp
 * pools, lily pads and frogs that jump between them; level 3 crabs (shoot them to flip them over), fish schools,
 * jellyfish, hermit crabs, bubbles and a swordfish leaping over each sinkhole; level 4 a flying broom, floating
 * spell books and glowing magic circles; level 5 fire spirits and rising embers.
 */
final class Ambient {
    private static final int T = 32;

    static final class A {
        final String k;
        double x, y, hx, hy, ph, rx, ry, lr, sp, vx, vy, rad, t, dur, z, snap, wait, bob, puff, aAng, face = 1;
        double jx0, jy0, jx1, jy1, jy, H, jd;
        int h, v, dir, ist;
        boolean floor, mv, scared;
        String c, st = "";
        Room r;
        int[] path, g;
        double[] goal;
        A pad, to;
        List<A> pads;
        int gx0, gy0, gx1, gy1;
        A(String k, double x, double y) { this.k = k; this.x = x; this.y = y; }
    }

    static final class Crab {
        double x, y, t, wt, vx, ft, mv, z, vz, life;
        int hits;
        boolean fromReef;
        String st = "idle", c;
    }

    static final class School {
        Room r;
        double x, y, vx, vy, ph, pt, life, scT;
        boolean pop, gone;
        double[][] off;
        String c;
    }

    static final class Fx {
        final String k;
        double x, y, t, life, s = 1, vx, vy, ph;
        String c1, c2;
        Fx(String k, double x, double y, double t, double life) { this.k = k; this.x = x; this.y = y; this.t = t; this.life = life; }
    }

    private final Level L;
    private final int li;
    private final GameMap gm;
    private final Ponds ponds;
    private final Clusters cl;
    /** level 3 reefs: what hides in each reef cluster ({type, x, y, colour, n}) */
    private final Map<Integer, List<Object[]>> hide = new HashMap<>();
    private final Map<Integer, Double> pcd = new HashMap<>();
    private boolean hidDone;
    /** reef critters that popped out: {kind(0 shrimp 1 seahorse 2 puffer 3 octo), x, y, vx, vy, z, vz, t, life, hop, ph, ink} */
    final List<double[]> crit = new ArrayList<>();
    /** octopus ink puffs: {x, y, t, life} */
    final List<double[]> ink = new ArrayList<>();
    final List<A> amb = new ArrayList<>();
    final List<Crab> crabs = new ArrayList<>();
    final List<School> schools = new ArrayList<>();
    final List<double[]> bub = new ArrayList<>();
    final List<Fx> fx = new ArrayList<>();
    final List<double[]> emb = new ArrayList<>(); // x, y, t, life, vx, ph
    private final Random rnd = new Random();
    private double batT = -1, time;
    private static final Map<String, BufferedImage> SPR = new HashMap<>();

    Ambient(Level L, GameMap gm, Ponds ponds, Clusters cl) {
        this.L = L;
        this.gm = gm;
        this.ponds = ponds;
        this.cl = cl;
        li = L.li;
        build();
        if (li == 2) sea();
    }

    private double rr(double a, double b) { return a + rnd.nextDouble() * (b - a); }

    private double[] tilePx(int m) { return new double[]{(m % L.W) * T + 16, (m / L.W) * T + 16}; }

    // ------------------------------------------------------------ building (web buildAmb, swampLife, seaLife)

    private List<int[]> pitGroups() {
        int W = L.W, n = L.tiles.length;
        boolean[] seen = new boolean[n];
        List<int[]> gs = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            if (seen[k] || L.tiles[k] != Level.PIT) continue;
            List<Integer> g = new ArrayList<>();
            List<Integer> q = new ArrayList<>();
            q.add(k);
            seen[k] = true;
            while (!q.isEmpty()) {
                int m = q.remove(q.size() - 1);
                g.add(m);
                for (int d : new int[]{1, -1, W, -W}) {
                    int nn = m + d;
                    if (nn >= 0 && nn < n && !seen[nn] && L.tiles[nn] == Level.PIT) { seen[nn] = true; q.add(nn); }
                }
            }
            int[] a = new int[g.size()];
            for (int i = 0; i < a.length; i++) a[i] = g.get(i);
            gs.add(a);
        }
        return gs;
    }

    private boolean pit(int m) { return m >= 0 && m < L.tiles.length && L.tiles[m] == Level.PIT; }

    private void swampLife(Clusters.R R) {
        int W = L.W;
        List<A> crocs = new ArrayList<>(), pads = new ArrayList<>(), frogs = new ArrayList<>();
        for (int[] g : pitGroups()) {
            if (g.length < 4) continue;
            List<Integer> inner = new ArrayList<>();
            for (int m : g) if (pit(m + 1) && pit(m - 1) && pit(m + W) && pit(m - W)) inner.add(m);
            int[] path;
            if (inner.size() >= 2) { path = new int[inner.size()]; for (int i = 0; i < path.length; i++) path[i] = inner.get(i); } else path = g;
            if (g.length >= 8) {
                int n = g.length >= 30 ? 2 : 1;
                for (int i = 0; i < n; i++) {
                    double[] p = tilePx(path[(int) (R.n() * path.length)]);
                    A a = new A("croc", p[0], p[1]);
                    a.floor = true; a.path = path; a.aAng = ((int) (R.n() * 4)) * Math.PI / 2; a.st = "up"; a.dur = 4 + R.n() * 6; a.ph = R.n() * 6;
                    crocs.add(a);
                }
            }
            // lily pads: 1 per ~4 water tiles, at least a tile apart; a frog sits on some of them
            int want = Math.min(6, 1 + g.length / 4);
            List<A> mine = new ArrayList<>();
            for (int t = 0; t < 40 && mine.size() < want; t++) {
                double[] c = tilePx(g[(int) (R.n() * g.length)]);
                double x = c[0] + (R.n() - .5) * 12, y = c[1] + (R.n() - .5) * 10;
                boolean near = false;
                for (A p : mine) if (Math.hypot(p.x - x, p.y - y) < 30) { near = true; break; }
                if (near) continue;
                A p = new A("lpad", x, y);
                p.floor = true; p.v = (int) (R.n() * 3); p.ph = R.n() * 6;
                mine.add(p);
            }
            pads.addAll(mine);
            int nf = Math.min(mine.size(), g.length >= 16 ? 2 : 1);
            for (int i = 0; i < nf; i++) {
                A p = mine.get(i), f = new A("frog", p.x, p.y);
                f.floor = true; f.pad = p; f.pads = mine; f.g = g; f.st = "sit"; f.dur = 2 + R.n() * 6; f.dir = R.n() < .5 ? -1 : 1; f.ph = R.n() * 6;
                frogs.add(f);
            }
        }
        amb.addAll(crocs);
        amb.addAll(pads);
        amb.addAll(frogs);
    }

    private void seaLife(Clusters.R R) {
        int W = L.W;
        for (int[] g : pitGroups()) {
            if (g.length < 6) continue;
            int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = -1, y1 = -1;
            for (int m : g) { int x = m % W, y = m / W; x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y); }
            A a = new A("sfish", (x0 + x1 + 1) / 2.0 * T, (y0 + y1 + 1) / 2.0 * T);
            a.g = g; a.gx0 = x0; a.gy0 = y0; a.gx1 = x1; a.gy1 = y1; a.st = "wait"; a.dur = 2 + R.n() * 5; a.ph = R.n() * 6;
            amb.add(a);
        }
    }

    private double[] spot(Clusters.R R, Room r, int m) {
        for (int t = 0; t < 30; t++) {
            int tx = r.x0 + m + (int) Math.floor(R.n() * (r.w - 2 * m)), ty = r.y0 + m + (int) Math.floor(R.n() * (r.h - 2 * m));
            if (L.tileAt(tx, ty) != Level.FLOOR || L.owner[L.idx(tx, ty)] != r.id) continue;
            return new double[]{tx * T + 16, ty * T + 16};
        }
        return null;
    }

    private void build() {
        Clusters.R R = Clusters.mkRng(Clusters.H2(L.W * 7 + li, L.H * 13 + (L.rooms.size() * 31)));
        if (li == 1) swampLife(R);
        if (li == 2) seaLife(R);
        for (Room r : L.rooms) {
            int big = "large".equals(r.type) || "boss".equals(r.type) ? 1 : 0;
            if (li == 0) {
                if (!"lobby".equals(r.type) && R.n() < .75) {
                    double[] s = spot(R, r, 3);
                    if (s != null) { A a = new A("wghost", s[0], s[1]); a.hx = s[0]; a.hy = s[1]; a.ph = R.n() * 6; a.rx = 40 + R.n() * 60; a.ry = 20 + R.n() * 26; a.lr = 30; amb.add(a); }
                }
                for (int g = 0; g < 1 + big; g++) {
                    double[] s = spot(R, r, 2);
                    if (s == null) continue;
                    for (int i = 0; i < 3; i++) {
                        A a = new A("fcandle", s[0] + (i - 1) * 14 + R.n() * 6, s[1] + (i == 1 ? -8 : 0));
                        a.ph = R.n() * 6; a.h = 4 + (int) (R.n() * 3); a.lr = 46;
                        amb.add(a);
                    }
                }
            } else if (li == 1) {
                for (int i = 0; i < 6 + big * 4; i++) {
                    double[] s = spot(R, r, 1);
                    if (s != null) { A a = new A("ffly", s[0], s[1]); a.hx = s[0]; a.hy = s[1]; a.ph = R.n() * 6; a.sp = .6 + R.n() * .8; a.lr = 18; amb.add(a); }
                }
            } else if (li == 2) {
                if (!"secret".equals(r.type)) for (int i = 0; i < 2 + big; i++) {
                    double[] s = spot(R, r, 2);
                    if (s != null) { A a = new A("jelly", s[0], s[1]); a.ph = R.n() * 6; a.c = R.n() < .5 ? "#ff9ad8" : "#7fe0ff"; a.vx = (R.n() - .5) * 14; a.r = r; a.lr = 34; amb.add(a); }
                }
                for (int i = 0; i < 1 + big; i++) {
                    double[] s = spot(R, r, 2);
                    if (s != null) { A a = new A("hcrab", s[0], s[1]); a.ph = R.n() * 6; a.dir = R.n() < .5 ? -1 : 1; a.ist = 0; a.t = R.n() * 3; a.r = r; amb.add(a); }
                }
            } else if (li == 3) {
                if (R.n() < .6) {
                    double[] s = spot(R, r, 3);
                    if (s != null) { A a = new A("broom", s[0], s[1]); a.hx = s[0]; a.hy = s[1]; a.ph = R.n() * 6; a.rad = 30 + R.n() * 30; amb.add(a); }
                }
                for (int i = 0; i < 1 + big; i++) {
                    double[] s = spot(R, r, 2);
                    if (s != null) { A a = new A("sbook", s[0], s[1]); a.ph = R.n() * 6; a.lr = 30; amb.add(a); }
                }
                if (!"lobby".equals(r.type) && R.n() < .7) {
                    double[] s = spot(R, r, 3);
                    if (s != null && Math.hypot(s[0] - r.ccx, s[1] - r.ccy) > 3 * T) {
                        boolean near = false;
                        for (Prop p : L.props) if (p.block && Math.hypot(p.x - s[0], p.y - s[1]) < 60) { near = true; break; }
                        if (!near) { A a = new A("mcirc", s[0], s[1]); a.ph = R.n() * 6; a.floor = true; a.lr = 64; amb.add(a); }
                    }
                }
            } else {
                for (int g = 0; g < 2 + big; g++) {
                    double[] s = spot(R, r, 2);
                    if (s == null) continue;
                    int n = 2 + (int) (R.n() * 3);
                    for (int i = 0; i < n; i++) { A a = new A("fspirit", s[0], s[1]); a.hx = s[0] + (R.n() - .5) * 30; a.hy = s[1] + (R.n() - .5) * 20; a.ph = R.n() * 6; a.lr = 38; amb.add(a); }
                }
            }
        }
    }

    // level 3 crabs, fish schools and bubbles (from the web level generator)
    private boolean okT(int tx, int ty) {
        for (int[] d : new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) if (L.tileAt(tx + d[0], ty + d[1]) != Level.FLOOR || L.owner[L.idx(tx + d[0], ty + d[1])] == Level.INNER) return false;
        return true;
    }

    private boolean nearDoor(int tx, int ty, int d) {
        for (int y = ty - d; y <= ty + d; y++) for (int x = tx - d; x <= tx + d; x++) if (x >= 0 && y >= 0 && x < L.W && y < L.H && L.doorOf[L.idx(x, y)] >= 0) return true;
        return false;
    }

    private double[] rspot(Clusters.R G, Room r, int m, double minC) {
        for (int t = 0; t < 40; t++) {
            int tx = r.x0 + m + (int) Math.floor(G.n() * (r.w - 2 * m)), ty = r.y0 + m + (int) Math.floor(G.n() * (r.h - 2 * m));
            if (!okT(tx, ty) || nearDoor(tx, ty, 2)) continue;
            double x = tx * T + 16, y = ty * T + 16;
            if (Math.hypot(x - r.ccx, y - r.ccy) < minC * T || ponds.inAny(x, y, T * .8)) continue;
            if ("lobby".equals(r.type) && Math.hypot(x - L.spawnX, y - L.spawnY) < 3 * T) continue;
            return new double[]{x, y};
        }
        return null;
    }

    private void sea() {
        Clusters.R G = Clusters.mkRng(Clusters.H2(L.W * 11 + 5, L.H * 17 + L.rooms.size()));
        String[] cc = {"#c8452a", "#d8642a", "#b8352a", "#e07a3a"}, fc = {"#f0c040", "#7fd0ff", "#ff8a5a", "#c0e0f0"};
        for (Room r : L.rooms) {
            if ("secret".equals(r.type)) continue;
            int nc = "lobby".equals(r.type) ? 2 : "boss".equals(r.type) ? 3 : 2 + (int) Math.floor(G.n() * 3);
            for (int k = 0; k < nc; k++) {
                double[] s = rspot(G, r, 1, 1.5);
                if (s != null && !gm.solidMap(s[0], s[1], 6)) {
                    Crab c = new Crab();
                    c.x = s[0]; c.y = s[1]; c.t = G.n() * 5; c.wt = G.n() * 2; c.c = cc[(int) (G.n() * 4)];
                    crabs.add(c);
                }
            }
            for (int k = 0; k < 4; k++) {
                double[] s = rspot(G, r, 1, 1);
                if (s != null) bub.add(new double[]{s[0] + (G.n() - .5) * 20, s[1] + (G.n() - .5) * 20, G.n()});
            }
            if (!"boss".equals(r.type)) {
                int n = "lobby".equals(r.type) ? 1 : 1 + (int) Math.floor(G.n() * 2);
                for (int k = 0; k < n; k++) {
                    int m = 5 + (int) Math.floor(G.n() * 3);
                    double[][] off = new double[m][];
                    for (int i = 0; i < m; i++) off[i] = new double[]{(G.n() - .5) * 30, (G.n() - .5) * 20, G.n() * 6};
                    School s = new School();
                    s.r = r; s.x = r.ccx + (G.n() - .5) * r.w * T * .5; s.y = r.ccy + (G.n() - .5) * r.h * T * .5; s.vx = (G.n() - .5) * 60; s.vy = (G.n() - .5) * 40; s.ph = G.n() * 6; s.off = off;
                    s.c = fc[(int) (G.n() * 4)];
                    schools.add(s);
                }
            }
        }
        for (Level.Corridor c : L.corridors) for (int[] t : c.tiles) if (t[2] != 1 && t[3] % 7 == 3) bub.add(new double[]{t[0] * T + 16, t[1] * T + 16, G.n()});
    }

    // ------------------------------------------------------------ reactions

    private void flipCrab(Crab c) {
        if (c.st.equals("gone") || c.st.equals("dig")) return;
        c.hits++;
        if (c.hits >= 3) { c.st = "dig"; c.ft = .6; gm.burst(c.x, c.y, new String[]{"#c9b48a", "#8a7a5a"}, 5, 60, 1); }
        else { c.st = "flip"; c.ft = 1.1; }
    }

    /** a bullet step at map point (x, y): returns true when a crab stopped it */
    boolean bullet(double x, double y) {
        if (li == 1) {
            for (A a : amb) {
                if (a.k.equals("frog")) { if (a.st.equals("sit") && Math.hypot(x - a.x, y - a.y) < 22) a.scared = true; continue; }
                if (!a.k.equals("croc") || a.st.equals("under")) continue;
                double hx = a.x + Math.cos(a.aAng) * 22, hy = a.y + Math.sin(a.aAng) * 22;
                if (Math.hypot(x - hx, y - hy) < 14 || Math.hypot(x - a.x, y - a.y) < 14) {
                    a.st = "under"; a.t = 0; a.dur = 2.2 + rnd.nextDouble() * 1.5;
                    Fx f = new Fx("ripple", a.x, a.y, 0, .8); f.s = 1.3; fx.add(f);
                    gm.burst(a.x, a.y, new String[]{"#3a5a2a", "#5a7a3a", "#2a3a1c"}, 6, 90, .5);
                }
            }
        }
        for (Crab c : crabs) {
            if (!c.st.equals("gone") && !c.st.equals("dig") && Math.abs(c.x - x) < 10 && Math.abs(c.y - y) < 9) { flipCrab(c); return true; }
        }
        if (li == 2) { // fish scatter from a passing bullet; a small critter that is hit pops into bubbles
            for (School s : schools) {
                double dx = s.x - x, dy = s.y - y;
                if (dx * dx + dy * dy > 34 * 34) continue;
                double a = Math.atan2(dy, dx);
                s.vx = Math.cos(a) * 280; s.vy = Math.sin(a) * 280;
                if (time > s.scT) { s.scT = time + .4; for (double[] o : s.off) if (rnd.nextDouble() < .4) tempBub(s.x + o[0], s.y + o[1], .9); }
            }
            for (double[] q : crit) if ((q[1] - x) * (q[1] - x) + (q[2] - q[5] - y) * (q[2] - q[5] - y) < 100) { q[7] = Math.max(q[7], q[8] - .02); return true; }
        }
        return false;
    }

    /** a swing or a blast: crabs inside flip, fish flee */
    void blast(double x, double y, double R) {
        for (Crab c : crabs) if (!c.st.equals("gone") && Math.hypot(c.x - x, c.y - y) < R) flipCrab(c);
        for (School s : schools) {
            double dd = Math.hypot(s.x - x, s.y - y);
            if (dd < R + 40) { double a = Math.atan2(s.y - y, s.x - x); s.vx += Math.cos(a) * 260; s.vy += Math.sin(a) * 260; }
        }
    }

    // ------------------------------------------------------------ update

    private void moveCrab(Crab c, double dx, double dy) {
        if (!gm.solidMap(c.x + dx, c.y, 5)) c.x += dx;
        if (!gm.solidMap(c.x, c.y + dy, 5)) c.y += dy;
    }

    void update(double dt, double px, double py, double time) {
        this.time = time;
        for (A a : amb) {
            if (Math.abs(a.x - px) > 760 || Math.abs(a.y - py) > 520) continue;
            a.t += dt;
            switch (a.k) {
                case "ffly": {
                    double s = a.sp;
                    a.x = a.hx + Math.sin(time * .7 * s + a.ph) * 26 + Math.sin(time * 1.9 * s + a.ph * 2) * 8;
                    a.y = a.hy + Math.cos(time * .6 * s + a.ph) * 18 + Math.sin(time * 2.3 * s + a.ph) * 6;
                    break;
                }
                case "jelly": {
                    a.y -= (8 + Math.max(0, Math.sin(time * 2 + a.ph)) * 18) * dt;
                    a.x += a.vx * dt + Math.sin(time * .8 + a.ph) * 6 * dt;
                    Room r = a.r;
                    if (a.y < r.y0 * T + T) { a.y = (r.y0 + r.h) * T - T; a.x = r.x0 * T + T * 2 + rnd.nextDouble() * (r.w - 4) * T; }
                    if (a.x < r.x0 * T + T || a.x > (r.x0 + r.w) * T - T) a.vx = -a.vx;
                    break;
                }
                case "hcrab": {
                    double d = Math.hypot(px - a.x, py - a.y);
                    if (d < 56) { a.ist = 1; a.t = 0; } else if (a.ist == 1 && a.t > 2.2) a.ist = 0;
                    if (a.ist == 0) {
                        double nx = a.x + a.dir * 10 * dt;
                        int tx = (int) Math.floor(nx / T), ty = (int) Math.floor(a.y / T);
                        if (!gm.solidMap(nx, a.y, 5) && tx >= 0 && ty >= 0 && tx < L.W && ty < L.H && L.owner[L.idx(tx, ty)] == a.r.id) a.x = nx; else a.dir = -a.dir;
                        if (rnd.nextDouble() < dt * .3) a.dir = -a.dir;
                    }
                    break;
                }
                case "broom":
                    a.x = a.hx + Math.cos(time * .5 + a.ph) * a.rad;
                    a.y = a.hy + Math.sin(time * .5 + a.ph) * a.rad * .5;
                    if (rnd.nextDouble() < dt * 3) gm.burst(a.x + rr(-8, 8), a.y - 12, new String[]{"#c8a050", "#e8d8a0"}, 1, 20, .4);
                    break;
                case "croc": updCroc(a, dt, px, py); break;
                case "sfish": updSFish(a, dt); break;
                case "frog": updFrog(a, dt, px, py); break;
                case "wghost": {
                    double t = time * .3 + a.ph;
                    a.x = a.hx + Math.sin(t) * a.rx;
                    a.y = a.hy + Math.sin(t * 1.7) * a.ry;
                    a.face = Math.cos(t) > 0 ? 1 : -1;
                    break;
                }
                case "fspirit":
                    a.x = a.hx + Math.cos(time * 1.3 + a.ph) * 14;
                    a.y = a.hy + Math.sin(time * 1.7 + a.ph) * 8;
                    break;
                default:
                    break;
            }
        }
        // level 1: a small swarm of bats crosses the room now and then
        if (li == 0) {
            if (batT < 0) batT = rr(4, 8);
            batT -= dt;
            if (batT <= 0) {
                batT = rr(5, 9);
                Room cr = L.roomOf(px, py);
                if (cr != null) {
                    int dir = rnd.nextDouble() < .5 ? 1 : -1;
                    double y0 = (cr.y0 + 1 + rnd.nextDouble() * (cr.h - 2)) * T, x0 = dir > 0 ? cr.x0 * T : (cr.x0 + cr.w) * T;
                    int n = 4 + (int) (rnd.nextDouble() * 3);
                    for (int i = 0; i < n; i++) {
                        Fx f = new Fx("bat", x0 + rr(-20, 20), y0 + rr(-24, 24), 0, rr(2.4, 3.4));
                        f.vx = dir * rr(160, 220); f.vy = rr(-30, 30); f.ph = rnd.nextDouble() * 6;
                        fx.add(f);
                    }
                }
            }
        }
        // level 5: embers drift up
        if (li == 4) {
            if (emb.size() < 100 && rnd.nextDouble() < dt * 32) {
                Room r = L.roomOf(px, py);
                double x = r != null ? (r.x0 + rnd.nextDouble() * r.w) * T : px + rr(-300, 300), y = r != null ? (r.y0 + rnd.nextDouble() * r.h) * T : py + rr(-200, 200);
                emb.add(new double[]{x, y, 0, rr(1.6, 3), rr(-8, 8), rnd.nextDouble() * 6});
            }
            for (Iterator<double[]> it = emb.iterator(); it.hasNext(); ) {
                double[] e = it.next();
                e[2] += dt; e[1] -= 26 * dt; e[0] += (e[4] + Math.sin(e[2] * 3 + e[5]) * 14) * dt;
                if (e[2] >= e[3]) it.remove();
            }
        }
        if (li == 2) { hideCritters(); updateCrabs(dt, px, py); updateSchools(dt, px, py); updateCrit(dt); rehide(dt, px, py); }
        for (Iterator<Fx> it = fx.iterator(); it.hasNext(); ) {
            Fx f = it.next();
            f.t += dt;
            if (f.k.equals("bat")) {
                f.vx += Math.sin(f.t * 9 + f.ph) * 300 * dt; f.vy += Math.cos(f.t * 7 + f.ph) * 300 * dt;
                f.x += f.vx * dt; f.y += f.vy * dt;
            }
            if (f.t >= f.life) it.remove();
        }
    }

    private void ripple(double x, double y, double t, double life, double s) { Fx f = new Fx("ripple", x, y, t, life); f.s = s; fx.add(f); }

    private void splash(double x, double y, double life, double s, String c1, String c2) { Fx f = new Fx("splash", x, y, 0, life); f.s = s; f.c1 = c1; f.c2 = c2; fx.add(f); }

    private void updCroc(A a, double dt, double px, double py) {
        if (a.snap > 0) a.snap -= dt;
        if (a.st.equals("up") && a.t > a.dur) { a.st = "eyes"; a.t = 0; a.dur = 3 + rnd.nextDouble() * 3; }
        else if (a.st.equals("eyes") && a.t > a.dur) { a.st = rnd.nextDouble() < .45 ? "under" : "up"; a.t = 0; a.dur = a.st.equals("under") ? 2 + rnd.nextDouble() * 2 : 5 + rnd.nextDouble() * 6; }
        else if (a.st.equals("under") && a.t > a.dur) {
            double[] p = tilePx(a.path[(int) (rnd.nextDouble() * a.path.length)]);
            a.x = p[0]; a.y = p[1]; a.st = "eyes"; a.t = 0; a.dur = 2 + rnd.nextDouble() * 2;
            ripple(a.x, a.y, 0, .8, 1);
        }
        if (a.st.equals("under")) return;
        if (a.goal == null || Math.hypot(a.goal[0] - a.x, a.goal[1] - a.y) < 4) {
            a.goal = tilePx(a.path[(int) (rnd.nextDouble() * a.path.length)]);
            a.wait = rnd.nextDouble() < .5 ? 1 + rnd.nextDouble() * 3 : 0;
        }
        if (a.wait > 0) { a.wait -= dt; a.mv = false; return; }
        double dx = a.goal[0] - a.x, dy = a.goal[1] - a.y;
        boolean hz = Math.abs(dx) > Math.abs(dy);
        a.aAng = hz ? (dx > 0 ? 0 : Math.PI) : (dy > 0 ? Math.PI / 2 : -Math.PI / 2);
        double sp = 11, nx = a.x + (hz ? Math.signum(dx) * Math.min(Math.abs(dx), sp * dt) : 0), ny = a.y + (hz ? 0 : Math.signum(dy) * Math.min(Math.abs(dy), sp * dt));
        if (L.tileAt((int) Math.floor(nx / T), (int) Math.floor(ny / T)) == Level.PIT) { a.x = nx; a.y = ny; a.mv = true; } else { a.goal = null; a.mv = false; }
        if (a.st.equals("up") && !(a.snap > 0) && Math.hypot(px - a.x, py - a.y) < 56 && rnd.nextDouble() < dt * 1.2) a.snap = .5;
    }

    private boolean padTaken(A self, A p) {
        for (A o : amb) if (o.k.equals("frog") && o != self && (o.pad == p || o.to == p)) return true;
        return false;
    }

    private void frogJump(A a, double tx, double ty, A pad) {
        a.st = "jump"; a.t = 0; a.jx0 = a.x; a.jy0 = a.y; a.jx1 = tx; a.jy1 = ty; a.to = pad; a.dir = tx >= a.x ? 1 : -1;
        a.dur = .42 + Math.min(.25, Math.hypot(tx - a.x, ty - a.y) / 300);
        if (a.pad != null) a.pad.bob = .25;
        a.pad = null;
    }

    private double[] waterSpot(A a) {
        for (int t = 0; t < 20; t++) {
            double[] c = tilePx(a.g[(int) (rnd.nextDouble() * a.g.length)]);
            double x = c[0] + rr(-8, 8), y = c[1] + rr(-8, 8), d = Math.hypot(x - a.x, y - a.y);
            if (d < 20 || d > 70 || L.tileAt((int) Math.floor(x / T), (int) Math.floor(y / T)) != Level.PIT) continue;
            boolean near = false;
            for (A p : a.pads) if (Math.hypot(p.x - x, p.y - y) < 16) { near = true; break; }
            if (near) continue;
            return new double[]{x, y};
        }
        return null;
    }

    private void updFrog(A a, double dt, double px, double py) {
        switch (a.st) {
            case "sit": {
                a.x = a.pad.x; a.y = a.pad.y;
                boolean scare = Math.hypot(px - a.x, py - a.y) < 64 || a.scared;
                a.scared = false;
                if (a.t > a.dur || scare) {
                    List<A> free = new ArrayList<>();
                    for (A p : a.pads) if (p != a.pad && !padTaken(a, p) && Math.hypot(p.x - a.x, p.y - a.y) < 80) free.add(p);
                    if (!scare && !free.isEmpty() && rnd.nextDouble() < .35) { A p = free.get((int) (rnd.nextDouble() * free.size())); frogJump(a, p.x, p.y, p); }
                    else { double[] w = waterSpot(a); if (w != null) frogJump(a, w[0], w[1], null); else { a.t = 0; a.dur = 2 + rnd.nextDouble() * 4; } }
                }
                break;
            }
            case "jump": {
                double k = Math.min(1, a.t / a.dur);
                a.x = a.jx0 + (a.jx1 - a.jx0) * k; a.y = a.jy0 + (a.jy1 - a.jy0) * k;
                a.z = Math.sin(k * Math.PI) * (14 + Math.hypot(a.jx1 - a.jx0, a.jy1 - a.jy0) * .15);
                if (k >= 1) {
                    a.z = 0;
                    if (a.to != null) { a.pad = a.to; a.to = null; a.pad.bob = .35; a.st = "sit"; a.t = 0; a.dur = 3 + rnd.nextDouble() * 7; ripple(a.x, a.y + 3, 0, .6, 1); }
                    else {
                        a.st = "under"; a.t = 0; a.dur = 2.5 + rnd.nextDouble() * 4;
                        splash(a.x, a.y, .55, 1, null, null); ripple(a.x, a.y, 0, .9, 1.4); ripple(a.x, a.y, -.18, .9, 1.15); ripple(a.x, a.y, -.36, .8, .85);
                    }
                }
                break;
            }
            case "under": {
                if (a.t > a.dur) {
                    List<A> free = new ArrayList<>();
                    for (A p : a.pads) if (!padTaken(a, p)) free.add(p);
                    if (free.isEmpty()) { a.t = 0; return; }
                    A p = free.get((int) (rnd.nextDouble() * free.size()));
                    double ang = rnd.nextDouble() * 6.283, x = p.x + Math.cos(ang) * 20, y = p.y + Math.sin(ang) * 12;
                    if (L.tileAt((int) Math.floor(x / T), (int) Math.floor(y / T)) != Level.PIT) { x = p.x + (p.x > a.x ? -20 : 20); y = p.y; }
                    a.x = x; a.y = y; a.st = "peek"; a.t = 0; a.dur = .9 + rnd.nextDouble() * 1.2; a.to = p; a.dir = p.x >= x ? 1 : -1;
                    ripple(x, y, 0, .6, 1);
                }
                break;
            }
            case "peek":
                if (a.t > a.dur) { A p = a.to; a.st = "sit"; frogJump(a, p.x, p.y, p); }
                break;
            default:
                break;
        }
        if (a.st.equals("sit")) {
            a.puff = Math.max(0, a.puff - dt);
            if (a.puff <= 0 && rnd.nextDouble() < dt * .12) a.puff = .9;
        }
    }

    private void updSFish(A a, double dt) {
        if (a.st.equals("wait")) {
            if (a.t < a.dur) return;
            Map<Integer, int[]> rows = new HashMap<>();
            for (int m : a.g) { int y = m / L.W, x = m % L.W; int[] r = rows.computeIfAbsent(y, q -> new int[]{Integer.MAX_VALUE, -1}); r[0] = Math.min(r[0], x); r[1] = Math.max(r[1], x); }
            List<Integer> ys = new ArrayList<>();
            for (Map.Entry<Integer, int[]> e : rows.entrySet()) if (e.getValue()[1] - e.getValue()[0] >= 1) ys.add(e.getKey());
            if (ys.isEmpty()) { a.t = 0; return; }
            int y = ys.get((int) (rnd.nextDouble() * ys.size()));
            int[] r = rows.get(y);
            double span = Math.min((r[1] - r[0] + 1) * T - 24, 200), cx = ((r[0] + r[1] + 1) / 2.0) * T + rr(-20, 20) * (span > 120 ? 1 : 0);
            int dir = rnd.nextDouble() < .5 ? 1 : -1;
            a.jx0 = cx - dir * span / 2; a.jx1 = cx + dir * span / 2; a.jy = y * T + 16; a.H = 26 + span * .16; a.jd = .55 + span / 320; a.st = "jump"; a.t = 0; a.x = a.jx0; a.y = a.jy;
            splash(a.jx0, a.jy, .55, 1, "#e8f8ff", "#6ab8e0"); ripple(a.jx0, a.jy, 0, .9, 1.3);
            return;
        }
        double u = Math.min(1, a.t / a.jd);
        a.x = a.jx0 + (a.jx1 - a.jx0) * u; a.y = a.jy; a.z = a.H * 4 * u * (1 - u);
        if (u >= 1) {
            a.st = "wait"; a.t = 0; a.dur = 3 + rnd.nextDouble() * 6; a.z = 0;
            splash(a.jx1, a.jy, .6, 1.2, "#e8f8ff", "#6ab8e0"); ripple(a.jx1, a.jy, 0, .9, 1.4); ripple(a.jx1, a.jy, -.2, .9, 1);
        }
    }

    private void updateCrabs(double dt, double px, double py) {
        for (Crab c : crabs) {
            if (c.st.equals("gone")) continue;
            c.t += dt;
            if (c.vz != 0 || c.z > 0) { c.vz -= 700 * dt; c.z += c.vz * dt; if (c.z <= 0) { c.z = 0; c.vz = 0; } }
            if (c.st.equals("dig")) { c.ft -= dt; if (c.ft <= 0) c.st = "gone"; continue; }
            if (c.st.equals("flip")) { c.ft -= dt; if (c.ft <= 0) { c.st = "flee"; c.ft = 1.5; } continue; }
            double d = Math.hypot(px - c.x, py - c.y);
            if (d < 85 && c.st.equals("idle")) { c.st = "flee"; c.ft = 1.2; }
            if (c.st.equals("flee")) {
                double a = Math.atan2(c.y - py, c.x - px) + Math.sin(c.t * 7) * .4, ox = c.x, oy = c.y;
                moveCrab(c, Math.cos(a) * 140 * dt, Math.sin(a) * 140 * dt);
                c.mv = Math.hypot(c.x - ox, c.y - oy) / dt;
                c.ft -= dt;
                if (c.ft <= 0) { if (d < 85) c.ft = .6; else { c.st = "idle"; c.wt = rr(.5, 2); } }
            } else {
                c.wt -= dt;
                if (c.wt <= 0) { c.wt = rr(1, 3); c.vx = rnd.nextDouble() < .6 ? rr(-45, 45) : 0; }
                double ox = c.x;
                moveCrab(c, c.vx * dt, 0);
                c.mv = Math.abs(c.x - ox) / dt;
                if (c.x == ox) c.vx = -c.vx * .5;
            }
        }
    }

    private void updateSchools(double dt, double px, double py) {
        for (School s : schools) {
            Room r = s.r;
            double d = Math.hypot(px - s.x, py - s.y), sp = 40;
            if (d < 90) { double a = Math.atan2(s.y - py, s.x - px); s.vx += Math.cos(a) * 320 * dt; s.vy += Math.sin(a) * 320 * dt; sp = 140; }
            s.vx += Math.sin(time * .7 + s.ph) * 20 * dt; s.vy += Math.cos(time * .5 + s.ph) * 14 * dt;
            double m = Math.hypot(s.vx, s.vy);
            if (m == 0) m = 1;
            double nm = m + (sp - m) * Math.min(1, dt * 2);
            s.vx = s.vx / m * nm; s.vy = s.vy / m * nm;
            s.x += s.vx * dt; s.y += s.vy * dt;
            double x0 = (r.x0 + 1.5) * T, x1 = (r.x0 + r.w - 1.5) * T, y0 = (r.y0 + 1.5) * T, y1 = (r.y0 + r.h - 1.5) * T;
            if (s.x < x0) { s.x = x0; s.vx = Math.abs(s.vx); }
            if (s.x > x1) { s.x = x1; s.vx = -Math.abs(s.vx); }
            if (s.y < y0) { s.y = y0; s.vy = Math.abs(s.vy); }
            if (s.y > y1) { s.y = y1; s.vy = -Math.abs(s.vy); }
        }
    }

    // ------------------------------------------------------------ lights

    interface HoleFn { void at(double x, double y, double r, double a); }

    private static final Map<String, Object[]> AMBC = new HashMap<>();
    static {
        AMBC.put("wghost", new Object[]{"#a8b8ff", .12}); AMBC.put("fcandle", new Object[]{"#ffb050", .22}); AMBC.put("ffly", new Object[]{"#d0ff60", .3});
        AMBC.put("jelly", new Object[]{null, .22}); AMBC.put("sbook", new Object[]{"#c080ff", .22}); AMBC.put("mcirc", new Object[]{"#a050ff", .14}); AMBC.put("fspirit", new Object[]{"#ff7a20", .3});
    }

    private double lightY(A a) {
        switch (a.k) {
            case "fcandle": return a.y - 20;
            case "sbook": return a.y - 12;
            case "fspirit": return a.y - 6;
            case "wghost": return a.y - 28;
            default: return a.y;
        }
    }

    void holes(MapRenderer M, HoleFn f) {
        for (A a : amb) if (a.lr > 0 && M.inViewW(a.x, a.y, a.lr)) f.at(a.x, lightY(a), a.lr * 1.4, a.k.equals("ffly") ? .35 : .6);
    }

    void glows(MapRenderer M, MapRenderer.GlowFn f, double time) {
        for (A a : amb) {
            if (a.lr <= 0 || !M.inViewW(a.x, a.y, a.lr)) continue;
            Object[] c = AMBC.get(a.k);
            if (c == null) continue;
            double al = (Double) c[1] * (a.k.equals("ffly") ? (.5 + .5 * Math.sin(time * 3 + a.ph * 4)) : a.k.equals("mcirc") ? (.6 + .4 * Math.sin(time * 2 + a.ph)) : 1);
            f.at(a.x, lightY(a), a.lr, Util.c(c[0] != null ? (String) c[0] : a.c), al);
        }
    }

    // ------------------------------------------------------------ sprites

    private static BufferedImage lpad(int v) {
        return SPR.computeIfAbsent("lpad" + v, q -> {
            WallDeco.SP P = new WallDeco.SP(16, 10);
            P.e(8, 5, 7.5, 4.6, "#2a5a22"); P.e(8, 4.6, 6.8, 4, "#3a7a2a"); P.e(7.4, 4.2, 4.4, 2.6, "#4a8a32");
            for (int[] p : new int[][]{{4, 3}, {12, 3}, {3, 6}, {13, 6}, {8, 8}}) P.p(p[0], p[1], "#2e6a26");
            P.r(8, 0, 1, 4, "#1e2e16"); P.r(9, 1, 1, 3, "#1e2e16"); P.p(8, 4, "#5a9a3a");
            if (v == 1) { P.r(10, 5, 3, 2, "#e8a8c8"); P.p(11, 4, "#f4d0e0"); P.p(11, 5, "#ffcc30"); }
            return P.img("#14200c");
        });
    }

    private static BufferedImage frog(int f) {
        return SPR.computeIfAbsent("frog" + f, q -> {
            WallDeco.SP P = new WallDeco.SP(12, 10);
            String G = "#4a8a32", D = "#2e6a22", B = "#c8d070";
            P.r(0, 7, 3, 2, D); P.r(9, 7, 3, 2, D); P.e(6, 6, 4.8, 3.2, G); P.r(3, 4, 6, 1, "#6aaa42"); P.p(5, 6, D); P.p(7, 7, D); P.p(4, 7, D);
            P.r(1, 1, 4, 3, G); P.r(7, 1, 4, 3, G);
            if (f == 2) { P.r(2, 2, 2, 1, D); P.r(8, 2, 2, 1, D); } else { P.r(2, 1, 2, 2, "#ffcc30"); P.r(8, 1, 2, 2, "#ffcc30"); P.p(3, 2, "#141008"); P.p(8, 2, "#141008"); }
            P.r(3, 8, 6, 1, B);
            if (f == 1) { P.e(6, 8.4, 2.8, 1.4, "#e0e090"); P.p(5, 8, "#f4f4c0"); }
            P.r(4, 9, 1, 1, D); P.r(7, 9, 1, 1, D);
            return P.img("#0e1a08");
        });
    }

    private static BufferedImage frogJ() {
        return SPR.computeIfAbsent("frogj", q -> {
            WallDeco.SP P = new WallDeco.SP(16, 8);
            String G = "#4a8a32", D = "#2e6a22";
            P.r(0, 5, 4, 1, D); P.r(1, 6, 4, 1, D); P.r(2, 4, 3, 1, D);
            P.e(8, 4, 4.6, 2.4, G); P.r(6, 2, 5, 1, "#6aaa42"); P.r(11, 1, 3, 2, G); P.r(12, 1, 1, 1, "#ffcc30"); P.p(13, 1, "#141008"); P.r(5, 6, 6, 1, "#c8d070"); P.r(12, 5, 3, 1, D); P.r(14, 6, 1, 1, D);
            return P.img("#0e1a08");
        });
    }

    private static BufferedImage sfish() {
        return SPR.computeIfAbsent("sfish", q -> {
            WallDeco.SP P = new WallDeco.SP(34, 13);
            P.r(1, 2, 2, 2, "#2a4a7a"); P.r(0, 1, 2, 1, "#3a5a9a"); P.r(1, 8, 2, 2, "#2a4a7a"); P.r(0, 10, 2, 1, "#3a5a9a"); P.r(2, 4, 3, 4, "#2a4a7a"); P.p(3, 3, "#2a4a7a"); P.p(3, 8, "#2a4a7a");
            P.e(13, 6.5, 9, 3.2, "#b8c4d0"); P.r(5, 5, 16, 1, "#d8e0e8"); P.r(6, 4, 14, 1, "#3a5a8a"); P.r(7, 3, 10, 1, "#2a4a7a"); P.r(8, 8, 12, 1, "#e8f0f4"); P.r(9, 9, 9, 1, "#a8b4c0");
            for (int x = 8; x < 17; x++) { int t = (int) Math.round(4 - Math.sin((x - 8) / 9.0 * Math.PI) * 4); for (int y = t; y < 3; y++) P.p(x, y, (x % 2 == 1) ? "#3a5aa0" : "#2a4a8a"); }
            P.p(12, 0, "#5a7ac0");
            P.ln(21, 6, 33, 6, "#c8d0d8"); P.ln(21, 7, 27, 7, "#8a96a4"); P.p(33, 6, "#ffffff");
            P.p(19, 5, "#101820"); P.p(18, 5, "#e8f0f4"); P.ln(14, 7, 11, 9, "#6a8ab0"); P.p(16, 6, "#7a8a9a");
            return P.img("#0a1420");
        });
    }

    private static BufferedImage fish(int v, int f) {
        return SPR.computeIfAbsent("fish" + v + f, q -> {
            String[][] C = {{"#f0c040", "#ffe080", "#b08020"}, {"#7fd0ff", "#c8f0ff", "#3a8ac0"}, {"#ff8a5a", "#ffc0a0", "#c0502a"}, {"#c0e0f0", "#ffffff", "#7aa0b8"}};
            Map<Character, String> p = new HashMap<>();
            p.put('f', C[v][0]); p.put('F', C[v][1]); p.put('d', C[v][2]); p.put('e', "#101010");
            String[] rows = f == 1 ? new String[]{"....ff...", "t..fFFFf.", "ttfFFFFeF", "t..fffff.", "....dd..."} : new String[]{"....ff...", "...fFFFf.", "ttfFFFFeF", ".tdffffff", "....dd..."};
            return Lamps.rows(rows, p, "#0a1a28");
        });
    }

    private static BufferedImage shellH() {
        return SPR.computeIfAbsent("hshell", q -> {
            WallDeco.SP P = new WallDeco.SP(9, 8);
            P.e(4.5, 4, 4, 3.5, "#c8a070"); P.e(5, 4, 2.6, 2.2, "#a8804a"); P.e(5.4, 4, 1.4, 1.2, "#8a6a40"); P.p(5, 3, "#e8c890"); P.p(2, 2, "#e8c890"); P.p(7, 6, "#6a4a2a");
            return P.img("#2a1a0a");
        });
    }

    /** web sprHD: painted at full map resolution (1 pixel = 1 map unit) with a 2 pixel outline */
    private static BufferedImage ghostH(int f) {
        return SPR.computeIfAbsent("hdghost" + f, q -> {
            int w = 24, h = 28;
            WallDeco.SP P = new WallDeco.SP(w, h);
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
            BufferedImage im = new BufferedImage(w + 4, h + 4, BufferedImage.TYPE_INT_ARGB);
            int oc = Util.c("#2a3458");
            for (int y = -2; y < h + 2; y++) for (int x = -2; x < w + 2; x++) {
                if (P.g(x, y)) continue;
                boolean n = false;
                for (int dy = -2; dy <= 2 && !n; dy++) for (int dx = -2; dx <= 2; dx++) if (Math.abs(dx) + Math.abs(dy) <= 2 && P.g(x + dx, y + dy)) { n = true; break; }
                if (n) im.setRGB(x + 2, y + 2, oc);
            }
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { int v = P.s.g(x, y); if (v != 0) im.setRGB(x + 2, y + 2, v); }
            return Pix.managed(im);
        });
    }

    // ------------------------------------------------------------ drawing

    /** croc, lily pads, frogs and magic circles lie on the floor/water: drawn under the props */
    void drawFloor(MapRenderer M, double time) {
        for (A a : amb) {
            if (!a.floor || !M.inViewW(a.x, a.y, 60) || !M.tileVisible((int) (a.x / T), (int) (a.y / T))) continue;
            switch (a.k) {
                case "croc": drawCroc(M, a, time); break;
                case "lpad": {
                    if (a.bob > 0) a.bob -= 1 / 60.0;
                    double x = Math.round(a.x / 2) * 2, y = Math.round((a.y + (a.bob > 0 ? 2 : 0) + Math.sin(time * .8 + a.ph) * .8) / 2) * 2;
                    M.dSn(lpad(a.v), x, y + 10);
                    break;
                }
                case "frog": drawFrog(M, a, time); break;
                default: drawMCirc(M, a, time);
            }
        }
        for (Fx f : fx) {
            if (f.t < 0 || !M.inViewW(f.x, f.y, 40)) continue;
            if (f.k.equals("ripple")) {
                double k = f.t / f.life, s = f.s;
                Cv c = M.lowBegin(f.x - 22 * s, f.y - 12 * s, (int) Math.ceil(22 * s) + 2, (int) Math.ceil(12 * s) + 2);
                c.strokeStyle((li == 1 ? "rgba(190,220,150," : "rgba(207,235,250,") + (.55 * (1 - k)) + ")"); c.lineWidth = 1.2;
                c.beginPath(); c.ellipse(f.x, f.y, (4 + k * 14) * s, (2 + k * 7) * s, 0, 0, 7); c.stroke();
                M.lowEnd(c);
            } else if (f.k.equals("splash")) {
                double k = f.t / f.life;
                String c1 = f.c1 != null ? f.c1 : "#eef8dc", c2 = f.c2 != null ? f.c2 : "#a8c888";
                for (int i = 0; i < 10; i++) {
                    double an = i / 10.0 * 6.283 + .3, r = 4 + k * 16, z = Math.sin(k * Math.PI) * (7 + (i % 3) * 2);
                    M.bR(Math.round((f.x + Math.cos(an) * r) / 2) * 2, Math.round((f.y + Math.sin(an) * r * .6 - z) / 2) * 2, 1, 1, i % 2 == 1 ? c1 : c2);
                }
                if (k < .45) {
                    int hgt = (int) Math.round((1 - k / .45) * 5);
                    double bx = Math.round(f.x / 2) * 2, by = Math.round(f.y / 2) * 2;
                    for (int j = 0; j < hgt; j++) M.bR(bx, by - 2 * (j + 1), 1, 1, j % 2 == 1 ? c1 : c2);
                    M.bR(bx - 4, by - 2, 1, 1, c1);
                    M.bR(bx + 4, by - 2, 1, 1, c1);
                }
            }
        }
    }

    private void drawCroc(MapRenderer M, A a, double time) {
        double bx = Math.round(a.x / 2) * 2, by = Math.round(a.y / 2) * 2;
        if (a.st.equals("under")) {
            if (Math.floorMod((long) Math.floor(time * 2.5 + a.ph), 4) == 0) { M.bR(bx, by, 1, 1, "#5a7a3a"); M.bR(bx + 6, by - 4, 1, 1, "#4a6a32"); }
            return;
        }
        Cv c = M.lowBegin(bx - 56, by - 56, 56, 56);
        c.smoothing(false);
        c.translate(bx, by);
        c.rotate(Math.round(a.aAng / (Math.PI / 2)) * (Math.PI / 2));
        String SH = "rgba(4,10,2,.42)";
        boolean up = a.st.equals("up");
        int wl = (int) (Math.floor(time * 3 + a.ph) % 2), op = a.snap > 0 ? 1 : 0;
        F(c, -13, -3, 20, 6, SH); F(c, -10, -4, 14, 8, SH); F(c, 7, -3, 10, 6, SH); F(c, -19, -2, 6, 4, SH); F(c, -24, -1, 5, 2, SH);
        for (int[] p : new int[][]{{-9, -6}, {-9, 4}, {2, -6}, {2, 4}}) F(c, p[0], p[1], 2, 2, SH);
        if (a.mv) { F(c, 18 + wl, -3, 1, 1, "#7a9a58"); F(c, 16 + wl, -5, 1, 1, "#6a8a4a"); F(c, 18 + wl, 2, 1, 1, "#7a9a58"); F(c, 16 + wl, 4, 1, 1, "#6a8a4a"); F(c, -26 - wl, 0, 1, 1, "#5a7a3a"); }
        if (up) {
            F(c, -12, -2, 18, 4, "#141416"); F(c, -9, -3, 12, 6, "#141416");
            for (int i = 0; i < 6; i++) {
                int x = -12 + i * 3, o = i % 2;
                F(c, x + o, -3, 2, 1, "#26262a"); F(c, x + 1 - o, 2, 2, 1, "#26262a"); F(c, x + o, -3, 1, 1, "#3e3e44"); F(c, x + 1 - o, 2, 1, 1, "#3e3e44");
                if (i % 2 == 0) { F(c, x + 1, -1, 1, 1, "#2e2e32"); F(c, x + 1, 0, 1, 1, "#1c1c20"); }
            }
            for (int x = -22; x < -13; x += 3) { F(c, x, -1, 2, 2, "#1c1c20"); F(c, x, -1, 1, 1, "#36363c"); }
            for (int i = 0; i < 10; i += 2) { F(c, -14 + i * 2, -4, 1, 1, wl == 1 ? "#2a2a2e" : "#18181c"); F(c, -13 + i * 2, 3, 1, 1, wl == 1 ? "#18181c" : "#2a2a2e"); }
        }
        if (up || a.st.equals("eyes")) {
            if (up) { F(c, 8, -2 - op, 8, 2, "#1a1a1e"); F(c, 8, op, 8, 2, "#101012"); F(c, 9, -2 - op, 6, 1, "#26262a"); F(c, 16, -1 - op, 1, 2, "#1a1a1e"); }
            F(c, 15, -1 - op, 1, 1, "#1a2410"); F(c, 15, op, 1, 1, "#1a2410"); F(c, 14, -1 - op, 1, 1, "#2e2e32");
            if (op == 1) { F(c, 9, -1, 7, 2, "#7a2a26"); for (int x = 9; x < 16; x += 2) { F(c, x, -1, 1, 1, "#f0ecd8"); F(c, x + 1, 0, 1, 1, "#f0ecd8"); } }
            boolean bl = Math.floorMod((long) Math.floor(time * .7 + a.ph), 9) == 0;
            F(c, 5, -4, 3, 2, "#26262a"); F(c, 5, 2, 3, 2, "#26262a"); F(c, 5, -4, 3, 1, "#3e3e44"); F(c, 5, 2, 3, 1, "#3e3e44");
            if (!bl) { F(c, 6, -3, 2, 1, "#ffcc30"); F(c, 6, 2, 2, 1, "#ffcc30"); F(c, 7, -3, 1, 1, "#141008"); F(c, 7, 2, 1, 1, "#141008"); }
            if (!up) { F(c, 4, -5, 1, 1, "#6a8a4a"); F(c, 8, -5, 1, 1, "#6a8a4a"); F(c, 4, 4, 1, 1, "#6a8a4a"); F(c, 8, 4, 1, 1, "#6a8a4a"); }
        }
        M.lowEnd(c);
    }

    private static void F(Cv c, double x, double y, double w, double h, String col) { c.fillStyle(col); c.fillRect(x * 2, y * 2, w * 2, h * 2); }

    private void drawFrog(MapRenderer M, A a, double time) {
        double x = Math.round(a.x / 2) * 2, y = Math.round(a.y / 2) * 2;
        if (a.st.equals("under")) return;
        if (a.st.equals("peek")) {
            M.bR(x - 4, y - 2, 2, 2, "#4a8a32"); M.bR(x + 2, y - 2, 2, 2, "#4a8a32"); M.bR(x - 4, y - 2, 1, 1, "#e8d040"); M.bR(x + 4, y - 2, 1, 1, "#e8d040"); M.bR(x - 6, y + 2, 7, 1, "#2e4a1c");
            return;
        }
        if (a.st.equals("jump")) {
            Lamps.shadow(M, a.x, a.y + 2, 7, 2.5, .28);
            M.dSnF(frogJ(), x, Math.round((a.y - a.z) / 2) * 2 + 4, a.dir < 0);
            return;
        }
        boolean bl = Math.floorMod((long) Math.floor(time * .9 + a.ph), 7) == 0 && ((time * 6) % 1) < .3;
        M.dSn(frog(a.puff > .3 ? 1 : bl ? 2 : 0), x, y + 4);
    }

    private void drawMCirc(MapRenderer M, A a, double time) {
        double pu = .55 + .45 * Math.sin(time * 2 + a.ph);
        int c1 = Util.mix(Util.c("#5a2a8a"), Util.c("#d090ff"), pu), c2 = Util.mix(Util.c("#3a1a5a"), Util.c("#a060e0"), pu);
        double R1 = 40, R2 = 34;
        for (int i = 0; i < 64; i++) {
            double t = i / 64.0 * 6.283;
            M.bR(Math.round((a.x + Math.cos(t) * R1) / 2) * 2, Math.round((a.y + Math.sin(t) * R1 * .62) / 2) * 2, 1, 1, c1);
            if (i % 2 == 0) M.bR(Math.round((a.x + Math.cos(t) * R2) / 2) * 2, Math.round((a.y + Math.sin(t) * R2 * .62) / 2) * 2, 1, 1, c2);
        }
        for (double o : new double[]{0, Math.PI}) for (int k = 0; k < 3; k++) {
            double t0 = o + time * .15 + k * 2.094, t1 = t0 + 2.094;
            double x0 = a.x + Math.cos(t0) * R2, y0 = a.y + Math.sin(t0) * R2 * .62, x1 = a.x + Math.cos(t1) * R2, y1 = a.y + Math.sin(t1) * R2 * .62;
            for (int s = 0; s <= 14; s++) M.bR(Math.round((x0 + (x1 - x0) * s / 14) / 2) * 2, Math.round((y0 + (y1 - y0) * s / 14) / 2) * 2, 1, 1, c2);
        }
        for (int i = 0; i < 6; i++) {
            double t = i / 6.0 * 6.283 + time * .15;
            M.bR(Math.round((a.x + Math.cos(t) * (R1 + 6)) / 2) * 2, Math.round((a.y + Math.sin(t) * (R1 + 6) * .62) / 2) * 2, 2, 2, c1);
        }
    }

    /** crabs are sorted with the props */
    void addCrabs(List<Object[]> list, MapRenderer M) {
        for (Crab c : crabs) if (!c.st.equals("gone") && M.inViewW(c.x, c.y, 20) && M.tileVisible((int) (c.x / T), (int) (c.y / T))) list.add(new Object[]{c.y, 5, c});
    }

    void drawCrab(MapRenderer M, Crab c) {
        Cv g = M.lowBegin(c.x - 16, c.y - c.z - 16, 17, 14);
        g.translate(c.x, c.y - c.z);
        boolean fl = c.st.equals("flip");
        if (c.st.equals("dig")) { double k = 1 - c.ft / .6; g.globalAlpha = Math.max(0, 1 - k); g.translate(0, k * 4); g.scale(1, Math.max(.1, 1 - k * .7)); }
        g.fillStyle("rgba(0,0,0,.3)"); g.beginPath(); g.ellipse(0, 4, 7, 2.5, 0, 0, 7); g.fill();
        double lg = (c.mv > 5 || fl) ? Math.sin(c.t * (fl ? 30 : 40)) * 2 : 0;
        int base = Util.c(c.c);
        int sh = (0xFF << 24) | (Math.min(255, (int) (((base >> 16) & 255) * .8)) << 16) | (Math.min(255, (int) (((base >> 8) & 255) * .8)) << 8) | Math.min(255, (int) ((base & 255) * .8));
        g.strokeStyle(fl ? "#e8a080" : String.format("#%06x", sh & 0xFFFFFF)); g.lineWidth = 1.3;
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 3; i++) {
            double ly = -1 + i * 2;
            g.beginPath(); g.moveTo(s * 4, ly); g.lineTo(s * (8 + (i == 1 ? lg : -lg) * .5), ly + (fl ? -3 : 2) + ((i % 2 == 1) ? lg : -lg) * .4); g.stroke();
        }
        if (!fl) for (int s = -1; s <= 1; s += 2) {
            g.strokeStyle(c.c); g.beginPath(); g.moveTo(s * 4, -3); g.lineTo(s * 7, -6); g.stroke();
            g.fillStyle(c.c); g.beginPath(); g.ellipse(s * 8, -8, 2.6, 2, s * .5, 0, 7); g.fill();
            g.fillStyle("rgba(0,0,0,.35)"); g.fillRect(s * 8 - .5, -10, 1, 2.5);
        }
        g.fillStyle(fl ? "#f0c0a0" : c.c); g.beginPath(); g.ellipse(0, 0, 6, 4.5, 0, 0, 7); g.fill();
        if (!fl) {
            g.fillStyle("rgba(255,255,255,.25)"); g.beginPath(); g.ellipse(-1.5, -1.5, 2.5, 1.2, 0, 0, 7); g.fill();
            g.strokeStyle(c.c); g.beginPath(); g.moveTo(-2, -3.5); g.lineTo(-2, -5); g.moveTo(2, -3.5); g.lineTo(2, -5); g.stroke();
            g.fillStyle("#111"); g.fillRect(-2.7, -6.2, 1.4, 1.6); g.fillRect(1.3, -6.2, 1.4, 1.6);
        } else {
            g.strokeStyle("rgba(150,80,60,.6)"); g.beginPath(); g.moveTo(-3, 0); g.lineTo(3, 0); g.moveTo(0, -2); g.lineTo(0, 2); g.stroke();
        }
        M.lowEnd(g);
    }

    /** things that float or fly above the props: fish, bubbles, ghosts, candles, fireflies, books, spirits, bats, embers */
    void drawAbove(MapRenderer M, double time) {
        for (Fx f : fx) {
            if (!f.k.equals("bat") || !M.inViewW(f.x, f.y, 20)) continue;
            Cv c = M.lowBegin(f.x - 12, f.y - 8, 13, 8);
            c.globalAlpha = Math.min(1, (f.life - f.t) * 2);
            c.translate(f.x, f.y);
            double w = Math.sin(f.t * 30 + f.ph) * 4;
            c.fillStyle("#1a1418"); c.beginPath(); c.ellipse(0, 0, 3, 2.5, 0, 0, 7); c.fill();
            c.beginPath(); c.moveTo(-2, 0); c.lineTo(-9, -w); c.lineTo(-6, 1); c.lineTo(-3, 2); c.closePath(); c.moveTo(2, 0); c.lineTo(9, -w); c.lineTo(6, 1); c.lineTo(3, 2); c.closePath(); c.fill();
            c.fillStyle("#ff4040"); c.fillRect(-1.5, -1, 1, 1); c.fillRect(.5, -1, 1, 1);
            M.lowEnd(c);
        }
        if (li == 2) {
            for (School s : schools) {
                if (!M.inViewW(s.x, s.y, 60) || !M.tileVisible((int) (s.x / T), (int) (s.y / T))) continue;
                boolean fl = s.vx < 0;
                int v = Math.max(0, java.util.Arrays.asList("#f0c040", "#7fd0ff", "#ff8a5a", "#c0e0f0").indexOf(s.c));
                for (double[] o : s.off) {
                    double x = s.x + o[0] + Math.sin(time * 3 + o[2]) * 2, y = s.y + o[1] + Math.cos(time * 2.5 + o[2]) * 2;
                    M.bR(x - 4, y + 10, 4, 1, Util.a(0, .14));
                    M.dSnF(fish(v, (int) (Math.floor(time * 6 + o[2]) % 2)), x, y + 4, fl);
                }
            }
            drawCrit(M, time);
            for (double[] e : bub) {
                if (!M.inViewW(e[0], e[1], 80) || !M.tileVisible((int) (e[0] / T), (int) (e[1] / T))) continue;
                Cv c = M.lowBegin(e[0] - 10, e[1] - 80, 10, 44);
                for (int i = 0; i < 3; i++) {
                    double ph = (time * .45 + i / 3.0 + e[2]) % 1, x = e[0] + Math.sin(ph * 7 + e[2] * 6) * 3, y = e[1] - ph * 70;
                    c.strokeStyle("rgba(200,235,255," + (.6 * (1 - ph)) + ")"); c.lineWidth = 1; c.beginPath(); c.arc(x, y, 1.5 + ph * 2, 0, 7); c.stroke();
                }
                M.lowEnd(c);
            }
        }
        for (A a : amb) {
            if (a.floor || !M.inViewW(a.x, a.y, 50) || !M.tileVisible((int) (a.x / T), (int) (a.y / T))) continue;
            switch (a.k) {
                case "sfish": drawSFish(M, a); break;
                case "fcandle": {
                    double z = 18 + Math.sin(time * 1.4 + a.ph) * 4;
                    Lamps.shadow(M, a.x, a.y + 4, 4, 1.6, .22);
                    Lamps.candle(M, a.x, Math.round((a.y - z) / 2) * 2, a.h, "#e8dcc0", a.ph, 0, time);
                    break;
                }
                case "ffly": {
                    double b = .5 + .5 * Math.sin(time * 3 + a.ph * 4);
                    if (b > .25) M.bR(Math.round(a.x / 2) * 2, Math.round(a.y / 2) * 2, 1, 1, b > .7 ? "#f8ffb0" : "#c8f060");
                    break;
                }
                case "jelly": {
                    double pu = Math.max(0, Math.sin(time * 2 + a.ph));
                    double x = Math.round(a.x / 2) * 2, y = Math.round(a.y / 2) * 2;
                    int w = 4 + (int) Math.round(pu), cc = Util.c(a.c);
                    M.bA(.85);
                    M.bR(x - w, y - 6, w, 1, Util.mix(cc, Util.c("#ffffff"), .35));
                    M.bR(x - (w + 2), y - 4, w + 2, 2, cc);
                    M.bR(x - (w + 2), y, w + 2, 1, Util.mix(cc, Util.c("#000000"), .25));
                    for (int i = 0; i < 4; i++) {
                        double tx = x - 6 + i * 4;
                        for (int s = 1; s < 5; s++) M.bR(Math.round((tx + Math.sin(time * 3 + i + s * .8) * 2) / 2) * 2, (int) (y + s * 2 * 1.2), 1, 1, s > 3 ? Util.mix(cc, Util.c("#000000"), .3) : cc);
                    }
                    M.bA(1);
                    break;
                }
                case "hcrab": {
                    double x = Math.round(a.x / 2) * 2, y = Math.round(a.y / 2) * 2;
                    if (a.ist == 0) {
                        int f = (int) (Math.floor(time * 8 + a.ph) % 2);
                        for (int s = -1; s <= 1; s += 2) { M.bR(x + s * 8, y + 2 * (f == 1 ? 1 : 2), 1, 1, "#c8452a"); M.bR(x + s * 6, y + 2 * (f == 1 ? 2 : 1), 1, 1, "#c8452a"); }
                        M.bR(x + a.dir * 10, y - 2, 1, 2, "#d8642a");
                        M.bR(x + a.dir * 10, y - 4, 1, 1, "#101010");
                    }
                    M.dSn(shellH(), x, y + 6);
                    break;
                }
                case "broom": {
                    double z = 22 + Math.sin(time * 2 + a.ph) * 5, ang = Math.sin(time * .5 + a.ph) * .25 + (Math.cos(time * .5 + a.ph) > 0 ? 0 : Math.PI);
                    Lamps.shadow(M, a.x, a.y + 4, 14, 3, .22);
                    double cx = Math.round(a.x), cy = Math.round(a.y - z);
                    Cv c = M.lowBegin(cx - 24, cy - 24, 25, 25);
                    c.translate(cx, cy); c.rotate(ang);
                    c.fillStyle("#6a4424"); c.fillRect(-16, -1, 24, 2); c.fillStyle("#8a5a30"); c.fillRect(-16, -1, 24, 1);
                    c.fillStyle("#c8a050"); c.beginPath(); c.moveTo(8, -2); c.lineTo(20, -6); c.lineTo(20, 6); c.lineTo(8, 2); c.fill();
                    c.fillStyle("#a8803a"); c.fillRect(12, -4, 1, 8); c.fillRect(16, -5, 1, 10); c.fillStyle("#6a2a8a"); c.fillRect(7, -3, 2, 6);
                    M.lowEnd(c);
                    break;
                }
                case "sbook": drawSpellbook(M, a, time); break;
                case "wghost": {
                    double bob = Math.sin(time * 2.4 + a.ph) * 4, al = .4 + .16 * Math.sin(time * 1.1 + a.ph);
                    Lamps.shadow(M, a.x, a.y + 4, 9, 3, .12);
                    M.dSH(ghostH((int) (Math.floor(time * 3 + a.ph) % 2)), a.x, a.y - 14 + bob, al, a.face < 0);
                    break;
                }
                case "fspirit": {
                    double hop = Math.abs(Math.sin(time * 4 + a.ph)) * 10;
                    Lamps.shadow(M, a.x, a.y + 6, 6, 2, .25);
                    Lamps.flame(M, a.x, a.y + 4 - hop, 8, 13, 4, a.ph, 9, time);
                    double ex = Math.round(a.x / 2) * 2, ey = Math.round((a.y - 8 - hop) / 2) * 2;
                    M.bR(ex - 4, ey, 1, 1, "#2a0a04"); M.bR(ex + 2, ey, 1, 1, "#2a0a04");
                    break;
                }
                default:
                    break;
            }
        }
        if (li == 4) for (double[] e : emb) {
            if (!M.inViewW(e[0], e[1], 10)) continue;
            double k = e[2] / e[3];
            M.bR(Math.round(e[0] / 2) * 2, Math.round(e[1] / 2) * 2, 1, 1, k < .4 ? "#ffd060" : k < .75 ? "#ff8a20" : "#a02a0a");
        }
    }

    private void drawSFish(MapRenderer M, A a) {
        if (!a.st.equals("jump")) return;
        double u = Math.min(1, a.t / a.jd);
        int dir = a.jx1 > a.jx0 ? 1 : -1;
        double vx = Math.abs(a.jx1 - a.jx0), vy = -a.H * 4 * (1 - 2 * u), rot = Math.atan2(vy, vx);
        Lamps.shadow(M, a.x, a.y + 2, 14, 3, .35 * (1 - a.z / (a.H + 1)));
        BufferedImage s = sfish();
        double cx = Math.round(a.x), cy = Math.round(a.y - a.z);
        Cv c = M.lowBegin(cx - 40, cy - 40, 41, 41);
        c.translate(cx, cy); c.scale(dir, 1); c.rotate(rot);
        c.drawImage(s, -s.getWidth(), -s.getHeight(), s.getWidth() * 2, s.getHeight() * 2);
        M.lowEnd(c);
    }

    private void drawSpellbook(MapRenderer M, A a, double time) {
        double z = 10 + Math.sin(time * 1.6 + a.ph) * 4, x = Math.round(a.x / 2) * 2, y = Math.round((a.y - z) / 2) * 2;
        Lamps.shadow(M, a.x, a.y + 6, 9, 3, .25);
        M.bR(x - 10, y, 10, 1, "#6a2a8a"); M.bR(x - 10, y - 8, 1, 5, "#6a2a8a"); M.bR(x + 8, y - 8, 1, 5, "#6a2a8a"); M.bR(x - 8, y - 8, 4, 4, "#e8dcc0"); M.bR(x, y - 8, 4, 4, "#d8ccb0"); M.bR(x - 2, y - 8, 1, 4, "#8a6a4a");
        for (int i = 0; i < 3; i++) { M.bR(x - 6, y - 2 * (3 - i), 3, 1, "#8a7a6a"); M.bR(x + 2, y - 2 * (3 - i), 3, 1, "#8a7a6a"); }
        double f = (time * 1.8 + a.ph) % 1, px = x - 8 + f * 16, ph = Math.sin(f * Math.PI) * 8;
        M.bR(Math.round(px / 2) * 2, Math.round((y - 8 - ph) / 2) * 2, 1, 4, "#fff4d8");
        if (((int) (time * 5 + a.ph)) % 3 == 0) M.bR((int) (x + rr(-12, 12)), y - 2 * (6 + (int) (rnd.nextDouble() * 4)), 1, 1, "#e0c0ff");
    }

    // ------------------------------------------------------------ level 3 reefs: every shot into a reef makes something pop out (web popCritter)

    private boolean isOp(int x, int y) { int t = L.tileAt(x, y); return t == Level.FLOOR || t == Level.PIT; }

    private double[] hideSpot(Clusters.Cl c) {
        List<Integer> cand = new ArrayList<>();
        for (int k : c.tiles) if (isOp(k % L.W, k / L.W + 1)) cand.add(k);
        int k = cand.isEmpty() ? c.tiles.get(0) : cand.get((int) (rnd.nextDouble() * cand.size()));
        return new double[]{(k % L.W) * T + 16 + rr(-8, 8), (k / L.W) * T + T - 3};
    }

    private List<Object[]> hideOf(Clusters.Cl c) { return hide.computeIfAbsent(c.i, q -> new ArrayList<>()); }

    private Clusters.Cl leastHidden(Room r) {
        Clusters.Cl best = null;
        for (Clusters.Cl c : cl.list) if (c.room == r.id && (best == null || hideOf(c).size() < hideOf(best).size())) best = c;
        return best;
    }

    /** at the start some crabs and fish schools hide inside the reefs */
    private void hideCritters() {
        if (hidDone) return;
        hidDone = true;
        for (Iterator<Crab> it = crabs.iterator(); it.hasNext(); ) {
            Crab c = it.next();
            Room r = L.roomOf(c.x, c.y);
            Clusters.Cl k = r == null ? null : leastHidden(r);
            if (k == null || rnd.nextDouble() < .1 || hideOf(k).size() >= 4) continue;
            double[] s = hideSpot(k);
            hideOf(k).add(new Object[]{"crab", s[0], s[1], c.c, 0});
            it.remove();
        }
        for (Iterator<School> it = schools.iterator(); it.hasNext(); ) {
            School sc = it.next();
            Clusters.Cl k = leastHidden(sc.r);
            if (k == null || rnd.nextDouble() < .15 || hideOf(k).size() >= 4) continue;
            double[] s = hideSpot(k);
            hideOf(k).add(new Object[]{"fish", s[0], s[1], sc.c, sc.off.length});
            it.remove();
        }
    }

    private void tempBub(double x, double y, double tmp) { bub.add(new double[]{x, y, rnd.nextDouble(), tmp}); }

    /** a bullet hit an obstacle bed (inner wall) at tile (tx, ty), map point (bx, by) */
    void reefHit(int tx, int ty, double bx, double by) {
        if (li == 1) { // overgrown castle: leaves fall off the hedge
            if (rnd.nextDouble() < .6) gm.burst(bx, by - 6, new String[]{"#6aa83a", "#4e8232", "#2f6a38", "#9BC46A"}, 3, 50, .2);
            return;
        }
        if (li != 2) return;
        int k = L.idx(tx, ty), ci = cl.id[k];
        tempBub(bx, by, 1.2);
        if (ci < 0) return;
        Clusters.Cl c = cl.list.get(ci);
        double now = time;
        if (now < pcd.getOrDefault(ci, 0.0)) return;
        pcd.put(ci, now + .16);
        double back = Math.atan2(by - (ty * T + 16), bx - (tx * T + 16)); // out of the reef, back towards the shooter
        double hx = bx, hy = by;
        Object[] h = null;
        List<Object[]> hl = hideOf(c);
        if (!hl.isEmpty()) {
            int bi = 0;
            double bd = 1e9;
            for (int i = 0; i < hl.size(); i++) { double d = Math.hypot((Double) hl.get(i)[1] - bx, (Double) hl.get(i)[2] - by); if (d < bd) { bd = d; bi = i; } }
            h = hl.remove(bi);
            hx = (Double) h[1];
            hy = (Double) h[2];
        }
        double x = hx, y = hy + 6;
        for (int q = 0; q < 48; q += 3) {
            double qx = hx + Math.cos(back) * q, qy = hy + Math.sin(back) * q;
            if (L.tileAt((int) Math.floor(qx / T), (int) Math.floor(qy / T)) == Level.FLOOR) { x = qx + Math.cos(back) * 4; y = qy + Math.sin(back) * 4; break; }
        }
        for (int i = 0; i < 5; i++) tempBub(x + rr(-6, 6), y + rr(-4, 4), 1.5);
        gm.burst(x, y, new String[]{"#c9b48a", "#8a7a5a", "#5a8a9a"}, 5, 80, .6);
        int alive = crit.size();
        for (School s : schools) if (s.pop) alive++;
        for (Crab q : crabs) if (q.fromReef && !q.st.equals("gone")) alive++;
        if (h == null && alive >= 26) return;
        String t = h != null ? (String) h[0] : null;
        if (t == null) { double r = rnd.nextDouble(); t = r < .36 ? "fish" : r < .58 ? "crab" : r < .72 ? "shrimp" : r < .82 ? "seahorse" : r < .91 ? "puffer" : "octo"; }
        String[] cc = {"#c8452a", "#d8642a", "#b8352a", "#e07a3a"}, fc = {"#f0c040", "#7fd0ff", "#ff8a5a", "#c0e0f0"};
        if (t.equals("crab")) {
            Crab q = new Crab();
            q.x = x; q.y = y; q.st = "flee"; q.ft = 1.5; q.c = h != null ? (String) h[3] : cc[(int) (rnd.nextDouble() * 4)]; q.z = 2; q.vz = 170; q.fromReef = true; q.life = rr(4, 6);
            crabs.add(q);
        } else if (t.equals("fish")) {
            Room rm = c.room >= 0 ? L.rooms.get(c.room) : L.rooms.get(0);
            int n = Math.max(3, h != null ? (Integer) h[4] : 3 + (int) (rnd.nextDouble() * 3));
            School s = new School();
            s.off = new double[n][];
            for (int i = 0; i < n; i++) s.off[i] = new double[]{(rnd.nextDouble() - .5) * 26, (rnd.nextDouble() - .5) * 16, rnd.nextDouble() * 6};
            s.r = rm; s.x = x; s.y = y; s.vx = Math.cos(back) * 240; s.vy = Math.sin(back) * 240; s.ph = rnd.nextDouble() * 6; s.c = h != null ? (String) h[3] : fc[(int) (rnd.nextDouble() * 4)]; s.pop = true; s.life = rr(3, 4);
            schools.add(s);
        } else {
            int kk = t.equals("shrimp") ? 0 : t.equals("seahorse") ? 1 : t.equals("puffer") ? 2 : 3;
            double a = back + rr(-.6, .6), sp = kk == 3 ? 190 : kk == 0 ? 120 : 60;
            crit.add(new double[]{kk, x, y, Math.cos(a) * sp, Math.sin(a) * sp, 0, kk == 0 ? 150 : 0, 0, kk == 1 ? 3.4 : kk == 2 ? 2.8 : 2.6, 0, rnd.nextDouble() * 6, 0});
        }
    }

    private void gone(double x, double y, int n) { for (int i = 0; i < n; i++) tempBub(x + rr(-6, 6), y + rr(-4, 2), 1.2); }

    private void updateCrit(double dt) {
        for (Iterator<double[]> it = bub.iterator(); it.hasNext(); ) { double[] e = it.next(); if (e.length > 3) { e[3] -= dt; if (e[3] <= 0) it.remove(); } }
        for (Iterator<School> it = schools.iterator(); it.hasNext(); ) {
            School s = it.next();
            if (!s.pop) continue;
            s.pt += dt;
            if (s.pt > s.life) { for (double[] o : s.off) gone(s.x + o[0], s.y + o[1], 1); gm.burst(s.x, s.y, new String[]{"#c8f0ff", "#7fd0ff"}, 5, 40, .5); it.remove(); }
        }
        for (Crab c : crabs) if (c.fromReef && !c.st.equals("gone") && !c.st.equals("dig") && c.t > c.life && !c.st.equals("flip")) { c.st = "dig"; c.ft = .7; gm.burst(c.x, c.y + 3, new String[]{"#c9b48a", "#8a7a5a"}, 6, 60, .5); }
        if (crabs.size() > 40) crabs.removeIf(c -> c.st.equals("gone"));
        for (Iterator<double[]> it = crit.iterator(); it.hasNext(); ) {
            double[] q = it.next();
            q[7] += dt;
            double m = Math.max(0, 1 - 2.2 * dt);
            int k = (int) q[0];
            if (k == 0) {
                q[6] -= 600 * dt; q[5] += q[6] * dt;
                if (q[5] <= 0) {
                    q[5] = 0; q[9]++;
                    if (q[9] < 4) { q[6] = rr(110, 160); double a = Math.atan2(q[4], q[3]) + rr(-.7, .7); q[3] = Math.cos(a) * 120; q[4] = Math.sin(a) * 120; } else { q[3] *= m; q[4] *= m; }
                }
            } else if (k == 1) { q[3] *= m; q[4] = q[4] * m - 14 * dt; q[5] = Math.min(16, q[5] + dt * 8); }
            else if (k == 2) { q[3] *= m; q[4] *= m; }
            else {
                double f = Math.max(0, 1 - 1.2 * dt);
                q[3] *= f; q[4] *= f;
                if (q[7] < .1 && q[11] == 0) { q[11] = 1; for (int i = 0; i < 7; i++) ink.add(new double[]{q[1] - q[3] * .05 + rr(-5, 5), q[2] - q[4] * .05 + rr(-4, 4), 0, rr(.8, 1.3)}); }
            }
            double ox = q[1], oy = q[2];
            q[1] += q[3] * dt; q[2] += q[4] * dt;
            if (L.tileAt((int) Math.floor(q[1] / T), (int) Math.floor(q[2] / T)) != Level.FLOOR) { q[1] = ox; q[2] = oy; q[3] *= -.5; q[4] *= -.5; }
            if (q[7] >= q[8]) {
                gone(q[1], q[2] - q[5], k == 2 ? 6 : 3);
                if (k == 2) gm.burst(q[1], q[2] - 8, new String[]{"#e8d070", "#f8f0c0"}, 6, 90, .4);
                it.remove();
            }
        }
        for (Iterator<double[]> it = ink.iterator(); it.hasNext(); ) { double[] f = it.next(); f[2] += dt; if (f[2] >= f[3]) it.remove(); }
    }

    /** crabs that wander next to a reef slip back into it once the player is away */
    private void rehide(double dt, double px, double py) {
        for (Crab cr : crabs) {
            if (cr.fromReef || !cr.st.equals("idle") || cr.t < 4 || Math.hypot(px - cr.x, py - cr.y) < 120) continue;
            int tx = (int) Math.floor(cr.x / T), ty = (int) Math.floor(cr.y / T);
            Clusters.Cl c = null;
            for (int dy = -1; dy <= 1 && c == null; dy++) for (int dx = -1; dx <= 1; dx++) {
                int x = tx + dx, y = ty + dy;
                if (x < 0 || y < 0 || x >= L.W || y >= L.H) continue;
                int i = cl.id[L.idx(x, y)];
                if (i >= 0 && hideOf(cl.list.get(i)).size() < 4) { c = cl.list.get(i); break; }
            }
            if (c != null && rnd.nextDouble() < dt * .8) { cr.st = "gone"; hideOf(c).add(new Object[]{"crab", cr.x, cr.y, cr.c, 0}); }
        }
    }

    private static BufferedImage critSpr(int k, int f) {
        return SPR.computeIfAbsent("crit" + k + f, q -> {
            WallDeco.SP P;
            switch (k) {
                case 0:
                    P = new WallDeco.SP(9, 5);
                    P.r(2, 1, 5, 2, "#f08a6a"); P.r(3, 0, 3, 1, "#ffb090"); P.r(7, 1, 1, 1, "#f08a6a"); P.p(8, f == 1 ? 0 : 2, "#ffb090"); P.p(1, 1, "#141010"); P.ln(0, 0, 2, 1, "#ffc0a0"); P.p(0, f == 1 ? 3 : 4, "#ffc0a0");
                    for (int x : new int[]{3, 4, 5}) P.p(x, 3, "#d06a4a");
                    P.p(4, 4 - f, "#d06a4a");
                    return P.img("#2a1010");
                case 1:
                    P = new WallDeco.SP(6, 10);
                    P.r(2, 0, 2, 2, "#f0b040"); P.r(0, 1, 2, 1, "#f0b040"); P.r(2, 2, 3, 4, "#e0a030"); P.r(3, 6, 2, 2, "#d09020"); P.p(3, 8, "#d09020"); P.p(2, 9 - f, "#d09020"); P.p(1, 9, "#d09020");
                    P.p(3, 1, "#141010"); P.p(5, 3, "#ffd070"); P.p(5, 4, "#ffd070");
                    for (int y = 2; y < 7; y++) P.p(2, y, "#ffd070");
                    return P.img("#2a1a08");
                case 2:
                    if (f == 1) {
                        P = new WallDeco.SP(11, 10);
                        P.e(5.5, 5, 4.6, 4.2, "#e8d070"); P.e(5.5, 6.5, 3.2, 2, "#f8f0c0");
                        for (int[] s : new int[][]{{1, 1}, {5, 0}, {9, 1}, {0, 5}, {10, 5}, {1, 9}, {5, 9}, {9, 9}, {3, 0}, {7, 0}}) P.p(s[0], s[1], "#a08030");
                        P.p(3, 4, "#141010"); P.p(7, 4, "#141010"); P.r(5, 6, 1, 1, "#c05030");
                        return P.img("#2a2008");
                    }
                    P = new WallDeco.SP(8, 6);
                    P.e(3.5, 3, 3, 2.5, "#e8d070"); P.e(3.5, 4, 2, 1.2, "#f8f0c0"); P.p(2, 2, "#141010"); P.r(6, 2, 2, 2, "#c8a840"); P.p(7, 1, "#c8a840"); P.p(7, 4, "#c8a840");
                    return P.img("#2a2008");
                default:
                    P = new WallDeco.SP(8, 8);
                    P.e(4, 3, 3, 2.8, "#c84a6a"); P.e(3, 2, 1, 1, "#e87a9a"); P.p(3, 3, "#f8f0f0"); P.p(5, 3, "#f8f0f0"); P.p(3, 3, "#141010"); P.p(5, 3, "#141010");
                    for (int x : new int[]{1, 3, 5, 7}) P.ln(x - (x > 4 ? 1 : 0), 5, x + (f == 1 ? (x < 4 ? -1 : 1) : 0), 7, "#a83a5a");
                    return P.img("#2a0a14");
            }
        });
    }

    private void drawCrit(MapRenderer M, double time) {
        for (double[] q : crit) {
            if (!M.inViewW(q[1], q[2], 30)) continue;
            double kl = q[8] - q[7];
            if (kl < .5 && ((long) Math.floor(q[7] * 16)) % 2 == 1) continue;
            int k = (int) q[0];
            M.bR(q[1] - 4, q[2] + 3, 4, 1, Util.a(0, .2));
            boolean fl = q[3] < 0;
            int f = (int) (Math.floor(time * 8 + q[10]) % 2);
            double y = q[2] - q[5] + Math.sin(time * 3 + q[10]) * (k == 1 ? 2 : 0);
            if (k == 0) M.dSnF(critSpr(0, f), q[1], y + 3, !fl);
            else if (k == 1) M.dSnF(critSpr(1, f), q[1], y + 4, fl);
            else if (k == 2) M.dSnF(critSpr(2, q[7] > .6 ? 1 : 0), q[1], y + 4, fl);
            else M.dSn(critSpr(3, f), q[1], y + 4);
        }
        for (double[] f : ink) {
            if (!M.inViewW(f[0], f[1], 20)) continue;
            int s = (int) Math.max(1, Math.round(3 * (1 - f[2] / f[3]) + 1));
            M.bR(Math.round(f[0] / 2) * 2, Math.round((f[1] - f[2] * 6) / 2) * 2, s, s, f[2] / f[3] < .5 ? "#1a1020" : "#2e2440");
        }
    }
}
