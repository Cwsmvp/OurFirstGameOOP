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

public class Skeleton extends Monster {

    // ==========================================
    // 1. CHỈ SỐ SKELETON
    // ==========================================

    private static final int MAX_HP = 160;
    private static final int ATTACK_DAMAGE = 18;
    private static final int BASE_SPEED = 2;

    // ==========================================
    // 2. SPRITE
    // ==========================================

    private static final String SPRITE_FOLDER = "Monster/Skeleton";

    private static final String IDLE_FILE = "Sk_Idle.png";
    private static final String WALK_FILE = "Sk_Walk.png";
    private static final String ATTACK_FILE = "Sk_Attack.png";
    private static final String HURT_FILE = "Sk_Hurt.png";
    private static final String SHIELD_FILE = "Sk_Shield.png";
    private static final String DEAD_FILE = "Sk_Dead.png";

    // Kích thước một frame
    private static final int FRAME_SIZE = 150;

    // Số frame
    private static final int IDLE_COUNT = 4;
    private static final int WALK_COUNT = 4;
    private static final int ATTACK_COUNT = 8;
    private static final int HURT_COUNT = 4;
    private static final int SHIELD_COUNT = 4;
    private static final int DEAD_COUNT = 4;

    // Vị trí thân Skeleton trong frame
    private static final int ANCHOR_X = 82;
    private static final int GROUND_Y = 101;

    private static final int SIDE_RIGHT = 0;
    private static final int SIDE_LEFT = 1;

    // Mảng frame [hướng][frame]
    private final BufferedImage[][] idleFrames =
            new BufferedImage[2][IDLE_COUNT];

    private final BufferedImage[][] walkFrames =
            new BufferedImage[2][WALK_COUNT];

    private final BufferedImage[][] attackFrames =
            new BufferedImage[2][ATTACK_COUNT];

    private final BufferedImage[][] hurtFrames =
            new BufferedImage[2][HURT_COUNT];

    private final BufferedImage[][] shieldFrames =
            new BufferedImage[2][SHIELD_COUNT];

    private final BufferedImage[][] deadFrames =
            new BufferedImage[2][DEAD_COUNT];

    private boolean spritesLoaded = false;

    // ==========================================
    // 3. ANIMATION THEO THỜI GIAN
    // ==========================================

    private static final long IDLE_FRAME_MS = 180;
    private static final long WALK_FRAME_MS = 120;
    private static final long ATTACK_FRAME_MS = 100;
    private static final long HURT_TIME_MS = 400;
    private static final long SHIELD_FRAME_MS = 150;
    private static final long DEAD_FRAME_MS = 150;

    private static final long DEAD_HOLD_MS = 400;
    private static final long BLINK_TIME_MS = 600;

    private MonsterState lastState = MonsterState.IDLE;

    private long stateStartTime = now();

    // Hướng nhìn
    private boolean facingLeft = false;

    // ==========================================
    // 4. KÍCH THƯỚC HIỂN THỊ
    // ==========================================

    // Sprite Skeleton có kích thước 150x150.
    // Scale 1.0 để giữ kích thước gốc.
    private static final double DRAW_SCALE = 1.0;

    // Điều chỉnh vị trí chân
    private static final int GROUND_OFFSET = 0;

    // Tầm đánh
    private static final double ATTACK_REACH =
            GamePanel.TILE_SIZE * 1.15;

    // ==========================================
    // 5. CƠ CHẾ SHIELD
    // ==========================================

    // Khiên sẵn sàng ngay từ đầu
    private boolean shieldReady = true;

    // Đang giơ khiên
    private boolean guarding = false;

    // Thời điểm bắt đầu giơ khiên
    private long shieldStartTime = 0;

    // Thời điểm kết thúc giơ khiên
    private long shieldEndTime = 0;

    // Thời gian giơ khiên
    private static final long SHIELD_DURATION = 650;

    // Số lần Skeleton đã tấn công
    private int attacksSinceShield = 0;

