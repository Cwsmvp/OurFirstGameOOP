package map;

import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The whole map in one object: this is the only class the other teams need.
 *
 * <p>All positions, sizes and distances given to or returned by this class are in game pixels, the same
 * units as the player's position. One map tile is {@link #getTileSize()} pixels (48 by default).</p>
 *
 * <pre>
 *   GameMap map = new GameMap(48);              // once, in GamePanel
 *   player.x = map.getSpawnX(); player.y = map.getSpawnY();
 *
 *   // update(), every frame
 *   double[] p = map.move(player.x, player.y, dx, dy, player.radius);
 *   player.x = p[0]; player.y = p[1];
 *   map.update(dt, player.x, player.y);
 *
 *   // paintComponent()
 *   map.draw(g2, camX, camY, getWidth(), getHeight());        // floor, walls, props
 *   ... draw player, monsters, bullets ...
 *   map.drawOverlay(g2, camX, camY, getWidth(), getHeight()); // darkness, light and fog
 * </pre>
 */
public final class GameMap {
    /** Number of levels (0..4). */
    public static final int LEVELS = 5;

    private static final double T = Level.T;
    private static final String[] TYPE_VN = {"lobby", "Sảnh", "small", "Phòng nhỏ", "medium", "Phòng vừa", "large", "Phòng lớn",
        "boss", "Phòng boss"};

    private final int tileSize;
    private final double s;
    private final Random rnd = new Random();
    private MapHooks hooks = new MapHooks() {
    };
    private Level L;
    private MapRenderer R;
    private int li;
    private long seed;
    private double time;
    private double px, py;
    private boolean autoClear = true, noclip, darkness = true;
    boolean noFog;
    private double hazardCd, poisonCd, slowCd, lavaT;
    private final List<Fx> fx = new ArrayList<>();
    private final List<Bit> bits = new ArrayList<>();
    private final List<Hot> lava = new ArrayList<>();

    /** A map with 48 pixel tiles, starting on level 1. */
    public GameMap() {
        this(48);
    }

    /** @param tileSize the game's tile size in pixels (for example 48). */
    public GameMap(int tileSize) {
        this(tileSize, System.nanoTime());
    }

    /** Same seed = same maps, useful to reproduce a bug. */
    public GameMap(int tileSize, long seed) {
        if (tileSize <= 0) {
            throw new IllegalArgumentException("tileSize must be > 0");
        }
        this.tileSize = tileSize;
        this.s = tileSize / T;
        loadLevel(0, seed);
    }

    // ================================================================ setup

    /** Connect the other teams' code (monsters, items, character). Pass null to remove. */
    public void setHooks(MapHooks hooks) {
        this.hooks = hooks != null ? hooks : new MapHooks() {
        };
    }

    /** Load level 0..4 with a fresh random layout. */
    public void loadLevel(int level) {
        loadLevel(level, rnd.nextLong());
    }

    /** Load level 0..4 with a given seed. The player should then be moved to {@link #getSpawnX()}, {@link #getSpawnY()}. */
    public void loadLevel(int level, long seed) {
        if (level < 0 || level >= LEVELS) {
            throw new IllegalArgumentException("level must be 0.." + (LEVELS - 1));
        }
        this.li = level;
        this.seed = seed;
        L = LevelGen.generate(level, seed + level * 7919L);
        R = new MapRenderer(L, this);
        grid = null;
        fx.clear();
        bits.clear();
        lava.clear();
        hazardCd = poisonCd = slowCd = 0;
        lavaT = 0;
        px = L.spawnX;
        py = L.spawnY;
        Room lobby = roomAtMap(px, py);
        if (lobby != null) {
            lobby.seen = lobby.known = true;
        }
    }

    /** When false, rooms only clear when {@link #clearRoom()} is called. Default true (rooms clear by themselves after 1.5 s) until monsters exist. */
    public void setAutoClear(boolean on) {
        autoClear = on;
    }

    public boolean isAutoClear() {
        return autoClear;
    }

    /** Darkness and torch light over the map (drawn by {@link #drawOverlay}). Default on. */
    public void setDarkness(boolean on) {
        darkness = on;
    }

    /** When false the whole map is visible from the start (handy for testing). Default true. */
    public void setFog(boolean on) {
        noFog = !on;
    }

    /** Test mode: rooms never start a fight and map hazards never hurt. Walking through walls is up to the caller. */
    public void setNoclip(boolean on) {
        noclip = on;
    }

    // ================================================================ info

    public int getTileSize() {
        return tileSize;
    }

    /** Current level, 0..4. */
    public int getLevel() {
        return li;
    }

    public String getLevelName() {
        return L.th.name;
    }

    public long getSeed() {
        return seed;
    }

    public int getWidthInTiles() {
        return L.W;
    }

    public int getHeightInTiles() {
        return L.H;
    }

    /** Map width in pixels. */
    public int getWidth() {
        return L.W * tileSize;
    }

    /** Map height in pixels. */
    public int getHeight() {
        return L.H * tileSize;
    }

    /** Where the player starts on this level (centre of the lobby). */
    public double getSpawnX() {
        return L.spawnX * s;
    }

    public double getSpawnY() {
        return L.spawnY * s;
    }

    public List<Room> getRooms() {
        return Collections.unmodifiableList(L.rooms);
    }


    /** The room at this point (null in corridors and walls). */
    public Room getRoomAt(double x, double y) {
        return roomAtMap(x / s, y / s);
    }

