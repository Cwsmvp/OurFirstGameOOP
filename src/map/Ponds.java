package map;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Level 3 tide pools: wobbly pools of sea water with a sandy rim in the rooms. Like the web version they are
 * obstacles: you walk around them (bullets fly over). Small loose props inside a new pool are removed.
 */
final class Ponds {
    private static final int T = 32;

    static final class P {
        final double x, y, rx, ry, rot, p1, p2;
        BufferedImage im;
        int ax, ay;
        P(double x, double y, double rx, double ry, double rot) {
            this.x = x; this.y = y; this.rx = rx; this.ry = ry; this.rot = rot;
            Clusters.R R = Clusters.mkRng(Clusters.H2((int) x, (int) y));
            p1 = R.n() * 6.28;
            p2 = R.n() * 6.28;
        }
    }

    private static final Set<String> PONDRM = new HashSet<>(Arrays.asList("mstone", "mpeb", "barrel", "bottle", "shells", "snail", "coil", "kelp", "coral", "pot", "xbarrel", "crate", "rocks",
        "urn", "jar", "table", "cauldron", "blackurn", "skullbox", "skullbox5", "trap", "cage", "shelf", "armor"));

    final List<P> list = new ArrayList<>();
    private final Level L;
    private final Clusters.R G;

    Ponds(Level L) {
        this.L = L;
        int sd = 4243;
        for (Room r : L.rooms) sd = sd * 37 + r.x0 * 5 + r.y0 * 11 + r.h;
        G = Clusters.mkRng(Clusters.H2(sd, L.W * 7 + L.H * 3));
        if (L.li == 2) {
            gen();
            fountains();
            reefDecor();
            seaProps();
            sand();
        }
    }

    private boolean free(double x, double y, double rad) {
        for (Prop p : L.props) { double rr = p.r + rad + ("fountain".equals(p.kind) ? 1.3 * T : 8); if ((p.x - x) * (p.x - x) + (p.y - y) * (p.y - y) <= rr * rr) return false; }
        return true;
    }

    private boolean nearCandle(double x, double y, double d) {
        for (Level.Light l : L.lights) if ("candle".equals(l.kind) && Math.hypot(l.x - x, l.y - y) < d) return true;
        return false;
    }

    private <X> void shuffle(List<X> a) {
        for (int i = a.size() - 1; i > 0; i--) java.util.Collections.swap(a, i, (int) (G.n() * (i + 1)));
    }

