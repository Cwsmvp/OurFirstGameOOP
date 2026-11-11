package entity;

import Main.GamePanel;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

public class Oni extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    private static final String SPRITE_FOLDER = "Monster/Oni";
    private static final String SHEET_FILE = "Oni.png";

    private static final int SHEET_MIN_WIDTH = 460;
    private static final int SHEET_MIN_HEIGHT = 976;

    /*
     * Mỗi dòng:
     * { y0, y1, (x0, x1, anchorX) của từng frame }
     *
     * Tọa độ dựa trên sprite sheet Oni 460x976.
     * Các frame được cắt sát hình, không chia đều cột.
     */

    private static final int[][] ROWS = {

        // Dòng 1: Idle (8 frame)
        {4, 62,
            3, 56, 30,
            59, 112, 86,
            115, 166, 140,
            169, 224, 196,
            227, 284, 253,
            287, 344, 310,
            347, 402, 369,
            405, 457, 429
        },

        // Dòng 2: Walk (8 frame)
        {68, 126,
            4, 44, 25,
            47, 87, 67,
            92, 136, 114,
            141, 192, 166,
            195, 251, 222,
            254, 311, 281,
            314, 368, 340,
            371, 421, 396
        },

        // Dòng 3: Walk (5 frame)
        {132, 192,
            1, 45, 23,
            49, 89, 69,
            93, 131, 112,
            137, 173, 155,
            176, 214, 195
        },

        // Dòng 4: Attack (8 frame)
        {198, 284,
            2, 59, 30,
            62, 120, 91,
            123, 165, 144,
            168, 211, 189,
            214, 258, 236,
            261, 309, 284,
            312, 362, 337,
            367, 456, 410
        },

        // Dòng 5: Attack (5 frame)
        {287, 348,
            6, 95, 48,
            99, 167, 133,
            171, 239, 205,
            243, 310, 276,
            314, 369, 341
        },

        // Dòng 6: Run (8 frame)
        {354, 427,
            8, 53, 30,
            57, 101, 79,
            106, 151, 128,
            157, 202, 180,
            210, 254, 232,
            260, 304, 282,
            310, 355, 332,
            362, 409, 385
        },

        // Dòng 7: Hurt (4 frame)
        {432, 484,
            3, 58, 30,
            61, 117, 89,
            120, 175, 147,
            178, 232, 205
        },

        // Dòng 8: Hurt (4 frame)
        {489, 546,
            2, 60, 31,
            63, 122, 92,
            125, 187, 156,
            190, 252, 221
        },

        // Dòng 9: Hurt (4 frame)
        {551, 607,
            2, 58, 30,
            61, 121, 91,
            124, 185, 154,
            188, 248, 218
        },

        // Dòng 10: bỏ qua
        {612, 670},

        // Dòng 11: bỏ qua
        {674, 721},

        // Dòng 12: Dead (8 frame)
        {723, 784,
            1, 57, 29,
            60, 115, 87,
            118, 170, 144,
            173, 223, 198,
            226, 274, 250,
            277, 325, 301,
            328, 377, 352,
            381, 430, 405
        },

        // Dòng 13: Dead (8 frame)
        {789, 851,
            2, 51, 27,
            56, 105, 80,
            111, 156, 133,
            160, 207, 183,
            212, 258, 235,
            264, 311, 287,
            318, 366, 342,
            372, 431, 401
        },

        // Dòng 14: Dead (4 frame)
        {855, 910,
            4, 70, 37,
            77, 146, 111,
            154, 222, 188,
            228, 296, 262
        },

        // Dòng 15: bỏ qua
        {913, 962}
    };

    /*
     * Mỗi frame:
     * { x0, x1, anchorX, y0, y1 }
     */

    private static int[][] frames(int... rowNumbers) {

        java.util.ArrayList<int[]> list =
                new java.util.ArrayList<>();

        for (int row : rowNumbers) {

            int[] d = ROWS[row - 1];

            for (int k = 2; k + 2 < d.length; k += 3) {

                list.add(new int[] {
                    d[k],
                    d[k + 1],
                    d[k + 2],
                    d[0],
                    d[1]
                });
            }
        }

        return list.toArray(new int[0][]);
    }

    private static final int[][] IDLE = frames(1);
    private static final int[][] WALK = frames(2, 3);
    private static final int[][] ATTACK = frames(4, 5);
    private static final int[][] RUN = frames(6);
    private static final int[][] HURT = frames(7, 8, 9);
    private static final int[][] DEAD = frames(12, 13, 14);

    private BufferedImage sheet;

    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION
    // ==========================================

    private static final long IDLE_FRAME_MS = 150;
    private static final long WALK_FRAME_MS = 100;
    private static final long RUN_FRAME_MS = 70;
    private static final long ATTACK_FRAME_MS = 60;
    private static final long HURT_FRAME_MS = 70;
    private static final long DEAD_FRAME_MS = 100;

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
    // 3. KÍCH THƯỚC HIỂN THỊ
    // ==========================================

    private static final double DRAW_SCALE = 1.0;

    private static final boolean SMOOTH_SCALING = false;

    private static final int GROUND_OFFSET = 0;

    private static final double ATTACK_REACH =
            GamePanel.TILE_SIZE * 1.5;
    private final int oniBaseSpeed;
    // ==========================================
    // 4. CONSTRUCTOR
    // ==========================================

    public Oni(GamePanel gp, Player player, int x, int y) {

        this(gp, player, x, y, 2, 200, 20);
    }

    public Oni(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int speed,
            int maxHp,
            int damage
    ) {

        super(gp, player, x, y, speed, maxHp, damage);
        this.oniBaseSpeed = Math.max(1, speed);
        this.attackCooldown = 1000;

        this.hurtDuration = HURT_TIME_MS;

        this.deathAnimationDuration =
                DEAD.length * DEAD_FRAME_MS
                + DEAD_HOLD_MS
                + BLINK_TIME_MS;

        loadOniSprites();

        // Hitbox ôm sát model: tự đo từ frame idle
        if (sheet != null) {
            fitCombatHitboxToSheet(sheet, IDLE, DRAW_SCALE, 1.0);
        }
    }

    // ==========================================
    // 5. TẢI SPRITE
    // ==========================================

    private void loadOniSprites() {

        try {

            BufferedImage image;

            try (InputStream stream = openImage(SHEET_FILE)) {

                image = ImageIO.read(stream);
            }

            if (image == null) {

                throw new IOException(
                        SHEET_FILE + " không phải ảnh hợp lệ"
                );
            }

            if (image.getWidth() < SHEET_MIN_WIDTH
                    || image.getHeight() < SHEET_MIN_HEIGHT) {

                throw new IOException(
                        SHEET_FILE + " quá nhỏ. Yêu cầu tối thiểu "
                        + SHEET_MIN_WIDTH + "x" + SHEET_MIN_HEIGHT
                        + ", thực tế "
                        + image.getWidth() + "x"
                        + image.getHeight()
                );
            }

            sheet = image;

            spritesLoaded = true;

            System.out.println(
                    "Oni sprite loaded successfully!"
            );

        } catch (IOException | RuntimeException e) {

            System.err.println(
                    "Lỗi tải sprite Oni: " + e.getMessage()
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
                "res", "Monster", "Oni", fileName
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
    // 6. HƯỚNG TRÁI / PHẢI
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
    // 7. ĐỒNG BỘ ANIMATION
    // ==========================================

    private void syncStateTime() {

        if (state != lastState) {

            lastState = state;

            stateStartTime =
                    System.currentTimeMillis();
        }
    }

    private static int[] clampFrame(
            int[][] animation,
            long index
    ) {

        return animation[
                (int) Math.max(
                        0,
                        Math.min(index, animation.length - 1)
                )
        ];
    }

    private static int[] loopFrame(
            int[][] animation,
            long index
    ) {

        return animation[
                (int) (index % animation.length)
        ];
    }

    // ==========================================
    // 8. CHỌN FRAME
    // ==========================================

    private int[] getCurrentFrame(long now) {

        if (state == MonsterState.DEAD) {

            return clampFrame(
                    DEAD,
                    (now - deathStartTime) / DEAD_FRAME_MS
            );
        }

        if (state == MonsterState.HURT) {

            long elapsed =
                    now - hurtStartTime;

            return clampFrame(
                    HURT,
                    elapsed / HURT_FRAME_MS
            );
        }

        long elapsed =
                now - stateStartTime;

        switch (state) {

            case ATTACK:

                return loopFrame(
                        ATTACK,
                        elapsed / ATTACK_FRAME_MS
                );

            case CHASE:

                // Truy đuổi dùng Run
                if (speed > oniBaseSpeed) {

                    return loopFrame(
                            RUN,
                            elapsed / RUN_FRAME_MS
                    );
                }

                // Di chuyển cơ bản dùng Walk
                return loopFrame(
                        WALK,
                        elapsed / WALK_FRAME_MS
                );

            case IDLE:
            default:

                return loopFrame(
                        IDLE,
                        elapsed / IDLE_FRAME_MS
                );
        }
    }

    // ==========================================
    // 9. UPDATE
    // ==========================================

    @Override
    public void update() {

        if (state == MonsterState.DEAD || hp <= 0) {

            return;
        }

        // AI, di chuyển, tấn công và nhận sát thương
        // được kế thừa từ Monster
        super.update();

        updateSide();

        syncStateTime();
    }

    // ==========================================
    // 10. VÙNG TẤN CÔNG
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
    // 11. VẼ FRAME TRỰC TIẾP TỪ SHEET
    // ==========================================

    private void drawFrame(
            Graphics2D g2,
            int[] f,
            double groundX,
            double groundY
    ) {

        int w = f[1] - f[0] + 1;

        int h = f[4] - f[3] + 1;

        double anchorOffset =
                (f[2] - f[0]) * DRAW_SCALE;

        double drawW =
                w * DRAW_SCALE;

        double drawH =
                h * DRAW_SCALE;

        int dy1 =
                (int) Math.round(groundY - drawH);

        int dy2 =
                (int) Math.round(groundY);

        int dx1;
        int dx2;

        if (facingLeft) {

            // Sprite gốc quay trái
            dx1 = (int) Math.round(
                    groundX - anchorOffset
            );

            dx2 = (int) Math.round(
                    groundX - anchorOffset + drawW
            );

        } else {

            // Lật ngang khi quay phải
            dx1 = (int) Math.round(
                    groundX + anchorOffset
            );

            dx2 = (int) Math.round(
                    groundX + anchorOffset - drawW
            );
        }

        Object oldHint =
                g2.getRenderingHint(
                        RenderingHints.KEY_INTERPOLATION
                );

        g2.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                SMOOTH_SCALING
                        ? RenderingHints.VALUE_INTERPOLATION_BILINEAR
                        : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
        );

        g2.drawImage(
                sheet,
                dx1, dy1, dx2, dy2,
                f[0], f[3], f[1] + 1, f[4] + 1,
                null
        );

        g2.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                oldHint != null
                        ? oldHint
                        : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
        );
    }

    // ==========================================
    // 12. DRAW
    // ==========================================

    @Override
    public void draw(Graphics2D g2) {

        if (!spritesLoaded) {

            super.draw(g2);

            return;
        }

        long now =
                System.currentTimeMillis();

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

        int[] frame =
                getCurrentFrame(now);

        int tileSize =
                GamePanel.TILE_SIZE;

        // Điểm neo tại chân Oni
        double groundX =
                x + tileSize / 2.0;

        double groundY =
                y + tileSize + GROUND_OFFSET;

        drawFrame(
                g2,
                frame,
                groundX,
                groundY
        );
    }
}