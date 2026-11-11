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

public class Orc extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Orc dùng 6 ảnh dải ngang, mỗi frame 100x100 px, đặt trong res/Monster/Orc/:
     *
     *   Orc_Idle.png     6 frame  - đứng yên
     *   Orc_Chase.png    8 frame  - đuổi theo Player
     *   Orc_Attack01.png 6 frame  - đòn chém ngang
     *   Orc_Attack02.png 6 frame  - đòn bổ từ trên xuống
     *   Orc_Hurt.png     4 frame  - bị đánh
     *   Orc_Dead.png     4 frame  - chết
     *
     * Sprite gốc quay sang PHẢI:
     *   - Hướng PHẢI : dùng nguyên frame gốc
     *   - Hướng TRÁI : lật ngang các frame (làm lúc tải)
     *   - Hướng LÊN / XUỐNG: chưa có sprite riêng, tạm dùng sprite
     *     trái hoặc phải theo hướng ngang gần nhất
     */

    // Thư mục chứa sprite: res/Monster/Orc/ (đúng chữ hoa/thường)
    private static final String SPRITE_FOLDER = "Monster/Orc";

    private static final String IDLE_FILE = "Orc_Idle.png";
    private static final String CHASE_FILE = "Orc_Chase.png";
    private static final String ATTACK1_FILE = "Orc_Attack01.png";
    private static final String ATTACK2_FILE = "Orc_Attack02.png";
    private static final String HURT_FILE = "Orc_Hurt.png";
    private static final String DEAD_FILE = "Orc_Dead.png";

    private static final int FRAME_SIZE = 100;

    private static final int IDLE_COUNT = 6;
    private static final int CHASE_COUNT = 8;
    private static final int ATTACK_COUNT = 6;
    private static final int HURT_COUNT = 4;
    private static final int DEAD_COUNT = 4;

    // Vị trí thân orc trong frame 100x100:
    //   ANCHOR_X : cột giữa thân, GROUND_Y: dòng ngay dưới bàn chân
    private static final int ANCHOR_X = 50;
    private static final int GROUND_Y = 57;

    private static final int SIDE_RIGHT = 0;
    private static final int SIDE_LEFT = 1;

    // Frame 0: sẵn sàng | 1-2: giơ rìu | 3: vung rìu (vệt chém) | 4-5: thu rìu
    // Phát bắt đầu từ frame vung rìu (3) ngay tại mốc gây sát thương,
    // kết thúc bằng các frame giơ rìu cho đòn kế tiếp
    private static final int[] ATTACK_ORDER = { 3, 4, 5, 0, 1, 2 };

    // [0 = phải, 1 = trái][chỉ số frame]
    private final BufferedImage[][] idleFrames = new BufferedImage[2][IDLE_COUNT];
    private final BufferedImage[][] chaseFrames = new BufferedImage[2][CHASE_COUNT];
    private final BufferedImage[][] attack1Frames = new BufferedImage[2][ATTACK_COUNT];
    private final BufferedImage[][] attack2Frames = new BufferedImage[2][ATTACK_COUNT];
    private final BufferedImage[][] hurtFrames = new BufferedImage[2][HURT_COUNT];
    private final BufferedImage[][] deadFrames = new BufferedImage[2][DEAD_COUNT];

    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 150;
    private static final long CHASE_FRAME_MS = 90;

    // Thời gian bị choáng khi trúng đòn (4 frame hurt, mỗi frame 100ms)
    private static final long HURT_TIME_MS = 400;

    // Animation chết: 4 frame x 150ms, nằm yên thêm DEAD_HOLD_MS,
    // rồi nhấp nháy BLINK_TIME_MS trước khi biến mất
    // (tổng = 600 + 400 + 600 = 1600ms)
    private static final long DEAD_FRAME_MS = 150;
    private static final long DEAD_HOLD_MS = 400;
    private static final long BLINK_TIME_MS = 600;

    private MonsterState lastState = MonsterState.IDLE;
    private long stateStartTime = System.currentTimeMillis();

    // Orc đang quay sang trái hay phải (sprite gốc quay sang phải)
    private boolean facingLeft = false;

    // ==========================================
    // 3. KÍCH THƯỚC HIỂN THỊ VÀ TẦM ĐÁNH
    // ==========================================

    // Hệ số phóng to sprite pixel-art (orc gốc chỉ cao ~16 px).
    // Dùng số nguyên 2.0, 3.0 cho nét đẹp nhất.
    private static final double DRAW_SCALE = 2.0;

    // Chân orc nằm thấp hơn đáy ô TILE_SIZE bao nhiêu pixel (chỉnh nếu bị lệch)
    private static final int GROUND_OFFSET = 0;

    // Tầm đánh tính từ tâm Orc đến tâm Player (rìu dài nên xa hơn Zombie)
    private static final double ATTACK_REACH = GamePanel.TILE_SIZE * 1.2;

    // ==========================================
    // 4. CONSTRUCTOR
    // ==========================================

    public Orc(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 2, 150, 15);
    }

    public Orc(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int speed,
            int maxHp,
            int damage
    ) {
        super(gp, player, x, y, speed, maxHp, damage);

        // Orc đánh chậm hơn Zombie nhưng đau hơn
        this.attackCooldown = 700;

        // Thời gian choáng và thời gian tồn tại sau khi chết (Monster dùng
        // hai giá trị này để chuyển trạng thái và xóa quái)
        this.hurtDuration = HURT_TIME_MS;
        this.deathAnimationDuration =
                DEAD_COUNT * DEAD_FRAME_MS + DEAD_HOLD_MS + BLINK_TIME_MS;

        loadOrcSprites();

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

    private void loadOrcSprites() {

        try {

            loadStrip(IDLE_FILE, IDLE_COUNT, idleFrames);
            loadStrip(CHASE_FILE, CHASE_COUNT, chaseFrames);
            loadStrip(ATTACK1_FILE, ATTACK_COUNT, attack1Frames);
            loadStrip(ATTACK2_FILE, ATTACK_COUNT, attack2Frames);
            loadStrip(HURT_FILE, HURT_COUNT, hurtFrames);
            loadStrip(DEAD_FILE, DEAD_COUNT, deadFrames);

            spritesLoaded = true;

            System.out.println("Orc sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite Orc: " + e.getMessage());
        }
    }

    private InputStream openImage(String fileName) throws IOException {

        InputStream stream =
                getClass().getResourceAsStream("/" + SPRITE_FOLDER + "/" + fileName);

        if (stream != null) {
            return stream;
        }

        Path path = Path.of("res", "Monster", "Orc", fileName);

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
                BufferedImage[] frames = chaseFrames[side];
                return frames[(int) ((elapsed / CHASE_FRAME_MS) % frames.length)];
            }

            case ATTACK: {
                // Một vòng animation = một chu kỳ hồi chiêu; frame vung rìu
                // xuất hiện ngay tại mốc gây sát thương
                long cycle = elapsed / attackCooldown;
                long phase = elapsed % attackCooldown;

                int step = (int) (phase * ATTACK_ORDER.length / attackCooldown);
                int index = ATTACK_ORDER[Math.min(step, ATTACK_ORDER.length - 1)];

                // Luân phiên hai kiểu đánh: chém ngang rồi bổ xuống
                BufferedImage[][] attackSet =
                        (cycle % 2 == 0) ? attack1Frames : attack2Frames;

                return attackSet[side][index];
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

        // Cả hai cùng kích thước TILE_SIZE nên chênh lệch góc trên-trái
        // cũng bằng chênh lệch giữa hai tâm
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

        // Điểm neo ở chân Orc
        int centerX = x + tileSize / 2;
        int groundY = y + tileSize + GROUND_OFFSET;

        // Căn thân orc vào giữa ô. Frame lật ngang thì cột thân cũng đối xứng
        int anchor = facingLeft
                ? frame.getWidth() - (int) Math.round((ANCHOR_X + 1) * DRAW_SCALE)
                : (int) Math.round(ANCHOR_X * DRAW_SCALE);

        int drawX = centerX - anchor;
        int drawY = groundY - (int) Math.round(GROUND_Y * DRAW_SCALE);

        g2.drawImage(frame, drawX, drawY, null);
    }
}