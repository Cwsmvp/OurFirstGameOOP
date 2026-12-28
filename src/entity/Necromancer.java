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

import javax.imageio.ImageIO;

public class Necromancer extends Monster {

    // ==========================================
    // 1. SPRITE
    // ==========================================

    /*
     * Necromancer dùng 6 ảnh dải ngang, đặt trong res/Monster/Necromancer/:
     *
     *   Necromancer-Walk.png    10 frame 96x96   - đi (CHASE)
     *   Necromancer-Idle.png    50 frame 96x96   - đứng yên (IDLE, và lúc nghỉ giữa 2 đòn)
     *   Necromancer-Hurt.png     9 frame 96x96   - bị đánh
     *   Necromancer-Dead.png    52 frame 96x96   - chết
     *   Necromancer-Spawn.png   20 frame 128x128 - đòn XA: vụ nổ triệu hồi tại chỗ Player
     *   Necromancer-Attack.png  47 frame 128x128 - đòn GẦN: linh hồn bay tới Player, sát thương lớn + gây choáng
     *
     * Sprite gốc quay sang PHẢI. Hướng TRÁI được lật ngang lúc vẽ
     * (không tạo thêm bản sao frame nên tốn ít bộ nhớ).
     */

    private static final String SPRITE_FOLDER = "Monster/Necromancer";

    private static final String WALK_FILE = "Necromancer-Walk.png";
    private static final String IDLE_FILE = "Necromancer-Idle.png";
    private static final String HURT_FILE = "Necromancer-Hurt.png";
    private static final String DEAD_FILE = "Necromancer-Dead.png";
    private static final String SPAWN_FILE = "Necromancer-Spawn.png";
    private static final String ATTACK_FILE = "Necromancer-Attack.png";

    private static final int SMALL_FRAME = 96;
    private static final int BIG_FRAME = 128;

    private static final int WALK_COUNT = 10;
    private static final int IDLE_COUNT = 50;
    private static final int HURT_COUNT = 9;
    private static final int DEAD_COUNT = 52;
    private static final int SPAWN_COUNT = 20;
    private static final int ATTACK_COUNT = 47;

    // Frame gây sát thương trong từng đòn (đo từ sprite):
    //   Spawn : frame 13 - khối triệu hồi phình to hết cỡ
    //   Attack: frame 34 - quả cầu phép bắt đầu bay ra khỏi gậy
    private static final int SPAWN_HIT_FRAME = 13;
    private static final int ATTACK_HIT_FRAME = 34;

    // ----- Tách frame Spawn thành THÂN và VỤ NỔ -----
    // Trong frame Spawn, thân Necromancer nằm ở cột 0-82, vụ nổ nằm từ cột 83 trở đi.
    // Hai phần được cắt riêng: thân vẽ tại chỗ Necromancer, vụ nổ vẽ tại vị trí Player
    // nên xuất hiện được ở mọi hướng.
    private static final int SPAWN_SPLIT_X = 83;

    // Vụ nổ xuất hiện từ frame 9 đến frame 18
    private static final int SPAWN_EFFECT_FIRST_FRAME = 9;
    private static final int SPAWN_EFFECT_LAST_FRAME = 18;

    // Từ frame 11, thân Necromancer đứng yên nhưng vài điểm ảnh của vụ nổ lấn sang
    // phần thân (vệt trắng/đỏ cạnh gậy). Các frame 11-18 nên dùng thân sạch của frame cuối.
    private static final int SPAWN_CLEAN_BODY_FIRST_FRAME = 11;

    // Tâm vụ nổ (cột 96) và mặt đất (dòng 80) trong frame gốc 128x128
    private static final int SPAWN_EFFECT_CENTER_X = 96;
    private static final int SPAWN_EFFECT_GROUND_Y = 80;

    // Vị trí vụ nổ được CHỐT ở frame này (~180ms sau khi bắt đầu niệm).
    // Từ lúc chốt đến frame gây sát thương (13) Player còn ~400ms để chạy ra khỏi chỗ đó.
    // Muốn dễ né hơn thì giảm số này, muốn khó hơn thì tăng.
    private static final int SPAWN_LOCK_FRAME = 4;

