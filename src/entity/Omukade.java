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

public class Omukade extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Omukade dùng MỘT sprite sheet 512x550, đặt tại res/Monster/Omukade/Omukade.png.
     * Các frame được cắt sát hình và xếp thành 11 dòng (đánh số từ 1):
     *
     *   dòng  1-2  : Idle (8 + 5 = 13 frame)
     *   dòng  3-4  : Chui xuống đất rồi biến mất (9 + 8 = 17 frame)
     *   dòng  5-6  : Chui lên (đất nổ, choáng) rồi vồ (vệt tím), rồi thu về (8 + 9 = 17 frame)
     *   dòng  7-9  : Hurt (4 + 4 + 4 = 12 frame)
     *   dòng 10-11 : Dead (6 + 4 = 10 frame)
     *
     * Sprite gốc quay sang TRÁI (đầu ở bên trái). Quay phải thì vẽ lật ngang lúc chạy.
     *
     * Vì các frame được cắt sát hình nên bảng ROWS bên dưới ghi sẵn, cho từng dòng:
     *   { y trên, y dưới, rồi mỗi frame ba số: x trái, x phải, cột giữa thân }
     * "y dưới" của dòng chính là mặt đất, cột giữa thân là điểm neo đặt vào giữa ô.
     */

    private static final String SPRITE_FOLDER = "Monster/Omukade";
    private static final String SHEET_FILE = "Omukade.png";

    private static final int SHEET_MIN_WIDTH = 512;
    private static final int SHEET_MIN_HEIGHT = 542;

    // Mỗi dòng: { y0, y1, (x0, x1, anchorX) x số frame }
    private static final int[][] ROWS = {
        /*  1 (8 frame) */ { 4, 40, 3, 65, 31, 67, 131, 97, 133, 194, 159, 196, 257, 223, 259, 320, 285, 322, 383, 349, 385, 445, 410, 447, 505, 470 },
        /*  2 (5 frame) */ { 45, 77, 3, 56, 20, 58, 111, 75, 113, 166, 130, 168, 221, 185, 223, 281, 246 },
        /*  3 (9 frame) */ { 84, 135, 3, 65, 31, 67, 121, 88, 123, 172, 142, 174, 216, 191, 218, 255, 234, 258, 297, 273, 302, 344, 321, 353, 395, 374, 406, 447, 425 },
        /*  4 (8 frame) */ { 141, 185, 3, 56, 33, 73, 118, 97, 128, 168, 147, 179, 212, 195, 234, 269, 253, 289, 313, 303, 331, 344, 337, 369, 380, 374 },
        /*  5 (8 frame) */ { 192, 261, 16, 26, 21, 40, 51, 46, 53, 84, 70, 88, 117, 105, 123, 156, 140, 158, 230, 198, 232, 302, 273, 304, 367, 345 },
        /*  6 (9 frame) */ { 265, 314, 6, 53, 34, 55, 97, 81, 99, 143, 126, 145, 184, 171, 186, 223, 211, 225, 292, 262, 294, 363, 327, 365, 430, 394, 432, 494, 460 },
        /*  7 (4 frame) */ { 320, 354, 3, 65, 31, 67, 118, 90, 120, 167, 140, 169, 215, 188 },
        /*  8 (4 frame) */ { 360, 403, 3, 66, 31, 68, 117, 89, 119, 166, 141, 168, 214, 189 },
        /*  9 (4 frame) */ { 409, 453, 3, 56, 21, 58, 107, 78, 109, 151, 127, 153, 194, 173 },
        /* 10 (6 frame) */ { 460, 512, 3, 66, 31, 68, 108, 89, 110, 177, 148, 179, 253, 219, 255, 344, 300, 346, 440, 394 },
        /* 11 (4 frame) */ { 517, 541, 3, 91, 47, 93, 187, 141, 189, 285, 239, 287, 384, 337 }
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

    private static final int[][] IDLE = frames(1, 2);
    private static final int[][] BURROW = frames(3, 4);
    private static final int[][] EMERGE = frames(5, 6);
    private static final int[][] HURT = frames(7, 8, 9);
    private static final int[][] DEAD = frames(10, 11);

    private BufferedImage sheet;
    private boolean spritesLoaded = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 120;

    // Chui xuống: 17 frame x 70ms
    private static final long BURROW_FRAME_MS = 70;
    private static final long BURROW_TOTAL_MS = BURROW.length * BURROW_FRAME_MS;

    // Từ frame này trở đi con rết đã gần chìm hẳn nên không nhận sát thương
    private static final int BURROW_UNTARGETABLE_FROM = 8;

    // Chui lên: frame 1 đất nổ (gây choáng), frame 5 vồ (gây sát thương + chảy máu)
    private static final long EMERGE_FRAME_MS = 70;
    private static final long EMERGE_TOTAL_MS = EMERGE.length * EMERGE_FRAME_MS;
    private static final int EMERGE_STUN_FRAME = 1;
    private static final int EMERGE_STRIKE_FRAME = 5;

    // Mấy frame đầu lúc chui lên vẫn chưa nhận sát thương
    private static final int EMERGE_UNTARGETABLE_FRAMES = 3;

    // Hurt: 12 frame x 50ms
    private static final long HURT_FRAME_MS = 50;

    // Chết: 10 frame, nằm yên thêm DEAD_HOLD_MS rồi nhấp nháy BLINK_TIME_MS trước khi biến mất
    private static final long DEAD_FRAME_MS = 120;
    private static final long DEAD_HOLD_MS = 500;
    private static final long BLINK_TIME_MS = 600;

    private MonsterState lastState = MonsterState.IDLE;
    private long stateStartTime = 0;

    // Omukade đang quay sang trái hay phải (sprite gốc quay sang TRÁI)
    private boolean facingLeft = true;

    // ==========================================
    // 3. KÍCH THƯỚC HIỂN THỊ VÀ THÔNG SỐ CHIÊU
    // ==========================================

    // Con rết dài khoảng 60 px sprite, phóng 2 lần cho cỡ quái trung (khoảng 120 px)
    private static final double DRAW_SCALE = 2.0;

    private static final int GROUND_OFFSET = 0;

    // Sau khi chui xuống: ẩn dưới đất bao lâu (ms) rồi mới báo trước chỗ sẽ chui lên
    private static final long UNDERGROUND_MS = 700;

    // Báo trước: vòng đất nứt hiện ở chỗ sẽ chui lên, và chỗ đó bị khóa luôn.
    // Đặt 0 để tắt: khi đó Omukade chui lên đúng chỗ Player đang đứng lúc đó.
    private static final long EMERGE_WARNING_MS = 500;

    // Đứng yên sau khi tấn công rồi mới đuổi tiếp (ms)
    private static final long REST_MS = 1500;

    // Đất nổ lúc chui lên: vùng gây choáng quanh Omukade (lệch ngang / dọc tối đa)
    private static final double STUN_RADIUS_X = GamePanel.TILE_SIZE * 1.3;
    private static final double STUN_RADIUS_Y = GamePanel.TILE_SIZE * 0.9;
    private static final long STUN_DURATION_MS = 1200;

    // Đòn vồ: vùng trúng nằm phía trước đầu Omukade
    private static final double STRIKE_FORWARD = GamePanel.TILE_SIZE * 0.8;
    private static final double STRIKE_RADIUS_X = GamePanel.TILE_SIZE * 1.6;
    private static final double STRIKE_RADIUS_Y = GamePanel.TILE_SIZE * 0.8;

    // ==========================================
    // 4. CHẢY MÁU  [CHẢY MÁU]
    // ==========================================

    // Đòn vồ trúng thì Player chảy máu: mất BLEED_DAMAGE_PER_TICK máu mỗi BLEED_TICK_MS,
    // kéo dài BLEED_DURATION_MS.
    //
    // CHÚ Ý: bạn viết "0.5 máu mỗi 1ms trong 3s" - như vậy là 1500 máu, giết Player ngay.
    // Mình đặt mặc định 0.5 máu mỗi 1000ms (1 giây). Nếu đúng ý bạn là 1ms thì đổi
    // BLEED_TICK_MS = 1.
    //
    // Phần chảy máu được tính ngay trong Omukade nên chạy được luôn, không cần sửa Player.
    // Máu lẻ được cộng dồn và chỉ trừ khi đủ 1 máu (Player.takeDamage nhận số nguyên).
    private static final double BLEED_DAMAGE_PER_TICK = 0.5;
    private static final long BLEED_TICK_MS = 1000;
    private static final long BLEED_DURATION_MS = 3000;

    private long bleedUntil = 0;
    private long bleedNextTick = 0;
    private double bleedPending = 0;

    // ==========================================
    // 5. TRẠNG THÁI HÀNH ĐỘNG
    // ==========================================

    // Monster.state chỉ dùng IDLE (chờ) / CHASE / HURT / DEAD. Vòng truy đuổi của Omukade:
    //   BURROW (chui xuống) -> UNDERGROUND (ẩn, rồi báo trước) -> EMERGE (chui lên ở chỗ Player,
    //   gây choáng, vồ) -> REST (đứng yên) -> lại BURROW...
    private enum Action { NONE, BURROW, UNDERGROUND, EMERGE, REST }

    private Action action = Action.NONE;
    private long actionStart = 0;

    // Dùng trong UNDERGROUND: đã khóa chỗ chui lên chưa. Trong EMERGE: mốc đã làm
    private boolean targetLocked = false;
    private boolean stunDone = false;
    private boolean strikeDone = false;

    // Chỗ sẽ chui lên (tọa độ ô của Player lúc khóa)
    private int targetX = 0;
    private int targetY = 0;

    private boolean stunWarned = false;

    // ==========================================
    // 6. CONSTRUCTOR
    // ==========================================

    public Omukade(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 1, 220, 18);
    }

    public Omukade(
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

        this.hurtDuration = HURT.length * HURT_FRAME_MS;
        this.deathAnimationDuration =
                DEAD.length * DEAD_FRAME_MS + DEAD_HOLD_MS + BLINK_TIME_MS;

        loadOmukadeSprites();
         // Hitbox ôm sát model: tự đo từ frame idle
        if (sheet != null) {
            fitCombatHitboxToSheet(sheet, IDLE, DRAW_SCALE, 1.0);
        }
    }

    // ==========================================
    // 7. TẢI SPRITE
    // ==========================================

    private void loadOmukadeSprites() {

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

            System.out.println("Omukade sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite Omukade: " + e.getMessage());
        }
    }

    private InputStream openImage(String fileName) throws IOException {

        // 1) Trong classpath (res được đánh dấu là Resources Root)
        String[] resourcePaths = {
                "/" + SPRITE_FOLDER + "/" + fileName,
                "/res/" + SPRITE_FOLDER + "/" + fileName
        };

        for (String resource : resourcePaths) {
            InputStream stream = getClass().getResourceAsStream(resource);
            if (stream != null) {
                return stream;
            }
        }

        // 2) Trên ổ đĩa, tính từ thư mục chạy chương trình
        Path[] diskPaths = {
                Path.of("res", "Monster", "Omukade", fileName),
                Path.of("src", "res", "Monster", "Omukade", fileName),
                Path.of("Monster", "Omukade", fileName)
        };

        StringBuilder tried = new StringBuilder();

        for (Path path : diskPaths) {
            if (Files.isRegularFile(path)) {
                return Files.newInputStream(path);
            }
            tried.append("\n  - ").append(path.toAbsolutePath());
        }

        throw new IOException("Không tìm thấy " + fileName + ". Đã thử:" + tried);
    }

    // ==========================================
    // 8. TIỆN ÍCH
    // ==========================================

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
            stateStartTime = now();
        }
    }

    private static int[] clampFrame(int[][] anim, long index) {
        return anim[(int) Math.max(0, Math.min(index, anim.length - 1))];
    }

    private static int[] loopFrame(int[][] anim, long index) {
        return anim[(int) (index % anim.length)];
    }

    // Player có nằm trong vùng elip (trên mặt đất) tâm centerX, quanh hàng của Omukade không
    private boolean playerInEllipse(double centerX, double radiusX, double radiusY) {

        double nx = (playerCenterX() - centerX) / radiusX;
        double ny = getFeetDy() / radiusY;

        return nx * nx + ny * ny <= 1.0;
    }

    // >>>>>>>>>> [STUN] <<<<<<<<<<
    // Làm choáng Player. Mình không có file Player nên gọi qua reflection:
    // khi bạn thêm vào Player hàm  public void stun(long durationMs)  là tự có tác dụng.
    // Chưa có thì chỉ in một dòng cảnh báo, không gây lỗi biên dịch.
    private void stunPlayer(long durationMs) {

        try {

            getPlayer().getClass()
                    .getMethod("stun", long.class)
                    .invoke(getPlayer(), durationMs);

        } catch (ReflectiveOperationException e) {

            if (!stunWarned) {
                stunWarned = true;
                System.err.println(
                        "Player chưa có hàm  public void stun(long durationMs)  nên Omukade chưa gây choáng."
                );
            }
        }
    }

    // ==========================================
    // 9. CHẢY MÁU CỦA PLAYER  [CHẢY MÁU]
    // ==========================================

    private void startBleed(long now) {

        bleedUntil = now + BLEED_DURATION_MS;
        bleedNextTick = now + BLEED_TICK_MS;
        bleedPending = 0;
    }

    // Gọi mỗi lần update (kể cả khi Omukade đang chui, bị đánh hay vừa chết)
    private void processBleed(long now) {

        while (bleedNextTick > 0 && bleedNextTick <= bleedUntil && now >= bleedNextTick) {

            bleedPending += BLEED_DAMAGE_PER_TICK;
            bleedNextTick += BLEED_TICK_MS;
        }

        if (bleedPending >= 1) {

            int whole = (int) bleedPending;
            bleedPending -= whole;

            getPlayer().takeDamage(whole);
        }

        // Hết thời gian chảy máu: dừng hẳn
        if (bleedNextTick > bleedUntil) {
            bleedNextTick = 0;
            bleedPending = 0;
        }
    }

    // ==========================================
    // 10. BẮT ĐẦU / KẾT THÚC HÀNH ĐỘNG
    // ==========================================

    private void startAction(Action next, long now) {

        action = next;
        actionStart = now;

        targetLocked = false;
        stunDone = false;
        strikeDone = false;

        if (next == Action.BURROW) {
            updateFacingDirection();
            updateSide();
        }
    }

    private void endRest(long now) {

        action = Action.NONE;

        // Đứng yên xong: quay lại truy đuổi (update sẽ cho chui xuống đất tiếp)
        state = MonsterState.CHASE;
        lastState = MonsterState.CHASE;
        stateStartTime = now;
    }

    // ==========================================
    // 11. CẬP NHẬT TỪNG HÀNH ĐỘNG
    // ==========================================

    private void updateAction(long now) {

        long elapsed = now - actionStart;

        switch (action) {

            case BURROW:
                // Chui xuống xong thì biến mất
                if (elapsed >= BURROW_TOTAL_MS) {
                    startAction(Action.UNDERGROUND, now);
                }
                break;

            case UNDERGROUND:
                updateUnderground(now, elapsed);
                break;

            case EMERGE:
                updateEmerge(now, elapsed);
                break;

            case REST:
                // Đứng yên, quay mặt theo Player
                updateFacingDirection();
                updateSide();

                if (elapsed >= REST_MS) {
                    endRest(now);
                }
                break;

            case NONE:
            default:
                break;
        }
    }

    // Ẩn dưới đất; hết UNDERGROUND_MS thì khóa chỗ chui lên (hiện vòng báo trước),
    // hết thời gian báo trước thì chui lên ở chỗ đó
    private void updateUnderground(long now, long elapsed) {

        if (elapsed < UNDERGROUND_MS) {
            return;
        }

        if (!targetLocked) {

            targetLocked = true;

            // Chỗ Player đang đứng lúc này
            targetX = (int) Math.round(getPlayer().getX());
            targetY = (int) Math.round(getPlayer().getY());
        }

        if (elapsed >= UNDERGROUND_MS + EMERGE_WARNING_MS) {

            // Chui lên ở chỗ đã khóa
            x = targetX;
            y = targetY;

            startAction(Action.EMERGE, now);

            updateFacingDirection();
            updateSide();
        }
    }

    private void updateEmerge(long now, long elapsed) {

        int index = (int) (elapsed / EMERGE_FRAME_MS);

        // Cho tới lúc vồ thì đầu luôn quay theo Player
        if (!strikeDone) {
            updateFacingDirection();
            updateSide();
        }

        // Đất nổ lúc chui lên: Player đang đứng gần thì bị choáng
        if (!stunDone && index >= EMERGE_STUN_FRAME) {

            stunDone = true;

            // >>>>>>>>>> [STUN] <<<<<<<<<<
            if (playerInEllipse(bodyCenterX(), STUN_RADIUS_X, STUN_RADIUS_Y)) {
                stunPlayer(STUN_DURATION_MS);
            }
        }

        // Vồ: trúng thì gây sát thương và khiến Player chảy máu
        if (!strikeDone && index >= EMERGE_STRIKE_FRAME) {

            strikeDone = true;

            double strikeCenterX = bodyCenterX() + forward() * STRIKE_FORWARD;

            if (playerInEllipse(strikeCenterX, STRIKE_RADIUS_X, STRIKE_RADIUS_Y)) {

                getPlayer().takeDamage(getCurrentAttackDamage());

                // [CHẢY MÁU]
                startBleed(now);
            }
        }

        // Thu về xong thì đứng yên một lúc
        if (elapsed >= EMERGE_TOTAL_MS) {
            startAction(Action.REST, now);
        }
    }

    // ==========================================
    // 12. NHẬN SÁT THƯƠNG
    // ==========================================

    // Không nhận sát thương khi đã chìm xuống đất, và mấy frame đầu lúc chui lên
    private boolean isUntargetable() {

        long elapsed = now() - actionStart;

        switch (action) {

            case BURROW:
                return elapsed / BURROW_FRAME_MS >= BURROW_UNTARGETABLE_FROM;

            case UNDERGROUND:
                return true;

            case EMERGE:
                return elapsed / EMERGE_FRAME_MS < EMERGE_UNTARGETABLE_FRAMES;

            default:
                return false;
        }
    }

    @Override
    public void takeDamage(int damage) {

        if (damage <= 0 || hp <= 0) {
            return;
        }

        // Đòn kết liễu tối thượng / Debug kill phá vỡ mọi trạng thái bất tử
        if (damage >= 99999) {
            action = Action.NONE;
            super.takeDamage(damage);
            return;
        }

        if (isUntargetable()) {
            return;
        }

        hp -= damage;

        long now = now();

        if (hp <= 0) {

            hp = 0;
            state = MonsterState.DEAD;
            deathStartTime = now;

            action = Action.NONE;

            return;
        }

        // Sát thương thường không làm ngắt di chuyển hay hành động hiện tại.
    }

    // ==========================================
    // 13. UPDATE
    // ==========================================

    @Override
    public void onUpdate() {

        // Chảy máu chạy độc lập với Omukade  [CHẢY MÁU]
        processBleed(now());

        // Monster.update() lo: đồng hồ game, pause, chết, choáng/trói/đẩy lùi
        super.onUpdate();
    }

    @Override
    protected void updateBehavior() {

        long now = now();

        // Đang làm một hành động (chui xuống / chui lên / nghỉ): không bị ngắt
        if (action != Action.NONE) {
            updateAction(now);
            return;
        }

        // IDLE / PATROL / HURT: để Monster lo (đứng nghỉ, đi tuần, phát hiện Player...)
        if (state == MonsterState.IDLE
                || state == MonsterState.PATROL
                || state == MonsterState.HURT) {

            super.updateBehavior();
            updateSide();
            syncStateTime();
        }

        // Đã phát hiện Player (hoặc hết choáng): chui xuống đất rồi chui lên ở chỗ Player
        if (state == MonsterState.CHASE) {
            startAction(Action.BURROW, now);
        }
    }

    // ==========================================
    // 14. VÙNG TẤN CÔNG
    // ==========================================

    // Omukade không đi bộ và tự quyết định khi nào đánh, nên không cho Monster chuyển sang ATTACK
    @Override
    protected boolean isPlayerInAttackRange() {
        return false;
    }

    // ==========================================
    // 15. CHỌN FRAME HIỆN TẠI
    // ==========================================

    // Trả về null khi Omukade đang ẩn dưới đất (không vẽ)
    private int[] getCurrentFrame(long now) {

        if (state == MonsterState.DEAD) {
            return clampFrame(DEAD, (now - deathStartTime) / DEAD_FRAME_MS);
        }

        long elapsed = now - actionStart;

        switch (action) {

            case BURROW:
                return clampFrame(BURROW, elapsed / BURROW_FRAME_MS);

            case UNDERGROUND:
                return null;

            case EMERGE:
                return clampFrame(EMERGE, elapsed / EMERGE_FRAME_MS);

            case REST:
                return loopFrame(IDLE, elapsed / IDLE_FRAME_MS);

            case NONE:
            default:
                break;
        }

        if (state == MonsterState.HURT) {

            long hurtElapsed = now - hurtStartTime;

            return clampFrame(HURT, hurtElapsed * HURT.length / hurtDuration);
        }

        return loopFrame(IDLE, (now - stateStartTime) / IDLE_FRAME_MS);
    }

    // ==========================================
    // 16. DRAW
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

        // Pixel-art: giữ nét, không làm mờ
        g2.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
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

    // Vòng đất nứt báo trước chỗ Omukade sẽ chui lên
    private void drawWarning(Graphics2D g2, long now) {

        long warning = now - actionStart - UNDERGROUND_MS;

        if (!targetLocked || warning < 0 || warning >= EMERGE_WARNING_MS) {
            return;
        }

        int tileSize = GamePanel.TILE_SIZE;

        double groundX = targetX + tileSize / 2.0;
        double groundY = targetY + tileSize + GROUND_OFFSET;

        // Nhấp nháy nhanh dần
        float a = (float) (0.30 + 0.20 * Math.sin(warning / 40.0));

        Composite old = g2.getComposite();

        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, a))));
        g2.setColor(new Color(120, 70, 30));

        int rx = (int) Math.round(STUN_RADIUS_X);
        int ry = (int) Math.round(STUN_RADIUS_Y);

        g2.fillOval(
                (int) Math.round(groundX - rx),
                (int) Math.round(groundY - tileSize * 0.15 - ry),
                rx * 2,
                ry * 2
        );

        g2.setComposite(old);
    }

    @Override
    public void draw(Graphics2D g2) {

        // Không tải được sprite thì vẽ hình tròn mặc định để vẫn thấy quái
        if (!spritesLoaded) {
            super.draw(g2);
            return;
        }

        long now = now();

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

        // frame == null: đang ẩn dưới đất, không vẽ thân
        if (frame != null) {

            int tileSize = GamePanel.TILE_SIZE;

            // Điểm neo ở mặt đất dưới Omukade
            double groundX = x + tileSize / 2.0;
            double groundY = y + tileSize + GROUND_OFFSET;

            drawFrame(g2, frame, groundX, groundY);
        }

        if (action == Action.UNDERGROUND) {
            drawUnscaled(g2, gg -> drawWarning(gg, now));   // vong bao nam o toa do the gioi
        }
    }
}