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

public class Slime extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Slime dùng từng file PNG riêng cho mỗi frame, đặt trong res/Monster/Slime/:
     *
     *   slime-idle-0..3.png     4 frame  - đứng yên
     *   slime-chase-0..3.png    4 frame  - đuổi theo Player
     *   slime-attack-0..4.png   5 frame  - tấn công
     *   slime-hurt-0..3.png     4 frame  - bị đánh
     *   slime-die-0..3.png      4 frame  - chết
     *
     * Kích thước ảnh không cần cố định: code tự đo thân slime để căn chân
     * xuống đất và tự chọn hệ số phóng to cho vừa một ô.
     */

    // Thư mục chứa sprite: res/Monster/Slime/ (đúng chữ hoa/thường)
    private static final String SPRITE_FOLDER = "Monster/Slime";
    private static final String FILE_PREFIX = "slime-";

    private static final int IDLE_COUNT = 4;
    private static final int CHASE_COUNT = 4;
    private static final int ATTACK_COUNT = 5;
    private static final int HURT_COUNT = 4;
    private static final int DEAD_COUNT = 4;

    // Frame nào của animation tấn công là lúc đánh trúng (đếm từ 0).
    // Frame này được phát ngay tại mốc gây sát thương. Chỉnh nếu thấy lệch.
    private static final int ATTACK_HIT_FRAME = 2;

    // Một frame sprite đã phóng to cùng điểm neo của nó
    private static class Sprite {
        final BufferedImage image;
        final int anchorX;   // cột giữa thân slime trong ảnh
        final int groundY;   // dòng ngay dưới đáy slime trong ảnh

        Sprite(BufferedImage image, int anchorX, int groundY) {
            this.image = image;
            this.anchorX = anchorX;
            this.groundY = groundY;
        }
    }

    private static final int SIDE_NORMAL = 0;
    private static final int SIDE_FLIPPED = 1;

    // [0 = gốc, 1 = lật ngang][chỉ số frame]
    private final Sprite[][] idleFrames = new Sprite[2][IDLE_COUNT];
    private final Sprite[][] chaseFrames = new Sprite[2][CHASE_COUNT];
    private final Sprite[][] attackFrames = new Sprite[2][ATTACK_COUNT];
    private final Sprite[][] hurtFrames = new Sprite[2][HURT_COUNT];
    private final Sprite[][] deadFrames = new Sprite[2][DEAD_COUNT];

    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 180;
    private static final long CHASE_FRAME_MS = 120;

    // Thời gian bị choáng khi trúng đòn (4 frame hurt, mỗi frame 100ms)
    private static final long HURT_TIME_MS = 400;

    // Animation chết: 4 frame x 150ms, nằm yên thêm DEAD_HOLD_MS,
    // rồi nhấp nháy BLINK_TIME_MS trước khi biến mất
    private static final long DEAD_FRAME_MS = 150;
    private static final long DEAD_HOLD_MS = 300;
    private static final long BLINK_TIME_MS = 500;

    private MonsterState lastState = MonsterState.IDLE;
    private long stateStartTime = System.currentTimeMillis();

    // Slime đang nhìn sang trái hay phải (chỉ dùng khi FLIP_TO_FACE_PLAYER = true)
    private boolean facingLeft = true;

    // ==========================================
    // 3. KÍCH THƯỚC HIỂN THỊ VÀ TẦM ĐÁNH
    // ==========================================

    // 0 = tự chọn hệ số phóng to (số nguyên) để thân slime rộng khoảng một ô.
    // Đặt 2, 3... nếu muốn tự quyết định.
    private static final int SCALE_OVERRIDE = 0;

    // Sprite slime gốc quay sang TRÁI (con mắt đỏ nằm bên trái).
    // true : lật ngang khi Player ở bên phải để slime luôn nhìn về phía Player
    // false: luôn dùng sprite gốc
    private static final boolean FLIP_TO_FACE_PLAYER = true;

    // Đáy slime nằm thấp hơn đáy ô TILE_SIZE bao nhiêu pixel (chỉnh nếu bị lệch)
    private static final int GROUND_OFFSET = 0;

    // Tầm đánh tính từ tâm Slime đến tâm Player
    private static final double ATTACK_REACH = GamePanel.TILE_SIZE * 0.9;

    // ==========================================
    // 4. CONSTRUCTOR
    // ==========================================

    public Slime(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 1, 60, 5);
    }

    public Slime(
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

        // Slime yếu và chậm: đánh chậm, sát thương thấp
        this.attackCooldown = 1000;

        // Thời gian choáng và thời gian tồn tại sau khi chết (Monster dùng
        // hai giá trị này để chuyển trạng thái và xóa quái)
        this.hurtDuration = HURT_TIME_MS;
        this.deathAnimationDuration =
                DEAD_COUNT * DEAD_FRAME_MS + DEAD_HOLD_MS + BLINK_TIME_MS;

        loadSlimeSprites();
    }

    // ==========================================
    // 5. TẢI SPRITE
    // ==========================================

    private void loadSlimeSprites() {

        try {

            BufferedImage[] idle = readFrames("idle", IDLE_COUNT);
            BufferedImage[] chase = readFrames("chase", CHASE_COUNT);
            BufferedImage[] attack = readFrames("attack", ATTACK_COUNT);
            BufferedImage[] hurt = readFrames("hurt", HURT_COUNT);
            BufferedImage[] dead = readFrames("die", DEAD_COUNT);

            // Thân slime ở trạng thái nghỉ (frame idle đầu tiên) dùng làm mốc
            int[] body = findBody(idle[0]);

            if (body == null) {
                throw new IOException(FILE_PREFIX + "idle-0.png là ảnh trống");
            }

            int bodyWidth = body[1] - body[0] + 1;

            int scale = SCALE_OVERRIDE > 0
                    ? SCALE_OVERRIDE
                    : Math.max(1, (int) Math.round(
                            GamePanel.TILE_SIZE / (double) bodyWidth));

            // Nếu mọi frame cùng kích thước thì ảnh là khung cố định:
            // giữ nguyên vị trí slime trong khung (để frame nhảy lên vẫn cao hơn).
            // Nếu khác kích thước (ảnh đã cắt sát) thì căn đáy-giữa từng ảnh.
            boolean fixedCanvas = sameSize(idle[0], idle, chase, attack, hurt, dead);

            double refAnchorX = (body[0] + body[1] + 1) / 2.0;
            int refGround = body[2] + 1;

            System.out.println(
                    "Slime: ảnh " + idle[0].getWidth() + "x" + idle[0].getHeight()
                    + ", thân rộng " + bodyWidth + "px, phóng to x" + scale
                    + (fixedCanvas ? ", khung cố định" : ", ảnh cắt sát")
            );

            build(idle, idleFrames, scale, fixedCanvas, refAnchorX, refGround);
            build(chase, chaseFrames, scale, fixedCanvas, refAnchorX, refGround);
            build(attack, attackFrames, scale, fixedCanvas, refAnchorX, refGround);
            build(hurt, hurtFrames, scale, fixedCanvas, refAnchorX, refGround);
            build(dead, deadFrames, scale, fixedCanvas, refAnchorX, refGround);

            spritesLoaded = true;

            System.out.println("Slime sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite Slime: " + e.getMessage());
        }
    }

    private BufferedImage[] readFrames(String name, int count) throws IOException {

        BufferedImage[] frames = new BufferedImage[count];

        for (int i = 0; i < count; i++) {

            String fileName = FILE_PREFIX + name + "-" + i + ".png";

            try (InputStream stream = openImage(fileName)) {

                frames[i] = ImageIO.read(stream);
            }

            if (frames[i] == null) {
                throw new IOException(fileName + " không phải ảnh hợp lệ");
            }
        }

        return frames;
    }

    private InputStream openImage(String fileName) throws IOException {

        InputStream stream =
                getClass().getResourceAsStream("/" + SPRITE_FOLDER + "/" + fileName);

        if (stream != null) {
            return stream;
        }

        Path path = Path.of("res", "Monster", "Slime", fileName);

        if (Files.isRegularFile(path)) {
            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName + " tại " + path.toAbsolutePath()
        );
    }

    // ==========================================
    // 6. ĐO THÂN SLIME, PHÓNG TO VÀ LẬT FRAME
    // ==========================================

    // Trả về { x trái, x phải, y dưới cùng } của các pixel không trong suốt
    private static int[] findBody(BufferedImage img) {

        int minX = Integer.MAX_VALUE;
        int maxX = -1;
        int maxY = -1;

        for (int py = 0; py < img.getHeight(); py++) {
            for (int px = 0; px < img.getWidth(); px++) {

                int alpha = (img.getRGB(px, py) >>> 24) & 0xFF;

                if (alpha > 8) {
                    minX = Math.min(minX, px);
                    maxX = Math.max(maxX, px);
                    maxY = Math.max(maxY, py);
                }
            }
        }

        return maxX < 0 ? null : new int[] { minX, maxX, maxY };
    }

    private static boolean sameSize(BufferedImage ref, BufferedImage[]... groups) {

        for (BufferedImage[] group : groups) {
            for (BufferedImage img : group) {
                if (img.getWidth() != ref.getWidth()
                        || img.getHeight() != ref.getHeight()) {
                    return false;
                }
            }
        }

        return true;
    }

    private void build(
            BufferedImage[] source,
            Sprite[][] destination,
            int scale,
            boolean fixedCanvas,
            double refAnchorX,
            int refGround
    ) {

        for (int i = 0; i < source.length; i++) {

            BufferedImage raw = source[i];

            double anchorX = fixedCanvas ? refAnchorX : raw.getWidth() / 2.0;
            int ground = fixedCanvas ? refGround : raw.getHeight();

            BufferedImage scaled = scaleNearest(raw, scale);

            int scaledAnchor = (int) Math.round(anchorX * scale);
            int scaledGround = ground * scale;

            destination[SIDE_NORMAL][i] =
                    new Sprite(scaled, scaledAnchor, scaledGround);

            if (FLIP_TO_FACE_PLAYER) {
                destination[SIDE_FLIPPED][i] = new Sprite(
                        flipHorizontal(scaled),
                        scaled.getWidth() - scaledAnchor,
                        scaledGround
                );
            }
        }
    }

    // Phóng to giữ nét pixel-art (luôn trả về ảnh ARGB mới)
    private static BufferedImage scaleNearest(BufferedImage src, int scale) {

        int w = src.getWidth() * scale;
        int h = src.getHeight() * scale;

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
    // 7. HƯỚNG NHÌN TRÁI / PHẢI (CHỈ KHI BẬT FLIP_TO_FACE_PLAYER)
    // ==========================================

    private void updateSide() {

        if (!FLIP_TO_FACE_PLAYER) {
            return;
        }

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

    private Sprite getCurrentSprite() {

        // Sprite gốc quay trái nên nhìn sang phải thì dùng bản lật ngang
        int side = (FLIP_TO_FACE_PLAYER && !facingLeft) ? SIDE_FLIPPED : SIDE_NORMAL;

        long now = System.currentTimeMillis();
        long elapsed = now - stateStartTime;

        switch (state) {

            case CHASE: {
                Sprite[] frames = chaseFrames[side];
                return frames[(int) ((elapsed / CHASE_FRAME_MS) % frames.length)];
            }

            case ATTACK: {
                Sprite[] frames = attackFrames[side];

                // Một vòng animation = một chu kỳ hồi chiêu. Bắt đầu từ frame
                // đánh trúng để nó xuất hiện đúng lúc gây sát thương, các frame
                // trước đó chạy ở cuối vòng như động tác chuẩn bị cho đòn sau
                long phase = elapsed % attackCooldown;
                int step = (int) (phase * frames.length / attackCooldown);

                int index = (ATTACK_HIT_FRAME + Math.min(step, frames.length - 1))
                        % frames.length;

                return frames[index];
            }

            case HURT: {
                // Tính từ lần trúng đòn gần nhất, nên bị đánh liên tiếp
                // thì animation bắt đầu lại từ đầu
                long hurtElapsed = now - hurtStartTime;

                Sprite[] frames = hurtFrames[side];
                int index = (int) (hurtElapsed * frames.length / hurtDuration);

                return frames[Math.max(0, Math.min(index, frames.length - 1))];
            }

            case DEAD: {
                long deadElapsed = now - deathStartTime;

                Sprite[] frames = deadFrames[side];
                int index = (int) (deadElapsed / DEAD_FRAME_MS);

                // Phát hết animation rồi giữ nguyên frame cuối
                return frames[Math.max(0, Math.min(index, frames.length - 1))];
            }

            case IDLE:
            default: {
                Sprite[] frames = idleFrames[side];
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

        Sprite sprite = getCurrentSprite();

        int tileSize = GamePanel.TILE_SIZE;

        // Điểm neo ở đáy Slime
        int centerX = x + tileSize / 2;
        int groundY = y + tileSize + GROUND_OFFSET;

        int drawX = centerX - sprite.anchorX;
        int drawY = groundY - sprite.groundY;

        g2.drawImage(sprite.image, drawX, drawY, null);
    }
}
