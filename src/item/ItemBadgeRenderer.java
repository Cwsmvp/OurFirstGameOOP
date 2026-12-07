package item;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;

/**
 * Renders distinct mini icons for each Boss-Chest-exclusive Item in the HUD.
 */
public final class ItemBadgeRenderer {

    private static final Map<Item, BufferedImage> ICON_CACHE = new EnumMap<>(Item.class);
    private static final Set<Item> LOAD_ATTEMPTED = EnumSet.noneOf(Item.class);

    private ItemBadgeRenderer() {}

    private static BufferedImage getIcon(Item item) {
        if (item == null) return null;
        if (LOAD_ATTEMPTED.contains(item)) {
            return ICON_CACHE.get(item);
        }
        LOAD_ATTEMPTED.add(item);
        String fileName = item.name().toLowerCase(Locale.ROOT) + ".png";
        BufferedImage loaded = null;
        try (InputStream stream = ItemBadgeRenderer.class.getResourceAsStream("/items/" + fileName)) {
            if (stream != null) {
                loaded = ImageIO.read(stream);
            }
        } catch (IOException ignored) {
        }
        if (loaded == null) {
            File file = new File("res/items/" + fileName);
            if (file.isFile()) {
                try {
                    loaded = ImageIO.read(file);
                } catch (IOException ignored) {
                }
            }
        }
        if (loaded != null) {
            ICON_CACHE.put(item, loaded);
        }
        return loaded;
    }

