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
     * The player walked into a fighting room (doors seal). Spawn the room's monsters here and call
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

    /** A map hazard hit the player (TNT barrel blast, pumpkin, flower bite, tentacle, trident, lightning, the Count's "laser", lava). (Character team.) */
    default void damagePlayer(int amount, String source) {
    }

    /** A map explosion hit everything in this circle: damage the monsters inside. (Monster team.) */
    default void damageMonstersInRadius(double x, double y, double radius, int amount, String source) {
    }

    /**
     * The shock wave of a plain TNT blast throws the player back a little: move the player by about (dx, dy) pixels,
     * away from the barrel. Spread the push over a few frames and stop at walls, for example with
     * {@link GameMap#move}. Barrels that hold a special effect (pumpkins, flower, octopus...) do not push. (Character team.)
     */
    default void pushPlayer(double dx, double dy, String source) {
    }

    /**
     * Stun the player: no moving and no shooting for this many seconds. Level 3: the octopus's slam ("kraken", 0.5 s)
     * and the trident's lightning ("lightning", 0.6 s, called when the crackle round the body ends). The map draws the
     * dizzy sign over the player by itself (see {@link GameMap#setStatusIcons}). (Character team.)
     */
    default void stunPlayer(double seconds, String source) {
    }

    /**
     * The same blow stuns the monsters inside this circle. To show the sign over a monster call
     * {@link GameMap#drawStatusIcon}: {@link GameMap#ICON_DIZZY} for "kraken"; for "lightning" first
     * {@link GameMap#ICON_SHOCK} for about 0.35 s, then {@link GameMap#ICON_DIZZY}. (Monster team.)
     */
    default void stunMonstersInRadius(double x, double y, double radius, double seconds, String source) {
    }

    /** Slow the player for some seconds. (Character team.) */
    default void slowPlayer(double seconds, String source) {
    }

    /**
     * Poison the player for some seconds: about 1 damage per second (level 4: poison towers, the puddles of the potion
     * barrels, the toxic shock wave of a plain barrel and the puddle it leaves). The map shows a purple drop over the
     * player for as long. (Character team.)
     */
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
