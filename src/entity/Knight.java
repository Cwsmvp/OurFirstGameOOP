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

public class Knight extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Knight dùng 6 ảnh dải ngang, mỗi frame 192x72 px,
     * đặt trong res/Monster/Knight/:
     *
     *   Knight_Attack1.png  4 frame - đòn đánh thứ nhất
     *   Knight_Attack2.png  4 frame - đòn đánh thứ hai
     *   Knight_Hurt.png     2 frame - bị đánh
     *   Knight_Idle.png     5 frame - đứng yên
     *   Knight_Run.png      5 frame - chạy
     *   Knight_Walk.png     6 frame - đi bộ
     *
     * Sprite gốc quay sang PHẢI:
     *   - Hướng PHẢI: dùng nguyên frame gốc
     *   - Hướng TRÁI: lật ngang các frame (làm lúc tải)
     *   - Hướng LÊN / XUỐNG: dùng trái/phải theo hướng ngang gần nhất
     *
     * Knight không có sprite Dead riêng nên sử dụng frame Hurt cuối.
     */

    private static final String SPRITE_FOLDER = "Monster/Knight";

    private static final String ATTACK1_FILE = "Knight_Attack1.png";
    private static final String ATTACK2_FILE = "Knight_Attack2.png";
    private static final String HURT_FILE = "Knight_Hurt.png";
    private static final String IDLE_FILE = "Knight_Idle.png";
    private static final String RUN_FILE = "Knight_Run.png";
    private static final String WALK_FILE = "Knight_Walk.png";

    // Kích thước mỗi frame sprite Knight
    private static final int FRAME_WIDTH = 192;
    private static final int FRAME_HEIGHT = 72;

    private static final int ATTACK_COUNT = 4;
    private static final int HURT_COUNT = 2;
    private static final int IDLE_COUNT = 5;
    private static final int RUN_COUNT = 5;
    private static final int WALK_COUNT = 6;

    // Vị trí thân Knight trong frame
    private static final int ANCHOR_X = 70;
    private static final int GROUND_Y = 71;

    private static final int SIDE_RIGHT = 0;
    private static final int SIDE_LEFT = 1;

    // [0 = phải, 1 = trái][chỉ số frame]
    private final BufferedImage[][] attack1Frames =
            new BufferedImage[2][ATTACK_COUNT];

    private final BufferedImage[][] attack2Frames =
            new BufferedImage[2][ATTACK_COUNT];

    private final BufferedImage[][] hurtFrames =
            new BufferedImage[2][HURT_COUNT];

    private final BufferedImage[][] idleFrames =
            new BufferedImage[2][IDLE_COUNT];

    private final BufferedImage[][] runFrames =
            new BufferedImage[2][RUN_COUNT];

    private final BufferedImage[][] walkFrames =
            new BufferedImage[2][WALK_COUNT];

    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 150;
    private static final long WALK_FRAME_MS = 80;
    private static final long RUN_FRAME_MS = 100;

    private static final long HURT_TIME_MS = 300;

    // Animation chết: sử dụng frame Hurt cuối,
    // nằm yên rồi nhấp nháy trước khi biến mất.
    private static final long DEAD_FRAME_MS = 150;
    private static final long DEAD_HOLD_MS = 400;
    private static final long BLINK_TIME_MS = 600;

    private MonsterState lastState = MonsterState.IDLE;
    private long stateStartTime = System.currentTimeMillis();

    // Knight đang quay sang trái hay phải
    private boolean facingLeft = false;

    // ==========================================
    // 3. KÍCH THƯỚC HIỂN THỊ VÀ TẦM ĐÁNH
    // ==========================================

    // Giữ hệ số phóng to theo form Orc
    private static final double DRAW_SCALE = 0.75;

    // Chân Knight nằm thấp hơn đáy ô TILE_SIZE bao nhiêu pixel
    private static final int GROUND_OFFSET = 0;

    // Tầm đánh Knight
    private static final double ATTACK_REACH =
            GamePanel.TILE_SIZE * 0.75;

    // ==========================================
    // 4. CONSTRUCTOR
    // ==========================================

    public Knight(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 1, 300, 25);
    }

    public Knight(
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

        // Knight đánh chậm nhưng sát thương cao
        this.attackCooldown = 500;

        // Thời gian choáng
        this.hurtDuration = HURT_TIME_MS;

        // Thời gian tồn tại sau khi chết
        this.deathAnimationDuration =
                HURT_COUNT * DEAD_FRAME_MS
                + DEAD_HOLD_MS
                + BLINK_TIME_MS;

        loadKnightSprites();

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
    // 5. TẢI SPRITE
    // ==========================================

    private void loadKnightSprites() {

        try {

            loadStrip(ATTACK1_FILE, ATTACK_COUNT, attack1Frames);
            loadStrip(ATTACK2_FILE, ATTACK_COUNT, attack2Frames);
            loadStrip(HURT_FILE, HURT_COUNT, hurtFrames);
            loadStrip(IDLE_FILE, IDLE_COUNT, idleFrames);
            loadStrip(RUN_FILE, RUN_COUNT, runFrames);
            loadStrip(WALK_FILE, WALK_COUNT, walkFrames);

            spritesLoaded = true;

            System.out.println("Knight sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite Knight: " + e.getMessage());
        }
    }

    private InputStream openImage(String fileName) throws IOException {

        InputStream stream =
                getClass().getResourceAsStream(
                        "/" + SPRITE_FOLDER + "/" + fileName
                );

        if (stream != null) {
            return stream;
        }

        Path path = Path.of(
                "res", "Monster", "Knight", fileName
        );

        if (Files.isRegularFile(path)) {
            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName
                + " tại " + path.toAbsolutePath()
        );
    }

    // Đọc một ảnh dải ngang rồi cắt thành các frame (phải + trái)
    private void loadStrip(
            String fileName,
            int frameCount,
            BufferedImage[][] destination
    ) throws IOException {

        BufferedImage strip;

        try (InputStream stream = openImage(fileName)) {
            strip = ImageIO.read(stream);
        }

        if (strip == null) {
            throw new IOException(fileName + " không phải ảnh hợp lệ");
        }

        if (strip.getWidth() < FRAME_WIDTH * frameCount
                || strip.getHeight() < FRAME_HEIGHT) {

            throw new IOException(
                    fileName + " quá nhỏ. Yêu cầu tối thiểu "
                    + (FRAME_WIDTH * frameCount) + "x" + FRAME_HEIGHT
                    + ", thực tế "
                    + strip.getWidth() + "x" + strip.getHeight()
            );
        }

        for (int i = 0; i < frameCount; i++) {

            BufferedImage cell = strip.getSubimage(
                    i * FRAME_WIDTH,
                    0,
                    FRAME_WIDTH,
                    FRAME_HEIGHT
            );

            BufferedImage right = scaleFrame(cell);

            destination[SIDE_RIGHT][i] = right;
            destination[SIDE_LEFT][i] = flipHorizontal(right);
        }
    }

    // ==========================================
    // 6. PHÓNG TO VÀ LẬT FRAME
    // ==========================================

    // Phóng to giữ nét pixel-art, kích thước không đổi thì dùng luôn ảnh gốc
    private static BufferedImage scaleFrame(BufferedImage src) {

        int w = (int) Math.round(src.getWidth() * DRAW_SCALE);
        int h = (int) Math.round(src.getHeight() * DRAW_SCALE);

        if (w == src.getWidth() && h == src.getHeight()) {
            return src;
        }

        BufferedImage out = new BufferedImage(
                w, h, BufferedImage.TYPE_INT_ARGB
        );

        Graphics2D g = out.createGraphics();

        g.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
        );

        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();

        return out;
    }

    private static BufferedImage flipHorizontal(BufferedImage src) {

        int w = src.getWidth();
        int h = src.getHeight();

        BufferedImage out = new BufferedImage(
                w, h, BufferedImage.TYPE_INT_ARGB
        );

        Graphics2D g = out.createGraphics();

        // Vẽ từ mép phải sang trái = lật ngang
        g.drawImage(src, w, 0, -w, h, null);
        g.dispose();

        return out;
    }

    // ==========================================
    // 7. HƯỚNG TRÁI / PHẢI
    // ==========================================

    // Chọn trái/phải theo thành phần ngang của hướng nhìn.
    // Vùng chết nhỏ ở giữa để không bị lật qua lại khi Player ở ngay trên/dưới.
    private void updateSide() {

        double horizontal = Math.cos(getFacingAngle());

        if (horizontal < -0.1) {
            facingLeft = true;
        } else if (horizontal > 0.1) {
            facingLeft = false;
        }
    }

    // ==========================================
    // 8. CHỌN FRAME HIỆN TẠI
    // ==========================================

    // Khi đổi trạng thái thì animation bắt đầu lại từ frame đầu
    private void syncStateTime() {

        if (state != lastState) {
            lastState = state;
            stateStartTime = System.currentTimeMillis();
        }
    }

    private BufferedImage getCurrentFrame() {

        int side = facingLeft ? SIDE_LEFT : SIDE_RIGHT;

        long now = System.currentTimeMillis();
        long elapsed = now - stateStartTime;

        switch (state) {

            case CHASE: {

                double dx = getPlayer().getX() - x;
                double dy = getPlayer().getY() - y;

                double distance = Math.sqrt(dx * dx + dy * dy);

                // Knight chạy khi Player ở xa, đi bộ khi đến gần
                if (distance > GamePanel.TILE_SIZE * 2.5) {

                    BufferedImage[] frames = runFrames[side];

                    return frames[
                            (int) ((elapsed / RUN_FRAME_MS) % frames.length)
                    ];

                } else {

                    BufferedImage[] frames = walkFrames[side];

                    return frames[
                            (int) ((elapsed / WALK_FRAME_MS) % frames.length)
                    ];
                }
            }

            case ATTACK: {

                // Một vòng animation = một chu kỳ hồi chiêu
                long cycle = elapsed / attackCooldown;
                long phase = elapsed % attackCooldown;

                int index = (int) (
                        phase * ATTACK_COUNT / attackCooldown
                );

                index = Math.min(index, ATTACK_COUNT - 1);

                // Luân phiên hai kiểu đánh
                BufferedImage[][] attackSet =
                        (cycle % 2 == 0)
                        ? attack1Frames
                        : attack2Frames;

                return attackSet[side][index];
            }

            case HURT: {

                // Tính từ lần trúng đòn gần nhất
                long hurtElapsed = now - hurtStartTime;

                BufferedImage[] frames = hurtFrames[side];

                int index = (int) (
                        hurtElapsed * frames.length / hurtDuration
                );

                return frames[
                        Math.max(0, Math.min(index, frames.length - 1))
                ];
            }

            case DEAD: {

                long deadElapsed = now - deathStartTime;

                BufferedImage[] frames = hurtFrames[side];

                int index = (int) (
                        deadElapsed / DEAD_FRAME_MS
                );

                // Sử dụng Hurt làm animation chết
                return frames[
                        Math.max(0, Math.min(index, frames.length - 1))
                ];
            }

            case IDLE:
            default: {

                BufferedImage[] frames = idleFrames[side];

                return frames[
                        (int) ((elapsed / IDLE_FRAME_MS) % frames.length)
                ];
            }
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

        // AI, di chuyển, tấn công, choáng và góc nhìn nằm trong Monster
        super.update();

        updateSide();

        // Nếu đổi trạng thái thì chạy lại animation
        syncStateTime();
    }

    // ==========================================
    // 10. VÙNG TẤN CÔNG
    // ==========================================

    @Override
    protected boolean isPlayerInAttackRange() {

        double dx = getPlayer().getX() - x;
        double dy = getPlayer().getY() - y;

        return Math.sqrt(dx * dx + dy * dy) <= ATTACK_REACH;
    }

    // ==========================================
    // 11. DRAW
    // ==========================================

    @Override
    public void draw(Graphics2D g2) {

        // Không tải được sprite thì vẽ hình mặc định
        if (!spritesLoaded) {
            super.draw(g2);
            return;
        }

        if (state == MonsterState.DEAD) {

            long elapsed = System.currentTimeMillis() - deathStartTime;

            if (elapsed >= deathAnimationDuration) {
                return;
            }

            // Nằm yên rồi nhấp nháy ở giai đoạn cuối trước khi biến mất
            long blinkStart = deathAnimationDuration - BLINK_TIME_MS;

            if (elapsed >= blinkStart
                    && ((elapsed - blinkStart) / blinkInterval) % 2 != 0) {
                return;
            }
        }

        // Cập nhật mốc thời gian nếu trạng thái vừa đổi
        syncStateTime();

        BufferedImage frame = getCurrentFrame();

        int tileSize = GamePanel.TILE_SIZE;

        // Điểm neo ở chân Knight
        int centerX = x + tileSize / 2;
        int groundY = y + tileSize + GROUND_OFFSET;

        // Căn thân Knight vào giữa ô.
        // Frame lật ngang thì cột thân cũng đối xứng
        int anchor = facingLeft
                ? frame.getWidth()
                        - (int) Math.round((ANCHOR_X + 1) * DRAW_SCALE)
                : (int) Math.round(ANCHOR_X * DRAW_SCALE);

        int drawX = centerX - anchor;
        int drawY = groundY - (int) Math.round(GROUND_Y * DRAW_SCALE);

        g2.drawImage(frame, drawX, drawY, null);
    }
}