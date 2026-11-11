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

public class Worm extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Worm dùng 7 ảnh dải ngang, đặt trong res/Monster/Worm/:
     *
     *   Idle.png       9 frame  (90x90) - đứng yên
     *   Walk.png       9 frame  (90x90) - đuổi theo Player
     *   Attack.png    16 frame  (90x90) - phun cầu lửa (phóng ở frame 11)
     *   Hurt.png       3 frame  (90x90) - bị đánh
     *   Death.png      8 frame  (90x90) - chết
     *   FireMove.png   6 frame  (46x46) - cầu lửa đang bay
     *   Explosion.png  7 frame  (46x46) - vụ nổ khi cầu lửa trúng / hết tầm
     *
     * Sprite gốc quay sang PHẢI:
     *   - Hướng PHẢI : dùng nguyên frame gốc
     *   - Hướng TRÁI : lật ngang các frame (làm lúc tải)
     */

    private static final String SPRITE_FOLDER = "Monster/Worm";

    private static final String IDLE_FILE = "Idle.png";
    private static final String WALK_FILE = "Walk.png";
    private static final String ATTACK_FILE = "Attack.png";
    private static final String HURT_FILE = "Hurt.png";
    private static final String DEAD_FILE = "Dead.png";
    private static final String FIRE_FILE = "FireMove.png";
    private static final String EXPLOSION_FILE = "Explosion.png";

    private static final int BODY_SIZE = 90;
    private static final int PROJ_SIZE = 46;

    private static final int IDLE_COUNT = 9;
    private static final int WALK_COUNT = 9;
    private static final int ATTACK_COUNT = 16;
    private static final int HURT_COUNT = 3;
    private static final int DEAD_COUNT = 8;
    private static final int FIRE_COUNT = 6;
    private static final int EXPLOSION_COUNT = 7;

    // Vị trí thân worm trong frame 90x90:
    //   ANCHOR_X : cột giữa thân, GROUND_Y: dòng ngay dưới bàn chân
    private static final int ANCHOR_X = 44;
    private static final int GROUND_Y = 58;

    // Miệng worm (nơi cầu lửa bay ra), tính theo pixel sprite gốc:
    //   MUZZLE_DX : lệch về phía trước so với ANCHOR_X
    //   MUZZLE_UP : cao hơn mặt đất bao nhiêu
    private static final int MUZZLE_DX = 24;
    private static final int MUZZLE_UP = 28;

    private static final int SIDE_RIGHT = 0;
    private static final int SIDE_LEFT = 1;

    // [0 = phải, 1 = trái][chỉ số frame]
    private BufferedImage[][] idleFrames;
    private BufferedImage[][] walkFrames;
    private BufferedImage[][] attackFrames;
    private BufferedImage[][] hurtFrames;
    private BufferedImage[][] deadFrames;

    // Cầu lửa và vụ nổ không cần lật (cầu lửa được xoay theo hướng bay)
    private BufferedImage[] fireFrames;
    private BufferedImage[] explosionFrames;

    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 130;
    private static final long WALK_FRAME_MS = 100;

    // 16 frame x 90ms = 1440ms một đòn
    private static final long ATTACK_FRAME_MS = 90;

    // Cầu lửa được phóng ra ở frame này của animation Attack (đếm từ 0)
    private static final int FIRE_FRAME = 11;

    private static final long HURT_TIME_MS = 300;

    private static final long DEAD_FRAME_MS = 130;
    private static final long DEAD_HOLD_MS = 500;
    private static final long BLINK_TIME_MS = 600;

    private static final long FIRE_FRAME_MS = 70;
    private static final long EXPLOSION_FRAME_MS = 70;

    private MonsterState lastState = MonsterState.IDLE;
    private long stateStartTime = System.currentTimeMillis();

    private boolean facingLeft = false;

    // ==========================================
    // 3. KÍCH THƯỚC, TẦM BẮN, CẦU LỬA
    // ==========================================

    private static final double DRAW_SCALE = 1.0;
    private static final double PROJ_SCALE = 3.0;

    private static final int GROUND_OFFSET = 0;

    // Worm đứng yên và bắn khi Player trong tầm này
    private static final double ATTACK_RANGE = GamePanel.TILE_SIZE * 5;

    // Player phải chạy ra xa hơn mức này thì worm mới ngừng bắn (tránh nhấp nháy)
    private static final double ATTACK_LEAVE_RANGE = ATTACK_RANGE * 1.15;

    // Cầu lửa: tốc độ (pixel mỗi lần update), tầm bay tối đa, bán kính trúng Player
    private static final double FIREBALL_SPEED = 10.0;
    private static final double FIREBALL_MAX_DISTANCE = GamePanel.TILE_SIZE * 8;
    private static final double FIREBALL_HIT_RADIUS = GamePanel.TILE_SIZE * 0.45;

    // Chu kỳ tấn công đang chạy (để mỗi chu kỳ chỉ bắn một quả)
    private long lastFiredCycle = -1;

    private static class Fireball {
        double x, y;
        final double vx, vy;
        final double angle;
        final long startTime;
        double traveled = 0;

        Fireball(double x, double y, double vx, double vy, long startTime) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.angle = Math.atan2(vy, vx);
            this.startTime = startTime;
        }
    }

    private static class Explosion {
        final double x, y;
        final long startTime;

        Explosion(double x, double y, long startTime) {
            this.x = x;
            this.y = y;
            this.startTime = startTime;
        }
    }

    private final List<Fireball> fireballs = new ArrayList<>();
    private final List<Explosion> explosions = new ArrayList<>();

    // ==========================================
    // 4. CONSTRUCTOR
    // ==========================================

    public Worm(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 1, 130, 14);
    }

    public Worm(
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

        // Một chu kỳ tấn công = đúng một vòng animation Attack
        this.attackCooldown = ATTACK_COUNT * ATTACK_FRAME_MS;

        this.hurtDuration = HURT_TIME_MS;
        this.deathAnimationDuration =
                DEAD_COUNT * DEAD_FRAME_MS + DEAD_HOLD_MS + BLINK_TIME_MS;

        loadWormSprites();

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

    private void loadWormSprites() {

        try {

            idleFrames = loadStrip(IDLE_FILE, IDLE_COUNT, BODY_SIZE, DRAW_SCALE, true);
            walkFrames = loadStrip(WALK_FILE, WALK_COUNT, BODY_SIZE, DRAW_SCALE, true);
            attackFrames = loadStrip(ATTACK_FILE, ATTACK_COUNT, BODY_SIZE, DRAW_SCALE, true);
            hurtFrames = loadStrip(HURT_FILE, HURT_COUNT, BODY_SIZE, DRAW_SCALE, true);
            deadFrames = loadStrip(DEAD_FILE, DEAD_COUNT, BODY_SIZE, DRAW_SCALE, true);

            fireFrames = loadStrip(FIRE_FILE, FIRE_COUNT, PROJ_SIZE, PROJ_SCALE, false)[SIDE_RIGHT];
            explosionFrames = loadStrip(EXPLOSION_FILE, EXPLOSION_COUNT, PROJ_SIZE, PROJ_SCALE, false)[SIDE_RIGHT];

            spritesLoaded = true;

            System.out.println("Worm sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite Worm: " + e.getMessage());
        }
    }

    private InputStream openImage(String fileName) throws IOException {

        InputStream stream =
                getClass().getResourceAsStream("/" + SPRITE_FOLDER + "/" + fileName);

        if (stream != null) {
            return stream;
        }

        Path path = Path.of("res", "Monster", "Worm", fileName);

        if (Files.isRegularFile(path)) {
            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName + " tại " + path.toAbsolutePath()
        );
    }

    // Đọc ảnh dải ngang, frame vuông cạnh frameSize, cắt + phóng to (+ lật nếu cần)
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
            throw new IOException(fileName + " không phải ảnh hợp lệ");
        }

        if (strip.getWidth() < frameSize * frameCount
                || strip.getHeight() < frameSize) {

            throw new IOException(
                    fileName + " quá nhỏ. Yêu cầu tối thiểu "
                    + (frameSize * frameCount) + "x" + frameSize
                    + ", thực tế " + strip.getWidth() + "x" + strip.getHeight()
            );
        }

        BufferedImage[][] result = new BufferedImage[2][frameCount];

        for (int i = 0; i < frameCount; i++) {

            BufferedImage cell = strip.getSubimage(
                    i * frameSize,
                    0,
                    frameSize,
                    frameSize
            );

            BufferedImage right = scaleFrame(cell, scale);

            result[SIDE_RIGHT][i] = right;

            if (withFlip) {
                result[SIDE_LEFT][i] = flipHorizontal(right);
            }
        }

        return result;
    }

    // ==========================================
    // 6. PHÓNG TO VÀ LẬT FRAME
    // ==========================================

    private static BufferedImage scaleFrame(BufferedImage src, double scale) {

        int w = (int) Math.round(src.getWidth() * scale);
        int h = (int) Math.round(src.getHeight() * scale);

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
            lastFiredCycle = -1;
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
                // Mỗi chu kỳ chạy hết 16 frame, frame phun lửa là frame 11
                long phase = elapsed % attackCooldown;

                BufferedImage[] frames = attackFrames[side];
                int index = (int) (phase / ATTACK_FRAME_MS);

                return frames[Math.min(index, frames.length - 1)];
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

                // Phát hết animation rồi giữ nguyên frame cuối (nằm trên đất)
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
    // 9. ĐÒN BẮN CẦU LỬA
    // ==========================================

    private double distanceToPlayer() {

        double dx = getPlayer().getX() - x;
        double dy = getPlayer().getY() - y;

        return Math.sqrt(dx * dx + dy * dy);
    }

    // Điểm cầu lửa bay ra (miệng worm), phụ thuộc hướng nhìn
    private double muzzleX() {

        double centerX = x + GamePanel.TILE_SIZE / 2.0;
        double offset = MUZZLE_DX * DRAW_SCALE;

        return facingLeft ? centerX - offset : centerX + offset;
    }

    private double muzzleY() {

        double groundY = y + GamePanel.TILE_SIZE + GROUND_OFFSET;

        return groundY - MUZZLE_UP * DRAW_SCALE;
    }

    // Worm đang ATTACK: tự quản lý chu kỳ bắn (không gây sát thương trực tiếp)
    private void updateAttack(long now) {

        updateFacingDirection();

        // Player chạy quá xa thì quay lại đuổi
        if (distanceToPlayer() > ATTACK_LEAVE_RANGE) {
            state = MonsterState.CHASE;
            speed = chaseSpeed;
            return;
        }

        long elapsed = now - stateStartTime;
        long cycle = elapsed / attackCooldown;
        long phase = elapsed % attackCooldown;

        // Mỗi chu kỳ bắn đúng một quả, khi animation tới frame phun lửa
        if (cycle != lastFiredCycle && phase >= FIRE_FRAME * ATTACK_FRAME_MS) {

            lastFiredCycle = cycle;
            shootFireball(now);
        }
    }

    // Giới hạn góc bắn (độ, hệ toán học: 0 = sang phải, 90 = lên, 180 = sang trái, 270 = xuống).
    // Vùng cấm: (60, 120) hướng lên và (240, 300) hướng xuống.
    private static final double UP_LIMIT_RIGHT = 60;
    private static final double UP_LIMIT_LEFT = 120;
    private static final double DOWN_LIMIT_LEFT = 240;
    private static final double DOWN_LIMIT_RIGHT = 300;

    // Đưa góc về vùng được phép:
    //   [-60; 60] và [120; 240] giữ nguyên
    //   (60; 90) -> 60     [90; 120) -> 120    (góc phần tư I và II)
    //   (240; 270) -> 240  [270; 300) -> 300   (góc phần tư III và IV)
    // Đúng 90 hoặc 270 độ thì chọn phía Worm đang nhìn.
    private double clampFireAngle(double deg) {

        deg = ((deg % 360) + 360) % 360;

        if (deg > UP_LIMIT_RIGHT && deg < UP_LIMIT_LEFT) {

            if (deg < 90) return UP_LIMIT_RIGHT;
            if (deg > 90) return UP_LIMIT_LEFT;

            return facingLeft ? UP_LIMIT_LEFT : UP_LIMIT_RIGHT;
        }

        if (deg > DOWN_LIMIT_LEFT && deg < DOWN_LIMIT_RIGHT) {

            if (deg < 270) return DOWN_LIMIT_LEFT;
            if (deg > 270) return DOWN_LIMIT_RIGHT;

            return facingLeft ? DOWN_LIMIT_LEFT : DOWN_LIMIT_RIGHT;
        }

        return deg;
    }

    // Bắn về phía Player tại thời điểm phóng, góc bị giới hạn bởi clampFireAngle
    private void shootFireball(long now) {

        int tile = GamePanel.TILE_SIZE;

        double startX = muzzleX();
        double startY = muzzleY();

        double targetX = getPlayer().getX() + tile / 2.0;
        double targetY = getPlayer().getY() + tile / 2.0;

        double dx = targetX - startX;
        double dy = targetY - startY;

        double angleDeg;

        if (Math.sqrt(dx * dx + dy * dy) < 1) {
            // Player ngay sát miệng: bắn theo hướng nhìn
            angleDeg = facingLeft ? 180 : 0;
        } else {
            // Trục y màn hình hướng xuống nên đảo dấu dy để có góc toán học
            angleDeg = clampFireAngle(Math.toDegrees(Math.atan2(-dy, dx)));
        }

        double rad = Math.toRadians(angleDeg);

        double vx = Math.cos(rad) * FIREBALL_SPEED;
        double vy = -Math.sin(rad) * FIREBALL_SPEED;

        fireballs.add(new Fireball(startX, startY, vx, vy, now));
    }

    private void updateProjectiles(long now) {

        int tile = GamePanel.TILE_SIZE;

        double playerX = getPlayer().getX() + tile / 2.0;
        double playerY = getPlayer().getY() + tile / 2.0;

        Iterator<Fireball> it = fireballs.iterator();

        while (it.hasNext()) {

            Fireball f = it.next();

            f.x += f.vx;
            f.y += f.vy;
            f.traveled += FIREBALL_SPEED;

            double dx = playerX - f.x;
            double dy = playerY - f.y;

            // Trúng Player: gây sát thương rồi nổ
            if (Math.sqrt(dx * dx + dy * dy) <= FIREBALL_HIT_RADIUS) {

                getPlayer().takeDamage(getCurrentAttackDamage());
                explosions.add(new Explosion(f.x, f.y, now));
                it.remove();
                continue;
            }

            // Hết tầm: nổ tại chỗ (không gây sát thương)
            if (f.traveled >= FIREBALL_MAX_DISTANCE) {

                explosions.add(new Explosion(f.x, f.y, now));
                it.remove();
            }
        }

        long explosionDuration = EXPLOSION_COUNT * EXPLOSION_FRAME_MS;

        explosions.removeIf(e -> now - e.startTime >= explosionDuration);
    }

    // ==========================================
    // 10. UPDATE
    // ==========================================

    @Override
    public void update() {

        long now = System.currentTimeMillis();

        // Quái chết: cầu lửa đang bay biến mất, vụ nổ đang chạy thì chạy nốt
        if (state == MonsterState.DEAD || hp <= 0) {
            fireballs.clear();
            updateProjectiles(now);
            return;
        }

        updateProjectiles(now);

        // ATTACK do Worm tự xử lý (bắn cầu lửa), không dùng đòn đánh trực tiếp của Monster
        if (state == MonsterState.ATTACK) {

            if (updateCombatEffects(FRAME_MS / 1000.0)) {
                return;
            }

            updateAttack(now);
            updateSide();
            syncStateTime();
            return;
        }

        // AI, di chuyển, choáng và góc nhìn nằm trong Monster
        super.update();

        updateSide();

        // Nếu đổi trạng thái thì chạy lại animation
        syncStateTime();
    }

    // ==========================================
    // 11. VÙNG TẤN CÔNG
    // ==========================================

    // Monster dùng hàm này để chuyển CHASE -> ATTACK: Worm bắn từ xa
    @Override
    protected boolean isPlayerInAttackRange() {
        return distanceToPlayer() <= ATTACK_RANGE;
    }

    // ==========================================
    // 12. DRAW
    // ==========================================

    private void drawProjectiles(Graphics2D g2) {

        long now = System.currentTimeMillis();

        // Cầu lửa: xoay theo hướng bay
        for (Fireball f : fireballs) {

            int index = (int) (((now - f.startTime) / FIRE_FRAME_MS) % fireFrames.length);
            BufferedImage frame = fireFrames[index];

            AffineTransform old = g2.getTransform();

            g2.translate(f.x, f.y);
            g2.rotate(f.angle);
            g2.drawImage(frame, -frame.getWidth() / 2, -frame.getHeight() / 2, null);

            g2.setTransform(old);
        }

        // Vụ nổ
        for (Explosion e : explosions) {

            int index = (int) ((now - e.startTime) / EXPLOSION_FRAME_MS);
            index = Math.max(0, Math.min(index, explosionFrames.length - 1));

            BufferedImage frame = explosionFrames[index];

            int drawX = (int) Math.round(e.x - frame.getWidth() / 2.0);
            int drawY = (int) Math.round(e.y - frame.getHeight() / 2.0);

            g2.drawImage(frame, drawX, drawY, null);
        }
    }

    private void drawBody(Graphics2D g2) {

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

        // Điểm neo ở chân Worm
        int centerX = x + tileSize / 2;
        int groundY = y + tileSize + GROUND_OFFSET;

        // Căn thân vào giữa ô. Frame lật ngang thì cột thân cũng đối xứng
        int anchor = facingLeft
                ? frame.getWidth() - (int) Math.round((ANCHOR_X + 1) * DRAW_SCALE)
                : (int) Math.round(ANCHOR_X * DRAW_SCALE);

        int drawX = centerX - anchor;
        int drawY = groundY - (int) Math.round(GROUND_Y * DRAW_SCALE);

        g2.drawImage(frame, drawX, drawY, null);
    }

    @Override
    public void draw(Graphics2D g2) {

        // Không tải được sprite thì vẽ hình tròn mặc định để vẫn thấy quái
        if (!spritesLoaded) {
            super.draw(g2);
            return;
        }

        drawBody(g2);

        // Cầu lửa và vụ nổ vẽ sau để nằm đè lên thân quái
        drawProjectiles(g2);
    }
}