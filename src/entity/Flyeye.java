package entity;

import Main.GamePanel;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

public class Flyeye extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Flyeye dùng 4 ảnh dải ngang, mỗi frame 150x150 px, đặt trong res/Monster/Flyeye/:
     *
     *   Fe_Fly.png     8 frame - bay (IDLE và CHASE dùng chung, CHASE đập cánh nhanh hơn)
     *   Fe_Attack.png  8 frame - tấn công
     *   Fe_Hurt.png    4 frame - bị đánh
     *   Fe_Dead.png    4 frame - chết
     *
     * Sprite gốc quay sang PHẢI:
     *   - Hướng PHẢI : dùng nguyên frame gốc
     *   - Hướng TRÁI : lật ngang các frame (làm lúc tải)
     */

    private static final String SPRITE_FOLDER = "Monster/Flyeye";

    private static final String FLY_FILE = "Fe_Fly.png";
    private static final String ATTACK_FILE = "Fe_Attack.png";
    private static final String HURT_FILE = "Fe_Hurt.png";
    private static final String DEAD_FILE = "Fe_Dead.png";

    private static final int FRAME_SIZE = 150;

    private static final int FLY_COUNT = 8;
    private static final int ATTACK_COUNT = 8;
    private static final int HURT_COUNT = 4;
    private static final int DEAD_COUNT = 4;

    // Tâm thân Flyeye trong frame 150x150 (đo từ sprite)
    private static final int ANCHOR_X = 77;
    private static final int ANCHOR_Y = 77;

    private static final int SIDE_RIGHT = 0;
    private static final int SIDE_LEFT = 1;

    // Frame 0-1: dang cánh | 2-5: co người lấy đà | 6-7: lao xuống cắn
    // Phát bắt đầu từ frame cắn (6) ngay tại mốc gây sát thương,
    // phần còn lại là lấy đà cho đòn kế tiếp
    private static final int[] ATTACK_ORDER = { 6, 7, 0, 1, 2, 3, 4, 5 };

    // [0 = phải, 1 = trái][chỉ số frame]
    private final BufferedImage[][] flyFrames = new BufferedImage[2][FLY_COUNT];
    private final BufferedImage[][] attackFrames = new BufferedImage[2][ATTACK_COUNT];
    private final BufferedImage[][] hurtFrames = new BufferedImage[2][HURT_COUNT];
    private final BufferedImage[][] deadFrames = new BufferedImage[2][DEAD_COUNT];

    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    // IDLE đập cánh chậm, CHASE đập cánh nhanh hơn (cùng dùng Fe_Fly.png)
    private static final long IDLE_FLAP_MS = 120;
    private static final long CHASE_FLAP_MS = 60;

    private static final long HURT_TIME_MS = 400;

    // Chết: 4 frame x 150ms, nằm yên DEAD_HOLD_MS, nhấp nháy BLINK_TIME_MS
    private static final long DEAD_FRAME_MS = 150;
    private static final long DEAD_HOLD_MS = 400;
    private static final long BLINK_TIME_MS = 600;

    private MonsterState lastState = MonsterState.IDLE;
    private long stateStartTime = System.currentTimeMillis();

    // Vị trí hiện tại trong chu kỳ đập cánh (đơn vị: frame, số thực).
    // Cộng dồn theo thời gian nên khi đổi IDLE -> CHASE cánh không bị giật về frame 0,
    // chỉ đập nhanh lên.
    private double flapPosition = 0;
    private long lastFlapTick = System.currentTimeMillis();

    private boolean facingLeft = false;

    // ==========================================
    // 3. HIỂN THỊ VÀ TẦM ĐÁNH
    // ==========================================

    // Thân Flyeye trong sprite rộng ~40 px; phóng 1.5 lần cho vừa với ô TILE_SIZE
    private static final double DRAW_SCALE = 1.5;

    // Nhấp nhô lên xuống khi bay (pixel) và tốc độ nhấp nhô
    private static final double BOB_AMPLITUDE = 3.0;
    private static final double BOB_SPEED = 0.005;

    // Bóng đổ dưới đất cho cảm giác đang bay
    private static final boolean DRAW_SHADOW = true;

    private static final double ATTACK_REACH = GamePanel.TILE_SIZE * 0.9;

    // ==========================================
    // 4. CONSTRUCTOR
    // ==========================================

    public Flyeye(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 2, 50, 8);
    }

    public Flyeye(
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

        // Cắn nhanh, sát thương nhẹ
        this.attackCooldown = 600;

        this.hurtDuration = HURT_TIME_MS;
        this.deathAnimationDuration =
                DEAD_COUNT * DEAD_FRAME_MS + DEAD_HOLD_MS + BLINK_TIME_MS;

        loadFlyeyeSprites();

        // Hitbox ôm sát model: tự đo từ frame idle
        if (flyFrames[0][0] != null) {
            fitCombatHitboxToSprite(
                    flyFrames[0],
                    (int) Math.round(ANCHOR_X * DRAW_SCALE),
                    (int) Math.round(ANCHOR_Y * DRAW_SCALE + GamePanel.TILE_SIZE / 2.0),
                    1.0
            );
        }
    }

    // ==========================================
    // 5. TẢI SPRITE
    // ==========================================

    private void loadFlyeyeSprites() {

        try {

            loadStrip(FLY_FILE, FLY_COUNT, flyFrames);
            loadStrip(ATTACK_FILE, ATTACK_COUNT, attackFrames);
            loadStrip(HURT_FILE, HURT_COUNT, hurtFrames);
            loadStrip(DEAD_FILE, DEAD_COUNT, deadFrames);

            spritesLoaded = true;

            System.out.println("Flyeye sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite Flyeye: " + e.getMessage());
        }
    }

    private InputStream openImage(String fileName) throws IOException {

        InputStream stream =
                getClass().getResourceAsStream("/" + SPRITE_FOLDER + "/" + fileName);

        if (stream != null) {
            return stream;
        }

        Path path = Path.of("res", "Monster", "Flyeye", fileName);

        if (Files.isRegularFile(path)) {
            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName + " tại " + path.toAbsolutePath()
        );
    }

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

    private static BufferedImage scaleFrame(BufferedImage src) {

        int w = (int) Math.round(src.getWidth() * DRAW_SCALE);
        int h = (int) Math.round(src.getHeight() * DRAW_SCALE);

        if (w == src.getWidth() && h == src.getHeight()) {
            return src;
        }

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
    // 8. ĐẬP CÁNH (IDLE / CHASE DÙNG CHUNG FE_FLY)
    // ==========================================

    private void updateFlap() {

        long now = System.currentTimeMillis();
        long dt = now - lastFlapTick;
        lastFlapTick = now;

        // CHASE đập nhanh hơn IDLE
        long frameMs = (state == MonsterState.CHASE) ? CHASE_FLAP_MS : IDLE_FLAP_MS;

        flapPosition = (flapPosition + (double) dt / frameMs) % FLY_COUNT;
    }

    // ==========================================
    // 9. CHỌN FRAME HIỆN TẠI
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

            case ATTACK: {
                // Một vòng animation = một chu kỳ hồi chiêu; frame cắn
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

                return frames[Math.max(0, Math.min(index, frames.length - 1))];
            }

            case CHASE:
            case IDLE:
            default: {
                BufferedImage[] frames = flyFrames[side];
                return frames[(int) flapPosition % frames.length];
            }
        }
    }

    // ==========================================
    // 10. UPDATE
    // ==========================================

    @Override
    public void update() {

        if (state == MonsterState.DEAD || hp <= 0) {
            return;
        }

        super.update();

        updateSide();
        updateFlap();

        syncStateTime();
    }

    // ==========================================
    // 11. VÙNG TẤN CÔNG
    // ==========================================

    @Override
    protected boolean isPlayerInAttackRange() {

        double dx = getPlayer().getX() - x;
        double dy = getPlayer().getY() - y;

        return Math.sqrt(dx * dx + dy * dy) <= ATTACK_REACH;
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

        long now = System.currentTimeMillis();

        if (state == MonsterState.DEAD) {

            long elapsed = now - deathStartTime;

            if (elapsed >= deathAnimationDuration) {
                return;
            }

            long blinkStart = deathAnimationDuration - BLINK_TIME_MS;

            if (elapsed >= blinkStart
                    && ((elapsed - blinkStart) / blinkInterval) % 2 != 0) {
                return;
            }
        }

        syncStateTime();

        BufferedImage frame = getCurrentFrame();

        int tileSize = GamePanel.TILE_SIZE;

        int centerX = x + tileSize / 2;
        int centerY = y + tileSize / 2;

        // Nhấp nhô lên xuống khi còn sống
        int bob = 0;

        if (state != MonsterState.DEAD) {
            bob = (int) Math.round(Math.sin(now * BOB_SPEED) * BOB_AMPLITUDE);
        }

        // Bóng đổ dưới chân ô (không nhấp nhô theo thân)
        if (DRAW_SHADOW && state != MonsterState.DEAD) {

            Composite old = g2.getComposite();

            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.3f));
            g2.setColor(Color.BLACK);
            g2.fillOval(centerX - tileSize / 4, y + tileSize - 6, tileSize / 2, 8);

            g2.setComposite(old);
        }

        // Frame lật ngang thì cột tâm thân cũng đối xứng
        int anchorX = facingLeft
                ? frame.getWidth() - (int) Math.round((ANCHOR_X + 1) * DRAW_SCALE)
                : (int) Math.round(ANCHOR_X * DRAW_SCALE);

        int anchorY = (int) Math.round(ANCHOR_Y * DRAW_SCALE);

        int drawX = centerX - anchorX;
        int drawY = centerY + bob - anchorY;

        g2.drawImage(frame, drawX, drawY, null);
    }
}