    // Vụ nổ trúng nếu tâm Player cách điểm đã chốt không quá bán kính này
    /** He so phong rieng cho vu no tai cho Player (1.0 = nhu cu, 1.5 = to gap ruoi). */
    private static final double SPAWN_EFFECT_SCALE = 1.5;
    private static final double SPAWN_HIT_RADIUS = GamePanel.TILE_SIZE * 1.0 * SPAWN_EFFECT_SCALE;

    // ----- Tách frame Attack thành THÂN và LINH HỒN (đạn) -----
    // Từ frame 34, linh hồn bay ra khỏi gậy. Thân nằm ở cột 0-79, linh hồn từ cột 80.
    // Linh hồn được vẽ riêng như một viên đạn bay thẳng tới chỗ Player (xoay theo hướng bay).
    private static final int ATTACK_SPLIT_X = 80;

    // Các frame trước 34 giữ nguyên cả khung (đỉnh gậy lấn tới cột 81)
    private static final int ATTACK_SPLIT_FIRST_FRAME = 34;

    // Từ frame 36 thân Necromancer đứng yên: dùng thân sạch của frame cuối
    private static final int ATTACK_CLEAN_BODY_FIRST_FRAME = 36;

    // Linh hồn đang bay: frame 35 (trắng) và 36 (đỏ) nhấp nháy luân phiên
    private static final int PROJECTILE_FRAME_A = 35;
    private static final int PROJECTILE_FRAME_B = 36;
    private static final long PROJECTILE_FRAME_MS = 60;

    // Đầu mũi linh hồn trong frame gốc (cột 115, dòng 53) - điểm neo khi xoay
    private static final int PROJECTILE_ANCHOR_SRC_X = 115;
    private static final int PROJECTILE_ANCHOR_SRC_Y = 53;

    // Điểm linh hồn rời khỏi gậy trong frame gốc (so với thân ở cột 68, chân ở dòng 80)
    private static final int PROJECTILE_ORIGIN_SRC_X = 84;
    private static final int PROJECTILE_ORIGIN_SRC_Y = 53;

    // Vòng nổ khi linh hồn trúng Player hoặc bay hết tầm: frame 38-45, tâm (114, 53)
    private static final int IMPACT_FIRST_FRAME = 38;
    private static final int IMPACT_LAST_FRAME = 45;
    private static final long IMPACT_FRAME_MS = 50;
    private static final int IMPACT_CENTER_SRC_X = 114;
    private static final int IMPACT_CENTER_SRC_Y = 53;

    // Tốc độ bay (pixel / giây): 360 ~ 6 px mỗi tick ở 60 FPS
    private static final double PROJECTILE_SPEED = 360.0;

    // Linh hồn trúng nếu đầu mũi cách tâm Player không quá bán kính này
    private static final double PROJECTILE_HIT_RADIUS = GamePanel.TILE_SIZE * 0.45;

    // Vị trí thân trong frame, tính từ GIỮA frame:
    //   cột giữa thân = frame/2 + 4,  dòng ngay dưới chân = frame/2 + 16
    // (đúng cho cả frame 96 lẫn 128)
    private static final int ANCHOR_X_OFFSET = 4;
    private static final int GROUND_Y_OFFSET = 16;

    // Sprite dùng chung cho mọi Necromancer, chỉ tải một lần
    private static BufferedImage[] walkFrames;
    private static BufferedImage[] idleFrames;
    private static BufferedImage[] hurtFrames;
    private static BufferedImage[] deadFrames;
    private static BufferedImage[] spawnFrames;
    private static BufferedImage[] attackFrames;

    // Frame Spawn đã tách: thân (cột 0-82) và vụ nổ (cột 83 trở đi)
    private static BufferedImage[] spawnBodyFrames;
    private static BufferedImage[] spawnEffectFrames;

    // Frame Attack đã tách: thân và linh hồn/vòng nổ (cột 80 trở đi)
    private static BufferedImage[] attackBodyFrames;
    private static BufferedImage[] attackEffectFrames;

    private static boolean spritesLoaded = false;
    private static boolean loadAttempted = false;

    // ==========================================
    // 2. ANIMATION THEO THỜI GIAN (ms)
    // ==========================================

