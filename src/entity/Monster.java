package entity;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.BasicStroke;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

import Main.GamePanel;
import entity.combat.CombatTarget;
import entity.combat.EnemyBulletManager;
import entity.combat.StatusEffect;
import entity.combat.StatusEffectManager;
import map.GameMap;

public class Monster implements CombatTarget {

    // =====================================
    // 1. THÔNG TIN CƠ BẢN
    // =====================================

    private GamePanel gp;
    private Player player;

    // Vị trí quái vật
    public int x, y;

    // Tốc độ di chuyển
    private final int baseSpeed;
    protected int chaseSpeed;
    public int speed;

    protected static final int SLOW_CHASE_SPEED = 2;
    protected static final int STANDARD_CHASE_SPEED = 3;
    protected static final int FAST_CHASE_SPEED = 4;

    // Máu
    private int maxHp;
    public int hp;

    // Sát thương cơ bản
    protected int attackDamage;
    private double bulletDamageScale = 1.0;
    private boolean encounterBoss;

    // Thời gian hồi chiêu (ms thời gian GAME, không tính lúc pause)
    protected long attackCooldown = 500;
    private static final double ATTACK_HIT_TIME_FRACTION = 0.65;
    private static final long MIN_ATTACK_CAST_MS = 250;
    private long attackCycleStartTime;
    private boolean attackCycleActive;
    private boolean attackHitApplied;

    // =====================================
    // 1B. ĐỒNG HỒ GAME (DỪNG KHI PAUSE)
    // =====================================

    // Số ms trôi qua cho mỗi lần update(). Đổi lại nếu game không chạy 60 FPS.
    protected static final double FRAME_MS = 1000.0 / 60;

    // Đồng hồ riêng của quái: chỉ tăng khi update() thực sự chạy.
    // Pause => update() không chạy => hồi chiêu, choáng, chết, tuần tra,
    // thanh máu đều đứng yên.
    private double gameClock = 0;
    private final StatusEffectManager combatStatuses = new StatusEffectManager();
    private boolean combatEffectsPrepared;
    private boolean preparedCombatLocked;
    private double knockbackVelocityX, knockbackVelocityY, knockbackRemaining;
    private double knockbackRemainderX, knockbackRemainderY;

    // Bullet-Hell AI System (Touhou / Soul Knight)
    private double bulletHellCooldownTimer = 2.0;
    private double bulletHellChargeTimer = 0.0;
    private boolean bulletHellCharging = false;
    private int encounterStage = 0;
    private boolean isBossMonster = false;
    private boolean ally = false;
    private double allyAttackTimer = 0;
    private double allyAttackAnimTimer = 0;
    private Monster allyTarget = null;
    private java.lang.reflect.Field cachedFacingLeftField;
    private java.lang.reflect.Field cachedAttackingField;
    private java.lang.reflect.Field cachedAttackStartField;
    private boolean cachedVisualFieldsChecked = false;

    // Lấy "thời gian hiện tại" của game. Class con hãy dùng now()
    // thay cho System.currentTimeMillis().
    protected long now() {
        return (long) gameClock;
    }

    // Nếu GamePanel đã không gọi monster.update() lúc pause thì để false là đủ.
    // Muốn chắc hơn: return gp.isPaused();
    protected boolean isGamePaused() {
        return false;
    }

    // =====================================
    // 2. TRẠNG THÁI QUÁI VẬT
    // =====================================

    public MonsterState state = MonsterState.IDLE;

    // Góc nhìn theo radian (0: phải, PI/2: xuống, PI: trái, -PI/2: lên)
    protected double facingAngle = 0;

    // Thời gian bị choáng khi trúng đòn (ms)
    protected long hurtDuration = 300;
    protected long hurtStartTime = 0;

    private int healthBarWidth = 96;
    private int healthBarTopOffset = 52;
    private double combatHitRadius = 32;

    // Dịch tâm vòng tròn trúng đòn theo chiều dọc (pixel). Âm = lên trên.
    // Do fitCombatHitboxToSprite() đặt để vòng tròn nằm giữa model.
    private double combatOffsetY = 0;
    private double fittedSpriteTop = Double.NaN;

    // He so phong to luc ve (PlayState dat moi khi ve quai). Hitbox trung don duoc nhan theo he so nay
    // quanh chan quai, nen hinh to bao nhieu thi vung nhan sat thuong to bay nhieu.
    private double visualScale = 1.0;

    public final void setVisualScale(double scale) {
        visualScale = Math.max(0.1, scale);
    }

    public final double getVisualScale() {
        return visualScale;
    }

    /**
     * Ve mot hieu ung dang toa do THE GIOI (vd: cong spell tai cho player) ben trong monster.draw().
     * PlayState phong quai quanh chan, nen moi thu ve trong draw() deu bi phong theo va lech vi tri.
     * Ham nay huy phep phong do, de hieu ung nam dung toa do da cho.
     */
    /**
     * Ve mot sprite quai nam o cho KHAC (xac, bong mo...) quanh chan cua no (feetX, feetY, toa do the gioi).
     * Sprite van duoc phong visualScale nhu quai, nhung quanh chan CUA NO chu khong quanh chan quai hien tai.
     */
    protected final void drawScaledAt(Graphics2D g2, double feetX, double feetY,
                                      java.util.function.Consumer<Graphics2D> painter) {
        if (visualScale == 1.0) {
            painter.accept(g2);
            return;
        }
        Graphics2D g = (Graphics2D) g2.create();
        try {
            double ax = x + GamePanel.TILE_SIZE / 2.0;
            double ay = y + GamePanel.TILE_SIZE;
            g.translate(ax, ay);
            g.scale(1.0 / visualScale, 1.0 / visualScale);
            g.translate(-ax, -ay);
            g.translate(feetX, feetY);
            g.scale(visualScale, visualScale);
            g.translate(-feetX, -feetY);
            painter.accept(g);
        } finally {
            g.dispose();
        }
    }

    protected final void drawUnscaled(Graphics2D g2, java.util.function.Consumer<Graphics2D> painter) {
        if (visualScale == 1.0) {
            painter.accept(g2);
            return;
        }
        Graphics2D g = (Graphics2D) g2.create();
        try {
            double ax = x + GamePanel.TILE_SIZE / 2.0;
            double ay = y + GamePanel.TILE_SIZE;
            g.translate(ax, ay);
            g.scale(1.0 / visualScale, 1.0 / visualScale);
            g.translate(-ax, -ay);
            painter.accept(g);
        } finally {
            g.dispose();
        }
    }

    // =====================================
    // 3. HIỆU ỨNG KHI CHẾT
    // =====================================

    protected long deathStartTime = 0;
    protected long deathAnimationDuration = 900;
    protected final long blinkInterval = 150;

    // =====================================
    // 4. PHẠM VI PHÁT HIỆN VÀ TẤN CÔNG
    // =====================================

    protected double detectionRange = 200;

    // Quái đã phát hiện Player thì đuổi mãi, không bao giờ bỏ cuộc.
    // Class con nào muốn bỏ cuộc thì gán giá trị nhỏ, ví dụ 400.
    protected double loseSightRange = Double.MAX_VALUE;

    protected double attackRange = 30;

    // =====================================
    // 4B. CĂN HÀNG TRƯỚC KHI TẤN CÔNG
    // =====================================

    // Chênh lệch dọc (pixel) cho phép để BẮT ĐẦU tấn công
    protected static final int ALIGN_ENTER_TOLERANCE = 6;

    // Đang tấn công mà Player lệch quá mức này thì dừng đánh, đuổi lại
    protected static final int ALIGN_LEAVE_TOLERANCE = 14;

    // Đáy model Player vẽ lệch bao nhiêu pixel so với đáy ô của Player
    protected static final int ALIGN_Y_OFFSET = 0;

    // =====================================
    // 4C. TUẦN TRA
    // =====================================

    // Điểm spawn: quái chỉ đi lang thang quanh điểm này
    private final int spawnX, spawnY;

    // Bán kính tuần tra quanh điểm spawn (pixel). Đặt 0 nếu muốn đứng yên.
    protected int patrolRadius = 3 * GamePanel.TILE_SIZE;

    // Đứng nghỉ ngẫu nhiên trong khoảng này giữa hai lần đi (ms)
    protected long idleMinTime = 1000;
    protected long idleMaxTime = 3000;

    private long idleEndTime = 0;
    private int patrolTargetX, patrolTargetY;

    // =====================================
    // 4D. VA CHẠM TƯỜNG
    // =====================================

    // Hitbox va chạm với tường, tính từ góc trên-trái của ô quái.
    // Mặc định là nửa dưới của model (chân quái). Quái to thì ghi đè trong constructor.
    protected int solidOffsetX = 8;
    protected int solidOffsetY = GamePanel.TILE_SIZE / 2;
    protected int solidWidth = GamePanel.TILE_SIZE - 16;
    protected int solidHeight = GamePanel.TILE_SIZE / 2 - 2;

    // =====================================
    // 4E. NÉ VẬT CẢN (THÙNG, CHUM, CỘT...)
    // =====================================

    // Phần lẻ pixel dồn lại giữa các frame (tránh làm tròn mất chuyển động nhỏ)
    private double moveRemX, moveRemY;

    // Đang đi vòng tới thời điểm này (ms đồng hồ game)
    private long detourUntil = 0;

    // Góc lệch (radian) đang dùng để đi vòng
    private double detourOffset = 0;

    // Ưu tiên vòng về bên nào: +1 hoặc -1
    private int detourSide = 1;