    /** web: giant clams, corner pieces (mermaid statue, sunken gold, diving helmet), ship cannons, anchors and wrecks (Curios) */
    private void seaProps() {
        for (Room r : L.rooms) {
            String ty0 = r.type;
            if ("secret".equals(ty0)) continue;
            if (!"lobby".equals(ty0) && G.n() < .5) {
                double[] s = rspot(r, 2, 3);
                if (s != null && free(s[0], s[1], 15) && !inAny(s[0], s[1], 40)) add("gclam", s[0], s[1]);
            }
            int nd = "lobby".equals(ty0) ? 1 : "small".equals(ty0) ? (G.n() < .4 ? 1 : 0) : "medium".equals(ty0) ? 1 + (G.n() < .4 ? 1 : 0) : 2 + (G.n() < .3 ? 1 : 0);
            List<String> kinds = new ArrayList<>("lobby".equals(ty0) ? Arrays.asList("mermaid") : Arrays.asList("mermaid", "treasure", "helmet"));
            if (!"lobby".equals(ty0)) shuffle(kinds);
            Set<Integer> used = new HashSet<>();
            for (int i = 0; i < nd && i < kinds.size(); i++) {
                String kind = kinds.get(i);
                List<int[]> cs = new ArrayList<>();
                for (int[] c : new int[][]{{0, 0}, {1, 0}, {0, 1}, {1, 1}}) if (!used.contains(c[0] + c[1] * 2)) cs.add(c);
                shuffle(cs);
                if (kind.equals("mermaid")) cs.sort((a, b) -> a[1] - b[1]);
                for (int[] c : cs) {
                    double[] s = cornerSpot(r, c[0] == 1, c[1] == 1, kind);
                    if (s == null) continue;
                    add(kind, s[0], s[1]);
                    used.add(c[0] + c[1] * 2);
                    if (kind.equals("treasure")) L.lights.add(new Level.Light(s[0], s[1] - 10, Util.c("#e0b050"), 70, "glow", G.n() * 9));
                    break;
                }
            }
            if ("lobby".equals(ty0) || "boss".equals(ty0)) continue;
            if (G.n() < .65) for (int t = 0; t < 24; t++) {
                int side = (int) (G.n() * 4);
                double f = G.n() < .5 ? .25 : .75, dir;
                int tx, ty;
                if (side == 0) { tx = r.x0 + (int) Math.round((r.w - 1) * f); ty = r.y0 + 1; dir = Math.PI / 2; }
                else if (side == 1) { tx = r.x0 + (int) Math.round((r.w - 1) * f); ty = r.y0 + r.h - 2; dir = -Math.PI / 2; }
                else if (side == 2) { tx = r.x0 + 1; ty = r.y0 + (int) Math.round((r.h - 1) * f); dir = 0; }
                else { tx = r.x0 + r.w - 2; ty = r.y0 + (int) Math.round((r.h - 1) * f); dir = Math.PI; }
                if (!okT(tx, ty) || nearDoor(tx, ty, 2)) continue;
                double x = tx * T + 16, y = ty * T + 16;
                if (!free(x, y, 14) || inAny(x, y, 38)) continue;
                Prop p = new Prop("cannon", x, y);
                p.wob = G.n() * 6;
                p.dir = dir;
                L.props.add(p);
                break;
            }
            if (G.n() < .35) {
                double[] s = rspot(r, 2, 3);
                if (s != null && free(s[0], s[1], 14) && !inAny(s[0], s[1], 38)) add("anchor", s[0], s[1]);
            }
            if (!"small".equals(ty0) && G.n() < .45) for (int t = 0; t < 20; t++) {
                boolean sx = G.n() < .5, sy = G.n() < .5;
                int tx = sx ? r.x0 + r.w - 5 : r.x0 + 4, ty = sy ? r.y0 + r.h - 3 : r.y0 + 2;
                boolean ok = true;
                for (int yy = ty - 1; yy <= ty + 1 && ok; yy++) for (int xx = tx - 3; xx <= tx + 3; xx++)
                    if (L.tileAt(xx, yy) != Level.FLOOR || nearDoor(xx, yy, 2) || inAny(xx * T + 16, yy * T + 16, 30)) { ok = false; break; }
                if (!ok) continue;
                double x = tx * T + 16, y = ty * T + 16;
                if (!free(x, y, 30)) continue;
                Prop p = new Prop("wreck", x, y);
                p.wob = G.n() * 6;
                p.fl = sx;
                L.props.add(p);
                break;
            }
        }
    }

    private double[] cornerSpot(Room r, boolean sx, boolean sy, String kind) {
        int X0 = sx ? r.x0 + r.w - 1 : r.x0, Y0 = sy ? r.y0 + r.h - 1 : r.y0, dx = sx ? -1 : 1, dy = sy ? -1 : 1;
        double R = Prop.DEFS.get(kind).r;
        for (int s = 0; s < 5; s++) for (int a = 0; a <= s; a++) {
            int tx = X0 + dx * a, ty = Y0 + dy * (s - a);
            if (tx < 1 || ty < 1 || tx >= L.W - 1 || ty >= L.H - 1) continue;
            int q = L.idx(tx, ty);
            if (L.tiles[q] != Level.FLOOR || L.owner[q] != r.id || nearDoor(tx, ty, 2)) continue;
            if (L.tileAt(tx - dx, ty) == Level.FLOOR && L.tileAt(tx, ty - dy) == Level.FLOOR) continue;
            boolean bad = false;
            for (int yy = ty - 1; yy <= ty + 1 && !bad; yy++) for (int xx = tx - 1; xx <= tx + 1; xx++) if (L.owner[L.idx(xx, yy)] == Level.INNER) { bad = true; break; }
            if (bad) continue;
            double x = tx * T + 16 + dx * 5, y = ty * T + (sy ? 12 : 20);
            if (!free(x, y, R + 2) || nearCandle(x, y, 34) || inAny(x, y, R + 18)) continue;
            if ("lobby".equals(r.type) && Math.hypot(x - L.spawnX, y - L.spawnY) < 3 * T) continue;
            return new double[]{x, y};
        }
        return null;
    }

