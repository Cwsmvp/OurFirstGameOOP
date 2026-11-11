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
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.imageio.ImageIO;

/**
 * ValentineTest - BẢN SAO ĐỂ TEST GIAI ĐOẠN 2.
 * Giống Valentine, nhưng sau TEST_ATTACKS_BEFORE_PHASE2 đòn (đâm hoặc húc)
 * ở giai đoạn 1 là tự chuyển sang giai đoạn 2, không cần đánh xuống 50% HP.
 *
 * Valentine - Boss 2 giai đoạn.
 *
 * GIAI ĐOẠN 1 (trên ngựa)
 *  - Miễn nhiễm mọi hiệu ứng xấu (choáng, làm chậm, khựng khi trúng đòn...).
 *  - Attack_1  : đâm giáo.
 *  - Đòn húc   : lao thẳng về phía Player theo đường nối hai tọa độ,
 *                gây choáng + đẩy lùi cùng đường thẳng đó, để lại ảo ảnh.
 *
 * CHUYỂN GIAI ĐOẠN (HP < 50%)
 *  - Ngựa bị hạ gục -> Transition -> Idle_2 (bất tử, khóa Player một lúc).
 *
 * GIAI ĐOẠN 2 (đi bộ)
 *  - Tốc độ -25%, nhận 70% sát thương, ra đòn nhanh +20%,
 *    sát thương +10% (Monster đã tự cộng khi HP < 50%).
 *  - Attack_2  : đâm giáo.
 *  - Đòn nện   : choáng + xung kích diện rộng, rồi giơ khiên bất tử một lúc.
 *  - Chu kỳ    : 2 lần đâm -> 1 lần nện -> giơ khiên.
 */
