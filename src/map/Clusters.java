package map;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Mid-room cover. Every connected group of inner-wall tiles is drawn as ONE object with its own
 * random tombstones, coffins, bamboo, logs, crystals or boulders, ported from the web prototype.
 * Art coordinates are art pixels (16 per tile) relative to the cluster's top-left tile corner.
 */
final class Clusters {
    static final int CM = 20; // art-px margin around a cluster image (overhang)
    static final int[] NB4 = {1, -1, 0, 0};

    static final class Cl {
        final List<Integer> tiles = new ArrayList<>();
        int i, x0, y0, x1, y1, room = -1;
        long seed;
        String kind;
        BufferedImage cv;
        BufferedImage[] anim;
        double animRate;
        /** bamboo and kelp: the plants are painted live so they sway (null for still groups) */
        Sway sw;
        boolean bam;
        /** shake after a shot (bamboo and kelp sway, web shakePine), and the tile column that was hit */
        double shk;
        int shx;
        final List<double[]> glows = new ArrayList<>();
        /**
         * Level 4 bookshelves (see Shelves): sk = -1 not a shelf, 0 iron-bound and bullet-proof, 1 old and rickety (breaks
         * after several shots), 2 overstuffed (books fall out when shot). stage = how damaged or emptied the picture is.
         */
        int sk = -1, stage, lost;
        double hp, hp0;
        /** a broken shelf: its tiles are floor again and only the wreck is drawn */
        boolean dead;
    }

    final Level L;
    final int li;
    final List<Cl> list = new ArrayList<>();
    final int[] id;

