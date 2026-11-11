package entity;

import Main.GamePanel;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

public class KingOni extends Monster {

    // ==========================================
    // 1. SPRITE SHEET
    // ==========================================

    private static final String SPRITE_FOLDER = "Monster/KingOni";
    private static final String SPRITE_FILE = "KingOni.png";

    private static final int SHEET_WIDTH = 460;
    private static final int SHEET_HEIGHT = 768;

    /*
     * Mỗi frame:
     * { x0, x1, anchorX, y0, y1 }
     *
     * x1, y1 là tọa độ kết thúc, không bao gồm pixel cuối.
     * anchorX là điểm neo theo trục X, tính từ x0.
     */

    private static class Frame {

        final int x0;
        final int x1;
        final int anchorX;
        final int y0;
        final int y1;

        Frame(
                int x0,
                int x1,
                int anchorX,
                int y0,
                int y1
        ) {

            this.x0 = x0;
            this.x1 = x1;
            this.anchorX = anchorX;
            this.y0 = y0;
            this.y1 = y1;
        }

        int getWidth() {
            return x1 - x0;
        }

        int getHeight() {
            return y1 - y0;
        }
    }

    private static Frame f(
            int x0,
            int x1,
            int anchorX,
            int y0,
            int y1
    ) {

        return new Frame(
                x0, x1, anchorX, y0, y1
        );
    }

    // ==========================================
    // 2. IDLE - DÒNG 1
    // ==========================================

    private static final Frame[] IDLE = {

        f(3, 57, 39, 1, 61),
        f(59, 113, 39, 1, 61),
        f(115, 167, 37, 1, 61),
        f(169, 225, 41, 1, 61),
        f(227, 285, 42, 2, 61),
        f(287, 345, 42, 2, 61),
        f(347, 403, 40, 2, 61),
        f(405, 458, 38, 2, 61)
    };

    // ==========================================
    // 3. WALK - DÒNG 2, 3
    // ==========================================

    private static final Frame[] WALK = {

        // Dòng 2
        f(2, 43, 29, 66, 127),
        f(45, 86, 29, 66, 126),
        f(90, 135, 32, 65, 126),
        f(139, 191, 37, 65, 126),
        f(193, 250, 40, 65, 126),
        f(252, 310, 41, 66, 127),
        f(312, 367, 39, 67, 127),
        f(369, 420, 36, 67, 127),

        // Dòng 3
        f(2, 47, 32, 135, 195),
        f(50, 91, 29, 134, 195),
        f(96, 135, 27, 133, 195),
        f(142, 179, 25, 132, 195),
        f(182, 221, 26, 133, 195)
    };

    // ==========================================
    // 4. ATTACK - DÒNG 4, 5
    // ==========================================

    private static final Frame[] ATTACK = {

        // Dòng 4
        f(2, 60, 40, 220, 280),
        f(62, 121, 40, 219, 280),
        f(123, 166, 30, 208, 280),
        f(168, 212, 30, 210, 280),
        f(214, 259, 30, 211, 280),
        f(261, 310, 32, 211, 280),
        f(312, 362, 32, 200, 280),

        // Frame cuối có hiệu ứng đánh rộng
        f(371, 455, 48, 200, 281),

        // Dòng 5
        f(16, 92, 48, 317, 371),
        f(111, 183, 35, 319, 370),
        f(187, 256, 35, 321, 371),
        f(260, 328, 34, 315, 368),
        f(331, 387, 30, 311, 368)
    };

    // ==========================================
    // 5. RUN - DÒNG 6
    // ==========================================

    private static final Frame[] RUN = {

        f(3, 49, 32, 386, 456),
        f(51, 96, 31, 389, 458),
        f(99, 145, 32, 391, 460),
        f(147, 193, 32, 392, 460),
        f(196, 241, 31, 389, 457),
        f(244, 289, 31, 392, 458),
        f(291, 337, 32, 390, 459),
        f(339, 387, 33, 388, 458)
    };

    // ==========================================
    // 6. HURT - DÒNG 7, 8
    // ==========================================

    private static final Frame[] HURT = {

        // Dòng 7
        f(2, 58, 39, 463, 519),
        f(60, 117, 40, 463, 519),
        f(119, 175, 39, 464, 519),
        f(177, 232, 38, 465, 519),

        // Dòng 8
        f(2, 61, 41, 523, 580),
        f(63, 123, 41, 524, 580),
        f(125, 188, 42, 526, 580),
        f(190, 253, 42, 528, 580)
    };

    // ==========================================
    // 7. DEAD - DÒNG 9
    // ==========================================