    // Số lần tấn công cần thiết để hồi khiên
    private static final int SHIELD_RECHARGE_ATTACKS = 3;

    // ==========================================
    // 6. CONSTRUCTOR
    // ==========================================

    public Skeleton(GamePanel gp, Player player, int x, int y) {

        this(gp, player, x, y, BASE_SPEED, MAX_HP, ATTACK_DAMAGE);
    }

    public Skeleton(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int speed,
            int maxHp,
            int damage
    ) {

        super(gp, player, x, y, speed, maxHp, damage);

        // Thời gian hồi chiêu tấn công
        this.attackCooldown = 850;

        // Thời gian bị choáng
        this.hurtDuration = HURT_TIME_MS;

        // Thời gian tồn tại sau khi chết
        this.deathAnimationDuration =
                DEAD_COUNT * DEAD_FRAME_MS
                + DEAD_HOLD_MS
                + BLINK_TIME_MS;

        // Load sprite
        loadSkeletonSprites();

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
    // 7. TẢI SPRITE
    // ==========================================

    private void loadSkeletonSprites() {

        try {

            loadStrip(IDLE_FILE, IDLE_COUNT, idleFrames);

            loadStrip(WALK_FILE, WALK_COUNT, walkFrames);

            loadStrip(ATTACK_FILE, ATTACK_COUNT, attackFrames);

            loadStrip(HURT_FILE, HURT_COUNT, hurtFrames);

            loadStrip(SHIELD_FILE, SHIELD_COUNT, shieldFrames);

            loadStrip(DEAD_FILE, DEAD_COUNT, deadFrames);

            spritesLoaded = true;

            System.out.println("Skeleton sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite Skeleton: " + e.getMessage());
        }
    }

    // ==========================================
    // 8. TRUY CẬP FILE ẢNH
    // ==========================================

    private InputStream openImage(String fileName) throws IOException {

        // Cách 1: Đọc từ Java Classpath
        InputStream stream = getClass().getResourceAsStream(
                "/" + SPRITE_FOLDER + "/" + fileName
        );

        if (stream != null) {
            return stream;
        }

        // Cách 2: Đọc trực tiếp từ thư mục res
        Path path = Path.of(
                "res",
                "Monster",
                "Skeleton",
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
    // 9. CẮT SPRITE SHEET THÀNH FRAME
    // ==========================================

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

            throw new IOException(
                    fileName + " không phải ảnh hợp lệ"
            );
        }

        // Kiểm tra kích thước ảnh
        if (strip.getWidth() < FRAME_SIZE * frameCount
                || strip.getHeight() < FRAME_SIZE) {

            throw new IOException(
                    fileName + " không đủ kích thước. Yêu cầu: "
                    + FRAME_SIZE * frameCount
                    + "x" + FRAME_SIZE
                    + ", thực tế: "
                    + strip.getWidth()
                    + "x" + strip.getHeight()
            );
        }

        // Cắt từng frame
        for (int i = 0; i < frameCount; i++) {

            BufferedImage cell = strip.getSubimage(
                    i * FRAME_SIZE,
                    0,
                    FRAME_SIZE,
                    FRAME_SIZE
            );

            BufferedImage right = scaleFrame(cell);

            // Hướng phải
            destination[SIDE_RIGHT][i] = right;

            // Hướng trái
            destination[SIDE_LEFT][i] = flipHorizontal(right);
        }
    }

    // ==========================================
    // 10. PHÓNG TO FRAME
    // ==========================================

    private static BufferedImage scaleFrame(BufferedImage src) {

        int w = (int) Math.round(
                src.getWidth() * DRAW_SCALE
        );

        int h = (int) Math.round(
                src.getHeight() * DRAW_SCALE
        );

        if (w == src.getWidth() && h == src.getHeight()) {
            return src;
        }

        BufferedImage out = new BufferedImage(
                w,
                h,
                BufferedImage.TYPE_INT_ARGB
        );

        Graphics2D g = out.createGraphics();

        // Giữ nét pixel-art
        g.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
        );

        g.drawImage(src, 0, 0, w, h, null);

        g.dispose();

        return out;
    }

