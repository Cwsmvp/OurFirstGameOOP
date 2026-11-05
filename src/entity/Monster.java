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

    // Thời gian hồi chiêu
    // Cho phép class con tùy chỉnh
    protected long attackCooldown = 500;

    private long lastAttackTime = 0;

    // =====================================
    // 2. TRẠNG THÁI QUÁI VẬT
    // =====================================

    public MonsterState state = MonsterState.IDLE;

    // Góc nhìn của quái vật theo radian
    // 0 radian: hướng sang phải
    // PI/2: hướng xuống
    // PI: hướng sang trái
    // -PI/2: hướng lên
    protected double facingAngle = 0;

    // Thời gian bị choáng khi trúng đòn (ms) - class con có thể chỉnh
    protected long hurtDuration = 300;
    protected long hurtStartTime = 0;

    // =====================================
    // 3. HIỆU ỨNG KHI CHẾT
    // =====================================

    protected long deathStartTime = 0;

    protected long deathAnimationDuration = 900;

    protected final long blinkInterval = 150;

    // =====================================
    // 4. PHẠM VI PHÁT HIỆN VÀ TẤN CÔNG
    // =====================================

    private final double detectionRange = 200;

    // Phạm vi tấn công mặc định
    // Zombie có thể ghi đè phương thức kiểm tra
    private final double attackRange = 30;

    // =====================================
    // 4B. CĂN HÀNG TRƯỚC KHI TẤN CÔNG
    // =====================================

    // Game nhìn từ trên xuống nhưng model vẽ nhìn ngang, nên hai nhân vật lệch nhau
    // theo trục dọc sẽ trông như đánh vào khoảng không. Vì vậy quái đuổi cho tới khi
    // ĐÁY model quái và ĐÁY model Player nằm trên cùng một đường ngang (song song
    // trục Ox) rồi mới phát động tấn công.

    // Chênh lệch dọc (pixel) cho phép để BẮT ĐẦU tấn công
    protected static final int ALIGN_ENTER_TOLERANCE = 6;

    // Đang tấn công mà Player lệch quá mức này thì dừng đánh, đuổi lại
    // (lớn hơn mức trên để quái không bị giật qua lại khi Player nhúc nhích)
    protected static final int ALIGN_LEAVE_TOLERANCE = 14;

    // Đáy model Player được vẽ lệch bao nhiêu pixel so với đáy ô của Player.
    // Mặc định 0: đáy model nằm đúng đáy ô (y + TILE_SIZE) giống các quái.
    // Dương nếu model Player vẽ THẤP hơn đáy ô, âm nếu vẽ CAO hơn.
    protected static final int ALIGN_Y_OFFSET = 0;

    // =====================================
    // 5. CONSTRUCTOR
    // =====================================

    // Constructor mặc định
    public Monster(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int baseSpeed
    ) {
        this(gp, player, x, y, baseSpeed, 100, 10);
    }

    // Constructor tùy chỉnh chỉ số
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

        this.baseSpeed = Math.max(1, baseSpeed);
        this.chaseSpeed = this.baseSpeed + 2;
        this.speed = this.baseSpeed;

        this.maxHp = Math.max(1, maxHp);
        this.hp = this.maxHp;

        this.attackDamage = Math.max(0, attackDamage);
    }

    // =====================================
    // 6. CẬP NHẬT QUÁI VẬT
    // =====================================

    public void update() {

        // Nếu quái vật đã chết thì dừng hoạt động
        if (hp <= 0 || state == MonsterState.DEAD) {

            hp = 0;

            if (state != MonsterState.DEAD) {
                state = MonsterState.DEAD;
                deathStartTime = System.currentTimeMillis();
            }

            return;
        }

        // Luôn cập nhật góc nhìn theo Player
        updateFacingDirection();

        // Cập nhật hành vi theo trạng thái
        switch (state) {

            case IDLE:
                checkPlayerDistance();
                break;

            case CHASE:
                chasePlayer();
                break;

            case ATTACK:
                attackPlayer();
                break;

            case HURT:
                // Đứng khựng lại một chút rồi mới đuổi tiếp
                if (System.currentTimeMillis() - hurtStartTime >= hurtDuration) {
                    state = MonsterState.CHASE;
                    speed = chaseSpeed;
                }
                break;

            case DEAD:
                break;
        }
    }

    // =====================================
    // 7. CẬP NHẬT HƯỚNG NHÌN 360 ĐỘ
    // =====================================

    protected void updateFacingDirection() {

        // Tâm của Monster
        double monsterCenterX =
                x + GamePanel.TILE_SIZE / 2.0;

        double monsterCenterY =
                y + GamePanel.TILE_SIZE / 2.0;

        // Tâm của Player
        double playerCenterX =
                player.getX() + GamePanel.TILE_SIZE / 2.0;

        double playerCenterY =
                player.getY() + GamePanel.TILE_SIZE / 2.0;

        // Khoảng cách theo hai trục
        double dx = playerCenterX - monsterCenterX;
        double dy = playerCenterY - monsterCenterY;

        // Tính góc nhìn theo vị trí Player
        if (dx != 0 || dy != 0) {
            facingAngle = Math.atan2(dy, dx);
        }
    }

    // Lấy góc nhìn hiện tại
    public double getFacingAngle() {
        return facingAngle;
    }

    // =====================================
    // 8. PHÁT HIỆN PLAYER
    // =====================================

    private void checkPlayerDistance() {

        double dx = player.getX() - x;
        double dy = player.getY() - y;

        double distance = Math.sqrt(dx * dx + dy * dy);

        // Player vào phạm vi phát hiện
        if (distance <= detectionRange) {

            state = MonsterState.CHASE;
            speed = chaseSpeed;
        }
    }

    // =====================================
    // 9. TRUY ĐUỔI PLAYER
    // =====================================

    private void chasePlayer() {

        double dx = player.getX() - x;
        double dy = player.getY() - y;

        double distance = Math.sqrt(dx * dx + dy * dy);

        // Kiểm tra điều kiện tấn công
        if (isPlayerInAttackRange()) {

            // Đủ gần và (nếu cần) đã cùng hàng với Player thì mới đánh
            if (!requiresFeetAlignment() || isFeetAligned(ALIGN_ENTER_TOLERANCE)) {

                state = MonsterState.ATTACK;
                speed = baseSpeed;

                return;
            }

            // Đủ gần nhưng chưa cùng hàng: chỉ đi dọc để căn hàng,
            // không tiến sát thêm để khỏi chui vào người Player
            moveVerticallyToAlign();

            return;
        }

        // Chưa đủ điều kiện tấn công thì tiếp tục đuổi
        if (distance > 0) {

            double directionX = dx / distance;
            double directionY = dy / distance;

            x += (int) Math.round(directionX * speed);
            y += (int) Math.round(directionY * speed);
        }
    }

    // =====================================
    // 9B. CĂN HÀNG THEO ĐÁY MODEL
    // =====================================

    // Quái có cần cùng hàng với Player mới được đánh không.
    // Quái đánh từ xa (cầu lửa, laser...) ghi đè trả về false.
    protected boolean requiresFeetAlignment() {
        return true;
    }

    // Chênh lệch dọc giữa đáy model Player và đáy model Monster
    // (dương: Player ở thấp hơn trên màn hình, âm: Player ở cao hơn)
    protected double getFeetDy() {
        return (player.getY() + ALIGN_Y_OFFSET) - y;
    }

    protected boolean isFeetAligned(double tolerance) {
        return Math.abs(getFeetDy()) <= tolerance;
    }

    // Đi dọc (lên hoặc xuống) về phía hàng của Player, không đi quá hàng
    protected void moveVerticallyToAlign() {

        int dyInt = (int) Math.round(getFeetDy());

        if (dyInt == 0) {
            return;
        }

        int step = Math.min(Math.max(1, speed), Math.abs(dyInt));

        y += Integer.signum(dyInt) * step;
    }

    // =====================================
    // 10. TẤN CÔNG PLAYER
    // =====================================

    private void attackPlayer() {

        // Player rời khỏi phạm vi tấn công, hoặc lệch hàng quá nhiều
        if (!isPlayerInAttackRange()
                || (requiresFeetAlignment() && !isFeetAligned(ALIGN_LEAVE_TOLERANCE))) {

            state = MonsterState.CHASE;
            speed = chaseSpeed;

            return;
        }

        // Khi đang tấn công sử dụng tốc độ cơ bản
        speed = baseSpeed;

        long currentTime = System.currentTimeMillis();

        // Kiểm tra thời gian hồi chiêu
        if (currentTime - lastAttackTime >= attackCooldown) {

            int damage = getCurrentAttackDamage();

            // Gây sát thương cho Player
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

        if (hp <= 0) {

            hp = 0;
            state = MonsterState.DEAD;

            // Ghi lại thời điểm chết
            deathStartTime = System.currentTimeMillis();

        } else {

            // Bị thương nhưng chưa chết: choáng một lúc (HURT)
            state = MonsterState.HURT;
            hurtStartTime = System.currentTimeMillis();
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
                && System.currentTimeMillis() - deathStartTime
                >= deathAnimationDuration;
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

        // Monster thông thường tấn công trong bán kính 100 pixel
        return distance <= attackRange;
    }

    // =====================================
    // 17. VẼ MONSTER MẶC ĐỊNH
    // =====================================

    public void draw(Graphics2D g2) {

        long currentTime = System.currentTimeMillis();

        // Hiệu ứng nhấp nháy khi chết
        if (state == MonsterState.DEAD) {

            long elapsed = currentTime - deathStartTime;

            if (elapsed >= deathAnimationDuration) {
                return;
            }

            boolean visible =
                    (elapsed / blinkInterval) % 2 == 0;

            if (!visible) {
                return;
            }
        }

        int size = GamePanel.TILE_SIZE;

        // Vẽ thân Monster
        g2.setColor(Color.RED);
        g2.fillOval(x, y, size, size);

        // Kích thước thanh máu
        int barWidth = size * 2 / 3;
        int barHeight = 5;

        // Căn giữa thanh máu
        int barX = x + (size - barWidth) / 2;
        int barY = y - 8;

        // Vẽ nền thanh máu
        g2.setColor(Color.GRAY);
        g2.fillRect(
            barX,
            barY,
            barWidth,
            barHeight
        );

        // Tính lượng máu còn lại
        int hpWidth = (int) (
            barWidth * Math.max(0, hp) / (double) maxHp
        );

        // Vẽ phần máu xanh
        g2.setColor(Color.GREEN);
        g2.fillRect(
            barX,
            barY,
            hpWidth,
            barHeight
        );
    }
}