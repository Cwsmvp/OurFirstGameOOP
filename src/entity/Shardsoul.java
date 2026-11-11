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

public class Shardsoul extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Shardsoul dùng MỘT sprite sheet 512x320, lưới ô 64x64 px,
     * đặt tại res/Monster/Shardsoul/Shardsoul.png:
     *
     *   Dòng 0 : Idle   8 frame
     *   Dòng 1 : Chase  8 frame
     *   Dòng 2 : Attack 5 frame (frame 3 là vệt chém)
     *   Dòng 3 : Hurt   4 frame
     *   Dòng 4 : Dead   6 frame
     *
     * Sprite gốc quay sang PHẢI:
     *   - Hướng PHẢI : dùng nguyên frame gốc
     *   - Hướng TRÁI : lật ngang các frame (làm lúc tải)
     */

    private static final String SPRITE_FOLDER = "Monster/Shardsoul";
    private static final String SHEET_FILE = "Shardsoul.png";

    private static final int CELL_SIZE = 64;

    private static final int ROW_IDLE = 0;
    private static final int ROW_CHASE = 1;
    private static final int ROW_ATTACK = 2;
    private static final int ROW_HURT = 3;
    private static final int ROW_DEAD = 4;

    private static final int IDLE_COUNT = 8;
    private static final int CHASE_COUNT = 8;
    private static final int ATTACK_COUNT = 5;
    private static final int HURT_COUNT = 4;
    private static final int DEAD_COUNT = 6;

    // Vị trí thân trong ô 64x64:
    //   ANCHOR_X : cột giữa thân, GROUND_Y: dòng ngay dưới bàn chân
    private static final int ANCHOR_X = 30;
    private static final int GROUND_Y = 64;

    private static final int SIDE_RIGHT = 0;
    private static final int SIDE_LEFT = 1;

    // Frame 0-2: lấy đà | 3: vung vuốt (vệt chém) | 4: thu tay
    // Phát bắt đầu từ frame vung vuốt (3) ngay tại mốc gây sát thương,
    // rồi thu tay và lấy đà cho đòn kế tiếp
    private static final int[] ATTACK_ORDER = { 3, 4, 0, 1, 2 };

    // [0 = phải, 1 = trái][chỉ số frame]
    private final BufferedImage[][] idleFrames = new BufferedImage[2][IDLE_COUNT];
    private final BufferedImage[][] chaseFrames = new BufferedImage[2][CHASE_COUNT];
    private final BufferedImage[][] attackFrames = new BufferedImage[2][ATTACK_COUNT];
    private final BufferedImage[][] hurtFrames = new BufferedImage[2][HURT_COUNT];
    private final BufferedImage[][] deadFrames = new BufferedImage[2][DEAD_COUNT];

    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 130;
    private static final long CHASE_FRAME_MS = 80;

    // Thời gian bị choáng khi trúng đòn (4 frame hurt)
    private static final long HURT_TIME_MS = 350;

    // Animation chết: 6 frame x 150ms, nằm yên thêm DEAD_HOLD_MS,
    // rồi nhấp nháy BLINK_TIME_MS trước khi biến mất
    private static final long DEAD_FRAME_MS = 150;
    private static final long DEAD_HOLD_MS = 500;
    private static final long BLINK_TIME_MS = 600;

    private MonsterState lastState = MonsterState.IDLE;
    private long stateStartTime = System.currentTimeMillis();

    // Quái đang quay sang trái hay phải (sprite gốc quay sang phải)
    private boolean facingLeft = false;

    // ==========================================
    // 3. KÍCH THƯỚC HIỂN THỊ VÀ TẦM ĐÁNH
    // ==========================================

    // Hệ số phóng to sprite pixel-art. Dùng số nguyên 2.0, 3.0 cho nét đẹp nhất.
    private static final double DRAW_SCALE = 2.0;

    // Chân quái nằm thấp hơn đáy ô TILE_SIZE bao nhiêu pixel (chỉnh nếu bị lệch)
    private static final int GROUND_OFFSET = 0;

    // Tầm đánh tính từ tâm quái đến tâm Player
    private static final double ATTACK_REACH = GamePanel.TILE_SIZE * 1.2;

    // ==========================================
    // 4. CONSTRUCTOR
    // ==========================================

    public Shardsoul(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 2, 120, 12);
    }

    public Shardsoul(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int speed,
            int maxHp,
            int damage
    ) {
        super(gp, player, x, y, speed, maxHp, damage);

        // Nhanh, máu ít, đánh liên tục
        this.attackCooldown = 1000;

        this.hurtDuration = HURT_TIME_MS;
        this.deathAnimationDuration =
                DEAD_COUNT * DEAD_FRAME_MS + DEAD_HOLD_MS + BLINK_TIME_MS;

        loadShardsoulSprites();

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

    private void loadShardsoulSprites() {

        try {

            BufferedImage sheet = readSheet();

            cutRow(sheet, ROW_IDLE, IDLE_COUNT, idleFrames);
            cutRow(sheet, ROW_CHASE, CHASE_COUNT, chaseFrames);
            cutRow(sheet, ROW_ATTACK, ATTACK_COUNT, attackFrames);
            cutRow(sheet, ROW_HURT, HURT_COUNT, hurtFrames);
            cutRow(sheet, ROW_DEAD, DEAD_COUNT, deadFrames);

            spritesLoaded = true;

            System.out.println("Shardsoul sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite Shardsoul: " + e.getMessage());
        }
    }

    private InputStream openImage(String fileName) throws IOException {

        InputStream stream =
                getClass().getResourceAsStream("/" + SPRITE_FOLDER + "/" + fileName);

        if (stream != null) {
            return stream;
        }

        Path path = Path.of("res", "Monster", "Shardsoul", fileName);

        if (Files.isRegularFile(path)) {
            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName + " tại " + path.toAbsolutePath()
        );
    }

    private BufferedImage readSheet() throws IOException {

        BufferedImage sheet;

        try (InputStream stream = openImage(SHEET_FILE)) {
            sheet = ImageIO.read(stream);
        }

        if (sheet == null) {
            throw new IOException(SHEET_FILE + " không phải ảnh hợp lệ");
        }

        int minWidth = CELL_SIZE * 8;
        int minHeight = CELL_SIZE * 5;

        if (sheet.getWidth() < minWidth || sheet.getHeight() < minHeight) {

            throw new IOException(
                    SHEET_FILE + " quá nhỏ. Yêu cầu tối thiểu "
                    + minWidth + "x" + minHeight
                    + ", thực tế " + sheet.getWidth() + "x" + sheet.getHeight()
            );
        }

        return sheet;
    }

    // Cắt một dòng của sheet thành các frame (phải + trái)
    private void cutRow(
            BufferedImage sheet,
            int row,
            int frameCount,
            BufferedImage[][] destination
    ) {

        for (int i = 0; i < frameCount; i++) {

            BufferedImage cell = sheet.getSubimage(
                    i * CELL_SIZE,
                    row * CELL_SIZE,
                    CELL_SIZE,
                    CELL_SIZE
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
                BufferedImage[] frames = chaseFrames[side];
                return frames[(int) ((elapsed / CHASE_FRAME_MS) % frames.length)];
            }

            case ATTACK: {
                // Một vòng animation = một chu kỳ hồi chiêu; frame vung vuốt
                // xuất hiện ngay tại mốc gây sát thương
                long phase = elapsed % attackCooldown;

                int step = (int) (phase * ATTACK_ORDER.length / attackCooldown);
                int index = ATTACK_ORDER[Math.min(step, ATTACK_ORDER.length - 1)];

                return attackFrames[side][index];
            }

            case HURT: {
                // Tính từ lần trúng đòn gần nhất, nên bị đánh liên tiếp
                // thì animation bắt đầu lại từ đầu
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

        // Điểm neo ở chân quái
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
}