    Clusters(Level L) {
        this.L = L;
        this.li = L.li;
        id = new int[L.W * L.H];
        java.util.Arrays.fill(id, -1);
        int W = L.W;
        for (int k = 0; k < L.tiles.length; k++) {
            if (id[k] >= 0 || !inner(k)) continue;
            Cl c = new Cl();
            c.i = list.size();
            ArrayList<Integer> q = new ArrayList<>();
            q.add(k);
            id[k] = c.i;
            while (!q.isEmpty()) {
                int m = q.remove(q.size() - 1);
                c.tiles.add(m);
                for (int d : new int[]{1, -1, W, -W}) {
                    int n = m + d;
                    // level 4: a bookshelf and a crystal that touch stay two objects
                    if (n >= 0 && n < id.length && id[n] < 0 && inner(n) && L.shelf.contains(n) == L.shelf.contains(m)) { id[n] = c.i; q.add(n); }
                }
            }
            int x0 = 1 << 30, y0 = 1 << 30, x1 = -1, y1 = -1;
            for (int m : c.tiles) { int x = m % W, y = m / W; x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y); }
            outer:
            for (int m : c.tiles) for (int d : new int[]{1, -1, W, -W}) {
                int n = m + d;
                if (n >= 0 && n < id.length && L.tiles[n] == Level.FLOOR && L.owner[n] >= 0) { c.room = L.owner[n]; break outer; }
            }
            c.x0 = x0; c.y0 = y0; c.x1 = x1; c.y1 = y1;
            c.seed = H2(x0 * 131 + y1 * 7, y0 * 71 + x1 * 3 + li * 977 + L.W);
            list.add(c);
        }
        mix();
        if (li == 1) for (Cl c : list) if ("rub".equals(c.kind)) L.bare.addAll(c.tiles);
        if (li == 3) shelfKinds();
    }

    /**
     * Level 4: half of the bookshelves are iron-bound (bullet-proof for good), a quarter are old and break after several
     * shots, a quarter are overstuffed and throw books out when shot. Dealt out over the whole level so the shares hold.
     */
    private void shelfKinds() {
        List<Cl> sh = new ArrayList<>();
        for (Cl c : list) if (L.shelf.contains(c.tiles.get(0))) sh.add(c);
        int n = sh.size();
        if (n == 0) return;
        R G = mkRng(H2(n * 131 + L.W, L.H * 17 + 5));
        int nBreak = (int) Math.round(n * .25), nBook = (int) Math.round(n * .25);
        if (n >= 3) { nBreak = Math.max(1, nBreak); nBook = Math.max(1, nBook); }
        else if (n == 2) { nBreak = G.n() < .5 ? 1 : 0; nBook = 1 - nBreak; }
        else { double v = G.n(); nBreak = v < .25 ? 1 : 0; nBook = v >= .25 && v < .5 ? 1 : 0; }
        int[] kinds = new int[n];
        for (int i = 0; i < n; i++) kinds[i] = i < nBreak ? 1 : i < nBreak + nBook ? 2 : 0;
        for (int i = n - 1; i > 0; i--) { int j = (int) (G.n() * (i + 1)), t = kinds[i]; kinds[i] = kinds[j]; kinds[j] = t; }
        // a shelf that leans on the room's own wall never breaks (the wall behind it has no finished face)
        for (int i = 0; i < n; i++) if (kinds[i] == 1 && touchesWall(sh.get(i))) {
            for (int j = 0; j < n; j++) if (kinds[j] != 1 && !touchesWall(sh.get(j))) { kinds[i] = kinds[j]; kinds[j] = 1; break; }
            if (kinds[i] == 1) kinds[i] = 0;
        }
        for (int i = 0; i < n; i++) {
            Cl c = sh.get(i);
            c.sk = kinds[i];
            c.hp0 = c.hp = Math.max(6, Math.min(12, 4 + c.tiles.size()));
        }
    }

    private boolean touchesWall(Cl c) {
        for (int k : c.tiles) for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
            int x = k % L.W + dx, y = k / L.W + dy;
            if (L.tileAt(x, y) == Level.WALL && !L.inner(x, y) || L.tileAt(x, y) == Level.VOID) return true;
        }
        return false;
    }

    private boolean inner(int k) { return L.tiles[k] == Level.WALL && L.owner[k] == Level.INNER; }

    // ------------------------------------------------------------ shared random helpers (same maths as the web version)
    static long H2(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return (h ^ (h >>> 16)) & 0xffffffffL;
    }

    interface R { double n(); }

    static R mkRng(long seed) {
        final int[] s = {(int) seed == 0 ? 1 : (int) seed};
        return () -> {
            s[0] = s[0] + 0x6D2B79F5;
            int t = s[0];
            t = (t ^ (t >>> 15)) * (t | 1);
            t ^= t + (t ^ (t >>> 7)) * (t | 61);
            return ((t ^ (t >>> 14)) & 0xffffffffL) / 4294967296.0;
        };
    }

    static int U(String hex) { return Cv.col(hex).getRGB(); }

    /** smooth value noise in -1..1 (sc = cell size, sd = seed) */
    static double vn(double x, double y, double sc, int sd) {
        double fx = x / sc, fy = y / sc;
        int ix = (int) Math.floor(fx), iy = (int) Math.floor(fy);
        double u = fx - ix, v = fy - iy;
        return (vh(ix, iy, sd) * (1 - u) + vh(ix + 1, iy, sd) * u) * (1 - v) + (vh(ix, iy + 1, sd) * (1 - u) + vh(ix + 1, iy + 1, sd) * u) * v;
    }

    private static double vh(int a, int b, int sd) { return (H2(a + sd, b + sd * 7) & 1023) / 511.5 - 1; }

    static String mixHex(String a, String b, double t) {
        java.awt.Color A = Cv.col(a), B = Cv.col(b);
        int r = (int) Math.round(A.getRed() + (B.getRed() - A.getRed()) * t), g = (int) Math.round(A.getGreen() + (B.getGreen() - A.getGreen()) * t), bl = (int) Math.round(A.getBlue() + (B.getBlue() - A.getBlue()) * t);
        return String.format("#%02x%02x%02x", r, g, bl);
    }

    static String sh(String col, double t) { return t > 0 ? mixHex(col, "#ffffff", t) : t < 0 ? mixHex(col, "#000000", -t) : col; }

    boolean isOp(int x, int y) {
        if (x < 0 || y < 0 || x >= L.W || y >= L.H) return false;
        byte t = L.tiles[y * L.W + x];
        return t == Level.FLOOR || t == Level.PIT;
    }

    // ------------------------------------------------------------ style per cluster
    static final Object[][][] CLK = {
            {{"tomb", .5}, {"coffin", .5}},
            {{"bam", .35}, {"log", .3}, {"stump", .15}, {"rub", .2}},
            {{"atl", .4}, {"kelp", .45}, {"rub", .15}},
            null,
            {{"obs", .5}, {"lava", .5}}};

    private String pick(R G, String no) {
        Object[][] W8 = CLK[li];
        double tot = 0;
        for (Object[] w : W8) if (!w[0].equals(no)) tot += (Double) w[1];
        double v = G.n() * tot;
        String last = null;
        for (Object[] w : W8) {
            if (w[0].equals(no)) continue;
            last = (String) w[0];
            v -= (Double) w[1];
            if (v <= 0) return last;
        }
        return last;
    }

    private void mix() {
        if (CLK[li] == null) {
            for (Cl c : list) c.kind = "";
            return;
        }
        Map<Integer, List<Cl>> by = new LinkedHashMap<>();
        for (Cl c : list) if (c.room >= 0) by.computeIfAbsent(c.room, k -> new ArrayList<>()).add(c);
        for (Map.Entry<Integer, List<Cl>> e : by.entrySet()) {
            int ri = e.getKey();
            List<Cl> cs = e.getValue();
            Room r = L.rooms.get(ri);
            double rx = r.x0 + r.w / 2.0, ry = r.y0 + r.h / 2.0;
            R G = mkRng(H2(ri * 97 + 31 + li * 7, L.W * 7 + cs.size() * 13 + L.W * L.H));
            LinkedHashMap<String, List<Cl>> gm = new LinkedHashMap<>();
            Map<String, double[]> gk = new HashMap<>();
            for (Cl c : cs) {
                double dx = (c.x0 + c.x1 + 1) / 2.0 - rx, dy = (c.y0 + c.y1 + 1) / 2.0 - ry;
                String k = Math.round(Math.abs(dx)) + "," + Math.round(dy);
                gm.computeIfAbsent(k, q -> new ArrayList<>()).add(c);
                gk.putIfAbsent(k, new double[]{dy, Math.abs(dx)});
            }
            List<String> keys = new ArrayList<>(gm.keySet());
            keys.sort((a, b) -> { double[] A = gk.get(a), B = gk.get(b); return A[0] != B[0] ? Double.compare(A[0], B[0]) : Double.compare(A[1], B[1]); });
            List<List<Cl>> units = new ArrayList<>();
            for (String k : keys) units.add(gm.get(k));
            if (units.size() == 1 && cs.size() > 1) {
                units.clear();
                List<Cl> s = new ArrayList<>(cs);
                s.sort((a, b) -> a.x0 != b.x0 ? a.x0 - b.x0 : a.y0 - b.y0);
                for (Cl c : s) { List<Cl> u = new ArrayList<>(); u.add(c); units.add(u); }
            }
            String[] ks = new String[units.size()];
            for (int i = 0; i < ks.length; i++) ks[i] = pick(G, null);
            if (ks.length > 1) {
                boolean same = true;
                for (String k : ks) if (!k.equals(ks[0])) same = false;
                if (same) { int i = (int) (G.n() * ks.length); ks[i] = pick(G, ks[i]); }
            }
            for (int i = 0; i < ks.length; i++) for (Cl c : units.get(i)) c.kind = ks[i];
        }
        for (Cl c : list) {
            if (c.kind == null) c.kind = pick(mkRng(c.seed), null);
            if (li == 2 && "atl".equals(c.kind)) for (int k : c.tiles) if (L.reefT.contains(k)) { c.kind = "kelp"; break; }
        }
    }

    // ------------------------------------------------------------ pixel buffer of one cluster
    final class Buf {
        final int tw, th, W, H, w, h;
        final int[] b;
        final byte[] fr;
        final byte[] mask;

        Buf(Cl c) {
            tw = c.x1 - c.x0 + 1; th = c.y1 - c.y0 + 1; W = tw * 16; H = th * 16; w = W + 2 * CM; h = H + 2 * CM;
            b = new int[w * h];
            mask = new byte[w * h];
            fr = new byte[tw * th];
            java.util.Arrays.fill(fr, (byte) -1);
            for (int ty = 0; ty < th; ty++) for (int tx = 0; tx < tw; tx++) {
                int x = c.x0 + tx, y = c.y0 + ty;
                if (id[y * L.W + x] != c.i) continue;
                boolean S = isOp(x, y + 1), N = isOp(x, y - 1);
                fr[ty * tw + tx] = (byte) (S ? (N ? 6 : 0) : 16);
            }
        }

        boolean F(int ax, int ay) { return ax >= 0 && ay >= 0 && ax < W && ay < H && fr[(ay >> 4) * tw + (ax >> 4)] >= 0; }
        void set(int ax, int ay, int col) { int X = ax + CM, Y = ay + CM; if (X >= 0 && Y >= 0 && X < w && Y < h) b[Y * w + X] = col; }
        int get(int ax, int ay) { int X = ax + CM, Y = ay + CM; return (X >= 0 && Y >= 0 && X < w && Y < h) ? b[Y * w + X] : 0; }
        boolean near(int ax, int ay, int r) {
            for (int dy = -r; dy <= r; dy++) for (int dx = -r; dx <= r; dx++) if (F(ax + dx, ay + dy)) return true;
            return false;
        }
        /** nbPut: draw and mark as part of the solid silhouette. */
        void put(double x, double y, String col) { put(x, y, U(col)); }
        /** while set, put() paints into this live plant instead of the still image */
        Sway.Plant cap;

        void put(double x, double y, int col) {
            int X = (int) Math.round(x), Y = (int) Math.round(y);
            if (cap != null) {
                if (X + CM >= 0 && Y + CM >= 0 && X + CM < w && Y + CM < h) {
                    cap.add(X + CM, Y + CM, col);
                }
                return;
            }
            set(X, Y, col);
            int k = (Y + CM) * w + X + CM;
            if (k >= 0 && k < mask.length && X + CM >= 0 && X + CM < w) mask[k] = 1;
        }
        BufferedImage image() { return image(b); }
        BufferedImage image(int[] px) {
            BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            im.setRGB(0, 0, w, h, px, 0, w);
            return Pix.managed(im);
        }
    }

    int[] centre(Cl c) {
        double mx = 0, my = 0;
        for (int k : c.tiles) { mx += (k % L.W) - c.x0; my += (k / L.W) - c.y0; }
        return new int[]{(int) ((mx / c.tiles.size() + .5) * 16), (int) ((my / c.tiles.size() + .5) * 16)};
    }

    static void nbSpecks(Buf B, Cl c, String[] cols, int mod) {
        for (int y = -2; y < B.H + 2; y++) for (int x = -2; x < B.W + 2; x++) {
            if (!B.near(x, y, 1)) continue;
            int n = (int) (H2(x + (int) (c.seed % 31), y * 5) % mod);
            if (n < cols.length) B.set(x, y, U(cols[n]));
        }
    }

    static void nbShadow(Buf B, double x, double y, double rx) {
        for (int dy = -2; dy <= 3; dy++) for (int dx = -(int) Math.ceil(rx); dx <= Math.ceil(rx); dx++) {
            if (Math.pow(dx / rx, 2) + Math.pow(dy / 3.2, 2) > 1) continue;
            int X = (int) Math.round(x + dx) + CM, Y = (int) Math.round(y + 1 + dy) + CM;
            if (X >= 0 && Y >= 0 && X < B.w && Y < B.h && B.mask[Y * B.w + X] == 0) B.b[Y * B.w + X] = 0x60000000;
        }
    }

    static void silOutline(Buf B, int col) {
        List<Integer> ol = new ArrayList<>();
        for (int Y = 1; Y < B.h - 1; Y++) for (int X = 1; X < B.w - 1; X++) {
            int k = Y * B.w + X;
            if (B.mask[k] != 0) continue;
            if (B.mask[k - 1] != 0 || B.mask[k + 1] != 0 || B.mask[k - B.w] != 0 || B.mask[k + B.w] != 0) ol.add(k);
        }
        for (int k : ol) B.b[k] = col;
    }

    /** Spots on a staggered grid, two rows per tile row, so every tile of the footprint gets an object. */
    static List<int[]> nbGrid(Buf B, R Rn, int sx, int sy, int y0) {
        int n = Math.max(1, (int) Math.round(B.W / (double) sx));
        double sp = B.W / (double) n;
        List<int[]> out = new ArrayList<>();
        int row = 0;
        for (int ty = 0; ty < B.th; ty++) for (int off : new int[]{Math.min(6, y0), 14}) {
            int y = ty * 16 + off;
            row++;
            for (int i = 0; i < n; i++) {
                int X = (int) Math.max(3, Math.min(B.W - 4, Math.round(sp * (i + .5) + (n > 1 ? (row % 2 == 1 ? 1 : -1) * sp * .2 : 0) + ((int) (Rn.n() * 3)) - 1)));
                int Y = Math.min(ty * 16 + 15, y + (int) (Rn.n() * 2));
                if (B.F(X, Y)) out.add(new int[]{X, Y, row});
            }
        }
        return out;
    }

    interface Put { void p(double x, double y, String col); }

    static final String[] LAVAF = {"#fff0a0", "#ffc040", "#ff8a20", "#e85c1a", "#cc421a", "#b8341a", "#c03a1a", "#d4481a"};

    static void footShadow(Buf B) {
        for (int x = -1; x <= B.W; x++) for (int y = 0; y < B.H + 3; y++) if (!B.F(x, y) && B.F(x, y - 1)) { B.set(x, y, 0x70000000); B.set(x, y + 1, 0x38000000); }
    }

    static void groundPatch(Buf B, Cl c, String[] cols, int edge) {
        for (int y = -3; y < B.H + 3; y++) for (int x = -3; x < B.W + 3; x++) {
            if (B.F(x, y)) { B.set(x, y, U(cols[(int) (H2(x + (int) (c.seed % 31), y * 7) % cols.length)])); continue; }
            int d = 9;
            for (int r = 1; r <= edge && d == 9; r++) if (B.near(x, y, r)) d = r;
            if (d == 9 || H2(x * 5 + (int) (c.seed % 17), y * 3) % (edge + 1) < d) continue;
            B.set(x, y, U(cols[(int) (H2(x, y + (int) (c.seed % 23)) % cols.length)]));
        }
    }

    /** 8 frames of lava flowing along the given points {x, y, t}. */
    static BufferedImage[] lavaAnim(Buf B, List<double[]> veins) {
        BufferedImage[] anim = new BufferedImage[8];
        for (int f = 0; f < 8; f++) {
            int[] b = new int[B.w * B.h];
            for (double[] v : veins) {
                int X = (int) v[0] + CM, Y = (int) v[1] + CM;
                if (X < 0 || Y < 0 || X >= B.w || Y >= B.h) continue;
                b[Y * B.w + X] = U(LAVAF[Math.floorMod((int) Math.floor(v[2] * .6) - f, 8)]);
            }
            anim[f] = B.image(b);
        }
        return anim;
    }

    static void nbRock(Put put, double x, double y, double rx, double ry, String[] pal, int sd) {
        double cy = y - ry + 1;
        for (int dy = -(int) Math.ceil(ry) - 1; dy <= Math.ceil(ry) + 1; dy++) for (int dx = -(int) Math.ceil(rx) - 1; dx <= Math.ceil(rx) + 1; dx++) {
            double a = Math.atan2(dy, dx), rr = 1 + .11 * Math.sin(a * 3 + sd) + .07 * Math.sin(a * 5 + sd * 2);
            double d = Math.hypot(dx / rx, dy / ry) / rr;
            if (d > 1) continue;
            double lit = -(dx / rx) * .6 - (dy / ry) * .85 + (H2(dx + sd * 7, dy + 3) % 5 == 0 ? -.25 : 0);
            put.p(x + dx, cy + dy, d > .88 ? pal[0] : lit > .55 ? pal[4] : lit > .12 ? pal[3] : lit > -.4 ? pal[2] : pal[1]);
        }
    }

    // ------------------------------------------------------------ build
    Cl build(Cl c) {
        if (c.cv != null) return c;
        switch (li) {
            case 0: if ("coffin".equals(c.kind)) ClusterArt.coffins(this, c); else ClusterArt.tombs(this, c); break;
            case 4: if ("obs".equals(c.kind)) ClusterArt.obsidian(this, c); else ClusterArt.lava(this, c); break;
            case 1:
                switch (c.kind) {
                    case "log": ClusterArt.logs(this, c); break;
                    case "stump": ClusterArt.stumps(this, c); break;
                    case "rub": ClusterArt.stonePile(this, c); break;
                    default: ClusterArt.bamboo(this, c);
                }
                break;
            case 2:
                if ("atl".equals(c.kind)) ClusterArt.atlantis(this, c); else if ("rub".equals(c.kind)) ClusterArt.rubble(this, c); else ClusterArt.kelp(this, c);
                break;
            case 3:
                if (c.sk >= 0) ClusterArt.shelves(this, c); else ClusterArt.crystal(this, c);
                break;
            default: ClusterArt.fallback(this, c);
        }
        return c;
    }
}