    /**
     * A few stone fountains (see Fountain) in the medium and large rooms: away from the room centre, the doors, the pools and
     * the cover, with at least 1.5 tiles of free floor all around so the room stays easy to cross. Small loose props
     * in the way are removed.
     */
    private void fountains() {
        List<Room> rs = new ArrayList<>();
        for (Room r : L.rooms) if ("medium".equals(r.type) || "large".equals(r.type)) rs.add(r);
        shuffle(rs);
        int placed = 0, want = Math.min(4, 2 + (G.n() < .5 ? 1 : 0));
        for (int pass = 0; pass < 2 && placed < want; pass++) {
            for (Room r : rs) {
                if (placed >= want) break;
                boolean has = false;
                for (Prop q : L.props) if ("fountain".equals(q.kind) && L.roomOf(q.x, q.y) == r) has = true;
                if (has && (pass == 0 || !"large".equals(r.type))) continue;
                double[] s = fountainSpot(r);
                if (s == null) continue;
                Prop p = new Prop("fountain", s[0], s[1]);
                p.wob = G.n() * 6;
                L.props.removeIf(q -> q.grp == null && (q.block ? PONDRM.contains(q.kind) && Math.hypot(q.x - s[0], q.y - s[1]) < 28 + q.r + 1.3 * T
                        : Math.hypot(q.x - s[0], q.y - s[1]) < 28 + q.r + 10));
                L.props.add(p);
                placed++;
            }
        }
    }

    private double[] fountainSpot(Room r) {
        List<double[]> cand = new ArrayList<>();
        for (int ty = r.y0 + 3; ty <= r.y0 + r.h - 3; ty++) for (int tx = r.x0 + 3; tx <= r.x0 + r.w - 3; tx++) {
            double x = tx * T, y = ty * T + 8, dc = Math.hypot(x - r.ccx, y - r.ccy);
            if (dc < 2.4 * T) continue;
            cand.add(new double[]{x, y, Math.abs(dc - 3.6 * T) + G.n() * T});
        }
        cand.sort((a, b) -> Double.compare(a[2], b[2]));
        double R = 28, M = R + 1.5 * T;
        for (double[] c : cand) {
            double x = c[0], y = c[1];
            boolean ok = true;
            for (int ty = (int) Math.floor((y - M) / T); ty <= (int) Math.floor((y + M) / T) && ok; ty++) for (int tx = (int) Math.floor((x - M) / T); tx <= (int) Math.floor((x + M) / T); tx++) {
                double nx = Util.clamp(x, tx * T, tx * T + T), ny = Util.clamp(y, ty * T, ty * T + T);
                if (Math.hypot(nx - x, ny - y) >= M) continue;
                if (tx < 1 || ty < 1 || tx >= L.W - 1 || ty >= L.H - 1) { ok = false; break; }
                int q = L.idx(tx, ty);
                if (L.tiles[q] != Level.FLOOR || L.owner[q] != r.id || L.doorOf[q] >= 0 || nearDoor(tx, ty, 1)) { ok = false; break; }
            }
            if (!ok || inAny(x, y, M) || nearCandle(x, y, M)) continue;
            for (Prop q : L.props) { // loose small things get cleared away, real cover must leave a wide path
                boolean small = (PONDRM.contains(q.kind) && q.grp == null) || !q.block;
                if (!small && Math.hypot(q.x - x, q.y - y) < R + q.r + 1.3 * T) { ok = false; break; }
                if ("fountain".equals(q.kind) && Math.hypot(q.x - x, q.y - y) < 7 * T) { ok = false; break; }
            }
            if (!ok) continue;
            for (Level.Light l : L.lights) if (Math.hypot(l.x - x, l.y - y) < R + 20) { ok = false; break; }
            if (ok) return new double[]{x, y};
        }
        return null;
    }

    /** web: glowing anemones (pink or cyan, bullets pass) and starfish rocks on the room floors, placed after the pools */
    private void reefDecor() {
        for (Room r : L.rooms) {
            if ("secret".equals(r.type)) continue;
            boolean big = "large".equals(r.type) || "boss".equals(r.type);
            for (int i = 0, n = 2 + (int) (G.n() * 2) + (big ? 1 : 0); i < n; i++) {
                double[] s = edge(r, 9);
                if (s != null) add("anem", s[0], s[1]);
            }
            for (int i = 0, n = 1 + (int) (G.n() * 2); i < n; i++) {
                double[] s = edge(r, 10);
                if (s != null) add("starrock", s[0], s[1]);
            }
        }
    }