    // Các góc lệch thử theo thứ tự (độ). 0 = đi thẳng tới Player
    private static final double[] STEER_DEGREES = {0, 45, -45, 90, -90};

    // =====================================
    // 4F. TÌM ĐƯỜNG A*
    // =====================================

    // Dùng chung một bộ tìm đường cho mọi quái (game chạy một luồng)
    private static final MonsterPathfinder PATHFINDER = new MonsterPathfinder();

    // Đường đang đi: danh sách điểm (tâm vòng chân, pixel). null = không có.
    private double[][] path;
    private int pathIndex;

    // Điểm đích lúc tìm đường (để biết Player đã đi xa chưa mà tìm lại)
    private double pathGoalX, pathGoalY;

    // Lần sau được phép tìm đường lại (ms đồng hồ game)
    private long nextPathTime = 0;

    // Kiểm tra "đường thẳng tới Player có thông không" theo chu kỳ cho nhẹ
    private long nextLineCheck = 0;
    private boolean lineClear = true;

    // Player đi xa điểm đích cũ quá mức này thì tìm lại (pixel)
    private static final double REPATH_DISTANCE = 40;

    // Bộ gỡ kẹt: quái đang đuổi mà đứng yên quá lâu
    private int stuckRefX, stuckRefY;
    private long stuckSince = -1;
    private int stuckStrikes = 0;
    private long lastWatchTime = 0;
    private static final long STUCK_TIME_MS = 1200;
    private static final int STUCK_ESCAPE_RADIUS = 96;

    // Chu kỳ tìm lại đường khi đang đi (ms) và khi không tìm ra đường (ms)
    private static final long REPATH_INTERVAL_MS = 600;
    private static final long NO_PATH_RETRY_MS = 900;
    private static final long LINE_CHECK_INTERVAL_MS = 150;

    // =====================================
    // 5. CONSTRUCTOR
    // =====================================

    public Monster(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int baseSpeed
    ) {
        this(gp, player, x, y, baseSpeed, 100, 10);
    }

    public Monster(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int baseSpeed,
            int maxHp,
            int attackDamage
    ) {

        this.gp = gp;
        this.player = player;

        this.x = x;
        this.y = y;

        this.spawnX = x;
        this.spawnY = y;

        this.baseSpeed = Math.max(1, baseSpeed);
        this.chaseSpeed = Math.max(1, this.baseSpeed + 1);
        this.speed = this.baseSpeed;

        this.maxHp = Math.max(1, maxHp);
        this.hp = this.maxHp;

        this.attackDamage = Math.max(0, attackDamage);

        startIdle();
    }

    protected final void configureChaseSpeed(int pixelsPerUpdate) {
        chaseSpeed = Math.max(1, pixelsPerUpdate);
    }

    /** Mark a spawned monster as having spotted the player. */
    public final void alertPlayer() {
        if (!isAlive()) return;
        state = MonsterState.CHASE;
        speed = chaseSpeed;
        updateFacingDirection();
    }

    // =====================================
    // 6. CẬP NHẬT QUÁI VẬT
    // =====================================

    public void update() {
        if (ally && !allyNativeUpdating) return;

        // Đang pause: đồng hồ không chạy, mọi bộ đếm đứng yên
        if (isGamePaused()) {
            return;
        }

        if (hp <= 0 || state == MonsterState.DEAD) {

            hp = 0;

            if (state != MonsterState.DEAD) {
                state = MonsterState.DEAD;
                deathStartTime = now();
            }

            return;
        }

        if (updateCombatEffects(FRAME_MS / 1000.0)) return;

        updateBehavior();
    }

    protected void updateBehavior() {

        // Spawn đè lên thùng / tường thì tự đẩy ra chỗ trống
        unstickIfEmbedded();

        // Player đã chết thì quái thôi đuổi, quay lại đứng nghỉ / tuần tra
        if (isPlayerDead()
                && (state == MonsterState.CHASE || state == MonsterState.ATTACK)) {
            startIdle();
            return;
        }

        // Chỉ quay mặt về Player khi đang đuổi / đánh / bị đánh.
        // Lúc tuần tra thì hướng nhìn theo hướng đi (đặt trong patrol()).
        if (state == MonsterState.CHASE
                || state == MonsterState.ATTACK
                || state == MonsterState.HURT) {
            updateFacingDirection();
        }

        switch (state) {

            case IDLE:
                idle();
                break;

            case PATROL:
                patrol();
                break;

            case CHASE:
                chasePlayer();
                watchStuck();
                updateBulletHell(FRAME_MS / 1000.0);
                break;

            case ATTACK:
                attackPlayer();
                updateBulletHell(FRAME_MS / 1000.0);
                break;

            case HURT:
                if (now() - hurtStartTime >= hurtDuration) {
                    state = MonsterState.CHASE;
                    speed = chaseSpeed;
                }
                break;

            case DEAD:
                break;
        }
    }

    // TODO: nối với Player của bạn, ví dụ: return player.getHp() <= 0;
    protected boolean isPlayerDead() {
        return false;
    }

    // =====================================
    // 7. CẬP NHẬT HƯỚNG NHÌN 360 ĐỘ
    // =====================================

    protected void updateFacingDirection() {

        double monsterCenterX = x + GamePanel.TILE_SIZE / 2.0;
        double monsterCenterY = y + GamePanel.TILE_SIZE / 2.0;

        double playerCenterX = player.getX() + GamePanel.TILE_SIZE / 2.0;
        double playerCenterY = player.getY() + GamePanel.TILE_SIZE / 2.0;

        double dx = playerCenterX - monsterCenterX;
        double dy = playerCenterY - monsterCenterY;

        if (dx != 0 || dy != 0) {
            facingAngle = Math.atan2(dy, dx);
        }
    }

    public double getFacingAngle() {
        return facingAngle;
    }

    // =====================================
    // 8. PHÁT HIỆN PLAYER
    // =====================================

    // Trả về true nếu vừa phát hiện Player (và đã chuyển sang CHASE)
    private boolean checkPlayerDistance() {

        double dx = player.getX() - x;
        double dy = player.getY() - y;

        double distance = Math.sqrt(dx * dx + dy * dy);

        if (distance <= detectionRange) {

            state = MonsterState.CHASE;
            speed = chaseSpeed;
            return true;
        }

        return false;
    }

    // =====================================
    // 8B. ĐỨNG NGHỈ VÀ TUẦN TRA
    // =====================================

    private void startIdle() {

        state = MonsterState.IDLE;
        speed = baseSpeed;
        clearPath();

        long range = Math.max(0, idleMaxTime - idleMinTime);
        idleEndTime = now() + idleMinTime + (long) (Math.random() * range);
    }

    private void idle() {

        if (checkPlayerDistance()) {
            return;
        }

        // patrolRadius = 0: đứng yên tại chỗ
        if (patrolRadius <= 0) {
            return;
        }

        // Nghỉ đủ lâu thì chọn một điểm mới để đi
        if (now() >= idleEndTime) {
            pickPatrolTarget();
            state = MonsterState.PATROL;
            speed = baseSpeed;
        }
    }

    private void pickPatrolTarget() {

        double angle = Math.random() * Math.PI * 2;
        double dist = Math.random() * patrolRadius;

        // Điểm đến luôn nằm trong bán kính quanh spawn
        patrolTargetX = spawnX + (int) Math.round(Math.cos(angle) * dist);
        patrolTargetY = spawnY + (int) Math.round(Math.sin(angle) * dist);
    }

    private void patrol() {

        if (checkPlayerDistance()) {
            return;
        }

        double dx = patrolTargetX - x;
        double dy = patrolTargetY - y;
        double dist = Math.sqrt(dx * dx + dy * dy);

        // Đã tới nơi
        int moveSpeed = effectiveSpeed();
        if (dist <= moveSpeed) {
            startIdle();
            return;
        }

        facingAngle = Math.atan2(dy, dx);

        int moveX = (int) Math.round(dx / dist * moveSpeed);
        int moveY = (int) Math.round(dy / dist * moveSpeed);

        // Đụng tường, không đi được nữa thì nghỉ rồi chọn hướng khác
        if (!tryMove(moveX, moveY)) {
            startIdle();
        }
    }

    // =====================================
    // 8C. VA CHẠM TƯỜNG
    // =====================================

    // Điểm pixel (px, py) có phải tường không (hỏi GamePanel).
    // Giữ lại để tương thích; isBlocked() không còn dùng hàm này.
    protected boolean isSolidAt(int px, int py) {
        return gp.isSolidAt(px, py);
    }

    // Bán kính vòng chân của quái. Nhỏ để lọt khe giữa hai thùng.
    // Quái to / nhỏ hơn bình thường thì ghi đè trong class con.
    protected double feetRadius() {
        return Math.max(2, Math.min(solidWidth, solidHeight) / 2.0);
    }

    // Vòng tròn tâm (cx, cy) bán kính r có chạm tường / thùng / cột không.
    // Dùng CÙNG hàm va chạm với Player (GameMap.canStand) nên thùng tròn
    // được tính đúng. Quái bay xuyên tường ghi đè hàm này trả về false.
    protected boolean isSolidCircle(double cx, double cy, double r) {
        GameMap map = gp.getGameMap();
        return map != null && !map.canStand(cx, cy, r);
    }

    // Hitbox của quái nếu đặt tại (nx, ny) có chạm vật cản không
    protected boolean isBlocked(int nx, int ny) {

        double cx = nx + solidOffsetX + solidWidth / 2.0;
        double cy = ny + solidOffsetY + solidHeight / 2.0;

        return isSolidCircle(cx, cy, feetRadius());
    }

