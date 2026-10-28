
package entity;
import java.awt.Color;
import java.awt.Graphics2D;

import Main.GamePanel;

public class Monster {

    private GamePanel gp;
    private Player player;
    public void draw(Graphics2D g2) {
       
        long currentTime = System.currentTimeMillis();

       // Nếu quái vật đã chết
        if (state == MonsterState.DEAD) {

            long elapsed = currentTime - deathStartTime;

            // Hết thời gian hiệu ứng thì không vẽ nữa
            if (elapsed >= deathAnimationDuration) {
                return;
            }       

            // Điều khiển hiệu ứng nhấp nháy
            boolean visible = (elapsed / blinkInterval) % 2 == 0;

            if (!visible) {
                return;
            }
        }

        int size = gp.tileSize;

        // Vẽ thân Monster
        g2.setColor(Color.RED);
        g2.fillOval(x, y, size, size);
        // Tính toán kích thước và vị trí thanh máu
        int barWidth = size * 2 / 3;  // Thanh máu dài bằng 2/3 model
        int barHeight = 5;            // Chiều cao thanh máu
        int barX = x + (size - barWidth) / 2; // Căn chính giữa theo chiều ngang
        int barY = y - 8;             // Đặt thanh máu phía trên model

        // Vẽ nền thanh máu
        g2.setColor(Color.GRAY);
        g2.fillRect(barX, barY, barWidth, barHeight);

        // Tính chiều rộng thanh máu theo lượng HP còn lại
        int hpWidth = (int) (barWidth * hp / (double) maxHp);
        g2.setColor(Color.GREEN);
        g2.fillRect(barX, barY, hpWidth, barHeight);

        // Vẽ thanh máu
        g2.setColor(Color.GREEN);
        g2.fillRect(x, y - 8, hpWidth, 5);
    }
    // Vị trí quái vật
    public int x, y;

    // Tốc độ riêng của từng quái vật
    private final int baseSpeed;
    private final int chaseSpeed;

    // Tốc độ hiện tại
    public int speed;

    // Máu quái vật
    private final int maxHp;
    public int hp;

    // Sát thương tấn công cơ bản
    protected final int attackDamage;

    // Thời gian hồi chiêu: 1000 ms = 1 giây
    private final long attackCooldown = 1000;
    private long lastAttackTime = 0;

    // Trạng thái quái vật
    public MonsterState state = MonsterState.IDLE;
    // ===== Hiệu ứng khi quái vật chết =====
    private long deathStartTime = 0;

    // Tổng thời gian hiệu ứng nhấp nháy: 900 ms
    private final long deathAnimationDuration = 900;

    // Khoảng thời gian giữa các lần đổi trạng thái hiển thị
    private final long blinkInterval = 150;

    // Phạm vi phát hiện và tấn công
    private final double detectionRange = 200;
    private final double attackRange = 100;

    // Constructor
    public Monster(
            GamePanel gp,
            Player player,
            int x,
            int y,
            int baseSpeed
    ) {
        this(gp, player, x, y, baseSpeed, 100,10);
    }

    // Constructor cho phép thiết lập cả tốc độ và máu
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

    // Cập nhật trạng thái quái vật
    public void update() {

        // Quái vật chết thì dừng hoạt động
        if (hp <= 0) {
            hp = 0;
            state = MonsterState.DEAD;
            return;
        }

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
                state = MonsterState.CHASE;
                speed = chaseSpeed;
                break;

            case DEAD:
                break;
        }
    }

    // Phát hiện Player
    private void checkPlayerDistance() {

        double dx = player.x - x;
        double dy = player.y - y;

        double distance = Math.sqrt(dx * dx + dy * dy);

        if (distance <= detectionRange) {
            state = MonsterState.CHASE;
            speed = chaseSpeed;
        }
    }

    // Truy đuổi Player
    private void chasePlayer() {

        double dx = player.x - x;
        double dy = player.y - y;

        double distance = Math.sqrt(dx * dx + dy * dy);

        // Player vào tầm đánh
        if (distance <= attackRange) {
            state = MonsterState.ATTACK;
            speed = baseSpeed;
            return;
        }

        // Tiếp tục truy đuổi không giới hạn phạm vi
        if (distance > 0) {

            double directionX = dx / distance;
            double directionY = dy / distance;

            x += (int) Math.round(directionX * speed);
            y += (int) Math.round(directionY * speed);
        }
    }

    // Tấn công Player
    private void attackPlayer() {

        double dx = player.x - x;
        double dy = player.y - y;

        double distance = Math.sqrt(dx * dx + dy * dy);

        // Nếu Player chạy ra khỏi tầm đánh
        if (distance > attackRange) {
            state = MonsterState.CHASE;
            speed = chaseSpeed;
            return;
        }

        // Đang ở tầm đánh: khôi phục tốc độ cơ bản
        speed = baseSpeed;

        long currentTime = System.currentTimeMillis();

        // Kiểm tra thời gian hồi chiêu
        if (currentTime - lastAttackTime >= attackCooldown) {

            int damage = getCurrentAttackDamage();

            // Gây sát thương cho Player
            player.takeDamage(damage);

            lastAttackTime = currentTime;
        }
    }

    // Tính sát thương hiện tại dựa trên phần trăm máu
    public int getCurrentAttackDamage() {

        // Máu dưới 50%: sát thương tăng 10%
        if (hp * 2 < maxHp) {
            return (int) Math.round(attackDamage * 1.1);
        }

        return attackDamage;
    }

    // Nhận sát thương từ Player
    public void takeDamage(int damage) {

        if (damage <= 0 || hp <= 0) {
            return;
        }

        hp -= damage;

        if (hp <= 0) {
            hp = 0;
            state = MonsterState.DEAD;
            // Ghi lại thời điểm quái vật chết
            deathStartTime = System.currentTimeMillis();
        } else {
            state = MonsterState.CHASE;
            speed = chaseSpeed;
        }
    }

    // Lấy phần trăm máu hiện tại
    public double getHpPercentage() {
        return (double) hp / maxHp * 100;
    }

    // Kiểm tra quái vật đã chết chưa
    public boolean isDead() {
        return hp <= 0;
    }
    
}