    private void add(String kind, double x, double y) {
        Prop p = new Prop(kind, x, y);
        p.wob = G.n() * 6;
        p.v = (int) (G.n() * 4);
        L.props.add(p);
    }

    private double[] edge(Room r, double rad) {
        for (int t = 0; t < 160; t++) {
            int tx = r.x0 + 1 + (int) Math.floor(G.n() * (r.w - 2)), ty = r.y0 + 1 + (int) Math.floor(G.n() * (r.h - 2));
            if (tx < 1 || ty < 1 || tx >= L.W - 1 || ty >= L.H - 1) continue;
            int q = L.idx(tx, ty);
            if (L.tiles[q] != Level.FLOOR || L.owner[q] != r.id || nearDoor(tx, ty, 3)) continue;
            boolean bad = false;
            for (int yy = ty - 1; yy <= ty + 1 && !bad; yy++) for (int xx = tx - 1; xx <= tx + 1; xx++) if (L.owner[L.idx(xx, yy)] == Level.INNER) { bad = true; break; }
            if (bad) continue;
            double x = tx * T + 16, y = ty * T + 16;
            boolean free = true;
            for (Prop p : L.props) { double rr = p.r + rad + 8; if ((p.x - x) * (p.x - x) + (p.y - y) * (p.y - y) <= rr * rr) { free = false; break; } }
            if (!free || inAny(x, y, rad + 14) || Math.hypot(x - r.ccx, y - r.ccy) < 3.4 * T) continue;
            if ("lobby".equals(r.type) && Math.hypot(x - L.spawnX, y - L.spawnY) < 3 * T) continue;
            return new double[]{x, y};
        }
        return null;
    }

    /** is (x, y) inside pool d grown by pad map units? the same wobbly outline as the picture */
    static boolean in(P d, double x, double y, double pad) {
        double ax = Math.round(d.rx / 2) * 2, ay = Math.round(d.ry / 2) * 2, dx = x - d.x, dy = y - d.y;
        if (Math.abs(dx) > ax * 1.15 + pad || Math.abs(dy) > ay * 1.15 + pad) return false;
        double a = Math.atan2(dy / ay, dx / ax), rad = 1 + .09 * Math.sin(3 * a + d.p1) + .05 * Math.sin(7 * a + d.p2);
        double u = dx / (ax * rad + pad), v = dy / (ay * rad + pad);
        return u * u + v * v < 1;
    }

    boolean inAny(double x, double y, double pad) {
        for (P d : list) if (in(d, x, y, pad)) return true;
        return false;
    }

    private boolean fl(int tx, int ty) { return L.tileAt(tx, ty) == Level.FLOOR && L.owner[L.idx(tx, ty)] != Level.INNER; }

    private boolean okT(int tx, int ty) { return fl(tx, ty) && fl(tx + 1, ty) && fl(tx - 1, ty) && fl(tx, ty + 1) && fl(tx, ty - 1); }

    private boolean nearDoor(int tx, int ty, int d) {
        for (int y = ty - d; y <= ty + d; y++) for (int x = tx - d; x <= tx + d; x++) if (x >= 0 && y >= 0 && x < L.W && y < L.H && L.doorOf[L.idx(x, y)] >= 0) return true;
        return false;
    }

    private double[] rspot(Room r, int m, double minC) {
        for (int t = 0; t < 40; t++) {
            int tx = r.x0 + m + (int) Math.floor(G.n() * (r.w - 2 * m)), ty = r.y0 + m + (int) Math.floor(G.n() * (r.h - 2 * m));
            if (!okT(tx, ty) || nearDoor(tx, ty, 2)) continue;
            double x = tx * T + 16, y = ty * T + 16;
            if (Math.hypot(x - r.ccx, y - r.ccy) < minC * T) continue;
            if (inAny(x, y, T * .8)) continue;
            if ("lobby".equals(r.type) && Math.hypot(x - L.spawnX, y - L.spawnY) < 3 * T) continue;
            return new double[]{x, y};
        }
        return null;
    }