public class ValentineTest extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    private static final String SPRITE_FOLDER = "Monster/Valentine";
    private static final String SHEET_FILE = "Valentine.png";

    private static final String[] SHOCK_FILES = {
        "Explosion_8.png", "Explosion_9.png", "Explosion_10.png"
    };

    // Sprite sheet gốc 660 x 5068
    private static final int SHEET_MIN_WIDTH = 600;
    private static final int SHEET_MIN_HEIGHT = 5020;

    /*
     * Mỗi dòng (đánh số theo thứ tự bạn đưa, 1 -> 44):
     * { y0, y1, (x0, x1, anchorX) của từng frame }
     *
     * anchorX = tâm giáp xanh của hiệp sĩ, nên khi xuống ngựa
     * hiệp sĩ vẫn đứng yên đúng chỗ.
     */

    private static final int[][] ROWS = {

        // Dòng 1: 7 frame
        {89, 214,
            45, 111, 89,
            125, 191, 169,
            203, 272, 249,
            282, 352, 327,
            362, 430, 406,
            443, 510, 487,
            525, 590, 567
        },

        // Dòng 2: 6 frame
        {224, 340,
            43, 119, 89,
            124, 209, 170,
            213, 302, 259,
            305, 391, 351,
            394, 478, 439,
            481, 562, 526
        },

        // Dòng 3: 4 frame
        {351, 468,
            44, 122, 90,
            129, 203, 175,
            220, 288, 265,
            309, 382, 356
        },

        // Dòng 4: 4 frame
        {479, 598,
            47, 113, 93,
            128, 196, 175,
            213, 282, 259,
            292, 358, 333
        },

        // Dòng 5: 6 frame
        {609, 727,
            50, 121, 98,
            124, 199, 178,
            203, 298, 263,
            302, 405, 372,
            409, 514, 480,
            516, 621, 586
        },

        // Dòng 6: 5 frame
        {734, 841,
            37, 142, 108,
            151, 256, 222,
            266, 371, 337,
            379, 484, 451,
            494, 599, 566
        },

        // Dòng 7: 3 frame
        {849, 956,
            38, 200, 151,
            204, 367, 328,
            371, 508, 468
        },

        // Dòng 8: 3 frame
        {965, 1087,
            39, 172, 135,
            179, 296, 267,
            315, 382, 359
        },

        // Dòng 9: 4 frame
        {1095, 1185,
            36, 162, 130,
            166, 301, 259,
            304, 442, 396,
            445, 579, 536
        },

        // Dòng 10: 4 frame
        {1194, 1283,
            38, 170, 129,
            174, 303, 265,
            308, 433, 399,
            443, 563, 533
        },

        // Dòng 11: 2 frame
        {1294, 1386,
            40, 161, 131,
            173, 295, 266
        },

        // Dòng 12: 6 frame
        {1400, 1573,
            62, 124, 102,
            132, 201, 178,
            208, 282, 257,
            291, 369, 341,
            382, 460, 430,
            484, 574, 541
        },

        // Dòng 13: 4 frame
        {1581, 1773,
            60, 162, 130,
            189, 295, 264,
            329, 441, 410,
            479, 597, 566
        },

        // Dòng 14: 3 frame
        {1779, 1911,
            74, 217, 186,
            255, 404, 369,
            444, 594, 558
        },

        // Dòng 15: 3 frame
        {1914, 2026,
            76, 225, 190,
            262, 407, 376,
            445, 590, 559
        },

        // Dòng 16: 3 frame
        {2033, 2146,
            74, 220, 189,
            259, 405, 373,
            443, 588, 557
        },

        // Dòng 17: 3 frame
        {2160, 2274,
            74, 217, 189,
            258, 401, 375,
            440, 581, 556
        },

        // Dòng 18: 3 frame
        {2289, 2402,
            74, 214, 191,
            258, 397, 374,
            440, 578, 556
        },

        // Dòng 19: 2 frame
        {2418, 2530,
            74, 212, 190,
            258, 365, 373
        },

        // Dòng 20: 7 frame
        {2587, 2681,
            42, 108, 85,
            113, 179, 156,
            182, 247, 224,
            252, 317, 294,
            324, 388, 364,
            396, 459, 435,
            467, 528, 504
        },

        // Dòng 21: 8 frame
        {2686, 2784,
            44, 108, 86,
            112, 177, 154,
            181, 245, 222,
            249, 311, 289,
            314, 375, 353,
            378, 435, 413,
            439, 490, 471,
            494, 542, 525
        },

        // Dòng 22: 7 frame
        {2791, 2888,
            40, 91, 73,
            96, 149, 129,
            153, 207, 187,
            211, 266, 246,
            272, 327, 308,
            336, 394, 374,
            400, 462, 441
        },

        // Dòng 23: 7 frame
        {2895, 2992,
            36, 107, 84,
            110, 177, 156,
            180, 244, 226,
            248, 306, 287,
            313, 384, 340,
            390, 468, 423,
            472, 551, 503
        },

        // Dòng 24: 5 frame
        {2999, 3072,
            48, 130, 81,
            134, 219, 169,
            223, 308, 258,
            313, 398, 348,
            403, 521, 456
        },

        // Dòng 25: 3 frame
        {3078, 3132,
            39, 183, 143,
            189, 328, 289,
            332, 467, 432
        },

        // Dòng 26: 4 frame
        {3141, 3196,
            40, 169, 140,
            177, 306, 276,
            312, 441, 411,
            447, 568, 539
        },

        // Dòng 27: 2 frame
        {3202, 3292,
            42, 156, 129,
            165, 236, 213
        },

        // Dòng 28: 6 frame
        {3298, 3391,
            36, 107, 84,
            116, 187, 167,
            191, 267, 245,
            280, 328, 310,
            346, 424, 372,
            436, 533, 465
        },

        // Dòng 29: 4 frame
        {3398, 3477,
            58, 163, 87,
            168, 276, 196,
            284, 395, 312,
            402, 513, 431
        },

        // Dòng 30: 3 frame
        {3485, 3607,
            62, 175, 91,
            187, 305, 205,
            314, 467, 420
        },

        // Dòng 31: 3 frame
        {3614, 3703,
            46, 237, 166,
            244, 378, 339,
            393, 527, 488
        },

        // Dòng 32: 4 frame
        {3711, 3762,
            35, 165, 130,
            168, 298, 262,
            302, 432, 396,
            437, 567, 531
        },

        // Dòng 33: 5 frame
        {3768, 3868,
            53, 144, 107,
            148, 244, 207,
            247, 341, 305,
            344, 436, 400,
            440, 526, 487
        },

        // Dòng 34: 6 frame
        {3881, 3982,
            42, 118, 78,
            133, 213, 171,
            224, 300, 263,
            313, 376, 340,
            393, 456, 420,
            476, 539, 504
        },

        // Dòng 35: 2 frame
        {3994, 4094,
            46, 98, 72,
            116, 160, 138
        },

        // Dòng 36: 6 frame
        {4101, 4214,
            55, 122, 84,
            135, 195, 163,
            207, 268, 235,
            282, 350, 308,
            364, 432, 390,
            449, 517, 476
        },

        // Dòng 37: 8 frame
        {4221, 4315,
            54, 120, 97,
            123, 179, 159,
            182, 234, 216,
            238, 282, 267,
            286, 328, 310,
            333, 383, 358,
            397, 449, 423,
            463, 542, 492
        },

        // Dòng 38: 5 frame
        {4321, 4369,
            68, 153, 95,
            171, 254, 196,
            273, 355, 300,
            374, 455, 401,
            476, 556, 502
        },

        // Dòng 39: 1 frame
        {4373, 4401,
            71, 151, 97
        },

        // Dòng 40: bỏ qua
        {4482, 4596},

        // Dòng 41: bỏ qua
        {4603, 4710},

        // Dòng 42: 4 frame
        {4727, 4817,
            36, 162, 130,
            166, 301, 259,
            304, 442, 396,
            445, 579, 536
        },

        // Dòng 43: 4 frame
        {4826, 4915,
            38, 170, 129,
            174, 303, 265,
            308, 433, 399,
            443, 563, 533
        },

        // Dòng 44: 2 frame
        {4926, 5018,
            40, 161, 131,
            173, 295, 266
        }

    };

    /*
     * Mỗi frame: { x0, x1, anchorX, y0, y1 }
     */

    private static int[][] frames(int... rowNumbers) {

        java.util.ArrayList<int[]> list =
                new java.util.ArrayList<>();

        for (int row : rowNumbers) {

            int[] d = ROWS[row - 1];

            for (int k = 2; k + 2 < d.length; k += 3) {

                list.add(new int[] {
                    d[k],
                    d[k + 1],
                    d[k + 2],
                    d[0],
                    d[1]
                });
            }
        }

        return list.toArray(new int[0][]);
    }

    // ----- Giai đoạn 1 -----
    private static final int[][] IDLE_1 = frames(1);
    private static final int[][] WALK_1 = frames(2, 3);
    private static final int[][] ATTACK_1 = frames(4, 5, 6, 7, 8);
    private static final int[][] CHARGE = frames(9, 10, 11);

    // Ảo ảnh (bóng đen) - cùng số frame, cùng neo với CHARGE
    private static final int[][] GHOST = frames(42, 43, 44);

    // ----- Chuyển giai đoạn -----
    private static final int[][] TRANSITION_ALL =
            frames(12, 13, 14, 15, 16, 17, 18, 19);

    // Bỏ frame cuối (chỉ còn xác ngựa) khỏi chuỗi animation
    private static final int[][] TRANSITION = java.util.Arrays.copyOf(
            TRANSITION_ALL, TRANSITION_ALL.length - 1
    );

    // Xác ngựa: frame cuối, vẽ cố định ở nơi ngựa ngã
    private static final int[] CORPSE =
            TRANSITION_ALL[TRANSITION_ALL.length - 1];

    // ----- Giai đoạn 2 -----
    private static final int[][] IDLE_2 = frames(20);
    private static final int[][] WALK_2 = frames(21, 22);
    private static final int[][] ATTACK_2 = frames(23, 24, 25, 26, 27);
    private static final int[][] SLAM = frames(28, 29, 30, 31, 32);

    // Giơ khiên: dòng 33, 34, 35 chạy một mạch hết frame (không lặp)
    private static final int[][] SHIELD = frames(33, 34, 35);

    // ----- Dùng chung -----
    private static final int[][] HURT = frames(36);
    private static final int[][] DEAD = frames(37, 38, 39);

    private BufferedImage sheet;
    private BufferedImage[] shockImages;

    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION
    // ==========================================

    private static final long IDLE_FRAME_MS = 150;
    private static final long WALK_FRAME_MS = 70;
    private static final long ATTACK_FRAME_MS = 55;
    // Nhịp frame khi lao (nhỏ = nhanh). 10 frame chạy hết trong ~300ms,
    // nếu chưa hết quãng đường thì tự chạy lại từ frame đầu.
    private static final long CHARGE_FRAME_MS = 30;
    private static final long TRANSITION_FRAME_MS = 90;
    private static final long SLAM_FRAME_MS = 55;
    private static final long SHIELD_FRAME_MS = 110;
    private static final long HURT_FRAME_MS = 60;
    private static final long DEAD_FRAME_MS = 100;

    private static final long DEAD_HOLD_MS = 500;
    private static final long BLINK_TIME_MS = 600;

    // Frame gây sát thương trong từng đòn (đếm từ 0)
    private static final int ATTACK_1_HIT_FRAME = 15;
    private static final int ATTACK_2_HIT_FRAME = 12;
    private static final int SLAM_IMPACT_FRAME = 12;

    // Sprite gốc quay sang trái
    private boolean facingLeft = true;

    private MonsterState lastState = MonsterState.IDLE;

    private long stateStartTime = System.currentTimeMillis();

    // ==========================================
    // 3. HIỂN THỊ
    // ==========================================

    private static final double DRAW_SCALE = 2.0;

    private static final boolean SMOOTH_SCALING = false;

    private static final int GROUND_OFFSET = 0;

    // ==========================================
    // 4. CHỈ SỐ CHIẾN ĐẤU
    // ==========================================

    private static final int TILE = GamePanel.TILE_SIZE;

    // ----- Hitbox giai đoạn 2 (đã xuống ngựa) -----
    // fitCombatHitboxToSheet đo cả cán rìu nên tâm vòng bị đẩy lên cao và vòng quá to.
    // Thân hiệp sĩ (từ mào mũ đến chân, không tính cán rìu) chiếm khoảng 2/3 dưới của
    // frame, nên tâm hitbox đặt ở 1/3 chiều cao frame tính từ chân.
    private static final double BODY_CENTER_RATIO_2 = 0.34;
    private static final double BODY_RADIUS_RATIO_2 = 0.36;

    private static final double IDLE_2_HEIGHT = maxFrameHeight(IDLE_2) * DRAW_SCALE;

    private static double maxFrameHeight(int[][] animation) {

        double max = 1;

        for (int[] f : animation) {
            max = Math.max(max, f[4] - f[3] + 1);
        }

        return max;
    }

    // Tầm đâm giáo (chênh lệch ngang) và độ lệch hàng cho phép
    private static final double ATTACK_1_REACH = TILE * 2.8;
    private static final double ATTACK_2_REACH = TILE * 2.4;
    private static final double ALIGN_TOLERANCE = 8;

    // Nghỉ giữa hai đòn (ms, giai đoạn 1)
    private static final long ATTACK_GAP_MS = 700;

    // --- Giai đoạn 2 ---
    private static final double PHASE2_SPEED_MULT = 0.75;      // -25% tốc độ
    private static final double PHASE2_DAMAGE_TAKEN = 0.70;    // miễn 30% sát thương
    private static final double PHASE2_ATTACK_SPEED = 1.20;    // ra đòn nhanh +20%
    // (+10% sát thương: Monster.getCurrentAttackDamage() đã tự cộng
    //  khi HP < 50%, nên không cộng thêm lần nữa để khỏi bị nhân đôi)

    // --- Đòn húc ---
    private static final long CHARGE_COOLDOWN_MS = 6000;
    private static final long CHARGE_WINDUP_MS = 300;
    private static final long CHARGE_RECOVER_MS = 450;
    // Chỉ húc khi Player còn khá xa (để Boss kịp chạy Walk trước)
    private static final double CHARGE_MIN_DIST = TILE * 4.5;
    private static final double CHARGE_MAX_DIST = TILE * 9;

    // Sau khi phát hiện Player, Boss đuổi ít nhất chừng này ms mới được húc
    private static final long CHARGE_AFTER_AGGRO_MS = 2000;

    // Tầm phát hiện Player (Monster mặc định chỉ 200px nên Boss
    // thấy Player là húc/đánh luôn, gần như không kịp chạy Walk)
    private static final double AGGRO_RANGE = TILE * 12;
    private static final double CHARGE_MAX_TRAVEL = TILE * 12;
    private static final double CHARGE_SPEED = 12;             // pixel / tick
    private static final double CHARGE_HIT_RADIUS = TILE * 1.2;
    private static final double CHARGE_DAMAGE_MULT = 1.5;
    private static final long CHARGE_STUN_MS = 1200;
    private static final double CHARGE_PUSH_DISTANCE = TILE * 3;
    private static final long CHARGE_PUSH_MS = 220;

    // Ảo ảnh khi húc
    private static final long TRAIL_INTERVAL_MS = 35;
    private static final long TRAIL_LIFE_MS = 280;
    private static final float TRAIL_ALPHA = 0.45f;

    // --- Chuyển giai đoạn ---

    // [TEST] Số đòn Boss đánh ở giai đoạn 1 rồi vào giai đoạn 2
    private static final int TEST_ATTACKS_BEFORE_PHASE2 = 5;

    private int attacksDone = 0;
    private static final long IDLE_2_LOCK_MS = 1800;

    // Khóa Player (không cho di chuyển) trong lúc Idle_2
    private static final boolean LOCK_PLAYER_IN_IDLE_2 = true;

    // --- Đòn nện ---
    private static final int THRUSTS_BEFORE_SLAM = 2;
    private static final double SLAM_HIT_REACH = TILE * 2.6;
    private static final double SLAM_DAMAGE_MULT = 1.4;
    private static final long SLAM_STUN_MS = 1000;

    // Điểm nện cách chân Valentine bao nhiêu pixel theo hướng đang nhìn
    // (chỗ lưỡi giáo chạm đất). Tăng/giảm nếu xung kích lệch khỏi mũi giáo.
    private static final double SLAM_IMPACT_OFFSET = 80;

    private static final double SHOCK_RADIUS = TILE * 4;
    private static final long SHOCK_DURATION_MS = 500;
    private static final double SHOCK_DAMAGE_MULT = 0.8;

    // --- Giơ khiên ---
    // Thời gian bất tử = thời gian chạy hết các frame khiên
    private static final long SHIELD_DURATION_MS =
            SHIELD.length * SHIELD_FRAME_MS;

    // --- Khựng khi trúng đòn (chỉ giai đoạn 2) ---
    private static final long HURT_COOLDOWN_MS = 2500;

    // ==========================================
    // 5. TRẠNG THÁI NỘI BỘ
    // ==========================================

    private enum Action {
        NONE, ATTACK, CHARGE, TRANSITION, IDLE_2, SLAM, SHIELD
    }

    private Action action = Action.NONE;
    private long actionStart = 0;

    // 1 = trên ngựa, 2 = đi bộ
    private int phase = 1;

    private final int valentineSpeed;

    private double remX = 0;
    private double remY = 0;

    private boolean walking = false;

    private long nextAttackTime = 0;
    private long nextChargeTime = 0;
    private long lastHurtTime = -HURT_COOLDOWN_MS;

    private int thrustCount = 0;

    // Đòn đâm hiện tại
    private int attackKind = 1;
    private boolean hitDone = false;

    // Đòn húc
    private int chargeStage = 0;           // 0 gồng, 1 lao, 2 hồi
    private long chargeStageStart = 0;
    private double chargeDirX = 0;
    private double chargeDirY = 0;
    private double chargeTraveled = 0;
    private long lastTrailTime = 0;

    // Đẩy lùi Player theo đường thẳng
    private boolean pushActive = false;
    private long pushStart = 0;
    private double pushDirX = 0;
    private double pushDirY = 0;
    private int pushAppliedX = 0;
    private int pushAppliedY = 0;

    // Xung kích
    private boolean shockActive = false;
    private long shockStart = 0;
    private double shockX = 0;
    private double shockY = 0;
    private boolean shockHit = false;

    // Xác ngựa
    private boolean corpseVisible = false;
    private double corpseX = 0;
    private double corpseY = 0;
    private boolean corpseLeft = true;

    // Ảo ảnh
    private static class Snap {
        final int x, y, index;
        final boolean left;
        final long time;

        Snap(int x, int y, int index, boolean left, long time) {
            this.x = x;
            this.y = y;
            this.index = index;
            this.left = left;
            this.time = time;
        }
    }

    private final List<Snap> trail = new CopyOnWriteArrayList<>();

    // ==========================================
    // 6. CONSTRUCTOR
    // ==========================================

    public ValentineTest(GamePanel gp, Player player, int x, int y) {

        this(gp, player, x, y, 3, 1500, 30);
    }

    public ValentineTest(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int speed,
            int maxHp,
            int damage
    ) {

        super(gp, player, x, y, speed, maxHp, damage);

        this.valentineSpeed = Math.max(1, speed);

        this.hurtDuration = HURT.length * HURT_FRAME_MS;

        this.deathAnimationDuration =
                DEAD.length * DEAD_FRAME_MS
                + DEAD_HOLD_MS
                + BLINK_TIME_MS;

        loadSprites();

        // Hitbox ôm sát model: tự đo từ frame idle
        if (sheet != null) {
            fitCombatHitboxToSheet(sheet, IDLE_1, DRAW_SCALE, 0.75);
        }
    }

    // ==========================================
    // 6B. HITBOX TRÚNG ĐÒN: ĐẶT TÂM Ở GIỮA THÂN HIỆP SĨ
    // ==========================================

    // Chân hiệp sĩ trên màn hình (cùng điểm với drawFrame trong draw())
    private double groundScreenY() {
        return y + TILE + GROUND_OFFSET;
    }

    @Override
    public double y() {

        if (phase == 2) {
            return groundScreenY() - IDLE_2_HEIGHT * BODY_CENTER_RATIO_2;
        }

        return super.y();
    }

    @Override
    public double radius() {

        if (phase == 2) {
            return IDLE_2_HEIGHT * BODY_RADIUS_RATIO_2;
        }

        return super.radius();
    }

    // Điểm ngắm của vũ khí cũng nhắm vào giữa thân
    @Override
    public double aimX() {
        return x();
    }

    @Override
    public double aimY() {
        return y();
    }

    // ==========================================
    // 7. TẢI SPRITE
    // ==========================================

    private void loadSprites() {

        try {

            BufferedImage image;

            try (InputStream stream = openImage(SHEET_FILE)) {

                image = ImageIO.read(stream);
            }

            if (image == null) {

                throw new IOException(
                        SHEET_FILE + " không phải ảnh hợp lệ"
                );
            }

            if (image.getWidth() < SHEET_MIN_WIDTH
                    || image.getHeight() < SHEET_MIN_HEIGHT) {

                throw new IOException(
                        SHEET_FILE + " quá nhỏ. Yêu cầu tối thiểu "
                        + SHEET_MIN_WIDTH + "x" + SHEET_MIN_HEIGHT
                        + ", thực tế "
                        + image.getWidth() + "x"
                        + image.getHeight()
                );
            }

            sheet = image;

            spritesLoaded = true;

            System.out.println(
                    "Valentine sprite loaded successfully!"
            );

        } catch (IOException | RuntimeException e) {

            System.err.println(
                    "Lỗi tải sprite Valentine: " + e.getMessage()
            );

            return;
        }

        // Hiệu ứng xung kích (không bắt buộc)
        try {

            BufferedImage[] list = new BufferedImage[SHOCK_FILES.length];

            for (int i = 0; i < SHOCK_FILES.length; i++) {

                try (InputStream stream = openImage(SHOCK_FILES[i])) {

                    list[i] = ImageIO.read(stream);
                }

                if (list[i] == null) {

                    throw new IOException(
                            SHOCK_FILES[i] + " không phải ảnh hợp lệ"
                    );
                }
            }

            shockImages = list;

        } catch (IOException | RuntimeException e) {

            System.err.println(
                    "Lỗi tải hiệu ứng xung kích: " + e.getMessage()
            );

            shockImages = null;
        }
    }

    private InputStream openImage(String fileName)
            throws IOException {

        InputStream stream =
                getClass().getResourceAsStream(
                        "/" + SPRITE_FOLDER + "/" + fileName
                );

        if (stream != null) {

            return stream;
        }

        Path path = Path.of(
                "res", "Monster", "Valentine", fileName
        );

        if (Files.isRegularFile(path)) {

            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName
                + " tại " + path.toAbsolutePath()
        );
    }

    // ==========================================
    // 8. TIỆN ÍCH TRẠNG THÁI
    // ==========================================

    public int getPhase() {
        return phase;
    }

    // Đang bất tử: chuyển giai đoạn, Idle_2, giơ khiên
    public boolean isInvulnerable() {

        return action == Action.TRANSITION
                || action == Action.IDLE_2
                || action == Action.SHIELD;
    }

    // Trên ngựa thì bỏ qua mọi hiệu ứng xấu.
    // Hệ thống choáng / làm chậm / hút... của bạn nên gọi hàm này
    // trước khi áp hiệu ứng lên Boss.
    public boolean isImmuneToDebuffs() {

        return phase == 1;
    }

    private double attackSpeedMult() {

        return phase == 2 ? PHASE2_ATTACK_SPEED : 1.0;
    }

    private long scaled(long ms) {

        return Math.max(1, Math.round(ms / attackSpeedMult()));
    }

    private double chaseSpeed() {

        double s = valentineSpeed + 1;

        return phase == 2 ? s * PHASE2_SPEED_MULT : s;
    }

    private void moveBy(double dx, double dy) {

        remX += dx;
        remY += dy;

        int ix = (int) remX;
        int iy = (int) remY;

        x += ix;
        y += iy;

        remX -= ix;
        remY -= iy;
    }

    private double playerCenterX() {

        return getPlayer().getX() + TILE / 2.0;
    }

    private double playerCenterY() {

        return getPlayer().getY() + TILE / 2.0;
    }

    private double centerX() {

        return x + TILE / 2.0;
    }

    private double centerY() {

        return y + TILE / 2.0;
    }

    // ==========================================
    // 9. HƯỚNG TRÁI / PHẢI
    // ==========================================

    private void updateSide() {

        double horizontal =
                Math.cos(getFacingAngle());

        if (horizontal < -0.1) {

            facingLeft = true;

        } else if (horizontal > 0.1) {

            facingLeft = false;
        }
    }

    private void faceTarget() {

        updateFacingDirection();
        updateSide();
    }

    // ==========================================
    // 10. ĐỒNG BỘ ANIMATION
    // ==========================================

    private void syncStateTime() {

        if (state != lastState) {

            lastState = state;

            stateStartTime =
                    System.currentTimeMillis();
        }
    }

    private static int[] clampFrame(
            int[][] animation,
            long index
    ) {

        return animation[
                (int) Math.max(
                        0,
                        Math.min(index, animation.length - 1)
                )
        ];
    }

    private static int[] loopFrame(
            int[][] animation,
            long index
    ) {

        return animation[
                (int) (index % animation.length)
        ];
    }

    // ==========================================
    // 11. NHẬN SÁT THƯƠNG
    // ==========================================

    @Override
    public void takeDamage(int damage) {

        if (damage <= 0 || hp <= 0) {

            return;
        }

        // Bất tử: chuyển giai đoạn / Idle_2 / giơ khiên
        if (isInvulnerable()) {

            return;
        }

        // Giai đoạn 2 miễn 30% sát thương
        if (phase == 2) {

            damage = Math.max(
                    1,
                    (int) Math.round(damage * PHASE2_DAMAGE_TAKEN)
            );
        }

        super.takeDamage(damage);

        if (hp <= 0) {

            action = Action.NONE;
            pushActive = false;

            return;
        }

        // HP < 50% lần đầu -> ngựa gục, chuyển giai đoạn
        if (phase == 1 && hp * 2 < getMaxHp()) {

            beginTransition(System.currentTimeMillis());

            return;
        }

    }

    // Monster.update không được tự chuyển sang ATTACK:
    // mọi đòn đánh do Valentine tự điều khiển.
    @Override
    protected boolean isPlayerInAttackRange() {

        return false;
    }

    // ==========================================
    // 12. UPDATE
    // ==========================================

    @Override
    public void update() {

        if (state == MonsterState.DEAD || hp <= 0) {

            super.update();

            return;
        }

        long now = System.currentTimeMillis();

        walking = false;

        updatePush(now);
        updateShock(now);

        trail.removeIf(s -> now - s.time > TRAIL_LIFE_MS);

        if (action != Action.NONE) {

            if (updateCombatEffects(FRAME_MS / 1000.0)) {
                return;
            }

            runAction(now);

        } else {

            updateFree(now);
        }

        syncStateTime();
    }

    // ----- Không đang ra đòn: đuổi theo và chọn đòn -----

    private void updateFree(long now) {

        // Chưa phát hiện Player: tự kiểm tra với tầm phát hiện rộng hơn
        if (state == MonsterState.IDLE) {

            faceTarget();

            double d = Math.hypot(
                    playerCenterX() - centerX(),
                    playerCenterY() - centerY()
            );

            if (d <= AGGRO_RANGE) {

                state = MonsterState.CHASE;

                nextChargeTime = Math.max(
                        nextChargeTime,
                        now + CHARGE_AFTER_AGGRO_MS
                );
            }

            return;
        }

        // Đang khựng: để Monster xử lý (hết khựng thì tự về CHASE)
        if (state == MonsterState.HURT) {

            super.update();
            updateSide();

            return;
        }

        faceTarget();

        double dxp = getPlayer().getX() - x;
        double dyp = getFeetDy();

        double reach = phase == 1
                ? ATTACK_1_REACH
                : ATTACK_2_REACH;

        double spd = chaseSpeed();

        // Đủ gần theo chiều ngang
        if (Math.abs(dxp) <= reach) {

            if (Math.abs(dyp) <= ALIGN_TOLERANCE) {

                // Đã cùng hàng: đánh nếu hết hồi
                if (now >= nextAttackTime) {

                    beginAttack(now);
                }

                return;
            }

            // Chưa cùng hàng: chỉ đi dọc để căn hàng
            double step = Math.min(spd, Math.abs(dyp));

            moveBy(0, Math.signum(dyp) * step);

            walking = true;

            return;
        }

        // Đòn húc (chỉ khi còn trên ngựa)
        if (phase == 1 && now >= nextChargeTime) {

            double dist = Math.hypot(
                    playerCenterX() - centerX(),
                    playerCenterY() - centerY()
            );

            if (dist >= CHARGE_MIN_DIST && dist <= CHARGE_MAX_DIST) {

                beginCharge(now);

                return;
            }
        }

        // Đuổi theo Player
        double dx = getPlayer().getX() - x;
        double dy = getPlayer().getY() - y;

        double distance = Math.hypot(dx, dy);

        if (distance > 0) {

            moveBy(dx / distance * spd, dy / distance * spd);

            walking = true;
        }
    }

    // ----- Đang ra đòn -----

    private void runAction(long now) {

        switch (action) {

            case ATTACK:
                runAttack(now);
                break;

            case CHARGE:
                runCharge(now);
                break;

            case TRANSITION:
                runTransition(now);
                break;

            case IDLE_2:
                runIdle2(now);
                break;

            case SLAM:
                runSlam(now);
                break;

            case SHIELD:
                runShield(now);
                break;

            default:
                action = Action.NONE;
                break;
        }
    }

    private void endAction(long now, long gapMs) {

        // [TEST] Đủ số đòn ở giai đoạn 1 -> chuyển giai đoạn luôn
        if (phase == 1 && ++attacksDone >= TEST_ATTACKS_BEFORE_PHASE2) {

            beginTransition(now);

            return;
        }

        action = Action.NONE;

        nextAttackTime = now + gapMs;
    }

    // ==========================================
    // 13. ĐÂM GIÁO (ATTACK_1 / ATTACK_2) VÀ ĐÒN NỆN
    // ==========================================

    private void beginAttack(long now) {

        faceTarget();

        actionStart = now;
        hitDone = false;

        if (phase == 1) {

            action = Action.ATTACK;
            attackKind = 1;

        } else if (thrustCount >= THRUSTS_BEFORE_SLAM) {

            action = Action.SLAM;
            thrustCount = 0;

        } else {

            action = Action.ATTACK;
            attackKind = 2;
            thrustCount++;
        }
    }

    private int[][] currentThrust() {

        return attackKind == 1 ? ATTACK_1 : ATTACK_2;
    }

    private void runAttack(long now) {

        int[][] anim = currentThrust();

        long frameMs = scaled(ATTACK_FRAME_MS);

        long elapsed = now - actionStart;

        int hitFrame = attackKind == 1
                ? ATTACK_1_HIT_FRAME
                : ATTACK_2_HIT_FRAME;

        // Đến frame đâm: trúng nếu Player vẫn trong tầm
        if (!hitDone && elapsed >= hitFrame * frameMs) {

            hitDone = true;

            double reach = (attackKind == 1
                    ? ATTACK_1_REACH
                    : ATTACK_2_REACH) * 1.1;

            double dxp = getPlayer().getX() - x;

            if (Math.abs(dxp) <= reach
                    && Math.abs(getFeetDy()) <= ALIGN_TOLERANCE * 2) {

                getPlayer().takeDamage(getCurrentAttackDamage());
            }
        }

        if (elapsed >= anim.length * frameMs) {

            endAction(now, scaled(ATTACK_GAP_MS));
        }
    }

    private void runSlam(long now) {

        long frameMs = scaled(SLAM_FRAME_MS);

        long elapsed = now - actionStart;

        // Nện xuống: gây sát thương + choáng nếu Player trong tầm
        if (!hitDone && elapsed >= SLAM_IMPACT_FRAME * frameMs) {

            hitDone = true;

            double dxp = getPlayer().getX() - x;

            if (Math.abs(dxp) <= SLAM_HIT_REACH
                    && Math.abs(getFeetDy()) <= ALIGN_TOLERANCE * 3) {

                int damage = (int) Math.round(
                        getCurrentAttackDamage() * SLAM_DAMAGE_MULT
                );

                getPlayer().takeDamage(damage);
                getPlayer().stun(SLAM_STUN_MS);
            }
        }

        // Kết thúc đòn nện: xung kích diện rộng, rồi giơ khiên ngay
        if (elapsed >= SLAM.length * frameMs) {

            spawnShockwave(now);

            beginShield(now);
        }
    }

    // ==========================================
    // 14. XUNG KÍCH DIỆN RỘNG
    // ==========================================

    private void spawnShockwave(long now) {

        shockActive = true;
        shockStart = now;
        shockHit = false;

        // Tâm xung kích = điểm giáo nện xuống, phía trước mặt Valentine
        shockX = x + TILE / 2.0
                + (facingLeft ? -SLAM_IMPACT_OFFSET : SLAM_IMPACT_OFFSET);
        shockY = y + TILE;
    }

    private void updateShock(long now) {

        if (!shockActive) {

            return;
        }

        long elapsed = now - shockStart;

        if (elapsed >= SHOCK_DURATION_MS) {

            shockActive = false;

            return;
        }

        if (shockHit) {

            return;
        }

        double radius = SHOCK_RADIUS * elapsed / SHOCK_DURATION_MS;

        double dist = Math.hypot(
                (getPlayer().getX() + TILE / 2.0) - shockX,
                (getPlayer().getY() + TILE) - shockY
        );

        // Vòng xung kích lan tới Player
        if (dist <= radius) {

            shockHit = true;

            int damage = (int) Math.round(
                    getCurrentAttackDamage() * SHOCK_DAMAGE_MULT
            );

            getPlayer().takeDamage(damage);
        }
    }

    // ==========================================
    // 15. GIƠ KHIÊN
    // ==========================================

    private void beginShield(long now) {

        action = Action.SHIELD;
        actionStart = now;
    }

    private void runShield(long now) {

        faceTarget();

        if (now - actionStart >= SHIELD_DURATION_MS) {

            endAction(now, scaled(ATTACK_GAP_MS));
        }
    }

    // ==========================================
    // 16. ĐÒN HÚC
    // ==========================================

    private void beginCharge(long now) {

        faceTarget();

        action = Action.CHARGE;
        actionStart = now;

        chargeStage = 0;
        chargeStageStart = now;

        // Chốt đường thẳng nối Valentine -> Player tại thời điểm này
        double dx = playerCenterX() - centerX();
        double dy = playerCenterY() - centerY();

        double length = Math.hypot(dx, dy);

        if (length < 1) {

            dx = facingLeft ? -1 : 1;
            dy = 0;
            length = 1;
        }

        chargeDirX = dx / length;
        chargeDirY = dy / length;

        chargeTraveled = 0;
    }

    private void runCharge(long now) {

        switch (chargeStage) {

            // Gồng
            case 0:

                if (now - chargeStageStart >= CHARGE_WINDUP_MS) {

                    chargeStage = 1;
                    chargeStageStart = now;
                    remX = 0;
                    remY = 0;
                }

                break;

            // Lao theo đường thẳng đã chốt
            case 1:

                moveBy(
                        chargeDirX * CHARGE_SPEED,
                        chargeDirY * CHARGE_SPEED
                );

                chargeTraveled += CHARGE_SPEED;

                if (now - lastTrailTime >= TRAIL_INTERVAL_MS) {

                    lastTrailTime = now;

                    trail.add(new Snap(
                            x, y,
                            chargeFrameIndex(now),
                            facingLeft,
                            now
                    ));
                }

                double dist = Math.hypot(
                        playerCenterX() - centerX(),
                        playerCenterY() - centerY()
                );

                if (dist <= CHARGE_HIT_RADIUS) {

                    chargeImpact(now);

                    chargeStage = 2;
                    chargeStageStart = now;

                } else if (chargeTraveled >= CHARGE_MAX_TRAVEL) {

                    chargeStage = 2;
                    chargeStageStart = now;
                }

                break;

            // Hồi sức
            default:

                if (now - chargeStageStart >= CHARGE_RECOVER_MS) {

                    nextChargeTime = now + CHARGE_COOLDOWN_MS;

                    endAction(now, scaled(ATTACK_GAP_MS));
                }

                break;
        }
    }

    private void chargeImpact(long now) {

        int damage = (int) Math.round(
                getCurrentAttackDamage() * CHARGE_DAMAGE_MULT
        );

        getPlayer().takeDamage(damage);

        // Choáng
        getPlayer().stun(CHARGE_STUN_MS);

        // Đẩy lùi dọc đúng đường thẳng Valentine -> Player
        pushActive = true;
        pushStart = now;
        pushDirX = chargeDirX;
        pushDirY = chargeDirY;
        pushAppliedX = 0;
        pushAppliedY = 0;
    }

    private void updatePush(long now) {

        if (!pushActive) {

            return;
        }

        double progress = Math.min(
                1.0,
                (double) (now - pushStart) / CHARGE_PUSH_MS
        );

        int targetX = (int) Math.round(
                pushDirX * CHARGE_PUSH_DISTANCE * progress
        );

        int targetY = (int) Math.round(
                pushDirY * CHARGE_PUSH_DISTANCE * progress
        );

        int moveX = targetX - pushAppliedX;
        int moveY = targetY - pushAppliedY;

        if (moveX != 0 || moveY != 0) {

            // Hàm knockback(int, int) đã thêm vào Player
            getPlayer().knockback(moveX, moveY);

            pushAppliedX = targetX;
            pushAppliedY = targetY;
        }

        if (progress >= 1.0) {

            pushActive = false;
        }
    }

    private int chargeFrameIndex(long now) {

        // Gồng: chạy 4 frame đầu (dòng 9) rải đều trong thời gian gồng
        if (chargeStage == 0) {

            long t = now - chargeStageStart;

            return (int) Math.max(0, Math.min(
                    3, t * 4 / CHARGE_WINDUP_MS
            ));
        }

        if (chargeStage == 2) {

            return CHARGE.length - 1;
        }

        return (int) (((now - chargeStageStart) / CHARGE_FRAME_MS)
                % CHARGE.length);
    }

    // ==========================================
    // 17. CHUYỂN GIAI ĐOẠN
    // ==========================================

    private void beginTransition(long now) {

        action = Action.TRANSITION;
        actionStart = now;

        // Hủy mọi thứ đang dở
        state = MonsterState.CHASE;
        pushActive = false;
        trail.clear();
    }

    private void runTransition(long now) {

        if (now - actionStart < TRANSITION.length * TRANSITION_FRAME_MS) {

            return;
        }

        // Ngựa nằm lại tại chỗ
        corpseVisible = true;
        corpseX = x + TILE / 2.0;
        corpseY = y + TILE;
        corpseLeft = facingLeft;

        phase = 2;

        // Đã xuống ngựa: đo lại hitbox theo model phase 2
        fitCombatHitboxToSheet(sheet, IDLE_2, DRAW_SCALE, 0.9);

        // Idle_2: đứng yên, bất tử, khóa Player
        action = Action.IDLE_2;
        actionStart = now;

        if (LOCK_PLAYER_IN_IDLE_2) {

            getPlayer().stun(IDLE_2_LOCK_MS);
        }
    }

    private void runIdle2(long now) {

        faceTarget();

        if (now - actionStart >= IDLE_2_LOCK_MS) {

            endAction(now, scaled(ATTACK_GAP_MS));
        }
    }

    // ==========================================
    // 18. CHỌN FRAME
    // ==========================================

    private int[] getCurrentFrame(long now) {

        if (state == MonsterState.DEAD) {

            return clampFrame(
                    DEAD,
                    (now - deathStartTime) / DEAD_FRAME_MS
            );
        }

        long elapsed = now - actionStart;

        switch (action) {

            case ATTACK:

                return clampFrame(
                        currentThrust(),
                        elapsed / scaled(ATTACK_FRAME_MS)
                );

            case SLAM:

                return clampFrame(
                        SLAM,
                        elapsed / scaled(SLAM_FRAME_MS)
                );

            case CHARGE:

                // Hết đòn húc (trúng hoặc hụt): chạy nối tiếp frame Walk
                if (chargeStage == 2) {

                    return loopFrame(
                            WALK_1,
                            (now - chargeStageStart) / WALK_FRAME_MS
                    );
                }

                return CHARGE[chargeFrameIndex(now)];

            case TRANSITION:

                return clampFrame(
                        TRANSITION,
                        elapsed / TRANSITION_FRAME_MS
                );

            case IDLE_2:

                return loopFrame(
                        IDLE_2,
                        elapsed / IDLE_FRAME_MS
                );

            case SHIELD:

                return clampFrame(
                        SHIELD,
                        elapsed / SHIELD_FRAME_MS
                );

            default:
                break;
        }

        if (state == MonsterState.HURT) {

            return clampFrame(
                    HURT,
                    (now - hurtStartTime) / HURT_FRAME_MS
            );
        }

        long stateElapsed = now - stateStartTime;

        int[][] walk = phase == 1 ? WALK_1 : WALK_2;
        int[][] idle = phase == 1 ? IDLE_1 : IDLE_2;

        if (state == MonsterState.CHASE && walking) {

            return loopFrame(walk, stateElapsed / WALK_FRAME_MS);
        }

        return loopFrame(idle, stateElapsed / IDLE_FRAME_MS);
    }

    // ==========================================
    // 19. VẼ FRAME TRỰC TIẾP TỪ SHEET
    // ==========================================

    private void drawFrame(
            Graphics2D g2,
            int[] f,
            double groundX,
            double groundY,
            boolean left,
            float alpha
    ) {

        int w = f[1] - f[0] + 1;

        int h = f[4] - f[3] + 1;

        double anchorOffset =
                (f[2] - f[0]) * DRAW_SCALE;

        double drawW = w * DRAW_SCALE;

        double drawH = h * DRAW_SCALE;

        int dy1 = (int) Math.round(groundY - drawH);

        int dy2 = (int) Math.round(groundY);

        int dx1;
        int dx2;

        if (left) {

            // Sprite gốc quay trái
            dx1 = (int) Math.round(groundX - anchorOffset);

            dx2 = (int) Math.round(groundX - anchorOffset + drawW);

        } else {

            // Lật ngang khi quay phải
            dx1 = (int) Math.round(groundX + anchorOffset);

            dx2 = (int) Math.round(groundX + anchorOffset - drawW);
        }

        Object oldHint =
                g2.getRenderingHint(
                        RenderingHints.KEY_INTERPOLATION
                );

        Composite oldComposite = g2.getComposite();

        g2.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                SMOOTH_SCALING
                        ? RenderingHints.VALUE_INTERPOLATION_BILINEAR
                        : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
        );

        if (alpha < 1f) {

            g2.setComposite(
                    AlphaComposite.getInstance(
                            AlphaComposite.SRC_OVER,
                            Math.max(0f, alpha)
                    )
            );
        }

        g2.drawImage(
                sheet,
                dx1, dy1, dx2, dy2,
                f[0], f[3], f[1] + 1, f[4] + 1,
                null
        );

        g2.setComposite(oldComposite);

        g2.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                oldHint != null
                        ? oldHint
                        : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
        );
    }

    private void drawShockwave(Graphics2D g2, long now) {

        if (!shockActive || shockImages == null) {

            return;
        }

        long elapsed = now - shockStart;

        if (elapsed < 0 || elapsed >= SHOCK_DURATION_MS) {

            return;
        }

        double t = (double) elapsed / SHOCK_DURATION_MS;

        int imageIndex = Math.min(
                shockImages.length - 1,
                (int) (t * shockImages.length)
        );

        // Vòng lan dần ra tới SHOCK_RADIUS rồi mờ đi
        int diameter = (int) Math.round(2 * SHOCK_RADIUS * (0.25 + 0.75 * t));

        float alpha = (float) Math.min(1.0, (1.0 - t) * 1.6);

        Composite oldComposite = g2.getComposite();

        g2.setComposite(
                AlphaComposite.getInstance(
                        AlphaComposite.SRC_OVER,
                        Math.max(0f, alpha)
                )
        );

        g2.drawImage(
                shockImages[imageIndex],
                (int) Math.round(shockX - diameter / 2.0),
                (int) Math.round(shockY - diameter / 2.0),
                diameter,
                diameter,
                null
        );

        g2.setComposite(oldComposite);
    }

    // ==========================================
    // 20. DRAW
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

            long blinkStart =
                    deathAnimationDuration - BLINK_TIME_MS;

            if (elapsed >= blinkStart
                    && ((elapsed - blinkStart)
                    / blinkInterval) % 2 != 0) {

                return;
            }
        }

        syncStateTime();

        // 1. Xác ngựa nằm lại sau khi chuyển giai đoạn
        if (corpseVisible) {

            drawFrame(
                    g2,
                    CORPSE,
                    corpseX,
                    corpseY + GROUND_OFFSET,
                    corpseLeft,
                    1f
            );
        }

        // 2. Xung kích
        drawShockwave(g2, now);

        // 3. Ảo ảnh khi húc
        for (Snap s : trail) {

            long age = now - s.time;

            if (age < 0 || age > TRAIL_LIFE_MS) {

                continue;
            }

            float alpha = TRAIL_ALPHA * (1f - (float) age / TRAIL_LIFE_MS);

            drawFrame(
                    g2,
                    GHOST[s.index],
                    s.x + TILE / 2.0,
                    s.y + TILE + GROUND_OFFSET,
                    s.left,
                    alpha
            );
        }

        // 4. Valentine
        drawFrame(
                g2,
                getCurrentFrame(now),
                x + TILE / 2.0,
                y + TILE + GROUND_OFFSET,
                facingLeft,
                1f
        );
    }
}