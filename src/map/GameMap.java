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
    /**
     * Level 5 boss room: now a single phase (only Valentine is spawned; the 4 weakened bosses of levels 1-4
     * are summoned by PlayState when Valentine drops below 50% HP).
     */
    public static final int FINAL_BOSS_PHASES = 1;
    /** The signs of {@link #drawStatusIcon}: a spinning swirl with stars (stunned), lightning round the body, a purple drop (poisoned). */
    public static final int ICON_DIZZY = 0, ICON_SHOCK = 1, ICON_POISON = 2;

    private static final double T = Level.T;
    private static final String[] TYPE_VN = {"lobby", "Sảnh", "small", "Phòng nhỏ", "medium", "Phòng vừa", "large", "Phòng lớn",
        "boss", "Phòng boss", "event", "Phòng Event", "shop", "Cửa hàng"};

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
    /** camera shake strength (web shake): explosions, cannon shots, slamming doors, the level 5 roar */
    private double shake;
    private double px, py;
    private boolean autoClear = true, noclip, darkness = true, tutorialMode;
    boolean noFog;
    private double hazardCd, poisonCd, slowCd, lavaT;
    private final List<Fx> fx = new ArrayList<>();
    private final List<Bit> bits = new ArrayList<>();
    private final List<Hot> lava = new ArrayList<>();
    /** what TNT barrels do when they go off: one kind of surprise per level */
    private BarrelFx bfx;
    /** loose things on the floor that can be kicked and shot about: sweets, bones, books */
    private Loose loose = new Loose();
    /** how fast the player moves (map units a second), measured from one update to the next */
    private double pvx, pvy;
    /** the last few bullet positions {x, y, time, dx, dy}: this is how the map learns which way each bullet flies */
    private final double[][] trk = new double[40][];
    /** the direction of the blow that is being dealt right now (a unit vector; 0, 0 = from all sides) */
    private double blowX, blowY;
    /** seconds left of each sign over the player (ICON_...), and the stun that follows when the lightning lets go */
    private final double[] icon = new double[3];
    private double shockStun;
    private String shockSrc;
    private boolean statusIcons = true;
    /** sounds: on/off, loudness, when each one last played; sndLog (when not null) records them for the demo videos */
    private boolean soundOn = true;
    private double soundVol = .8;
    private final java.util.HashMap<String, Double> sndT = new java.util.HashMap<>();
    List<Object[]> sndLog;
    private double[] gateTg, gateFl;
    private boolean[] towerCloud;
    private double playerH = -1;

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

    /** Chuyển nhanh đến một màn chơi (0..4) và kích hoạt hook đổi màn. */
    public void jumpToLevel(int level) {
        if (level < 0 || level >= LEVELS) return;
        loadLevel(level);
        msg("Chuyển nhanh đến Màn " + (level + 1) + ": " + getLevelName());
        hooks.onLevelChange(level);
    }

    /** Advances immediately to the next level (used by Boss Portal and Event Portal). */
    public boolean advanceToNextLevel() {
        if (li >= LEVELS - 1) return false;
        loadLevel(li + 1);
        msg("Màn " + (li + 1) + ": " + L.th.name);
        hooks.onLevelChange(li);
        return true;
    }

    /** Load level 0..4 with a given seed. The player should then be moved to {@link #getSpawnX()}, {@link #getSpawnY()}. */
    public void loadLevel(int level, long seed) {
        if (level < 0 || level >= LEVELS) {
            throw new IllegalArgumentException("level must be 0.." + (LEVELS - 1));
        }
        this.tutorialMode = false;
        this.li = level;
        this.seed = seed;
        L = LevelGen.generate(level, seed + level * 7919L);
        initLoadedLevel();
    }

    /** Loads the fixed Grassland Village Tutorial level (4 linear rooms). */
    public void loadTutorialLevel() {
        this.tutorialMode = true;
        this.li = 0;
        this.seed = 2026L;
        L = LevelGen.generateTutorial();
        initLoadedLevel();
    }

    public boolean isTutorial() {
        return tutorialMode;
    }

    private void initLoadedLevel() {
        R = new MapRenderer(L, this);
        bfx = new BarrelFx(L, this);
        grid = null;
        fx.clear();
        bits.clear();
        lava.clear();
        loose = new Loose();
        for (Prop p : new ArrayList<>(L.props)) { // books on the floor are loose things: they slide when kicked or shot
            if (p.kind.equals("book")) {
                L.props.remove(p);
                loose.add(Loose.BOOK, p.v, p.x, p.y, 0, 0).vz = 0;
            }
        }
        java.util.Arrays.fill(trk, null);
        pvx = pvy = blowX = blowY = 0;
        icon[0] = icon[1] = icon[2] = shockStun = 0;
        gateTg = new double[R.gates.list.size()];
        gateFl = new double[R.gates.list.size()];
        towerCloud = new boolean[L.towers.size()];
        sndT.clear();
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

    /** the fog of the map is shown (darkness on and fog on) */
    boolean fogOn() {
        return darkness && !noFog;
    }

    /**
     * The map draws its own signs over the player (dizzy swirl, lightning, purple drop) at the start of
     * {@link #drawOverlay}. Turn this off if the character team draws them itself. Default on.
     */
    public void setStatusIcons(boolean on) {
        statusIcons = on;
    }

    /** How tall the player's picture is, in pixels (the signs float just above it). Default: one tile. */
    public void setPlayerHeight(double pixels) {
        playerH = pixels;
    }

    /** Seconds left of one of the map's signs over the player (ICON_DIZZY, ICON_SHOCK, ICON_POISON); 0 = not shown. */
    public double getPlayerStatus(int icon) {
        return icon >= 0 && icon < this.icon.length ? this.icon[icon] : 0;
    }

    /**
     * Draw one of the map's signs over a character (for the monster team: after a {@link MapHooks#stunMonstersInRadius}
     * call, or over a poisoned monster). Call it after drawing the character, with the same camera as {@link #draw}.
     *
     * @param icon    ICON_DIZZY, ICON_SHOCK or ICON_POISON
     * @param centerX the character's centre, in pixels
     * @param height  the character's height in pixels (the sign floats just above the head)
     * @param id      any number that differs from one character to the next, so their signs do not move in step
     */
    public void drawStatusIcon(Graphics2D g, double camX, double camY, int icon, double centerX, double centerY, double height, int id) {
        R.begin(g, camX / s, camY / s, s, 0, 0);
        Status.draw(R, icon, centerX / s, centerY / s, height / s, time, id);
    }

    /**
     * The map's own sounds (doors, bullets striking things, breaking props, every barrel, the Count's laser, stuns...),
     * made in code, louder the nearer they are to the player. Default on. Without a sound device the map stays silent.
     */
    public void setSoundEnabled(boolean on) {
        soundOn = on;
    }

    public boolean isSoundEnabled() {
        return soundOn;
    }

    /** Loudness of the map's sounds, 0..1 (default 0.8). */
    public void setSoundVolume(double v) {
        soundVol = Util.clamp(v, 0, 1);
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

    /**
     * Camera shake, like the web demo: add these to camX / camY before drawing (pixels; 0 when nothing shakes).
     * It shakes when a TNT barrel or cannonball blows up, a cannon fires, a door slams near the player, and when the
     * level 5 boss roars. Only the game's camera can shake, so the map just says by how much.
     */
    public double getShakeX() {
        return shake > 0 ? (rnd.nextDouble() - .5) * shake * 14 * s : 0;
    }

    public double getShakeY() {
        return shake > 0 ? (rnd.nextDouble() - .5) * shake * 14 * s : 0;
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

    /** The room being fought right now (its monsters should be alive and its doors are sealed), or null. */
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

    public double[] getPortalWorldPosition() {
        return L.portal != null ? new double[]{L.portal[0] * s, L.portal[1] * s} : null;
    }

    /** Activates the open portal when the player presses interact near it. */
    public boolean interactPortal() {
        if (L.portal == null) {
            return false;
        }
        if (tutorialMode) {
            L.portal = null;
            hooks.onGameFinished();
            return true;
        }
        if (li < LEVELS - 1) {
            return advanceToNextLevel();
        }
        L.portal = null;
        hooks.onGameFinished();
        return true;
    }

    /** For level 5's boss: how many phases are already done (0..FINAL_BOSS_PHASES-1). It is the index of the boss to spawn. */
    public int getBossPhase() {
        Room b = boss();
        return b == null ? 0 : b.phase;
    }

    // ================================================================ collision

    /** True if a circle of this radius at (x, y) touches no wall, water, closed door, solid prop or tower. */
    public boolean canStand(double x, double y, double radius) {
        return !hits(x / s, y / s, radius / s, true);
    }

    /** True if a dash or fast skill can pass this position (ignoring props; stopped only by walls, closed doors, pits and void). */
    public boolean canDash(double x, double y, double radius) {
        return !hits(x / s, y / s, radius / s, false);
    }

    /** True if the straight line from (x1, y1) to (x2, y2) is unobstructed by walls or closed doors. */
    public boolean hasLineOfSight(double x1, double y1, double x2, double y2) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double dist = Math.hypot(dx, dy);
        if (dist <= 4.0) return true;
        int steps = Math.max(2, (int) Math.ceil(dist / 8.0));
        for (int i = 1; i < steps; i++) {
            double t = i / (double) steps;
            double sx = x1 + dx * t;
            double sy = y1 + dy * t;
            if (hits(sx / s, sy / s, 2.0 / s, false)) {
                return false;
            }
        }
        return true;
    }

    /** True if this tile can be walked on right now (floor and not a closed door). Props are not counted. */
    public boolean isWalkableTile(int col, int row) {
        return !L.blocked(col, row);
    }

    /**
     * Move a round body by (dx, dy) with wall sliding, corner assist and fine sub-stepping.
     * Returns the new {x, y}.
     */
    public double[] move(double x, double y, double dx, double dy, double radius) {
        if (Math.abs(dx) < 1e-6 && Math.abs(dy) < 1e-6) {
            return new double[]{x, y};
        }
        double mx = x / s, my = y / s, mr = radius / s, ddx = dx / s, ddy = dy / s;
        double dist = Math.hypot(ddx, ddy);
        double maxStep = 2.0; // fine step size in map units (~3 game pixels)
        int n = (int) Math.ceil(dist / maxStep);
        if (n < 1) {
            n = 1;
        } else if (n > 32) {
            n = 32;
        }
        double sx = ddx / n, sy = ddy / n;
        for (int i = 0; i < n; i++) {
            // Fast path: unobstructed movement
            if (!hits(mx + sx, my + sy, mr, true)) {
                mx += sx;
                my += sy;
                continue;
            }

            // Evaluate sliding: X-first vs Y-first
            double fx1 = sweep(mx, my, sx, 0, mr);
            double x1 = mx + sx * fx1;
            double fy1 = sweep(x1, my, 0, sy, mr);
            double y1 = my + sy * fy1;
            double d1 = (x1 - mx) * (x1 - mx) + (y1 - my) * (y1 - my);

            double fy2 = sweep(mx, my, 0, sy, mr);
            double y2 = my + sy * fy2;
            double fx2 = sweep(mx, y2, sx, 0, mr);
            double x2 = mx + sx * fx2;
            double d2 = (x2 - mx) * (x2 - mx) + (y2 - my) * (y2 - my);

            double bestX = (d1 >= d2) ? x1 : x2;
            double bestY = (d1 >= d2) ? y1 : y2;
            double bestFracX = (d1 >= d2) ? fx1 : fx2;
            double bestFracY = (d1 >= d2) ? fy1 : fy2;

            // Corner assist: if moving predominantly on one axis and blocked by a corner,
            // check if a small perpendicular nudge clears the corner.
            double maxNudge = mr * 0.75;
            boolean nudged = false;

            if (Math.abs(sx) > 1e-4 && bestFracX < 0.6 && Math.abs(sy) <= Math.abs(sx) * 0.6) {
                // Moving horizontally, blocked in X
                int sign = 0;
                double nudgeDist = 0;
                for (double d = 1.0; d <= maxNudge; d += 1.0) {
                    boolean upClear = !hits(mx, my - d, mr, true) && sweep(mx, my - d, sx, 0, mr) > 0.7;
                    boolean downClear = !hits(mx, my + d, mr, true) && sweep(mx, my + d, sx, 0, mr) > 0.7;
                    if (upClear && downClear) {
                        sign = (sy < -1e-4) ? -1 : (sy > 1e-4 ? 1 : 1);
                        nudgeDist = d;
                        break;
                    } else if (upClear) {
                        sign = -1;
                        nudgeDist = d;
                        break;
                    } else if (downClear) {
                        sign = 1;
                        nudgeDist = d;
                        break;
                    }
                }
                if (sign != 0) {
                    double stepNudge = Math.min(Math.abs(sx) * 0.8, nudgeDist) * sign;
                    if (!hits(mx, my + stepNudge, mr, true)) {
                        my += stepNudge;
                        double extraX = sweep(mx, my, sx, 0, mr);
                        mx += sx * extraX;
                        nudged = true;
                    }
                }
            } else if (Math.abs(sy) > 1e-4 && bestFracY < 0.6 && Math.abs(sx) <= Math.abs(sy) * 0.6) {
                // Moving vertically, blocked in Y
                int sign = 0;
                double nudgeDist = 0;
                for (double d = 1.0; d <= maxNudge; d += 1.0) {
                    boolean leftClear = !hits(mx - d, my, mr, true) && sweep(mx - d, my, 0, sy, mr) > 0.7;
                    boolean rightClear = !hits(mx + d, my, mr, true) && sweep(mx + d, my, 0, sy, mr) > 0.7;
                    if (leftClear && rightClear) {
                        sign = (sx < -1e-4) ? -1 : (sx > 1e-4 ? 1 : 1);
                        nudgeDist = d;
                        break;
                    } else if (leftClear) {
                        sign = -1;
                        nudgeDist = d;
                        break;
                    } else if (rightClear) {
                        sign = 1;
                        nudgeDist = d;
                        break;
                    }
                }
                if (sign != 0) {
                    double stepNudge = Math.min(Math.abs(sy) * 0.8, nudgeDist) * sign;
                    if (!hits(mx + stepNudge, my, mr, true)) {
                        mx += stepNudge;
                        double extraY = sweep(mx, my, 0, sy, mr);
                        my += sy * extraY;
                        nudged = true;
                    }
                }
            }

            if (!nudged) {
                // Check tangential deflection for round props or corners if standard sliding made little progress
                double bestDist = Math.hypot(bestX - mx, bestY - my);
                if (bestDist < Math.hypot(sx, sy) * 0.3) {
                    double[] contact = closestObstacle(mx, my, mr);
                    if (contact != null) {
                        double nx = mx - contact[0], ny = my - contact[1];
                        double nLen = Math.hypot(nx, ny);
                        if (nLen > 1e-4) {
                            nx /= nLen;
                            ny /= nLen;
                            double tx = -ny, ty = nx;
                            double dot = sx * tx + sy * ty;
                            double slideX = tx * dot, slideY = ty * dot;
                            double fTang = sweep(mx, my, slideX, slideY, mr);
                            double dTang = (slideX * fTang) * (slideX * fTang) + (slideY * fTang) * (slideY * fTang);
                            if (dTang > Math.max(d1, d2)) {
                                bestX = mx + slideX * fTang;
                                bestY = my + slideY * fTang;
                            }
                        }
                    }
                }
                mx = bestX;
                my = bestY;
            }
        }
        return new double[]{mx * s, my * s};
    }

    private double sweep(double x, double y, double dx, double dy, double r) {
        if (Math.abs(dx) < 1e-6 && Math.abs(dy) < 1e-6) {
            return 0.0;
        }
        if (!hits(x + dx, y + dy, r, true)) {
            return 1.0;
        }
        double low = 0.0;
        double high = 1.0;
        for (int iter = 0; iter < 5; iter++) {
            double mid = (low + high) * 0.5;
            if (!hits(x + dx * mid, y + dy * mid, r, true)) {
                low = mid;
            } else {
                high = mid;
            }
        }
        return low;
    }

    private double[] closestObstacle(double x, double y, double r) {
        double minD2 = Double.POSITIVE_INFINITY;
        double bestCx = x, bestCy = y;
        int x0 = (int) Math.floor((x - r) / T), x1 = (int) Math.floor((x + r) / T);
        int y0 = (int) Math.floor((y - r) / T), y1 = (int) Math.floor((y + r) / T);
        for (int ty = y0; ty <= y1; ty++) {
            for (int tx = x0; tx <= x1; tx++) {
                if (L.blocked(tx, ty)) {
                    double cx = Util.clamp(x, tx * T, tx * T + T), cy = Util.clamp(y, ty * T, ty * T + T);
                    double d2 = (x - cx) * (x - cx) + (y - cy) * (y - cy);
                    if (d2 < minD2) {
                        minD2 = d2;
                        bestCx = cx;
                        bestCy = cy;
                    }
                }
            }
        }
        List<Prop>[] grid = blockGrid();
        for (int ty = Math.max(0, y0); ty <= Math.min(L.H - 1, y1); ty++) {
            for (int tx = Math.max(0, x0); tx <= Math.min(L.W - 1, x1); tx++) {
                List<Prop> cell = grid[ty * L.W + tx];
                if (cell == null) {
                    continue;
                }
                for (Prop p : cell) {
                    double d = Math.hypot(x - p.x, y - p.y);
                    if (d < 1e-4) {
                        continue;
                    }
                    double cx = p.x + (x - p.x) / d * p.r;
                    double cy = p.y + (y - p.y) / d * p.r;
                    double d2 = (x - cx) * (x - cx) + (y - cy) * (y - cy);
                    if (d2 < minD2) {
                        minD2 = d2;
                        bestCx = cx;
                        bestCy = cy;
                    }
                }
            }
        }
        for (Level.Tower t : L.towers) {
            double d = Math.hypot(x - t.x, y - t.y);
            if (d < 1e-4) {
                continue;
            }
            double cx = t.x + (x - t.x) / d * t.r;
            double cy = t.y + (y - t.y) / d * t.r;
            double d2 = (x - cx) * (x - cx) + (y - cy) * (y - cy);
            if (d2 < minD2) {
                minD2 = d2;
                bestCx = cx;
                bestCy = cy;
            }
        }
        if (minD2 < r * r * 1.5) {
            return new double[]{bestCx, bestCy};
        }
        return null;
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
        return bulletWall(tx, ty) || doorStops(mx, my);
    }

    /**
     * Call this for a bullet at every step of its flight (steps of at most about 8 pixels). Returns true if the
     * bullet hit something and should be removed. Pots, crates, barrels, towers... take the damage and may break.
     * Shoot-through obstacles (fences, thorn bushes, vines) let bullets pass. Level 4 bookshelves stop bullets:
     * half never change, a quarter break after several shots, a quarter throw their books out.
     *
     * <p>The doors between rooms and corridors stop every bullet, open or not: nobody shoots from a corridor into a
     * room or back. (Only while the player stands right under a door do bullets pass that one door.) Loose things on
     * the floor (sweets, bone pieces, books, rubble) are swept along the bullet's path and do not stop it.</p>
     */
    public boolean hitByBullet(double x, double y, int damage) {
        double mx = x / s, my = y / s;
        double[] d = bulletDir(mx, my);
        return bulletAt(mx, my, damage, d[3], d[4], d);
    }

    /**
     * The same, for callers that know which way the bullet flies (dirX, dirY: any length). Loose things then fly off
     * exactly along the bullet's path; without it the map works the direction out from the bullet's last positions.
     */
    public boolean hitByBullet(double x, double y, int damage, double dirX, double dirY) {
        double n = Math.hypot(dirX, dirY);
        return bulletAt(x / s, y / s, damage, n > 1e-9 ? dirX / n : 0, n > 1e-9 ? dirY / n : 0, null);
    }

    /** which way the bullet at this map point flies: finds its last position among the bullets seen a moment ago */
    private double[] bulletDir(double mx, double my) {
        int best = -1, old = 0;
        double bd = 24 * 24;
        for (int i = 0; i < trk.length; i++) {
            double[] t = trk[i];
            if (t == null || time - t[2] > .12) {
                old = i;
                trk[i] = null;
                continue;
            }
            if (trk[old] != null && t[2] < trk[old][2]) {
                old = i;
            }
            double q = sq(t[0] - mx) + sq(t[1] - my);
            if (q < bd) {
                bd = q;
                best = i;
            }
        }
        if (best < 0) {
            return trk[old] = new double[]{mx, my, time, 0, 0};
        }
        double[] t = trk[best];
        double dx = mx - t[0], dy = my - t[1], n = Math.hypot(dx, dy);
        if (n > .8) {
            t[3] = dx / n;
            t[4] = dy / n;
            t[0] = mx;
            t[1] = my;
        }
        t[2] = time;
        return t;
    }

    /** true if this map point lies on the slab line of a door the player is not standing under */
    private boolean doorStops(double mx, double my) {
        Gates.Gate g = R.gates.at(mx, my);
        return g != null && (g.r.isLocked() || R.gates.at(px, py) != g);
    }

    private boolean bulletAt(double mx, double my, int damage, double dx, double dy, double[] track) {
        boolean hit = bulletHits(mx, my, damage, dx, dy);
        if (hit && track != null) {
            track[2] = -9; // this bullet is gone
        }
        blowX = blowY = 0;
        return hit;
    }

    private boolean bulletHits(double mx, double my, int damage, double dx, double dy) {
        int tx = (int) Math.floor(mx / T), ty = (int) Math.floor(my / T);
        blowX = dx;
        blowY = dy;
        if (bulletWall(tx, ty)) {
            if (L.tileAt(tx, ty) == Level.WALL && !L.inner(tx, ty)) {
                WallDeco.Trophy t = R.wd.hit(mx, my); // a trophy on the wall swings, and hangs crooked after 3 hits
                if (t != null) {
                    burst(t.x + (rnd.nextDouble() * 16 - 8), t.y + (rnd.nextDouble() * 14 - 6), R.wd.hitCols(t), 4, 90, .4);
                    snd("clank", t.x, t.y);
                }
            }
            spark(mx, my);
            snd("hit_wall", mx, my);
            return true;
        }
        if (doorStops(mx, my)) { // the door between a room and a corridor: nothing is shot through it
            spark(mx, my);
            burst(mx, my, new String[]{Gates.GST[li][0], Gates.GST[li][1]}, 2, 70, .3);
            snd("hit_door", mx, my);
            return true;
        }
        if (L.inner(tx, ty)) {
            R.amb.reefHit(tx, ty, mx, my); // level 2 hedges drop leaves, level 3 reefs let out a critter
            R.shelves.hit(tx, ty, mx, my, damage); // level 4 bookshelves: some crack and break, some throw books out
            spark(mx, my);
            snd(li == 3 ? "hit_wood" : li == 1 ? "hit_leaf" : li == 2 ? "hit_stone" : "hit_stone", mx, my);
            if (li == 1 || li == 2) {
                snd(li == 1 ? "rustle" : "bubbles", mx, my);
            }
        }
        sweep(mx, my, dx, dy);
        for (Prop p : new ArrayList<>(L.props)) {
            if (sq(mx - p.x) + sq(my - p.y) < sq(p.r + 3)) {
                if (p.thru) {
                    if (lead(p).shake <= 0 && "leaf".equals(p.d.mat)) {
                        snd("rustle", mx, my);
                    }
                    lead(p).shake = Math.max(lead(p).shake, .15);
                    continue;
                }
                if (p.heavy != null) {
                    poke(p);
                } else {
                    damageProp(p, damage);
                }
                if (L.props.contains(p)) {
                    snd("hit_" + p.d.mat, mx, my);
                }
                spark(mx, my);
            }
        }
        for (Level.Tower t : new ArrayList<>(L.towers)) {
            if (sq(mx - t.x) + sq(my - t.y) < sq(t.r + 3)) {
                damageTower(t, damage);
                spark(mx, my);
                snd("hit_stone", mx, my);
            }
        }
        if (R.amb.bullet(mx, my)) { // level 3 crabs flip over (and stop the bullet); level 2 frogs and crocodiles hide
            snd(li == 2 ? "crab" : "frog", mx, my);
            spark(mx, my);
        }
        return false;
    }

    /** Melee swing or weapon explosion: damage every breakable prop and tower inside this circle. */
    public void damageArea(double x, double y, double radius, int damage) {
        double mx = x / s, my = y / s, mr = radius / s;
        R.amb.blast(mx, my, mr);
        R.shelves.blast(mx, my, mr, damage);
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

    /** A weapon hitbox in game pixels; keeps map cover independent from combat classes. */
    @FunctionalInterface
    public interface DamageArea {
        boolean intersects(double x, double y, double radius);
    }

    /** Apply a melee hitbox to breakable props and towers without approximating it by a circle. */
    public void damageArea(DamageArea area, int damage) {
        if (damage <= 0) {
            return;
        }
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

    /** a bullet passes this map point: the loose things lying near its path fly off along it */
    private void sweep(double mx, double my, double dx, double dy) {
        loose.bullet(mx, my, dx, dy);
        for (Bit d : bits) {
            if (d.temp || sq(d.x - mx) + sq(d.y - my) > 8 * 8 || Math.abs(d.vx) + Math.abs(d.vy) > 60) {
                continue;
            }
            double a = dx == 0 && dy == 0 ? Math.atan2(d.y - my, d.x - mx) + (rnd.nextDouble() - .5) : Math.atan2(dy, dx) + (rnd.nextDouble() - .5) * 1.6;
            double v = 140 + rnd.nextDouble() * 160;
            d.vx = Math.cos(a) * v;
            d.vy = Math.sin(a) * v;
            looseSndAt(0, d.x, d.y);
        }
        looseSounds();
    }

    /** the rattle of loose things that were just moved (not more than a few times a second) */
    private void looseSounds() {
        for (int k = 1; k < loose.moved.length; k++) {
            if (loose.moved[k] > 0) {
                looseSndAt(k, loose.movedX, loose.movedY);
                loose.moved[k] = 0;
            }
        }
    }

    private final double[] looseT = new double[4];

    private void looseSndAt(int kind, double x, double y) {
        if (time - looseT[kind] < .09) {
            return;
        }
        looseT[kind] = time;
        snd(kind == Loose.CANDY ? "candy" : kind == Loose.BONE ? "bones" : kind == Loose.BOOK ? "book" : "debris", x, y);
    }

    private boolean bulletWall(int tx, int ty) {
        int t = L.tileAt(tx, ty);
        if (t == Level.VOID) return true;
        if (t == Level.WALL) {
            return !L.inner(tx, ty); // Outer walls stop bullets; mid-room obstacles/inner walls do not
        }
        return false;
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
        if (ld.kind.equals("shelf")) { // level 4 wall shelves: the overstuffed ones throw books out
            R.shelves.propHit(ld);
            ld.shake = .2;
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
        if (p.kind.equals("shelf")) {
            R.shelves.propHit(p);
        }
        if (p.hp > 0) {
            return;
        }
        L.props.remove(p);
        grid = null;
        String[] deb = p.kind.equals("xbarrel") ? new String[]{Sprites.XBB[li][0], Sprites.XBB[li][1], Sprites.XBB[li][5]} : p.d.deb;
        boolean stone = "stone".equals(p.d.mat);
        boolean bone = p.kind.equals("bonepile");
        if (deb.length > 0) {
            burst(p.x, p.y, deb, bone ? 4 : stone ? 18 : 5 + rnd.nextInt(5), stone ? 220 : 170, 0);
        }
        if (p.kind.equals("pumpkin") || p.kind.equals("pumpkinS")) { // the sweets inside spill out over the floor
            loose.scatter(Loose.CANDY, p.kind.equals("pumpkin") ? 9 + rnd.nextInt(4) : 5 + rnd.nextInt(3), p.x, p.y, blowX, blowY, 150);
            snd("candy", p.x, p.y);
        }
        if (bone) { // the pile falls apart: the skull, the long bones, ribs and bits
            loose.add(Loose.BONE, 0, p.x, p.y - 2, blowX * 120 + (rnd.nextDouble() - .5) * 120, blowY * 120 + (rnd.nextDouble() - .5) * 120);
            for (int i = 0; i < 6 + rnd.nextInt(3); i++) {
                double a = rnd.nextDouble() * 6.283, v = 60 + rnd.nextDouble() * 110;
                loose.add(Loose.BONE, 1 + rnd.nextInt(Loose.KINDS[Loose.BONE] - 1), p.x + Math.cos(a) * 4, p.y + Math.sin(a) * 3, Math.cos(a) * v + blowX * 110, Math.sin(a) * v + blowY * 110);
            }
        }
        snd("break_" + p.d.mat, p.x, p.y);
        if (p.kind.equals("shelf")) {
            burst(p.x, p.y + 4, new String[]{"#8a2a2a", "#2a4a7a", "#c9a55a", "#3D6B35", "#6a3a7a", "#a86a2a"}, 6 + rnd.nextInt(4), 200, 0);
            R.shelves.propBroken(p);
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

    /** the map's own clock (seconds) */
    double timeMap() {
        return time;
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

    void addShake(double v) {
        shake = Math.max(shake, v);
    }

    /** level 4: a book that fell out of a shelf comes to rest as a real floor book (false if the spot is taken) */
    boolean addFloorBook(double x, double y, int v) {
        if (L.tileAt((int) Math.floor(x / T), (int) Math.floor(y / T)) != Level.FLOOR) {
            return false;
        }
        loose.add(Loose.BOOK, v, x, y, 0, 0).vz = 0;
        snd("book", x, y);
        return true;
    }

    /** a sound of the map at this map point: louder the nearer it is to the player, silent beyond about 15 tiles */
    void snd(String id, double x, double y) {
        if (!soundOn || soundVol <= 0) {
            return;
        }
        double d = Math.hypot(x - px, y - py), v = soundVol * Math.pow(Math.max(0, 1 - d / 480), 1.4);
        if (v < .02) {
            return;
        }
        Double last = sndT.get(id);
        if (last != null && time - last < .045 && time >= last) {
            return; // the same sound twice in the same instant only sounds louder
        }
        sndT.put(id, time);
        if (sndLog != null) {
            sndLog.add(new Object[]{time, id, v});
            return;
        }
        Sfx.play(id, v);
    }

    /** level 4: an old bookshelf came down at this map point */
    void shelfBroken(double x, double y) {
        addShake(.22);
        snd("shelf_crash", x, y);
        hooks.onPropBreak("bookshelf", x * s, y * s);
    }

    void msgMap(String t) {
        msg(t);
    }

    void cannonHitsPlayer() {
        if (!noclip) {
            hooks.damagePlayer(1, "cannonball");
        }
    }

    /** a small map blast (cannonball): monsters take 1, fragile props nearby break, others shake */
    void mapBlast(double x, double y, double r, Prop src) {
        snd("pop", x, y);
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
            snd("break_stone", t.x, t.y);
            burst(t.x, t.y, new String[]{"#453d52", "#8A3FC7", "#B65BD9"}, 14, 200, 0);
            msg("Đã phá tháp độc");
        }
    }

    /**
     * A TNT barrel went off. What it does depends on its kind ({@link BarrelFx#variant}, shown on its lid):
     * a plain blast with a shock wave that pushes the player back, or the level's own surprise without a shock wave.
     * Either way other barrels inside the reach of the effect go off too.
     */
    private void barrelBreak(Prop p) {
        double x = p.x, y = p.y;
        int v = BarrelFx.variant(li, p);
        if (!BarrelFx.shock(v)) { // the barrel only bursts open; what comes out of it does the rest
            snd("pop", x, y);
            snd(v == BarrelFx.PUMPKIN ? "pumpkin_hop" : v == BarrelFx.FLOWER ? "chomp" : v == BarrelFx.VINES ? "creepers" : v == BarrelFx.KRAKEN ? "splash" : v == BarrelFx.POTIONS ? "break_glass" : "pop", x, y);
            R.xb.boomMini(x, y, time, li, .5, true);
            hooks.onExplosion(x * s, y * s, 34 * s, "barrel");
            addShake(.2);
            blastProps(p, x, y, 34, 1);
            loose.blast(x, y, 56);
            bfx.start(v, x, y);
            return;
        }
        R.amb.blast(x, y, 64);
        snd("boom", x, y);
        if (li == 0 || li == 3 || li == 4) {
            snd(li == 0 ? "bats" : li == 3 ? "hiss" : "lava", x, y);
        }
        R.xb.boom(x, y, time); // the explosion in the level's own style (web xbBoom) and the scar it leaves
        R.shelves.blast(x, y, 64, 4);
        hooks.onExplosion(x * s, y * s, 64 * s, "barrel");
        addShake(li == 4 ? .55 : .46);
        if (!noclip) {
            double dx = px - x, dy = py - y, d = Math.hypot(dx, dy);
            if (d < 48 + 10) {
                hooks.damagePlayer(1, "barrel");
            }
            if (d < 120) { // the shock wave throws the player back a little, away from the barrel
                double k = 26 * (1 - d / 120) + 8;
                if (d < 1) {
                    dx = 0;
                    dy = d = 1;
                }
                hooks.pushPlayer(dx / d * k * s, dy / d * k * s, "barrel");
                if (li == 3) { // level 4: the shock wave is toxic
                    poison("barrelShock");
                }
            }
        }
        hooks.damageMonstersInRadius(x * s, y * s, 48 * s, 2, "barrel");
        blastProps(p, x, y, 64, 3);
        for (Level.Tower t : new ArrayList<>(L.towers)) {
            if (Math.hypot(t.x - x, t.y - y) < 64 + t.r) {
                damageTower(t, 1);
            }
        }
        loose.blast(x, y, 128);
        for (Bit d : bits) { // push loose pieces away
            double dx = d.x - x, dy = d.y - y, dd = Math.hypot(dx, dy);
            if (dd < 128) {
                double a = Math.atan2(dy, dx) + (rnd.nextDouble() - .5) * 1.2, vv = 440 * (1 - dd / 128) * .7 + 40;
                d.vx = Math.cos(a) * vv;
                d.vy = Math.sin(a) * vv;
            }
        }
        if (li == 3) { // toxic puddle, and drops of poison flying out of it
            Fx f = addFx("pzone", x, y, 3.6);
            f.r = 50;
            R.cur.toxicSpray(x, y);
        }
        bfx.start(v, x, y); // level 5: the eruption
        if (li == 0) { // level 1: after the bats, the Count himself
            bfx.dracula(x, y);
        }
    }

    // ---- stuns and the signs over the player

    void stunPlayerMap(double seconds, String src) {
        if (noclip) {
            return;
        }
        icon[ICON_DIZZY] = Math.max(icon[ICON_DIZZY], seconds);
        hooks.stunPlayer(seconds, src);
        snd("stun", px, py);
    }

    /** lightning jumps round the player for a moment; when it lets go the stun begins */
    void shockPlayerMap(double seconds, String src) {
        if (noclip) {
            return;
        }
        icon[ICON_SHOCK] = .35;
        shockStun = seconds;
        shockSrc = src;
        snd("zap", px, py);
    }

    void stunMonstersMap(double x, double y, double r, double seconds, String src) {
        hooks.stunMonstersInRadius(x * s, y * s, r * s, seconds, src);
    }

    void stunMonstersLine(double x0, double y0, double x1, double y1, double hw, double seconds, String src) {
        double dx = x1 - x0, dy = y1 - y0, d = Math.max(1, Math.hypot(dx, dy));
        int n = Math.max(1, (int) Math.round(d / (hw * 2)));
        for (int i = 0; i <= n; i++) {
            hooks.stunMonstersInRadius((x0 + dx * i / n) * s, (y0 + dy * i / n) * s, hw * s, seconds, src);
        }
    }

    /** a thin beam from (x0, y0) to (x1, y1): true (and the player is hurt) if it passes over the player */
    boolean beamOnPlayer(double x0, double y0, double x1, double y1, double hw, int dmg, String src) {
        if (noclip || segDist(px, py, x0, y0, x1, y1) > hw + 5) {
            return false;
        }
        hooks.damagePlayer(dmg, src);
        return true;
    }

    /** props caught in a blast: other barrels go off a moment later (chain reaction), fragile things break, the rest shake */
    private void blastProps(Prop self, double x, double y, double r, double dmg) {
        for (Prop q : new ArrayList<>(L.props)) {
            if (q == self || !L.props.contains(q)) {
                continue;
            }
            double dd = Math.hypot(q.x - x, q.y - y);
            if (dd > r + q.r) {
                continue;
            }
            if (q.kind.equals("xbarrel")) {
                chain(q, .12 + dd / 64 * .18);
            } else if (!q.breakable()) {
                poke(q);
            } else if (dmg > 0) {
                blowX = dd < 1 ? 0 : (q.x - x) / dd;
                blowY = dd < 1 ? 0 : (q.y - y) / dd;
                damageProp(q, dmg);
                blowX = blowY = 0;
            }
        }
    }

    /** this barrel was caught by another blast: it goes off after a short delay */
    private void chain(Prop q, double delay) {
        for (Fx f : fx) {
            if (f.p == q && f.k.equals("chain")) {
                return;
            }
        }
        Fx c = addFx("chain", q.x, q.y, delay);
        c.p = q;
        q.hit = .25;
    }

    // ---- what the special barrels do to the world (BarrelFx)

    /**
     * A blow lands on the circle (x, y, r): the player and the monsters inside are hurt (through the hooks), barrels
     * inside go off, fragile props break. Returns true if the player was inside.
     */
    boolean strike(double x, double y, double r, int dmgPlayer, int dmgMon, String src) {
        R.amb.blast(x, y, r);
        loose.blast(x, y, r + 14);
        boolean in = !noclip && Math.hypot(px - x, py - y) < r + 6;
        if (in && dmgPlayer > 0) {
            hooks.damagePlayer(dmgPlayer, src);
        }
        if (dmgMon > 0) {
            hooks.damageMonstersInRadius(x * s, y * s, r * s, dmgMon, src);
            R.shelves.blast(x, y, r, 2);
        }
        blastProps(null, x, y, r, dmgMon > 0 ? 3 : 1);
        if (dmgMon > 0) {
            for (Level.Tower t : new ArrayList<>(L.towers)) {
                if (Math.hypot(t.x - x, t.y - y) < r + t.r) {
                    damageTower(t, 1);
                }
            }
        }
        return in;
    }

    /** the same along a strip from (x0, y0) to (x1, y1), hw wide on each side (a tentacle, a bolt of lightning) */
    boolean strikeLine(double x0, double y0, double x1, double y1, double hw, int dmgPlayer, int dmgMon, String src) {
        double dx = x1 - x0, dy = y1 - y0, d = Math.max(1, Math.hypot(dx, dy));
        boolean in = !noclip && segDist(px, py, x0, y0, x1, y1) < hw + 6;
        if (in && dmgPlayer > 0) {
            hooks.damagePlayer(dmgPlayer, src);
        }
        int n = Math.max(1, (int) Math.round(d / (hw * 2)));
        for (int i = 0; i <= n; i++) { // circles side by side, so no monster is hit twice
            double cx = x0 + dx * i / n, cy = y0 + dy * i / n;
            R.amb.blast(cx, cy, hw);
            if (dmgMon > 0) {
                hooks.damageMonstersInRadius(cx * s, cy * s, hw * s, dmgMon, src);
                R.shelves.blast(cx, cy, hw, 2);
            }
        }
        for (Prop q : new ArrayList<>(L.props)) {
            if (!L.props.contains(q)) {
                continue;
            }
            double dd = segDist(q.x, q.y, x0, y0, x1, y1);
            if (dd > hw + q.r) {
                continue;
            }
            if (q.kind.equals("xbarrel")) {
                chain(q, .1 + Math.hypot(q.x - x0, q.y - y0) / 64 * .1);
            } else if (!q.breakable()) {
                poke(q);
            } else {
                damageProp(q, 3);
            }
        }
        for (Level.Tower t : new ArrayList<>(L.towers)) {
            if (segDist(t.x, t.y, x0, y0, x1, y1) < hw + t.r) {
                damageTower(t, 1);
            }
        }
        return in;
    }

    private static double segDist(double x, double y, double x0, double y0, double x1, double y1) {
        double dx = x1 - x0, dy = y1 - y0, l2 = dx * dx + dy * dy, u = l2 < 1e-9 ? 0 : Util.clamp(((x - x0) * dx + (y - y0) * dy) / l2, 0, 1);
        return Math.hypot(x - x0 - dx * u, y - y0 - dy * u);
    }

    /** the player is slowed while inside this circle (thorny creepers, the flower's bite). True if the player is inside. */
    boolean slowTouch(double x, double y, double r, double seconds, String src) {
        if (noclip || Math.hypot(px - x, py - y) > r + 6) {
            return false;
        }
        if (slowCd <= 0 || seconds > 1.5) {
            slowCd = .5;
            hooks.slowPlayer(seconds, src);
        }
        return true;
    }

    /** the player is poisoned while standing in this puddle */
    void poisonTouch(double x, double y, double r, String src) {
        if (Math.hypot(px - x, (py - y) * 1.15) < r + 4) {
            poison(src);
        }
    }

    /** level 5: lava is about to land on this tile: it flickers red for warn seconds, then burns */
    void hotTile(int tx, int ty, double warn) {
        for (Hot v : lava) {
            if (v.tx == tx && v.ty == ty && !v.dead) {
                if (v.hot) {
                    v.t = Math.max(v.t, warn + 2.2);
                }
                return;
            }
        }
        lava.add(new Hot(tx, ty, false, warn));
    }

    // ================================================================ rooms

    /**
     * The monsters of the active room are all dead: open its doors. Item drops belong to the item team: use {@link MapHooks#onRoomCleared}.
     * The level 5 boss needs this {@link #FINAL_BOSS_PHASES} times (one call per boss phase).
     */
    public void clearRoom() {
        Room cr = getActiveRoom();
        if (cr == null) {
            return;
        }
        if (cr.isBoss() && li == 4 && cr.phase < FINAL_BOSS_PHASES - 1) {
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
            msg("Boss đã gục. Cổng sang màn mới đã xuất hiện");
        } else {
            L.cleared++;
            msg("Phòng đã dọn (" + L.cleared + "/" + L.normalCount + ")");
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

    /** Chinh giua phong (toa do the gioi, pixel): {x, y}. Dung de dat boss o giua phong boss. */
    public double[] getRoomCenter(Room room) {
        return new double[]{room.ccx * s, room.ccy * s};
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
        msg(r.isBoss() ? "PHÒNG BOSS! Chuẩn bị chiến đấu!" : typeVn(r.type));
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
        double ox = px, oy = py;
        px = playerX / s;
        py = playerY / s;
        boolean walked = dt > 0 && Math.hypot(px - ox, py - oy) < 40;
        pvx = walked ? (px - ox) / dt : 0;
        pvy = walked ? (py - oy) / dt : 0;
        boolean shocked = icon[ICON_SHOCK] > 0;
        for (int i = 0; i < icon.length; i++) {
            icon[i] = Math.max(0, icon[i] - dt);
        }
        if (shocked && icon[ICON_SHOCK] <= 0 && shockStun > 0) {
            stunPlayerMap(shockStun, shockSrc);
            shockStun = 0;
        }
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
        for (int i = 0; i < gateTg.length && i < R.gates.list.size(); i++) { // doors: the stone slides, the swords clash
            Gates.Gate g = R.gates.list.get(i);
            if (g.tg != gateTg[i]) {
                if (!(li == 4 && !Gates.side(g))) {
                    snd("door", g.cx, g.cy);
                }
                gateTg[i] = g.tg;
            }
            if (g.flash > gateFl[i] + .3) {
                snd("clang", g.cx, g.cy);
            }
            gateFl[i] = g.flash;
        }
        R.sight.update(dt, px, py);
        if (R.gates.slam) {
            addShake(R.gates.slamK);
        }
        shake = Math.max(0, shake - dt);
        R.xb.update(dt);
        R.wd.update(dt);
        R.decals.update(dt);
        R.amb.update(dt, px, py, time);
        R.cur.update(dt, px, py);
        R.eggs.update(dt, px, py);
        R.shelves.update(dt);
        bfx.update(dt);
        updateTowers(dt);
        if (li == 4) {
            updateLava(dt);
        }
        updateFx(dt);
        updateBits(dt);
        underfoot();
        loose.update(dt, L, px, py, noclip ? 0 : pvx, noclip ? 0 : pvy);
        looseSounds();
    }

    private void updateRooms(double dt) {
        int tx = (int) Math.floor(px / T), ty = (int) Math.floor(py / T);
        Room r = roomAtMap(px, py);
        if (r != null) {
            r.seen = r.known = true;
            boolean inside = tx >= r.x0 + 1 && tx <= r.x0 + r.w - 2 && ty >= r.y0 + 1 && ty <= r.y0 + r.h - 2;
            if (inside && "idle".equals(r.state) && !noclip) {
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
            int ti = L.towers.indexOf(t);
            if (ti >= 0 && ti < towerCloud.length) {
                if (t.st.equals("cloud") && !towerCloud[ti]) {
                    snd("hiss", t.x, t.y);
                }
                towerCloud[ti] = t.st.equals("cloud");
            }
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
                    snd("sizzle", v.tx * T + 16, v.ty * T + 16);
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
            int band = Math.min(active.phase, 2) * 2; // lava ring stops growing after phase 3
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
        if (icon[ICON_POISON] <= 0) {
            snd("poisoned", px, py);
        }
        icon[ICON_POISON] = 5; // the purple drop stays over the head for as long as the poison works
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
        for (Fx f : new ArrayList<>(fx)) {
            f.t += dt;
            switch (f.k) {
                case "smoke":
                    f.x += f.vx * dt;
                    f.y += f.vy * dt;
                    f.vx *= .95;
                    f.vy *= .95;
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
    }

    /** walking over a pile of bones knocks it apart, like a shot does */
    private void underfoot() {
        double sp = Math.hypot(pvx, pvy);
        if (noclip || sp < 20) {
            return;
        }
        Prop pile = null;
        for (Prop p : L.props) {
            if (p.kind.equals("bonepile") && sq(p.x - px) + sq(p.y - py) < sq(p.r + 3)) {
                pile = p;
                break;
            }
        }
        if (pile != null) {
            blowX = pvx / sp * .8;
            blowY = pvy / sp * .8;
            damageProp(pile, 99);
            blowX = blowY = 0;
        }
    }

    private void updateBits(double dt) {
        double sp = noclip ? 0 : Math.hypot(pvx, pvy);
        if (sp > 20) { // feet kick the rubble aside
            for (Bit d : bits) {
                if (d.temp || d.vx != 0 || d.vy != 0 || sq(d.x - px) + sq(d.y - py) > 10 * 10) {
                    continue;
                }
                double a = Math.atan2(pvy / sp * .7 + (d.y - py) * .05, pvx / sp * .7 + (d.x - px) * .05) + (rnd.nextDouble() - .5) * 1.1;
                double v = (70 + rnd.nextDouble() * 80) * Math.min(1.5, sp / 150);
                d.vx = Math.cos(a) * v;
                d.vy = Math.sin(a) * v;
                looseSndAt(0, d.x, d.y);
            }
        }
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
            int band = Math.min(active.phase, 2) * 2; // lava ring stops growing after phase 3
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
            }
        }
        bfx.drawUnder(r, time);
        for (Bit d : bits) {
            if (R.tileVisible((int) (d.x / T), (int) (d.y / T))) {
                r.artDot(d.x, d.y, (int) d.s, d.temp ? Util.a(d.c, Math.min(1, d.life * 2)) : d.c);
            }
        }
        loose.draw(r);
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
            } else if (f.k.equals("pzone")) {
                out.add(new double[]{f.x, f.y, 60, .4});
            }
        }
        Room b = getActiveRoom();
        if (li == 4 && b != null && b.isBoss() && b.phase > 0) {
            out.add(new double[]{b.ccx, b.ccy, b.w * T * .7, .5});
        }
        R.shelves.lights(out);
        bfx.lights(out);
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
            } else if (f.k.equals("pzone")) {
                out.add(new double[]{f.x, f.y, 70, 0x7AD04A, .16});
            }
        }
        R.shelves.glows(out);
        bfx.glows(out);
        return out;
    }

    /** Effects above the props: explosions, smoke, sparks. */
    void drawEffects(MapRenderer r, double time) {
        String[] F = FLAMES[li];
        bfx.drawOver(r, time);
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
        drawPlayerStatus(g, camX / s, camY / s, s, viewW, viewH);
        if (darkness) {
            R.overlay(g, camX / s, camY / s, s, viewW, viewH, px, py, time);
        }
    }

    /** A small map of the rooms found so far, drawn in the rectangle (x, y, w, h) of the screen. */
    public void drawMinimap(Graphics2D g, int x, int y, int w, int h) {
        R.minimap(g, x, y, w, h, px, py, null);
    }

    /**
     * Same as {@link #drawMinimap(Graphics2D, int, int, int, int)} but also draws monster dots.
     * @param monsterPositions list of {worldX, worldY} arrays (game-pixel coords, same as player pos)
     */
    public void drawMinimap(Graphics2D g, int x, int y, int w, int h,
                            java.util.List<double[]> monsterPositions) {
        R.minimap(g, x, y, w, h, px, py, monsterPositions);
    }

    /**
     * Draw minimap with a specific zoom level.
     * @param zoom 1.0 = whole map overview, >1.0 = zoomed radar centered on player
     */
    public void drawMinimap(Graphics2D g, int x, int y, int w, int h,
                            java.util.List<double[]> monsterPositions, double zoom) {
        R.minimap(g, x, y, w, h, px, py, monsterPositions, zoom);
    }

    /**
     * Draw minimap with POI markers (chests, shrines) and specific zoom level.
     */
    public void drawMinimap(Graphics2D g, int x, int y, int w, int h,
                            java.util.List<double[]> monsterPositions, java.util.List<double[]> poiPositions, double zoom) {
        R.minimap(g, x, y, w, h, px, py, monsterPositions, poiPositions, zoom);
    }

    /** the map's signs over the player: drawn after the player, before the darkness */
    private void drawPlayerStatus(Graphics2D g, double cx, double cy, double k, int viewW, int viewH) {
        if (!statusIcons || icon[0] + icon[1] + icon[2] <= 0) {
            return;
        }
        R.begin(g, cx, cy, k, viewW, viewH);
        double h = playerH > 0 ? playerH / s : T;
        if (icon[ICON_SHOCK] > 0) {
            Status.draw(R, ICON_SHOCK, px, py, h, time, 0);
        }
        if (icon[ICON_DIZZY] > 0) {
            Status.draw(R, ICON_DIZZY, px, py, h, time, 0);
        } else if (icon[ICON_POISON] > 0 && icon[ICON_SHOCK] <= 0) {
            Status.draw(R, ICON_POISON, px, py, h, time, 0);
        }
    }

    /** Draw at any zoom (zoom 1 = normal size). Used by the preview's whole-map view. */
    void drawZoomed(Graphics2D g, double camX, double camY, double zoom, int viewW, int viewH, boolean overlay) {
        R.draw(g, camX / s, camY / s, s * zoom, viewW, viewH, time);
        if (overlay) {
            drawPlayerStatus(g, camX / s, camY / s, s * zoom, viewW, viewH);
        }
        if (overlay && darkness) {
            R.overlay(g, camX / s, camY / s, s * zoom, viewW, viewH, px, py, time);
        }
    }

    Level level() {
        return L;
    }
}