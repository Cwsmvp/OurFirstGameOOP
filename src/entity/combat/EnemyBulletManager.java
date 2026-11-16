package entity.combat;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import Main.GamePanel;
import entity.Player;
import map.GameMap;

/**
 * Hệ thống Đạn Đan Mạc / Bullet-Hell cho Quái vật (Soul Knight & Touhou style).
 * 1. Quản lý toàn bộ đạn quái bắn ra trên toàn bản đồ.
 * 2. Cung cấp các mẫu bắn đạn Touhou kinh điển:
 *    - Bắn đơn ngắm mục tiêu (Single Aimed)
 *    - Bắn hình rẻ quạt (Fan Spread)
 *    - Bắn vòng tròn 360 độ (Ring Barrage)
 *    - Bắn vòi rồng xoắn ốc (Spiral Pattern)
 *    - Bắn chữ thập (Cross Pattern)
 *    - Bắn đạn nảy bật tường (Bouncing Bullets)
 *    - Bắn hoa cải loạn xạ (Chaotic Shotgun)
 * 3. Hỗ trợ cơ chế chém đạn của Soul Knight: Khi người chơi chém vũ khí cận chiến trúng đạn quái,
 *    viên đạn sẽ bị chém vỡ thành các tia lửa vàng, tạo không gian an toàn!
 */
public final class EnemyBulletManager {

    private static final Random RND = new Random();

    public static final class EnemyBullet {
        public double x, y;
        public double vx, vy;
        public double radius;
        public int damage;
        public double life;
        public int bounces;
        public final Color coreColor;
        public final Color glowColor;
        public double animTime;

        // Vết đuôi mờ phía sau đạn (trail)
        public final double[] trailX = new double[3];
        public final double[] trailY = new double[3];
        public int trailCount = 0;
        private double trailTimer = 0.0;

        // Tối ưu hiệu năng: Cache trước các màu chuyển sắc & vệt đuôi khi tạo đạn
        // Giúp phương thức draw() hoàn toàn không cấp phát đối tượng mới (Zero Allocation / Frame)
        public final Color colorOuterGlow;
        public final Color colorMidGlow;
        public final Color colorTransition;
        public final Color colorDiamondCorona;
        public final Color[] trailColors = new Color[3];

        public EnemyBullet(double x, double y, double vx, double vy, double radius,
                           int damage, double life, int bounces, Color coreColor, Color glowColor) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.radius = radius;
            this.damage = damage;
            this.life = life;
            this.bounces = bounces;
            this.coreColor = coreColor;
            this.glowColor = glowColor;
            this.animTime = RND.nextDouble() * 6.28;
            for (int i = 0; i < trailX.length; i++) {
                trailX[i] = x;
                trailY[i] = y;
            }

            int gr = glowColor.getRed(), gg = glowColor.getGreen(), gb = glowColor.getBlue();
            int cr = coreColor.getRed(), cg = coreColor.getGreen(), cb = coreColor.getBlue();

            this.colorOuterGlow = new Color(gr, gg, gb, bounces > 0 ? 75 : 65);
            this.colorMidGlow = new Color(gr, gg, gb, 140);
            this.colorDiamondCorona = new Color(cr, cg, cb, 230);
            this.colorTransition = bounces > 0
                    ? new Color((cr + 255) / 2, (cg + 255) / 2, (cb + 255) / 2, 240)
                    : new Color((cr + 255 * 2) / 3, (cg + 255 * 2) / 3, (cb + 255 * 2) / 3, 235);

            for (int i = 0; i < trailColors.length; i++) {
                int alpha = Math.max(15, 90 - i * 30);
                trailColors[i] = new Color(gr, gg, gb, alpha);
            }
        }

        public void update(double dt, GameMap map, EffectManager effects) {
            life -= dt;
            animTime += dt * 8.0;

            // Loại bỏ đạn bay ra ngoài bản đồ
            if (map != null) {
                int mw = map.getWidth();
                int mh = map.getHeight();
                if (x < -150 || x > mw + 150 || y < -150 || y > mh + 150) {
                    life = 0;
                    return;
                }
            }

            // Ghi nhận vệt đuôi
            trailTimer += dt;
            if (trailTimer >= 0.04) {
                trailTimer = 0;
                trailX[2] = trailX[1];
                trailY[2] = trailY[1];
                trailX[1] = trailX[0];
                trailY[1] = trailY[0];
                trailX[0] = x;
                trailY[0] = y;
                if (trailCount < 3) trailCount++;
            }

            double nextX = x + vx * dt;
            double nextY = y + vy * dt;

            // Kiểm tra va chạm tường bản đồ (đạn xuyên qua vật thể trong phòng, chỉ dừng/nảy ở tường phòng)
            if (map != null && map.blocksBullet(nextX, nextY)) {
                if (bounces > 0) {
                    bounces--;
                    // Nảy bật tường: thử đảo trục
                    if (!map.blocksBullet(x, nextY)) {
                        vx = -vx;
                    } else if (!map.blocksBullet(nextX, y)) {
                        vy = -vy;
                    } else {
                        vx = -vx;
                        vy = -vy;
                    }
                    if (effects != null) {
                        effects.burstPalette(x, y, 6, coreColor, glowColor, Color.WHITE);
                    }
                } else {
                    life = 0; // Hết máu / đâm tường vỡ
                    if (effects != null) {
                        effects.burstPalette(x, y, 4, coreColor, Color.WHITE);
                    }
                }
            }

            x += vx * dt;
            y += vy * dt;
        }

