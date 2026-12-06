package map;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Everything one generated level holds. Map units: 32 per tile, 16 art pixels per tile. */
final class Level {
    static final int T = 32;
    static final byte VOID = 0, FLOOR = 1, WALL = 2, PIT = 3;

    /** Owner value of a tile: room id (>= 0), corridor (-1), outer wall or void (-2), mid-room obstacle wall (-3). */
    static final int CORRIDOR = -1, NONE = -2, INNER = -3;

    static final class Corridor {
        final int a, b;
        boolean horiz, seen;
        int mid;
        /** {x, y, edge (1 = side lane), run index} */
        final List<int[]> tiles = new ArrayList<>();

        Corridor(int a, int b) {
            this.a = a;
            this.b = b;
        }
    }

    /** A flame or glow fixed on the map (torch, brazier, candle group, jelly lamp). */
    static final class Light {
        final double x, y, r;
        final int c;
        final String kind;
        final double f;
        int n;

        Light(double x, double y, int c, double r, String kind, double f) {
            this.x = x;
            this.y = y;
            this.c = c;
            this.r = r;
            this.kind = kind;
            this.f = f;
        }
    }

    /** Level 4 poison tower. */
    static final class Tower {
        final double x, y, r = 12, off;
        final int room;
        double hp = 10, t, hit;
        String st = "off";
        boolean dosed;

        Tower(double x, double y, int room, double off) {
            this.x = x;
            this.y = y;
            this.room = room;
            this.off = off;
        }
    }

    final int li, W, H;
    final byte[] tiles, vein, lane, laneH, cwall;
    final int[] owner, doorOf, corrOf;
    /** level 3: sand patch strength per tile (0..255), set by Ponds; null on other levels */
    int[] sand;
    final List<Room> rooms = new ArrayList<>();
    final List<Corridor> corridors = new ArrayList<>();
    final List<Prop> props = new ArrayList<>();
    final List<Light> lights = new ArrayList<>();
    final List<Tower> towers = new ArrayList<>();
    final Set<Integer> tset = new HashSet<>();
    /** Level 4 mid-room cover, drawn as one object per cluster: bookshelves (see Shelves) and amethyst monoliths. sol = both. */
    final Set<Integer> shelf = new HashSet<>(), crys = new HashSet<>(), sol = new HashSet<>();
    /** Level 3 reef clumps added to open rooms (always drawn as kelp). */
    final Set<Integer> reefT = new HashSet<>();
    /** Top-wall centre banners {x, y} and the two wall tiles each one covers. */
    final List<double[]> banners = new ArrayList<>();
    final Set<Integer> bset = new HashSet<>();
    /** mid-room cover that lies straight on the room's floor (level 2 stone piles): the floor is painted under it */
    final Set<Integer> bare = new HashSet<>();
    final Theme th;
    double spawnX, spawnY;
    int normalCount, cleared;
    double[] portal;

    Level(int li, int W, int H, byte[] tiles, int[] owner, int[] doorOf, int[] corrOf, byte[] vein) {
        this(li, W, H, tiles, owner, doorOf, corrOf, vein, Theme.ALL[li]);
    }

    Level(int li, int W, int H, byte[] tiles, int[] owner, int[] doorOf, int[] corrOf, byte[] vein, Theme theme) {
        this.li = li;
        this.W = W;
        this.H = H;
        this.tiles = tiles;
        this.owner = owner;
        this.doorOf = doorOf;
        this.corrOf = corrOf;
        this.vein = vein;
        int n = W * H;
        lane = new byte[n];
        laneH = new byte[n];
        cwall = new byte[n];
        th = theme != null ? theme : Theme.ALL[li];
    }

    int idx(int x, int y) {
        return y * W + x;
    }

    int tileAt(int tx, int ty) {
        if (tx < 0 || ty < 0 || tx >= W || ty >= H) {
            return VOID;
        }
        return tiles[ty * W + tx];
    }

    boolean isOpen(int x, int y) {
        int t = tileAt(x, y);
        return t == FLOOR || t == PIT;
    }

    boolean inner(int x, int y) {
        return tileAt(x, y) == WALL && owner[idx(x, y)] == INNER;
    }

    /** A doorway is blocked while its room's encounter is active. */
    boolean blocked(int tx, int ty) {
        if (tileAt(tx, ty) != FLOOR) return true;
        if (tx < 0 || ty < 0 || tx >= W || ty >= H) return true;
        int door = doorOf[idx(tx, ty)];
        if (door < 0) return false;
        Room room = rooms.get(door);
        return room.isLocked();
    }

    Room roomOf(double x, double y) {
        int tx = (int) Math.floor(x / T), ty = (int) Math.floor(y / T);
        if (tx < 0 || ty < 0 || tx >= W || ty >= H) {
            return null;
        }
        int o = owner[idx(tx, ty)];
        return o >= 0 ? rooms.get(o) : null;
    }
}
