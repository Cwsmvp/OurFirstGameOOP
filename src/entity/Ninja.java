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

public class Ninja extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Ninja dùng 5 ảnh dải ngang, mỗi frame 128x128 px,
     * đặt trong res/Monster/Ninja/:
     *
     *   Ninja_Walk.png    10 frame - đi (CHASE)
     *   Ninja_Idle.png     8 frame - đứng yên (IDLE)
     *   Ninja_Hurt.png     4 frame - bị đánh
     *   Ninja_Dead.png    14 frame - chết
     *   Ninja_Attack.png  20 frame - vung xích
     *
     * Đòn đánh (Ninja_Attack.png):
     *   frame 0-6  : lấy đà, vung xích ra sau
     *   frame 7-10 : xích bay thẳng ra phía trước (gây sát thương ở frame 7)
     *   frame 11-19: thu xích về
     *
     * Sprite gốc quay sang PHẢI. Hướng TRÁI được lật ngang lúc vẽ
     * (không tạo thêm bản sao frame nên tốn ít bộ nhớ).
     */

    private static final String SPRITE_FOLDER = "Monster/Ninja";

    private static final String WALK_FILE = "Ninja_Walk.png";
    private static final String IDLE_FILE = "Ninja_Idle.png";
    private static final String HURT_FILE = "Ninja_Hurt.png";
    private static final String DEAD_FILE = "Ninja_Dead.png";
    private static final String ATTACK_FILE = "Ninja_Attack.png";

    private static final int FRAME_SIZE = 128;

    private static final int WALK_COUNT = 10;
    private static final int IDLE_COUNT = 8;
    private static final int HURT_COUNT = 4;
    private static final int DEAD_COUNT = 14;
    private static final int ATTACK_COUNT = 20;

    // Vị trí thân trong frame 128x128: giữa thân ở cột 60, mặt đất ở dòng 96
    private static final int ANCHOR_X = 60;
    private static final int GROUND_Y = 96;

    // Sprite dùng chung cho mọi Ninja, chỉ tải một lần
    private static BufferedImage[] walkFrames;
    private static BufferedImage[] idleFrames;
    private static BufferedImage[] hurtFrames;
    private static BufferedImage[] deadFrames;
    private static BufferedImage[] attackFrames;

    private static boolean spritesLoaded = false;
    private static boolean loadAttempted = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 120;
    private static final long WALK_FRAME_MS = 70;

    private static final long HURT_TIME_MS = 280;

    // Đòn vung xích: 20 frame x 55ms = 1100ms.
    // Frame 7 (xích bay ra hết cỡ) ở mốc 385ms là lúc gây sát thương;
    // 385ms đầu là thời gian lấy đà để Player kịp phản ứng.
    private static final long ATTACK_FRAME_MS = 55;
    private static final int ATTACK_HIT_FRAME = 7;
    private static final long ATTACK_HIT_MS = ATTACK_HIT_FRAME * ATTACK_FRAME_MS;
    private static final long ATTACK_TOTAL_MS = ATTACK_COUNT * ATTACK_FRAME_MS;

    // Nghỉ giữa hai đòn
    private static final long ATTACK_PAUSE_MS = 400;

    // Chết: 14 frame, nằm yên thêm DEAD_HOLD_MS rồi nhấp nháy BLINK_TIME_MS
    private static final long DEAD_FRAME_MS = 90;
    private static final long DEAD_HOLD_MS = 500;
    private static final long BLINK_TIME_MS = 600;

    // ==========================================
    // 3. HIỂN THỊ VÀ TẦM ĐÁNH
    // ==========================================

    // Thân gốc chỉ cao ~35 px nên phóng 2 lần (số nguyên cho nét đẹp nhất)
    private static final double DRAW_SCALE = 1.2;

    private static final int GROUND_OFFSET = 0;

    // Xích bay ra tới cột 122 trong frame, tức cách giữa thân 62 px sprite gốc
    private static final double CHAIN_REACH_SRC = 62;
    private static final double CHAIN_REACH = CHAIN_REACH_SRC * DRAW_SCALE;

    // Bắt đầu đánh khi Player vào trong 90% tầm xích
    private static final double ATTACK_START_RANGE = CHAIN_REACH * 0.9;

    // Xích bay ngang nên chỉ đánh được khi cùng hàng với Player. Việc căn hàng
    // (đáy model Ninja và đáy model Player nằm trên cùng một đường ngang) do Monster
    // đảm nhiệm: Ninja áp sát, đi dọc cho tới khi cùng hàng rồi mới vung xích.
    //
    // Lúc xích bay ra, Player lệch hàng quá mức này thì né được. Mức này lớn hơn
    // ALIGN_LEAVE_TOLERANCE của Monster nên Player đứng yên thì luôn bị trúng,
    // phải chủ động bước lệch hàng mới né được.
    private static final double HIT_VERTICAL =
            Math.max(GamePanel.TILE_SIZE * 0.5, ALIGN_LEAVE_TOLERANCE + 8);

    // Player lọt ra sau lưng Ninja quá mức này thì không bị xích quật trúng
    private static final double BEHIND_TOLERANCE = GamePanel.TILE_SIZE * 0.3;

    // ==========================================
    // 4. TRẠNG THÁI RIÊNG
    // ==========================================

    private boolean attacking = false;
    private long attackStartTime = 0;
    private long attackEndTime = 0;
    private boolean hitApplied = false;

    // Ninja đang quay sang trái hay phải
    private boolean facingLeft = false;

    // ==========================================
    // 5. CONSTRUCTOR
    // ==========================================

    public Ninja(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 2, 80, 12);
    }

    public Ninja(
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

            walkFrames = loadStrip(WALK_FILE, WALK_COUNT);
            idleFrames = loadStrip(IDLE_FILE, IDLE_COUNT);
            hurtFrames = loadStrip(HURT_FILE, HURT_COUNT);
            deadFrames = loadStrip(DEAD_FILE, DEAD_COUNT);
            attackFrames = loadStrip(ATTACK_FILE, ATTACK_COUNT);

            spritesLoaded = true;

            System.out.println("Ninja sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite Ninja: " + e.getMessage());
        }
    }

    private static InputStream openImage(String fileName) throws IOException {

        InputStream stream = Ninja.class.getResourceAsStream(
                "/" + SPRITE_FOLDER + "/" + fileName
        );

        if (stream != null) {
            return stream;
        }

        Path path = Path.of("res", "Monster", "Ninja", fileName);

        if (Files.isRegularFile(path)) {
            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName + " tại " + path.toAbsolutePath()
        );
    }

    // Đọc một ảnh dải ngang rồi cắt thành các frame 128x128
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

        // Cập nhật góc nhìn; đang vung xích thì khóa hướng trái/phải
        // để xích không bị quay đầu giữa chừng
        updateFacingDirection();

        if (!attacking) {
            updateSide();
        }

        if (state == MonsterState.ATTACK) {

            if (updateCombatEffects(FRAME_MS / 1000.0)) {
                return;
            }

            // Monster.attackPlayer() là private và đánh ngay lập tức nên
            // Ninja tự xử lý đòn đánh để sát thương khớp với lúc xích bay ra
            updateAttack();

        } else {

            // AI chung xử lý di chuyển; sát thương thường không ngắt đòn.
            attacking = false;
            super.update();
        }
    }

    // ==========================================
    // 9. ĐÒN VUNG XÍCH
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

        // Frame xích bay ra hết cỡ: tính trúng / trượt một lần
        if (!hitApplied && elapsed >= ATTACK_HIT_MS) {
            hitApplied = true;
            applyChainDamage();
        }

        if (elapsed >= ATTACK_TOTAL_MS) {
            attacking = false;
            attackEndTime = now;
        }
    }

    private void applyChainDamage() {

        double half = GamePanel.TILE_SIZE / 2.0;

        double dx = getPlayer().getX() - x;

        // Chênh lệch dọc giữa đáy model Player và đáy model Ninja (theo Monster)
        double dy = getFeetDy();

        double forward = dx * (facingLeft ? -1 : 1);

        // Player nhảy ra sau lưng thì không bị quật trúng
        if (forward < -BEHIND_TOLERANCE) {
            return;
        }

        // Xích bay ngang: Player bước lệch hàng thì né được
        if (Math.abs(dy) > HIT_VERTICAL) {
            return;
        }

        // Quá tầm xích
        if (Math.sqrt(dx * dx + dy * dy) > CHAIN_REACH + half * 0.5) {
            return;
        }

        getPlayer().takeDamage(getCurrentAttackDamage());
    }

    // ==========================================
    // 10. VÙNG TẤN CÔNG
    // ==========================================

    // Chỉ xét khoảng cách: Player trong tầm xích thì Monster sẽ căn hàng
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
                return walkFrames[(int) ((now / WALK_FRAME_MS) % walkFrames.length)];

            case ATTACK: {

                if (attacking) {

                    int index = (int) ((now - attackStartTime) / ATTACK_FRAME_MS);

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

        // Điểm neo ở chân Ninja, giữa ô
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