    public static void drawIcon(Graphics2D g, Item item, int cx, int cy, int size) {
        if (item == null) return;
        BufferedImage sprite = getIcon(item);
        if (sprite != null) {
            int drawSize = Math.max(size, (int) Math.round(size * 1.25));
            Object oldInterp = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.drawImage(sprite, cx - drawSize / 2, cy - drawSize / 2, drawSize, drawSize, null);
            } finally {
                if (oldInterp != null) {
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldInterp);
                }
            }
            return;
        }
        RenderingHints oldHints = g.getRenderingHints();
        Stroke oldStroke = g.getStroke();
        Color oldColor = g.getColor();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int r = Math.max(4, size / 2);
            Color primary = item.primaryColor();
            Color glow = item.glowColor();

            switch (item) {
                case REVIVE_ARMOR -> {
                    // Golden winged chestplate / cross emblem
                    Polygon body = new Polygon(
                            new int[]{cx - r + 1, cx - r / 2, cx, cx + r / 2, cx + r - 1, cx + r - 2, cx, cx - r + 2},
                            new int[]{cy - r + 2, cy - r + 1, cy - r + 3, cy - r + 1, cy - r + 2, cy + r - 2, cy + r, cy + r - 2},
                            8
                    );
                    g.setColor(primary);
                    g.fillPolygon(body);
                    g.setColor(glow);
                    g.setStroke(new BasicStroke(1.5f));
                    g.drawLine(cx, cy - r / 2, cx, cy + r / 2);
                    g.drawLine(cx - r / 2, cy, cx + r / 2, cy);
                }
                case HEART_BOX -> {
                    // Box + Heart inside
                    g.setColor(new Color(145, 45, 65));
                    g.fillRoundRect(cx - r, cy - r + 1, size, size - 2, 4, 4);
                    g.setColor(glow);
                    g.drawRoundRect(cx - r, cy - r + 1, size, size - 2, 4, 4);
                    g.setColor(primary);
                    int hs = Math.max(3, r / 2);
                    g.fillOval(cx - hs - 1, cy - hs + 1, hs + 1, hs + 1);
                    g.fillOval(cx, cy - hs + 1, hs + 1, hs + 1);
                    Polygon tip = new Polygon(
                            new int[]{cx - hs - 1, cx + hs + 1, cx},
                            new int[]{cy, cy, cy + hs + 2},
                            3
                    );
                    g.fillPolygon(tip);
                }
                case HARD_ARMOR -> {
                    // Heavy steel shield with rivets
                    Polygon shield = new Polygon(
                            new int[]{cx - r + 1, cx + r - 1, cx + r - 1, cx, cx - r + 1},
                            new int[]{cy - r + 1, cy - r + 1, cy + 1, cy + r, cy + 1},
                            5
                    );
                    g.setColor(primary);
                    g.fillPolygon(shield);
                    g.setColor(glow);
                    g.setStroke(new BasicStroke(1.4f));
                    g.drawPolygon(shield);
                    g.drawLine(cx, cy - r + 3, cx, cy + r - 2);
                }
                case HOURGLASS -> {
                    // Hourglass triangles
                    Polygon top = new Polygon(
                            new int[]{cx - r + 2, cx + r - 2, cx},
                            new int[]{cy - r + 2, cy - r + 2, cy},
                            3
                    );
                    Polygon bot = new Polygon(
                            new int[]{cx, cx - r + 2, cx + r - 2},
                            new int[]{cy, cy + r - 2, cy + r - 2},
                            3
                    );
                    g.setColor(primary);
                    g.fillPolygon(bot);
                    g.setColor(glow);
                    g.setStroke(new BasicStroke(1.4f));
                    g.drawPolygon(top);
                    g.drawPolygon(bot);
                    g.drawLine(cx - r + 1, cy - r + 1, cx + r - 1, cy - r + 1);
                    g.drawLine(cx - r + 1, cy + r - 1, cx + r - 1, cy + r - 1);
                }
                case GLOVES -> {
                    // Gauntlet fist
                    g.setColor(primary);
                    g.fillRoundRect(cx - r + 2, cy - r + 3, size - 4, size - 6, 4, 4);
                    g.setColor(glow);
                    g.fillRect(cx - r + 3, cy + r - 4, size - 6, 3);
                    g.drawRoundRect(cx - r + 2, cy - r + 3, size - 4, size - 6, 4, 4);
                }
                case WIND_BOOTS -> {
                    // Winged boot
                    Polygon boot = new Polygon(
                            new int[]{cx - r + 3, cx, cx, cx + r - 1, cx + r - 1, cx - r + 3},
                            new int[]{cy - r + 2, cy - r + 2, cy + 2, cy + 2, cy + r - 2, cy + r - 2},
                            6
                    );
                    g.setColor(primary);
                    g.fillPolygon(boot);
                    g.setColor(glow);
                    g.setStroke(new BasicStroke(1.4f));
                    g.drawLine(cx - r, cy - 2, cx - 1, cy - 4);
                    g.drawLine(cx - r, cy + 1, cx - 1, cy - 1);
                }
                case BERSERKER_HELM -> {
                    // Horned berserker helm
                    g.setColor(primary);
                    g.fillArc(cx - r + 2, cy - r + 3, size - 4, size - 3, 0, 180);
                    g.fillRect(cx - r + 3, cy, size - 6, r - 1);
                    g.setColor(glow);
                    g.setStroke(new BasicStroke(1.6f));
                    g.drawLine(cx - r + 2, cy - 1, cx - r, cy - r + 1);
                    g.drawLine(cx + r - 2, cy - 1, cx + r, cy - r + 1);
                }
                case BATTERY -> {
                    // Electric battery cell
                    int bw = Math.max(6, size - 6);
                    int bh = Math.max(8, size - 4);
                    g.setColor(new Color(45, 55, 45));
                    g.fillRoundRect(cx - bw / 2, cy - bh / 2 + 2, bw, bh - 2, 3, 3);
                    g.setColor(primary);
                    g.fillRect(cx - bw / 2 + 2, cy - bh / 2 + 5, bw - 4, bh - 7);
                    g.setColor(glow);
                    g.fillRect(cx - 2, cy - bh / 2, 4, 2);
                    g.drawRoundRect(cx - bw / 2, cy - bh / 2 + 2, bw, bh - 2, 3, 3);
                }
                case GOLDEN_HEADBAND -> {
                    g.setColor(primary);
                    g.setStroke(new BasicStroke(2.0f));
                    g.drawArc(cx - r + 2, cy - r + 3, size - 4, size - 5, 200, 320);
                    g.setColor(glow);
                    g.drawArc(cx - r + 3, cy - r + 4, size - 6, size - 7, 220, 140);
                    g.fillOval(cx - 2, cy - r + 1, 4, 4);
                }
                case RED_HARE -> {
                    Polygon head = new Polygon(
                            new int[]{cx - r + 2, cx, cx + r - 1, cx + r - 2, cx + 1, cx - 1, cx - r + 2},
                            new int[]{cy + r - 2, cy - r + 1, cy - r + 3, cy + 1, cy + 1, cy + r - 2, cy + r - 2},
                            7
                    );
                    g.setColor(primary);
                    g.fillPolygon(head);
                    g.setColor(glow);
                    g.setStroke(new BasicStroke(1.4f));
                    g.drawLine(cx - r + 1, cy - r + 2, cx - 1, cy - r);
                    g.fillOval(cx + 2, cy - 3, 2, 2);
                }
                case DAOIST_ROBE -> {
                    Polygon robe = new Polygon(
                            new int[]{cx - 3, cx + 3, cx + r - 1, cx + r - 2, cx - r + 2, cx - r + 1},
                            new int[]{cy - r + 1, cy - r + 1, cy - 2, cy + r - 1, cy + r - 1, cy - 2},
                            6
                    );
                    g.setColor(primary);
                    g.fillPolygon(robe);
                    g.setColor(glow);
                    g.setStroke(new BasicStroke(1.4f));
                    g.drawLine(cx - 3, cy - r + 2, cx, cy + 2);
                    g.drawLine(cx + 3, cy - r + 2, cx, cy + 2);
                    g.drawLine(cx, cy + 2, cx, cy + r - 1);
                }
                case DEMON_HEART -> {
                    g.setColor(primary);
                    int hs = Math.max(3, r / 2);
                    g.fillOval(cx - hs - 1, cy - hs + 1, hs + 2, hs + 2);
                    g.fillOval(cx - 1, cy - hs + 1, hs + 2, hs + 2);
                    Polygon tip = new Polygon(
                            new int[]{cx - hs - 1, cx + hs + 1, cx},
                            new int[]{cy + 1, cy + 1, cy + r},
                            3
                    );
                    g.fillPolygon(tip);
                    g.setColor(glow);
                    g.setStroke(new BasicStroke(1.4f));
                    g.drawLine(cx - hs, cy - hs, cx - hs - 2, cy - r + 1);
                    g.drawLine(cx + hs, cy - hs, cx + hs + 2, cy - r + 1);
                }
            }
        } finally {
            g.setRenderingHints(oldHints);
            g.setStroke(oldStroke);
            g.setColor(oldColor);
        }
    }
}
