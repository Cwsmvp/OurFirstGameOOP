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

public class Goblin extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Goblin dùng 5 ảnh dải ngang, mỗi frame 150x150 px,
     * đặt trong res/Monster/Goblin/:
     *
     *   Idle.png    4 frame - đứng yên (IDLE)
     *   Run.png     8 frame - chạy (CHASE)
     *   Hurt.png    4 frame - bị đánh (frame 1 là frame chớp trắng)
     *   Dead.png    4 frame - ngã ra sau rồi nằm yên
     *   Attack.png  8 frame - nhảy lên chém
     *
     * Đòn đánh (Attack.png):
     *   frame 0-5 : hạ thấp người, lấy đà
     *   frame 6-7 : lao tới chém, kèm vệt chém trắng (gây sát thương ở frame 6)
     *
     * Các frame dùng chung một điểm neo cố định trong ô 150x150, nên cú lao tới
     * ở frame 6-7 (người dịch về phía trước khoảng 16 px sprite) hiện đúng như
     * hoạt ảnh gốc.
     *
     * Sprite gốc quay sang PHẢI. Hướng TRÁI được lật ngang lúc vẽ
     * (không tạo thêm bản sao frame nên tốn ít bộ nhớ).
     */

    private static final String SPRITE_FOLDER = "Monster/Goblin";

    private static final String IDLE_FILE = "Idle.png";
    private static final String RUN_FILE = "Run.png";
    private static final String HURT_FILE = "Hurt.png";
    private static final String DEAD_FILE = "Dead.png";
    private static final String ATTACK_FILE = "Attack.png";

    private static final int FRAME_SIZE = 150;

    private static final int IDLE_COUNT = 4;
    private static final int RUN_COUNT = 8;
    private static final int HURT_COUNT = 4;
    private static final int DEAD_COUNT = 4;
    private static final int ATTACK_COUNT = 8;

    // Vị trí thân trong frame 150x150: giữa thân ở cột 74, mặt đất ở dòng 101
    private static final int ANCHOR_X = 74;
    private static final int GROUND_Y = 101;

    // Sprite dùng chung cho mọi Goblin, chỉ tải một lần
    private static BufferedImage[] idleFrames;
    private static BufferedImage[] runFrames;
    private static BufferedImage[] hurtFrames;
    private static BufferedImage[] deadFrames;
    private static BufferedImage[] attackFrames;

    private static boolean spritesLoaded = false;
    private static boolean loadAttempted = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 150;
    private static final long RUN_FRAME_MS = 70;

    private static final long HURT_TIME_MS = 300;

    // Đòn chém: frame 0-5 lấy đà (báo hiệu cho Player), frame 6-7 lao tới chém.
    // Gây sát thương ở đầu frame 6 (mốc 420ms)
    private static final int ATTACK_STRIKE_FRAME = 6;
    private static final long ATTACK_WINDUP_FRAME_MS = 70;
    private static final long ATTACK_STRIKE_FRAME_MS = 100;
    private static final long ATTACK_HIT_MS =
            ATTACK_STRIKE_FRAME * ATTACK_WINDUP_FRAME_MS;
    private static final long ATTACK_TOTAL_MS =
            ATTACK_HIT_MS
            + (ATTACK_COUNT - ATTACK_STRIKE_FRAME) * ATTACK_STRIKE_FRAME_MS
            + 100;

    // Nghỉ giữa hai đòn
    private static final long ATTACK_PAUSE_MS = 500;

    // Chết: 4 frame, nằm yên thêm DEAD_HOLD_MS rồi nhấp nháy BLINK_TIME_MS
    private static final long DEAD_FRAME_MS = 120;
    private static final long DEAD_HOLD_MS = 500;
    private static final long BLINK_TIME_MS = 600;

    // ==========================================
    // 3. HIỂN THỊ VÀ TẦM ĐÁNH
    // ==========================================

    // Thân gốc cao ~36 px: phóng 2 lần (số nguyên cho nét đẹp nhất)
    private static final double DRAW_SCALE = 1.0;

    private static final int GROUND_OFFSET = 0;

    // Vệt chém ở frame 6-7 vươn tới cột 119, tức cách giữa thân (cột 74) 45 px sprite gốc
    private static final double SLASH_REACH_SRC = 45;
    private static final double SLASH_REACH = SLASH_REACH_SRC * DRAW_SCALE;

    // Bắt đầu đánh khi Player vào trong 90% tầm chém
    private static final double ATTACK_START_RANGE = SLASH_REACH * 0.9;

    // Căn hàng trước khi đánh do Monster lo (đáy model hai bên cùng một đường ngang).
    // Lúc vệt chém ra, Player lệch hàng quá mức này thì né được; mức này lớn hơn
    // ALIGN_LEAVE_TOLERANCE nên Player đứng yên thì luôn bị trúng.
    private static final double HIT_VERTICAL =
            Math.max(GamePanel.TILE_SIZE * 0.5, ALIGN_LEAVE_TOLERANCE + 8);

    // Vệt chém quét quanh người nên Player lọt ra sau lưng một chút vẫn bị trúng
    private static final double BEHIND_TOLERANCE = GamePanel.TILE_SIZE * 0.6;

    // ==========================================
    // 4. TRẠNG THÁI RIÊNG
    // ==========================================

    private boolean attacking = false;
    private long attackStartTime = 0;
    private long attackEndTime = 0;
    private boolean hitApplied = false;

    // Goblin đang quay sang trái hay phải
    private boolean facingLeft = false;

    // ==========================================
    // 5. CONSTRUCTOR
    // ==========================================

    public Goblin(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 2, 40, 8);
    }

    public Goblin(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int speed,
            int maxHp,
            int damage
    ) {

        super(gp, player, x, y, speed, maxHp, damage);
        configureChaseSpeed(FAST_CHASE_SPEED);

        // Thời gian choáng
        this.hurtDuration = HURT_TIME_MS;

        // Thời gian tồn tại sau khi chết
        this.deathAnimationDuration =
                DEAD_COUNT * DEAD_FRAME_MS
                + DEAD_HOLD_MS
                + BLINK_TIME_MS;

        loadSpritesOnce();

        // Hitbox ôm sát model: tự đo từ frame idle (frame chưa phóng to)
        if (idleFrames != null && idleFrames.length > 0) {
            fitCombatHitboxToSprite(
                    idleFrames,
                    ANCHOR_X,
                    GROUND_Y,
                    DRAW_SCALE,
                    1.0
            );
        }
    }

    // ==========================================
    // 6. TẢI SPRITE
    // ==========================================

    private static synchronized void loadSpritesOnce() {

        if (loadAttempted) {
            return;
        }

        loadAttempted = true;

        try {

            idleFrames = loadStrip(IDLE_FILE, IDLE_COUNT);
            runFrames = loadStrip(RUN_FILE, RUN_COUNT);
            hurtFrames = loadStrip(HURT_FILE, HURT_COUNT);
            deadFrames = loadStrip(DEAD_FILE, DEAD_COUNT);
            attackFrames = loadStrip(ATTACK_FILE, ATTACK_COUNT);

            spritesLoaded = true;

            System.out.println("Goblin sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite Goblin: " + e.getMessage());
        }
    }

    private static InputStream openImage(String fileName) throws IOException {

        InputStream stream = Goblin.class.getResourceAsStream(
                "/" + SPRITE_FOLDER + "/" + fileName
        );

        if (stream != null) {
            return stream;
        }

        Path path = Path.of("res", "Monster", "Goblin", fileName);

        if (Files.isRegularFile(path)) {
            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName + " tại " + path.toAbsolutePath()
        );
    }

    // Đọc một ảnh dải ngang rồi cắt thành các frame 150x150
    private static BufferedImage[] loadStrip(
            String fileName,
            int frameCount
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
                    + ", thực tế "
                    + strip.getWidth() + "x" + strip.getHeight()
            );
        }

        BufferedImage[] frames = new BufferedImage[frameCount];

        for (int i = 0; i < frameCount; i++) {
            frames[i] = strip.getSubimage(
                    i * FRAME_SIZE, 0, FRAME_SIZE, FRAME_SIZE
            );
        }

        return frames;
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
    // 8. UPDATE
    // ==========================================

    @Override
    public void update() {

        if (state == MonsterState.DEAD || hp <= 0) {
            return;
        }

        // Cập nhật góc nhìn; đang chém thì khóa hướng trái/phải
        // để vệt chém không bị lật giữa chừng
        updateFacingDirection();

        if (!attacking) {
            updateSide();
        }

        if (state == MonsterState.ATTACK) {

            if (updateCombatEffects(FRAME_MS / 1000.0)) {
                return;
            }

            // Monster.attackPlayer() là private và đánh ngay lập tức nên
            // Goblin tự xử lý đòn chém để sát thương khớp với lúc lao tới
            updateAttack();

        } else {

            // AI của Monster xử lý di chuyển; sát thương thường không ngắt đòn.
            attacking = false;
            super.update();
        }
    }

    // ==========================================
    // 9. ĐÒN NHẢY CHÉM
    // ==========================================

    private void updateAttack() {

        long now = System.currentTimeMillis();

        // Đang nghỉ giữa hai đòn
        if (!attacking) {

            // Player chạy xa hoặc lệch hàng quá mức thì quay lại đuổi
            // (Monster sẽ căn hàng lại rồi chuyển sang ATTACK)
            if (!isPlayerInAttackRange()
                    || !isFeetAligned(ALIGN_LEAVE_TOLERANCE)) {
                state = MonsterState.CHASE;
                speed = chaseSpeed;
                return;
            }

            if (now - attackEndTime >= ATTACK_PAUSE_MS) {
                attacking = true;
                attackStartTime = now;
                hitApplied = false;
            }

            return;
        }

        long elapsed = now - attackStartTime;

        // Frame lao tới chém: tính trúng / trượt một lần
        if (!hitApplied && elapsed >= ATTACK_HIT_MS) {
            hitApplied = true;
            applySlashDamage();
        }

        if (elapsed >= ATTACK_TOTAL_MS) {
            attacking = false;
            attackEndTime = now;
        }
    }

    private void applySlashDamage() {

        double half = GamePanel.TILE_SIZE / 2.0;

        double dx = getPlayer().getX() - x;

        // Chênh lệch dọc giữa đáy model Player và đáy model Goblin (theo Monster)
        double dy = getFeetDy();

        double forward = dx * (facingLeft ? -1 : 1);

        // Player nhảy hẳn ra sau lưng thì không bị chém
        if (forward < -BEHIND_TOLERANCE) {
            return;
        }

        // Player bước lệch hàng thì né được
        if (Math.abs(dy) > HIT_VERTICAL) {
            return;
        }

        // Quá tầm chém
        if (Math.sqrt(dx * dx + dy * dy) > SLASH_REACH + half * 0.5) {
            return;
        }

        getPlayer().takeDamage(getCurrentAttackDamage());
    }

    // ==========================================
    // 10. VÙNG TẤN CÔNG
    // ==========================================

    // Chỉ xét khoảng cách: Player trong tầm chém thì Monster sẽ căn hàng
    // (requiresFeetAlignment() mặc định true) rồi mới chuyển sang ATTACK
    @Override
    protected boolean isPlayerInAttackRange() {

        double dx = getPlayer().getX() - x;
        double dy = getPlayer().getY() - y;

        return Math.sqrt(dx * dx + dy * dy) <= ATTACK_START_RANGE;
    }

    // ==========================================
    // 11. CHỌN FRAME HIỆN TẠI
    // ==========================================

    private static int clamp(int index, int length) {
        return Math.max(0, Math.min(index, length - 1));
    }

    private BufferedImage getCurrentFrame(long now) {

        switch (state) {

            case CHASE:
                return runFrames[(int) ((now / RUN_FRAME_MS) % runFrames.length)];

            case ATTACK: {

                if (attacking) {

                    long t = now - attackStartTime;

                    int index;

                    if (t < ATTACK_HIT_MS) {
                        // Lấy đà
                        index = (int) (t / ATTACK_WINDUP_FRAME_MS);
                    } else {
                        // Lao tới chém
                        index = ATTACK_STRIKE_FRAME
                                + (int) ((t - ATTACK_HIT_MS) / ATTACK_STRIKE_FRAME_MS);
                    }

                    return attackFrames[clamp(index, attackFrames.length)];
                }

                // Nghỉ giữa hai đòn
                return idleFrames[(int) ((now / IDLE_FRAME_MS) % idleFrames.length)];
            }

            case HURT: {

                // Tính từ lần trúng đòn gần nhất
                long hurtElapsed = now - hurtStartTime;

                int index = (int) (hurtElapsed * hurtFrames.length / hurtDuration);

                return hurtFrames[clamp(index, hurtFrames.length)];
            }

            case DEAD: {

                int index = (int) ((now - deathStartTime) / DEAD_FRAME_MS);

                // Phát hết animation rồi giữ nguyên frame cuối (nằm trên đất)
                return deadFrames[clamp(index, deadFrames.length)];
            }

            case IDLE:
            default:
                return idleFrames[(int) ((now / IDLE_FRAME_MS) % idleFrames.length)];
        }
    }

    // ==========================================
    // 12. DRAW
    // ==========================================

    @Override
    public void draw(Graphics2D g2) {

        // Không tải được sprite thì vẽ hình mặc định
        if (!spritesLoaded) {
            super.draw(g2);
            return;
        }

        long now = System.currentTimeMillis();

        if (state == MonsterState.DEAD) {

            long elapsed = now - deathStartTime;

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

        BufferedImage frame = getCurrentFrame(now);

        int tileSize = GamePanel.TILE_SIZE;

        int w = (int) Math.round(FRAME_SIZE * DRAW_SCALE);
        int h = (int) Math.round(FRAME_SIZE * DRAW_SCALE);

        // Điểm neo ở chân Goblin, giữa ô
        int centerX = x + tileSize / 2;
        int groundY = y + tileSize + GROUND_OFFSET;

        int anchor = (int) Math.round(ANCHOR_X * DRAW_SCALE);
        int top = groundY - (int) Math.round(GROUND_Y * DRAW_SCALE);

        Object oldHint = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);

        // Giữ nét pixel-art khi phóng to
        g2.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
        );

        if (facingLeft) {
            // Chiều rộng âm = lật ngang; x là mép PHẢI của ảnh
            g2.drawImage(frame, centerX + anchor, top, -w, h, null);
        } else {
            g2.drawImage(frame, centerX - anchor, top, w, h, null);
        }

        if (oldHint != null) {
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldHint);
        }
    }
}