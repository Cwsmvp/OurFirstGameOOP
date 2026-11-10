package map;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Flat details lying on the floor, like the web version: cobwebs, chains, bones and sitting skeletons (level 1),
 * moss, grass and roots (2), clams, starfish and seaweed (3), purple mist, cracks and goo (4),
 * glowing lava cracks, blood veins, hand prints and broken swords (5), and the wet stains left by broken bottles.
 * They never block anything.
 */
final class Decals {
    private static final int T = 32;

    static final class D {
        final String k;
        final double x, y, rot, s;
        boolean v;
        double life = -1;
        BufferedImage im; // cached art-resolution picture of a decal that does not move
        int ax, ay;
        double[][] pt, br; // lava crack path
        D(String k, double x, double y, double rot, double s) { this.k = k; this.x = x; this.y = y; this.rot = rot; this.s = s; }
    }

    private static final String[][] KINDS = {{"web", "chain", "web", "bones"}, {"moss", "moss", "grass", "root", "grass"}, {"clam", "star", "clam", "weed", "star", "clam"},
        {"mist", "crack", "goo", "mist", "goo"}, {"vein", "hand", "lcrack", "sword", "lcrack"}};
    private static final Map<String, BufferedImage> SPR = new HashMap<>();

    private final Level L;
    private final int li;
    final List<D> list = new ArrayList<>();
    private final Clusters.R G;

    private final Ponds ponds;

    Decals(Level L, Ponds ponds) {
        this.L = L;
        this.ponds = ponds;
        li = L.li;
        int sd = li * 7919;
        for (Room r : L.rooms) sd = sd * 31 + r.x0 * 7 + r.y0 * 13 + r.w;
        G = Clusters.mkRng(Clusters.H2(sd, L.W * 131 + L.H));
        gen();
        list.removeIf(d -> ponds.inAny(d.x, d.y, 8));
        // level 4: soft purple lamp pools along the middle of the corridors
        if (li == 3) for (Level.Corridor c : L.corridors) for (int[] t : c.tiles) if (t[2] != 1 && t[3] % 5 == 2) {
            L.lights.add(new Level.Light(t[0] * T + 16, t[1] * T + 16, Util.c("#8A3FC7"), 95, "pool", G.n() * 9));
        }
    }

    private BufferedImage poolIm;

    private String gp(String[] a) { return a[(int) Math.floor(G.n() * a.length)]; }

    private boolean floor(int tx, int ty) { return L.tileAt(tx, ty) == Level.FLOOR && L.owner[L.idx(tx, ty)] != Level.INNER; }

    private boolean nearDoor(int tx, int ty, int d) {
        for (int y = ty - d; y <= ty + d; y++) for (int x = tx - d; x <= tx + d; x++) if (x >= 0 && y >= 0 && x < L.W && y < L.H && L.doorOf[L.idx(x, y)] >= 0) return true;
        return false;
    }

    private void skel(double x, double y, double rot) {
        if (!floor((int) Math.floor(x), (int) Math.floor(y))) return;
        D d = new D("skel", x * T, y * T, rot, 1);
        d.v = G.n() < .5;
        list.add(d);
    }

    private double[] wallSpot(Room r, int inset, double minC) {
        for (int t = 0; t < 40; t++) {
            int side = (int) Math.floor(G.n() * 4), tx, ty;
            if (side < 2) { tx = r.x0 + 1 + (int) Math.floor(G.n() * (r.w - 2)); ty = side == 1 ? r.y0 + r.h - 1 - inset : r.y0 + inset; }
            else { ty = r.y0 + 1 + (int) Math.floor(G.n() * (r.h - 2)); tx = side == 2 ? r.x0 + inset : r.x0 + r.w - 1 - inset; }
            if (!floor(tx, ty) || nearDoor(tx, ty, 2)) continue;
            double x = tx * T + 16, y = ty * T + 16;
            if (Math.hypot(x - r.ccx, y - r.ccy) < minC * T) continue;
            if ("lobby".equals(r.type) && Math.hypot(x - L.spawnX, y - L.spawnY) < 3 * T) continue;
            return new double[]{x, y, side};
        }
        return null;
    }

