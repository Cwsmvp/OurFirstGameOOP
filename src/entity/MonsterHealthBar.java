package entity;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Draws the Oni health-bar art as an empty frame plus a clipped red fill. */
public final class MonsterHealthBar {
    private static final int SOURCE_WIDTH = 2172;
    private static final int ROW_HEIGHT = 724 / 3;
    private static final Rectangle EMPTY_ROW = new Rectangle(0, ROW_HEIGHT, SOURCE_WIDTH, ROW_HEIGHT);
    private static final Rectangle FRAME_ROW = new Rectangle(0, ROW_HEIGHT * 2, SOURCE_WIDTH, ROW_HEIGHT);
    private static final Rectangle RED_FILL = new Rectangle(540, 82, 1090, 87);
    private static final BufferedImage SPRITE = loadSprite();
    private static final BufferedImage BOSS_SPRITE = loadBossSprite();

    private MonsterHealthBar() {
    }

    public static void draw(Graphics2D g, int x, int y, int width, double fraction) {
        if (SPRITE == null || width <= 0) return;
        int height = Math.max(9, width * ROW_HEIGHT / SOURCE_WIDTH);
        int inset = (int) Math.round(width * RED_FILL.x / SOURCE_WIDTH);
        int fillWidth = (int) Math.round(width * RED_FILL.width / SOURCE_WIDTH);
        int fillY = y + (int) Math.round(height * RED_FILL.y / ROW_HEIGHT);
        int fillHeight = Math.max(1, (int) Math.round(height * RED_FILL.height / (double) ROW_HEIGHT));
        int visibleWidth = (int) Math.round(fillWidth * Math.max(0, Math.min(1, fraction)));

        RenderingHints oldHints = g.getRenderingHints();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(SPRITE, x, y, x + width, y + height,
                    EMPTY_ROW.x, EMPTY_ROW.y, EMPTY_ROW.x + EMPTY_ROW.width,
                    EMPTY_ROW.y + EMPTY_ROW.height, null);
            if (visibleWidth > 0) {
                Rectangle oldClip = g.getClipBounds();
                g.clipRect(x + inset, fillY, visibleWidth, fillHeight);
                g.drawImage(SPRITE, x + inset, fillY, x + inset + fillWidth, fillY + fillHeight,
                        RED_FILL.x, RED_FILL.y, RED_FILL.x + RED_FILL.width,
                        RED_FILL.y + RED_FILL.height, null);
                g.setClip(oldClip);
            }
            g.drawImage(SPRITE, x, y, x + width, y + height,
                    FRAME_ROW.x, FRAME_ROW.y, FRAME_ROW.x + FRAME_ROW.width,
                    FRAME_ROW.y + FRAME_ROW.height, null);
        } finally {
            g.setRenderingHints(oldHints);
        }
    }

    /** Draws the boss's three-row bar art without changing its aspect ratio. */
    public static void drawBoss(Graphics2D g, int x, int y, int width, double fraction) {
        if (BOSS_SPRITE == null || width <= 0) return;
        int rowHeight = BOSS_SPRITE.getHeight() / 3;
        int height = Math.max(1, (int) Math.round(width * rowHeight / (double) BOSS_SPRITE.getWidth()));
        double amount = Math.max(0, Math.min(1, fraction));
        int fillX = x + (int) Math.round(width * .065);
        int fillY = y + (int) Math.round(height * .49);
        int fillWidth = (int) Math.round(width * .87 * amount);
        int fillHeight = Math.max(1, (int) Math.round(height * .27));

        RenderingHints oldHints = g.getRenderingHints();
        java.awt.Shape oldClip = g.getClip();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            // Middle strip is the empty bar, top strip is the red fill, bottom strip supplies the clean frame.
            drawBossRow(g, x, y, width, height, 1, rowHeight);
            if (fillWidth > 0) {
                g.clipRect(fillX, fillY, fillWidth, fillHeight);
                drawBossRow(g, x, y, width, height, 0, rowHeight);
                g.setClip(oldClip);
            }
            drawBossRow(g, x, y, width, height, 2, rowHeight);
        } finally {
            g.setClip(oldClip);
            g.setRenderingHints(oldHints);
        }
    }

    private static void drawBossRow(Graphics2D g, int x, int y, int width, int height,
                                    int row, int rowHeight) {
        g.drawImage(BOSS_SPRITE, x, y, x + width, y + height,
                0, row * rowHeight, BOSS_SPRITE.getWidth(), (row + 1) * rowHeight, null);
    }

    private static BufferedImage loadSprite() {
        try (var stream = MonsterHealthBar.class.getResourceAsStream("/ui/monster_health_bars.png")) {
            if (stream != null) return ImageIO.read(stream);
            Path path = Path.of("res", "ui", "monster_health_bars.png");
            if (Files.isRegularFile(path)) return ImageIO.read(path.toFile());
        } catch (IOException ex) {
            System.err.println("Monster health bar image unavailable: " + ex.getMessage());
        }
        return null;
    }

    private static BufferedImage loadBossSprite() {
        try (var stream = MonsterHealthBar.class.getResourceAsStream("/ui/boss_hp_bars_thin_transparent.png")) {
            if (stream != null) return ImageIO.read(stream);
            Path path = Path.of("res", "ui", "boss_hp_bars_thin_transparent.png");
            if (Files.isRegularFile(path)) return ImageIO.read(path.toFile());
        } catch (IOException ex) {
            System.err.println("Boss health bar image unavailable: " + ex.getMessage());
        }
        return null;
    }
}
