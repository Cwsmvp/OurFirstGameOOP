package map;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds one level: a lobby, five fighting rooms and a boss room on a 5x4 grid,
 * joined by 3-tile corridors with a door at each end; then mid-room cover, water/lava pits and props.
 * Every room stays fully reachable from its doors, and the room centre stays free.
 */
final class LevelGen {
    private static final int T = Level.T, CW = 42, CH = 32, GW = 5, GH = 4;
    private static final byte VOID = Level.VOID, FLOOR = Level.FLOOR, WALL = Level.WALL, PIT = Level.PIT;
    private static final int INNER = Level.INNER;
    private static final int[][] D4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final List<String> BIG = Arrays.asList("blocks", "lcorner", "brackets2", "bars", "vbars", "pillars", "diag2");

    private final int li;
    private final long seed;
    private final Util.Rng rng;
    private List<Room> rooms;
    private List<int[]> edges;
    private int W, H, N;
    private byte[] tiles, vein;
    private int[] owner, doorOf, corrOf;
    private Level L;
    private int[] mark;
    private int stamp;

    // the room being carved
    private Room cr;
    private int rcx, rcy, hx, hy;

    private LevelGen(int li, long seed) {
        this.li = li;
        this.seed = seed;
        this.rng = new Util.Rng(seed);
    }

    static Level generate(int li, long seed) {
        return new LevelGen(li, seed).run();
    }

    static Level generateTutorial() {
        return new LevelGen(1, 2026L).runTutorial();
    }

    private double g() {
        return rng.next();
    }

    private <E> E gp(List<E> a) {
        return a.get((int) (g() * a.size()));
    }

    private String gp(String... a) {
        return a[(int) (g() * a.length)];
    }

    private int ri(int a, int b) {
        return a + (int) Math.floor(g() * (b - a + 1));
    }

    private int I(int x, int y) {
        return y * W + x;
    }

    private static boolean is(Room r, String t) {
        return t.equals(r.type);
    }

    private Level run() {
        buildGraph();
        layTiles(null);
        carveRooms();
        if (li == 2) {
            thinLevel3();
        }
        finishWalls();
        placeProps();
        return L;
    }

    private Level runTutorial() {
        buildTutorialGraph();
        layTiles(Theme.TUTORIAL_VILLAGE);
        finishWalls();
        placeProps();
        return L;
    }

    private void buildTutorialGraph() {
        Room[][] cells = new Room[GW][GH];
        rooms = new ArrayList<>();
        edges = new ArrayList<>();
        add(cells, 0, 1, "lobby", null);
        add(cells, 1, 1, "small", rooms.get(0));
        add(cells, 2, 1, "medium", rooms.get(1));
        add(cells, 3, 1, "boss", rooms.get(2));
    }

    // ------------------------------------------------------------------ room graph

    private void buildGraph() {
        for (int att = 0; att < 300; att++) {
            Room[][] cells = new Room[GW][GH];
            rooms = new ArrayList<>();
            edges = new ArrayList<>();
            add(cells, (int) (g() * GW), (int) (g() * GH), "lobby", null);
            int n = 5;
            List<String> types = new ArrayList<>(Arrays.asList("small", "medium", "large"));
            while (types.size() < n) {
                types.add(gp("small", "medium", "medium", "large"));
            }
            for (int i = types.size() - 1; i > 0; i--) {
                Collections.swap(types, i, (int) (g() * (i + 1)));
            }
            boolean ok = true;
            for (String t : types) {
                List<Room> c = new ArrayList<>();
                for (Room r : rooms) {
                    if (!free(cells, r).isEmpty()) {
                        c.add(r);
                    }
                }
                if (c.isEmpty()) {
                    ok = false;
                    break;
                }
                Room p = gp(c);
                int[] xy = gp(free(cells, p));
                add(cells, xy[0], xy[1], t, p);
            }
            if (!ok) {
                continue;
            }
            List<Room> bc = new ArrayList<>();
            for (Room r : rooms) {
                if (!is(r, "lobby") && !free(cells, r).isEmpty()) {
                    bc.add(r);
                }
            }
            bc.sort((a, b) -> b.depth - a.depth);
            if (bc.isEmpty() || bc.get(0).depth < 2) {
                continue;
            }
            int[] bxy = gp(free(cells, bc.get(0)));
            add(cells, bxy[0], bxy[1], "boss", bc.get(0));
            List<Room> normals = new ArrayList<>();
            for (Room r : rooms) {
                if (!is(r, "lobby") && !is(r, "boss") && !is(r, "event") && !is(r, "shop")) {
                    normals.add(r);
                }
            }
            List<Room> eventParents = new ArrayList<>();
            for (Room r : normals) {
                if (!free(cells, r).isEmpty()) {
                    eventParents.add(r);
                }
            }
            if (eventParents.isEmpty()) {
                continue;
            }
            Room ep1 = gp(eventParents);
            int[] exy1 = gp(free(cells, ep1));
            addEventRoom(cells, exy1[0], exy1[1], ep1);
            if (g() < 0.10) {
                eventParents.clear();
                for (Room r : normals) {
                    if (!free(cells, r).isEmpty()) {
                        eventParents.add(r);
                    }
                }
                if (!eventParents.isEmpty()) {
                    Room ep2 = gp(eventParents);
                    int[] exy2 = gp(free(cells, ep2));
                    addEventRoom(cells, exy2[0], exy2[1], ep2);
                }
            }
            List<Room> shopParents = new ArrayList<>();
            for (Room r : normals) {
                if (!free(cells, r).isEmpty()) {
                    shopParents.add(r);
                }
            }
            if (shopParents.isEmpty()) {
                continue;
            }
            Room sp = gp(shopParents);
            int[] sxy = gp(free(cells, sp));
            add(cells, sxy[0], sxy[1], "shop", sp);
            List<int[]> pairs = new ArrayList<>();
            for (Room a : normals) {
                for (Room b : normals) {
                    if (a.id < b.id && Math.abs(a.cx - b.cx) + Math.abs(a.cy - b.cy) == 1 && !hasEdge(a.id, b.id)) {
                        pairs.add(new int[]{a.id, b.id});
                    }
                }
            }
            if (!pairs.isEmpty() && g() < .75) {
                edges.add(gp(pairs));
            }
            break;
        }
    }

    private boolean hasEdge(int a, int b) {
        for (int[] e : edges) {
            if ((e[0] == a && e[1] == b) || (e[0] == b && e[1] == a)) {
                return true;
            }
        }
        return false;
    }

    private void addEventRoom(Room[][] cells, int cx, int cy, Room parent) {
        add(cells, cx, cy, "event", parent);
        Room er = rooms.get(rooms.size() - 1);
        Room.EventVariant[] pool = (li == 4)
                ? new Room.EventVariant[]{
                        Room.EventVariant.TREASURE,
                        Room.EventVariant.SACRIFICE,
                        Room.EventVariant.SUPPLY,
                        Room.EventVariant.TAMING
                }
                : Room.EventVariant.values();
        er.eventVariant = pool[(int) (g() * pool.length)];
    }

    private void add(Room[][] cells, int cx, int cy, String type, Room parent) {
        Room r = new Room(rooms.size(), type);
        r.cx = cx;
        r.cy = cy;
        r.depth = parent != null ? parent.depth + 1 : 0;
        rooms.add(r);
        cells[cx][cy] = r;
        if (parent != null) {
            edges.add(new int[]{parent.id, r.id});
        }
    }