    private void gen() {
        String[] K = KINDS[li];
        for (Room r : L.rooms) {
            if (li == 0) {
                double[][] cs = {{r.x0 + 1.2, r.y0 + 1.4, -.8}, {r.x0 + r.w - 1.2, r.y0 + 1.4, .8}};
                for (double[] c : cs) if (G.n() < .75) skel(c[0], c[1], c[2] + (G.n() - .5) * .5);
                // a skeleton sitting beside each doorway
                for (String s : new String[]{"t", "b", "l", "r"}) {
                    int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
                    if (s.equals("t") || s.equals("b")) {
                        int y = s.equals("t") ? r.y0 - 1 : r.y0 + r.h;
                        for (int x = r.x0; x < r.x0 + r.w; x++) if (y >= 0 && y < L.H && L.doorOf[L.idx(x, y)] == r.id) { lo = Math.min(lo, x); hi = Math.max(hi, x); }
                    } else {
                        int x = s.equals("l") ? r.x0 - 1 : r.x0 + r.w;
                        for (int y = r.y0; y < r.y0 + r.h; y++) if (x >= 0 && x < L.W && L.doorOf[L.idx(x, y)] == r.id) { lo = Math.min(lo, y); hi = Math.max(hi, y); }
                    }
                    if (hi < lo) continue;
                    double m = (lo + hi + 1) / 2.0, off = G.n() < .5 ? -2.4 : 2.4;
                    if (s.equals("t")) skel(m + off, r.y0 + .9, 0);
                    if (s.equals("b")) skel(m + off, r.y0 + r.h - .9, Math.PI);
                    if (s.equals("l")) skel(r.x0 + .9, m + off, -Math.PI / 2);
                    if (s.equals("r")) skel(r.x0 + r.w - .9, m + off, Math.PI / 2);
                }
            }
            if (li == 1) {
                for (int i = 0; i < 7; i++) {
                    double[] s = wallSpot(r, G.n() < .5 ? 0 : 1, 1);
                    if (s != null) list.add(new D("grass", s[0] + (G.n() - .5) * 16, s[1] + (G.n() - .5) * 10, G.n() * 6, 1));
                }
            }
            if (li == 4) {
                for (int y = r.y0; y < r.y0 + r.h; y++) for (int x = r.x0; x < r.x0 + r.w; x++) {
                    if (floor(x, y) && G.n() < .012) list.add(new D("lcrack", x * T + 16, y * T + 16, G.n() * 6.28, .8 + G.n() * .5));
                }
            }
            for (int y = r.y0; y < r.y0 + r.h; y++) for (int x = r.x0; x < r.x0 + r.w; x++) {
                if (floor(x, y) && G.n() < (li == 0 ? .015 : .045)) {
                    String k = gp(K);
                    if (!k.equals("chain")) list.add(new D(k, x * T + G.n() * T, y * T + G.n() * T, G.n() * 6.28, .8 + G.n() * .5));
                }
            }
        }
        for (Level.Corridor c : L.corridors) {
            for (int[] t : c.tiles) {
                int x = t[0], y = t[1];
                if (!floor(x, y)) continue;
                if (G.n() < (li == 0 ? .1 : .3)) {
                    String k = gp(K);
                    if (k.equals("chain") && t[2] != 1) k = "bones";
                    boolean ch = k.equals("chain");
                    list.add(new D(k, ch ? x * T + 16 : x * T + G.n() * T, ch ? y * T + 16 : y * T + G.n() * T, G.n() * 6.28, .8 + G.n() * .5));
                }
            }
        }
    }

    /** a broken bottle, jar or barrel leaves a stain that dries in 6 seconds */
    void stain(String propKind, double x, double y) {
        String k = propKind.equals("vial") || propKind.equals("jar") ? "puddleP" : propKind.equals("bottle") || propKind.equals("barrel") ? "wet" : null;
        if (k == null) return;
        D d = new D(k, x, y, 0, 1);
        d.life = 6;
        list.add(d);
    }

    void update(double dt) {
        for (Iterator<D> it = list.iterator(); it.hasNext(); ) {
            D d = it.next();
            if (d.life >= 0) {
                d.life -= dt;
                if (d.life <= 0) it.remove();
            }
        }
    }

    // ------------------------------------------------------------ sprites

    private static final Map<Character, String> BONE = new HashMap<>();
    static {
        BONE.put('w', "#e2d6b4"); BONE.put('s', "#b4a682"); BONE.put('d', "#2a1a10"); BONE.put('h', "#f6eed8");
    }