    /** a pool keeps about 1.45 tiles of floor between it and walls, reefs and doors, and stays away from the room centre and the spawn */
    private P ok(Room r, double cx, double cy, double rx, double ry, double rot) {
        P d = new P(cx, cy, rx, ry, rot);
        int x0 = (int) Math.floor((cx - rx * 1.25) / T) - 2, x1 = (int) Math.floor((cx + rx * 1.25) / T) + 2, y0 = (int) Math.floor((cy - ry * 1.25) / T) - 2, y1 = (int) Math.floor((cy + ry * 1.25) / T) + 2;
        for (int ty = y0; ty <= y1; ty++) for (int tx = x0; tx <= x1; tx++) {
            if (!in(d, tx * T + 16, ty * T + 16, T * 1.45)) continue;
            if (tx < 0 || ty < 0 || tx >= L.W || ty >= L.H) return null;
            int q = L.idx(tx, ty);
            if (L.tiles[q] != Level.FLOOR || L.owner[q] != r.id || nearDoor(tx, ty, 1)) return null;
        }
        if (in(d, r.ccx, r.ccy, T * 1.8)) return null;
        if ("lobby".equals(r.type) && in(d, L.spawnX, L.spawnY, T * 2.2)) return null;
        for (P o : list) if (Math.abs(o.x - cx) < o.rx + rx + 1.6 * T && Math.abs(o.y - cy) < o.ry + ry + 1.6 * T) return null;
        for (Prop p : L.props) if (in(d, p.x, p.y, p.r + (p.block ? 26 : 4)) && (!PONDRM.contains(p.kind) || p.grp != null)) return null;
        return d;
    }

    private void gen() {
        for (Room r : L.rooms) {
            int base = "secret".equals(r.type) ? 0 : "lobby".equals(r.type) ? 2 : "boss".equals(r.type) ? 1 : 1 + (int) Math.floor(G.n() * 3);
            int nt = (int) Math.floor(base * .7 + G.n());
            for (int k = 0; k < nt; k++) {
                double rx = (1.3 + G.n() * 1.3) * T, ry = (.8 + G.n() * .7) * T, rot = G.n() * 6;
                for (int t = 0; t < 36; t++) {
                    double[] s = rspot(r, 2, 2.5);
                    if (s == null) continue;
                    double sc = t < 12 ? 1 : t < 24 ? .8 : .62;
                    P d = ok(r, s[0], s[1], rx * sc, ry * sc, rot);
                    if (d == null) continue;
                    list.add(d);
                    L.props.removeIf(p -> in(d, p.x, p.y, p.r + (p.block ? 26 : 4)));
                    break;
                }
            }
        }
    }

    // ------------------------------------------------------------ drawing (web drawTide)

