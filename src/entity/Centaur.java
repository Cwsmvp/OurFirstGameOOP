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

/**
 * Centaur - quái cấp trung.
 *
 * Cơ chế riêng:
 *  - Đánh thường (Attack 1) 2 lần liên tiếp.
 *  - Đòn thứ 3 là ĐÒN ĐẨY: sát thương cao hơn + hất Player lùi ra xa.
 *  - Sau đòn đẩy, bộ đếm được reset và chu kỳ lặp lại.
 */
public class Centaur extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    private static final String SPRITE_FOLDER = "Monster/Centaur";
    private static final String SHEET_FILE = "Centaur.png";

    // Sprite sheet gốc 1488 x 944
    private static final int SHEET_MIN_WIDTH = 1452;
    private static final int SHEET_MIN_HEIGHT = 800;

    /*
     * Mỗi dòng:
     * { y0, groundDrop,
     *   (x0, x1, anchorX, y1) của từng frame }
     *
     *  - y0, y1     : vùng cắt theo chiều dọc trên sheet
     *  - anchorX    : điểm neo ngang (trọng tâm thân ngựa)
     *  - groundDrop : số pixel phần cắt thấp hơn đường chân (dòng 3,
     *                 chân sau lúc dựng đứng thò xuống dưới đường chân)
     */

    private static final int[][] ROWS = {

        // Dòng 1: Idle (8 frame)
        {1, 0,
            1, 60, 31, 80,
            62, 121, 92, 80,
            123, 182, 153, 80,
            184, 243, 214, 80,
            245, 302, 274, 80,
            304, 360, 333, 80,
            362, 418, 390, 80,
            420, 478, 449, 80
        },

        // Dòng 2: Walk (10 frame)
        {86, 0,
            1, 86, 56, 151,
            90, 179, 146, 151,
            181, 273, 238, 151,
            275, 375, 333, 151,
            377, 480, 437, 151,
            482, 582, 540, 151,
            584, 683, 642, 151,
            685, 781, 742, 151,
            783, 877, 840, 151,
            879, 971, 936, 151
        },

        // Dòng 3: Attack 1 (17 frame)
        // Frame 1-11: gồng/dựng người giương giáo (windup)
        // Frame 12-17: lao tới chém + thu về (strike)
        {175, 13,
            1, 71, 43, 266,
            73, 154, 128, 266,
            156, 237, 211, 266,
            239, 312, 289, 266,
            314, 386, 361, 266,
            388, 460, 433, 266,
            462, 534, 506, 266,
            536, 608, 580, 266,
            610, 682, 654, 266,
            684, 756, 730, 266,
            758, 830, 804, 266,
            832, 952, 904, 266,
            954, 1082, 1042, 266,
            1084, 1186, 1150, 266,
            1188, 1298, 1250, 266,
            1302, 1380, 1347, 266,
            1382, 1450, 1419, 266
        },

        // Dòng 4: bỏ qua
        {281, 0},

        // Dòng 5: Đòn đẩy (10 frame)
        {383, 0,
            1, 67, 38, 447,
            70, 144, 107, 447,
            146, 212, 178, 447,
            214, 294, 251, 447,
            296, 377, 332, 447,
            379, 457, 415, 447,
            459, 537, 496, 447,
            539, 617, 578, 447,
            619, 703, 657, 447,
            705, 767, 735, 447
        },

        // Dòng 6: Đòn đẩy - thu thế (4 frame)
        {459, 0,
            1, 61, 33, 535,
            63, 126, 98, 535,
            128, 190, 162, 535,
            192, 254, 226, 535
        },

        // Dòng 7: Hurt (4 frame)
        {542, 0,
            1, 62, 34, 621,
            64, 128, 101, 621,
            130, 193, 167, 621,
            195, 258, 231, 621
        },

        // Dòng 8: Hurt (4 frame)
        {627, 0,
            1, 62, 34, 706,
            64, 128, 101, 706,
            130, 194, 167, 706,
            196, 261, 233, 706
        },

        // Dòng 9: Dead (11 frame)
        // y1 riêng từng frame để xác chết nằm sát đất
        {720, 0,
            1, 60, 31, 799,
            62, 120, 91, 799,
            122, 177, 148, 799,
            179, 233, 204, 798,
            235, 288, 259, 796,
            290, 343, 317, 784,
            345, 417, 376, 755,
            419, 499, 452, 743,
            501, 582, 534, 742,
            584, 666, 617, 741,
            668, 751, 702, 741
        },

        // Dòng 10: bỏ qua
        {812, 0}
    };

    /*
     * Mỗi frame:
     * { x0, x1, anchorX, y0, y1, groundDrop }
     */

    private static int[][] frames(int... rowNumbers) {

        java.util.ArrayList<int[]> list =
                new java.util.ArrayList<>();

        for (int row : rowNumbers) {

            int[] d = ROWS[row - 1];

            for (int k = 2; k + 3 < d.length; k += 4) {

                list.add(new int[] {
                    d[k],
                    d[k + 1],
                    d[k + 2],
                    d[0],
                    d[k + 3],
                    d[1]
                });
            }
        }

        return list.toArray(new int[0][]);
    }

    private static final int[][] IDLE = frames(1);
    private static final int[][] WALK = frames(2);
    private static final int[][] ATTACK = frames(3);
    private static final int[][] PUSH = frames(5, 6);
    private static final int[][] HURT = frames(7, 8);
    private static final int[][] DEAD = frames(9);

    // Attack 1: 11 frame đầu là windup, phần còn lại là strike
    private static final int ATTACK_WINDUP_FRAMES = 11;

    // Phải bằng ATTACK_HIT_TIME_FRACTION trong Monster (private nên khai báo lại ở đây):
    // thời điểm gây sát thương nằm ở 65% chu kỳ đánh
    private static final double ATTACK_HIT_FRACTION = 0.65;

    private BufferedImage sheet;

    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION
    // ==========================================

    private static final long IDLE_FRAME_MS = 150;
    private static final long WALK_FRAME_MS = 100;
    private static final long RUN_FRAME_MS = 70;   // walk nhanh khi đuổi
    private static final long ATTACK_FRAME_MS = 60;
    private static final long PUSH_FRAME_MS = 60;
    private static final long HURT_FRAME_MS = 60;
    private static final long DEAD_FRAME_MS = 100;

    private static final long DEAD_HOLD_MS = 400;
    private static final long BLINK_TIME_MS = 600;

    private static final long HURT_TIME_MS =
            HURT.length * HURT_FRAME_MS;

    private static final long WINDUP_MS =
            ATTACK_WINDUP_FRAMES * ATTACK_FRAME_MS;

    private static final long STRIKE_MS =
            (ATTACK.length - ATTACK_WINDUP_FRAMES) * ATTACK_FRAME_MS;

    private static final long PUSH_ANIM_MS =
            PUSH.length * PUSH_FRAME_MS;

    private MonsterState lastState = MonsterState.IDLE;

    private long stateStartTime =
            System.currentTimeMillis();

    // Sprite gốc quay sang trái
    private boolean facingLeft = true;

    // ==========================================
    // 3. KÍCH THƯỚC HIỂN THỊ
    // ==========================================

    private static final double DRAW_SCALE = 1.0;

    private static final boolean SMOOTH_SCALING = false;

    private static final int GROUND_OFFSET = 0;

    // Giáo dài nên tầm đánh xa hơn Oni
    private static final double ATTACK_REACH =
            GamePanel.TILE_SIZE * 2.0;

    private final int centaurBaseSpeed;

    // ==========================================
    // 4. ĐÒN ĐẨY (SAU 2 ĐÒN ĐÁNH THƯỜNG)
    // ==========================================

    // Số đòn thường trước khi kích hoạt đòn đẩy
    private static final int HITS_BEFORE_PUSH = 2;

    // Sát thương đòn đẩy = sát thương thường x hệ số này
    private static final double PUSH_DAMAGE_MULTIPLIER = 1.5;

    // Quãng đường hất lùi (pixel) và thời gian hất (ms)
    private static final double PUSH_DISTANCE =
            GamePanel.TILE_SIZE * 2.5;

    // Thời gian lao tới (ms)
    private static final long PUSH_KNOCKBACK_MS = 300;

    // Centaur lao được bằng bấy nhiêu phần quãng đường Player bị đẩy
    // (<1 để Centaur luôn đi sau Player, không chồng lên người Player)
    private static final double PUSH_DASH_RATIO = 0.8;

    private int normalHitCount = 0;

    // true = đòn tiếp theo là đòn đẩy
    private boolean pushPending = false;

    // Thời điểm Centaur gây sát thương lần gần nhất (dùng đồng bộ animation)
    private long lastHitTime = 0;

    // Đòn đẩy đang diễn ra
    private long pushStartTime = -PUSH_ANIM_MS;
    private boolean knockbackActive = false;
    private long knockbackStartTime = 0;
    private double knockbackDirX = 0;
    private double knockbackDirY = 0;
    private int knockbackAppliedX = 0;
    private int knockbackAppliedY = 0;
    private boolean dashActive = false;
    private int dashAppliedX = 0;
    private int dashAppliedY = 0;

    // ==========================================
    // 5. CONSTRUCTOR
    // ==========================================

    public Centaur(GamePanel gp, Player player, int x, int y) {

        this(gp, player, x, y, 2, 300, 25);
    }

    public Centaur(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int speed,
            int maxHp,
            int damage
    ) {

        super(gp, player, x, y, speed, maxHp, damage);

        this.centaurBaseSpeed = Math.max(1, speed);

        // Mỗi lần đánh = 1 vòng animation windup + strike
        this.attackCooldown = 1400;

        this.hurtDuration = HURT_TIME_MS;

        this.deathAnimationDuration =
                DEAD.length * DEAD_FRAME_MS
                + DEAD_HOLD_MS
                + BLINK_TIME_MS;

        loadCentaurSprites();

        // Hitbox ôm sát model: tự đo từ frame idle
        if (sheet != null) {
            fitCombatHitboxToSheet(sheet, IDLE, DRAW_SCALE, 1.0);
        }
    }

    // ==========================================
    // 6. TẢI SPRITE
    // ==========================================

    private void loadCentaurSprites() {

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
                    "Centaur sprite loaded successfully!"
            );

        } catch (IOException | RuntimeException e) {

            System.err.println(
                    "Lỗi tải sprite Centaur: " + e.getMessage()
            );

            spritesLoaded = false;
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
                "res", "Monster", "Centaur", fileName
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
    // 7. HƯỚNG TRÁI / PHẢI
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

    // ==========================================
    // 8. ĐỒNG BỘ ANIMATION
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
    // 9. CHỌN FRAME
    // ==========================================

    private int[] getCurrentFrame(long now) {

        if (state == MonsterState.DEAD) {

            return clampFrame(
                    DEAD,
                    (now - deathStartTime) / DEAD_FRAME_MS
            );
        }

        if (state == MonsterState.HURT) {

            return clampFrame(
                    HURT,
                    (now - hurtStartTime) / HURT_FRAME_MS
            );
        }

        // Đang thực hiện đòn đẩy: ưu tiên animation đẩy
        long sincePush = now - pushStartTime;

        if (sincePush >= 0 && sincePush < PUSH_ANIM_MS) {

            return clampFrame(
                    PUSH,
                    sincePush / PUSH_FRAME_MS
            );
        }

        long elapsed =
                now - stateStartTime;

        switch (state) {

            case ATTACK:

                return getAttackFrame(now);

            case CHASE:

                // Đuổi nhanh -> walk với nhịp nhanh hơn
                if (speed > centaurBaseSpeed) {

                    return loopFrame(
                            WALK,
                            elapsed / RUN_FRAME_MS
                    );
                }

                return loopFrame(
                        WALK,
                        elapsed / WALK_FRAME_MS
                );

            case IDLE:
            default:

                return loopFrame(
                        IDLE,
                        elapsed / IDLE_FRAME_MS
                );
        }
    }

    /*
     * Animation đánh thường chạy LIÊN TỤC theo đúng chu kỳ đánh của Monster:
     *
     *   chu kỳ = attackCooldown (Monster.attackPlayer)
     *   đến 65% chu kỳ : windup (frame 0..10), kết thúc đúng lúc gây sát thương
     *   từ 65% đến hết : strike (frame 11..16), rồi sang chu kỳ mới là windup ngay
     *
     * Không còn đoạn "giữ tư thế đầu" nên không bị khựng giữa hai đòn.
     * Mốc chu kỳ lấy từ lúc vào trạng thái ATTACK, và được căn lại mỗi lần
     * trúng đòn (lastHitTime) để không bị lệch dần.
     */
    private int[] getAttackFrame(long now) {

        long cast = Math.max(1, attackCooldown);
        long hitMs = Math.round(cast * ATTACK_HIT_FRACTION);

        long cycleStart = stateStartTime;

        // Đã trúng đòn trong lần ATTACK này: căn chu kỳ theo lúc trúng
        if (lastHitTime >= stateStartTime) {
            cycleStart = lastHitTime - hitMs;
        }

        long phase = Math.floorMod(now - cycleStart, cast);

        if (phase < hitMs) {

            // Windup: dàn đều 11 frame trong khoảng từ đầu chu kỳ đến lúc gây sát thương
            long index = phase * ATTACK_WINDUP_FRAMES / Math.max(1, hitMs);

            return clampFrame(
                    ATTACK,
                    Math.min(ATTACK_WINDUP_FRAMES - 1, index)
            );
        }

        // Strike: dàn đều các frame còn lại trong phần chu kỳ sau lúc gây sát thương
        int strikeFrames = ATTACK.length - ATTACK_WINDUP_FRAMES;
        long strikeSpan = Math.max(1, cast - hitMs);

        long index = (phase - hitMs) * strikeFrames / strikeSpan;

        return clampFrame(
                ATTACK,
                ATTACK_WINDUP_FRAMES + Math.min(strikeFrames - 1, index)
        );
    }

    // ==========================================
    // 10. UPDATE
    // ==========================================

    @Override
    public void update() {

        if (state == MonsterState.DEAD || hp <= 0) {

            return;
        }

        // AI, di chuyển, tấn công và nhận sát thương
        // được kế thừa từ Monster
        // Đang lao theo đường thẳng thì tạm không chạy AI đuổi/đánh,
        // để Centaur không bị lệch khỏi quỹ đạo
        boolean dashControlled = dashActive && state != MonsterState.HURT
                && updateCombatEffects(FRAME_MS / 1000.0);

        if (!dashActive || state == MonsterState.HURT) {

            super.update();
        } else if (dashControlled) {
            dashActive = false;
        }

        if (!dashControlled) {
            updateKnockback();
        }

        updateSide();

        syncStateTime();
    }

    // ==========================================
    // 11. VÙNG TẤN CÔNG
    // ==========================================

    @Override
    protected boolean isPlayerInAttackRange() {

        double dx =
                getPlayer().getX() - x;

        double dy =
                getPlayer().getY() - y;

        return Math.sqrt(
                dx * dx + dy * dy
        ) <= ATTACK_REACH;
    }

    // ==========================================
    // 12. LOGIC ĐÒN ĐẨY
    // ==========================================

    // Monster.attackPlayer() gọi hàm này TRƯỚC khi gây sát thương
    @Override
    public int getCurrentAttackDamage() {

        int base = super.getCurrentAttackDamage();

        if (pushPending) {

            return (int) Math.round(
                    base * PUSH_DAMAGE_MULTIPLIER
            );
        }

        return base;
    }

    // Monster.attackPlayer() gọi hàm này SAU khi gây sát thương
    @Override
    protected void onAttackPerformed() {

        long now = System.currentTimeMillis();

        lastHitTime = now;

        if (pushPending) {

            // Đây là đòn đẩy
            startPush(now);

            pushPending = false;
            normalHitCount = 0;

        } else {

            normalHitCount++;

            if (normalHitCount >= HITS_BEFORE_PUSH) {

                pushPending = true;
            }
        }
    }

    private void startPush(long now) {

        pushStartTime = now;

        // Chốt hướng hất lùi tại lúc trúng đòn; Centaur giữ nguyên vị trí.
        double angle = getFacingAngle();

        knockbackDirX = Math.cos(angle);
        knockbackDirY = Math.sin(angle);

        knockbackStartTime = now;
        knockbackAppliedX = 0;
        knockbackAppliedY = 0;
        knockbackActive = true;

        dashAppliedX = 0;
        dashAppliedY = 0;
        dashActive = false;
    }

    // Hất lùi mượt trong PUSH_KNOCKBACK_MS thay vì dịch chuyển tức thời
    private void updateKnockback() {

        if (!knockbackActive) {

            return;
        }

        long elapsed =
                System.currentTimeMillis() - knockbackStartTime;

        double progress =
                Math.min(1.0, (double) elapsed / PUSH_KNOCKBACK_MS);

        int targetX = (int) Math.round(
                knockbackDirX * PUSH_DISTANCE * progress
        );

        int targetY = (int) Math.round(
                knockbackDirY * PUSH_DISTANCE * progress
        );

        int moveX = targetX - knockbackAppliedX;
        int moveY = targetY - knockbackAppliedY;

        // Centaur lao theo đúng đường thẳng đó (dừng lao nếu bị trúng đòn)
        if (state == MonsterState.HURT) {

            dashActive = false;
        }

        if (dashActive) {

            int dashX = (int) Math.round(
                    knockbackDirX * PUSH_DISTANCE
                    * PUSH_DASH_RATIO * progress
            );

            int dashY = (int) Math.round(
                    knockbackDirY * PUSH_DISTANCE
                    * PUSH_DASH_RATIO * progress
            );

            x += dashX - dashAppliedX;
            y += dashY - dashAppliedY;

            dashAppliedX = dashX;
            dashAppliedY = dashY;
        }

        if (moveX != 0 || moveY != 0) {

            Player p = getPlayer();

            // Cần thêm hàm knockback(int dx, int dy) vào class Player
            p.knockback(moveX, moveY);

            knockbackAppliedX = targetX;
            knockbackAppliedY = targetY;
        }

        if (progress >= 1.0) {

            knockbackActive = false;
            dashActive = false;
        }
    }

    // ==========================================
    // 13. VẼ FRAME TRỰC TIẾP TỪ SHEET
    // ==========================================

    private void drawFrame(
            Graphics2D g2,
            int[] f,
            double groundX,
            double groundY
    ) {

        int w = f[1] - f[0] + 1;

        int h = f[4] - f[3] + 1;

        double anchorOffset =
                (f[2] - f[0]) * DRAW_SCALE;

        double drawW =
                w * DRAW_SCALE;

        double drawH =
                h * DRAW_SCALE;

        // Phần cắt có thể thò xuống dưới đường chân (groundDrop)
        double bottom =
                groundY + f[5] * DRAW_SCALE;

        int dy1 =
                (int) Math.round(bottom - drawH);

        int dy2 =
                (int) Math.round(bottom);

        int dx1;
        int dx2;

        if (facingLeft) {

            // Sprite gốc quay trái
            dx1 = (int) Math.round(
                    groundX - anchorOffset
            );

            dx2 = (int) Math.round(
                    groundX - anchorOffset + drawW
            );

        } else {

            // Lật ngang khi quay phải
            dx1 = (int) Math.round(
                    groundX + anchorOffset
            );

            dx2 = (int) Math.round(
                    groundX + anchorOffset - drawW
            );
        }

        Object oldHint =
                g2.getRenderingHint(
                        RenderingHints.KEY_INTERPOLATION
                );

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
                oldHint != null
                        ? oldHint
                        : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
        );
    }

    // ==========================================
    // 14. DRAW
    // ==========================================

    @Override
    public void draw(Graphics2D g2) {

        if (!spritesLoaded) {

            super.draw(g2);

            return;
        }

        long now =
                System.currentTimeMillis();

        if (state == MonsterState.DEAD) {

            long elapsed =
                    now - deathStartTime;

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

        int[] frame =
                getCurrentFrame(now);

        int tileSize =
                GamePanel.TILE_SIZE;

        // Điểm neo tại chân Centaur
        double groundX =
                x + tileSize / 2.0;

        double groundY =
                y + tileSize + GROUND_OFFSET;

        drawFrame(
                g2,
                frame,
                groundX,
                groundY
        );
    }
}