    private static final long IDLE_FRAME_MS = 60;
    private static final long WALK_FRAME_MS = 90;

    // Spawn: 20 x 45 = 900ms, gây sát thương ở ~585ms
    private static final long SPAWN_FRAME_MS = 45;

    // Attack: 47 x 30 = 1410ms, gây sát thương ở ~1020ms (có thời gian lấy đà để Player né)
    private static final long ATTACK_FRAME_MS = 30;

    private static final long HURT_TIME_MS = 400;

    // Chết: 52 frame x 35ms, nằm yên DEAD_HOLD_MS, nhấp nháy BLINK_TIME_MS
    private static final long DEAD_FRAME_MS = 35;
    private static final long DEAD_HOLD_MS = 400;
    private static final long BLINK_TIME_MS = 600;

    // Nghỉ giữa hai đòn (đứng idle)
    private static final long CAST_PAUSE_MS = 400;

    // ==========================================
    // 3. HIỂN THỊ, TẦM ĐÁNH, SÁT THƯƠNG
    // ==========================================

    // Thân gốc cao ~50 px (cả gậy ~60 px). 1.5 để to hơn quái thường một chút
    private static final double DRAW_SCALE = 1.5;

    private static final int GROUND_OFFSET = 0;

    // Tầm phát hiện = tầm đánh XA, dùng Spawn
    // (xa hơn quái thường, vốn phát hiện ở 200 px)
    private static final double FAR_RANGE = GamePanel.TILE_SIZE * 7;

    // Tầm GẦN: chỉ trong tầm này mới dùng được Attack.
    // Ngoài tầm này (nhưng trong FAR_RANGE) luôn dùng Spawn.
    private static final double NEAR_RANGE = GamePanel.TILE_SIZE * 3;

    // Khi Player ở tầm gần: 3 Spawn rồi 1 Attack, lặp lại (tỉ lệ 3:1)
    private static final int NEAR_PATTERN_LENGTH = 4;
    private static final int NEAR_ATTACK_INDEX = 3;

    // Bay thẳng theo hướng đã nhắm; quá quãng đường này mà chưa trúng thì nổ
    private static final double PROJECTILE_MAX_TRAVEL = NEAR_RANGE * 2;

    // Hệ số sát thương: Spawn là đòn thường, Attack là đòn mạnh
    private static final double SPAWN_DAMAGE_MULTIPLIER = 1.0;
    private static final double ATTACK_DAMAGE_MULTIPLIER = 2.0;

    // Thời gian Player bị choáng khi dính Attack (ms)
    // Bỏ comment cùng với dòng getPlayer().stun(...) trong updateProjectile()
    // khi Player đã có hàm stun().
    //private static final long STUN_DURATION_MS = 1500;

    // ==========================================
    // 4. TRẠNG THÁI RIÊNG
    // ==========================================

    private enum CastType { NONE, SPAWN, RANGED }

    private CastType castType = CastType.NONE;
    private long castStartTime = 0;
    private long castEndTime = 0;
    private boolean hitApplied = false;

    // Đếm số đòn đã đánh khi Player ở tầm gần, để chạy mẫu Spawn-Spawn-Spawn-Attack
    private int nearCastCount = 0;

    // Điểm vụ nổ Spawn (tâm Player lúc chốt)
    private boolean spawnTargetLocked = false;
    private double spawnTargetX = 0;
    private double spawnTargetY = 0;

    // Linh hồn đang bay (đạn của Attack)
    private boolean projectileActive = false;
    private double projectileX = 0;
    private double projectileY = 0;
    private double projectileDirX = 1;
    private double projectileDirY = 0;
    private double projectileAngle = 0;
    private double projectileTravelled = 0;
    private long projectileStartTime = 0;
    private long lastProjectileTick = now();

    // Vòng nổ sau khi linh hồn trúng / hết tầm
    private boolean impactActive = false;
    private double impactX = 0;
    private double impactY = 0;
    private long impactStartTime = 0;

    private boolean facingLeft = false;

    // ==========================================
    // 5. CONSTRUCTOR
    // ==========================================

