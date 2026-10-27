package entity;

import Main.GamePanel;
import Main.KeyHandler;
import entity.weapons.Bow;
import entity.weapons.Weapon;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public class Player {
    private static final int FRAME_SIZE = 32;
    private static final int FRAME_COUNT = 4;
    private static final int ANIMATION_TICKS = 12;
    private static final double WALK_SPEED = 4;
    private static final double RUN_SPEED = 6;

    private final KeyHandler keyHandler;
    private final Weapon weapon;
    private final BufferedImage[][] idleFrames;
    private final BufferedImage[][] walkFrames;
    private double x = 100;
    private double y = 100;
    private Facing facing = Facing.DOWN;
    private boolean moving;
    private int animationTicks;
    private int animationFrame;

    public Player(KeyHandler keyHandler) {
        this.keyHandler = keyHandler;
        idleFrames = loadFrames("/player/Idle.png");
        walkFrames = loadFrames("/player/Walk.png");
        weapon = new Bow(GamePanel.TILE_SIZE);
    }

    private BufferedImage[][] loadFrames(String resourcePath) {
        BufferedImage[][] frames = new BufferedImage[Facing.values().length][FRAME_COUNT];
        try (InputStream stream = openImage(resourcePath)) {
            BufferedImage sheet = ImageIO.read(stream);
            if (sheet == null || sheet.getWidth() < FRAME_SIZE * Facing.values().length
                    || sheet.getHeight() < FRAME_SIZE * FRAME_COUNT) {
                throw new IOException(resourcePath + " phải là sprite sheet tối thiểu 128x128 pixel");
            }
            for (Facing direction : Facing.values()) {
                for (int frame = 0; frame < FRAME_COUNT; frame++) {
                    frames[direction.spriteColumn()][frame] = sheet.getSubimage(
                            direction.spriteColumn() * FRAME_SIZE, frame * FRAME_SIZE,
                            FRAME_SIZE, FRAME_SIZE);
                }
            }
        } catch (IOException exception) {
            System.err.println("Không thể nạp " + resourcePath + ": " + exception.getMessage());
        }
        return frames;
    }

    private InputStream openImage(String resourcePath) throws IOException {
        InputStream stream = Player.class.getResourceAsStream(resourcePath);
        if (stream != null) {
            return stream;
        }
        Path filePath = Path.of("res", resourcePath.substring(1));
        if (Files.isRegularFile(filePath)) {
            return Files.newInputStream(filePath);
        }
        throw new IOException("Không tìm thấy " + resourcePath + " trên classpath hoặc tại "
                + filePath.toAbsolutePath());
    }

    public void update() {
        int horizontal = (keyHandler.isRightPressed() ? 1 : 0) - (keyHandler.isLeftPressed() ? 1 : 0);
        int vertical = (keyHandler.isDownPressed() ? 1 : 0) - (keyHandler.isUpPressed() ? 1 : 0);
        boolean nextMoving = horizontal != 0 || vertical != 0;

        if (nextMoving != moving) {
            animationFrame = 0;
            animationTicks = 0;
        }
        moving = nextMoving;

        if (moving) {
            double speed = keyHandler.isRunPressed() ? RUN_SPEED : WALK_SPEED;
            double length = Math.hypot(horizontal, vertical);
            x += horizontal / length * speed;
            y += vertical / length * speed;
        }

        // Phím trái/phải luôn quyết định hướng mặt, kể cả khi đi chéo.
        int horizontalFacing = keyHandler.horizontalFacing();
        if (horizontalFacing < 0) {
            facing = Facing.LEFT;
        } else if (horizontalFacing > 0) {
            facing = Facing.RIGHT;
        } else if (moving) {
            if (vertical > 0) {
                facing = Facing.DOWN;
            } else if (vertical < 0) {
                facing = Facing.UP;
            }
        }

        animationTicks++;
        if (animationTicks >= ANIMATION_TICKS) {
            animationFrame = (animationFrame + 1) % FRAME_COUNT;
            animationTicks = 0;
        }
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public Facing getFacing() {
        return facing;
    }

    public boolean isMoving() {
        return moving;
    }

    public BufferedImage getCurrentFrame() {
        BufferedImage[][] frames = moving ? walkFrames : idleFrames;
        BufferedImage frame = frames[facing.spriteColumn()][animationFrame];
        return frame != null ? frame : idleFrames[facing.spriteColumn()][animationFrame];
    }

    public void draw(Graphics2D graphics) {
        int tileSize = GamePanel.TILE_SIZE;
        int drawSize = tileSize + 28;
        int drawOffset = (drawSize - tileSize) / 2;
        int drawX = (int) Math.round(x) - drawOffset;
        int drawY = (int) Math.round(y) - drawOffset;

        BufferedImage frame = getCurrentFrame();
        if (frame != null) {
            graphics.drawImage(frame, drawX, drawY, drawSize, drawSize, null);
        } else {
            graphics.setColor(Color.CYAN);
            graphics.fillOval(drawX, drawY, drawSize, drawSize);
        }

        int centerX = (int) Math.round(x + tileSize / 2.0);
        int centerY = (int) Math.round(y + tileSize / 2.0);
        weapon.draw(graphics, centerX, centerY, facing);
    }
}
