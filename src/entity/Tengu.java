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
import java.util.Random;

import javax.imageio.ImageIO;

public class Tengu extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Tengu dùng MỘT sprite sheet 620x2848, đặt tại res/Monster/Tengu/tengu.png.
     * Các frame được cắt sát hình và xếp thành 29 dòng (đánh số từ 1):
     *
     *   dòng  1-4  : Intro / thức dậy (12 + 8 + 7 + 9 = 36 frame)
     *   dòng  5-6  : Idle (9 + 1 = 10)
     *   dòng  7-8  : Walk, dùng cho Chase (10 + 5 = 15)
     *   dòng  9-11 : Attack 1 - lao tới đấm, gây choáng (7 + 6 + 1 = 14)
     *   dòng 12-14 : Fly - bay lên rồi biến mất (6 + 6 + 6 = 18)
     *   dòng 15    : Fly - đáp xuống (6)
     *   18 ảnh sét : Explosion_1.png ... Explosion_5.png (sét đánh xuống chỗ Player trước khi đáp)
     *   dòng 16-17 : Attack 2 - đập xuống (6 + 6 = 12)
     *   dòng 18    : Roll - cuộn thành quả cầu (4)
     *   dòng 19    : Roll - lăn thẳng về phía Player (4, lặp lại)
     *   dòng 20-21 : Roll - duỗi ra, đứng dậy (7 + 5 = 12)
     *   dòng 22-23 : Gồng (7 + 3 = 10)
     *   dòng 24-26 : Dead (9 + 9 + 7 = 25)
     *   dòng 27-29 : Hurt (4 + 4 + 4 = 12)
     *
     * Sprite gốc quay sang TRÁI. Quay phải thì vẽ lật ngang lúc chạy.
     *
     * Vì các frame được cắt sát hình nên bảng ROWS bên dưới ghi sẵn, cho từng dòng:
     *   { y trên, y dưới, rồi mỗi frame ba số: x trái, x phải, cột giữa thân }
     * "y dưới" của dòng chính là mặt đất (bàn chân), cột giữa thân là điểm neo
     * đặt vào giữa ô của Tengu.
     */

    private static final String SPRITE_FOLDER = "Monster/Tengu";
    private static final String SHEET_FILE = "tengu.png";

    private static final int SHEET_MIN_WIDTH = 620;
    private static final int SHEET_MIN_HEIGHT = 2831;

    // Mỗi dòng: { y0, y1, (x0, x1, anchorX) x số frame }
    private static final int[][] ROWS = {
        /*  1 (12 frames) */ { 5, 44, 14, 40, 27, 48, 74, 52, 82, 108, 95, 116, 142, 126, 150, 180, 164, 188, 230, 208, 238, 291, 266, 294, 348, 324, 351, 407, 382, 410, 474, 440, 477, 545, 511, 548, 616, 581 },
        /*  2 (8 frames) */ { 46, 167, 6, 74, 40, 77, 145, 114, 148, 216, 184, 219, 287, 255, 290, 358, 327, 361, 447, 392, 450, 529, 481, 532, 611, 562 },
        /*  3 (7 frames) */ { 171, 292, 6, 90, 37, 93, 181, 124, 184, 274, 214, 277, 369, 307, 372, 457, 402, 460, 533, 490, 540, 605, 571 },
        /*  4 (9 frames) */ { 295, 385, 6, 71, 37, 74, 139, 105, 141, 202, 170, 206, 266, 235, 269, 331, 300, 335, 397, 367, 401, 465, 435, 471, 535, 505, 542, 606, 576 },
        /*  5 (9 frames) */ { 388, 475, 4, 69, 39, 72, 136, 106, 139, 203, 173, 206, 270, 238, 273, 338, 305, 341, 405, 373, 408, 471, 439, 474, 537, 505, 540, 605, 572 },
        /*  6 (1 frames) */ { 479, 566, 4, 69, 36 },
        /*  7 (10 frames) */ { 570, 655, 3, 52, 26, 55, 103, 77, 106, 156, 127, 159, 212, 182, 215, 273, 241, 276, 340, 307, 343, 410, 376, 413, 482, 447, 485, 550, 517, 554, 614, 582 },
        /*  8 (5 frames) */ { 662, 747, 2, 59, 28, 63, 116, 85, 120, 174, 144, 177, 228, 198, 232, 282, 252 },
        /*  9 (7 frames) */ { 754, 849, 5, 63, 33, 66, 135, 101, 138, 208, 173, 211, 281, 245, 284, 354, 318, 357, 432, 396, 435, 540, 473 },
        /* 10 (6 frames) */ { 853, 954, 4, 111, 55, 114, 204, 152, 207, 291, 240, 294, 387, 332, 390, 492, 436, 496, 592, 539 },
        /* 11 (1 frames) */ { 959, 1033, 6, 100, 46 },
        /* 12 (6 frames) */ { 1039, 1156, 8, 92, 43, 95, 192, 132, 195, 310, 245, 313, 401, 349, 404, 491, 440, 494, 589, 535 },
        /* 13 (6 frames) */ { 1160, 1299, 7, 89, 40, 93, 177, 128, 180, 278, 216, 281, 387, 321, 390, 481, 427, 490, 583, 527 },
        /* 14 (6 frames) */ { 1312, 1417, 8, 106, 45, 111, 215, 151, 220, 321, 257, 326, 408, 360, 412, 488, 445, 503, 592, 537 },
        /* 15 (6 frames) */ { 1429, 1513, 10, 105, 48, 109, 201, 146, 206, 285, 243, 294, 369, 330, 376, 441, 411, 449, 512, 483 },
        /* 16 (6 frames) */ { 1516, 1617, 14, 82, 46, 86, 163, 117, 172, 275, 205, 282, 377, 313, 391, 474, 421, 486, 575, 515 },
        /* 17 (6 frames) */ { 1620, 1707, 12, 106, 41, 112, 208, 141, 216, 307, 245, 312, 404, 343, 411, 488, 443, 497, 573, 531 },
        /* 18 (4 frames) */ { 1712, 1784, 12, 79, 42, 84, 140, 113, 145, 210, 192, 216, 283, 248 },
        /* 19 (4 frames) */ { 1787, 1859, 12, 79, 50, 84, 140, 111, 145, 210, 176, 217, 284, 253 },
        /* 20 (7 frames) */ { 1862, 1961, 3, 85, 42, 89, 171, 129, 174, 255, 215, 260, 343, 299, 348, 431, 387, 437, 520, 476, 529, 612, 568 },
        /* 21 (5 frames) */ { 1971, 2062, 6, 89, 45, 101, 183, 131, 192, 289, 229, 299, 376, 330, 385, 452, 417 },
        /* 22 (7 frames) */ { 2080, 2178, 10, 77, 45, 83, 142, 113, 146, 207, 177, 213, 291, 248, 298, 379, 335, 387, 469, 416, 479, 566, 508 },
        /* 23 (3 frames) */ { 2182, 2265, 7, 105, 45, 109, 186, 141, 191, 258, 223 },
        /* 24 (9 frames) */ { 2270, 2355, 3, 68, 39, 71, 134, 104, 137, 198, 169, 202, 261, 230, 268, 327, 293, 334, 394, 359, 398, 458, 423, 462, 522, 487, 528, 588, 559 },
        /* 25 (9 frames) */ { 2358, 2458, 11, 71, 42, 74, 134, 105, 137, 197, 168, 201, 261, 233, 265, 325, 298, 329, 390, 362, 393, 454, 426, 457, 518, 489, 521, 582, 554 },
        /* 26 (7 frames) */ { 2461, 2567, 14, 74, 46, 79, 140, 112, 146, 207, 177, 208, 272, 244, 273, 336, 308, 342, 399, 367, 408, 443, 422 },
        /* 27 (4 frames) */ { 2571, 2654, 4, 71, 37, 77, 143, 111, 147, 212, 180, 215, 280, 248 },
        /* 28 (4 frames) */ { 2658, 2740, 4, 65, 36, 73, 134, 104, 142, 204, 172, 211, 273, 240 },
        /* 29 (4 frames) */ { 2747, 2830, 2, 66, 36, 73, 135, 107, 142, 204, 176, 210, 269, 242 }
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

    private static final int[][] INTRO = frames(1, 2, 3, 4);
    private static final int[][] IDLE = frames(5, 6);
    private static final int[][] WALK = frames(7, 8);
    private static final int[][] ATTACK1 = frames(9, 10, 11);
    private static final int[][] FLY_UP = frames(12, 13, 14);
    private static final int[][] FLY_LAND = frames(15);
    private static final int[][] ATTACK2 = frames(16, 17);
    private static final int[][] ROLL_CURL = frames(18);
    private static final int[][] ROLL_SPIN = frames(19);
    private static final int[][] ROLL_UNROLL = frames(20, 21);
    private static final int[][] FLEX = frames(22, 23);
    private static final int[][] DEAD = frames(24, 25, 26);
    private static final int[][] HURT = frames(27, 28, 29);

    private BufferedImage sheet;
    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    // Intro: 36 frame chạy nhanh
    private static final long INTRO_FRAME_MS = 55;
    private static final long INTRO_TOTAL_MS = INTRO.length * INTRO_FRAME_MS;

    private static final long IDLE_FRAME_MS = 110;
    private static final long WALK_FRAME_MS = 60;

    // Attack 1: frame 0-5 lấy đà, 6-8 lao tới, frame 8 đấm trúng
    private static final long ATTACK1_FRAME_MS = 70;
    private static final long ATTACK1_DASH_START_MS = 6 * ATTACK1_FRAME_MS;
    private static final long ATTACK1_IMPACT_MS = 8 * ATTACK1_FRAME_MS;
    private static final long ATTACK1_TOTAL_MS = ATTACK1.length * ATTACK1_FRAME_MS;

    // Attack 2: frame 0-1 lấy đà, frame 2 đập xuống (vệt đỏ)
    private static final long ATTACK2_FRAME_MS = 90;
    private static final long ATTACK2_IMPACT_MS = 2 * ATTACK2_FRAME_MS;
    private static final long ATTACK2_TOTAL_MS = ATTACK2.length * ATTACK2_FRAME_MS;

    // Fly: bay lên (18 frame), biến mất một lúc, rồi đáp xuống (6 frame)
    private static final long FLY_FRAME_MS = 60;
    private static final long FLY_UP_TOTAL_MS = FLY_UP.length * FLY_FRAME_MS;
    private static final long FLY_HIDE_MS = 400;
    private static final long LAND_FRAME_MS = 70;
    private static final long LAND_DROP_MS = 3 * LAND_FRAME_MS;      // 3 frame đầu là lúc đang rơi
    private static final long LAND_IMPACT_MS = 3 * LAND_FRAME_MS;    // chạm đất ở frame 3
    private static final long LAND_TOTAL_MS = FLY_LAND.length * LAND_FRAME_MS;

    // Gồng: 10 frame
    private static final long FLEX_FRAME_MS = 100;
    private static final long FLEX_TOTAL_MS = FLEX.length * FLEX_FRAME_MS;

    // Lăn: cuộn lại, lăn thẳng về phía Player, duỗi ra
    private static final long ROLL_CURL_FRAME_MS = 80;
    private static final long ROLL_CURL_MS = ROLL_CURL.length * ROLL_CURL_FRAME_MS;
    private static final long ROLL_SPIN_FRAME_MS = 60;
    private static final long ROLL_UNROLL_FRAME_MS = 70;
    private static final long ROLL_UNROLL_MS = ROLL_UNROLL.length * ROLL_UNROLL_FRAME_MS;

    // Hurt: 12 frame x 50ms
    private static final long HURT_FRAME_MS = 50;

    // Chết: 25 frame, nằm yên thêm DEAD_HOLD_MS rồi nhấp nháy BLINK_TIME_MS trước khi biến mất
    private static final long DEAD_FRAME_MS = 100;
    private static final long DEAD_HOLD_MS = 500;
    private static final long BLINK_TIME_MS = 600;

    private MonsterState lastState = MonsterState.IDLE;
    private long stateStartTime = System.currentTimeMillis();

    // Tengu đang quay sang trái hay phải (sprite gốc quay sang TRÁI)
    private boolean facingLeft = true;

    // ==========================================
    // 3. KÍCH THƯỚC HIỂN THỊ VÀ TẦM ĐÁNH
    // ==========================================

    // Tengu cao khoảng 90 px sprite, phóng 1.5 lần cho cỡ boss (khoảng 130 px)
    private static final double DRAW_SCALE = 1.5;

    // Vẽ mượt hơn khi phóng không nguyên. Đặt false nếu muốn nét răng cưa kiểu pixel.
    private static final boolean SMOOTH_SCALING = true;

    private static final int GROUND_OFFSET = 0;

    // Bán kính tấn công: trong tầm này (và cùng hàng với Player) thì ra đòn
    private static final double ATTACK_REACH = GamePanel.TILE_SIZE * 2.2;

    // Attack 1: lao tới cách Player bao nhiêu ô, lao xa tối đa bao nhiêu, tầm trúng đấm
    private static final double DASH_STOP_GAP = 0.8;
    private static final double DASH_MAX = GamePanel.TILE_SIZE * 3;
    private static final double PUNCH_RANGE = GamePanel.TILE_SIZE * 1.6;
    private static final long STUN_DURATION_MS = 1200;

    // Attack 2: vùng đập là elip trên mặt đất, nằm phía trước Tengu
    private static final double SLAM_FORWARD = GamePanel.TILE_SIZE * 1.0;
    private static final double SLAM_RADIUS_X = GamePanel.TILE_SIZE * 2.0;
    private static final double SLAM_RADIUS_Y = GamePanel.TILE_SIZE * 0.7;
    private static final double SLAM_DAMAGE_MULT = 1.3;

    // Fly
    private static final double FLY_TRIGGER_RANGE = GamePanel.TILE_SIZE * 5;
    private static final long FLY_COOLDOWN_MS = 8000;
    private static final double FLY_LIFT_PX = 500;          // bay cao bao nhiêu pixel thì biến mất
    private static final double FLY_LIFT_START = 0.25;      // bắt đầu bay lên từ 25% animation
    private static final double LAND_RADIUS_X = GamePanel.TILE_SIZE * 2.2;
    private static final double LAND_RADIUS_Y = GamePanel.TILE_SIZE * 0.8;
    private static final double LAND_DAMAGE_MULT = 0.8;

    // Lăn thẳng theo đường nối Tengu và Player (điểm đích là chỗ Player đứng lúc bắt đầu lăn):
    // tốc độ (pixel mỗi mili giây), thời gian lăn tối thiểu, khoảng chạm Player (tâm tới tâm)
    // và sát thương so với sát thương gốc
    private static final double ROLL_SPEED = 0.45;
    private static final long ROLL_MIN_SPIN_MS = 450;
    private static final double ROLL_HIT_RADIUS = GamePanel.TILE_SIZE * 1.2;
    private static final double ROLL_DAMAGE_MULT = 1.0;

    // Hồi chiêu / nhịp chiêu
    private static final long ACTION_GAP_MS = 600;
    private static final long HURT_COOLDOWN_MS = 4000;      // Hurt chỉ chen vào tối đa 4 giây một lần

    // ==========================================
    // 3B. SÉT ĐÁNH (TRƯỚC KHI ĐÁP XUỐNG)
    // ==========================================

    /*
     * 18 ảnh sét, đặt trong res/Monster/Tengu/Lightning/ (hoặc thẳng trong res/Monster/Tengu/).
     * Thứ tự phát (chạy nhanh):
     *   sét từ trên giáng xuống (Explosion_1, Explosion_2, Explosion_1_1..1_3)
     *   -> sét dày đánh xuống (Explosion_2_1..2_6)
     *   -> nổ ở mặt đất, mảnh dần (Explosion_3, 4, 5)
     *   -> tia nổ tản ra (Explosion_3_1..3_4)
     */
    private static final String[] LIGHTNING_FILES = {
            "Explosion_1.png", "Explosion_2.png",
            "Explosion_1_1.png", "Explosion_1_2.png", "Explosion_1_3.png",
            "Explosion_2_1.png", "Explosion_2_2.png", "Explosion_2_3.png",
            "Explosion_2_4.png", "Explosion_2_5.png", "Explosion_2_6.png",
            "Explosion_3.png", "Explosion_4.png", "Explosion_5.png",
            "Explosion_3_1.png", "Explosion_3_2.png", "Explosion_3_3.png", "Explosion_3_4.png"
    };

    // Mỗi frame: { cột chạm đất, dòng mặt đất } tính trong ảnh. Đặt điểm này vào
    // chân Player nên tia sét luôn đánh đúng chỗ dù mỗi frame uốn một kiểu.
    private static final int[][] LIGHTNING_ANCHORS = {
            { 65, 600 }, { 65, 600 },
            { 67, 600 }, { 65, 600 }, { 63, 600 },
            { 54, 600 }, { 55, 600 }, { 56, 600 },
            { 56, 600 }, { 55, 600 }, { 57, 600 },
            { 62, 600 }, { 63, 600 }, { 66, 600 },
            { 79, 81 }, { 75, 85 }, { 75, 80 }, { 82, 78 }
    };

    private static final double LIGHTNING_SCALE = 1.0;

    // Báo trước: vòng sáng hiện ở chỗ sẽ bị đánh (đặt 0 để tắt). Sau đó sét giáng xuống.
    private static final long LIGHTNING_WARNING_MS = 350;

    // Mỗi frame sét (chạy nhanh): 18 frame x 45ms
    private static final long LIGHTNING_FRAME_MS = 45;

    // Sét chạm Player ở frame này (frame sét dày đầu tiên, Explosion_2_1)
    private static final int LIGHTNING_HIT_INDEX = 5;

    // Vùng trúng sét quanh điểm khóa (lệch ngang / dọc tối đa), choáng và sát thương
    private static final double LIGHTNING_RADIUS_X = GamePanel.TILE_SIZE * 1.0;
    private static final double LIGHTNING_RADIUS_Y = GamePanel.TILE_SIZE * 0.8;
    private static final long LIGHTNING_STUN_MS = 1500;
    private static final double LIGHTNING_DAMAGE_MULT = 0.6;

    // ==========================================
    // 4. BUFF / DEBUFF
    // ==========================================

    // Cứ ATTACKS_PER_FLEX đòn (Attack 1 / Attack 2) thì gồng một lần, rồi lăn ngay sau đó
    private static final int ATTACKS_PER_FLEX = 3;

    // Đang gồng: nhận thêm 5% sát thương
    private static final double FLEX_DAMAGE_TAKEN_MULT = 1.05;

    // Đòn kế tiếp sau khi gồng (chính là đòn lăn) gây thêm 10% sát thương
    private static final double NEXT_ATTACK_DAMAGE_MULT = 1.10;

    // Đang lăn: giảm 5% sát thương nhận vào
    private static final double ROLL_DAMAGE_TAKEN_MULT = 0.95;

    // ==========================================
    // 5. TRẠNG THÁI HÀNH ĐỘNG CỦA BOSS
    // ==========================================

    // Monster.state chỉ dùng IDLE (ngủ) / CHASE / HURT / DEAD; các chiêu do Tengu tự quản lý.
    // Khi đang làm một chiêu, Tengu đứng yên tại chỗ (trừ lúc lao, lăn, bay) và không bị ngắt.
    private enum Action { NONE, INTRO, ATTACK1, ATTACK2, FLY_UP, FLY_HIDE, LIGHTNING, FLY_LAND, FLEX, ROLL }

    private Action action = Action.NONE;
    private long actionStart = 0;
    private boolean actionDone = false;

    private final Random random = new Random();

    private boolean introDone = false;
    private boolean moving = false;

    private long lastActionEnd = 0;
    private long lastFlyTime = System.currentTimeMillis();
    private long lastHurtTime = 0;

    private int attackCount = 0;
    private boolean flexPending = false;

    // Fly theo mất máu: mỗi 10% máu mất đi thì xếp một lần bay vào hàng chờ
    private int flyStage = 0;
    private int flyQueued = 0;

    // Đáp xuống đã chạm đất chưa (trước đó Tengu không nhận sát thương)
    private boolean landed = false;

    // Attack 1
    private boolean dashPrepared = false;
    private int dashStartX = 0;
    private double dashDx = 0;

    // Lăn: điểm xuất phát, điểm đích (chỗ Player đứng lúc bắt đầu lăn), thời điểm lăn xong
    private int rollStartX = 0;
    private int rollStartY = 0;
    private int rollTargetX = 0;
    private int rollTargetY = 0;
    private long rollTravelMs = 0;
    private long rollSpinEnd = Long.MAX_VALUE;   // tính từ lúc bắt đầu chiêu
    private boolean rollStarted = false;
    private boolean rollHit = false;

    // Sét: điểm bị khóa (vị trí Player lúc sét bắt đầu)
    private int strikeX = 0;
    private int strikeY = 0;

    private BufferedImage[] lightningFrames;
    private boolean lightningLoaded = false;

    private boolean stunWarned = false;

    // ==========================================
    // 6. CONSTRUCTOR
    // ==========================================

    public Tengu(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 1, 3000, 35);
    }

    public Tengu(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int speed,
            int maxHp,
            int damage
    ) {
        super(gp, player, x, y, speed, maxHp, damage);

        this.hurtDuration = HURT.length * HURT_FRAME_MS;
        this.deathAnimationDuration =
                DEAD.length * DEAD_FRAME_MS + DEAD_HOLD_MS + BLINK_TIME_MS;

        loadTenguSprites();
    }

    // ==========================================
    // 7. TẢI SPRITE
    // ==========================================

    private void loadTenguSprites() {

        try {

            BufferedImage image;

            try (InputStream stream = openImage(SHEET_FILE)) {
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

            System.out.println("Tengu sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite Tengu: " + e.getMessage());
        }

        loadLightning();
    }

    // Tải 18 ảnh sét. Thiếu ảnh thì Tengu vẫn chạy bình thường (sét vẫn gây sát thương
    // và choáng, chỉ là không hiện hình).
    private void loadLightning() {

        try {

            BufferedImage[] list = new BufferedImage[LIGHTNING_FILES.length];

            for (int i = 0; i < list.length; i++) {

                try (InputStream stream = openLightningImage(LIGHTNING_FILES[i])) {
                    list[i] = ImageIO.read(stream);
                }

                if (list[i] == null) {
                    throw new IOException(LIGHTNING_FILES[i] + " không phải ảnh hợp lệ");
                }
            }

            lightningFrames = list;
            lightningLoaded = true;

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite sét của Tengu: " + e.getMessage());
        }
    }

    // Tìm ảnh sét trong thư mục Lightning, không có thì tìm ngay trong thư mục Tengu
    private InputStream openLightningImage(String fileName) throws IOException {

        String[] folders = { SPRITE_FOLDER + "/Lightning", SPRITE_FOLDER };

        for (String folder : folders) {

            InputStream stream = getClass().getResourceAsStream("/" + folder + "/" + fileName);

            if (stream != null) {
                return stream;
            }

            Path path = Path.of("res", folder.split("/")).resolve(fileName);

            if (Files.isRegularFile(path)) {
                return Files.newInputStream(path);
            }
        }

        throw new IOException(
                "Không tìm thấy " + fileName + " trong res/Monster/Tengu/Lightning hoặc res/Monster/Tengu"
        );
    }

    private InputStream openImage(String fileName) throws IOException {

        InputStream stream =
                getClass().getResourceAsStream("/" + SPRITE_FOLDER + "/" + fileName);

        if (stream != null) {
            return stream;
        }

        Path path = Path.of("res", "Monster", "Tengu", fileName);

        if (Files.isRegularFile(path)) {
            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName + " tại " + path.toAbsolutePath()
        );
    }

    // ==========================================
    // 8. TIỆN ÍCH
    // ==========================================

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
                        "Player chưa có hàm  public void stun(long durationMs)  nên Attack 1 chưa gây choáng."
                );
            }
        }
    }

    // ==========================================
    // 9. BẮT ĐẦU / KẾT THÚC HÀNH ĐỘNG
    // ==========================================

    private void startAction(Action next, long now) {

        action = next;
        actionStart = now;
        actionDone = false;

        switch (next) {

            case ATTACK1:
                dashPrepared = false;
                updateFacingDirection();
                updateSide();
                break;

            case ATTACK2:
                updateFacingDirection();
                updateSide();
                break;

            case FLY_UP:
                lastFlyTime = now;
                landed = false;
                break;

            case ROLL:
                rollStarted = false;
                rollHit = false;
                rollSpinEnd = Long.MAX_VALUE;
                break;

            default:
                break;
        }
    }

    private void endAction(long now) {

        Action previous = action;

        action = Action.NONE;
        actionDone = false;
        lastActionEnd = now;

        // Quay lại đuổi Player; animation idle/walk bắt đầu lại từ đầu
        state = MonsterState.CHASE;
        lastState = MonsterState.CHASE;
        stateStartTime = now;

        // Đếm đòn đánh: đủ 3 đòn thì gồng, rồi lăn ngay sau đó
        if (previous == Action.ATTACK1 || previous == Action.ATTACK2) {

            attackCount++;

            if (attackCount >= ATTACKS_PER_FLEX) {
                attackCount = 0;
                flexPending = true;
            }
        }
    }

    // Chọn chiêu khi đang đuổi Player và không bận gì
    private void chooseAction(long now, double dist) {

        // Đủ 3 đòn: gồng (xong tự động chuyển sang lăn)
        if (flexPending) {
            flexPending = false;
            startAction(Action.FLEX, now);
            return;
        }

        // Mỗi lần mất 10% máu: bay
        if (flyQueued > 0) {
            flyQueued--;
            startAction(Action.FLY_UP, now);
            return;
        }

        // Player chạy ra xa khỏi bán kính tấn công: bay tới chỗ Player
        if (dist > FLY_TRIGGER_RANGE && now - lastFlyTime >= FLY_COOLDOWN_MS) {
            startAction(Action.FLY_UP, now);
            return;
        }

        if (now - lastActionEnd < ACTION_GAP_MS) {
            return;
        }

        // Trong tầm đánh và đã cùng hàng với Player: Attack 1 hoặc Attack 2 ngẫu nhiên
        if (dist <= ATTACK_REACH && isFeetAligned(ALIGN_ENTER_TOLERANCE)) {

            startAction(random.nextBoolean() ? Action.ATTACK1 : Action.ATTACK2, now);
        }
    }

    // ==========================================
    // 10. CẬP NHẬT TỪNG HÀNH ĐỘNG
    // ==========================================

    private void updateAction(long now) {

        long elapsed = now - actionStart;

        switch (action) {

            case INTRO:
                updateFacingDirection();
                updateSide();

                if (elapsed >= INTRO_TOTAL_MS) {
                    introDone = true;
                    endAction(now);
                }
                break;

            case ATTACK1:
                updateAttack1(now, elapsed);
                break;

            case ATTACK2:
                updateAttack2(now, elapsed);
                break;

            case FLY_UP:
                // Hết animation bay lên thì biến mất một lúc
                if (elapsed >= FLY_UP_TOTAL_MS) {
                    action = Action.FLY_HIDE;
                    actionStart = now;
                    actionDone = false;
                }
                break;

            case FLY_HIDE:
                if (elapsed >= FLY_HIDE_MS) {
                    startLightning(now);
                }
                break;

            case LIGHTNING:
                updateLightning(now, elapsed);
                break;

            case FLY_LAND:
                updateLanding(now, elapsed);
                break;

            case FLEX:
                if (elapsed >= FLEX_TOTAL_MS) {
                    // Gồng xong: lăn ngay (đòn kế tiếp, mạnh thêm 10%)
                    startAction(Action.ROLL, now);
                }
                break;

            case ROLL:
                updateRoll(now, elapsed);
                break;

            case NONE:
            default:
                break;
        }
    }

    // ----- Attack 1: lao tới đấm, gây choáng -----

    private void updateAttack1(long now, long elapsed) {

        // Bắt đầu lao: tính quãng đường tới chỗ cách Player một khoảng nhỏ
        if (!dashPrepared && elapsed >= ATTACK1_DASH_START_MS) {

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

            double p = (double) (elapsed - ATTACK1_DASH_START_MS)
                    / (ATTACK1_IMPACT_MS - ATTACK1_DASH_START_MS);

            p = Math.max(0, Math.min(1, p));

            // Lao nhanh rồi chậm lại
            double eased = 1 - (1 - p) * (1 - p);

            x = (int) Math.round(dashStartX + dashDx * eased);
        }

        // Frame đấm trúng
        if (!actionDone && elapsed >= ATTACK1_IMPACT_MS) {

            actionDone = true;

            double dx = Math.abs(playerCenterX() - bodyCenterX());

            if (dx <= PUNCH_RANGE && isFeetAligned(ALIGN_LEAVE_TOLERANCE)) {
                getPlayer().takeDamage(getCurrentAttackDamage());
                stunPlayer(STUN_DURATION_MS);
            }
        }

        if (elapsed >= ATTACK1_TOTAL_MS) {
            endAction(now);
        }
    }

    // ----- Attack 2: đập xuống -----

    private void updateAttack2(long now, long elapsed) {

        if (!actionDone && elapsed >= ATTACK2_IMPACT_MS) {

            actionDone = true;

            // Vùng đập là elip trên mặt đất, nằm phía trước Tengu. Player phải cùng hàng
            // (đáy model gần đáy Tengu) mới trúng.
            double centerX = bodyCenterX() + forward() * SLAM_FORWARD;

            double nx = (playerCenterX() - centerX) / SLAM_RADIUS_X;
            double ny = getFeetDy() / SLAM_RADIUS_Y;

            if (nx * nx + ny * ny <= 1.0) {

                int damage = (int) Math.round(getCurrentAttackDamage() * SLAM_DAMAGE_MULT);
                getPlayer().takeDamage(damage);
            }
        }

        if (elapsed >= ATTACK2_TOTAL_MS) {
            endAction(now);
        }
    }

    // ----- Fly: sét đánh xuống chỗ Player, rồi Tengu đáp xuống -----

    private void startLightning(long now) {

        action = Action.LIGHTNING;
        actionStart = now;
        actionDone = false;

        // Khóa vị trí Player lúc này: sét sẽ đánh đúng chỗ đó
        strikeX = (int) Math.round(getPlayer().getX());
        strikeY = (int) Math.round(getPlayer().getY());
    }

    private void updateLightning(long now, long elapsed) {

        long bolt = elapsed - LIGHTNING_WARNING_MS;
        int index = (bolt < 0) ? -1 : (int) (bolt / LIGHTNING_FRAME_MS);

        // Sét chạm đất: Player còn ở trong vùng thì bị trừ máu và choáng
        if (!actionDone && index >= LIGHTNING_HIT_INDEX) {

            actionDone = true;

            double dx = Math.abs(getPlayer().getX() - strikeX);
            double dy = Math.abs(getPlayer().getY() - strikeY);

            if (dx <= LIGHTNING_RADIUS_X && dy <= LIGHTNING_RADIUS_Y) {

                int damage = (int) Math.round(getCurrentAttackDamage() * LIGHTNING_DAMAGE_MULT);

                getPlayer().takeDamage(Math.max(1, damage));
                stunPlayer(LIGHTNING_STUN_MS);
            }
        }

        // Sét tan hết: Tengu đáp xuống
        if (index >= LIGHTNING_FILES.length) {
            startLanding(now);
        }
    }

    // ----- Fly: đáp xuống ngay chỗ Player -----

    private void startLanding(long now) {

        action = Action.FLY_LAND;
        actionStart = now;
        actionDone = false;
        landed = false;

        // Hạ cánh ngay vị trí Player đang đứng lúc này
        x = (int) Math.round(getPlayer().getX());
        y = (int) Math.round(getPlayer().getY());

        updateFacingDirection();
        updateSide();
    }

    private void updateLanding(long now, long elapsed) {

        // Chạm đất: gây sát thương quanh chỗ đáp (Player có vài frame để né)
        if (!actionDone && elapsed >= LAND_IMPACT_MS) {

            actionDone = true;
            landed = true;

            double nx = (playerCenterX() - bodyCenterX()) / LAND_RADIUS_X;
            double ny = getFeetDy() / LAND_RADIUS_Y;

            if (nx * nx + ny * ny <= 1.0) {

                int damage = (int) Math.round(getCurrentAttackDamage() * LAND_DAMAGE_MULT);
                getPlayer().takeDamage(damage);
            }
        }

        if (elapsed >= LAND_TOTAL_MS) {
            endAction(now);
        }
    }

    // ----- Lăn thẳng theo đường nối Tengu và Player -----

    private void updateRoll(long now, long elapsed) {

        // Đang cuộn lại: chưa lăn
        if (elapsed < ROLL_CURL_MS) {
            return;
        }

        // Bắt đầu lăn: khóa điểm đích là chỗ Player đang đứng, lăn thẳng tới đó
        if (!rollStarted) {

            rollStarted = true;

            rollStartX = x;
            rollStartY = y;
            rollTargetX = (int) Math.round(getPlayer().getX());
            rollTargetY = (int) Math.round(getPlayer().getY());

            double pathLength = Math.hypot(rollTargetX - rollStartX, rollTargetY - rollStartY);

            rollTravelMs = (long) Math.ceil(pathLength / ROLL_SPEED);

            // Lăn tối thiểu ROLL_MIN_SPIN_MS để kịp thấy animation (khi Player rất gần)
            rollSpinEnd = ROLL_CURL_MS + Math.max(rollTravelMs, ROLL_MIN_SPIN_MS);

            updateFacingDirection();
            updateSide();
        }

        if (elapsed < rollSpinEnd) {

            long spin = elapsed - ROLL_CURL_MS;

            // Đi dọc đường thẳng từ điểm xuất phát tới điểm đích
            double p = (rollTravelMs <= 0) ? 1.0 : Math.min(1.0, spin / (double) rollTravelMs);

            x = (int) Math.round(rollStartX + (rollTargetX - rollStartX) * p);
            y = (int) Math.round(rollStartY + (rollTargetY - rollStartY) * p);

            // Chạm Player: gây sát thương một lần rồi dừng lăn
            double dx = playerCenterX() - bodyCenterX();
            double dy = playerCenterY() - (y + GamePanel.TILE_SIZE / 2.0);

            if (!rollHit && Math.sqrt(dx * dx + dy * dy) <= ROLL_HIT_RADIUS) {

                rollHit = true;

                int damage = (int) Math.round(
                        getCurrentAttackDamage() * ROLL_DAMAGE_MULT * NEXT_ATTACK_DAMAGE_MULT
                );

                getPlayer().takeDamage(Math.max(1, damage));

                // Dừng lăn tại chỗ, chuyển sang duỗi ra
                rollSpinEnd = elapsed;
            }

        } else if (!rollHit) {

            // Lăn hết quỹ đạo mà chưa chạm Player: dừng đúng ở điểm đích
            x = rollTargetX;
            y = rollTargetY;
        }

        // Duỗi ra xong thì kết thúc
        if (elapsed >= rollSpinEnd + ROLL_UNROLL_MS) {
            endAction(now);
        }
    }

    // ==========================================
    // 11. NHẬN SÁT THƯƠNG
    // ==========================================

    // Không nhận sát thương khi chưa thức dậy, đang bay lên, đang biến mất,
    // và trong lúc đang rơi xuống (cho tới khi chạm đất)
    private boolean isUntargetable() {

        if (!introDone) {
            return true;
        }

        switch (action) {

            case FLY_UP:
            case FLY_HIDE:
            case LIGHTNING:
                return true;

            case FLY_LAND:
                return !landed;

            default:
                return false;
        }
    }

    @Override
    public void takeDamage(int damage) {

        if (damage <= 0 || hp <= 0 || isUntargetable()) {
            return;
        }

        // Đang gồng: nhận thêm 5%. Đang lăn: giảm 5%
        if (action == Action.FLEX) {
            damage = (int) Math.round(damage * FLEX_DAMAGE_TAKEN_MULT);
        } else if (action == Action.ROLL) {
            damage = (int) Math.round(damage * ROLL_DAMAGE_TAKEN_MULT);
        }

        damage = Math.max(1, damage);

        hp -= damage;

        long now = System.currentTimeMillis();

        if (hp <= 0) {

            hp = 0;
            state = MonsterState.DEAD;
            deathStartTime = now;

            action = Action.NONE;

            return;
        }

        // Mỗi lần mất thêm 10% máu tối đa thì xếp một lần bay vào hàng chờ
        int stage = (int) ((getMaxHp() - hp) * 10L / getMaxHp());

        if (stage > flyStage) {
            flyQueued += stage - flyStage;
            flyStage = stage;
        }

        // Hurt chỉ chen vào khi đang rảnh và cách lần Hurt trước đủ lâu (tránh bị khóa cứng)
        if (action == Action.NONE
                && state != MonsterState.HURT
                && now - lastHurtTime >= HURT_COOLDOWN_MS) {

            state = MonsterState.HURT;
            hurtStartTime = now;
            lastHurtTime = now;
        }
    }

    // ==========================================
    // 12. UPDATE
    // ==========================================

    @Override
    public void update() {

        if (state == MonsterState.DEAD || hp <= 0) {
            return;
        }

        long now = System.currentTimeMillis();

        int oldX = x;
        int oldY = y;

        // Đang làm một chiêu: không bị ngắt
        if (action != Action.NONE) {

            updateAction(now);
            moving = false;

            return;
        }

        // Bị đánh: Monster lo phần choáng rồi chuyển lại CHASE
        if (state == MonsterState.HURT) {

            super.update();
            updateSide();
            syncStateTime();
            moving = false;

            return;
        }

        // Chưa thức dậy: chờ Player lại gần, rồi chạy intro
        if (!introDone) {

            super.update();

            if (state == MonsterState.CHASE) {
                startAction(Action.INTRO, now);
            }

            return;
        }

        double dist = distanceToPlayer();

        chooseAction(now, dist);

        if (action != Action.NONE) {
            return;
        }

        // Tới sát Player thì đứng lại; chưa cùng hàng thì đi dọc cho đáy hai model ngang nhau
        if (state == MonsterState.CHASE && dist <= ATTACK_REACH * 0.85) {

            updateFacingDirection();

            if (!isFeetAligned(ALIGN_ENTER_TOLERANCE)) {
                moveVerticallyToAlign();
            }

        } else {
            // Đuổi theo Player (nhanh hơn tốc độ cơ bản) nằm trong Monster
            super.update();
        }

        updateSide();
        syncStateTime();

        moving = (x != oldX || y != oldY);
    }

    // ==========================================
    // 13. VÙNG TẤN CÔNG
    // ==========================================

    // Tengu tự quyết định khi nào đánh, nên không cho Monster chuyển sang ATTACK
    @Override
    protected boolean isPlayerInAttackRange() {
        return false;
    }

    // ==========================================
    // 14. CHỌN FRAME HIỆN TẠI
    // ==========================================

    // Trả về null khi Tengu đang biến mất (không vẽ)
    private int[] getCurrentFrame(long now) {

        if (state == MonsterState.DEAD) {
            return clampFrame(DEAD, (now - deathStartTime) / DEAD_FRAME_MS);
        }

        long elapsed = now - actionStart;

        switch (action) {

            case INTRO:
                return clampFrame(INTRO, elapsed / INTRO_FRAME_MS);

            case ATTACK1:
                return clampFrame(ATTACK1, elapsed / ATTACK1_FRAME_MS);

            case ATTACK2:
                return clampFrame(ATTACK2, elapsed / ATTACK2_FRAME_MS);

            case FLY_UP:
                return clampFrame(FLY_UP, elapsed / FLY_FRAME_MS);

            case FLY_HIDE:
            case LIGHTNING:
                return null;

            case FLY_LAND:
                return clampFrame(FLY_LAND, elapsed / LAND_FRAME_MS);

            case FLEX:
                return clampFrame(FLEX, elapsed / FLEX_FRAME_MS);

            case ROLL: {

                if (elapsed < ROLL_CURL_MS) {
                    return clampFrame(ROLL_CURL, elapsed / ROLL_CURL_FRAME_MS);
                }

                // Đang lăn (rollSpinEnd được đặt khi bắt đầu lăn, hoặc khi chạm Player)
                if (elapsed < rollSpinEnd) {
                    return loopFrame(ROLL_SPIN, (elapsed - ROLL_CURL_MS) / ROLL_SPIN_FRAME_MS);
                }

                return clampFrame(ROLL_UNROLL, (elapsed - rollSpinEnd) / ROLL_UNROLL_FRAME_MS);
            }

            case NONE:
            default:
                break;
        }

        if (state == MonsterState.HURT) {

            long hurtElapsed = now - hurtStartTime;

            return clampFrame(HURT, hurtElapsed * HURT.length / hurtDuration);
        }

        // Chưa thức dậy: nằm im ở frame đầu của intro
        if (!introDone) {
            return INTRO[0];
        }

        long idleElapsed = now - stateStartTime;

        // Chase dùng animation Walk, đứng chờ thì Idle
        if (state == MonsterState.CHASE && moving) {
            return loopFrame(WALK, idleElapsed / WALK_FRAME_MS);
        }

        return loopFrame(IDLE, idleElapsed / IDLE_FRAME_MS);
    }

    // Độ cao Tengu đang bay so với mặt đất (pixel)
    private double currentLift(long now) {

        long elapsed = now - actionStart;

        if (action == Action.FLY_UP) {

            double p = Math.min(1.0, elapsed / (double) FLY_UP_TOTAL_MS);
            double t = Math.max(0.0, (p - FLY_LIFT_START) / (1 - FLY_LIFT_START));

            // Càng lên càng nhanh
            return FLY_LIFT_PX * t * t;
        }

        if (action == Action.FLY_LAND) {

            double t = Math.min(1.0, elapsed / (double) LAND_DROP_MS);

            // Rơi nhanh dần xuống đất
            return FLY_LIFT_PX * (1 - t) * (1 - t);
        }

        return 0;
    }

    // Mờ dần khi bay lên (biến mất), hiện dần khi rơi xuống
    private float currentAlpha(long now) {

        long elapsed = now - actionStart;

        if (action == Action.FLY_UP) {

            double p = Math.min(1.0, elapsed / (double) FLY_UP_TOTAL_MS);

            return (float) (p < 0.7 ? 1.0 : 1.0 - (p - 0.7) / 0.3);
        }

        if (action == Action.FLY_LAND) {
            return (float) Math.min(1.0, 0.3 + elapsed / 150.0);
        }

        return 1f;
    }

    // ==========================================
    // 15. DRAW
    // ==========================================

    // Vẽ một frame cắt từ sheet: cột giữa thân đặt tại groundX, bàn chân tại groundY.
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

    // Sét đánh xuống chỗ Player: trước hết là vòng sáng báo trước, rồi tới các frame sét
    private void drawLightning(Graphics2D g2, long now) {

        long elapsed = now - actionStart;

        int tileSize = GamePanel.TILE_SIZE;

        // Điểm sét chạm đất = chân Player (lúc bị khóa)
        double groundX = strikeX + tileSize / 2.0;
        double groundY = strikeY + tileSize + GROUND_OFFSET;

        // Báo trước: vòng sáng nhấp nháy trên mặt đất
        if (elapsed < LIGHTNING_WARNING_MS) {

            float a = (float) (0.30 + 0.20 * Math.sin(elapsed / 45.0));

            Composite old = g2.getComposite();

            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, a))));
            g2.setColor(new Color(90, 210, 255));

            int rx = (int) Math.round(LIGHTNING_RADIUS_X);
            int ry = (int) Math.round(LIGHTNING_RADIUS_Y);

            g2.fillOval(
                    (int) Math.round(groundX - rx),
                    (int) Math.round(groundY - tileSize * 0.15 - ry),
                    rx * 2,
                    ry * 2
            );

            g2.setComposite(old);

            return;
        }

        if (!lightningLoaded) {
            return;
        }

        int index = (int) ((elapsed - LIGHTNING_WARNING_MS) / LIGHTNING_FRAME_MS);

        if (index < 0 || index >= lightningFrames.length) {
            return;
        }

        BufferedImage image = lightningFrames[index];
        int[] anchor = LIGHTNING_ANCHORS[index];

        int drawX = (int) Math.round(groundX - anchor[0] * LIGHTNING_SCALE);
        int drawY = (int) Math.round(groundY - anchor[1] * LIGHTNING_SCALE);

        int w = (int) Math.round(image.getWidth() * LIGHTNING_SCALE);
        int h = (int) Math.round(image.getHeight() * LIGHTNING_SCALE);

        g2.drawImage(image, drawX, drawY, w, h, null);
    }

    @Override
    public void draw(Graphics2D g2) {

        // Không tải được sprite thì vẽ hình tròn mặc định để vẫn thấy quái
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

            // Nằm yên rồi nhấp nháy ở giai đoạn cuối trước khi biến mất
            long blinkStart = deathAnimationDuration - BLINK_TIME_MS;

            if (elapsed >= blinkStart
                    && ((elapsed - blinkStart) / blinkInterval) % 2 != 0) {
                return;
            }
        }

        // Cập nhật mốc thời gian nếu trạng thái vừa đổi (ví dụ vừa bị đánh chết)
        syncStateTime();

        int[] frame = getCurrentFrame(now);

        // frame == null: Tengu đang biến mất (giữa lúc bay lên và sét), không vẽ thân
        if (frame != null) {

            int tileSize = GamePanel.TILE_SIZE;

            // Điểm neo ở chân Tengu
            double groundX = x + tileSize / 2.0;
            double groundY = y + tileSize + GROUND_OFFSET - currentLift(now);

            float alpha = currentAlpha(now);

            Composite oldComposite = g2.getComposite();

            if (alpha < 1f) {
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, alpha)));
            }

            drawFrame(g2, frame, groundX, groundY);

            g2.setComposite(oldComposite);
        }

        // Sét vẽ sau cùng để nằm đè lên Player
        if (action == Action.LIGHTNING) {
            drawLightning(g2, now);
        }
    }
}