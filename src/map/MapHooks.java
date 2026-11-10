package map;

/**
 * Hand-off points between the map and the other teams.
 *
 * <p>The map only decides WHERE and WHEN something happens. What it does to the player, monsters,
 * items and weapons belongs to the other teams: implement the methods you need and pass your object to
 * {@link GameMap#setHooks(MapHooks)}. Every method has an empty default, so you only write the ones you use.
 * All coordinates and distances are in game pixels (the same units as {@link GameMap#getTileSize()}).</p>
 */
public interface MapHooks {

    /**
     * The player walked fully into a fighting room and its exits are locked. Spawn its monsters here and call
     * {@link GameMap#clearRoom()} when they are all dead. (Monster team.)
     */
    default void onRoomEnter(Room room) {
    }

    /** The room was cleared and its doors opened. The item team can drop rewards here (the room centre is getTileX/Y plus half of getTileWidth/Height, in tiles). */
    default void onRoomCleared(Room room) {
    }

    /** A decorative prop (pot, crate, pumpkin...) was destroyed. */
    default void onPropBreak(String kind, double x, double y) {
    }

    /** A map explosion happened (TNT barrel). The effects team may add screen shake or sound. */
    default void onExplosion(double x, double y, double radius, String source) {
    }

    /** A map hazard hit the player (TNT barrel blast). (Character team.) */
    default void damagePlayer(int amount, String source) {
    }

    /** A map explosion hit everything in this circle: damage the monsters inside. (Monster team.) */
    default void damageMonstersInRadius(double x, double y, double radius, int amount, String source) {
    }

    /** Slow the player for some seconds. (Character team.) */
    default void slowPlayer(double seconds, String source) {
    }

    /** Poison the player for some seconds: about 1 damage per second (level 4 poison towers). (Character team.) */
    default void poisonPlayer(double seconds, String source) {
    }

    /** A new level was loaded (0..4). Move the player to {@link GameMap#getSpawnX()}, {@link GameMap#getSpawnY()}. */
    default void onLevelChange(int level) {
    }

    /** The player went through the portal of the last level. */
    default void onGameFinished() {
    }

    /** A short message for the player, for example "Boss đã gục...". The UI team may show it on screen. */
    default void onMessage(String text) {
    }
}