    public Necromancer(GamePanel gp, Player player, int x, int y) {
        this(gp, player, x, y, 1, 120, 12);
    }

    public Necromancer(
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

        this.hurtDuration = HURT_TIME_MS;
        this.deathAnimationDuration =
                DEAD_COUNT * DEAD_FRAME_MS + DEAD_HOLD_MS + BLINK_TIME_MS;

        loadSpritesOnce();

        // Hitbox ôm sát model: tự đo từ frame idle (frame chưa phóng to)
        if (idleFrames != null && idleFrames.length > 0) {
            int fitSrcSize = idleFrames[0].getHeight();

            fitCombatHitboxToSprite(
                    idleFrames,
                    fitSrcSize / 2 + ANCHOR_X_OFFSET,
                    fitSrcSize / 2 + GROUND_Y_OFFSET,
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

            walkFrames = loadStrip(WALK_FILE, SMALL_FRAME, WALK_COUNT);
            idleFrames = loadStrip(IDLE_FILE, SMALL_FRAME, IDLE_COUNT);
            hurtFrames = loadStrip(HURT_FILE, SMALL_FRAME, HURT_COUNT);
            deadFrames = loadStrip(DEAD_FILE, SMALL_FRAME, DEAD_COUNT);
            spawnFrames = loadStrip(SPAWN_FILE, BIG_FRAME, SPAWN_COUNT);
            attackFrames = loadStrip(ATTACK_FILE, BIG_FRAME, ATTACK_COUNT);

            // Tách thân / vụ nổ của Spawn (getSubimage dùng chung dữ liệu, không tốn thêm bộ nhớ)
            spawnBodyFrames = new BufferedImage[SPAWN_COUNT];
            spawnEffectFrames = new BufferedImage[SPAWN_COUNT];

            for (int i = 0; i < SPAWN_COUNT; i++) {

                // Frame 11-18: lấy thân sạch từ frame cuối (không dính vụ nổ)
                BufferedImage bodySource =
                        (i >= SPAWN_CLEAN_BODY_FIRST_FRAME && i <= SPAWN_EFFECT_LAST_FRAME)
                                ? spawnFrames[SPAWN_COUNT - 1]
                                : spawnFrames[i];

                spawnBodyFrames[i] =
                        bodySource.getSubimage(0, 0, SPAWN_SPLIT_X, BIG_FRAME);
                spawnEffectFrames[i] =
                        spawnFrames[i].getSubimage(
                                SPAWN_SPLIT_X, 0, BIG_FRAME - SPAWN_SPLIT_X, BIG_FRAME);
            }

            // Tách thân / linh hồn của Attack
            attackBodyFrames = new BufferedImage[ATTACK_COUNT];
            attackEffectFrames = new BufferedImage[ATTACK_COUNT];

            for (int i = 0; i < ATTACK_COUNT; i++) {

                if (i < ATTACK_SPLIT_FIRST_FRAME) {
                    attackBodyFrames[i] = attackFrames[i];
                    continue;
                }

                BufferedImage bodySource =
                        (i >= ATTACK_CLEAN_BODY_FIRST_FRAME)
                                ? attackFrames[ATTACK_COUNT - 1]
                                : attackFrames[i];

                attackBodyFrames[i] =
                        bodySource.getSubimage(0, 0, ATTACK_SPLIT_X, BIG_FRAME);
                attackEffectFrames[i] =
                        attackFrames[i].getSubimage(
                                ATTACK_SPLIT_X, 0, BIG_FRAME - ATTACK_SPLIT_X, BIG_FRAME);
            }

            spritesLoaded = true;

            System.out.println("Necromancer sprite loaded successfully!");

        } catch (IOException | RuntimeException e) {

            System.err.println("Lỗi tải sprite Necromancer: " + e.getMessage());
        }
    }

    private static InputStream openImage(String fileName) throws IOException {

        InputStream stream = Necromancer.class.getResourceAsStream(
                "/" + SPRITE_FOLDER + "/" + fileName
        );

        if (stream != null) {
            return stream;
        }

        Path path = Path.of("res", "Monster", "Necromancer", fileName);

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
            int frameSize,
            int frameCount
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
                    + ", thực tế " + strip.getWidth() + "x" + strip.getHeight()
            );
        }

