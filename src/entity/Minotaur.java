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

public class Minotaur extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Minotaur dùng 5 ảnh dải ngang, mỗi frame 128x128 px,
     * đặt trong res/Monster/Minotaur/:
     *
     *   Attack.png  5 frame - tấn công
     *   Dead.png    5 frame - chết
     *   Hurt.png    3 frame - bị đánh
     *   Idle.png   10 frame - đứng yên
     *   Walk.png   12 frame - đi bộ / truy đuổi
     *
     * Sprite gốc quay sang PHẢI:
     *   - Hướng PHẢI: dùng nguyên frame gốc
     *   - Hướng TRÁI: lật ngang các frame (làm lúc tải)
     *   - Hướng LÊN / XUỐNG: dùng sprite trái hoặc phải
     *     theo hướng ngang gần nhất
     */

    private static final String SPRITE_FOLDER = "Monster/Minotaur";

    private static final String ATTACK_FILE = "Attack.png";
    private static final String DEAD_FILE = "Dead.png";
    private static final String HURT_FILE = "Hurt.png";
    private static final String IDLE_FILE = "Idle.png";
    private static final String WALK_FILE = "Walk.png";

    private static final int FRAME_SIZE = 128;

    private static final int ATTACK_COUNT = 5;
    private static final int DEAD_COUNT = 5;
    private static final int HURT_COUNT = 3;
    private static final int IDLE_COUNT = 10;
    private static final int WALK_COUNT = 12;

    // Vị trí thân Minotaur trong frame 128x128
    private static final int ANCHOR_X = 64;
    private static final int GROUND_Y = 127;

    private static final int SIDE_RIGHT = 0;
    private static final int SIDE_LEFT = 1;

    // Frame 0: chuẩn bị
    // Frame 1-2: giơ kiếm
    // Frame 3: vung kiếm gây sát thương
    // Frame 4: kết thúc đòn đánh
    private static final int[] ATTACK_ORDER = { 3, 4, 0, 1, 2 };

    // [0 = phải, 1 = trái][chỉ số frame]
    private final BufferedImage[][] attackFrames =
            new BufferedImage[2][ATTACK_COUNT];

    private final BufferedImage[][] deadFrames =
            new BufferedImage[2][DEAD_COUNT];

    private final BufferedImage[][] hurtFrames =
            new BufferedImage[2][HURT_COUNT];

    private final BufferedImage[][] idleFrames =
            new BufferedImage[2][IDLE_COUNT];

    private final BufferedImage[][] walkFrames =
            new BufferedImage[2][WALK_COUNT];

    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 150;
    private static final long WALK_FRAME_MS = 100;

    // Thời gian bị choáng khi trúng đòn
    private static final long HURT_TIME_MS = 300;

    // Animation chết: 5 frame x 150ms, nằm yên thêm DEAD_HOLD_MS,
    // rồi nhấp nháy BLINK_TIME_MS trước khi biến mất
    private static final long DEAD_FRAME_MS = 150;
    private static final long DEAD_HOLD_MS = 400;
    private static final long BLINK_TIME_MS = 600;

    private MonsterState lastState = MonsterState.IDLE;
    private long stateStartTime = System.currentTimeMillis();

    // Minotaur đang quay sang trái hay phải
    private boolean facingLeft = false;

    // ==========================================
    // 3. KÍCH THƯỚC HIỂN THỊ VÀ TẦM ĐÁNH
    // ==========================================

    // Giữ hệ số phóng to theo form Orc
    private static final double DRAW_SCALE = 0.75;

    // Chân Minotaur nằm thấp hơn đáy ô TILE_SIZE bao nhiêu pixel
    private static final int GROUND_OFFSET = 0;

    // Tầm đánh Minotaur
    private static final double ATTACK_REACH =
            GamePanel.TILE_SIZE * 1.75;

    // ==========================================
    // 4. CONSTRUCTOR
    // ==========================================

    public Minotaur(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 1, 350, 25);
    }

    public Minotaur(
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

        // Minotaur đánh chậm nhưng sát thương cao
        this.attackCooldown = 600;

        // Thời gian choáng và thời gian tồn tại sau khi chết
        this.hurtDuration = HURT_TIME_MS;

        this.deathAnimationDuration =
                DEAD_COUNT * DEAD_FRAME_MS
                + DEAD_HOLD_MS
                + BLINK_TIME_MS;

        loadMinotaurSprites();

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

    private void loadMinotaurSprites() {

        try {

            loadStrip(ATTACK_FILE, ATTACK_COUNT, attackFrames);
            loadStrip(DEAD_FILE, DEAD_COUNT, deadFrames);
            loadStrip(HURT_FILE, HURT_COUNT, hurtFrames);
            loadStrip(IDLE_FILE, IDLE_COUNT, idleFrames);
            loadStrip(WALK_FILE, WALK_COUNT, walkFrames);

            spritesLoaded = true;

            System.out.println("Minotaur sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite Minotaur: " + e.getMessage());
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
                "res", "Monster", "Minotaur", fileName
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

        if (strip.getWidth() < FRAME_SIZE * frameCount
                || strip.getHeight() < FRAME_SIZE) {

            throw new IOException(
                    fileName + " quá nhỏ. Yêu cầu tối thiểu "
                    + (FRAME_SIZE * frameCount) + "x" + FRAME_SIZE
                    + ", thực tế " + strip.getWidth() + "x" + strip.getHeight()
            );
        }

        for (int i = 0; i < frameCount; i++) {

            BufferedImage cell = strip.getSubimage(
                    i * FRAME_SIZE,
                    0,
                    FRAME_SIZE,
                    FRAME_SIZE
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

                BufferedImage[] frames = walkFrames[side];

                return frames[
                        (int) ((elapsed / WALK_FRAME_MS) % frames.length)
                ];
            }

            case ATTACK: {

                // Một vòng animation = một chu kỳ hồi chiêu
                // Frame vung kiếm xuất hiện tại mốc gây sát thương
                long cycle = elapsed / attackCooldown;
                long phase = elapsed % attackCooldown;

                int step = (int) (
                        phase * ATTACK_ORDER.length / attackCooldown
                );

                int index = ATTACK_ORDER[
                        Math.min(step, ATTACK_ORDER.length - 1)
                ];

                return attackFrames[side][index];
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

                BufferedImage[] frames = deadFrames[side];

                int index = (int) (
                        deadElapsed / DEAD_FRAME_MS
                );

                // Phát hết animation rồi giữ nguyên frame cuối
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

        // Không tải được sprite thì vẽ hình mặc định để vẫn thấy quái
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

        // Điểm neo ở chân Minotaur
        int centerX = x + tileSize / 2;
        int groundY = y + tileSize + GROUND_OFFSET;

        // Căn thân Minotaur vào giữa ô.
        // Frame lật ngang thì cột thân cũng đối xứng
        int anchor = facingLeft
                ? frame.getWidth() - (int) Math.round((ANCHOR_X + 1) * DRAW_SCALE)
                : (int) Math.round(ANCHOR_X * DRAW_SCALE);

        int drawX = centerX - anchor;
        int drawY = groundY - (int) Math.round(GROUND_Y * DRAW_SCALE);

        g2.drawImage(frame, drawX, drawY, null);
    }
}