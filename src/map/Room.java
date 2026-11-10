package map;

/**
 * One room of a level. Positions are in tiles (multiply by {@link GameMap#getTileSize()} for pixels).
 * Types: "lobby" (spawn, no monsters), "small", "medium", "large" and "boss".
 */
public final class Room {
    final int id;
    final String type;
    int cx, cy, depth, parent = -1;
    int x0, y0, w, h;
    double ccx, ccy;
    String fs = "tile", state = "idle", shape = "rect", layout = "none";
    boolean seen, known;
    int[] rug;
    int alt, phase;
    double autoClearT = -1;

    Room(int id, String type) {
        this.id = id;
        this.type = type;
    }

    public int getId() {
        return id;
    }

    /** "lobby", "small", "medium", "large" or "boss". */
    public String getType() {
        return type;
    }

    public boolean isBoss() {
        return "boss".equals(type);
    }

    /** True for rooms where monsters should appear (every room except the lobby). */
    public boolean isCombatRoom() {
        return !"lobby".equals(type);
    }

    public int getTileX() {
        return x0;
    }

    public int getTileY() {
        return y0;
    }

    public int getTileWidth() {
        return w;
    }

    public int getTileHeight() {
        return h;
    }

    /** "safe" (lobby), "idle", "combat" (all exits locked), or "cleared". */
    public String getState() {
        return state;
    }

    public boolean isCleared() {
        return "cleared".equals(state);
    }

    /** All entrances stay sealed until this room's monsters and boss phases are defeated. */
    public boolean isLocked() {
        return isCombatRoom() && "combat".equals(state);
    }

    public boolean isSeen() {
        return seen;
    }

    @Override
    public String toString() {
        return "Room#" + id + "(" + type + ", " + state + ")";
    }
}