    private static BufferedImage paint(P d) {
        int ax = (int) Math.round(d.rx / 2), ay = (int) Math.round(d.ry / 2), M = 7;
        int hx = (int) Math.ceil(ax * 1.24) + M + 1, hy = (int) Math.ceil(ay * 1.24) + M + 1, w = hx * 2, h = hy * 2;
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double dx = (x + .5 - hx) / ax, dy = (y + .5 - hy) / ay, a = Math.atan2(dy, dx), rad = 1 + .09 * Math.sin(3 * a + d.p1) + .05 * Math.sin(7 * a + d.p2), dd = Math.hypot(dx, dy) / rad;
            String col;
            if (dd > 1.08) {
                double out = Math.hypot(dx * ax, dy * ay) * (1 - 1.08 / dd);
                long hh = Clusters.H2(x * 13 + (int) d.x, y * 7 + (int) d.y) % 100;
                double bw = Math.max(1.6, 3.3 + 1.3 * Math.sin(5 * a + d.p2) + .9 * Math.sin(11 * a + d.p1) + (hh < 25 ? .8 : 0));
                if (out > bw) continue;
                col = out < 1 ? "#a08e62" : out > bw - 1 ? "#9a875c" : hh < 6 ? "#8e8064" : hh < 9 ? "#eab7a6" : hh < 24 ? "#e6dbb4" : hh < 34 ? "#b5a374" : "#d3c393";
            } else if (dd > 1) col = "#122636";
            else if (dd > 1 - 1.6 / ay) col = dy < 0 ? "#0c1c2a" : "#2c5a78";
            else if (dd > .8) col = dy < -.2 ? "#16486e" : "#1c5684";
            else col = ((y * 3 + x) % 11 == 0 && dd < .7) ? "#2a70a4" : (dy < -.35 ? "#185080" : "#1e5e92");
            im.setRGB(x, y, Util.c(col));
        }
        return Pix.managed(im);
    }

    void draw(MapRenderer M, double time) {
        for (P d : list) {
            if (!M.inViewW(d.x, d.y, d.rx + 30) || !M.tileVisible((int) (d.x / T), (int) (d.y / T))) continue;
            if (d.im == null) {
                d.im = paint(d);
                d.ax = (int) Math.round(d.x / 2 - d.im.getWidth() / 2.0);
                d.ay = (int) Math.round(d.y / 2 - d.im.getHeight() / 2.0);
            }
            M.lowBlit(d.im, d.ax, d.ay, 1);
            // ripples: pixel rings that grow and fade by colour
            double ax = Math.round(d.rx / 2), ay = Math.round(d.ry / 2);
            for (int i = 0; i < 2; i++) {
                double k = (time * .45 + i * .5 + d.rot) % 1, rr = .25 + k * .6;
                String col = k < .35 ? "#78bce6" : k < .7 ? "#4a92c4" : "#2c6ea2";
                int n = (int) Math.max(10, Math.round(ax * rr * 1.6));
                for (int j = 0; j < n; j++) {
                    double a = j / (double) n * 6.283;
                    M.bR(Math.round((d.x + Math.cos(a) * ax * rr * 2) / 2) * 2, Math.round((d.y + Math.sin(a) * ay * rr * 2) / 2) * 2, 1, 1, col);
                }
            }
            if (Math.floorMod((long) Math.floor(time * 2 + d.rot * 3), 5) == 0) M.bR(Math.round((d.x - ax * .3 * 2) / 2) * 2, Math.round((d.y - ay * .35 * 2) / 2) * 2, 1, 1, "#e0f4ff");
        }
    }

    /** web: small scattered sand patches (1-3 tiles each) in every room, never inside a pool */
    private void sand() {
        int W = L.W, N = W * L.H;
        int[] S = new int[N];
        boolean[] pondT = new boolean[N];
        for (P d : list) {
            int x0 = (int) Math.floor((d.x - d.rx * 1.3) / T), x1 = (int) Math.floor((d.x + d.rx * 1.3) / T), y0 = (int) Math.floor((d.y - d.ry * 1.3) / T), y1 = (int) Math.floor((d.y + d.ry * 1.3) / T);
            for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) if (x >= 0 && y >= 0 && x < W && y < L.H && in(d, x * T + 16, y * T + 16, 14)) pondT[L.idx(x, y)] = true;
        }
        int[] D4 = {1, -1, W, -W}, DD = {1 + W, -1 + W, 1 - W, -1 - W};
        for (Room r : L.rooms) {
            java.util.function.IntPredicate ok = m -> m >= 0 && m < N && L.tiles[m] == Level.FLOOR && L.owner[m] == r.id && !pondT[m];
            int n = (int) Math.round(r.w * r.h / 45.0) + 1;
            for (int i = 0, t = 0; i < n && t < n * 14; t++) {
                int tx = r.x0 + 1 + (int) Math.floor(G.n() * (r.w - 2)), ty = r.y0 + 1 + (int) Math.floor(G.n() * (r.h - 2)), k = L.idx(tx, ty);
                if (!ok.test(k) || S[k] != 0 || S[k + 1] != 0 || S[k - 1] != 0 || S[k + W] != 0 || S[k - W] != 0) continue;
                i++;
                boolean big = G.n() < .35;
                S[k] = 255;
                if (big || G.n() < .6) { int m = k + D4[(int) (G.n() * 4)]; if (ok.test(m)) S[m] = big ? 255 : 200; }
                if (big) { int m = k + DD[(int) (G.n() * 4)]; if (ok.test(m)) S[m] = Math.max(S[m], 170); }
                for (int dd : D4) if (G.n() < .3 && ok.test(k + dd)) S[k + dd] = Math.max(S[k + dd], 140);
            }
        }
        L.sand = S;
    }
}
