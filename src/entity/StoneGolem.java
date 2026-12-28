package entity;

import Main.GamePanel;

import java.awt.AlphaComposite;
import java.awt.Composite;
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
import java.util.Random;

import javax.imageio.ImageIO;

public class StoneGolem extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Stone Golem dùng 4 ảnh, đặt trong res/Monster/StoneGolem/:
     *
     *   Character_sheet.png  lưới ô 100x100, mỗi dòng một animation:
     *       dòng 0 : Idle (4)         - cũng dùng cho Chase
     *       dòng 1 : Glow (8)         - tích năng lượng trước khi bắn laser
     *       dòng 2 : Throw (9)        - ném cánh tay (chỉ bay ngang)
     *       dòng 3 : Immune (8)       - co lại thành khối đá
     *       dòng 4 : Melee (7)        - đập đất tầm gần
     *       dòng 5 : Laser (7)        - bắn laser
     *       dòng 6 : Armed (10)       - kích hoạt trạng thái tăng sát thương
     *       dòng 7, 8 : Dead (10 + 4 = 14 frame)
     *   arm_projectile.png   cánh tay bay ra khi ném (100x100)
     *   Laser_sheet.png      300x1500, 15 ô 300x100:
     *       ô 1-8  : quả cầu tích năng lượng
     *       ô 9-14 : tia laser (phần thân dài ra phía phải)
     *   Explosion.png        hiệu ứng nổ khi đập đất (ảnh đã xử lý nền trong suốt,
     *                        chỉ có MỘT frame nên được phóng to + mờ dần bằng code)
     *
     * Sprite gốc quay sang PHẢI:
     *   - Hướng PHẢI : dùng nguyên frame gốc
     *   - Hướng TRÁI : lật ngang các frame (làm lúc tải)
     *
     * Tâm phần pixel nhìn thấy được căn vào tâm collider đỏ.
     */

    private static final String SPRITE_FOLDER = "Monster/StoneGolem";

    private static final String SHEET_FILE = "Character_sheet.png";
    private static final String ARM_FILE = "arm_projectile.png";
    private static final String LASER_FILE = "Laser_sheet.png";
    private static final String EXPLOSION_FILE = "Explosion.png";

    private static final int CELL = 100;

    private static final int ROW_IDLE = 0;
    private static final int ROW_GLOW = 1;
    private static final int ROW_THROW = 2;
    private static final int ROW_IMMUNE = 3;
    private static final int ROW_MELEE = 4;
    private static final int ROW_LASER = 5;
    private static final int ROW_ARMED = 6;
    private static final int ROW_DEAD_1 = 7;
    private static final int ROW_DEAD_2 = 8;

    private static final int IDLE_COUNT = 4;
    private static final int GLOW_COUNT = 8;
    private static final int THROW_COUNT = 9;
    private static final int IMMUNE_COUNT = 8;
    private static final int MELEE_COUNT = 7;
    private static final int LASER_COUNT = 7;
    private static final int ARMED_COUNT = 10;
    private static final int DEAD_1_COUNT = 10;
    private static final int DEAD_2_COUNT = 4;
    private static final int DEAD_COUNT = DEAD_1_COUNT + DEAD_2_COUNT;

    // Chỉ cắt vùng 80x80 quanh thân trong mỗi ô 100x100 để đỡ tốn bộ nhớ
    private static final int CROP_X = 20;
    private static final int CROP_Y = 20;
    private static final int CROP_SIZE = 80;

    // Vị trí trong frame đã cắt (tức tọa độ ô trừ đi CROP):
    //   ANCHOR_X : cột giữa thân (cột 48 của ô)
    //   GROUND_Y : điểm neo dọc để tâm phần sprite nhìn thấy trùng tâm collider
    private static final int ANCHOR_X = 48 - CROP_X;
    private static final int GROUND_Y = 30;

    // Hàng pixel của ĐÁY CHÂN thật trong frame đã cắt (hàng chân trong ô 100x100 trừ CROP_Y).
    // GROUND_Y chỉ là điểm neo để vẽ (tâm thân), KHÔNG phải mặt đất.
    // Các hiệu ứng đo "từ mặt đất" (MUZZLE_UP, ARM_UP, vụ nổ) phải dùng FEET_Y.
    // Golem là khối đá LƠ LỬNG (không có chân): mặt đất nằm DƯỚI đáy thân một đoạn.
    // Giá trị 72 được hiệu chỉnh theo ảnh chạy trước đây: với MUZZLE_UP = 59 thì
    // tinh thể trúng đúng vị trí trên thân. Muốn nâng/hạ tất cả hiệu ứng: đổi số này.
    private static final int FEET_Y = 72;

    // Vụ nổ đập đất hạ thấp thêm bấy nhiêu pixel sprite so với mặt đất,
    // để nằm dưới thân Golem như trước đây (0 = đáy vụ nổ trùng mặt đất)
    private static final int EXPLOSION_DROP = 17;

    // Tính theo pixel sprite gốc, đo từ ANCHOR_X và từ mặt đất:
    //   Tinh thể (nơi phát laser): lệch +3 ngang, cao 59 px
    //   Bàn tay lúc ném: lệch +29 ngang, cao 57 px
    //   Nắm đấm lúc đập đất: lệch +32 ngang
    private static final int MUZZLE_DX = 3;
    private static final int MUZZLE_UP = 59;
    private static final int ARM_DX = 29;
    private static final int ARM_UP = 57;
    private static final int FIST_DX = 32;

    // Cánh tay trong arm_projectile.png chiếm vùng (60, 30) kích thước 35x14
    private static final int ARM_CROP_X = 60;
    private static final int ARM_CROP_Y = 30;
    private static final int ARM_W = 35;
    private static final int ARM_H = 14;

    // Laser_sheet.png
    private static final int LASER_CELL_W = 300;
    private static final int LASER_CELL_H = 100;
    private static final int LASER_ORB_ROW = 1;     // ô 1-8: quả cầu
    private static final int LASER_ORB_COUNT = 8;
    private static final int LASER_BEAM_ROW = 9;    // ô 9-14: tia
    private static final int LASER_BEAM_COUNT = 6;
    // Tâm quả cầu / gốc tia trong ô laser
    private static final int LASER_ORIGIN_X = 51;
    private static final int LASER_ORIGIN_Y = 33;
    // Từ cột này trở đi là thân tia (đoạn được kéo dài ra)
    private static final int LASER_BODY_X = 100;

    private static final int SIDE_RIGHT = 0;
    private static final int SIDE_LEFT = 1;

    // [0 = phải, 1 = trái][chỉ số frame]
    private BufferedImage[][] idleFrames;
    private BufferedImage[][] glowFrames;
    private BufferedImage[][] throwFrames;
    private BufferedImage[][] immuneFrames;
    private BufferedImage[][] meleeFrames;
    private BufferedImage[][] laserFrames;
    private BufferedImage[][] armedFrames;
    private BufferedImage[][] deadFrames;

    // Hiệu ứng không cần lật: vẽ lúc chạy (xoay / kéo dài theo hướng)
    private BufferedImage armImage;
    private BufferedImage[] orbFrames;
    private BufferedImage[] beamFrames;
    private BufferedImage explosionImage;

    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 200;

    // Chase dùng frame idle nhưng chạy nhanh hơn cho có cảm giác lao tới
    private static final long CHASE_FRAME_MS = 120;

    // Melee: frame 0-5 lấy đà, frame 6 đập đất (gây sát thương + nổ), rồi giữ tư thế
    private static final long MELEE_FRAME_MS = 130;
    private static final long MELEE_IMPACT_MS = 6 * MELEE_FRAME_MS;
    private static final long MELEE_TOTAL_MS = MELEE_IMPACT_MS + 450;

    // Throw: frame 0-7 vươn tay, đến frame 8 thì cánh tay bay ra
    private static final long THROW_FRAME_MS = 90;
    private static final long THROW_RELEASE_MS = 8 * THROW_FRAME_MS;
    private static final long THROW_TOTAL_MS = THROW_RELEASE_MS + 400;

    // Laser: Glow (tích năng lượng) rồi Laser (bắn)
    private static final long CHARGE_FRAME_MS = 150;                 // 8 frame = 1200ms
    private static final long CHARGE_TOTAL_MS = GLOW_COUNT * CHARGE_FRAME_MS;
    private static final long LASER_FRAME_MS = 200;                  // 7 frame = 1400ms
    private static final long LASER_TOTAL_MS = LASER_COUNT * LASER_FRAME_MS;
    private static final long BEAM_FRAME_MS = 70;
    private static final long LASER_TICK_MS = 250;                   // chu kỳ gây sát thương

    // Immune: co lại (8 frame), giữ nguyên, rồi duỗi ra (phát ngược)
    private static final long IMMUNE_FRAME_MS = 110;
    private static final long IMMUNE_IN_MS = IMMUNE_COUNT * IMMUNE_FRAME_MS;
    private static final long IMMUNE_HOLD_MS = 3000;
    private static final long IMMUNE_TOTAL_MS = IMMUNE_IN_MS + IMMUNE_HOLD_MS + IMMUNE_IN_MS;

    // Armed: 10 frame x 120ms = 1200ms, xong thì bắt đầu tăng sát thương
    private static final long ARMED_FRAME_MS = 120;
    private static final long ARMED_TOTAL_MS = ARMED_COUNT * ARMED_FRAME_MS;

    // Chết: 14 frame, nằm yên thêm DEAD_HOLD_MS rồi nhấp nháy BLINK_TIME_MS trước khi biến mất
    private static final long DEAD_FRAME_MS = 140;
    private static final long DEAD_HOLD_MS = 600;
    private static final long BLINK_TIME_MS = 600;

    // Vụ nổ (một ảnh duy nhất): phóng to nhanh rồi mờ dần
    private static final long EXPLOSION_MS = 650;

    private MonsterState lastState = MonsterState.IDLE;
    private long stateStartTime = now();

    // Golem đang quay sang trái hay phải (sprite gốc quay sang phải)
    private boolean facingLeft = false;

    // ==========================================
    // 3. KÍCH THƯỚC HIỂN THỊ VÀ TẦM ĐÁNH
    // ==========================================

    // Boss to: thân cao khoảng 140 px. Dùng số nguyên 2.0, 3.0 cho nét đẹp nhất.
    /**
     * HE SO CO GOLEM: chinh o day de to / nho Golem. 1.0 = co hien tai, 1.3 = to hon 30%.
     * Hinh ve, tam danh, diem no, canh tay, laser va vi tri chan cung doi theo, nen khong bi lech.
     */
    private static final double SIZE_MULT = 2.0;

    private static final double DRAW_SCALE = 2.5 * SIZE_MULT;

    // Cánh tay chỉ bay NGANG. Sau khi rời thân, nó lớn dần tới cỡ thân Golem:
    //   chiều cao cánh tay = ARM_FLY_SIZE_RATIO x chiều cao thân (46 px sprite)
    // Cánh tay dài khoảng 2.5 lần bề ngang thân; muốn nhỏ hơn thì giảm ARM_FLY_SIZE_RATIO.
    private static final int GOLEM_BODY_HEIGHT = 46;
    private static final double ARM_FLY_SIZE_RATIO = 1.0;
    private static final double ARM_FLY_SCALE =
            DRAW_SCALE * GOLEM_BODY_HEIGHT * ARM_FLY_SIZE_RATIO / ARM_H;

    // Đầu sau của cánh tay cách ANCHOR_X bao nhiêu pixel sprite (cánh tay gắn ở cột 60 của ô)
    private static final int ARM_REAR_DX = 60 - 48;

    // Quãng bay để cánh tay lớn xong (chỉ lớn lên, không đổi độ cao)
    private static final double ARM_GROW_DISTANCE = GamePanel.TILE_SIZE * 3;

    private static final double LASER_SCALE = DRAW_SCALE;
    private static final double EXPLOSION_SCALE = 1.6 * SIZE_MULT;

    private static final int GROUND_OFFSET = 0;

    // Tầm đánh cận chiến (từ tâm Golem đến tâm Player). Golem dừng lại khi tới gần.
    private static final double MELEE_REACH = GamePanel.TILE_SIZE * 2.2 * SIZE_MULT;

    // Tầm ném cánh tay, tầm bắn laser
    private static final double THROW_RANGE = GamePanel.TILE_SIZE * 8;
    private static final double LASER_RANGE = GamePanel.TILE_SIZE * 10;

    // Vụ nổ khi đập đất: bán kính gây sát thương
    private static final double MELEE_BLAST_RADIUS = GamePanel.TILE_SIZE * 2.0 * SIZE_MULT;

    // Vụ nổ nằm trên mặt đất nên chỉ trúng Player cùng hàng: lệch dọc tối đa
    // bấy nhiêu ô (tính theo đáy model) thì mới trúng
    private static final double MELEE_BLAST_DEPTH = 0.6;

    // Cánh tay bay: tốc độ (pixel mỗi lần update), tầm bay tối đa (tính theo đầu sau)
    private static final double ARM_SPEED = 6.5;
    private static final double ARM_MAX_DISTANCE = GamePanel.TILE_SIZE * 10;

    // Vùng trúng = hình chữ nhật của cánh tay thu nhỏ còn bấy nhiêu (để bớt gắt)
    private static final double ARM_HIT_SHRINK = 0.8;

    // Laser: độ dài tia, nửa bề rộng vùng trúng, sát thương mỗi nhịp so với sát thương gốc
    private static final double LASER_LENGTH = GamePanel.TILE_SIZE * 20;
    private static final double LASER_HIT_HALF_WIDTH = GamePanel.TILE_SIZE * 0.3 * SIZE_MULT;
    private static final double LASER_TICK_DAMAGE_MULT = 0.4;

    // Hồi chiêu (ms)
    private static final long ACTION_GAP_MS = 800;   // nghỉ giữa hai chiêu bất kỳ
    private static final long MELEE_COOLDOWN_MS = 1000;
    private static final long THROW_COOLDOWN_MS = 4500;
    private static final long LASER_COOLDOWN_MS = 9000;

    // ==========================================
    // 4. IMMUNE (MIỄN KHỐNG CHẾ, GIẢM 30% SÁT THƯƠNG, HỒI MÁU)
    // ==========================================

    // Tự kích hoạt khi máu tụt xuống các mốc này (mỗi mốc một lần)
    private static final double[] IMMUNE_HP_THRESHOLDS = { 0.75, 0.50, 0.25 };

    // Giảm 30% sát thương nhận vào khi đang Immune
    private static final double IMMUNE_DAMAGE_REDUCTION = 0.30;

    // Hồi 5% lượng máu đã mất (một lần mỗi lần Immune, ngay khi co lại xong)
    private static final double IMMUNE_HEAL_MISSING_PERCENT = 0.05;

    private int immuneStage = 0;
    private boolean immuneHealed = false;

    // ==========================================
    // 4B. ARMED (TĂNG SÁT THƯƠNG)
    // ==========================================

    // Sau animation Armed, mọi đòn của Golem (đập đất, cánh tay, laser) mạnh hơn 50%
    private static final double ARMED_DAMAGE_MULTIPLIER = 1.5;

    // Hiệu lực kéo dài bao lâu, và phải chờ bao lâu (tính từ lúc hết hiệu lực) mới kích hoạt lại
    private static final long ARMED_DURATION_MS = 12000;
    private static final long ARMED_COOLDOWN_MS = 18000;

    // Thời điểm hết hiệu lực. Đang Armed khi now < armedUntil
    private long armedUntil = 0;

    // ==========================================
    // 5. TRẠNG THÁI HÀNH ĐỘNG CỦA BOSS
    // ==========================================

    // Boss có nhiều chiêu nên tự quản lý hành động, Monster.state chỉ dùng
    // IDLE / CHASE / DEAD. Khi đang làm một hành động Golem đứng yên và không bị ngắt.
    private enum Action { NONE, MELEE, THROW, CHARGE, LASER, IMMUNE, ARMED }

    private Action action = Action.NONE;
    private long actionStart = 0;

    private final Random random = new Random();

    private long lastActionEnd = 0;
    private long lastMeleeTime = 0;
    private long lastThrowTime = 0;
    private long lastLaserTime = now();

    // Cờ "đã làm" trong một hành động (mỗi hành động chỉ làm một lần)
    private boolean actionDone = false;

    // Laser đã khóa hướng
    private double laserAngle = 0;
    private long laserLastTick = 0;

    // Cánh tay bay thẳng ngang theo đúng đường lúc Golem giơ tay ra trong sprite
    // (độ cao không đổi). Neo theo đầu sau nên khi lớn dần nó dài ra phía trước.
    private static class Arm {
        double rearX;            // x đầu sau của cánh tay
        final int dir;           // +1 bay sang phải, -1 bay sang trái
        final double y;          // độ cao tâm, cố định (ngang bàn tay lúc ném)
        double traveled = 0;

        Arm(double rearX, int dir, double y) {
            this.rearX = rearX;
            this.dir = dir;
            this.y = y;
        }

        // 0 -> 1 trong ARM_GROW_DISTANCE đầu tiên, có làm mượt
        double progress() {
            double p = Math.min(1.0, traveled / ARM_GROW_DISTANCE);
            return p * p * (3 - 2 * p);
        }

        double scale() {
            return DRAW_SCALE + (ARM_FLY_SCALE - DRAW_SCALE) * progress();
        }

        double width() {
            return ARM_W * scale();
        }

        double height() {
            return ARM_H * scale();
        }

        double centerX() {
            return rearX + dir * width() / 2;
        }

        double centerY() {
            return y;
        }
    }

    private static class Explosion {
        final double x;          // giữa vụ nổ
        final double bottomY;    // mặt đất
        final long startTime;

        Explosion(double x, double bottomY, long startTime) {
            this.x = x;
            this.bottomY = bottomY;
            this.startTime = startTime;
        }
    }

    private final List<Arm> arms = new ArrayList<>();
    private final List<Explosion> explosions = new ArrayList<>();

    // ==========================================
    // 6. CONSTRUCTOR
    // ==========================================

    public StoneGolem(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 1, 2500, 30);
    }

    public StoneGolem(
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

        this.deathAnimationDuration =
                DEAD_COUNT * DEAD_FRAME_MS + DEAD_HOLD_MS + BLINK_TIME_MS;

        loadGolemSprites();
         // Hitbox ôm sát model: tự đo từ frame idle
        if (idleFrames != null && idleFrames[0] != null) {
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

    private void loadGolemSprites() {

        try {

            BufferedImage sheet = readImage(SHEET_FILE);

            if (sheet.getWidth() < CELL * 10 || sheet.getHeight() < CELL * 9) {

                throw new IOException(
                        SHEET_FILE + " quá nhỏ. Yêu cầu tối thiểu "
                        + (CELL * 10) + "x" + (CELL * 9)
                        + ", thực tế " + sheet.getWidth() + "x" + sheet.getHeight()
                );
            }

            idleFrames = cutRow(sheet, ROW_IDLE, IDLE_COUNT);
            glowFrames = cutRow(sheet, ROW_GLOW, GLOW_COUNT);
            throwFrames = cutRow(sheet, ROW_THROW, THROW_COUNT);
            immuneFrames = cutRow(sheet, ROW_IMMUNE, IMMUNE_COUNT);
            meleeFrames = cutRow(sheet, ROW_MELEE, MELEE_COUNT);
            laserFrames = cutRow(sheet, ROW_LASER, LASER_COUNT);
            armedFrames = cutRow(sheet, ROW_ARMED, ARMED_COUNT);

            // Animation chết nằm trên hai dòng: nối lại thành một chuỗi 14 frame
            deadFrames = concat(
                    cutRow(sheet, ROW_DEAD_1, DEAD_1_COUNT),
                    cutRow(sheet, ROW_DEAD_2, DEAD_2_COUNT)
            );

            // Cánh tay: chỉ lấy phần có hình
            armImage = readImage(ARM_FILE).getSubimage(
                    ARM_CROP_X, ARM_CROP_Y, ARM_W, ARM_H
            );

            // Laser: ô quả cầu (chỉ lấy nửa trái ô) và ô tia (lấy nguyên ô)
            BufferedImage laser = readImage(LASER_FILE);

            if (laser.getWidth() < LASER_CELL_W
                    || laser.getHeight() < LASER_CELL_H * (LASER_BEAM_ROW + LASER_BEAM_COUNT)) {

                throw new IOException(
                        LASER_FILE + " quá nhỏ. Yêu cầu tối thiểu "
                        + LASER_CELL_W + "x"
                        + (LASER_CELL_H * (LASER_BEAM_ROW + LASER_BEAM_COUNT))
                        + ", thực tế " + laser.getWidth() + "x" + laser.getHeight()
                );
            }

            orbFrames = new BufferedImage[LASER_ORB_COUNT];

            for (int i = 0; i < LASER_ORB_COUNT; i++) {
                orbFrames[i] = laser.getSubimage(
                        0, (LASER_ORB_ROW + i) * LASER_CELL_H, LASER_CELL_H, LASER_CELL_H
                );
            }

            beamFrames = new BufferedImage[LASER_BEAM_COUNT];

            for (int i = 0; i < LASER_BEAM_COUNT; i++) {
                beamFrames[i] = laser.getSubimage(
                        0, (LASER_BEAM_ROW + i) * LASER_CELL_H, LASER_CELL_W, LASER_CELL_H
                );
            }

            explosionImage = readImage(EXPLOSION_FILE);

            spritesLoaded = true;

            System.out.println("StoneGolem sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite StoneGolem: " + e.getMessage());
        }
    }

    private InputStream openImage(String fileName) throws IOException {

        InputStream stream =
                getClass().getResourceAsStream("/" + SPRITE_FOLDER + "/" + fileName);

        if (stream != null) {
            return stream;
        }

        Path path = Path.of("res", "Monster", "StoneGolem", fileName);

        if (Files.isRegularFile(path)) {
            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName + " tại " + path.toAbsolutePath()
        );
    }

    private BufferedImage readImage(String fileName) throws IOException {

        BufferedImage image;

        try (InputStream stream = openImage(fileName)) {
            image = ImageIO.read(stream);
        }

        if (image == null) {
            throw new IOException(fileName + " không phải ảnh hợp lệ");
        }

        return image;
    }

    // Cắt một dòng của sheet thành các frame (phải + trái), đã cắt gọn và phóng to
    private BufferedImage[][] cutRow(BufferedImage sheet, int row, int frameCount) {

        BufferedImage[][] result = new BufferedImage[2][frameCount];

        for (int i = 0; i < frameCount; i++) {

            BufferedImage cell = sheet.getSubimage(
                    i * CELL + CROP_X,
                    row * CELL + CROP_Y,
                    CROP_SIZE,
                    CROP_SIZE
            );

            BufferedImage right = scaleFrame(cell);

            result[SIDE_RIGHT][i] = right;
            result[SIDE_LEFT][i] = flipHorizontal(right);
        }

        return result;
    }

    private static BufferedImage[][] concat(BufferedImage[][]... parts) {

        int total = 0;

        for (BufferedImage[][] part : parts) {
            total += part[SIDE_RIGHT].length;
        }

        BufferedImage[][] result = new BufferedImage[2][total];

        int offset = 0;

        for (BufferedImage[][] part : parts) {

            int n = part[SIDE_RIGHT].length;

            for (int i = 0; i < n; i++) {
                result[SIDE_RIGHT][offset + i] = part[SIDE_RIGHT][i];
                result[SIDE_LEFT][offset + i] = part[SIDE_LEFT][i];
            }

            offset += n;
        }

        return result;
    }

    // ==========================================
    // 8. PHÓNG TO VÀ LẬT FRAME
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
    // 9. HƯỚNG TRÁI / PHẢI
    // ==========================================

    private void updateSide() {

        double horizontal = Math.cos(getFacingAngle());

        if (horizontal < -0.1) {
            facingLeft = true;
        } else if (horizontal > 0.1) {
            facingLeft = false;
        }
    }

    // +1 nhìn phải, -1 nhìn trái
    private int forward() {
        return facingLeft ? -1 : 1;
    }

    // ==========================================
    // 10. CHỌN FRAME HIỆN TẠI
    // ==========================================

    // Khi đổi trạng thái thì animation bắt đầu lại từ frame đầu
    private void syncStateTime() {

        if (state != lastState) {
            lastState = state;
            stateStartTime = now();
        }
    }

    private static int clampIndex(long index, int length) {
        return (int) Math.max(0, Math.min(index, length - 1));
    }

    private BufferedImage getCurrentFrame() {

        int side = facingLeft ? SIDE_LEFT : SIDE_RIGHT;

        long now = now();

        if (state == MonsterState.DEAD) {

            BufferedImage[] frames = deadFrames[side];
            long deadElapsed = now - deathStartTime;

            // Phát hết animation rồi giữ nguyên frame cuối (đống đá)
            return frames[clampIndex(deadElapsed / DEAD_FRAME_MS, frames.length)];
        }

        long actionElapsed = now - actionStart;

        switch (action) {

            case MELEE: {
                BufferedImage[] frames = meleeFrames[side];
                return frames[clampIndex(actionElapsed / MELEE_FRAME_MS, frames.length)];
            }

            case THROW: {
                BufferedImage[] frames = throwFrames[side];
                return frames[clampIndex(actionElapsed / THROW_FRAME_MS, frames.length)];
            }

            case CHARGE: {
                BufferedImage[] frames = glowFrames[side];
                return frames[clampIndex(actionElapsed / CHARGE_FRAME_MS, frames.length)];
            }

            case LASER: {
                BufferedImage[] frames = laserFrames[side];
                return frames[clampIndex(actionElapsed / LASER_FRAME_MS, frames.length)];
            }

            case ARMED: {
                BufferedImage[] frames = armedFrames[side];
                return frames[clampIndex(actionElapsed / ARMED_FRAME_MS, frames.length)];
            }

            case IMMUNE: {
                BufferedImage[] frames = immuneFrames[side];

                if (actionElapsed < IMMUNE_IN_MS) {
                    // Co lại
                    return frames[clampIndex(actionElapsed / IMMUNE_FRAME_MS, frames.length)];
                }

                if (actionElapsed < IMMUNE_IN_MS + IMMUNE_HOLD_MS) {
                    // Giữ nguyên khối đá
                    return frames[frames.length - 1];
                }

                // Duỗi ra: phát ngược
                long outElapsed = actionElapsed - IMMUNE_IN_MS - IMMUNE_HOLD_MS;
                int index = frames.length - 1 - (int) (outElapsed / IMMUNE_FRAME_MS);

                return frames[clampIndex(index, frames.length)];
            }

            case NONE:
            default: {
                // Idle và Chase dùng chung frame idle, Chase chạy nhanh hơn
                long elapsed = now - stateStartTime;
                long frameMs = (state == MonsterState.CHASE) ? CHASE_FRAME_MS : IDLE_FRAME_MS;

                BufferedImage[] frames = idleFrames[side];

                return frames[(int) ((elapsed / frameMs) % frames.length)];
            }
        }
    }

    // ==========================================
    // 11. TIỆN ÍCH VỊ TRÍ
    // ==========================================

    // Điểm vụ nổ đập đất rơi xuống nằm THẤP hơn ô Golem một đoạn này (pixel màn hình).
    // Golem phải đứng CAO hơn Player đúng đoạn này thì vụ nổ mới rơi trúng Player.
    private double getAttackOffsetY() {
        return (FEET_Y - GROUND_Y + EXPLOSION_DROP) * DRAW_SCALE;
    }

    // Monster căn hàng theo y của Player. Golem phải đứng CAO hơn Player đúng
    // getAttackOffsetY() thì vụ nổ mới rơi trúng, nên tự tính lại độ lệch ở đây.
    // (isFeetAligned và moveVerticallyToAlign của Monster đều gọi hàm này.)
    @Override
    protected double getFeetDy() {
        return (getPlayer().getY() + ALIGN_Y_OFFSET) - (y + getAttackOffsetY());
    }

    // Đuổi theo điểm "cao hơn Player một đoạn getAttackOffsetY()" thay vì đuổi
    // thẳng vào Player như chasePlayer() của Monster (hàm đó private nên không sửa được).
    private void chaseAttackPoint() {

        double dx = getPlayer().getX() - x;
        double dy = getPlayer().getY() - (y + getAttackOffsetY());

        double distance = Math.sqrt(dx * dx + dy * dy);

        if (distance <= 0) {
            return;
        }

        // Dùng cơ chế đuổi của Monster: đi thẳng nếu thông, bị chắn thì tự tìm đường vòng (A*),
        // và tự gỡ kẹt nếu không nhích được. Không tự tryMove thẳng nên không còn kẹt địa hình.
        speed = Math.max(1, chaseSpeed);
        chaseMove(dx, dy, distance);
        watchStuck();
    }

    // Khoảng cách tính từ điểm vụ nổ rơi xuống tới Player (dùng cho đòn cận chiến)
    private double meleeDistanceToPlayer() {

        double dx = getPlayer().getX() - x;
        double dy = getPlayer().getY() - (y + getAttackOffsetY());

        return Math.sqrt(dx * dx + dy * dy);
    }

    private double distanceToPlayer() {

        double dx = getPlayer().getX() - x;
        double dy = getPlayer().getY() - y;

        return Math.sqrt(dx * dx + dy * dy);
    }

    private double playerCenterX() {
        return getPlayer().getX() + GamePanel.TILE_SIZE / 2.0;
    }

    private double playerCenterY() {
        return getPlayer().getY() + GamePanel.TILE_SIZE / 2.0;
    }

    private double bodyCenterX() {
        return x + GamePanel.TILE_SIZE / 2.0;
    }

    private double groundScreenY() {
        return y + GamePanel.TILE_SIZE + GROUND_OFFSET;
    }

    // Đáy chân thật của sprite trên màn hình (dùng cho laser, cánh tay, vụ nổ)
    private double feetScreenY() {
        return groundScreenY() + (FEET_Y - GROUND_Y) * DRAW_SCALE;
    }

    // Tinh thể trên người: nơi phát quả cầu và tia laser
    private double muzzleX() {
        return bodyCenterX() + forward() * MUZZLE_DX * DRAW_SCALE;
    }

    private double muzzleY() {
        return feetScreenY() - MUZZLE_UP * DRAW_SCALE;
    }

    // Khoảng cách từ điểm (px, py) đến đoạn thẳng (x1,y1)-(x2,y2)
    private static double distanceToSegment(
            double px, double py,
            double x1, double y1,
            double x2, double y2
    ) {
        double dx = x2 - x1;
        double dy = y2 - y1;

        double lengthSq = dx * dx + dy * dy;

        if (lengthSq == 0) {
            return Math.hypot(px - x1, py - y1);
        }

        double t = ((px - x1) * dx + (py - y1) * dy) / lengthSq;
        t = Math.max(0, Math.min(1, t));

        return Math.hypot(px - (x1 + t * dx), py - (y1 + t * dy));
    }

    // ==========================================
    // 12. BẮT ĐẦU / KẾT THÚC HÀNH ĐỘNG
    // ==========================================

    private void startAction(Action next, long now) {

        action = next;
        actionStart = now;
        actionDone = false;

        switch (next) {
            case MELEE:
                lastMeleeTime = now;
                break;
            case THROW:
                lastThrowTime = now;
                break;
            case CHARGE:
                lastLaserTime = now;
                break;
            case IMMUNE:
                immuneHealed = false;
                break;
            default:
                break;
        }
    }

    private void endAction(long now) {

        action = Action.NONE;
        actionDone = false;
        lastActionEnd = now;

        // Quay lại đuổi Player; animation idle/chase bắt đầu lại từ đầu
        state = MonsterState.CHASE;
        lastState = MonsterState.CHASE;
        stateStartTime = now;
    }

    // Player có nằm trên đường bay của cánh tay không (dải ngang cao bằng cánh tay
    // đã phóng to). Nếu không thì cánh tay bay qua mà không trúng, nên dùng laser.
    private boolean isInThrowLane() {

        double halfH = ARM_H * ARM_FLY_SCALE * ARM_HIT_SHRINK / 2
                + GamePanel.TILE_SIZE / 2.0;

        return Math.abs(playerCenterY() - armLaneY()) <= halfH;
    }

    // Chọn chiêu khi đang đuổi Player và đã hết nghỉ giữa chiêu
    private void chooseAttack(long now, double dist, double meleeDist) {

        if (now - lastActionEnd < ACTION_GAP_MS) {
            return;
        }

        // Sát bên Player: chỉ đập đất, chưa hồi thì đợi
        if (meleeDist <= MELEE_REACH) {

            // Phải cùng hàng với Player mới đập (chưa cùng hàng thì update() lo căn hàng)
            if (isFeetAligned(ALIGN_ENTER_TOLERANCE)
                    && now - lastMeleeTime >= MELEE_COOLDOWN_MS) {
                startAction(Action.MELEE, now);
            }

            return;
        }

        // Xa hơn: chọn ngẫu nhiên giữa các chiêu tầm xa đang sẵn sàng
        List<Action> options = new ArrayList<>();

        // Ném chỉ khi Player nằm trên đường bay ngang của cánh tay, còn lại dùng laser
        if (isInThrowLane()
                && dist <= THROW_RANGE
                && now - lastThrowTime >= THROW_COOLDOWN_MS) {
            options.add(Action.THROW);
        }

        if (dist <= LASER_RANGE
                && dist >= MELEE_REACH * 1.5
                && now - lastLaserTime >= LASER_COOLDOWN_MS) {
            options.add(Action.CHARGE);
        }

        if (!options.isEmpty()) {
            startAction(options.get(random.nextInt(options.size())), now);
        }
    }

    // Immune tự kích hoạt khi máu tụt qua mỗi mốc
    private boolean shouldStartImmune() {

        boolean triggered = false;

        double hpFraction = (double) hp / getMaxHp();

        while (immuneStage < IMMUNE_HP_THRESHOLDS.length
                && hpFraction <= IMMUNE_HP_THRESHOLDS[immuneStage]) {

            immuneStage++;
            triggered = true;
        }

        return triggered;
    }

    // ==========================================
    // 13. CẬP NHẬT TỪNG HÀNH ĐỘNG
    // ==========================================

    private void updateAction(long now) {

        long elapsed = now - actionStart;

        switch (action) {

            case MELEE: {
                updateFacingDirection();
                updateSide();

                // Frame đập đất: gây sát thương + vụ nổ, mỗi đòn một lần
                if (!actionDone && elapsed >= MELEE_IMPACT_MS) {
                    actionDone = true;
                    doMeleeImpact(now);
                }

                if (elapsed >= MELEE_TOTAL_MS) {
                    endAction(now);
                }
                break;
            }

            case THROW: {
                updateFacingDirection();
                updateSide();

                // Frame 8: cánh tay rời thân bay ra
                if (!actionDone && elapsed >= THROW_RELEASE_MS) {
                    actionDone = true;
                    spawnArm();
                }

                if (elapsed >= THROW_TOTAL_MS) {
                    endAction(now);
                }
                break;
            }

            case CHARGE: {
                // Vừa tích năng lượng vừa xoay mặt theo Player
                updateFacingDirection();
                updateSide();

                if (elapsed >= CHARGE_TOTAL_MS) {
                    startLaser(now);
                }
                break;
            }

            case LASER: {
                // Hướng tia đã khóa từ lúc bắt đầu bắn nên Player né được
                updateLaserDamage(now);

                if (elapsed >= LASER_TOTAL_MS) {
                    endAction(now);
                }
                break;
            }

            case ARMED: {
                // Animation xong thì bắt đầu tính thời gian tăng sát thương
                if (elapsed >= ARMED_TOTAL_MS) {
                    armedUntil = now + ARMED_DURATION_MS;
                    endAction(now);
                }
                break;
            }

            case IMMUNE: {
                // Co lại xong thì hồi 5% máu đã mất, một lần
                if (!immuneHealed && elapsed >= IMMUNE_IN_MS) {

                    immuneHealed = true;

                    int missing = getMaxHp() - hp;
                    int heal = (int) Math.round(missing * IMMUNE_HEAL_MISSING_PERCENT);

                    if (missing > 0) {
                        heal = Math.max(1, heal);
                    }

                    hp = Math.min(getMaxHp(), hp + heal);
                }

                if (elapsed >= IMMUNE_TOTAL_MS) {
                    endAction(now);
                }
                break;
            }

            case NONE:
            default:
                break;
        }
    }

    // ----- Melee: đập đất + nổ -----

    private void doMeleeImpact(long now) {

        // Vụ nổ nằm ngay chỗ nắm đấm
        double blastX = bodyCenterX() + forward() * FIST_DX * DRAW_SCALE;
        double blastBottom = feetScreenY() + EXPLOSION_DROP * DRAW_SCALE;

        explosions.add(new Explosion(blastX, blastBottom, now));

        // Vụ nổ là vòng elip trên mặt đất: rộng theo chiều ngang, hẹp theo chiều dọc.
        // Player phải cùng hàng (đáy model gần đáy Golem) mới trúng, tránh bị trừ máu
        // khi đứng lệch trên/dưới vụ nổ trên màn hình
        double dx = (getPlayer().getX() + GamePanel.TILE_SIZE / 2.0) - blastX;
        double dyFeet = getFeetDy();

        double nx = dx / MELEE_BLAST_RADIUS;
        double ny = dyFeet / (GamePanel.TILE_SIZE * MELEE_BLAST_DEPTH);

        if (nx * nx + ny * ny <= 1.0) {
            getPlayer().takeDamage(getCurrentAttackDamage());
        }
    }

    // ----- Throw: cánh tay bay -----

    // Độ cao đường bay của cánh tay (ngang bàn tay lúc Golem giơ tay ra)
    private double armLaneY() {
        return feetScreenY() - ARM_UP * DRAW_SCALE;
    }

    private void spawnArm() {

        int dir = forward();

        // Rời thân ở đầu sau của cánh tay rồi bay thẳng ngang theo hướng Golem đang nhìn
        double rearX = bodyCenterX() + dir * ARM_REAR_DX * DRAW_SCALE;

        arms.add(new Arm(rearX, dir, armLaneY()));
    }

    // ----- Laser -----

    private void startLaser(long now) {

        action = Action.LASER;
        actionStart = now;
        actionDone = false;

        // Khóa hướng bắn về phía Player ngay lúc này
        laserAngle = Math.atan2(
                playerCenterY() - muzzleY(),
                playerCenterX() - muzzleX()
        );

        laserLastTick = now;
    }

    private void updateLaserDamage(long now) {

        if (now - laserLastTick < LASER_TICK_MS) {
            return;
        }

        laserLastTick = now;

        double mx = muzzleX();
        double my = muzzleY();

        double endX = mx + Math.cos(laserAngle) * LASER_LENGTH;
        double endY = my + Math.sin(laserAngle) * LASER_LENGTH;

        double d = distanceToSegment(
                playerCenterX(), playerCenterY(), mx, my, endX, endY
        );

        if (d <= LASER_HIT_HALF_WIDTH) {

            int damage = Math.max(1,
                    (int) Math.round(getCurrentAttackDamage() * LASER_TICK_DAMAGE_MULT));

            getPlayer().takeDamage(damage);
        }
    }

    // ----- Cánh tay bay + vụ nổ -----

    private void updateEffects(long now) {

        int tile = GamePanel.TILE_SIZE;

        Iterator<Arm> it = arms.iterator();

        while (it.hasNext()) {

            Arm a = it.next();

            a.rearX += a.dir * ARM_SPEED;
            a.traveled += ARM_SPEED;

            // Trúng Player: hình chữ nhật cánh tay (thu nhỏ) chạm ô của Player
            double halfW = a.width() * ARM_HIT_SHRINK / 2 + tile / 2.0;
            double halfH = a.height() * ARM_HIT_SHRINK / 2 + tile / 2.0;

            if (Math.abs(a.centerX() - playerCenterX()) <= halfW
                    && Math.abs(a.centerY() - playerCenterY()) <= halfH) {

                getPlayer().takeDamage(getCurrentAttackDamage());
                it.remove();
                continue;
            }

            // Hết tầm ném: biến mất
            if (a.traveled >= ARM_MAX_DISTANCE) {
                it.remove();
            }
        }

        explosions.removeIf(e -> now - e.startTime >= EXPLOSION_MS);
    }

    // ==========================================
    // 14. NHẬN SÁT THƯƠNG
    // ==========================================

    // Boss không có animation bị đánh nên không bị choáng và không bị ngắt chiêu
    @Override
    public void takeDamage(int damage) {

        if (damage <= 0 || hp <= 0) {
            return;
        }

        // Đang Immune: giảm 30% sát thương
        if (action == Action.IMMUNE) {
            damage = Math.max(1, (int) Math.round(damage * (1 - IMMUNE_DAMAGE_REDUCTION)));
        }

        hp -= damage;

        if (hp <= 0) {

            hp = 0;
            state = MonsterState.DEAD;
            deathStartTime = now();

            action = Action.NONE;
            arms.clear();
        }
    }

    // Immune miễn khống chế: Player cần kiểm tra hàm này trước khi làm choáng/làm chậm Golem
    public boolean isCrowdControlImmune() {
        return action == Action.IMMUNE;
    }

    @Override
    protected long now() { return super.now(); }

    @Override public boolean crowdControlImmune() { return isCrowdControlImmune(); }

    @Override public double aimX() {
        BufferedImage frame = getCurrentFrame();
        int anchor = facingLeft
                ? frame.getWidth() - (int) Math.round((ANCHOR_X + 1) * DRAW_SCALE)
                : (int) Math.round(ANCHOR_X * DRAW_SCALE);
        return bodyCenterX() - anchor + CROP_SIZE * DRAW_SCALE / 2.0;
    }

    @Override public double aimY() {
        return groundScreenY() - GROUND_Y * DRAW_SCALE + CROP_SIZE * DRAW_SCALE / 2.0;
    }

    @Override
    protected int getModelWidth() { return (int) Math.round(CROP_SIZE * DRAW_SCALE); }

    @Override
    protected int getModelDrawX() {
        BufferedImage frame = getCurrentFrame();
        int anchor = facingLeft
                ? frame.getWidth() - (int) Math.round((ANCHOR_X + 1) * DRAW_SCALE)
                : (int) Math.round(ANCHOR_X * DRAW_SCALE);
        return (int) Math.round(bodyCenterX() - anchor);
    }

    @Override
    protected int getModelDrawY() {
        return (int) Math.round(groundScreenY() - GROUND_Y * DRAW_SCALE);
    }

    // Sprite có khoảng trong suốt phía trên đầu: kéo thanh máu xuống sát đầu hơn (chỉnh nếu cần)
    @Override
    protected int getHpBarOffsetY() {
        return 25;
    }

    @Override
    protected int getHealthBarY(int barHeight) {
        return getModelDrawY() - barHeight - 4 + getHpBarOffsetY();
    }

    @Override
    public boolean isRemovalReady() {
        return state == MonsterState.DEAD
                && now() - deathStartTime >= deathAnimationDuration;
    }

    // ==========================================
    // 14B. SÁT THƯƠNG KHI ARMED
    // ==========================================

    public boolean isArmed() {
        return now() < armedUntil;
    }

    // Đập đất, cánh tay và laser đều lấy sát thương từ hàm này nên đều được tăng
    @Override
    public int getCurrentAttackDamage() {

        int base = super.getCurrentAttackDamage();

        if (isArmed()) {
            return (int) Math.round(base * ARMED_DAMAGE_MULTIPLIER);
        }

        return base;
    }

    // ==========================================
    // 15. UPDATE
    // ==========================================

    @Override
    public void onUpdate() {

        long now = now();

        // Cánh tay đang bay và vụ nổ luôn chạy, kể cả khi Golem đang làm chiêu khác
        updateEffects(now);

        // Chết: các cánh tay đang bay biến mất, vụ nổ đang chạy thì chạy nốt
        if (state == MonsterState.DEAD || hp <= 0) {
            arms.clear();
            return;
        }

        if (updateCombatEffects(FRAME_MS / 1000.0)) return;

        if (action != Action.NONE) {
            updateAction(now);
            return;
        }

        // Spawn đè lên vật cản / bị đẩy vào tường thì tự đẩy ra chỗ trống
        unstickIfEmbedded();

        // Đang làm một hành động: đứng yên, không bị ngắt
        // Máu tụt qua mốc thì co lại thành khối đá
        if (shouldStartImmune()) {
            startAction(Action.IMMUNE, now);
            return;
        }

        double dist = distanceToPlayer();
        double meleeDist = meleeDistanceToPlayer();

        // Đang đuổi Player trong tầm giao tranh, hết hiệu lực và hết hồi: kích hoạt Armed
        if (state == MonsterState.CHASE
                && dist <= LASER_RANGE
                && now >= armedUntil + ARMED_COOLDOWN_MS) {
            startAction(Action.ARMED, now);
            return;
        }

        // Đã tới sát Player thì đứng lại chờ hồi chiêu, không đi xuyên vào người
        if (state == MonsterState.CHASE && meleeDist <= MELEE_REACH * 0.85) {
            updateFacingDirection();

            // Chưa cùng hàng với Player thì đi dọc cho đáy hai model ngang nhau
            if (!isFeetAligned(ALIGN_ENTER_TOLERANCE)) {
                moveVerticallyToAlign();
            }
        } else if (state == MonsterState.CHASE) {
            // Đuổi theo điểm cao hơn Player một đoạn để vụ nổ đập đất rơi trúng
            updateFacingDirection();
            chaseAttackPoint();
        } else {
            // IDLE / PATROL / HURT: phát hiện Player, đi tuần... nằm trong Monster
            super.updateBehavior();
        }

        updateSide();
        syncStateTime();

        if (state == MonsterState.CHASE) {
            chooseAttack(now, dist, meleeDist);
        }
    }

    // ==========================================
    // 16. VÙNG TẤN CÔNG
    // ==========================================

    // Toan bo logic cua Golem (tam danh, diem no, vi tri chan, duong bay canh tay) tinh theo pixel
    // tu DRAW_SCALE cua chinh no. Neu PlayState phong them thi hinh bi lech khoi logic nen khong phong.
    @Override
    public boolean usesGlobalVisualScale() {
        return false;
    }

    // Golem tự quyết định khi nào đánh, nên không cho Monster chuyển sang ATTACK
    // (nếu không Monster sẽ tự gây sát thương cận chiến theo chu kỳ riêng)
    @Override
    protected boolean isPlayerInAttackRange() {
        return false;
    }

    // ==========================================
    // 17. DRAW
    // ==========================================

    private void drawBody(Graphics2D g2) {

        if (state == MonsterState.DEAD) {

            long elapsed = now() - deathStartTime;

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

        // Dùng chung công thức với thanh máu / aim để model không bao giờ lệch nhau
        g2.drawImage(frame, getModelDrawX(), getModelDrawY(), null);
    }

    // Quả cầu tích năng lượng ở tinh thể
    private void drawOrb(Graphics2D g2) {

        long elapsed = now() - actionStart;

        BufferedImage orb = orbFrames[clampIndex(elapsed / CHARGE_FRAME_MS, orbFrames.length)];

        int size = (int) Math.round(LASER_CELL_H * LASER_SCALE);

        int drawX = (int) Math.round(muzzleX() - LASER_ORIGIN_X * LASER_SCALE);
        int drawY = (int) Math.round(muzzleY() - LASER_ORIGIN_Y * LASER_SCALE);

        g2.drawImage(orb, drawX, drawY, size, size, null);
    }

    // Tia laser: xoay theo hướng đã khóa, phần thân được kéo dài tới LASER_LENGTH
    private void drawBeam(Graphics2D g2) {

        long elapsed = now() - actionStart;

        // Ô đầu (tia vừa bùng ra) chỉ hiện một lần, sau đó lặp các ô còn lại
        long step = elapsed / BEAM_FRAME_MS;
        int index = (step == 0)
                ? 0
                : 1 + (int) ((step - 1) % (beamFrames.length - 1));

        BufferedImage beam = beamFrames[index];

        double s = LASER_SCALE;

        int top = (int) Math.round(-LASER_ORIGIN_Y * s);
        int bottom = (int) Math.round((LASER_CELL_H - LASER_ORIGIN_Y) * s);

        int headLeft = (int) Math.round(-LASER_ORIGIN_X * s);
        int headRight = (int) Math.round((LASER_BODY_X - LASER_ORIGIN_X) * s);
        int bodyRight = (int) Math.round(LASER_LENGTH);

        AffineTransform old = g2.getTransform();

        g2.translate(muzzleX(), muzzleY());
        g2.rotate(laserAngle);

        // Đầu tia (giữ nguyên tỉ lệ)
        g2.drawImage(beam,
                headLeft, top, headRight, bottom,
                0, 0, LASER_BODY_X, LASER_CELL_H,
                null);

        // Thân tia (kéo dài theo chiều ngang)
        if (bodyRight > headRight) {
            g2.drawImage(beam,
                    headRight, top, bodyRight, bottom,
                    LASER_BODY_X, 0, LASER_CELL_W, LASER_CELL_H,
                    null);
        }

        g2.setTransform(old);
    }

    // Cánh tay đang bay ngang: lớn dần tới cỡ thân Golem, bay sang trái thì lật ngang
    private void drawArms(Graphics2D g2) {

        for (Arm a : arms) {

            int w = (int) Math.round(a.width());
            int h = (int) Math.round(a.height());

            AffineTransform old = g2.getTransform();

            g2.translate(a.centerX(), a.centerY());

            if (a.dir < 0) {
                g2.scale(-1, 1);
            }

            g2.drawImage(armImage, -w / 2, -h / 2, w, h, null);

            g2.setTransform(old);
        }
    }

    // Vụ nổ chỉ có một ảnh: phóng to nhanh rồi mờ dần
    private void drawExplosions(Graphics2D g2) {

        long now = now();

        Composite oldComposite = g2.getComposite();

        for (Explosion e : explosions) {

            double t = Math.min(1.0, (now - e.startTime) / (double) EXPLOSION_MS);

            // Phóng to nhanh ở đầu rồi chậm dần (từ 60% lên 100%)
            double grow = 1 - (1 - t) * (1 - t);
            double scale = EXPLOSION_SCALE * (0.6 + 0.4 * grow);

            // Giữ nguyên độ đậm 35% đầu rồi mờ dần
            float alpha = (float) (t < 0.35 ? 1.0 : 1.0 - (t - 0.35) / 0.65);
            alpha = Math.max(0f, Math.min(1f, alpha));

            int w = (int) Math.round(explosionImage.getWidth() * scale);
            int h = (int) Math.round(explosionImage.getHeight() * scale);

            int drawX = (int) Math.round(e.x - w / 2.0);
            int drawY = (int) Math.round(e.bottomY - h);

            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            g2.drawImage(explosionImage, drawX, drawY, w, h, null);
        }

        g2.setComposite(oldComposite);
    }

    @Override
    public void draw(Graphics2D g2) {

        // Không tải được sprite thì vẽ hình tròn mặc định để vẫn thấy quái
        if (!spritesLoaded) {
            super.draw(g2);
            return;
        }

        drawBody(g2);

        if (action == Action.CHARGE) {
            drawOrb(g2);
        }

        if (action == Action.LASER) {
            drawBeam(g2);
        }

        // Canh tay bay va vu no dap dat nam o toa do the gioi, khong bi phong theo quai
        drawUnscaled(g2, this::drawArms);
        drawUnscaled(g2, this::drawExplosions);
    }
}