    private List<int[]> free(Room[][] cells, Room r) {
        List<int[]> out = new ArrayList<>();
        for (int[] d : D4) {
            int x = r.cx + d[0], y = r.cy + d[1];
            if (x >= 0 && y >= 0 && x < GW && y < GH && cells[x][y] == null) {
                out.add(new int[]{x, y});
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ tiles, corridors, doors

    private static int[] size(String type) {
        switch (type) {
            case "lobby": return new int[]{22, 16};
            case "small": return new int[]{20, 14};
            case "medium": return new int[]{24, 18};
            case "large": return new int[]{28, 21};
            case "boss": return new int[]{36, 26};
            case "event": return new int[]{18, 14};
            case "shop": return new int[]{20, 16};
            default: return new int[]{15, 12};
        }
    }

    private void layTiles(Theme customTheme) {
        W = GW * CW + 4;
        H = GH * CH + 4;
        N = W * H;
        tiles = new byte[N];
        vein = new byte[N];
        owner = new int[N];
        doorOf = new int[N];
        corrOf = new int[N];
        mark = new int[N];
        Arrays.fill(owner, Level.NONE);
        Arrays.fill(doorOf, -1);
        Arrays.fill(corrOf, -1);
        L = new Level(li, W, H, tiles, owner, doorOf, corrOf, vein, customTheme);
        for (Room r : rooms) {
            int[] s = size(r.type);
            r.w = s[0];
            r.h = s[1];
            r.x0 = 2 + r.cx * CW + ((CW - r.w) >> 1);
            r.y0 = 2 + r.cy * CH + ((CH - r.h) >> 1);
            r.ccx = (r.x0 + r.w / 2.0) * T;
            r.ccy = (r.y0 + r.h / 2.0) * T;
            boolean safe = is(r, "lobby") || is(r, "event") || is(r, "shop");
            r.fs = safe ? "mosaic" : is(r, "boss") ? "tile" : gp("tile", "tile", "slab", "mosaic", "brick");
            r.state = safe ? "safe" : "idle";
            r.seen = is(r, "lobby");
            r.known = r.seen;
            for (int y = r.y0; y < r.y0 + r.h; y++) {
                for (int x = r.x0; x < r.x0 + r.w; x++) {
                    tiles[I(x, y)] = FLOOR;
                    owner[I(x, y)] = r.id;
                }
            }
            L.rooms.add(r);
        }
        for (int[] e : edges) {
            Room A = rooms.get(e[0]), B = rooms.get(e[1]);
            int ci = L.corridors.size();
            Level.Corridor c = new Level.Corridor(A.id, B.id);
            L.corridors.add(c);
            if (A.cx == B.cx) {
                if (A.cy > B.cy) {
                    Room t = A;
                    A = B;
                    B = t;
                }
                int xc = 2 + A.cx * CW + (CW >> 1);
                for (int y = A.y0 + A.h; y <= B.y0 - 1; y++) {
                    for (int x = xc - 1; x <= xc + 1; x++) {
                        tiles[I(x, y)] = FLOOR;
                        owner[I(x, y)] = Level.CORRIDOR;
                        corrOf[I(x, y)] = ci;
                        c.tiles.add(new int[]{x, y, (x == xc - 1 || x == xc + 1) ? 1 : 0, y});
                    }
                }
                for (int x = xc - 1; x <= xc + 1; x++) {
                    doorOf[I(x, A.y0 + A.h)] = A.id;
                    doorOf[I(x, B.y0 - 1)] = B.id;
                }
                c.horiz = false;
            } else {
                if (A.cx > B.cx) {
                    Room t = A;
                    A = B;
                    B = t;
                }
                int yc = 2 + A.cy * CH + (CH >> 1);
                for (int x = A.x0 + A.w; x <= B.x0 - 1; x++) {
                    for (int y = yc - 1; y <= yc + 1; y++) {
                        tiles[I(x, y)] = FLOOR;
                        owner[I(x, y)] = Level.CORRIDOR;
                        corrOf[I(x, y)] = ci;
                        c.tiles.add(new int[]{x, y, (y == yc - 1 || y == yc + 1) ? 1 : 0, x});
                    }
                }
                for (int y = yc - 1; y <= yc + 1; y++) {
                    doorOf[I(A.x0 + A.w, y)] = A.id;
                    doorOf[I(B.x0 - 1, y)] = B.id;
                }
                c.horiz = true;
            }
        }
        // sections of the top wall that jut into the room
        for (Room r : rooms) {
            if (r.w < 14 || g() > ((is(r, "lobby") || is(r, "boss")) ? 1 : .6)) {
                continue;
            }
            int jw = r.w >= 20 ? 3 : 2, f0 = (int) Math.round(r.w * .26);
            for (int f : new int[]{f0, r.w - f0 - jw}) {
                boolean ok = true;
                for (int i = -1; i <= jw; i++) {
                    if (doorOf[I(r.x0 + f + i, r.y0 - 1)] >= 0) {
                        ok = false;
                    }
                }
                for (int i = 0; i < jw; i++) {
                    if (tiles[I(r.x0 + f + i, r.y0)] != FLOOR || tiles[I(r.x0 + f + i, r.y0 + 1)] != FLOOR) {
                        ok = false;
                    }
                }
                if (ok) {
                    for (int i = 0; i < jw; i++) {
                        tiles[I(r.x0 + f + i, r.y0)] = WALL;
                        owner[I(r.x0 + f + i, r.y0)] = Level.NONE;
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ mid-room cover

    private boolean inR(int x, int y) {
        return x >= cr.x0 && x < cr.x0 + cr.w && y >= cr.y0 && y < cr.y0 + cr.h;
    }

    private boolean nD(int x, int y) {
        for (int yy = y - 2; yy <= y + 2; yy++) {
            for (int xx = x - 2; xx <= x + 2; xx++) {
                if (doorOf[I(xx, yy)] >= 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean can(int x, int y) {
        return inR(x, y) && tiles[I(x, y)] == FLOOR && (Math.abs(x - rcx) > 2 || Math.abs(y - rcy) > 2) && !nD(x, y);
    }

    private void pn(int x, int y) {
        if (can(x, y)) {
            tiles[I(x, y)] = PIT;
        }
    }

    private boolean okT(int x, int y) {
        return x >= cr.x0 + 3 && x <= cr.x0 + cr.w - 4 && y >= cr.y0 + 3 && y <= cr.y0 + cr.h - 4 && (Math.abs(x - rcx) > 2 || Math.abs(y - rcy) > 2);
    }

    private interface F2 {
        boolean f(int i, int j);
    }

    /** Big tidy clusters: mirrored over the room's axes, at least 2 tiles thick, door-to-centre lanes kept open. */
    private boolean carveBig(String lay) {
        Room r = cr;
        int qx0 = r.x0 + 3, qx1 = rcx - 3, qy0 = r.y0 + 3, qy1 = rcy - 3, qw = qx1 - qx0 + 1, qh = qy1 - qy0 + 1;
        if (qw < 3 || qh < 2) {
            return false;
        }
        List<int[]> bands = new ArrayList<>();
        for (int x = r.x0; x < r.x0 + r.w; x++) {
            if (doorOf[I(x, r.y0 - 1)] == r.id || doorOf[I(x, r.y0 + r.h)] == r.id) {
                bands.add(new int[]{0, x});
            }
        }
        for (int y = r.y0; y < r.y0 + r.h; y++) {
            if (doorOf[I(r.x0 - 1, y)] == r.id || doorOf[I(r.x0 + r.w, y)] == r.id) {
                bands.add(new int[]{1, y});
            }
        }
        final int t = qh >= 4 ? 2 : Math.min(2, qh);
        F2 f;
        boolean diag = false;
        switch (lay) {
            case "blocks":
            case "diag2": {
                diag = lay.equals("diag2");
                int bw = Math.min(qw - 1, Math.max(2, (int) Math.round(qw * (diag ? .75 : .6))));
                int bh = Math.min(qh, Math.max(2, (int) Math.round(qh * (diag ? .9 : .7))));
                int ox = Math.floorDiv(qw - bw, 2), oy = Math.floorDiv(qh - bh, 2);
                boolean rnd = bw >= 4 && bh >= 3;
                f = (i, j) -> {
                    int a = i - ox, b = j - oy;
                    if (a < 0 || b < 0 || a >= bw || b >= bh) {
                        return false;
                    }
                    return !(rnd && (a == 0 || a == bw - 1) && (b == 0 || b == bh - 1));
                };
                break;
            }
            case "lcorner": {
                int aw = Math.max(3, Math.min(qw, (int) Math.round(qw * .8)));
                f = (i, j) -> (j < t && i < aw) || (i < t && j < qh);
                break;
            }
            case "brackets2": {
                int aw = Math.max(3, Math.min(qw, (int) Math.round(qw * .7)));
                int ah = Math.max(2, Math.min(qh, (int) Math.round(qh * .8)));
                f = (i, j) -> (j >= qh - t && i >= qw - aw) || (i >= qw - t && j >= qh - ah);
                break;
            }
            case "bars": {
                int oy = Math.floorDiv(qh - t, 2);
                f = (i, j) -> j >= oy && j < oy + t && i >= 1;
                break;
            }
            case "vbars": {
                int ox = Math.floorDiv(qw - 2, 2);
                f = (i, j) -> i >= ox && i < ox + 2;
                break;
            }
            default: { // pillars
                int n = qw >= 8 ? 2 : 1, sp = qw / n;
                int py = (int) Math.floor((qh - 2) / 2.0);
                f = (i, j) -> {
                    for (int k = 0; k < n; k++) {
                        int px = (int) Math.floor(k * sp + (sp - 2) / 2.0);
                        if (i >= px && i < px + 2 && j >= py && j < py + 2) {
                            return true;
                        }
                    }
                    return false;
                };
            }
        }
        for (int j = 0; j < qh; j++) {
            for (int i = 0; i < qw; i++) {
                if (f.f(i, j)) {
                    int x = qx0 + i, y = qy0 + j, mx = 2 * r.x0 + r.w - 1 - x, my = 2 * r.y0 + r.h - 1 - y;
                    w2(bands, x, y);
                    w2(bands, mx, my);
                    if (!diag) {
                        w2(bands, mx, y);
                        w2(bands, x, my);
                    }
                }
            }
        }
        return true;
    }

    private void w2(List<int[]> bands, int x, int y) {
        if (!okT(x, y) || tiles[I(x, y)] != FLOOR) {
            return;
        }
        for (int[] b : bands) {
            if (b[0] == 0 ? Math.abs(x - b[1]) <= 1 : Math.abs(y - b[1]) <= 1) {
                return;
            }
        }
        tiles[I(x, y)] = WALL;
        owner[I(x, y)] = INNER;
    }

    private boolean carve(String lay) {
        Room r = cr;
        if (BIG.contains(lay)) {
            return carveBig(lay);
        }
        switch (lay) {
            case "islands": { // a broken ring of water around the centre
                int ax = ri(3, Math.max(3, hx - 3)), ay = ri(3, Math.max(3, hy - 2)), thk = 2, gw = ri(1, 2);
                boolean[] gaps = new boolean[4];
                boolean any = false;
                for (int i = 0; i < 4; i++) {
                    gaps[i] = g() < .7;
                    any |= gaps[i];
                }
                if (!any) {
                    gaps[ri(0, 3)] = true;
                }
                for (int t = 0; t < thk; t++) {
                    int X0 = rcx - ax - t, X1 = rcx + ax + t, Y0 = rcy - ay - t, Y1 = rcy + ay + t;
                    for (int x = X0; x <= X1; x++) {
                        if (!(gaps[0] && Math.abs(x - rcx) <= gw)) {
                            pn(x, Y0);
                        }
                        if (!(gaps[1] && Math.abs(x - rcx) <= gw)) {
                            pn(x, Y1);
                        }
                    }
                    for (int y = Y0; y <= Y1; y++) {
                        if (!(gaps[2] && Math.abs(y - rcy) <= gw)) {
                            pn(X0, y);
                        }
                        if (!(gaps[3] && Math.abs(y - rcy) <= gw)) {
                            pn(X1, y);
                        }
                    }
                }
                return true;
            }
            case "pools": {
                boolean sw = li == 1;
                int n = sw ? ri(2, 3) : ri(2, 4);
                for (int k = 0; k < n; k++) {
                    int px = r.x0 + (sw ? ri(3, r.w - 4) : ri(2, r.w - 3)), py = r.y0 + (sw ? ri(3, r.h - 4) : ri(2, r.h - 3));
                    double rx = sw ? 1.6 + g() * 1.8 : 1 + g() * 1.8, ry = sw ? 1.2 + g() * 1.2 : .9 + g() * 1.3;
                    for (int y = (int) Math.floor(py - ry); y <= Math.ceil(py + ry); y++) {
                        for (int x = (int) Math.floor(px - rx); x <= Math.ceil(px + rx); x++) {
                            double dx = (x - px) / rx, dy = (y - py) / ry;
                            if (dx * dx + dy * dy <= 1) {
                                pn(x, y);
                            }
                        }
                    }
                }
                return true;
            }
            case "chasm": {
                boolean vert = g() < (r.w > r.h ? .55 : .3), two;
                int thk = ri(1, 2);
                two = g() < .6;
                if (!vert) {
                    int yy = rcy + (g() < .5 ? -1 : 1) * ri(3, Math.max(3, hy - 2)), dir = yy < rcy ? -1 : 1;
                    int b1 = r.x0 + ri(2, Math.max(2, hx - 3)), b2 = r.x0 + r.w - 1 - ri(2, Math.max(2, hx - 3));
                    for (int x = r.x0; x < r.x0 + r.w; x++) {
                        if (Math.abs(x - b1) <= 1 || (two && Math.abs(x - b2) <= 1)) {
                            continue;
                        }
                        for (int t = 0; t < thk; t++) {
                            pn(x, yy + t * dir);
                        }
                    }
                } else {
                    int xx = rcx + (g() < .5 ? -1 : 1) * ri(3, Math.max(3, hx - 3)), dir = xx < rcx ? -1 : 1;
                    int b1 = r.y0 + ri(2, Math.max(2, hy - 2)), b2 = r.y0 + r.h - 1 - ri(2, Math.max(2, hy - 2));
                    for (int y = r.y0; y < r.y0 + r.h; y++) {
                        if (Math.abs(y - b1) <= 1 || (two && Math.abs(y - b2) <= 1)) {
                            continue;
                        }
                        for (int t = 0; t < thk; t++) {
                            pn(xx + t * dir, y);
                        }
                    }
                }
                return true;
            }
            case "rpools": {
                int n = ri(2, 3);
                for (int k = 0; k < n; k++) {
                    int pw = ri(2, 3), ph = 2, px = r.x0 + ri(2, r.w - 2 - pw), py = r.y0 + ri(2, r.h - 2 - ph);
                    for (int y = py; y < py + ph; y++) {
                        for (int x = px; x < px + pw; x++) {
                            pn(x, y);
                        }
                    }
                }
                return true;
            }
            default:
                return true;
        }
    }

    /** Every floor tile of the room must be reachable from a door, and the centre must stay floor. */
    private boolean connected(Room r, boolean needCentre) {
        int total = 0, start = -1;
        for (int y = r.y0; y < r.y0 + r.h; y++) {
            for (int x = r.x0; x < r.x0 + r.w; x++) {
                int k = I(x, y);
                if (tiles[k] != FLOOR) {
                    continue;
                }
                total++;
                if (start < 0 && (doorOf[k - 1] >= 0 || doorOf[k + 1] >= 0 || doorOf[k - W] >= 0 || doorOf[k + W] >= 0)) {
                    start = k;
                }
            }
        }
        if (start < 0) {
            return true;
        }
        int n = flood(start, r.id);
        return n == total && (!needCentre || tiles[I(r.x0 + (r.w >> 1), r.y0 + (r.h >> 1))] == FLOOR);
    }

    private int flood(int start, int roomId) {
        stamp++;
        int[] q = new int[N];
        int qn = 0, n = 1;
        q[qn++] = start;
        mark[start] = stamp;
        while (qn > 0) {
            int k = q[--qn];
            for (int d : new int[]{1, -1, W, -W}) {
                int m = k + d;
                if (mark[m] != stamp && tiles[m] == FLOOR && owner[m] == roomId) {
                    mark[m] = stamp;
                    n++;
                    q[qn++] = m;
                }
            }
        }
        return n;
    }

    private int[] snapshot(Room r) {
        int[] s = new int[r.w * r.h * 2];
        int i = 0;
        for (int y = r.y0; y < r.y0 + r.h; y++) {
            for (int x = r.x0; x < r.x0 + r.w; x++) {
                s[i++] = tiles[I(x, y)];
                s[i++] = owner[I(x, y)];
            }
        }
        return s;
    }

    private void restore(Room r, int[] s) {
        int i = 0;
        for (int y = r.y0; y < r.y0 + r.h; y++) {
            for (int x = r.x0; x < r.x0 + r.w; x++) {
                tiles[I(x, y)] = (byte) s[i++];
                owner[I(x, y)] = s[i++];
                vein[I(x, y)] = 0;
            }
        }
    }

    private int innerCount(Room r) {
        int n = 0;
        for (int y = r.y0; y < r.y0 + r.h; y++) {
            for (int x = r.x0; x < r.x0 + r.w; x++) {
                if (owner[I(x, y)] == INNER) {
                    n++;
                }
            }
        }
        return n;
    }

    private void cutT(int x, int y) {
        tiles[I(x, y)] = VOID;
        owner[I(x, y)] = Level.NONE;
    }

    private void carveRooms() {
        for (Room r : rooms) {
            if (is(r, "lobby") || is(r, "event") || is(r, "shop") || (is(r, "boss") && li == 2)) {
                continue;
            }
            cr = r;
            rcx = r.x0 + (r.w >> 1);
            rcy = r.y0 + (r.h >> 1);
            hx = r.w >> 1;
            hy = r.h >> 1;
            // room outline: plain, cut corners (octagon), cross, or notched corners
            r.shape = is(r, "boss") ? "rect" : gp("rect", "rect", "oct", "oct", "cross", "notch");
            if (r.shape.equals("oct")) {
                int c = ri(2, 3);
                for (int dy = 0; dy < c; dy++) {
                    for (int dx = 0; dx < c - dy; dx++) {
                        cutT(r.x0 + dx, r.y0 + dy);
                        cutT(r.x0 + r.w - 1 - dx, r.y0 + dy);
                        cutT(r.x0 + dx, r.y0 + r.h - 1 - dy);
                        cutT(r.x0 + r.w - 1 - dx, r.y0 + r.h - 1 - dy);
                    }
                }
            }
            if (r.shape.equals("cross")) {
                int a = Math.max(2, (int) Math.round(r.w * .2)), b = Math.max(2, (int) Math.round(r.h * .2));
                for (int dy = 0; dy < b; dy++) {
                    for (int dx = 0; dx < a; dx++) {
                        cutT(r.x0 + dx, r.y0 + dy);
                        cutT(r.x0 + r.w - 1 - dx, r.y0 + dy);
                        cutT(r.x0 + dx, r.y0 + r.h - 1 - dy);
                        cutT(r.x0 + r.w - 1 - dx, r.y0 + r.h - 1 - dy);
                    }
                }
            }
            if (r.shape.equals("notch")) {
                List<int[]> cs = new ArrayList<>();
                for (int[] c : new int[][]{{0, 0}, {1, 0}, {0, 1}, {1, 1}}) {
                    if (g() < .5) {
                        cs.add(c);
                    }
                }
                if (cs.isEmpty()) {
                    cs.add(new int[]{1, 1});
                }
                int a = ri(3, 4), b = ri(2, 3);
                for (int[] s : cs) {
                    for (int dy = 0; dy < b; dy++) {
                        for (int dx = 0; dx < a; dx++) {
                            cutT(s[0] == 1 ? r.x0 + r.w - 1 - dx : r.x0 + dx, s[1] == 1 ? r.y0 + r.h - 1 - dy : r.y0 + dy);
                        }
                    }
                }
            }
            int[] snap = snapshot(r);
            List<String> pool = new ArrayList<>(Arrays.asList("blocks", "blocks", "blocks", "lcorner", "lcorner", "brackets2", "brackets2", "bars", "vbars", "pillars", "diag2", "diag2"));
            if (li != 0) {
                pool.add("chasm");
            }
            if (li == 1) {
                pool.addAll(Arrays.asList("pools", "pools", "pools", "pools"));
            }
            if (li == 2) {
                pool.addAll(Arrays.asList("islands", "pools", "pools", "islands"));
            }
            if (li >= 3) {
                pool.addAll(Arrays.asList("pools", "rpools", "rpools"));
            }
            if (li == 3) {
                pool.addAll(Arrays.asList("bars", "bars", "vbars"));
            }
            if (is(r, "boss")) {
                pool.clear();
                pool.add("pillars");
            }
            String lay = "none";
            List<String> water = Arrays.asList("islands", "pools", "chasm", "rpools");
            for (int tries = 0; tries < 12; tries++) {
                lay = tries < 11 ? gp(pool) : "blocks";
                if (!carve(lay)) {
                    restore(r, snap);
                    lay = "none";
                    continue;
                }
                double pw = li >= 3 ? .45 : li == 1 ? .55 : li == 2 ? .3 : 0;
                if (!is(r, "boss") && g() < pw && !water.contains(lay)) {
                    carve(li >= 3 ? "rpools" : "pools");
                }
                if (connected(r, true)) {
                    break;
                }
                restore(r, snap);
                lay = "none";
            }
            r.layout = lay;
            // every fighting room gets real cover in the middle
            int inner = innerCount(r), need = is(r, "small") ? 8 : is(r, "boss") ? 16 : 12;
            if (inner < need) {
                List<String> order = new ArrayList<>(Arrays.asList("blocks", "pillars", "brackets2", "lcorner", "bars", "vbars", "diag2"));
                double[] keys = new double[order.size()];
                for (int i = 0; i < keys.length; i++) {
                    keys[i] = g();
                }
                Integer[] ix = {0, 1, 2, 3, 4, 5, 6};
                Arrays.sort(ix, (a, b) -> Double.compare(keys[a], keys[b]));
                List<String> sorted = new ArrayList<>();
                for (int i : ix) {
                    sorted.add(order.get(i));
                }
                for (String l2 : is(r, "boss") ? Arrays.asList("pillars") : sorted) {
                    int[] s2 = snapshot(r);
                    if (carve(l2) && connected(r, true) && innerCount(r) >= inner + 4) {
                        break;
                    }
                    restore(r, s2);
                }
            }
            List<String> noRug = Arrays.asList("islands", "pools", "chasm", "none");
            if (!noRug.contains(lay) && g() < .75) {
                int rw = Math.min(r.w - 6, 5 + (int) (g() * (r.w - 9))), rh = Math.min(r.h - 6, 3 + (int) (g() * (r.h - 7)));
                r.rug = new int[]{rcx - (rw >> 1), rcy - (rh >> 1), rcx - (rw >> 1) + rw - 1, rcy - (rh >> 1) + rh - 1};
            }
        }
    }

    /** Level 3: 30% fewer obstacles. Whole mirrored groups of mid-room walls and water holes are dropped. */
    private void thinLevel3() {
        for (String kind : new String[]{"wall", "pit"}) {
            boolean wall = kind.equals("wall");
            List<Object[]> groups = new ArrayList<>(); // {room, int[] tiles, n, gone}
            int total = 0;
            for (Room r : rooms) {
                Set<Integer> seen = new HashSet<>();
                List<List<Integer>> comps = new ArrayList<>();
                for (int y = r.y0; y < r.y0 + r.h; y++) {
                    for (int x = r.x0; x < r.x0 + r.w; x++) {
                        int k0 = I(x, y);
                        if (seen.contains(k0) || !isK(k0, wall)) {
                            continue;
                        }
                        List<Integer> m = new ArrayList<>(), q = new ArrayList<>();
                        q.add(k0);
                        seen.add(k0);
                        while (!q.isEmpty()) {
                            int k = q.remove(q.size() - 1);
                            m.add(k);
                            for (int d : new int[]{1, -1, W, -W}) {
                                int n = k + d, nx = n % W, ny = n / W;
                                if (!seen.contains(n) && nx >= r.x0 && nx < r.x0 + r.w && ny >= r.y0 && ny < r.y0 + r.h && isK(n, wall)) {
                                    seen.add(n);
                                    q.add(n);
                                }
                            }
                        }
                        comps.add(m);
                    }
                }
                double cxr = r.x0 + (r.w - 1) / 2.0, cyr = r.y0 + (r.h - 1) / 2.0;
                Map<String, List<Integer>> byKey = new LinkedHashMap<>();
                for (List<Integer> m : comps) {
                    double sx = 0, sy = 0;
                    for (int k : m) {
                        sx += k % W;
                        sy += k / W;
                    }
                    String key = Math.round(Math.abs(sx / m.size() - cxr)) + "," + Math.round(Math.abs(sy / m.size() - cyr)) + "," + m.size();
                    byKey.computeIfAbsent(key, z -> new ArrayList<>()).addAll(m);
                }
                for (List<Integer> gl : byKey.values()) {
                    groups.add(new Object[]{r, gl, gl.size(), false});
                    total += gl.size();
                }
            }
            int[] target = {(int) Math.round(total * .3)};
            Map<Room, Integer> left = new java.util.HashMap<>();
            for (Object[] gr : groups) {
                left.merge((Room) gr[0], 1, Integer::sum);
            }
            for (int i = groups.size() - 1; i > 0; i--) {
                Collections.swap(groups, i, (int) (g() * (i + 1)));
            }
            for (Object[] gr : groups) {
                if (target[0] <= 0) {
                    break;
                }
                if ((int) gr[2] > target[0] + 6) {
                    continue;
                }
                if (wall && left.get((Room) gr[0]) <= 1) {
                    continue;
                }
                drop(gr, target, left);
            }
            if (target[0] > total * .1) {
                Object[] best = null;
                for (Object[] gr : groups) {
                    if ((boolean) gr[3] || (wall && left.get((Room) gr[0]) <= 1)) {
                        continue;
                    }
                    if (best == null || (int) gr[2] < (int) best[2]) {
                        best = gr;
                    }
                }
                if (best != null) {
                    drop(best, target, left);
                }
            }
        }
    }

    private boolean isK(int k, boolean wall) {
        return wall ? (tiles[k] == WALL && owner[k] == INNER) : tiles[k] == PIT;
    }

    @SuppressWarnings("unchecked")
    private void drop(Object[] gr, int[] target, Map<Room, Integer> left) {
        Room r = (Room) gr[0];
        for (int k : (List<Integer>) gr[1]) {
            tiles[k] = FLOOR;
            owner[k] = r.id;
            vein[k] = 0;
        }
        target[0] -= (int) gr[2];
        left.put(r, left.get(r) - 1);
        gr[3] = true;
    }

    private void finishWalls() {
        for (int k = 0; k < N; k++) {
            if (owner[k] == INNER) {
                vein[k] = 0;
            }
        }
        List<Room> rs = new ArrayList<>(rooms);
        for (int i = rs.size() - 1; i > 0; i--) {
            Collections.swap(rs, i, (int) (g() * (i + 1)));
        }
        for (int i = 0; i < rs.size(); i++) {
            rs.get(i).alt = i % 2;
        }
        for (Level.Corridor c : L.corridors) {
            int[] t0 = c.tiles.get(0);
            c.mid = c.horiz ? t0[1] + 1 : t0[0] + 1;
            for (int[] t : c.tiles) {
                L.lane[I(t[0], t[1])] = (byte) (t[2] == 1 ? 1 : 2);
                L.laneH[I(t[0], t[1])] = (byte) (c.horiz ? 1 : 0);
            }
        }
        // the void next to any floor becomes wall
        for (int y = 1; y < H - 1; y++) {
            for (int x = 1; x < W - 1; x++) {
                if (tiles[I(x, y)] != VOID) {
                    continue;
                }
                boolean f = false;
                for (int dy = -1; dy <= 1 && !f; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int t = tiles[I(x + dx, y + dy)];
                        if (t == FLOOR || t == PIT) {
                            f = true;
                            break;
                        }
                    }
                }
                if (f) {
                    tiles[I(x, y)] = WALL;
                    if (g() < .33) {
                        vein[I(x, y)] = (byte) (1 + (int) (g() * 3));
                    }
                }
            }
        }
        // walls that only face a corridor are drawn in the corridor's grey stone
        for (int y = 1; y < H - 1; y++) {
            for (int x = 1; x < W - 1; x++) {
                if (tiles[I(x, y)] != WALL || owner[I(x, y)] == INNER) {
                    continue;
                }
                boolean c = false, rm = false;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int k = I(x + dx, y + dy);
                        if (tiles[k] == FLOOR) {
                            if (owner[k] == Level.CORRIDOR) {
                                c = true;
                            } else if (owner[k] >= 0) {
                                rm = true;
                            }
                        }
                    }
                }
                if (c && !rm) {
                    L.cwall[I(x, y)] = 1;
                }
            }
        }
        Room lobby = rooms.get(0);
        L.spawnX = lobby.ccx;
        L.spawnY = (lobby.y0 + lobby.h - 3) * T;
    }

    // ------------------------------------------------------------------ props

    /**
     * Level 4: each group of mid-room wall tiles becomes a bookshelf, an amethyst monolith, a group of cauldrons or a row
     * of witch desks with cauldrons at the ends. A few short straight runs become 2-tile deep bookshelves.
     * Bookshelves and cauldrons are always separate objects: a cauldron never stands against a bookshelf.
     */
    private void level4Walls(Room r) {
        Set<Integer> seen = new HashSet<>();
        List<List<Integer>> comps = new ArrayList<>();
        for (int y = r.y0; y < r.y0 + r.h; y++) {
            for (int x = r.x0; x < r.x0 + r.w; x++) {
                int k = I(x, y);
                if (owner[k] != Level.INNER || tiles[k] != WALL || seen.contains(k)) {
                    continue;
                }
                List<Integer> c = new ArrayList<>(), q = new ArrayList<>();
                q.add(k);
                seen.add(k);
                while (!q.isEmpty()) {
                    int m = q.remove(q.size() - 1);
                    c.add(m);
                    for (int d : new int[]{1, -1, W, -W}) {
                        int n = m + d;
                        if (!seen.contains(n) && owner[n] == Level.INNER && tiles[n] == WALL) {
                            seen.add(n);
                            q.add(n);
                        }
                    }
                }
                comps.add(c);
            }
        }
        int maxKeep = is(r, "large") || is(r, "boss") ? 2 : 1;
        List<double[]> order = new ArrayList<>();
        for (int i = 0; i < comps.size(); i++) {
            List<Integer> c = comps.get(i);
            Set<Integer> rowsOf = new HashSet<>();
            boolean under = true;
            for (int k : c) {
                rowsOf.add(k / W);
                if (tiles[k + W] != FLOOR) {
                    under = false;
                }
            }
            if (rowsOf.size() == 1 && c.size() >= 2 && c.size() <= 8 && under) {
                order.add(new double[]{g(), i});
            }
        }
        order.sort((a, b) -> Double.compare(a[0], b[0]));
        List<List<Integer>> keep = new ArrayList<>();
        for (int i = 0; i < Math.min(maxKeep, order.size()); i++) {
            keep.add(comps.get((int) order.get(i)[1]));
        }
        Map<List<Integer>, Character> kd = new HashMap<>();
        List<List<Integer>> el = new ArrayList<>();
        for (List<Integer> c : comps) {
            if (!keep.contains(c) && c.size() >= 3) {
                el.add(c);
                double v = g();
                kd.put(c, v < .4 ? 'm' : v < .64 ? 'c' : v < .8 ? 'k' : 't');
            }
        }
        if (el.size() >= 2) {
            Set<Character> kinds = new HashSet<>();
            for (List<Integer> c : el) {
                kinds.add(kd.get(c));
            }
            if (kinds.size() == 1) {
                List<Integer> c = el.get((int) Math.floor(g() * el.size()));
                kd.put(c, kd.get(c) == 'm' ? 'c' : 'm');
            }
        }
        for (List<Integer> c : comps) {
            if (keep.contains(c)) {
                continue;
            }
            Character kind = kd.get(c);
            if (kind != null && kind == 'm') { // a bookshelf that follows the shape of the group
                L.shelf.addAll(c);
                L.sol.addAll(c);
                continue;
            }
            if (kind != null && kind == 'k') { // cauldrons standing on the floor: they stop bullets and feet
                cauldronGroup(r, c);
                continue;
            }
            if (kind != null && kind == 'c') { // amethyst monolith, blocks everything
                L.crys.addAll(c);
                L.sol.addAll(c);
                continue;
            }
            Set<Integer> cs = new HashSet<>(c);
            for (int k : c) {
                tiles[k] = FLOOR;
                owner[k] = r.id;
            }
            Set<Integer> done = new HashSet<>();
            List<Integer> sorted = new ArrayList<>(c);
            Collections.sort(sorted);
            for (int k : sorted) {
                if (done.contains(k)) {
                    continue;
                }
                int x = k % W, y = k / W, a = x, b = x;
                while (cs.contains(I(a - 1, y)) && !done.contains(I(a - 1, y))) {
                    a--;
                }
                while (cs.contains(I(b + 1, y)) && !done.contains(I(b + 1, y))) {
                    b++;
                }
                if (b > a) {
                    List<Integer> seg = new ArrayList<>();
                    for (int xx = a; xx <= b; xx++) {
                        done.add(I(xx, y));
                        seg.add(xx);
                    }
                    deskRun(seg, true, y);
                }
            }
            for (int k : sorted) {
                if (done.contains(k)) {
                    continue;
                }
                int x = k % W, y = k / W, a = y, b = y;
                while (cs.contains(I(x, a - 1)) && !done.contains(I(x, a - 1))) {
                    a--;
                }
                while (cs.contains(I(x, b + 1)) && !done.contains(I(x, b + 1))) {
                    b++;
                }
                List<Integer> seg = new ArrayList<>();
                for (int yy = a; yy <= b; yy++) {
                    done.add(I(x, yy));
                    seg.add(yy);
                }
                deskRun(seg, false, x);
            }
        }
        // bookshelves are 2 tiles tall: add the row above (or below) a kept run, if the room stays connected
        for (List<Integer> c : keep) {
            int y = c.get(0) / W;
            List<Integer> xs = new ArrayList<>();
            for (int k : c) {
                xs.add(k % W);
            }
            boolean ok2 = false;
            for (int yy : new int[]{y - 1, y + 1}) {
                if (yy == y + 1) {
                    boolean below = true;
                    for (int x : xs) {
                        if (tiles[I(x, y + 2)] != FLOOR) {
                            below = false;
                        }
                    }
                    if (!below) {
                        continue;
                    }
                }
                boolean okRow = true;
                for (int x : xs) {
                    int q = I(x, yy);
                    if (tiles[q] != FLOOR || owner[q] != r.id || nearDoor(x, yy, 1)) {
                        okRow = false;
                        break;
                    }
                    for (Prop p : L.props) {
                        if (Math.hypot(p.x - (x * T + 16), p.y - (yy * T + 16)) < p.r + 14) {
                            okRow = false;
                            break;
                        }
                    }
                }
                if (!okRow) {
                    continue;
                }
                for (int x : xs) {
                    tiles[I(x, yy)] = WALL;
                    owner[I(x, yy)] = Level.INNER;
                }
                if (roomConnected(r)) {
                    ok2 = true;
                    for (int x : xs) {
                        L.shelf.add(I(x, yy));
                        L.sol.add(I(x, yy));
                    }
                    L.shelf.addAll(c);
                    L.sol.addAll(c);
                    break;
                }
                for (int x : xs) {
                    tiles[I(x, yy)] = FLOOR;
                    owner[I(x, yy)] = r.id;
                }
            }
            if (!ok2) {
                for (int k : c) {
                    tiles[k] = FLOOR;
                    owner[k] = r.id;
                }
                int a = Collections.min(xs), b = Collections.max(xs);
                for (int x : b > a ? new int[]{a, b} : new int[]{a}) {
                    addProp("cauldron", x * T + 16, y * T + 20);
                }
            }
        }
    }

    /** A group of tiles turns into cauldrons: one giant cauldron per 2 x 2 block, a normal one on every tile left over. */
    private void cauldronGroup(Room r, List<Integer> c) {
        Set<Integer> cs = new HashSet<>(c);
        for (int k : c) {
            tiles[k] = FLOOR;
            owner[k] = r.id;
        }
        List<Integer> sorted = new ArrayList<>(c);
        Collections.sort(sorted);
        Set<Integer> done = new HashSet<>();
        for (int k : sorted) {
            if (done.contains(k) || !cs.contains(k + 1) || !cs.contains(k + W) || !cs.contains(k + W + 1)
                    || done.contains(k + 1) || done.contains(k + W) || done.contains(k + W + 1)) {
                continue;
            }
            done.add(k);
            done.add(k + 1);
            done.add(k + W);
            done.add(k + W + 1);
            addProp("gcaul", (k % W + 1) * T, (k / W + 1) * T + 6);
        }
        for (int k : sorted) {
            if (!done.contains(k)) {
                addProp("cauldron", (k % W) * T + 16, (k / W) * T + 20);
            }
        }
    }

    /**
     * Level 4, last pass: no cauldron may stand so close to a bookshelf that the two pictures overlap
     * (the tile next to a shelf, or right under the wall shelves of a library). Such a cauldron is taken away.
     */
    private void cauldronsOffShelves() {
        List<Prop> wallShelves = new ArrayList<>();
        for (Prop p : L.props) {
            if (p.kind.equals("shelf")) {
                wallShelves.add(p);
            }
        }
        L.props.removeIf(p -> {
            if (!p.kind.equals("cauldron") && !p.kind.equals("gcaul")) {
                return false;
            }
            for (Prop q : wallShelves) {
                if (Math.abs(p.x - q.x) < p.r + 30 && p.y - q.y < p.r * 2 + 22 && p.y > q.y - 20) {
                    return true;
                }
            }
            int x0 = (int) Math.floor((p.x - p.r - 6) / T), x1 = (int) Math.floor((p.x + p.r + 6) / T);
            int y0 = (int) Math.floor((p.y - p.r * 1.7 - 4) / T), y1 = (int) Math.floor((p.y + p.r * .7 + 26) / T);
            for (int y = y0; y <= y1; y++) {
                for (int x = x0; x <= x1; x++) {
                    if (x >= 0 && y >= 0 && x < W && y < H && L.shelf.contains(I(x, y))) {
                        return true;
                    }
                }
            }
            return false;
        });
    }

    private Prop deskPut(String kind, int x, int y) {
        return addProp(kind, x * T + 16, y * T + (kind.equals("table") ? 18 : 20));
    }

    /** A straight run of desk tiles becomes ONE long desk (one prop per tile for collision, drawn once by the first). */
    private void longDesk(List<Integer> seg, int fix, boolean hz) {
        if (seg.isEmpty()) {
            return;
        }
        if (seg.size() == 1) {
            if (hz) {
                deskPut("table", seg.get(0), fix);
            } else {
                deskPut("cauldron", fix, seg.get(0));
            }
            return;
        }
        Prop.Group gr = new Prop.Group();
        gr.seed = (int) Math.floor(g() * 1e6);
        gr.hz = hz;
        for (int v : seg) {
            Prop pp = hz ? deskPut("table", v, fix) : deskPut("table", fix, v);
            if (!hz) {
                pp.y = v * T + 16;
            }
            pp.grp = gr;
            pp.hp = Prop.INF;
            pp.thru = true;
            gr.props.add(pp);
        }
        gr.props.get(0).lead = true;
    }

    /** Desks with cauldrons at both ends of a long run (and in the middle of a very long one). */
    private void deskRun(List<Integer> seg0, boolean hz, int fix) {
        int n = seg0.size();
        Set<Integer> cl = new HashSet<>();
        if (n >= 4) {
            cl.add(seg0.get(0));
            cl.add(seg0.get(n - 1));
        }
        if (n >= 8) {
            cl.add(seg0.get(n >> 1));
        }
        List<Integer> seg = new ArrayList<>();
        for (int v : seg0) {
            if (cl.contains(v)) {
                longDesk(seg, fix, hz);
                seg = new ArrayList<>();
                if (hz) {
                    deskPut("cauldron", v, fix);
                } else {
                    deskPut("cauldron", fix, v);
                }
            } else {
                seg.add(v);
            }
        }
        longDesk(seg, fix, hz);
    }

    /** put a TNT barrel on this tile if it may stand there; what is inside it is drawn at random too */
    private boolean barrelAt(Room r, int tx, int ty) {
        if (tx < r.x0 + 2 || ty < r.y0 + 2 || tx > r.x0 + r.w - 3 || ty > r.y0 + r.h - 3 || !plus5(tx, ty) || nearDoor(tx, ty, 3)) {
            return false;
        }
        double x = tx * T + 16, y = ty * T + 16;
        if (Math.hypot(x - r.ccx, y - r.ccy) < 2.2 * T || !free2(x, y, 12)) {
            return false;
        }
        Prop p = addProp("xbarrel", x, y);
        if (li == 1) { // level 2: man-eating flower, creepers, or the plain green shock wave
            double v = g();
            p.pv = v < .36 ? 0 : v < .66 ? 1 : 2;
        }
        return true;
    }

    private boolean nearDoor(int tx, int ty, int d) {
        for (int y = ty - d; y <= ty + d; y++) {
            for (int x = tx - d; x <= tx + d; x++) {
                if (x >= 0 && y >= 0 && x < W && y < H && doorOf[I(x, y)] >= 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private Prop addProp(String kind, double x, double y) {
        Prop p = new Prop(kind, x, y);
        p.wob = g() * 6;
        p.round = (kind.equals("urn") || kind.equals("pot") || kind.equals("blackurn")) && g() < .5;
        p.v = (int) (g() * 4);
        p.pv = (int) (g() * 5);
        L.props.add(p);
        return p;
    }

    private boolean free2(double x, double y, double r) {
        for (Prop p : L.props) {
            double dx = p.x - x, dy = p.y - y, rr = p.r + r + 8;
            if (dx * dx + dy * dy <= rr * rr) {
                return false;
            }
        }
        return true;
    }

    private boolean floor3(int tx, int ty) {
        for (int yy = ty - 1; yy <= ty + 1; yy++) {
            for (int xx = tx - 1; xx <= tx + 1; xx++) {
                if (tiles[I(xx, yy)] != FLOOR) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean plus5(int tx, int ty) {
        return tiles[I(tx, ty)] == FLOOR && tiles[I(tx + 1, ty)] == FLOOR && tiles[I(tx - 1, ty)] == FLOOR && tiles[I(tx, ty + 1)] == FLOOR && tiles[I(tx, ty - 1)] == FLOOR;
    }

    private boolean innerNear(int tx, int ty) {
        for (int yy = ty - 1; yy <= ty + 1; yy++) {
            for (int xx = tx - 1; xx <= tx + 1; xx++) {
                if (owner[I(xx, yy)] == INNER) {
                    return true;
                }
            }
        }
        return false;
    }

    /** A free spot along the room's walls (inset tiles in), away from doors, the centre and the spawn. */
    private double[] wallSpot(Room r, int inset, double minC, boolean needBlock) {
        for (int t = 0; t < 40; t++) {
            int side = (int) (g() * 4), tx, ty;
            if (side < 2) {
                tx = r.x0 + 1 + (int) (g() * (r.w - 2));
                ty = side == 1 ? r.y0 + r.h - 1 - inset : r.y0 + inset;
            } else {
                ty = r.y0 + 1 + (int) (g() * (r.h - 2));
                tx = side == 2 ? r.x0 + inset : r.x0 + r.w - 1 - inset;
            }
            if (tiles[I(tx, ty)] != FLOOR || nearDoor(tx, ty, 2)) {
                continue;
            }
            if (needBlock) {
                boolean ok = true;
                for (int yy = ty - 1; yy <= ty + 1 && ok; yy++) {
                    for (int xx = tx - 1; xx <= tx + 1; xx++) {
                        int tt = tiles[I(xx, yy)];
                        if (tt == PIT || (tt == WALL && owner[I(xx, yy)] != Level.NONE)) {
                            ok = false;
                        }
                    }
                }
                if (!ok) {
                    continue;
                }
            }
            double x = tx * T + 16, y = ty * T + 16;
            if (Math.hypot(x - r.ccx, y - r.ccy) < (minC > 0 ? minC : 2.5) * T) {
                continue;
            }
            if (is(r, "lobby") && Math.hypot(x - L.spawnX, y - L.spawnY) < 3 * T) {
                continue;
            }
            return new double[]{x, y, side};
        }
        return null;
    }

    private void putN(Room r, String kind, int n, int inset, double minC) {
        Prop.Def d = Prop.DEFS.get(kind);
        int k = 0;
        for (int i = 0; i < n * 3 && k < n; i++) {
            double[] s = wallSpot(r, inset, minC, d.block);
            if (s == null || !free2(s[0], s[1], d.r)) {
                continue;
            }
            addProp(kind, s[0], s[1]);
            k++;
        }
    }

    private void placeProps() {
        String[] palTree = {"#1f5a5a", "#3D6B35", "#6e1c22", "#2a5f8a", "#2f4f2a", "#4a6a2a"};
        for (Room r : rooms) {
            if (is(r, "lobby")) {
                addProp("feature", r.ccx, r.ccy - T);
            }
            if (li == 3) {
                level4Walls(r);
            }
            if (is(r, "boss")) {
                String k = li == 4 ? "pillar5" : "pillar";
                for (double[] f : new double[][]{{.25, .3}, {.75, .3}, {.25, .7}, {.75, .7}}) {
                    addProp(k, (r.x0 + r.w * f[0]) * T, (r.y0 + r.h * f[1]) * T);
                }
            }
            if (li == 1) { // forest castle: trees growing along the walls
                int nt = is(r, "lobby") ? 5 : is(r, "small") ? 2 : is(r, "medium") ? 3 : 4;
                for (int k = 0, t = 0; k < nt && t < 80; t++) {
                    int side = (int) (g() * 4), tx, ty;
                    if (side < 2) {
                        tx = r.x0 + 2 + (int) (g() * (r.w - 4));
                        ty = side == 0 ? r.y0 + 1 : r.y0 + r.h - 2;
                    } else {
                        ty = r.y0 + 2 + (int) (g() * (r.h - 4));
                        tx = side == 2 ? r.x0 + 1 : r.x0 + r.w - 2;
                    }
                    if (nearDoor(tx, ty, 3) || tiles[I(tx, ty)] != FLOOR) {
                        continue;
                    }
                    double x = tx * T + 16 + (side == 2 ? -8 : side == 3 ? 8 : 0), y = ty * T + 16 + (side == 0 ? -6 : side == 1 ? 8 : 0);
                    boolean far = true;
                    for (Prop p : L.props) {
                        if (Math.hypot(p.x - x, p.y - y) <= 70) {
                            far = false;
                        }
                    }
                    if (!far) {
                        continue;
                    }
                    if (is(r, "lobby") && Math.hypot(x - L.spawnX, y - L.spawnY) < 4 * T) {
                        continue;
                    }
                    Prop p = addProp(g() < .3 ? "cypress" : "tree", x, y);
                    p.cc = Util.c(gp(palTree));
                    Clusters.R tr = Clusters.mkRng(Clusters.H2((int) x, (int) y)); // own random numbers, so the rest of the level stays the same
                    p.cr = p.kind.equals("tree") ? 26 + tr.n() * 10 : 0;
                    p.ch = p.kind.equals("cypress") ? 46 + tr.n() * 14 : 0;
                    k++;
                }
            }
            if (!is(r, "lobby") && !is(r, "boss")) {
                String purpose = gp(li == 3 ? new String[]{"library", "none", "none", "armory"} : new String[]{"none", "none", "library", "armory"});
                if (purpose.equals("library") && li == 3) { // bookshelves belong to the witch level only
                    for (int x = r.x0 + 2, ns = 0; x < r.x0 + r.w - 3 && ns < 2; x += 3) {
                        if (tiles[I(x, r.y0)] != FLOOR || tiles[I(x + 1, r.y0)] != FLOOR || tiles[I(x, r.y0 + 1)] != FLOOR || tiles[I(x + 1, r.y0 + 1)] != FLOOR
                                || tiles[I(x, r.y0 - 1)] != WALL || nearDoor(x, r.y0, 2) || nearDoor(x + 1, r.y0, 2) || g() < .25) {
                            continue;
                        }
                        double px = (x + 1) * T, py = r.y0 * T + 15;
                        if (free2(px, py, 13)) {
                            Prop sp = addProp("shelf", px, py);
                            double kv = g(); // like the big bookshelves: half iron-bound, a quarter break, a quarter throw books out
                            sp.pv = kv < .5 ? 0 : kv < .75 ? 1 : 2;
                            sp.hp = sp.pv == 1 ? 6 : Prop.INF;
                            ns++;
                        }
                    }
                }
                if (purpose.equals("armory")) {
                    for (int side = 0; side < 2; side++) {
                        for (int y = r.y0 + 2; y < r.y0 + r.h - 2; y += 3) {
                            int tx = side == 1 ? r.x0 + r.w - 1 : r.x0;
                            if (tiles[I(tx, y)] != FLOOR || tiles[I(tx, y - 1)] != FLOOR || nearDoor(tx, y, 2) || g() < .3) {
                                continue;
                            }
                            double px = tx * T + 16 + (side == 1 ? 2 : -2), py = y * T + 16;
                            if (free2(px, py, 10)) {
                                addProp("armor", px, py);
                            }
                        }
                    }
                }
            }
            hdProps(r);
            // scattered decor (breaks when shot)
            int count = is(r, "lobby") ? 16 : is(r, "small") ? 12 : is(r, "medium") ? 15 : is(r, "large") ? 19 : is(r, "boss") ? 10 : 6;
            int placed = 0;
            for (int t = 0; t < count * 30 && placed < count; t++) {
                int tx = r.x0 + 1 + (int) (g() * (r.w - 2)), ty = r.y0 + 1 + (int) (g() * (r.h - 2));
                if (!plus5(tx, ty)) {
                    continue;
                }
                double x = tx * T + 16 + (g() - .5) * 10, y = ty * T + 16 + (g() - .5) * 10;
                if (nearDoor(tx, ty, 3)) {
                    continue;
                }
                if (Math.hypot(x - r.ccx, y - r.ccy) < (is(r, "lobby") ? 5.5 : 3.4) * T) {
                    continue;
                }
                if (is(r, "lobby") && Math.hypot(x - L.spawnX, y - L.spawnY) < 2.5 * T) {
                    continue;
                }
                String kind = gp(L.th.props);
                if (!free2(x, y, Prop.DEFS.get(kind).r)) {
                    continue;
                }
                addProp(kind, x, y);
                placed++;
            }
            // TNT barrels
            if (!is(r, "lobby")) {
                int nb = 4 * (li == 0 ? (is(r, "small") ? 2 : is(r, "medium") ? 3 : is(r, "large") ? 4 : 3) : (is(r, "small") ? 1 : 2));
                // anywhere at random, with no rule about how far apart; now and then a few stand in a clump, so one shot
                // may set off a chain of three or four
                for (int k = 0, t = 0; k < nb && t < 700; t++) {
                    int tx = r.x0 + 2 + (int) (g() * (r.w - 4)), ty = r.y0 + 2 + (int) (g() * (r.h - 4));
                    if (!barrelAt(r, tx, ty)) {
                        continue;
                    }
                    k++;
                    if (k < nb && g() < .3) {
                        int more = 1 + (int) (g() * 3);
                        for (int j = 0, u = 0; j < more && k < nb && u < 30; u++) {
                            int ax = tx + (int) Math.round((g() - .5) * 3.4), ay = ty + (int) Math.round((g() - .5) * 3.4);
                            if ((ax != tx || ay != ty) && barrelAt(r, ax, ay)) {
                                j++;
                                k++;
                            }
                        }
                    }
                }
            }
            // torches on the top wall near both ends (+2 more in wide rooms)
            List<Integer> tx0 = new ArrayList<>(Arrays.asList(2, r.w - 3));
            if (r.w >= 32) {
                tx0.add((int) Math.round(r.w * .5) - 6);
                tx0.add((int) Math.round(r.w * .5) + 5);
            }
            for (int f : tx0) {
                for (int dx : new int[]{0, 1, -1, 2, -2}) {
                    int x = r.x0 + f + dx, wy = r.y0 - 1;
                    if (tiles[I(x, wy)] == WALL && tiles[I(x, r.y0)] == FLOOR && doorOf[I(x, wy)] < 0 && doorOf[I(x - 1, wy)] < 0 && doorOf[I(x + 1, wy)] < 0
                            && !L.tset.contains(I(x, wy)) && !L.tset.contains(I(x - 1, wy)) && !L.tset.contains(I(x + 1, wy))) {
                        L.lights.add(new Level.Light(x * T + 16, r.y0 * T - 14, L.th.light, li == 4 ? 140 : 150, "torch", g() * 9));
                        L.tset.add(I(x, wy));
                        break;
                    }
                }
            }
            // a banner in the middle of the top wall
            {
                int bx = r.x0 + (r.w >> 1);
                boolean ok = true;
                for (int x = bx - 2; x <= bx + 1; x++) {
                    if (doorOf[I(x, r.y0 - 1)] >= 0 || tiles[I(x, r.y0)] != FLOOR || tiles[I(x, r.y0 - 1)] != WALL || L.tset.contains(I(x, r.y0 - 1))) {
                        ok = false;
                    }
                }
                if (ok) {
                    L.banners.add(new double[]{(r.w & 1) == 1 ? bx * T + 16 : bx * T, (r.y0 - 1) * T});
                    L.bset.add(I(bx - 1, r.y0 - 1));
                    L.bset.add(I(bx, r.y0 - 1));
                }
            }
            // a pair of statues flanking the top-wall centre (+ by the bottom wall in big rooms)
            {
                double cxW = (r.w & 1) == 1 ? (r.x0 + (r.w >> 1)) * T + 16 : (r.x0 + (r.w >> 1)) * T, off = (r.w >= 18 ? 4 : 3) * T;
                List<int[]> rows = new ArrayList<>();
                rows.add(new int[]{r.y0, 1});
                if (is(r, "boss") || is(r, "large")) {
                    rows.add(new int[]{r.y0 + r.h - 1, -1});
                }
                for (int[] row : rows) {
                    for (int sg : new int[]{-1, 1}) {
                        int ty = row[0], dir = row[1];
                        double px = cxW + sg * off;
                        int tx = (int) Math.floor(px / T), wy = ty - dir;
                        if (tiles[I(tx, ty)] != FLOOR || tiles[I(tx, wy)] != WALL || nearDoor(tx, ty, 2)) {
                            continue;
                        }
                        if (dir > 0 && (L.tset.contains(I(tx, wy)) || L.tset.contains(I(tx - 1, wy)) || L.tset.contains(I(tx + 1, wy)))) {
                            continue;
                        }
                        double py = ty * T + (dir > 0 ? 18 : 10);
                        if (free2(px, py, 10)) {
                            addProp("statue", px, py);
                        }
                    }
                }
            }
            // braziers in the bottom corners
            for (int sd = 0; sd < 2; sd++) {
                int tx = sd == 1 ? r.x0 + r.w - 1 : r.x0, ty = r.y0 + r.h - 1;
                if (tiles[I(tx, ty)] != FLOOR || nearDoor(tx, ty, 2)) {
                    continue;
                }
                L.lights.add(new Level.Light(tx * T + 16 + (sd == 1 ? 3 : -3), ty * T + 12, L.th.light, 150, "braz", g() * 9));
            }
            // level 4: poison towers
            if (li == 3 && !is(r, "lobby") && !is(r, "boss")) {
                double[] s = fspot(r.x0 + 2, r.y0 + 2);
                if (s != null) {
                    L.towers.add(new Level.Tower(s[0], s[1], r.id, 0));
                }
                if (!is(r, "small")) {
                    s = fspot(r.x0 + r.w - 3, r.y0 + r.h - 3);
                    if (s != null) {
                        L.towers.add(new Level.Tower(s[0], s[1], r.id, 4.5));
                    }
                }
            }
            if (li == 3 && is(r, "boss")) {
                double[][] fs = {{2.5, 2.5}, {r.w - 2.5, 2.5}, {r.w - 2.5, r.h - 2.5}, {2.5, r.h - 2.5}};
                for (int k = 0; k < 4; k++) {
                    L.towers.add(new Level.Tower((r.x0 + fs[k][0]) * T, (r.y0 + fs[k][1]) * T, r.id, k * 2.25));
                }
            }
            // level specific decor along the walls
            if (li == 0) {
                putN(r, "pumpkin", is(r, "small") ? 1 : 2, 0, 0);
                putN(r, "pumpkinS", 2, 0, 0);
                putN(r, "bonepile", 1 + (g() < .5 ? 1 : 0), 1, 0);
                putN(r, "urn", 1, 0, 0);
                putN(r, "candles", 2, 0, 2);
                putN(r, "bonepile", 1, 0, 2);
            }
            if (li == 1) {
                putN(r, "rocks", is(r, "small") ? 1 : 2, 1, 3);
                putN(r, "bush", 2, 0, 0);
                putN(r, "mstone", is(r, "small") ? 2 : 3, 1, 2.6);
                putN(r, "mpeb", 2, 0, 1.5);
                putN(r, "mushroom", 1, 0, 2);
            }
            if (li == 2) {
                putN(r, "kelp", is(r, "small") ? 3 : 5, 0, 1.5);
                putN(r, "coral", 2, 0, 0);
                putN(r, "snail", 2, 1, 0);
                putN(r, "shells", 3, 1, 0);
                putN(r, "bottle", 1, 0, 2);
            }
            if (li == 3 && !is(r, "lobby")) {
                int nc = 0;
                for (int[] c : new int[][]{{r.x0 + 1, r.y0 + 1}, {r.x0 + r.w - 2, r.y0 + 1}, {r.x0 + 1, r.y0 + r.h - 2}, {r.x0 + r.w - 2, r.y0 + r.h - 2}}) {
                    int tx = c[0], ty = c[1];
                    if (tiles[I(tx, ty)] != FLOOR || nearDoor(tx, ty, 2) || nc >= 2) {
                        continue;
                    }
                    boolean ok = true;
                    for (int yy = ty - 1; yy <= ty + 1; yy++) {
                        for (int xx = tx - 1; xx <= tx + 1; xx++) {
                            int tt = tiles[I(xx, yy)];
                            if (tt == PIT || (tt == WALL && owner[I(xx, yy)] != Level.NONE)) {
                                ok = false;
                            }
                        }
                    }
                    double x = tx * T + 16 + (tx * T < r.ccx ? 6 : -6), y = ty * T + 16 + (ty * T < r.ccy ? 6 : -2);
                    if (ok && free2(x, y, 14)) {
                        addProp("cauldron", x, y);
                        nc++;
                    }
                }
                for (int i = 0, n = 0; i < 12 && n < (r.w >= 18 ? 2 : 1); i++) {
                    int tx = r.x0 + 2 + (int) (g() * (r.w - 5)), ty = r.y0 + 1;
                    boolean ok = true;
                    for (int xx = tx - 1; xx <= tx + 2; xx++) {
                        for (int yy = ty; yy <= ty + 1; yy++) {
                            if (tiles[I(xx, yy)] != FLOOR || nearDoor(xx, yy, 2)) {
                                ok = false;
                            }
                        }
                    }
                    double x = (tx + 1) * T, y = ty * T + 10;
                    if (ok && free2(x, y, 18)) {
                        addProp("table", x, y);
                        n++;
                    }
                }
                putN(r, "candles", 2 + (int) (g() * 2), 0, 2);
                putN(r, "book", 3, 1, 0);
                putN(r, "potion", 2, 0, 2);
            }
            if (li == 4) {
                putN(r, "blackurn", 2, 0, 0);
                putN(r, "redcandle", 2, 0, 2);
                putN(r, "skullbox5", 1, 1, 0);
            }
        }
        corridorDecor();
        if (li == 2) {
            level3Reefs();
        }
        formations();
        floorDecor();
        if (li == 0) {
            draculas();
        }
        if (li == 3) {
            cauldronsOffShelves();
        }
        easterEggs();
        keepRoomsOpen();
        if (li == 3) { // witch desks: about 30% of each long table holds heavy things that stop bullets
            Set<Prop.Group> gs = new HashSet<>();
            for (Prop p : L.props) {
                if (p.kind.equals("table") && p.grp != null) {
                    gs.add(p.grp);
                }
            }
            for (Prop.Group gr : gs) {
                int n = gr.props.size();
                if (n < 2) {
                    continue;
                }
                int k = Math.max(1, (int) Math.round(n * .3));
                List<Integer> ids = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    ids.add(i);
                }
                Collections.shuffle(ids, new java.util.Random((long) (g() * 1e9)));
                for (int i = 0; i < k; i++) {
                    Prop p = gr.props.get(ids.get(i));
                    p.thru = false;
                    p.heavy = g() < .5 ? "mortar" : "grim";
                }
            }
        }
        L.normalCount = 0;
        for (Room r : rooms) {
            if (!is(r, "lobby") && !is(r, "boss") && !is(r, "event") && !is(r, "shop")) {
                L.normalCount++;
            }
        }
    }

    private double[] fspot(int tx, int ty) {
        for (int d = 0; d <= 4; d++) {
            for (int dy = -d; dy <= d; dy++) {
                for (int dx = -d; dx <= d; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dy)) != d) {
                        continue;
                    }
                    int x = tx + dx, y = ty + dy;
                    if (floor3(x, y) && !nearDoor(x, y, 1) && free2(x * T + 16, y * T + 16, 12)) {
                        return new double[]{x * T + 16, y * T + 16};
                    }
                }
            }
        }
        return null;
    }

    private void corridorDecor() {
        List<String> small = new ArrayList<>();
        for (String k : L.th.props) {
            if (!Prop.DEFS.get(k).block) {
                small.add(k);
            }
        }
        for (Level.Corridor c : L.corridors) {
            for (int[] t : c.tiles) {
                int x = t[0], y = t[1], run = t[3];
                if (t[2] != 1) {
                    continue;
                }
                int side = c.horiz ? (y < c.mid ? 0 : 1) : (x < c.mid ? 0 : 1);
                if (li == 0) { // candles along the corridor walls
                    if (run % 4 != (side == 1 ? 3 : 1) || nearDoor(x, y, 1)) {
                        continue;
                    }
                    double o = side == 1 ? 9 : -9;
                    Level.Light lt = new Level.Light(x * T + 16 + (c.horiz ? 0 : o), y * T + 16 + (c.horiz ? o : 0), Util.c("#e8a040"), 88, "candle", g() * 9);
                    lt.n = 2 + (int) (g() * 2);
                    L.lights.add(lt);
                } else if (li == 1 || li == 2) {
                    int per = li == 1 ? 4 : 5;
                    if (run % per != (side == 1 ? per - 1 : 1) || nearDoor(x, y, 1)) {
                        continue;
                    }
                    double o = side == 1 ? 9 : -9, px = x * T + 16 + (c.horiz ? 0 : o), py = y * T + 16 + (c.horiz ? o : 0);
                    if (li == 1) {
                        if (free2(px, py, 8)) {
                            addProp("glowfl", px, py);
                        }
                    } else {
                        L.lights.add(new Level.Light(px, py, Util.c(g() < .5 ? "#6fd8ff" : "#ff8ad8"), 92, "jelly", g() * 9));
                    }
                } else { // level 4: witch-fire lanterns on crooked posts; level 5: small iron braziers (they light the tunnel)
                    int per = li == 3 ? 4 : 5;
                    if (run % per != (side == 1 ? per - 1 : 1) || nearDoor(x, y, 1)) {
                        continue;
                    }
                    double o = side == 1 ? 9 : -9, px = x * T + 16 + (c.horiz ? 0 : o), py = y * T + 16 + (c.horiz ? o : 0);
                    double f = (Util.hash(x, y) % 900) / 100.0;
                    if (li == 3) {
                        Level.Light lt = new Level.Light(px, py, Util.c("#C060FF"), 96, "wisp", f);
                        lt.n = side;
                        L.lights.add(lt);
                    } else {
                        L.lights.add(new Level.Light(px, py, Util.c("#FF6A2A"), 104, "braz", f));
                    }
                }
            }
            List<int[]> edgeTiles = new ArrayList<>();
            for (int[] t : c.tiles) {
                if (t[2] == 1) {
                    edgeTiles.add(t);
                }
            }
            int nprops = 1 + (int) (g() * 2);
            for (int i = 0; i < nprops && edgeTiles.size() > 8; i++) {
                int[] t = edgeTiles.get(3 + (int) (g() * (edgeTiles.size() - 6)));
                if (nearDoor(t[0], t[1], 2)) {
                    continue;
                }
                String kind = gp(small.isEmpty() ? Arrays.asList(L.th.props) : small);
                if (free2(t[0] * T + 16, t[1] * T + 16, Prop.DEFS.get(kind).r)) {
                    addProp(kind, t[0] * T + 16, t[1] * T + 16);
                }
            }
        }
    }

    private boolean roomConnected(Room r) {
        int st = -1, tot = 0;
        for (int yy = r.y0; yy < r.y0 + r.h; yy++) {
            for (int xx = r.x0; xx < r.x0 + r.w; xx++) {
                int q = I(xx, yy);
                if (tiles[q] != FLOOR) {
                    continue;
                }
                tot++;
                if (st < 0) {
                    st = q;
                }
            }
        }
        return st < 0 || flood(st, r.id) == tot;
    }

    /** Level 3: coral reefs framing the open middle of wide rooms, and a few reef clumps in rooms with almost no cover. */
    private void level3Reefs() {
        for (Room r : rooms) {
            if (!is(r, "medium") && !is(r, "large") && !is(r, "boss")) {
                continue;
            }
            int cx = (int) Math.floor(r.ccx / T), cy = (int) Math.floor(r.ccy / T), inner = 0;
            for (int y = r.y0; y < r.y0 + r.h; y++) {
                for (int x = r.x0; x < r.x0 + r.w; x++) {
                    if (owner[I(x, y)] == INNER && Math.abs(x - cx) <= r.w * .3 && Math.abs(y - cy) <= r.h * .3) {
                        inner++;
                    }
                }
            }
            if (inner > 2) {
                continue;
            }
            boolean boss = is(r, "boss"), med = is(r, "medium");
            int ax = boss ? 7 : med ? 4 : 5, ay = boss ? 4 : 3;
            int[][] d4 = {{-1, -1}, {1, -1}, {-1, 1}, {1, 1}};
            List<int[][]> pats = new ArrayList<>(); // each entry: {dx, dy, kind(0 blob,1 L,2 h,3 v)}
            int[][] blob = new int[4][], lpat = new int[4][];
            for (int i = 0; i < 4; i++) {
                blob[i] = new int[]{d4[i][0] * ax, d4[i][1] * ay, 0};
                lpat[i] = new int[]{d4[i][0] * ax, d4[i][1] * ay, 1};
            }
            pats.add(blob);
            if (boss) {
                pats.add(new int[][]{{-ax, 0, 3}, {ax, 0, 3}, {-4, -ay - 1, 2}, {4, ay + 1, 2}});
            } else {
                pats.add(lpat);
                pats.add(new int[][]{{-3, -ay, 2}, {3, -ay, 2}, {-3, ay, 2}, {3, ay, 2}});
                pats.add(new int[][]{{-ax - 1, 0, 3}, {ax + 1, 0, 3}, {0, -ay, 2}, {0, ay, 2}});
            }
            int[][] pat = pats.get((int) (g() * pats.size()));
            for (int[] pe : pat) {
                List<int[]> sh = reefShape(pe[0], pe[1], pe[2], med);
                tryCells(r, sh, cx + pe[0], cy + pe[1], true);
            }
        }
        for (Room r : rooms) {
            if (is(r, "lobby") || innerCount(r) >= 3) {
                continue;
            }
            int[][][] shapes = {{{0, 0}, {1, 0}, {2, 0}}, {{0, 0}, {1, 0}, {0, 1}, {1, 1}}, {{0, 0}, {1, 0}, {2, 0}, {1, 1}}, {{0, 0}, {1, 0}, {2, 0}, {0, 1}, {1, 1}, {2, 1}}};
            int made = 0;
            for (int t = 0; t < 40 && made < 2; t++) {
                int[][] s = shapes[(int) (g() * shapes.length)];
                int tx = r.x0 + 2 + (int) (g() * (r.w - 5)), ty = r.y0 + 2 + (int) (g() * (r.h - 5));
                List<int[]> sh = new ArrayList<>(Arrays.asList(s));
                if (tryCells(r, sh, tx, ty, false)) {
                    made++;
                }
            }
        }
    }

    private List<int[]> reefShape(int dx, int dy, int k, boolean med) {
        List<int[]> c = new ArrayList<>();
        if (k == 2) {
            c.add(new int[]{-1, 0});
            c.add(new int[]{0, 0});
            c.add(new int[]{1, 0});
            if (g() < .6) {
                c.add(new int[]{g() < .5 ? -1 : 1, g() < .5 ? -1 : 1});
            } else {
                c.add(new int[]{g() < .5 ? -2 : 2, 0});
            }
            return c;
        }
        if (k == 3) {
            c.add(new int[]{0, -1});
            c.add(new int[]{0, 0});
            c.add(new int[]{0, 1});
            if (g() < .6) {
                c.add(new int[]{g() < .5 ? -1 : 1, 0});
            }
            return c;
        }
        if (k == 1) {
            int sx = dx < 0 ? 1 : -1, sy = dy < 0 ? 1 : -1;
            c.add(new int[]{0, 0});
            c.add(new int[]{sx, 0});
            c.add(new int[]{2 * sx, 0});
            c.add(new int[]{0, sy});
            if (g() < .5) {
                c.add(new int[]{0, 2 * sy});
            }
            return c;
        }
        int n = med ? 3 + (int) (g() * 2) : 4 + (int) (g() * 3);
        c.add(new int[]{0, 0});
        for (int t = 0; t < 40 && c.size() < n; t++) {
            int[] a = c.get((int) (g() * c.size()));
            int[] e = D4[(int) (g() * 4)];
            boolean has = false;
            for (int[] u : c) {
                if (u[0] == a[0] + e[0] && u[1] == a[1] + e[1]) {
                    has = true;
                }
            }
            if (!has) {
                c.add(new int[]{a[0] + e[0], a[1] + e[1]});
            }
        }
        return c;
    }

    /** Try to turn these cells into mid-room wall (with small shifts); undo if the room would split. */
    private boolean tryCells(Room r, List<int[]> sh, int bx, int by, boolean jitter) {
        int[][] js = jitter ? new int[][]{{0, 0}, {0, 1}, {0, -1}, {1, 0}, {-1, 0}} : new int[][]{{0, 0}};
        for (int[] j : js) {
            List<int[]> cells = new ArrayList<>();
            for (int[] a : sh) {
                cells.add(new int[]{bx + j[0] + a[0], by + j[1] + a[1]});
            }
            boolean ok = true;
            for (int[] c : cells) {
                int x = c[0], y = c[1];
                if (x < r.x0 || y < r.y0 || x >= r.x0 + r.w || y >= r.y0 + r.h) {
                    ok = false;
                    break;
                }
                for (int yy = y - 1; yy <= y + 1 && ok; yy++) {
                    for (int xx = x - 1; xx <= x + 1; xx++) {
                        int q = I(xx, yy);
                        boolean mine = false;
                        for (int[] cc : cells) {
                            if (cc[0] == xx && cc[1] == yy) {
                                mine = true;
                            }
                        }
                        if (!(tiles[q] == FLOOR && owner[q] == r.id) && !mine) {
                            ok = false;
                            break;
                        }
                    }
                }
                if (!ok) {
                    break;
                }
                if (nearDoor(x, y, 2) || Math.hypot(x * T + 16 - r.ccx, y * T + 16 - r.ccy) < 2.6 * T) {
                    ok = false;
                    break;
                }
                for (Prop p : L.props) {
                    if (Math.hypot(p.x - (x * T + 16), p.y - (y * T + 16)) < p.r + 18) {
                        ok = false;
                        break;
                    }
                }
                if (!ok) {
                    break;
                }
            }
            if (!ok) {
                continue;
            }
            for (int[] c : cells) {
                tiles[I(c[0], c[1])] = WALL;
                owner[I(c[0], c[1])] = INNER;
            }
            if (roomConnected(r)) {
                for (int[] c : cells) {
                    L.reefT.add(I(c[0], c[1]));
                }
                return true;
            }
            for (int[] c : cells) {
                tiles[I(c[0], c[1])] = FLOOR;
                owner[I(c[0], c[1])] = r.id;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ obstacle formations (block-all cover + shoot-through screens)

    private static final Set<String> BLK = new HashSet<>(Arrays.asList("tomb", "coffin", "boulder", "stump", "apillar", "gcaul", "fireplace", "obsid", "vrock"));

    /** cells: {kind, dx, dy, mid, v, end}; group = one drawing for all cells. */
    private static final class Form {
        final List<Object[]> cells = new ArrayList<>();
        boolean grp;
        int[][] foot;
    }

    private Object[][] formTable() {
        switch (li) {
            case 0: return new Object[][]{{"tomb", 3}, {"coffin", 2}, {"fence", 3}, {"thorn", 2}};
            case 1: return new Object[][]{{"boulder", 3}, {"stump", 2}, {"sbush", 3}, {"vines", 2}};
            case 2: return new Object[][]{{"apillar", 3}, {"kbed", 3}};
            case 3: return new Object[][]{{"gcaul", 2}, {"counter", 2}};
            default: return new Object[][]{{"obsid", 3}, {"vrock", 2}, {"crack", 3}};
        }
    }

    private String pickForm(Boolean wantBlk) {
        List<Object[]> opts = new ArrayList<>();
        int tot = 0;
        for (Object[] o : formTable()) {
            if (wantBlk == null || BLK.contains((String) o[0]) == wantBlk) {
                opts.add(o);
                tot += (int) o[1];
            }
        }
        if (opts.isEmpty()) {
            return (String) formTable()[0][0];
        }
        double u = g() * tot;
        for (Object[] o : opts) {
            u -= (int) o[1];
            if (u <= 0) {
                return (String) o[0];
            }
        }
        return (String) opts.get(0)[0];
    }

    private void cell(Form f, String k, int dx, int dy, int v, boolean end, boolean mid) {
        f.cells.add(new Object[]{k, dx, dy, mid, v, end});
    }

    private void blob(Form f, int n, String k) {
        List<int[]> s = new ArrayList<>();
        s.add(new int[]{0, 0});
        for (int t = 0; t < 30 && s.size() < n; t++) {
            int[] a = s.get((int) (g() * s.size()));
            int[] e = D4[(int) (g() * 4)];
            boolean has = false;
            for (int[] u : s) {
                if (u[0] == a[0] + e[0] && u[1] == a[1] + e[1]) {
                    has = true;
                }
            }
            if (!has) {
                s.add(new int[]{a[0] + e[0], a[1] + e[1]});
            }
        }
        for (int[] a : s) {
            cell(f, k, a[0], a[1], -1, false, false);
        }
    }

    private Form build(String k) {
        Form f = new Form();
        switch (k) {
            case "tomb": {
                int n = 2 + (int) (g() * 3);
                for (int i = 0; i < n; i++) {
                    cell(f, "tomb", i, 0, (int) (g() * 4), false, false);
                }
                break;
            }
            case "fence": {
                int n = 3 + (int) (g() * 3);
                for (int i = 0; i < n; i++) {
                    cell(f, "fence", i, 0, (int) (g() * 3), i == n - 1, false);
                }
                break;
            }
            case "thorn": blob(f, 1 + (int) (g() * 3), "thorn"); break;
            case "sbush": blob(f, 2 + (int) (g() * 3), "sbush"); break;
            case "obsid": blob(f, 1 + (int) (g() * 2), "obsid"); break;
            case "coffin":
                cell(f, "coffin", 0, 0, -1, false, false);
                cell(f, "coffin", 1, 0, -1, false, false);
                f.grp = true;
                break;
            case "boulder":
                cell(f, "boulder", 0, 1, -1, false, false);
                cell(f, "boulder", 1, 1, -1, false, false);
                cell(f, "boulder", 0, 0, -1, false, false);
                cell(f, "boulder", 1, 0, -1, false, false);
                f.grp = true;
                break;
            case "stump":
            case "gcaul":
                cell(f, k, 0, 0, -1, false, true);
                f.foot = new int[][]{{0, 0}, {1, 0}, {0, 1}, {1, 1}};
                break;
            case "vines": {
                int n = 2 + (int) (g() * 3);
                for (int i = 0; i < n; i++) {
                    cell(f, "vines", i, 0, -1, false, false);
                }
                f.grp = true;
                break;
            }
            case "apillar":
                cell(f, "apillar", 0, 0, (int) (g() * 2), false, false);
                if (g() < .55) {
                    cell(f, "adrum", g() < .5 ? 1 : -1, g() < .5 ? 1 : 0, -1, false, false);
                }
                break;
            case "kbed": {
                int[][][] shs = {{{0, 0}, {1, 0}, {0, 1}, {1, 1}}, {{0, 0}, {1, 0}, {2, 0}}, {{0, 0}, {1, 0}, {0, 1}, {1, 1}, {0, 2}, {1, 2}}, {{0, 0}, {1, 0}, {2, 0}, {1, 1}}};
                for (int[] a : shs[(int) (g() * shs.length)]) {
                    cell(f, "kbed", a[0], a[1], -1, false, false);
                }
                break;
            }
            case "counter": {
                int n = 2 + (int) (g() * 3);
                for (int i = 0; i < n; i++) {
                    cell(f, "table", i, 0, -1, false, false);
                }
                f.grp = true;
                break;
            }
            case "vrock":
                cell(f, "vrock", 0, 0, -1, false, false);
                cell(f, "vrock", 1, 0, -1, false, false);
                f.grp = true;
                break;
            default: { // crack
                int n = 2 + (int) (g() * 3);
                for (int i = 0; i < n; i++) {
                    cell(f, "crack", i, 0, -1, false, false);
                }
                f.grp = true;
            }
        }
        return f;
    }

    private int[][] footOf(Form f) {
        if (f.foot != null) {
            return f.foot;
        }
        int[][] o = new int[f.cells.size()][];
        for (int i = 0; i < o.length; i++) {
            o[i] = new int[]{(int) f.cells.get(i)[1], (int) f.cells.get(i)[2]};
        }
        return o;
    }

    /** True if every walkable tile of the room can still be reached from a door, counting blocking props. */
    private boolean passOK(Room r) {
        List<Prop> blk = new ArrayList<>();
        for (Prop p : L.props) {
            if (p.block && p.x >= r.x0 * T - T && p.x < (r.x0 + r.w + 1) * T && p.y >= r.y0 * T - T && p.y < (r.y0 + r.h + 1) * T) {
                blk.add(p);
            }
        }
        boolean[] ok = new boolean[r.w * r.h];
        int start = -1, total = 0;
        for (int y = r.y0; y < r.y0 + r.h; y++) {
            for (int x = r.x0; x < r.x0 + r.w; x++) {
                if (!pass(blk, x, y)) {
                    continue;
                }
                ok[(y - r.y0) * r.w + x - r.x0] = true;
                total++;
                if (start < 0 && (doorOf[I(x - 1, y)] == r.id || doorOf[I(x + 1, y)] == r.id || doorOf[I(x, y - 1)] == r.id || doorOf[I(x, y + 1)] == r.id)) {
                    start = (y - r.y0) * r.w + x - r.x0;
                }
            }
        }
        if (start < 0) {
            return true;
        }
        boolean[] seen = new boolean[r.w * r.h];
        int[] q = new int[r.w * r.h];
        int qn = 0, n = 1;
        q[qn++] = start;
        seen[start] = true;
        while (qn > 0) {
            int k = q[--qn], x = k % r.w, y = k / r.w;
            for (int[] d : D4) {
                int xx = x + d[0], yy = y + d[1];
                if (xx < 0 || yy < 0 || xx >= r.w || yy >= r.h) {
                    continue;
                }
                int m = yy * r.w + xx;
                if (!seen[m] && ok[m]) {
                    seen[m] = true;
                    n++;
                    q[qn++] = m;
                }
            }
        }
        return n >= total;
    }

    private boolean pass(List<Prop> blk, int x, int y) {
        if (tiles[I(x, y)] != FLOOR) {
            return false;
        }
        double cx = x * T + 16, cy = y * T + 16;
        for (Prop p : blk) {
            double dx = p.x - cx, dy = p.y - cy;
            if (dx * dx + dy * dy < (p.r + 8) * (p.r + 8)) {
                return false;
            }
        }
        return true;
    }

    private boolean place(Room r, Form f, int tx, int ty) {
        List<Prop> made = new ArrayList<>();
        Prop.Group gr = null;
        if (f.grp) {
            gr = new Prop.Group();
            gr.seed = (int) (g() * 1e6);
        }
        for (Object[] c : f.cells) {
            String k = (String) c[0];
            int dx = (int) c[1], dy = (int) c[2];
            boolean mid = (boolean) c[3];
            double x = (tx + dx) * T + 16 + (mid ? 16 : 0), y = (ty + dy) * T + 16 + (mid ? 16 : 0) + (k.equals("table") ? 2 : 0);
            Prop p = addProp(k, x, y);
            if ((int) c[4] >= 0) {
                p.v = (int) c[4];
            }
            p.end = (boolean) c[5];
            if (gr != null) {
                p.grp = gr;
                gr.props.add(p);
                if (k.equals("table")) {
                    p.hp = Prop.INF;
                    p.thru = true;
                }
            }
            made.add(p);
        }
        if (gr != null) {
            gr.props.get(0).lead = true;
        }
        if (!passOK(r)) {
            L.props.removeAll(made);
            return false;
        }
        // small decor under the new cover is removed
        int[][] foot = footOf(f);
        L.props.removeIf(p -> {
            if (made.contains(p) || p.block) {
                return false;
            }
            for (int[] a : foot) {
                double x = (tx + a[0]) * T + 16, y = (ty + a[1]) * T + 16;
                if (Math.abs(p.x - x) < 20 && Math.abs(p.y - y) < 20) {
                    return true;
                }
            }
            return false;
        });
        return true;
    }

    private void formations() {
        for (Room r : rooms) {
            if (is(r, "lobby")) {
                continue;
            }
            Set<Integer> lane = new HashSet<>();
            int cx = (int) Math.floor(r.ccx / T), cy = (int) Math.floor(r.ccy / T);
            for (int y = r.y0 - 1; y <= r.y0 + r.h; y++) {
                for (int x = r.x0 - 1; x <= r.x0 + r.w; x++) {
                    if (doorOf[I(x, y)] != r.id) {
                        continue;
                    }
                    if (y < r.y0 || y >= r.y0 + r.h) {
                        int sy = y < r.y0 ? 1 : -1;
                        for (int yy = y; yy != cy + sy; yy += sy) {
                            markLane(lane, x, yy);
                        }
                        int sx = x < cx ? 1 : -1;
                        for (int xx = x; xx != cx; xx += sx) {
                            markLane(lane, xx, cy);
                        }
                    } else {
                        int sx = x < r.x0 ? 1 : -1;
                        for (int xx = x; xx != cx + sx; xx += sx) {
                            markLane(lane, xx, y);
                        }
                        int sy = y < cy ? 1 : -1;
                        for (int yy = y; yy != cy; yy += sy) {
                            markLane(lane, cx, yy);
                        }
                    }
                }
            }
            int inner = innerCount(r);
            int base = is(r, "small") ? 2 : is(r, "medium") ? 3 : is(r, "large") ? 4 : 5;
            int slots = Math.max(1, base - inner / 10);
            double keep = is(r, "boss") ? 4.6 : 3.2;
            for (int s = 0; s < slots; s++) {
                String k = pickForm(s % 2 == 0);
                for (int t = 0; t < 30; t++) {
                    Form f = build(k);
                    int[][] cl = footOf(f);
                    int mx = 0, my = 0, nx = 0, ny = 0;
                    for (int[] a : cl) {
                        mx = Math.max(mx, a[0]);
                        my = Math.max(my, a[1]);
                        nx = Math.min(nx, a[0]);
                        ny = Math.min(ny, a[1]);
                    }
                    int tx = r.x0 + 2 - nx + (int) (g() * Math.max(1, r.w - 4 - (mx - nx)));
                    int ty = r.y0 + 2 - ny + (int) (g() * Math.max(1, r.h - 4 - (my - ny)));
                    boolean ok = true;
                    for (int[] a : cl) {
                        int x = tx + a[0], y = ty + a[1];
                        if (lane.contains(I(x, y)) || nearDoor(x, y, 3) || Math.hypot(x * T + 16 - r.ccx, y * T + 16 - r.ccy) < keep * T) {
                            ok = false;
                            break;
                        }
                        for (int yy = y - 1; yy <= y + 1 && ok; yy++) {
                            for (int xx = x - 1; xx <= x + 1; xx++) {
                                int q = I(xx, yy);
                                if (tiles[q] != FLOOR || owner[q] != r.id) {
                                    ok = false;
                                    break;
                                }
                            }
                        }
                        if (!ok) {
                            break;
                        }
                        double px = x * T + 16, py = y * T + 16;
                        for (Prop p : L.props) {
                            if (p.block && (p.x - px) * (p.x - px) + (p.y - py) * (p.y - py) < (p.r + 52) * (p.r + 52)) {
                                ok = false;
                                break;
                            }
                        }
                        for (Level.Light c : L.lights) {
                            if (Math.hypot(c.x - px, c.y - py) < 30) {
                                ok = false;
                                break;
                            }
                        }
                        if (!ok) {
                            break;
                        }
                    }
                    if (ok && place(r, f, tx, ty)) {
                        if (k.equals("gcaul")) {
                            L.lights.add(new Level.Light((tx + 1) * T, (ty + 1) * T - 10, Util.c("#B65BD9"), 110, "glow", g() * 9));
                        }
                        if (k.equals("crack")) {
                            L.lights.add(new Level.Light((tx + f.cells.size() / 2.0) * T, ty * T + 16, Util.c("#ff6a20"), 90, "glow", g() * 9));
                        }
                        break;
                    }
                }
            }
        }
    }

    private void markLane(Set<Integer> lane, int a, int b) {
        for (int j = -1; j <= 1; j++) {
            for (int i = -1; i <= 1; i++) {
                lane.add(I(a + i, b + j));
            }
        }
    }

    /** the detailed props of the web version, placed before the scattered decor so the big ones still find a wall spot */
    private void hdProps(Room r) {
        if (is(r, "secret") || li == 2) {
            return;
        }
        boolean big = is(r, "large") || is(r, "boss");
        List<int[]> any = new ArrayList<>(), wall = new ArrayList<>();
        for (int ty = r.y0; ty < r.y0 + r.h; ty++) {
            for (int tx = r.x0; tx < r.x0 + r.w; tx++) {
                int q = I(tx, ty);
                if (tiles[q] != FLOOR || owner[q] != r.id || nearDoor(tx, ty, 3) || innerNear(tx, ty)) {
                    continue;
                }
                int wn = 0;
                for (int d : new int[]{1, -1, W, -W}) {
                    if (tiles[q + d] == WALL && owner[q + d] != INNER) {
                        wn++;
                    }
                }
                any.add(new int[]{tx, ty});
                if (wn > 0) {
                    wall.add(new int[]{tx, ty});
                }
            }
        }
        java.util.function.BiFunction<Double, Boolean, double[]> edge = (rad, needWall) -> {
            List<int[]> cs = needWall ? wall : any;
            for (int t = 0; t < cs.size(); t++) {
                int j = t + (int) Math.floor(g() * (cs.size() - t));
                int[] tmp = cs.get(t);
                cs.set(t, cs.get(j));
                cs.set(j, tmp);
                double x = cs.get(t)[0] * T + 16, y = cs.get(t)[1] * T + 16;
                if (!free2(x, y, rad) || Math.hypot(x - r.ccx, y - r.ccy) < 3.4 * T) {
                    continue;
                }
                if (is(r, "lobby") && Math.hypot(x - L.spawnX, y - L.spawnY) < 3 * T) {
                    continue;
                }
                // keep clear of the braziers that stand in the two bottom corners (web: away from L.candles)
                double by = (r.y0 + r.h - 1) * T + 12;
                if (Math.hypot(x - (r.x0 * T + 13), y - by) < 34 + rad || Math.hypot(x - ((r.x0 + r.w - 1) * T + 19), y - by) < 34 + rad) {
                    continue;
                }
                return new double[]{x, y};
            }
            return null;
        };
        if (li == 0) {
            if (!is(r, "lobby")) {
                int n = big ? 2 : g() < .65 ? 1 : 0;
                for (int i = 0; i < n; i++) {
                    double[] s = edge.apply(18.0, true);
                    if (s != null) {
                        addProp("gcoffin", s[0], s[1]);
                    }
                }
            }
            if (g() < (is(r, "lobby") ? .85 : .5)) {
                double[] s = edge.apply(16.0, true);
                if (s != null) {
                    addProp("pcaul", s[0], s[1]);
                }
            }
        }
        if (li == 1) {
            if (!is(r, "lobby") && g() < .6) {
                double[] s = edge.apply(18.0, true);
                if (s != null) {
                    addProp("vknight", s[0], s[1]);
                }
            }
            if (g() < (big ? .85 : .5)) {
                double[] s = edge.apply(26.0, true);
                if (s != null) {
                    addProp("rootrock", s[0], s[1]);
                }
            }
        }
        if (li == 3) {
            if (g() < .7) { // a corner of the room (wall above and on one side) for the leaning broom
                List<double[]> cs = new ArrayList<>();
                for (int ty = r.y0; ty < r.y0 + r.h; ty++) {
                    for (int tx = r.x0; tx < r.x0 + r.w; tx++) {
                        int q = I(tx, ty);
                        if (tiles[q] != FLOOR || owner[q] != r.id || nearDoor(tx, ty, 2) || !(tiles[q - W] == WALL && owner[q - W] != INNER)) {
                            continue;
                        }
                        boolean l = tiles[q - 1] == WALL && owner[q - 1] != INNER, rr = tiles[q + 1] == WALL && owner[q + 1] != INNER;
                        if (l == rr) {
                            continue;
                        }
                        cs.add(new double[]{tx * T + (l ? 12 : 20), ty * T + 8, l ? 1 : 0});
                    }
                }
                for (int i = cs.size() - 1; i > 0; i--) {
                    int j = (int) Math.floor(g() * (i + 1));
                    double[] tmp = cs.get(i);
                    cs.set(i, cs.get(j));
                    cs.set(j, tmp);
                }
                for (double[] c : cs) {
                    if (free2(c[0], c[1], 4)) {
                        addProp("broomc", c[0], c[1]).fl = c[2] == 1;
                        break;
                    }
                }
            }
            if (!is(r, "lobby") && g() < .6) {
                double[] s = edge.apply(16.0, true);
                if (s != null) {
                    addProp("orb", s[0], s[1]);
                }
            }
        }
        if (li == 4) {
            if (!is(r, "lobby")) {
                for (int i = 0; i < (big ? 2 : 1); i++) {
                    double[] s = edge.apply(20.0, true);
                    if (s != null) {
                        addProp("anvil", s[0], s[1]);
                    }
                }
            }
            for (int i = 0, n = 2 + (int) (g() * 2); i < n; i++) {
                double[] s = edge.apply(14.0, true);
                if (s != null) {
                    addProp("ruby", s[0], s[1]);
                }
            }
            for (int i = 0, n = 1 + (int) (g() * 3); i < n; i++) {
                double[] s = edge.apply(12.0, true);
                if (s != null) {
                    addProp("oshard", s[0], s[1]);
                }
            }
        }
    }

    /** Glowing mushrooms (level 2) and the demon statue in a lava ring (level 5). */
    private void floorDecor() {
        for (Room r : rooms) {
            if (li == 1) {
                for (int i = 0; i < 2 + (int) (g() * 2); i++) {
                    double[] s = edge(r, 8, true);
                    if (s != null) {
                        addProp("gshroom", s[0], s[1]);
                    }
                }
            }
            if (li == 4 && !is(r, "lobby")) {
                int want = is(r, "small") ? (g() < .5 ? 1 : 0) : is(r, "medium") ? 1 : 2, got = 0;
                for (int t = 0; t < 60 && got < want; t++) {
                    int tx = r.x0 + 3 + (int) (g() * (r.w - 6)), ty = r.y0 + 3 + (int) (g() * (r.h - 5));
                    boolean ok = !nearDoor(tx, ty, 4);
                    for (int yy = ty - 2; yy <= ty + 2 && ok; yy++) {
                        for (int xx = tx - 2; xx <= tx + 2; xx++) {
                            int q = I(xx, yy);
                            if (tiles[q] != FLOOR || owner[q] != r.id) {
                                ok = false;
                                break;
                            }
                        }
                    }
                    double x = tx * T + 16, y = ty * T + 16;
                    if (!ok || !free2(x, y, 44) || Math.hypot(x - r.ccx, y - r.ccy) < 3.6 * T) {
                        continue;
                    }
                    addProp("dstatue", x, y);
                    L.lights.add(new Level.Light(x, y + 4, Util.c("#ff5a20"), 110, "glow", g() * 9));
                    got++;
                }
            }
        }
    }

    /** Level 1: little Draculas lurking by the corridor walls and in some rooms; their heads follow the player (Curios). */
    private void draculas() {
        int placed = 0;
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < L.corridors.size(); i++) {
            order.add(i);
        }
        for (int i = order.size() - 1; i > 0; i--) {
            Collections.swap(order, i, (int) (g() * (i + 1)));
        }
        for (int ci : order) {
            Level.Corridor c = L.corridors.get(ci);
            if (placed > 0 && g() > .35) {
                continue;
            }
            List<int[]> cand = new ArrayList<>();
            for (int[] t : c.tiles) {
                if (t[2] == 1 && !nearDoor(t[0], t[1], 2)) {
                    cand.add(t);
                }
            }
            if (cand.isEmpty()) {
                continue;
            }
            for (int t = 0; t < 12; t++) {
                int[] q = cand.get((int) (g() * cand.size()));
                int x = q[0], y = q[1], side = c.horiz ? (y < c.mid ? -1 : 1) : (x < c.mid ? -1 : 1);
                double px = x * T + 16 + (c.horiz ? 0 : side * 6), py = y * T + 16 + (c.horiz ? side * 6 : 0);
                if (nearCandle(px, py, 44) || !free2(px, py, 14)) {
                    continue;
                }
                Prop p = addProp("dracula", px, py);
                p.look = Math.PI / 2;
                placed++;
                break;
            }
        }
        for (Room r : rooms) {
            if (is(r, "secret") || is(r, "lobby") || g() >= .45) {
                continue;
            }
            double[] s = edge(r, 16, true);
            if (s != null && !nearCandle(s[0], s[1], 34)) {
                Prop p = addProp("dracula", s[0], s[1]);
                p.look = Math.atan2(r.ccy - s[1], r.ccx - s[0]);
            }
        }
    }

    private boolean nearCandle(double x, double y, double d) {
        for (Level.Light l : L.lights) {
            if ("candle".equals(l.kind) && Math.hypot(l.x - x, l.y - y) < d) {
                return true;
            }
        }
        return false;
    }

    private double[] edge(Room r, double rad, boolean needWall) {
        for (int t = 0; t < 160; t++) {
            int tx = r.x0 + 1 + (int) (g() * (r.w - 2)), ty = r.y0 + 1 + (int) (g() * (r.h - 2));
            int q = I(tx, ty);
            if (tiles[q] != FLOOR || owner[q] != r.id || nearDoor(tx, ty, 3)) {
                continue;
            }
            int wn = 0;
            for (int d : new int[]{1, -1, W, -W}) {
                if (tiles[q + d] == WALL && owner[q + d] != INNER) {
                    wn++;
                }
            }
            if (needWall && wn == 0) {
                continue;
            }
            if (innerNear(tx, ty)) {
                continue;
            }
            double x = tx * T + 16, y = ty * T + 16;
            if (!free2(x, y, rad) || Math.hypot(x - r.ccx, y - r.ccy) < 3.4 * T) {
                continue;
            }
            if (is(r, "lobby") && Math.hypot(x - L.spawnX, y - L.spawnY) < 3 * T) {
                continue;
            }
            return new double[]{x, y};
        }
        return null;
    }

    // ------------------------------------------------------------ hidden scenes (drawn by Eggs)

    private static final Set<String> EGG_KEEP = new HashSet<>(Arrays.asList("feature", "fountain", "dstatue", "wreck"));

    /**
     * One hidden scene per level, in a corner of an ordinary room with its back to the top wall: the Count and his coffin,
     * the sword in the stone, Poseidon on his throne, the witch at her cauldron, the smith at his furnace.
     * Level 1 also gets the Count's portrait on the wall of another room.
     * The scene has its own random stream, so the rest of the level is the same with or without it.
     */
    private void easterEggs() {
        Clusters.R er = Clusters.mkRng(Clusters.H2((int) seed * 31 + li, 90210 + (int) (seed >>> 32)));
        List<int[]> best = new ArrayList<>(); // {room, x, y, 0 = left corner / 1 = right corner}
        int bestN = 1000;
        for (int pass = 0; pass < 3 && best.isEmpty(); pass++) { // later tries, only if nothing fits: a tighter corner will do
            for (int ri = 0; ri < rooms.size(); ri++) {
                Room r = rooms.get(ri);
                if (is(r, "lobby") || is(r, "boss") || is(r, "secret")) {
                    continue;
                }
                for (int y = r.y0; y < r.y0 + r.h; y++) {
                    for (int x = r.x0; x < r.x0 + r.w; x++) {
                        for (int sd = 0; sd < 2; sd++) {
                            int n = eggCorner(r, x, y, sd == 0, pass);
                            if (n < 0 || n > bestN) {
                                continue;
                            }
                            if (n < bestN) {
                                best.clear();
                                bestN = n;
                            }
                            best.add(new int[]{ri, x, y, sd});
                        }
                    }
                }
            }
        }
        int sceneRoom = -1;
        double sceneX = 0, sceneY = 0;
        if (!best.isEmpty()) {
            int[] c = best.get((int) (er.n() * best.size()));
            boolean left = c[3] == 0;
            int dir = left ? 1 : -1, wy = c[2] - 1;
            int[] ext = Eggs.reach(li);
            double wallX = left ? c[1] * T : (c[1] + 1) * T;
            double px = Math.round((wallX + dir * (4 + ext[0])) / 2) * 2, py = c[2] * T + 26;
            double xa = Math.min(wallX, px + dir * (ext[1] + 6)), xb = Math.max(wallX, px + dir * (ext[1] + 6)), ya = c[2] * T, yb = c[2] * T + 54;
            // the corner is cleared for it (a thing that is part of a group goes with its whole group)
            Set<Prop.Group> gone = new HashSet<>();
            for (Prop p : L.props) {
                if (p.grp != null && p.x + p.r > xa && p.x - p.r < xb && p.y + p.r > ya && p.y - p.r < yb) {
                    gone.add(p.grp);
                }
            }
            L.props.removeIf(p -> p.grp != null ? gone.contains(p.grp) : p.x + p.r > xa && p.x - p.r < xb && p.y + p.r > ya && p.y - p.r < yb);
            // a wall torch behind it moves along the wall to the first free place beside the scene
            for (Level.Light lt : new ArrayList<>(L.lights)) {
                if (!"torch".equals(lt.kind) || Math.abs(lt.y - (c[2] * T - 14)) > 1 || lt.x < xa - 12 || lt.x > xb + 12) {
                    continue;
                }
                L.lights.remove(lt);
                L.tset.remove(I((int) Math.floor(lt.x / T), wy));
                int from = (int) Math.floor((left ? xb : xa) / T) + dir;
                for (int i = 0; i < 4; i++) {
                    int x = from + dir * i;
                    if (tiles[I(x, wy)] == WALL && owner[I(x, wy)] != INNER && tiles[I(x, c[2])] == FLOOR && doorOf[I(x, wy)] < 0 && doorOf[I(x - 1, wy)] < 0 && doorOf[I(x + 1, wy)] < 0
                            && !L.tset.contains(I(x, wy)) && !L.tset.contains(I(x - 1, wy)) && !L.tset.contains(I(x + 1, wy)) && !L.bset.contains(I(x, wy))) {
                        L.lights.add(new Level.Light(x * T + 16, lt.y, lt.c, lt.r, "torch", lt.f));
                        L.tset.add(I(x, wy));
                        break;
                    }
                }
            }
            Prop p = new Prop("egg", px, py);
            p.v = li;
            p.fl = !left;
            p.r = Eggs.radius(li);
            p.wob = er.n() * 6;
            p.track = li == 0 ? 1 : 0;
            p.sing = 1;
            L.props.add(p);
            for (double[] b : Eggs.blockers(li)) {
                Prop q = new Prop("eggB", px + dir * b[0], py + b[1]);
                q.r = b[2];
                L.props.add(q);
            }
            L.lights.add(new Level.Light(px, py - 6, Eggs.light(li), 120, "glow", er.n() * 9));
            for (int x = (int) Math.floor(xa / T); x <= (int) Math.floor((xb - 1) / T); x++) { // nothing else hangs on the wall behind it
                L.bset.add(I(x, wy));
            }
            sceneRoom = c[0];
            sceneX = px;
            sceneY = py;
        }
        if (li != 0) {
            return;
        }
        // level 1: the Count's portrait on the top wall of another room
        List<int[]> spots = new ArrayList<>();
        for (int pass = 0; pass < 3 && spots.isEmpty(); pass++) { // ordinary rooms first; a narrower stretch of wall, then the boss room, only if need be
            for (int ri = 0; ri < rooms.size(); ri++) {
                Room r = rooms.get(ri);
                if (is(r, "lobby") || is(r, "secret") || (pass < 2 && (ri == sceneRoom || is(r, "boss")))) {
                    continue;
                }
                for (int y = r.y0; y < r.y0 + r.h; y++) {
                    for (int x = r.x0 + 1; x < r.x0 + r.w - 1; x++) {
                        if (portraitSpot(r, x, y, pass == 0 ? 2 : 1) && (ri != sceneRoom || Math.hypot(x * T + 16 - sceneX, y * T - sceneY) > 6 * T)) {
                            spots.add(new int[]{x, y});
                        }
                    }
                }
            }
        }
        if (spots.isEmpty()) {
            return;
        }
        int[] c = spots.get((int) (er.n() * spots.size()));
        Prop q = new Prop("eggPic", c[0] * T + 16, c[1] * T + 4);
        q.wob = er.n() * 6;
        L.props.add(q);
        for (int d = -1; d <= 1; d++) {
            L.bset.add(I(c[0] + d, c[1] - 1));
        }
        L.lights.add(new Level.Light(c[0] * T + 16, c[1] * T - 20, Util.c("#c8405a"), 70, "glow", er.n() * 9));
    }

    /**
     * Can a hidden scene stand in the corner whose floor tile is (x, y), with the side wall on its left (or right)?
     * It needs 4 x 2 tiles of plain floor with the top wall behind them and no door, tower, lamp or mid-room wall near.
     * Returns -1 for no, otherwise how much cover would have to be taken away (0 = none: the best).
     */
    private int eggCorner(Room r, int x, int y, boolean left, int tight) {
        boolean roomy = tight == 0;
        int dir = left ? 1 : -1;
        if (x - dir < 1 || x + dir * 5 < 1 || x - dir >= W - 1 || x + dir * 5 >= W - 1 || y < 3 || y + 3 >= H) {
            return -1;
        }
        for (int j = 0; j < (tight < 2 ? 2 : 1); j++) { // the side wall
            int k = I(x - dir, y + j);
            if (tiles[k] != WALL || owner[k] == INNER || doorOf[k] >= 0) {
                return -1;
            }
        }
        for (int i = 0; i < (roomy ? 5 : 4); i++) {
            int xi = x + dir * i;
            if (i < 4) { // the top wall behind it: a real wall face
                int k = I(xi, y - 1);
                if (tiles[k] != WALL || owner[k] == INNER || doorOf[k] >= 0 || tiles[I(xi, y - 2)] == FLOOR) {
                    return -1;
                }
            }
            for (int j = 0; j < (roomy ? 3 : 2); j++) { // its own 4 x 2 tiles, and one more row and column of floor in front to walk past
                int k = I(xi, y + j);
                if (tiles[k] != FLOOR || owner[k] != r.id || doorOf[k] >= 0) {
                    return -1;
                }
                if (i < 4 && j < 2 && (L.sol.contains(k) || L.reefT.contains(k) || innerNear(xi, y + j) || nearDoor(xi, y + j, roomy ? 3 : 2))) {
                    return -1;
                }
            }
        }
        double xa = Math.min(x, x + dir * 3) * T, xb = xa + 4 * T, ya = y * T, yb = ya + 2 * T;
        for (Level.Tower t : L.towers) {
            int m = tight < 2 ? 40 : 22;
            if (t.x > xa - m && t.x < xb + m && t.y > ya - m && t.y < yb + m) {
                return -1;
            }
        }
        for (Level.Light lt : L.lights) {
            if (!"torch".equals(lt.kind) && lt.x > xa - 12 && lt.x < xb + 12 && lt.y > ya - 12 && lt.y < yb + 12) {
                return -1;
            }
        }
        if (Math.hypot((xa + xb) / 2 - L.spawnX, (ya + yb) / 2 - L.spawnY) < 5 * T) {
            return -1;
        }
        int n = 0;
        for (Prop p : L.props) {
            if (p.kind.equals("xbarrel") && p.x + p.r > xa - 16 && p.x - p.r < xb + 16 && p.y - p.r < yb + 30 && p.y + p.r > ya) { // no powder keg at its feet
                return -1;
            }
            if (p.x + p.r <= xa || p.x - p.r >= xb || p.y + p.r <= ya || p.y - p.r >= yb) {
                continue;
            }
            if (EGG_KEEP.contains(p.kind) || Curios.is(p.kind)) {
                return -1;
            }
            n += !p.block ? 0 : p.grp != null ? 6 : 2;
        }
        return n;
    }

    /** A place for the portrait: the floor tile (x, y) under a clear stretch of top wall, nothing tall standing in front. */
    private boolean portraitSpot(Room r, int x, int y, int half) {
        if (y < 3 || x - half < 1 || x + half >= W - 1) {
            return false;
        }
        for (int d = -half; d <= half; d++) {
            int k = I(x + d, y), kw = I(x + d, y - 1);
            if (tiles[k] != FLOOR || owner[k] != r.id || doorOf[k] >= 0 || tiles[kw] != WALL || owner[kw] == INNER || doorOf[kw] >= 0 || tiles[I(x + d, y - 2)] == FLOOR
                    || L.tset.contains(kw) || L.bset.contains(kw)) {
                return false;
            }
        }
        if (nearDoor(x, y, 2) || innerNear(x, y)) {
            return false;
        }
        double px = x * T + 16;
        for (Prop p : L.props) {
            if (Math.abs(p.x - px) < 30 + p.r && p.y > y * T - 4 && p.y < y * T + 70 && (p.block || Eggs.is(p.kind))) {
                return false;
            }
        }
        for (Level.Light lt : L.lights) {
            if (!"torch".equals(lt.kind) && Math.abs(lt.x - px) < 40 && lt.y > y * T - 4 && lt.y < y * T + 60) {
                return false;
            }
        }
        return true;
    }

    /** Last safety net: if blocking props still cut a room in two, remove the nearest big ones until it is whole. */
    private void keepRoomsOpen() {
        Set<String> rm = new HashSet<>(Arrays.asList("statue", "dstatue", "tomb", "coffin", "fence", "thorn", "boulder", "stump", "sbush", "vines", "apillar", "adrum", "kbed",
                "gcaul", "fireplace", "obsid", "vrock", "crack", "rocks", "cauldron", "mstone", "tree", "cypress", "table", "shelf", "armor", "pillar", "pillar5", "xbarrel", "crate", "urn", "pot",
                "barrel", "jar", "blackurn", "cage", "skullbox5", "anvil", "ruby", "gcoffin", "pcaul", "vknight", "rootrock", "orb", "oshard", "dracula", "mermaid", "treasure", "helmet", "cannon", "gclam", "anchor", "wreck"));
        for (Room r : rooms) {
            for (int guard = 0; guard < 14; guard++) {
                List<Prop> blk = new ArrayList<>();
                for (Prop p : L.props) {
                    if (p.block && p.x >= r.x0 * T && p.x < (r.x0 + r.w) * T && p.y >= r.y0 * T && p.y < (r.y0 + r.h) * T) {
                        blk.add(p);
                    }
                }
                int start = -1, total = 0;
                for (int y = r.y0; y < r.y0 + r.h; y++) {
                    for (int x = r.x0; x < r.x0 + r.w; x++) {
                        if (!pass(blk, x, y)) {
                            continue;
                        }
                        total++;
                        if (start < 0 && (doorOf[I(x - 1, y)] == r.id || doorOf[I(x + 1, y)] == r.id || doorOf[I(x, y - 1)] == r.id || doorOf[I(x, y + 1)] == r.id)) {
                            start = I(x, y);
                        }
                    }
                }
                if (start < 0) {
                    break;
                }
                stamp++;
                int[] q = new int[N];
                int qn = 0, n = 1;
                q[qn++] = start;
                mark[start] = stamp;
                while (qn > 0) {
                    int k = q[--qn];
                    for (int d : new int[]{1, -1, W, -W}) {
                        int m = k + d, mx = m % W, my = m / W;
                        if (mark[m] != stamp && mx >= r.x0 && mx < r.x0 + r.w && my >= r.y0 && my < r.y0 + r.h && pass(blk, mx, my)) {
                            mark[m] = stamp;
                            n++;
                            q[qn++] = m;
                        }
                    }
                }
                if (n >= total) {
                    break;
                }
                Prop best = null;
                double bd = 1e9;
                for (int y = r.y0; y < r.y0 + r.h; y++) {
                    for (int x = r.x0; x < r.x0 + r.w; x++) {
                        if (!pass(blk, x, y) || mark[I(x, y)] == stamp) {
                            continue;
                        }
                        for (Prop p : blk) {
                            if (!rm.contains(p.kind)) {
                                continue;
                            }
                            double dd = Math.hypot(p.x - (x * T + 16), p.y - (y * T + 16));
                            if (dd < bd) {
                                bd = dd;
                                best = p;
                            }
                        }
                    }
                }
                if (best == null) {
                    break;
                }
                if (best.grp != null) {
                    Prop.Group gr = best.grp;
                    L.props.removeIf(p -> p.grp == gr);
                } else {
                    L.props.remove(best);
                }
            }
        }
    }
}