    // Di chuyển có kiểm tra tường. Tách riêng trục X và Y, đi từng pixel
    // nên quái trượt dọc tường thay vì kẹt cứng, và không xuyên tường khi chạy nhanh.
    // Trả về true nếu quái nhích được ít nhất 1 pixel.
    protected boolean tryMove(int dx, int dy) {

        boolean moved = false;

        int stepX = Integer.signum(dx);
        for (int i = 0; i < Math.abs(dx); i++) {
            if (isBlocked(x + stepX, y)) {
                break;
            }
            x += stepX;
            moved = true;
        }

        int stepY = Integer.signum(dy);
        for (int i = 0; i < Math.abs(dy); i++) {
            if (isBlocked(x, y + stepY)) {
                break;
            }
            y += stepY;
            moved = true;
        }

        return moved;
    }

    // GamePanel dùng khi đẩy quái ra xa nhau, để không bị đẩy xuyên tường
    public void push(int dx, int dy) {
        tryMove(dx, dy);
    }

    // Nếu quái đang nằm trong vật cản (spawn đè lên thùng...), đẩy ra chỗ trống gần nhất
    protected void unstickIfEmbedded() {

        if (!isBlocked(x, y)) {
            return;
        }

        escapeToFreeSpace(48);
    }

    // =====================================
    // 8D. ĐI VỀ HƯỚNG PLAYER VÀ TỰ ĐI VÒNG VẬT CẢN
    // =====================================

    // Thử đi theo hướng "angle" một bước. Phần lẻ pixel được cộng dồn qua các
    // frame nên quái chậm (tốc độ 1-2, bị SLOW) vẫn đi được.
    //  - hướng thẳng / lệch 45°: phải đi được ít nhất nửa quãng định đi theo
    //    hướng mong muốn (chỉ trượt dọc tường thì không tính)
    //  - hướng vuông góc (90°): chỉ cần nhích được, không được lùi
    private boolean tryHeading(double angle, double wantAngle, int spd) {

        double cw = Math.cos(wantAngle);
        double sw = Math.sin(wantAngle);

        double fx = Math.cos(angle) * spd + moveRemX;
        double fy = Math.sin(angle) * spd + moveRemY;

        // Cắt về 0, phần lẻ giữ lại cho frame sau
        int ix = (int) fx;
        int iy = (int) fy;

        // Chưa đủ 1 pixel: chỉ dồn phần lẻ, chưa cần đi. Đây KHÔNG phải bị chắn.
        if (ix == 0 && iy == 0) {
            moveRemX = fx;
            moveRemY = fy;
            return true;
        }

        int oldX = x, oldY = y;
        tryMove(ix, iy);

        int movedX = x - oldX;
        int movedY = y - oldY;
        double moved = Math.hypot(movedX, movedY);
        double progress = movedX * cw + movedY * sw;
        double intended = ix * cw + iy * sw;

        double offset = Math.abs(angle - wantAngle);

        boolean ok;
        if (offset < Math.toRadians(60)) {
            ok = intended > 0 && progress >= intended * 0.5;
        } else {
            ok = moved >= 1 && progress >= -0.01;
        }

        if (ok) {
            moveRemX = fx - ix;
            moveRemY = fy - iy;
            return true;
        }

        // Bị chắn: hoàn tác
        x = oldX;
        y = oldY;
        return false;
    }

    // Đi về hướng (dirX, dirY) (vector đã chuẩn hóa), tự đi vòng nếu bị chắn.
    // Trả về true nếu quái nhích được.
    protected boolean steerMove(double dirX, double dirY) {

        int spd = effectiveSpeed();
        double want = Math.atan2(dirY, dirX);

        boolean detouring = now() < detourUntil;

        // 1. Đang cam kết đi vòng: thử hướng vòng cũ trước
        if (detouring && tryHeading(want + detourOffset, want, spd)) {
            return true;
        }

        // 2. Thử lần lượt: thẳng, lệch 45°, lệch 90° (bên ưu tiên trước)
        for (double deg : STEER_DEGREES) {

            double off = Math.toRadians(deg) * (deg == 0 ? 1 : detourSide);

            if (tryHeading(want + off, want, spd)) {

                if (deg == 0) {
                    detourUntil = 0;                   // đường thẳng thông rồi
                } else {
                    detourOffset = off;
                    detourSide = off > 0 ? 1 : -1;
                    detourUntil = now() + 500;         // cam kết vòng ~0.5s
                }

                return true;
            }
        }

        // Kẹt hoàn toàn: lần sau thử vòng bên kia
        detourSide = -detourSide;
        detourUntil = 0;
        return false;
    }

    // =====================================
    // 8E. ĐI THEO ĐƯỜNG A*
    // =====================================

    // Đường thẳng từ chân quái tới (tx, ty) có thông không (dùng vòng chân).
    // Dùng isSolidCircle nên quái bay xuyên tường luôn trả về true.
    private boolean hasClearLine(double tx, double ty) {

        double fx = feetX();
        double fy = feetY();
        double dx = tx - fx;
        double dy = ty - fy;
        double dist = Math.hypot(dx, dy);

        int steps = Math.max(1, (int) Math.ceil(dist / 8.0));
        double r = feetRadius();

        for (int s = 1; s <= steps; s++) {
            double t = s / (double) steps;
            if (isSolidCircle(fx + dx * t, fy + dy * t, r)) {
                return false;
            }
        }

        return true;
    }

    private void clearPath() {
        path = null;
        pathIndex = 0;
    }

    // Đi về phía Player: thẳng nếu thông, ngược lại đi theo đường A*.
    // Tìm đường thất bại thì quay về né cục bộ (steerMove).
    protected void chaseMove(double dx, double dy, double distance) {

        double dirX = distance > 0 ? dx / distance : 0;
        double dirY = distance > 0 ? dy / distance : 0;

        // Tâm vòng chân của Player (cùng quy ước với GamePanel.placePlayerAtSpawn)
        double tx = player.getX() + GamePanel.TILE_SIZE / 2.0;
        double ty = player.getY() + GamePanel.TILE_SIZE / 2.0;

        long t = now();

        // 1. Đường thẳng có thông không (kiểm tra theo chu kỳ)
        if (t >= nextLineCheck) {
            lineClear = hasClearLine(tx, ty);
            nextLineCheck = t + LINE_CHECK_INTERVAL_MS;
            if (lineClear) {
                clearPath();
                nextPathTime = 0;   // lần sau bị chắn thì tìm đường ngay
            }
        }

        if (lineClear) {
            steerMove(dirX, dirY);
            return;
        }

        // 2. Bị chắn: cần đường A*
        boolean needPath = t >= nextPathTime
                || (path != null
                    && (pathIndex >= path.length
                        || Math.hypot(tx - pathGoalX, ty - pathGoalY) > REPATH_DISTANCE));

        if (needPath) {

            GameMap map = gp.getGameMap();

            if (map == null) {
                steerMove(dirX, dirY);
                return;
            }

            path = PATHFINDER.findPath(
                    map::canStand,
                    map.getWidth(), map.getHeight(),
                    feetX(), feetY(), tx, ty, feetRadius());

            pathIndex = 0;
            pathGoalX = tx;
            pathGoalY = ty;
            nextPathTime = t + (path == null ? NO_PATH_RETRY_MS : REPATH_INTERVAL_MS);
        }

        if (path == null) {
            // Không có đường (Player ở vùng kín...): né cục bộ cho đỡ đứng chết
            steerMove(dirX, dirY);
            return;
        }

        followPath(dirX, dirY);
    }

    private void followPath(double fallbackDirX, double fallbackDirY) {

        double fx = feetX();
        double fy = feetY();

        // Đến gần điểm hiện tại thì chuyển sang điểm kế
        double reach = Math.max(effectiveSpeed(), 4);

        while (pathIndex < path.length
                && Math.hypot(path[pathIndex][0] - fx, path[pathIndex][1] - fy) <= reach) {
            pathIndex++;
        }

        if (pathIndex >= path.length) {
            // Hết đường: đi thẳng nốt, lần sau tự tìm lại nếu vẫn bị chắn
            clearPath();
            steerMove(fallbackDirX, fallbackDirY);
            return;
        }

        double wx = path[pathIndex][0] - fx;
        double wy = path[pathIndex][1] - fy;
        double len = Math.hypot(wx, wy);

        // Đang theo đường nên bỏ trạng thái đi vòng cục bộ cũ
        detourUntil = 0;

        if (!steerMove(wx / len, wy / len)) {
            // Đường cũ đã bị chắn (cửa đóng, prop mới...): tìm lại sớm
            nextPathTime = Math.min(nextPathTime, now() + 150);
            clearPath();
        }
    }

    // =====================================
    // 8F. GỠ KẸT
    // =====================================