    // ==========================================
    // 11. LẬT FRAME NGANG
    // ==========================================

    private static BufferedImage flipHorizontal(BufferedImage src) {

        int w = src.getWidth();
        int h = src.getHeight();

        BufferedImage out = new BufferedImage(
                w,
                h,
                BufferedImage.TYPE_INT_ARGB
        );

        Graphics2D g = out.createGraphics();

        g.drawImage(src, w, 0, -w, h, null);

        g.dispose();

        return out;
    }

    // ==========================================
    // 12. CẬP NHẬT HƯỚNG NHÌN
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
    // 13. ĐỒNG BỘ THỜI GIAN TRẠNG THÁI
    // ==========================================

    private void syncStateTime() {

        if (state != lastState) {

            lastState = state;

            stateStartTime = now();
        }
    }

    // ==========================================
    // 14. LẤY FRAME HIỆN TẠI
    // ==========================================

    private BufferedImage getCurrentFrame() {

        int side = facingLeft ? SIDE_LEFT : SIDE_RIGHT;

        long now = now();

        long elapsed = now - stateStartTime;

        // --------------------------------------
        // Shield có độ ưu tiên cao nhất
        // --------------------------------------

        if (guarding) {

            BufferedImage[] frames = shieldFrames[side];

            int index = (int) (
                    (now - shieldStartTime) / SHIELD_FRAME_MS
            );

            return frames[index % frames.length];
        }

        // --------------------------------------
        // Các trạng thái Monster
        // --------------------------------------

        switch (state) {

            case CHASE: {

                BufferedImage[] frames = walkFrames[side];

                int index = (int) (
                        elapsed / WALK_FRAME_MS
                );

                return frames[index % frames.length];
            }

            case ATTACK: {

                BufferedImage[] frames = attackFrames[side];

                int index = (int) (
                        elapsed / ATTACK_FRAME_MS
                );

                return frames[index % frames.length];
            }

            case HURT: {

                BufferedImage[] frames = hurtFrames[side];

                long hurtElapsed = now - hurtStartTime;

                int index = (int) (
                        hurtElapsed * HURT_COUNT / hurtDuration
                );

                return frames[
                        Math.max(0, Math.min(index, frames.length - 1))
                ];
            }

            case DEAD: {

                BufferedImage[] frames = deadFrames[side];

                long deadElapsed = now - deathStartTime;

                int index = (int) (
                        deadElapsed / DEAD_FRAME_MS
                );

                return frames[
                        Math.max(0, Math.min(index, frames.length - 1))
                ];
            }

            case IDLE:
            default: {

                BufferedImage[] frames = idleFrames[side];

                int index = (int) (
                        elapsed / IDLE_FRAME_MS
                );

                return frames[index % frames.length];
            }
        }
    }

    // ==========================================
    // 15. UPDATE SKELETON
    // ==========================================

    @Override
    public void onUpdate() {

        // Đã chết: để Monster quản lý trạng thái chết
        if (state == MonsterState.DEAD || hp <= 0) {

            guarding = false;

            super.onUpdate();

            syncStateTime();

            return;
        }

        long now = now();

        // --------------------------------------
        // Đang giơ khiên
        // --------------------------------------

        if (guarding) {

            // Luôn cập nhật hướng nhìn
            updateFacingDirection();

            // Kiểm tra kết thúc Shield
            if (now >= shieldEndTime) {

                guarding = false;

            } else {

                // Trong lúc giơ khiên không di chuyển
                // và không tấn công Player
                updateSide();

                syncStateTime();

                return;
            }
        }

        // --------------------------------------
        // Cập nhật AI từ Monster
        // --------------------------------------

        super.onUpdate();

        updateSide();

        syncStateTime();
    }

    // ==========================================
    // 16. KÍCH HOẠT SHIELD
    // ==========================================