        public void draw(Graphics2D g2) {
            int bx = (int) Math.round(x);
            int by = (int) Math.round(y);
            int r = (int) Math.max(4, Math.round(radius));

            // 1. Vệt đuôi năng lượng phát sáng mờ dần phía sau (Zero Allocation)
            for (int i = 0; i < trailCount; i++) {
                int tx = (int) Math.round(trailX[i]);
                int ty = (int) Math.round(trailY[i]);
                int trR = Math.max(2, r - 1 - i * 2);
                g2.setColor(trailColors[i]);
                g2.fillOval(tx - trR, ty - trR, trR * 2, trR * 2);
            }

            // 2. Phân loại hình thái đạn (Zero Allocation):
            if (bounces > 0) {
                // ĐẠN TINH THỂ NẢY BẬT TƯỜNG (Bouncing Crystal Shard)
                int haloR = r + 5;
                g2.setColor(colorOuterGlow);
                g2.fillOval(bx - haloR, by - haloR, haloR * 2, haloR * 2);

                g2.setColor(colorDiamondCorona);
                int[] dx = {bx, bx + r + 3, bx, bx - (r + 3)};
                int[] dy = {by - (r + 5), by, by + (r + 5), by};
                g2.fillPolygon(dx, dy, 4);

                g2.setColor(colorTransition);
                int[] mx = {bx, bx + Math.max(3, (r + 3) * 2 / 3), bx, bx - Math.max(3, (r + 3) * 2 / 3)};
                int[] my = {by - Math.max(3, (r + 5) * 2 / 3), by, by + Math.max(3, (r + 5) * 2 / 3), by};
                g2.fillPolygon(mx, my, 4);

                g2.setColor(Color.WHITE);
                int[] wx = {bx, bx + Math.max(2, (r + 3) / 3), bx, bx - Math.max(2, (r + 3) / 3)};
                int[] wy = {by - Math.max(2, (r + 5) / 3), by, by + Math.max(2, (r + 5) / 3), by};
                g2.fillPolygon(wx, wy, 4);
            } else {
                // ĐẠN CẦU NĂNG LƯỢNG DANMAKU (Tâm trắng sáng rực, bao quanh bởi vầng màu rực rỡ - Zero Allocation)
                int outerR = r + 5;
                g2.setColor(colorOuterGlow);
                g2.fillOval(bx - outerR, by - outerR, outerR * 2, outerR * 2);

                int midR = r + 2;
                g2.setColor(colorMidGlow);
                g2.fillOval(bx - midR, by - midR, midR * 2, midR * 2);

                g2.setColor(coreColor);
                g2.fillOval(bx - r, by - r, r * 2, r * 2);

                int transR = Math.max(3, (int) Math.round(r * 0.72));
                g2.setColor(colorTransition);
                g2.fillOval(bx - transR, by - transR, transR * 2, transR * 2);

                int whiteR = Math.max(2, (int) Math.round(r * 0.48));
                g2.setColor(Color.WHITE);
                g2.fillOval(bx - whiteR, by - whiteR, whiteR * 2, whiteR * 2);
            }
        }
    }

    private static final int MAX_BULLETS = 300;
    private static final List<EnemyBullet> BULLETS = new ArrayList<>();
    private static final List<DelayedPattern> DELAYED = new ArrayList<>();
    private static final Color SPARK_YELLOW = new Color(255, 235, 90);

    private static final class DelayedPattern {
        double delay;
        final Runnable action;
        DelayedPattern(double delay, Runnable action) {
            this.delay = delay;
            this.action = action;
        }
    }

    private EnemyBulletManager() {
    }

    public static void clear() {
        BULLETS.clear();
        DELAYED.clear();
    }

    public static int getBulletCount() {
        return BULLETS.size();
    }

    private static void addBullet(EnemyBullet b) {
        if (BULLETS.size() < MAX_BULLETS) {
            BULLETS.add(b);
        }
    }

    // =========================================================================
    // CÁC MẪU BẮN ĐẠN DANMAKU / TOUHOU / SOUL KNIGHT
    // =========================================================================

    /** Bắn 1 viên đạn đơn ngắm thẳng vào vị trí mục tiêu */
    public static void spawnSingle(double sx, double sy, double tx, double ty,
                                   double speed, int damage, Color core, Color glow) {
        double dx = tx - sx, dy = ty - sy;
        double dist = Math.hypot(dx, dy);
        if (dist <= 0.001) { dx = 1; dy = 0; dist = 1; }
        double vx = (dx / dist) * speed;
        double vy = (dy / dist) * speed;
        addBullet(new EnemyBullet(sx, sy, vx, vy, 5.5, damage, 7.5, 0, core, glow));
    }

    /** Bắn chùm đạn hình rẻ quạt (Fan Spread) */
    public static void spawnFan(double sx, double sy, double tx, double ty,
                                int count, double spreadDeg, double speed, int damage, Color core, Color glow) {
        if (count <= 0) return;
        double baseAngle = Math.atan2(ty - sy, tx - sx);
        double spreadRad = Math.toRadians(spreadDeg);
        double startAngle = count == 1 ? baseAngle : baseAngle - spreadRad / 2.0;
        double step = count > 1 ? spreadRad / (count - 1) : 0;

        for (int i = 0; i < count; i++) {
            double angle = startAngle + step * i;
            double vx = Math.cos(angle) * speed;
            double vy = Math.sin(angle) * speed;
            addBullet(new EnemyBullet(sx, sy, vx, vy, 5.5, damage, 7.5, 0, core, glow));
        }
    }

    /** Bắn vòng tròn 360 độ (Ring Barrage) */
    public static void spawnRing(double sx, double sy, int count, double baseAngle,
                                 double speed, int damage, Color core, Color glow) {
        if (count <= 0) return;
        double step = (Math.PI * 2) / count;
        for (int i = 0; i < count; i++) {
            double angle = baseAngle + step * i;
            double vx = Math.cos(angle) * speed;
            double vy = Math.sin(angle) * speed;
            addBullet(new EnemyBullet(sx, sy, vx, vy, 5.5, damage, 7.5, 0, core, glow));
        }
    }

    /** Bắn vòng tròn kép 360 độ (Double Ring) so le */
    public static void spawnDoubleRing(double sx, double sy, int count, double speed, int damage, Color core, Color glow) {
        spawnRing(sx, sy, count, 0, speed, damage, core, glow);
        DELAYED.add(new DelayedPattern(0.20, () -> {
            spawnRing(sx, sy, count, Math.PI / count, speed * 1.05, damage, core, glow);
        }));
    }

    /** Bắn vòi rồng xoắn ốc (Spiral Pattern) liên tiếp nhiều viên */
    public static void spawnSpiral(double sx, double sy, int count, double startAngle,
                                   double speed, int damage, Color core, Color glow) {
        for (int i = 0; i < count; i++) {
            final int index = i;
            double delay = i * 0.035; // Nhịp ra đạn xoắn liên tục mượt mà
            DELAYED.add(new DelayedPattern(delay, () -> {
                double angle = startAngle + index * (Math.PI * 2 / 8.5);
                double vx = Math.cos(angle) * speed;
                double vy = Math.sin(angle) * speed;
                addBullet(new EnemyBullet(sx, sy, vx, vy, 5.5, damage, 7.5, 0, core, glow));
            }));
        }
    }

    /** Bắn chữ thập (+) hoặc nhiều nhánh (Star / Cross) */
    public static void spawnCross(double sx, double sy, double baseAngle,
                                  double speed, int damage, Color core, Color glow) {
        spawnCross(sx, sy, baseAngle, 4, speed, damage, core, glow);
    }

    public static void spawnCross(double sx, double sy, double baseAngle, int branches,
                                  double speed, int damage, Color core, Color glow) {
        if (branches <= 0) return;
        double step = (Math.PI * 2) / branches;
        for (int i = 0; i < branches; i++) {
            double angle = baseAngle + step * i;
            double vx = Math.cos(angle) * speed;
            double vy = Math.sin(angle) * speed;
            addBullet(new EnemyBullet(sx, sy, vx, vy, 5.5, damage, 7.5, 0, core, glow));
        }
    }

    /** Bắn chùm đạn nảy bật tường (Bouncing Fan) */
    public static void spawnBouncingFan(double sx, double sy, double tx, double ty,
                                        int count, double spreadDeg, double speed, int damage,
                                        Color core, Color glow, int bounces) {
        if (count <= 0) return;
        double baseAngle = Math.atan2(ty - sy, tx - sx);
        double spreadRad = Math.toRadians(spreadDeg);
        double startAngle = count == 1 ? baseAngle : baseAngle - spreadRad / 2.0;
        double step = count > 1 ? spreadRad / (count - 1) : 0;

        for (int i = 0; i < count; i++) {
            double angle = startAngle + step * i;
            double vx = Math.cos(angle) * speed;
            double vy = Math.sin(angle) * speed;
            addBullet(new EnemyBullet(sx, sy, vx, vy, 5.5, damage, 8.0, bounces, core, glow));
        }
    }

    /** Bắn hoa cải shotgun ngẫu nhiên (Chaotic Shotgun Burst) */
    public static void spawnChaoticShotgun(double sx, double sy, double tx, double ty,
                                           int count, double baseSpeed, int damage, Color core, Color glow) {
        double baseAngle = Math.atan2(ty - sy, tx - sx);
        for (int i = 0; i < count; i++) {
            double angle = baseAngle + (RND.nextDouble() - 0.5) * Math.toRadians(75);
            double speed = baseSpeed * (0.85 + RND.nextDouble() * 0.40);
            double vx = Math.cos(angle) * speed;
            double vy = Math.sin(angle) * speed;
            addBullet(new EnemyBullet(sx, sy, vx, vy, 5.0 + RND.nextDouble() * 1.5, damage, 6.5, 0, core, glow));
        }
    }

    // =========================================================================
    // CƠ CHẾ CHÉM ĐẠN (MELEE CUT / DEFLECT) CỦA SOUL KNIGHT
    // =========================================================================

    /**
     * Khi người chơi vung vũ khí cận chiến (Kiếm, Quan Đao, Katana, Gậy Như Ý, Bút Lông),
     * các viên đạn quái nằm trong hitbox đòn đánh sẽ bị chém nổ tan xác, tạo vùng an toàn!
     */
    public static int destroyBulletsInHitbox(Hitbox hitbox, EffectManager effects) {
        if (hitbox == null || BULLETS.isEmpty()) return 0;
        int destroyed = 0;
        for (Iterator<EnemyBullet> it = BULLETS.iterator(); it.hasNext(); ) {
            EnemyBullet b = it.next();
            if (hitbox.intersects(b.x, b.y, b.radius + 6.0)) {
                it.remove();
                destroyed++;
                if (effects != null) {
                    effects.burstPalette(b.x, b.y, 9, SPARK_YELLOW, Color.WHITE, b.glowColor);
                }
            }
        }
        return destroyed;
    }

    // =========================================================================
    // CẬP NHẬT & VẼ
    // =========================================================================

    public static void update(double dt, Player player, GameMap map, EffectManager effects) {
        // 1. Cập nhật các đợt đạn hẹn giờ (Delayed Patterns) - An toàn đa luồng & tránh ConcurrentModification
        if (!DELAYED.isEmpty()) {
            List<DelayedPattern> ready = null;
            for (Iterator<DelayedPattern> it = DELAYED.iterator(); it.hasNext(); ) {
                DelayedPattern p = it.next();
                p.delay -= dt;
                if (p.delay <= 0) {
                    if (ready == null) ready = new ArrayList<>();
                    ready.add(p);
                    it.remove();
                }
            }
            if (ready != null) {
                for (DelayedPattern p : ready) {
                    p.action.run();
                }
            }
        }

        if (player == null) return;
        double px = player.getX() + GamePanel.TILE_SIZE / 2.0;
        double py = player.getY() + GamePanel.TILE_SIZE / 2.0;

        // 2. Cập nhật từng viên đạn & va chạm người chơi (tối ưu khoảng cách bình phương, tránh Math.hypot)
        for (Iterator<EnemyBullet> it = BULLETS.iterator(); it.hasNext(); ) {
            EnemyBullet b = it.next();
            b.update(dt, map, effects);

            if (b.life <= 0) {
                it.remove();
                continue;
            }

            // Va chạm với Player (Hitbox Touhou chuẩn: vừa vặn để luồn lách giữa biển đạn)
            double dx = b.x - px;
            double dy = b.y - py;
            double hitRadius = b.radius + 9.0;
            if (dx * dx + dy * dy < hitRadius * hitRadius) {
                player.takeDamage(b.damage);
                if (effects != null) {
                    effects.burstPalette(b.x, b.y, 14, b.coreColor, b.glowColor, Color.WHITE);
                    effects.damageNumber(px, py - 10, b.damage);
                }
                it.remove();
            }
        }
    }

    public static void draw(Graphics2D g2) {
        if (BULLETS.isEmpty()) return;
        var oldComp = g2.getComposite();
        var oldHints = g2.getRenderingHints();
        // Bật khử răng cưa mượt mà cho đạn năng lượng Danmaku / Touhou / Soul Knight
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        for (EnemyBullet b : BULLETS) {
            b.draw(g2);
        }

        g2.setComposite(oldComp);
        g2.setRenderingHints(oldHints);
    }
}
