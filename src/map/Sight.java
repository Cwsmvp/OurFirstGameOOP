package map;

import java.util.Arrays;

/**
 * What the player can see. Every room and every corridor is an "area", and each area is lit, dimmed or unseen:
 * <ul>
 * <li>inside a room only that room and its doors show, everything else is black;</li>
 * <li>in a corridor the corridor is lit and the rooms (and the other corridors) show at half brightness;</li>
 * <li>a change spreads out from the player in chunky square blocks that switch over in a few steps (pixel style),
 * never as a soft fade.</li>
 * </ul>
 * Every piece of a wall belongs to the floor it faces, so from inside a room the corridor's own walls beside a door stay
 * hidden and only the door itself shows (the renderer draws a door whole whenever one of its two sides is in sight).
 */
final class Sight {
    static final int LIT = 0, DIM = 1, BLACK = 2;
    /** how dark each level is drawn: lit, half brightness, unseen */
    static final double[] DARK = {0, .5, 1};
    /** the size of the blocks a change spreads in (map units; 8 = a quarter of a tile) */
    static final int BLOCK = 8;
    /** speed of the spreading ring (map px / s), width of its stepped front, how ragged the front is, number of steps */
    private static final double SWEEP = 660, BAND = 60, JIT = 13;
    private static final int STEPS = 3;
    /** the three strips a wall tile is cut into, both ways: 0..12, 12..20, 20..32 map units */
    private static final int[] TOP = {0, 1, 2}, LEFT = {0, 3, 6}, RIGHT = {2, 5, 8}, ALL = {0, 1, 2, 3, 4, 5, 6, 7, 8};

    private final Level L;
    final int NR, NA;
    /**
     * Areas of a tile: rooms 0..NR-1, corridors NR + corridor id, -1 none. A2 is a second area the tile also shows with
     * (doorways). A wall tile whose pieces belong to different areas has sub >= 0: piece p (0..8, row by row) has the
     * areas tab[sub + 2p] and tab[sub + 2p + 1], and A / A2 then hold the first two areas found in it.
     */
    final int[] A, A2, sub;
    private int[] tab = new int[1024];
    private int tabN;
    /** per area: the level it is going to, the level it had, and the ring that carries the change (radius -1 = settled) */
    final int[] lvl, prev;
    private final double[] wr, wx, wy, far;
    private final int[] wdir;
    private final double[][] box;
    /** per area, for the renderer: darkness of the old and the new level (d0, d1) and how much of the area's own light each has (f0, f1) */
    final double[] d0, d1, f0, f1;
    /** set by {@link #eval}: darkness and own-light share of an area at one block */
    double eD, eF;
    int curA = -1, curB = -1;
    private boolean first = true;