    private void activateShield() {

        guarding = true;

        shieldReady = false;

        // Ghi nhận thời điểm sử dụng khiên
        shieldStartTime = now();

        shieldEndTime = shieldStartTime + SHIELD_DURATION;

        // Reset số lần tấn công
        attacksSinceShield = 0;
    }

    // ==========================================
    // 17. NHẬN SÁT THƯƠNG
    // ==========================================

    @Override
    public void takeDamage(int damage) {

        if (damage <= 0 || hp <= 0) {
            return;
        }

        // Đòn kết liễu tối thượng / Debug kill phá vỡ mọi khiên chắn
        if (damage >= 99999) {
            guarding = false;
            shieldReady = false;
            super.takeDamage(damage);
            return;
        }

        // Đang giơ khiên: chặn toàn bộ sát thương
        if (guarding) {
            return;
        }

        // Khiên đã hồi: kích hoạt khi Player đánh
        if (shieldReady) {

            activateShield();

            // Không nhận sát thương từ đòn đánh kích hoạt
            return;
        }

        // Khiên chưa hồi: nhận sát thương bình thường
        super.takeDamage(damage);
    }

    // ==========================================
    // 18. ĐẾM SỐ LẦN TẤN CÔNG
    // ==========================================

    @Override
    protected void onAttackPerformed() {

        // Chỉ đếm khi Shield chưa sẵn sàng
        if (!shieldReady) {

            attacksSinceShield++;

            // Đủ 3 lần tấn công thành công
            if (attacksSinceShield >= SHIELD_RECHARGE_ATTACKS) {

                shieldReady = true;

                attacksSinceShield = 0;

                System.out.println(
                        "Skeleton Shield READY!"
                );
            }
        }
    }

    // ==========================================
    // 19. KIỂM TRA TẦM ĐÁNH
    // ==========================================

    @Override
    protected boolean isPlayerInAttackRange() {

        double dx = getPlayer().getX() - x;

        double dy = getPlayer().getY() - y;

        double distance = Math.sqrt(dx * dx + dy * dy);

        return distance <= ATTACK_REACH;
    }

    // ==========================================
    // 20. DRAW SKELETON
    // ==========================================

    @Override
    public void draw(Graphics2D g2) {

        // Nếu sprite lỗi thì dùng cách vẽ mặc định của Monster
        if (!spritesLoaded) {

            super.draw(g2);

            return;
        }

        // --------------------------------------
        // Animation chết
        // --------------------------------------

        if (state == MonsterState.DEAD) {

            long elapsed = now() - deathStartTime;

            if (elapsed >= deathAnimationDuration) {
                return;
            }

            // Nằm yên rồi nhấp nháy trước khi biến mất
            long blinkStart =
                    deathAnimationDuration - BLINK_TIME_MS;

            if (elapsed >= blinkStart
                    && ((elapsed - blinkStart) / blinkInterval) % 2 != 0) {

                return;
            }
        }

        // Cập nhật thời gian trạng thái
        syncStateTime();

        // Lấy frame hiện tại
        BufferedImage frame = getCurrentFrame();

        int tileSize = GamePanel.TILE_SIZE;

        // --------------------------------------
        // Căn chỉnh vị trí Skeleton
        // --------------------------------------

        int centerX = x + tileSize / 2;

        int groundY = y + tileSize + GROUND_OFFSET;

        // Điều chỉnh điểm neo khi lật sprite
        int anchor = facingLeft
                ? frame.getWidth()
                        - (int) Math.round((ANCHOR_X + 1) * DRAW_SCALE)
                : (int) Math.round(ANCHOR_X * DRAW_SCALE);

        int drawX = centerX - anchor;

        int drawY = groundY
                - (int) Math.round(GROUND_Y * DRAW_SCALE);

        // Vẽ sprite
        g2.drawImage(frame, drawX, drawY, null);
    }

    // ==========================================
    // 21. GETTER SHIELD
    // ==========================================

    public boolean isShieldReady() {

        return shieldReady;
    }

    public boolean isGuarding() {

        return guarding;
    }

    public int getAttacksSinceShield() {

        return attacksSinceShield;
    }
}