    // Đang đuổi mà gần như không nhích trong STUCK_TIME_MS thì tự cứu:
    //  - xóa đường / hướng đi vòng cũ để tính lại từ đầu
    //  - nếu đang nằm TRONG vật cản thì đẩy ra chỗ trống gần nhất (tới 96px)
    //  - kẹt nhiều lần liên tiếp dù không nằm trong vật cản: nhích ra một đoạn nhỏ
    protected void watchStuck() {

        long t = now();

        // update() không chạy lúc bị choáng / pause: bắt đầu đếm lại cho khỏi tính nhầm
        boolean gap = t - lastWatchTime > 100;
        lastWatchTime = t;

        if (gap || isPlayerInAttackRange()) {
            stuckSince = -1;
            stuckRefX = x;
            stuckRefY = y;
            return;
        }

        if (Math.abs(x - stuckRefX) + Math.abs(y - stuckRefY) >= 4) {
            stuckStrikes = 0;
            stuckSince = -1;
            stuckRefX = x;
            stuckRefY = y;
            return;
        }

        if (stuckSince < 0) {
            stuckSince = t;
            return;
        }

        if (t - stuckSince < STUCK_TIME_MS) {
            return;
        }

        // Kẹt thật: thử lại mỗi STUCK_TIME_MS
        stuckSince = t;

        clearPath();
        nextPathTime = 0;
        nextLineCheck = 0;
        detourUntil = 0;
        detourSide = -detourSide;

        stuckStrikes++;
        if (isBlocked(x, y)) {
            escapeToFreeSpace(STUCK_ESCAPE_RADIUS);
        } else if (stuckStrikes >= 2) {
            // Mắc ở góc / khe hẹp nhiều lần liên tiếp: nhích ra một đoạn nhỏ
            nudgeAround();
        }
    }

    // Nhích quái ra vài pixel, ưu tiên hướng về Player, để thoát khỏi góc kẹt.
    // Chỉ nhích tối đa 18px nên không thể xuyên qua tường (dày 48px).
    private void nudgeAround() {

        double base = Math.atan2(player.getY() - y, player.getX() - x);

        for (int r = 6; r <= 18; r += 6) {
            for (int i = 0; i < 8; i++) {

                double a = base + i * Math.PI / 4;
                int nx = x + (int) Math.round(Math.cos(a) * r);
                int ny = y + (int) Math.round(Math.sin(a) * r);

                if (!isBlocked(nx, ny)) {
                    x = nx;
                    y = ny;
                    return;
                }
            }
        }
    }

    // Tìm chỗ trống gần nhất (quét vòng tròn, bước 4px) rồi dịch quái tới đó
    private boolean escapeToFreeSpace(int maxRadius) {

        for (int r = 4; r <= maxRadius; r += 4) {

            int samples = Math.max(8, r / 2);

            for (int i = 0; i < samples; i++) {

                double a = i * Math.PI * 2 / samples;
                int nx = x + (int) Math.round(Math.cos(a) * r);
                int ny = y + (int) Math.round(Math.sin(a) * r);

                if (!isBlocked(nx, ny)) {
                    x = nx;
                    y = ny;
                    return true;
                }
            }
        }

        return false;
    }

    // =====================================
    // 9. TRUY ĐUỔI PLAYER
    // =====================================

    private void chasePlayer() {

        double dx = player.getX() - x;
        double dy = player.getY() - y;

        double distance = Math.sqrt(dx * dx + dy * dy);

        // Chỉ bỏ cuộc nếu class con đặt loseSightRange nhỏ
        if (distance > loseSightRange) {
            startIdle();
            return;
        }

        if (isPlayerInAttackRange()) {

            if (!requiresFeetAlignment() || isFeetAligned(ALIGN_ENTER_TOLERANCE)) {

                state = MonsterState.ATTACK;
                speed = baseSpeed;
                beginAttackCycle();

                return;
            }

            // Đủ gần nhưng chưa cùng hàng: đi dọc để căn hàng.
            // Nếu đi dọc bị chặn thì tự đi vòng thay vì đứng chết.
            int before = y;
            moveVerticallyToAlign();

            if (y == before && distance > 0) {
                steerMove(dx / distance, dy / distance);
            }

            return;
        }

        if (distance > 0) {
            chaseMove(dx, dy, distance);
        }
    }

    // =====================================
    // 9B. CĂN HÀNG THEO ĐÁY MODEL
    // =====================================

    // Quái đánh từ xa (cầu lửa, laser...) ghi đè trả về false.
    protected boolean requiresFeetAlignment() {
        return true;
    }

    // Dương: Player ở thấp hơn trên màn hình, âm: Player ở cao hơn
    protected double getFeetDy() {
        return (player.getY() + ALIGN_Y_OFFSET) - y;
    }

    protected boolean isFeetAligned(double tolerance) {
        return Math.abs(getFeetDy()) <= tolerance;
    }

    // Đi dọc về phía hàng của Player, không đi quá hàng
    protected void moveVerticallyToAlign() {

        int dyInt = (int) Math.round(getFeetDy());

        if (dyInt == 0) {
            return;
        }

        int step = Math.min(effectiveSpeed(), Math.abs(dyInt));

        tryMove(0, Integer.signum(dyInt) * step);
    }

    // =====================================
    // 10. TẤN CÔNG PLAYER
    // =====================================

    private void attackPlayer() {
        speed = baseSpeed;
        long currentTime = now();
        long castDuration = Math.max(MIN_ATTACK_CAST_MS, attackCooldown);
        long elapsed = currentTime - attackCycleStartTime;

        if (!attackCycleActive) {
            beginAttackCycle();
            elapsed = 0;
        }

        if (!attackHitApplied
                && elapsed >= castDuration * ATTACK_HIT_TIME_FRACTION) {
            attackHitApplied = true;
            if (isPlayerInAttackRange()
                    && (!requiresFeetAlignment() || isFeetAligned(ALIGN_LEAVE_TOLERANCE))) {
                player.takeDamage(getCurrentAttackDamage());
                onAttackPerformed();
            }
        }

        if (elapsed >= castDuration) {
            if (!isPlayerInAttackRange()
                    || (requiresFeetAlignment() && !isFeetAligned(ALIGN_LEAVE_TOLERANCE))) {
                attackCycleActive = false;
                state = MonsterState.CHASE;
                speed = chaseSpeed;
            } else {
                beginAttackCycle();
            }
        }
    }

    private void beginAttackCycle() {
        attackCycleStartTime = now();
        attackCycleActive = true;
        attackHitApplied = false;
    }

    // Hook cho các class kế thừa
    protected void onAttackPerformed() {

    }

    // =====================================
    // 11. TÍNH SÁT THƯƠNG
    // =====================================

    public int getCurrentAttackDamage() {
        int base = (hp * 2 < maxHp) ? (int) Math.round(attackDamage * 1.1) : attackDamage;
        if (ally) {
            Player owner = allyOwner != null ? allyOwner : player;
            if (owner != null) {
                base = Math.max(1, (int) Math.round(base * owner.getAllyDamageMultiplier()));
            }
        }
        return base;
    }

    // =====================================
    // 12. NHẬN SÁT THƯƠNG TỪ PLAYER
    // =====================================

    public void takeDamage(int damage) {

        if (damage <= 0 || hp <= 0) {
            return;
        }

        if (ally) {
            Player owner = allyOwner != null ? allyOwner : player;
            if (owner != null) {
                damage = (int) Math.ceil(damage * owner.getAllyIncomingDamageMultiplier());
                damage = Math.max(0, damage - owner.getAllyFlatDamageReduction());
                if (damage <= 0) return;
            }
        }

        hp -= damage;

        if (hp <= 0) {

            hp = 0;
            state = MonsterState.DEAD;
            deathStartTime = now();

        }
    }

    // =====================================
    // 13. LẤY THÔNG TIN QUÁI VẬT
    // =====================================

    public double getHpPercentage() {
        return (double) hp / maxHp * 100;
    }

    public int getMaxHp() {
        return maxHp;
    }

    public boolean isEncounterBoss() {
        return encounterBoss;
    }

    public void setAlly(boolean ally) {
        boolean wasAlly = this.ally;
        this.ally = ally;
        if (ally) {
            if (this.player != null && this.player != allyTargetProxy) {
                this.allyOwner = this.player;
            }
            this.encounterBoss = false;
            this.isBossMonster = false;
            this.bulletHellCharging = false;
            this.state = MonsterState.IDLE;
            if (!wasAlly) {
                scaleStats(3.0, 2.2);
            }
        }
    }

    public boolean isAlly() {
        return ally;
    }

    public boolean usesGlobalVisualScale() {
        return true;
    }

    public void teleportAllyTo(double feetX, double feetY) {
        this.x = (int) Math.round(feetX - solidOffsetX - solidWidth / 2.0);
        this.y = (int) Math.round(feetY - solidOffsetY - solidHeight / 2.0);
        this.allyTarget = null;
        this.allyAttackAnimTimer = 0;
        if (isAlive()) {
            this.state = MonsterState.IDLE;
        }
        syncAllyVisuals(false);
    }

    private void syncAllyVisuals(boolean justAttacked) {
        if (!cachedVisualFieldsChecked) {
            cachedVisualFieldsChecked = true;
            cachedFacingLeftField = findDeclaredField(getClass(), "facingLeft");
            cachedAttackingField = findDeclaredField(getClass(), "attacking");
            cachedAttackStartField = findDeclaredField(getClass(), "attackStartTime");
        }
        try {
            if (cachedFacingLeftField != null) {
                double horizontal = Math.cos(facingAngle);
                if (horizontal < -0.1) cachedFacingLeftField.setBoolean(this, true);
                else if (horizontal > 0.1) cachedFacingLeftField.setBoolean(this, false);
            }
            if (justAttacked) {
                attackCycleStartTime = now();
                if (cachedAttackingField != null) cachedAttackingField.setBoolean(this, true);
                if (cachedAttackStartField != null) cachedAttackStartField.setLong(this, now());
            } else if (allyAttackAnimTimer <= 0 && cachedAttackingField != null) {
                cachedAttackingField.setBoolean(this, false);
            }
        } catch (IllegalAccessException ignored) {
        }
    }

