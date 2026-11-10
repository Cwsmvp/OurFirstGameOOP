package entity.combat;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;

public final class Projectile {
    private double x, y, vx, vy, damage, life = 1.5, speed;
    private final BufferedImage sprite;
    private final boolean homing;
    private final double sizeScale;
    private boolean active = true;

    public Projectile(double x, double y, double angle, double speed, double damage) {
        this(x, y, angle, speed, damage, null, false, 1);
    }
    public Projectile(double x, double y, double angle, double speed, double damage, BufferedImage sprite) {
        this(x, y, angle, speed, damage, sprite, false, 1);
    }
    public Projectile(double x, double y, double angle, double speed, double damage, BufferedImage sprite, boolean homing) {
        this(x, y, angle, speed, damage, sprite, homing, 1);
    }
    public Projectile(double x, double y, double angle, double speed, double damage, BufferedImage sprite,
                      boolean homing, double sizeScale) {
        this(x, y, angle, speed, damage, sprite, homing, sizeScale, 1.5);
    }
    public Projectile(double x, double y, double angle, double speed, double damage, BufferedImage sprite,
                      boolean homing, double sizeScale, double lifetime) {
        this.x = x;
        this.y = y;
        this.speed = speed;
        vx = Math.cos(angle) * speed;
        vy = Math.sin(angle) * speed;
        this.damage = damage;
        this.sprite = sprite;
        this.homing = homing;
        this.sizeScale = Math.max(.1, sizeScale);
        life = Math.max(.1, lifetime);
    }

    public void update(double dt, CombatContext context) {
        if (!active) return;
        CombatTarget target = context.target();
        if (homing && target != null && target.isAlive()) {
            double current = Math.atan2(vy, vx);
            double desired = Math.atan2(target.y() - y, target.x() - x);
            double difference = Math.atan2(Math.sin(desired - current), Math.cos(desired - current));
            current += Math.max(-7.5 * dt, Math.min(7.5 * dt, difference));
            vx = Math.cos(current) * speed;
            vy = Math.sin(current) * speed;
        }

        life -= dt;
        int steps = Math.max(1, (int) Math.ceil(Math.hypot(vx, vy) * dt / 8));
        for (int step = 0; step < steps && active; step++) {
            double oldX = x, oldY = y;
            x += vx * dt / steps;
            y += vy * dt / steps;
            if (context.hitTerrain(x, y, damage)) {
                active = false;
                break;
            }
            double segmentX = x - oldX, segmentY = y - oldY;
            double lengthSquared = segmentX * segmentX + segmentY * segmentY;
            for (CombatTarget candidate : context.targets()) {
                if (candidate == null || !candidate.isAlive()) continue;
                double t = lengthSquared == 0 ? 0
                        : ((candidate.x() - oldX) * segmentX + (candidate.y() - oldY) * segmentY) / lengthSquared;
                t = Math.max(0, Math.min(1, t));
                double dx = candidate.x() - (oldX + t * segmentX);
                double dy = candidate.y() - (oldY + t * segmentY);
                double radius = candidate.radius() + 4 * sizeScale;
                if (dx * dx + dy * dy < radius * radius) {
                    context.hit(candidate, new DamageInfo(damage, "Bow", DamageInfo.DamageType.PROJECTILE));
                    active = false;
                    break;
                }
            }
        }
        if (life <= 0 || x < 0 || y < 0 || x > context.worldWidth() || y > context.worldHeight()) active = false;
    }

    public boolean isActive() { return active; }

    public void draw(Graphics2D g) {
        if (!active) return;
        double angle = Math.atan2(vy, vx);
        AffineTransform old = g.getTransform();
        try {
            g.translate(x, y);
            g.rotate(angle);
            g.setColor(new Color(110, 255, 198, 48));
            g.fillRoundRect((int) (-22 * sizeScale), (int) (-5 * sizeScale),
                    (int) (22 * sizeScale), (int) (10 * sizeScale), 7, 7);
            g.setColor(new Color(190, 255, 128, 120));
            g.fillRoundRect((int) (-14 * sizeScale), (int) (-3 * sizeScale),
                    (int) (16 * sizeScale), (int) (6 * sizeScale), 5, 5);
            if (sprite != null) {
                g.drawImage(sprite, (int) (-8 * sizeScale), (int) (-3 * sizeScale),
                        (int) (16 * sizeScale), (int) (6 * sizeScale), null);
            } else {
                g.setColor(new Color(230, 245, 204));
                g.fillOval((int) (-2 * sizeScale), (int) (-2 * sizeScale),
                        (int) (4 * sizeScale), (int) (4 * sizeScale));
            }
        } finally {
            g.setTransform(old);
        }
    }

    public void drawHitbox(Graphics2D g) {
        if (active) {
            int size = (int) (10 * sizeScale);
            g.setColor(new Color(250, 90, 70, 210));
            g.drawOval((int) x - size / 2, (int) y - size / 2, size, size);
        }
    }
}