    Sight(Level L) {
        this.L = L;
        NR = L.rooms.size();
        NA = NR + L.corridors.size();
        int W = L.W, H = L.H, N = W * H;
        A = new int[N];
        A2 = new int[N];
        sub = new int[N];
        Arrays.fill(A, -1);
        Arrays.fill(A2, -1);
        Arrays.fill(sub, -1);
        for (int k = 0; k < N; k++) {
            int t = L.tiles[k];
            if (t != Level.FLOOR && t != Level.PIT) {
                continue;
            }
            int dr = L.doorOf[k], co = L.corrOf[k], ow = L.owner[k];
            if (dr >= 0) {
                A[k] = dr;
                A2[k] = co >= 0 ? NR + co : -1;
            } else if (ow >= 0) {
                A[k] = ow;
            } else if (co >= 0) {
                A[k] = NR + co;
            }
        }
        // walls: every piece belongs to the floor it faces (the same rules the wall painter and the wall mask use)
        int[] pc = new int[18];
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int k = L.idx(x, y), t = L.tiles[k];
                if (t == Level.FLOOR || t == Level.PIT) {
                    continue;
                }
                if (t == Level.WALL && L.owner[k] == Level.INNER) {
                    A[k] = roomAt(x, y);
                    continue;
                }
                Arrays.fill(pc, -1);
                boolean S = op(x, y + 1), N2 = op(x, y - 1), E = op(x + 1, y), Wd = op(x - 1, y);
                boolean up = faceW(x, y + 1);
                if (up) {
                    give(pc, ALL, x, y + 2);
                }
                if (t == Level.WALL) {
                    if (S) {
                        give(pc, ALL, x, y + 1);
                    }
                    if (N2) {
                        give(pc, TOP, x, y - 1);
                    }
                    if (E) {
                        give(pc, RIGHT, x + 1, y);
                    }
                    if (Wd) {
                        give(pc, LEFT, x - 1, y);
                    }
                    if (!N2 && !E && op(x + 1, y - 1)) {
                        give(pc, new int[]{2}, x + 1, y - 1);
                    }
                    if (!N2 && !Wd && op(x - 1, y - 1)) {
                        give(pc, new int[]{0}, x - 1, y - 1);
                    }
                    if (!S && !E && op(x + 1, y + 1)) {
                        give(pc, RIGHT, x + 1, y + 1);
                    }
                    if (!S && !Wd && op(x - 1, y + 1)) {
                        give(pc, LEFT, x - 1, y + 1);
                    }
                } else if (!up && L.tileAt(x, y + 1) == Level.WALL && !op(x, y + 2)) {
                    if (faceW(x + 1, y + 1) && op(x + 1, y + 2)) {
                        give(pc, RIGHT, x + 1, y + 2);
                    }
                    if (faceW(x - 1, y + 1) && op(x - 1, y + 2)) {
                        give(pc, LEFT, x - 1, y + 2);
                    }
                }
                store(k, pc);
            }
        }
        lvl = new int[NA];
        prev = new int[NA];
        Arrays.fill(lvl, BLACK);
        Arrays.fill(prev, BLACK);
        wr = new double[NA];
        Arrays.fill(wr, -1);
        wx = new double[NA];
        wy = new double[NA];
        far = new double[NA];
        wdir = new int[NA];
        d0 = new double[NA];
        d1 = new double[NA];
        f0 = new double[NA];
        f1 = new double[NA];
        Arrays.fill(d0, 1);
        Arrays.fill(d1, 1);
        // the box each area fills (with its walls), to know when a ring has crossed all of it
        box = new double[NA][];
        for (Room r : L.rooms) {
            box[r.id] = new double[]{(r.x0 - 2) * Level.T, (r.y0 - 5) * Level.T, (r.x0 + r.w + 2) * Level.T, (r.y0 + r.h + 2) * Level.T};
        }
        for (int i = 0; i < L.corridors.size(); i++) {
            double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9;
            for (int[] t : L.corridors.get(i).tiles) {
                x0 = Math.min(x0, t[0]);
                y0 = Math.min(y0, t[1]);
                x1 = Math.max(x1, t[0]);
                y1 = Math.max(y1, t[1]);
            }
            box[NR + i] = new double[]{(x0 - 2) * Level.T, (y0 - 5) * Level.T, (x1 + 3) * Level.T, (y1 + 3) * Level.T};
        }
    }

    /** open for the eye: floor, or a piece of mid-room cover (it stands inside the room, so the wall behind it is seen with the room) */
    private boolean op(int x, int y) {
        return L.isOpen(x, y) || inner(x, y);
    }

    private boolean inner(int x, int y) {
        return L.tileAt(x, y) == Level.WALL && L.owner[L.idx(x, y)] == Level.INNER;
    }

    private int roomAt(int x, int y) {
        for (Room r : L.rooms) {
            if (x >= r.x0 && x < r.x0 + r.w && y >= r.y0 && y < r.y0 + r.h) {
                return r.id;
            }
        }
        return -1;
    }

    private boolean faceW(int x, int y) {
        return L.tileAt(x, y) == Level.WALL && L.owner[L.idx(x, y)] != Level.INNER && op(x, y + 1);
    }

    /** the area a floor tile gives to the walls around it: its room or corridor; a doorway counts as corridor */
    private int areaOf(int x, int y) {
        if (x < 0 || y < 0 || x >= L.W || y >= L.H) {
            return -1;
        }
        int k = L.idx(x, y), co = L.corrOf[k], ow = L.owner[k];
        if (ow == Level.INNER) {
            return roomAt(x, y);
        }
        if (L.doorOf[k] >= 0) {
            return co >= 0 ? NR + co : L.doorOf[k];
        }
        return ow >= 0 ? ow : co >= 0 ? NR + co : -1;
    }

    private void give(int[] pc, int[] pieces, int fx, int fy) {
        int a = areaOf(fx, fy);
        if (a < 0) {
            return;
        }
        for (int p : pieces) {
            if (pc[2 * p] == a || pc[2 * p + 1] == a) {
                continue;
            }
            if (pc[2 * p] < 0) {
                pc[2 * p] = a;
            } else if (pc[2 * p + 1] < 0) {
                pc[2 * p + 1] = a;
            }
        }
    }

    private void store(int k, int[] pc) {
        boolean same = true;
        int a = -1, b = -1;
        for (int p = 0; p < 9; p++) {
            if (pc[2 * p] != pc[0] || pc[2 * p + 1] != pc[1]) {
                same = false;
            }
            for (int v : new int[]{pc[2 * p], pc[2 * p + 1]}) {
                if (v < 0 || v == a || v == b) {
                    continue;
                }
                if (a < 0) {
                    a = v;
                } else if (b < 0) {
                    b = v;
                }
            }
        }
        A[k] = a;
        A2[k] = b;
        if (same) {
            return;
        }
        if (tabN + 18 > tab.length) {
            tab = Arrays.copyOf(tab, tab.length * 2);
        }
        System.arraycopy(pc, 0, tab, tabN, 18);
        sub[k] = tabN;
        tabN += 18;
    }

    /** areas of piece p of a cut-up wall tile (see {@link #sub}) */
    int pieceA(int s, int p) {
        return tab[s + 2 * p];
    }

    int pieceB(int s, int p) {
        return tab[s + 2 * p + 1];
    }

    private void start(int a, int want, double px, double py) {
        prev[a] = lvl[a];
        lvl[a] = want;
        wx[a] = px;
        wy[a] = py;
        wr[a] = 0;
        wdir[a] = 1;
        double[] b = box[a];
        double dx = Math.max(Math.abs(px - b[0]), Math.abs(px - b[2])), dy = Math.max(Math.abs(py - b[1]), Math.abs(py - b[3]));
        far[a] = Math.hypot(dx, dy);
    }

    void update(double dt, double px, double py) {
        int tx = (int) Math.floor(px / Level.T), ty = (int) Math.floor(py / Level.T);
        if (tx >= 0 && ty >= 0 && tx < L.W && ty < L.H) {
            int k = L.idx(tx, ty);
            if (A[k] >= 0 && (L.tiles[k] == Level.FLOOR || L.tiles[k] == Level.PIT)) {
                curA = A[k];
                curB = A2[k];
            }
        }
        boolean corr = curA >= NR;
        for (int a = 0; a < NA; a++) {
            int want = (a == curA || a == curB) ? LIT : corr ? DIM : BLACK;
            if (first) { // the level has just started: the lobby opens up around the player straight away
                lvl[a] = prev[a] = want;
                if (want == LIT) {
                    prev[a] = BLACK;
                    start(a, LIT, px, py);
                    prev[a] = BLACK;
                    wr[a] = 150;
                }
                continue;
            }
            if (wr[a] < 0) {
                if (want != lvl[a]) {
                    start(a, want, px, py);
                }
            } else if (want == lvl[a]) {
                wdir[a] = 1;
            } else if (want == prev[a]) {
                wdir[a] = -1; // changed its mind half way: the ring shrinks back
            } else { // a third level while a ring is still running (rare): finish the old change at once
                if (wdir[a] < 0) {
                    lvl[a] = prev[a];
                }
                start(a, want, px, py);
            }
            if (wr[a] >= 0) {
                wr[a] += wdir[a] * SWEEP * dt;
                if (wdir[a] > 0 && wr[a] > far[a] + BAND + JIT) {
                    wr[a] = -1;
                    prev[a] = lvl[a];
                } else if (wdir[a] < 0 && wr[a] <= 0) {
                    wr[a] = -1;
                    lvl[a] = prev[a];
                }
            }
        }
        first = false;
        for (int a = 0; a < NA; a++) {
            int p = wr[a] < 0 ? lvl[a] : prev[a], n = lvl[a];
            d0[a] = DARK[p];
            d1[a] = DARK[n];
            double fp = p == LIT ? 1 : 0, fn = n == LIT ? 1 : 0;
            if (p == BLACK) {
                fp = fn;
            } else if (n == BLACK) {
                fn = fp;
            }
            f0[a] = fp;
            f1[a] = fn;
        }
    }

    /** true while a ring is still crossing area a, so its blocks have to be looked at one by one */
    boolean busy(int a) {
        return wr[a] >= 0;
    }

    private static double jit(double x, double y) {
        return (Util.hash((int) Math.floor(x / BLOCK), (int) Math.floor(y / BLOCK)) & 255) / 255.0;
    }

    /** how far the change of area a has got at the block around map point (x, y): 0 = still the old level, 1 = the new one, in steps */
    double q(int a, double x, double y) {
        double r = wr[a];
        if (r < 0) {
            return 1;
        }
        double dx = x - wx[a], dy = y - wy[a], dd = dx * dx + dy * dy;
        if (dd >= r * r) {
            return 0;
        }
        double t = (r - Math.sqrt(dd) - jit(x, y) * JIT) / BAND;
        if (t <= 0) {
            return 0;
        }
        return t >= 1 ? 1 : Math.ceil(t * (STEPS - 1)) / STEPS;
    }

    /** the block centre of a map coordinate */
    static double mid(double v) {
        return (Math.floor(v / BLOCK) + .5) * BLOCK;
    }

    /** works out {@link #eD} (darkness: 0 lit, .5 dimmed, 1 unseen, or a step in between) and {@link #eF} (share of its own light) of area a at block centre (x, y) */
    void eval(int a, double x, double y) {
        if (wr[a] < 0) {
            eD = d1[a];
            eF = f1[a];
            return;
        }
        double q = q(a, x, y);
        eD = d0[a] + (d1[a] - d0[a]) * q;
        eF = f0[a] + (f1[a] - f0[a]) * q;
    }

    /** darkness of area a at block centre (x, y) */
    double dark(int a, double x, double y) {
        return wr[a] < 0 ? d1[a] : d0[a] + (d1[a] - d0[a]) * q(a, x, y);
    }

    private double least(int a) {
        return a < 0 ? 1 : Math.min(d0[a], d1[a]);
    }

    /** the least darkness anywhere on a tile (used to skip drawing things nobody can see) */
    double tileAlpha(int x, int y) {
        if (x < 0 || y < 0 || x >= L.W || y >= L.H) {
            return 1;
        }
        int k = L.idx(x, y);
        return Math.min(least(A[k]), least(A2[k]));
    }
}
