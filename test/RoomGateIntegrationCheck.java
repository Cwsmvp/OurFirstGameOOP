package map;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/** Checks real entrances, collisions, themed animations and boss phases without a window. */
public final class RoomGateIntegrationCheck {
    private static final double SCALE = 1.5;

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try { checkGates(); } catch (Exception exception) { throw new RuntimeException(exception); }
        });
        System.out.println("Room gate checks passed; preview: out/room-gates.png");
    }

    private static void checkGates() throws Exception {
        GameMap map = new GameMap(48, 12345);
        map.setAutoClear(false);
        List<String> messages = new ArrayList<>();
        int[] events = new int[2];
        map.setHooks(new MapHooks() {
            public void onRoomEnter(Room room) { events[0]++; }
            public void onRoomCleared(Room room) { events[1]++; }
            public void onMessage(String text) { messages.add(text); }
        });
        BufferedImage preview = new BufferedImage(960, 1380, BufferedImage.TYPE_INT_RGB);
        Graphics2D sheet = preview.createGraphics();
        try {
            for (int level = 0; level < GameMap.LEVELS; level++) {
                map.loadLevel(level, 12345);
                MapRenderer renderer = renderer(map);
                require(!map.getCurrentRoom().isLocked(), "Lobby must stay safe");
                boolean captured = false, capturedSide = false;
                for (Room room : map.getRooms()) {
                    if (!room.isCombatRoom()) continue;
                    Gates.Gate gate = renderer.gates.list.stream().filter(g -> g.r == room)
                            .sorted((a, b) -> Boolean.compare(Gates.side(a), Gates.side(b))).findFirst().orElseThrow();
                    double[] e = entry(gate);
                    map.update(0, (e[0] + e[2] * 4) * SCALE, (e[1] + e[3] * 4) * SCALE);
                    require(!room.isLocked(), "A body straddling the threshold must not be trapped");
                    double x = (e[0] + e[2] * 10) * SCALE, y = (e[1] + e[3] * 10) * SCALE;
                    require(map.canStand(x, y, 12), "Entrance must fit the player");
                    BufferedImage open = snapshot(map, gate);
                    int entered = events[0];
                    map.update(1.0 / 60, x, y);
                    require(room.isLocked() && map.getActiveRoom() == room, "Entering must lock the room");
                    require(events[0] == entered + 1, "Room must spawn monsters once");
                    require(map.canStand(x, y, 12), "Sealing must leave the player free inside");
                    require(gate.o > 0 && gate.o < 1, "Door must animate closing");
                    String particle = new String[]{"dust", "leaf", "bub", "spk", "ember"}[level];
                    require(gate.ps.stream().anyMatch(p -> particle.equals(p.ty)), "Closing must use themed particles");
                    checkCollision(map, renderer, room, true);
                    Room other = map.getRooms().stream().filter(r -> r != room && r.isCombatRoom()
                            && "idle".equals(r.state)).findFirst().orElse(null);
                    if (other != null) {
                        map.update(0, other.ccx * SCALE, other.ccy * SCALE);
                        require("idle".equals(other.state), "A second fight must not start during combat");
                    }
                    for (int i = 0; i < 30; i++) map.update(1.0 / 60, x, y);
                    require(gate.o == 0 && events[0] == entered + 1, "Door must stay closed without respawning monsters");
                    BufferedImage closed = snapshot(map, gate);
                    if (!capturedSide) {
                        for (Gates.Gate side : renderer.gates.list) {
                            if (side.r == room && Gates.side(side)) {
                                ImageIO.write(snapshot(map, side), "png",
                                        Path.of("out/room-gate-side-level-" + (level + 1) + ".png").toFile());
                                capturedSide = true;
                                break;
                            }
                        }
                    }
                    int cleared = events[1];
                    if (room.isBoss() && level == 4) {
                        for (int phase = 0; phase < 2; phase++) {
                            map.clearRoom();
                            require(room.isLocked() && events[1] == cleared, "Boss exits must stay locked between phases");
                            checkCollision(map, renderer, room, true);
                        }
                    }
                    map.clearRoom();
                    require(room.isCleared() && !room.isLocked(), "Victory must release every exit");
                    require(events[1] == cleared + 1, "Victory must notify once");
                    require(messages.get(messages.size() - 1).contains("Hoàn thành"), "Victory must show completion");
                    checkCollision(map, renderer, room, false);
                    map.update(.05, x, y);
                    require(gate.o > 0 && gate.o < 1 && gate.transition > 0, "Victory must animate opening and dissolve the seal");
                    if (!captured) ImageIO.write(snapshot(map, gate), "png",
                            Path.of("out/room-gate-opening-level-" + (level + 1) + ".png").toFile());
                    for (int i = 0; i < 30; i++) map.update(1.0 / 60, x, y);
                    require(gate.o == 1, "Cleared doors must retract completely");
                    if (!captured) {
                        addPreview(sheet, open, level, 0, "Trước khi vào");
                        addPreview(sheet, closed, level, 1, "Đang giao chiến");
                        addPreview(sheet, snapshot(map, gate), level, 2, "Đã hoàn thành");
                        captured = true;
                    }
                    map.update(.1, x, y);
                    require(room.isCleared() && events[0] == entered + 1, "Cleared rooms must not lock again");
                }
                require(captured && capturedSide, "Each theme must render front and side gates");
                map.loadLevel(level, 54321);
                Room room = map.getRooms().stream().filter(Room::isCombatRoom).findFirst().orElseThrow();
                map.update(0, room.ccx * SCALE, room.ccy * SCALE);
                require(room.isLocked(), "Reset fixture must begin combat");
                map.resetActiveRoom();
                require(!room.isLocked() && map.getActiveRoom() == null, "Death/reset must release seals");
                map.update(.1, map.getSpawnX(), map.getSpawnY());
                for (Gates.Gate g : renderer(map).gates.list) require(!g.locked, "Reset must clear visual locks");
                System.out.println("Level " + (level + 1) + ": all entrances, collisions, effects and reset passed");
            }
        } finally { sheet.dispose(); }
        ImageIO.write(preview, "png", Path.of("out/room-gates.png").toFile());
    }

    private static void checkCollision(GameMap map, MapRenderer renderer, Room room, boolean locked) {
        for (Gates.Gate gate : renderer.gates.list) {
            if (gate.r != room) continue;
            for (int y = gate.y0; y <= gate.y1; y++) {
                for (int x = gate.x0; x <= gate.x1; x++) {
                    double px = (x * 32 + 16) * SCALE, py = (y * 32 + 16) * SCALE;
                    require(map.isWalkableTile(x, y) != locked, "Every doorway tile must match the lock");
                    require(map.canStand(px, py, 1) != locked, "Bodies must respect the seal");
                    require(map.blocksBullet(px, py) == locked, "Projectiles must respect the seal");
                    if (locked) require(map.hitByBullet(px, py, 1), "Bullets must hit the seal");
                }
            }
            if (locked) {
                double[] e = entry(gate);
                double[] moved = map.move((e[0] + e[2] * 12) * SCALE, (e[1] + e[3] * 12) * SCALE,
                        -e[2] * 200, -e[3] * 200, 12);
                require((moved[0] / SCALE - e[0]) * e[2] + (moved[1] / SCALE - e[1]) * e[3] >= 8,
                        "Fast movement must not tunnel through a locked exit");
            }
        }
    }

    private static double[] entry(Gates.Gate gate) {
        return switch (gate.sd) {
            case 'L' -> new double[]{(gate.x1 + 1) * 32, gate.cy, 1, 0};
            case 'R' -> new double[]{gate.x0 * 32, gate.cy, -1, 0};
            case 'T' -> new double[]{gate.cx, (gate.y1 + 1) * 32, 0, 1};
            default -> new double[]{gate.cx, gate.y0 * 32, 0, -1};
        };
    }

    private static MapRenderer renderer(GameMap map) throws Exception {
        Field field = GameMap.class.getDeclaredField("R");
        field.setAccessible(true);
        return (MapRenderer) field.get(map);
    }

    private static BufferedImage snapshot(GameMap map, Gates.Gate gate) {
        BufferedImage image = new BufferedImage(320, 240, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        double cx = gate.cx * SCALE - 160, cy = (Gates.side(gate) ? gate.cy : gate.base - 20) * SCALE - 120;
        try {
            map.draw(g, cx, cy, 320, 240);
            map.drawOverlay(g, cx, cy, 320, 240);
        } finally { g.dispose(); }
        return image;
    }

    private static void addPreview(Graphics2D g, BufferedImage image, int level, int column, String label) {
        int x = column * 320, y = level * 276;
        g.setColor(new Color(8, 16, 24)); g.fillRect(x, y, 320, 276);
        g.setColor(new Color(247, 201, 105)); g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        g.drawString("Màn " + (level + 1) + " · " + label, x + 12, y + 24);
        g.drawImage(image, x, y + 36, null);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