        BufferedImage[] frames = new BufferedImage[frameCount];

        for (int i = 0; i < frameCount; i++) {
            frames[i] = strip.getSubimage(i * frameSize, 0, frameSize, frameSize);
        }

        return frames;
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
    // 8. UPDATE
    // ==========================================

    @Override
    public void onUpdate() {

        if (state == MonsterState.DEAD || hp <= 0) {
            projectileActive = false;
            impactActive = false;
            return;
        }

        // Cập nhật góc nhìn; đang niệm phép thì khóa hướng trái/phải để
        // animation không bị lật giữa chừng khi Player đi vòng qua
        updateFacingDirection();

        if (castType == CastType.NONE) {
            updateSide();
        }

        if (state == MonsterState.IDLE) {

            // Phát hiện Player trong tầm đánh xa
            if (distanceToPlayer() <= FAR_RANGE) {
                state = MonsterState.CHASE;
                speed = chaseSpeed;
            }

        } else if (state == MonsterState.ATTACK) {

            if (updateCombatEffects(FRAME_MS / 1000.0)) {
                updateProjectile();
                return;
            }

            // Monster.attackPlayer() là private và đánh ngay lập tức nên
            // Necromancer tự xử lý đòn đánh để khớp với animation
            updateAttack();

        } else {

            // Dùng AI chung khi không niệm; sát thương thường không ngắt cast.
            castType = CastType.NONE;
            super.onUpdate();
        }

        // Linh hồn đã bắn ra vẫn tiếp tục bay dù Necromancer đang ở trạng thái nào
        updateProjectile();
    }

    // ==========================================
    // 9. ĐÒN ĐÁNH: GẦN = ATTACK, XA = SPAWN
    // ==========================================

    private void updateAttack() {

        long now = now();

        // Đang nghỉ giữa hai đòn
        if (castType == CastType.NONE) {

            if (!isPlayerInAttackRange()) {
                state = MonsterState.CHASE;
                speed = chaseSpeed;
                return;
            }

            if (now - castEndTime >= CAST_PAUSE_MS) {
                startCast(now);
            }

            return;
        }

        // Đang niệm phép
        boolean spawn = castType == CastType.SPAWN;

        long frameMs = spawn ? SPAWN_FRAME_MS : ATTACK_FRAME_MS;
        int count = spawn ? SPAWN_COUNT : ATTACK_COUNT;
        int hitFrame = spawn ? SPAWN_HIT_FRAME : ATTACK_HIT_FRAME;

        int frame = (int) ((now - castStartTime) / frameMs);

        // Spawn: chốt vị trí Player để vụ nổ xuất hiện đúng chỗ đó
        if (spawn && !spawnTargetLocked && frame >= SPAWN_LOCK_FRAME) {
            spawnTargetLocked = true;
            spawnTargetX = getPlayer().getX() + GamePanel.TILE_SIZE / 2.0;
            spawnTargetY = getPlayer().getY() + GamePanel.TILE_SIZE / 2.0;
        }

        // Đến frame "ra đòn": Spawn nổ tại điểm đã chốt, Attack bắn linh hồn đi
        if (!hitApplied && frame >= hitFrame) {
            hitApplied = true;

            if (spawn) {
                applyCastDamage();
            } else {
                fireProjectile();
            }
        }

        // Hết animation thì nghỉ một chút rồi đánh tiếp
        if (frame >= count) {
            castType = CastType.NONE;
            castEndTime = now;
        }
    }

    // Chọn đòn lúc bắt đầu niệm:
    //   - Player ở tầm gần: Spawn, Spawn, Spawn, Attack rồi lặp lại (3:1)
    //   - Player ở xa: luôn Spawn
    private void startCast(long now) {

        if (distanceToPlayer() <= NEAR_RANGE) {

            boolean useAttack =
                    nearCastCount % NEAR_PATTERN_LENGTH == NEAR_ATTACK_INDEX;

            castType = useAttack ? CastType.RANGED : CastType.SPAWN;
            nearCastCount++;

        } else {

            castType = CastType.SPAWN;
        }

        castStartTime = now;
        hitApplied = false;
        spawnTargetLocked = false;
    }

