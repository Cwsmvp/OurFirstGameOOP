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

public class BigMinotaur extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Sprite sheet BigMinotaur:
     *
     * Dòng 1     : Idle
     * Dòng 2, 3  : Walk
     * Dòng 4, 5  : Attack 1
     * Dòng 6     : Hurt
     * Dòng 7, 8  : Attack 2
     * Dòng 9, 10 : Dead
     *
     * Chỉ sử dụng 10 dòng đầu tiên.
     * Các dòng tiếp theo là frame lật, không sử dụng.
     *
     * Sprite gốc quay sang PHẢI:
     * - Phải: dùng frame gốc
     * - Trái: tự lật ngang frame
     */

    private static final String SPRITE_FOLDER =
            "Monster/BigMinotaur";

    private static final String SPRITE_FILE =
            "BigMinotaur.png";

    private static final int FRAME_SIZE = 96;

    private static final int TOTAL_ROWS = 10;

    // Số frame từng dòng
    private static final int[] FRAME_COUNTS = {
        5, 8, 5, 9, 5, 6, 9, 3, 3, 6
    };

    // Vị trí thân BigMinotaur trong frame 96x96
    private static final int ANCHOR_X = 48;
    private static final int GROUND_Y = 57;

    private static final int SIDE_RIGHT = 0;
    private static final int SIDE_LEFT = 1;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 150;
    private static final long WALK_FRAME_MS = 100;

    private static final long ATTACK_FRAME_MS = 100;

    private static final long HURT_FRAME_MS = 120;
    private static final long HURT_TIME_MS = 600;

    private static final long DEAD_FRAME_MS = 150;
    private static final long DEAD_HOLD_MS = 400;
    private static final long BLINK_TIME_MS = 600;

    private MonsterState lastState = MonsterState.IDLE;

    private long stateStartTime =
            System.currentTimeMillis();

    private boolean facingLeft = false;

    // ==========================================
    // 3. KÍCH THƯỚC HIỂN THỊ VÀ TẦM ĐÁNH
    // ==========================================

    // Chỉnh kích thước BigMinotaur tại đây
    private static final double DRAW_SCALE = 2.0;

    // Chân Monster lệch khỏi đáy ô bao nhiêu pixel
    private static final int GROUND_OFFSET = 0;

    // Tầm đánh tính từ tâm BigMinotaur đến tâm Player
    private static final double ATTACK_REACH =
            GamePanel.TILE_SIZE * 1.5;

    // ==========================================
    // 4. FRAME ANIMATION
    // ==========================================

    private final BufferedImage[][] idleFrames =
            new BufferedImage[2][FRAME_COUNTS[0]];

    private BufferedImage[][] walkFrames;

    private BufferedImage[][] attack1Frames;

    private BufferedImage[][] hurtFrames =
            new BufferedImage[2][FRAME_COUNTS[5]];

    private BufferedImage[][] attack2Frames;

    private BufferedImage[][] deadFrames;

    private boolean spritesLoaded = false;

    // ==========================================
    // 5. CONSTRUCTOR
    // ==========================================

    public BigMinotaur(
            GamePanel gp,
            Player player,
            int x,
            int y
    ) {
        this(gp, player, x, y, 3, 300, 20);
    }

    public BigMinotaur(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int speed,
            int maxHp,
            int damage
    ) {
        super(gp, player, x, y, speed, maxHp, damage);

        // BigMinotaur tấn công chậm, sát thương cao
        this.attackCooldown = 1400;

        this.hurtDuration = HURT_TIME_MS;

        this.deathAnimationDuration =
                FRAME_COUNTS[8] * DEAD_FRAME_MS
                + FRAME_COUNTS[9] * DEAD_FRAME_MS
                + DEAD_HOLD_MS
                + BLINK_TIME_MS;

        loadBigMinotaurSprites();

        // Hitbox ôm sát model: tự đo từ frame idle
        if (idleFrames[0][0] != null) {
            fitCombatHitboxToSprite(
                    idleFrames[0],
                    (int) Math.round(ANCHOR_X * DRAW_SCALE),
                    (int) Math.round(GROUND_Y * DRAW_SCALE),
                    1.0
            );
        }
    }

    // ==========================================
    // 6. TẢI SPRITE
    // ==========================================

    private void loadBigMinotaurSprites() {

        try {

            BufferedImage sheet = loadSpriteSheet();

            // Dòng 1: Idle
            loadRow(
                    sheet,
                    0,
                    FRAME_COUNTS[0],
                    idleFrames
            );

            // Dòng 2 + 3: Walk
            walkFrames = combineFrames(
                    loadRow(sheet, 1, FRAME_COUNTS[1]),
                    loadRow(sheet, 2, FRAME_COUNTS[2])
            );

            // Dòng 4 + 5: Attack 1
            attack1Frames = combineFrames(
                    loadRow(sheet, 3, FRAME_COUNTS[3]),
                    loadRow(sheet, 4, FRAME_COUNTS[4])
            );

            // Dòng 6: Hurt
            loadRow(
                    sheet,
                    5,
                    FRAME_COUNTS[5],
                    hurtFrames
            );

            // Dòng 7 + 8: Attack 2
            attack2Frames = combineFrames(
                    loadRow(sheet, 6, FRAME_COUNTS[6]),
                    loadRow(sheet, 7, FRAME_COUNTS[7])
            );

            // Dòng 9 + 10: Dead
            deadFrames = combineFrames(
                    loadRow(sheet, 8, FRAME_COUNTS[8]),
                    loadRow(sheet, 9, FRAME_COUNTS[9])
            );

            spritesLoaded = true;

            System.out.println(
                    "BigMinotaur sprite loaded successfully!"
            );

        } catch (IOException | RuntimeException e) {

            System.err.println(
                    "Lỗi tải BigMinotaur: "
                    + e.getMessage()
            );
        }
    }

    private BufferedImage loadSpriteSheet()
            throws IOException {

        InputStream stream =
                getClass().getResourceAsStream(
                        "/" + SPRITE_FOLDER
                        + "/" + SPRITE_FILE
                );

        if (stream == null) {

            Path path = Path.of(
                    "res",
                    "Monster",
                    "BigMinotaur",
                    SPRITE_FILE
            );

            if (Files.isRegularFile(path)) {

                stream = Files.newInputStream(path);

            } else {

                throw new IOException(
                        "Không tìm thấy "
                        + path.toAbsolutePath()
                );
            }
        }

        try (InputStream input = stream) {

            BufferedImage sheet =
                    ImageIO.read(input);

            if (sheet == null) {

                throw new IOException(
                        "Sprite sheet không hợp lệ"
                );
            }

            if (sheet.getHeight()
                    < FRAME_SIZE * TOTAL_ROWS) {

                throw new IOException(
                        "Sprite sheet không đủ 10 dòng"
                );
            }

            return sheet;
        }
    }

    // ==========================================
    // 7. CẮT FRAME
    // ==========================================

    /*
     * rowIndex bắt đầu từ 0.
     *
     * Ví dụ:
     * loadRow(sheet, 0, 5, idleFrames)
     * = dòng 1, lấy 5 frame.
     */

    private void loadRow(
            BufferedImage sheet,
            int rowIndex,
            int frameCount,
            BufferedImage[][] destination
    ) {

        for (int i = 0; i < frameCount; i++) {

            BufferedImage cell =
                    sheet.getSubimage(
                            i * FRAME_SIZE,
                            rowIndex * FRAME_SIZE,
                            FRAME_SIZE,
                            FRAME_SIZE
                    );

            BufferedImage right =
                    scaleFrame(cell);

            destination[SIDE_RIGHT][i] = right;

            destination[SIDE_LEFT][i] =
                    flipHorizontal(right);
        }
    }

    // Tải một dòng và trả về mảng frame
    private BufferedImage[][] loadRow(
            BufferedImage sheet,
            int rowIndex,
            int frameCount
    ) {

        BufferedImage[][] result =
                new BufferedImage[2][frameCount];

        loadRow(
                sheet,
                rowIndex,
                frameCount,
                result
        );

        return result;
    }

    // ==========================================
    // 8. GHÉP FRAME
    // ==========================================

    // Ghép hai dòng animation thành một dải frame
    private BufferedImage[][] combineFrames(
            BufferedImage[][] first,
            BufferedImage[][] second
    ) {

        int totalFrames =
                first[SIDE_RIGHT].length
                + second[SIDE_RIGHT].length;

        BufferedImage[][] result =
                new BufferedImage[2][totalFrames];

        for (int side = 0; side < 2; side++) {

            int index = 0;

            for (BufferedImage frame : first[side]) {

                result[side][index++] = frame;
            }

            for (BufferedImage frame : second[side]) {

                result[side][index++] = frame;
            }
        }

        return result;
    }

    // ==========================================
    // 9. PHÓNG TO VÀ LẬT FRAME
    // ==========================================

    private static BufferedImage scaleFrame(
            BufferedImage src
    ) {

        int width = (int) Math.round(
                src.getWidth() * DRAW_SCALE
        );

        int height = (int) Math.round(
                src.getHeight() * DRAW_SCALE
        );

        if (width == src.getWidth()
                && height == src.getHeight()) {

            return src;
        }

        BufferedImage out =
                new BufferedImage(
                        width,
                        height,
                        BufferedImage.TYPE_INT_ARGB
                );

        Graphics2D g = out.createGraphics();

        g.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
        );

        g.drawImage(
                src,
                0,
                0,
                width,
                height,
                null
        );

        g.dispose();

        return out;
    }

    private static BufferedImage flipHorizontal(
            BufferedImage src
    ) {

        int width = src.getWidth();
        int height = src.getHeight();

        BufferedImage out =
                new BufferedImage(
                        width,
                        height,
                        BufferedImage.TYPE_INT_ARGB
                );

        Graphics2D g = out.createGraphics();

        g.drawImage(
                src,
                width,
                0,
                -width,
                height,
                null
        );

        g.dispose();

        return out;
    }

    // ==========================================
    // 10. HƯỚNG TRÁI / PHẢI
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
    // 11. ĐỒNG BỘ ANIMATION
    // ==========================================

    private void syncStateTime() {

        if (state != lastState) {

            lastState = state;

            stateStartTime =
                    System.currentTimeMillis();
        }
    }

    // ==========================================
    // 12. LẤY FRAME HIỆN TẠI
    // ==========================================

    private BufferedImage getCurrentFrame() {

        int side = facingLeft
                ? SIDE_LEFT
                : SIDE_RIGHT;

        long now = System.currentTimeMillis();

        long elapsed =
                now - stateStartTime;

        switch (state) {

            case CHASE: {

                BufferedImage[] frames =
                        walkFrames[side];

                return frames[
                        (int) (
                                (elapsed / WALK_FRAME_MS)
                                % frames.length
                        )
                ];
            }

            case ATTACK: {

                // Mỗi chu kỳ luân phiên Attack 1 và Attack 2
                long cycle =
                        elapsed / attackCooldown;

                long phase =
                        elapsed % attackCooldown;

                BufferedImage[] frames =
                        (cycle % 2 == 0)
                        ? attack1Frames[side]
                        : attack2Frames[side];

                int index = (int) (
                        phase * frames.length
                        / attackCooldown
                );

                return frames[
                        Math.min(
                                index,
                                frames.length - 1
                        )
                ];
            }

            case HURT: {

                long hurtElapsed =
                        now - hurtStartTime;

                BufferedImage[] frames =
                        hurtFrames[side];

                int index = (int) (
                        hurtElapsed
                        * frames.length
                        / hurtDuration
                );

                return frames[
                        Math.max(
                                0,
                                Math.min(
                                        index,
                                        frames.length - 1
                                )
                        )
                ];
            }

            case DEAD: {

                long deadElapsed =
                        now - deathStartTime;

                BufferedImage[] frames =
                        deadFrames[side];

                int index = (int) (
                        deadElapsed / DEAD_FRAME_MS
                );

                return frames[
                        Math.max(
                                0,
                                Math.min(
                                        index,
                                        frames.length - 1
                                )
                        )
                ];
            }

            case IDLE:
            default: {

                BufferedImage[] frames =
                        idleFrames[side];

                return frames[
                        (int) (
                                (elapsed / IDLE_FRAME_MS)
                                % frames.length
                        )
                ];
            }
        }
    }

    // ==========================================
    // 13. UPDATE
    // ==========================================

    @Override
    public void update() {

        if (state == MonsterState.DEAD || hp <= 0) {
            return;
        }

        // AI, di chuyển và tấn công được xử lý trong Monster
        super.update();

        updateSide();

        syncStateTime();
    }

    // ==========================================
    // 14. VÙNG TẤN CÔNG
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
    // 15. DRAW
    // ==========================================

    private void drawMonster(Graphics2D g2) {

        if (state == MonsterState.DEAD) {

            long elapsed =
                    System.currentTimeMillis()
                    - deathStartTime;

            if (elapsed >= deathAnimationDuration) {
                return;
            }

            // Nhấp nháy ở giai đoạn cuối trước khi biến mất
            long blinkStart =
                    deathAnimationDuration - BLINK_TIME_MS;

            if (elapsed >= blinkStart
                    && ((elapsed - blinkStart)
                    / blinkInterval) % 2 != 0) {

                return;
            }
        }

        // Đồng bộ animation khi trạng thái thay đổi
        syncStateTime();

        BufferedImage frame =
                getCurrentFrame();

        if (frame == null) {
            return;
        }

        int tileSize =
                GamePanel.TILE_SIZE;

        // Tâm ô chứa BigMinotaur
        int centerX =
                x + tileSize / 2;

        // Đường chân BigMinotaur
        int groundY =
                y + tileSize + GROUND_OFFSET;

        // Căn thân theo hướng nhìn
        int anchor = facingLeft
                ? frame.getWidth()
                    - (int) Math.round(
                            (ANCHOR_X + 1) * DRAW_SCALE
                    )
                : (int) Math.round(
                        ANCHOR_X * DRAW_SCALE
                );

        int drawX = centerX - anchor;

        // Căn đáy model theo đường chân
        int drawY =
                groundY
                - (int) Math.round(
                        GROUND_Y * DRAW_SCALE
                );

        g2.drawImage(
                frame,
                drawX,
                drawY,
                null
        );
    }

    @Override
    public void draw(Graphics2D g2) {

        if (!spritesLoaded) {

            super.draw(g2);

            return;
        }

        drawMonster(g2);
    }
}