    /** The room the player stands in (from the last {@link #update}), or null. */
    public Room getCurrentRoom() {
        return roomAtMap(px, py);
    }

    /** The room being fought right now (its exits are locked), or null. */
    public Room getActiveRoom() {
        for (Room r : L.rooms) {
            if ("combat".equals(r.state)) {
                return r;
            }
        }
        return null;
    }

    /** Rooms cleared so far on this level, not counting the boss. */
    public int getClearedRooms() {
        return L.cleared;
    }

    /** True once the boss is beaten and the portal to the next level is open. */
    public boolean isPortalOpen() {
        return L.portal != null;
    }

    /** For level 5's boss: 0, 1 or 2 phases already done. */
    public int getBossPhase() {
        Room b = boss();
        return b == null ? 0 : b.phase;
    }

    // ================================================================ collision

    /** True if a circle of this radius at (x, y) touches no wall, water, closed door, solid prop or tower. */
    public boolean canStand(double x, double y, double radius) {
        return !hits(x / s, y / s, radius / s, true);
    }

    /** True if this tile can be walked on right now (floor and not a closed door). Props are not counted. */
    public boolean isWalkableTile(int col, int row) {
        return !L.blocked(col, row);
    }

    /**
     * Move a round body by (dx, dy) with wall sliding and return the new {x, y}.
     * Use it for the player and for monsters (pass each one's own radius).
     */
    public double[] move(double x, double y, double dx, double dy, double radius) {
        double mx = x / s, my = y / s, mr = radius / s, ddx = dx / s, ddy = dy / s;
        int n = (int) Math.ceil(Math.max(Math.abs(ddx), Math.abs(ddy)) / 4);
        if (n < 1) {
            n = 1;
        }
        for (int i = 0; i < n; i++) {
            mx += ddx / n;
            if (hits(mx, my, mr, true)) {
                mx -= ddx / n;
            }
            my += ddy / n;
            if (hits(mx, my, mr, true)) {
                my -= ddy / n;
            }
        }
        return new double[]{mx * s, my * s};
    }

    /** map units: does a circle here touch a wall, water, closed door or solid prop? (used by the little critters) */
    boolean solidMap(double x, double y, double r) {
        return hits(x, y, r, true);
    }

    private boolean hits(double x, double y, double r, boolean props) {
        int x0 = (int) Math.floor((x - r) / T), x1 = (int) Math.floor((x + r) / T);
        int y0 = (int) Math.floor((y - r) / T), y1 = (int) Math.floor((y + r) / T);
        for (int ty = y0; ty <= y1; ty++) {
            for (int tx = x0; tx <= x1; tx++) {
                if (L.blocked(tx, ty)) {
                    double cx = Util.clamp(x, tx * T, tx * T + T), cy = Util.clamp(y, ty * T, ty * T + T);
                    if ((x - cx) * (x - cx) + (y - cy) * (y - cy) < r * r) {
                        return true;
                    }
                }
            }
        }
        if (props) {
            List<Prop>[] grid = blockGrid();
            for (int ty = Math.max(0, y0); ty <= Math.min(L.H - 1, y1); ty++) {
                for (int tx = Math.max(0, x0); tx <= Math.min(L.W - 1, x1); tx++) {
                    List<Prop> cell = grid[ty * L.W + tx];
                    if (cell == null) {
                        continue;
                    }
                    for (Prop p : cell) {
                        if (sq(x - p.x) + sq(y - p.y) < sq(r + p.r)) {
                            return true;
                        }
                    }
                }
            }
            for (Level.Tower t : L.towers) {
                if (sq(x - t.x) + sq(y - t.y) < sq(r + t.r)) {
                    return true;
                }
            }
            if (R != null && R.ponds.inAny(x, y, r * .7)) {
                return true; // level 3 tide pools: walk around them
            }
        }
        return false;
    }

    private List<Prop>[] grid;

