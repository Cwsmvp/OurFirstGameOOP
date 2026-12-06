package map;

/**
 * One room of a level. Positions are in tiles (multiply by {@link GameMap#getTileSize()} for pixels).
 * Types: "lobby" (spawn, no monsters), "small", "medium", "large" and "boss".
 */
public final class Room {
    public enum EventVariant {
        TREASURE,
        SACRIFICE,
        PORTAL,
        SUPPLY,
        TAMING
    }

    final int id;
    final String type;
    final RoomType roomType;
    EventVariant eventVariant;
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
        this.roomType = RoomType.fromId(type);
    }

    public int getId() {
        return id;
    }

    /** "lobby", "small", "medium", "large", "boss" or "event". */
    public String getType() {
        return type;
    }

    public RoomType getRoomType() {
        return roomType;
    }

    public boolean isBoss() {
        return roomType == RoomType.BOSS;
    }

    public boolean isEvent() {
        return roomType == RoomType.EVENT;
    }

    public boolean isShop() {
        return roomType == RoomType.SHOP;
    }

    public EventVariant getEventVariant() {
        return eventVariant;
    }

    /** True for rooms where monsters should appear (every room except lobby, event and shop). */
    public boolean isCombatRoom() {
        return roomType != RoomType.LOBBY && roomType != RoomType.EVENT && roomType != RoomType.SHOP;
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

    /** "safe" (lobby), "idle" (not entered yet), "combat" (the player is fighting there; doors sealed) or "cleared". */
    public String getState() {
        return state;
    }

    public boolean isCleared() {
        return "cleared".equals(state);
    }

    /** Combat rooms seal their entrances until their monsters and boss phases are cleared. */
    public boolean isLocked() {
        return "combat".equals(state);
    }

    public int getPhase() { return phase; }

    public boolean isSeen() {
        return seen;
    }

    @Override
    public String toString() {
        return "Room#" + id + "(" + type + ", " + state + ")";
    }
}