    private static final Frame[] DEAD = {

        f(2, 50, 33, 589, 641),
        f(52, 100, 33, 589, 641),
        f(102, 149, 32, 588, 641),
        f(151, 198, 32, 587, 641),
        f(200, 247, 32, 588, 641),
        f(249, 296, 32, 589, 641)
    };

    // Dòng 10, 11 bỏ qua

    private BufferedImage sheet;

    private boolean spritesLoaded = false;

    // ==========================================
    // 8. ANIMATION TIME
    // ==========================================

    private static final long IDLE_FRAME_MS = 150;

    private static final long WALK_FRAME_MS = 100;

    private static final long RUN_FRAME_MS = 75;

    private static final long ATTACK_FRAME_MS = 65;

    private static final long HURT_FRAME_MS = 70;

    private static final long DEAD_FRAME_MS = 130;

    private static final long DEAD_HOLD_MS = 400;

    private static final long BLINK_TIME_MS = 600;

    private static final long HURT_TIME_MS =
            HURT.length * HURT_FRAME_MS;

    private MonsterState lastState = MonsterState.IDLE;

    private long stateStartTime =
            System.currentTimeMillis();

    // Sprite gốc quay sang trái
    private boolean facingLeft = true;

    // ==========================================
    // 9. KÍCH THƯỚC
    // ==========================================

    private static final double DRAW_SCALE = 1.5;

    private static final int GROUND_OFFSET = 0;

    private static final double ATTACK_REACH =
            GamePanel.TILE_SIZE * 2.0;

    private final int kingOniBaseSpeed;

    // ==========================================
    // 10. CONSTRUCTOR
    // ==========================================

    public KingOni(
            GamePanel gp,
            Player player,
            int x,
            int y
    ) {

        this(gp, player, x, y, 2, 500, 35);
    }

    public KingOni(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int speed,
            int maxHp,
            int damage
    ) {

        super(gp, player, x, y, speed, maxHp, damage);
        configureChaseSpeed(STANDARD_CHASE_SPEED);

        this.kingOniBaseSpeed = Math.max(1, speed);

        this.attackCooldown = 900;

        this.hurtDuration = HURT_TIME_MS;

        this.deathAnimationDuration =
                DEAD.length * DEAD_FRAME_MS
                + DEAD_HOLD_MS
                + BLINK_TIME_MS;

        loadKingOniSprites();

        // Hitbox ôm sát model: tự đo từ frame idle
        if (sheet != null) {
            int[][] kingOniIdleRects = new int[IDLE.length][];

            for (int k = 0; k < IDLE.length; k++) {
                Frame idleFrame = IDLE[k];

                // Frame này có x1, y1 không bao gồm pixel cuối; anchorX tính từ x0
                kingOniIdleRects[k] = new int[] {
                    idleFrame.x0,
                    idleFrame.x1 - 1,
                    idleFrame.x0 + idleFrame.anchorX,
                    idleFrame.y0,
                    idleFrame.y1 - 1
                };
            }

            fitCombatHitboxToSheet(sheet, kingOniIdleRects, DRAW_SCALE, 1.0);
        }
    }

    // ==========================================
    // 11. LOAD SPRITE
    // ==========================================

    private void loadKingOniSprites() {

        try {

            try (InputStream stream = openImage(SPRITE_FILE)) {

                sheet = ImageIO.read(stream);
            }

            if (sheet == null) {

                throw new IOException(
                        SPRITE_FILE + " không phải ảnh hợp lệ"
                );
            }

            if (sheet.getWidth() != SHEET_WIDTH
                    || sheet.getHeight() != SHEET_HEIGHT) {

                throw new IOException(
                        "Kích thước sprite yêu cầu "
                        + SHEET_WIDTH + "x" + SHEET_HEIGHT
                        + ", thực tế "
                        + sheet.getWidth() + "x"
                        + sheet.getHeight()
                );
            }

            spritesLoaded = true;

            System.out.println(
                    "King Oni sprite loaded successfully!"
            );

        } catch (IOException | RuntimeException e) {

            System.err.println(
                    "Lỗi tải sprite King Oni: "
                    + e.getMessage()
            );
        }
    }

    private InputStream openImage(String fileName)
            throws IOException {

        InputStream stream =
                getClass().getResourceAsStream(
                        "/" + SPRITE_FOLDER + "/" + fileName
                );

        if (stream != null) {

            return stream;
        }

        Path path = Path.of(
                "res",
                "Monster",
                "KingOni",
                fileName
        );

        if (Files.isRegularFile(path)) {

            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName
                + " tại " + path.toAbsolutePath()
        );
    }

    // ==========================================
    // 12. UPDATE HƯỚNG
    // ==========================================

    private void updateSide() {

        double horizontal =
                Math.cos(getFacingAngle());

        if (horizontal < -0.1) {

            facingLeft = true;

        } else if (horizontal > 0.1) {

            facingLeft = false;
        }
    }