    /** Blocking props sorted into the tiles their circle touches, so collision only looks at nearby ones. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private List<Prop>[] blockGrid() {
        if (grid == null) {
            grid = new List[L.W * L.H];
            for (Prop p : L.props) {
                if (!p.block) {
                    continue;
                }
                for (int ty = (int) Math.floor((p.y - p.r) / T); ty <= (int) Math.floor((p.y + p.r) / T); ty++) {
                    for (int tx = (int) Math.floor((p.x - p.r) / T); tx <= (int) Math.floor((p.x + p.r) / T); tx++) {
                        if (tx < 0 || ty < 0 || tx >= L.W || ty >= L.H) {
                            continue;
                        }
                        int k = ty * L.W + tx;
                        if (grid[k] == null) {
                            grid[k] = new ArrayList<>(2);
                        }
                        grid[k].add(p);
                    }
                }
            }
        }
        return grid;
    }

    // ================================================================ bullets and damage

    /** True if a bullet at this point would stop here (wall, closed door, solid prop). Changes nothing. */
    public boolean blocksBullet(double x, double y) {
        double mx = x / s, my = y / s;
        int tx = (int) Math.floor(mx / T), ty = (int) Math.floor(my / T);
        if (bulletWall(tx, ty)) {
            return true;
        }
        for (Prop p : L.props) {
            if (!p.thru && sq(mx - p.x) + sq(my - p.y) < sq(p.r + 3)) {
                return true;
            }
        }
        for (Level.Tower t : L.towers) {
            if (sq(mx - t.x) + sq(my - t.y) < sq(t.r + 3)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Call this for a bullet at every step of its flight (steps of at most about 8 pixels). Returns true if the
     * bullet hit something and should be removed. Pots, crates, barrels, towers... take the damage and may break.
     * Shoot-through obstacles (fences, thorn bushes, vines, bookshelves) let bullets pass.
     */
    public boolean hitByBullet(double x, double y, int damage) {
        double mx = x / s, my = y / s;
        int tx = (int) Math.floor(mx / T), ty = (int) Math.floor(my / T);
        if (bulletWall(tx, ty)) {
            if (L.inner(tx, ty)) {
                R.amb.reefHit(tx, ty, mx, my); // level 2 hedges drop leaves, level 3 reefs let out a critter
            }
            if (L.tileAt(tx, ty) == Level.WALL && !L.inner(tx, ty)) {
                WallDeco.Trophy t = R.wd.hit(mx, my); // a trophy on the wall swings, and hangs crooked after 3 hits
                if (t != null) {
                    burst(t.x + (rnd.nextDouble() * 16 - 8), t.y + (rnd.nextDouble() * 14 - 6), R.wd.hitCols(t), 4, 90, .4);
                }
            }
            spark(mx, my);
            return true;
        }
        for (Prop p : new ArrayList<>(L.props)) {
            if (sq(mx - p.x) + sq(my - p.y) < sq(p.r + 3)) {
                if (p.thru) {
                    lead(p).shake = Math.max(lead(p).shake, .15);
                    continue;
                }
                if (p.heavy != null) {
                    poke(p);
                } else {
                    damageProp(p, damage);
                }
                spark(mx, my);
                return true;
            }
        }
        for (Level.Tower t : new ArrayList<>(L.towers)) {
            if (sq(mx - t.x) + sq(my - t.y) < sq(t.r + 3)) {
                damageTower(t, damage);
                spark(mx, my);
                return true;
            }
        }
        if (R.amb.bullet(mx, my)) { // level 3 crabs flip over (and stop the bullet); level 2 frogs and crocodiles hide
            spark(mx, my);
            return true;
        }
        return false;
    }

    /** Melee swing or weapon explosion: damage every breakable prop and tower inside this circle. */
    public void damageArea(double x, double y, double radius, int damage) {
        double mx = x / s, my = y / s, mr = radius / s;
        R.amb.blast(mx, my, mr);
        for (Prop p : new ArrayList<>(L.props)) {
            if (L.props.contains(p) && Math.hypot(p.x - mx, p.y - my) < mr + p.r) {
                damageProp(p, damage);
            }
        }
        for (Level.Tower t : new ArrayList<>(L.towers)) {
            if (Math.hypot(t.x - mx, t.y - my) < mr + t.r) {
                damageTower(t, damage);
            }
        }
    }

    /** A weapon's damage shape in game pixels; keeps the map independent of combat classes. */
    @FunctionalInterface
    public interface DamageArea {
        boolean intersects(double x, double y, double radius);
    }

    /** Apply a melee hitbox to breakable cover without approximating it by a larger circle. */
    public void damageArea(DamageArea area, int damage) {
        if (damage <= 0) return;
        for (Prop p : new ArrayList<>(L.props)) {
            if (L.props.contains(p) && area.intersects(p.x * s, p.y * s, p.r * s)) {
                damageProp(p, damage);
            }
        }
        for (Level.Tower tower : new ArrayList<>(L.towers)) {
            if (area.intersects(tower.x * s, tower.y * s, tower.r * s)) {
                damageTower(tower, damage);
            }
        }
    }

    private boolean bulletWall(int tx, int ty) {
        if (L.doorLocked(tx, ty)) return true;
        int t = L.tileAt(tx, ty);
        if (t == Level.WALL && li == 3 && L.inner(tx, ty)) {
            return false; // level 4 bookshelves: bullets fly through
        }
        return t == Level.WALL || t == Level.VOID;
    }

    private static Prop lead(Prop p) {
        return p.grp != null ? p.grp.props.get(0) : p;
    }

    private void poke(Prop p) {
        Prop ld = lead(p);
        if (ld.kind.equals("tree") || ld.kind.equals("cypress")) { // the canopy shakes and drops a few leaves
            ld.shk = .6;
            int c = ld.cc == 0 ? Util.c("#3D6B35") : ld.cc;
            burst(ld.x, ld.y - 30, new String[]{HdProps.hex(Util.mix(c, 0, .2)), HdProps.hex(c), HdProps.hex(Util.mix(c, 0xFFFFFF, .25))}, 4, 50, .2);
            return;
        }
        if (R.cur.poke(ld)) { // dracula, clam, cannon, mermaid... (Curios)
            return;
        }
        if (ld.kind.equals("anvil")) {
            ld.hit = .1;
            burst(ld.x + rnd.nextDouble() * 12 - 6, ld.y - 12, new String[]{"#ffd060", "#ff8a20", "#ffffff"}, 6, 140, .5);
            return;
        }
        ld.shake = .3;
        ld.hit = Math.max(ld.hit, .06);
    }

    private void damageProp(Prop p, double n) {
        if (p.grp != null && !p.grp.busy) {
            p.grp.busy = true;
            for (Prop q : new ArrayList<>(p.grp.props)) {
                if (L.props.contains(q)) {
                    damageProp(q, n);
                }
            }
            p.grp.busy = false;
            return;
        }
        if (!p.breakable()) {
            poke(p);
            return;
        }
        p.hp -= n;
        p.hit = .15;
        if (p.hp > 0) {
            return;
        }
        L.props.remove(p);
        grid = null;
        String[] deb = p.kind.equals("xbarrel") ? new String[]{Sprites.XBB[li][0], Sprites.XBB[li][1], Sprites.XBB[li][5]} : p.d.deb;
        boolean stone = "stone".equals(p.d.mat);
        if (deb.length > 0) {
            burst(p.x, p.y, deb, stone ? 18 : 5 + rnd.nextInt(5), stone ? 220 : 170, 0);
        }
        if (p.kind.equals("pumpkin") || p.kind.equals("pumpkinS")) {
            burst(p.x, p.y, new String[]{"#e84a5f", "#f6c445", "#7bd389", "#5aa9e6", "#c77dff", "#ff8c42", "#f1f1f1"}, 14 + rnd.nextInt(7), 260, 0);
        }
        if (p.kind.equals("shelf")) {
            burst(p.x, p.y + 4, new String[]{"#8a2a2a", "#2a4a7a", "#c9a55a", "#3D6B35", "#6a3a7a", "#a86a2a"}, 6 + rnd.nextInt(4), 200, 0);
        }
        R.decals.stain(p.kind, p.x, p.y);
        hooks.onPropBreak(p.kind, p.x * s, p.y * s);
        if (p.kind.equals("xbarrel")) {
            barrelBreak(p);
        }
    }

    // ---- helpers for Curios (level 3 cannonballs)

    MapRenderer R() {
        return R;
    }

    void damagePropMap(Prop p, double n) {
        if (L.props.contains(p)) {
            damageProp(p, n);
        }
    }

    void pokeMap(Prop p) {
        poke(p);
    }

    void innerHitMap(int tx, int ty, double x, double y) {
        R.amb.reefHit(tx, ty, x, y);
    }

    void cannonHitsPlayer() {
        if (!noclip) {
            hooks.damagePlayer(1, "cannonball");
        }
    }

    /** a small map blast (cannonball): monsters take 1, fragile props nearby break, others shake */
    void mapBlast(double x, double y, double r, Prop src) {
        hooks.onExplosion(x * s, y * s, r * s, "cannonball");
        hooks.damageMonstersInRadius(x * s, y * s, r * s, 1, "cannonball");
        R.amb.blast(x, y, r);
        for (Prop q : new ArrayList<>(L.props)) {
            if (q == src || !L.props.contains(q) || Math.hypot(q.x - x, q.y - y) > r + q.r) {
                continue;
            }
            if (q.breakable()) {
                damageProp(q, 4);
            } else if (!q.kind.equals("cannon")) {
                q.shake = Math.max(q.shake, .2);
            }
        }
    }

    private void damageTower(Level.Tower t, double n) {
        t.hp -= n;
        t.hit = .15;
        if (t.hp <= 0) {
            L.towers.remove(t);
            burst(t.x, t.y, new String[]{"#453d52", "#8A3FC7", "#B65BD9"}, 14, 200, 0);
            msg("Đã phá tháp độc");
        }
    }

    /** TNT barrel: an explosion in the level's own style, plus the level's side effect. */
    private void barrelBreak(Prop p) {
        double x = p.x, y = p.y;
        R.amb.blast(x, y, 64);
        R.xb.boom(x, y, time); // the explosion in the level's own style (web xbBoom) and the scar it leaves
        hooks.onExplosion(x * s, y * s, 64 * s, "barrel");
        if (!noclip && Math.hypot(px - x, py - y) < 48 + 10) {
            hooks.damagePlayer(1, "barrel");
        }
        hooks.damageMonstersInRadius(x * s, y * s, 48 * s, 2, "barrel");
        // break fragile props nearby and chain other barrels
        for (Prop q : new ArrayList<>(L.props)) {
            if (q == p || !L.props.contains(q)) {
                continue;
            }
            double dd = Math.hypot(q.x - x, q.y - y);
            if (dd > 64 + q.r) {
                continue;
            }
            if (q.kind.equals("xbarrel")) {
                Fx c = addFx("chain", q.x, q.y, .12 + dd / 64 * .18);
                c.p = q;
                q.hit = .25;
            } else if (!q.breakable()) {
                poke(q);
            } else {
                damageProp(q, 3);
            }
        }
        for (Level.Tower t : new ArrayList<>(L.towers)) {
            if (Math.hypot(t.x - x, t.y - y) < 64 + t.r) {
                damageTower(t, 1);
            }
        }
        for (Bit d : bits) { // push loose pieces away
            double dx = d.x - x, dy = d.y - y, dd = Math.hypot(dx, dy);
            if (dd < 128) {
                double a = Math.atan2(dy, dx) + (rnd.nextDouble() - .5) * 1.2, v = 440 * (1 - dd / 128) * .7 + 40;
                d.vx = Math.cos(a) * v;
                d.vy = Math.sin(a) * v;
            }
        }
        if (li == 1) { // thorny brambles that slow
            for (int i = 0; i < 9; i++) {
                double a = i / 9.0 * 6.283 + (rnd.nextDouble() - .5) * .6, v = 90 + rnd.nextDouble() * 90;
                Fx f = addFx("seed", x, y, .35);
                f.vx = Math.cos(a) * v;
                f.vy = Math.sin(a) * v;
            }
        } else if (li == 3) { // toxic puddle
            Fx f = addFx("pzone", x, y, 3.6);
            f.r = 50;
        } else if (li == 4) { // lava blobs leave hot tiles
            for (int i = 0; i < 8; i++) {
                double a = i / 8.0 * 6.283 + (rnd.nextDouble() - .5) * .5, v = 100 + rnd.nextDouble() * 90;
                Fx f = addFx("lavab", x, y, .45);
                f.vx = Math.cos(a) * v;
                f.vy = Math.sin(a) * v;
            }
        }
    }

    // ================================================================ rooms

    /**
     * The monsters of the active room are all dead: open its doors. Item drops belong to the item team: use {@link MapHooks#onRoomCleared}.
     * The level 5 boss needs this 3 times (one call per boss phase).
     */
    public void clearRoom() {
        Room cr = getActiveRoom();
        if (cr == null) {
            return;
        }
        if (cr.isBoss() && li == 4 && cr.phase < 2) {
            cr.phase++;
            List<Prop> ps = new ArrayList<>();
            for (Prop p : L.props) {
                if (p.kind.equals("pillar5") && Math.abs(p.x - cr.ccx) < cr.w * T) {
                    ps.add(p);
                }
            }
            for (int k = 0; k < 2 && !ps.isEmpty(); k++) {
                damageProp(ps.remove(rnd.nextInt(ps.size())), 99);
            }
            msg("Boss sang pha " + (cr.phase + 1) + ": vành dung nham tiến vào, cột đá sụp");
            return;
        }
        cr.state = "cleared";
        cr.autoClearT = -1;
        lava.clear();
        hooks.onRoomCleared(cr);
        if (cr.isBoss()) {
            L.portal = new double[]{cr.ccx, cr.ccy - 3 * T};
            msg("Hoàn thành phòng boss! Cửa đã mở, cổng sang màn mới đã xuất hiện.");
        } else {
            L.cleared++;
            msg("Hoàn thành phòng (" + L.cleared + "/" + L.normalCount + ")! Cửa đã mở.");
        }
    }

    /** The player died: reset the room being fought so it can be tried again (its monsters should be removed). */
    public void resetActiveRoom() {
        Room cr = getActiveRoom();
        if (cr != null) {
            cr.state = "idle";
            cr.phase = 0;
            cr.autoClearT = -1;
            lava.clear();
        }
    }

    /**
     * Free spots inside a room where monsters can appear: on the floor, clear of cover and away from the doors
     * and the player. Returns up to n points {x, y} in pixels.
     */
    public List<double[]> getSpawnPoints(Room room, int n) {
        List<double[]> out = new ArrayList<>();
        if (room == null) {
            return out;
        }
        List<int[]> cells = new ArrayList<>();
        for (int y = room.y0 + 2; y < room.y0 + room.h - 2; y++) {
            for (int x = room.x0 + 2; x < room.x0 + room.w - 2; x++) {
                double cx = x * T + 16, cy = y * T + 16;
                if (L.tileAt(x, y) != Level.FLOOR || hits(cx, cy, 14, true) || Math.hypot(cx - px, cy - py) < 4 * T
                        || Math.hypot(cx - room.ccx, cy - room.ccy) < T) {
                    continue;
                }
                cells.add(new int[]{x, y});
            }
        }
        Collections.shuffle(cells, rnd);
        for (int i = 0; i < cells.size() && out.size() < n; i++) {
            out.add(new double[]{(cells.get(i)[0] * T + 16) * s, (cells.get(i)[1] * T + 16) * s});
        }
        return out;
    }

    private Room roomAtMap(double x, double y) {
        return L.roomOf(x, y);
    }

    private Room boss() {
        for (Room r : L.rooms) {
            if (r.isBoss()) {
                return r;
            }
        }
        return null;
    }

    private void enterRoom(Room r) {
        r.state = "combat";
        r.phase = 0;
        r.autoClearT = -1;
        hooks.onRoomEnter(r);
        msg((r.isBoss() ? "Phòng boss" : typeVn(r.type)) + " — Hạ hết quái để mở cửa!");
    }

    private static String typeVn(String t) {
        for (int i = 0; i < TYPE_VN.length; i += 2) {
            if (TYPE_VN[i].equals(t)) {
                return TYPE_VN[i + 1];
            }
        }
        return t;
    }

    // ================================================================ update

    /** Call once per frame with the time step in seconds and the player's centre in pixels. */
    public void update(double dt, double playerX, double playerY) {
        dt = Math.max(0, Math.min(dt, .1));
        time += dt;
        px = playerX / s;
        py = playerY / s;
        hazardCd = Math.max(0, hazardCd - dt);
        poisonCd = Math.max(0, poisonCd - dt);
        slowCd = Math.max(0, slowCd - dt);
        for (Prop p : L.props) {
            p.shk = Math.max(0, p.shk - dt);
            p.hit = Math.max(0, p.hit - dt);
            p.shake = Math.max(0, p.shake - dt);
        }
        updateRooms(dt);
        R.gates.update(dt, px, py);
        R.xb.update(dt);
        R.wd.update(dt);
        R.decals.update(dt);
        R.amb.update(dt, px, py, time);
        R.cur.update(dt, px, py);
        updateTowers(dt);
        if (li == 4) {
            updateLava(dt);
        }
        updateFx(dt);
        updateBits(dt);
        if (L.portal != null && Math.hypot(px - L.portal[0], py - L.portal[1]) < 24) {
            if (li < LEVELS - 1) {
                loadLevel(li + 1);
                msg("Màn " + (li + 1) + ": " + L.th.name);
                hooks.onLevelChange(li);
            } else {
                L.portal = null;
                hooks.onGameFinished();
            }
        }
    }

    private void updateRooms(double dt) {
        int tx = (int) Math.floor(px / T), ty = (int) Math.floor(py / T);
        Room r = roomAtMap(px, py);
        if (r != null) {
            r.seen = r.known = true;
            // Wait until the player's entire body has passed the doorway, including when
            // entering along a wall. This avoids closing on them or skipping combat at the room's edge.
            boolean inside = R.gates.canSealRoom(r, px, py, 12 / s + 1);
            if (inside && "idle".equals(r.state) && getActiveRoom() == null && !noclip) {
                enterRoom(r);
            }
        }
        if (tx >= 0 && ty >= 0 && tx < L.W && ty < L.H) {
            int ci = L.corrOf[L.idx(tx, ty)];
            if (ci >= 0) {
                Level.Corridor c = L.corridors.get(ci);
                c.seen = true;
                L.rooms.get(c.a).known = true;
                L.rooms.get(c.b).known = true;
            }
        }
        Room active = getActiveRoom();
        if (active != null && autoClear) {
            if (active.autoClearT < 0) {
                active.autoClearT = 1.5;
            }
            active.autoClearT -= dt;
            if (active.autoClearT <= 0) {
                active.autoClearT = -1;
                clearRoom();
            }
        }
    }

    private void updateTowers(double dt) {
        for (Level.Tower t : L.towers) {
            t.hit = Math.max(0, t.hit - dt);
            Room r = L.rooms.get(t.room);
            if (!"combat".equals(r.state)) {
                t.st = "off";
                continue;
            }
            t.t += dt;
            double cyc = (t.t + t.off) % 9;
            t.st = cyc < 1 ? "warn" : cyc < 4 ? "cloud" : "rest";
            if (t.st.equals("cloud") && Math.hypot(px - t.x, py - t.y) < 82) {
                poison("poisonTower");
            }
        }
    }

    private void updateLava(double dt) {
        Room active = getActiveRoom();
        if (active != null && !active.isBoss()) {
            lavaT -= dt;
            if (lavaT <= 0) {
                lavaT = 2.2;
                for (int k = 0; k < 3; k++) {
                    int tx = active.x0 + 1 + rnd.nextInt(Math.max(1, active.w - 2)), ty = active.y0 + 1 + rnd.nextInt(Math.max(1, active.h - 2));
                    if (L.tileAt(tx, ty) == Level.FLOOR) {
                        lava.add(new Hot(tx, ty, false, 1));
                    }
                }
            }
        }
        for (Hot v : lava) {
            v.t -= dt;
            if (v.t <= 0) {
                if (!v.hot) {
                    v.hot = true;
                    v.t = 2.2;
                } else {
                    v.dead = true;
                }
            }
        }
        lava.removeIf(v -> v.dead);
        int ptx = (int) Math.floor(px / T), pty = (int) Math.floor(py / T);
        for (Hot v : lava) {
            if (v.hot && v.tx == ptx && v.ty == pty) {
                hazard(1, "lava");
                break;
            }
        }
        if (active != null && active.isBoss() && active.phase > 0) {
            int band = active.phase * 2;
            if (ptx < active.x0 + band || ptx > active.x0 + active.w - 1 - band || pty < active.y0 + band || pty > active.y0 + active.h - 1 - band) {
                hazard(1, "lava");
            }
        }
    }

    private void hazard(int amount, String src) {
        if (noclip || hazardCd > 0) {
            return;
        }
        hazardCd = .7;
        hooks.damagePlayer(amount, src);
    }

    private void poison(String src) {
        if (noclip || poisonCd > 0) {
            return;
        }
        poisonCd = 1;
        hooks.poisonPlayer(5, src);
    }

    private void msg(String text) {
        hooks.onMessage(text);
    }

    // ================================================================ effects

    static final class Fx {
        final String k;
        double x, y, vx, vy, t, life, r;
        Prop p;
        boolean done;

        Fx(String k, double x, double y, double life) {
            this.k = k;
            this.x = x;
            this.y = y;
            this.life = life;
        }
    }

    /** A loose piece on the floor (splinter, shard, candy). life 0 = stays until the level ends. */
    static final class Bit {
        double x, y, vx, vy, s, life;
        int c;
        boolean dead, temp;
    }

    static final class Hot {
        final int tx, ty;
        boolean hot, dead;
        double t;

        Hot(int tx, int ty, boolean hot, double t) {
            this.tx = tx;
            this.ty = ty;
            this.hot = hot;
            this.t = t;
        }
    }

    private Fx addFx(String k, double x, double y, double life) {
        Fx f = new Fx(k, x, y, life);
        fx.add(f);
        return f;
    }

    private void spark(double x, double y) {
        addFx("spark", x, y, .15);
    }

    void burst(double x, double y, String[] cols, int n, double spd, double life) {
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble() * 6.283, v = spd * (.4 + rnd.nextDouble() * .6);
            Bit b = new Bit();
            b.x = x;
            b.y = y;
            b.vx = Math.cos(a) * v;
            b.vy = Math.sin(a) * v;
            b.c = Util.c(cols[i % cols.length]);
            b.s = 1 + rnd.nextInt(2);
            b.life = life;
            b.temp = life > 0;
            bits.add(b);
        }
        while (bits.size() > 500) {
            bits.remove(0);
        }
    }

    private void updateFx(double dt) {
        List<Fx> add = new ArrayList<>();
        for (Fx f : new ArrayList<>(fx)) {
            f.t += dt;
            switch (f.k) {
                case "smoke":
                    f.x += f.vx * dt;
                    f.y += f.vy * dt;
                    f.vx *= .95;
                    f.vy *= .95;
                    break;
                case "seed":
                case "lavab": {
                    double k = Math.max(0, 1 - 4 * dt);
                    f.x += f.vx * dt;
                    f.y += f.vy * dt;
                    f.vx *= k;
                    f.vy *= k;
                    if (f.t >= f.life) {
                        if (f.k.equals("seed")) {
                            Fx th = new Fx("thorn", f.x, f.y, 3);
                            add.add(th);
                        } else {
                            int tx = (int) Math.floor(f.x / T), ty = (int) Math.floor(f.y / T);
                            if (L.tileAt(tx, ty) == Level.FLOOR) {
                                lava.add(new Hot(tx, ty, true, 2.2));
                            }
                        }
                    }
                    break;
                }
                case "thorn":
                    if (f.t > .1 && Math.hypot(px - f.x, py - f.y) < 20 + 5 && !noclip && slowCd <= 0) {
                        slowCd = .5;
                        hooks.slowPlayer(1, "thorn");
                    }
                    break;
                case "pzone":
                    if (f.t > .2 && Math.hypot(px - f.x, (py - f.y) * 1.15) < f.r + 4) {
                        poison("poisonPuddle");
                    }
                    break;
                case "chain":
                    if (f.t >= f.life && !f.done) {
                        f.done = true;
                        if (L.props.contains(f.p)) {
                            damageProp(f.p, 99);
                        }
                    }
                    break;
                default:
                    break;
            }
        }
        fx.removeIf(f -> f.t >= f.life);
        fx.addAll(add);
    }

    private void updateBits(double dt) {
        for (Bit d : bits) {
            if (d.vx != 0 || d.vy != 0) {
                d.x += d.vx * dt;
                d.y += d.vy * dt;
                double f = Math.max(0, 1 - 7 * dt);
                d.vx *= f;
                d.vy *= f;
                if (Math.abs(d.vx) + Math.abs(d.vy) < 4) {
                    d.vx = d.vy = 0;
                }
                int t = L.tileAt((int) Math.floor(d.x / T), (int) Math.floor(d.y / T));
                if (t == Level.PIT) {
                    d.dead = true;
                } else if (t != Level.FLOOR) {
                    d.vx *= -.5;
                    d.vy *= -.5;
                    d.x += d.vx * dt * 2;
                    d.y += d.vy * dt * 2;
                }
            }
            if (d.temp) {
                d.life -= dt;
                if (d.life <= 0) {
                    d.dead = true;
                }
            }
        }
        bits.removeIf(d -> d.dead);
    }

    /** Things lying on the floor, under the props: debris, hot lava tiles, poison puddles, thorns. */
    void drawUnder(MapRenderer r, double time) {
        for (Hot v : lava) {
            if (!R.tileVisible(v.tx, v.ty)) {
                continue;
            }
            double X = v.tx * T, Y = v.ty * T;
            if (!v.hot) { // web: a red warning flicker before the lava breaks through
                r.tile(v.tx, v.ty, Util.a("#D1263A", .25 + .25 * Math.sin(time * 25)));
            } else {
                r.tile(v.tx, v.ty, Util.c("#b8301c"));
                int c = Util.c("#ffb040");
                r.bLine(X + 4, Y + 8, X + 14, Y + 16, c);
                r.bLine(X + 14, Y + 16, X + 26, Y + 10, c);
                r.bLine(X + 14, Y + 16, X + 16, Y + 28, c);
            }
        }
        Room active = getActiveRoom();
        if (li == 4 && active != null && active.isBoss() && active.phase > 0) {
            int band = active.phase * 2;
            for (int y = active.y0; y < active.y0 + active.h; y++) {
                for (int x = active.x0; x < active.x0 + active.w; x++) {
                    boolean in = x < active.x0 + band || x > active.x0 + active.w - 1 - band || y < active.y0 + band || y > active.y0 + active.h - 1 - band;
                    if (in && L.tileAt(x, y) == Level.FLOOR) {
                        r.tile(x, y, Util.c(((x + y) & 1) != 0 ? "#a82818" : "#c03a1e"));
                    }
                }
            }
        }
        for (Fx f : fx) {
            if (f.k.equals("pzone")) {
                r.poisonPuddle(f.x, f.y, f.r, f.t, f.life, (int) (Util.hash((int) f.x, (int) f.y) % 100000) + 1, time);
            } else if (f.k.equals("thorn")) {
                double g = Math.min(1, f.t / .1), fade = Math.min(1, (f.life - f.t) / .3);
                r.disc(f.x, f.y, 20 * g, Util.a("#3c6428", .5 * fade));
                for (int i = 0; i < 9; i++) {
                    double a = i * .7, rr = (4 + (i % 3) * 6) * g;
                    r.artDot(f.x + Math.cos(a) * rr, f.y + Math.sin(a) * rr - 4, 1, Util.a("#8ad45a", fade));
                    r.artDot(f.x + Math.cos(a) * rr, f.y + Math.sin(a) * rr - 2, 1, Util.a("#5a9a3a", fade));
                }
            }
        }
        for (Bit d : bits) {
            if (R.tileVisible((int) (d.x / T), (int) (d.y / T))) {
                r.artDot(d.x, d.y, (int) d.s, d.temp ? Util.a(d.c, Math.min(1, d.life * 2)) : d.c);
            }
        }
    }

    /** Light spots from effects: {x, y, radius, strength} in map units. */
    List<double[]> extraLights() {
        List<double[]> out = new ArrayList<>();
        for (Hot v : lava) {
            if (v.hot) {
                out.add(new double[]{v.tx * T + 16, v.ty * T + 16, 50, .8});
            }
        }
        for (Fx f : fx) {
            double k = f.t / f.life;
            if (f.k.equals("boom")) {
                out.add(new double[]{f.x, f.y, 130, 1 - k});
            } else if (f.k.equals("lavab")) {
                out.add(new double[]{f.x, f.y, 30, .6});
            } else if (f.k.equals("pzone")) {
                out.add(new double[]{f.x, f.y, 60, .4});
            }
        }
        Room b = getActiveRoom();
        if (li == 4 && b != null && b.isBoss() && b.phase > 0) {
            out.add(new double[]{b.ccx, b.ccy, b.w * T * .7, .5});
        }
        return out;
    }

    double playerX() {
        return px;
    }

    double playerY() {
        return py;
    }

    /** Coloured glows {x, y, r, rgb, alpha} of the map's own effects (web 'lighter' pass). */
    List<double[]> extraGlows() {
        List<double[]> out = new ArrayList<>();
        for (Hot v : lava) {
            if (v.hot) {
                out.add(new double[]{v.tx * T + 16, v.ty * T + 16, 40, 0xFF7A2E, .3});
            }
        }
        for (Fx f : fx) {
            double k = f.t / f.life;
            if (f.k.equals("boom")) {
                out.add(new double[]{f.x, f.y, 110, 0xFF9A30, .6 * (1 - k)});
            } else if (f.k.equals("lavab")) {
                out.add(new double[]{f.x, f.y, 30, 0xFF7A2E, .4});
            } else if (f.k.equals("pzone")) {
                out.add(new double[]{f.x, f.y, 70, 0x7AD04A, .16});
            }
        }
        return out;
    }

    /** Effects above the props: explosions, smoke, sparks. */
    void drawEffects(MapRenderer r, double time) {
        String[] F = FLAMES[li];
        for (Fx f : fx) {
            double k = f.t / f.life;
            switch (f.k) {
                case "boom":
                    r.disc(f.x, f.y, f.r * (.35 + k * .55), Util.a(F[0], .85 * (1 - k)));
                    r.disc(f.x, f.y, f.r * (.25 + k * .4), Util.a(F[1], .9 * (1 - k)));
                    r.disc(f.x, f.y, f.r * (.12 + k * .25), Util.a(F[2], 1 - k));
                    r.ring(f.x, f.y, f.r * (.5 + k * .6), 1 - k, Util.c(F[3]));
                    break;
                case "smoke":
                    r.disc(f.x, f.y, f.r * (1 + k * 1.5), Util.a(SMOKE[li], .45 * (1 - k)));
                    break;
                case "spark":
                    r.artDot(f.x - 2, f.y - 2, 2, Util.a("#fff4c8", 1 - k));
                    break;
                case "seed":
                    r.artDot(f.x, f.y, 1, Util.c("#8a6a2a"));
                    break;
                case "lavab": {
                    double z = Math.sin(k * Math.PI) * 16;
                    r.disc(f.x, f.y - z, 4, Util.c("#ff7a2e"));
                    r.disc(f.x, f.y - z, 1.8, Util.c("#ffd27a"));
                    break;
                }
                default:
                    break;
            }
        }
    }

    private static final String[][] FLAMES = {
        {"#c8400e", "#ff8a2a", "#ffd060", "#fff4c8"}, {"#2f8a2a", "#6ad04a", "#c4f080", "#f0ffe0"}, {"#1a5ad0", "#3aaeff", "#a0e4ff", "#f0fcff"},
        {"#7a2fb0", "#b65bd9", "#7ad04a", "#f0d0ff"}, {"#b0180a", "#ff5a1e", "#ffb83a", "#fff0b0"}};
    private static final String[] SMOKE = {"#5a4a3a", "#6a7a5a", "#c8e0f0", "#6a4a7a", "#3a3434"};

    private static String hex(int argb) {
        return String.format("#%06x", argb & 0xFFFFFF);
    }

    private static double sq(double v) {
        return v * v;
    }

    // ================================================================ drawing

    /**
     * Draw the map: floor, walls, water, doors, props, towers and portal.
     * Call it first in paintComponent, before the player and monsters.
     *
     * @param camX left edge of the screen in map pixels (for example player.x - screenWidth / 2)
     * @param camY top edge of the screen in map pixels
     */
    public void draw(Graphics2D g, double camX, double camY, int viewW, int viewH) {
        R.draw(g, camX / s, camY / s, s, viewW, viewH, time);
    }

    /** Darkness, torch light and the fog over rooms not discovered yet. Call it after the player and monsters. */
    public void drawOverlay(Graphics2D g, double camX, double camY, int viewW, int viewH) {
        if (darkness) {
            R.overlay(g, camX / s, camY / s, s, viewW, viewH, px, py, time);
        }
    }

    /** A small map of the rooms found so far, drawn in the rectangle (x, y, w, h) of the screen. */
    public void drawMinimap(Graphics2D g, int x, int y, int w, int h) {
        R.minimap(g, x, y, w, h, px, py);
    }

    /** Draw at any zoom (zoom 1 = normal size). Used by the preview's whole-map view. */
    void drawZoomed(Graphics2D g, double camX, double camY, double zoom, int viewW, int viewH, boolean overlay) {
        R.draw(g, camX / s, camY / s, s * zoom, viewW, viewH, time);
        if (overlay && darkness) {
            R.overlay(g, camX / s, camY / s, s * zoom, viewW, viewH, px, py, time);
        }
    }

    Level level() {
        return L;
    }
}