    // Chỉ còn Spawn gây sát thương tức thời tại điểm đã chốt.
    // Attack không gây sát thương ở đây: nó bắn ra linh hồn, linh hồn tự bay và gây sát thương khi trúng.
    private void applyCastDamage() {

        // Vụ nổ nằm tại điểm đã chốt: Player còn đứng đó thì trúng,
        // đã chạy đi thì né được
        double dx = getPlayer().getX() + GamePanel.TILE_SIZE / 2.0 - spawnTargetX;
        double dy = getPlayer().getY() + GamePanel.TILE_SIZE / 2.0 - spawnTargetY;

        if (Math.sqrt(dx * dx + dy * dy) > SPAWN_HIT_RADIUS) {
            return;
        }

        int damage = (int) Math.round(
                getCurrentAttackDamage() * SPAWN_DAMAGE_MULTIPLIER
        );

        getPlayer().takeDamage(damage);
    }

    // ==========================================
    // 9b. LINH HỒN (ĐẠN CỦA ATTACK)
    // ==========================================

    // Bắn linh hồn từ gậy tới vị trí Player lúc này. Bay thẳng, không đuổi theo,
    // nên Player chạy ngang là né được.
    private void fireProjectile() {

        long now = now();

        int side = facingLeft ? -1 : 1;

        double centerX = x + GamePanel.TILE_SIZE / 2.0;
        double groundY = y + GamePanel.TILE_SIZE + GROUND_OFFSET;

        int srcAnchorX = BIG_FRAME / 2 + ANCHOR_X_OFFSET;
        int srcGroundY = BIG_FRAME / 2 + GROUND_Y_OFFSET;

        projectileX = centerX + side * (PROJECTILE_ORIGIN_SRC_X - srcAnchorX) * DRAW_SCALE;
        projectileY = groundY - (srcGroundY - PROJECTILE_ORIGIN_SRC_Y) * DRAW_SCALE;

        double targetX = getPlayer().getX() + GamePanel.TILE_SIZE / 2.0;
        double targetY = getPlayer().getY() + GamePanel.TILE_SIZE / 2.0;

        double dx = targetX - projectileX;
        double dy = targetY - projectileY;
        double length = Math.sqrt(dx * dx + dy * dy);

        if (length < 1) {
            // Player đè lên điểm bắn: bắn theo hướng đang nhìn
            dx = side;
            dy = 0;
            length = 1;
        }

        projectileDirX = dx / length;
        projectileDirY = dy / length;
        projectileAngle = Math.atan2(dy, dx);

        projectileTravelled = 0;
        projectileStartTime = now;
        lastProjectileTick = now;
        projectileActive = true;
    }

    private void updateProjectile() {

        long now = now();

        // Giới hạn bước thời gian để lag không làm đạn nhảy xuyên qua Player
        long dtMs = Math.min(now - lastProjectileTick, 50);
        lastProjectileTick = now;

        if (!projectileActive) {
            return;
        }

        double step = PROJECTILE_SPEED * dtMs / 1000.0;

        projectileX += projectileDirX * step;
        projectileY += projectileDirY * step;
        projectileTravelled += step;

        double playerCenterX = getPlayer().getX() + GamePanel.TILE_SIZE / 2.0;
        double playerCenterY = getPlayer().getY() + GamePanel.TILE_SIZE / 2.0;

        double dx = playerCenterX - projectileX;
        double dy = playerCenterY - projectileY;

        if (Math.sqrt(dx * dx + dy * dy) <= PROJECTILE_HIT_RADIUS) {

            int damage = (int) Math.round(
                    getCurrentAttackDamage() * ATTACK_DAMAGE_MULTIPLIER
            );

            getPlayer().takeDamage(damage);

            // Dính Attack thì bị choáng (bỏ comment khi Player đã có hàm stun
            // và hằng STUN_DURATION_MS ở phần khai báo)
            // getPlayer().stun(STUN_DURATION_MS);

            // Vòng sáng nổ ngay tại tâm Player
            projectileX = playerCenterX;
            projectileY = playerCenterY;

            // startImpact() tắt đạn (projectileActive = false) và bật vòng nổ,
            // nên đạn không bay xuyên qua Player và không gây sát thương lặp lại
            startImpact();

        } else if (projectileTravelled >= PROJECTILE_MAX_TRAVEL) {

            // Trượt: nổ tại chỗ
            startImpact();
        }
    }

