package map;

/** Logical room categories on a generated level. */
public enum RoomType {
    LOBBY("lobby"),
    SMALL("small"),
    MEDIUM("medium"),
    LARGE("large"),
    BOSS("boss"),
    EVENT("event"),
    SHOP("shop");

    private final String id;

    RoomType(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static RoomType fromId(String id) {
        if (id == null) return SMALL;
        for (RoomType t : values()) {
            if (t.id.equals(id)) return t;
        }
        return SMALL;
    }
}