    private static java.lang.reflect.Field findDeclaredField(Class<?> type, String name) {
        for (Class<?> c = type; c != null && c != Monster.class; c = c.getSuperclass()) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        return null;
    }

    private Player allyOwner;
    private Player allyTargetProxy;
    private boolean allyNativeUpdating;

    public void updateAsAlly(double dt, java.util.List<Monster> enemies) {
        updateAsAlly(dt, enemies, null);
    }

    public void updateAsAlly(double dt, java.util.List<Monster> enemies, java.util.List<Monster> allies) {
        if (!ally) return;
        if (player != null && player != allyTargetProxy) {
            allyOwner = player;
        }
        boolean ccLocked = prepareCombatEffects(dt);
        if (hp <= 0 || state == MonsterState.DEAD) {
            hp = 0;
            if (state != MonsterState.DEAD) {
                state = MonsterState.DEAD;
                deathStartTime = now();
            }
            syncAllyVisuals(false);
            return;
        }
        if (state == MonsterState.HURT) {
            if (now() - hurtStartTime < hurtDuration) {
                syncAllyVisuals(false);
                return;
            }
            state = MonsterState.IDLE;
        }

        allyAttackTimer = Math.max(0, allyAttackTimer - dt);
        allyAttackAnimTimer = Math.max(0, allyAttackAnimTimer - dt);

        if (allyTarget != null && (!allyTarget.isAlive() || allyTarget.isAlly() || enemies == null || !enemies.contains(allyTarget))) {
            allyTarget = null;
        }
        Monster nearest = allyTarget;
        double bestDist = nearest != null ? Math.hypot(nearest.feetX() - feetX(), nearest.feetY() - feetY()) : Double.POSITIVE_INFINITY;
        if (enemies != null) {
            for (Monster m : enemies) {
                if (m == null || m == this || m.isAlly() || !m.isAlive()) continue;
                double d = Math.hypot(m.feetX() - feetX(), m.feetY() - feetY());
                if (d < bestDist) {
                    bestDist = d;
                    nearest = m;
                }
            }
        }
        allyTarget = nearest;

        boolean hasEnemy = nearest != null;
        if (hasEnemy) {
            Player realPlayer = this.player;
            try {
                if (allyTargetProxy == null) {
                    allyTargetProxy = new Player(null) {
                        @Override public double getX() {
                            return allyTarget != null ? allyTarget.feetX() - GamePanel.TILE_SIZE / 2.0 : 0;
                        }
                        @Override public double getY() {
                            return allyTarget != null ? allyTarget.feetY() - GamePanel.TILE_SIZE / 2.0 : 0;
                        }
                        @Override public void takeDamage(int damage) {
                            if (allyTarget != null && allyTarget.isAlive()) {
                                allyTarget.takeDamage(damage);
                            }
                        }
                        @Override public void knockback(int dx, int dy) {
                            if (allyTarget != null && allyTarget.isAlive()) {
                                allyTarget.tryMove(dx, dy);
                            }
                        }
                    };
                }
                this.player = allyTargetProxy;
                this.allyNativeUpdating = true;
                this.update();
            } finally {
                this.allyNativeUpdating = false;
                this.player = realPlayer;
            }
            return;
        }
        if (ccLocked) {
            syncAllyVisuals(false);
            return;
        }

        double targetX;
        double targetY;
        if (player != null) {
            double px = player.getX() + GamePanel.TILE_SIZE / 2.0;
            double py = player.getY() + GamePanel.TILE_SIZE / 2.0;
            if (allies != null && allies.size() > 1) {
                int idx = Math.max(0, allies.indexOf(this));
                double angle = (2.0 * Math.PI * idx) / allies.size();
                targetX = px + Math.cos(angle) * 58.0;
                targetY = py + Math.sin(angle) * 58.0;
            } else {
                targetX = px;
                targetY = py;
            }
        } else {
            return;
        }

        double dx = targetX - feetX();
        double dy = targetY - feetY();
        double dist = Math.hypot(dx, dy);
        boolean hasLos = !hasEnemy
                || gp == null
                || gp.getGameMap() == null
                || gp.getGameMap().hasLineOfSight(feetX(), feetY(), targetX, targetY);
        double stopDist = hasEnemy
                ? (hasLos ? Math.max(28.0, attackRange * 0.75) : 12.0)
                : (allies != null && allies.size() > 1 ? 14.0 : 56.0);

        if (dx != 0 || dy != 0) {
            facingAngle = Math.atan2(dy, dx);
        }

        // Lực đẩy tách nhau giữa các đồng minh để không đứng trùng thành 1 cục
        if (allies != null && allies.size() > 1) {
            double sepX = 0, sepY = 0;
            for (Monster other : allies) {
                if (other == null || other == this || !other.isAlive()) continue;
                double odx = feetX() - other.feetX();
                double ody = feetY() - other.feetY();
                double od = Math.hypot(odx, ody);
                if (od > 0.001 && od < 38.0) {
                    double push = (38.0 - od) / 38.0 * 2.5;
                    sepX += (odx / od) * push;
                    sepY += (ody / od) * push;
                }
            }
            if (sepX != 0 || sepY != 0) {
                tryMove((int) Math.round(sepX), (int) Math.round(sepY));
            }
        }

        boolean moving = false;
        if ((dist > stopDist || !hasLos) && (!hasLos || allyAttackAnimTimer <= 0)) {
            double moveStep = effectiveSpeed() * dt * 60.0;
            double step = hasLos ? Math.min(dist - stopDist, moveStep) : moveStep;
            if (step > 0.5 && dist > 1e-4) {
                double baseAngle = Math.atan2(dy, dx);
                int prevX = x;
                int prevY = y;
                tryMove((int) Math.round(Math.cos(baseAngle) * step),
                        (int) Math.round(Math.sin(baseAngle) * step));
                if (x == prevX && y == prevY) {
                    double[] offsets = {
                            Math.PI / 4, -Math.PI / 4,
                            Math.PI / 2, -Math.PI / 2,
                            3 * Math.PI / 4, -3 * Math.PI / 4
                    };
                    for (double offset : offsets) {
                        double a = baseAngle + offset;
                        tryMove((int) Math.round(Math.cos(a) * step),
                                (int) Math.round(Math.sin(a) * step));
                        if (x != prevX || y != prevY) {
                            facingAngle = a;
                            break;
                        }
                    }
                }
                moving = (x != prevX || y != prevY);
            }
        }

        boolean justAttacked = false;
        if (hasEnemy && hasLos && dist <= stopDist + nearest.radius() + 18.0 && allyAttackTimer <= 0) {
            allyAttackTimer = 0.75;
            allyAttackAnimTimer = 0.42;
            justAttacked = true;
            state = MonsterState.ATTACK;
            nearest.takeDamage(Math.max(8, getCurrentAttackDamage()));
        } else if (hasLos && allyAttackAnimTimer > 0) {
            state = MonsterState.ATTACK;
        } else if (moving || !hasLos) {
            state = MonsterState.CHASE;
        } else {
            state = MonsterState.IDLE;
        }
        syncAllyVisuals(justAttacked);
    }

    /** Applies level progression after construction while preserving each monster's moveset. */
    public void scaleForEncounter(int level, boolean boss, int bossPhase) {
        int stage = Math.max(0, Math.min(4, level));
        encounterBoss = boss;
        encounterStage = stage;
        isBossMonster = boss;
        bulletHellCooldownTimer = 1.0 + Math.random() * 2.8;
        bulletHellCharging = false;
        double hpScale = boss
                ? (1.50 + stage * 0.28 + bossPhase * 0.20)
                : switch (stage) {
                    case 0 -> 1.00;
                    case 1 -> 1.25;
                    case 2 -> 1.55;
                    case 3 -> 1.90;
                    default -> 2.35;
                };
        double damageScale = boss
                ? (1.20 + stage * 0.14 + bossPhase * 0.15)
                : switch (stage) {
                    case 0 -> 1.00;
                    case 1 -> 1.12;
                    case 2 -> 1.26;
                    case 3 -> 1.42;
                    default -> 1.60;
                };
        maxHp = Math.max(1, (int) Math.round(maxHp * hpScale));
        hp = maxHp;
        attackDamage = Math.max(1, (int) Math.round(attackDamage * damageScale));
        // Boss to hon 1.20 lan da nam trong visualScale (PlayState), khong nhan lai o day
        if (boss) setCombatHitRadius(combatHitRadius * 1.15);
    }

    public void increaseMaxHealth(double multiplier) {
        double scale = Math.max(1, multiplier);
        maxHp = Math.max(1, (int) Math.round(maxHp * scale));
        hp = Math.max(1, (int) Math.round(hp * scale));
    }

    /** Nhan (hoac giam) mau va sat thuong. Dung cho boss duoc trieu hoi bi giam chi so (vd 0.5 = giam 50%). */
    public void scaleStats(double hpMultiplier, double damageMultiplier) {
        double hpMul = Math.max(0.01, hpMultiplier);
        double dmgMul = Math.max(0.01, damageMultiplier);
        maxHp = Math.max(1, (int) Math.round(maxHp * hpMul));
        hp = Math.max(1, (int) Math.round(hp * hpMul));
        attackDamage = Math.max(1, (int) Math.round(attackDamage * dmgMul));
        bulletDamageScale *= dmgMul;
    }

    public void applyDemonHeartBuff(double hpMultiplier, double damageMultiplier) {
        if (hpMultiplier > 1.0) {
            maxHp = Math.max(1, (int) Math.round(maxHp * hpMultiplier));
            hp = maxHp;
        }
        if (damageMultiplier > 1.0) {
            attackDamage = Math.max(1, (int) Math.round(attackDamage * damageMultiplier));
            bulletDamageScale *= damageMultiplier;
        }
    }