    private void startImpact() {

        projectileActive = false;

        impactActive = true;
        impactX = projectileX;
        impactY = projectileY;
        impactStartTime = now();
    }

    private double distanceToPlayer() {

        double dx = getPlayer().getX() - x;
        double dy = getPlayer().getY() - y;

        return Math.sqrt(dx * dx + dy * dy);
    }

    // ==========================================
    // 10. VÙNG TẤN CÔNG
    // ==========================================

    // Pháp sư đứng từ xa: vào tầm đánh xa là dừng lại và niệm phép
    @Override
    protected boolean isPlayerInAttackRange() {
        return distanceToPlayer() <= FAR_RANGE;
    }

    // ==========================================
    // 11. CHỌN FRAME HIỆN TẠI
    // ==========================================

    private static int clamp(int index, int length) {
        return Math.max(0, Math.min(index, length - 1));
    }

    private int getSpawnFrameIndex() {

        int index = (int) ((now() - castStartTime) / SPAWN_FRAME_MS);

        return clamp(index, SPAWN_COUNT);
    }

    private BufferedImage getCurrentFrame() {

        long now = now();

        switch (state) {

            case CHASE:
                return walkFrames[(int) ((now / WALK_FRAME_MS) % walkFrames.length)];

            case ATTACK: {
                if (castType == CastType.SPAWN) {
                    // Chỉ lấy phần THÂN; vụ nổ được vẽ riêng tại chỗ Player
                    return spawnBodyFrames[getSpawnFrameIndex()];
                }

                if (castType == CastType.RANGED) {
                    int index = (int) ((now - castStartTime) / ATTACK_FRAME_MS);
                    // Chỉ lấy phần THÂN; linh hồn được vẽ riêng và bay tới Player
                    return attackBodyFrames[clamp(index, attackBodyFrames.length)];
                }

                // Nghỉ giữa hai đòn
                return idleFrames[(int) ((now / IDLE_FRAME_MS) % idleFrames.length)];
            }

            case HURT: {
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
    // 12. DRAW
    // ==========================================

    @Override
    public void draw(Graphics2D g2) {

        // Không tải được sprite thì vẽ hình tròn mặc định để vẫn thấy quái
        if (!spritesLoaded) {
            super.draw(g2);
            return;
        }

        if (state == MonsterState.DEAD) {

            long elapsed = now() - deathStartTime;

            if (elapsed >= deathAnimationDuration) {
                return;
            }

            long blinkStart = deathAnimationDuration - BLINK_TIME_MS;

            if (elapsed >= blinkStart
                    && ((elapsed - blinkStart) / blinkInterval) % 2 != 0) {
                return;
            }
        }

        BufferedImage frame = getCurrentFrame();

        int tileSize = GamePanel.TILE_SIZE;

        // Frame luôn vuông; riêng phần thân của Spawn bị cắt hẹp lại nên
        // lấy cạnh theo chiều cao
        int srcSize = frame.getHeight();

        int w = (int) Math.round(srcSize * DRAW_SCALE);
        int bodyW = (int) Math.round(frame.getWidth() * DRAW_SCALE);
        int h = (int) Math.round(frame.getHeight() * DRAW_SCALE);

        // Điểm neo ở chân Necromancer, giữa ô
        int centerX = x + tileSize / 2;
        int groundY = y + tileSize + GROUND_OFFSET;

        int srcAnchorX = srcSize / 2 + ANCHOR_X_OFFSET;
        int srcGroundY = frame.getHeight() / 2 + GROUND_Y_OFFSET;

        // Frame lật ngang thì cột thân cũng đối xứng
        int anchorX = facingLeft
                ? w - (int) Math.round((srcAnchorX + 1) * DRAW_SCALE)
                : (int) Math.round(srcAnchorX * DRAW_SCALE);

        int drawX = centerX - anchorX;
        int drawY = groundY - (int) Math.round(srcGroundY * DRAW_SCALE);

        Object oldHint = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);

        // Giữ nét pixel-art khi phóng to
        g2.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
        );

        if (facingLeft) {
            // Chiều rộng âm = lật ngang
            g2.drawImage(frame, drawX + w, drawY, -bodyW, h, null);
        } else {
            g2.drawImage(frame, drawX, drawY, bodyW, h, null);
        }

        // Hieu ung tai cho Player va dan bay nam o toa do the gioi, khong bi phong theo quai
        drawUnscaled(g2, this::drawSpawnEffect);
        drawUnscaled(g2, this::drawProjectile);

        if (oldHint != null) {
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldHint);
        }
    }

