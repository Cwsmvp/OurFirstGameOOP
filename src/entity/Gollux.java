package entity;

import Main.GamePanel;

import java.awt.AlphaComposite;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

public class Gollux extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Gollux dùng 6 ảnh dải ngang, đặt trong res/Monster/Gollux/:
     *
     *   gollux_idle.png      5 frame  (ô 128x128)
     *   gollux_move.png      8 frame  (ô 384x128) - đuổi theo Player
     *   gollux_attack_A.png 17 frame  (ô 384x128) - đòn dậm đất (bụi bắn ra)
     *   gollux_attack_B.png 19 frame  (ô 384x128) - đòn vung tay (vệt cung)
     *   gollux_hit.png       4 frame  (ô 384x128) - bị đánh
     *   gollux_healing.png  25 frame  (ô 320x106) - hồi máu
     *
     * Không có sprite chết, nên khi chết Gollux mờ dần rồi biến mất.
     * gollux_healing.png là ảnh nền trắng (không có kênh alpha),
     * nên khi tải sẽ tự xóa nền trắng.
     *
     * Các ô rất rộng nhưng thân quái chỉ chiếm giữa ô, nên mỗi frame được
     * cắt lại một vùng hẹp quanh thân để đỡ tốn bộ nhớ. Sau khi cắt, cột
     * giữa thân luôn nằm ở ANCHOR_X và bàn chân nằm ở dòng dưới cùng.
     *
     * Sprite gốc quay sang PHẢI:
     *   - Hướng PHẢI : dùng nguyên frame gốc
     *   - Hướng TRÁI : lật ngang các frame (làm lúc tải)
     */

    private static final String SPRITE_FOLDER = "Monster/Gollux";

    private static final String IDLE_FILE = "gollux_idle.png";
    private static final String MOVE_FILE = "gollux_move.png";
    private static final String ATTACK_A_FILE = "gollux_attack_A.png";
    private static final String ATTACK_B_FILE = "gollux_attack_B.png";
    private static final String HIT_FILE = "gollux_hit.png";
    private static final String HEAL_FILE = "gollux_healing.png";

    private static final int IDLE_COUNT = 5;
    private static final int MOVE_COUNT = 8;
    private static final int ATTACK_A_COUNT = 17;
    private static final int ATTACK_B_COUNT = 19;
    private static final int HIT_COUNT = 4;
    private static final int HEAL_COUNT = 25;

    // Kích thước ô trong ảnh gốc
    private static final int CELL_IDLE = 128;
    private static final int CELL_WIDE = 384;   // move, attack, hit
    private static final int CELL_HEAL = 320;

    // Vùng cắt quanh thân (tính trong từng ô)
    private static final int CROP_W = 160;
    private static final int CROP_W_IDLE = 128;   // ô idle chỉ rộng 128 nên lấy trọn ô
    private static final int CROP_X_IDLE = 0;
    private static final int CROP_X_WIDE = 128;
    private static final int CROP_X_HEAL = 96;

    private static final int CROP_Y = 30;       // idle, move, attack, hit
    private static final int CROP_H = 98;       // chân ở dòng 127 của ô 128
    private static final int CROP_Y_HEAL = 48;  // ô healing cao 106
    private static final int CROP_H_HEAL = 58;

    // Sau khi cắt, cột giữa thân của mọi frame đều nằm ở đây
    private static final int ANCHOR_X = 67;

    private static final int SIDE_RIGHT = 0;
    private static final int SIDE_LEFT = 1;

    // Frame gây sát thương của mỗi đòn: bụi bắn ra (A) / vệt cung lớn nhất (B).
    // Animation phát bắt đầu từ frame này ngay tại mốc gây sát thương,
    // rồi chạy hết các frame còn lại, cuối cùng là các frame lấy đà
    private static final int ATTACK_A_HIT_FRAME = 5;
    private static final int ATTACK_B_HIT_FRAME = 5;

    // [0 = phải, 1 = trái][chỉ số frame]
    private BufferedImage[][] idleFrames;
    private BufferedImage[][] moveFrames;
    private BufferedImage[][] attackAFrames;
    private BufferedImage[][] attackBFrames;
    private BufferedImage[][] hitFrames;
    private BufferedImage[][] healFrames;

    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 160;
    private static final long MOVE_FRAME_MS = 110;

    // Thời gian bị choáng khi trúng đòn (4 frame hit, mỗi frame 100ms)
    private static final long HURT_TIME_MS = 400;

    // Không có sprite chết: mờ dần trong khoảng này rồi biến mất
    private static final long DEATH_FADE_MS = 1000;

    // Frame hit dùng làm tư thế khi chết
    private static final int DEATH_POSE_FRAME = 1;

    private MonsterState lastState = MonsterState.IDLE;
    private long stateStartTime = System.currentTimeMillis();

    // Gollux đang quay sang trái hay phải (sprite gốc quay sang phải)
    private boolean facingLeft = false;

    // ==========================================
    // 3. KÍCH THƯỚC HIỂN THỊ VÀ TẦM ĐÁNH
    // ==========================================

    // Hệ số phóng to sprite. 1.5 cho Gollux to vừa phải (cao khoảng 90 px);
    // muốn nét pixel đều hơn thì dùng 1.0 hoặc 2.0.
    private static final double DRAW_SCALE = 1.2;

    // Chân Gollux nằm thấp hơn đáy ô TILE_SIZE bao nhiêu pixel (chỉnh nếu bị lệch)
    private static final int GROUND_OFFSET = 0;

    // Tầm đánh tính từ tâm Gollux đến tâm Player
    private static final double ATTACK_REACH = GamePanel.TILE_SIZE * 1.5;

    // ==========================================
    // 4. HỒI MÁU (HEALING)
    // ==========================================

    // Sau bao nhiêu lần trúng đòn thì hồi máu
    private static final int HITS_TO_HEAL = 3;

    // Hồi bao nhiêu phần trăm máu tối đa (0.05 = 5%)
    private static final double HEAL_PERCENT = 0.05;

    // 25 frame x 80ms = 2000ms
    private static final long HEAL_FRAME_MS = 80;

    // Máu được cộng vào ở frame này (frame loé sáng, đếm từ 0)
    private static final int HEAL_APPLY_FRAME = 19;

    private final int chaseSpeed;

    private int hitCounter = 0;
    private boolean healing = false;
    private boolean healApplied = false;
    private long healStartTime = 0;

    // ==========================================
    // 5. CONSTRUCTOR
    // ==========================================

    public Gollux(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 1, 400, 22);
    }

    public Gollux(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int speed,
            int maxHp,
            int damage
    ) {
        super(gp, player, x, y, speed, maxHp, damage);

        // Cùng công thức với Monster: tốc độ đuổi = tốc độ cơ bản + 2
        this.chaseSpeed = Math.max(1, speed) + 2;

        // Chậm, trâu, đánh đau. Một chu kỳ = một vòng animation của một đòn
        this.attackCooldown = 1500;

        this.hurtDuration = HURT_TIME_MS;
        this.deathAnimationDuration = DEATH_FADE_MS;

        loadGolluxSprites();
    }

    // ==========================================
    // 6. TẢI SPRITE
    // ==========================================

    private void loadGolluxSprites() {

        try {

            idleFrames = loadStrip(IDLE_FILE, IDLE_COUNT,
                    CELL_IDLE, CROP_X_IDLE, CROP_Y, CROP_W_IDLE, CROP_H);

            moveFrames = loadStrip(MOVE_FILE, MOVE_COUNT,
                    CELL_WIDE, CROP_X_WIDE, CROP_Y, CROP_W, CROP_H);

            attackAFrames = loadStrip(ATTACK_A_FILE, ATTACK_A_COUNT,
                    CELL_WIDE, CROP_X_WIDE, CROP_Y, CROP_W, CROP_H);

            attackBFrames = loadStrip(ATTACK_B_FILE, ATTACK_B_COUNT,
                    CELL_WIDE, CROP_X_WIDE, CROP_Y, CROP_W, CROP_H);

            hitFrames = loadStrip(HIT_FILE, HIT_COUNT,
                    CELL_WIDE, CROP_X_WIDE, CROP_Y, CROP_W, CROP_H);

            healFrames = loadStrip(HEAL_FILE, HEAL_COUNT,
                    CELL_HEAL, CROP_X_HEAL, CROP_Y_HEAL, CROP_W, CROP_H_HEAL);

            spritesLoaded = true;

            System.out.println("Gollux sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite Gollux: " + e.getMessage());
        }
    }

    private InputStream openImage(String fileName) throws IOException {

        InputStream stream =
                getClass().getResourceAsStream("/" + SPRITE_FOLDER + "/" + fileName);

        if (stream != null) {
            return stream;
        }

        Path path = Path.of("res", "Monster", "Gollux", fileName);

        if (Files.isRegularFile(path)) {
            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName + " tại " + path.toAbsolutePath()
        );
    }

    // Đọc một ảnh dải ngang, mỗi ô cellWidth, cắt vùng (cropX, cropY, cropW, cropH)
    // trong từng ô, rồi phóng to và lật (phải + trái)
    private BufferedImage[][] loadStrip(
            String fileName,
            int frameCount,
            int cellWidth,
            int cropX,
            int cropY,
            int cropW,
            int cropH
    ) throws IOException {

        BufferedImage strip;

        try (InputStream stream = openImage(fileName)) {
            strip = ImageIO.read(stream);
        }

        if (strip == null) {
            throw new IOException(fileName + " không phải ảnh hợp lệ");
        }

        // Ảnh không có kênh alpha (nền trắng) thì xóa nền trắng
        if (!strip.getColorModel().hasAlpha()) {
            strip = removeWhiteBackground(strip);
        }

        if (cropX + cropW > cellWidth) {

            throw new IOException(
                    fileName + ": vùng cắt (" + (cropX + cropW)
                    + " px) rộng hơn ô (" + cellWidth + " px)"
            );
        }

        if (strip.getWidth() < cellWidth * frameCount
                || strip.getHeight() < cropY + cropH) {

            throw new IOException(
                    fileName + " quá nhỏ. Yêu cầu tối thiểu "
                    + (cellWidth * frameCount) + "x" + (cropY + cropH)
                    + ", thực tế " + strip.getWidth() + "x" + strip.getHeight()
            );
        }

        BufferedImage[][] result = new BufferedImage[2][frameCount];

        for (int i = 0; i < frameCount; i++) {

            BufferedImage cell = strip.getSubimage(
                    i * cellWidth + cropX,
                    cropY,
                    cropW,
                    cropH
            );

            BufferedImage right = scaleFrame(cell);

            result[SIDE_RIGHT][i] = right;
            result[SIDE_LEFT][i] = flipHorizontal(right);
        }

        return result;
    }

    // Đổi pixel trắng thành trong suốt
    private static BufferedImage removeWhiteBackground(BufferedImage src) {

        int w = src.getWidth();
        int h = src.getHeight();

        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);

        for (int py = 0; py < h; py++) {
            for (int px = 0; px < w; px++) {

                int rgb = src.getRGB(px, py);

                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;

                if (r >= 250 && g >= 250 && b >= 250) {
                    out.setRGB(px, py, 0x00000000);
                } else {
                    out.setRGB(px, py, 0xFF000000 | (rgb & 0x00FFFFFF));
                }
            }
        }

        return out;
    }

    // ==========================================
    // 7. PHÓNG TO VÀ LẬT FRAME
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
    // 8. HƯỚNG TRÁI / PHẢI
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
    // 9. CHỌN FRAME HIỆN TẠI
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

        // Chết: giữ tư thế bị đánh (mờ dần được xử lý trong draw)
        if (state == MonsterState.DEAD) {
            return hitFrames[side][DEATH_POSE_FRAME];
        }

        // Đang hồi máu: chạy animation healing, bất kể trạng thái bên dưới
        if (healing) {

            BufferedImage[] frames = healFrames[side];
            int index = (int) ((now - healStartTime) / HEAL_FRAME_MS);

            return frames[Math.max(0, Math.min(index, frames.length - 1))];
        }

        switch (state) {

            case CHASE: {
                BufferedImage[] frames = moveFrames[side];
                return frames[(int) ((elapsed / MOVE_FRAME_MS) % frames.length)];
            }

            case ATTACK: {
                // Mỗi chu kỳ hồi chiêu chạy hết một đòn, luân phiên A rồi B
                long cycle = elapsed / attackCooldown;
                long phase = elapsed % attackCooldown;

                boolean useA = (cycle % 2 == 0);

                BufferedImage[] frames =
                        useA ? attackAFrames[side] : attackBFrames[side];

                int hitFrame = useA ? ATTACK_A_HIT_FRAME : ATTACK_B_HIT_FRAME;

                // Bắt đầu từ frame gây sát thương rồi quay vòng qua các frame còn lại
                int step = (int) (phase * frames.length / attackCooldown);
                int index = (hitFrame + step) % frames.length;

                return frames[index];
            }

            case HURT: {
                // Tính từ lần trúng đòn gần nhất, nên bị đánh liên tiếp
                // thì animation bắt đầu lại từ đầu
                long hurtElapsed = now - hurtStartTime;

                BufferedImage[] frames = hitFrames[side];
                int index = (int) (hurtElapsed * frames.length / hurtDuration);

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
    // 10. NHẬN SÁT THƯƠNG + HỒI MÁU
    // ==========================================

    @Override
    public void takeDamage(int damage) {

        if (damage <= 0 || hp <= 0) {
            return;
        }

        // Đang hồi máu: vẫn nhận sát thương nhưng KHÔNG bị ngắt
        // (không choáng, không đổi trạng thái, không tính vào số lần trúng đòn)
        if (healing) {

            hp -= damage;

            if (hp <= 0) {
                hp = 0;
                healing = false;
                state = MonsterState.DEAD;
                deathStartTime = System.currentTimeMillis();
            }

            return;
        }

        super.takeDamage(damage);

        // Chết rồi thì không đếm nữa
        if (hp <= 0) {
            return;
        }

        hitCounter++;

        if (hitCounter >= HITS_TO_HEAL) {
            startHealing();
        }
    }

    private void startHealing() {

        healing = true;
        healApplied = false;
        healStartTime = System.currentTimeMillis();

        hitCounter = 0;
    }

    private void updateHealing(long now) {

        // Hồi máu không bị ngắt: Gollux đứng yên và chỉ quay mặt theo Player
        updateFacingDirection();
        updateSide();

        long elapsed = now - healStartTime;

        // Cộng máu đúng một lần, ở frame loé sáng
        if (!healApplied && elapsed >= HEAL_APPLY_FRAME * HEAL_FRAME_MS) {

            healApplied = true;

            int amount = Math.max(1, (int) Math.round(getMaxHp() * HEAL_PERCENT));
            hp = Math.min(getMaxHp(), hp + amount);
        }

        // Hết animation: quay lại đuổi Player
        if (elapsed >= HEAL_COUNT * HEAL_FRAME_MS) {

            healing = false;

            state = MonsterState.CHASE;
            speed = chaseSpeed;

            lastState = MonsterState.CHASE;
            stateStartTime = now;
        }
    }

    // ==========================================
    // 11. UPDATE
    // ==========================================

    @Override
    public void update() {

        if (state == MonsterState.DEAD || hp <= 0) {
            return;
        }

        // Đang hồi máu: không di chuyển, không đánh, không bị choáng
        if (healing) {
            updateHealing(System.currentTimeMillis());
            return;
        }

        // AI, di chuyển, tấn công, choáng và góc nhìn nằm trong Monster
        super.update();

        updateSide();

        // Nếu đổi trạng thái thì chạy lại animation
        syncStateTime();
    }

    // ==========================================
    // 12. VÙNG TẤN CÔNG
    // ==========================================

    @Override
    protected boolean isPlayerInAttackRange() {

        double dx = getPlayer().getX() - x;
        double dy = getPlayer().getY() - y;

        return Math.sqrt(dx * dx + dy * dy) <= ATTACK_REACH;
    }

    // ==========================================
    // 13. DRAW
    // ==========================================

    @Override
    public void draw(Graphics2D g2) {

        // Không tải được sprite thì vẽ hình tròn mặc định để vẫn thấy quái
        if (!spritesLoaded) {
            super.draw(g2);
            return;
        }

        float alpha = 1f;

        if (state == MonsterState.DEAD) {

            long elapsed = System.currentTimeMillis() - deathStartTime;

            if (elapsed >= deathAnimationDuration) {
                return;
            }

            // Không có sprite chết: mờ dần
            alpha = 1f - (float) elapsed / deathAnimationDuration;
        }

        // Cập nhật mốc thời gian nếu trạng thái vừa đổi (ví dụ vừa bị đánh chết)
        syncStateTime();

        BufferedImage frame = getCurrentFrame();

        int tileSize = GamePanel.TILE_SIZE;

        // Điểm neo ở chân Gollux
        int centerX = x + tileSize / 2;
        int groundY = y + tileSize + GROUND_OFFSET;

        // Căn thân vào giữa ô. Frame lật ngang thì cột thân cũng đối xứng
        int anchor = facingLeft
                ? frame.getWidth() - (int) Math.round((ANCHOR_X + 1) * DRAW_SCALE)
                : (int) Math.round(ANCHOR_X * DRAW_SCALE);

        int drawX = centerX - anchor;

        // Bàn chân nằm ở dòng dưới cùng của frame đã cắt
        int drawY = groundY - frame.getHeight();

        Composite oldComposite = g2.getComposite();

        if (alpha < 1f) {
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        }

        g2.drawImage(frame, drawX, drawY, null);

        g2.setComposite(oldComposite);
    }
}