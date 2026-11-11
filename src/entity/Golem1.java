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
// thêm hiệu ứng đòn đánh thường làm chậm 
public class Golem1 extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Golem dùng 5 ảnh dải ngang, mỗi frame 90x64 px, đặt trong res/Monster/Golem_1/:
     *
     *   Golem_1_idle.png    8 frame  - đứng yên
     *   Golem_1_walk.png   10 frame  - đuổi theo Player
     *   Golem_1_attack.png 11 frame  - đòn đập (0-5: giơ tay, 6-10: đập xuống)
     *   Golem_1_hurt.png    4 frame  - bị đánh
     *   Golem_1_die.png    13 frame  - chết (frame 13 trống nên chỉ dùng 12)
     *
     * Sprite gốc quay sang PHẢI:
     *   - Hướng PHẢI : dùng nguyên frame gốc
     *   - Hướng TRÁI : lật ngang các frame (làm lúc tải)
     */

    private static final String SPRITE_FOLDER = "Monster/Golem_1";

    private static final String IDLE_FILE = "Golem_1_idle.png";
    private static final String WALK_FILE = "Golem_1_walk.png";
    private static final String ATTACK_FILE = "Golem_1_attack.png";
    private static final String HURT_FILE = "Golem_1_hurt.png";
    private static final String DEAD_FILE = "Golem_1_die.png";

    private static final int FRAME_W = 90;
    private static final int FRAME_H = 64;

    private static final int IDLE_COUNT = 8;
    private static final int WALK_COUNT = 10;
    private static final int ATTACK_COUNT = 11;
    private static final int HURT_COUNT = 4;
    private static final int DEAD_COUNT = 12;

    // Vị trí thân golem trong frame 90x64:
    //   ANCHOR_X : cột giữa thân, GROUND_Y: dòng ngay dưới bàn chân
    private static final int ANCHOR_X = 44;
    private static final int GROUND_Y = 64;

    private static final int SIDE_RIGHT = 0;
    private static final int SIDE_LEFT = 1;

    // Frame 0-5: giơ tay | 6-10: đập xuống, đá vỡ văng ra
    // Phát bắt đầu từ frame đập (6) ngay tại mốc gây sát thương,
    // kết thúc bằng các frame giơ tay cho đòn kế tiếp
    private static final int[] ATTACK_ORDER = { 6, 7, 8, 9, 10, 0, 1, 2, 3, 4, 5 };

    // [0 = phải, 1 = trái][chỉ số frame]
    private final BufferedImage[][] idleFrames = new BufferedImage[2][IDLE_COUNT];
    private final BufferedImage[][] walkFrames = new BufferedImage[2][WALK_COUNT];
    private final BufferedImage[][] attackFrames = new BufferedImage[2][ATTACK_COUNT];
    private final BufferedImage[][] hurtFrames = new BufferedImage[2][HURT_COUNT];
    private final BufferedImage[][] deadFrames = new BufferedImage[2][DEAD_COUNT];

    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 150;
    private static final long WALK_FRAME_MS = 110;

    // Thời gian bị choáng khi trúng đòn (4 frame hurt, mỗi frame 100ms)
    private static final long HURT_TIME_MS = 400;

    // Animation chết: 12 frame x 120ms, nằm yên thêm DEAD_HOLD_MS,
    // rồi nhấp nháy BLINK_TIME_MS trước khi biến mất
    private static final long DEAD_FRAME_MS = 120;
    private static final long DEAD_HOLD_MS = 300;
    private static final long BLINK_TIME_MS = 600;

    private MonsterState lastState = MonsterState.IDLE;
    private long stateStartTime = System.currentTimeMillis();

    // Golem đang quay sang trái hay phải (sprite gốc quay sang phải)
    private boolean facingLeft = false;

    // ==========================================
    // 3. KÍCH THƯỚC HIỂN THỊ VÀ TẦM ĐÁNH
    // ==========================================

    // Hệ số phóng to sprite pixel-art. Dùng số nguyên 2.0, 3.0 cho nét đẹp nhất.
    private static final double DRAW_SCALE = 1.5;

    // Chân golem nằm thấp hơn đáy ô TILE_SIZE bao nhiêu pixel (chỉnh nếu bị lệch)
    private static final int GROUND_OFFSET = 0;

    // Tầm đánh tính từ tâm Golem đến tâm Player
    private static final double ATTACK_REACH = GamePanel.TILE_SIZE * 1.3;

    // ==========================================
    // 4. CONSTRUCTOR
    // ==========================================

    public Golem1(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 1, 300, 25);
    }

    public Golem1(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int speed,
            int maxHp,
            int damage
    ) {
        super(gp, player, x, y, speed, maxHp, damage);
        configureChaseSpeed(SLOW_CHASE_SPEED);

        // Golem chậm, trâu, đánh đau
        this.attackCooldown = 1100;

        this.hurtDuration = HURT_TIME_MS;
        this.deathAnimationDuration =
                DEAD_COUNT * DEAD_FRAME_MS + DEAD_HOLD_MS + BLINK_TIME_MS;

        loadGolemSprites();
    }

    // ==========================================
    // 5. TẢI SPRITE
    // ==========================================

    private void loadGolemSprites() {

        try {

            loadStrip(IDLE_FILE, IDLE_COUNT, idleFrames);
            loadStrip(WALK_FILE, WALK_COUNT, walkFrames);
            loadStrip(ATTACK_FILE, ATTACK_COUNT, attackFrames);
            loadStrip(HURT_FILE, HURT_COUNT, hurtFrames);
            loadStrip(DEAD_FILE, DEAD_COUNT, deadFrames);
            // Khớp hitbox với thân Golem (dùng frame idle hướng phải)
            fitCombatHitboxToSprite(
                idleFrames[SIDE_RIGHT],
                (int) Math.round(ANCHOR_X * DRAW_SCALE),
                (int) Math.round(GROUND_Y * DRAW_SCALE),
                1.0
            );
            spritesLoaded = true;

            System.out.println("Golem1 sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite Golem1: " + e.getMessage());
        }
    }

    private InputStream openImage(String fileName) throws IOException {

        InputStream stream =
                getClass().getResourceAsStream("/" + SPRITE_FOLDER + "/" + fileName);

        if (stream != null) {
            return stream;
        }

        Path path = Path.of("res", "Monster", "Golem_1", fileName);

        if (Files.isRegularFile(path)) {
            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName + " tại " + path.toAbsolutePath()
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

        if (strip.getWidth() < FRAME_W * frameCount
                || strip.getHeight() < FRAME_H) {

            throw new IOException(
                    fileName + " quá nhỏ. Yêu cầu tối thiểu "
                    + (FRAME_W * frameCount) + "x" + FRAME_H
                    + ", thực tế " + strip.getWidth() + "x" + strip.getHeight()
            );
        }

        for (int i = 0; i < frameCount; i++) {

            BufferedImage cell = strip.getSubimage(
                    i * FRAME_W,
                    0,
                    FRAME_W,
                    FRAME_H
            );

            BufferedImage right = scaleFrame(cell);

            destination[SIDE_RIGHT][i] = right;
            destination[SIDE_LEFT][i] = flipHorizontal(right);
        }
    }

    // ==========================================
    // 6. PHÓNG TO VÀ LẬT FRAME
    // ==========================================

    private static BufferedImage scaleFrame(BufferedImage src) {

        int w = (int) Math.round(src.getWidth() * DRAW_SCALE);
        int h = (int) Math.round(src.getHeight() * DRAW_SCALE);

        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);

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

        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);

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
                return frames[(int) ((elapsed / WALK_FRAME_MS) % frames.length)];
            }

            case ATTACK: {
                // Một vòng animation = một chu kỳ hồi chiêu; frame đập xuống
                // xuất hiện ngay tại mốc gây sát thương
                long phase = elapsed % attackCooldown;

                int step = (int) (phase * ATTACK_ORDER.length / attackCooldown);
                int index = ATTACK_ORDER[Math.min(step, ATTACK_ORDER.length - 1)];

                return attackFrames[side][index];
            }

            case HURT: {
                long hurtElapsed = now - hurtStartTime;

                BufferedImage[] frames = hurtFrames[side];
                int index = (int) (hurtElapsed * frames.length / hurtDuration);

                return frames[Math.max(0, Math.min(index, frames.length - 1))];
            }

            case DEAD: {
                long deadElapsed = now - deathStartTime;

                BufferedImage[] frames = deadFrames[side];
                int index = (int) (deadElapsed / DEAD_FRAME_MS);

                // Phát hết animation rồi giữ nguyên frame cuối (đống đá vụn)
                return frames[Math.max(0, Math.min(index, frames.length - 1))];
            }

            case IDLE:
            default: {
                BufferedImage[] frames = idleFrames[side];
                return frames[(int) ((elapsed / IDLE_FRAME_MS) % frames.length)];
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

        // Không tải được sprite thì vẽ hình tròn mặc định để vẫn thấy quái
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

        // Cập nhật mốc thời gian nếu trạng thái vừa đổi (ví dụ vừa bị đánh chết)
        syncStateTime();

        BufferedImage frame = getCurrentFrame();

        int tileSize = GamePanel.TILE_SIZE;

        // Điểm neo ở chân Golem
        int centerX = x + tileSize / 2;
        int groundY = y + tileSize + GROUND_OFFSET;

        // Căn thân golem vào giữa ô. Frame lật ngang thì cột thân cũng đối xứng
        int anchor = facingLeft
                ? frame.getWidth() - (int) Math.round((ANCHOR_X + 1) * DRAW_SCALE)
                : (int) Math.round(ANCHOR_X * DRAW_SCALE);

        int drawX = centerX - anchor;
        int drawY = groundY - (int) Math.round(GROUND_Y * DRAW_SCALE);

        g2.drawImage(frame, drawX, drawY, null);
    }
}