    // ==========================================
    // 13. VỤ NỔ SPAWN TẠI VỊ TRÍ PLAYER
    // ==========================================

    // Vẽ vụ nổ tại điểm đã chốt (đúng chỗ Player đứng), không phụ thuộc hướng nhìn
    // của Necromancer. Vụ nổ đối xứng nên không cần lật.
    private void drawSpawnEffect(Graphics2D g2) {

        if (state != MonsterState.ATTACK
                || castType != CastType.SPAWN
                || !spawnTargetLocked) {
            return;
        }

        int index = getSpawnFrameIndex();

        if (index < SPAWN_EFFECT_FIRST_FRAME || index > SPAWN_EFFECT_LAST_FRAME) {
            return;
        }

        BufferedImage effect = spawnEffectFrames[index];

        double s = DRAW_SCALE * SPAWN_EFFECT_SCALE;

        int w = (int) Math.round(effect.getWidth() * s);
        int h = (int) Math.round(effect.getHeight() * s);

        // Mặt đất dưới chân Player = tâm Player + nửa ô
        double groundY = spawnTargetY + GamePanel.TILE_SIZE / 2.0;

        int drawX = (int) Math.round(spawnTargetX)
                - (int) Math.round((SPAWN_EFFECT_CENTER_X - SPAWN_SPLIT_X) * s);

        int drawY = (int) Math.round(groundY)
                - (int) Math.round(SPAWN_EFFECT_GROUND_Y * s);

        g2.drawImage(effect, drawX, drawY, w, h, null);
    }

    // ==========================================
    // 14. VẼ LINH HỒN VÀ VÒNG NỔ
    // ==========================================

    private void drawProjectile(Graphics2D g2) {

        if (state == MonsterState.DEAD) {
            return;
        }

        long now = now();

        Object oldHint = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);

        g2.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
        );

        if (projectileActive) {

            // Hai frame trắng / đỏ nhấp nháy luân phiên
            long tick = (now - projectileStartTime) / PROJECTILE_FRAME_MS;

            BufferedImage image = attackEffectFrames[
                    tick % 2 == 0 ? PROJECTILE_FRAME_A : PROJECTILE_FRAME_B];

            // Xoay quanh đầu mũi theo hướng bay (ảnh gốc hướng sang phải)
            AffineTransform at = new AffineTransform();
            at.translate(projectileX, projectileY);
            at.rotate(projectileAngle);
            at.scale(DRAW_SCALE, DRAW_SCALE);
            at.translate(
                    -(PROJECTILE_ANCHOR_SRC_X - ATTACK_SPLIT_X),
                    -PROJECTILE_ANCHOR_SRC_Y
            );

            g2.drawImage(image, at, null);
        }

        if (impactActive) {

            int index = IMPACT_FIRST_FRAME
                    + (int) ((now - impactStartTime) / IMPACT_FRAME_MS);

            if (index <= IMPACT_LAST_FRAME) {

                // Vòng nổ đối xứng nên không cần xoay
                AffineTransform at = new AffineTransform();
                at.translate(impactX, impactY);
                at.scale(DRAW_SCALE, DRAW_SCALE);
                at.translate(
                        -(IMPACT_CENTER_SRC_X - ATTACK_SPLIT_X),
                        -IMPACT_CENTER_SRC_Y
                );

                g2.drawImage(attackEffectFrames[index], at, null);
            } else {
                // Hết animation vòng nổ
                impactActive = false;
            }
        }

        if (oldHint != null) {
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldHint);
        }
    }
}