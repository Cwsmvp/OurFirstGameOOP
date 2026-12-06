import Main.GamePanel;
import entity.Monster;
import entity.Player;
import entity.combat.CombatContext;
import entity.combat.Projectile;
import entity.combat.Wielder;
import entity.weapons.WeaponManager;
import map.GameMap;
import map.Room;
import state.GameStateManager;
import state.PlayState;

import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/** Plain Java integration checks; runs on the Swing thread without opening a window. */
public final class MapIntegrationCheck {
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                checkGame();
            } catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        });
    }

    private static void checkGame() throws Exception {
        GamePanel game = new GamePanel();
        game.setupGame();
        game.setSelectedMonsterIndex(20); // Slime keeps the full five-level check inexpensive.
        game.startGame();
        GameStateManager states = (GameStateManager) field(game, "gameStateManager");
        PlayState play = (PlayState) field(states, "currentState");
        GameMap map = game.getGameMap();
        Player player = game.getPlayer();
        CombatContext context = (CombatContext) field(play, "context");
        map.loadLevel(0, 12345L);
        game.placePlayerAtSpawn();
        play.update(1.0 / 60);
        checkSpawn(game);
        require(game.getMonsters().isEmpty(), "The lobby must be safe");
        require(!map.isAutoClear(), "Rooms must wait for monsters to die");
        play.mouseMoved(610, 270);
        Wielder wielder = (Wielder) field(play, "wielderView");
        require(wielder.aimX() == context.worldX(610) && wielder.aimY() == context.worldY(270),
                "Weapon aim must follow the camera");
        double beforeX = player.getX(), beforeY = player.getY();
        player.moveTo(map.getWidth() + 100, beforeY);
        require(player.getX() < map.getWidth(), "Movement must stop at walls");
        require(map.canStand(player.getX() + 16, player.getY() + 16, 12),
                "Movement must leave the player's body outside walls");
        warp(player, beforeX + 16, beforeY + 16);
        checkProjectileTerrain(context);

        for (int level = 0; level < GameMap.LEVELS; level++) {
            require(map.getLevel() == level, "Portal must load the next level");
            checkSpawn(game);
            Room boss = null;
            boolean captured = false;
            for (Room room : map.getRooms()) {
                if (!room.isCombatRoom()) continue;
                if (room.isBoss()) { boss = room; continue; }
                enterRoom(game, play, room);
                if (!captured) {
                    render(play, "out/map-level-" + (level + 1) + ".png");
                    captured = true;
                    for (int tick = 0; tick < 100; tick++) play.update(1.0 / 60);
                    require(!room.isCleared(), "A room with live monsters must not clear automatically");
                    if (level == 0) {
                        WeaponManager weapons = (WeaponManager) field(play, "weaponManager");
                        weapons.select(7);
                        play.update(0);
                        Monster target = game.getMonsters().stream().filter(Monster::isAlive).findFirst().orElseThrow();
                        play.mouseMoved((int) Math.round(target.aimX() - context.cameraX()),
                                (int) Math.round(target.aimY() - context.cameraY()));
                        weapons.debugFillEnergy();
                        require(weapons.cast(2, wielder), "Katana ultimate must select a target after camera conversion");
                    }
                    play.keyPressed(KeyEvent.VK_ESCAPE);
                    Object paused = field(states, "currentState");
                    states.update(1);
                    require(field(states, "currentState") == paused && !room.isCleared(),
                            "Pause must preserve the room");
                    states.keyPressed(KeyEvent.VK_ESCAPE);
                    ((WeaponManager) field(play, "weaponManager")).select(1);
                }
                for (int w = 0; w < entity.MonsterCatalog.WAVES; w++) {
                    killMonsters(game);
                    play.update(1.0 / 60);
                }
                require(room.isCleared(), "The room must clear after its monsters die");
                require(!room.isLocked(), "Defeating the room's monsters must release its exits");
            }
            require(boss != null, "Every level needs a boss room");
            enterRoom(game, play, boss);
            int phases = level == GameMap.LEVELS - 1 ? GameMap.FINAL_BOSS_PHASES : 1;
            for (int phase = 0; phase < phases; phase++) {
                require(game.getMonsters().stream().anyMatch(Monster::isAlive), "Boss phase must spawn a monster");
                for (int w = 0; w < entity.MonsterCatalog.WAVES; w++) {
                    killMonsters(game);
                    play.update(1.0 / 60);
                }
                require(boss.isCleared() == (phase == phases - 1), "Boss phases must complete in order");
            }
            require(map.isPortalOpen(), "Defeating the boss must open the portal");
            double portalX = (boss.getTileX() + boss.getTileWidth() / 2.0) * map.getTileSize();
            double portalY = (boss.getTileY() + boss.getTileHeight() / 2.0 - 3) * map.getTileSize();
            warp(player, portalX, portalY);
            play.keyPressed(KeyEvent.VK_E);
            play.update(1.0 / 60);
            require(game.getMonsters().stream().noneMatch(Monster::isAlive), "A portal must not carry live monsters over");
            System.out.println("Level " + (level + 1) + ": rooms, boss, rendering and portal passed");
        }
        require((boolean) field(play, "finished"), "The final portal must complete the game");
        play.keyPressed(KeyEvent.VK_ESCAPE);
        require(field(states, "currentState").getClass().getSimpleName().equals("MenuState"),
                "Esc after completion must return to the menu");
        game.startGame();
        require(game.getGameMap().getLevel() == 0 && game.getMonsters().isEmpty(),
                "A new game must reset the map and monsters");
        checkSpawn(game);
        System.out.println("Map integration checks passed; screenshots: out/map-level-1.png through map-level-5.png");
    }

    private static void enterRoom(GamePanel game, PlayState play, Room room) throws Exception {
        GameMap map = game.getGameMap();
        for (int row = room.getTileY() + 2; row < room.getTileY() + room.getTileHeight() - 2; row++) {
            for (int col = room.getTileX() + 2; col < room.getTileX() + room.getTileWidth() - 2; col++) {
                double x = (col + .5) * map.getTileSize(), y = (row + .5) * map.getTileSize();
                if (!map.canStand(x, y, 12)) continue;
                warp(game.getPlayer(), x, y);
                game.getPlayer().hp = Player.MAX_HP;
                game.getPlayer().shield = Player.MAX_SHIELD;
                play.update(1.0 / 60);
                require("combat".equals(room.getState()), "Entering a room must start combat: " + room);
                require(room.isLocked(), "Combat must seal the room until its monsters are defeated");
                require(game.getMonsters().stream().anyMatch(Monster::isAlive),
                        "Room must contain monsters, seed " + map.getSeed());
                for (Monster monster : game.getMonsters()) {
                    if (monster.isAlive()) {
                        require(map.canStand(monster.feetX(), monster.feetY(), 1)
                                || map.canStand(monster.x(), monster.y(), 1),
                                "Monsters must spawn on free floor");
                    }
                }
                return;
            }
        }
        throw new AssertionError("No player entry point for " + room);
    }

    private static void checkSpawn(GamePanel game) {
        Player player = game.getPlayer();
        GameMap map = game.getGameMap();
        require(Math.abs(player.getX() + 16 - map.getSpawnX()) < .001
                && Math.abs(player.getY() + 16 - map.getSpawnY()) < .001, "Player must start at the map spawn");
        require(map.canStand(map.getSpawnX(), map.getSpawnY(), 12), "Map spawn must fit the player");
    }

    private static void checkProjectileTerrain(CombatContext context) throws Exception {
        CombatContext.Terrain original = (CombatContext.Terrain) field(context, "terrain");
        context.setTerrain(new CombatContext.Terrain() {
            public int width() { return 4000; }
            public int height() { return 4000; }
            public boolean canStand(double x, double y, double radius) { return true; }
            public boolean hitByBullet(double x, double y, int damage) { return x >= 1200 && x <= 1210; }
        });
        Projectile arrow = new Projectile(1100, 1000, 0, 3000, 5);
        arrow.update(.01, context);
        require(arrow.isActive(), "Projectiles beyond the old screen bounds must remain active");
        arrow.update(.1, context);
        require(!arrow.isActive(), "Fast projectiles must hit thin cover between frames");
        context.setTerrain(original);
    }

    private static void killMonsters(GamePanel game) {
        for (Monster monster : new ArrayList<>(game.getMonsters())) monster.takeDamage(Integer.MAX_VALUE);
    }

    private static void warp(Player player, double centerX, double centerY) throws Exception {
        Player.MovementResolver resolver = (Player.MovementResolver) field(player, "movementResolver");
        player.setMovementResolver(null);
        player.moveTo(centerX - 16, centerY - 16);
        player.setMovementResolver(resolver);
    }

    private static void render(PlayState play, String filename) throws Exception {
        BufferedImage image = new BufferedImage(GamePanel.GAME_WIDTH, GamePanel.GAME_HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try { play.draw(graphics); } finally { graphics.dispose(); }
        ImageIO.write(image, "png", Path.of(filename).toFile());
    }

    private static Object field(Object object, String name) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
