package entity;

import Main.GamePanel;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import javax.imageio.ImageIO;

public class DarkElf extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * DarkElf dùng 7 ảnh, đặt trong res/Monster/DarkElf/:
     *
     *   Idle_1.png    10 frame 140x140 - đứng yên (IDLE)
     *   Walk.png       8 frame 140x140 - đi (CHASE)
     *   Hurt_1.png     3 frame 140x140 - bị đánh
     *   Dead_1.png    18 frame 140x140 - chết
     *   Attack_1.png  13 frame 140x140 - niệm phép và phóng cầu phép
     *   Moving.png     4 frame  50x50  - quả cầu phép đang bay (đầu mũi sang phải)
     *   Explode.png    7 frame  50x50  - vụ nổ khi cầu phép trúng / hết tầm
     *
     * Đòn đánh (Attack_1.png):
     *   frame 0-7  : giơ gậy lên, tích phép
     *   frame 8-9  : đưa gậy ra phía trước, quả cầu bùng lên ở đầu gậy
     *   frame 9    : cầu phép THẬT rời gậy, bay về phía Player (góc bắn bị giới hạn
     *                như Worm, xem clampFireAngle)
     *   frame 10-12: thu gậy về
     *
     * Trong frame 10-12 sprite gốc có sẵn một vệt phép bay sang phải. Vệt đó luôn
     * bay ngang nên bị bỏ đi lúc tải (chỉ giữ phần thân + gậy), vì cầu phép thật
     * đã bay tới Player theo mọi hướng.
     *
     * Sprite gốc quay sang PHẢI. Hướng TRÁI được lật ngang lúc vẽ
     * (không tạo thêm bản sao frame nên tốn ít bộ nhớ).
     */

    private static final String SPRITE_FOLDER = "Monster/DarkElf";

    private static final String IDLE_FILE = "Idle.png";
    private static final String WALK_FILE = "Walk.png";
    private static final String HURT_FILE = "Hurt.png";
    private static final String DEAD_FILE = "Dead.png";
    private static final String ATTACK_FILE = "Attack.png";
    private static final String MOVING_FILE = "Moving.png";
    private static final String EXPLODE_FILE = "Explode.png";

    private static final int FRAME_SIZE = 140;
    private static final int FX_SIZE = 50;

    private static final int IDLE_COUNT = 10;
    private static final int WALK_COUNT = 8;
    private static final int HURT_COUNT = 3;
    private static final int DEAD_COUNT = 18;
    private static final int ATTACK_COUNT = 13;
    private static final int MOVING_COUNT = 4;
    private static final int EXPLODE_COUNT = 7;

    // Vị trí thân trong frame 140x140: giữa thân ở cột 70, mặt đất ở dòng 97
    private static final int ANCHOR_X = 70;
    private static final int GROUND_Y = 97;

    // Từ frame này trở đi bỏ vệt phép bay ngang có sẵn trong sprite
    private static final int ATTACK_CLEAN_FIRST_FRAME = 10;

    // Khi tách vệt phép khỏi thân: các điểm ảnh cách nhau không quá ngần này (px)
    // vẫn được coi là cùng một khối với thân
    private static final int CLEAN_GAP = 3;

    // Đầu gậy trong frame gốc lúc phóng (frame 9): cách giữa thân 36 px,
    // cao 42 px so với mặt đất
    private static final int MUZZLE_DX = 36;
    private static final int MUZZLE_UP = 42;

    // Đầu mũi cầu phép trong Moving.png (cột 37, dòng giữa 25): điểm neo khi xoay
    private static final int MOVING_HEAD_X = 37;
    private static final int MOVING_CENTER_Y = 25;

    // Tâm vụ nổ trong Explode.png
    private static final int EXPLODE_CENTER_X = 28;
    private static final int EXPLODE_CENTER_Y = 24;

    // Sprite dùng chung cho mọi DarkElf, chỉ tải một lần
    private static BufferedImage[] idleFrames;
    private static BufferedImage[] walkFrames;
    private static BufferedImage[] hurtFrames;
    private static BufferedImage[] deadFrames;
    private static BufferedImage[] attackFrames;
    private static BufferedImage[] movingFrames;
    private static BufferedImage[] explodeFrames;

    private static boolean spritesLoaded = false;
    private static boolean loadAttempted = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 110;
    private static final long WALK_FRAME_MS = 80;

    private static final long HURT_TIME_MS = 300;

    // Đòn niệm phép: 13 frame x 70ms = 910ms.
    // Cầu phép rời gậy ở đầu frame 9 (mốc 630ms); 560ms đầu là thời gian
    // giơ gậy tích phép để Player kịp phản ứng
    private static final long ATTACK_FRAME_MS = 70;
    private static final int ATTACK_FIRE_FRAME = 9;
    private static final long ATTACK_FIRE_MS = ATTACK_FIRE_FRAME * ATTACK_FRAME_MS;
    private static final long ATTACK_TOTAL_MS = ATTACK_COUNT * ATTACK_FRAME_MS;

    // Nghỉ giữa hai đòn
    private static final long ATTACK_PAUSE_MS = 600;

    private static final long MOVING_FRAME_MS = 60;
    private static final long EXPLODE_FRAME_MS = 70;

    // Chết: 18 frame, nằm yên thêm DEAD_HOLD_MS rồi nhấp nháy BLINK_TIME_MS
    private static final long DEAD_FRAME_MS = 70;
    private static final long DEAD_HOLD_MS = 500;
    private static final long BLINK_TIME_MS = 600;

    // ==========================================
    // 3. HIỂN THỊ, TẦM ĐÁNH, CẦU PHÉP
    // ==========================================

    // Thân gốc cao ~53 px: phóng 1.5 lần
    private static final double DRAW_SCALE = 0.75;

    // Cầu phép và vụ nổ phóng to riêng cho dễ nhìn
    private static final double PROJECTILE_SCALE = 3.0;
    private static final double EXPLODE_SCALE = 2.0;

    private static final int GROUND_OFFSET = 0;

    // Tầm phát hiện = tầm niệm phép (xa hơn quái thường, vốn phát hiện ở 200 px)
    private static final double CAST_RANGE = GamePanel.TILE_SIZE * 6;

    // Player phải chạy ra xa hơn mức này thì DarkElf mới ngừng niệm phép (tránh nhấp nháy)
    private static final double ATTACK_LEAVE_RANGE = CAST_RANGE * 1.15;

    // Cầu phép: tốc độ (pixel mỗi lần update, như Worm), tầm bay tối đa, bán kính trúng Player
    private static final double PROJECTILE_SPEED = 6.0;
    private static final double PROJECTILE_MAX_TRAVEL = CAST_RANGE * 1.3;
    private static final double PROJECTILE_HIT_RADIUS = GamePanel.TILE_SIZE * 0.4;

    // Giới hạn góc bắn (độ, hệ toán học: 0 = sang phải, 90 = lên, 180 = sang trái, 270 = xuống).
    // Vùng cấm: (60, 120) hướng lên và (240, 300) hướng xuống.
    private static final double UP_LIMIT_RIGHT = 60;
    private static final double UP_LIMIT_LEFT = 120;
    private static final double DOWN_LIMIT_LEFT = 240;
    private static final double DOWN_LIMIT_RIGHT = 300;

    // ==========================================
    // 4. TRẠNG THÁI RIÊNG
    // ==========================================

    private boolean attacking = false;
    private long attackStartTime = 0;
    private long attackEndTime = 0;
    private boolean fired = false;

    // Cầu phép đang bay và vụ nổ: dùng danh sách như Worm nên nhiều quả có thể
    // cùng bay một lúc (quả cũ vẫn bay tiếp khi DarkElf đã niệm quả mới)
    private static class Projectile {
        double x, y;
        final double vx, vy;
        final double angle;
        final long startTime;
        double traveled = 0;

        Projectile(double x, double y, double vx, double vy, long startTime) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.angle = Math.atan2(vy, vx);
            this.startTime = startTime;
        }
    }

    private static class Impact {
        final double x, y;
        final long startTime;

        Impact(double x, double y, long startTime) {
            this.x = x;
            this.y = y;
            this.startTime = startTime;
        }
    }

    private final List<Projectile> projectiles = new ArrayList<>();
    private final List<Impact> impacts = new ArrayList<>();

    // DarkElf đang quay sang trái hay phải
    private boolean facingLeft = false;

    // ==========================================
    // 5. CONSTRUCTOR
    // ==========================================

    public DarkElf(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 1, 70, 12);
    }

    public DarkElf(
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

        // Thời gian choáng
        this.hurtDuration = HURT_TIME_MS;

        // Thời gian tồn tại sau khi chết
        this.deathAnimationDuration =
                DEAD_COUNT * DEAD_FRAME_MS
                + DEAD_HOLD_MS
                + BLINK_TIME_MS;

        loadSpritesOnce();

        // Hitbox ôm sát model: tự đo từ frame idle (frame chưa phóng to)
        if (idleFrames != null && idleFrames.length > 0) {
            fitCombatHitboxToSprite(
                    idleFrames,
                    ANCHOR_X,
                    GROUND_Y,
                    DRAW_SCALE,
                    1.0
            );
        }
    }

    // ==========================================
    // 6. TẢI SPRITE
    // ==========================================

    private static synchronized void loadSpritesOnce() {

        if (loadAttempted) {
            return;
        }

        loadAttempted = true;

        try {

            idleFrames = loadStrip(IDLE_FILE, IDLE_COUNT, FRAME_SIZE);
            walkFrames = loadStrip(WALK_FILE, WALK_COUNT, FRAME_SIZE);
            hurtFrames = loadStrip(HURT_FILE, HURT_COUNT, FRAME_SIZE);
            deadFrames = loadStrip(DEAD_FILE, DEAD_COUNT, FRAME_SIZE);
            attackFrames = loadStrip(ATTACK_FILE, ATTACK_COUNT, FRAME_SIZE);
            movingFrames = loadStrip(MOVING_FILE, MOVING_COUNT, FX_SIZE);
            explodeFrames = loadStrip(EXPLODE_FILE, EXPLODE_COUNT, FX_SIZE);

            // Bỏ vệt phép bay ngang có sẵn ở các frame cuối của đòn niệm phép
            for (int i = ATTACK_CLEAN_FIRST_FRAME; i < ATTACK_COUNT; i++) {
                attackFrames[i] = keepMainBody(attackFrames[i]);
            }

            spritesLoaded = true;

            System.out.println("DarkElf sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite DarkElf: " + e.getMessage());
        }
    }

    private static InputStream openImage(String fileName) throws IOException {

        InputStream stream = DarkElf.class.getResourceAsStream(
                "/" + SPRITE_FOLDER + "/" + fileName
        );

        if (stream != null) {
            return stream;
        }

        Path path = Path.of("res", "Monster", "DarkElf", fileName);

        if (Files.isRegularFile(path)) {
            return Files.newInputStream(path);
        }

        throw new IOException(
                "Không tìm thấy " + fileName + " tại " + path.toAbsolutePath()
        );
    }

    // Đọc một ảnh dải ngang rồi cắt thành các frame vuông frameSize x frameSize
    private static BufferedImage[] loadStrip(
            String fileName,
            int frameCount,
            int frameSize
    ) throws IOException {

        BufferedImage strip;

        try (InputStream stream = openImage(fileName)) {
            strip = ImageIO.read(stream);
        }

        if (strip == null) {
            throw new IOException(fileName + " không phải ảnh hợp lệ");
        }

        if (strip.getWidth() < frameSize * frameCount
                || strip.getHeight() < frameSize) {

            throw new IOException(
                    fileName + " quá nhỏ. Yêu cầu tối thiểu "
                    + (frameSize * frameCount) + "x" + frameSize
                    + ", thực tế "
                    + strip.getWidth() + "x" + strip.getHeight()
            );
        }

        BufferedImage[] frames = new BufferedImage[frameCount];

        for (int i = 0; i < frameCount; i++) {
            frames[i] = strip.getSubimage(i * frameSize, 0, frameSize, frameSize);
        }

        return frames;
    }

    // Chỉ giữ khối điểm ảnh lớn nhất (thân + gậy), bỏ các mảnh rời như vệt phép bay.
    // Các điểm ảnh cách nhau không quá CLEAN_GAP vẫn tính là liền một khối.
    private static BufferedImage keepMainBody(BufferedImage src) {

        int w = src.getWidth();
        int h = src.getHeight();

        int[] label = new int[w * h];
        List<Integer> sizes = new ArrayList<>();

        int next = 0;

        for (int start = 0; start < w * h; start++) {

            if (label[start] != 0 || !isSolid(src, start % w, start / w)) {
                continue;
            }

            next++;
            int count = 0;

            ArrayDeque<Integer> queue = new ArrayDeque<>();
            queue.add(start);
            label[start] = next;

            while (!queue.isEmpty()) {

                int cur = queue.poll();
                count++;

                int cx = cur % w;
                int cy = cur / w;

                for (int dy = -CLEAN_GAP; dy <= CLEAN_GAP; dy++) {
                    for (int dx = -CLEAN_GAP; dx <= CLEAN_GAP; dx++) {

                        int nx = cx + dx;
                        int ny = cy + dy;

                        if (nx < 0 || ny < 0 || nx >= w || ny >= h) {
                            continue;
                        }

                        int ni = ny * w + nx;

                        if (label[ni] == 0 && isSolid(src, nx, ny)) {
                            label[ni] = next;
                            queue.add(ni);
                        }
                    }
                }
            }

            sizes.add(count);
        }

        if (sizes.isEmpty()) {
            return src;
        }

        int best = 1;

        for (int i = 1; i <= sizes.size(); i++) {
            if (sizes.get(i - 1) > sizes.get(best - 1)) {
                best = i;
            }
        }

        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (label[y * w + x] == best) {
                    out.setRGB(x, y, src.getRGB(x, y));
                }
            }
        }

        return out;
    }

    private static boolean isSolid(BufferedImage image, int x, int y) {
        return (image.getRGB(x, y) >>> 24) > 8;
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
    // 8. UPDATE
    // ==========================================

    @Override
    public void onUpdate() {

        long now = now();

        // Chết: cầu phép đang bay biến mất, vụ nổ đang chạy thì chạy nốt
        if (state == MonsterState.DEAD || hp <= 0) {
            projectiles.clear();
            updateProjectiles(now);
            return;
        }

        // Cầu phép đã bắn ra luôn bay tiếp, dù DarkElf đang ở trạng thái nào
        updateProjectiles(now);

        // Cập nhật góc nhìn; đang niệm phép thì khóa hướng trái/phải
        // để cầu phép không bị quay đầu giữa chừng
        updateFacingDirection();

        if (!attacking) {
            updateSide();
        }

        if (state == MonsterState.IDLE) {

            // Phát hiện Player trong tầm niệm phép
            if (distanceToPlayer() <= CAST_RANGE) {
                state = MonsterState.CHASE;
                speed = chaseSpeed;
            }

        } else if (state == MonsterState.ATTACK) {

            if (updateCombatEffects(FRAME_MS / 1000.0)) {
                return;
            }

            // Monster.attackPlayer() là private và đánh ngay lập tức nên
            // DarkElf tự xử lý đòn niệm phép để cầu phép bay ra đúng lúc
            updateAttack();

        } else {

            // Dùng AI chung khi không niệm; sát thương thường không ngắt cast.
            attacking = false;
            super.onUpdate();
        }
    }

    // ==========================================
    // 9. ĐÒN NIỆM PHÉP
    // ==========================================

    private void updateAttack() {

        long now = now();

        // Đang nghỉ giữa hai đòn
        if (!attacking) {

            // Player chạy quá xa thì quay lại đuổi
            if (distanceToPlayer() > ATTACK_LEAVE_RANGE) {
                state = MonsterState.CHASE;
                speed = chaseSpeed;
                return;
            }

            if (now - attackEndTime >= ATTACK_PAUSE_MS) {
                attacking = true;
                attackStartTime = now;
                fired = false;
            }

            return;
        }

        long elapsed = now - attackStartTime;

        // Đến frame phóng thì cầu phép rời gậy
        if (!fired && elapsed >= ATTACK_FIRE_MS) {
            fired = true;
            shootProjectile(now);
        }

        if (elapsed >= ATTACK_TOTAL_MS) {
            attacking = false;
            attackEndTime = now;
        }
    }

    // ==========================================
    // 10. CẦU PHÉP (BẮN GIỐNG WORM)
    // ==========================================

    private double distanceToPlayer() {

        double dx = getPlayer().getX() - x;
        double dy = getPlayer().getY() - y;

        return Math.sqrt(dx * dx + dy * dy);
    }

    // Đầu gậy (nơi cầu phép bay ra), phụ thuộc hướng nhìn
    private double muzzleX() {

        double centerX = x + GamePanel.TILE_SIZE / 2.0;
        double offset = MUZZLE_DX * DRAW_SCALE;

        return facingLeft ? centerX - offset : centerX + offset;
    }

    private double muzzleY() {

        double groundY = y + GamePanel.TILE_SIZE + GROUND_OFFSET;

        return groundY - MUZZLE_UP * DRAW_SCALE;
    }

    // Đưa góc về vùng được phép:
    //   [-60; 60] và [120; 240] giữ nguyên
    //   (60; 90) -> 60     [90; 120) -> 120    (góc phần tư I và II)
    //   (240; 270) -> 240  [270; 300) -> 300   (góc phần tư III và IV)
    // Đúng 90 hoặc 270 độ thì chọn phía DarkElf đang nhìn.
    private double clampFireAngle(double deg) {

        deg = ((deg % 360) + 360) % 360;

        if (deg > UP_LIMIT_RIGHT && deg < UP_LIMIT_LEFT) {

            if (deg < 90) return UP_LIMIT_RIGHT;
            if (deg > 90) return UP_LIMIT_LEFT;

            return facingLeft ? UP_LIMIT_LEFT : UP_LIMIT_RIGHT;
        }

        if (deg > DOWN_LIMIT_LEFT && deg < DOWN_LIMIT_RIGHT) {

            if (deg < 270) return DOWN_LIMIT_LEFT;
            if (deg > 270) return DOWN_LIMIT_RIGHT;

            return facingLeft ? DOWN_LIMIT_LEFT : DOWN_LIMIT_RIGHT;
        }

        return deg;
    }

    // Bắn về phía Player tại thời điểm phóng, góc bị giới hạn bởi clampFireAngle.
    // Bay thẳng, không đuổi theo, nên Player di chuyển là né được.
    private void shootProjectile(long now) {

        int tile = GamePanel.TILE_SIZE;

        double startX = muzzleX();
        double startY = muzzleY();

        double targetX = getPlayer().getX() + tile / 2.0;
        double targetY = getPlayer().getY() + tile / 2.0;

        double dx = targetX - startX;
        double dy = targetY - startY;

        double angleDeg;

        if (Math.sqrt(dx * dx + dy * dy) < 1) {
            // Player ngay sát đầu gậy: bắn theo hướng nhìn
            angleDeg = facingLeft ? 180 : 0;
        } else {
            // Trục y màn hình hướng xuống nên đảo dấu dy để có góc toán học
            angleDeg = clampFireAngle(Math.toDegrees(Math.atan2(-dy, dx)));
        }

        double rad = Math.toRadians(angleDeg);

        double vx = Math.cos(rad) * PROJECTILE_SPEED;
        double vy = -Math.sin(rad) * PROJECTILE_SPEED;

        projectiles.add(new Projectile(startX, startY, vx, vy, now));
    }

    private void updateProjectiles(long now) {

        int tile = GamePanel.TILE_SIZE;

        double playerX = getPlayer().getX() + tile / 2.0;
        double playerY = getPlayer().getY() + tile / 2.0;

        Iterator<Projectile> it = projectiles.iterator();

        while (it.hasNext()) {

            Projectile p = it.next();

            p.x += p.vx;
            p.y += p.vy;
            p.traveled += PROJECTILE_SPEED;

            double dx = playerX - p.x;
            double dy = playerY - p.y;

            // Trúng Player: gây sát thương rồi nổ
            if (Math.sqrt(dx * dx + dy * dy) <= PROJECTILE_HIT_RADIUS) {

                getPlayer().takeDamage(getCurrentAttackDamage());
                impacts.add(new Impact(p.x, p.y, now));
                it.remove();
                continue;
            }

            // Hết tầm: nổ tại chỗ (không gây sát thương)
            if (p.traveled >= PROJECTILE_MAX_TRAVEL) {

                impacts.add(new Impact(p.x, p.y, now));
                it.remove();
            }
        }

        long impactDuration = EXPLODE_COUNT * EXPLODE_FRAME_MS;

        impacts.removeIf(e -> now - e.startTime >= impactDuration);
    }

    // ==========================================
    // 11. VÙNG TẤN CÔNG
    // ==========================================

    // Không ghi đè requiresFeetAlignment() (giống Worm): vì góc bắn bị giới hạn nên
    // DarkElf phải căn hàng với Player (Monster lo) rồi mới niệm phép.
    //
    // Đứng từ xa: vào tầm niệm phép là dừng lại (căn hàng nếu cần) và niệm phép
    @Override
    protected boolean isPlayerInAttackRange() {
        return distanceToPlayer() <= CAST_RANGE;
    }

    // ==========================================
    // 12. CHỌN FRAME HIỆN TẠI
    // ==========================================

    private static int clamp(int index, int length) {
        return Math.max(0, Math.min(index, length - 1));
    }

    private BufferedImage getCurrentFrame(long now) {

        switch (state) {

            case CHASE:
                return walkFrames[(int) ((now / WALK_FRAME_MS) % walkFrames.length)];

            case ATTACK: {

                if (attacking) {

                    int index = (int) ((now - attackStartTime) / ATTACK_FRAME_MS);

                    return attackFrames[clamp(index, attackFrames.length)];
                }

                // Nghỉ giữa hai đòn
                return idleFrames[(int) ((now / IDLE_FRAME_MS) % idleFrames.length)];
            }

            case HURT: {

                // Tính từ lần trúng đòn gần nhất
                long hurtElapsed = now - hurtStartTime;

                int index = (int) (hurtElapsed * hurtFrames.length / hurtDuration);

                return hurtFrames[clamp(index, hurtFrames.length)];
            }

            case DEAD: {

                int index = (int) ((now - deathStartTime) / DEAD_FRAME_MS);

                // Phát hết animation rồi giữ nguyên frame cuối (nằm trên đất)
                return deadFrames[clamp(index, deadFrames.length)];
            }

            case IDLE:
            default:
                return idleFrames[(int) ((now / IDLE_FRAME_MS) % idleFrames.length)];
        }
    }

    // ==========================================
    // 13. DRAW
    // ==========================================

    @Override
    public void draw(Graphics2D g2) {

        // Không tải được sprite thì vẽ hình mặc định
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

        BufferedImage frame = getCurrentFrame(now);

        int tileSize = GamePanel.TILE_SIZE;

        int w = (int) Math.round(FRAME_SIZE * DRAW_SCALE);
        int h = (int) Math.round(FRAME_SIZE * DRAW_SCALE);

        // Điểm neo ở chân DarkElf, giữa ô
        int centerX = x + tileSize / 2;
        int groundY = y + tileSize + GROUND_OFFSET;

        int anchor = (int) Math.round(ANCHOR_X * DRAW_SCALE);
        int top = groundY - (int) Math.round(GROUND_Y * DRAW_SCALE);

        Object oldHint = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);

        // Giữ nét pixel-art khi phóng to / xoay
        g2.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
        );

        if (facingLeft) {
            // Chiều rộng âm = lật ngang; x là mép PHẢI của ảnh
            g2.drawImage(frame, centerX + anchor, top, -w, h, null);
        } else {
            g2.drawImage(frame, centerX - anchor, top, w, h, null);
        }

        if (state != MonsterState.DEAD) {
            // Dan va vu no nam o toa do the gioi, khong bi phong theo quai
            drawUnscaled(g2, gg -> drawProjectiles(gg, now));
        }

        if (oldHint != null) {
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldHint);
        }
    }

    // Cầu phép đang bay (xoay theo hướng bay) và vụ nổ
    private void drawProjectiles(Graphics2D g2, long now) {

        for (Projectile p : projectiles) {

            int index = (int) (((now - p.startTime) / MOVING_FRAME_MS)
                    % movingFrames.length);

            // Xoay quanh đầu mũi theo hướng bay (ảnh gốc hướng sang phải)
            AffineTransform at = new AffineTransform();
            at.translate(p.x, p.y);
            at.rotate(p.angle);
            at.scale(PROJECTILE_SCALE, PROJECTILE_SCALE);
            at.translate(-MOVING_HEAD_X, -MOVING_CENTER_Y);

            g2.drawImage(movingFrames[index], at, null);
        }

        for (Impact e : impacts) {

            int index = (int) ((now - e.startTime) / EXPLODE_FRAME_MS);

            if (index < explodeFrames.length) {

                AffineTransform at = new AffineTransform();
                at.translate(e.x, e.y);
                at.scale(EXPLODE_SCALE, EXPLODE_SCALE);
                at.translate(-EXPLODE_CENTER_X, -EXPLODE_CENTER_Y);

                g2.drawImage(explodeFrames[index], at, null);
            }
        }
    }
}