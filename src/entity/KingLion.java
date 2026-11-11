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
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

public class KingLion extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * KingLion dùng MỘT sprite sheet 1120x1408, đặt tại res/Monster/KingLion/KingLion.png.
     * Sheet có 11 dòng (đánh số từ 1), các frame được cắt sát hình:
     *
     *   dòng  1    : Idle (12 frame)
     *   dòng  2    : Walk, dùng cho Chase (10)
     *   dòng  3-4  : Gồng - tích năng lượng, lao tới đấm gây choáng, thu về (9 + 4 = 13)
     *   dòng  5    : Attack thường A (7)
     *   dòng  6    : Attack thường B (8)
     *   dòng  7    : Nhảy - lấy đà (10)
     *   dòng  8    : Nhảy - bật lên (10)
     *   dòng  9    : Nhảy - đáp xuống đập đất (6)
     *   dòng 10-11 : Dead (9 + 3 = 12)
     *
     * Sheet không có dòng Hurt nên KingLion không bị choáng khi trúng đòn.
     *
     * 5 ảnh sét, đặt trong res/Monster/KingLion/Lightning/ (hoặc thẳng trong res/Monster/KingLion/):
     *   Explosion_6.png ... Explosion_10.png  (vụ nổ năng lượng khi đáp xuống, phát một lần)
     *
     * Sprite gốc quay sang TRÁI. Quay phải thì vẽ lật ngang lúc chạy.
     *
     * Vì các frame được cắt sát hình nên bảng ROWS bên dưới ghi sẵn, cho từng dòng:
     *   { y trên, y dưới, rồi mỗi frame ba số: x trái, x phải, cột giữa thân }
     * "y dưới" của dòng chính là mặt đất, cột giữa thân là điểm neo đặt vào giữa ô.
     */

    private static final String SPRITE_FOLDER = "Monster/KingLion";
    private static final String SHEET_FILE = "KingLion.png";

    private static final int SHEET_MIN_WIDTH = 1106;
    private static final int SHEET_MIN_HEIGHT = 1396;

    // Mỗi dòng: { y0, y1, (x0, x1, anchorX) x số frame }
    private static final int[][] ROWS = {
        /*  1 (12 frame) */ { 14, 115, 9, 91, 53, 104, 184, 146, 197, 276, 237, 291, 366, 329, 379, 452, 417, 464, 539, 504, 546, 627, 589, 635, 719, 680, 728, 814, 774, 825, 914, 872, 925, 1013, 972, 1021, 1105, 1067 },
        /*  2 (10 frame) */ { 133, 238, 13, 103, 53, 110, 215, 158, 223, 325, 269, 336, 435, 381, 449, 541, 489, 559, 630, 585, 643, 742, 690, 752, 854, 799, 864, 960, 906, 975, 1051, 1000 },
        /*  3 (9 frame) */ { 258, 365, 17, 100, 58, 112, 212, 162, 224, 324, 274, 336, 436, 386, 448, 548, 498, 560, 660, 610, 672, 776, 720, 800, 896, 842, 911, 1070, 993 },
        /*  4 (4 frame) */ { 379, 477, 8, 134, 65, 144, 251, 186, 259, 347, 297, 358, 426, 393 },
        /*  5 (7 frame) */ { 489, 625, 15, 94, 60, 108, 189, 154, 223, 306, 262, 319, 470, 393, 479, 629, 559, 639, 774, 715, 783, 862, 818 },
        /*  6 (8 frame) */ { 640, 767, 12, 91, 47, 96, 202, 150, 208, 309, 260, 320, 485, 402, 496, 668, 583, 678, 829, 760, 841, 945, 884, 959, 1027, 995 },
        /*  7 (10 frame) */ { 791, 897, 11, 94, 52, 106, 206, 156, 213, 318, 265, 322, 421, 375, 430, 527, 482, 531, 636, 585, 641, 738, 691, 752, 849, 799, 856, 944, 904, 959, 1058, 1010 },
        /*  8 (10 frame) */ { 907, 1044, 10, 78, 45, 88, 156, 123, 166, 234, 201, 244, 312, 278, 323, 394, 357, 403, 482, 437, 489, 570, 522, 575, 663, 618, 672, 752, 710, 760, 838, 797 },
        /*  9 (6 frame) */ { 1064, 1190, 11, 99, 54, 108, 201, 150, 214, 307, 260, 315, 408, 361, 416, 503, 461, 512, 591, 555 },
        /* 10 (9 frame) */ { 1211, 1310, 18, 97, 61, 107, 194, 152, 200, 295, 250, 302, 397, 351, 403, 498, 452, 506, 610, 562, 615, 720, 671, 725, 848, 788, 854, 977, 916 },
        /* 11 (3 frame) */ { 1354, 1395, 19, 142, 81, 162, 285, 224, 308, 431, 370 }
    };

    // Mỗi frame: { x0, x1, anchorX, y0, y1 }
    private static int[][] frames(int... rowNumbers) {

        List<int[]> list = new ArrayList<>();

        for (int row : rowNumbers) {

            int[] d = ROWS[row - 1];

            for (int k = 2; k + 2 < d.length; k += 3) {
                list.add(new int[] { d[k], d[k + 1], d[k + 2], d[0], d[1] });
            }
        }

        return list.toArray(new int[0][]);
    }

    private static final int[][] IDLE = frames(1);
    private static final int[][] WALK = frames(2);
    private static final int[][] GONG = frames(3, 4);
    private static final int[][] ATTACK_A = frames(5);
    private static final int[][] ATTACK_B = frames(6);
    private static final int[][] JUMP_WINDUP = frames(7);
    private static final int[][] JUMP_RISE = frames(8);
    private static final int[][] JUMP_DROP = frames(9);
    private static final int[][] DEAD = frames(10, 11);

    // 5 ảnh sét (Explosion_6 .. Explosion_10), mỗi ảnh 700x700
    private static final String[] BURST_FILES = {
            "Explosion_6.png", "Explosion_7.png", "Explosion_8.png",
            "Explosion_9.png", "Explosion_10.png"
    };

    // Điểm đặt xuống mặt đất trong ảnh sét: giữa vụ nổ, ngang chân các tia
    private static final int BURST_ANCHOR_X = 350;
    private static final int BURST_GROUND_Y = 520;

    // Bề ngang phần có hình của vụ nổ trong ảnh (pixel gốc), dùng để tính tỉ lệ phóng
    private static final double BURST_BASE_WIDTH = 600;

    private BufferedImage sheet;
    private boolean spritesLoaded = false;

    private BufferedImage[] burstFrames;
    private boolean burstLoaded = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 110;
    private static final long WALK_FRAME_MS = 70;

    // Gồng: frame 0-6 tích năng lượng (nhận ít hơn 5% sát thương), frame 7 vung nắm đấm,
    // frame 8 lao tới đấm (gây choáng), frame 9-12 thu về
    private static final long[] GONG_FRAME_MS = {
            110, 110, 110, 110, 110, 110, 110, 100, 140, 80, 80, 80, 80
    };
    private static final int GONG_CHARGE_FRAMES = 7;
    private static final int GONG_PUNCH_FRAME = 8;

    // Attack thường: frame 3 là lúc vệt chém đánh trúng
    private static final long ATTACK_FRAME_MS = 80;
    private static final int ATTACK_HIT_FRAME = 3;

    // Nhảy: lấy đà (10 frame), bật lên (10 frame, 2 frame cuối là lúc lơ lửng), đáp xuống (6 frame)
    private static final long JUMP_WINDUP_FRAME_MS = 60;
    private static final long JUMP_RISE_FRAME_MS = 70;
    private static final long JUMP_DROP_FRAME_MS = 80;
    private static final long JUMP_HOVER_MS = 450;

    private static final long JUMP_WINDUP_MS = JUMP_WINDUP.length * JUMP_WINDUP_FRAME_MS;
    // Frame 5 của dòng bật lên là lúc rời đất
    private static final long JUMP_TAKEOFF_MS = JUMP_WINDUP_MS + 5 * JUMP_RISE_FRAME_MS;
    // Frame 0-7 của dòng bật lên, rồi lơ lửng
    private static final long JUMP_HOVER_START_MS = JUMP_WINDUP_MS + 8 * JUMP_RISE_FRAME_MS;
    private static final long JUMP_DROP_START_MS = JUMP_HOVER_START_MS + JUMP_HOVER_MS;
    // Chạm đất ở frame 1 của dòng đáp xuống
    private static final long JUMP_IMPACT_MS = JUMP_DROP_START_MS + JUMP_DROP_FRAME_MS;
    private static final long JUMP_TOTAL_MS = JUMP_DROP_START_MS + JUMP_DROP.length * JUMP_DROP_FRAME_MS;

    // Vụ nổ sét: 5 frame x 70ms
    private static final long BURST_FRAME_MS = 70;

    // Chết: 12 frame, nằm yên thêm DEAD_HOLD_MS rồi nhấp nháy BLINK_TIME_MS trước khi biến mất
    private static final long DEAD_FRAME_MS = 110;
    private static final long DEAD_HOLD_MS = 600;
    private static final long BLINK_TIME_MS = 600;

    private MonsterState lastState = MonsterState.IDLE;
    private long stateStartTime = System.currentTimeMillis();

    // KingLion đang quay sang trái hay phải (sprite gốc quay sang TRÁI)
    private boolean facingLeft = true;

    // ==========================================
    // 3. KÍCH THƯỚC HIỂN THỊ VÀ THÔNG SỐ CHIÊU
    // ==========================================

    // KingLion cao khoảng 100 px sprite, phóng 1.5 lần cho cỡ boss (khoảng 150 px)
    private static final double DRAW_SCALE = 1.5;

    // Vẽ mượt hơn khi phóng không nguyên. Đặt false nếu muốn nét răng cưa kiểu pixel.
    private static final boolean SMOOTH_SCALING = true;

    private static final int GROUND_OFFSET = 0;

    // Trong tầm này (và cùng hàng với Player) thì ra đòn thường; gồng cần tầm xa hơn một chút vì có lao tới
    private static final double ATTACK_REACH = GamePanel.TILE_SIZE * 2.2;
    private static final double GONG_RANGE = GamePanel.TILE_SIZE * 3.5;

    // Nhảy dùng được từ xa, không cần cùng hàng
    private static final double JUMP_RANGE = GamePanel.TILE_SIZE * 9;

    // Attack thường: vùng trúng là elip trên mặt đất nằm phía trước, và sát thương so với sát thương gốc
    private static final double ATTACK_FORWARD = GamePanel.TILE_SIZE * 1.0;
    private static final double ATTACK_RADIUS_X = GamePanel.TILE_SIZE * 2.0;
    private static final double ATTACK_RADIUS_Y = GamePanel.TILE_SIZE * 0.8;
    private static final double ATTACK_A_DAMAGE_MULT = 1.0;
    private static final double ATTACK_B_DAMAGE_MULT = 1.1;

    // Gồng: nhận ít hơn 5% sát thương khi đang tích năng lượng; lao tới cách Player bao nhiêu ô,
    // lao xa tối đa, tầm trúng đấm, sát thương và thời gian choáng
    private static final double GONG_DAMAGE_TAKEN_MULT = 0.95;
    private static final double DASH_STOP_GAP = 0.8;
    private static final double DASH_MAX = GamePanel.TILE_SIZE * 3;
    private static final double PUNCH_RANGE = GamePanel.TILE_SIZE * 1.8;
    private static final double GONG_DAMAGE_MULT = 1.2;
    private static final long STUN_DURATION_MS = 1500;

    // Nhảy: bay cao bao nhiêu pixel, vùng sát thương diện rộng khi đáp xuống (elip trên mặt đất)
    private static final double JUMP_LIFT_PX = 380;
    private static final double JUMP_AOE_RADIUS_X = GamePanel.TILE_SIZE * 3.5;
    private static final double JUMP_AOE_RADIUS_Y = JUMP_AOE_RADIUS_X * 0.6;
    private static final double JUMP_DAMAGE_MULT = 1.4;

    // Nghỉ giữa hai chiêu (ms)
    private static final long ACTION_GAP_MS = 500;

    // ==========================================
    // 4. TRẠNG THÁI HÀNH ĐỘNG
    // ==========================================

    // Boss ra đòn lần lượt theo chu kỳ:  Attack A -> Attack B -> Gồng -> Nhảy -> (lặp lại)
    // (tức 2 đòn thường, rồi gồng, rồi nhảy). Chưa tới tầm của đòn kế tiếp thì KingLion đuổi theo Player.
    private enum Action { NONE, ATTACK_A, ATTACK_B, GONG, JUMP }

    private static final Action[] SEQUENCE = {
            Action.ATTACK_A, Action.ATTACK_B, Action.GONG, Action.JUMP
    };

    private int sequenceIndex = 0;

    private Action action = Action.NONE;
    private long actionStart = 0;
    private boolean actionDone = false;

    private boolean moving = false;
    private long lastActionEnd = 0;

    // Gồng: lao tới
    private boolean dashPrepared = false;
    private int dashStartX = 0;
    private double dashDx = 0;

    // Nhảy: điểm xuất phát, điểm đáp đã khóa
    private int jumpStartX = 0;
    private int jumpStartY = 0;
    private boolean jumpLocked = false;
    private int jumpTargetX = 0;
    private int jumpTargetY = 0;

    private boolean stunWarned = false;

    // Vụ nổ sét ở chỗ đáp
    private boolean burstActive = false;
    private long burstStart = 0;
    private int burstX = 0;
    private int burstY = 0;

    // ==========================================
    // 5. CONSTRUCTOR
    // ==========================================

    public KingLion(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 1, 3500, 40);
    }

    public KingLion(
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

        this.deathAnimationDuration =
                DEAD.length * DEAD_FRAME_MS + DEAD_HOLD_MS + BLINK_TIME_MS;

        loadKingLionSprites();

        // Hitbox ôm sát model: tự đo từ frame idle
        if (sheet != null) {
            fitCombatHitboxToSheet(sheet, IDLE, DRAW_SCALE, 1.0);
        }
    }

    // ==========================================
    // 6. TẢI SPRITE
    // ==========================================

    private void loadKingLionSprites() {

        try {

            BufferedImage image;

            try (InputStream stream = openImage(SPRITE_FOLDER, SHEET_FILE)) {
                image = ImageIO.read(stream);
            }

            if (image == null) {
                throw new IOException(SHEET_FILE + " không phải ảnh hợp lệ");
            }

            if (image.getWidth() < SHEET_MIN_WIDTH || image.getHeight() < SHEET_MIN_HEIGHT) {

                throw new IOException(
                        SHEET_FILE + " quá nhỏ. Yêu cầu tối thiểu "
                        + SHEET_MIN_WIDTH + "x" + SHEET_MIN_HEIGHT
                        + ", thực tế " + image.getWidth() + "x" + image.getHeight()
                );
            }

            sheet = image;
            spritesLoaded = true;

            System.out.println("KingLion sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite KingLion: " + e.getMessage());
        }

        loadBurst();
    }

    // Tải 5 ảnh sét. Thiếu ảnh thì KingLion vẫn chạy bình thường (sét vẫn gây sát thương,
    // chỉ là không hiện hình).
    private void loadBurst() {

        try {

            BufferedImage[] list = new BufferedImage[BURST_FILES.length];

            for (int i = 0; i < list.length; i++) {

                try (InputStream stream = openBurstImage(BURST_FILES[i])) {
                    list[i] = ImageIO.read(stream);
                }

                if (list[i] == null) {
                    throw new IOException(BURST_FILES[i] + " không phải ảnh hợp lệ");
                }
            }

            burstFrames = list;
            burstLoaded = true;

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite sét của KingLion: " + e.getMessage());
        }
    }

    // Tìm ảnh sét trong thư mục Lightning, không có thì tìm ngay trong thư mục KingLion
    private InputStream openBurstImage(String fileName) throws IOException {

        try {
            return openImage(SPRITE_FOLDER + "/Lightning", fileName);
        } catch (IOException e) {
            return openImage(SPRITE_FOLDER, fileName);
        }
    }

    private InputStream openImage(String folder, String fileName) throws IOException {

        InputStream stream =
                getClass().getResourceAsStream("/" + folder + "/" + fileName);

        if (stream != null) {
            return stream;
        }

        Path path = Path.of("res", folder.split("/")).resolve(fileName);

        if (Files.isRegularFile(path)) {
            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName + " tại " + path.toAbsolutePath()
        );
    }

    // ==========================================
    // 7. TIỆN ÍCH
    // ==========================================

    private double distanceToPlayer() {

        double dx = getPlayer().getX() - x;
        double dy = getPlayer().getY() - y;

        return Math.sqrt(dx * dx + dy * dy);
    }

    private double playerCenterX() {
        return getPlayer().getX() + GamePanel.TILE_SIZE / 2.0;
    }

    private double bodyCenterX() {
        return x + GamePanel.TILE_SIZE / 2.0;
    }

    private int forward() {
        return facingLeft ? -1 : 1;
    }

    // Quay trái/phải theo thành phần ngang của hướng nhìn
    private void updateSide() {

        double horizontal = Math.cos(getFacingAngle());

        if (horizontal < -0.1) {
            facingLeft = true;
        } else if (horizontal > 0.1) {
            facingLeft = false;
        }
    }

    // Khi đổi trạng thái thì animation bắt đầu lại từ frame đầu
    private void syncStateTime() {

        if (state != lastState) {
            lastState = state;
            stateStartTime = System.currentTimeMillis();
        }
    }

    private static int[] clampFrame(int[][] anim, long index) {
        return anim[(int) Math.max(0, Math.min(index, anim.length - 1))];
    }

    private static int[] loopFrame(int[][] anim, long index) {
        return anim[(int) (index % anim.length)];
    }

    // Chỉ số frame khi mỗi frame có thời gian riêng
    private static int frameByDurations(long[] durations, long elapsed) {

        long end = 0;

        for (int i = 0; i < durations.length; i++) {

            end += durations[i];

            if (elapsed < end) {
                return i;
            }
        }

        return durations.length - 1;
    }

    // Thời điểm (ms) frame thứ index bắt đầu
    private static long frameStart(long[] durations, int index) {

        long start = 0;

        for (int i = 0; i < index; i++) {
            start += durations[i];
        }

        return start;
    }

    private static long sum(long[] durations) {

        long total = 0;

        for (long d : durations) {
            total += d;
        }

        return total;
    }

    // Player có nằm trong vùng elip (trên mặt đất) tâm centerX, quanh hàng của KingLion không
    private boolean playerInEllipse(double centerX, double radiusX, double radiusY) {

        double nx = (playerCenterX() - centerX) / radiusX;
        double ny = getFeetDy() / radiusY;

        return nx * nx + ny * ny <= 1.0;
    }

    // Làm choáng Player. Mình không có file Player nên gọi qua reflection:
    // khi bạn thêm vào Player hàm  public void stun(long durationMs)  là tự có tác dụng.
    private void stunPlayer(long durationMs) {

        try {

            getPlayer().getClass()
                    .getMethod("stun", long.class)
                    .invoke(getPlayer(), durationMs);

        } catch (ReflectiveOperationException e) {

            if (!stunWarned) {
                stunWarned = true;
                System.err.println(
                        "Player chưa có hàm  public void stun(long durationMs)  nên KingLion chưa gây choáng."
                );
            }
        }
    }

    // Không chịu bất kì hiệu ứng nào (choáng, làm chậm...) khi đang nhảy.
    // Player cần kiểm tra hàm này trước khi áp hiệu ứng lên KingLion.
    public boolean isCrowdControlImmune() {
        return action == Action.JUMP;
    }

    // ==========================================
    // 8. BẮT ĐẦU / KẾT THÚC HÀNH ĐỘNG
    // ==========================================

    private void startAction(Action next, long now) {

        action = next;
        actionStart = now;
        actionDone = false;

        // Quay mặt về phía Player trước khi ra đòn
        updateFacingDirection();
        updateSide();

        switch (next) {

            case GONG:
                dashPrepared = false;
                break;

            case JUMP:
                jumpStartX = x;
                jumpStartY = y;
                jumpLocked = false;
                break;

            default:
                break;
        }
    }

    private void endAction(long now) {

        action = Action.NONE;
        actionDone = false;
        lastActionEnd = now;

        // Sang đòn kế tiếp của chu kỳ
        sequenceIndex = (sequenceIndex + 1) % SEQUENCE.length;

        // Quay lại đuổi Player; animation idle/walk bắt đầu lại từ đầu
        state = MonsterState.CHASE;
        lastState = MonsterState.CHASE;
        stateStartTime = now;
    }

    // Chọn đòn kế tiếp của chu kỳ khi đã tới tầm
    private void chooseAction(long now, double dist) {

        if (now - lastActionEnd < ACTION_GAP_MS) {
            return;
        }

        Action next = SEQUENCE[sequenceIndex];

        boolean aligned = isFeetAligned(ALIGN_ENTER_TOLERANCE);

        switch (next) {

            case ATTACK_A:
            case ATTACK_B:
                // Trong tầm và đã cùng hàng với Player
                if (dist <= ATTACK_REACH && aligned) {
                    startAction(next, now);
                }
                break;

            case GONG:
                if (dist <= GONG_RANGE && aligned) {
                    startAction(next, now);
                }
                break;

            case JUMP:
                // Nhảy dùng được từ xa, không cần cùng hàng
                if (dist <= JUMP_RANGE) {
                    startAction(next, now);
                }
                break;

            default:
                break;
        }
    }

    // ==========================================
    // 9. CẬP NHẬT TỪNG HÀNH ĐỘNG
    // ==========================================

    private void updateAction(long now) {

        long elapsed = now - actionStart;

        switch (action) {

            case ATTACK_A:
                updateAttack(now, elapsed, ATTACK_A.length, ATTACK_A_DAMAGE_MULT);
                break;

            case ATTACK_B:
                updateAttack(now, elapsed, ATTACK_B.length, ATTACK_B_DAMAGE_MULT);
                break;

            case GONG:
                updateGong(now, elapsed);
                break;

            case JUMP:
                updateJump(now, elapsed);
                break;

            case NONE:
            default:
                break;
        }
    }

    // ----- Attack thường -----

    private void updateAttack(long now, long elapsed, int frameCount, double damageMult) {

        // Frame vệt chém: Player trong vùng elip phía trước thì trúng
        if (!actionDone && elapsed >= ATTACK_HIT_FRAME * ATTACK_FRAME_MS) {

            actionDone = true;

            double centerX = bodyCenterX() + forward() * ATTACK_FORWARD;

            if (playerInEllipse(centerX, ATTACK_RADIUS_X, ATTACK_RADIUS_Y)) {

                int damage = (int) Math.round(getCurrentAttackDamage() * damageMult);
                getPlayer().takeDamage(damage);
            }
        }

        if (elapsed >= frameCount * ATTACK_FRAME_MS) {
            endAction(now);
        }
    }

    // ----- Gồng: tích năng lượng (nhận ít hơn 5% sát thương), lao tới đấm gây choáng -----

    private void updateGong(long now, long elapsed) {

        long dashStart = frameStart(GONG_FRAME_MS, GONG_CHARGE_FRAMES);
        long punchTime = frameStart(GONG_FRAME_MS, GONG_PUNCH_FRAME);

        // Đang tích năng lượng thì xoay mặt theo Player
        if (elapsed < dashStart) {
            updateFacingDirection();
            updateSide();
        }

        // Bắt đầu lao: tính quãng đường tới chỗ cách Player một khoảng nhỏ
        if (!dashPrepared && elapsed >= dashStart) {

            dashPrepared = true;
            dashStartX = x;

            int dir = forward();

            double toPlayer = getPlayer().getX() - x;
            double move = toPlayer - dir * GamePanel.TILE_SIZE * DASH_STOP_GAP;

            // Player đã ở sau lưng hoặc quá gần thì không lao
            if (move * dir < 0) {
                move = 0;
            }

            dashDx = Math.max(-DASH_MAX, Math.min(DASH_MAX, move));
        }

        if (dashPrepared) {

            double p = (double) (elapsed - dashStart) / (punchTime + 30 - dashStart);

            p = Math.max(0, Math.min(1, p));

            // Lao nhanh rồi chậm lại
            double eased = 1 - (1 - p) * (1 - p);

            x = (int) Math.round(dashStartX + dashDx * eased);
        }

        // Frame lao tới đấm: trúng thì gây sát thương và choáng
        if (!actionDone && elapsed >= punchTime + 30) {

            actionDone = true;

            double dx = Math.abs(playerCenterX() - bodyCenterX());

            if (dx <= PUNCH_RANGE && isFeetAligned(ALIGN_LEAVE_TOLERANCE)) {

                int damage = (int) Math.round(getCurrentAttackDamage() * GONG_DAMAGE_MULT);
                getPlayer().takeDamage(damage);

                stunPlayer(STUN_DURATION_MS);
            }
        }

        if (elapsed >= sum(GONG_FRAME_MS)) {
            endAction(now);
        }
    }

    // ----- Nhảy: bật lên, đáp xuống chỗ Player, sét lan ra -----

    private void updateJump(long now, long elapsed) {

        // Lấy đà rồi bật lên: bay dần về phía Player (theo vị trí Player lúc này)
        if (elapsed < JUMP_HOVER_START_MS) {

            updateFacingDirection();
            updateSide();

            if (elapsed >= JUMP_TAKEOFF_MS) {

                double p = (double) (elapsed - JUMP_TAKEOFF_MS) / (JUMP_HOVER_START_MS - JUMP_TAKEOFF_MS);
                p = Math.max(0, Math.min(1, p));

                double eased = p * p * (3 - 2 * p);

                int tx = (int) Math.round(getPlayer().getX());
                int ty = (int) Math.round(getPlayer().getY());

                x = (int) Math.round(jumpStartX + (tx - jumpStartX) * eased);
                y = (int) Math.round(jumpStartY + (ty - jumpStartY) * eased);
            }

        } else if (!jumpLocked) {

            // Bắt đầu lơ lửng: khóa chỗ đáp (chính là chỗ đang lơ lửng phía trên),
            // Player có một khoảng ngắn để chạy khỏi vòng báo trước
            jumpLocked = true;

            jumpTargetX = x;
            jumpTargetY = y;
        }

        // Đáp xuống đập đất: sát thương diện rộng + sét lan ra
        if (!actionDone && elapsed >= JUMP_IMPACT_MS) {

            actionDone = true;

            x = jumpTargetX;
            y = jumpTargetY;

            landImpact(now);
        }

        if (elapsed >= JUMP_TOTAL_MS) {
            endAction(now);
        }
    }

    private void landImpact(long now) {

        // Sát thương diện rộng quanh chỗ đáp (elip trên mặt đất)
        double nx = (playerCenterX() - bodyCenterX()) / JUMP_AOE_RADIUS_X;
        double ny = getFeetDy() / JUMP_AOE_RADIUS_Y;

        if (nx * nx + ny * ny <= 1.0) {

            int damage = (int) Math.round(getCurrentAttackDamage() * JUMP_DAMAGE_MULT);
            getPlayer().takeDamage(damage);
        }

        // MỘT vụ nổ năng lượng duy nhất, ngay chỗ KingLion đáp xuống (chỗ Player đứng lúc bị khóa)
        burstActive = true;
        burstStart = now;
        burstX = x;
        burstY = y;
    }

    // Vụ nổ chạy hết 5 frame thì tắt
    private void updateBurst(long now) {

        if (burstActive && now - burstStart >= BURST_FRAME_MS * BURST_FILES.length) {
            burstActive = false;
        }
    }

    // ==========================================
    // 10. NHẬN SÁT THƯƠNG
    // ==========================================

    // Boss không có animation bị đánh nên không bị choáng và không bị ngắt chiêu
    @Override
    public void takeDamage(int damage) {

        if (damage <= 0 || hp <= 0) {
            return;
        }

        // Đang tích năng lượng của chiêu gồng: nhận ít hơn 5% sát thương
        if (action == Action.GONG) {

            long elapsed = System.currentTimeMillis() - actionStart;

            if (elapsed < frameStart(GONG_FRAME_MS, GONG_CHARGE_FRAMES)) {
                damage = (int) Math.round(damage * GONG_DAMAGE_TAKEN_MULT);
            }
        }

        damage = Math.max(1, damage);

        hp -= damage;

        if (hp <= 0) {

            hp = 0;
            state = MonsterState.DEAD;
            deathStartTime = System.currentTimeMillis();

            action = Action.NONE;
        }
    }

    // ==========================================
    // 11. UPDATE
    // ==========================================

    @Override
    public void update() {

        long now = System.currentTimeMillis();

        // Vụ nổ luôn chạy tiếp, kể cả khi KingLion đang làm chiêu khác hoặc vừa chết
        updateBurst(now);

        if (state == MonsterState.DEAD || hp <= 0) {
            return;
        }

        int oldX = x;
        int oldY = y;

        // Đang làm một chiêu: không bị ngắt
        if (action != Action.NONE) {

            if (updateCombatEffects(FRAME_MS / 1000.0)) {
                moving = false;
                return;
            }

            updateAction(now);
            moving = false;

            return;
        }

        double dist = distanceToPlayer();

        // Đã phát hiện Player: tới tầm của đòn kế tiếp thì ra đòn
        if (state == MonsterState.CHASE) {

            chooseAction(now, dist);

            if (action != Action.NONE) {
                return;
            }
        }

        // Tới sát Player thì đứng lại; chưa cùng hàng thì đi dọc cho đáy hai model ngang nhau
        if (state == MonsterState.CHASE && dist <= ATTACK_REACH * 0.85) {

            updateFacingDirection();

            if (!isFeetAligned(ALIGN_ENTER_TOLERANCE)) {
                moveVerticallyToAlign();
            }

        } else {
            // IDLE chờ phát hiện Player, CHASE thì đuổi theo (nhanh hơn tốc độ cơ bản): nằm trong Monster
            super.update();
        }

        updateSide();
        syncStateTime();

        moving = (x != oldX || y != oldY);
    }

    // ==========================================
    // 12. VÙNG TẤN CÔNG
    // ==========================================

    // KingLion tự quyết định khi nào đánh, nên không cho Monster chuyển sang ATTACK
    @Override
    protected boolean isPlayerInAttackRange() {
        return false;
    }

    // ==========================================
    // 13. CHỌN FRAME HIỆN TẠI
    // ==========================================

    private int[] getCurrentFrame(long now) {

        if (state == MonsterState.DEAD) {
            return clampFrame(DEAD, (now - deathStartTime) / DEAD_FRAME_MS);
        }

        long elapsed = now - actionStart;

        switch (action) {

            case ATTACK_A:
                return clampFrame(ATTACK_A, elapsed / ATTACK_FRAME_MS);

            case ATTACK_B:
                return clampFrame(ATTACK_B, elapsed / ATTACK_FRAME_MS);

            case GONG:
                return GONG[frameByDurations(GONG_FRAME_MS, elapsed)];

            case JUMP: {

                if (elapsed < JUMP_WINDUP_MS) {
                    return clampFrame(JUMP_WINDUP, elapsed / JUMP_WINDUP_FRAME_MS);
                }

                if (elapsed < JUMP_HOVER_START_MS) {
                    return clampFrame(JUMP_RISE, (elapsed - JUMP_WINDUP_MS) / JUMP_RISE_FRAME_MS);
                }

                if (elapsed < JUMP_DROP_START_MS) {
                    // Lơ lửng: hai frame cuối của dòng bật lên (frame 8 rồi frame 9)
                    boolean secondHalf = (elapsed - JUMP_HOVER_START_MS) >= JUMP_HOVER_MS / 3;
                    return JUMP_RISE[secondHalf ? 9 : 8];
                }

                return clampFrame(JUMP_DROP, (elapsed - JUMP_DROP_START_MS) / JUMP_DROP_FRAME_MS);
            }

            case NONE:
            default:
                break;
        }

        long idleElapsed = now - stateStartTime;

        // Chase dùng animation Walk, đứng chờ thì Idle
        if (state == MonsterState.CHASE && moving) {
            return loopFrame(WALK, idleElapsed / WALK_FRAME_MS);
        }

        return loopFrame(IDLE, idleElapsed / IDLE_FRAME_MS);
    }

    // Độ cao KingLion đang bay so với mặt đất (pixel)
    private double currentLift(long now) {

        if (action != Action.JUMP) {
            return 0;
        }

        long elapsed = now - actionStart;

        if (elapsed < JUMP_TAKEOFF_MS) {
            return 0;
        }

        if (elapsed < JUMP_HOVER_START_MS) {

            double p = (double) (elapsed - JUMP_TAKEOFF_MS) / (JUMP_HOVER_START_MS - JUMP_TAKEOFF_MS);

            // Bật lên nhanh rồi chậm dần
            return JUMP_LIFT_PX * (1 - (1 - p) * (1 - p));
        }

        if (elapsed < JUMP_DROP_START_MS) {
            return JUMP_LIFT_PX;
        }

        double t = Math.min(1.0, (double) (elapsed - JUMP_DROP_START_MS) / JUMP_DROP_FRAME_MS);

        // Rơi nhanh dần xuống đất
        return JUMP_LIFT_PX * (1 - t) * (1 - t);
    }

    // ==========================================
    // 14. DRAW
    // ==========================================

    // Vẽ một frame cắt từ sheet: cột giữa thân đặt tại groundX, mặt đất tại groundY.
    // Sprite gốc quay TRÁI nên quay phải thì vẽ lật ngang.
    private void drawFrame(Graphics2D g2, int[] f, double groundX, double groundY) {

        int w = f[1] - f[0] + 1;
        int h = f[4] - f[3] + 1;

        double anchorOffset = (f[2] - f[0]) * DRAW_SCALE;
        double drawW = w * DRAW_SCALE;
        double drawH = h * DRAW_SCALE;

        int dy1 = (int) Math.round(groundY - drawH);
        int dy2 = (int) Math.round(groundY);

        int dx1;
        int dx2;

        if (facingLeft) {
            dx1 = (int) Math.round(groundX - anchorOffset);
            dx2 = (int) Math.round(groundX - anchorOffset + drawW);
        } else {
            // Lật ngang: cạnh phải trước, cạnh trái sau
            dx1 = (int) Math.round(groundX + anchorOffset);
            dx2 = (int) Math.round(groundX + anchorOffset - drawW);
        }

        Object oldHint = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);

        g2.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                SMOOTH_SCALING
                        ? RenderingHints.VALUE_INTERPOLATION_BILINEAR
                        : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
        );

        g2.drawImage(
                sheet,
                dx1, dy1, dx2, dy2,
                f[0], f[3], f[1] + 1, f[4] + 1,
                null
        );

        g2.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                oldHint != null ? oldHint : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
        );
    }

    // Vẽ một ảnh sét (700x700) với điểm (BURST_ANCHOR_X, BURST_GROUND_Y) đặt tại mặt đất
    private void drawBurstImage(Graphics2D g2, int index, double groundX, double groundY, double scale) {

        BufferedImage image = burstFrames[index];

        int size = (int) Math.round(image.getWidth() * scale);

        int drawX = (int) Math.round(groundX - BURST_ANCHOR_X * scale);
        int drawY = (int) Math.round(groundY - BURST_GROUND_Y * scale);

        g2.drawImage(image, drawX, drawY, size, size, null);
    }

    // Vòng báo trước chỗ sẽ đáp xuống (từ lúc lơ lửng tới khi chạm đất)
    private void drawJumpWarning(Graphics2D g2, long now) {

        long elapsed = now - actionStart;

        if (!jumpLocked || elapsed >= JUMP_IMPACT_MS) {
            return;
        }

        int tileSize = GamePanel.TILE_SIZE;

        double groundX = jumpTargetX + tileSize / 2.0;
        double groundY = jumpTargetY + tileSize + GROUND_OFFSET;

        // Nhấp nháy nhanh dần
        float a = (float) (0.30 + 0.20 * Math.sin((elapsed - JUMP_HOVER_START_MS) / 40.0));

        Composite old = g2.getComposite();

        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, a))));
        g2.setColor(new Color(255, 170, 40));

        int rx = (int) Math.round(JUMP_AOE_RADIUS_X);
        int ry = (int) Math.round(JUMP_AOE_RADIUS_Y);

        g2.fillOval(
                (int) Math.round(groundX - rx),
                (int) Math.round(groundY - tileSize * 0.15 - ry),
                rx * 2,
                ry * 2
        );

        g2.setComposite(old);
    }

    // Vụ nổ năng lượng ở chỗ KingLion đáp xuống
    private void drawLightning(Graphics2D g2, long now) {

        if (!burstLoaded) {
            return;
        }

        int tileSize = GamePanel.TILE_SIZE;

        if (burstActive) {

            int index = (int) ((now - burstStart) / BURST_FRAME_MS);

            if (index >= 0 && index < burstFrames.length) {

                // Phóng sao cho vụ nổ phủ vừa vùng sát thương
                double scale = JUMP_AOE_RADIUS_X * 2 / BURST_BASE_WIDTH;

                drawBurstImage(
                        g2,
                        index,
                        burstX + tileSize / 2.0,
                        burstY + tileSize + GROUND_OFFSET,
                        scale
                );
            }
        }

    }

    @Override
    public void draw(Graphics2D g2) {

        // Không tải được sprite thì vẽ hình tròn mặc định để vẫn thấy quái
        if (!spritesLoaded) {
            super.draw(g2);
            return;
        }

        long now = System.currentTimeMillis();

        boolean drawBody = true;

        if (state == MonsterState.DEAD) {

            long elapsed = now - deathStartTime;

            if (elapsed >= deathAnimationDuration) {
                drawBody = false;
            } else {

                // Nằm yên rồi nhấp nháy ở giai đoạn cuối trước khi biến mất
                long blinkStart = deathAnimationDuration - BLINK_TIME_MS;

                if (elapsed >= blinkStart
                        && ((elapsed - blinkStart) / blinkInterval) % 2 != 0) {
                    drawBody = false;
                }
            }
        }

        // Cập nhật mốc thời gian nếu trạng thái vừa đổi (ví dụ vừa bị đánh chết)
        syncStateTime();

        // Vòng báo trước nằm dưới thân
        if (action == Action.JUMP) {
            drawJumpWarning(g2, now);
        }

        if (drawBody) {

            int[] frame = getCurrentFrame(now);

            int tileSize = GamePanel.TILE_SIZE;

            // Điểm neo ở chân KingLion
            double groundX = x + tileSize / 2.0;
            double groundY = y + tileSize + GROUND_OFFSET - currentLift(now);

            drawFrame(g2, frame, groundX, groundY);
        }

        // Sét vẽ sau cùng để nằm đè lên Player
        drawLightning(g2, now);
    }
}