    public boolean isDead() {
        return hp <= 0;
    }

    @Override public double x() { return x + solidOffsetX + solidWidth / 2.0; }
    @Override public double y() {
        // Tam hitbox cach day o (chan quai) mot doan, doan do cung duoc phong theo visualScale
        double centerFromTop = solidOffsetY + solidHeight / 2.0 + combatOffsetY;
        return y + GamePanel.TILE_SIZE - (GamePanel.TILE_SIZE - centerFromTop) * visualScale;
    }
    public double feetX() { return x + solidOffsetX + solidWidth / 2.0; }
    public double feetY() { return y + solidOffsetY + solidHeight / 2.0; }
    @Override public double radius() { return combatHitRadius * visualScale; }
    @Override public long deathRevision() { return isDead() || state == MonsterState.DEAD ? 1 : 0; }
    @Override public boolean isAlive() { return hp > 0 && state != MonsterState.DEAD; }
    @Override public boolean crowdControlImmune() { return encounterBoss; }

    @Override public void takeDamage(double amount) {
        if (amount > 0 && isAlive()) takeDamage(Math.max(1, (int) Math.round(amount)));
    }

    @Override public void apply(StatusEffect effect) {
        if (effect == null || !isAlive()) return;
        if (crowdControlImmune() && (effect.type() == StatusEffect.Type.SLOW
                || effect.type() == StatusEffect.Type.STUNNED || effect.type() == StatusEffect.Type.ROOTED)) return;
        combatStatuses.apply(effect);
    }

    @Override public void removeStatus(StatusEffect.Type type) { combatStatuses.remove(type); }

    @Override public void trapFor(double seconds) {
        if (seconds > 0 && isAlive()) {
            combatStatuses.apply(new StatusEffect(StatusEffect.Type.ROOTED, seconds, 1));
        }
    }

    @Override public void knockback(double angle, double distance, double duration) {
        if (crowdControlImmune() || !isAlive() || distance <= 0 || duration <= 0) return;
        knockbackVelocityX = Math.cos(angle) * distance / duration;
        knockbackVelocityY = Math.sin(angle) * distance / duration;
        knockbackRemaining = duration;
        knockbackRemainderX = knockbackRemainderY = 0;
    }

    protected boolean updateCombatEffects(double dt) {
        if (combatEffectsPrepared) {
            combatEffectsPrepared = false;
            return preparedCombatLocked;
        }
        combatStatuses.update(dt);
        boolean knockedBack = knockbackRemaining > 0;
        if (knockedBack) {
            double step = Math.min(dt, knockbackRemaining);
            knockbackRemainderX += knockbackVelocityX * step;
            knockbackRemainderY += knockbackVelocityY * step;
            int dx = (int) Math.round(knockbackRemainderX);
            int dy = (int) Math.round(knockbackRemainderY);
            knockbackRemainderX -= dx;
            knockbackRemainderY -= dy;
            if ((dx != 0 || dy != 0) && !tryMove(dx, dy)) knockbackRemaining = 0;
            else knockbackRemaining = Math.max(0, knockbackRemaining - step);
        }
        return knockedBack || combatStatuses.has(StatusEffect.Type.STUNNED)
                || combatStatuses.has(StatusEffect.Type.ROOTED);
    }

    /** Advances shared control effects before any monster-specific AI update. */
    public final boolean prepareCombatEffects(double dt) {
        gameClock += dt * 1000.0;
        combatEffectsPrepared = false;
        preparedCombatLocked = updateCombatEffects(dt);
        // Subclasses may also call the shared helper; make that call reuse this result.
        combatEffectsPrepared = true;
        return preparedCombatLocked;
    }

    private int effectiveSpeed() {
        double slow = combatStatuses.magnitude(StatusEffect.Type.SLOW);
        double baseSpeed = speed;
        if (ally) {
            Player owner = allyOwner != null ? allyOwner : player;
            if (owner != null) {
                baseSpeed = owner.getCurrentMoveSpeed();
            }
        }
        return Math.max(1, (int) Math.round(baseSpeed * Math.max(.1, 1 - slow)));
    }

    // =====================================
    // 14. KIỂM TRA ĐIỀU KIỆN XÓA QUÁI VẬT
    // =====================================

    public boolean isRemovalReady() {

        return state == MonsterState.DEAD
                && now() - deathStartTime >= deathAnimationDuration;
    }

    // =====================================
    // 15. TRUY CẬP PLAYER TỪ CLASS CON
    // =====================================

    protected Player getPlayer() {
        return player;
    }

    // =====================================
    // 16. KIỂM TRA PHẠM VI TẤN CÔNG
    // =====================================

    protected boolean isPlayerInAttackRange() {

        double dx = player.getX() - x;
        double dy = player.getY() - y;

        double distance = Math.sqrt(dx * dx + dy * dy);

        return distance <= attackRange;
    }

    // =====================================
    // 17. THANH MÁU (CHỈ HIỆN KHI BỊ ĐÁNH)
    // =====================================

    // Kích thước và vị trí model đang được vẽ. Mặc định là 1 ô (x, y).
    // Class con vẽ sprite to hơn hoặc lệch thì ghi đè các hàm này.
    protected int getModelWidth() {
        return GamePanel.TILE_SIZE;
    }

    protected int getModelDrawX() {
        return x;
    }

    protected int getModelDrawY() {
        return y;
    }

    // Dịch thanh máu lên/xuống thêm (pixel), dùng khi sprite có viền
    // trong suốt phía trên. Số dương: kéo xuống sát đầu hơn.
    protected int getHpBarOffsetY() {
        return 0;
    }

    protected int getHealthBarY(int barHeight) {
        return y - healthBarTopOffset - barHeight / 2 + 8 + getHpBarOffsetY();
    }

    public final void setHealthBarLayout(int width, int topOffset) {
        healthBarWidth = Math.max(48, width);
        healthBarTopOffset = Math.max(0, topOffset);
    }

    public final void setCombatHitRadius(double radius) {
        combatHitRadius = Math.max(1, radius);
    }

    /**
     * Đo vùng pixel nhìn thấy của sprite, rồi đặt tâm + bán kính vòng tròn
     * trúng đòn cho vừa model. (Frame ĐÃ PHÓNG TO sẵn.)
     *
     * frames  : các frame đã phóng to, hướng phải (thường là idle)
     * anchorX : cột trong frame trùng với giữa ô quái (x + TILE/2)
     * groundY : hàng trong frame trùng với đáy ô quái (y + TILE)
     * fill    : 1.0 = vòng vừa chạm mép model, <1 hẹp hơn, >1 rộng hơn
     */
    protected final void fitCombatHitboxToSprite(
            BufferedImage[] frames, int anchorX, int groundY, double fill) {

        fitCombatHitboxToSprite(frames, anchorX, groundY, 1.0, fill);
    }

    /**
     * Như trên, nhưng frame CHƯA phóng to: anchorX, groundY tính theo pixel
     * ảnh gốc, scale là hệ số phóng to lúc vẽ (DRAW_SCALE).
     */
    protected final void fitCombatHitboxToSprite(
            BufferedImage[] frames, int anchorX, int groundY,
            double scale, double fill) {

        double halfW = 0;
        double top = Double.POSITIVE_INFINITY;
        double bottom = Double.NEGATIVE_INFINITY;

        for (BufferedImage f : frames) {

            if (f == null) continue;

            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE;
            int maxX = -1, maxY = -1;

            for (int py = 0; py < f.getHeight(); py++) {
                for (int px = 0; px < f.getWidth(); px++) {
                    if (((f.getRGB(px, py) >>> 24) & 0xFF) > 40) {
                        minX = Math.min(minX, px);
                        maxX = Math.max(maxX, px);
                        minY = Math.min(minY, py);
                        maxY = Math.max(maxY, py);
                    }
                }
            }

            if (maxX < 0) continue;   // frame trống

            halfW = Math.max(halfW,
                    Math.max(anchorX - minX, maxX + 1 - anchorX) * scale);
            top = Math.min(top, (minY - groundY) * scale);
            bottom = Math.max(bottom, (maxY + 1 - groundY) * scale);
        }

        applyFittedHitbox(halfW, top, bottom, fill);
    }

    /**
     * Dành cho quái vẽ thẳng từ sprite sheet.
     *
     * frames : mỗi frame { x0, x1, anchorX, y0, y1 } (x1, y1 bao gồm pixel cuối,
     *          anchorX là tọa độ tuyệt đối trên sheet, đáy ô nằm ngay dưới y1)
     * scale  : hệ số phóng to lúc vẽ (DRAW_SCALE)
     * fill   : 1.0 = vòng vừa chạm mép model
     */
    protected final void fitCombatHitboxToSheet(
            BufferedImage sheet, int[][] frames, double scale, double fill) {

        double halfW = 0;
        double top = Double.POSITIVE_INFINITY;
        double bottom = Double.NEGATIVE_INFINITY;

        for (int[] f : frames) {

            int x0 = Math.max(0, f[0]);
            int x1 = Math.min(sheet.getWidth() - 1, f[1]);
            int y0 = Math.max(0, f[3]);
            int y1 = Math.min(sheet.getHeight() - 1, f[4]);

            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE;
            int maxX = -1, maxY = -1;

            for (int py = y0; py <= y1; py++) {
                for (int px = x0; px <= x1; px++) {
                    if (((sheet.getRGB(px, py) >>> 24) & 0xFF) > 40) {
                        minX = Math.min(minX, px);
                        maxX = Math.max(maxX, px);
                        minY = Math.min(minY, py);
                        maxY = Math.max(maxY, py);
                    }
                }
            }

            if (maxX < 0) continue;   // frame trống

            double ground = f[4] + 1;

            halfW = Math.max(halfW,
                    Math.max(f[2] - minX, maxX + 1 - f[2]) * scale);
            top = Math.min(top, (minY - ground) * scale);
            bottom = Math.max(bottom, (maxY + 1 - ground) * scale);
        }

        applyFittedHitbox(halfW, top, bottom, fill);
    }