    // ==========================================
    // 13. ĐỒNG BỘ ANIMATION
    // ==========================================

    private void syncStateTime() {

        if (state != lastState) {

            lastState = state;

            stateStartTime =
                    System.currentTimeMillis();
        }
    }

    // ==========================================
    // 14. LẤY FRAME
    // ==========================================

    private Frame loopFrame(
            Frame[] animation,
            long index
    ) {

        return animation[
                (int) (index % animation.length)
        ];
    }

    private Frame clampFrame(
            Frame[] animation,
            long index
    ) {

        int frameIndex = (int) Math.max(
                0,
                Math.min(
                        index,
                        animation.length - 1
                )
        );

        return animation[frameIndex];
    }

    private Frame getCurrentFrame() {

        long now = System.currentTimeMillis();

        long elapsed = now - stateStartTime;

        switch (state) {

            case IDLE:

                return loopFrame(
                        IDLE,
                        elapsed / IDLE_FRAME_MS
                );

            case CHASE:

                if (speed > kingOniBaseSpeed) {

                    return loopFrame(
                            RUN,
                            elapsed / RUN_FRAME_MS
                    );
                }

                return loopFrame(
                        WALK,
                        elapsed / WALK_FRAME_MS
                );

            case ATTACK:

                return loopFrame(
                        ATTACK,
                        elapsed / ATTACK_FRAME_MS
                );

            case HURT:

                return clampFrame(
                        HURT,
                        (now - hurtStartTime) / HURT_FRAME_MS
                );

            case DEAD:

                return clampFrame(
                        DEAD,
                        (now - deathStartTime) / DEAD_FRAME_MS
                );

            default:

                return IDLE[0];
        }
    }

    // ==========================================
    // 15. UPDATE
    // ==========================================

    @Override
    public void update() {

        if (state == MonsterState.DEAD || hp <= 0) {

            return;
        }

        super.update();

        updateSide();

        syncStateTime();
    }

    // ==========================================
    // 16. TẦM ĐÁNH
    // ==========================================

    @Override
    protected boolean isPlayerInAttackRange() {

        double dx =
                getPlayer().getX() - x;

        double dy =
                getPlayer().getY() - y;

        return Math.sqrt(
                dx * dx + dy * dy
        ) <= ATTACK_REACH;
    }

    // ==========================================
    // 17. DRAW FRAME - CẮT TRỰC TIẾP TỪ SHEET
    // ==========================================

    private void drawFrame(
            Graphics2D g2,
            Frame frame,
            int centerX,
            int groundY
    ) {

        int drawWidth =
                (int) Math.round(
                        frame.getWidth() * DRAW_SCALE
                );

        int drawHeight =
                (int) Math.round(
                        frame.getHeight() * DRAW_SCALE
                );

        int anchor =
                (int) Math.round(
                        frame.anchorX * DRAW_SCALE
                );

        // Sprite gốc quay trái
        if (!facingLeft) {

            anchor = drawWidth - anchor;
        }

        int drawX =
                centerX - anchor;

        int drawY =
                groundY - drawHeight;

        int dx1 = drawX;

        int dx2 = drawX + drawWidth;

        // Lật ngang trực tiếp khi quay phải
        if (!facingLeft) {

            dx1 = drawX + drawWidth;

            dx2 = drawX;
        }

        g2.drawImage(
                sheet,

                dx1,
                drawY,
                dx2,
                drawY + drawHeight,

                frame.x0,
                frame.y0,
                frame.x1,
                frame.y1,

                null
        );
    }

    // ==========================================
    // 18. DRAW
    // ==========================================

    @Override
    public void draw(Graphics2D g2) {

        if (!spritesLoaded) {

            super.draw(g2);

            return;
        }

        long now =
                System.currentTimeMillis();

        // --------------------------------------
        // Hiệu ứng chết
        // --------------------------------------

        if (state == MonsterState.DEAD) {

            long elapsed =
                    now - deathStartTime;

            if (elapsed >= deathAnimationDuration) {

                return;
            }

            long blinkStart =
                    deathAnimationDuration - BLINK_TIME_MS;

            if (elapsed >= blinkStart
                    && ((elapsed - blinkStart)
                    / blinkInterval) % 2 != 0) {

                return;
            }
        }

        syncStateTime();

        Frame frame =
                getCurrentFrame();

        int tileSize =
                GamePanel.TILE_SIZE;

        int centerX =
                x + tileSize / 2;

        int groundY =
                y + tileSize + GROUND_OFFSET;

        drawFrame(
                g2,
                frame,
                centerX,
                groundY
        );
    }
}