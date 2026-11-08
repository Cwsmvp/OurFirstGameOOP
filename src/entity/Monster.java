package entity;

import java.awt.Color;
import java.awt.Graphics2D;

import Main.GamePanel;

public class Monster {

    // =====================================
    // 1. THÔNG TIN CƠ BẢN
    // =====================================

    private GamePanel gp;
    private Player player;

    // Vị trí quái vật
    public int x, y;

    // Tốc độ di chuyển
    private final int baseSpeed;
    private final int chaseSpeed;
    public int speed;

    // Máu
    private final int maxHp;
    public int hp;

    // Sát thương cơ bản
    protected final int attackDamage;

    // Thời gian hồi chiêu (ms thời gian GAME, không tính lúc pause)
    protected long attackCooldown = 500;

    private long lastAttackTime = 0;

    // =====================================
    // 1B. ĐỒNG HỒ GAME (DỪNG KHI PAUSE)
    // =====================================

    // Số ms trôi qua cho mỗi lần update(). Đổi lại nếu game không chạy 60 FPS.
    protected static final double FRAME_MS = 1000.0 / 60;

    // Đồng hồ riêng của quái: chỉ tăng khi update() thực sự chạy.
    // Pause => update() không chạy => hồi chiêu, choáng, chết, tuần tra,
    // thanh máu đều đứng yên.
    private double gameClock = 0;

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

    // Thanh máu chỉ hiện sau khi bị Player đánh
    protected boolean hasBeenHit = false;
    protected long lastHitTime = 0;

    // Hiện trong bao lâu kể từ lần trúng đòn cuối (ms, theo đồng hồ game).
    // Muốn hiện mãi đến khi chết thì đổi thành Long.MAX_VALUE.
    protected long hpBarShowTime = 3000;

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
        this.chaseSpeed = this.baseSpeed + 2;
        this.speed = this.baseSpeed;

        this.maxHp = Math.max(1, maxHp);
        this.hp = this.maxHp;

        this.attackDamage = Math.max(0, attackDamage);

        startIdle();
    }

    // =====================================
    // 6. CẬP NHẬT QUÁI VẬT
    // =====================================

    public void update() {

        // Đang pause: đồng hồ không chạy, mọi bộ đếm đứng yên
        if (isGamePaused()) {
            return;
        }

        // Đồng hồ game chạy tiếp (kể cả khi quái đang chết để hiệu ứng chết chạy)
        gameClock += FRAME_MS;

        if (hp <= 0 || state == MonsterState.DEAD) {

            hp = 0;

            if (state != MonsterState.DEAD) {
                state = MonsterState.DEAD;
                deathStartTime = now();
            }

            return;
        }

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
                break;

            case ATTACK:
                attackPlayer();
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
        if (dist <= speed) {
            startIdle();
            return;
        }

        facingAngle = Math.atan2(dy, dx);

        int moveX = (int) Math.round(dx / dist * speed);
        int moveY = (int) Math.round(dy / dist * speed);

        // Đụng tường, không đi được nữa thì nghỉ rồi chọn hướng khác
        if (!tryMove(moveX, moveY)) {
            startIdle();
        }
    }

    // =====================================
    // 8C. VA CHẠM TƯỜNG
    // =====================================

    // Điểm pixel (px, py) có phải tường không (hỏi GamePanel).
    // Quái bay muốn xuyên tường thì ghi đè trả về false.
    protected boolean isSolidAt(int px, int py) {
        return gp.isSolidAt(px, py);
    }
    // Hitbox của quái nếu đặt tại (nx, ny) có chạm tường không (kiểm tra 4 góc)
    protected boolean isBlocked(int nx, int ny) {

        int left = nx + solidOffsetX;
        int right = left + solidWidth;
        int top = ny + solidOffsetY;
        int bottom = top + solidHeight;

        return isSolidAt(left, top)
                || isSolidAt(right, top)
                || isSolidAt(left, bottom)
                || isSolidAt(right, bottom);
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

                return;
            }

            // Đủ gần nhưng chưa cùng hàng: chỉ đi dọc để căn hàng
            moveVerticallyToAlign();

            return;
        }

        if (distance > 0) {

            double directionX = dx / distance;
            double directionY = dy / distance;

            tryMove(
                    (int) Math.round(directionX * speed),
                    (int) Math.round(directionY * speed)
            );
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

        int step = Math.min(Math.max(1, speed), Math.abs(dyInt));

        tryMove(0, Integer.signum(dyInt) * step);
    }

    // =====================================
    // 10. TẤN CÔNG PLAYER
    // =====================================

    private void attackPlayer() {

        if (!isPlayerInAttackRange()
                || (requiresFeetAlignment() && !isFeetAligned(ALIGN_LEAVE_TOLERANCE))) {

            state = MonsterState.CHASE;
            speed = chaseSpeed;

            return;
        }

        speed = baseSpeed;

        long currentTime = now();

        if (currentTime - lastAttackTime >= attackCooldown) {

            int damage = getCurrentAttackDamage();

            player.takeDamage(damage);
            onAttackPerformed();
            lastAttackTime = currentTime;
        }
    }

    // Hook cho các class kế thừa
    protected void onAttackPerformed() {

    }

    // =====================================
    // 11. TÍNH SÁT THƯƠNG
    // =====================================

    public int getCurrentAttackDamage() {

        // Máu dưới 50% thì sát thương tăng 10%
        if (hp * 2 < maxHp) {
            return (int) Math.round(attackDamage * 1.1);
        }

        return attackDamage;
    }

    // =====================================
    // 12. NHẬN SÁT THƯƠNG TỪ PLAYER
    // =====================================

    public void takeDamage(int damage) {

        if (damage <= 0 || hp <= 0) {
            return;
        }

        hp -= damage;

        // Ghi lại lần bị đánh để hiện thanh máu
        hasBeenHit = true;
        lastHitTime = now();

        if (hp <= 0) {

            hp = 0;
            state = MonsterState.DEAD;
            deathStartTime = now();

        } else {

            state = MonsterState.HURT;
            hurtStartTime = now();
            speed = chaseSpeed;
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

    public boolean isDead() {
        return hp <= 0;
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

    protected void drawHealthBar(Graphics2D g2) {

        if (!hasBeenHit || state == MonsterState.DEAD) {
            return;
        }

        if (now() - lastHitTime > hpBarShowTime) {
            return;
        }

        // Chiều dài thanh máu = 2/3 chiều dài model
        int barWidth = getModelWidth() * 2 / 3;
        int barHeight = 5;

        // Căn giữa theo model, nằm ngay trên đầu model
        int barX = getModelDrawX() + (getModelWidth() - barWidth) / 2;
        int barY = getModelDrawY() - barHeight - 3 + getHpBarOffsetY();

        // Nền
        g2.setColor(Color.GRAY);
        g2.fillRect(barX, barY, barWidth, barHeight);

        // Phần máu còn lại
        int hpWidth = (int) (barWidth * Math.max(0, hp) / (double) maxHp);
        g2.setColor(Color.GREEN);
        g2.fillRect(barX, barY, hpWidth, barHeight);

        // Viền
        g2.setColor(Color.BLACK);
        g2.drawRect(barX, barY, barWidth, barHeight);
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

        // Thanh máu nằm trên model, chỉ hiện khi vừa bị đánh
        drawHealthBar(g2);
    }
}