    // top, bottom: mép trên/dưới của model so với đáy ô (âm = phía trên)
    private void applyFittedHitbox(
            double halfW, double top, double bottom, double fill) {

        if (Double.isInfinite(top) || Double.isInfinite(bottom)) return;

        fittedSpriteTop = top;
        double centerY = GamePanel.TILE_SIZE + (top + bottom) / 2.0;
        double halfH = (bottom - top) / 2.0;

        combatOffsetY = centerY - (solidOffsetY + solidHeight / 2.0);
        combatHitRadius = Math.max(1, Math.max(halfW, halfH) * fill);
    }

    public final void drawHealthBarOverlay(Graphics2D g2) {
        drawHealthBarOverlay(g2, 1.0);
    }

    /** visualScale: quai dang duoc ve phong to quanh chan bao nhieu lan, thanh mau duoc nang len tuong ung. */
    public final void drawHealthBarOverlay(Graphics2D g2, double visualScale) {
        if (!isAlive() || encounterBoss) return;

        int barHeight = Math.max(9, healthBarWidth * (724 / 3) / 2172);
        int centerX = (int) Math.round(x());
        int barX = centerX - healthBarWidth / 2;
        double feetY = y + GamePanel.TILE_SIZE;
        int barY;
        if (!Double.isNaN(fittedSpriteTop)) {
            barY = (int) Math.round(feetY + fittedSpriteTop * visualScale) - barHeight - 6;
        } else {
            barY = getHealthBarY(barHeight);
            barY = (int) Math.round(feetY - (feetY - barY) * visualScale);
        }
        MonsterHealthBar.draw(g2, barX, barY, healthBarWidth, hp / (double) maxHp);
    }

    public final void drawDebugHitboxes(Graphics2D g) {
        Color oldColor = g.getColor();
        java.awt.Stroke oldStroke = g.getStroke();
        try {
            g.setStroke(new BasicStroke(1.5f));

            // Hitbox va chạm tường (vòng chân) - màu đỏ
            g.setColor(new Color(255, 70, 70, 210));
            double fr = feetRadius();
            double fcx = x + solidOffsetX + solidWidth / 2.0;
            double fcy = y + solidOffsetY + solidHeight / 2.0;
            int fd = (int) Math.ceil(fr * 2);
            g.drawOval((int) Math.round(fcx - fr), (int) Math.round(fcy - fr), fd, fd);

            // Đường A* đang đi - màu xanh
            double[][] p = path;
            if (p != null && pathIndex < p.length) {
                g.setColor(new Color(60, 220, 255, 220));
                int px = (int) Math.round(feetX());
                int py = (int) Math.round(feetY());
                for (int i = pathIndex; i < p.length; i++) {
                    int nx = (int) Math.round(p[i][0]);
                    int ny = (int) Math.round(p[i][1]);
                    g.drawLine(px, py, nx, ny);
                    g.drawOval(nx - 2, ny - 2, 4, 4);
                    px = nx;
                    py = ny;
                }
            }

            // Dòng chẩn đoán trên đầu quái
            boolean locked = combatStatuses.has(StatusEffect.Type.STUNNED)
                    || combatStatuses.has(StatusEffect.Type.ROOTED)
                    || knockbackRemaining > 0;
            String info = state
                    + (locked ? " LOCKED" : "")
                    + (isBlocked(x, y) ? " EMBEDDED" : "")
                    + (lineClear ? " line:ok" : " line:BLOCKED")
                    + (path == null ? " path:none" : " path:" + path.length);
            int tx0 = x - 20;
            int ty0 = y - 6;
            g.setColor(Color.BLACK);
            g.drawString(info, tx0 + 1, ty0 + 1);
            g.setColor(Color.WHITE);
            g.drawString(info, tx0, ty0);

            // Hitbox trúng đòn - màu vàng
            g.setColor(new Color(255, 210, 40, 220));
            int diameter = (int) Math.ceil(radius() * 2);
            g.drawOval((int) Math.round(this.x() - radius()),
                    (int) Math.round(this.y() - radius()), diameter, diameter);
        } finally {
            g.setColor(oldColor);
            g.setStroke(oldStroke);
        }
    }

    // =====================================
    // 18. VẼ MONSTER MẶC ĐỊNH
    // =====================================

    public void draw(Graphics2D g2) {

        // Hiệu ứng nhấp nháy khi chết (dùng đồng hồ game nên đứng yên khi pause)
        if (state == MonsterState.DEAD) {

            long elapsed = now() - deathStartTime;

            if (elapsed >= deathAnimationDuration) {
                return;
            }

            boolean visible = (elapsed / blinkInterval) % 2 == 0;

            if (!visible) {
                return;
            }
        }

        int size = GamePanel.TILE_SIZE;

        // Vẽ thân Monster
        g2.setColor(Color.RED);
        g2.fillOval(x, y, size, size);

    }

    // =========================================================================
    // BULLET HELL ENGINE (TOUHOU / SOUL KNIGHT)
    // =========================================================================

    // Tối ưu hiệu năng: Cache trước các bảng màu cố định theo màn (Zero Allocation)
    private static final Color[] STAGE_CORE_COLORS = {
        new Color(195, 100, 255), // Màn 0: Tím Amethyst neon rực rỡ
        new Color(40, 235, 140),  // Màn 1: Xanh lục bảo ngọc rực sáng
        new Color(45, 220, 255),  // Màn 2: Lam băng giá phát quang
        new Color(255, 75, 190),  // Màn 3: Hồng ma pháp rực rỡ
        new Color(255, 115, 30)   // Màn 4: Cam lửa hỏa ngục rực sáng
    };

    private static final Color[] STAGE_GLOW_COLORS = {
        new Color(165, 65, 255),
        new Color(25, 205, 110),
        new Color(20, 180, 255),
        new Color(255, 45, 165),
        new Color(255, 70, 15)
    };

    private static final Color[] STAGE_TELEGRAPH_COLORS = {
        new Color(175, 80, 255),
        new Color(40, 215, 130),
        new Color(50, 205, 255),
        new Color(255, 75, 175),
        new Color(255, 90, 30)
    };

    private static final int[] STAGE_BASE_DAMAGES = {5, 7, 9, 11, 13};

    private void updateBulletHell(double dt) {
        if (ally || player == null || hp <= 0 || state == MonsterState.DEAD) {
            bulletHellCharging = false;
            return;
        }

        // Tọa độ tâm quái & Player
        double mx = x + GamePanel.TILE_SIZE / 2.0;
        double my = y + GamePanel.TILE_SIZE / 2.0;
        double px = player.getX() + GamePanel.TILE_SIZE / 2.0;
        double py = player.getY() + GamePanel.TILE_SIZE / 2.0;
        double dx = px - mx;
        double dy = py - my;

        // Chỉ bắn khi Player trong tầm phòng (520px, tối ưu khoảng cách bình phương tránh Math.hypot)
        if (dx * dx + dy * dy > 520.0 * 520.0) {
            bulletHellCharging = false;
            return;
        }

        if (bulletHellCharging) {
            bulletHellChargeTimer -= dt;
            if (bulletHellChargeTimer <= 0) {
                bulletHellCharging = false;
                fireBulletHellAttack(mx, my, px, py);

                // Thời gian hồi chiêu tiếp theo phân bổ theo độ khó từ DỄ đến KHÓ (giãn nhịp màn 4-5 để né được):
                double nextCooldown = switch (encounterStage) {
                    case 0 -> 4.6 + Math.random() * 1.4; // Màn 0: 4.6s - 6.0s
                    case 1 -> 4.0 + Math.random() * 1.2; // Màn 1: 4.0s - 5.2s
                    case 2 -> 3.5 + Math.random() * 1.1; // Màn 2: 3.5s - 4.6s
                    case 3 -> 3.1 + Math.random() * 1.0; // Màn 3: 3.1s - 4.1s
                    default -> 2.8 + Math.random() * 0.9;// Màn 4: 2.8s - 3.7s
                };
                if (isBossMonster) nextCooldown *= 0.80;
                bulletHellCooldownTimer = nextCooldown;
            }
        } else {
            bulletHellCooldownTimer -= dt;
            if (bulletHellCooldownTimer <= 0) {
                bulletHellCharging = true;
                bulletHellChargeTimer = getBulletHellChargeDuration();
            }
        }
    }

    private double getBulletHellChargeDuration() {
        double base = switch (encounterStage) {
            case 0 -> 0.75; // Màn dễ tụ lực lâu hơn để người chơi kịp nhận biết và né
            case 1 -> 0.68;
            case 2 -> 0.60;
            case 3 -> 0.54;
            default -> 0.50;
        };
        return isBossMonster ? base * 0.85 : base;
    }

