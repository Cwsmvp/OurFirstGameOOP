package entity;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Draws monster and boss health-bar art as an empty frame plus a clipped red fill. */
public final class MonsterHealthBar {
    private static final int SOURCE_WIDTH = 1024;
    private static final int SOURCE_HEIGHT = 341;
    private static final Rectangle MOB_RED_FILL = new Rectangle(121, 156, 783, 30);
    private static final Rectangle BOSS_RED_FILL = new Rectangle(71, 153, 882, 65);
    private static final BufferedImage SPRITE = loadUi("/ui/monster_hp_bar_new.png");
    private static final BufferedImage FRAME = loadUi("/ui/monster_hp_bar_new_frame.png");
    private static final BufferedImage BOSS_SPRITE = loadUi("/ui/boss_hp_bar_new.png");
    private static final BufferedImage BOSS_FRAME = loadUi("/ui/boss_hp_bar_new_frame.png");

    private MonsterHealthBar() {
    }

    public static void draw(Graphics2D g, int x, int y, int width, double fraction) {
        drawSingleBar(g, SPRITE, FRAME, MOB_RED_FILL, x, y, width, fraction);
    }

    /** Draws the boss's ornate bar art without changing its aspect ratio. */
    public static void drawBoss(Graphics2D g, int x, int y, int width, double fraction) {
        drawSingleBar(g, BOSS_SPRITE, BOSS_FRAME, BOSS_RED_FILL, x, y, width, fraction);
    }

    private static void drawSingleBar(Graphics2D g, BufferedImage sprite, BufferedImage frame,
                                      Rectangle fillRect, int x, int y, int width, double fraction) {
        if ((sprite == null && frame == null) || width <= 0) return;
        int height = Math.max(1, (int) Math.round(width * SOURCE_HEIGHT / (double) SOURCE_WIDTH));
        double amount = Math.max(0, Math.min(1, fraction));
        double sx = width / (double) SOURCE_WIDTH;
        double sy = height / (double) SOURCE_HEIGHT;
        int fillX = x + (int) Math.round(fillRect.x * sx);
        int fillY = y + (int) Math.round(fillRect.y * sy);
        int fillWidth = (int) Math.round(fillRect.width * sx * amount);
        int fillHeight = Math.max(1, (int) Math.round(fillRect.height * sy));

        RenderingHints oldHints = g.getRenderingHints();
        java.awt.Shape oldClip = g.getClip();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            if (frame != null) {
                g.drawImage(frame, x, y, width, height, null);
            }
            if (fillWidth > 0 && sprite != null) {
                g.clipRect(fillX, fillY, fillWidth, fillHeight);
                g.drawImage(sprite, x, y, width, height, null);
                g.setClip(oldClip);
            }
        } finally {
            g.setClip(oldClip);
            g.setRenderingHints(oldHints);
        }
    }

    private static BufferedImage loadUi(String resource) {
        try (var stream = MonsterHealthBar.class.getResourceAsStream(resource)) {
            if (stream != null) return ImageIO.read(stream);
            Path path = Path.of("res", resource.substring(1));
            if (Files.isRegularFile(path)) return ImageIO.read(path.toFile());
        } catch (IOException ex) {
            System.err.println("Boss health bar image unavailable (" + resource + "): " + ex.getMessage());
        }
        return null;
    }
}
