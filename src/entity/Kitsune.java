
package entity;

import Main.GamePanel;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import javax.imageio.ImageIO;

public class Kitsune extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Kitsune sử dụng các ảnh trong res/Monster/Kitsune/:
     *
     *   Idle.png       8 frame  (128x128) - đứng yên
     *   Run.png        8 frame  (128x128) - đuổi Player
     *   Attack_1.png  10 frame  (128x128) - tấn công
     *   Hurt.png       2 frame  (128x128) - bị đánh
     *   Dead.png      10 frame  (128x128) - chết
     *   Fire_1.png    14 frame   (64x64)  - cầu lửa bay
     *
     * Attack_2.png và Fire_2.png không sử dụng.
     *
     * Sprite gốc quay sang PHẢI:
     *   - Hướng PHẢI: dùng frame gốc
     *   - Hướng TRÁI: lật ngang frame
     */

    private static final String SPRITE_FOLDER = "Monster/Kitsune";

    private static final String IDLE_FILE = "Idle.png";
    private static final String RUN_FILE = "Run.png";
    private static final String ATTACK_FILE = "Attack_1.png";
    private static final String HURT_FILE = "Hurt.png";
    private static final String DEAD_FILE = "Dead.png";
    private static final String FIRE_FILE = "Fire_1.png";

    private static final int BODY_SIZE = 128;
    private static final int PROJ_SIZE = 64;

    private static final int IDLE_COUNT = 8;
    private static final int RUN_COUNT = 8;
    private static final int ATTACK_COUNT = 10;
    private static final int HURT_COUNT = 2;
    private static final int DEAD_COUNT = 10;
    private static final int FIRE_COUNT = 14;

    // Vị trí thân Kitsune trong frame 128x128
    private static final int ANCHOR_X = 64;
    private static final int GROUND_Y = 128;

    // Vị trí miệng Kitsune để phóng cầu lửa
    private static final int MUZZLE_DX = 30;
    private static final int MUZZLE_UP = 45;

    private static final int SIDE_RIGHT = 0;
    private static final int SIDE_LEFT = 1;

    // [0 = phải, 1 = trái][chỉ số frame]
    private BufferedImage[][] idleFrames;
    private BufferedImage[][] runFrames;
    private BufferedImage[][] attackFrames;
    private BufferedImage[][] hurtFrames;
    private BufferedImage[][] deadFrames;

    // Cầu lửa không cần lật, được xoay theo hướng bay
    private BufferedImage[] fireFrames;

    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 130;
    private static final long RUN_FRAME_MS = 100;

    // 10 frame x 90ms = 900ms một đòn
    private static final long ATTACK_FRAME_MS = 90;

    // Frame phóng cầu lửa trong Attack_1 (đếm từ 0)
    private static final int FIRE_FRAME = 8;

    private static final long HURT_TIME_MS = 300;

    private static final long DEAD_FRAME_MS = 120;
    private static final long BLINK_TIME_MS = 300;

    private static final long FIRE_FRAME_MS = 60;

    private MonsterState lastState = MonsterState.IDLE;

    private long stateStartTime = System.currentTimeMillis();

    private boolean facingLeft = false;

    // ==========================================
    // 3. KÍCH THƯỚC, TẦM BẮN, CẦU LỬA
    // ==========================================

    // Chỉnh kích thước Kitsune tại đây
    private static final double DRAW_SCALE = 0.5;

    // Chỉnh kích thước cầu lửa tại đây
    private static final double PROJ_SCALE = 2.0;

    private static final int GROUND_OFFSET = 0;

    // Kitsune đứng yên và bắn khi Player trong tầm
    private static final double ATTACK_RANGE =
            GamePanel.TILE_SIZE * 5;

    // Player chạy ra xa hơn mức này thì Kitsune ngừng bắn
    private static final double ATTACK_LEAVE_RANGE =
            ATTACK_RANGE * 1.15;

    // Cầu lửa
    private static final double FIREBALL_SPEED = 7.0;

    private static final double FIREBALL_MAX_DISTANCE =
            GamePanel.TILE_SIZE * 8;

    private static final double FIREBALL_HIT_RADIUS =
            GamePanel.TILE_SIZE * 0.5;

    // Mỗi chu kỳ Attack_1 chỉ bắn một quả
    private long lastFiredCycle = -1;

    private static class Fireball {

        double x;
        double y;

        final double vx;
        final double vy;

        final double angle;

        final long startTime;

        double traveled = 0;

        Fireball(
                double x,
                double y,
                double vx,
                double vy,
                long startTime
        ) {
            this.x = x;
            this.y = y;

            this.vx = vx;
            this.vy = vy;

            this.angle = Math.atan2(vy, vx);

            this.startTime = startTime;
        }
    }

    private final List<Fireball> fireballs = new ArrayList<>();

    // ==========================================
    // 4. CONSTRUCTOR
    // ==========================================

    public Kitsune(
            GamePanel gp,
            Player player,
            int x,
            int y
    ) {
        this(gp, player, x, y, 2, 180, 15);
    }

    public Kitsune(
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

        // Một chu kỳ tấn công = một vòng Attack_1
        this.attackCooldown =
                ATTACK_COUNT * ATTACK_FRAME_MS;

        this.hurtDuration = HURT_TIME_MS;

        this.deathAnimationDuration =
                DEAD_COUNT * DEAD_FRAME_MS + BLINK_TIME_MS;

        loadKitsuneSprites();
    }

    // ==========================================
    // 5. TẢI SPRITE
    // ==========================================

    private void loadKitsuneSprites() {

        try {

            idleFrames = loadStrip(
                    IDLE_FILE,
                    IDLE_COUNT,
                    BODY_SIZE,
                    DRAW_SCALE,
                    true
            );

            runFrames = loadStrip(
                    RUN_FILE,
                    RUN_COUNT,
                    BODY_SIZE,
                    DRAW_SCALE,
                    true
            );

            attackFrames = loadStrip(
                    ATTACK_FILE,
                    ATTACK_COUNT,
                    BODY_SIZE,
                    DRAW_SCALE,
                    true
            );

            hurtFrames = loadStrip(
                    HURT_FILE,
                    HURT_COUNT,
                    BODY_SIZE,
                    DRAW_SCALE,
                    true
            );

            deadFrames = loadStrip(
                    DEAD_FILE,
                    DEAD_COUNT,
                    BODY_SIZE,
                    DRAW_SCALE,
                    true
            );

            fireFrames = loadStrip(
                    FIRE_FILE,
                    FIRE_COUNT,
                    PROJ_SIZE,
                    PROJ_SCALE,
                    false
            )[SIDE_RIGHT];

            spritesLoaded = true;

            System.out.println(
                    "Kitsune sprite loaded successfully!"
            );

        } catch (IOException | RuntimeException e) {

            System.err.println(
                    "Lỗi tải sprite Kitsune: " + e.getMessage()
            );
        }
    }

    private InputStream openImage(
            String fileName
    ) throws IOException {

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
                "Kitsune",
                fileName
        );

        if (Files.isRegularFile(path)) {
            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy "
                + fileName
                + " tại "
                + path.toAbsolutePath()
        );
    }

    // Đọc ảnh dải ngang, cắt frame, phóng to và lật nếu cần
    private BufferedImage[][] loadStrip(
            String fileName,
            int frameCount,
            int frameSize,
            double scale,
            boolean withFlip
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

        if (strip.getWidth() < frameSize * frameCount
                || strip.getHeight() < frameSize) {

            throw new IOException(
                    fileName
                    + " quá nhỏ. Yêu cầu tối thiểu "
                    + (frameSize * frameCount)
                    + "x" + frameSize
                    + ", thực tế "
                    + strip.getWidth()
                    + "x" + strip.getHeight()
            );
        }

        BufferedImage[][] result =
                new BufferedImage[2][frameCount];

        for (int i = 0; i < frameCount; i++) {

            BufferedImage cell = strip.getSubimage(
                    i * frameSize,
                    0,
                    frameSize,
                    frameSize
            );

            BufferedImage right = scaleFrame(
                    cell,
                    scale
            );

            result[SIDE_RIGHT][i] = right;

            if (withFlip) {

                result[SIDE_LEFT][i] =
                        flipHorizontal(right);

            } else {

                result[SIDE_LEFT][i] = right;
            }
        }

        return result;
    }

    // ==========================================
    // 6. PHÓNG TO VÀ LẬT FRAME
    // ==========================================

    private static BufferedImage scaleFrame(
            BufferedImage src,
            double scale
    ) {

        int w = (int) Math.round(
                src.getWidth() * scale
        );

        int h = (int) Math.round(
                src.getHeight() * scale
        );

        BufferedImage out = new BufferedImage(
                w,
                h,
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
                w,
                h,
                null
        );

        g.dispose();

        return out;
    }

    private static BufferedImage flipHorizontal(
            BufferedImage src
    ) {

        int w = src.getWidth();
        int h = src.getHeight();

        BufferedImage out = new BufferedImage(
                w,
                h,
                BufferedImage.TYPE_INT_ARGB
        );

        Graphics2D g = out.createGraphics();

        g.drawImage(
                src,
                w,
                0,
                -w,
                h,
                null
        );

        g.dispose();

        return out;
    }

    // ==========================================
    // 7. HƯỚNG TRÁI / PHẢI
    // ==========================================

    private void updateSide() {

        double horizontal = Math.cos(
                getFacingAngle()
        );

        if (horizontal < -0.1) {

            facingLeft = true;

        } else if (horizontal > 0.1) {

            facingLeft = false;
        }
    }

    // ==========================================
    // 8. CHỌN FRAME HIỆN TẠI
    // ==========================================

    // Khi đổi trạng thái thì animation bắt đầu lại
    private void syncStateTime() {

        if (state != lastState) {

            lastState = state;

            stateStartTime =
                    System.currentTimeMillis();

            lastFiredCycle = -1;
        }
    }

    private BufferedImage getCurrentFrame() {

        int side = facingLeft
                ? SIDE_LEFT
                : SIDE_RIGHT;

        long now = System.currentTimeMillis();

        long elapsed = now - stateStartTime;

        switch (state) {

            case CHASE: {

                BufferedImage[] frames =
                        runFrames[side];

                return frames[
                        (int) (
                                (elapsed / RUN_FRAME_MS)
                                % frames.length
                        )
                ];
            }

            case ATTACK: {

                // Chỉ sử dụng Attack_1
                long phase = elapsed % attackCooldown;

                BufferedImage[] frames =
                        attackFrames[side];

                int index = (int) (
                        phase / ATTACK_FRAME_MS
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
    // 9. ĐÒN BẮN CẦU LỬA
    // ==========================================

    private double distanceToPlayer() {

        double dx = getPlayer().getX() - x;

        double dy = getPlayer().getY() - y;

        return Math.sqrt(
                dx * dx + dy * dy
        );
    }

    // Điểm cầu lửa bay ra, phụ thuộc hướng nhìn
    private double muzzleX() {

        double centerX =
                x + GamePanel.TILE_SIZE / 2.0;

        double offset =
                MUZZLE_DX * DRAW_SCALE;

        return facingLeft
                ? centerX - offset
                : centerX + offset;
    }

    private double muzzleY() {

        double groundY =
                y + GamePanel.TILE_SIZE + GROUND_OFFSET;

        return groundY
                - MUZZLE_UP * DRAW_SCALE;
    }

    // Kitsune đang ATTACK: tự quản lý chu kỳ bắn
    private void updateAttack(long now) {

        updateFacingDirection();

        // Player chạy quá xa thì quay lại đuổi
        if (distanceToPlayer() > ATTACK_LEAVE_RANGE) {

            state = MonsterState.CHASE;

            speed = chaseSpeed;

            return;
        }

        long elapsed =
                now - stateStartTime;

        long cycle =
                elapsed / attackCooldown;

        long phase =
                elapsed % attackCooldown;

        // Mỗi chu kỳ bắn đúng một quả tại frame phóng lửa
        if (cycle != lastFiredCycle
                && phase >= FIRE_FRAME * ATTACK_FRAME_MS) {

            lastFiredCycle = cycle;

            shootFireball(now);
        }
    }

    // Bắn cầu lửa theo đường thẳng song song trục Ox
    private void shootFireball(long now) {

        double startX = muzzleX();

        double startY = muzzleY();

        double vx;
        double vy = 0;

        if (facingLeft) {

            vx = -FIREBALL_SPEED;

        } else {

            vx = FIREBALL_SPEED;
        }

        fireballs.add(
                new Fireball(
                        startX,
                        startY,
                        vx,
                        vy,
                        now
                )
        );
    }

    private void updateProjectiles(long now) {

        int tile = GamePanel.TILE_SIZE;

        double playerX =
                getPlayer().getX() + tile / 2.0;

        double playerY =
                getPlayer().getY() + tile / 2.0;

        Iterator<Fireball> it =
                fireballs.iterator();

        while (it.hasNext()) {

            Fireball f = it.next();

            f.x += f.vx;

            // vy = 0 nên cầu lửa không thay đổi độ cao
            f.y += f.vy;

            f.traveled += FIREBALL_SPEED;

            double dx = playerX - f.x;

            double dy = playerY - f.y;

            // Cầu lửa trúng Player
            if (Math.sqrt(dx * dx + dy * dy)
                    <= FIREBALL_HIT_RADIUS) {

                getPlayer().takeDamage(
                        getCurrentAttackDamage()
                );

                it.remove();

                continue;
            }

            // Cầu lửa hết tầm
            if (f.traveled >= FIREBALL_MAX_DISTANCE) {

                it.remove();
            }
        }
    }

    // ==========================================
    // 10. UPDATE
    // ==========================================

    @Override
    public void update() {

        long now = System.currentTimeMillis();

        // Quái chết: cầu lửa đang bay biến mất
        if (state == MonsterState.DEAD || hp <= 0) {

            fireballs.clear();

            return;
        }

        updateProjectiles(now);

        // ATTACK do Kitsune tự xử lý
        if (state == MonsterState.ATTACK) {

            if (updateCombatEffects(FRAME_MS / 1000.0)) {
                return;
            }

            updateAttack(now);

            updateSide();

            syncStateTime();

            return;
        }

        // AI, di chuyển và trạng thái HURT nằm trong Monster
        super.update();

        updateSide();

        syncStateTime();
    }

    // ==========================================
    // 11. VÙNG TẤN CÔNG
    // ==========================================

    // Monster dùng hàm này để chuyển CHASE -> ATTACK
    @Override
    protected boolean isPlayerInAttackRange() {

        return distanceToPlayer() <= ATTACK_RANGE;
    }

    // ==========================================
    // 12. DRAW
    // ==========================================

    private void drawProjectiles(Graphics2D g2) {

        long now = System.currentTimeMillis();

        // Cầu lửa xoay theo hướng bay
        for (Fireball f : fireballs) {

            int index = (int) (
                    (
                            (now - f.startTime)
                            / FIRE_FRAME_MS
                    ) % fireFrames.length
            );

            BufferedImage frame =
                    fireFrames[index];

            AffineTransform old =
                    g2.getTransform();

            g2.translate(f.x, f.y);

            g2.rotate(f.angle);

            g2.drawImage(
                    frame,
                    -frame.getWidth() / 2,
                    -frame.getHeight() / 2,
                    null
            );

            g2.setTransform(old);
        }
    }

    private void drawBody(Graphics2D g2) {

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

        syncStateTime();

        BufferedImage frame =
                getCurrentFrame();

        int tileSize =
                GamePanel.TILE_SIZE;

        // Điểm neo ở chân Kitsune
        int centerX =
                x + tileSize / 2;

        int groundY =
                y + tileSize + GROUND_OFFSET;

        // Căn thân vào giữa ô
        int anchor = facingLeft
                ? frame.getWidth()
                - (int) Math.round(
                        (ANCHOR_X + 1) * DRAW_SCALE
                )
                : (int) Math.round(
                        ANCHOR_X * DRAW_SCALE
                );

        int drawX = centerX - anchor;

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

        // Không tải được sprite thì vẽ Monster mặc định
        if (!spritesLoaded) {

            super.draw(g2);

            return;
        }

        drawBody(g2);

        // Cầu lửa vẽ sau thân Kitsune
        drawProjectiles(g2);
    }
}