    private static BufferedImage bone() { return SPR.computeIfAbsent("bone", q -> Lamps.rows(new String[]{"w......w", "hwwwwwws", "s......s"}, BONE, "#1c120a")); }
    private static BufferedImage boneV() { return SPR.computeIfAbsent("boneV", q -> Lamps.rows(new String[]{"hws", ".w.", ".w.", ".w.", ".s.", "ws."}, BONE, "#1c120a")); }
    private static BufferedImage skelS() {
        return SPR.computeIfAbsent("skelS", q -> Lamps.rows(new String[]{"....hwww....", "...hwwwws...", "...wddwdds..", "...wddwdds..", "...swwdwws..", "....swsws...", ".....sws....",
            "..w.wwwww.w.", "..w.w.w.w.w.", "..w.wwwww.w.", "..ww.w.w.ww.", "...w.www.w..", ".....sws....", "...wwwwwww..", "..ww.....ww.", ".hww.....wwh", "hws.......sw"}, BONE, "#1c120a"));
    }
    private static BufferedImage clam() {
        Map<Character, String> p = new HashMap<>();
        p.put('c', "#c8a8b8"); p.put('C', "#e8d0dc"); p.put('d', "#8a6a7a");
        return SPR.computeIfAbsent("clam0", q -> Lamps.rows(new String[]{"..ccccc..", ".cCcCcCc.", "cCcCcCcCc", "ddddddddd"}, p, "#2a1820"));
    }
    private static BufferedImage star(int v) {
        Map<Character, String> p = new HashMap<>();
        p.put('o', v == 1 ? "#e86a3a" : "#d8506a"); p.put('O', v == 1 ? "#ffa070" : "#ff90a0");
        return SPR.computeIfAbsent("star" + v, q -> Lamps.rows(new String[]{"...o...", "..oOo..", "ooOOOoo", ".oOOOo.", "..oOo..", ".oo.oo.", "oo...oo"}, p, "#3a1010"));
    }
    private static BufferedImage grass(int v) {
        return SPR.computeIfAbsent("grass" + v, q -> {
            int seed = 5 + v * 11, w = 9, h = 7;
            Clusters.R R = Clusters.mkRng(seed);
            List<double[]> bl = new ArrayList<>();
            int n = 5 + (int) Math.floor(R.n() * 3);
            for (int i = 0; i < n; i++) bl.add(new double[]{1 + R.n() * (w - 2), h * (.45 + R.n() * .55), (R.n() - .5) * 1.6});
            WallDeco.SP P = new WallDeco.SP(w, h);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                for (double[] b : bl) {
                    double t = (h - 1 - y) / b[1];
                    if (t < 0 || t > 1) continue;
                    double cx = b[0] + b[2] * t * t * 3;
                    if (Math.abs(x - cx) < .6 + (1 - t) * .5) { P.p(x, y, t > .7 ? "#9ad452" : t > .35 ? "#6aa83a" : "#3e7a26"); break; }
                }
            }
            return P.img(null);
        });
    }

    // ------------------------------------------------------------ drawing

    void draw(MapRenderer M, double time) {
        ponds.draw(M, time);
        if (li == 3) {
            if (poolIm == null) {
                BufferedImage im = new BufferedImage(46, 46, BufferedImage.TYPE_INT_ARGB);
                Cv c = new Cv(im);
                c.scale(.5, .5);
                c.smoothing(true);
                c.fillStyle(Cv.radial(46, 46, 0, 44, new float[]{0, 1}, new String[]{"rgba(138,63,199,.35)", "rgba(138,63,199,0)"}));
                c.beginPath();
                c.arc(46, 46, 44, 0, 7);
                c.fill();
                c.dispose();
                poolIm = Pix.managed(im);
            }
            for (Level.Light l : L.lights) {
                if ("pool".equals(l.kind) && M.inViewW(l.x, l.y, 60) && M.tileVisible((int) (l.x / T), (int) (l.y / T))) {
                    M.lowBlit(poolIm, (int) Math.floor(l.x / 2) - 23, (int) Math.floor(l.y / 2) - 23, 1);
                }
            }
        }
        for (D d : list) {
            if (!M.inViewW(d.x, d.y, 40) || !M.tileVisible((int) (d.x / T), (int) (d.y / T))) continue;
            switch (d.k) {
                case "bones":
                    M.dSn(bone(), d.x, d.y + 3);
                    if (d.s > 1.05) M.dSn(boneV(), d.x + 6, d.y + 5);
                    continue;
                case "clam": M.dSn(clam(), d.x, d.y + 4); continue;
                case "star": M.dSn(star(d.s > 1.05 ? 1 : 0), d.x, d.y + 4); continue;
                case "grass": M.dSn(grass((((int) d.x) >> 3) & 1), d.x, d.y + 4); continue;
                case "skel": M.dSnF(skelS(), d.x, d.y + 14, d.v); continue;
                case "weed": {
                    double bx = Math.round(d.x / 2) * 2, by = Math.round(d.y / 2) * 2 + 6;
                    for (int i = -1; i <= 1; i++) for (int k = 0; k < 5 + (i == 0 ? 2 : 0); k++) {
                        long sw = Math.round(Math.sin(time * 2 + k * .6 + i) * k * .25);
                        M.bR(bx + (i * 3 + sw) * 2, by - k * 4, 1, 2, k > 3 ? "#3e8a6a" : "#2a6a52");
                    }
                    continue;
                }
                default:
                    break;
            }
            // every vector decal is painted once at art resolution and cached; only cheap changes happen per frame
            int R = d.k.equals("lcrack") ? 34 : d.k.equals("mist") ? 22 : 18;
            if (d.im == null) {
                d.ax = (int) Math.floor(d.x / 2) - R;
                d.ay = (int) Math.floor(d.y / 2) - R;
                BufferedImage im = new BufferedImage(R * 2, R * 2, BufferedImage.TYPE_INT_ARGB);
                Cv c = new Cv(im);
                c.translate(-d.ax, -d.ay);
                c.scale(.5, .5);
                c.smoothing(true);
                vector(c, d, -1);
                c.dispose();
                d.im = Pix.managed(im);
            }
            switch (d.k) {
                case "mist": M.lowBlit(d.im, d.ax + (int) Math.round(Math.sin(time * .5 + d.rot) * 3), d.ay, 1); break;
                case "lcrack": M.lowBlit(d.im, d.ax, d.ay, Math.min(1, .6 + .3 * Math.sin(time * 2 + d.x * .01))); break;
                case "puddleP":
                case "wet": M.lowBlit(d.im, d.ax, d.ay, Math.min(1, d.life / 2)); break;
                case "goo": {
                    M.lowBlit(d.im, d.ax, d.ay, 1);
                    double bp = (time * .7 + d.rot) % 1;
                    Cv c = M.lowBegin(d.x - 4, d.y - 10, 10, 10);
                    c.strokeStyle(Cv.rgba("#e8b0ff", .7 * (1 - bp))); c.lineWidth = 1; c.beginPath(); c.arc(d.x + 4, d.y - 1, 1.5 + bp * 3, 0, 7); c.stroke();
                    M.lowEnd(c);
                    break;
                }
                default: M.lowBlit(d.im, d.ax, d.ay, 1);
            }
        }
    }

    private void vector(Cv c, D d, double time) {
        c.save();
        c.translate(d.x, d.y);
        switch (d.k) {
            case "web":
                c.strokeStyle("rgba(220,210,190,.22)"); c.lineWidth = 1;
                for (int i = 0; i < 5; i++) { c.beginPath(); c.moveTo(0, 0); c.lineTo(Math.cos(i * .4 + d.rot) * 14, Math.sin(i * .4 + d.rot) * 14); c.stroke(); }
                for (int rr : new int[]{5, 10}) { c.beginPath(); c.arc(0, 0, rr, d.rot, d.rot + 1.6); c.stroke(); }
                break;
            case "chain":
                c.strokeStyle("#6d6250"); c.lineWidth = 2; c.setLineDash(new float[]{3, 2}); c.beginPath(); c.moveTo(0, -16); c.lineTo(0, 2); c.stroke(); c.setLineDash(null);
                c.fillStyle("#d8cba8"); c.beginPath(); c.arc(0, 6, 5, 0, 7); c.fill();
                c.fillStyle("#1a140c"); c.beginPath(); c.arc(-2, 5.5, 1.4, 0, 7); c.arc(2, 5.5, 1.4, 0, 7); c.fill();
                break;
            case "moss":
                c.fillStyle("rgba(61,107,53,.38)"); c.beginPath(); c.ellipse(0, 0, 13 * d.s, 8 * d.s, d.rot, 0, 7); c.fill();
                c.fillStyle("rgba(90,140,70,.3)"); c.beginPath(); c.ellipse(4, -2, 6 * d.s, 4 * d.s, d.rot, 0, 7); c.fill();
                break;
            case "root":
                c.rotate(d.rot); c.strokeStyle("#3b2e20"); c.lineWidth = 3.5; c.beginPath(); c.moveTo(-16, 0); c.bezierCurveTo(-6, -8, 4, 8, 16, 0); c.stroke();
                c.lineWidth = 2; c.beginPath(); c.moveTo(0, 1); c.lineTo(6, 9); c.stroke();
                break;
            case "mist":
                c.fillStyle("rgba(182,91,217,.09)"); c.beginPath(); c.ellipse(time < 0 ? 0 : Math.sin(time * .5 + d.rot) * 6, 0, 22 * d.s, 10 * d.s, 0, 0, 7); c.fill();
                break;
            case "crack":
                c.rotate(d.rot); c.strokeStyle("rgba(0,0,0,.45)"); c.lineWidth = 1.2;
                c.beginPath(); c.moveTo(-10, 0); c.lineTo(-3, 2); c.lineTo(2, -3); c.lineTo(10, 1); c.moveTo(2, -3); c.lineTo(4, -9); c.stroke();
                break;
            case "vein":
                c.rotate(d.rot); c.strokeStyle(Cv.rgba("#D1263A", .25)); c.lineWidth = 2.2;
                c.beginPath(); c.moveTo(-18, 0); c.bezierCurveTo(-8, -7, 0, 7, 9, -1); c.lineTo(18, 3); c.moveTo(0, 1); c.quadraticCurveTo(4, 8, 2, 14); c.stroke();
                break;
            case "hand":
                c.rotate(d.rot); c.fillStyle("rgba(110,20,28,.55)"); c.beginPath(); c.ellipse(0, 2, 4.5, 5, 0, 0, 7); c.fill();
                for (int i = 0; i < 4; i++) c.fillRect(-4.5 + i * 2.6, -7, 1.8, 6);
                c.fillRect(4, 0, 4, 1.8);
                break;
            case "sword":
                c.rotate(d.rot); c.fillStyle("#7d7f86"); c.fillRect(-2, -11, 3, 13); c.fillStyle("#4a3a2a"); c.fillRect(-6, 2, 11, 3); c.fillRect(-1.5, 5, 2.5, 6);
                break;
            case "goo": {
                c.fillStyle("rgba(130,40,190,.6)"); c.beginPath(); c.ellipse(0, 0, 15 * d.s, 9 * d.s, 0, 0, 7); c.ellipse(9 * d.s, 4 * d.s, 7 * d.s, 5 * d.s, 0, 0, 7); c.ellipse(-8 * d.s, -4 * d.s, 6 * d.s, 4 * d.s, 0, 0, 7); c.fill();
                c.fillStyle("rgba(200,120,250,.35)"); c.beginPath(); c.ellipse(-3, -2, 6 * d.s, 3 * d.s, 0, 0, 7); c.fill();
                break; // the bubble is drawn every frame on top
            }
            case "lcrack": {
                c.rotate(d.rot);
                if (d.pt == null) {
                    Clusters.R R = Clusters.mkRng((int) (d.x * 7 + d.y * 13));
                    List<double[]> pts = new ArrayList<>();
                    double x = -20 * d.s, y = 0;
                    pts.add(new double[]{x, y});
                    for (int i = 0; i < 6; i++) { x += 6 * d.s + R.n() * 4; y += (R.n() - .5) * 10; pts.add(new double[]{x, y}); }
                    List<double[]> B = new ArrayList<>();
                    for (int i = 1; i < pts.size() - 1; i += 2) { double bx = pts.get(i)[0], by = pts.get(i)[1]; B.add(new double[]{bx, by, bx + (R.n() - .5) * 14, by + (R.n() < .5 ? -1 : 1) * (6 + R.n() * 8)}); }
                    d.pt = pts.toArray(new double[0][]);
                    d.br = B.toArray(new double[0][]);
                }
                double a = 1; // pulsed when drawn
                c.lineCap = "round";
                Object[][] layers = {{6.0, "#ff4a10", .3}, {2.0, "#ffb040", 1.0}};
                for (Object[] ly : layers) {
                    c.strokeStyle(Cv.rgba((String) ly[1], (Double) ly[2] * Math.min(1, a))); c.lineWidth = (Double) ly[0];
                    c.beginPath(); c.moveTo(d.pt[0][0], d.pt[0][1]);
                    for (double[] q : d.pt) c.lineTo(q[0], q[1]);
                    for (double[] b : d.br) { c.moveTo(b[0], b[1]); c.lineTo(b[2], b[3]); }
                    c.stroke();
                }
                c.lineCap = "butt";
                break;
            }
            case "puddleP":
                c.fillStyle("rgba(138,63,199,.55)"); c.beginPath(); c.ellipse(0, 0, 13, 8, 0, 0, 7); c.fill();
                break;
            case "wet":
                c.fillStyle("rgba(79,143,191,.4)"); c.beginPath(); c.ellipse(0, 0, 14, 8, 0, 0, 7); c.fill();
                break;
            default:
                break;
        }
        c.restore();
    }
}
