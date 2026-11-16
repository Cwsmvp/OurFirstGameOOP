package entity;

import Main.GamePanel;
import Main.KeyHandler;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public class Player {

    // ===== Cấu hình animation =====
    private static final int FRAME_SIZE = 32;
    private static final int FRAME_COUNT = 4;
    private static final double ANIMATION_SECONDS = 0.2;
    private static final double WALK_SPEED = 4;
    private static final double RUN_SPEED = 6;

    // ===== Hệ thống máu và khiên =====
    public static final int MAX_HP = 200;
    public int hp = MAX_HP;

    public static final int MAX_SHIELD = MAX_HP / 2;
    public int shield = MAX_SHIELD;
    private double incomingDamageReduction;

    private boolean firstShieldActivated = false;
    private BufferedImage shieldImage;

    // ===== Các thành phần của nhân vật =====
    private final KeyHandler keyHandler;
    private final BufferedImage[][] idleFrames;
    private final BufferedImage[][] walkFrames;

    private double x = 100;
    private double y = 100;
    private MovementResolver movementResolver;

    @FunctionalInterface
    public interface MovementResolver {
        /** Resolve motion of the character's top-left position against the world. */
        double[] move(double x, double y, double dx, double dy);
    }

    public void setMovementResolver(MovementResolver resolver) {
        movementResolver = resolver;
    }

    private Facing facing = Facing.DOWN;
    private boolean moving;
    private double animationTime;
    private int animationFrame;
    private double simulationTimeMillis;
    private double stunUntilMillis;

    // ===== Khởi tạo Player =====
    public Player(KeyHandler keyHandler) {
        this.keyHandler = keyHandler;

        idleFrames = loadFrames("/player/Idle.png");
        walkFrames = loadFrames("/player/Walk.png");
        shieldImage = loadShieldImage();
    }

    // ===== Tải ảnh khiên =====
    private BufferedImage loadShieldImage() {
        try (InputStream stream = openImage("/player/shield.png")) {
            BufferedImage image = ImageIO.read(stream);

            if (image == null) {
                throw new IOException("shield.png không phải ảnh hợp lệ");
            }

            return image;

        } catch (IOException exception) {
            System.err.println(
                "Không thể nạp ảnh khiên: " + exception.getMessage()
            );
            return null;
        }
    }

    // ===== Tải và cắt sprite sheet =====
    private BufferedImage[][] loadFrames(String resourcePath) {
        BufferedImage[][] frames =
                new BufferedImage[Facing.values().length][FRAME_COUNT];

        try (InputStream stream = openImage(resourcePath)) {
            BufferedImage sheet = ImageIO.read(stream);

            if (sheet == null
                    || sheet.getWidth() < FRAME_SIZE * Facing.values().length
                    || sheet.getHeight() < FRAME_SIZE * FRAME_COUNT) {

                throw new IOException(
                    resourcePath
                    + " phải là sprite sheet tối thiểu 128x128 pixel"
                );
            }

            for (Facing direction : Facing.values()) {
                for (int frame = 0; frame < FRAME_COUNT; frame++) {
                    frames[direction.spriteColumn()][frame] =
                            sheet.getSubimage(
                                direction.spriteColumn() * FRAME_SIZE,
                                frame * FRAME_SIZE,
                                FRAME_SIZE,
                                FRAME_SIZE
                            );
                }
            }

        } catch (IOException exception) {
            System.err.println(
                "Không thể nạp " + resourcePath
                + ": " + exception.getMessage()
            );
        }

        return frames;
    }

    // ===== Tìm file ảnh =====
    private InputStream openImage(String resourcePath)
            throws IOException {

        InputStream stream =
                Player.class.getResourceAsStream(resourcePath);

        if (stream != null) {
            return stream;
        }

        Path filePath =
                Path.of("res", resourcePath.substring(1));

        if (Files.isRegularFile(filePath)) {
            return Files.newInputStream(filePath);
        }

        throw new IOException(
            "Không tìm thấy " + resourcePath
            + " trên classpath hoặc tại "
            + filePath.toAbsolutePath()
        );
    }

    public void update(double deltaSeconds) {
        update(deltaSeconds, 1.0);
    }

    public void update(double deltaSeconds, double movementSpeedMultiplier) {
        simulationTimeMillis += Math.max(0, deltaSeconds) * 1000.0;
        boolean movementLocked = movementSpeedMultiplier <= 0 || isStunned();
        int horizontal = movementLocked ? 0
                : (keyHandler.isRightPressed() ? 1 : 0) - (keyHandler.isLeftPressed() ? 1 : 0);
        int vertical = movementLocked ? 0
                : (keyHandler.isDownPressed() ? 1 : 0) - (keyHandler.isUpPressed() ? 1 : 0);
        boolean nextMoving = horizontal != 0 || vertical != 0;

        if (nextMoving != moving) {
            animationFrame = 0;
            animationTime = 0;
        }

        moving = nextMoving;

        if (moving) {
            double speed = (keyHandler.isRunPressed() ? RUN_SPEED : WALK_SPEED) * movementSpeedMultiplier;
            double length = Math.hypot(horizontal, vertical);
            moveTo(x + horizontal / length * speed * deltaSeconds * 60.0,
                    y + vertical / length * speed * deltaSeconds * 60.0);
        }

        // Xác định hướng nhìn
        int horizontalFacing = movementLocked ? 0 : keyHandler.horizontalFacing();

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

        animationTime += deltaSeconds;
        if (animationTime >= ANIMATION_SECONDS) {
            animationFrame = (animationFrame + 1) % FRAME_COUNT;
            animationTime %= ANIMATION_SECONDS;
        }
    }

    // ===== Xử lý sát thương =====
    public void setIncomingDamageReduction(double fraction) {
        incomingDamageReduction = Math.max(0, Math.min(1, fraction));
    }

    public void takeDamage(int damage) {
        if (damage <= 0 || hp <= 0) {
            return;
        }

        damage = (int) Math.ceil(damage * (1 - incomingDamageReduction));
        if (damage <= 0) return;

        // Khiên hấp thụ sát thương trước
        int absorbedDamage = Math.min(shield, damage);
        shield -= absorbedDamage;

        // Phần sát thương còn lại trừ vào HP
        int remainingDamage = damage - absorbedDamage;
        hp = Math.max(0, hp - remainingDamage);

        // Bổ sung khiên một lần khi HP xuống dưới 50%
        if (hp > 0 && hp < MAX_HP / 2
                && !firstShieldActivated) {

            firstShieldActivated = true;
            shield = MAX_SHIELD;

            System.out.println("Khiên đã kích hoạt!");
        }
    }
    // đẩy lùi 
    public void knockback(int dx, int dy) {
        moveTo(Math.max(0, x + dx), Math.max(0, y + dy));
    }
    //stun 
    public void stun(long ms) {
        stunUntilMillis = Math.max(stunUntilMillis, simulationTimeMillis + Math.max(0, ms));
    }

    public boolean isStunned() {
        return simulationTimeMillis < stunUntilMillis;
    }

    // ===== Lấy tọa độ Player =====
    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    /** Position changes caused by a skill must go through WielderControl. */
    public void moveTo(double x, double y) {
        if (movementResolver != null) {
            double[] position = movementResolver.move(this.x, this.y, x - this.x, y - this.y);
            x = position[0];
            y = position[1];
        }
        this.x = x;
        this.y = y;
    }

    /** Direct teleportation bypassing walking collision resolvers. */
    public void teleport(double x, double y) {
        this.x = x;
        this.y = y;
    }

    public Facing getFacing() {
        return facing;
    }

    public boolean isMoving() {
        return moving;
    }

    // ===== Lấy frame hiện tại =====
    public BufferedImage getCurrentFrame() {
        BufferedImage[][] frames =
                moving ? walkFrames : idleFrames;

        BufferedImage frame =
                frames[facing.spriteColumn()][animationFrame];

        if (frame != null) {
            return frame;
        }

        return idleFrames[facing.spriteColumn()][animationFrame];
    }

    // ===== Vẽ khiên và nhân vật =====
    public void draw(Graphics2D graphics) {
        int tileSize = GamePanel.TILE_SIZE;
        int drawSize = tileSize + 36;
        int drawOffset = (drawSize - tileSize) / 2;

        int drawX = (int) Math.round(x) - drawOffset;
        int drawY = (int) Math.round(y) - drawOffset;

        int centerX =
                (int) Math.round(x + tileSize / 2.0);

        int centerY =
                (int) Math.round(y + tileSize / 2.0);

        // 1. Vẽ khiên trước để nhân vật nằm bên trong
        if (shield > 0 && shieldImage != null) {
            int shieldSize = drawSize + 8;

            int shieldX = centerX - shieldSize / 2;
            int shieldY = centerY - shieldSize / 2;

            graphics.drawImage(
                shieldImage,
                shieldX,
                shieldY,
                shieldSize,
                shieldSize,
                null
            );
        }

        // 2. Vẽ nhân vật
        BufferedImage frame = getCurrentFrame();

        if (frame != null) {
            graphics.drawImage(
                frame,
                drawX,
                drawY,
                drawSize,
                drawSize,
                null
            );
        } else {
            graphics.setColor(Color.CYAN);
            graphics.fillOval(
                drawX,
                drawY,
                drawSize,
                drawSize
            );
        }

    }
}