    private void fireBulletHellAttack(double mx, double my, double px, double py) {
        int stageIdx = Math.max(0, Math.min(STAGE_CORE_COLORS.length - 1, encounterStage));
        Color core = STAGE_CORE_COLORS[stageIdx];
        Color glow = STAGE_GLOW_COLORS[stageIdx];
        int damage = STAGE_BASE_DAMAGES[stageIdx];
        if (isBossMonster) damage = (int) Math.round(damage * 1.2);
        if (bulletDamageScale != 1.0) damage = Math.max(1, (int) Math.round(damage * bulletDamageScale));

        // Phân bổ số lượng chiêu: Màn dễ ít chiêu (3 chiêu), màn khó nhiều chiêu (đủ 5 chiêu)
        // Boss ở MỌI màn đều có đủ cả 5 chiêu!
        int availableSkills = isBossMonster ? 5 : switch (encounterStage) {
            case 0 -> 3; // Màn 0: 3 chiêu cơ bản (Quạt, Vòng tròn, Hoa cải nhẹ)
            case 1 -> 4; // Màn 1: 4 chiêu (thêm Quạt nảy tường)
            default -> 5; // Màn 2, 3, 4: Đầy đủ cả 5 chiêu (thêm Vòi rồng xoắn ốc)
        };

        int skill = (int) (Math.random() * availableSkills);

        switch (skill) {
            case 0 -> {
                // CHIÊU 1: CHÙM ĐẠN HÌNH RẺ QUẠT (Fan Spread)
                int count;
                double speed, spread;
                switch (encounterStage) {
                    case 0 -> { count = isBossMonster ? 3 : 2; speed = 88.0; spread = 36.0; }
                    case 1 -> { count = isBossMonster ? 4 : 3; speed = 102.0; spread = 44.0; }
                    case 2 -> { count = isBossMonster ? 5 : 4; speed = 114.0; spread = 52.0; }
                    case 3 -> { count = isBossMonster ? 6 : 4; speed = 124.0; spread = 60.0; }
                    default -> { count = isBossMonster ? 7 : 5; speed = 132.0; spread = 68.0; }
                }
                EnemyBulletManager.spawnFan(mx, my, px, py, count, spread, speed, damage, core, glow);
            }
            case 1 -> {
                // CHIÊU 2: VÒNG TRÒN / TINH TÚ / VÒNG KÉP 360° (Ring / Star Cross / Double Ring)
                switch (encounterStage) {
                    case 0 -> {
                        int count = isBossMonster ? 6 : 4;
                        EnemyBulletManager.spawnRing(mx, my, count, 0, 85.0, damage, core, glow);
                    }
                    case 1 -> {
                        int branches = isBossMonster ? 6 : 5;
                        EnemyBulletManager.spawnCross(mx, my, Math.atan2(py - my, px - mx), branches, 98.0, damage, core, glow);
                    }
                    case 2 -> {
                        int count = isBossMonster ? 10 : 7;
                        EnemyBulletManager.spawnRing(mx, my, count, 0, 114.0, damage, core, glow);
                    }
                    case 3 -> {
                        int count = isBossMonster ? 11 : 8;
                        EnemyBulletManager.spawnRing(mx, my, count, 0, 120.0, damage, core, glow);
                        EnemyBulletManager.spawnFan(mx, my, px, py, 2, 22.0, 128.0, damage, core, glow);
                    }
                    default -> {
                        int count = isBossMonster ? 10 : 7;
                        EnemyBulletManager.spawnDoubleRing(mx, my, count, 130.0, damage, core, glow);
                    }
                }
            }
            case 2 -> {
                // CHIÊU 3: BÃO HOA CẢI TÁN XẠ (Chaotic Shotgun Burst)
                int count;
                double speed;
                switch (encounterStage) {
                    case 0 -> { count = isBossMonster ? 5 : 3; speed = 86.0; }
                    case 1 -> { count = isBossMonster ? 7 : 5; speed = 100.0; }
                    case 2 -> { count = isBossMonster ? 9 : 7; speed = 114.0; }
                    case 3 -> { count = isBossMonster ? 11 : 8; speed = 124.0; }
                    default -> { count = isBossMonster ? 12 : 9; speed = 134.0; }
                }
                EnemyBulletManager.spawnChaoticShotgun(mx, my, px, py, count, speed, damage, core, glow);
            }
            case 3 -> {
                // CHIÊU 4: CHÙM ĐẠN NẢY TƯỜNG (Bouncing Fan)
                int count, bounces;
                double speed, spread;
                switch (encounterStage) {
                    case 0 -> { count = isBossMonster ? 3 : 2; bounces = 1; speed = 86.0; spread = 36.0; }
                    case 1 -> { count = isBossMonster ? 4 : 3; bounces = 1; speed = 100.0; spread = 42.0; }
                    case 2 -> { count = isBossMonster ? 4 : 3; bounces = 2; speed = 112.0; spread = 48.0; }
                    case 3 -> { count = isBossMonster ? 5 : 4; bounces = 2; speed = 122.0; spread = 54.0; }
                    default -> { count = isBossMonster ? 6 : 4; bounces = 2; speed = 130.0; spread = 60.0; }
                }
                EnemyBulletManager.spawnBouncingFan(mx, my, px, py, count, spread, speed, damage, core, glow, bounces);
            }
            default -> {
                // CHIÊU 5: VÒI RỒNG XOẮN ỐC LIÊN THANH (Spiral Stream)
                int count;
                double speed;
                switch (encounterStage) {
                    case 0 -> { count = isBossMonster ? 8 : 6; speed = 88.0; }
                    case 1 -> { count = isBossMonster ? 10 : 8; speed = 102.0; }
                    case 2 -> { count = isBossMonster ? 12 : 10; speed = 116.0; }
                    case 3 -> { count = isBossMonster ? 14 : 11; speed = 124.0; }
                    default -> { count = isBossMonster ? 16 : 13; speed = 132.0; }
                }
                EnemyBulletManager.spawnSpiral(mx, my, count, Math.atan2(py - my, px - mx), speed, damage, core, glow);
            }
        }
    }

    public void drawBulletHellTelegraph(Graphics2D g2) {
        if (!bulletHellCharging || hp <= 0 || state == MonsterState.DEAD) return;

        int mx = (int) Math.round(x + GamePanel.TILE_SIZE / 2.0);
        int my = (int) Math.round(y + GamePanel.TILE_SIZE / 2.0);

        int stageIdx = Math.max(0, Math.min(STAGE_TELEGRAPH_COLORS.length - 1, encounterStage));
        Color stageColor = STAGE_TELEGRAPH_COLORS[stageIdx];

        double maxCharge = getBulletHellChargeDuration();
        double progress = Math.max(0.0, Math.min(1.0, bulletHellChargeTimer / maxCharge));
        int r = (int) Math.round(12.0 + progress * 22.0);
        int alpha = (int) Math.round(100 + (1.0 - progress) * 155);

        var oldComp = g2.getComposite();
        var oldHints = g2.getRenderingHints();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, alpha / 255f));

        // 1. VÒNG MA PHÁP RETICLE 16-BIT (4 góc ngắm pixel co dần về tâm)
        int cornerLen = Math.max(4, r / 3);
        g2.setColor(stageColor);

        // Góc trên-trái
        g2.fillRect(mx - r, my - r, cornerLen, 2);
        g2.fillRect(mx - r, my - r, 2, cornerLen);

        // Góc trên-phải
        g2.fillRect(mx + r - cornerLen, my - r, cornerLen, 2);
        g2.fillRect(mx + r - 2, my - r, 2, cornerLen);

        // Góc dưới-trái
        g2.fillRect(mx - r, my + r - 2, cornerLen, 2);
        g2.fillRect(mx - r, my + r - cornerLen, 2, cornerLen);

        // Góc dưới-phải
        g2.fillRect(mx + r - cornerLen, my + r - 2, cornerLen, 2);
        g2.fillRect(mx + r - 2, my + r - cornerLen, 2, cornerLen);

        // 4 vạch ngắm pixel hướng chính (N, S, E, W)
        g2.fillRect(mx - 1, my - r - 3, 2, 4);
        g2.fillRect(mx - 1, my + r, 2, 4);
        g2.fillRect(mx - r - 3, my - 1, 4, 2);
        g2.fillRect(mx + r, my - 1, 4, 2);

        // Tâm cảnh báo điểm sáng pixel trắng
        g2.setColor(Color.WHITE);
        g2.fillRect(mx - 1, my - 1, 3, 3);

        // 2. BIỂU TƯỢNG CẢNH BÁO [ ! ] 16-BIT RETRO JRPG TRÊN ĐẦU QUÁI
        g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 1.0f));
        int alertX = mx;
        int alertY = (int) Math.round(my - GamePanel.TILE_SIZE * 0.75);

        // Hộp thoại pixel 1px viền đen
        g2.setColor(new Color(15, 10, 15));
        g2.fillRect(alertX - 5, alertY - 14, 11, 13);
        g2.fillRect(alertX - 1, alertY - 1, 3, 2); // Chóp nhọn trỏ xuống

        // Thân hộp thoại màu vàng tươi / màu theo màn
        g2.setColor(new Color(255, 220, 40));
        g2.fillRect(alertX - 4, alertY - 13, 9, 11);

        // Chấm than pixel màu đỏ sẫm đặc trưng
        g2.setColor(new Color(190, 20, 20));
        g2.fillRect(alertX - 1, alertY - 11, 3, 5); // Thân chấm than
        g2.fillRect(alertX - 1, alertY - 5, 3, 2);  // Chấm chân

        g2.setComposite(oldComp);
        g2.setRenderingHints(oldHints);
    }
}